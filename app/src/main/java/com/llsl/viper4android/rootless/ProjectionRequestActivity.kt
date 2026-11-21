package com.llsl.viper4android.rootless

import android.Manifest
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.getSystemService

/**
 * Invisible activity that collects the two consents rootless capture needs
 * (RECORD_AUDIO, then the system "start recording or casting" dialog) and hands the
 * resulting MediaProjection grant to [RootlessCaptureService].
 */
class ProjectionRequestActivity : ComponentActivity() {
    private val projection =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
            val data = r.data
            if (r.resultCode == RESULT_OK && data != null) {
                RootlessCaptureService.start(this, r.resultCode, data)
            }
            finish()
        }

    private val recordAudio =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) askProjection() else finish()
        }

    private val notifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
            askRecordAudio()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (RootlessCaptureService.running) {
            finish()
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            askRecordAudio()
        }
    }

    private fun askRecordAudio() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            askProjection()
        } else {
            recordAudio.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun askProjection() {
        val mpm = getSystemService<MediaProjectionManager>()!!
        // Android 14+ otherwise offers "share one app / entire screen". Audio capture does not care about
        // the screen, so ask for the default display: no choice to make, just confirm (as RootlessJamesDSP does).
        // With Shizuku ready the PROJECT_MEDIA app-op is already allowed and the system may skip even that.
        val intent =
            if (Build.VERSION.SDK_INT >= 34) {
                mpm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
            } else {
                mpm.createScreenCaptureIntent()
            }
        projection.launch(intent)
    }
}
