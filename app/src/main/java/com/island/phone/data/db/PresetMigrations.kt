package com.island.phone.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// 数据库版本从 2 升到 3：只新增预设、世界书挂载、发送快照相关的表和索引，不碰聊天消息表和记忆表，原来的数据一条不会动。
// 这里的建表语句必须和 data/db/preset/ 里的实体完全对得上（列名、类型、是否允许空、索引名），实体改了这里要一起改。
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `preset_profiles` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`scene` TEXT NOT NULL, " +
                "`name` TEXT NOT NULL, " +
                "`official` INTEGER NOT NULL, " +
                "`inUse` INTEGER NOT NULL, " +
                "`version` INTEGER NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_preset_profiles_scene` ON `preset_profiles` (`scene`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `preset_items` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`presetId` INTEGER NOT NULL, " +
                "`stableCode` TEXT NOT NULL, " +
                "`displayName` TEXT NOT NULL, " +
                "`promptTitle` TEXT NOT NULL, " +
                "`contentSource` INTEGER NOT NULL, " +
                "`body` TEXT NOT NULL, " +
                "`defaultBody` TEXT NOT NULL, " +
                "`enabled` INTEGER NOT NULL, " +
                "`sortOrder` INTEGER NOT NULL, " +
                "`itemTag` INTEGER NOT NULL, " +
                "`taskLimit` TEXT NOT NULL, " +
                "`version` INTEGER NOT NULL, " +
                "`deletable` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_preset_items_presetId_sortOrder` ON `preset_items` (`presetId`, `sortOrder`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_preset_items_presetId_stableCode` ON `preset_items` (`presetId`, `stableCode`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `preset_item_versions` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`itemId` INTEGER NOT NULL, " +
                "`versionNo` INTEGER NOT NULL, " +
                "`body` TEXT NOT NULL, " +
                "`savedAt` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_preset_item_versions_itemId` ON `preset_item_versions` (`itemId`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `worldbook_mounts` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`scene` TEXT NOT NULL, " +
                "`presetId` INTEGER NOT NULL, " +
                "`slot` INTEGER NOT NULL, " +
                "`worldbookId` INTEGER NOT NULL, " +
                "`enabled` INTEGER NOT NULL, " +
                "`sortNo` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_worldbook_mounts_presetId_slot` ON `worldbook_mounts` (`presetId`, `slot`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_worldbook_mounts_worldbookId` ON `worldbook_mounts` (`worldbookId`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `prompt_snapshots` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`requestId` TEXT NOT NULL, " +
                "`scene` TEXT NOT NULL, " +
                "`presetId` INTEGER NOT NULL, " +
                "`itemOrder` TEXT NOT NULL, " +
                "`finalText` TEXT NOT NULL, " +
                "`receiptRequestId` TEXT, " +
                "`createdAt` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_prompt_snapshots_requestId` ON `prompt_snapshots` (`requestId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_prompt_snapshots_createdAt` ON `prompt_snapshots` (`createdAt`)")
    }
}

// 数据库版本从 3 升到 4：世界书挂载不再绑定预设，改成绑定「场景 + 角色或群聊」。
// 原来的挂载记录一条不丢：全部变成「这个场景里所有角色通用」的挂载，同一场景、同一位置、同一本书重复的合并成一条。
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `worldbook_mounts_new` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`scene` TEXT NOT NULL, " +
                "`ownerType` INTEGER NOT NULL, " +
                "`ownerId` INTEGER NOT NULL, " +
                "`slot` INTEGER NOT NULL, " +
                "`worldbookId` INTEGER NOT NULL, " +
                "`enabled` INTEGER NOT NULL, " +
                "`sortNo` INTEGER NOT NULL)",
        )
        db.execSQL(
            "INSERT INTO `worldbook_mounts_new` (`scene`, `ownerType`, `ownerId`, `slot`, `worldbookId`, `enabled`, `sortNo`) " +
                "SELECT `scene`, 0, 0, `slot`, `worldbookId`, MAX(`enabled`), MIN(`sortNo`) " +
                "FROM `worldbook_mounts` GROUP BY `scene`, `slot`, `worldbookId`",
        )
        db.execSQL("DROP TABLE `worldbook_mounts`")
        db.execSQL("ALTER TABLE `worldbook_mounts_new` RENAME TO `worldbook_mounts`")
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_worldbook_mounts_scene_ownerType_ownerId_slot_worldbookId` " +
                "ON `worldbook_mounts` (`scene`, `ownerType`, `ownerId`, `slot`, `worldbookId`)",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_worldbook_mounts_worldbookId` ON `worldbook_mounts` (`worldbookId`)")
    }
}
