package com.llsl.viper4android.rootless

import android.content.Context
import android.content.Intent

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

    /** A tile is launching the consent activity itself: suppress the duplicate attempt from reconcile. */
    fun noteProjectionRequested() {
        lastRequestMs = System.currentTimeMillis() + 3000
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
            // Tiles start the consent themselves (see EngineTileService); boot and service start never prompt.
            runCatching { context.startActivity(intent) }
        }
    }
}
