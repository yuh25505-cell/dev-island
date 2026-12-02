package com.island.phone.system.backup

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import org.json.JSONArray

// 备份合并和检查共用的小工具。只管读写数据库的零碎动作，不放业务规则。

internal typealias Query = (String) -> Cursor

internal fun Cursor.long(name: String): Long = getLong(getColumnIndexOrThrow(name))

internal fun Cursor.int(name: String): Int = getInt(getColumnIndexOrThrow(name))

internal fun Cursor.str(name: String): String = getString(getColumnIndexOrThrow(name)) ?: ""

internal fun Cursor.longOrNull(name: String): Long? {
    val index = getColumnIndexOrThrow(name)
    return if (isNull(index)) null else getLong(index)
}

// 把当前这一行原样抄成可写入的数据，skip 里的列不抄
internal fun Cursor.toValues(skip: Set<String> = emptySet()): ContentValues {
    val values = ContentValues()
    for (i in 0 until columnCount) {
        val name = getColumnName(i)
        if (name in skip) continue
        when (getType(i)) {
            Cursor.FIELD_TYPE_NULL -> values.putNull(name)
            Cursor.FIELD_TYPE_INTEGER -> values.put(name, getLong(i))
            Cursor.FIELD_TYPE_FLOAT -> values.put(name, getDouble(i))
            Cursor.FIELD_TYPE_BLOB -> values.put(name, getBlob(i))
            else -> values.put(name, getString(i))
        }
    }
    return values
}

internal fun SupportSQLiteDatabase.exists(sql: String, vararg args: Any): Boolean =
    query(sql, args).use { it.moveToFirst() && it.getInt(0) > 0 }

internal fun SupportSQLiteDatabase.insertOrThrow(
    table: String,
    values: ContentValues,
    algorithm: Int = SQLiteDatabase.CONFLICT_NONE,
): Long {
    val id = insert(table, algorithm, values)
    if (id < 0) throw IllegalStateException("insert failed: $table")
    return id
}

internal fun count(q: Query, sql: String): Int =
    q(sql).use { if (it.moveToFirst()) it.getInt(0) else 0 }

internal fun tableExists(q: Query, prefix: String, name: String): Boolean =
    count(q, "SELECT COUNT(*) FROM ${prefix}sqlite_master WHERE type = 'table' AND name = '$name'") > 0

internal fun longSet(q: Query, sql: String): Set<Long> {
    val out = HashSet<Long>()
    q(sql).use { while (it.moveToNext()) out.add(it.getLong(0)) }
    return out
}

// 把一串编号（JSON 数组文字）里的编号换成新编号，换不到的丢掉
internal fun remapIds(json: String?, map: Map<Long, Long>): String {
    val out = JSONArray()
    try {
        val source = JSONArray(json ?: "[]")
        for (i in 0 until source.length()) {
            val mapped = map[source.optLong(i)]
            if (mapped != null) out.put(mapped)
        }
    } catch (e: Exception) {
        return "[]"
    }
    return out.toString()
}
