package com.example.agentapp.ui.screens

import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.agentapp.data.PapersManager
import com.example.agentapp.domain.model.ArxivSearchItem
import com.example.agentapp.domain.model.Paper
import com.example.agentapp.presentation.viewmodel.ArxivSearchViewModel

private const val TAG = "ArxivSearchScreen"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ArxivSearchScreen(
    initialQuery: String = "",
    onBackClick: () -> Unit,
    onPaperImported: (Paper) -> Unit
) {
    Log.d(TAG, "ArxivSearchScreen composable started with initialQuery: $initialQuery")
    
    val context = LocalContext.current
    Log.d(TAG, "Context obtained: $context")
    
    // 创建 ViewModel - 使用新的 Factory
    val viewModel: ArxivSearchViewModel = viewModel(
        factory = ArxivSearchViewModel.Factory(context.applicationContext)
    )
    Log.d(TAG, "ViewModel created")
    
    val searchResults by viewModel.searchResults.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isExpandingQuery by viewModel.isExpandingQuery.collectAsState()
    val expandedKeywords by viewModel.expandedKeywords.collectAsState()
    val error by viewModel.error.collectAsState()
    val importStatus by viewModel.importStatus.collectAsState()
    val importingPaperId by viewModel.importingPaperId.collectAsState()

    var searchQuery by remember { mutableStateOf(initialQuery) }
    var hasSearched by remember { mutableStateOf(false) }
    var editableKeywords by remember { mutableStateOf("") }

    val keyboardController = LocalSoftwareKeyboardController.current
    Log.d(TAG, "Keyboard controller obtained")
    
    // PapersManager 实例
    val papersManager = remember { PapersManager.getInstance(context) }
    Log.d(TAG, "PapersManager created")

    // 当有初始查询时自动搜索
    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank() && !hasSearched) {
            Log.d(TAG, "Auto-searching with initial query: $initialQuery")
            hasSearched = true
            viewModel.searchPapers(initialQuery, maxResults = 8)
        }
    }

    Log.d(TAG, "State: isLoading=$isLoading, hasSearched=$hasSearched, resultsCount=${searchResults.size}")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("arXiv 搜索") },
                navigationIcon = {
                    IconButton(onClick = {
                        Log.d(TAG, "Back button clicked")
                        onBackClick()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { 
                        Log.v(TAG, "Search query changed: $it")
                        searchQuery = it 
                    },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("输入英文关键词，如: machine learning") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            Log.d(TAG, "Search action triggered via keyboard, query: $searchQuery")
                            keyboardController?.hide()
                            if (searchQuery.isNotBlank()) {
                                hasSearched = true
                                viewModel.searchPapers(searchQuery, maxResults = 8)
                            }
                        }
                    ),
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { 
                                Log.d(TAG, "Clear button clicked")
                                searchQuery = "" 
                            }) {
                                Icon(Icons.Default.Clear, contentDescription = "清除")
                            }
                        }
                    }
                )
                Spacer(modifier = Modifier.width(8.dp))
                // 普通搜索按钮
                FilledIconButton(
                    onClick = {
                        Log.d(TAG, "Search button clicked, query: $searchQuery")
                        keyboardController?.hide()
                        if (searchQuery.isNotBlank()) {
                            hasSearched = true
                            viewModel.searchPapers(searchQuery, maxResults = 8)
                        }
                    },
                    enabled = searchQuery.isNotBlank() && !isLoading
                ) {
                    if (isLoading && !isExpandingQuery) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    } else {
                        Icon(Icons.Default.Search, contentDescription = "普通搜索")
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
                // AI增强搜索按钮
                FilledTonalButton(
                    onClick = {
                        Log.d(TAG, "AI Search button clicked, query: $searchQuery")
                        keyboardController?.hide()
                        if (searchQuery.isNotBlank()) {
                            hasSearched = true
                            Log.d(TAG, "Calling expandQueryAndSearch...")
                            viewModel.expandQueryAndSearch(searchQuery, maxResults = 8)
                        }
                    },
                    enabled = searchQuery.isNotBlank() && !isLoading
                ) {
                    if (isExpandingQuery) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("扩展中...")
                    } else {
                        Text("AI 扩展")
                    }
                }
            }

            // 显示AI扩展的关键词
            if (expandedKeywords.isNotEmpty()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "AI扩展的关键词：",
                                style = MaterialTheme.typography.labelMedium
                            )
                            IconButton(
                                onClick = {
                                    // 更新关键词并重新搜索
                                    editableKeywords = expandedKeywords.joinToString(", ")
                                },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = "编辑关键词",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        // 使用Row替代FlowRow，兼容性问题
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            expandedKeywords.forEach { keyword ->
                                AssistChip(
                                    onClick = { },
                                    label = { Text(keyword) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = editableKeywords,
                            onValueChange = { editableKeywords = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("可编辑关键词，用逗号分隔") },
                            singleLine = true,
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        // 解析并重新搜索
                                        val keywords = editableKeywords.split(",")
                                            .map { it.trim() }
                                            .filter { it.isNotBlank() }
                                        viewModel.updateKeywordsAndSearch(keywords, maxResults = 8)
                                    }
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = "用编辑后的关键词搜索")
                                }
                            }
                        )
                    }
                }
            }

            // 显示错误信息
            error?.let { errorMessage ->
                Log.w(TAG, "Displaying error: $errorMessage")
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = errorMessage,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { 
                            Log.d(TAG, "Error dismiss clicked")
                            viewModel.clearError() 
                        }) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "关闭",
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            when {
                isLoading -> {
                    Log.d(TAG, "Showing loading state")
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(16.dp))
                            Text("正在搜索...")
                        }
                    }
                }
                searchResults.isNotEmpty() -> {
                    Log.d(TAG, "Showing ${searchResults.size} search results")
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(searchResults) { item ->
                            ArxivPaperCard(
                                item = item,
                                isImported = importStatus[item.id] == true || papersManager.hasPaper(item.id),
                                isImporting = importingPaperId == item.id,
                                onImportClick = {
                                    Log.d(TAG, "Import clicked for paper: ${item.id}")
                                    // 调用真正的导入方法：下载PDF并保存
                                    viewModel.importPaper(
                                        item = item,
                                        onSuccess = { paper ->
                                            // 保存到PapersManager，检查是否成功
                                            val success = papersManager.addPaper(paper)
                                            if (success) {
                                                viewModel.markAsImported(item.id)
                                                Log.d(TAG, "论文导入成功: ${paper.title}")
                                                onPaperImported(paper)
                                            } else {
                                                Log.e(TAG, "论文保存到数据库失败: ${paper.title}")
                                            }
                                        },
                                        onError = { errorMsg ->
                                            Log.e(TAG, "论文导入失败: $errorMsg")
                                        }
                                    )
                                }
                            )
                        }
                    }
                }
                hasSearched && searchResults.isEmpty() && error == null -> {
                    Log.d(TAG, "No results found")
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                modifier = Modifier.size(64.dp),
                                tint = MaterialTheme.colorScheme.outline
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                "未找到相关论文",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }
                else -> {
                    Log.d(TAG, "Showing initial state (empty search)")
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                modifier = Modifier.size(64.dp),
                                tint = MaterialTheme.colorScheme.outline
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                "输入关键词搜索 arXiv 论文",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArxivPaperCard(
    item: ArxivSearchItem,
    isImported: Boolean,
    isImporting: Boolean = false,
    onImportClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = item.authors.joinToString(", "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = item.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    item.categories.firstOrNull()?.let { category ->
                        AssistChip(
                            onClick = { },
                            label = {
                                Text(
                                    category,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.height(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = item.published,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                if (isImported) {
                    AssistChip(
                        onClick = { },
                        label = { Text("已导入") },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.height(32.dp)
                    )
                } else if (isImporting) {
                    FilledTonalButton(
                        onClick = { },
                        modifier = Modifier.height(32.dp),
                        enabled = false
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("导入中...")
                    }
                } else {
                    FilledTonalButton(
                        onClick = onImportClick,
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("导入")
                    }
                }
            }
        }
    }
}
