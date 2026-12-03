package com.island.phone.app.settings.system

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.island.phone.IslandApplication
import com.island.phone.app.settings.SettingsActionRow
import com.island.phone.app.settings.SettingsGap
import com.island.phone.app.settings.SettingsGroup
import com.island.phone.app.settings.SettingsPage
import com.island.phone.data.settings.ApiStore
import com.island.phone.data.settings.ApiTransfer
import com.island.phone.system.backup.BackupPreview
import com.island.phone.system.backup.BackupProblem
import com.island.phone.system.backup.ImportMode
import com.island.phone.system.backup.ImportResult
import com.island.phone.system.backup.PreviewResult
import com.island.phone.system.backup.ProblemKind
import com.island.phone.system.backup.RejectReason
import com.island.phone.system.restartApp
import com.island.phone.ui.dialog.IosActionSheet
import com.island.phone.ui.dialog.IosAlertDialog
import com.island.phone.ui.dialog.IosConfirmDialog
import com.island.phone.ui.dialog.IosToast
import com.island.phone.ui.dialog.SheetAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun stamp(): String = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())

private fun rejectText(reason: RejectReason): String = when (reason) {
    RejectReason.NOT_A_BACKUP -> "这不是岛屿机的备份文件"
    RejectReason.BROKEN_DATA -> "备份文件已损坏"
    RejectReason.BACKUP_TOO_NEW -> "备份来自更新的版本，请先更新"
    RejectReason.VERSION_MISMATCH_FOR_MERGE -> "备份版本和现在不同，请选择覆盖"
    RejectReason.READ_FAILED -> "读取文件失败"
    RejectReason.HAS_PROBLEMS -> "备份里有对不上的内容"
    RejectReason.SAFETY_BACKUP_FAILED -> "导入前给现在的数据做备份失败，已取消，现有数据没有动"
}

private fun problemText(problem: BackupProblem): String = when (problem.kind) {
    ProblemKind.GRANT_UNKNOWN_APP -> "授权里的 App 不存在 ${problem.count} 条"
    ProblemKind.GRANT_MISSING_OWNER -> "授权里的角色不存在 ${problem.count} 条"
    ProblemKind.VECTOR_MISMATCH -> "向量模型对不上 ${problem.count} 条"
}

private fun previewText(preview: BackupPreview): String {
    val lines = ArrayList<String>()
    lines.add("记忆 ${preview.memories} 条")
    lines.add("预设 ${preview.presets} 套")
    lines.add("世界书挂载 ${preview.mounts} 个")
    if (preview.conflicts > 0) lines.add("编号重复 ${preview.conflicts} 条，自动重编")
    if (preview.problems.isNotEmpty()) {
        lines.add("")
        preview.problems.forEach { lines.add(problemText(it)) }
    }
    return lines.joinToString("\n")
}

@Composable
fun BackupScreen(onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val app = context as IslandApplication
    val apiStore = remember { ApiStore(context) }
    val scope = rememberCoroutineScope()

    var busy by remember { mutableStateOf(false) }
    var toastOn by remember { mutableStateOf(false) }
    var toastText by remember { mutableStateOf("") }
    var pendingBackup by remember { mutableStateOf<Uri?>(null) }
    var pendingApi by remember { mutableStateOf<Uri?>(null) }
    var alertOn by remember { mutableStateOf(false) }
    var alertTitle by remember { mutableStateOf("") }
    var alertMessage by remember { mutableStateOf("") }
    var restartOn by remember { mutableStateOf(false) }
    var previewOn by remember { mutableStateOf(false) }
    var previewUri by remember { mutableStateOf<Uri?>(null) }
    var previewMode by remember { mutableStateOf<ImportMode?>(null) }
    var previewData by remember { mutableStateOf<BackupPreview?>(null) }
    var exportConfirmOn by remember { mutableStateOf(false) }

    val showToast: (String) -> Unit = {
        toastText = it
        toastOn = true
    }

    val exportBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                val ok = app.backupManager.exportTo(uri)
                busy = false
                showToast(if (ok) "已导出" else "导出失败")
            }
        }
    }
    val pickBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingBackup = uri
    }
    val exportApi = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val text = ApiTransfer.export(apiStore)
                        val out = context.contentResolver.openOutputStream(uri) ?: error("cannot open")
                        out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                    }.isSuccess
                }
                busy = false
                showToast(if (ok) "已导出" else "导出失败")
            }
        }
    }
    val pickApi = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingApi = uri
    }

    val runBackupImport: (Uri, ImportMode, Boolean) -> Unit = { uri, mode, skipProblems ->
        scope.launch {
            busy = true
            val result = app.backupManager.importFrom(uri, mode, skipProblems)
            busy = false
            when (result) {
                ImportResult.NeedRestart -> restartOn = true
                ImportResult.Merged -> showToast("已合并")
                is ImportResult.Rejected -> {
                    alertTitle = "导入失败"
                    alertMessage = rejectText(result.reason)
                    alertOn = true
                }
            }
        }
    }

    // 导入前先检查一遍，再弹出居中的检查结果让用户确认
    val startPreview: (Uri, ImportMode) -> Unit = { uri, mode ->
        scope.launch {
            busy = true
            val result = app.backupManager.preview(uri, mode)
            busy = false
            when (result) {
                is PreviewResult.Ready -> {
                    previewUri = uri
                    previewMode = mode
                    previewData = result.preview
                    previewOn = true
                }
                is PreviewResult.Rejected -> {
                    alertTitle = "导入失败"
                    alertMessage = rejectText(result.reason)
                    alertOn = true
                }
            }
        }
    }

    val runApiImport: (Uri, Boolean) -> Unit = { uri, overwrite ->
        scope.launch {
            busy = true
            val count = withContext(Dispatchers.IO) {
                runCatching {
                    val input = context.contentResolver.openInputStream(uri) ?: error("cannot open")
                    val raw = input.use { String(it.readBytes(), Charsets.UTF_8) }
                    ApiTransfer.import(apiStore, raw, overwrite)
                }.getOrDefault(-1)
            }
            busy = false
            if (count < 0) {
                alertTitle = "导入失败"
                alertMessage = "这不是岛屿机的 API 文件"
                alertOn = true
            } else {
                showToast("已导入 $count 个预设")
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        SettingsPage(title = "备份与迁移", largeTitle = false, backText = "系统设置", onBack = onBack) {
            Spacer(Modifier.height(20.dp))
            SettingsGroup {
                SettingsActionRow(title = "导出备份", enabled = !busy, divider = true) {
                    exportConfirmOn = true
                }
                SettingsActionRow(title = "导入备份", enabled = !busy) {
                    pickBackup.launch(arrayOf("*/*"))
                }
            }
            SettingsGap()
            SettingsGroup {
                SettingsActionRow(title = "导出 API", enabled = !busy, divider = true) {
                    exportApi.launch("island-api-${stamp()}.json")
                }
                SettingsActionRow(title = "导入 API", enabled = !busy) {
                    pickApi.launch(arrayOf("*/*"))
                }
            }
        }

        IosConfirmDialog(
            visible = exportConfirmOn,
            title = "导出备份",
            message = "备份里有你的全部内容，包括接口密钥，请自己收好，不要发给别人",
            cancelText = "取消",
            confirmText = "继续导出",
            destructive = false,
            onConfirm = {
                exportConfirmOn = false
                exportBackup.launch("island-backup-${stamp()}.zip")
            },
            onDismiss = { exportConfirmOn = false },
        )

        val backupUri = pendingBackup
        IosActionSheet(
            visible = backupUri != null,
            actions = if (backupUri == null) {
                emptyList()
            } else {
                listOf(
                    SheetAction(title = "合并到现有数据") {
                        pendingBackup = null
                        startPreview(backupUri, ImportMode.MERGE)
                    },
                    SheetAction(title = "覆盖现有数据", destructive = true) {
                        pendingBackup = null
                        startPreview(backupUri, ImportMode.OVERWRITE)
                    },
                )
            },
            cancelText = "取消",
            onDismiss = { pendingBackup = null },
        )

        val apiUri = pendingApi
        IosActionSheet(
            visible = apiUri != null,
            actions = if (apiUri == null) {
                emptyList()
            } else {
                listOf(
                    SheetAction(title = "合并到现有预设") {
                        pendingApi = null
                        runApiImport(apiUri, false)
                    },
                    SheetAction(title = "覆盖现有预设", destructive = true) {
                        pendingApi = null
                        runApiImport(apiUri, true)
                    },
                )
            },
            cancelText = "取消",
            onDismiss = { pendingApi = null },
        )

        val preview = previewData
        val hasProblems = preview?.hasProblems == true
        IosConfirmDialog(
            visible = previewOn && preview != null,
            title = "导入前检查",
            message = if (preview == null) "" else previewText(preview),
            cancelText = if (hasProblems) "取消导入" else "取消",
            confirmText = if (hasProblems) "跳过并继续" else "继续",
            destructive = previewMode == ImportMode.OVERWRITE,
            onConfirm = {
                previewOn = false
                val uri = previewUri
                val mode = previewMode
                if (uri != null && mode != null) runBackupImport(uri, mode, hasProblems)
            },
            onDismiss = { previewOn = false },
        )

        IosAlertDialog(
            visible = alertOn,
            title = alertTitle,
            message = alertMessage,
            okText = "好",
            onDismiss = { alertOn = false },
        )

        IosAlertDialog(
            visible = restartOn,
            title = "导入完成",
            message = "",
            okText = "重新打开",
            onDismiss = {
                restartOn = false
                restartApp(context)
            },
        )

        IosToast(visible = toastOn, text = toastText, onDismiss = { toastOn = false })
    }
}
