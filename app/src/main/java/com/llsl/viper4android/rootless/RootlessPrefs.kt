package com.llsl.viper4android.rootless

import android.content.Context
import androidx.core.content.edit

/** Small settings that only the rootless pipeline uses. Plain SharedPreferences: read from any thread. */
object RootlessPrefs {
    private const val FILE = "rootless_prefs"
    private const val KEY_BUFFER = "buffer_frames"

    val BUFFER_OPTIONS = listOf(512, 1024, 2048, 4096, 8192)
    const val DEFAULT_BUFFER = 2048

    private const val KEY_LAST_ENGINE = "last_engine"

    /** 0 = ViPER, 1 = JamesDSP: the screen the app opens on. */
    fun lastEngine(context: Context): Int =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt(KEY_LAST_ENGINE, 0)

    fun setLastEngine(
        context: Context,
        engine: Int,
    ) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putInt(KEY_LAST_ENGINE, engine) }
    }

    private const val KEY_CHAIN_ENABLED = "chain_enabled"
    private const val KEY_CHAIN_PACKAGE = "chain_package"

    /** Package of the stand-alone RootlessJamesDSP app, the default upstream. */
    const val DEFAULT_CHAIN_PACKAGE = "me.timschneeb.rootlessjamesdsp"

    /** When on, ViPER processes the output of another audio app (JamesDSP) instead of the original apps. */
    fun chainEnabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_CHAIN_ENABLED, false)

    fun setChainEnabled(
        context: Context,
        enabled: Boolean,
    ) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putBoolean(KEY_CHAIN_ENABLED, enabled) }
    }

    fun chainPackage(context: Context): String =
        context
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(KEY_CHAIN_PACKAGE, DEFAULT_CHAIN_PACKAGE)
            ?.trim()
            .orEmpty()
            .ifEmpty { DEFAULT_CHAIN_PACKAGE }

    fun setChainPackage(
        context: Context,
        pkg: String,
    ) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putString(KEY_CHAIN_PACKAGE, pkg.trim()) }
    }

    fun bufferFrames(context: Context): Int =
        context
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getInt(KEY_BUFFER, DEFAULT_BUFFER)
            .let { if (it in BUFFER_OPTIONS) it else DEFAULT_BUFFER }

    fun setBufferFrames(
        context: Context,
        frames: Int,
    ) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putInt(KEY_BUFFER, frames) }
    }
}
