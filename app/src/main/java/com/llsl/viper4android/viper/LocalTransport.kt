package com.llsl.viper4android.viper

import android.os.Build
import com.llsl.viper4android.effect.EffectState
import com.llsl.viper4android.rootless.LocalViperEngine
import com.llsl.viper4android.rootless.RootlessCaptureService
import com.llsl.viper4android.utils.FileLogger

/**
 * Rootless transport: parameters go straight into the in-process ViPERDSP engine over JNI.
 * The wire format is the same ViperParamPayload the audio-HAL transports use, so every
 * parameter, the full-state snapshot and the convolver/DDC streaming behave identically.
 */
class LocalTransport : ViperTransport {
    override var bulkSideChannels: ((ddcDevice: String, convolverKernel: String, force: Boolean) -> Unit)? = null

    private val bulkKeys = mutableMapOf<BulkKind, String>()

    override fun set(
        param: Int,
        value: ParamValue,
    ) {
        if (!LocalViperEngine.setParam(param, ViperParamPayload.encode(value))) {
            FileLogger.w("LocalTransport", "Engine rejected param 0x${param.toString(16)}")
        }
    }

    override fun pushFullState(
        state: EffectState,
        forceBulk: Boolean,
    ) {
        val ok =
            LocalViperEngine.setParam(
                ViperParams.PARAM_SET_FULL_PARAMS,
                ViperParamPayload.bytes(ViperParamsSerializer.toByteArray(state)),
            )
        if (!ok) FileLogger.w("LocalTransport", "Full snapshot rejected")

        val hasDdc = state.ddc.enable && state.ddc.device.isNotEmpty()
        val hasKernel = state.convolver.enable && state.convolver.kernelFile.isNotEmpty()
        if (hasDdc || hasKernel) {
            bulkSideChannels?.invoke(
                if (hasDdc) state.ddc.device else "",
                if (hasKernel) state.convolver.kernelFile else "",
                forceBulk,
            )
        }
    }

    override fun probeStatus(): DriverStatus =
        DriverStatus(
            enabled = RootlessCaptureService.running,
            sampleRate = LocalViperEngine.samplingRate(),
            processedFrames = LocalViperEngine.processedFrames(),
            kernelId = LocalViperEngine.convolverKernelId(),
            versionCode = 0,
            versionName = "rootless (in-process ViPERDSP)",
            arch = Build.SUPPORTED_ABIS.firstOrNull() ?: "",
        )

    override fun shouldStream(
        kind: BulkKind,
        key: String,
        force: Boolean,
    ): Boolean = force || bulkKeys[kind] != key

    override fun markStreamed(
        kind: BulkKind,
        key: String,
    ) {
        bulkKeys[kind] = key
    }
}
