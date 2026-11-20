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
        /** false = no android.permission.DUMP, so originals cannot be silenced. */
        val dumpAvailable: Boolean = true,
        val sessions: List<SessionRow> = emptyList(),
        /** See the CHAIN_* constants. */
        val chainState: Int = CHAIN_OFF,
    )

    const val CHAIN_OFF = 0

    /** Chain mode is on but the other app is not playing, so ViPER works on the original apps for now. */
    const val CHAIN_WAITING = 1

    /** ViPER is processing only the other app's output. */
    const val CHAIN_ACTIVE = 2

    /** The other app does not allow its output to be captured, so it cannot be chained. */
    const val CHAIN_BLOCKED = 3

    private val _capture = MutableStateFlow(CaptureInfo())
    val capture: StateFlow<CaptureInfo> = _capture

    fun updateCapture(transform: (CaptureInfo) -> CaptureInfo) {
        _capture.value = transform(_capture.value)
    }
}
