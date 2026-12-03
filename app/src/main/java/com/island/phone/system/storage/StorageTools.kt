package com.island.phone.system.storage

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.island.phone.app.home.widget.custom.CwInstances
import com.island.phone.app.home.widget.custom.CwLibrary
import com.island.phone.data.db.DB_NAME
import com.island.phone.data.db.IslandDatabase
import com.island.phone.data.files.autoBackupDir
import com.island.phone.data.files.mediaDir
import com.island.phone.data.settings.HomeLayoutStore
import com.island.phone.data.settings.HomeWidgetTextStore
import com.island.phone.data.settings.settingsDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class StorageSizes(val data: Long, val media: Long, val backups: Long, val cache: Long)

object StorageTools {

    fun measure(context: Context): StorageSizes {
        val dbPath = context.getDatabasePath(DB_NAME).path
        val data = listOf("", "-wal", "-shm").sumOf { File(dbPath + it).let { f -> if (f.exists()) f.length() else 0L } }
        return StorageSizes(
            data = data,
            media = folderSize(context.mediaDir()),
            backups = folderSize(context.autoBackupDir()),
            cache = folderSize(context.cacheDir),
        )
    }

    fun clearCache(context: Context) {
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    fun clearAutoBackups(context: Context) {
        context.autoBackupDir().listFiles()?.forEach { it.deleteRecursively() }
    }

    // 清空聊天数据、图片文件和全部设置，也包括桌面上的自定义组件和桌面布局。自动备份故意保留，要单独清理
    suspend fun clearAll(context: Context, database: IslandDatabase) = withContext(Dispatchers.IO) {
        database.clearAllTables()
        val media = context.mediaDir()
        media.deleteRecursively()
        media.mkdirs()
        clearCache(context)
        context.settingsDataStore.edit { it.clear() }
        // 下面四处不在上面那个设置文件里，要单独清
        HomeWidgetTextStore(context).clearAll()
        HomeLayoutStore(context).reset()
        CwLibrary.wipe(context)
        CwInstances.wipe(context)
    }

    fun formatSize(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
        else -> String.format(Locale.US, "%.2f GB", bytes / 1024.0 / 1024.0 / 1024.0)
    }

    private fun folderSize(dir: File): Long =
        if (!dir.exists()) 0L else dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}
