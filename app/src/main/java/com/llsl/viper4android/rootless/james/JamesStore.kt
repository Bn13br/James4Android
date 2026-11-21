package com.llsl.viper4android.rootless.james

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import com.llsl.viper4android.rootless.PipelineState
import com.llsl.viper4android.rootless.RootlessController
import com.llsl.viper4android.rootless.SharedFiles
import com.llsl.viper4android.utils.FileLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Source of truth for the JamesDSP half of the app. Holds the settings, persists them, pushes
 * changes to the native engine (off the UI thread) and keeps [PipelineState] in sync.
 */
object JamesStore {
    private const val FILE = "james_dsp"
    private const val KEY = "settings"

    data class LiveprogStatus(
        val loaded: Boolean = false,
        val ok: Boolean = true,
        val message: String = "",
        val output: String = "",
    )

    private val exec = Executors.newSingleThreadExecutor { Thread(it, "james-apply").apply { isDaemon = true } }
    private val _settings = MutableStateFlow(JamesSettings())
    val settings: StateFlow<JamesSettings> = _settings

    private val _liveprog = MutableStateFlow(LiveprogStatus())
    val liveprog: StateFlow<LiveprogStatus> = _liveprog

    private val _message = MutableStateFlow<String?>(null)

    /** One-shot user-facing result of the last import/apply ("IR loaded", "DDC invalid", ...). */
    val message: StateFlow<String?> = _message

    fun consumeMessage() {
        _message.value = null
    }

    private val applyQueued = AtomicBoolean(false)

    // Sliders fire dozens of updates per second; apply only the latest state, off the UI thread.
    private fun scheduleApply() {
        if (applyQueued.compareAndSet(false, true)) {
            exec.execute {
                applyQueued.set(false)
                applyAll(_settings.value, force = false)
            }
        }
    }

    private var appContext: Context? = null
    private var applied: JamesSettings? = null
    private var ready = false

    @Synchronized
    fun init(context: Context) {
        if (ready) return
        val app = context.applicationContext
        appContext = app
        val loaded =
            JamesSettings.fromJson(
                app.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null),
            )
        _settings.value = loaded
        publishPipeline(loaded)
        ready = true
        exec.execute {
            SharedFiles.ensureAll(app)
            reloadFileBackedText()
            applyAll(_settings.value, force = true)
        }
    }

    /** Re-sends every setting to the engine (call after the engine's sample rate changed). */
    fun reapplyAll() {
        exec.execute {
            reloadFileBackedText()
            applyAll(_settings.value, force = true)
        }
    }

    @Synchronized
    fun update(transform: (JamesSettings) -> JamesSettings) {
        val ctx = appContext ?: return
        val old = _settings.value
        val new = transform(old)
        if (new == old) return
        _settings.value = new
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putString(KEY, new.toJson()) }
        publishPipeline(new)
        scheduleApply()
        if (new.enabled != old.enabled) RootlessController.reconcile(ctx)
    }

    private fun publishPipeline(s: JamesSettings) {
        PipelineState.jamesActive = s.enabled
        PipelineState.order = s.order
    }

    // ---- files (DDC and Kernel folders are shared with ViPER) ----------------------------

    private fun kernelFile(ctx: Context, name: String) = SharedFiles.file(ctx, SharedFiles.Kind.KERNEL, name)

    /** Copies a picked impulse response into the shared Kernel folder and uses it. */
    fun importConvolver(uri: Uri) {
        val ctx = appContext ?: return
        exec.execute {
            val name = SharedFiles.import(ctx, uri, SharedFiles.Kind.KERNEL)
            if (name == null) {
                _message.value = "file_unreadable"
                return@execute
            }
            selectConvolverNow(name)
        }
    }

    /** Uses a file that is already in the Kernel folder (also listed by the ViPER convolver). */
    fun selectConvolver(name: String) {
        exec.execute { selectConvolverNow(name) }
    }

    private fun selectConvolverNow(name: String) {
        val ctx = appContext ?: return
        val file = kernelFile(ctx, name)
        if (file == null || WavReader.read(file) == null) {
            _message.value = "ir_invalid"
            return
        }
        update { it.copy(convName = name, convEnabled = true) }
        // the file may have been replaced under the same name: reload it
        applyConvolver(_settings.value)
        _message.value = "ir_loaded"
    }

    fun clearConvolver() {
        update { it.copy(convName = "", convEnabled = false) }
    }

    fun importDdc(uri: Uri) {
        val ctx = appContext ?: return
        exec.execute {
            val name = SharedFiles.import(ctx, uri, SharedFiles.Kind.DDC)
            if (name == null) _message.value = "file_unreadable" else selectDdcNow(name)
        }
    }

    fun selectDdc(name: String) {
        exec.execute { selectDdcNow(name) }
    }

    private fun selectDdcNow(name: String) {
        val ctx = appContext ?: return
        val text = SharedFiles.readText(ctx, SharedFiles.Kind.DDC, name)
        if (text.isNullOrBlank()) {
            _message.value = "file_unreadable"
            return
        }
        update { it.copy(ddcText = text, ddcName = name, ddcEnabled = true) }
    }

    fun clearDdc() {
        update { it.copy(ddcEnabled = false, ddcName = "", ddcText = "") }
    }

    fun importGraphicEq(uri: Uri) {
        val ctx = appContext ?: return
        exec.execute {
            val name = SharedFiles.import(ctx, uri, SharedFiles.Kind.GRAPHIC_EQ)
            if (name == null) _message.value = "file_unreadable" else selectGraphicEqNow(name)
        }
    }

    fun selectGraphicEq(name: String) {
        exec.execute { selectGraphicEqNow(name) }
    }

    private fun selectGraphicEqNow(name: String) {
        val ctx = appContext ?: return
        val text = SharedFiles.readText(ctx, SharedFiles.Kind.GRAPHIC_EQ, name)
        if (text.isNullOrBlank()) {
            _message.value = "file_unreadable"
            return
        }
        update { it.copy(arbText = text, arbName = name, arbEnabled = true) }
    }

    /** Saves a downloaded GraphicEQ text into the GraphicEQ folder and uses it. */
    fun saveGraphicEq(
        name: String,
        text: String,
    ) {
        val ctx = appContext ?: return
        val clean = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifEmpty { "autoeq" }
        val fileName = if (clean.contains('.')) clean else "$clean.txt"
        exec.execute {
            val ok = runCatching { File(SharedFiles.dir(ctx, SharedFiles.Kind.GRAPHIC_EQ), fileName).writeText(text) }.isSuccess
            if (ok) selectGraphicEqNow(fileName) else _message.value = "file_unreadable"
        }
    }

    fun clearGraphicEq() {
        update { it.copy(arbEnabled = false, arbName = "", arbText = "") }
    }

    fun importLiveprog(uri: Uri) {
        val ctx = appContext ?: return
        exec.execute {
            val name = SharedFiles.import(ctx, uri, SharedFiles.Kind.LIVEPROG)
            if (name == null) _message.value = "file_unreadable" else selectLiveprogNow(name)
        }
    }

    fun selectLiveprog(name: String) {
        exec.execute { selectLiveprogNow(name) }
    }

    private fun selectLiveprogNow(name: String) {
        val ctx = appContext ?: return
        val text = SharedFiles.readText(ctx, SharedFiles.Kind.LIVEPROG, name)
        if (text.isNullOrBlank()) {
            _message.value = "file_unreadable"
            return
        }
        update { it.copy(liveprogCode = text, liveprogName = name, liveprogEnabled = true) }
    }

    /** Saves the editor's text as a script in the Liveprog folder and uses it. */
    fun saveLiveprog(
        name: String,
        code: String,
    ) {
        val ctx = appContext ?: return
        val clean = name.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_").ifEmpty { "script" }
        val fileName = if (clean.contains('.')) clean else "$clean.eel"
        exec.execute {
            runCatching { File(SharedFiles.dir(ctx, SharedFiles.Kind.LIVEPROG), fileName).writeText(code) }
            update { it.copy(liveprogCode = code, liveprogName = fileName, liveprogEnabled = code.isNotBlank()) }
        }
    }

    /** Re-reads the files the settings point at, so edits made in the shared folders are picked up. */
    private fun reloadFileBackedText() {
        val ctx = appContext ?: return
        val cur = _settings.value
        var next = cur
        if (cur.ddcName.isNotEmpty()) {
            SharedFiles.readText(ctx, SharedFiles.Kind.DDC, cur.ddcName)?.let { next = next.copy(ddcText = it) }
        }
        if (cur.arbName.isNotEmpty()) {
            SharedFiles.readText(ctx, SharedFiles.Kind.GRAPHIC_EQ, cur.arbName)?.let { next = next.copy(arbText = it) }
        }
        if (cur.liveprogName.isNotEmpty()) {
            SharedFiles.readText(ctx, SharedFiles.Kind.LIVEPROG, cur.liveprogName)?.let { next = next.copy(liveprogCode = it) }
        }
        if (next != cur) {
            _settings.value = next
            ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit { putString(KEY, next.toJson()) }
        }
    }

    fun exportJson(): String = _settings.value.toJson()

    fun importJson(text: String): Boolean {
        val parsed = JamesSettings.fromJson(text)
        // fromJson falls back to defaults on garbage; require at least the key we always write
        if (!text.contains("\"limiterThreshold\"")) return false
        update { parsed.copy(enabled = it.enabled) }
        return true
    }

    // ---- engine ---------------------------------------------------------------------------

    private fun applyAll(
        s: JamesSettings,
        force: Boolean,
    ) {
        val old = if (force) null else applied
        applied = s
        if (!LocalJamesEngine.available) return
        try {
            if (old == null || old.limiterThreshold != s.limiterThreshold || old.limiterRelease != s.limiterRelease) {
                LocalJamesEngine.setLimiter(s.limiterThreshold, s.limiterRelease)
            }
            if (old == null || old.postGain != s.postGain) LocalJamesEngine.setPostGain(s.postGain)
            if (old == null || old.bassEnabled != s.bassEnabled || old.bassMaxGain != s.bassMaxGain) {
                LocalJamesEngine.setBassBoost(s.bassEnabled, s.bassMaxGain)
            }
            if (old == null || old.eqEnabled != s.eqEnabled || old.eqFilterType != s.eqFilterType ||
                old.eqInterpolation != s.eqInterpolation || old.eqBands != s.eqBands
            ) {
                LocalJamesEngine.setMultiEq(s.eqEnabled, s.eqFilterType, s.eqInterpolation, s.eqBands)
            }
            if (old == null || old.compEnabled != s.compEnabled || old.compTimeConstant != s.compTimeConstant ||
                old.compGranularity != s.compGranularity || old.compTfTransform != s.compTfTransform ||
                old.compBands != s.compBands
            ) {
                LocalJamesEngine.setCompander(s.compEnabled, s.compTimeConstant, s.compGranularity, s.compTfTransform, s.compBands)
            }
            if (old == null || old.stereoEnabled != s.stereoEnabled || old.stereoLevel != s.stereoLevel) {
                LocalJamesEngine.setStereoEnhancement(s.stereoEnabled, s.stereoLevel)
            }
            if (old == null || old.crossfeedEnabled != s.crossfeedEnabled || old.crossfeedMode != s.crossfeedMode) {
                LocalJamesEngine.setCrossfeed(s.crossfeedEnabled, s.crossfeedMode)
            }
            if (old == null || old.reverbEnabled != s.reverbEnabled || old.reverbPreset != s.reverbPreset) {
                LocalJamesEngine.setReverb(s.reverbEnabled, s.reverbPreset)
            }
            if (old == null || old.tubeEnabled != s.tubeEnabled || old.tubeDrive != s.tubeDrive) {
                // libjamesdsp takes the drive in hundredths of a dB (RootlessJamesDSP multiplies by 100)
                LocalJamesEngine.setVacuumTube(s.tubeEnabled, s.tubeDrive * 100f)
            }
            if (old == null || old.convEnabled != s.convEnabled || old.convName != s.convName) applyConvolver(s)
            if (old == null || old.ddcEnabled != s.ddcEnabled || old.ddcText != s.ddcText) {
                val ok = LocalJamesEngine.setDdc(s.ddcEnabled, s.ddcText)
                if (!ok && s.ddcEnabled) _message.value = "ddc_invalid"
            }
            if (old == null || old.arbEnabled != s.arbEnabled || old.arbText != s.arbText) {
                LocalJamesEngine.setArbitraryEq(s.arbEnabled, s.arbText)
            }
            if (old == null || old.liveprogEnabled != s.liveprogEnabled || old.liveprogCode != s.liveprogCode) {
                applyLiveprog(s)
            }
        } catch (e: Throwable) {
            FileLogger.e("James", "apply failed", e)
        }
    }

    private fun applyConvolver(s: JamesSettings) {
        val ctx = appContext ?: return
        if (!s.convEnabled) {
            LocalJamesEngine.setConvolver(false, null, 0, 0)
            return
        }
        val wav = kernelFile(ctx, s.convName)?.let { WavReader.read(it) }
        val prepared = wav?.let { WavReader.prepareForConvolver(it, PipelineState.sampleRate) }
        if (prepared == null) {
            LocalJamesEngine.setConvolver(false, null, 0, 0)
            return
        }
        val (data, ch, frames) = prepared
        if (!LocalJamesEngine.setConvolver(true, data, ch, frames)) _message.value = "ir_invalid"
    }

    private fun applyLiveprog(s: JamesSettings) {
        val code = s.liveprogCode
        val ret = LocalJamesEngine.setLiveprog(s.liveprogEnabled, code)
        val out = LocalJamesEngine.takeOutput()
        _liveprog.value =
            if (code.isBlank()) {
                LiveprogStatus(loaded = false, output = out)
            } else if (ret > 0) {
                LiveprogStatus(loaded = true, ok = true, output = out)
            } else {
                LiveprogStatus(loaded = false, ok = false, message = LocalJamesEngine.liveprogError(ret), output = out)
            }
    }

    /** Pulls text the running script printed (called by the UI while the editor is open). */
    fun pollLiveprogOutput() {
        val extra = LocalJamesEngine.takeOutput()
        if (extra.isNotEmpty()) {
            val cur = _liveprog.value
            _liveprog.value = cur.copy(output = (cur.output + extra).takeLast(8000))
        }
    }
}
