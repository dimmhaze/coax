package app.daze.night.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object LocalFollows {
    private const val PREFS = "daze_local_follows"
    private const val KEY = "ids"
    private const val KEY_OVERRIDES = "overrides"
    private var appContext: Context? = null
    private val _ids = MutableStateFlow<Set<String>>(emptySet())
    val ids: StateFlow<Set<String>> = _ids
    private val _overrides = MutableStateFlow<Set<String>>(emptySet())
    val overrides: StateFlow<Set<String>> = _overrides

    fun init(context: Context) {
        appContext = context.applicationContext
        _ids.value = prefs()?.getStringSet(KEY, emptySet()).orEmpty().toSet()
        _overrides.value = prefs()?.getStringSet(KEY_OVERRIDES, emptySet()).orEmpty().toSet()
    }

    fun toggle(browseId: String) {
        set(browseId, browseId !in _ids.value, rememberChoice = true)
    }

    fun seed(browseId: String, followed: Boolean) {
        if (browseId in _overrides.value) return
        set(browseId, followed, rememberChoice = false)
    }

    private fun set(browseId: String, followed: Boolean, rememberChoice: Boolean) {
        val next = if (followed) _ids.value + browseId else _ids.value - browseId
        _ids.value = next
        val overrides = if (rememberChoice) _overrides.value + browseId else _overrides.value
        _overrides.value = overrides
        prefs()?.edit()
            ?.putStringSet(KEY, next)
            ?.putStringSet(KEY_OVERRIDES, overrides)
            ?.apply()
    }

    private fun prefs() = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
