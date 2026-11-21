package com.llsl.viper4android.rootless

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.llsl.viper4android.utils.FileLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import rikka.shizuku.Shizuku
import java.util.concurrent.TimeUnit

/**
 * Shizuku support: replaces the manual `adb shell pm grant ... DUMP` step. Once the user allows
 * this app in Shizuku, the app can
 *  - grant itself DUMP / RECORD_AUDIO / POST_NOTIFICATIONS (shell identity may grant them);
 *  - run `dumpsys media.audio_policy` directly as a fallback.
 * No root is involved: Shizuku itself runs as adb (shell) unless the user chose to start it as root.
 */
object ShizukuHelper {
    enum class Status { NOT_INSTALLED, NOT_RUNNING, NEEDS_PERMISSION, READY }

    private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val REQUEST_CODE = 4211

    private val _status = MutableStateFlow(Status.NOT_INSTALLED)
    val status: StateFlow<Status> = _status

    private val _lastResult = MutableStateFlow<String?>(null)

    /** Short code of the last grant attempt: "granted", "partial" or "failed". */
    val lastResult: StateFlow<String?> = _lastResult

    private var appContext: Context? = null
    private var registered = false

    @Volatile private var autoGrantTried = false

    private val onBinder = Shizuku.OnBinderReceivedListener { refresh() }
    private val onDead = Shizuku.OnBinderDeadListener { refresh() }
    private val onPermission =
        Shizuku.OnRequestPermissionResultListener { code, result ->
            if (code == REQUEST_CODE) {
                refresh()
                if (result == PackageManager.PERMISSION_GRANTED) appContext?.let { Thread { grantPermissions(it) }.start() }
            }
        }

    @Synchronized
    fun init(context: Context) {
        appContext = context.applicationContext
        if (!registered) {
            registered = true
            runCatching {
                Shizuku.addBinderReceivedListenerSticky(onBinder)
                Shizuku.addBinderDeadListener(onDead)
                Shizuku.addRequestPermissionResultListener(onPermission)
            }.onFailure { FileLogger.e("Shizuku", "listener registration failed", it) }
        }
        refresh()
    }

    fun refresh() {
        val ctx = appContext ?: return
        _status.value =
            when {
                !installed(ctx) -> Status.NOT_INSTALLED
                !flag { Shizuku.pingBinder() } -> Status.NOT_RUNNING
                flag { Shizuku.isPreV11() } -> Status.NOT_RUNNING // too old to use
                number { Shizuku.checkSelfPermission() } != PackageManager.PERMISSION_GRANTED -> Status.NEEDS_PERMISSION
                else -> Status.READY
            }
        // Allow screen/audio capture without the system dialog where Android honours the app-op.
        if (_status.value == Status.READY && !projectMediaTried) {
            projectMediaTried = true
            Thread { allowProjectMedia(ctx) }.start()
        }
        // First time Shizuku is usable: grant what is missing without making the user press anything.
        if (_status.value == Status.READY && !autoGrantTried &&
            ctx.checkSelfPermission(Manifest.permission.DUMP) != PackageManager.PERMISSION_GRANTED
        ) {
            autoGrantTried = true
            Thread { grantPermissions(ctx) }.start()
        }
    }

    val ready: Boolean get() = _status.value == Status.READY

    @Volatile private var projectMediaTried = false

    /** `appops set <pkg> PROJECT_MEDIA allow`: lets the app start a MediaProjection without asking again. */
    fun allowProjectMedia(context: Context) {
        if (!ready) return
        exec("appops", "set", "--user", "0", context.packageName, "PROJECT_MEDIA", "allow")
        FileLogger.i("Shizuku", "PROJECT_MEDIA app-op allowed")
    }

    /** Asks Shizuku for permission (shows Shizuku's own dialog). */
    fun requestPermission() {
        refresh()
        if (_status.value != Status.NEEDS_PERMISSION) return
        runCatching {
            if (Shizuku.shouldShowRequestPermissionRationale()) {
                // the user ticked "deny and don't ask again": only Shizuku's own settings can undo it
                _lastResult.value = "denied_permanently"
                return
            }
            Shizuku.requestPermission(REQUEST_CODE)
        }.onFailure { FileLogger.e("Shizuku", "requestPermission failed", it) }
    }

    /** uid of the Shizuku server: 2000 = adb/shell, 0 = root. -1 if unavailable. */
    fun serverUid(): Int = if (ready) number { Shizuku.getUid() } else -1

    /** Grants the permissions this app needs. Blocking: call from a background thread. */
    fun grantPermissions(context: Context): Boolean {
        if (!ready) return false
        val pkg = context.packageName
        val wanted =
            buildList {
                add(Manifest.permission.DUMP)
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            }
        var ok = 0
        for (perm in wanted) {
            if (context.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED) {
                ok++
                continue
            }
            exec("pm", "grant", pkg, perm)
            if (context.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED) ok++
        }
        _lastResult.value =
            when (ok) {
                wanted.size -> "granted"
                0 -> "failed"
                else -> "partial"
            }
        allowProjectMedia(context)
        FileLogger.i("Shizuku", "grantPermissions: $ok/${wanted.size} (${_lastResult.value})")
        return ok == wanted.size
    }

    /** `dumpsys <service>` as shell. Null if Shizuku is not ready or the command failed. */
    fun dumpsys(service: String): String? = if (ready) exec("dumpsys", service) else null

    /** Runs a command as the Shizuku user (shell/root) and returns stdout. */
    fun exec(vararg command: String): String? {
        if (!ready) return null
        return try {
            // Shizuku 13 made newProcess private (to push UserService); it is still what
            // every "run a shell command" integration uses.
            val m =
                Shizuku::class.java.getDeclaredMethod(
                    "newProcess",
                    Array<String>::class.java,
                    Array<String>::class.java,
                    String::class.java,
                )
            m.isAccessible = true
            val process = m.invoke(null, arrayOf(*command), null, null) as Process
            val out = process.inputStream.bufferedReader().use { it.readText() }
            process.errorStream.close()
            if (!process.waitFor(5, TimeUnit.SECONDS)) process.destroy()
            out
        } catch (e: Throwable) {
            FileLogger.e("Shizuku", "exec ${command.joinToString(" ")} failed", e)
            null
        }
    }

    private fun installed(context: Context): Boolean =
        runCatching { context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0) }.isSuccess

    private inline fun flag(block: () -> Boolean): Boolean = runCatching(block).getOrDefault(false)

    private inline fun number(block: () -> Int): Int = runCatching(block).getOrDefault(-1)
}
