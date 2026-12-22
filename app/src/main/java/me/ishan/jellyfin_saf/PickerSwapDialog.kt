// SPDX-License-Identifier: GPL-3.0-only

package me.ishan.jellyfin_saf

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.ishan.jellyfin_saf.shizuku.PickerInspection
import me.ishan.jellyfin_saf.shizuku.PickerSwapManager
import me.ishan.jellyfin_saf.shizuku.RestoreResult
import me.ishan.jellyfin_saf.shizuku.ShizukuController
import me.ishan.jellyfin_saf.shizuku.ShizukuStatus
import me.ishan.jellyfin_saf.shizuku.SwapFailureKind
import me.ishan.jellyfin_saf.shizuku.SwapResult
import me.ishan.jellyfin_saf.shizuku.rememberShizukuStatus
import me.ishan.jellyfin_saf.ui.theme.AppAlertDialog

private const val POWERAMP_PACKAGE = "com.maxmpz.audioplayer"
private const val SHIZUKU_DOWNLOAD_URL = "https://shizuku.rikka.app/download/"

@Composable
fun PickerSwapDialog(t: UiStrings, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val shizukuStatus = rememberShizukuStatus()
    val manager = remember { PickerSwapManager(context) }

    var record by remember { mutableStateOf(manager.loadRecord()) }
    var inspection by remember { mutableStateOf<PickerInspection?>(null) }
    var inspecting by remember { mutableStateOf(false) }
    var inspectError by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var swapResult by remember { mutableStateOf<SwapResult?>(null) }
    var restoreMessage by remember { mutableStateOf<String?>(null) }
    var showConfirm by remember { mutableStateOf(false) }

    val ready = shizukuStatus is ShizukuStatus.Ready

    LaunchedEffect(shizukuStatus, record) {
        if (shizukuStatus is ShizukuStatus.Ready) {
            inspecting = true
            inspectError = null
            try {
                inspection = manager.inspect()
            } catch (e: Throwable) {
                inspection = null
                inspectError = e.message ?: e.javaClass.simpleName
            } finally {
                inspecting = false
            }
        } else {
            inspection = null
            inspectError = null
        }
    }

    fun openShizuku() {
        val intent = context.packageManager.getLaunchIntentForPackage(ShizukuController.SHIZUKU_PACKAGE)
        if (intent != null) {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun openPoweramp() {
        val intent = context.packageManager.getLaunchIntentForPackage(POWERAMP_PACKAGE)
        if (intent != null) {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    val doSwap: () -> Unit = {
        showConfirm = false
        busy = true
        swapResult = null
        restoreMessage = null
        scope.launch {
            val result = try {
                manager.apply()
            } catch (e: Throwable) {
                SwapResult.Failed(SwapFailureKind.UNKNOWN, e.message ?: e.javaClass.simpleName, false)
            }
            record = manager.loadRecord()
            swapResult = result
            busy = false
        }
    }

    val doRestore: () -> Unit = {
        busy = true
        restoreMessage = null
        swapResult = null
        val pending = record?.let { it.disabledByUs + it.enabledByUs }.orEmpty()
        scope.launch {
            val result = try {
                manager.restore()
            } catch (_: Throwable) {
                RestoreResult.Partial(emptyList(), pending)
            }
            record = manager.loadRecord()
            restoreMessage = when (result) {
                RestoreResult.NothingToRestore -> t.pickerFixRestoreSuccess
                is RestoreResult.Success -> t.pickerFixRestoreSuccess
                is RestoreResult.Partial -> t.pickerFixRestorePartial(result.failedPackages.joinToString(", "))
            }
            busy = false
        }
    }

    val currentInspection = inspection
    if (showConfirm && currentInspection != null) {
        val names = currentInspection.oemPackages.joinToString(", ") { appLabel(context, it) }
        AppAlertDialog(
            onDismissRequest = { if (!busy) showConfirm = false },
            title = { Text(t.pickerFixSwapConfirmTitle) },
            text = {
                Column {
                    Text(t.pickerFixSwapConfirmBody(names))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = t.pickerFixSwapConfirmNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = doSwap, enabled = !busy) { Text(t.pickerFixConfirmSwap) }
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }, enabled = !busy) { Text(t.cancel) }
            }
        )
        return
    }

    AppAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(t.pickerFixTitle) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = t.pickerFixIntro,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = t.pickerFixShizukuLabel(shizukuLabel(t, shizukuStatus)),
                    style = MaterialTheme.typography.bodyMedium
                )

                when (shizukuStatus) {
                    ShizukuStatus.NotInstalled -> {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { runCatching { uriHandler.openUri(SHIZUKU_DOWNLOAD_URL) } },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(t.pickerFixOpenDownload) }
                    }

                    ShizukuStatus.NotRunning,
                    ShizukuStatus.VersionTooLow,
                    ShizukuStatus.PermissionBlocked -> {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { openShizuku() },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(t.pickerFixOpenShizuku) }
                    }

                    ShizukuStatus.PermissionDenied -> {
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { ShizukuController.requestPermission() },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(t.pickerFixGrant) }
                    }

                    is ShizukuStatus.Ready -> {
                        Spacer(modifier = Modifier.height(10.dp))
                        when {
                            inspecting -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp), strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = t.pickerFixWorking,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }

                            inspectError != null -> {
                                Text(
                                    text = t.pickerFixInspectFailed(inspectError.orEmpty()),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            currentInspection != null -> {
                                val pickerNames = currentInspection.handlers
                                    .map { appLabel(context, it.packageName) }
                                    .distinct()
                                    .joinToString(", ")
                                Text(
                                    text = t.pickerFixCurrentPicker(
                                        pickerNames.ifBlank { t.pickerFixCurrentPickerNone }
                                    ),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                when {
                                    currentInspection.documentsUiActive &&
                                        currentInspection.oemPackages.isEmpty() -> {
                                        if (record == null) {
                                            Text(
                                                text = t.pickerFixAlreadyDocumentsUi,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }

                                    !currentInspection.documentsUiInstalled -> {
                                        Text(
                                            text = t.pickerFixNoDocumentsUi,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }

                                    record == null && swapResult !is SwapResult.Success -> {
                                        Button(
                                            onClick = { showConfirm = true },
                                            enabled = !busy,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(if (busy) t.pickerFixWorking else t.pickerFixSwap)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                swapResult?.let { result ->
                    Spacer(modifier = Modifier.height(12.dp))
                    when (result) {
                        SwapResult.AlreadyDocumentsUi -> Text(
                            text = t.pickerFixAlreadyDocumentsUi,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )

                        is SwapResult.Success -> {
                            Text(
                                text = t.pickerFixSwapSuccess,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = t.pickerFixSwapSuccessHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = doRestore,
                                enabled = !busy && ready,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (busy) t.pickerFixWorking else t.pickerFixRestore)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = { openPoweramp() },
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(vertical = 8.dp)
                            ) { Text(t.pickerFixOpenPoweramp) }
                        }

                        is SwapResult.Failed -> {
                            val reason = errorText(t, result.kind) +
                                result.detail?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                            Text(
                                text = t.pickerFixFailed(reason),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                val currentRecord = record
                if (currentRecord != null && swapResult !is SwapResult.Success) {
                    val pendingNames = (currentRecord.disabledByUs + currentRecord.enabledByUs)
                        .distinct()
                        .joinToString(", ") { appLabel(context, it) }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = t.pickerFixPendingTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (pendingNames.isNotBlank()) {
                        Text(
                            text = t.pickerFixPendingBody(pendingNames),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    if (ready) {
                        Button(
                            onClick = doRestore,
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (busy) t.pickerFixWorking else t.pickerFixRestore)
                        }
                    } else {
                        Text(
                            text = t.pickerFixRestoreNeedShizuku,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = doRestore,
                            enabled = false,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(t.pickerFixRestore) }
                    }
                }

                restoreMessage?.let { message ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text(t.close) }
        }
    )
}

private fun appLabel(context: Context, pkg: String): String = try {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString().ifBlank { pkg }
} catch (_: Throwable) {
    pkg
}

private fun shizukuLabel(t: UiStrings, status: ShizukuStatus): String = when (status) {
    ShizukuStatus.NotInstalled -> t.pickerFixStatusNotInstalled
    ShizukuStatus.NotRunning -> t.pickerFixStatusNotRunning
    ShizukuStatus.VersionTooLow -> t.pickerFixStatusVersionLow
    ShizukuStatus.PermissionDenied -> t.pickerFixStatusDenied
    ShizukuStatus.PermissionBlocked -> t.pickerFixStatusBlocked
    is ShizukuStatus.Ready -> if (status.uid == 0) {
        t.pickerFixStatusReadyRoot
    } else {
        t.pickerFixStatusReadyAdb
    }
}

private fun errorText(t: UiStrings, kind: SwapFailureKind): String = when (kind) {
    SwapFailureKind.NO_DOCUMENTS_UI -> t.pickerFixErrorNoDocumentsUi
    SwapFailureKind.SECURITY -> t.pickerFixErrorSecurity
    SwapFailureKind.TIMEOUT -> t.pickerFixErrorTimeout
    SwapFailureKind.COMMAND_FAILED -> t.pickerFixErrorCommand
    SwapFailureKind.VERIFY_FAILED -> t.pickerFixErrorVerify
    SwapFailureKind.UNKNOWN -> t.pickerFixErrorUnknown
}
