package com.droxm.musica.data

import com.droxm.musica.i18n.I18n
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class CatalogParserTest {
    @Before
    fun spanish() = I18n.choose("es")

    private fun run(text: String, pageType: String? = null) = JSONObject().put("text", text).apply {
        if (pageType != null) put(
            "navigationEndpoint",
            JSONObject(
                """{"browseEndpoint":{"browseEndpointContextSupportedConfigs":""" +
                    """{"browseEndpointContextMusicConfig":{"pageType":"$pageType"}}}}""",
            ),
        )
    }.toString()

    private fun row(id: String): String {
        fun column(vararg runs: String) =
            """{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[${runs.joinToString(",")}]}}}"""
        val info = column(
            run("Artista", "MUSIC_PAGE_TYPE_ARTIST"), run(" • "),
            run("Disco", "MUSIC_PAGE_TYPE_ALBUM"), run(" • "), run("3:45"),
        )
        return """{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"$id"},""" +
            """"flexColumns":[${column(run("Tema"))},$info]}}"""
    }

    private val more =
        """{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"T2"}}}}"""

    @Test
    fun subtitleKeepsArtistAndDurationOnly() {
        val response = JSONObject(
            """{"onResponseReceivedActions":[{"appendContinuationItemsAction":""" +
                """{"continuationItems":[${row("a")},$more]}}]}""",
        )
        val (tracks, next) = CatalogParser.moreTracks(response)
        assertEquals("Artista • 3:45", tracks.single().subtitle)
        assertEquals("Disco", tracks.single().album)
        assertEquals("T2", next)
    }

    @Test
    fun oldContinuationShapeEndsWithoutToken() {
        val response = JSONObject(
            """{"continuationContents":{"musicPlaylistShelfContinuation":{"contents":[${row("b")}]}}}""",
        )
        val (tracks, next) = CatalogParser.moreTracks(response)
        assertEquals("b", tracks.single().videoId)
        assertEquals(null, next)
    }

    @Test
    fun playlistDetailIsShortened() {
        assertEquals(
            "Playlist • 5 k vistas • 517 Pistas • 33hs",
            CatalogParser.shortDetail("Lista de reproducción • 2026 • 5 K Visualizaciones • 517 Pistas • 33 horas"),
        )
        assertEquals("Álbum • 2019 • 12 canciones • 45 min", CatalogParser.shortDetail("Álbum • 2019 • 12 canciones • 45 minutos"))
    }
}
