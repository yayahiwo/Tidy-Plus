package com.slavabarkov.tidy.ocr

import android.graphics.Bitmap
import java.io.Closeable

/** Extracts text locally from a bitmap. Implementations are used sequentially. */
interface OcrEngine : Closeable {
    fun recognize(bitmap: Bitmap): String
}
