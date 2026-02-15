package com.example.agentapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.agentapp.data.PapersManager
import com.example.agentapp.data.local.database.ChunkWithScore
import com.example.agentapp.data.local.datastore.PreferencesManager
import com.example.agentapp.data.remote.llm.LLMService
import com.example.agentapp.domain.model.Message
import com.example.agentapp.domain.model.MessageRole
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QAScreen(
    paperId: String,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val papersManager = remember { PapersManager.getInstance(context) }
    val llmService = remember { LLMService.getInstance(context) }
    val preferencesManager = remember { PreferencesManager(context) }
    val coroutineScope = rememberCoroutineScope()
    
    // 检查论文是否已注入数据
    var hasInjectedData by remember { mutableStateOf(false) }
    var showInjectionDialog by remember { mutableStateOf(false) }
    var isInjecting by remember { mutableStateOf(false) }
    var injectionProgress by remember { mutableStateOf(0 to 0) }
    
    // 检索状态
    var isSearching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<ChunkWithScore>>(emptyList()) }
    
    // 设置相关
    var showSettingsDialog by remember { mutableStateOf(false) }
    var chunkCount by remember { mutableIntStateOf(3) }
    
    // 初始化时检查
    LaunchedEffect(paperId) {
        hasInjectedData = papersManager.hasChunks(paperId)
        if (!hasInjectedData) {
            showInjectionDialog = true
        }
        // 加载chunk数量设置
        chunkCount = preferencesManager.getChunkCount().first()
    }

    var question by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val messages = remember { mutableStateListOf<Message>() }

    // 数据注入对话框
    if (showInjectionDialog) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text("需要先注入数据") },
            text = { Text("问答功能需要先提取PDF内容并生成向量数据。是否现在执行数据注入？") },
            confirmButton = {
                Button(
                    onClick = {
                        showInjectionDialog = false
                        isInjecting = true
                        
                        val paper = papersManager.papers.value.find { it.id == paperId }
                        if (paper != null) {
                            coroutineScope.launch {
                                papersManager.addPaperWithEmbedding(
                                    paper = paper,
                                    onProgress = { current, total ->
                                        injectionProgress = current to total
                                    },
                                    onComplete = { success ->
                                        isInjecting = false
                                        hasInjectedData = success
                                    }
                                )
                            }
                        }
                    }
                ) {
                    Text("开始注入")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showInjectionDialog = false
                    onBackClick()
                }) {
                    Text("取消")
                }
            }
        )
    }

    // 注入中对话框
    if (isInjecting) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text("正在注入数据") },
            text = { 
                Column {
                    Text("正在提取PDF内容并生成向量...")
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { 
                            if (injectionProgress.second > 0) {
                                injectionProgress.first.toFloat() / injectionProgress.second
                            } else 0f
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("${injectionProgress.first} / ${injectionProgress.second}", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { }
        )
    }

    // 设置对话框
    if (showSettingsDialog) {
        var tempChunkCount by remember { mutableIntStateOf(chunkCount) }
        
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            title = { Text("问答设置") },
            text = {
                Column {
                    Text("选择返回的关联段落数量：")
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("段落数量：")
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { if (tempChunkCount > 1) tempChunkCount-- }
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "减少")
                            }
                            Text(
                                "$tempChunkCount",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.width(40.dp),
                                textAlign = TextAlign.Center
                            )
                            IconButton(
                                onClick = { if (tempChunkCount < 10) tempChunkCount++ }
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "增加")
                            }
                        }
                    }
                    Text(
                        "提示：数量越多，检索范围越广，但可能会包含更多不相关内容",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            preferencesManager.saveChunkCount(tempChunkCount)
                            chunkCount = tempChunkCount
                        }
                        showSettingsDialog = false
                    }
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSettingsDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("论文问答") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (hasInjectedData) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = "已注入",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                    IconButton(onClick = { showSettingsDialog = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "设置")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                state = listState,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(messages) { message ->
                    MessageBubble(message = message)
                }
                
                // 显示检索结果
                if (searchResults.isNotEmpty()) {
                    item {
                        Text(
                            "相关段落 (${searchResults.size}个)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                    items(searchResults) { chunk ->
                        ChunkCard(chunk = chunk)
                    }
                }
                
                // 加载中
                if (isSearching) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("正在检索...", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("输入问题...") },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    enabled = hasInjectedData && !isInjecting
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        if (question.isNotBlank() && hasInjectedData && !isSearching) {
                            // 添加用户问题
                            messages.add(Message(role = MessageRole.USER, content = question))
                            
                            // 执行检索和问答
                            isSearching = true
                            coroutineScope.launch {
                                try {
                                    // 1. 检索相关 chunks
                                    val results = papersManager.searchChunks(paperId, question, topK = chunkCount)
                                    searchResults = results
                                    
                                    // 2. 构建上下文
                                    if (results.isEmpty()) {
                                        messages.add(Message(role = MessageRole.ASSISTANT, content = "未找到相关内容"))
                                    } else {
                                        val context = results.joinToString("\n\n") { it.textContent }
                                        
                                        // 3. 调用 LLM 生成答案
                                        val answerResult = llmService.answerQuestion(question, context)
                                        
                                        answerResult.onSuccess { answer ->
                                            // 添加 AI 回答
                                            messages.add(Message(role = MessageRole.ASSISTANT, content = answer))
                                        }.onFailure { e ->
                                            // 添加错误消息
                                            messages.add(Message(role = MessageRole.ASSISTANT, content = "回答生成失败: ${e.message}"))
                                        }
                                    }
                                } catch (e: Exception) {
                                    messages.add(Message(role = MessageRole.ASSISTANT, content = "发生错误: ${e.message}"))
                                } finally {
                                    isSearching = false
                                    // 清空输入
                                    question = ""
                                }
                            }
                        }
                    },
                    enabled = question.isNotBlank() && hasInjectedData && !isInjecting && !isSearching
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "发送")
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(message: Message) {
    val isUser = message.role == MessageRole.USER
    val bubbleColor = if (isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
    
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 280.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(bubbleColor)
                .padding(12.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (isUser) Icons.Default.Person else Icons.Default.Star, 
                        contentDescription = null, 
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        when (message.role) {
                            MessageRole.USER -> "你"
                            MessageRole.ASSISTANT -> "AI"
                            else -> "系统"
                        },
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(message.content, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun ChunkCard(chunk: ChunkWithScore) {
    var isExpanded by remember { mutableStateOf(false) }
    
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Chunk ${chunk.chunkIndex + 1}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "相似度: ${(chunk.similarity * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = { isExpanded = !isExpanded },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = if (isExpanded) "收起" else "展开",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                chunk.textContent,
                style = MaterialTheme.typography.bodySmall,
                maxLines = if (isExpanded) Int.MAX_VALUE else 5,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
