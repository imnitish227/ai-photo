package com.example.features.enhancer

import android.content.Context
import android.graphics.Bitmap

interface PhotoEnhancer {
    suspend fun enhanceImage(context: Context, input: Bitmap, level: String): Bitmap
}
