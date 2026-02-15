package com.example.agentapp.data.remote.llm

import android.content.Context
import com.example.agentapp.data.local.datastore.PreferencesManager
import com.example.agentapp.domain.model.LLMProviderType
import kotlinx.coroutines.flow.first

/**
 * LLM 服务 - 统一调用接口
 * 提供简洁的 API 供各模块调用 LLM，无需关心底层实现
 */
class LLMService(context: Context) {

    private val preferencesManager = PreferencesManager(context)
    private val context_ = context.applicationContext

    companion object {
        @Volatile
        private var instance: LLMService? = null
        private var initialized = false

        fun getInstance(context: Context): LLMService {
            return instance ?: synchronized(this) {
                instance ?: LLMService(context.applicationContext).also { instance = it }
            }
        }
        
        fun init(context: Context) {
            if (!initialized) {
                PromptManager.init(context)
                initialized = true
            }
        }
    }
    
    init {
        // 确保 PromptManager 已初始化
        if (!LLMService.initialized) {
            LLMService.init(context_)
        }
    }

    /**
     * 生成论文摘要
     * @param title 论文标题
     * @param authors 作者
     * @param abstract 原始摘要
     * @return Result<String> - 生成的摘要或错误
     */
    suspend fun generateSummary(
        title: String,
        authors: String,
        abstract: String
    ): Result<String> {
        return callLLM { provider ->
            val prompt = PromptManager.getPaperSummaryPrompt(title, authors, abstract)
            val systemPrompt = PromptManager.getSystemPrompt("paper_assistant")
            
            val messages = listOf(
                ChatMessage(MessageRole.SYSTEM, systemPrompt),
                ChatMessage(MessageRole.USER, prompt)
            )
            
            provider.chat(messages)
        }
    }

    /**
     * 论文问答
     * @param question 用户问题
     * @param context 参考上下文
     * @return Result<String> - 回答或错误
     */
    suspend fun answerQuestion(
        question: String,
        context: String
    ): Result<String> {
        return callLLM { provider ->
            val prompt = PromptManager.getQAPrompt(question, context)
            val systemPrompt = PromptManager.getSystemPrompt("qa_assistant")
            
            val messages = listOf(
                ChatMessage(MessageRole.SYSTEM, systemPrompt),
                ChatMessage(MessageRole.USER, prompt)
            )
            
            provider.chat(messages)
        }
    }

    /**
     * 翻译文本
     * @param text 待翻译文本
     * @param targetLanguage 目标语言
     * @return Result<String> - 翻译结果或错误
     */
    suspend fun translate(
        text: String,
        targetLanguage: String = "中文"
    ): Result<String> {
        return callLLM { provider ->
            val prompt = PromptManager.getTranslationPrompt(text, targetLanguage)
            val systemPrompt = PromptManager.getSystemPrompt("translator")
            
            val messages = listOf(
                ChatMessage(MessageRole.SYSTEM, systemPrompt),
                ChatMessage(MessageRole.USER, prompt)
            )
            
            provider.chat(messages)
        }
    }

    /**
     * 生成论文详细总结
     * @param pdfText PDF提取的文本内容
     * @return Result<String> - 论文总结或错误
     */
    suspend fun generatePaperSummary(
        pdfText: String
    ): Result<String> {
        return callLLM { provider ->
            val prompt = PromptManager.getPaperSummarizationPrompt(pdfText)
            val systemPrompt = PromptManager.getSystemPrompt("paper_assistant")
            
            val messages = listOf(
                ChatMessage(MessageRole.SYSTEM, systemPrompt),
                ChatMessage(MessageRole.USER, prompt)
            )
            
            provider.chat(messages)
        }
    }

    /**
     * 生成文本的 embedding 向量
     * @param text 输入文本
     * @return Result<Embedding> - embedding 向量或错误
     */
    suspend fun generateEmbedding(
        text: String
    ): Result<Embedding> {
        return callLLM { provider ->
            provider.generateEmbedding(text)
        }
    }

    /**
     * 将用户查询扩展为arXiv搜索关键词
     * @param userQuery 用户输入的自然语言查询
     * @return Result<List<String>> - 扩展后的英文关键词列表
     */
    suspend fun expandQueryForArxiv(
        userQuery: String
    ): Result<List<String>> {
        return callLLM { provider ->
            val prompt = PromptManager.getQueryExpansionPrompt(userQuery)
            val systemPrompt = PromptManager.getSystemPrompt("query_expansion")
            
            val messages = listOf(
                ChatMessage(MessageRole.SYSTEM, systemPrompt),
                ChatMessage(MessageRole.USER, prompt)
            )
            
            val result = provider.chat(messages)
            
            result.map { response ->
                // 解析LLM返回的关键词
                response.split(",")
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
            }
        }
    }

    /**
     * 检查是否已配置 LLM
     */
    suspend fun isConfigured(): Boolean {
        return try {
            val selectedProvider = preferencesManager.selectedProvider.first()
            val provider = LLMFactory.createProvider(context_, preferencesManager.getDataStore(), selectedProvider)
            provider.isConfiguredAsync()
        } catch (e: Exception) {
            false
        }
    }

    /**
     * 获取当前选中的 Provider 显示名称
     */
    suspend fun getCurrentProviderName(): String {
        return try {
            val selectedProvider = preferencesManager.selectedProvider.first()
            val provider = LLMFactory.createProvider(context_, preferencesManager.getDataStore(), selectedProvider)
            provider.getDisplayName()
        } catch (e: Exception) {
            "未知"
        }
    }

    /**
     * 通用 LLM 调用
     * @param block 调用 Lambda，传入 provider，返回 Result
     */
    private suspend fun <T> callLLM(block: suspend (LLMProvider) -> Result<T>): Result<T> {
        return try {
            val selectedProvider = preferencesManager.selectedProvider.first()
            val provider = LLMFactory.createProvider(context_, preferencesManager.getDataStore(), selectedProvider)
            
            if (!provider.isConfiguredAsync()) {
                return Result.failure(Exception("请先在设置页面配置 API Key 和模型：设置 → LLM后端选择 → 输入API Key"))
            }
            
            block(provider)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
