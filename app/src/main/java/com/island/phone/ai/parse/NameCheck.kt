package com.island.phone.ai.parse

// 名字核对：模型写出来的人名，必须是资料里或这个场景里真有的人。
// 对应《07_输出格式总表》第三部分第 5 条。纯文字进、结构出，不碰界面和数据库。

// 对应到人物的结果：id 为空表示对不上，标「未知」，不凭名字新建人物
data class PersonRef(val name: String, val id: String?) {
    val unknown: Boolean get() = id == null
}

// 一份「真有的人」名单。idByName 只在要把名字对应成人物 ID 时才用（记忆总结）
class NameBook(names: Collection<String>, idByName: Map<String, String> = emptyMap()) {
    private val known: Set<String> = names.map { clean(it) }.filter { it.isNotEmpty() }.toSet()
    private val ids: Map<String, String> = idByName.mapKeys { clean(it.key) }

    fun has(name: String?): Boolean = canon(name) != null

    // 对得上就给出名单里的写法，对不上给空
    fun canon(name: String?): String? {
        if (name == null) return null
        val c = clean(name)
        return if (c in known) c else null
    }

    fun idOf(name: String?): String? {
        if (name == null) return null
        return ids[clean(name)]
    }

    // 只留下真有的人，其余的名字去掉（people 这类列表用）
    fun onlyKnown(names: List<String>): List<String> =
        names.mapNotNull { canon(it) }.distinct()

    // 把名字对应成人物：对不上 ID 的标「未知」，名字保留
    fun resolve(names: List<String>): List<PersonRef> =
        names.map { clean(it) }.filter { it.isNotEmpty() }.distinct().map { PersonRef(it, ids[it]) }

    companion object {
        private val spaces = Regex("\\s+")

        fun clean(s: String): String = s.trim().replace(spaces, " ")

        fun ofIds(idByName: Map<String, String>): NameBook = NameBook(idByName.keys, idByName)
    }
}
