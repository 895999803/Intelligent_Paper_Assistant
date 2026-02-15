# AgentApp 开发进度文档

## 项目概述
这是一个基于 Android 的论文管理应用，支持 arXiv 论文搜索、导入、摘要生成和问答功能。

---

## 目录结构

```
AgentApp/                         # 主项目目录
├── app/
│   └── src/main/java/com/example/agentapp/
│       ├── MainActivity.kt
│       ├── domain/model/Models.kt
│       ├── data/remote/api/ArxivApi.kt     # arXiv API
│       ├── presentation/viewmodel/
│       │   └── ArxivSearchViewModel.kt     # 搜索 ViewModel
│       └── ui/screens/
│           ├── PapersScreen.kt
│           ├── SettingsScreen.kt
│           ├── ImportScreen.kt
│           ├── ArxivSearchScreen.kt
│           ├── PaperDetailScreen.kt
│           └── QAScreen.kt
├── build.gradle.kts             # 网络依赖
├── res/xml/
│   └── network_security_config.xml  # 网络安全配置
└── PROGRESS.md                 # 本文件
```

---

## 完成的开发进度

### ✅ 1. 基础 UI 框架 (已完成)
- [x] PapersScreen - 论文列表首页
- [x] SettingsScreen - 设置页面
- [x] ImportScreen - 导入选择页面
- [x] ArxivSearchScreen - arXiv 搜索页面
- [x] PaperDetailScreen - 论文详情页面
- [x] QAScreen - 问答页面
- [x] 修复 Material Icons 编译错误

### ✅ 2. arXiv 论文搜索功能 (已完成 - 2026/2/13)
- [x] 添加网络依赖 (Retrofit, SimpleXML, OkHttp)
- [x] 创建 ArxivApi 接口和响应模型
- [x] 创建 ArxivSearchViewModel
- [x] 修改 ArxivSearchScreen 连接 ViewModel
- [x] 实现输入关键词搜索 8 篇论文
- [x] 显示论文标题、作者、摘要、分类、日期
- [x] 支持导入论文功能
- [x] 错误处理和加载状态
- [x] 主页输入框支持回车键搜索
- [x] 自动跳转到 arXiv 搜索页面
- [x] 添加调试日志 (ArxivSearchVM, ArxivSearchScreen, ArxivApi, OkHttp)
- [x] 修复 ViewModel 创建问题
- [x] 添加 INTERNET 权限到 AndroidManifest.xml
- [x] 使用 HTTPS 访问 arXiv API (解决网络安全策略问题)
- [x] 手动解析 XML 响应 (解决 Retrofit + SimpleXML 兼容性问题)

### ✅ 3. 论文数据存储与检索 (已完成 - 2026/2/14)
- [x] 创建 SQLite 数据库帮助类 (SQLiteHelper.kt)
- [x] 创建 Embedding 生成器 (EmbeddingGenerator.kt)
- [x] 实现 PDF 文本提取 (PdfBox)
- [x] 实现 PapersManager 管理论文数据
- [x] 支持数据注入到数据库 (chunks 表)
- [x] 实现向量相似度搜索
- [x] 创建 paper_info 表存储论文完整信息
- [x] PapersManager 从 paper_info 表加载论文列表
- [x] 导入论文时保存完整信息到 paper_info 表
- [x] 兼容旧数据 (如果 paper_info 表为空，从 chunks 表加载)

### ✅ 4. 数据库字段优化 (已完成 - 2026/2/14 18:35)
- [x] 区分 arXiv 原始摘要和 AI 生成摘要
  - `abstract` 字段：arXiv 原始摘要（只读）
  - `ai_abstract` 字段：AI 生成的摘要（可更新）
- [x] 修改 SQLiteHelper.kt
  - PaperInfo 数据类：`summary` → `aiAbstract`
  - 表结构：`summary` → `ai_abstract`
  - insertOrUpdatePaperInfo 方法参数更新
- [x] 修改 PapersManager.kt
  - loadPapersFromDatabase() 读取 aiAbstract
  - addPaperWithEmbedding() 保存 aiAbstract
  - 新增 updateAiAbstract() 方法
- [x] 修改 Models.kt (Paper domain model)
  - `summary` → `aiAbstract`
- [x] 修改 PaperDetailScreen.kt
  - 读取并显示 paper.aiAbstract
  - 生成成功后调用 updateAiAbstract() 保存
- [x] 修复编译错误
- [x] 数据库升级策略：onUpgrade 中 DROP TABLE 重建（开发阶段）

### ✅ 5. 论文详细总结功能 (已完成 - 2026/2/14 19:59)
- [x] 添加论文总结字段（summary）到数据库
- [x] 添加论文总结 prompt
- [x] 添加生成论文总结方法
- [x] 修改 Paper domain model
- [x] 添加论文总结 UI
- [x] 添加展开/收起功能

### ✅ 6. 论文问答功能 (已完成 - 2026/2/14 21:13)
- [x] QAScreen.kt 连接 LLM
- [x] 检索 chunks 后，调用 llmService.answerQuestion() 生成答案
- [x] 显示 AI 回答
- [x] 错误处理和空结果处理

### ✅ 7. 语义编码方案 (已完成 - 2026/2/14 22:24)
- [x] 方案设计：使用 LLM 生成语义编码替代向量 embedding
- [x] 添加语义编码 prompt
- [x] 数据库升级
- [x] LLM 服务扩展
- [x] PapersManager 核心逻辑修改
- [x] EmbeddingGenerator 简化
- [x] build.gradle.kts：移除 TF-lite 依赖

### ✅ 8. AI搜索关键词确认功能 (已完成 - 2026/2/15)
- [x] PreferencesManager 添加 AI 搜索确认设置
  - 新增 `KEY_AI_SEARCH_NEED_CONFIRM` 设置项（默认 false）
  - 新增 `getAiSearchNeedConfirm()` 和 `saveAiSearchNeedConfirm()` 方法
- [x] SettingsScreen 添加设置开关
  - 新增"AI 搜索设置"区块
  - 开关：搜索前确认关键词
- [x] ArxivSearchViewModel 添加关键词确认功能
  - 新增 `confirmKeywordsAndSearch()` 方法
  - 新增 `keywordsConfirmed` 状态
  - 当"需要确认"开启时，关键词扩展后不会自动搜索

### ✅ 9. 主页搜索框改进 (已完成 - 2026/2/15)
- [x] PapersScreen 修改搜索框 placeholder
  - 改为："搜索本地论文标题、作者或内容..."
- [x] PapersScreen 搜索逻辑改进
  - 先在本地搜索，如果没有结果则显示提示
- [x] PapersScreen 新增 arXiv 跳转提示
  - 显示提示卡片："您可以使用arXiv，依据关键词给您推荐相关论文"
  - 用户可以点击"前往 arXiv 搜索"按钮跳转到 arXiv 页面

---

## 待完成功能

---

## 调试日志说明

### 日志标签
- `ArxivSearchVM` - ViewModel 日志
- `ArxivSearchScreen` - 界面日志  
- `ArxivApi` - API 日志
- `OkHttp` - 网络请求日志

### 查看方法
1. 在 Android Studio 中点击底部 "Logcat" 标签
2. 在搜索框中输入日志标签筛选

---

## 参考项目

### 主要参考
- **路径**: `C:\Users\Forever\Desktop\AgentAPP2`
- **用途**: Android 完整实现，包含数据库、API、LLM 集成
- **结构**:
  ```
  AgentAPP2/
  ├── app/src/main/java/com/agenticrag/
  │   ├── data/                  # 数据层
  │   │   ├── local/            # 本地存储 (Room, DataStore)
  │   │   └── remote/          # 远程 API (arXiv, LLM)
  │   ├── domain/               # 领域层
  │   └── presentation/         # 展示层 (ViewModel, Screen)
  ```

### 其他参考
- **AgenticRAG-Android**: `C:\Users\Forever\Desktop\AgenticRAG-Android`
- **Python RAG 系统**: `C:\Users\Forever\Desktop\test\agentic_rag_project`

---

## 开发约定

### 基本规则
1. **未经允许，不得执行任何修改代码的操作**
2. **修改代码之前，必须先备份原文件**
3. **不允许主动编译项目**（编译操作必须由用户执行）
4. **不允许主动恢复备份**（除非用户明确要求）

### 修改流程
1. 用户提出修改需求
2. 我分析并制定修改计划
3. 用户确认后，我执行修改
4. 用户自行编译测试

### 备份说明
- 每次修改前，我需要先读取原文件内容
- 原文件内容由工具保存，不额外创建备份文件
- 如需恢复，用户需明确要求并提供原文件内容

### 依赖版本
- Android SDK: 36
- Kotlin: 使用 libs.versions.toml 管理
- Network: Retrofit 2.9.0, OkHttp 4.12.0

---

## 下一步计划

**测试与优化**:
1. 编译测试确认所有修改生效
2. 测试 AI 关键词确认功能
3. 测试主页搜索框跳转功能
4. 优化用户体验

---

## 联系方式

如有疑问，请查看：
1. `android_plan.md` - Android 开发计划
2. `android_todo.md` - 待办事项
3. AgentAPP2 源码 - 完整实现参考

---

*最后更新: 2026/2/15 11:18*
