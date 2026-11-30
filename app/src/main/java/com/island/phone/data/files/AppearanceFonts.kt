package com.island.phone.data.files

import android.graphics.fonts.Font
import android.os.Build
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Typeface as ComposeTypeface
import java.io.File
import android.graphics.Typeface as AndroidTypeface

// 字体加载和缓存。文字字体和表情字体合成一个，表情字体放在文字字体后面当备用
object AppearanceFonts {
    private val single = HashMap<String, AndroidTypeface>()
    private val previews = HashMap<String, FontFamily>()
    private var original: AndroidTypeface? = null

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
    fun forget(path: String) {
        single.remove(path)
        previews.remove(path)
    }

    // 把系统默认字体换成用户选的字体，随时可以调用。两个都没选就还原成系统自带字体
    @Synchronized
    fun applyDefault(textPath: String, emojiPath: String) {
        if (original == null) original = AndroidTypeface.DEFAULT
        val wanted = if (Build.VERSION.SDK_INT >= 29) listOf(textPath, emojiPath) else listOf(textPath)
        val paths = wanted.filter { it.isNotBlank() && File(it).isFile }
        val tf = if (paths.isEmpty()) original else (build(paths) ?: original)
        if (tf == null) return
        try {
            val field = AndroidTypeface::class.java.getDeclaredField("DEFAULT")
            field.isAccessible = true
            field.set(null, tf)
        } catch (e: Throwable) {
            // 系统不允许就保持默认字体
        }
    }

    // 界面里的文字会把“默认字体”记在缓存里。这里用大量不同的字体请求把旧记录挤出去，让文字重新读取新的默认字体
    fun flushComposeCache(resolver: FontFamily.Resolver) {
        try {
            for (weight in 1..400) {
                resolver.resolve(FontFamily.Monospace, FontWeight(weight), FontStyle.Normal)
                resolver.resolve(FontFamily.Monospace, FontWeight(weight), FontStyle.Italic)
            }
        } catch (e: Throwable) {
            // 清缓存失败不影响使用
        }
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
            paths.firstOrNull()?.let { AndroidTypeface.createFromFile(File(it)) }
        }
    } catch (e: Exception) {
        null
    }
}
