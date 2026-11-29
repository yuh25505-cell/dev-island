package com.island.phone.data.files

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

sealed interface RingtoneImport {
    data class Done(val fileName: String, val displayName: String) : RingtoneImport
    data object TooBig : RingtoneImport
    data object NotAudio : RingtoneImport
    data object Failed : RingtoneImport
}

// 铃声文件放在 media/ringtones 里，备份导出时会一起带走
object RingtoneFiles {
    private const val DIR = "ringtones"
    private const val MAX_BYTES = 15L * 1024L * 1024L

    fun fileOf(context: Context, fileName: String): File =
        File(File(context.mediaDir(), DIR).apply { mkdirs() }, fileName)

    fun delete(context: Context, fileName: String) {
        runCatching { fileOf(context, fileName).delete() }
    }

    suspend fun import(context: Context, uri: Uri): RingtoneImport = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var display = ""
        var size = -1L
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { c ->
                    if (c.moveToFirst()) {
                        val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val s = c.getColumnIndex(OpenableColumns.SIZE)
                        if (n >= 0) display = c.getString(n).orEmpty()
                        if (s >= 0 && !c.isNull(s)) size = c.getLong(s)
                    }
                }
        }
        if (size > MAX_BYTES) return@withContext RingtoneImport.TooBig

        val ext = display.substringAfterLast('.', "").lowercase()
            .takeIf { it.length in 1..5 && it.all { ch -> ch.isLetterOrDigit() } } ?: "audio"
        val dest = fileOf(context, UUID.randomUUID().toString() + "." + ext)
        var tooBig = false
        try {
            val input = resolver.openInputStream(uri) ?: return@withContext RingtoneImport.Failed
            input.use { src ->
                dest.outputStream().use { out ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = src.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_BYTES) {
                            tooBig = true
                            break
                        }
                        out.write(buffer, 0, read)
                    }
                }
            }
        } catch (e: Exception) {
            dest.delete()
            return@withContext RingtoneImport.Failed
        }
        if (tooBig) {
            dest.delete()
            return@withContext RingtoneImport.TooBig
        }

        var duration = 0L
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(dest.path)
            duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            duration = 0L
        } finally {
            runCatching { retriever.release() }
        }
        if (duration <= 0L) {
            dest.delete()
            return@withContext RingtoneImport.NotAudio
        }

        val name = display.substringBeforeLast('.').trim().ifBlank { "铃声" }.take(30)
        RingtoneImport.Done(dest.name, name)
    }
}
