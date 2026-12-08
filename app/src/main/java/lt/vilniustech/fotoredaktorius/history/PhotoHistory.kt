package lt.vilniustech.fotoredaktorius.history

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/*
 * ============================================================================
 *  PhotoHistory.kt – NUOTRAUKŲ ISTORIJA (papildomas balas)
 * ============================================================================
 *  Pačios nuotraukos yra galerijoje (MediaStore). Čia saugome tik NUORODAS į
 *  jas (Uri), laiką ir ar nuotrauka pažymėta kaip patikusi (★).
 *  Saugoma SharedPreferences, JSON tekstu – išlieka paleidus iš naujo.
 * ============================================================================
 */

/** Vienas istorijos įrašas. */
data class HistoryItem(val uri: String, val time: Long, val favorite: Boolean = false)

class PhotoHistoryStore(context: Context) {
    private val prefs = context.getSharedPreferences("istorija", Context.MODE_PRIVATE)

    /** Nuskaito visą istoriją (naujausios – pirmos). */
    fun load(): List<HistoryItem> {
        val json = prefs.getString("items", null) ?: return emptyList()
        val array = JSONArray(json)
        return List(array.length()) { i ->
            val o = array.getJSONObject(i)
            HistoryItem(o.getString("uri"), o.getLong("time"), o.optBoolean("favorite"))
        }
    }

    /** Įrašo visą istoriją. */
    fun save(items: List<HistoryItem>) {
        val array = JSONArray()
        items.forEach {
            array.put(JSONObject().put("uri", it.uri).put("time", it.time).put("favorite", it.favorite))
        }
        prefs.edit().putString("items", array.toString()).apply()
    }
}
