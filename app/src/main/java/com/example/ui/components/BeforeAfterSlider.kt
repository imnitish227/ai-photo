package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

@Composable
fun BeforeAfterSlider(
    beforeBitmap: Bitmap,
    afterBitmap: Bitmap,
    modifier: Modifier = Modifier
) {
    var splitFraction by remember { mutableStateOf(0.5f) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(350.dp)
            .clip(MaterialTheme.shapes.large)
            .background(Color(0xFF1E293B))
    ) {
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
        
        // Background Grid representation for transparent alpha checkerboard
        CheckerboardPattern(modifier = Modifier.fillMaxSize())

        // Under layer: Original Before image
        Image(
            bitmap = beforeBitmap.asImageBitmap(),
            contentDescription = "Original Photo",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit
        )

        // Top layer: Enhanced/Segmented After image, clipped dynamically by splitFraction
        Image(
            bitmap = afterBitmap.asImageBitmap(),
            contentDescription = "Processed Photo",
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    drawContent()
                    // Clip drawing right side past fraction
                    val clipWidth = size.width * splitFraction
                    drawRect(
                        color = Color.Transparent,
                        topLeft = androidx.compose.ui.geometry.Offset(clipWidth, 0f),
                        size = androidx.compose.ui.geometry.Size(size.width - clipWidth, size.height),
                        blendMode = androidx.compose.ui.graphics.BlendMode.Clear
                    )
                },
            contentScale = ContentScale.Fit
        )

        // Draggable vertical divider & center handles
        val currentSplitX = splitFraction * maxWidth.value
        
        // Vertical divider line
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(2.dp)
                .offset(x = currentSplitX.dp)
                .background(Color.White)
        )

        // Center circular handle
        Box(
            modifier = Modifier
                .size(40.dp)
                .align(Alignment.CenterStart)
                .offset(x = (currentSplitX - 20).dp) // Center centered overlay
                .background(Color.White, CircleShape)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val deltaFraction = dragAmount.x / widthPx
                        splitFraction = (splitFraction + deltaFraction).coerceIn(0f, 1f)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ChevronLeft,
                    contentDescription = null,
                    tint = Color.DarkGray,
                    modifier = Modifier.size(16.dp)
                )
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = Color.DarkGray,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun CheckerboardPattern(modifier: Modifier = Modifier) {
    // Canvas background checkerboard for transparency preview
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val squareSize = 16.dp.toPx()
        val numHorizontal = (size.width / squareSize).toInt() + 1
        val numVertical = (size.height / squareSize).toInt() + 1
        
        for (y in 0 until numVertical) {
            for (x in 0 until numHorizontal) {
                if ((x + y) % 2 == 0) {
                    drawRect(
                        color = Color(0xFF334155),
                        topLeft = androidx.compose.ui.geometry.Offset(x * squareSize, y * squareSize),
                        size = androidx.compose.ui.geometry.Size(squareSize, squareSize)
                    )
                } else {
                    drawRect(
                        color = Color(0xFF1E293B),
                        topLeft = androidx.compose.ui.geometry.Offset(x * squareSize, y * squareSize),
                        size = androidx.compose.ui.geometry.Size(squareSize, squareSize)
                    )
                }
            }
        }
    }
}
