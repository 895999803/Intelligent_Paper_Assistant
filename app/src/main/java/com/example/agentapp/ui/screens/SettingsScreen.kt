package com.example.agentapp.ui.screens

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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.agentapp.data.local.datastore.PreferencesManager
import com.example.agentapp.data.remote.llm.LLMFactory
import com.example.agentapp.domain.model.LLMProviderType
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferencesManager = remember { PreferencesManager(context) }
    
    // 从 DataStore 加载当前配置
    var selectedProvider by remember { mutableStateOf(LLMProviderType.ZHIPU) }
    var currentModel by remember { mutableStateOf("") }
    var isConfigured by remember { mutableStateOf(false) }
    var showApiKeyDialog by remember { mutableStateOf(false) }
    var showModelDialog by remember { mutableStateOf(false) }
    var apiKey by remember { mutableStateOf("") }
    
    // AI搜索确认设置
    var aiSearchNeedConfirm by remember { mutableStateOf(false) }
    
    // 可用的模型列表 - 免费和付费分开
    val (freeModels, paidModels) = remember(selectedProvider) {
        LLMFactory.getAvailableModels(selectedProvider)
    }

    // 加载当前配置
    LaunchedEffect(Unit) {
        preferencesManager.selectedProvider.collect { provider ->
            selectedProvider = provider
        }
    }

    // 检查是否已配置
    LaunchedEffect(selectedProvider) {
        preferencesManager.getApiKey(selectedProvider).collect { key ->
            isConfigured = !key.isNullOrBlank()
        }
    }

    // 加载当前模型
    LaunchedEffect(selectedProvider) {
        preferencesManager.getModel(selectedProvider).collect { model ->
            currentModel = model ?: LLMFactory.getAllModels(selectedProvider).firstOrNull() ?: ""
        }
    }
    
    // 加载AI搜索确认设置
    LaunchedEffect(Unit) {
        preferencesManager.getAiSearchNeedConfirm().collect { needConfirm ->
            aiSearchNeedConfirm = needConfirm
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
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
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text(
                text = "LLM 后端选择",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    LLMProviderType.entries.forEach { provider ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable {
                                    scope.launch {
                                        preferencesManager.setSelectedProvider(provider)
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedProvider == provider,
                                onClick = {
                                    scope.launch {
                                        preferencesManager.setSelectedProvider(provider)
                                    }
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = getProviderDisplayName(provider),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "API Key 配置",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = getProviderDisplayName(selectedProvider),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            if (currentModel.isNotBlank()) {
                                Text(
                                    text = "模型: $currentModel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (isConfigured) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = "已配置",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // 模型选择按钮
                    OutlinedButton(
                        onClick = { showModelDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (currentModel.isNotBlank()) "当前: $currentModel" else "选择模型")
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // API Key 按钮
                    OutlinedButton(
                        onClick = { showApiKeyDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isConfigured) "修改 API Key" else "输入 API Key")
                    }

                    if (isConfigured) {
                        Spacer(modifier = Modifier.height(8.dp))
                        var isTesting by remember { mutableStateOf(false) }
                        var testResult by remember { mutableStateOf<String?>(null) }
                        
                        Button(
                            onClick = {
                                isTesting = true
                                testResult = null
                                scope.launch {
                                    val provider = LLMFactory.createProvider(context, preferencesManager.getDataStore(), selectedProvider)
                                    val result = provider.testConnection()
                                    result.onSuccess { response ->
                                        testResult = "连接成功！响应: ${response.take(100)}..."
                                    }.onFailure { e ->
                                        testResult = "连接失败: ${e.message}"
                                    }
                                    isTesting = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !isTesting
                        ) {
                            if (isTesting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isTesting) "测试中..." else "测试连接")
                        }
                        
                        if (testResult != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = testResult!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (testResult!!.startsWith("连接成功")) 
                                    MaterialTheme.colorScheme.primary 
                                else 
                                    MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // AI搜索设置
            Text(
                text = "AI 搜索设置",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("搜索前确认关键词", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "开启后，AI扩展关键词后需要用户确认再搜索",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = aiSearchNeedConfirm,
                        onCheckedChange = { needConfirm ->
                            aiSearchNeedConfirm = needConfirm
                            scope.launch {
                                preferencesManager.saveAiSearchNeedConfirm(needConfirm)
                            }
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "数据管理",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("清除所有数据", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "删除所有论文和配置",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "关于",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("版本", style = MaterialTheme.typography.bodyLarge)
                    Text("1.0.0", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    // API Key 输入对话框
    if (showApiKeyDialog) {
        var inputKey by remember { mutableStateOf(apiKey) }
        AlertDialog(
            onDismissRequest = { showApiKeyDialog = false },
            title = { Text("输入 API Key") },
            text = {
                OutlinedTextField(
                    value = inputKey,
                    onValueChange = { inputKey = it },
                    label = { Text("${getProviderDisplayName(selectedProvider)} API Key") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        preferencesManager.saveApiKey(selectedProvider, inputKey)
                    }
                    apiKey = inputKey
                    isConfigured = inputKey.isNotBlank()
                    showApiKeyDialog = false
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showApiKeyDialog = false }) { Text("取消") }
            }
        )
    }

    // 模型选择对话框
    if (showModelDialog) {
        var selectedModel by remember { mutableStateOf(currentModel) }
        AlertDialog(
            onDismissRequest = { showModelDialog = false },
            title = { Text("选择模型") },
            text = {
                Column {
                    // 免费模型
                    if (freeModels.isNotEmpty()) {
                        Text(
                            text = "免费/低价",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                        freeModels.forEach { model ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedModel = model }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selectedModel == model,
                                    onClick = { selectedModel = model }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = model)
                            }
                        }
                    }
                    
                    // 付费模型
                    if (paidModels.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "付费",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                        paidModels.forEach { model ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedModel = model }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selectedModel == model,
                                    onClick = { selectedModel = model }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = model)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    // 提取实际模型ID（去除 "(免费)" 等标注）
                    val actualModelId = selectedModel.replace(Regex("\\s*\\(.*\\)\\s*$"), "").trim()
                    scope.launch {
                        preferencesManager.saveModel(selectedProvider, actualModelId)
                    }
                    currentModel = selectedModel
                    showModelDialog = false
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showModelDialog = false }) { Text("取消") }
            }
        )
    }
}

private fun getProviderDisplayName(provider: LLMProviderType): String {
    return when (provider) {
        LLMProviderType.OPEN_ROUTER -> "OpenRouter (海外)"
        LLMProviderType.ZHIPU -> "智谱AI (国内)"
        LLMProviderType.BAIDU -> "百度文心 (国内)"
        LLMProviderType.TONGYI -> "阿里通义 (国内)"
    }
}
