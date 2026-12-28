package com.example.util

import androidx.compose.ui.graphics.ImageBitmap

/** [text] as a black and white QR picture with a white edge. */
expect fun qrPicture(text: String): ImageBitmap
