package com.example.agentapp.domain.model

/**
 * 领域模型 - 论文
 * abstract: arXiv原始摘要
 * aiAbstract: AI生成的摘要
 * summary: 论文总结
 */
data class Paper(
    val id: String,
    val title: String,
    val authors: String,
    val abstract: String,
    val categories: List<String>,
    val publishDate: String,
    val pdfPath: String?,
    val aiAbstract: String?,
    val summary: String? = null,
    val createdAt: Long,
    val updatedAt: Long
)

/**
 * 领域模型 - 问答消息
 */
data class Message(
    val id: String = java.util.UUID.randomUUID().toString(),
    val role: MessageRole,
    val content: String,
    val createdAt: Long = System.currentTimeMillis()
)

enum class MessageRole {
    USER,
    ASSISTANT,
    SYSTEM
}

/**
 * 领域模型 - LLM 配置
 */
data class LLMConfig(
    val providerType: LLMProviderType,
    val apiKey: String?,
    val isConfigured: Boolean
)

enum class LLMProviderType {
    OPEN_ROUTER,
    ZHIPU,
    BAIDU,
    TONGYI
}

/**
 * 领域模型 - arXiv 论文搜索结果
 */
data class ArxivSearchItem(
    val id: String,
    val title: String,
    val summary: String,
    val authors: List<String>,
    val categories: List<String>,
    val published: String,
    val pdfUrl: String,
    val isImported: Boolean = false
)

/**
 * 领域模型 - 搜索结果
 */
data class SearchResult(
    val paperId: String,
    val title: String,
    val authors: String,
    val similarity: Float
)
