package com.llsl.viper4android.rootless

import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing
import com.llsl.viper4android.utils.FileLogger
import java.util.concurrent.ConcurrentHashMap

/**
 * Silences an app's original output so only the processed copy (played by the capture
 * service) is heard. Same technique as RootlessJamesDSP: a max-priority DynamicsProcessing
 * effect with -200 dB input gain on the app's audio session. Playback capture taps the
 * stream before session effects, so the capture still receives full-level audio.
 */
class SessionMuter(
    private val onSessionLost: (sid: Int) -> Unit,
) {
    private val effects = ConcurrentHashMap<Int, AudioEffect>()

    fun isMuted(sid: Int) = effects.containsKey(sid)

    fun mute(sid: Int): Boolean {
        if (effects.containsKey(sid)) return true
        return try {
            val fx = DynamicsProcessing(Int.MAX_VALUE, sid, null)
            fx.setInputGainAllChannelsTo(MUTE_DB)
            fx.enabled = true

            fx.setEnableStatusListener { effect, enabled ->
                if (!enabled) reassert(sid, effect)
            }
            fx.setControlStatusListener { effect, granted ->
                if (granted) reassert(sid, effect) else lost(sid)
            }
            effects[sid] = fx
            FileLogger.d("SessionMuter", "Muted session $sid")
            true
        } catch (e: Exception) {
            FileLogger.e("SessionMuter", "Cannot mute session $sid", e)
            false
        }
    }

    /** Release effects for sessions that are no longer playing. */
    fun retain(active: Set<Int>) {
        for (sid in effects.keys.toList()) {
            if (sid !in active) release(sid)
        }
    }

    fun release(sid: Int) {
        effects.remove(sid)?.let {
            runCatching { it.enabled = false }
            runCatching { it.release() }
        }
    }

    fun releaseAll() {
        effects.keys.toList().forEach { release(it) }
    }

    private fun reassert(
        sid: Int,
        effect: AudioEffect,
    ) {
        try {
            (effect as? DynamicsProcessing)?.setInputGainAllChannelsTo(MUTE_DB)
            effect.enabled = true
        } catch (e: Exception) {
            // Another app took full control of the effect.
            lost(sid)
        }
    }

    private fun lost(sid: Int) {
        release(sid)
        onSessionLost(sid)
    }

    private companion object {
        const val MUTE_DB = -200f
    }
}
