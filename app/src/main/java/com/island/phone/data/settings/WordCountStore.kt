package com.island.phone.data.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.island.phone.ai.prompt.WordLimit
import com.island.phone.ai.prompt.WordVar
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

// 各 App 设置里填的「最少」「最多」字数。字数跟着 App 保存，不跟着预设走，换预设、复制预设都不变。
// 各 App 开发时，设置页里的两个输入框直接读写这里；提示词拼装时用 limits 展开字数变量
class WordCountStore(private val context: Context) {

    val limits: Flow<Map<String, WordLimit>> = context.settingsDataStore.data.map { read(it) }

    suspend fun load(): Map<String, WordLimit> = limits.first()

    // 两个都留空就是清掉，对应的整句话会从提示词里消失
    suspend fun set(variable: WordVar, limit: WordLimit) {
        context.settingsDataStore.edit { prefs ->
            val minKey = minKey(variable)
            val maxKey = maxKey(variable)
            val a = limit.min?.takeIf { it > 0 }
            val b = limit.max?.takeIf { it > 0 }
            if (a == null) prefs.remove(minKey) else prefs[minKey] = a
            if (b == null) prefs.remove(maxKey) else prefs[maxKey] = b
        }
    }

    private fun read(prefs: Preferences): Map<String, WordLimit> {
        val map = LinkedHashMap<String, WordLimit>()
        for (v in WordVar.values()) {
            val a = prefs[minKey(v)]
            val b = prefs[maxKey(v)]
            if (a != null || b != null) map[v.id] = WordLimit(a, b)
        }
        return map
    }

    private fun minKey(v: WordVar) = intPreferencesKey("word_${v.id}_min")

    private fun maxKey(v: WordVar) = intPreferencesKey("word_${v.id}_max")
}
