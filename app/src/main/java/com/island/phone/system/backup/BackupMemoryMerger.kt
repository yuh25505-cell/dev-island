package com.island.phone.system.backup

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.island.phone.core.text.CjkBigramTokenizer

// 把备份里的记忆合并进现有数据。
// 规则：
// 1. 同一条记忆 = 编号、归属、来源 App、录入时间都一样。
// 2. 同一条记忆：你手动改过的永远不被覆盖；现有的没改过时，备份里手动改过的，或者备份更新时间更新的，才采用备份。两边都手动改过且内容不同，两份都留。
// 3. 不是同一条但内容指纹和归属都一样：当作已经有了，不重复加。
// 4. 其余都是新记忆：编号空着就沿用，被占了就重新编号；向量、来源、关联、总结里的引用一起换成新编号。
internal object BackupMemoryMerger {

    private class MainRow(val id: Long, val updatedAt: Long, val edited: Boolean, val hash: String)

    private class Fix(val newId: Long, val oldSupersedes: Long?, val oldRelated: String)

    fun merge(db: SupportSQLiteDatabase, badEmbeddings: Set<Long>, badGrants: Set<Long>) {
        val idMap = HashMap<Long, Long>()
        val adopted = HashMap<Long, Long>()
        val fresh = HashSet<Long>()
        val fixes = ArrayList<Fix>()

        db.query("SELECT * FROM backup.memory_records ORDER BY id").use { c ->
            while (c.moveToNext()) handleRecord(db, c, idMap, adopted, fresh, fixes)
        }

        for (fix in fixes) {
            val values = ContentValues()
            val supersedes = fix.oldSupersedes?.let { idMap[it] }
            if (supersedes == null) values.putNull("supersedesId") else values.put("supersedesId", supersedes)
            values.put("relatedMemoryIds", remapIds(fix.oldRelated, idMap))
            db.update("memory_records", SQLiteDatabase.CONFLICT_NONE, values, "id = ?", arrayOf<Any>(fix.newId))
        }

        copyEmbeddings(db, adopted, badEmbeddings)
        copySources(db, adopted)
        copyLinks(db, idMap)
        copyVersions(db, adopted, fresh)
        mergeSummaries(db, idMap)
        mergeGrants(db, badGrants)
    }

    private fun handleRecord(
        db: SupportSQLiteDatabase,
        c: Cursor,
        idMap: MutableMap<Long, Long>,
        adopted: MutableMap<Long, Long>,
        fresh: MutableSet<Long>,
        fixes: MutableList<Fix>,
    ) {
        val backupId = c.long("id")
        val scope = c.int("ownerScope")
        val owner = c.long("ownerId")
        val hash = c.str("contentHash")
        val backupEdited = c.int("editedByUser") != 0
        val backupUpdated = c.long("updatedAt")

        val same = findSame(db, backupId, scope, owner, c.str("sourceApp"), c.long("recordedAt"))
        if (same != null) {
            when {
                same.hash == hash -> idMap[backupId] = same.id
                same.edited && backupEdited -> insertFresh(db, c, backupId, idMap, adopted, fresh, fixes)
                same.edited -> idMap[backupId] = same.id
                backupEdited || backupUpdated > same.updatedAt -> overwrite(db, c, backupId, same.id, idMap, adopted, fixes)
                else -> idMap[backupId] = same.id
            }
            return
        }

        val duplicate = db.firstLong(
            "SELECT id FROM memory_records WHERE contentHash = ? AND ownerScope = ? AND ownerId = ? LIMIT 1",
            hash, scope, owner,
        )
        if (duplicate != null) {
            idMap[backupId] = duplicate
            return
        }
        insertFresh(db, c, backupId, idMap, adopted, fresh, fixes)
    }

    private fun findSame(
        db: SupportSQLiteDatabase,
        backupId: Long,
        scope: Int,
        owner: Long,
        app: String,
        recordedAt: Long,
    ): MainRow? = db.query(
        "SELECT id, updatedAt, editedByUser, contentHash FROM memory_records " +
            "WHERE id = ? AND ownerScope = ? AND ownerId = ? AND sourceApp = ? AND recordedAt = ?",
        arrayOf<Any>(backupId, scope, owner, app, recordedAt),
    ).use {
        if (it.moveToFirst()) MainRow(it.getLong(0), it.getLong(1), it.getInt(2) != 0, it.getString(3) ?: "") else null
    }

    private fun insertFresh(
        db: SupportSQLiteDatabase,
        c: Cursor,
        backupId: Long,
        idMap: MutableMap<Long, Long>,
        adopted: MutableMap<Long, Long>,
        fresh: MutableSet<Long>,
        fixes: MutableList<Fix>,
    ) {
        val values = c.toValues(skip = setOf("id"))
        val idFree = !db.exists("SELECT COUNT(*) FROM memory_records WHERE id = ?", backupId)
        if (idFree) values.put("id", backupId)
        val oldSupersedes = c.longOrNull("supersedesId")
        val oldRelated = c.str("relatedMemoryIds")
        values.putNull("supersedesId")
        values.put("relatedMemoryIds", "[]")
        val newId = db.insertOrThrow("memory_records", values)
        saveFts(db, newId, c.str("content"), c.str("summary"))
        idMap[backupId] = newId
        adopted[backupId] = newId
        fresh.add(backupId)
        fixes.add(Fix(newId, oldSupersedes, oldRelated))
    }

    private fun overwrite(
        db: SupportSQLiteDatabase,
        c: Cursor,
        backupId: Long,
        mainId: Long,
        idMap: MutableMap<Long, Long>,
        adopted: MutableMap<Long, Long>,
        fixes: MutableList<Fix>,
    ) {
        val values = c.toValues(skip = setOf("id", "supersedesId", "relatedMemoryIds"))
        values.putNull("supersedesId")
        values.put("relatedMemoryIds", "[]")
        db.update("memory_records", SQLiteDatabase.CONFLICT_NONE, values, "id = ?", arrayOf<Any>(mainId))
        saveFts(db, mainId, c.str("content"), c.str("summary"))
        db.execSQL("DELETE FROM memory_sources WHERE memoryId = ?", arrayOf<Any>(mainId))
        db.execSQL("UPDATE memory_embeddings SET stale = 1 WHERE memoryId = ?", arrayOf<Any>(mainId))
        idMap[backupId] = mainId
        adopted[backupId] = mainId
        fixes.add(Fix(mainId, c.longOrNull("supersedesId"), c.str("relatedMemoryIds")))
    }

    private fun saveFts(db: SupportSQLiteDatabase, id: Long, content: String, summary: String) {
        db.execSQL(
            "INSERT OR REPLACE INTO memory_fts(rowid, tokens) VALUES (?, ?)",
            arrayOf<Any>(id, CjkBigramTokenizer.tokenize(content + " " + summary)),
        )
    }

    private fun copyEmbeddings(db: SupportSQLiteDatabase, adopted: Map<Long, Long>, bad: Set<Long>) {
        db.query("SELECT * FROM backup.memory_embeddings").use { c ->
            while (c.moveToNext()) {
                val target = adopted[c.long("memoryId")] ?: continue
                if (c.long("id") in bad) {
                    db.execSQL(
                        "UPDATE memory_records SET embeddingModelId = NULL, embeddingVersion = 0 " +
                            "WHERE id = ? AND embeddingModelId = ?",
                        arrayOf<Any>(target, c.str("modelId")),
                    )
                    continue
                }
                val values = c.toValues(skip = setOf("id"))
                values.put("memoryId", target)
                db.insertOrThrow("memory_embeddings", values, SQLiteDatabase.CONFLICT_REPLACE)
            }
        }
    }

    private fun copySources(db: SupportSQLiteDatabase, adopted: Map<Long, Long>) {
        db.query("SELECT * FROM backup.memory_sources").use { c ->
            while (c.moveToNext()) {
                val target = adopted[c.long("memoryId")] ?: continue
                val values = c.toValues(skip = setOf("id"))
                values.put("memoryId", target)
                db.insertOrThrow("memory_sources", values)
            }
        }
    }

    private fun copyLinks(db: SupportSQLiteDatabase, idMap: Map<Long, Long>) {
        db.query("SELECT * FROM backup.memory_links").use { c ->
            while (c.moveToNext()) {
                val from = idMap[c.long("fromId")] ?: continue
                val to = idMap[c.long("toId")] ?: continue
                val type = c.int("linkType")
                if (db.exists("SELECT COUNT(*) FROM memory_links WHERE fromId = ? AND toId = ? AND linkType = ?", from, to, type)) continue
                val values = c.toValues(skip = setOf("id"))
                values.put("fromId", from)
                values.put("toId", to)
                db.insertOrThrow("memory_links", values)
            }
        }
    }

    // 旧版本只带全新加进来的记忆，已有的记忆保留它自己的旧版本
    private fun copyVersions(db: SupportSQLiteDatabase, adopted: Map<Long, Long>, fresh: Set<Long>) {
        db.query("SELECT * FROM backup.memory_versions ORDER BY id").use { c ->
            while (c.moveToNext()) {
                val backupId = c.long("memoryId")
                if (backupId !in fresh) continue
                val target = adopted[backupId] ?: continue
                val values = c.toValues(skip = setOf("id"))
                values.put("memoryId", target)
                db.insertOrThrow("memory_versions", values)
            }
        }
    }

    // 总结：你编辑过的版本不被覆盖；现有的没编辑过时，备份里编辑过的或更新的才采用
    private fun mergeSummaries(db: SupportSQLiteDatabase, idMap: Map<Long, Long>) {
        db.query("SELECT * FROM backup.memory_summaries ORDER BY id").use { c ->
            while (c.moveToNext()) {
                val values = c.toValues(skip = setOf("id"))
                values.put("eventMemoryIds", remapIds(c.str("eventMemoryIds"), idMap))
                val found = db.query(
                    "SELECT id, userText, updatedAt FROM memory_summaries " +
                        "WHERE ownerScope = ? AND ownerId = ? AND sourceApp = ? AND title = ? AND createdAt = ? LIMIT 1",
                    arrayOf<Any>(c.int("ownerScope"), c.long("ownerId"), c.str("sourceApp"), c.str("title"), c.long("createdAt")),
                ).use {
                    if (it.moveToFirst()) Triple(it.getLong(0), it.isNull(1), it.getLong(2)) else null
                }
                if (found == null) {
                    db.insertOrThrow("memory_summaries", values)
                    continue
                }
                val backupEdited = c.longOrNull("coverStart") != null && !c.isNull(c.getColumnIndexOrThrow("userText"))
                val mainUntouched = found.second
                if (mainUntouched && (backupEdited || !c.isNull(c.getColumnIndexOrThrow("userText")) || c.long("updatedAt") > found.third)) {
                    db.update("memory_summaries", SQLiteDatabase.CONFLICT_NONE, values, "id = ?", arrayOf<Any>(found.first))
                }
            }
        }
    }

    // 授权：现有的优先，备份里更新时间更新的才换
    private fun mergeGrants(db: SupportSQLiteDatabase, bad: Set<Long>) {
        db.query("SELECT * FROM backup.memory_access_grants ORDER BY id").use { c ->
            while (c.moveToNext()) {
                if (c.long("id") in bad) continue
                val values = c.toValues(skip = setOf("id"))
                val found = db.query(
                    "SELECT id, updatedAt FROM memory_access_grants " +
                        "WHERE ownerScope = ? AND ownerId = ? AND readerScope = ? AND readerId = ? LIMIT 1",
                    arrayOf<Any>(c.int("ownerScope"), c.long("ownerId"), c.int("readerScope"), c.long("readerId")),
                ).use { if (it.moveToFirst()) Pair(it.getLong(0), it.getLong(1)) else null }
                if (found == null) {
                    db.insertOrThrow("memory_access_grants", values)
                } else if (c.long("updatedAt") > found.second) {
                    db.update("memory_access_grants", SQLiteDatabase.CONFLICT_NONE, values, "id = ?", arrayOf<Any>(found.first))
                }
            }
        }
    }

    private fun SupportSQLiteDatabase.firstLong(sql: String, vararg args: Any): Long? =
        query(sql, args).use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null }
}
