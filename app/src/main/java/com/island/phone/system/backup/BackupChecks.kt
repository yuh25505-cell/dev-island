package com.island.phone.system.backup

import com.island.phone.data.db.memory.MemoryOwnerScope
import org.json.JSONArray

internal data class GrantIssues(val unknownApp: Set<Long>, val missingOwner: Set<Long>)

// 导入前的检查规则：授权里的 App 和角色是否存在、向量模型的版本和维度是否对得上。
// 前缀 prefix：备份文件单独打开时是空，附加到现有数据库时是 "backup."，现有数据是 "main."
internal object BackupChecks {

    // 已知的 App 名字（中文名和英文名都收）。新增 App 时在这里补一行
    val KNOWN_APPS: Set<String> = setOf(
        "聊天", "群聊", "相遇", "见面", "栖迟", "梦", "屿年", "日历", "情侣空间", "内在", "内心",
        "相册", "论坛", "朋友圈", "查岗", "美团", "外卖", "音乐", "外观", "设置", "世界书", "预设", "文学城",
        "chat", "group", "meet", "dream", "years", "calendar", "couple", "inner",
        "album", "forum", "moments", "peek", "meituan", "music", "appearance", "settings",
        "worldbook", "preset", "literature",
    )

    // 角色表还没建的时候返回空，表示这一项没法检查，先跳过
    fun characterIds(q: Query, prefix: String): Set<Long>? =
        if (tableExists(q, prefix, "characters")) longSet(q, "SELECT id FROM ${prefix}characters") else null

    fun badGrants(q: Query, prefix: String, characters: Set<Long>?): GrantIssues {
        val unknown = HashSet<Long>()
        val missing = HashSet<Long>()
        if (!tableExists(q, prefix, "memory_access_grants")) return GrantIssues(unknown, missing)
        q("SELECT id, ownerScope, ownerId, readerScope, readerId, apps FROM ${prefix}memory_access_grants").use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                if (characters != null) {
                    val ownerBad = c.getInt(1) == MemoryOwnerScope.CHARACTER && c.getLong(2) !in characters
                    val readerBad = c.getInt(3) == MemoryOwnerScope.CHARACTER && c.getLong(4) !in characters
                    if (ownerBad || readerBad) missing.add(id)
                }
                if (!appsKnown(c.getString(5))) unknown.add(id)
            }
        }
        return GrantIssues(unknown, missing)
    }

    private fun appsKnown(json: String?): Boolean = try {
        val list = JSONArray(json ?: "[]")
        (0 until list.length()).all { list.optString(it) in KNOWN_APPS }
    } catch (e: Exception) {
        false
    }

    // 备份里和现有数据用了同一个向量模型，但维度或版本不一样的向量编号
    fun badEmbeddingIds(q: Query): Set<Long> {
        val mainModels = HashMap<String, MutableSet<Pair<Int, Int>>>()
        q("SELECT DISTINCT modelId, dimension, version FROM main.memory_embeddings").use { c ->
            while (c.moveToNext()) {
                mainModels.getOrPut(c.getString(0)) { HashSet() }.add(Pair(c.getInt(1), c.getInt(2)))
            }
        }
        if (mainModels.isEmpty()) return emptySet()
        val bad = HashSet<Long>()
        q("SELECT id, modelId, dimension, version FROM backup.memory_embeddings").use { c ->
            while (c.moveToNext()) {
                val known = mainModels[c.getString(1)] ?: continue
                if (Pair(c.getInt(2), c.getInt(3)) !in known) bad.add(c.getLong(0))
            }
        }
        return bad
    }
}
