package com.llsl.viper4android.rootless.james

import com.llsl.viper4android.utils.FileLogger

/**
 * JNI bridge to the in-process libjamesdsp engine (same C library RootlessJamesDSP uses).
 * Method names must match app/src/main/cpp/james_jni.cpp. Both engines live in libviperlocal.so.
 */
object JamesNative {
    init {
        System.loadLibrary("viperlocal")
    }

    external fun nCreate(): Long

    external fun nDestroy(handle: Long)

    external fun nSetSampleRate(
        handle: Long,
        rate: Int,
        force: Boolean,
    )

    /** [frames] = stereo frames. [input] and [output] must be different arrays. */
    external fun nProcessFloat(
        handle: Long,
        input: FloatArray,
        output: FloatArray,
        frames: Int,
    )

    external fun nSetLimiter(
        handle: Long,
        thresholdDb: Double,
        releaseMs: Double,
    )

    external fun nSetPostGain(
        handle: Long,
        gainDb: Double,
    )

    external fun nSetMultiEq(
        handle: Long,
        enable: Boolean,
        filterType: Int,
        interpolation: Int,
        bands: DoubleArray,
    ): Boolean

    external fun nSetCompander(
        handle: Long,
        enable: Boolean,
        timeConstant: Float,
        granularity: Int,
        tfResolution: Int,
        bands: DoubleArray,
    ): Boolean

    external fun nSetReverb(
        handle: Long,
        enable: Boolean,
        preset: Int,
    ): Boolean

    external fun nSetConvolver(
        handle: Long,
        enable: Boolean,
        impulse: FloatArray?,
        channels: Int,
        frames: Int,
    ): Boolean

    external fun nSetDdc(
        handle: Long,
        enable: Boolean,
        text: String?,
    ): Boolean

    external fun nSetArbitraryEq(
        handle: Long,
        enable: Boolean,
        text: String?,
    ): Boolean

    external fun nSetCrossfeed(
        handle: Long,
        enable: Boolean,
        mode: Int,
        fcut: Int,
        feed: Int,
    ): Boolean

    external fun nSetBassBoost(
        handle: Long,
        enable: Boolean,
        maxGain: Float,
    ): Boolean

    external fun nSetStereoEnhancement(
        handle: Long,
        enable: Boolean,
        level: Float,
    ): Boolean

    external fun nSetVacuumTube(
        handle: Long,
        enable: Boolean,
        level: Float,
    ): Boolean

    external fun nSetLiveprog(
        handle: Long,
        enable: Boolean,
        code: String?,
    ): Int

    external fun nLiveprogError(
        handle: Long,
        code: Int,
    ): String

    external fun nTakeOutput(handle: Long): String
}

/**
 * Process-wide JamesDSP instance (lives as long as the process, like [com.llsl.viper4android.rootless.LocalViperEngine]),
 * so a late capture-thread call can never hit a freed engine. If the native engine fails to
 * initialise, every call becomes a no-op and [available] is false.
 */
object LocalJamesEngine {
    private var handle = 0L
    private var tried = false

    @Synchronized
    private fun h(): Long {
        if (!tried) {
            tried = true
            handle =
                try {
                    JamesNative.nCreate()
                } catch (e: Throwable) {
                    FileLogger.e("James", "libjamesdsp unavailable", e)
                    0L
                }
        }
        return handle
    }

    val available: Boolean get() = h() != 0L

    fun setSampleRate(
        rate: Int,
        force: Boolean = true,
    ) {
        val x = h()
        if (x != 0L) JamesNative.nSetSampleRate(x, rate, force)
    }

    fun processFloat(
        input: FloatArray,
        output: FloatArray,
        frames: Int,
    ) {
        val x = h()
        if (x == 0L) {
            System.arraycopy(input, 0, output, 0, frames * 2)
        } else {
            JamesNative.nProcessFloat(x, input, output, frames)
        }
    }

    fun setLimiter(
        thresholdDb: Float,
        releaseMs: Float,
    ) = h().takeIf { it != 0L }?.let { JamesNative.nSetLimiter(it, thresholdDb.toDouble(), releaseMs.toDouble()) }

    fun setPostGain(gainDb: Float) = h().takeIf { it != 0L }?.let { JamesNative.nSetPostGain(it, gainDb.toDouble()) }

    fun setMultiEq(
        enable: Boolean,
        filterType: Int,
        interpolation: Int,
        bands: List<Float>,
    ): Boolean =
        h().takeIf { it != 0L }?.let {
            JamesNative.nSetMultiEq(it, enable, filterType, interpolation, DoubleArray(30) { i -> bands.getOrElse(i) { 0f }.toDouble() })
        } ?: false

    fun setCompander(
        enable: Boolean,
        timeConstant: Float,
        granularity: Int,
        tfResolution: Int,
        bands: List<Float>,
    ): Boolean =
        h().takeIf { it != 0L }?.let {
            JamesNative.nSetCompander(
                it,
                enable,
                timeConstant,
                granularity,
                tfResolution,
                DoubleArray(14) { i -> bands.getOrElse(i) { 0f }.toDouble() },
            )
        } ?: false

    fun setReverb(
        enable: Boolean,
        preset: Int,
    ): Boolean = h().takeIf { it != 0L }?.let { JamesNative.nSetReverb(it, enable, preset) } ?: false

    fun setConvolver(
        enable: Boolean,
        impulse: FloatArray?,
        channels: Int,
        frames: Int,
    ): Boolean = h().takeIf { it != 0L }?.let { JamesNative.nSetConvolver(it, enable, impulse, channels, frames) } ?: false

    fun setDdc(
        enable: Boolean,
        text: String?,
    ): Boolean = h().takeIf { it != 0L }?.let { JamesNative.nSetDdc(it, enable, text) } ?: false

    fun setArbitraryEq(
        enable: Boolean,
        text: String?,
    ): Boolean = h().takeIf { it != 0L }?.let { JamesNative.nSetArbitraryEq(it, enable, text) } ?: false

    fun setCrossfeed(
        enable: Boolean,
        mode: Int,
    ): Boolean = h().takeIf { it != 0L }?.let { JamesNative.nSetCrossfeed(it, enable, mode, 0, 0) } ?: false

    fun setBassBoost(
        enable: Boolean,
        maxGain: Float,
    ): Boolean = h().takeIf { it != 0L }?.let { JamesNative.nSetBassBoost(it, enable, maxGain) } ?: false

    fun setStereoEnhancement(
        enable: Boolean,
        level: Float,
    ): Boolean = h().takeIf { it != 0L }?.let { JamesNative.nSetStereoEnhancement(it, enable, level) } ?: false

    fun setVacuumTube(
        enable: Boolean,
        level: Float,
    ): Boolean = h().takeIf { it != 0L }?.let { JamesNative.nSetVacuumTube(it, enable, level) } ?: false

    /** Returns libjamesdsp's code (> 0 = compiled). */
    fun setLiveprog(
        enable: Boolean,
        code: String?,
    ): Int = h().takeIf { it != 0L }?.let { JamesNative.nSetLiveprog(it, enable, code) } ?: 0

    fun liveprogError(code: Int): String = h().takeIf { it != 0L }?.let { JamesNative.nLiveprogError(it, code) } ?: ""

    fun takeOutput(): String = h().takeIf { it != 0L }?.let { JamesNative.nTakeOutput(it) } ?: ""
}
