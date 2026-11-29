package com.llsl.viper4android.rootless

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.llsl.viper4android.PROMPT_CHANNEL_ID
import com.llsl.viper4android.R

/**
 * Starts/stops the capture service so it runs exactly while at least one DSP (ViPER or
 * JamesDSP) is on. Safe to call from any thread.
 */
object RootlessController {
    fun reconcile(context: Context) {
        val app = context.applicationContext
        if (PipelineState.anyActive) {
            if (!RootlessCaptureService.running) requestProjection(app)
        } else {
            RootlessCaptureService.stop(app)
        }
    }

    /** Stops and re-asks for capture (applies a new buffer size, recovers from a dead recorder). */
    fun restart(context: Context) {
        val app = context.applicationContext
        RootlessCaptureService.stop(app)
        if (PipelineState.anyActive) requestProjection(app)
    }

    @Volatile private var lastRequestMs = 0L

    @Volatile private var promptAllowedUntilMs = 0L

    /**
     * Call right before acting on a direct user request made outside the app window (a Quick Settings tile):
     * only then may a "tap to start" notification be posted if the capture needs the system permission dialog.
     * Everything else (boot, app/service start, restoring saved state) stays silent.
     */
    fun allowPromptNotification() {
        promptAllowedUntilMs = System.currentTimeMillis() + 10_000
    }

    fun requestProjection(context: Context) {
        // ViPER and JamesDSP can both ask within the same moment (app start): one prompt is enough.
        val now = System.currentTimeMillis()
        val intent =
            Intent(context, ProjectionRequestActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (now - lastRequestMs >= 2000) {
            lastRequestMs = now
            // Works when the app is on screen (toggled from the UI); silently ignored in the background.
            runCatching { context.startActivity(intent) }
        }
        // From a tile the app is not on screen: ask through a notification. Never unprompted.
        if (now > promptAllowedUntilMs) return
        val pending =
            PendingIntent.getActivity(
                context,
                2,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val n =
            NotificationCompat
                .Builder(context, PROMPT_CHANNEL_ID)
                .setContentTitle(context.getString(R.string.notification_title))
                .setContentText(context.getString(R.string.rootless_prompt_text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentIntent(pending)
                .setAutoCancel(true)
                .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(RootlessCaptureService.PROMPT_NOTIFICATION_ID, n)
        }
    }
}
