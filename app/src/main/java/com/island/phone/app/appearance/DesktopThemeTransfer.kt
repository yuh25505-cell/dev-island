package com.island.phone.app.appearance

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import com.island.phone.app.home.widget.custom.CwCodec
import com.island.phone.app.home.widget.custom.CwDef
import com.island.phone.app.home.widget.custom.CwInstance
import com.island.phone.app.home.widget.custom.CwInstances
import com.island.phone.app.home.widget.custom.CwLibrary
import com.island.phone.data.files.HomeWidgetImages
import com.island.phone.data.files.ImageSource
import com.island.phone.data.files.mediaDir
import com.island.phone.data.settings.AppearanceStore
import com.island.phone.data.settings.HomeLayoutStore
import com.island.phone.data.settings.HomeWidgetTextStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

// 桌面主题的导出和导入：整个主屏幕的装修（布局、组件、自定义组件、图标、壁纸），不含字体。打成一个压缩包，图片一起装进去
object DesktopThemeTransfer {
    private const val FORMAT = "island-desktop"
    private const val VERSION = 1
    private const val IMG = "@img:"
    private const val STYLE_PREFIX = "style_"
    private const val MAX_JSON = 8L * 1024 * 1024
    private const val MAX_IMAGE = 20L * 1024 * 1024
    private const val MAX_TOTAL = 200L * 1024 * 1024
    private const val MAX_ENTRIES = 2000
    private const val BAD = "这不是岛屿机的桌面主题文件"

    private class Packer(context: Context, private val zip: ZipOutputStream) {
        private val names = HashMap<String, String>()
        private val root = context.filesDir.canonicalPath

        fun pack(line: String): String {
            if (!line.startsWith("/")) return line
            val f = File(line)
            val ok = try {
                f.isFile && f.canonicalPath.startsWith(root)
            } catch (e: Exception) {
                false
            }
            if (!ok) return line
            val name = names.getOrPut(line) {
                val ext = f.extension.lowercase().let { if (it.isBlank() || it.length > 5) "" else ".$it" }
                val n = "i${names.size}$ext"
                zip.putNextEntry(ZipEntry("images/$n"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
                n
            }
            return IMG + name
        }

        fun packValue(raw: String): String = raw.split("\n").joinToString("\n") { pack(it) }
    }

    suspend fun export(context: Context, uri: Uri): Boolean {
        val snap = withContext(Dispatchers.Main) {
            CwLibrary.init(context)
            CwInstances.init(context)
            Pair(CwLibrary.defs.toList(), CwInstances.all())
        }
        return withContext(Dispatchers.IO) {
            try {
                val ap = AppearanceStore(context).state.first()
                val widgets = HomeWidgetTextStore(context).exportAll()
                val layout = HomeLayoutStore(context).placements.first()
                val out = context.contentResolver.openOutputStream(uri, "wt") ?: return@withContext false
                ZipOutputStream(BufferedOutputStream(out)).use { zip ->
                    val packer = Packer(context, zip)
                    val root = JSONObject()
                    root.put("format", FORMAT)
                    root.put("version", VERSION)
                    root.put("wallpaper", packer.pack(ap.wallpaper))
                    val icons = JSONObject()
                    ap.icons.forEach { (k, v) -> icons.put(k, packer.pack(v)) }
                    root.put("icons", icons)
                    root.put("layout", layout)
                    val w = JSONObject()
                    widgets.forEach { (k, v) ->
                        w.put(k, if (k.startsWith(STYLE_PREFIX)) v else packer.packValue(v))
                    }
                    root.put("widgets", w)
                    val lib = JSONArray()
                    snap.first.forEach { lib.put(CwCodec.toJson(it, true)) }
                    root.put("library", lib)
                    val insts = JSONArray()
                    snap.second.forEach { i ->
                        val o = JSONObject()
                        o.put("n", i.n)
                        o.put("defId", i.defId)
                        o.put("cols", i.cols)
                        o.put("rows", i.rows)
                        val fo = JSONObject()
                        i.fields.forEach { (k, v) -> fo.put(k, v) }
                        o.put("fields", fo)
                        val io = JSONObject()
                        i.images.forEach { (k, v) -> io.put(k, packer.pack(v)) }
                        o.put("images", io)
                        insts.put(o)
                    }
                    root.put("instances", insts)
                    zip.putNextEntry(ZipEntry("theme.json"))
                    zip.write(root.toString().toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
                true
            } catch (e: Exception) {
                false
            }
        }
    }

    private fun copyLimited(input: InputStream, out: OutputStream, limit: Long): Long {
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > limit) return -1
            out.write(buf, 0, n)
        }
        return total
    }

    private fun safeName(name: String): Boolean =
        name.isNotEmpty() && name.all { it.isLetterOrDigit() || it == '.' || it == '_' || it == '-' } && !name.contains("..")

    // 成功返回 null，失败返回要告诉用户的话
    suspend fun import(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        val temp = File(context.cacheDir, "theme_import")
        val created = ArrayList<File>()
        var applied = false
        try {
            temp.deleteRecursively()
            temp.mkdirs()
            var json: String? = null
            val extracted = ArrayList<String>()
            var total = 0L
            var count = 0
            val input = context.contentResolver.openInputStream(uri) ?: return@withContext "读取文件失败"
            ZipInputStream(BufferedInputStream(input)).use { zin ->
                while (true) {
                    val e = zin.nextEntry ?: break
                    if (e.isDirectory) continue
                    count++
                    if (count > MAX_ENTRIES) return@withContext BAD
                    if (e.name == "theme.json") {
                        val bo = ByteArrayOutputStream()
                        val n = copyLimited(zin, bo, MAX_JSON)
                        if (n < 0) return@withContext BAD
                        total += n
                        json = bo.toString("UTF-8")
                    } else if (e.name.startsWith("images/")) {
                        val name = e.name.removePrefix("images/")
                        if (!safeName(name)) continue
                        val f = File(temp, name)
                        val n = f.outputStream().use { copyLimited(zin, it, MAX_IMAGE) }
                        if (n < 0) {
                            f.delete()
                            return@withContext BAD
                        }
                        total += n
                        extracted.add(name)
                    }
                    if (total > MAX_TOTAL) return@withContext BAD
                }
            }
            val text = json ?: return@withContext BAD
            val root = try {
                JSONObject(text)
            } catch (e: Exception) {
                return@withContext BAD
            }
            if (root.optString("format") != FORMAT || !root.has("layout")) return@withContext BAD
            if (root.optInt("version", 0) > VERSION) return@withContext "这个主题来自更新的版本，请先更新"

            val keep = File(context.mediaDir(), "home_widget").apply { mkdirs() }
            val paths = HashMap<String, String>()
            extracted.forEach { name ->
                val src = File(temp, name)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(src.path, bounds)
                if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                    val ext = src.extension.lowercase().let { if (it.isBlank() || it.length > 5) "" else ".$it" }
                    val dest = File(keep, UUID.randomUUID().toString() + ext)
                    src.copyTo(dest, overwrite = true)
                    created.add(dest)
                    paths[IMG + name] = dest.path
                }
            }
            val unpack: (String) -> String = { line -> if (line.startsWith(IMG)) paths[line].orEmpty() else line }
            val unpackValue: (String) -> String = { raw -> raw.split("\n").joinToString("\n") { unpack(it) } }

            val wallpaper = unpack(root.optString("wallpaper", ""))
            val icons = LinkedHashMap<String, String>()
            root.optJSONObject("icons")?.let { o ->
                o.keys().forEach { k ->
                    val v = unpack(o.optString(k, ""))
                    if (k.isNotBlank() && v.isNotBlank()) icons[k] = v
                }
            }
            val widgets = LinkedHashMap<String, String>()
            root.optJSONObject("widgets")?.let { o ->
                o.keys().forEach { k ->
                    val v = o.optString(k, "")
                    widgets[k] = if (k.startsWith(STYLE_PREFIX)) v else unpackValue(v)
                }
            }
            val defs = ArrayList<CwDef>()
            root.optJSONArray("library")?.let { a ->
                for (i in 0 until a.length()) {
                    val o = a.optJSONObject(i) ?: continue
                    val id = o.optString("id", "").ifBlank { CwCodec.newId() }
                    if (defs.none { it.id == id }) defs.add(CwCodec.fromJson(o, id))
                }
            }
            val insts = ArrayList<CwInstance>()
            root.optJSONArray("instances")?.let { a ->
                for (i in 0 until a.length()) {
                    val o = a.optJSONObject(i) ?: continue
                    val n = o.optInt("n", 0)
                    if (n < 1 || insts.any { it.n == n }) continue
                    val fields = LinkedHashMap<String, String>()
                    o.optJSONObject("fields")?.let { fo -> fo.keys().forEach { k -> fields[k] = fo.optString(k, "") } }
                    val images = LinkedHashMap<String, String>()
                    o.optJSONObject("images")?.let { io -> io.keys().forEach { k -> images[k] = unpack(io.optString(k, "")) } }
                    insts.add(
                        CwInstance(
                            n = n,
                            defId = o.optString("defId", ""),
                            cols = o.optInt("cols", 2).coerceIn(1, 4),
                            rows = o.optInt("rows", 2).coerceIn(1, 6),
                            fields = fields,
                            images = images,
                            state = "",
                        ),
                    )
                }
            }

            val ap = AppearanceStore(context).state.first()
            val widgetStore = HomeWidgetTextStore(context)
            val old = ArrayList<String>()
            old.add(ap.wallpaper)
            old.addAll(ap.icons.values)
            widgetStore.exportAll().forEach { (k, v) -> if (!k.startsWith(STYLE_PREFIX)) old.addAll(v.split("\n")) }

            withContext(Dispatchers.Main) {
                CwLibrary.init(context)
                CwInstances.init(context)
                old.addAll(CwInstances.all().flatMap { it.images.values })
                val others = CwLibrary.defs.filter { d -> defs.none { it.id == d.id } }
                CwLibrary.replaceAll(defs + others)
                CwInstances.replaceAll(insts)
            }
            widgetStore.importAll(widgets)
            HomeLayoutStore(context).save(root.optString("layout", ""))
            AppearanceStore(context).setDesktop(wallpaper, icons)
            applied = true
            HomeWidgetImages.commit(context, emptyList(), old.filter { ImageSource.isLocal(it) })
            return@withContext null
        } catch (e: Exception) {
            return@withContext "导入失败"
        } finally {
            temp.deleteRecursively()
            if (!applied) created.forEach { it.delete() }
        }
    }
}
