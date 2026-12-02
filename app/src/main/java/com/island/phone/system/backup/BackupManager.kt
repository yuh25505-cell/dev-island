package com.island.phone.system.backup

import android.content.Context
import android.net.Uri
import com.island.phone.data.db.DB_NAME
import com.island.phone.data.db.DB_VERSION
import com.island.phone.data.db.IslandDatabase
import com.island.phone.data.files.autoBackupDir
import com.island.phone.data.files.mediaDir
import com.island.phone.data.files.settingsFile
import com.island.phone.data.preset.PresetMigrator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private const val MANIFEST_ENTRY = "manifest.json"
private const val DB_ENTRY = "island.db"
private const val SETTINGS_ENTRY = "settings.preferences_pb"
private const val MEDIA_PREFIX = "media/"
private const val BACKUP_FORMAT = "island-backup"
private const val KEEP_AUTO_BACKUPS = 3

// 清单里记下「预设迁移状态」的键，覆盖导入时把它一起恢复
private const val MANIFEST_PRESET_STATE = "presetMigration"

private class Checked(val reject: RejectReason?, val manifest: JSONObject?)

class BackupManager(
    private val context: Context,
    private val database: IslandDatabase,
) {

    suspend fun exportTo(target: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val stream = context.contentResolver.openOutputStream(target)
                ?: error("cannot open target")
            stream.use { writeZip(it) }
        }.isSuccess
    }

    suspend fun autoBackup(): File? = withContext(Dispatchers.IO) {
        val dir = context.autoBackupDir()
        val file = File(dir, "backup-${System.currentTimeMillis()}.zip")
        val ok = runCatching { file.outputStream().use { writeZip(it) } }.isSuccess
        if (!ok) {
            file.delete()
            return@withContext null
        }
        dir.listFiles()
            ?.sortedByDescending { it.name }
            ?.drop(KEEP_AUTO_BACKUPS)
            ?.forEach { it.delete() }
        file
    }

    // 导入前的检查：只读备份，统计有多少记忆、预设、挂载，并找出问题，不改任何现有数据
    suspend fun preview(source: Uri, mode: ImportMode): PreviewResult = withContext(Dispatchers.IO) {
        val temp = freshTemp()
        try {
            val checked = extractAndCheck(source, temp, mode)
            val reject = checked.reject
            if (reject != null) {
                PreviewResult.Rejected(reject)
            } else {
                PreviewResult.Ready(scan(temp, mode))
            }
        } catch (e: Exception) {
            PreviewResult.Rejected(RejectReason.BROKEN_DATA)
        } finally {
            temp.deleteRecursively()
        }
    }

    // skipProblems：检查发现问题时，用户选了「跳过这些」才为真；有问题而没选跳过就不导入
    suspend fun importFrom(
        source: Uri,
        mode: ImportMode,
        skipProblems: Boolean = false,
    ): ImportResult = withContext(Dispatchers.IO) {
        val temp = freshTemp()
        try {
            val checked = extractAndCheck(source, temp, mode)
            val reject = checked.reject
            if (reject != null) {
                return@withContext ImportResult.Rejected(reject)
            }

            val preview = scan(temp, mode)
            if (preview.hasProblems && !skipProblems) {
                return@withContext ImportResult.Rejected(RejectReason.HAS_PROBLEMS)
            }
            val skip = skipProblems && preview.hasProblems

            autoBackup()

            when (mode) {
                ImportMode.OVERWRITE -> overwrite(temp, checked.manifest, skip)
                ImportMode.MERGE -> merge(temp, skip)
            }
        } catch (e: Exception) {
            ImportResult.Rejected(RejectReason.BROKEN_DATA)
        } finally {
            temp.deleteRecursively()
        }
    }

    private fun freshTemp(): File {
        val temp = File(context.cacheDir, "import_tmp")
        temp.deleteRecursively()
        temp.mkdirs()
        return temp
    }

    // 解压到临时文件夹并检查是不是能用的备份。通过返回清单，不通过返回拒绝原因
    private fun extractAndCheck(source: Uri, temp: File, mode: ImportMode): Checked {
        val extracted = runCatching {
            val stream = context.contentResolver.openInputStream(source)
                ?: error("cannot open source")
            stream.use { extract(it, temp) }
        }
        if (extracted.isFailure) return Checked(RejectReason.READ_FAILED, null)

        val manifestFile = File(temp, MANIFEST_ENTRY)
        val dbFile = File(temp, DB_ENTRY)
        if (!manifestFile.exists() || !dbFile.exists()) return Checked(RejectReason.NOT_A_BACKUP, null)
        val manifest = runCatching { JSONObject(manifestFile.readText()) }.getOrNull()
        if (manifest == null || manifest.optString("format") != BACKUP_FORMAT) {
            return Checked(RejectReason.NOT_A_BACKUP, null)
        }
        val backupDbVersion = manifest.optInt("dbVersion", -1)
        if (backupDbVersion < 1) return Checked(RejectReason.NOT_A_BACKUP, null)
        if (backupDbVersion > DB_VERSION) return Checked(RejectReason.BACKUP_TOO_NEW, null)
        if (!looksLikeSqlite(dbFile)) return Checked(RejectReason.BROKEN_DATA, null)
        if (mode == ImportMode.MERGE && backupDbVersion != DB_VERSION) {
            return Checked(RejectReason.VERSION_MISMATCH_FOR_MERGE, null)
        }
        return Checked(null, manifest)
    }

    private fun scan(temp: File, mode: ImportMode): BackupPreview {
        val dbFile = File(temp, DB_ENTRY)
        if (mode == ImportMode.OVERWRITE) return BackupScanner.scanStandalone(dbFile.absolutePath)

        val db = database.openHelper.writableDatabase
        db.execSQL("ATTACH DATABASE ? AS backup", arrayOf<Any>(dbFile.absolutePath))
        try {
            db.beginTransaction()
            try {
                return BackupScanner.scanAttached(db)
            } finally {
                db.endTransaction()
            }
        } finally {
            db.execSQL("DETACH DATABASE backup")
        }
    }

    private fun overwrite(temp: File, manifest: JSONObject?, purgeBadGrants: Boolean): ImportResult {
        if (purgeBadGrants) BackupScanner.purgeBadGrants(File(temp, DB_ENTRY).absolutePath)

        val dbPath = context.getDatabasePath(DB_NAME)
        database.close()
        File(dbPath.path + "-wal").delete()
        File(dbPath.path + "-shm").delete()
        dbPath.delete()
        File(temp, DB_ENTRY).copyTo(dbPath, overwrite = true)

        val settings = File(temp, SETTINGS_ENTRY)
        if (settings.exists()) {
            val target = context.settingsFile()
            target.parentFile?.mkdirs()
            settings.copyTo(target, overwrite = true)
        }

        val media = context.mediaDir()
        media.deleteRecursively()
        media.mkdirs()
        copyTree(File(temp, MEDIA_PREFIX.trimEnd('/')), media, overwrite = true)

        // 预设迁移状态跟着备份走：备份里没记（旧备份）就清空，下次启动由迁移工具自己判断要不要搬
        PresetMigrator.writeState(context, manifest?.optString(MANIFEST_PRESET_STATE, "").orEmpty())
        return ImportResult.NeedRestart
    }

    private fun merge(temp: File, skipProblems: Boolean): ImportResult {
        val db = database.openHelper.writableDatabase
        db.execSQL("ATTACH DATABASE ? AS backup", arrayOf<Any>(File(temp, DB_ENTRY).absolutePath))
        try {
            db.beginTransaction()
            try {
                db.execSQL(
                    "INSERT INTO messages (charId, sessionId, senderType, kind, content, filePath, createdAt) " +
                        "SELECT b.charId, b.sessionId, b.senderType, b.kind, b.content, b.filePath, b.createdAt " +
                        "FROM backup.messages b WHERE NOT EXISTS (" +
                        "SELECT 1 FROM main.messages m WHERE m.charId = b.charId " +
                        "AND m.sessionId = b.sessionId AND m.createdAt = b.createdAt " +
                        "AND m.senderType = b.senderType AND m.content = b.content)",
                )
                BackupMerger.mergeStructured(db, skipProblems)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        } finally {
            db.execSQL("DETACH DATABASE backup")
        }
        copyTree(File(temp, MEDIA_PREFIX.trimEnd('/')), context.mediaDir(), overwrite = false)
        return ImportResult.Merged
    }

    private fun writeZip(out: OutputStream) {
        database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }

        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
            zip.write(buildManifest().toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            addFile(zip, context.getDatabasePath(DB_NAME), DB_ENTRY)
            addFile(zip, context.settingsFile(), SETTINGS_ENTRY)

            val media = context.mediaDir()
            media.walkTopDown().filter { it.isFile }.forEach { file ->
                val relative = file.relativeTo(media).path.replace(File.separatorChar, '/')
                addFile(zip, file, MEDIA_PREFIX + relative)
            }
        }
    }

    private fun buildManifest(): String {
        val versionName = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
        return JSONObject()
            .put("format", BACKUP_FORMAT)
            .put("formatVersion", 2)
            .put("dbVersion", DB_VERSION)
            .put("appVersion", versionName)
            .put(MANIFEST_PRESET_STATE, PresetMigrator.readState(context))
            .put("createdAt", System.currentTimeMillis())
            .toString()
    }

    private fun addFile(zip: ZipOutputStream, file: File, entryName: String) {
        if (!file.exists()) return
        zip.putNextEntry(ZipEntry(entryName))
        file.inputStream().use { it.copyTo(zip) }
        zip.closeEntry()
    }

    private fun extract(input: InputStream, targetDir: File) {
        val root = targetDir.canonicalFile
        ZipInputStream(input.buffered()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val name = entry.name
                val allowed = name == MANIFEST_ENTRY || name == DB_ENTRY ||
                    name == SETTINGS_ENTRY || name.startsWith(MEDIA_PREFIX)
                if (!entry.isDirectory && allowed) {
                    val dest = File(root, name).canonicalFile
                    if (dest.path.startsWith(root.path + File.separator)) {
                        dest.parentFile?.mkdirs()
                        dest.outputStream().use { zip.copyTo(it) }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
    }

    private fun copyTree(from: File, to: File, overwrite: Boolean) {
        if (!from.exists()) return
        from.walkTopDown().filter { it.isFile }.forEach { file ->
            val dest = File(to, file.relativeTo(from).path)
            if (overwrite || !dest.exists()) {
                dest.parentFile?.mkdirs()
                file.copyTo(dest, overwrite = true)
            }
        }
    }

    private fun looksLikeSqlite(file: File): Boolean {
        val header = ByteArray(16)
        val read = file.inputStream().use { it.read(header) }
        return read == 16 && String(header, Charsets.ISO_8859_1) == "SQLite format 3\u0000"
    }
}
