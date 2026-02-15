# AgentApp - 智能论文管理应用

一个基于 Android 的论文管理应用，支持 arXiv 论文搜索、导入、AI 摘要生成和问答功能。

## 🚀 功能特色

### 📚 论文管理
- **arXiv 搜索**: 搜索全球最新学术论文
- **本地导入**: 支持从本地导入 PDF 文件
- **智能摘要**: AI 自动生成论文摘要
- **论文问答**: 基于论文内容的智能问答

### 🔍 智能搜索
- **本地搜索**: 按标题、作者、内容搜索已导入论文
- **AI 扩展搜索**: 使用 LLM 扩展搜索关键词
- **关键词确认**: 可选择是否在搜索前确认 AI 扩展的关键词
- **智能引导**: 本地无结果时引导用户使用 arXiv

### 💬 论文问答
- **RAG 问答**: 基于论文内容生成智能回答
- **语义检索**: 使用关键词匹配和语义描述检索相关内容

## 🛠️ 技术栈

### Android
- **Kotlin**: 主要编程语言
- **Jetpack Compose**: 现代 UI 框架
- **Material Design 3**: 设计系统
- **MVVM 架构**: 清晰的架构模式
- **DataStore**: 轻量级配置存储

### 网络与数据
- **Retrofit + OkHttp**: 网络请求
- **SQLite**: 本地数据库
- **PDF 处理**: PdfBox Android

### AI 与 LLM
- **智谱AI (Zhipu)**: 国内大模型
- **百度文心**: 国内大模型
- **阿里通义**: 国内大模型
- **OpenRouter**: 海外大模型

## 📁 项目结构

```
AgentApp/
├── app/
│   └── src/main/
│       ├── java/com/example/agentapp/
│       │   ├── MainActivity.kt
│       │   ├── domain/model/
│       │   │   └── Models.kt
│       │   ├── data/
│       │   │   ├── local/
│       │   │   │   ├── database/
│       │   │   │   │   └── SQLiteHelper.kt
│       │   │   │   ├── datastore/
│       │   │   │   │   └── PreferencesManager.kt
│       │   │   │   └── pdf/
│       │   │   │       └── PdfProcessor.kt
│       │   │   ├── remote/
│       │   │   │   ├── api/
│       │   │   │   │   └── ArxivApi.kt
│       │   │   │   └── llm/
│       │   │   │       ├── LLMFactory.kt
│       │   │   │       ├── LLMModels.kt
│       │   │   │       ├── LLMService.kt
│       │   │   │       ├── PromptManager.kt
│       │   │   │       ├── ZhiPuProvider.kt
│       │   │   │       └── ...
│       │   │   ├── embedding/
│       │   │   │   └── EmbeddingGenerator.kt
│       │   │   └── PapersManager.kt
│       │   └── presentation/
│       │       └── viewmodel/
│       │           ├── ArxivSearchViewModel.kt
│       │           └── PapersViewModel.kt
│       └── ui/screens/
│           ├── PapersScreen.kt
│           ├── SettingsScreen.kt
│           ├── ImportScreen.kt
│           ├── ArxivSearchScreen.kt
│           ├── PaperDetailScreen.kt
│           └── QAScreen.kt
├── build.gradle.kts
├── res/
│   ├── xml/network_security_config.xml
│   └── raw/prompts.yaml
└── PROGRESS.md
```

## 🏃 快速开始

### 环境要求
- Android Studio Arctic Fox 或更高版本
- JDK 17
- Android SDK 36

### 构建运行
1. 克隆项目
2. 在 Android Studio 中打开项目
3. 等待依赖下载完成
4. 运行到模拟器或设备

### 首次配置
1. 打开应用设置
2. 选择 LLM 提供商（智谱AI/百度/阿里/OpenRouter）
3. 输入 API Key
4. 选择模型
5. 测试连接

## 📖 使用指南

### 导入论文
1. 点击右下角 + 按钮
2. 选择导入方式：
   - **arXiv 搜索**: 在线搜索并导入
   - **本地 PDF**: 从手机导入 PDF 文件

### 搜索论文
- **主页搜索框**: 搜索已导入的论文
- **arXiv 搜索**: 搜索全球学术论文

### AI 扩展搜索
1. 在 arXiv 搜索页面
2. 输入搜索内容
3. 点击 "AI 扩展" 按钮
4. 查看 AI 推荐的关键词
5. 根据设置决定是否需要确认

### 论文问答
1. 打开论文详情
2. 点击 "问答" 按钮
3. 输入问题
4. 查看 AI 回答

## ⚙️ 设置说明

### LLM 配置
- **提供商选择**: 智谱AI / 百度文心 / 阿里通义 / OpenRouter
- **API Key**: 输入对应的 API Key
- **模型选择**: 选择要使用的模型
- **连接测试**: 测试 API 连接是否正常

### AI 搜索设置
- **搜索前确认关键词**: 开启后，AI 扩展关键词后需要用户确认再搜索

## 🔧 开发相关

### 调试日志
- `ArxivSearchVM` - ViewModel 日志
- `ArxivSearchScreen` - 界面日志
- `ArxivApi` - API 日志
- `OkHttp` - 网络请求日志

### 查看日志
1. 在 Android Studio 中打开 Logcat
2. 输入日志标签筛选

## 📝 更新日志

### 2026/2/15
- 添加 AI 搜索关键词确认功能
- 添加主页搜索框改进
- 优化用户体验

### 2026/2/14
- 添加论文问答功能
- 添加语义编码方案
- 优化数据库结构

### 2026/2/13
- 添加 arXiv 论文搜索
- 添加论文导入功能

## 🤝 参考项目

- **AgentAPP2**: 完整版 Android 实现
- **AgenticRAG-Android**: 另一个 Android 实现
- **agentic_rag_project**: Python RAG 系统

## 📄 许可证

MIT License
