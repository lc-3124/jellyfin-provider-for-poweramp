// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import me.ishan.jellyfin_saf.IShellService
import me.ishan.jellyfin_saf.JellyfinApp
import rikka.shizuku.Shizuku
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Result of a single shell command executed by the Shizuku user service. */
data class ShellResult(val exitCode: Int, val output: String) {
    val ok: Boolean get() = exitCode == 0
}

/** Parses the "exit=<code>\n<output>" wire format returned by [IShellService.exec]. */
fun parseShellResult(raw: String): ShellResult {
    val newline = raw.indexOf('\n')
    val firstLine = if (newline >= 0) raw.substring(0, newline) else raw
    val body = if (newline >= 0) raw.substring(newline + 1) else ""
    val code = firstLine.trim().removePrefix("exit=").toIntOrNull() ?: return ShellResult(-1, raw)
    return ShellResult(code, body)
}

/** Abstraction so the picker swap state machine can be unit-tested with a fake shell. */
interface ShellRunner {
    suspend fun run(argv: List<String>): ShellResult
    fun close() {}
}

/** Availability of Shizuku on this device. */
sealed interface ShizukuStatus {
    data object NotInstalled : ShizukuStatus
    data object NotRunning : ShizukuStatus
    data object VersionTooLow : ShizukuStatus
    data object PermissionDenied : ShizukuStatus
    data object PermissionBlocked : ShizukuStatus
    data class Ready(val uid: Int) : ShizukuStatus
}

/** Thin wrapper around the Shizuku static API (binder state + permission). */
object ShizukuController {
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    const val MIN_SERVICE_VERSION = 13
    const val PERMISSION_REQUEST_CODE = 4217

    fun isInstalled(context: Context): Boolean = try {
        context.packageManager.getApplicationInfo(SHIZUKU_PACKAGE, 0)
        true
    } catch (_: Throwable) {
        false
    }

    fun status(context: Context): ShizukuStatus {
        if (!isInstalled(context)) return ShizukuStatus.NotInstalled
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) return ShizukuStatus.NotRunning
        if (runCatching { Shizuku.isPreV11() }.getOrDefault(true)) return ShizukuStatus.VersionTooLow
        val version = runCatching { Shizuku.getVersion() }.getOrDefault(-1)
        if (version < MIN_SERVICE_VERSION) return ShizukuStatus.VersionTooLow
        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        if (granted) {
            val uid = runCatching { Shizuku.getUid() }.getOrDefault(-1)
            return ShizukuStatus.Ready(uid)
        }
        val blocked = runCatching { Shizuku.shouldShowRequestPermissionRationale() }.getOrDefault(false)
        return if (blocked) ShizukuStatus.PermissionBlocked else ShizukuStatus.PermissionDenied
    }

    fun requestPermission() {
        runCatching { Shizuku.requestPermission(PERMISSION_REQUEST_CODE) }
    }
}

/** Compose helper that tracks Shizuku binder/permission state while the caller is alive. */
@Composable
fun rememberShizukuStatus(): ShizukuStatus {
    val context = LocalContext.current
    var status by remember { mutableStateOf(ShizukuController.status(context)) }
    DisposableEffect(context) {
        val refresh = { status = ShizukuController.status(context) }
        val received = Shizuku.OnBinderReceivedListener { refresh() }
        val dead = Shizuku.OnBinderDeadListener { refresh() }
        val permission = Shizuku.OnRequestPermissionResultListener { _, _ -> refresh() }
        runCatching { Shizuku.addBinderReceivedListenerSticky(received) }
        runCatching { Shizuku.addBinderDeadListener(dead) }
        runCatching { Shizuku.addRequestPermissionResultListener(permission) }
        refresh()
        onDispose {
            runCatching { Shizuku.removeBinderReceivedListener(received) }
            runCatching { Shizuku.removeBinderDeadListener(dead) }
            runCatching { Shizuku.removeRequestPermissionResultListener(permission) }
        }
    }
    return status
}

/**
 * Executes shell commands through a Shizuku UserService process.
 * One instance per batch of commands; call [close] when done.
 */
class ShizukuShellRunner : ShellRunner {
    private val args: Shizuku.UserServiceArgs by lazy {
        val context = checkNotNull(JellyfinApp.context) { "application context unavailable" }
        Shizuku.UserServiceArgs(ComponentName(context, ShizukuShellService::class.java))
            .daemon(false)
            .version(SERVICE_VERSION)
            .processNameSuffix("picker")
            .tag("jellyfin-picker-shell")
    }

    private var service: IShellService? = null
    private var pending: CancellableContinuation<IShellService>? = null

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val iface = binder?.let { IShellService.Stub.asInterface(it) }
            if (iface == null) {
                val cont = pending
                pending = null
                if (cont != null && cont.isActive) {
                    cont.resumeWithException(IllegalStateException("Shizuku user service returned no binder"))
                }
                return
            }
            service = iface
            val cont = pending
            pending = null
            if (cont != null && cont.isActive) cont.resume(iface)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
        }
    }

    private suspend fun ensureService(): IShellService {
        service?.let { existing ->
            if (runCatching { existing.asBinder().pingBinder() }.getOrDefault(false)) return existing
            service = null
        }
        return withTimeoutOrNull(CONNECT_TIMEOUT_MS) {
            suspendCancellableCoroutine<IShellService> { cont ->
                pending = cont
                try {
                    Shizuku.bindUserService(args, connection)
                } catch (t: Throwable) {
                    pending = null
                    if (cont.isActive) cont.resumeWithException(t)
                }
                cont.invokeOnCancellation {
                    if (pending === cont) pending = null
                }
            }
        } ?: throw IllegalStateException("Timed out connecting to Shizuku user service")
    }

    override suspend fun run(argv: List<String>): ShellResult {
        val svc = ensureService()
        val raw = withContext(Dispatchers.IO) {
            try {
                svc.exec(argv.toTypedArray()) ?: ""
            } catch (t: Throwable) {
                service = null
                "exit=137\n${t.javaClass.simpleName}: ${t.message.orEmpty()}"
            }
        }
        return parseShellResult(raw)
    }

    override fun close() {
        service = null
        pending?.let { if (it.isActive) it.cancel() }
        pending = null
        runCatching { Shizuku.unbindUserService(args, connection, true) }
    }

    companion object {
        private const val SERVICE_VERSION = 1
        private const val CONNECT_TIMEOUT_MS = 15_000L
    }
}
