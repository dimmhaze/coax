package app.daze.night.data

import android.content.Context
import android.content.SharedPreferences
import app.daze.night.data.model.BrowseType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class OfflineLibraryItem(
    val browseId: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String?,
    val type: BrowseType,
    val saved: Boolean,
)

object OfflineLibraryItems {
    private const val PREFS = "coax_offline_library"
    private const val KEY_ITEMS = "items"

    private var prefs: SharedPreferences? = null
    private val _items = MutableStateFlow<Map<String, OfflineLibraryItem>>(emptyMap())
    val items: StateFlow<Map<String, OfflineLibraryItem>> = _items.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _items.value = load()
    }

    fun get(browseId: String): OfflineLibraryItem? = _items.value[browseId]

    fun set(item: OfflineLibraryItem) {
        val next = _items.value + (item.browseId to item)
        _items.value = next
        persist(next)
    }

    private fun load(): Map<String, OfflineLibraryItem> {
        val raw = prefs?.getString(KEY_ITEMS, null) ?: return emptyMap()
        return runCatching {
            val array = JSONArray(raw)
            buildMap {
                for (index in 0 until array.length()) {
                    val row = array.getJSONObject(index)
                    val id = row.optString("browseId").takeIf(String::isNotBlank) ?: continue
                    val type = runCatching { BrowseType.valueOf(row.optString("type")) }
                        .getOrDefault(BrowseType.OTHER)
                    put(
                        id,
                        OfflineLibraryItem(
                            browseId = id,
                            title = row.optString("title"),
                            subtitle = row.optString("subtitle"),
                            thumbnailUrl = row.optString("thumbnailUrl").takeIf { it.isNotBlank() && it != "null" },
                            type = type,
                            saved = row.optBoolean("saved"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun persist(items: Map<String, OfflineLibraryItem>) {
        val array = JSONArray()
        items.values.forEach { item ->
            array.put(
                JSONObject()
                    .put("browseId", item.browseId)
                    .put("title", item.title)
                    .put("subtitle", item.subtitle)
                    .put("thumbnailUrl", item.thumbnailUrl)
                    .put("type", item.type.name)
                    .put("saved", item.saved),
            )
        }
        prefs?.edit()?.putString(KEY_ITEMS, array.toString())?.apply()
    }
}
