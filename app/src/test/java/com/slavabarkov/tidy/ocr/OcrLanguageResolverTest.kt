package com.slavabarkov.tidy.ocr

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrLanguageResolverTest {
    @Test
    fun mapsSupportedAndroidLanguagesToBundledModels() {
        val expected = mapOf(
            "en" to "eng",
            "es" to "spa",
            "fr" to "fra",
            "de" to "deu",
            "pt" to "por",
            "it" to "ita",
            "nl" to "nld",
            "pl" to "pol",
            "tr" to "tur",
            "ru" to "rus",
            "uk" to "ukr",
            "ar" to "ara",
            "fa" to "fas",
            "ur" to "urd",
            "he" to "heb",
            "hi" to "hin",
            "bn" to "ben",
            "mr" to "mar",
            "ta" to "tam",
            "te" to "tel",
            "gu" to "guj",
            "id" to "ind",
            "vi" to "vie",
            "th" to "tha",
            "ja" to "jpn",
            "ko" to "kor",
            "fil" to "fil",
            "ms" to "msa",
            "my" to "mya",
            "sw" to "swa",
        )

        expected.forEach { (androidLanguage, model) ->
            assertEquals(
                model,
                OcrLanguageResolver.forLocale(Locale(androidLanguage)).regionalModel,
            )
        }
    }

    @Test
    fun selectsTraditionalChineseByScriptOrRegion() {
        val traditionalScript = Locale.Builder()
            .setLanguage("zh")
            .setScript("Hant")
            .build()
        val simplifiedScriptInTaiwan = Locale.Builder()
            .setLanguage("zh")
            .setScript("Hans")
            .setRegion("TW")
            .build()

        assertEquals("chi_tra", OcrLanguageResolver.forLocale(traditionalScript).regionalModel)
        assertEquals(
            "chi_sim",
            OcrLanguageResolver.forLocale(simplifiedScriptInTaiwan).regionalModel,
        )
        assertEquals("chi_tra", OcrLanguageResolver.forLocale(Locale("zh", "TW")).regionalModel)
        assertEquals("chi_tra", OcrLanguageResolver.forLocale(Locale("zh", "HK")).regionalModel)
        assertEquals("chi_sim", OcrLanguageResolver.forLocale(Locale("zh", "CN")).regionalModel)
    }

    @Test
    fun loadsEnglishPlusAtMostOneRegionalModel() {
        val spanish = OcrLanguageResolver.forLocale(Locale("es"))
        assertEquals(listOf("eng", "spa"), spanish.modelCodes)
        assertEquals("eng+spa", spanish.tesseractLanguage)
        assertTrue(spanish.cacheKey.endsWith(":eng+spa"))

        val english = OcrLanguageResolver.forLocale(Locale.ENGLISH)
        assertEquals(listOf("eng"), english.modelCodes)

        val unsupported = OcrLanguageResolver.forLocale(Locale("eo"))
        assertEquals(listOf("eng"), unsupported.modelCodes)
    }
}
