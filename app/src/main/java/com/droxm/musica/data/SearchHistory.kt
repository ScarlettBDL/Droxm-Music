package com.droxm.musica.data

import android.content.Context
import org.json.JSONArray

/** Las últimas búsquedas, de la más nueva a la más vieja. */
class SearchHistory(context: Context) {
    private val prefs = context.getSharedPreferences("search", Context.MODE_PRIVATE)

    fun load(): List<String> = runCatching {
        val array = JSONArray(prefs.getString("recent", "[]"))
        List(array.length()) { array.getString(it) }
    }.getOrDefault(emptyList())

    fun save(queries: List<String>) {
        prefs.edit().putString("recent", JSONArray(queries).toString()).apply()
    }
}
