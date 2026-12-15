package com.droxm.musica.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Las playlists y álbumes online que se abrieron últimamente; el widget las ofrece para elegir. */
object RecentLists {
    /** [key] es la clave de la página (ver `pageKey`). */
    data class Entry(val key: String, val title: String, val artwork: String, val subtitle: String)

    private const val MAX = 12

    private fun prefs(context: Context) = context.getSharedPreferences("recent_lists", Context.MODE_PRIVATE)

    fun load(context: Context): List<Entry> = runCatching {
        val array = JSONArray(prefs(context).getString("lists", "[]"))
        List(array.length()) { i ->
            val o = array.getJSONObject(i)
            Entry(o.getString("key"), o.getString("title"), o.optString("art"), o.optString("subtitle"))
        }
    }.getOrDefault(emptyList())

    fun record(context: Context, entry: Entry) {
        if (entry.title.isBlank()) return
        val array = JSONArray()
        (listOf(entry) + load(context).filter { it.key != entry.key }).take(MAX).forEach {
            array.put(
                JSONObject().put("key", it.key).put("title", it.title).put("art", it.artwork).put("subtitle", it.subtitle)
            )
        }
        prefs(context).edit().putString("lists", array.toString()).apply()
    }
}
