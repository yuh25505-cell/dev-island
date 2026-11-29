package com.island.phone.data.files

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.island.phone.data.settings.FontEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

object AppearanceFiles {
    private const val FONT_DIR = "fonts"

    // 把用户选的字体文件拷进应用目录，能用才留下，不能用就删掉
    suspend fun importFont(context: Context, uri: Uri): FontEntry? = withContext(Dispatchers.IO) {
        try {
            val name = displayName(context, uri)
            val dir = File(context.mediaDir(), FONT_DIR).apply { mkdirs() }
            val id = UUID.randomUUID().toString()
            val file = File(dir, "$id.ttf")
            val input = context.contentResolver.openInputStream(uri) ?: return@withContext null
            input.use { ins -> file.outputStream().use { out -> ins.copyTo(out) } }
            if (AppearanceFonts.load(file.path) == null) {
                file.delete()
                return@withContext null
            }
            FontEntry(id, name, file.path)
        } catch (e: Exception) {
            null
        }
    }

    suspend fun deleteFont(path: String) = withContext(Dispatchers.IO) {
        AppearanceFonts.forget(path)
        File(path).delete()
    }

    private fun displayName(context: Context, uri: Uri): String {
        var name = ""
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) name = c.getString(0).orEmpty()
            }
        } catch (e: Exception) {
            name = ""
        }
        val base = name.substringBeforeLast('.').trim()
        return base.ifBlank { "字体" }
    }
}
