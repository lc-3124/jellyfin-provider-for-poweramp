// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf.shizuku

import android.content.Context
import me.ishan.jellyfin_saf.DiagLog
import java.util.concurrent.TimeoutException

/** One resolved activity handling ACTION_OPEN_DOCUMENT_TREE. */
data class PickerHandler(val component: String, val packageName: String)

/** Result of probing the current document picker and the system DocumentsUI. */
data class PickerInspection(
    val documentsUiInstalled: Boolean,
    val documentsUiPackage: String?,
    val documentsUiDisabled: Boolean,
    val handlers: List<PickerHandler>,
    /** Non-DocumentsUI handler packages that would be temporarily disabled. */
    val oemPackages: List<String>,
) {
    val documentsUiActive: Boolean
        get() = handlers.isNotEmpty() && handlers.all { isDocumentsUiPackage(it.packageName) }
}

/** Persistent record of what this module changed, so a restore is always possible. */
data class SwapRecord(
    val documentsUiPackage: String,
    val disabledByUs: List<String>,
    val enabledByUs: List<String>,
    val originalHandlers: List<String>,
    val startedAt: Long,
)

interface SwapJournal {
    fun load(): SwapRecord?
    fun save(record: SwapRecord)
    fun clear()
}

/** SharedPreferences-backed journal; survives crashes and reboots. */
class SharedPrefsSwapJournal(context: Context) : SwapJournal {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun load(): SwapRecord? {
        if (!prefs.contains(KEY_STARTED_AT)) return null
        return SwapRecord(
            documentsUiPackage = prefs.getString(KEY_DOCS_PACKAGE, "").orEmpty(),
            disabledByUs = prefs.getStringSet(KEY_DISABLED_BY_US, emptySet()).orEmpty().sorted(),
            enabledByUs = prefs.getStringSet(KEY_ENABLED_BY_US, emptySet()).orEmpty().sorted(),
            originalHandlers = prefs.getStringSet(KEY_ORIGINAL_HANDLERS, emptySet()).orEmpty().sorted(),
            startedAt = prefs.getLong(KEY_STARTED_AT, 0L),
        )
    }

    override fun save(record: SwapRecord) {
        prefs.edit()
            .putString(KEY_DOCS_PACKAGE, record.documentsUiPackage)
            .putStringSet(KEY_DISABLED_BY_US, record.disabledByUs.toSet())
            .putStringSet(KEY_ENABLED_BY_US, record.enabledByUs.toSet())
            .putStringSet(KEY_ORIGINAL_HANDLERS, record.originalHandlers.toSet())
            .putLong(KEY_STARTED_AT, record.startedAt)
            .apply()
    }

    override fun clear() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val PREFS_NAME = "picker_swap"
        const val KEY_DOCS_PACKAGE = "documents_ui_package"
        const val KEY_DISABLED_BY_US = "disabled_by_us"
        const val KEY_ENABLED_BY_US = "enabled_by_us"
        const val KEY_ORIGINAL_HANDLERS = "original_handlers"
        const val KEY_STARTED_AT = "started_at"
    }
}

enum class SwapFailureKind {
    NO_DOCUMENTS_UI,
    SECURITY,
    TIMEOUT,
    COMMAND_FAILED,
    VERIFY_FAILED,
    UNKNOWN,
}

sealed interface SwapResult {
    data object AlreadyDocumentsUi : SwapResult
    data class Success(
        val handlers: List<PickerHandler>,
        val disabledPackages: List<String>,
        val enabledDocumentsUi: Boolean,
    ) : SwapResult

    data class Failed(
        val kind: SwapFailureKind,
        val detail: String?,
        val rolledBack: Boolean,
    ) : SwapResult
}

sealed interface RestoreResult {
    data object NothingToRestore : RestoreResult
    data class Success(val restoredPackages: List<String>) : RestoreResult
    data class Partial(val restoredPackages: List<String>, val failedPackages: List<String>) : RestoreResult
}

val DOCUMENTS_UI_PACKAGES = listOf(
    "com.google.android.documentsui",
    "com.android.documentsui",
)

fun isDocumentsUiPackage(pkg: String): Boolean = pkg in DOCUMENTS_UI_PACKAGES

/**
 * Core logic for swapping the OEM document picker with the system DocumentsUI.
 *
 * Strategy: only packages returned by `pm query-activities` for
 * ACTION_OPEN_DOCUMENT_TREE are temporarily disabled with `pm disable-user`
 * (package level, because shell cannot change component state of system apps).
 * DocumentsUI is enabled if the OEM disabled it. Every step is verified by a
 * second query; on any failure the changes are rolled back.
 */
class PickerSwapManager(
    private val shellFactory: () -> ShellRunner,
    private val journal: SwapJournal,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val log: (String) -> Unit = {},
) {
    constructor(context: Context) : this(
        shellFactory = { ShizukuShellRunner() },
        journal = SharedPrefsSwapJournal(context.applicationContext),
        clock = { System.currentTimeMillis() },
        log = { DiagLog.i(TAG, it) },
    )

    fun loadRecord(): SwapRecord? = journal.load()

    suspend fun inspect(): PickerInspection = withShell { shell ->
        inspectWith(shell, detectUserId(shell))
    }

    suspend fun apply(): SwapResult = withShell { shell ->
        if (journal.load() != null) {
            return@withShell SwapResult.Failed(
                SwapFailureKind.VERIFY_FAILED, "a previous swap is still pending restore", false
            )
        }
        var userId = 0
        var record: SwapRecord? = null
        try {
            userId = detectUserId(shell)
            val before = inspectWith(shell, userId)
            val docsPkg = before.documentsUiPackage
            if (!before.documentsUiInstalled || docsPkg == null) {
                return@withShell SwapResult.Failed(SwapFailureKind.NO_DOCUMENTS_UI, null, false)
            }
            if (before.documentsUiActive && before.oemPackages.isEmpty()) {
                return@withShell SwapResult.AlreadyDocumentsUi
            }
            val disableList = before.oemPackages.filter { it != docsPkg && isEligibleForDisable(it) }
            if (disableList.isEmpty() && !before.documentsUiDisabled) {
                return@withShell SwapResult.Failed(
                    SwapFailureKind.VERIFY_FAILED, "no OEM picker handler found", false
                )
            }

            var rec = SwapRecord(
                documentsUiPackage = docsPkg,
                disabledByUs = emptyList(),
                enabledByUs = emptyList(),
                originalHandlers = before.handlers.map { it.component },
                startedAt = clock(),
            )
            journal.save(rec)
            record = rec

            if (before.documentsUiDisabled) {
                rec = rec.copy(enabledByUs = rec.enabledByUs + docsPkg)
                journal.save(rec)
                record = rec
                val result = shell.run(pm("enable", userId, docsPkg))
                if (!commandOk(result)) throw PickerCommandException("pm enable $docsPkg", result)
            }

            for (pkg in disableList) {
                rec = rec.copy(disabledByUs = rec.disabledByUs + pkg)
                journal.save(rec)
                record = rec
                val result = shell.run(pm("disable-user", userId, pkg))
                if (!commandOk(result)) throw PickerCommandException("pm disable-user $pkg", result)
            }

            val after = inspectWith(shell, userId)
            if (after.documentsUiActive && after.oemPackages.isEmpty()) {
                log("swap ok: disabled=${rec.disabledByUs} enabledDocs=${rec.enabledByUs}")
                return@withShell SwapResult.Success(
                    handlers = after.handlers,
                    disabledPackages = rec.disabledByUs,
                    enabledDocumentsUi = rec.enabledByUs.isNotEmpty(),
                )
            }

            log("swap verify failed: handlers=${after.handlers.map { it.component }}")
            val remaining = rollback(shell, userId, rec)
            SwapResult.Failed(
                SwapFailureKind.VERIFY_FAILED,
                "picker still not DocumentsUI",
                rolledBack = remaining.isEmpty(),
            )
        } catch (t: Throwable) {
            log("swap failed: ${t.javaClass.simpleName}: ${t.message}")
            val rec = record
            var rolledBack = false
            if (rec != null) {
                rolledBack = try {
                    rollback(shell, userId, rec).isEmpty()
                } catch (_: Throwable) {
                    false
                }
            }
            SwapResult.Failed(classify(t), t.message, rolledBack)
        }
    }

    suspend fun restore(): RestoreResult = withShell { shell ->
        val rec = journal.load() ?: return@withShell RestoreResult.NothingToRestore
        val userId = runCatching { detectUserId(shell) }.getOrDefault(0)
        val restored = mutableListOf<String>()

        val remainingDisabled = mutableListOf<String>()
        for (pkg in rec.disabledByUs) {
            val result = shell.run(pm("enable", userId, pkg))
            if (commandOk(result)) restored += pkg else remainingDisabled += pkg
        }

        val remainingEnabled = mutableListOf<String>()
        for (pkg in rec.enabledByUs) {
            val result = shell.run(pm("disable-user", userId, pkg))
            if (commandOk(result)) restored += pkg else remainingEnabled += pkg
        }

        if (remainingDisabled.isEmpty() && remainingEnabled.isEmpty()) {
            journal.clear()
            log("restore ok: $restored")
            RestoreResult.Success(restored)
        } else {
            journal.save(rec.copy(disabledByUs = remainingDisabled, enabledByUs = remainingEnabled))
            val failed = remainingDisabled + remainingEnabled
            log("restore partial: restored=$restored failed=$failed")
            RestoreResult.Partial(restored, failed)
        }
    }

    private suspend fun <T> withShell(block: suspend (ShellRunner) -> T): T {
        val shell = shellFactory()
        return try {
            block(shell)
        } finally {
            runCatching { shell.close() }
        }
    }

    private fun commandOk(result: ShellResult): Boolean {
        if (!result.ok) return false
        val output = result.output
        if (output.contains("Exception occurred") || output.contains("SecurityException")) return false
        return output.lineSequence().none { it.trim().startsWith("Error:") }
    }

    private suspend fun detectUserId(shell: ShellRunner): Int {
        val result = shell.run(listOf("am", "get-current-user"))
        if (commandOk(result)) {
            return result.output.trim().lineSequence().firstOrNull()?.trim()?.toIntOrNull() ?: 0
        }
        return 0
    }

    private suspend fun inspectWith(shell: ShellRunner, userId: Int): PickerInspection {
        val allResult = shell.run(listOf("pm", "list", "packages"))
        if (!commandOk(allResult)) throw PickerCommandException("pm list packages", allResult)
        val installed = parsePackages(allResult.output)

        val disabledResult = shell.run(listOf("pm", "list", "packages", "-d"))
        if (!commandOk(disabledResult)) throw PickerCommandException("pm list packages -d", disabledResult)
        val disabled = parsePackages(disabledResult.output)

        val query = shell.run(
            listOf(
                "pm", "query-activities", "--brief",
                "-a", ACTION_OPEN_DOCUMENT_TREE,
                "-c", CATEGORY_DEFAULT,
            )
        )
        val handlers = if (commandOk(query) || query.output.contains(NO_ACTIVITIES_MARKER, ignoreCase = true)) {
            parseQueryActivities(query.output)
        } else {
            throw PickerCommandException("pm query-activities", query)
        }

        val installedDocs = DOCUMENTS_UI_PACKAGES.filter { it in installed }
        val enabledDocs = installedDocs.firstOrNull { it !in disabled }
        val docsPkg = enabledDocs ?: installedDocs.firstOrNull()
        val docsDisabled = docsPkg != null && docsPkg in disabled
        val oemPackages = handlers
            .map { it.packageName }
            .distinct()
            .filter { it !in DOCUMENTS_UI_PACKAGES && it != SELF_PACKAGE && it !in EXCLUDED_PACKAGES }

        return PickerInspection(
            documentsUiInstalled = installedDocs.isNotEmpty(),
            documentsUiPackage = docsPkg,
            documentsUiDisabled = docsDisabled,
            handlers = handlers,
            oemPackages = oemPackages,
        )
    }

    private suspend fun rollback(shell: ShellRunner, userId: Int, rec: SwapRecord): List<String> {
        val failed = mutableListOf<String>()
        val remainingDisabled = mutableListOf<String>()
        for (pkg in rec.disabledByUs) {
            val result = shell.run(pm("enable", userId, pkg))
            if (!commandOk(result)) {
                remainingDisabled += pkg
                failed += pkg
            }
        }
        val remainingEnabled = mutableListOf<String>()
        for (pkg in rec.enabledByUs) {
            val result = shell.run(pm("disable-user", userId, pkg))
            if (!commandOk(result)) {
                remainingEnabled += pkg
                failed += pkg
            }
        }
        if (failed.isEmpty()) {
            journal.clear()
        } else {
            journal.save(rec.copy(disabledByUs = remainingDisabled, enabledByUs = remainingEnabled))
        }
        return failed
    }

    private fun classify(t: Throwable): SwapFailureKind = when {
        t is PickerCommandException -> when {
            t.result.exitCode == EXIT_TIMEOUT -> SwapFailureKind.TIMEOUT
            t.result.output.contains("SecurityException") ||
                t.result.output.contains("not allowed", ignoreCase = true) ||
                t.result.output.contains("protected from", ignoreCase = true) ||
                t.result.output.contains("Cannot disable", ignoreCase = true) -> SwapFailureKind.SECURITY

            else -> SwapFailureKind.COMMAND_FAILED
        }

        t is SecurityException -> SwapFailureKind.SECURITY
        t is TimeoutException -> SwapFailureKind.TIMEOUT
        t is IllegalStateException && t.message?.contains("Timed out", ignoreCase = true) == true ->
            SwapFailureKind.TIMEOUT

        else -> SwapFailureKind.UNKNOWN
    }

    private class PickerCommandException(val step: String, val result: ShellResult) :
        Exception("$step failed (exit=${result.exitCode}): ${result.output.trim().take(300)}")

    companion object {
        private const val TAG = "ShizukuPicker"
        private const val ACTION_OPEN_DOCUMENT_TREE = "android.intent.action.OPEN_DOCUMENT_TREE"
        private const val CATEGORY_DEFAULT = "android.intent.category.DEFAULT"
        private const val NO_ACTIVITIES_MARKER = "No activities found"
        private const val EXIT_TIMEOUT = 124
        private const val SELF_PACKAGE = "me.ishan.jellyfin_saf"

        private val EXCLUDED_PACKAGES = setOf(
            "android",
            "com.android.systemui",
            "com.android.intentresolver",
        )
        private val PACKAGE_NAME_REGEX = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")
        private val COMPONENT_LINE_REGEX =
            Regex("^([A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z0-9_]+)*)/([A-Za-z0-9_.$]+)$")

        private fun isEligibleForDisable(pkg: String): Boolean =
            pkg != SELF_PACKAGE && pkg !in DOCUMENTS_UI_PACKAGES && pkg !in EXCLUDED_PACKAGES &&
                PACKAGE_NAME_REGEX.matches(pkg)

        private fun pm(action: String, userId: Int, pkg: String): List<String> =
            listOf("pm", action, "--user", userId.toString(), pkg)

        /** Parses `pm list packages [-d]` output ("package:com.example"). */
        fun parsePackages(output: String): Set<String> = output.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("package:") }
            .map { it.removePrefix("package:").trim() }
            .filter { PACKAGE_NAME_REGEX.matches(it) }
            .toSet()

        /** Parses `pm query-activities --brief` output into handler list. */
        fun parseQueryActivities(output: String): List<PickerHandler> = output.lineSequence()
            .map { it.trim() }
            .mapNotNull { line ->
                val match = COMPONENT_LINE_REGEX.matchEntire(line) ?: return@mapNotNull null
                val pkg = match.groupValues[1]
                if (!PACKAGE_NAME_REGEX.matches(pkg)) return@mapNotNull null
                PickerHandler("$pkg/${match.groupValues[2]}", pkg)
            }
            .distinctBy { it.component }
            .toList()
    }
}
