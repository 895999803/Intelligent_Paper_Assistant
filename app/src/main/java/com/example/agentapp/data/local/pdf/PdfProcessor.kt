package com.example.agentapp.data.local.pdf

import android.content.Context
import android.net.Uri
import com.example.agentapp.domain.model.Paper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * PDF 处理器
 * 负责提取 PDF 文件的元数据和文本内容
 */
class PdfProcessor(private val context: Context) {

    companion object {
        private const val TAG = "PdfProcessor"
        private const val PDF_DIR = "pdfs"
    }

    /**
     * 导入 PDF 文件
     * 复制到内部存储并提取信息
     */
    suspend fun importPdf(uri: Uri): ImportResult {
        return withContext(Dispatchers.IO) {
            try {
                // 获取原始文件名
                val fileName = getFileName(uri) ?: "paper_${System.currentTimeMillis()}.pdf"
                val paperId = generatePaperId()

                // 保存到内部存储
                val savedFile = savePdfToInternalStorage(uri, paperId, fileName)

                // 提取 PDF 信息
                val pdfInfo = extractPdfInfo(savedFile)

                android.util.Log.d(TAG, "PDF导入成功: ${pdfInfo.title}")

                ImportResult.Success(
                    paper = Paper(
                        id = paperId,
                        title = pdfInfo.title,
                        authors = pdfInfo.authors,
                        abstract = pdfInfo.summary,
                        categories = emptyList(),
                        publishDate = pdfInfo.publishDate,
                        pdfPath = savedFile.absolutePath,
                        aiAbstract = null,
                        createdAt = System.currentTimeMillis(),
                        updatedAt = System.currentTimeMillis()
                    ),
                    pdfPath = savedFile.absolutePath
                )
            } catch (e: Exception) {
                android.util.Log.e(TAG, "PDF导入失败", e)
                ImportResult.Error(e.message ?: "PDF导入失败")
            }
        }
    }

    /**
     * 从 PDF 文件提取信息
     * 注意：完整实现需要使用 PdfBox 或 MLKit
     * 这里提供简化版本
     */
    private suspend fun extractPdfInfo(file: File): PdfInfo {
        return withContext(Dispatchers.IO) {
            try {
                // 简化实现：使用文件名作为标题
                val title = file.nameWithoutExtension
                    .replace("_", " ")
                    .replace("-", " ")
                    .trim()
                    .split(" ")
                    .joinToString(" ") { word ->
                        word.replaceFirstChar { it.uppercase() }
                    }

                // 尝试从文件名提取作者（格式：作者_标题.pdf）
                val authors = if (file.name.contains("_")) {
                    val parts = file.nameWithoutExtension.split("_")
                    if (parts.isNotEmpty()) parts[0] else "Unknown Author"
                } else {
                    "Unknown Author"
                }

                PdfInfo(
                    title = title,
                    authors = authors,
                    summary = "从本地PDF导入的论文",
                    publishDate = getCurrentDate(),
                    pageCount = 0,
                    fileSize = file.length()
                )
            } catch (e: Exception) {
                android.util.Log.w(TAG, "提取PDF信息失败", e)
                PdfInfo(
                    title = file.nameWithoutExtension,
                    authors = "Unknown Author",
                    summary = "",
                    publishDate = getCurrentDate(),
                    pageCount = 0,
                    fileSize = file.length()
                )
            }
        }
    }

    /**
     * 保存 PDF 到内部存储
     */
    private fun savePdfToInternalStorage(uri: Uri, paperId: String, fileName: String): File {
        val pdfDir = File(context.filesDir, PDF_DIR)
        if (!pdfDir.exists()) {
            pdfDir.mkdirs()
        }

        val destFile = File(pdfDir, "${paperId}.pdf")

        context.contentResolver.openInputStream(uri)?.use { inputStream ->
            FileOutputStream(destFile).use { outputStream ->
                inputStream.copyTo(outputStream)
            }
        }

        return destFile
    }

    /**
     * 获取文件名
     */
    private fun getFileName(uri: Uri): String? {
        var name: String? = null
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && nameIndex >= 0) {
                name = cursor.getString(nameIndex)
            }
        }
        return name
    }

    /**
     * 生成论文ID
     */
    private fun generatePaperId(): String {
        return "local_${UUID.randomUUID().toString().take(12)}"
    }

    /**
     * 获取当前日期
     */
    private fun getCurrentDate(): String {
        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
        return sdf.format(java.util.Date())
    }

    /**
     * 删除 PDF 文件
     */
    suspend fun deletePdf(paperId: String): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val pdfDir = File(context.filesDir, PDF_DIR)
                val pdfFile = File(pdfDir, "$paperId.pdf")
                if (pdfFile.exists()) {
                    pdfFile.delete()
                } else {
                    true
                }
            } catch (e: Exception) {
                android.util.Log.e(TAG, "删除PDF失败: $paperId", e)
                false
            }
        }
    }

    /**
     * 检查是否为 PDF 文件
     */
    fun isPdf(uri: Uri): Boolean {
        val mimeType = context.contentResolver.getType(uri)
        return mimeType == "application/pdf" || uri.toString().lowercase().endsWith(".pdf")
    }
}

/**
 * PDF 导入结果
 */
sealed class ImportResult {
    data class Success(
        val paper: Paper,
        val pdfPath: String
    ) : ImportResult()

    data class Error(val message: String) : ImportResult()
}

/**
 * PDF 信息
 */
data class PdfInfo(
    val title: String,
    val authors: String,
    val summary: String,
    val publishDate: String,
    val pageCount: Int = 0,
    val fileSize: Long = 0
)
