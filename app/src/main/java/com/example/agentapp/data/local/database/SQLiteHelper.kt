package com.example.agentapp.data.local.database

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log

/**
 * SQLite 数据库帮助类
 * 存储论文基础信息和embedding
 */
class SQLiteHelper(context: Context) : SQLiteOpenHelper(
    context,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {

    companion object {
        private const val TAG = "SQLiteHelper"
        const val DATABASE_NAME = "papers.db"
        const val DATABASE_VERSION = 5

        // 表名
        const val TABLE_PAPERS = "paper_chunks"
        const val TABLE_PAPER_INFO = "paper_info"

        // 公共字段
        const val COL_PAPER_ID = "paper_id"
        const val COL_TITLE = "title"
        const val COL_AUTHORS = "authors"
        const val COL_CATEGORIES = "categories"
        const val COL_PUBLISH_DATE = "publish_date"
        const val COL_PDF_PATH = "pdf_path"

        // Chunk字段
        const val COL_CHUNK_INDEX = "chunk_index"
        const val COL_TEXT_CONTENT = "text_content"
        const val COL_EMBEDDING = "embedding"
        const val COL_ABSTRACT = "abstract"

        // 时间字段
        const val COL_CREATED_AT = "created_at"
        const val COL_UPDATED_AT = "updated_at"

        @Volatile
        private var instance: SQLiteHelper? = null

        fun getInstance(context: Context): SQLiteHelper {
            return instance ?: synchronized(this) {
                instance ?: SQLiteHelper(context.applicationContext).also { instance = it }
            }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        // 创建chunks表
        val createChunksTableSql = """
            CREATE TABLE $TABLE_PAPERS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_PAPER_ID TEXT NOT NULL,
                $COL_TITLE TEXT NOT NULL,
                $COL_AUTHORS TEXT,
                $COL_CATEGORIES TEXT,
                $COL_PUBLISH_DATE TEXT,
                $COL_PDF_PATH TEXT,
                $COL_CHUNK_INDEX INTEGER,
                $COL_TEXT_CONTENT TEXT NOT NULL,
                $COL_EMBEDDING BLOB,
                $COL_CREATED_AT INTEGER,
                $COL_UPDATED_AT INTEGER
            )
        """.trimIndent()

        db.execSQL(createChunksTableSql)
        db.execSQL("CREATE INDEX idx_paper_id ON $TABLE_PAPERS($COL_PAPER_ID)")

        // 创建paper_info表
        val createPaperInfoTableSql = """
            CREATE TABLE $TABLE_PAPER_INFO (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_PAPER_ID TEXT NOT NULL UNIQUE,
                $COL_TITLE TEXT NOT NULL,
                $COL_AUTHORS TEXT,
                $COL_ABSTRACT TEXT,
                $COL_CATEGORIES TEXT,
                $COL_PUBLISH_DATE TEXT,
                $COL_PDF_PATH TEXT,
                ai_abstract TEXT,
                summary TEXT,
                $COL_CREATED_AT INTEGER,
                $COL_UPDATED_AT INTEGER
            )
        """.trimIndent()

        db.execSQL(createPaperInfoTableSql)
        db.execSQL("CREATE INDEX idx_info_paper_id ON $TABLE_PAPER_INFO($COL_PAPER_ID)")

        Log.d(TAG, "Database created successfully")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        Log.d(TAG, "Upgrading database from version $oldVersion to $newVersion")
        
        // 重建表（升级到版本5会删除旧的 keywords 和 semantic_desc 字段）
        db.execSQL("DROP TABLE IF EXISTS $TABLE_PAPERS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_PAPER_INFO")
        onCreate(db)
    }

    // ==================== 基础操作 ====================

    /**
     * 插入论文chunk
     */
    fun insertChunk(
        paperId: String,
        title: String,
        authors: String?,
        categories: String?,
        publishDate: String?,
        pdfPath: String?,
        chunkIndex: Int,
        textContent: String,
        embedding: ByteArray?
    ): Long {
        val db = writableDatabase
        val values = ContentValues().apply {
            put(COL_PAPER_ID, paperId)
            put(COL_TITLE, title)
            put(COL_AUTHORS, authors)
            put(COL_CATEGORIES, categories)
            put(COL_PUBLISH_DATE, publishDate)
            put(COL_PDF_PATH, pdfPath)
            put(COL_CHUNK_INDEX, chunkIndex)
            put(COL_TEXT_CONTENT, textContent)
            put(COL_EMBEDDING, embedding)
            put(COL_CREATED_AT, System.currentTimeMillis())
            put(COL_UPDATED_AT, System.currentTimeMillis())
        }

        val id = db.insert(TABLE_PAPERS, null, values)
        Log.d(TAG, "Inserted chunk $chunkIndex for paper $paperId, id: $id")
        return id
    }

    /**
     * 批量插入chunks
     */
    fun insertChunks(chunks: List<PaperChunk>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            chunks.forEach { chunk ->
                val values = ContentValues().apply {
                    put(COL_PAPER_ID, chunk.paperId)
                    put(COL_TITLE, chunk.title)
                    put(COL_AUTHORS, chunk.authors)
                    put(COL_CATEGORIES, chunk.categories)
                    put(COL_PUBLISH_DATE, chunk.publishDate)
                    put(COL_PDF_PATH, chunk.pdfPath)
                    put(COL_CHUNK_INDEX, chunk.chunkIndex)
                    put(COL_TEXT_CONTENT, chunk.textContent)
                    put(COL_EMBEDDING, chunk.embedding)
                    put(COL_CREATED_AT, System.currentTimeMillis())
                    put(COL_UPDATED_AT, System.currentTimeMillis())
                }
                db.insert(TABLE_PAPERS, null, values)
            }
            db.setTransactionSuccessful()
            Log.d(TAG, "Batch inserted ${chunks.size} chunks")
        } finally {
            db.endTransaction()
        }
    }

    /**
     * 获取论文的所有chunks
     */
    fun getChunksByPaperId(paperId: String): List<PaperChunk> {
        val chunks = mutableListOf<PaperChunk>()
        val db = readableDatabase
        val cursor = db.query(
            TABLE_PAPERS,
            null,
            "$COL_PAPER_ID = ?",
            arrayOf(paperId),
            null,
            null,
            "$COL_CHUNK_INDEX ASC"
        )

        cursor.use {
            while (it.moveToNext()) {
                chunks.add(cursorToChunk(it))
            }
        }
        return chunks
    }

    /**
     * 获取所有论文ID列表
     */
    fun getAllPaperIds(): List<String> {
        val paperIds = mutableListOf<String>()
        val db = readableDatabase
        val cursor = db.query(
            TABLE_PAPERS,
            arrayOf(COL_PAPER_ID),
            null,
            null,
            COL_PAPER_ID,
            null,
            null
        )

        cursor.use {
            while (it.moveToNext()) {
                paperIds.add(it.getString(it.getColumnIndexOrThrow(COL_PAPER_ID)))
            }
        }
        return paperIds.distinct()
    }

    /**
     * 检查论文是否已处理（是否有chunks）
     */
    fun hasChunks(paperId: String): Boolean {
        val db = readableDatabase
        val cursor = db.query(
            TABLE_PAPERS,
            arrayOf("COUNT(*)"),
            "$COL_PAPER_ID = ?",
            arrayOf(paperId),
            null,
            null,
            null
        )

        cursor.use {
            if (it.moveToFirst()) {
                return it.getInt(0) > 0
            }
        }
        return false
    }

    /**
     * 搜索与给定embedding相似的chunks
     * 注意：这是简化实现，实际应该使用向量数据库
     */
    fun searchSimilarChunks(paperId: String, queryEmbedding: FloatArray, topK: Int): List<ChunkWithScore> {
        val chunks = getChunksByPaperId(paperId)
        val results = mutableListOf<ChunkWithScore>()
        
        for (chunk in chunks) {
            chunk.embedding?.let { embeddingBytes ->
                val chunkEmbedding = byteArrayToFloatArray(embeddingBytes)
                val similarity = cosineSimilarity(queryEmbedding, chunkEmbedding)
                results.add(ChunkWithScore(
                    textContent = chunk.textContent,
                    similarity = similarity,
                    chunkIndex = chunk.chunkIndex
                ))
            }
        }
        
        // 按相似度排序，返回topK
        return results.sortedByDescending { it.similarity }.take(topK)
    }

    /**
     * 计算余弦相似度
     */
    private fun cosineSimilarity(vec1: FloatArray, vec2: FloatArray): Float {
        if (vec1.size != vec2.size) return 0f
        
        var dotProduct = 0f
        var norm1 = 0f
        var norm2 = 0f
        
        for (i in vec1.indices) {
            dotProduct += vec1[i] * vec2[i]
            norm1 += vec1[i] * vec1[i]
            norm2 += vec2[i] * vec2[i]
        }
        
        val denominator = kotlin.math.sqrt(norm1) * kotlin.math.sqrt(norm2)
        return if (denominator > 0) dotProduct / denominator else 0f
    }

    /**
     * ByteArray转FloatArray
     */
    private fun byteArrayToFloatArray(bytes: ByteArray): FloatArray {
        val floatArray = FloatArray(bytes.size / 4)
        for (i in floatArray.indices) {
            val bits = (bytes[i * 4].toInt() and 0xFF) or
                    ((bytes[i * 4 + 1].toInt() and 0xFF) shl 8) or
                    ((bytes[i * 4 + 2].toInt() and 0xFF) shl 16) or
                    (bytes[i * 4 + 3].toInt() shl 24)
            floatArray[i] = Float.fromBits(bits)
        }
        return floatArray
    }

    /**
     * 删除论文的所有chunks
     */
    fun deleteChunksByPaperId(paperId: String): Int {
        val db = writableDatabase
        val count = db.delete(TABLE_PAPERS, "$COL_PAPER_ID = ?", arrayOf(paperId))
        Log.d(TAG, "Deleted $count chunks for paper $paperId")
        return count
    }

    /**
     * 获取chunk总数
     */
    fun getChunkCount(): Int {
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT COUNT(*) FROM $TABLE_PAPERS", null)
        cursor.use {
            if (it.moveToFirst()) {
                return it.getInt(0)
            }
        }
        return 0
    }

    /**
     * 获取论文数量
     */
    fun getPaperCount(): Int {
        val db = readableDatabase
        val cursor = db.rawQuery(
            "SELECT COUNT(DISTINCT $COL_PAPER_ID) FROM $TABLE_PAPERS",
            null
        )
        cursor.use {
            if (it.moveToFirst()) {
                return it.getInt(0)
            }
        }
        return 0
    }

    private fun cursorToChunk(cursor: android.database.Cursor): PaperChunk {
        return PaperChunk(
            paperId = cursor.getString(cursor.getColumnIndexOrThrow(COL_PAPER_ID)),
            title = cursor.getString(cursor.getColumnIndexOrThrow(COL_TITLE)),
            authors = cursor.getString(cursor.getColumnIndexOrThrow(COL_AUTHORS)),
            categories = cursor.getString(cursor.getColumnIndexOrThrow(COL_CATEGORIES)),
            publishDate = cursor.getString(cursor.getColumnIndexOrThrow(COL_PUBLISH_DATE)),
            pdfPath = cursor.getString(cursor.getColumnIndexOrThrow(COL_PDF_PATH)),
            chunkIndex = cursor.getInt(cursor.getColumnIndexOrThrow(COL_CHUNK_INDEX)),
            textContent = cursor.getString(cursor.getColumnIndexOrThrow(COL_TEXT_CONTENT)),
            embedding = cursor.getBlob(cursor.getColumnIndexOrThrow(COL_EMBEDDING))
        )
    }

    // ==================== paper_info 表操作 ====================

    /**
     * 插入或更新论文信息
     * @param aiAbstract AI生成的摘要（存放在 ai_abstract 字段）
     * @param summary 论文总结
     */
    fun insertOrUpdatePaperInfo(
        paperId: String,
        title: String,
        authors: String?,
        abstract: String?,
        categories: String?,
        publishDate: String?,
        pdfPath: String?,
        aiAbstract: String? = null,
        summary: String? = null
    ): Long {
        val db = writableDatabase
        val values = ContentValues().apply {
            put(COL_PAPER_ID, paperId)
            put(COL_TITLE, title)
            put(COL_AUTHORS, authors)
            put(COL_ABSTRACT, abstract)
            put(COL_CATEGORIES, categories)
            put(COL_PUBLISH_DATE, publishDate)
            put(COL_PDF_PATH, pdfPath)
            put("ai_abstract", aiAbstract)
            put("summary", summary)
            put(COL_CREATED_AT, System.currentTimeMillis())
            put(COL_UPDATED_AT, System.currentTimeMillis())
        }

        // 使用REPLACE，如果存在则更新
        val id = db.insertWithOnConflict(TABLE_PAPER_INFO, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        Log.d(TAG, "Inserted/Updated paper info for $paperId, id: $id")
        return id
    }

    /**
     * 获取论文信息
     */
    fun getPaperInfo(paperId: String): PaperInfo? {
        val db = readableDatabase
        val cursor = db.query(
            TABLE_PAPER_INFO,
            null,
            "$COL_PAPER_ID = ?",
            arrayOf(paperId),
            null,
            null,
            null
        )

        cursor.use {
            if (it.moveToFirst()) {
                return cursorToPaperInfo(it)
            }
        }
        return null
    }

    /**
     * 获取所有论文信息
     */
    fun getAllPaperInfos(): List<PaperInfo> {
        val papers = mutableListOf<PaperInfo>()
        val db = readableDatabase
        val cursor = db.query(
            TABLE_PAPER_INFO,
            null,
            null,
            null,
            null,
            null,
            "$COL_CREATED_AT DESC"
        )

        cursor.use {
            while (it.moveToNext()) {
                papers.add(cursorToPaperInfo(it))
            }
        }
        return papers
    }

    /**
     * 删除论文信息
     */
    fun deletePaperInfo(paperId: String): Int {
        val db = writableDatabase
        val count = db.delete(TABLE_PAPER_INFO, "$COL_PAPER_ID = ?", arrayOf(paperId))
        Log.d(TAG, "Deleted paper info for $paperId, count: $count")
        return count
    }

    private fun cursorToPaperInfo(cursor: android.database.Cursor): PaperInfo {
        val abstractIndex = cursor.getColumnIndex(COL_ABSTRACT)
        val aiAbstractIndex = cursor.getColumnIndex("ai_abstract")
        val summaryIndex = cursor.getColumnIndex("summary")
        
        return PaperInfo(
            paperId = cursor.getString(cursor.getColumnIndexOrThrow(COL_PAPER_ID)),
            title = cursor.getString(cursor.getColumnIndexOrThrow(COL_TITLE)),
            authors = cursor.getString(cursor.getColumnIndexOrThrow(COL_AUTHORS)),
            abstract = if (abstractIndex >= 0) cursor.getString(abstractIndex) else null,
            categories = cursor.getString(cursor.getColumnIndexOrThrow(COL_CATEGORIES)),
            publishDate = cursor.getString(cursor.getColumnIndexOrThrow(COL_PUBLISH_DATE)),
            pdfPath = cursor.getString(cursor.getColumnIndexOrThrow(COL_PDF_PATH)),
            aiAbstract = if (aiAbstractIndex >= 0) cursor.getString(aiAbstractIndex) else null,
            summary = if (summaryIndex >= 0) cursor.getString(summaryIndex) else null,
            createdAt = cursor.getLong(cursor.getColumnIndexOrThrow(COL_CREATED_AT)),
            updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow(COL_UPDATED_AT))
        )
    }
}

/**
 * 论文数据块模型
 */
data class PaperChunk(
    val paperId: String,
    val title: String,
    val authors: String?,
    val categories: String?,
    val publishDate: String?,
    val pdfPath: String?,
    val chunkIndex: Int,
    val textContent: String,
    val embedding: ByteArray?,
    val keywords: String? = null,
    val semanticDesc: String? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as PaperChunk

        if (paperId != other.paperId) return false
        if (chunkIndex != other.chunkIndex) return false

        return true
    }

    override fun hashCode(): Int {
        var result = paperId.hashCode()
        result = 31 * result + chunkIndex
        return result
    }
}

/**
 * 带相似度分数的chunk结果
 */
data class ChunkWithScore(
    val textContent: String,
    val similarity: Float,
    val chunkIndex: Int
)

/**
 * 论文信息模型
 * abstract: arXiv原始摘要
 * aiAbstract: AI生成的摘要
 * summary: 论文总结
 */
data class PaperInfo(
    val paperId: String,
    val title: String,
    val authors: String?,
    val abstract: String?,
    val categories: String?,
    val publishDate: String?,
    val pdfPath: String?,
    val aiAbstract: String?,
    val summary: String?,
    val createdAt: Long,
    val updatedAt: Long
)
