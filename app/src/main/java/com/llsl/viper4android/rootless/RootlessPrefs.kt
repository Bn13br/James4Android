package com.llsl.viper4android.rootless

import android.content.Context
import androidx.core.content.edit

/** Small settings that only the rootless pipeline uses. Plain SharedPreferences: read from any thread. */
object RootlessPrefs {
    private const val FILE = "rootless_prefs"
    private const val KEY_BUFFER = "buffer_frames"

    val BUFFER_OPTIONS = listOf(512, 1024, 2048, 4096, 8192)
    const val DEFAULT_BUFFER = 2048

    private const val KEY_RATE = "processing_rate"

    /** 0 = automatic (the device's native mixer rate); otherwise the internal processing rate in Hz. */
    val RATE_OPTIONS = listOf(0, 44100, 48000, 96000, 192000)

    fun processingRate(context: Context): Int =
        context
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getInt(KEY_RATE, 0)
            .let { if (it in RATE_OPTIONS) it else 0 }

    fun setProcessingRate(
        context: Context,
        rate: Int,
    ) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putInt(KEY_RATE, rate) }
    }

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

    private const val KEY_AUTOEQ_URL = "autoeq_url"

    /** Address of the AutoEQ web service used by the JamesDSP Graphic EQ search. */
    fun autoEqUrl(context: Context): String =
        context
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(KEY_AUTOEQ_URL, null)
            ?.takeIf { it.isNotBlank() }
            .let { com.llsl.viper4android.rootless.james.AutoEqClient.normalize(it.orEmpty()) }

    fun setAutoEqUrl(
        context: Context,
        url: String,
    ) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putString(KEY_AUTOEQ_URL, url.trim()) }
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
