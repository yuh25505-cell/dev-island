package com.island.phone.data.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class FontEntry(val id: String, val name: String, val path: String)

data class AppearanceState(
    val wallpaper: String = "",
    val lockWallpaper: String = "",
    val lockTones: Map<String, Int> = emptyMap(),
    val icons: Map<String, String> = emptyMap(),
    val fonts: List<FontEntry> = emptyList(),
    val emojiFonts: List<FontEntry> = emptyList(),
    val fontId: String = "",
    val emojiFontId: String = "",
    val fontScale: Float = 1f,
    // 锁屏各部分自定义的颜色，名字是「部分_light」或「部分_dark」，值是带透明度的颜色数字
    val lockColors: Map<String, Int> = emptyMap(),
) {
    val fontPath: String get() = fonts.firstOrNull { it.id == fontId }?.path.orEmpty()
    val emojiFontPath: String get() = emojiFonts.firstOrNull { it.id == emojiFontId }?.path.orEmpty()
}

// 外观设置：桌面壁纸、锁屏壁纸、锁屏各部分的深浅和自定义颜色、桌面图标、字体、表情字体、字体大小。存在 settings 同一个文件里，跟着备份和清空数据走
class AppearanceStore(private val context: Context) {
    private val wallpaperKey = stringPreferencesKey("appearance_wallpaper")
    private val lockWallpaperKey = stringPreferencesKey("appearance_lock_wallpaper")
    private val lockTonesKey = stringPreferencesKey("appearance_lock_tones")
    private val lockColorsKey = stringPreferencesKey("appearance_lock_colors")
    private val iconsKey = stringPreferencesKey("appearance_icons")
    private val fontsKey = stringPreferencesKey("appearance_fonts")
    private val emojiFontsKey = stringPreferencesKey("appearance_emoji_fonts")
    private val fontIdKey = stringPreferencesKey("appearance_font_id")
    private val emojiFontIdKey = stringPreferencesKey("appearance_emoji_font_id")
    private val fontScaleKey = floatPreferencesKey("appearance_font_scale")

    val state: Flow<AppearanceState> = context.settingsDataStore.data.map { p ->
        AppearanceState(
            wallpaper = p[wallpaperKey].orEmpty(),
            lockWallpaper = p[lockWallpaperKey].orEmpty(),
            lockTones = decodeTones(p[lockTonesKey]),
            icons = decodeIcons(p[iconsKey]),
            fonts = decodeFonts(p[fontsKey]),
            emojiFonts = decodeFonts(p[emojiFontsKey]),
            fontId = p[fontIdKey].orEmpty(),
            emojiFontId = p[emojiFontIdKey].orEmpty(),
            fontScale = (p[fontScaleKey] ?: 1f).coerceIn(0.5f, 2f),
            lockColors = decodeLockColors(p[lockColorsKey]),
        )
    }

    suspend fun setWallpaper(path: String) {
        context.settingsDataStore.edit { p ->
            if (path.isBlank()) p.remove(wallpaperKey) else p[wallpaperKey] = path
        }
    }

    suspend fun setLockWallpaper(path: String) {
        context.settingsDataStore.edit { p ->
            if (path.isBlank()) p.remove(lockWallpaperKey) else p[lockWallpaperKey] = path
        }
    }

    // 锁屏某一部分的深浅：0 跟随壁纸，1 浅色，2 深色
    suspend fun setLockTone(name: String, tone: Int) {
        context.settingsDataStore.edit { p ->
            val map = decodeTones(p[lockTonesKey]).toMutableMap()
            if (tone == 0) map.remove(name) else map[name] = tone
            if (map.isEmpty()) p.remove(lockTonesKey) else p[lockTonesKey] = encodeTones(map)
        }
    }

    // 锁屏某一部分在浅色时、深色时各自的颜色，传空就是用默认颜色
    suspend fun setLockColors(name: String, light: Int?, dark: Int?) {
        context.settingsDataStore.edit { p ->
            val map = decodeLockColors(p[lockColorsKey]).toMutableMap()
            if (light == null) map.remove("${name}_light") else map["${name}_light"] = light
            if (dark == null) map.remove("${name}_dark") else map["${name}_dark"] = dark
            if (map.isEmpty()) p.remove(lockColorsKey) else p[lockColorsKey] = encodeLockColors(map)
        }
    }

    suspend fun setIcon(name: String, path: String) {
        context.settingsDataStore.edit { p ->
            val map = decodeIcons(p[iconsKey]).toMutableMap()
            if (path.isBlank()) map.remove(name) else map[name] = path
            if (map.isEmpty()) p.remove(iconsKey) else p[iconsKey] = encodeIcons(map)
        }
    }

    suspend fun clearIcons() {
        context.settingsDataStore.edit { p -> p.remove(iconsKey) }
    }

    // 导入桌面主题：壁纸和图标一次换掉，字体相关的都不动
    suspend fun setDesktop(wallpaper: String, icons: Map<String, String>) {
        context.settingsDataStore.edit { p ->
            if (wallpaper.isBlank()) p.remove(wallpaperKey) else p[wallpaperKey] = wallpaper
            if (icons.isEmpty()) p.remove(iconsKey) else p[iconsKey] = encodeIcons(icons)
        }
    }

    suspend fun addFont(emoji: Boolean, entry: FontEntry) {
        val key = listKey(emoji)
        context.settingsDataStore.edit { p ->
            p[key] = encodeFonts(decodeFonts(p[key]) + entry)
        }
    }

    suspend fun removeFont(emoji: Boolean, id: String) {
        val key = listKey(emoji)
        val selKey = selectKey(emoji)
        context.settingsDataStore.edit { p ->
            val left = decodeFonts(p[key]).filter { it.id != id }
            if (left.isEmpty()) p.remove(key) else p[key] = encodeFonts(left)
            if (p[selKey] == id) p.remove(selKey)
        }
    }

    suspend fun selectFont(emoji: Boolean, id: String) {
        val selKey = selectKey(emoji)
        context.settingsDataStore.edit { p ->
            if (id.isBlank()) p.remove(selKey) else p[selKey] = id
        }
    }

    suspend fun setFontScale(scale: Float) {
        context.settingsDataStore.edit { p ->
            if (scale == 1f) p.remove(fontScaleKey) else p[fontScaleKey] = scale
        }
    }

    private fun listKey(emoji: Boolean): Preferences.Key<String> = if (emoji) emojiFontsKey else fontsKey

    private fun selectKey(emoji: Boolean): Preferences.Key<String> = if (emoji) emojiFontIdKey else fontIdKey

    private fun clean(text: String): String = text.replace('\t', ' ').replace('\n', ' ')

    private fun encodeTones(map: Map<String, Int>): String =
        map.entries.joinToString(";") { "${it.key}:${it.value}" }

    private fun decodeTones(raw: String?): Map<String, Int> {
        val result = LinkedHashMap<String, Int>()
        raw.orEmpty().split(";").forEach { part ->
            val pair = part.split(":")
            val tone = pair.getOrNull(1)?.toIntOrNull()
            if (pair.size == 2 && pair[0].isNotBlank() && tone != null && tone in 1..2) result[pair[0]] = tone
        }
        return result
    }

    private fun encodeLockColors(map: Map<String, Int>): String =
        map.entries.joinToString(";") { "${it.key}:${it.value}" }

    private fun decodeLockColors(raw: String?): Map<String, Int> {
        val result = LinkedHashMap<String, Int>()
        raw.orEmpty().split(";").forEach { part ->
            val pair = part.split(":")
            val color = pair.getOrNull(1)?.toIntOrNull()
            if (pair.size == 2 && pair[0].isNotBlank() && color != null) result[pair[0]] = color
        }
        return result
    }

    private fun encodeIcons(map: Map<String, String>): String =
        map.entries.joinToString("\n") { "${clean(it.key)}\t${clean(it.value)}" }

    private fun decodeIcons(raw: String?): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        raw.orEmpty().split("\n").forEach { line ->
            val parts = line.split("\t")
            if (parts.size >= 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) result[parts[0]] = parts[1]
        }
        return result
    }

    private fun encodeFonts(list: List<FontEntry>): String =
        list.joinToString("\n") { "${clean(it.id)}\t${clean(it.name)}\t${clean(it.path)}" }

    private fun decodeFonts(raw: String?): List<FontEntry> =
        raw.orEmpty().split("\n").mapNotNull { line ->
            val parts = line.split("\t")
            if (parts.size >= 3 && parts[0].isNotBlank()) FontEntry(parts[0], parts[1], parts[2]) else null
        }
}
