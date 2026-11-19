package com.llsl.viper4android.rootless.james

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Minimal RIFF/WAVE decoder for impulse responses: PCM 8/16/24/32-bit and 32/64-bit float. */
object WavReader {
    class Wav(
        val sampleRate: Int,
        val channels: Int,
        val frames: Int,
        /** interleaved */
        val samples: FloatArray,
    )

    fun read(file: File): Wav? =
        try {
            parse(ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN))
        } catch (e: Exception) {
            null
        }

    private fun parse(b: ByteBuffer): Wav? {
        if (b.limit() < 44 || b.getInt(0) != 0x46464952 || b.getInt(8) != 0x45564157) return null // RIFF....WAVE
        var pos = 12
        var format = 0
        var channels = 0
        var rate = 0
        var bits = 0
        var dataPos = -1
        var dataLen = 0
        while (pos + 8 <= b.limit()) {
            val id = b.getInt(pos)
            val len = b.getInt(pos + 4)
            val body = pos + 8
            if (len < 0) break
            when (id) {
                0x20746d66 -> { // "fmt "
                    format = b.getShort(body).toInt() and 0xFFFF
                    channels = b.getShort(body + 2).toInt() and 0xFFFF
                    rate = b.getInt(body + 4)
                    bits = b.getShort(body + 14).toInt() and 0xFFFF
                    if (format == 0xFFFE && len >= 26) format = b.getShort(body + 24).toInt() and 0xFFFF
                }

                0x61746164 -> { // "data"
                    dataPos = body
                    dataLen = minOf(len, b.limit() - body)
                }
            }
            if (dataPos >= 0 && channels > 0) break
            pos = body + len + (len and 1)
        }
        if (dataPos < 0 || channels <= 0 || rate <= 0) return null
        val bytesPer = bits / 8
        if (bytesPer <= 0) return null
        val frames = dataLen / (bytesPer * channels)
        val total = frames * channels
        val out = FloatArray(total)
        var p = dataPos
        for (i in 0 until total) {
            out[i] =
                when {
                    format == 1 && bits == 8 -> ((b.get(p).toInt() and 0xFF) - 128) / 128f
                    format == 1 && bits == 16 -> b.getShort(p) / 32768f
                    format == 1 && bits == 24 ->
                        (
                            (b.get(p).toInt() and 0xFF) or
                                ((b.get(p + 1).toInt() and 0xFF) shl 8) or
                                (b.get(p + 2).toInt() shl 16)
                        ) / 8388608f

                    format == 1 && bits == 32 -> b.getInt(p) / 2147483648f
                    format == 3 && bits == 32 -> b.getFloat(p)
                    format == 3 && bits == 64 -> b.getDouble(p).toFloat()
                    else -> return null
                }
            p += bytesPer
        }
        return Wav(rate, channels, frames, out)
    }

    /**
     * Brings an impulse response to what libjamesdsp's convolver takes: 1, 2 or 4 interleaved
     * channels at the engine's sample rate.
     */
    fun prepareForConvolver(
        wav: Wav,
        targetRate: Int,
    ): Triple<FloatArray, Int, Int>? {
        var ch = wav.channels
        var data = wav.samples
        if (ch != 1 && ch != 2 && ch != 4) {
            // keep the first two channels
            val keep = 2
            val frames = wav.frames
            data = FloatArray(frames * keep) { wav.samples[(it / keep) * ch + (it % keep)] }
            ch = keep
        }
        var frames = data.size / ch
        if (wav.sampleRate != targetRate && targetRate > 0) {
            val ratio = targetRate.toDouble() / wav.sampleRate
            val newFrames = maxOf(1, (frames * ratio).toInt())
            val res = FloatArray(newFrames * ch)
            for (f in 0 until newFrames) {
                val src = f / ratio
                val i0 = src.toInt().coerceAtMost(frames - 1)
                val i1 = (i0 + 1).coerceAtMost(frames - 1)
                val t = (src - i0).toFloat()
                for (c in 0 until ch) {
                    res[f * ch + c] = data[i0 * ch + c] * (1 - t) + data[i1 * ch + c] * t
                }
            }
            data = res
            frames = newFrames
        }
        return if (frames <= 0) null else Triple(data, ch, frames)
    }
}
