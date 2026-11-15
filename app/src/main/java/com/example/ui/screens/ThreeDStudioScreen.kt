package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentPink
import com.example.ui.theme.BorderColor
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DeepCharcoal
import com.example.ui.viewmodel.StudioViewModel

private class Studio3DBridge(
    private val onBitmapDecoded: (Bitmap) -> Unit,
    private val onError: (String) -> Unit
) {
    @JavascriptInterface
    fun onSnapshotReady(dataUrl: String) {
        try {
            val base64Part = dataUrl.substringAfter("base64,", missingDelimiterValue = "")
            if (base64Part.isBlank()) {
                onError("Empty 3D render snapshot.")
                return
            }
            val bytes = Base64.decode(base64Part, Base64.DEFAULT)
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            if (bitmap != null) {
                onBitmapDecoded(bitmap)
            } else {
                onError("Unable to decode 3D snapshot bitmap.")
            }
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "Failed to decode 3D render.")
        }
    }

    @JavascriptInterface
    fun onSnapshotError(message: String) {
        onError(message)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreeDStudioScreen(
    viewModel: StudioViewModel,
    onNavigateBack: () -> Unit,
    onSendRenderToImageStudio: (Bitmap) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onNavigateBack() }

    val context = LocalContext.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pendingCaptureToEdit by remember { mutableStateOf(false) }

    val assetLoader = remember(context) {
        WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                removeJavascriptInterface("Studio3DBridge")
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "3D SCENE STUDIO",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.8.sp,
                                color = Color.White
                            )
                        )
                        Text(
                            text = "Interactive WebGL • Three.js PBR Stage",
                            style = MaterialTheme.typography.labelSmall.copy(color = AccentCyan)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("studio3d_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DeepCharcoal)
            )
        },
        containerColor = DeepCharcoal
    ) { innerPadding ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(DeepCharcoal)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            webViewRef = this
                            setBackgroundColor(android.graphics.Color.parseColor("#0D111A"))
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.cacheMode = WebSettings.LOAD_NO_CACHE
                            settings.mediaPlaybackRequiresUserGesture = false

                            addJavascriptInterface(
                                Studio3DBridge(
                                    onBitmapDecoded = { bitmap ->
                                        post {
                                            if (pendingCaptureToEdit) {
                                                pendingCaptureToEdit = false
                                                viewModel.queueBitmapForImageEdit(bitmap)
                                                onSendRenderToImageStudio(bitmap)
                                            } else {
                                                viewModel.saveCreation(
                                                    bitmap = bitmap,
                                                    tool = "studio3d",
                                                    prompt = "Interactive Three.js WebGL PBR Studio Render",
                                                    title = "3D PBR Studio Render",
                                                    engineName = "Three.js WebGL",
                                                    parametersSummary = "ACES Filmic • PMREM Environment"
                                                )
                                                Toast.makeText(
                                                    ctx,
                                                    "3D render saved to Gallery!",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    },
                                    onError = { err ->
                                        post {
                                            pendingCaptureToEdit = false
                                            Toast.makeText(ctx, err, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                ),
                                "Studio3DBridge"
                            )

                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(
                                    view: WebView,
                                    request: WebResourceRequest
                                ): WebResourceResponse? {
                                    return assetLoader.shouldInterceptRequest(request.url)
                                }
                            }

                            loadUrl("https://appassets.androidplatform.net/assets/threejs_studio.html")
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("studio3d_webview")
                )
            }

            // Compact native snapshot & cross-tool workflow bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DarkSurface)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        pendingCaptureToEdit = false
                        webViewRef?.evaluateJavascript("window.captureSceneSnapshot()", null)
                    },
                    border = BorderStroke(1.dp, BorderColor),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("studio3d_save_snapshot_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = null,
                        tint = AccentCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Save Render",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }

                Button(
                    onClick = {
                        pendingCaptureToEdit = true
                        webViewRef?.evaluateJavascript("window.captureSceneSnapshot()", null)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPink),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.25f)
                        .height(48.dp)
                        .testTag("studio3d_ai_edit_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoFixHigh,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Restyle with AI",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}
