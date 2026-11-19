package com.llsl.viper4android.rootless

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.ParcelFileDescriptor
import com.llsl.viper4android.utils.FileLogger
import java.util.Locale

/**
 * Reads `dumpsys media.audio_policy` (same method RootlessJamesDSP uses by default) to learn:
 *  - which audio sessions are playing, and for which UID/usage;
 *  - which packages forbid playback capture (Spotify, Chrome, ...).
 *
 * Needs android.permission.DUMP. Shizuku can grant it (no root, no computer); without the
 * permission but with Shizuku ready, the same dump is read through Shizuku's shell instead.
 */
object AudioPolicyDump {
    data class PlayerSession(
        val sid: Int,
        val uid: Int,
        val packageName: String,
        val usage: String,
    )

    data class Result(
        val sessions: List<PlayerSession>,
        /** package -> playback capture allowed */
        val captureAllowed: Map<String, Boolean>,
    )

    private const val SERVICE = "media.audio_policy"

    // API 29+
    private val sessionRegex =
        """Session Id:\s*(\d+)\s+UID:\s*(\d+)[\S\s]*?Attributes:[\S\s]*?Content type:\s*(\w+)\s*Usage:\s*(\w+)""".toRegex()

    // API 33+
    private val sessionRegex33 =
        """Session ID:\s*(\d+);\s*uid \s*(\d+);[\S\s]*?Attributes:[\S\s]*?Content type:\s*(\w+)\s*Usage:\s*(\w+)""".toRegex()
    private val captureAllowedRegex = """allowPlaybackCapture=(\S+)(?:\s*,).+packageName=(\S+)""".toRegex()

    fun hasPermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.DUMP) == PackageManager.PERMISSION_GRANTED

    /** True if a dump can be obtained right now (permission granted, or Shizuku ready). */
    fun canRead(context: Context): Boolean = hasPermission(context) || ShizukuHelper.ready

    fun read(context: Context): Result? {
        val text =
            (if (hasPermission(context)) dumpService(SERVICE) else null)
                ?: ShizukuHelper.dumpsys(SERVICE)?.takeIf { it.isNotBlank() }
                ?: return null

        var matches = sessionRegex.findAll(text)
        if (matches.count() <= 0) matches = sessionRegex33.findAll(text)

        val sessions = mutableListOf<PlayerSession>()
        for (m in matches) {
            val sid = m.groups[1]?.value?.toIntOrNull()
            val uid = m.groups[2]?.value?.toIntOrNull()
            val usage = m.groups[4]?.value
            if (sid == null || uid == null || usage == null) continue
            val pkg = context.packageManager.getPackagesForUid(uid)?.firstOrNull() ?: uid.toString()
            sessions += PlayerSession(sid, uid, pkg, usage)
        }

        val allowed = hashMapOf<String, Boolean>()
        for (m in captureAllowedRegex.findAll(text)) {
            val pkg = m.groups[2]?.value?.replace("shared:", "") ?: continue
            allowed[pkg] = m.groups[1]?.value?.trim()?.lowercase(Locale.ROOT) == "true"
        }
        return Result(sessions, allowed)
    }

    private fun dumpService(name: String): String? {
        val binder = serviceBinder(name)
        if (binder == null) {
            FileLogger.w("AudioPolicyDump", "Service '$name' not found")
            return null
        }
        return try {
            val pipe = ParcelFileDescriptor.createPipe()
            val read = pipe[0]
            val write = pipe[1]
            binder.dumpAsync(write.fileDescriptor, emptyArray())
            write.close()
            ParcelFileDescriptor.AutoCloseInputStream(read).use { it.readBytes().toString(Charsets.UTF_8) }
        } catch (e: Exception) {
            FileLogger.e("AudioPolicyDump", "dump of $name failed", e)
            null
        }
    }

    // ServiceManager is hidden API; the app already reflects on it (ViperRepository.aidlMode).
    private fun serviceBinder(name: String): IBinder? =
        runCatching {
            Class
                .forName("android.os.ServiceManager")
                .getMethod("getService", String::class.java)
                .invoke(null, name) as? IBinder
        }.getOrNull()
}
