package com.island.phone.data.settings

// 有些功能的服务商没有「模型列表」接口，拉不到，只能用内置名单
// 返回空表示这个功能正常联网拉取
fun ApiKind.builtinModels(): List<String> = when (this) {
    ApiKind.MINIMAX -> listOf(
        "speech-2.8-hd",
        "speech-2.8-turbo",
        "speech-2.6-hd",
        "speech-2.6-turbo",
        "speech-02-hd",
        "speech-02-turbo",
        "speech-01-hd",
        "speech-01-turbo",
    )
    ApiKind.FISH -> listOf(
        "s3-pro",
        "s2.1-pro",
        "s2.1-pro-free",
        "s2-pro",
        "drama-3",
    )
    else -> emptyList()
}
