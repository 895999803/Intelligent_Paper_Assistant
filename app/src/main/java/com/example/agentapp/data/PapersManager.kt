package com.example.agentapp.data

import android.content.Context
import android.util.Log
import com.example.agentapp.data.embedding.TextChunker
import com.example.agentapp.data.embedding.EmbeddingGenerator
import com.example.agentapp.data.local.database.ChunkWithScore
import com.example.agentapp.data.local.database.PaperChunk
import com.example.agentapp.data.local.database.PaperInfo
import com.example.agentapp.data.local.database.SQLiteHelper
import com.example.agentapp.data.remote.llm.LLMService
import com.example.agentapp.domain.model.Paper
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 论文管理器
 * 负责管理论文的导入、存储和数据注入
 */
class PapersManager private constructor(private val context: Context) {

    companion object {
        private const val TAG = "PapersManager"
        
        @Volatile
        private var instance: PapersManager? = null

        fun getInstance(context: Context): PapersManager {
            return instance ?: synchronized(this) {
                instance ?: PapersManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val sqliteHelper = SQLiteHelper.getInstance(context)

    // 论文列表 (内存缓存)
    private val _papers = MutableStateFlow<List<Paper>>(emptyList())
    val papers: StateFlow<List<Paper>> = _papers.asStateFlow()

    // 正在处理的论文ID
    private val _processingPapers = MutableStateFlow<Set<String>>(emptySet())
    val processingPapers: StateFlow<Set<String>> = _processingPapers.asStateFlow()

    init {
        // 启动时加载已存在的论文
        loadPapersFromDatabase()
    }

    /**
     * 从数据库加载论文列表
     */
    private fun loadPapersFromDatabase() {
        try {
            // 优先从paper_info表加载（包含完整信息）
            val paperInfos = sqliteHelper.getAllPaperInfos()
            
            if (paperInfos.isNotEmpty()) {
                val loadedPapers = paperInfos.map { info ->
                    Paper(
                        id = info.paperId,
                        title = info.title,
                        authors = info.authors ?: "",
                        abstract = info.abstract ?: "",
                        categories = info.categories?.split(",")?.map { it.trim() } ?: emptyList(),
                        publishDate = info.publishDate ?: "",
                        pdfPath = info.pdfPath,
                        aiAbstract = info.aiAbstract,
                        summary = info.summary,
                        createdAt = info.createdAt,
                        updatedAt = info.updatedAt
                    )
                }
                _papers.value = loadedPapers
                Log.d(TAG, "Loaded ${loadedPapers.size} papers from paper_info table")
            } else {
                // 兼容旧数据：从chunks表加载
                val paperIds = sqliteHelper.getAllPaperIds()
                val loadedPapers = mutableListOf<Paper>()
                
                for (paperId in paperIds) {
                    val chunks = sqliteHelper.getChunksByPaperId(paperId)
                    if (chunks.isNotEmpty()) {
                        val firstChunk = chunks.first()
                        loadedPapers.add(
                            Paper(
                                id = firstChunk.paperId,
                                title = firstChunk.title,
                                authors = firstChunk.authors ?: "",
                                abstract = "",
                                categories = firstChunk.categories?.split(",")?.map { it.trim() } ?: emptyList(),
                                publishDate = firstChunk.publishDate ?: "",
                                pdfPath = firstChunk.pdfPath,
                                aiAbstract = null,
                                createdAt = System.currentTimeMillis(),
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
                }
                
                _papers.value = loadedPapers
                Log.d(TAG, "Loaded ${loadedPapers.size} papers from chunks table (legacy)")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load papers from database", e)
        }
    }

    /**
     * 添加论文并注入数据到数据库
     * 
     * @param paper 论文对象
     * @param onProgress 进度回调 (current, total)
     * @param onComplete 完成回调
     */
    suspend fun addPaperWithEmbedding(
        paper: Paper,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
        onComplete: (Boolean) -> Unit = { }
    ) {
        withContext(Dispatchers.IO) {
            try {
                // 标记为正在处理
                _processingPapers.value = _processingPapers.value + paper.id
                
                Log.d(TAG, "Starting data injection for paper: ${paper.id}")

                // 1. 检查是否已有数据
                if (sqliteHelper.hasChunks(paper.id)) {
                    Log.d(TAG, "Paper ${paper.id} already has chunks, skipping")
                    _processingPapers.value = _processingPapers.value - paper.id
                    onComplete(true)
                    return@withContext
                }

                // 2. 读取PDF文件并提取文本
                val pdfPath = paper.pdfPath
                if (pdfPath.isNullOrBlank()) {
                    Log.e(TAG, "PDF path is null or blank for paper: ${paper.id}")
                    _processingPapers.value = _processingPapers.value - paper.id
                    onComplete(false)
                    return@withContext
                }

                val pdfFile = File(pdfPath)
                if (!pdfFile.exists()) {
                    Log.e(TAG, "PDF file not found: $pdfPath")
                    _processingPapers.value = _processingPapers.value - paper.id
                    onComplete(false)
                    return@withContext
                }

                // 3. 提取文本内容（这里使用简化实现）
                // 完整实现需要使用PdfBox或MLKit提取PDF文本
                val textContent = extractTextFromPdf(pdfFile)
                
                if (textContent.isBlank()) {
                    Log.e(TAG, "Failed to extract text from PDF")
                    _processingPapers.value = _processingPapers.value - paper.id
                    onComplete(false)
                    return@withContext
                }

                // 4. 文本分块
                val chunks = TextChunker.chunkText(textContent, chunkSize = 1000)
                Log.d(TAG, "Split text into ${chunks.size} chunks")

                // 5. 为每个chunk生成embedding并存储
                val total = chunks.size
                onProgress(0, total)

                // 初始化 LLM 服务
                val llmService = LLMService.getInstance(context)

                chunks.forEachIndexed { index, chunkText ->
                    // 调用 LLM 生成 embedding 向量
                    var embeddingBytes: ByteArray? = null
                    
                    val embeddingResult = llmService.generateEmbedding(chunkText)
                    embeddingResult.onSuccess { embedding ->
                        // 将 FloatArray 转换为 ByteArray 存储
                        embeddingBytes = EmbeddingGenerator.floatArrayToByteArray(embedding.vector)
                        Log.d(TAG, "Generated embedding for chunk $index: dimension=${embedding.vector.size}")
                    }.onFailure { e ->
                        Log.w(TAG, "Failed to generate embedding for chunk $index: ${e.message}")
                    }

                    // 创建chunk对象
                    val chunk = PaperChunk(
                        paperId = paper.id,
                        title = paper.title,
                        authors = paper.authors,
                        categories = paper.categories.joinToString(","),
                        publishDate = paper.publishDate,
                        pdfPath = pdfPath,
                        chunkIndex = index,
                        textContent = chunkText,
                        embedding = embeddingBytes
                    )

                    // 存储到数据库
                    sqliteHelper.insertChunk(
                        paperId = chunk.paperId,
                        title = chunk.title,
                        authors = chunk.authors,
                        categories = chunk.categories,
                        publishDate = chunk.publishDate,
                        pdfPath = chunk.pdfPath,
                        chunkIndex = chunk.chunkIndex,
                        textContent = chunk.textContent,
                        embedding = chunk.embedding
                    )

                    onProgress(index + 1, total)
                    Log.d(TAG, "Processed chunk ${index + 1}/$total with embedding")
                }

                // 6. 保存论文信息到paper_info表
                sqliteHelper.insertOrUpdatePaperInfo(
                    paperId = paper.id,
                    title = paper.title,
                    authors = paper.authors,
                    abstract = paper.abstract,
                    categories = paper.categories.joinToString(","),
                    publishDate = paper.publishDate,
                    pdfPath = pdfPath,
                    aiAbstract = paper.aiAbstract,
                    summary = paper.summary
                )

                // 7. 更新内存中的论文列表
                _papers.value = _papers.value + paper

                Log.d(TAG, "Data injection completed for paper: ${paper.id}")
                _processingPapers.value = _processingPapers.value - paper.id
                onComplete(true)

            } catch (e: Exception) {
                Log.e(TAG, "Failed to inject data for paper: ${paper.id}", e)
                _processingPapers.value = _processingPapers.value - paper.id
                onComplete(false)
            }
        }
    }

    /**
     * 使用PdfBox提取PDF文本
     */
    private fun extractTextFromPdf(pdfFile: File): String {
        Log.d(TAG, "Extracting text from PDF using PdfBox: ${pdfFile.name}")
        
        return try {
            // 初始化PdfBox资源加载器
            PDFBoxResourceLoader.init(context)
            
            // 加载PDF文档
            val document = PDDocument.load(pdfFile)
            
            // 创建文本提取器
            val textStripper = PDFTextStripper()
            
            // 设置排序选项（按页码排序）
            textStripper.sortByPosition = true
            
            // 提取所有文本
            val text = textStripper.getText(document)
            
            // 关闭文档
            document.close()
            
            Log.d(TAG, "Extracted ${text.length} characters from PDF")
            text
            
        } catch (e: Exception) {
            Log.e(TAG, "Error extracting text from PDF", e)
            ""
        }
    }

    /**
     * 删除论文及其数据
     */
    suspend fun deletePaper(paperId: String) {
        withContext(Dispatchers.IO) {
            try {
                // 删除数据库中的chunks
                sqliteHelper.deleteChunksByPaperId(paperId)
                
                // 删除paper_info表中的记录
                sqliteHelper.deletePaperInfo(paperId)
                
                // 更新内存列表
                _papers.value = _papers.value.filter { it.id != paperId }
                
                Log.d(TAG, "Deleted paper: $paperId")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete paper: $paperId", e)
            }
        }
    }

    /**
     * 获取已处理的论文数量
     */
    fun getProcessedPaperCount(): Int {
        return sqliteHelper.getPaperCount()
    }

    /**
     * 获取chunk总数
     */
    fun getChunkCount(): Int {
        return sqliteHelper.getChunkCount()
    }

    /**
     * 检查论文是否正在处理
     */
    fun isProcessing(paperId: String): Boolean {
        return paperId in _processingPapers.value
    }

    /**
     * 刷新论文列表
     */
    fun refresh() {
        loadPapersFromDatabase()
    }

    /**
     * 检查论文是否已存在
     */
    fun hasPaper(paperId: String): Boolean {
        return paperId in _papers.value.map { it.id }
    }

    /**
     * 添加论文到列表（同时保存到数据库）
     * @return 是否成功保存到数据库
     */
    fun addPaper(paper: Paper): Boolean {
        if (!hasPaper(paper.id)) {
            try {
                // 保存到数据库 paper_info 表
                sqliteHelper.insertOrUpdatePaperInfo(
                    paperId = paper.id,
                    title = paper.title,
                    authors = paper.authors,
                    abstract = paper.abstract,
                    categories = paper.categories.joinToString(","),
                    publishDate = paper.publishDate,
                    pdfPath = paper.pdfPath,
                    aiAbstract = paper.aiAbstract
                )
                
                // 添加到内存列表
                _papers.value = _papers.value + paper
                return true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to add paper to database", e)
                return false
            }
        }
        return false
    }

    /**
     * 检查论文是否已有注入数据
     */
    fun hasChunks(paperId: String): Boolean {
        return sqliteHelper.hasChunks(paperId)
    }

    /**
     * 搜索与问题相关的chunks
     * 使用 LLM 生成的 embedding 向量进行语义相似度检索
     */
    suspend fun searchChunks(paperId: String, query: String, topK: Int = 5): List<ChunkWithScore> {
        return withContext(Dispatchers.IO) {
            try {
                // 1. 调用 LLM 将用户问题转换为 embedding 向量
                val llmService = LLMService.getInstance(context)
                val queryEmbedding = llmService.generateEmbedding(query)
                    .getOrNull()?.vector
                
                if (queryEmbedding == null) {
                    Log.e(TAG, "Failed to generate query embedding")
                    return@withContext emptyList()
                }
                
                Log.d(TAG, "Generated query embedding: dimension=${queryEmbedding.size}")
                
                // 2. 将 query embedding 转换为 ByteArray
                val queryEmbeddingBytes = EmbeddingGenerator.floatArrayToByteArray(queryEmbedding)
                
                // 3. 使用 SQLite 的余弦相似度搜索
                val results = sqliteHelper.searchSimilarChunks(paperId, queryEmbedding, topK)
                
                Log.d(TAG, "Search completed: found ${results.size} related chunks")
                results
            } catch (e: Exception) {
                Log.e(TAG, "Failed to search chunks", e)
                emptyList()
            }
        }
    }

    /**
     * 更新论文摘要（AI生成）
     */
    suspend fun updateAiAbstract(paperId: String, aiAbstract: String) {
        withContext(Dispatchers.IO) {
            try {
                // 获取现有论文信息
                val existingInfo = sqliteHelper.getPaperInfo(paperId)
                if (existingInfo != null) {
                    // 更新AI摘要
                    sqliteHelper.insertOrUpdatePaperInfo(
                        paperId = existingInfo.paperId,
                        title = existingInfo.title,
                        authors = existingInfo.authors,
                        abstract = existingInfo.abstract,
                        categories = existingInfo.categories,
                        publishDate = existingInfo.publishDate,
                        pdfPath = existingInfo.pdfPath,
                        aiAbstract = aiAbstract,
                        summary = existingInfo.summary
                    )
                    
                    // 更新内存中的论文列表
                    _papers.value = _papers.value.map { paper ->
                        if (paper.id == paperId) {
                            paper.copy(aiAbstract = aiAbstract)
                        } else {
                            paper
                        }
                    }
                    
                    Log.d(TAG, "Updated AI abstract for paper: $paperId")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to update AI abstract for paper: $paperId", e)
            }
        }
    }

    /**
     * 更新论文总结
     */
    suspend fun updateSummary(paperId: String, summary: String) {
        withContext(Dispatchers.IO) {
            try {
                // 获取现有论文信息
                val existingInfo = sqliteHelper.getPaperInfo(paperId)
                if (existingInfo != null) {
                    // 更新论文总结
                    sqliteHelper.insertOrUpdatePaperInfo(
                        paperId = existingInfo.paperId,
                        title = existingInfo.title,
                        authors = existingInfo.authors,
                        abstract = existingInfo.abstract,
                        categories = existingInfo.categories,
                        publishDate = existingInfo.publishDate,
                        pdfPath = existingInfo.pdfPath,
                        aiAbstract = existingInfo.aiAbstract,
                        summary = summary
                    )
                    
                    // 更新内存中的论文列表
                    _papers.value = _papers.value.map { paper ->
                        if (paper.id == paperId) {
                            paper.copy(summary = summary)
                        } else {
                            paper
                        }
                    }
                    
                    Log.d(TAG, "Updated summary for paper: $paperId")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to update summary for paper: $paperId", e)
            }
        }
    }

    /**
     * 获取PDF文本内容（用于生成论文总结）
     */
    suspend fun getPdfText(paperId: String): String? {
        return withContext(Dispatchers.IO) {
            try {
                val paper = _papers.value.find { it.id == paperId }
                val pdfPath = paper?.pdfPath
                if (pdfPath.isNullOrBlank()) {
                    return@withContext null
                }
                
                val pdfFile = File(pdfPath)
                if (!pdfFile.exists()) {
                    return@withContext null
                }
                
                extractTextFromPdf(pdfFile)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get PDF text for paper: $paperId", e)
                null
            }
        }
    }
}
