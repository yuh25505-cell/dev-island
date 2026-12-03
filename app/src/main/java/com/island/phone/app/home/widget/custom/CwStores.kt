package com.island.phone.app.home.widget.custom

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

private val cwIo = Executors.newSingleThreadExecutor()

// 组件库：全部自定义组件的内容，整个 app 共用一份，改了马上所有地方都能看到
internal object CwLibrary {
    val defs = mutableStateListOf<CwDef>()
    private var store: CwLibraryStore? = null

    fun init(context: Context) {
        if (store != null) return
        val s = CwLibraryStore(context)
        store = s
        defs.addAll(s.load())
    }

    fun find(id: String): CwDef? = defs.firstOrNull { it.id == id }

    fun add(d: CwDef, at: Int = 0) {
        defs.add(at.coerceIn(0, defs.size), d)
        persist()
    }

    fun replace(d: CwDef) {
        val i = defs.indexOfFirst { it.id == d.id }
        if (i >= 0 && defs[i] != d) {
            defs[i] = d
            persist()
        }
    }

    fun remove(id: String) {
        defs.removeAll { it.id == id }
        persist()
    }

    // 导入桌面主题：整个组件库换成传进来的这一份
    fun replaceAll(list: List<CwDef>) {
        defs.clear()
        defs.addAll(list)
        persist()
    }

    // 清空数据：内存里的和手机文件里的组件库一起清掉
    fun wipe(context: Context) {
        defs.clear()
        (store ?: CwLibraryStore(context)).save(emptyList())
    }

    // 马上写进手机文件（文件很小），这样就算后面程序出问题闪退，导入的组件也不会丢
    private fun persist() {
        val s = store ?: return
        val snap = defs.toList()
        try {
            s.save(snap)
        } catch (e: Exception) {
            // 写不进去下次再存
        }
    }
}

// 放在桌面上的一个自定义组件：用哪个组件库的组件、多大、用户填的内容、换的图片、脚本存的档
internal class CwInstance(
    val n: Int,
    val defId: String,
    val cols: Int,
    val rows: Int,
    val fields: Map<String, String>,
    val images: Map<String, String>,
    val state: String,
)

internal object CwInstances {
    val version = mutableStateOf(0)
    private val map = LinkedHashMap<Int, CwInstance>()
    private var file: File? = null

    fun init(context: Context) {
        if (file != null) return
        val f = File(context.applicationContext.filesDir, "custom_widget_instances.json")
        file = f
        try {
            if (f.exists()) {
                val arr = JSONArray(f.readText())
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val n = o.optInt("n", 0)
                    if (n < 1) continue
                    map[n] = CwInstance(
                        n = n,
                        defId = o.optString("defId", ""),
                        cols = o.optInt("cols", 2).coerceIn(1, 4),
                        rows = o.optInt("rows", 2).coerceIn(1, 6),
                        fields = strMap(o.optJSONObject("fields")),
                        images = strMap(o.optJSONObject("images")),
                        state = o.optString("state", ""),
                    )
                }
            }
        } catch (e: Exception) {
            // 读不出来就当没有
        }
    }

    private fun strMap(o: JSONObject?): Map<String, String> {
        if (o == null) return emptyMap()
        val m = LinkedHashMap<String, String>()
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            m[k] = o.optString(k, "")
        }
        return m
    }

    fun get(n: Int): CwInstance? = map[n]

    fun all(): List<CwInstance> = map.values.toList()

    fun spanOf(n: Int): Pair<Int, Int>? = map[n]?.let { Pair(it.cols, it.rows) }

    fun create(defId: String, cols: Int, rows: Int): Int {
        var n = 1
        while (map.containsKey(n)) n++
        map[n] = CwInstance(n, defId, cols.coerceIn(1, 4), rows.coerceIn(1, 6), emptyMap(), emptyMap(), "")
        persist()
        return n
    }

    fun update(i: CwInstance) {
        map[i.n] = i
        version.value = version.value + 1
        persist()
    }

    // 导入桌面主题：桌面上的自定义组件整个换成传进来的这一批（主屏幕会随后重新载入，所以这里不用通知刷新）
    fun replaceAll(list: List<CwInstance>) {
        map.clear()
        list.forEach { map[it.n] = it }
        persist()
    }

    // 清空数据：排在前面还没写完的存档先写完，再清掉内存里和手机文件里的全部自定义组件，免得清完又被写回来
    fun wipe(context: Context) {
        val f = file ?: File(context.applicationContext.filesDir, "custom_widget_instances.json")
        cwIo.submit(
            Runnable {
                map.clear()
                try {
                    File(f.parentFile, f.name + ".tmp").delete()
                    f.delete()
                } catch (e: Exception) {
                    // 删不掉的话，下次清空再试
                }
            },
        ).get()
    }

    fun setSize(n: Int, cols: Int, rows: Int) {
        val o = map[n] ?: return
        map[n] = CwInstance(n, o.defId, cols.coerceIn(1, 4), rows.coerceIn(1, 6), o.fields, o.images, o.state)
        version.value = version.value + 1
        persist()
    }

    // 脚本存档变了：只存起来，不驱动界面刷新
    fun setState(n: Int, json: String) {
        val o = map[n] ?: return
        map[n] = CwInstance(n, o.defId, o.cols, o.rows, o.fields, o.images, json)
        persist()
    }

    fun remove(n: Int) {
        if (map.remove(n) != null) {
            version.value = version.value + 1
            persist()
        }
    }

    private fun persist() {
        val f = file ?: return
        val arr = JSONArray()
        for (i in map.values) {
            val o = JSONObject()
            o.put("n", i.n)
            o.put("defId", i.defId)
            o.put("cols", i.cols)
            o.put("rows", i.rows)
            val fo = JSONObject()
            for ((k, v) in i.fields) fo.put(k, v)
            o.put("fields", fo)
            val io = JSONObject()
            for ((k, v) in i.images) io.put(k, v)
            o.put("images", io)
            o.put("state", i.state)
            arr.put(o)
        }
        val text = arr.toString()
        cwIo.execute {
            try {
                val tmp = File(f.parentFile, f.name + ".tmp")
                tmp.writeText(text)
                if (!tmp.renameTo(f)) {
                    f.writeText(text)
                    tmp.delete()
                }
            } catch (e: Exception) {
                // 写不进去下次再存
            }
        }
    }
}
