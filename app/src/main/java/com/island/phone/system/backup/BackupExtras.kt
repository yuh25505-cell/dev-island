package com.island.phone.system.backup

// 不在数据库、设置文件、媒体文件夹里，但属于「整个岛屿」的单独存档。
// 以后新增任何单独存的文件，都要在这里补一行，备份才会带上它。
// 写法：相对于应用文件夹（filesDir）的位置
internal object BackupExtras {
    const val PREFIX = "extra/"

    val files: List<String> = listOf(
        // 桌面布局（图标摆在哪、第几页）
        "datastore/home_layout.preferences_pb",
        // 桌面组件的文字、照片、样式
        "datastore/home_widgets.preferences_pb",
        // 自定义组件库
        "custom_widgets.json",
        // 桌面上已经放好的自定义组件
        "custom_widget_instances.json",
    )

    fun isKnown(entryName: String): Boolean =
        entryName.startsWith(PREFIX) && entryName.removePrefix(PREFIX) in files
}
