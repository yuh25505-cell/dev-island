package com.island.phone.data.files

import android.graphics.fonts.Font
import android.os.Build
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Typeface as ComposeTypeface
import java.io.File
import android.graphics.Typeface as AndroidTypeface

// 字体加载和缓存。文字字体和表情字体合成一个，表情字体放在文字字体后面当备用
object AppearanceFonts {
    private val single = HashMap<String, AndroidTypeface>()
    private val previews = HashMap<String, FontFamily>()
    private val combined = HashMap<String, FontFamily>()

    @Synchronized
    fun load(path: String): AndroidTypeface? {
        if (path.isBlank()) return null
        single[path]?.let { return it }
        if (!File(path).isFile) return null
        val tf = build(listOf(path)) ?: return null
        single[path] = tf
        return tf
    }

    @Synchronized
    fun previewFamily(path: String): FontFamily? {
        previews[path]?.let { return it }
        val tf = load(path) ?: return null
        val family = FontFamily(ComposeTypeface(tf))
        previews[path] = family
        return family
    }

    @Synchronized
    fun familyOf(textPath: String, emojiPath: String): FontFamily? {
        val wanted = if (Build.VERSION.SDK_INT >= 29) listOf(textPath, emojiPath) else listOf(textPath)
        val paths = wanted.filter { it.isNotBlank() && File(it).isFile }
        if (paths.isEmpty()) return null
        val key = paths.joinToString("|")
        combined[key]?.let { return it }
        val tf = build(paths) ?: return null
        val family = FontFamily(ComposeTypeface(tf))
        combined[key] = family
        return family
    }

    @Synchronized
    fun forget(path: String) {
        single.remove(path)
        previews.remove(path)
        combined.keys.filter { it.contains(path) }.forEach { combined.remove(it) }
    }

    private fun build(paths: List<String>): AndroidTypeface? = try {
        if (Build.VERSION.SDK_INT >= 29) {
            var builder: AndroidTypeface.CustomFallbackBuilder? = null
            for (p in paths) {
                val font = Font.Builder(File(p)).build()
                val family = android.graphics.fonts.FontFamily.Builder(font).build()
                val current = builder
                if (current == null) {
                    builder = AndroidTypeface.CustomFallbackBuilder(family)
                } else {
                    current.addCustomFallback(family)
                }
            }
            builder?.setSystemFallback("sans-serif")?.build()
        } else {
            val first = paths.firstOrNull()?.let { AndroidTypeface.createFromFile(File(it)) }
            if (first == null || first === AndroidTypeface.DEFAULT) null else first
        }
    } catch (e: Exception) {
        null
    }
}
