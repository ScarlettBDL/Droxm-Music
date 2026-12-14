package com.droxm.musica.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Lo último que se abrió desde la búsqueda (temas, artistas, álbumes…), de más nuevo a más viejo. */
class SearchHistory(context: Context) {
    private val prefs = context.getSharedPreferences("search", Context.MODE_PRIVATE)

    fun load(): List<CatalogItem> = runCatching {
        val array = JSONArray(prefs.getString("items", "[]"))
        List(array.length()) { i ->
            val o = array.getJSONObject(i)
            fun text(key: String) = o.optString(key).ifEmpty { null }
            CatalogItem(
                ItemKind.valueOf(o.getString("kind")), o.getString("title"), o.optString("subtitle"),
                text("art"), text("videoId"), text("browseId"), text("params"), text("album"),
            )
        }
    }.getOrDefault(emptyList())

    fun save(items: List<CatalogItem>) {
        val array = JSONArray()
        items.forEach {
            array.put(
                JSONObject().put("kind", it.kind.name).put("title", it.title).put("subtitle", it.subtitle)
                    .putOpt("art", it.artworkUrl).putOpt("videoId", it.videoId)
                    .putOpt("browseId", it.browseId).putOpt("params", it.params).putOpt("album", it.album),
            )
        }
        // "recent" era la lista vieja de textos buscados: ya no se usa.
        prefs.edit().putString("items", array.toString()).remove("recent").apply()
    }
}
