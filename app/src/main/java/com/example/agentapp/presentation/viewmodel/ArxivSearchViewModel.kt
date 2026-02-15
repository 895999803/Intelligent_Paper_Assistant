package com.example.agentapp.presentation.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.agentapp.data.remote.llm.LLMService
import com.example.agentapp.domain.model.ArxivSearchItem
import com.example.agentapp.domain.model.Paper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.logging.HttpLoggingInterceptor
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * ArxivSearch ViewModel
 * 管理 arXiv 论文搜索和导入功能
 */
class ArxivSearchViewModel(private val context: Context) : ViewModel() {

    companion object {
        private const val TAG = "ArxivSearchVM"
        private const val PDF_DIR = "pdfs"
    }

    private val okHttpClient: OkHttpClient

    init {
        Log.d(TAG, "Initializing ArxivSearchViewModel with context")
        
        // 创建 OkHttp logging interceptor
        val loggingInterceptor = HttpLoggingInterceptor { message ->
            Log.d(TAG, "OkHttp: $message")
        }.apply {
            level = HttpLoggingInterceptor.Level.BODY
        }

        okHttpClient = OkHttpClient.Builder()
            .addInterceptor(loggingInterceptor)
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()

        Log.d(TAG, "OkHttpClient created, StateFlows initialized")
    }

    // UI State
    private val _searchResults = MutableStateFlow<List<ArxivSearchItem>>(emptyList())
    val searchResults: StateFlow<List<ArxivSearchItem>> = _searchResults.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _importStatus = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val importStatus: StateFlow<Map<String, Boolean>> = _importStatus.asStateFlow()

    private val _importingPaperId = MutableStateFlow<String?>(null)
    val importingPaperId: StateFlow<String?> = _importingPaperId.asStateFlow()

    // 查询扩展状态
    private val _isExpandingQuery = MutableStateFlow(false)
    val isExpandingQuery: StateFlow<Boolean> = _isExpandingQuery.asStateFlow()

    private val _expandedKeywords = MutableStateFlow<List<String>>(emptyList())
    val expandedKeywords: StateFlow<List<String>> = _expandedKeywords.asStateFlow()

    private val _originalQuery = MutableStateFlow("")
    val originalQuery: StateFlow<String> = _originalQuery.asStateFlow()
    
    // 关键词确认状态 - 用于"需要确认"模式
    private val _keywordsConfirmed = MutableStateFlow(false)
    val keywordsConfirmed: StateFlow<Boolean> = _keywordsConfirmed.asStateFlow()

    /**
     * 搜索 arXiv 论文
     */
    fun searchPapers(keyword: String, maxResults: Int = 8) {
        Log.d(TAG, "searchPapers called with keyword: $keyword, maxResults: $maxResults")
        
        if (keyword.isBlank()) {
            Log.w(TAG, "Keyword is blank, setting error")
            _error.value = "请输入搜索关键词"
            return
        }

        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            _searchResults.value = emptyList()
            _keywordsConfirmed.value = false
            
            Log.d(TAG, "Starting search for: $keyword")
            
            try {
                // 构建 URL - 使用 HTTPS
                val query = keyword.trim()
                val url = "https://export.arxiv.org/api/query?search_query=all:$query&max_results=$maxResults&sortBy=relevance&sortOrder=descending"
                Log.d(TAG, "Making request to: $url")
                
                val response = withContext(Dispatchers.IO) {
                    val request = Request.Builder()
                        .url(url)
                        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                        .get()
                        .build()
                    
                    okHttpClient.newCall(request).execute().use { call ->
                        call.body?.string() ?: ""
                    }
                }
                
                Log.d(TAG, "Response length: ${response.length}")
                
                // 解析 XML
                val results = parseArxivResponse(response)
                Log.d(TAG, "Parsed ${results.size} entries")
                
                if (results.isEmpty()) {
                    _error.value = "未找到相关论文"
                } else {
                    _searchResults.value = results
                }
                
                Log.d(TAG, "Search completed successfully. Found ${results.size} papers")
                
            } catch (e: Exception) {
                Log.e(TAG, "Search failed with exception", e)
                Log.e(TAG, "Exception message: ${e.message}")
                Log.e(TAG, "Exception type: ${e.javaClass.name}")
                _error.value = "搜索失败: ${e.message}"
            } finally {
                _isLoading.value = false
                Log.d(TAG, "Search finished, loading state: false")
            }
        }
    }

    /**
     * 使用LLM扩展查询并搜索
     * 策略：AND搜索为主，结果不足时用OR补充
     */
    fun expandQueryAndSearch(userQuery: String, maxResults: Int = 8) {
        Log.d(TAG, "expandQueryAndSearch called with userQuery: $userQuery")
        
        if (userQuery.isBlank()) {
            _error.value = "请输入搜索内容"
            return
        }

        viewModelScope.launch {
            _isExpandingQuery.value = true
            _isLoading.value = true
            _error.value = null
            _searchResults.value = emptyList()
            _originalQuery.value = userQuery
            _keywordsConfirmed.value = false
            
            try {
                // 1. 调用LLM扩展查询
                val llmService = LLMService.getInstance(context)
                
                // 捕获异常，避免崩溃
                val isConfigured = try {
                    llmService.isConfigured()
                } catch (e: Exception) {
                    Log.e(TAG, "Error checking LLM configuration", e)
                    false
                }
                
                if (!isConfigured) {
                    Log.w(TAG, "LLM not configured, falling back to direct search")
                    _error.value = "请先在设置中配置LLM"
                    searchPapers(userQuery, maxResults)
                    return@launch
                }
                
                val expansionResult = llmService.expandQueryForArxiv(userQuery)
                
                expansionResult.fold(
                    onSuccess = { keywords ->
                        Log.d(TAG, "LLM expanded keywords: $keywords")
                        _expandedKeywords.value = keywords
                        
                        if (keywords.isEmpty()) {
                            // 如果没有生成关键词，直接用原始查询
                            searchPapers(userQuery, maxResults)
                            return@fold
                        }
                        
                        // 关键词已准备好，等待用户确认
                        // 搜索会在用户确认后执行
                    },
                    onFailure = { e ->
                        Log.e(TAG, "Query expansion failed", e)
                        _error.value = "查询扩展失败: ${e.message}"
                        // 如果扩展失败，直接使用原始查询
                        searchPapers(userQuery, maxResults)
                    }
                )
            } catch (e: Exception) {
                Log.e(TAG, "expandQueryAndSearch failed", e)
                _error.value = "查询扩展失败: ${e.message}"
                // 回退到直接搜索
                searchPapers(userQuery, maxResults)
            } finally {
                _isExpandingQuery.value = false
                _isLoading.value = false
            }
        }
    }

    /**
     * 确认关键词并执行搜索
     * 当设置"需要确认"时，调用此方法
     */
    fun confirmKeywordsAndSearch(maxResults: Int = 8) {
        val keywords = _expandedKeywords.value
        val userQuery = _originalQuery.value
        
        if (keywords.isEmpty()) {
            _error.value = "没有可用的关键词"
            return
        }
        
        viewModelScope.launch {
            _keywordsConfirmed.value = true
            _isLoading.value = true
            
            try {
                // 使用AND逻辑搜索
                val andQuery = keywords.joinToString("+")
                Log.d(TAG, "Confirmed keywords, AND query: $andQuery")
                
                try {
                    val andResults = searchArxivSync(andQuery, maxResults)
                    Log.d(TAG, "AND search returned ${andResults.size} results")
                    
                    // 如果结果不足，用OR补充
                    if (andResults.size < maxResults) {
                        val remainingCount = maxResults - andResults.size
                        val orQuery = keywords.joinToString("+")
                        Log.d(TAG, "OR query to supplement: $orQuery")
                        
                        val orResults = searchArxivSync(orQuery, remainingCount)
                        
                        // 合并结果，去重
                        val existingIds = andResults.map { it.id }.toSet()
                        val supplementalResults = orResults.filter { it.id !in existingIds }
                        
                        val combinedResults = andResults + supplementalResults
                        Log.d(TAG, "Setting combined results: ${combinedResults.size}")
                        _searchResults.value = combinedResults
                    } else {
                        Log.d(TAG, "Setting AND results: ${andResults.size}")
                        _searchResults.value = andResults
                    }
                    
                    if (_searchResults.value.isEmpty()) {
                        _error.value = "未找到相关论文"
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error in search logic", e)
                    _error.value = "搜索出错: ${e.message}"
                }
            } finally {
                _isLoading.value = false
            }
        }
    }

    /**
     * 同步搜索arXiv（不更新UI状态）
     */
    private suspend fun searchArxivSync(keyword: String, maxResults: Int): List<ArxivSearchItem> {
        return withContext(Dispatchers.IO) {
            try {
                val query = keyword.trim()
                val url = "https://export.arxiv.org/api/query?search_query=all:$query&max_results=$maxResults&sortBy=relevance&sortOrder=descending"
                
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    .get()
                    .build()
                
                val response = okHttpClient.newCall(request).execute().use { call ->
                    call.body?.string() ?: ""
                }
                
                parseArxivResponse(response)
            } catch (e: Exception) {
                Log.e(TAG, "searchArxivSync failed for keyword: $keyword", e)
                emptyList()
            }
        }
    }

    /**
     * 更新关键词列表并重新搜索
     */
    fun updateKeywordsAndSearch(keywords: List<String>, maxResults: Int = 8) {
        _expandedKeywords.value = keywords
        _keywordsConfirmed.value = false
        
        if (keywords.isEmpty()) {
            _error.value = "请输入至少一个关键词"
            return
        }
        
        // 使用AND逻辑搜索
        val query = keywords.joinToString("+")
        searchPapers(query, maxResults)
    }

    /**
     * 导入论文（下载 PDF 并保存）
     * 返回值：成功返回 Paper 对象，失败返回 null
     */
    fun importPaper(
        item: ArxivSearchItem,
        onSuccess: (Paper) -> Unit,
        onError: (String) -> Unit
    ) {
        Log.d(TAG, "importPaper called for paper: ${item.id}")
        
        // 如果没有PDF链接，尝试根据论文ID构造
        var pdfUrl = item.pdfUrl
        if (pdfUrl.isBlank()) {
            Log.w(TAG, "No PDF URL in search result, constructing from paper ID: ${item.id}")
            // arXiv PDF URL格式: https://arxiv.org/pdf/{id}.pdf
            pdfUrl = "https://arxiv.org/pdf/${item.id}.pdf"
            Log.d(TAG, "Constructed PDF URL: $pdfUrl")
        }

        viewModelScope.launch {
            _importingPaperId.value = item.id
            _error.value = null
            
            try {
                // 下载 PDF
                val pdfPath = downloadPdf(pdfUrl, item.id)
                
                if (pdfPath == null) {
                    onError("PDF 下载失败")
                    _importingPaperId.value = null
                    return@launch
                }
                
                // 创建 Paper 对象
                val paper = Paper(
                    id = item.id,
                    title = item.title,
                    authors = item.authors.joinToString(", "),
                    abstract = item.summary,
                    categories = item.categories,
                    publishDate = item.published,
                    pdfPath = pdfPath,
                    aiAbstract = null,
                    createdAt = System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
                
                // 标记为已导入
                _importStatus.value = _importStatus.value + (item.id to true)
                _importingPaperId.value = null
                
                Log.d(TAG, "Paper imported successfully: ${paper.title}")
                onSuccess(paper)
                
            } catch (e: Exception) {
                Log.e(TAG, "Import failed", e)
                _importingPaperId.value = null
                onError("导入失败: ${e.message}")
            }
        }
    }

    /**
     * 下载 PDF 文件
     */
    private suspend fun downloadPdf(pdfUrl: String, paperId: String): String? {
        return withContext(Dispatchers.IO) {
            try {
                Log.d(TAG, "Downloading PDF from: $pdfUrl")
                
                // 创建 PDF 目录
                val pdfDir = File(context.filesDir, PDF_DIR)
                if (!pdfDir.exists()) {
                    pdfDir.mkdirs()
                }
                
                // 生成唯一文件名
                val uniqueId = UUID.randomUUID().toString().take(8)
                val destFile = File(pdfDir, "${paperId}_$uniqueId.pdf")
                
                // 下载 PDF
                val request = Request.Builder()
                    .url(pdfUrl)
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    .build()
                
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        Log.e(TAG, "PDF download failed: ${response.code}")
                        return@withContext null
                    }
                    
                    response.body?.byteStream()?.use { inputStream ->
                        FileOutputStream(destFile).use { outputStream ->
                            inputStream.copyTo(outputStream)
                        }
                    }
                }
                
                Log.d(TAG, "PDF saved to: ${destFile.absolutePath}")
                destFile.absolutePath
                
            } catch (e: Exception) {
                Log.e(TAG, "Error downloading PDF", e)
                null
            }
        }
    }

    /**
     * 手动解析 arXiv API 返回的 XML
     */
    private fun parseArxivResponse(xml: String): List<ArxivSearchItem> {
        val results = mutableListOf<ArxivSearchItem>()
        
        try {
            val entryStart = "<entry>"
            val entryEnd = "</entry>"
            
            var currentIndex = 0
            while (true) {
                val startIndex = xml.indexOf(entryStart, currentIndex)
                if (startIndex == -1) break
                
                val endIndex = xml.indexOf(entryEnd, startIndex)
                if (endIndex == -1) break
                
                val entryXml = xml.substring(startIndex + entryStart.length, endIndex)
                
                // 解析 ID
                val id = extractTag(entryXml, "id")
                    .removePrefix("http://arxiv.org/abs/")
                    .removePrefix("https://arxiv.org/abs/")
                    .trim()
                
                // 解析标题
                val title = extractTag(entryXml, "title")
                    .replace("\n", " ")
                    .replace("\r", " ")
                    .trim()
                
                // 解析摘要
                val summary = extractTag(entryXml, "summary")
                    .replace("\n", " ")
                    .replace("\r", " ")
                    .trim()
                
                // 解析发布日期
                val published = extractTag(entryXml, "published").take(10)
                
                // 解析作者
                val authors = mutableListOf<String>()
                var authorStart = 0
                while (true) {
                    val nameStart = entryXml.indexOf("<name>", authorStart)
                    if (nameStart == -1) break
                    val nameEnd = entryXml.indexOf("</name>", nameStart)
                    if (nameEnd == -1) break
                    val authorName = entryXml.substring(nameStart + 6, nameEnd).trim()
                    if (authorName.isNotEmpty()) {
                        authors.add(authorName)
                    }
                    authorStart = nameEnd + 7
                }
                
                // 解析分类
                val categories = mutableListOf<String>()
                var catStart = 0
                while (true) {
                    val termIndex = entryXml.indexOf("term=\"", catStart)
                    if (termIndex == -1) break
                    val termEnd = entryXml.indexOf("\"", termIndex + 6)
                    if (termEnd == -1) break
                    val category = entryXml.substring(termIndex + 6, termEnd).trim()
                    if (category.isNotEmpty()) {
                        categories.add(category)
                    }
                    catStart = termEnd + 1
                }
                
                // 解析 PDF 链接
                var pdfUrl = ""
                var linkStart = 0
                while (true) {
                    val linkTitleStart = entryXml.indexOf("title=\"pdf\"", linkStart)
                    if (linkTitleStart == -1) break
                    val hrefStart = entryXml.indexOf("href=\"", linkTitleStart)
                    if (hrefStart == -1) break
                    val hrefEnd = entryXml.indexOf("\"", hrefStart + 6)
                    if (hrefEnd == -1) break
                    pdfUrl = entryXml.substring(hrefStart + 6, hrefEnd)
                    break
                }
                
                if (title.isNotEmpty()) {
                    results.add(
                        ArxivSearchItem(
                            id = id,
                            title = title,
                            summary = summary,
                            authors = authors,
                            categories = categories,
                            published = published,
                            pdfUrl = pdfUrl,
                            isImported = false
                        )
                    )
                }
                
                currentIndex = endIndex + entryEnd.length
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing XML", e)
        }
        
        return results
    }

    /**
     * 提取 XML 标签内容
     */
    private fun extractTag(xml: String, tag: String): String {
        val startTag = "<$tag>"
        val endTag = "</$tag>"
        
        val startIndex = xml.indexOf(startTag)
        if (startIndex == -1) return ""
        
        val endIndex = xml.indexOf(endTag, startIndex + startTag.length)
        if (endIndex == -1) return ""
        
        return xml.substring(startIndex + startTag.length, endIndex)
    }

    /**
     * 标记论文已导入
     */
    fun markAsImported(paperId: String) {
        Log.d(TAG, "markAsImported called for paper: $paperId")
        _importStatus.value = _importStatus.value + (paperId to true)
    }

    /**
     * 检查论文是否正在导入
     */
    fun isPaperImporting(paperId: String): Boolean {
        return _importingPaperId.value == paperId
    }

    /**
     * 清除搜索结果
     */
    fun clearResults() {
        Log.d(TAG, "clearResults called")
        _searchResults.value = emptyList()
        _importStatus.value = emptyMap()
        _expandedKeywords.value = emptyList()
        _keywordsConfirmed.value = false
    }

    /**
     * 清除错误
     */
    fun clearError() {
        Log.d(TAG, "clearError called")
        _error.value = null
    }

    /**
     * ViewModel Factory
     */
    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ArxivSearchViewModel(context.applicationContext) as T
        }
    }
}
