package com.slavabarkov.tidy.ocr

import java.util.Locale

/**
 * Limits the first OCR pass to folders that commonly contain text-heavy saved media.
 * OCR is expensive on a large gallery, so photos outside Screenshots and Downloads retain
 * visual search only for now. This policy is intentionally isolated so it can become a setting.
 */
object OcrPolicy {
    fun shouldIndex(
        bucketName: String?,
        displayName: String?,
        relativeOrDataPath: String? = null,
    ): Boolean {
        val bucket = bucketName.orEmpty().lowercase(Locale.ROOT)
        val name = displayName.orEmpty().lowercase(Locale.ROOT)
        val path = relativeOrDataPath.orEmpty().lowercase(Locale.ROOT)
        return bucket.contains("screenshot") ||
            bucket == "download" ||
            bucket == "downloads" ||
            name.contains("screenshot") ||
            path.contains("/screenshots/") ||
            path.startsWith("screenshots/") ||
            path.contains("/download/") ||
            path.startsWith("download/") ||
            path.startsWith("downloads/")
    }
}
