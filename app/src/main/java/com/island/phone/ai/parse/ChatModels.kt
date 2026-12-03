package com.island.phone.ai.parse

// 聊天数组解析用到的数据：内部统一形式、场景、每个场景能用的类型表、解析时要对照的上下文。
// 依据《消息输出格式》第三、十部分和《07_输出格式总表》第四部分。纯数据，不碰界面和数据库。

// 五个聊天场景
enum class ChatScene { PRIVATE, GROUP, PROACTIVE, SPY_CAUGHT, MUSIC_TOGETHER }

// 每一种消息的内部形式。显示、记录、核对、再发给模型的聊天记录，都只认这个，不认模型原来怎么写的。
// from 一律是真实名字：私聊类场景由软件补成 char，群聊一定是群里的人
sealed class ChatMessage {
    abstract val from: String

    data class Text(override val from: String, val text: String) : ChatMessage()

    data class Image(override val from: String, val description: String) : ChatMessage()

    // name 是表情包库里的名字，description 是库里存的画面内容（没识图就是空）
    data class Emoji(override val from: String, val name: String, val description: String?) : ChatMessage()

    data class Voice(override val from: String, val text: String, val seconds: Int?) : ChatMessage()

    data class Transfer(override val from: String, val amount: Double, val note: String) : ChatMessage()

    data class TransferReply(override val from: String, val accept: Boolean) : ChatMessage()

    data class Recall(override val from: String) : ChatMessage()

    // quoteFrom 和 quote 以聊天记录里真实的那句话为准
    data class Quote(
        override val from: String,
        val quoteFrom: String,
        val quote: String,
        val text: String,
    ) : ChatMessage()

    data class Location(override val from: String, val name: String, val address: String) : ChatMessage()

    data class Call(override val from: String, val video: Boolean) : ChatMessage()

    data class Pat(override val from: String, val target: String) : ChatMessage()

    data class Music(
        override val from: String,
        val title: String,
        val artist: String,
        val note: String,
    ) : ChatMessage()

    data class Delivery(
        override val from: String,
        val shop: String,
        val items: List<String>,
        val note: String,
    ) : ChatMessage()
}

// 每个场景能用哪些类型。和 07 第四部分的表一行对一行；新增类型时先改文档再改这里
object ChatTypeTable {
    private val all = ChatScene.values().toSet()
    private val noMusic = all - ChatScene.MUSIC_TOGETHER

    private val table: Map<String, Set<ChatScene>> = mapOf(
        "text" to all,
        "image" to noMusic,
        "emoji" to all,
        "voice" to all,
        "transfer" to setOf(ChatScene.PRIVATE, ChatScene.GROUP, ChatScene.PROACTIVE),
        "transfer_reply" to setOf(ChatScene.PRIVATE),
        "recall" to noMusic,
        "quote" to all,
        "location" to setOf(ChatScene.PRIVATE, ChatScene.GROUP, ChatScene.PROACTIVE),
        "call" to setOf(ChatScene.PRIVATE, ChatScene.PROACTIVE, ChatScene.SPY_CAUGHT),
        "pat" to all,
        "music" to setOf(ChatScene.PRIVATE, ChatScene.GROUP, ChatScene.PROACTIVE, ChatScene.MUSIC_TOGETHER),
        "delivery" to setOf(ChatScene.PRIVATE, ChatScene.PROACTIVE),
    )

    // 模型写成中文或自己发明的 type，查这张别名表；对不上就降级成文字或丢掉
    private val aliases: Map<String, String> = mapOf(
        "文字" to "text", "文本" to "text", "消息" to "text", "message" to "text",
        "图片" to "image", "照片" to "image", "photo" to "image", "picture" to "image", "img" to "image",
        "表情包" to "emoji", "表情" to "emoji", "sticker" to "emoji", "stamp" to "emoji",
        "语音" to "voice", "voice_message" to "voice", "audio" to "voice",
        "转账" to "transfer",
        "收款" to "transfer_reply", "转账回复" to "transfer_reply",
        "撤回" to "recall",
        "引用" to "quote",
        "位置" to "location", "定位" to "location",
        "通话" to "call", "电话" to "call", "通话邀请" to "call", "语音通话" to "call", "视频通话" to "call",
        "拍一拍" to "pat", "拍" to "pat",
        "分享歌曲" to "music", "歌曲" to "music", "音乐" to "music", "song" to "music",
        "点外卖" to "delivery", "外卖" to "delivery",
    )

    // 认得的类型（已经查过别名）；认不出返回空
    fun canonical(raw: String?): String? {
        val t = raw?.trim()?.lowercase() ?: return null
        if (t.isEmpty()) return null
        if (table.containsKey(t)) return t
        return aliases[t]
    }

    fun allows(scene: ChatScene, type: String): Boolean = table[type]?.contains(scene) == true
}

// 聊天记录里的一句文字，用来核对引用的原话。按时间从旧到新排
class HistoryLine(val from: String, val text: String)

// 表情包库里的一张：名字，识图开了的话还有画面内容
class StickerInfo(val name: String, val description: String? = null)

// 解析一次聊天回复要对照的东西。
// speakers：模型可以替谁写——私聊类场景只有 char 一个人，群聊是群里除{{user}}以外的所有人；
// 拍一拍的对象、引用的作者可以是「所有人」（多一个{{user}}）
class ChatContext(
    val scene: ChatScene,
    val userName: String,
    val speakers: List<String>,
    val history: List<HistoryLine> = emptyList(),
    val stickers: List<StickerInfo> = emptyList(),
) {
    val isGroup: Boolean get() = scene == ChatScene.GROUP

    val charName: String get() = speakers.firstOrNull().orEmpty()

    val speakerBook: NameBook = NameBook(speakers)

    val everyoneBook: NameBook = NameBook(speakers + userName)

    companion object {
        fun single(
            scene: ChatScene,
            charName: String,
            userName: String,
            history: List<HistoryLine> = emptyList(),
            stickers: List<StickerInfo> = emptyList(),
        ): ChatContext = ChatContext(scene, userName, listOf(charName), history, stickers)

        fun group(
            userName: String,
            members: List<String>,
            history: List<HistoryLine> = emptyList(),
            stickers: List<StickerInfo> = emptyList(),
        ): ChatContext = ChatContext(ChatScene.GROUP, userName, members, history, stickers)
    }
}
