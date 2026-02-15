package com.example.agentapp.data.embedding

import android.util.Log
import kotlin.math.sqrt

/**
 * Embedding 工具类
 * 
 * 提供 FloatArray 和 ByteArray 之间的转换工具方法
 * embedding 生成已移至 LLMService.generateEmbedding()
 */
object EmbeddingGenerator {

    private const val TAG = "EmbeddingGenerator"
    
    // 标准embedding维度（用于兼容性）
    const val EMBEDDING_DIMENSION = 384

    /**
     * 将FloatArray转换为ByteArray用于数据库存储
     */
    fun floatArrayToByteArray(array: FloatArray): ByteArray {
        val byteArray = ByteArray(array.size * 4)
        for (i in array.indices) {
            val bits = array[i].toRawBits()
            byteArray[i * 4] = (bits and 0xFF).toByte()
            byteArray[i * 4 + 1] = ((bits shr 8) and 0xFF).toByte()
            byteArray[i * 4 + 2] = ((bits shr 16) and 0xFF).toByte()
            byteArray[i * 4 + 3] = (bits shr 24).toByte()
        }
        return byteArray
    }

    /**
     * 将ByteArray转换回FloatArray
     */
    fun byteArrayToFloatArray(byteArray: ByteArray): FloatArray {
        val floatArray = FloatArray(byteArray.size / 4)
        for (i in floatArray.indices) {
            val bits = (byteArray[i * 4].toInt() and 0xFF) or
                    ((byteArray[i * 4 + 1].toInt() and 0xFF) shl 8) or
                    ((byteArray[i * 4 + 2].toInt() and 0xFF) shl 16) or
                    (byteArray[i * 4 + 3].toInt() shl 24)
            floatArray[i] = Float.fromBits(bits)
        }
        return floatArray
    }

    /**
     * 计算余弦相似度
     */
    fun cosineSimilarity(vec1: FloatArray, vec2: FloatArray): Float {
        if (vec1.size != vec2.size) {
            Log.w(TAG, "Vector sizes don't match: ${vec1.size} vs ${vec2.size}")
            return 0f
        }

        var dotProduct = 0f
        var norm1 = 0f
        var norm2 = 0f

        for (i in vec1.indices) {
            dotProduct += vec1[i] * vec2[i]
            norm1 += vec1[i] * vec1[i]
            norm2 += vec2[i] * vec2[i]
        }

        val denominator = sqrt(norm1) * sqrt(norm2)
        return if (denominator > 0) dotProduct / denominator else 0f
    }

    /**
     * 释放资源
     */
    fun close() {
        // 无资源需要释放
    }
}

/**
 * 文本分块器
 * 将长文本分割成较小的chunks
 */
object TextChunker {

    private const val TAG = "TextChunker"
    
    const val DEFAULT_CHUNK_SIZE = 1000
    const val DEFAULT_CHUNK_OVERLAP = 100

    /**
     * 将文本分割成chunks
     */
    fun chunkText(
        text: String,
        chunkSize: Int = DEFAULT_CHUNK_SIZE,
        overlap: Int = DEFAULT_CHUNK_OVERLAP
    ): List<String> {
        if (text.isBlank()) {
            Log.w(TAG, "Empty text provided for chunking")
            return emptyList()
        }

        val chunks = mutableListOf<String>()
        var startIndex = 0
        
        while (startIndex < text.length) {
            val endIndex = minOf(startIndex + chunkSize, text.length)
            var chunk = text.substring(startIndex, endIndex)
            
            if (endIndex < text.length) {
                val lastPeriod = chunk.lastIndexOf('.')
                val lastNewline = chunk.lastIndexOf('\n')
                val splitPoint = maxOf(lastPeriod, lastNewline)
                
                if (splitPoint > chunkSize / 2) {
                    chunk = chunk.substring(0, splitPoint + 1)
                }
            }
            
            if (chunk.isNotBlank()) {
                chunks.add(chunk.trim())
            }
            
            startIndex += chunkSize - overlap
            
            if (startIndex <= 0 || startIndex >= text.length) {
                break
            }
        }

        Log.d(TAG, "Split text into ${chunks.size} chunks")
        return chunks
    }

    /**
     * 简单的文本分割（按固定大小）
     */
    fun simpleChunk(text: String, chunkSize: Int = DEFAULT_CHUNK_SIZE): List<String> {
        return chunkText(text, chunkSize, 0)
    }
}
