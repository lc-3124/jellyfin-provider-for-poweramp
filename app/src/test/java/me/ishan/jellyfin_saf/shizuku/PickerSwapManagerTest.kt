// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf.shizuku

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val DOCS_PKG = "com.google.android.documentsui"
private val OEM_PKG = "com.oplus.filemanager"
private val OEM2_PKG = "com.heytap.filemanager"
private val DOCS_HANDLER = PickerHandler(
    "$DOCS_PKG/com.android.documentsui.picker.PickActivity", DOCS_PKG
)
private val OEM_HANDLER = PickerHandler(
    "$OEM_PKG/com.oplus.filemanager.SafPickerActivity", OEM_PKG
)
private val OEM2_HANDLER = PickerHandler(
    "$OEM2_PKG/com.heytap.filemanager.SafPickerActivity", OEM2_PKG
)

private class MemoryJournal : SwapJournal {
    var record: SwapRecord? = null
    var saveCount = 0
    override fun load(): SwapRecord? = record
    override fun save(record: SwapRecord) {
        this.record = record
        saveCount++
    }

    override fun clear() {
        record = null
    }
}

/** Simulates the package manager shell surface used by PickerSwapManager. */
private class FakeDevice(
    val installed: MutableSet<String> = mutableSetOf(DOCS_PKG, OEM_PKG, OEM2_PKG, "com.maxmpz.audioplayer"),
    val disabled: MutableSet<String> = mutableSetOf(),
    val handlers: MutableList<PickerHandler> = mutableListOf(OEM_HANDLER),
    val persistentHandlers: MutableList<PickerHandler> = mutableListOf(),
    val failOn: MutableMap<String, ShellResult> = mutableMapOf(),
    val userId: Int = 0,
) : ShellRunner {
    val commands = mutableListOf<List<String>>()

    override suspend fun run(argv: List<String>): ShellResult {
        commands += argv
        val key = argv.joinToString(" ")
        failOn[key]?.let { return it }
        if (argv == listOf("am", "get-current-user")) return ShellResult(0, userId.toString())
        if (argv == listOf("pm", "list", "packages")) {
            return ShellResult(0, installed.joinToString("\n") { "package:$it" })
        }
        if (argv == listOf("pm", "list", "packages", "-d")) {
            return ShellResult(0, disabled.joinToString("\n") { "package:$it" })
        }
        if (argv.size >= 2 && argv[0] == "pm" && argv[1] == "query-activities") {
            val visible = buildList {
                if (DOCS_PKG in installed && DOCS_PKG !in disabled) add(DOCS_HANDLER)
                addAll(handlers.filter { it.packageName !in disabled })
                addAll(persistentHandlers)
            }.distinctBy { it.component }
            if (visible.isEmpty()) return ShellResult(0, "No activities found")
            val text = buildString {
                appendLine("${visible.size} activities found:")
                visible.forEachIndexed { index, handler ->
                    appendLine("  Activity #$index:")
                    appendLine("    priority=100 preferredOrder=0 match=0x108000 specificIndex=-1 isDefault=true")
                    appendLine("    ${handler.component}")
                }
            }
            return ShellResult(0, text)
        }
        if (argv.size == 5 && argv[0] == "pm" && argv[2] == "--user" &&
            (argv[1] == "disable-user" || argv[1] == "enable")
        ) {
            val pkg = argv[4]
            if (pkg !in installed) return ShellResult(1, "Error: package not found: $pkg")
            return if (argv[1] == "disable-user") {
                disabled += pkg
                ShellResult(0, "Package $pkg new state: disabled-user")
            } else {
                disabled -= pkg
                ShellResult(0, "Package $pkg new state: enabled")
            }
        }
        return ShellResult(1, "unknown command: $key")
    }
}

class PickerSwapManagerTest {

    private fun manager(
        device: FakeDevice,
        journal: MemoryJournal,
    ): PickerSwapManager = PickerSwapManager(
        shellFactory = { device },
        journal = journal,
        clock = { 1234L },
        log = {},
    )

    @Test
    fun parseQueryActivities_parsesBriefOutput() {
        val output = """
            2 activities found:
              Activity #0:
                priority=100 preferredOrder=0 match=0x108000 specificIndex=-1 isDefault=true
                com.oplus.filemanager/com.oplus.filemanager.SafPickerActivity
              Activity #1:
                priority=100 preferredOrder=0 match=0x108000 specificIndex=-1 isDefault=true
                com.google.android.documentsui/com.android.documentsui.picker.PickActivity
        """.trimIndent()
        val parsed = PickerSwapManager.parseQueryActivities(output)
        assertEquals(
            listOf(
                "$OEM_PKG/com.oplus.filemanager.SafPickerActivity",
                "$DOCS_PKG/com.android.documentsui.picker.PickActivity",
            ),
            parsed.map { it.component }
        )
        assertEquals(listOf(OEM_PKG, DOCS_PKG), parsed.map { it.packageName })
    }

    @Test
    fun parseQueryActivities_handlesEmptyAndDedupes() {
        assertTrue(PickerSwapManager.parseQueryActivities("No activities found").isEmpty())
        val duplicated = """
            Activity #0:
              com.example.picker/com.example.picker.PickActivity
            Activity #1:
              com.example.picker/com.example.picker.PickActivity
            Activity #2:
              com.example.picker/.PickActivity
        """.trimIndent()
        val parsed = PickerSwapManager.parseQueryActivities(duplicated)
        assertEquals(2, parsed.size)
        assertEquals("com.example.picker", parsed[0].packageName)
        assertEquals("com.example.picker/.PickActivity", parsed[1].component)
    }

    @Test
    fun parsePackages_filtersInvalidLines() {
        val output = """
            package:com.google.android.documentsui
            package:com.oplus.filemanager
            Warning: something
            package:
            package:bad name
        """.trimIndent()
        assertEquals(setOf(DOCS_PKG, OEM_PKG), PickerSwapManager.parsePackages(output))
    }

    @Test
    fun parseShellResult_parsesExitAndBody() {
        val result = parseShellResult("exit=0\nPackage x new state: disabled-user")
        assertEquals(0, result.exitCode)
        assertTrue(result.ok)
        assertEquals("Package x new state: disabled-user", result.output)

        val failed = parseShellResult("exit=124\ntimed out after 8s\nNo activities found")
        assertEquals(124, failed.exitCode)
        assertFalse(failed.ok)
        assertTrue(failed.output.contains("timed out"))

        val malformed = parseShellResult("garbage")
        assertEquals(-1, malformed.exitCode)
        assertEquals("garbage", malformed.output)
    }

    @Test
    fun inspect_reportsOemPickerAndInstalledDocumentsUi() = runBlocking {
        val device = FakeDevice()
        val inspection = manager(device, MemoryJournal()).inspect()
        assertTrue(inspection.documentsUiInstalled)
        assertEquals(DOCS_PKG, inspection.documentsUiPackage)
        assertFalse(inspection.documentsUiDisabled)
        assertFalse(inspection.documentsUiActive)
        assertEquals(listOf(OEM_PKG), inspection.oemPackages)
        assertTrue(device.commands.first() == listOf("am", "get-current-user"))
    }

    @Test
    fun apply_swapsOemPickerAndRestoreBringsItBack() = runBlocking {
        val device = FakeDevice()
        val journal = MemoryJournal()
        val manager = manager(device, journal)

        val result = manager.apply()
        assertTrue("expected success but was $result", result is SwapResult.Success)
        result as SwapResult.Success
        assertEquals(listOf(OEM_PKG), result.disabledPackages)
        assertFalse(result.enabledDocumentsUi)
        assertEquals(setOf(OEM_PKG), device.disabled)
        assertTrue(result.handlers.all { it.packageName == DOCS_PKG })
        assertNotNull(journal.record)
        assertEquals(listOf(OEM_PKG), journal.record?.disabledByUs)
        assertEquals(1234L, journal.record?.startedAt)
        assertTrue(
            device.commands.contains(
                listOf("pm", "disable-user", "--user", "0", OEM_PKG)
            )
        )

        val restore = manager.restore()
        assertTrue("expected restore success but was $restore", restore is RestoreResult.Success)
        assertTrue(device.disabled.isEmpty())
        assertNull(journal.record)
        assertTrue(device.commands.contains(listOf("pm", "enable", "--user", "0", OEM_PKG)))
    }

    @Test
    fun apply_usesCurrentUserId() = runBlocking {
        val device = FakeDevice(userId = 10)
        val result = manager(device, MemoryJournal()).apply()
        assertTrue(result is SwapResult.Success)
        assertTrue(device.commands.contains(listOf("pm", "disable-user", "--user", "10", OEM_PKG)))
    }

    @Test
    fun apply_failsWithoutChangesWhenDocumentsUiMissing() = runBlocking {
        val device = FakeDevice(installed = mutableSetOf(OEM_PKG, "com.maxmpz.audioplayer"))
        val journal = MemoryJournal()
        val result = manager(device, journal).apply()
        assertTrue(result is SwapResult.Failed)
        result as SwapResult.Failed
        assertEquals(SwapFailureKind.NO_DOCUMENTS_UI, result.kind)
        assertFalse(result.rolledBack)
        assertTrue(device.disabled.isEmpty())
        assertNull(journal.record)
        assertFalse(device.commands.any { it.getOrNull(1) == "disable-user" })
    }

    @Test
    fun apply_reportsAlreadyDocumentsUi() = runBlocking {
        val device = FakeDevice(handlers = mutableListOf())
        val journal = MemoryJournal()
        val result = manager(device, journal).apply()
        assertEquals(SwapResult.AlreadyDocumentsUi, result)
        assertFalse(device.commands.any { it.getOrNull(1) == "disable-user" })
        assertNull(journal.record)
    }

    @Test
    fun apply_enablesDisabledDocumentsUiAndRestoreDisablesItAgain() = runBlocking {
        val device = FakeDevice(disabled = mutableSetOf(DOCS_PKG))
        val journal = MemoryJournal()
        val manager = manager(device, journal)

        val result = manager.apply()
        assertTrue("expected success but was $result", result is SwapResult.Success)
        result as SwapResult.Success
        assertTrue(result.enabledDocumentsUi)
        assertEquals(listOf(OEM_PKG), result.disabledPackages)
        assertEquals(setOf(OEM_PKG), device.disabled)
        assertEquals(listOf(DOCS_PKG), journal.record?.enabledByUs)
        assertTrue(device.commands.contains(listOf("pm", "enable", "--user", "0", DOCS_PKG)))

        val restore = manager.restore()
        assertTrue("expected restore success but was $restore", restore is RestoreResult.Success)
        assertEquals(setOf(DOCS_PKG), device.disabled)
        assertTrue(device.commands.contains(listOf("pm", "disable-user", "--user", "0", DOCS_PKG)))
        assertNull(journal.record)
    }

    @Test
    fun apply_rollsBackAndClassifiesSecurityException() = runBlocking {
        val device = FakeDevice(
            failOn = mutableMapOf(
                "pm disable-user --user 0 $OEM_PKG" to ShellResult(
                    1,
                    "Exception occurred: java.lang.SecurityException: Package $OEM_PKG is protected from disable"
                )
            )
        )
        val journal = MemoryJournal()
        val result = manager(device, journal).apply()
        assertTrue(result is SwapResult.Failed)
        result as SwapResult.Failed
        assertEquals(SwapFailureKind.SECURITY, result.kind)
        assertTrue(result.rolledBack)
        assertTrue(device.disabled.isEmpty())
        assertNull(journal.record)
        assertTrue(device.commands.contains(listOf("pm", "enable", "--user", "0", OEM_PKG)))
    }

    @Test
    fun apply_rollsBackWhenVerificationStillSeesOemPicker() = runBlocking {
        val device = FakeDevice(persistentHandlers = mutableListOf(OEM_HANDLER))
        val journal = MemoryJournal()
        val result = manager(device, journal).apply()
        assertTrue(result is SwapResult.Failed)
        result as SwapResult.Failed
        assertEquals(SwapFailureKind.VERIFY_FAILED, result.kind)
        assertTrue(result.rolledBack)
        assertTrue(device.disabled.isEmpty())
        assertNull(journal.record)
    }

    @Test
    fun apply_timesOutWhenCommandReturns124() = runBlocking {
        val device = FakeDevice(
            failOn = mutableMapOf(
                "pm disable-user --user 0 $OEM_PKG" to ShellResult(124, "timed out after 8s")
            )
        )
        val journal = MemoryJournal()
        val result = manager(device, journal).apply()
        assertTrue(result is SwapResult.Failed)
        result as SwapResult.Failed
        assertEquals(SwapFailureKind.TIMEOUT, result.kind)
        assertTrue(result.rolledBack)
        assertNull(journal.record)
    }

    @Test
    fun apply_keepsJournalWhenRollbackFails_restoreCanFinishLater() = runBlocking {
        val device = FakeDevice(
            failOn = mutableMapOf(
                "pm disable-user --user 0 $OEM_PKG" to ShellResult(1, "SecurityException"),
                "pm enable --user 0 $OEM_PKG" to ShellResult(1, "temporary failure"),
            )
        )
        val journal = MemoryJournal()
        val manager = manager(device, journal)
        val result = manager.apply()
        assertTrue(result is SwapResult.Failed)
        result as SwapResult.Failed
        assertFalse(result.rolledBack)
        assertEquals(listOf(OEM_PKG), journal.record?.disabledByUs)

        device.failOn.clear()
        val restore = manager.restore()
        assertTrue("expected restore success but was $restore", restore is RestoreResult.Success)
        assertTrue(device.disabled.isEmpty())
        assertNull(journal.record)
    }

    @Test
    fun restore_partialFailureKeepsRemainingPackages() = runBlocking {
        val device = FakeDevice(handlers = mutableListOf(OEM_HANDLER, OEM2_HANDLER))
        val journal = MemoryJournal()
        val manager = manager(device, journal)
        val applied = manager.apply()
        assertTrue("expected success but was $applied", applied is SwapResult.Success)
        assertEquals(setOf(OEM_PKG, OEM2_PKG), device.disabled)

        device.failOn["pm enable --user 0 $OEM2_PKG"] = ShellResult(1, "temporary failure")
        val partial = manager.restore()
        assertTrue("expected partial but was $partial", partial is RestoreResult.Partial)
        partial as RestoreResult.Partial
        assertEquals(listOf(OEM2_PKG), partial.failedPackages)
        assertEquals(listOf(OEM_PKG), partial.restoredPackages)
        assertEquals(setOf(OEM2_PKG), device.disabled)
        assertEquals(listOf(OEM2_PKG), journal.record?.disabledByUs)

        device.failOn.clear()
        val restored = manager.restore()
        assertTrue(restored is RestoreResult.Success)
        assertTrue(device.disabled.isEmpty())
        assertNull(journal.record)
    }

    @Test
    fun restore_returnsNothingWithoutJournal() = runBlocking {
        val device = FakeDevice()
        val result = manager(device, MemoryJournal()).restore()
        assertEquals(RestoreResult.NothingToRestore, result)
        assertTrue(device.commands.isEmpty())
    }

    @Test
    fun apply_refusesWhenJournalAlreadyActive() = runBlocking {
        val device = FakeDevice()
        val journal = MemoryJournal().apply {
            record = SwapRecord(DOCS_PKG, listOf(OEM_PKG), emptyList(), emptyList(), 1L)
        }
        val result = manager(device, journal).apply()
        assertTrue(result is SwapResult.Failed)
        assertTrue(device.commands.isEmpty())
        assertEquals(listOf(OEM_PKG), journal.record?.disabledByUs)
    }
}
