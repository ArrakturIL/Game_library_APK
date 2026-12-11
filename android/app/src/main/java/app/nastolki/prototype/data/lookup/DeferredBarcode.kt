package app.nastolki.prototype.data.lookup

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal data class DeferredBarcode(val code: String, val title: String?, val at: Long)

/** Uncertain/failed batch results are local to the phone and never saved as games automatically. */
internal class DeferredBarcodeStore(context: Context) {
    private val preferences = context.getSharedPreferences("lookup_deferred_barcodes", Context.MODE_PRIVATE)

    fun read(): List<DeferredBarcode> = runCatching {
        val list = JSONArray(preferences.getString("pending", "[]"))
        (0 until list.length()).mapNotNull { n ->
            val item = list.optJSONObject(n) ?: return@mapNotNull null
            val code = canonicalLookupBarcode(item.optString("code")) ?: return@mapNotNull null
            DeferredBarcode(code, (item.opt("title") as? String)?.take(240), item.optLong("at"))
        }
    }.getOrDefault(emptyList())

    fun defer(code: String, title: String?, at: Long): List<DeferredBarcode> =
        write((listOf(DeferredBarcode(code, title?.take(240), at)) + read().filterNot { it.code == code }).take(200))

    fun remove(code: String): List<DeferredBarcode> = write(read().filterNot { it.code == code })

    private fun write(list: List<DeferredBarcode>): List<DeferredBarcode> {
        val value = JSONArray(list.map { JSONObject().put("code", it.code).put("title", it.title).put("at", it.at) })
        preferences.edit().putString("pending", value.toString()).apply()
        return list
    }
}
