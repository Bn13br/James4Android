package com.llsl.viper4android.rootless

/**
 * JNI bridge to the in-process ViPERDSP engine (libviperlocal.so).
 * Method names must match app/src/main/cpp/viper_jni.cpp.
 */
object ViperNative {
    init {
        System.loadLibrary("viperlocal")
    }

    external fun nCreate(): Long

    external fun nDestroy(handle: Long)

    external fun nSetSamplingRate(
        handle: Long,
        rate: Int,
    )

    external fun nSetParam(
        handle: Long,
        param: Int,
        payload: ByteArray,
    ): Boolean

    /** [frames] = stereo frames; arrays hold frames * 2 interleaved samples. */
    external fun nProcessFloat(
        handle: Long,
        input: FloatArray,
        output: FloatArray,
        frames: Int,
    )

    external fun nProcessInt16(
        handle: Long,
        input: ShortArray,
        output: ShortArray,
        frames: Int,
    )

    external fun nProcessedFrames(handle: Long): Long

    external fun nSamplingRate(handle: Long): Int

    external fun nConvolverKernelId(handle: Long): Int
}

/**
 * Process-wide engine instance. The UI/service threads send parameters while the capture
 * thread processes audio; the native side serialises both with a mutex.
 * The handle lives as long as the process, so a late capture-thread call can never hit a
 * freed engine.
 */
object LocalViperEngine {
    private var handle = 0L

    @Synchronized
    private fun h(): Long {
        if (handle == 0L) handle = ViperNative.nCreate()
        return handle
    }

    fun setSamplingRate(rate: Int) = ViperNative.nSetSamplingRate(h(), rate)

    fun setParam(
        param: Int,
        payload: ByteArray,
    ): Boolean = ViperNative.nSetParam(h(), param, payload)

    fun processFloat(
        input: FloatArray,
        output: FloatArray,
        frames: Int,
    ) = ViperNative.nProcessFloat(h(), input, output, frames)

    fun processInt16(
        input: ShortArray,
        output: ShortArray,
        frames: Int,
    ) = ViperNative.nProcessInt16(h(), input, output, frames)

    fun processedFrames(): Long = ViperNative.nProcessedFrames(h())

    fun samplingRate(): Int = ViperNative.nSamplingRate(h())

    fun convolverKernelId(): Int = ViperNative.nConvolverKernelId(h())
}
