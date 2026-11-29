package com.island.phone.app.home.widget.custom

import android.content.Context
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File

// 用户可填的字段：在网页结构/样式里写 {{key}}，会被换成用户填的内容
internal data class CwFieldDef(val key: String, val label: String, val initial: String)

// 用户可换的图片：在网页结构/样式里写 {{key}}，会被换成用户选的图片
internal data class CwImageDef(val key: String, val label: String)

// 一个自定义组件的完整内容
internal data class CwDef(
    val id: String,
    val name: String,
    val cols: Int,
    val rows: Int,
    val html: String,
    val css: String,
    val js: String,
    val fields: List<CwFieldDef>,
    val images: List<CwImageDef>,
) {
    // 脚本放进网页结构末尾，引擎统一从网页结构里读脚本
    fun fullHtml(): String =
        if (js.isBlank()) html else html + "\n<script>" + js.replace("</script", "<\\/script", ignoreCase = true) + "</script>"

    fun fieldDefaults(): Map<String, String> = fields.associate { it.key to it.initial }
}

internal class CwImport(val def: CwDef?, val error: String?)

internal object CwCodec {
    const val PackHead = "ISLAND-WIDGET-V1"
    const val DefaultName = "新组件"
    const val DefaultHtml = "<div class=\"box\">新组件</div>"
    const val DefaultCss =
        ".box{width:100%;height:100%;display:flex;align-items:center;justify-content:center;font-size:16px}"

    fun newId(): String = "cw" + java.lang.Long.toString(System.currentTimeMillis(), 36) + (0..999).random()

    fun newDef(name: String, cols: Int, rows: Int): CwDef = CwDef(
        id = newId(),
        name = name.ifBlank { DefaultName },
        cols = cols.coerceIn(1, 4),
        rows = rows.coerceIn(1, 6),
        html = DefaultHtml,
        css = DefaultCss,
        js = "",
        fields = emptyList(),
        images = emptyList(),
    )

    fun toJson(d: CwDef, withId: Boolean): JSONObject {
        val o = JSONObject()
        if (withId) o.put("id", d.id)
        o.put("name", d.name)
        o.put("cols", d.cols)
        o.put("rows", d.rows)
        o.put("html", d.html)
        o.put("css", d.css)
        o.put("js", d.js)
        val f = JSONArray()
        for (x in d.fields) {
            val e = JSONObject()
            e.put("key", x.key)
            e.put("label", x.label)
            e.put("default", x.initial)
            f.put(e)
        }
        o.put("fields", f)
        val im = JSONArray()
        for (x in d.images) {
            val e = JSONObject()
            e.put("key", x.key)
            e.put("label", x.label)
            im.put(e)
        }
        o.put("images", im)
        return o
    }

    fun fromJson(o: JSONObject, id: String): CwDef {
        val fields = ArrayList<CwFieldDef>()
        val fa = o.optJSONArray("fields")
        if (fa != null) {
            for (i in 0 until fa.length()) {
                val e = fa.optJSONObject(i) ?: continue
                val k = e.optString("key", "").trim()
                if (k.isNotEmpty()) fields.add(CwFieldDef(k, e.optString("label", k), e.optString("default", "")))
            }
        }
        val images = ArrayList<CwImageDef>()
        val ia = o.optJSONArray("images")
        if (ia != null) {
            for (i in 0 until ia.length()) {
                val e = ia.optJSONObject(i) ?: continue
                val k = e.optString("key", "").trim()
                if (k.isNotEmpty()) images.add(CwImageDef(k, e.optString("label", k)))
            }
        }
        return CwDef(
            id = id,
            name = o.optString("name", "").ifBlank { DefaultName },
            cols = o.optInt("cols", 2).coerceIn(1, 4),
            rows = o.optInt("rows", 2).coerceIn(1, 6),
            html = o.optString("html", ""),
            css = o.optString("css", ""),
            js = o.optString("js", ""),
            fields = fields,
            images = images,
        )
    }

    fun encodeList(list: List<CwDef>): String {
        val arr = JSONArray()
        for (d in list) arr.put(toJson(d, true))
        return arr.toString()
    }

    fun decodeList(raw: String): List<CwDef> {
        val out = ArrayList<CwDef>()
        val arr = JSONArray(raw)
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").ifBlank { newId() }
            if (out.none { it.id == id }) out.add(fromJson(o, id))
        }
        return out
    }

    // 导出的内容：第一行是标记，后面是组件内容
    fun encodePack(d: CwDef): String = PackHead + "\n" + toJson(d, false).toString(2)

    fun decodePack(raw: String): CwImport {
        val text = raw.trim()
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return CwImport(null, "这不是组件内容")
        return try {
            val o = JSONObject(text.substring(start, end + 1))
            if (!o.has("html") && !o.has("css") && !o.has("js")) {
                CwImport(null, "这不是组件内容")
            } else {
                CwImport(fromJson(o, newId()), null)
            }
        } catch (e: JSONException) {
            CwImport(null, "组件内容的格式不对")
        }
    }

    fun fileName(name: String): String {
        val safe = name.replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_").trim().ifBlank { "组件" }
        return "$safe.island-widget.txt"
    }
}

// 组件库存在手机自己的文件里，一个文件放所有自定义组件
internal class CwLibraryStore(context: Context) {
    private val file = File(context.applicationContext.filesDir, "custom_widgets.json")

    fun load(): List<CwDef> {
        return try {
            if (!file.exists()) emptyList() else CwCodec.decodeList(file.readText())
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(list: List<CwDef>) {
        try {
            val text = CwCodec.encodeList(list)
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) {
                file.writeText(text)
                tmp.delete()
            }
        } catch (e: Exception) {
            // 写不进去就算了，下次再存
        }
    }
}
