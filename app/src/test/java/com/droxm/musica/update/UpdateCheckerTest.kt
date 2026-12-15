package com.droxm.musica.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    @Test
    fun comparesVersions() {
        assertTrue(UpdateChecker.isNewer("1.0.1", "1.0"))
        assertTrue(UpdateChecker.isNewer("v1.1", "1.0.9"))
        assertTrue(UpdateChecker.isNewer("2.0", "1.9.9"))
        assertTrue(UpdateChecker.isNewer("1.10", "1.9"))
        assertFalse(UpdateChecker.isNewer("1.0", "1.0.0"))
        assertFalse(UpdateChecker.isNewer("0.40", "1.0"))
        assertFalse(UpdateChecker.isNewer("nada", "1.0"))
    }

    @Test
    fun readsARelease() {
        val json = """{"tag_name":"v1.2","html_url":"https://github.com/x/y/releases/tag/v1.2",
            "body":"## Novedades\r\n- **Widgets** nuevos\r\n- Arreglos","assets":[
            {"name":"notas.txt","browser_download_url":"https://x/notas.txt"},
            {"name":"app-release.apk","browser_download_url":"https://x/app-release.apk"}]}"""
        val release = UpdateChecker.parseRelease(json)!!
        assertEquals("1.2", release.version)
        assertEquals("https://x/app-release.apk", release.apkUrl)
        assertEquals("Novedades\n• Widgets nuevos\n• Arreglos", release.notes)
    }

    @Test
    fun releaseWithoutApkFallsBackToThePage() {
        val release = UpdateChecker.parseRelease("""{"tag_name":"1.3","html_url":"https://p","body":""}""")!!
        assertNull(release.apkUrl)
        assertEquals("https://p", release.pageUrl)
        assertNull(UpdateChecker.parseRelease("no es json"))
    }
}
