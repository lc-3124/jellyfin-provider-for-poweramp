// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf.shizuku

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import me.ishan.jellyfin_saf.IShellService
import java.util.concurrent.TimeUnit

/**
 * Runs inside a Shizuku UserService process (UID 2000 for ADB or 0 for root).
 * Executes argv-style commands without a shell so package names cannot be injected.
 */
class ShizukuShellService : IShellService.Stub {

    @Keep
    constructor()

    /**
     * Constructor with Context is supported from Shizuku v13 and preferred by the server.
     */
    @Keep
    constructor(@Suppress("UNUSED_PARAMETER") context: Context)

    override fun exec(argv: Array<String>?): String {
        if (argv.isNullOrEmpty()) return "exit=139\nempty command"
        val binary = argv[0]
        if (binary != "pm" && binary != "am") {
            return "exit=126\ncommand not allowed: $binary"
        }
        return try {
            val process = ProcessBuilder(*argv).redirectErrorStream(true).start()
            val output = StringBuilder()
            val reader = Thread {
                try {
                    process.inputStream.bufferedReader().use { input ->
                        val buffer = CharArray(4096)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            val remaining = MAX_OUTPUT_CHARS - output.length
                            if (remaining > 0) {
                                output.append(buffer, 0, minOf(read, remaining))
                            }
                        }
                    }
                } catch (_: Throwable) {
                }
            }
            reader.isDaemon = true
            reader.start()

            val finished = process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            val exitCode = if (finished) {
                process.exitValue()
            } else {
                process.destroyForcibly()
                124
            }
            reader.join(500)
            val trimmed = output.toString().trim()
            if (!finished) {
                "exit=124\ntimed out after ${TIMEOUT_SECONDS}s\n$trimmed"
            } else {
                "exit=$exitCode\n$trimmed"
            }
        } catch (e: Throwable) {
            "exit=137\n${e.javaClass.simpleName}: ${e.message.orEmpty()}"
        }
    }

    override fun destroy() {
        Log.i(TAG, "destroy")
        System.exit(0)
    }

    companion object {
        private const val TAG = "ShizukuShellService"
        private const val TIMEOUT_SECONDS = 8L
        private const val MAX_OUTPUT_CHARS = 64 * 1024
    }
}
