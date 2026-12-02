package ganesh.gfx.dalal.domain

import ganesh.gfx.dalal.domain.model.InstalledApp
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FuzzySearchTest {

    @Test
    fun `subsequence and acronym matches work`() {
        assertNotNull(FuzzySearch.score("ytm", "YouTube Music"))
        assertNotNull(FuzzySearch.score("gcal", "Google Calendar"))
        assertNotNull(FuzzySearch.score("whap", "WhatsApp"))
    }

    @Test
    fun `prefix match ranks higher than mid-word match`() {
        val prefix = FuzzySearch.score("chr", "Chrome")!!
        val mid = FuzzySearch.score("chr", "My Archiver")!!
        assertTrue(prefix > mid)
    }

    @Test
    fun `typo tolerance matches swapped or mistyped letters`() {
        assertNotNull(FuzzySearch.score("whtasapp", "WhatsApp"))
        assertNotNull(FuzzySearch.score("crome", "Chrome"))
        assertNull(FuzzySearch.score("zzzzz", "Chrome"))
    }

    @Test
    fun `scoreApp matches package name too`() {
        val app = InstalledApp(
            packageName = "com.whatsapp",
            appName = "Messaging",
            icon = null,
            activityName = ".Main",
            isEnabled = false,
            enabledState = 0
        )
        assertNotNull(FuzzySearch.scoreApp("whtsapp", app))
    }
}
