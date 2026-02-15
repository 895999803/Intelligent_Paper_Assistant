package com.example.agentapp.presentation.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.agentapp.data.local.datastore.PreferencesManager
import com.example.agentapp.data.local.pdf.ImportResult
import com.example.agentapp.data.local.pdf.PdfProcessor
import com.example.agentapp.data.remote.llm.ChatMessage
import com.example.agentapp.data.remote.llm.LLMFactory
import com.example.agentapp.data.remote.llm.LLMProvider
import com.example.agentapp.data.remote.llm.MessageRole
import com.example.agentapp.domain.model.LLMProviderType
import com.example.agentapp.domain.model.Paper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Papers ViewModel
 * 管理论文列表和导入功能
 */
class PapersViewModel(private val context: Context) : ViewModel() {

    private val _papers = MutableStateFlow<List<Paper>>(emptyList())
    val papers: StateFlow<List<Paper>> = _papers.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val pdfProcessor = PdfProcessor(context)

    /**
     * 导入 PDF 文件
     */
    fun importPdf(uri: Uri, onSuccess: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null

            when (val result = pdfProcessor.importPdf(uri)) {
                is ImportResult.Success -> {
                    // 添加到列表
                    _papers.value = _papers.value + result.paper
                    _isLoading.value = false
                    onSuccess()
                }
                is ImportResult.Error -> {
                    _error.value = result.message
                    _isLoading.value = false
                    onError(result.message)
                }
            }
        }
    }

    /**
     * 删除论文
     */
    fun deletePaper(paperId: String) {
        viewModelScope.launch {
            pdfProcessor.deletePdf(paperId)
            _papers.value = _papers.value.filter { it.id != paperId }
        }
    }

    /**
     * 搜索论文
     */
    fun searchPapers(query: String): List<Paper> {
        if (query.isBlank()) return _papers.value
        return _papers.value.filter { paper ->
            paper.title.contains(query, ignoreCase = true) ||
            paper.authors.contains(query, ignoreCase = true) ||
            paper.abstract.contains(query, ignoreCase = true)
        }
    }

    /**
     * 获取论文详情
     */
    fun getPaper(paperId: String): Paper? {
        return _papers.value.find { it.id == paperId }
    }

    /**
     * 添加论文（从 arXiv 导入）
     */
    fun addPaper(paper: Paper) {
        _papers.value = _papers.value + paper
    }

    /**
     * 清除错误
     */
    fun clearError() {
        _error.value = null
    }

    /**
     * 生成论文摘要
     */
    fun generateSummary(paper: Paper, onSuccess: (String) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null

            try {
                val preferencesManager = PreferencesManager(context)
                
                // 获取选中的 Provider
                val selectedProvider = preferencesManager.selectedProvider.first()
                val provider = LLMFactory.createProvider(context, preferencesManager.getDataStore(), selectedProvider)
                
                if (!provider.isConfigured()) {
                    _error.value = "请先在设置中配置 API Key"
                    _isLoading.value = false
                    onError("请先在设置中配置 API Key")
                    return@launch
                }

                // 构建 Prompt
                val prompt = """
                    请为以下论文生成简洁的中文摘要（200字以内）：

                    标题：${paper.title}
                    作者：${paper.authors}
                    摘要：${paper.abstract}
                """.trimIndent()

                val messages = listOf(
                    ChatMessage(MessageRole.SYSTEM, "你是一个学术论文助手，擅长总结和解释学术论文。"),
                    ChatMessage(MessageRole.USER, prompt)
                )

                val result = provider.chat(messages)
                result.onSuccess { summary ->
                    // 更新论文列表中的摘要（ai_abstract）
                    val updatedPapers = _papers.value.map {
                        if (it.id == paper.id) it.copy(aiAbstract = summary) else it
                    }
                    _papers.value = updatedPapers
                    _isLoading.value = false
                    onSuccess(summary)
                }.onFailure { e ->
                    _error.value = "生成摘要失败: ${e.message}"
                    _isLoading.value = false
                    onError("生成摘要失败: ${e.message}")
                }
            } catch (e: Exception) {
                _error.value = "生成摘要失败: ${e.message}"
                _isLoading.value = false
                onError("生成摘要失败: ${e.message}")
            }
        }
    }

    /**
     * 获取当前选中的 LLM Provider
     */
    fun getCurrentLLMProvider(): LLMProvider? {
        return try {
            val preferencesManager = PreferencesManager(context)
            val selectedProvider = kotlinx.coroutines.runBlocking {
                preferencesManager.selectedProvider.first()
            }
            LLMFactory.createProvider(context, preferencesManager.getDataStore(), selectedProvider)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * ViewModel Factory - 需要外部传入 Context
     */
    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PapersViewModel(context.applicationContext) as T
        }
    }
}
