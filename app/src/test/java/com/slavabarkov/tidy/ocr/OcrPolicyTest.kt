package com.slavabarkov.tidy.ocr

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrPolicyTest {
    @Test
    fun indexesScreenshotBucketsCaseInsensitively() {
        assertTrue(OcrPolicy.shouldIndex("Screenshots", "IMG_1.png"))
        assertTrue(OcrPolicy.shouldIndex("My SCREENSHOT Archive", null))
    }

    @Test
    fun indexesDownloadsAndScreenshotFileNames() {
        assertTrue(OcrPolicy.shouldIndex("Download", "post.jpg"))
        assertTrue(OcrPolicy.shouldIndex("Camera", "Screenshot_2026.png"))
        assertTrue(OcrPolicy.shouldIndex("Pictures", "post.jpg", "Pictures/Screenshots/"))
        assertTrue(OcrPolicy.shouldIndex(null, "post.jpg", "/storage/emulated/0/Download/post.jpg"))
    }

    @Test
    fun leavesOrdinaryCameraPhotosOnVisualOnlyPath() {
        assertFalse(OcrPolicy.shouldIndex("Camera", "IMG_1234.jpg"))
        assertFalse(OcrPolicy.shouldIndex(null, null))
    }
}
