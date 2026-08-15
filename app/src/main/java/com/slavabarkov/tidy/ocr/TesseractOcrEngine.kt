package com.slavabarkov.tidy.ocr

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.io.FileOutputStream

/**
 * Fully offline English OCR backed by Tesseract. The trained model is copied from the APK to
 * app-private storage because the native API requires an ordinary filesystem path.
 */
class TesseractOcrEngine(context: Context) : OcrEngine {
    private val tessBaseApi = TessBaseAPI()

    init {
        try {
            val dataDirectory = File(context.filesDir, DATA_DIRECTORY)
            val tessDataDirectory = File(dataDirectory, "tessdata")
            check(tessDataDirectory.exists() || tessDataDirectory.mkdirs()) {
                "Unable to create the private Tesseract data directory"
            }

            val trainedData = File(tessDataDirectory, TRAINED_DATA_FILE)
            if (!trainedData.exists() || trainedData.length() == 0L) {
                val temporaryFile = File(tessDataDirectory, "$TRAINED_DATA_FILE.tmp")
                context.assets.open(TRAINED_DATA_FILE).use { input ->
                    FileOutputStream(temporaryFile).use { output -> input.copyTo(output) }
                }
                check(temporaryFile.renameTo(trainedData)) {
                    temporaryFile.delete()
                    "Unable to install the bundled Tesseract language data"
                }
            }

            check(
                tessBaseApi.init(dataDirectory.absolutePath, LANGUAGE, TessBaseAPI.OEM_LSTM_ONLY)
            ) {
                "Unable to initialize the local OCR engine"
            }
            tessBaseApi.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
        } catch (error: Throwable) {
            tessBaseApi.recycle()
            throw error
        }
    }

    override fun recognize(bitmap: Bitmap): String {
        tessBaseApi.setImage(bitmap)
        return try {
            tessBaseApi.getUTF8Text().orEmpty().trim()
        } finally {
            tessBaseApi.clear()
        }
    }

    override fun close() {
        tessBaseApi.recycle()
    }

    private companion object {
        const val DATA_DIRECTORY = "tesseract"
        const val TRAINED_DATA_FILE = "eng.traineddata"
        const val LANGUAGE = "eng"
    }
}
