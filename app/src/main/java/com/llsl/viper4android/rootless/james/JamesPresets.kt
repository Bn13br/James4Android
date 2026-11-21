package com.llsl.viper4android.rootless.james

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Named JamesDSP presets (the whole effect configuration), stored as JSON in SharedPreferences. */
object JamesPresets {
    private const val FILE = "james_presets"

    private val _names = MutableStateFlow<List<String>>(emptyList())
    val names: StateFlow<List<String>> = _names

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun refresh(context: Context) {
        _names.value = prefs(context).all.keys.sortedBy { it.lowercase() }
    }

    fun save(
        context: Context,
        name: String,
        settings: JamesSettings,
    ) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        prefs(context).edit { putString(clean, settings.toJson()) }
        refresh(context)
    }

    fun delete(
        context: Context,
        name: String,
    ) {
        prefs(context).edit { remove(name) }
        refresh(context)
    }

    /** Applies a preset. The on/off switch, chain order and the loaded impulse-response file stay as they are. */
    fun apply(
        context: Context,
        name: String,
    ): Boolean {
        val text = prefs(context).getString(name, null) ?: return false
        val loaded = JamesSettings.fromJson(text)
        JamesStore.update {
            loaded.copy(
                enabled = it.enabled,
                order = it.order,
                convEnabled = it.convEnabled,
                convName = it.convName,
            )
        }
        return true
    }
}
