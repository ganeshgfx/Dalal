package ganesh.gfx.dalal

import ganesh.gfx.dalal.domain.model.AutoOpenFileRule
import ganesh.gfx.dalal.domain.model.FileMatchType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoOpenFileRuleTest {

    @Test
    fun extensionRuleMatchesCaseInsensitiveAndWithDot() {
        val rule = AutoOpenFileRule(".PDF", FileMatchType.EXTENSION, "com.example.pdf")
        assertTrue(rule.matches(extension = "pdf", mimeType = "application/pdf"))
        assertTrue(rule.matches(extension = "PDF", mimeType = null))
        assertFalse(rule.matches(extension = "txt", mimeType = "text/plain"))
    }

    @Test
    fun mimeRuleMatchesExactAndWildcard() {
        val exact = AutoOpenFileRule("image/png", FileMatchType.MIME_TYPE, "com.example.png")
        val wildcard = AutoOpenFileRule("image/*", FileMatchType.MIME_TYPE, "com.example.gallery")
        val catchAll = AutoOpenFileRule("*/*", FileMatchType.MIME_TYPE, "com.example.any")

        assertTrue(exact.matches(extension = "png", mimeType = "image/png"))
        assertFalse(exact.matches(extension = "jpg", mimeType = "image/jpeg"))

        assertTrue(wildcard.matches(extension = "jpg", mimeType = "image/jpeg"))
        assertFalse(wildcard.matches(extension = "mp4", mimeType = "video/mp4"))

        assertTrue(catchAll.matches(extension = "bin", mimeType = "application/octet-stream"))
    }

    @Test
    fun findBestMatchPrefersExtensionOverExactMimeOverWildcardMime() {
        val wildcard = AutoOpenFileRule("image/*", FileMatchType.MIME_TYPE, "com.example.gallery")
        val exactMime = AutoOpenFileRule("image/png", FileMatchType.MIME_TYPE, "com.example.png")
        val ext = AutoOpenFileRule("png", FileMatchType.EXTENSION, "com.example.editor")

        assertEquals(
            ext,
            AutoOpenFileRule.findBestMatch("png", "image/png", listOf(wildcard, exactMime, ext))
        )
        assertEquals(
            exactMime,
            AutoOpenFileRule.findBestMatch("png", "image/png", listOf(wildcard, exactMime))
        )
        assertEquals(
            wildcard,
            AutoOpenFileRule.findBestMatch("jpg", "image/jpeg", listOf(wildcard, exactMime, ext))
        )
        assertNull(
            AutoOpenFileRule.findBestMatch("mp3", "audio/mpeg", listOf(wildcard, exactMime, ext))
        )
    }
}
