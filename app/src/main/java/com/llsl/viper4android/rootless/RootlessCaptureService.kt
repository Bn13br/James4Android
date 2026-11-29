package com.llsl.viper4android.rootless

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioPlaybackConfiguration
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import android.os.Process
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.IntentCompat
import androidx.core.content.getSystemService
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.llsl.viper4android.R
import com.llsl.viper4android.SERVICE_CHANNEL_ID
import com.llsl.viper4android.data.repository.ViperRepository
import com.llsl.viper4android.rootless.james.JamesStore
import com.llsl.viper4android.rootless.james.LocalJamesEngine
import com.llsl.viper4android.utils.FileLogger
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import javax.inject.Inject

/**
 * Rootless audio pipeline, ported from RootlessJamesDSP's RootlessAudioProcessorService:
 *
 *   other apps --(playback capture, MediaProjection)--> AudioRecord
 *        --> [JamesDSP and/or ViPERDSP, chained in the user's order] --> AudioTrack
 *        (the track is not capturable, so there is no feedback loop)
 *
 * and each captured app's own output is muted through [SessionMuter].
 */
@AndroidEntryPoint
class RootlessCaptureService : LifecycleService() {
    @Inject
    lateinit var repository: ViperRepository

    private var projection: MediaProjection? = null
    private var captureThread: Thread? = null

    @Volatile private var disposing = false

    @Volatile private var recreateRecorder = false

    private var bufferFrames = RootlessPrefs.DEFAULT_BUFFER

    private val handler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val muter = SessionMuter { requestRefresh() }
    private var playbackCallback: AudioManager.AudioPlaybackCallback? = null
    private val poll =
        object : Runnable {
            override fun run() {
                requestRefresh()
                handler.postDelayed(this, POLL_INTERVAL_MS)
            }
        }

    @Volatile private var userExcludedPackages: Set<String> = emptySet()

    @Volatile private var excludedUids: Set<Int> = setOf(Process.myUid())

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> {
                val code = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val data = IntentCompat.getParcelableExtra(intent, EXTRA_DATA, Intent::class.java)
                begin(code, data)
            }

            ACTION_STOP -> shutdown()
        }
        return START_NOT_STICKY // a MediaProjection grant cannot be replayed after a kill
    }

    private fun begin(
        resultCode: Int,
        data: Intent?,
    ) {
        if (running) return
        startForeground(
            NOTIFICATION_ID,
            buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
        )
        NotificationManagerCompat.from(this).cancel(PROMPT_NOTIFICATION_ID)

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ||
            resultCode != Activity.RESULT_OK ||
            data == null
        ) {
            FileLogger.e("Capture", "Missing RECORD_AUDIO or projection grant, stopping")
            shutdown()
            return
        }

        val mpm = getSystemService<MediaProjectionManager>()!!
        projection =
            try {
                mpm.getMediaProjection(resultCode, data)
            } catch (e: Exception) {
                FileLogger.e("Capture", "getMediaProjection failed", e)
                null
            }
        val p = projection
        if (p == null) {
            shutdown()
            return
        }
        // Mandatory on Android 14+ before capturing.
        p.registerCallback(
            object : MediaProjection.Callback() {
                override fun onStop() {
                    FileLogger.i("Capture", "MediaProjection stopped by system/user")
                    shutdown()
                }
            },
            handler,
        )

        lifecycleScope.launch {
            repository.getStringSetPreference(ViperRepository.PREF_EXCLUDED_APPS).collect {
                userExcludedPackages = it
                requestRefresh()
            }
        }

        running = true
        disposing = false
        PipelineState.updateCapture {
            it.copy(running = true, sampleRate = PipelineState.sampleRate, bufferFrames = bufferFrames, sessions = emptyList())
        }
        startCapture()
        startSessionTracking()
    }

    // ---- session tracking & muting ------------------------------------------------------

    private fun startSessionTracking() {
        val am = getSystemService<AudioManager>()!!
        val cb =
            object : AudioManager.AudioPlaybackCallback() {
                override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
                    requestRefresh()
                }
            }
        am.registerAudioPlaybackCallback(cb, handler)
        playbackCallback = cb
        handler.post(poll)
    }

    private fun requestRefresh() {
        if (disposing) return
        worker.execute { runCatching { refreshSessions() }.onFailure { FileLogger.e("Capture", "refresh failed", it) } }
    }

    private fun refreshSessions() {
        if (disposing) return
        val dump = AudioPolicyDump.read(this)
        if (dump == null) {
            // No DUMP permission and Shizuku not ready (or the dump failed): capture still works,
            // but we cannot silence the originals, so the user would hear both. Shown in the UI.
            PipelineState.updateCapture { it.copy(dumpAvailable = false) }
            return
        }

        val pm = packageManager
        fun uidOf(pkg: String): Int? = runCatching { pm.getApplicationInfo(pkg, 0).uid }.getOrNull()

        val restrictedUids =
            dump.captureAllowed
                .filterValues { !it }
                .keys
                .mapNotNull(::uidOf)
        val userUids = userExcludedPackages.mapNotNull(::uidOf)
        val newExcluded = (restrictedUids + userUids + Process.myUid()).toSet()

        if (newExcluded != excludedUids) {
            FileLogger.i("Capture", "Excluded UIDs changed: $excludedUids -> $newExcluded")
            excludedUids = newExcluded
            recreateRecorder = true // exclusions are baked into the AudioRecord
        }

        val toMute =
            dump.sessions
                .filter { isCapturedUsage(it.usage) && it.uid !in newExcluded && it.packageName !in NEVER_MUTE }
                .map { it.sid }
                .toSet()
        toMute.forEach { muter.mute(it) }
        muter.retain(toMute)

        val rows =
            dump.sessions
                .map {
                    PipelineState.SessionRow(
                        packageName = it.packageName,
                        uid = it.uid,
                        usage = it.usage,
                        muted = muter.isMuted(it.sid),
                        captureAllowed = dump.captureAllowed[it.packageName] != false,
                        excluded = it.uid in newExcluded,
                    )
                }.distinctBy { it.packageName }
        PipelineState.updateCapture { it.copy(dumpAvailable = true, sessions = rows) }
    }

    // ---- capture / process / playback loop ----------------------------------------------

    @SuppressLint("MissingPermission")
    private fun startCapture() {
        bufferFrames = RootlessPrefs.bufferFrames(this)
        val mixerRate = mixerRate()
        val encoding = AudioFormat.ENCODING_PCM_FLOAT
        val bufferSamples = bufferFrames * 2
        val bufferBytes = bufferSamples * Float.SIZE_BYTES

        // Try the wanted internal rate first and fall back (e.g. 96 kHz refused -> mixer rate -> 48 kHz).
        var chosen = 0
        var rec: AudioRecord? = null
        var trk: AudioTrack? = null
        for (candidate in candidateRates(mixerRate)) {
            var r: AudioRecord? = null
            try {
                r = buildRecorder(encoding, candidate, bufferBytes)
                trk = buildTrack(encoding, candidate, bufferBytes)
                rec = r
                chosen = candidate
                break
            } catch (e: Exception) {
                FileLogger.e("Capture", "Rate $candidate Hz not usable", e)
                runCatching { r?.release() }
                trk = null
            }
        }
        val track: AudioTrack? = trk
        val recorder: AudioRecord? = rec
        if (recorder == null || track == null) {
            FileLogger.e("Capture", "Cannot create AudioRecord/AudioTrack", null)
            shutdown()
            return
        }
        val sampleRate = chosen
        PipelineState.sampleRate = sampleRate
        LocalViperEngine.setSamplingRate(sampleRate)
        LocalJamesEngine.setSampleRate(sampleRate, true)
        JamesStore.init(this)
        JamesStore.reapplyAll() // sample-rate dependent state (IR resampling, filters)
        PipelineState.updateCapture {
            it.copy(sampleRate = sampleRate, bufferFrames = bufferFrames, mixerRate = mixerRate)
        }
        track.addOnRoutingChangedListener({ publishOutput(track) }, handler)

        captureThread =
            Thread({
                val inBuf = FloatArray(bufferSamples)
                val outBuf = FloatArray(bufferSamples)
                val midBuf = FloatArray(bufferSamples)
                var rc: AudioRecord = recorder
                try {
                    rc.startRecording()
                    track.play()
                    publishOutput(track)
                    while (!disposing) {
                        if (recreateRecorder) {
                            recreateRecorder = false
                            runCatching { rc.stop() }
                            rc.release()
                            rc = buildRecorder(encoding, sampleRate, bufferBytes)
                            rc.startRecording()
                        }
                        val n = rc.read(inBuf, 0, inBuf.size, AudioRecord.READ_BLOCKING)
                        if (n <= 0) {
                            if (n == AudioRecord.ERROR_DEAD_OBJECT) recreateRecorder = true
                            // Never spin on repeated errors; a short pause keeps the CPU idle.
                            if (n < 0) Thread.sleep(20)
                            continue
                        }
                        val frames = n / 2
                        PipelineState.process(inBuf, outBuf, midBuf, frames)
                        track.write(outBuf, 0, frames * 2, AudioTrack.WRITE_BLOCKING)
                    }
                } catch (e: InterruptedException) {
                    // normal shutdown
                } catch (e: Exception) {
                    FileLogger.e("Capture", "Capture thread crashed", e)
                    handler.post { shutdown() }
                } finally {
                    runCatching { rc.stop() }
                    rc.release()
                    runCatching { track.stop() }
                    track.release()
                }
            }, "viper-capture").apply {
                priority = Thread.MAX_PRIORITY
                start()
            }
    }

    private fun buildTrack(
        encoding: Int,
        sampleRate: Int,
        bufferBytes: Int,
    ): AudioTrack {
        val attrs =
            AudioAttributes
                .Builder()
                .setUsage(AudioAttributes.USAGE_UNKNOWN)
                .setContentType(AudioAttributes.CONTENT_TYPE_UNKNOWN)
                // Our own output must not be captured again (feedback loop).
                .setAllowedCapturePolicy(AudioAttributes.ALLOW_CAPTURE_BY_NONE)
                .build()
        val format =
            AudioFormat
                .Builder()
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                .setEncoding(encoding)
                .setSampleRate(sampleRate)
                .build()
        return AudioTrack
            .Builder()
            .setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setAudioAttributes(attrs)
            .setBufferSizeInBytes(bufferBytes)
            .build()
    }

    @SuppressLint("MissingPermission")
    private fun buildRecorder(
        encoding: Int,
        sampleRate: Int,
        bufferBytes: Int,
    ): AudioRecord {
        val format =
            AudioFormat
                .Builder()
                .setEncoding(encoding)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                .build()
        val cfg =
            AudioPlaybackCaptureConfiguration
                .Builder(projection!!)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
        excludedUids.forEach { cfg.excludeUid(it) }
        FileLogger.d("Capture", "AudioRecord excluded UIDs: $excludedUids")
        return AudioRecord
            .Builder()
            .setAudioFormat(format)
            .setBufferSizeInBytes(bufferBytes)
            .setAudioPlaybackCaptureConfig(cfg.build())
            .build()
    }

    /** Native rate of the system mixer. */
    private fun mixerRate(): Int {
        val am = getSystemService<AudioManager>()!!
        return am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()?.takeIf { it > 0 } ?: 48000
    }

    /** Internal processing rates to try, best first. Automatic follows the device (44.1 kHz basic, 96+ kHz hi-res). */
    private fun candidateRates(mixerRate: Int): List<Int> {
        val wanted = RootlessPrefs.processingRate(this)
        val native = mixerRate.coerceIn(44100, 192000)
        val first = if (wanted == 0) native else wanted
        return listOf(first, native, 48000, 44100).distinct()
    }

    /** Publishes which device the audio is going to, for the status screen. */
    private fun publishOutput(track: AudioTrack) {
        val dev = track.routedDevice
        val name = dev?.productName?.toString().orEmpty()
        val rates = dev?.sampleRates?.filter { it > 0 }?.sorted().orEmpty()
        PipelineState.updateCapture { it.copy(outputDevice = name, outputDeviceRates = rates) }
    }

    // ---- lifecycle -----------------------------------------------------------------------

    private fun shutdown() {
        if (disposing && !running) {
            stopSelf()
            return
        }
        disposing = true
        running = false
        PipelineState.updateCapture { it.copy(running = false, sessions = emptyList()) }
        handler.removeCallbacks(poll)
        playbackCallback?.let { getSystemService<AudioManager>()?.unregisterAudioPlaybackCallback(it) }
        playbackCallback = null
        captureThread?.let {
            it.interrupt()
            runCatching { it.join(500) }
        }
        captureThread = null
        muter.releaseAll() // restores the apps' original sound
        projection?.stop()
        projection = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (running) shutdown()
        worker.shutdownNow()
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val stop =
            PendingIntent.getService(
                this,
                1,
                Intent(this, RootlessCaptureService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val open =
            packageManager.getLaunchIntentForPackage(packageName)?.let {
                PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            }
        return NotificationCompat
            .Builder(this, SERVICE_CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.rootless_notification_text))
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, getString(R.string.rootless_action_stop), stop)
            .build()
    }

    companion object {
        const val ACTION_START = "com.llsl.viper4android.rootless.START"
        const val ACTION_STOP = "com.llsl.viper4android.rootless.STOP"
        const val EXTRA_RESULT_CODE = "resultCode"
        const val EXTRA_DATA = "projectionData"

        const val NOTIFICATION_ID = 2
        const val PROMPT_NOTIFICATION_ID = 3

        private const val POLL_INTERVAL_MS = 3000L

        // The dump prints the usage as text; RootlessJamesDSP matches it by substring.
        private fun isCapturedUsage(usage: String): Boolean {
            val u = usage.uppercase().trim()
            return u.contains("USAGE_UNKNOWN") || u.contains("USAGE_MEDIA") || u.contains("USAGE_GAME")
        }

        // Non-music apps known to misbehave when muted (list taken from RootlessJamesDSP).
        private val NEVER_MUTE =
            setOf(
                "com.google.android.googlequicksearchbox",
                "com.google.android.as",
                "com.kieronquinn.app.pixelambientmusic",
                "com.draftkings.sportsbook",
                "com.samsung.gpuwatchapp",
                "com.kalkiarts.hexabloompro",
            )

        @Volatile
        var running: Boolean = false
            private set

        fun start(
            context: Context,
            resultCode: Int,
            data: Intent,
        ) {
            val i =
                Intent(context, RootlessCaptureService::class.java)
                    .setAction(ACTION_START)
                    .putExtra(EXTRA_RESULT_CODE, resultCode)
                    .putExtra(EXTRA_DATA, data)
            context.startForegroundService(i)
        }

        fun stop(context: Context) {
            if (!running) return
            context.startService(Intent(context, RootlessCaptureService::class.java).setAction(ACTION_STOP))
        }
    }
}
