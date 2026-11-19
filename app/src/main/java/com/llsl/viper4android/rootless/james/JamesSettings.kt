package com.llsl.viper4android.rootless.james

import org.json.JSONArray
import org.json.JSONObject

/** Which DSP sees the audio first when both are on. */
enum class ChainOrder { JAMES_FIRST, VIPER_FIRST }

/** Everything the JamesDSP side of the app can be configured with (mirrors RootlessJamesDSP). */
data class JamesSettings(
    val enabled: Boolean = false,
    val order: ChainOrder = ChainOrder.JAMES_FIRST,
    // output
    val limiterThreshold: Float = -0.1f,
    val limiterRelease: Float = 60f,
    val postGain: Float = 0f,
    // bass boost
    val bassEnabled: Boolean = false,
    val bassMaxGain: Float = 5f,
    // equalizer (15 frequencies, then 15 gains)
    val eqEnabled: Boolean = false,
    val eqFilterType: Int = 0,
    val eqInterpolation: Int = 0,
    val eqBands: List<Float> = DEFAULT_EQ,
    // compander (7 frequencies, then 7 gains)
    val compEnabled: Boolean = false,
    val compTimeConstant: Float = 0.22f,
    val compGranularity: Int = 0,
    val compTfTransform: Int = 0,
    val compBands: List<Float> = DEFAULT_COMPANDER,
    // stereo widening
    val stereoEnabled: Boolean = false,
    val stereoLevel: Float = 60f,
    // crossfeed
    val crossfeedEnabled: Boolean = false,
    val crossfeedMode: Int = 5,
    // reverb
    val reverbEnabled: Boolean = false,
    val reverbPreset: Int = 15,
    // vacuum tube
    val tubeEnabled: Boolean = false,
    val tubeDrive: Float = 2f,
    // convolver (impulse response copied into app storage)
    val convEnabled: Boolean = false,
    val convName: String = "",
    // DDC (viperddc text) and graphic EQ
    val ddcEnabled: Boolean = false,
    val ddcName: String = "",
    val ddcText: String = "",
    val arbEnabled: Boolean = false,
    val arbName: String = "",
    val arbText: String = "",
    // live programming (EEL2 script)
    val liveprogEnabled: Boolean = false,
    val liveprogName: String = "",
    val liveprogCode: String = "",
) {
    fun toJson(): String =
        JSONObject()
            .put("enabled", enabled)
            .put("order", order.name)
            .put("limiterThreshold", limiterThreshold.toDouble())
            .put("limiterRelease", limiterRelease.toDouble())
            .put("postGain", postGain.toDouble())
            .put("bassEnabled", bassEnabled)
            .put("bassMaxGain", bassMaxGain.toDouble())
            .put("eqEnabled", eqEnabled)
            .put("eqFilterType", eqFilterType)
            .put("eqInterpolation", eqInterpolation)
            .put("eqBands", eqBands.toJsonArray())
            .put("compEnabled", compEnabled)
            .put("compTimeConstant", compTimeConstant.toDouble())
            .put("compGranularity", compGranularity)
            .put("compTfTransform", compTfTransform)
            .put("compBands", compBands.toJsonArray())
            .put("stereoEnabled", stereoEnabled)
            .put("stereoLevel", stereoLevel.toDouble())
            .put("crossfeedEnabled", crossfeedEnabled)
            .put("crossfeedMode", crossfeedMode)
            .put("reverbEnabled", reverbEnabled)
            .put("reverbPreset", reverbPreset)
            .put("tubeEnabled", tubeEnabled)
            .put("tubeDrive", tubeDrive.toDouble())
            .put("convEnabled", convEnabled)
            .put("convName", convName)
            .put("ddcEnabled", ddcEnabled)
            .put("ddcName", ddcName)
            .put("ddcText", ddcText)
            .put("arbEnabled", arbEnabled)
            .put("arbName", arbName)
            .put("arbText", arbText)
            .put("liveprogEnabled", liveprogEnabled)
            .put("liveprogName", liveprogName)
            .put("liveprogCode", liveprogCode)
            .toString()

    companion object {
        val DEFAULT_EQ: List<Float> =
            listOf(25f, 40f, 63f, 100f, 160f, 250f, 400f, 630f, 1000f, 1600f, 2500f, 4000f, 6300f, 10000f, 16000f) +
                List(15) { 0f }
        val DEFAULT_COMPANDER: List<Float> = listOf(95f, 200f, 400f, 800f, 1600f, 3400f, 7500f) + List(7) { 0f }

        fun fromJson(text: String?): JamesSettings {
            if (text.isNullOrBlank()) return JamesSettings()
            return try {
                val o = JSONObject(text)
                val d = JamesSettings()
                JamesSettings(
                    enabled = o.optBoolean("enabled", d.enabled),
                    order = runCatching { ChainOrder.valueOf(o.optString("order")) }.getOrDefault(d.order),
                    limiterThreshold = o.optDouble("limiterThreshold", d.limiterThreshold.toDouble()).toFloat(),
                    limiterRelease = o.optDouble("limiterRelease", d.limiterRelease.toDouble()).toFloat(),
                    postGain = o.optDouble("postGain", d.postGain.toDouble()).toFloat(),
                    bassEnabled = o.optBoolean("bassEnabled", d.bassEnabled),
                    bassMaxGain = o.optDouble("bassMaxGain", d.bassMaxGain.toDouble()).toFloat(),
                    eqEnabled = o.optBoolean("eqEnabled", d.eqEnabled),
                    eqFilterType = o.optInt("eqFilterType", d.eqFilterType),
                    eqInterpolation = o.optInt("eqInterpolation", d.eqInterpolation),
                    eqBands = o.optJSONArray("eqBands").toFloatList(30, d.eqBands),
                    compEnabled = o.optBoolean("compEnabled", d.compEnabled),
                    compTimeConstant = o.optDouble("compTimeConstant", d.compTimeConstant.toDouble()).toFloat(),
                    compGranularity = o.optInt("compGranularity", d.compGranularity),
                    compTfTransform = o.optInt("compTfTransform", d.compTfTransform),
                    compBands = o.optJSONArray("compBands").toFloatList(14, d.compBands),
                    stereoEnabled = o.optBoolean("stereoEnabled", d.stereoEnabled),
                    stereoLevel = o.optDouble("stereoLevel", d.stereoLevel.toDouble()).toFloat(),
                    crossfeedEnabled = o.optBoolean("crossfeedEnabled", d.crossfeedEnabled),
                    crossfeedMode = o.optInt("crossfeedMode", d.crossfeedMode),
                    reverbEnabled = o.optBoolean("reverbEnabled", d.reverbEnabled),
                    reverbPreset = o.optInt("reverbPreset", d.reverbPreset),
                    tubeEnabled = o.optBoolean("tubeEnabled", d.tubeEnabled),
                    tubeDrive = o.optDouble("tubeDrive", d.tubeDrive.toDouble()).toFloat(),
                    convEnabled = o.optBoolean("convEnabled", d.convEnabled),
                    convName = o.optString("convName", ""),
                    ddcEnabled = o.optBoolean("ddcEnabled", d.ddcEnabled),
                    ddcName = o.optString("ddcName", ""),
                    ddcText = o.optString("ddcText", ""),
                    arbEnabled = o.optBoolean("arbEnabled", d.arbEnabled),
                    arbName = o.optString("arbName", ""),
                    arbText = o.optString("arbText", ""),
                    liveprogEnabled = o.optBoolean("liveprogEnabled", d.liveprogEnabled),
                    liveprogName = o.optString("liveprogName", ""),
                    liveprogCode = o.optString("liveprogCode", ""),
                )
            } catch (e: Exception) {
                JamesSettings()
            }
        }

        private fun List<Float>.toJsonArray(): JSONArray = JSONArray().also { a -> forEach { a.put(it.toDouble()) } }

        private fun JSONArray?.toFloatList(
            size: Int,
            fallback: List<Float>,
        ): List<Float> {
            if (this == null || length() != size) return fallback
            return List(size) { optDouble(it, 0.0).toFloat() }
        }
    }
}
