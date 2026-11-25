package com.llsl.viper4android.rootless

import com.llsl.viper4android.rootless.james.ChainOrder
import com.llsl.viper4android.rootless.james.LocalJamesEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * What the capture loop does with every block, shared between the UI/services and the audio
 * thread. ViPER and JamesDSP are independent: each can be on or off, and when both are on they
 * are chained in the order the user picked.
 */
object PipelineState {
    @Volatile var viperActive: Boolean = false

    @Volatile var jamesActive: Boolean = false

    @Volatile var order: ChainOrder = ChainOrder.JAMES_FIRST

    @Volatile var sampleRate: Int = 48000

    val anyActive: Boolean get() = viperActive || jamesActive

    /** Runs one block: [input] -> engines -> [output]. [scratch] is the middle buffer of the chain. */
    fun process(
        input: FloatArray,
        output: FloatArray,
        scratch: FloatArray,
        frames: Int,
    ) {
        val v = viperActive
        val j = jamesActive && LocalJamesEngine.available
        when {
            v && j ->
                if (order == ChainOrder.JAMES_FIRST) {
                    LocalJamesEngine.processFloat(input, scratch, frames)
                    LocalViperEngine.processFloat(scratch, output, frames)
                } else {
                    LocalViperEngine.processFloat(input, scratch, frames)
                    LocalJamesEngine.processFloat(scratch, output, frames)
                }

            j -> LocalJamesEngine.processFloat(input, output, frames)
            v -> LocalViperEngine.processFloat(input, output, frames)
            else -> System.arraycopy(input, 0, output, 0, frames * 2)
        }
    }

    /** One row of the "active sessions" screen. */
    data class SessionRow(
        val packageName: String,
        val uid: Int,
        val usage: String,
        val muted: Boolean,
        val captureAllowed: Boolean,
        val excluded: Boolean,
    )

    data class CaptureInfo(
        val running: Boolean = false,
        val sampleRate: Int = 0,
        val bufferFrames: Int = 0,
        /** Rate of the system mixer (what the OS runs at before the physical output). */
        val mixerRate: Int = 0,
        /** Active output device, and the rates it declares (often empty). */
        val outputDevice: String = "",
        val outputDeviceRates: List<Int> = emptyList(),
        /** false = no android.permission.DUMP, so originals cannot be silenced. */
        val dumpAvailable: Boolean = true,
        val sessions: List<SessionRow> = emptyList(),
    )

    private val _capture = MutableStateFlow(CaptureInfo())
    val capture: StateFlow<CaptureInfo> = _capture

    fun updateCapture(transform: (CaptureInfo) -> CaptureInfo) {
        _capture.value = transform(_capture.value)
    }
}
