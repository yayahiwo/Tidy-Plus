package com.slavabarkov.tidy.ocr

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.io.FileOutputStream

/**
 * Fully offline OCR backed by Tesseract. Only English and the system-locale model selected for
 * this indexing run are copied from the APK and loaded into the native engine.
 */
class TesseractOcrEngine(
    context: Context,
    private val languageConfig: OcrLanguageConfig = OcrLanguageResolver.forSystemLocale(),
) : OcrEngine {
    private val tessBaseApi = TessBaseAPI()

    init {
        try {
            synchronized(MODEL_INSTALL_LOCK) {
                val dataDirectoryName =
                    "tesseract-v${OcrLanguageConfig.MODEL_BUNDLE_VERSION}"
                context.filesDir.listFiles()?.forEach { file ->
                    val isObsoleteModelDirectory = file.isDirectory &&
                        (file.name == "tesseract" || file.name.startsWith("tesseract-v")) &&
                        file.name != dataDirectoryName
                    if (isObsoleteModelDirectory) file.deleteRecursively()
                }
                val dataDirectory = File(context.filesDir, dataDirectoryName)
                val tessDataDirectory = File(dataDirectory, "tessdata")
                check(tessDataDirectory.exists() || tessDataDirectory.mkdirs()) {
                    "Unable to create the private Tesseract data directory"
                }

                val selectedFiles = languageConfig.modelCodes
                    .mapTo(hashSetOf()) { "$it.traineddata" }
                tessDataDirectory.listFiles()?.forEach { file ->
                    if (file.name.endsWith(".traineddata") && file.name !in selectedFiles) {
                        file.delete()
                    }
                }
                languageConfig.modelCodes.forEach { modelCode ->
                    installModel(context, tessDataDirectory, modelCode)
                }

                check(
                    tessBaseApi.init(
                        dataDirectory.absolutePath,
                        languageConfig.tesseractLanguage,
                        TessBaseAPI.OEM_LSTM_ONLY,
                    )
                ) {
                    "Unable to initialize local OCR for ${languageConfig.tesseractLanguage}"
                }
                tessBaseApi.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
            }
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

    private fun installModel(context: Context, tessDataDirectory: File, modelCode: String) {
        val fileName = "$modelCode.traineddata"
        val trainedData = File(tessDataDirectory, fileName)
        if (trainedData.exists() && trainedData.length() > 0L) return
        if (trainedData.exists()) check(trainedData.delete()) {
            "Unable to replace invalid OCR model $fileName"
        }

        val temporaryFile = File(tessDataDirectory, "$fileName.tmp")
        context.assets.open(fileName).use { input ->
            FileOutputStream(temporaryFile).use { output -> input.copyTo(output) }
        }
        check(temporaryFile.renameTo(trainedData)) {
            temporaryFile.delete()
            "Unable to install bundled OCR model $fileName"
        }
    }

    private companion object {
        private val MODEL_INSTALL_LOCK = Any()
    }
}
