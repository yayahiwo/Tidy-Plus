package com.slavabarkov.tidy.ocr

import java.util.Locale

/** The bundled Tesseract models to load for one indexing run. */
data class OcrLanguageConfig(
    val regionalModel: String?,
) {
    val modelCodes: List<String> =
        if (regionalModel == null || regionalModel == ENGLISH_MODEL) {
            listOf(ENGLISH_MODEL)
        } else {
            listOf(ENGLISH_MODEL, regionalModel)
        }

    val tesseractLanguage: String = modelCodes.joinToString("+")
    val cacheKey: String = "${MODEL_BUNDLE_VERSION}:$tesseractLanguage"

    companion object {
        const val ENGLISH_MODEL = "eng"
        const val MODEL_BUNDLE_VERSION = 1
    }
}

/** Selects at most one regional model from Android's primary system locale. */
object OcrLanguageResolver {
    fun forSystemLocale(): OcrLanguageConfig = forLocale(Locale.getDefault())

    fun forLocale(locale: Locale): OcrLanguageConfig {
        val language = locale.language.lowercase(Locale.ROOT)
        val model = when (language) {
            "en" -> "eng"
            "es" -> "spa"
            "fr" -> "fra"
            "de" -> "deu"
            "pt" -> "por"
            "it" -> "ita"
            "nl" -> "nld"
            "pl" -> "pol"
            "tr" -> "tur"
            "ru" -> "rus"
            "uk" -> "ukr"
            "ar" -> "ara"
            "fa", "per" -> "fas"
            "ur" -> "urd"
            "he", "iw" -> "heb"
            "hi" -> "hin"
            "bn" -> "ben"
            "mr" -> "mar"
            "ta" -> "tam"
            "te" -> "tel"
            "gu" -> "guj"
            "id", "in" -> "ind"
            "vi" -> "vie"
            "th" -> "tha"
            "zh" -> chineseModel(locale)
            "ja" -> "jpn"
            "ko" -> "kor"
            "fil", "tl" -> "fil"
            "ms" -> "msa"
            "my" -> "mya"
            "sw" -> "swa"
            else -> null
        }
        return OcrLanguageConfig(model)
    }

    private fun chineseModel(locale: Locale): String {
        val script = locale.script.lowercase(Locale.ROOT)
        val country = locale.country.uppercase(Locale.ROOT)
        return when {
            script == "hans" -> "chi_sim"
            script == "hant" -> "chi_tra"
            country in TRADITIONAL_CHINESE_REGIONS -> "chi_tra"
            else -> "chi_sim"
        }
    }

    private val TRADITIONAL_CHINESE_REGIONS = setOf("TW", "HK", "MO")
}
