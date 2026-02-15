package com.example.agentapp.data.remote.llm

import com.example.agentapp.domain.model.LLMProviderType

/**
 * LLM Provider 接口
 */
interface LLMProvider {
    /**
     * 发送聊天请求
     */
    suspend fun chat(messages: List<ChatMessage>): Result<String>

    /**
     * 获取 Provider 类型
     */
    fun getProviderType(): LLMProviderType

    /**
     * 检查是否已配置
     */
    fun isConfigured(): Boolean

    /**
     * 检查是否已配置（suspend 版本）
     */
    suspend fun isConfiguredAsync(): Boolean

    /**
     * 获取 Provider 显示名称
     */
    fun getDisplayName(): String

    /**
     * 测试连接
     * 发送一个简单的消息来验证 API Key 是否有效
     */
    suspend fun testConnection(): Result<String> {
        val testMessages = listOf(
            ChatMessage(MessageRole.USER, "Hello")
        )
        return chat(testMessages)
    }

    /**
     * 生成文本的 embedding 向量
     * @param text 输入文本
     * @return Result<Embedding> - embedding 向量或错误
     */
    suspend fun generateEmbedding(text: String): Result<Embedding>
}

/**
 * 聊天消息
 */
data class ChatMessage(
    val role: MessageRole,
    val content: String
)

/**
 * 消息角色
 */
enum class MessageRole {
    SYSTEM,
    USER,
    ASSISTANT
}

/**
 * LLM 配置
 */
data class LLMConfig(
    val type: LLMProviderType,
    val apiKey: String,
    val modelName: String,
    val temperature: Float = 0.7f,
    val maxTokens: Int = 4096
)

/**
 * 语义编码
 * 用于存储时为 PDF chunk 生成语义信息
 */
data class SemanticEncoding(
    val keywords: String,      // 关键词，用逗号分隔
    val semanticDesc: String  // 语义描述
)

/**
 * Embedding 向量
 * 用于存储文本的语义向量表示
 */
data class Embedding(
    val vector: FloatArray,    // embedding 向量
    val model: String         // 使用的 embedding 模型
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as Embedding

        if (!vector.contentEquals(other.vector)) return false
        if (model != other.model) return false

        return true
    }

    override fun hashCode(): Int {
        var result = vector.contentHashCode()
        result = 31 * result + model.hashCode()
        return result
    }
}
