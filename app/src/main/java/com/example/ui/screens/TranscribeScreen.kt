package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.PremiumLoadingPulse
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentPink
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.BorderColor
import com.example.ui.theme.CardSurface
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.GradientPurpleEnd
import com.example.ui.theme.GradientPurpleStart
import com.example.ui.theme.SemanticError
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.StudioViewModel
import com.example.ui.viewmodel.TranscribeUiState
import com.example.util.AudioRecorderHelper
import kotlinx.coroutines.delay
import java.util.Locale

private enum class TranscribeMode(val label: String, val hint: String) {
    VERBATIM("Verbatim", "Accurate verbatim transcription with clean punctuation."),
    IMAGE_PROMPT("Image Prompt", "Turn the spoken description into a vivid, concise AI image generation prompt."),
    BULLET_NOTES("Studio Notes", "Transcribe and format spoken creative direction into concise bullet points.")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranscribeScreen(
    viewModel: StudioViewModel,
    onNavigateBack: () -> Unit,
    onSendPromptToImageStudio: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onNavigateBack() }

    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val transcribeState by viewModel.transcribeUiState.collectAsStateWithLifecycle()

    val recorder = remember(context) { AudioRecorderHelper(context) }
    DisposableEffect(recorder) {
        onDispose { recorder.cleanup() }
    }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDeniedExplicitly by remember { mutableStateOf(false) }

    var isRecording by remember { mutableStateOf(false) }
    var elapsedMillis by remember { mutableIntStateOf(0) }
    var currentAmplitude by remember { mutableFloatStateOf(0f) }
    val meterBars = remember { mutableStateListOf<Float>().apply { repeat(22) { add(0.12f) } } }
    var selectedMode by remember { mutableStateOf(TranscribeMode.VERBATIM) }
    var lastRecordedBytes by remember { mutableStateOf<ByteArray?>(null) }
    var lastDurationSeconds by remember { mutableIntStateOf(0) }
    var recorderError by remember { mutableStateOf<String?>(null) }

    fun beginRecording() {
        recorderError = null
        viewModel.resetTranscribeState()
        try {
            recorder.startRecording()
            elapsedMillis = 0
            isRecording = true
        } catch (e: Exception) {
            isRecording = false
            recorderError = e.localizedMessage ?: "Failed to start microphone recording."
        }
    }

    fun finishRecordingAndTranscribe() {
        isRecording = false
        val seconds = (elapsedMillis / 1000).coerceAtLeast(1)
        val bytes = recorder.stopRecording()
        if (bytes == null || bytes.isEmpty()) {
            recorderError = "No audio captured. Please hold or speak closer to the mic and try again."
            return
        }
        lastRecordedBytes = bytes
        lastDurationSeconds = seconds
        viewModel.transcribeAudioClip(
            audioBytes = bytes,
            durationSeconds = seconds,
            modeHint = selectedMode.hint
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (granted) {
            permissionDeniedExplicitly = false
            beginRecording()
        } else {
            permissionDeniedExplicitly = true
        }
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            while (isRecording) {
                delay(90L)
                elapsedMillis += 90
                val amp = recorder.readNormalizedAmplitude()
                currentAmplitude = amp
                if (meterBars.size >= 22) {
                    meterBars.removeAt(0)
                }
                meterBars.add(amp.coerceIn(0.08f, 1f))
                // Cap single recording well under upload payload limit (~2 min max)
                if (elapsedMillis >= 120_000) {
                    finishRecordingAndTranscribe()
                }
            }
        } else {
            currentAmplitude = 0f
            for (i in meterBars.indices) {
                meterBars[i] = 0.12f
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "VOICE TRANSCRIBER",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.8.sp,
                                color = Color.White
                            )
                        )
                        Text(
                            text = "Powered by gemini-3.5-transcribe",
                            style = MaterialTheme.typography.labelSmall.copy(color = AccentCyan)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (isRecording) recorder.cleanup()
                            onNavigateBack()
                        },
                        modifier = Modifier.testTag("transcribe_back_button")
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Mode selector chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Transcription Mode",
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(TranscribeMode.entries) { mode ->
                        val active = mode == selectedMode
                        Surface(
                            onClick = { if (!isRecording) selectedMode = mode },
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) AccentCyan.copy(alpha = 0.16f) else CardSurface,
                            border = BorderStroke(
                                1.dp,
                                if (active) AccentCyan else BorderColor
                            ),
                            modifier = Modifier
                                .height(40.dp)
                                .testTag("transcribe_mode_${mode.name.lowercase()}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            ) {
                                Text(
                                    text = mode.label,
                                    color = if (active) AccentCyan else Color.LightGray,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Live Audio Capture Deck
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isRecording) AccentPink else BorderColor
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val totalSecs = elapsedMillis / 1000
                    val formattedTime = String.format(
                        Locale.US,
                        "%02d:%02d",
                        totalSecs / 60,
                        totalSecs % 60
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (isRecording) SemanticError else Color.Gray)
                        )
                        Text(
                            text = if (isRecording) "Recording Audio • $formattedTime" else "Tap mic to record speech",
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    // Waveform level visualizer
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(DarkSurface)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        meterBars.forEach { barLevel ->
                            val animatedHeight by animateFloatAsState(
                                targetValue = if (isRecording) barLevel else 0.14f,
                                label = "meterBar"
                            )
                            Box(
                                modifier = Modifier
                                    .width(6.dp)
                                    .height((48 * animatedHeight).dp.coerceAtLeast(6.dp))
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(
                                        if (isRecording) {
                                            Brush.verticalGradient(listOf(AccentCyan, AccentPink))
                                        } else {
                                            Brush.verticalGradient(
                                                listOf(
                                                    BorderColor,
                                                    BorderColor.copy(alpha = 0.5f)
                                                )
                                            )
                                        }
                                    )
                            )
                        }
                    }

                    // Mic toggle CTA
                    val micScale by animateFloatAsState(
                        targetValue = if (isRecording) 1.06f + currentAmplitude * 0.12f else 1f,
                        label = "micPulse"
                    )
                    Box(
                        modifier = Modifier
                            .size((78 * micScale).dp)
                            .clip(CircleShape)
                            .background(
                                if (isRecording) {
                                    Brush.linearGradient(listOf(SemanticError, AccentPink))
                                } else {
                                    Brush.linearGradient(listOf(GradientPurpleStart, GradientPurpleEnd))
                                }
                            )
                            .clickable(enabled = transcribeState !is TranscribeUiState.Loading) {
                                if (isRecording) {
                                    finishRecordingAndTranscribe()
                                } else if (hasAudioPermission) {
                                    beginRecording()
                                } else {
                                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                            .testTag("transcribe_record_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = if (isRecording) "Stop recording" else "Start recording",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    Text(
                        text = if (isRecording) {
                            "Tap Stop to transcribe with Firebase AI Logic"
                        } else {
                            "Record voice notes, captions, or spoken image prompts"
                        },
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center
                    )
                }
            }

            if (permissionDeniedExplicitly && !hasAudioPermission) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SemanticError.copy(alpha = 0.12f)),
                    border = BorderStroke(1.dp, SemanticError.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Microphone Permission Needed",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Allow audio recording access so Voice Transcriber can capture speech from your microphone.",
                            color = Color.LightGray,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentCyan)
                        ) {
                            Text("Grant Mic Permission", color = Color.Black, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (recorderError != null) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SemanticError.copy(alpha = 0.12f)),
                    border = BorderStroke(1.dp, SemanticError.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = SemanticError)
                        Text(
                            text = recorderError!!,
                            color = Color.White,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            // AI Output Area
            when (val state = transcribeState) {
                is TranscribeUiState.Idle -> {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        border = BorderStroke(1.dp, BorderColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(AccentPurple.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.GraphicEq, contentDescription = null, tint = AccentPurple)
                            }
                            Column {
                                Text(
                                    text = "Ready to Transcribe",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Speak naturally—transcripts can be copied or sent directly into AI Image Studio.",
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }

                is TranscribeUiState.Loading -> {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = CardSurface),
                        border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            PremiumLoadingPulse(
                                message = "Transcribing with gemini-3.5-transcribe...",
                                accentColor = AccentCyan
                            )
                        }
                    }
                }

                is TranscribeUiState.Success -> {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = CardSurface),
                        border = BorderStroke(1.dp, SemanticSuccess.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transcribe_result_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Transcript (${state.durationSeconds}s)",
                                    color = SemanticSuccess,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = selectedMode.label,
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }

                            Text(
                                text = state.transcript,
                                color = Color.White,
                                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
                                modifier = Modifier.testTag("transcribe_output_text")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(state.transcript))
                                        Toast.makeText(context, "Transcript copied!", Toast.LENGTH_SHORT).show()
                                    },
                                    border = BorderStroke(1.dp, BorderColor),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("transcribe_copy_button")
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Copy", color = Color.White, fontWeight = FontWeight.SemiBold)
                                }

                                Button(
                                    onClick = {
                                        viewModel.queuePromptForImageStudio(state.transcript)
                                        onSendPromptToImageStudio(state.transcript)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentPink),
                                    modifier = Modifier
                                        .weight(1.4f)
                                        .height(48.dp)
                                        .testTag("transcribe_send_to_image_button")
                                ) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Use Prompt", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                is TranscribeUiState.Error -> {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = SemanticError.copy(alpha = 0.14f)),
                        border = BorderStroke(1.dp, SemanticError),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transcribe_error_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = SemanticError)
                                Text(
                                    text = "Transcription Failed",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = state.message,
                                color = Color.LightGray,
                                style = MaterialTheme.typography.bodySmall
                            )
                            val retryBytes = lastRecordedBytes
                            if (retryBytes != null) {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.transcribeAudioClip(
                                            audioBytes = retryBytes,
                                            durationSeconds = lastDurationSeconds,
                                            modeHint = selectedMode.hint
                                        )
                                    },
                                    border = BorderStroke(1.dp, AccentCyan)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry Transcription", color = AccentCyan, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
