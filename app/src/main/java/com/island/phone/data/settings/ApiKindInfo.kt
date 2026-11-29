package com.island.phone.data.settings

import com.island.phone.net.ApiFormat

// 每个功能自己的请求路径，地址只填域名或 /v1 时用它补全
val ApiKind.endpoint: String
    get() = when (this) {
        ApiKind.CHAT, ApiKind.MEMORY, ApiKind.VISION -> "/chat/completions"
        ApiKind.VECTOR -> "/embeddings"
        ApiKind.RERANK -> "/rerank"
        ApiKind.MINIMAX -> "/t2a_v2"
        ApiKind.FISH -> "/tts"
        ApiKind.STT -> "/audio/transcriptions"
        ApiKind.IMAGE -> "/images/generations"
    }

data class OfficialApi(val name: String, val format: ApiFormat, val baseUrl: String)

// 各功能的官方接口，点一下直接填入格式和接口地址
object OfficialApis {

    private val chat = listOf(
        OfficialApi("OpenAI", ApiFormat.OPENAI, "https://api.openai.com/v1"),
        OfficialApi("Claude", ApiFormat.CLAUDE, "https://api.anthropic.com"),
        OfficialApi("Gemini", ApiFormat.GEMINI, "https://generativelanguage.googleapis.com/v1beta"),
        OfficialApi("DeepSeek", ApiFormat.OPENAI, "https://api.deepseek.com"),
        OfficialApi("智谱 GLM", ApiFormat.OPENAI, "https://open.bigmodel.cn/api/paas/v4"),
        OfficialApi("Kimi", ApiFormat.OPENAI, "https://api.moonshot.cn/v1"),
        OfficialApi("通义千问", ApiFormat.OPENAI, "https://dashscope.aliyuncs.com/compatible-mode/v1"),
        OfficialApi("豆包", ApiFormat.OPENAI, "https://ark.cn-beijing.volces.com/api/v3"),
        OfficialApi("Grok", ApiFormat.OPENAI, "https://api.x.ai/v1"),
        OfficialApi("OpenRouter", ApiFormat.OPENAI, "https://openrouter.ai/api/v1"),
        OfficialApi("硅基流动", ApiFormat.OPENAI, "https://api.siliconflow.cn/v1"),
    )

    private val vector = listOf(
        OfficialApi("OpenAI", ApiFormat.OPENAI, "https://api.openai.com/v1"),
        OfficialApi("智谱 GLM", ApiFormat.OPENAI, "https://open.bigmodel.cn/api/paas/v4"),
        OfficialApi("通义千问", ApiFormat.OPENAI, "https://dashscope.aliyuncs.com/compatible-mode/v1"),
        OfficialApi("Jina", ApiFormat.OPENAI, "https://api.jina.ai/v1"),
        OfficialApi("Voyage", ApiFormat.OPENAI, "https://api.voyageai.com/v1"),
        OfficialApi("硅基流动", ApiFormat.OPENAI, "https://api.siliconflow.cn/v1"),
    )

    private val rerank = listOf(
        OfficialApi("Jina", ApiFormat.OPENAI, "https://api.jina.ai/v1"),
        OfficialApi("Cohere", ApiFormat.OPENAI, "https://api.cohere.com/v2"),
        OfficialApi("Voyage", ApiFormat.OPENAI, "https://api.voyageai.com/v1"),
        OfficialApi("硅基流动", ApiFormat.OPENAI, "https://api.siliconflow.cn/v1"),
    )

    private val minimax = listOf(
        OfficialApi("MiniMax 国内", ApiFormat.OPENAI, "https://api.minimaxi.com"),
        OfficialApi("MiniMax 国际", ApiFormat.OPENAI, "https://api.minimax.io"),
    )

    private val fish = listOf(
        OfficialApi("Fish Audio", ApiFormat.OPENAI, "https://api.fish.audio"),
    )

    private val stt = listOf(
        OfficialApi("OpenAI", ApiFormat.OPENAI, "https://api.openai.com/v1"),
        OfficialApi("Groq", ApiFormat.OPENAI, "https://api.groq.com/openai/v1"),
        OfficialApi("硅基流动", ApiFormat.OPENAI, "https://api.siliconflow.cn/v1"),
    )

    private val image = listOf(
        OfficialApi("OpenAI", ApiFormat.OPENAI, "https://api.openai.com/v1"),
        OfficialApi("智谱 GLM", ApiFormat.OPENAI, "https://open.bigmodel.cn/api/paas/v4"),
        OfficialApi("Grok", ApiFormat.OPENAI, "https://api.x.ai/v1"),
        OfficialApi("硅基流动", ApiFormat.OPENAI, "https://api.siliconflow.cn/v1"),
    )

    fun forKind(kind: ApiKind): List<OfficialApi> = when (kind) {
        ApiKind.CHAT, ApiKind.MEMORY, ApiKind.VISION -> chat
        ApiKind.VECTOR -> vector
        ApiKind.RERANK -> rerank
        ApiKind.MINIMAX -> minimax
        ApiKind.FISH -> fish
        ApiKind.STT -> stt
        ApiKind.IMAGE -> image
    }
}
