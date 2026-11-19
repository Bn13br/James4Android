package com.llsl.viper4android.rootless

import android.content.Context
import androidx.core.content.edit

/** Small settings that only the rootless pipeline uses. Plain SharedPreferences: read from any thread. */
object RootlessPrefs {
    private const val FILE = "rootless_prefs"
    private const val KEY_BUFFER = "buffer_frames"

    val BUFFER_OPTIONS = listOf(512, 1024, 2048, 4096, 8192)
    const val DEFAULT_BUFFER = 2048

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
