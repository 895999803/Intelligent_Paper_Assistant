package com.example.agentapp.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.agentapp.data.PapersManager
import com.example.agentapp.data.remote.llm.LLMService
import com.example.agentapp.domain.model.Paper
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaperDetailScreen(
    paperId: String,
    onBackClick: () -> Unit,
    onQAClick: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    
    // 初始化 LLMService（直接在 Composable 中初始化）
    val llmService = remember { LLMService.getInstance(context) }
    
    // 从PapersManager获取论文数据
    val papersManager = remember { PapersManager.getInstance(context) }
    val papers by papersManager.papers.collectAsState()
    val paper = remember(papers, paperId) {
        papers.find { it.id == paperId }
    }
    
    var showPdfNotFoundDialog by remember { mutableStateOf(false) }
    var isGeneratingSummary by remember { mutableStateOf(false) }
    var summaryError by remember { mutableStateOf<String?>(null) }
    var generatedSummary by remember { mutableStateOf<String?>(null) }
    
    // 论文总结相关状态
    var isGeneratingPaperSummary by remember { mutableStateOf(false) }
    var paperSummaryError by remember { mutableStateOf<String?>(null) }
    var generatedPaperSummary by remember { mutableStateOf<String?>(null) }

    // 展开/收起状态
    var isAbstractExpanded by remember { mutableStateOf(false) }
    var isAiAbstractExpanded by remember { mutableStateOf(false) }
    var isSummaryExpanded by remember { mutableStateOf(false) }

    // 生成摘要的函数 - 使用 LLMService 统一接口
    fun generateSummary() {
        if (paper == null || isGeneratingSummary) return
        
        isGeneratingSummary = true
        summaryError = null
        
        scope.launch {
            val result = llmService.generateSummary(
                title = paper.title,
                authors = paper.authors,
                abstract = paper.abstract
            )
            
            result.onSuccess { summary ->
                generatedSummary = summary
                isGeneratingSummary = false
                
                // 保存到数据库（ai_abstract 字段）
                papersManager.updateAiAbstract(paper.id, summary)
            }.onFailure { e ->
                summaryError = "生成摘要失败: ${e.message}"
                isGeneratingSummary = false
            }
        }
    }

    // 生成论文详细总结的函数
    fun generatePaperSummary() {
        if (paper == null || isGeneratingPaperSummary) return
        
        isGeneratingPaperSummary = true
        paperSummaryError = null
        
        scope.launch {
            // 1. 获取PDF文本
            val pdfText = papersManager.getPdfText(paper.id)
            if (pdfText.isNullOrBlank()) {
                paperSummaryError = "无法提取PDF文本，请确保PDF文件存在"
                isGeneratingPaperSummary = false
                return@launch
            }
            
            // 2. 调用LLM生成总结
            val result = llmService.generatePaperSummary(pdfText)
            
            result.onSuccess { summary ->
                generatedPaperSummary = summary
                isGeneratingPaperSummary = false
                
                // 保存到数据库（summary 字段）
                papersManager.updateSummary(paper.id, summary)
            }.onFailure { e ->
                paperSummaryError = "生成总结失败: ${e.message}"
                isGeneratingPaperSummary = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("论文详情") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { paddingValues ->
        if (paper == null) {
            // 论文未找到
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.Warning,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        "未找到论文",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "论文可能已被移除或未正确导入",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = onBackClick) {
                        Text("返回")
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Text(text = paper.title, style = MaterialTheme.typography.headlineSmall)
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = paper.authors, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = paper.publishDate, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                    Row {
                        paper.categories.forEach { cat ->
                            SuggestionChip(onClick = { }, label = { Text(cat) }, modifier = Modifier.height(24.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 查看PDF按钮
                    OutlinedButton(
                        onClick = {
                            val pdfPath = paper.pdfPath
                            if (!pdfPath.isNullOrBlank()) {
                                val pdfFile = File(pdfPath)
                                if (pdfFile.exists()) {
                                    try {
                                        // 使用FileProvider打开PDF
                                        val uri = FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            pdfFile
                                        )
                                        val intent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(uri, "application/pdf")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(intent)
                                    } catch (e: Exception) {
                                        // 如果FileProvider失败，尝试直接打开
                                        try {
                                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                                data = Uri.fromFile(pdfFile)
                                                setDataAndType(Uri.fromFile(pdfFile), "application/pdf")
                                            }
                                            context.startActivity(intent)
                                        } catch (e2: Exception) {
                                            showPdfNotFoundDialog = true
                                        }
                                    }
                                } else {
                                    showPdfNotFoundDialog = true
                                }
                            } else {
                                showPdfNotFoundDialog = true
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.List, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("查看PDF")
                    }
                    
                    // 问答按钮
                    Button(onClick = onQAClick, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Call, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("问答")
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                
                // 摘要卡片（可展开/收起）
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { isAbstractExpanded = !isAbstractExpanded },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("摘要", style = MaterialTheme.typography.titleMedium)
                            Icon(
                                if (isAbstractExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = if (isAbstractExpanded) "收起" else "展开"
                            )
                        }
                        AnimatedVisibility(visible = isAbstractExpanded) {
                            Column {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = paper.abstract, 
                                    style = MaterialTheme.typography.bodyMedium, 
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (!isAbstractExpanded) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = paper.abstract, 
                                style = MaterialTheme.typography.bodyMedium, 
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                
                // AI 摘要卡片（可展开/收起）
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("AI 摘要", style = MaterialTheme.typography.titleMedium)
                            Row {
                                // 显示生成/重新生成按钮（只要不是正在生成就显示）
                                if (!isGeneratingSummary) {
                                    Button(
                                        onClick = { generateSummary() },
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            if (paper.aiAbstract.isNullOrBlank() && generatedSummary == null) "生成摘要" else "重新生成",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                } else {
                                    // 正在生成时显示加载指示器
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(32.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                                // 展开/收起按钮
                                IconButton(onClick = { isAiAbstractExpanded = !isAiAbstractExpanded }) {
                                    Icon(
                                        if (isAiAbstractExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        contentDescription = if (isAiAbstractExpanded) "收起" else "展开"
                                    )
                                }
                            }
                        }
                        AnimatedVisibility(visible = isAiAbstractExpanded) {
                            Column {
                                Spacer(modifier = Modifier.height(8.dp))
                                val displaySummary = generatedSummary ?: paper.aiAbstract
                                if (!displaySummary.isNullOrBlank()) {
                                    Text(text = displaySummary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                } else {
                                    Text(text = "暂无AI摘要，点击上方按钮生成", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
                                }
                                if (summaryError != null) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(text = summaryError!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                        if (!isAiAbstractExpanded) {
                            Spacer(modifier = Modifier.height(8.dp))
                            val displaySummary = generatedSummary ?: paper.aiAbstract
                            if (!displaySummary.isNullOrBlank()) {
                                Text(
                                    text = displaySummary, 
                                    style = MaterialTheme.typography.bodyMedium, 
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Text(text = "暂无AI摘要，点击上方按钮生成", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                
                // 论文总结卡片（可展开/收起）
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("论文总结", style = MaterialTheme.typography.titleMedium)
                            Row {
                                // 显示生成/重新生成按钮
                                if (!isGeneratingPaperSummary) {
                                    Button(
                                        onClick = { generatePaperSummary() },
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            if (paper.summary.isNullOrBlank() && generatedPaperSummary == null) "生成总结" else "重新生成",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                } else {
                                    // 正在生成时显示加载指示器
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(32.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                                // 展开/收起按钮
                                IconButton(onClick = { isSummaryExpanded = !isSummaryExpanded }) {
                                    Icon(
                                        if (isSummaryExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        contentDescription = if (isSummaryExpanded) "收起" else "展开"
                                    )
                                }
                            }
                        }
                        AnimatedVisibility(visible = isSummaryExpanded) {
                            Column {
                                Spacer(modifier = Modifier.height(8.dp))
                                val displayPaperSummary = generatedPaperSummary ?: paper.summary
                                if (!displayPaperSummary.isNullOrBlank()) {
                                    Text(text = displayPaperSummary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                } else {
                                    Text(text = "暂无论文总结，点击上方按钮生成（基于PDF全文）", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
                                }
                                if (paperSummaryError != null) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(text = paperSummaryError!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                        if (!isSummaryExpanded) {
                            Spacer(modifier = Modifier.height(8.dp))
                            val displayPaperSummary = generatedPaperSummary ?: paper.summary
                            if (!displayPaperSummary.isNullOrBlank()) {
                                Text(
                                    text = displayPaperSummary, 
                                    style = MaterialTheme.typography.bodyMedium, 
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Text(text = "暂无论文总结，点击上方按钮生成（基于PDF全文）", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
                            }
                        }
                    }
                }
            }
        }
    }
    
    // PDF未找到对话框
    if (showPdfNotFoundDialog) {
        AlertDialog(
            onDismissRequest = { showPdfNotFoundDialog = false },
            title = { Text("无法打开PDF") },
            text = { Text("PDF文件可能不存在或已被删除") },
            confirmButton = {
                TextButton(onClick = { showPdfNotFoundDialog = false }) {
                    Text("确定")
                }
            }
        )
    }
}
