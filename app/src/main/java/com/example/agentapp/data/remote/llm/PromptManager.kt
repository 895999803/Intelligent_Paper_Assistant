package com.example.agentapp.data.remote.llm

import android.content.Context
import com.example.agentapp.R
import org.yaml.snakeyaml.Yaml

/**
 * Prompt 管理器
 * 从配置文件中加载 prompt，支持用户自定义
 */
object PromptManager {

    private var prompts: Map<String, String>? = null
    private var defaultPrompts: Map<String, String>? = null

    /**
     * 初始化 PromptManager
     * 应该在 Application 或 Service 中调用一次
     */
    fun init(context: Context) {
        loadPrompts(context)
    }

    /**
     * 从文件加载 prompt 配置
     */
    private fun loadPrompts(context: Context) {
        try {
            // 尝试从 raw 资源读取
            val inputStream = context.resources.openRawResource(R.raw.prompts)
            val yaml = Yaml()
            val data = yaml.load<Map<String, Any>>(inputStream)
            
            prompts = data.mapValues { entry ->
                // 处理多行字符串
                val value = entry.value
                if (value is String) {
                    value
                } else {
                    value.toString()
                }
            }

            // 设置默认值
            defaultPrompts = prompts
        } catch (e: Exception) {
            // 如果加载失败，使用硬编码的默认值
            prompts = getHardcodedDefaults()
            defaultPrompts = prompts
        }
    }

    /**
     * 获取论文摘要生成的 Prompt
     */
    fun getPaperSummaryPrompt(
        title: String,
        authors: String,
        abstract: String
    ): String {
        val template = prompts?.get("prompt_summary") 
            ?: getHardcodedDefaults()["prompt_summary"]
            ?: "请为以下论文生成简洁的中文摘要（200字以内）：\n\n标题：{title}\n作者：{authors}\n摘要：{abstract}"
        
        return template
            .replace("{title}", title)
            .replace("{authors}", authors)
            .replace("{abstract}", abstract)
    }

    /**
     * 获取论文问答的 Prompt
     */
    fun getQAPrompt(
        question: String,
        context: String
    ): String {
        val template = prompts?.get("prompt_qa")
            ?: getHardcodedDefaults()["prompt_qa"]
            ?: "基于以下参考内容，请回答用户的问题。\n\n参考内容：{context}\n\n用户问题：{question}\n\n请给出准确、详细的回答。"
        
        return template
            .replace("{question}", question)
            .replace("{context}", context)
    }

    /**
     * 获取论文翻译的 Prompt
     */
    fun getTranslationPrompt(
        text: String,
        targetLanguage: String = "中文"
    ): String {
        val template = prompts?.get("prompt_translation")
            ?: getHardcodedDefaults()["prompt_translation"]
            ?: "请将以下内容翻译成{target_language}：\n\n{text}"
        
        return template
            .replace("{text}", text)
            .replace("{target_language}", targetLanguage)
    }

    /**
     * 获取论文详细总结的 Prompt
     * @param pdfText PDF提取的文本内容
     */
    fun getPaperSummarizationPrompt(pdfText: String): String {
        val template = prompts?.get("prompt_paper_summarization")
            ?: getHardcodedDefaults()["prompt_paper_summarization"]
            ?: """请对以下学术论文内容进行详细总结，包括以下方面：
    
1. 基础信息（标题、作者、发表时间等）
2. 摘要
3. 研究的主要内容
4. 相关工作
5. 使用的研究方法
6. 得出的结论
7. 实验对比及数据来源

论文内容：
{content}

请以结构化的方式返回总结结果。"""
        
        return template.replace("{content}", pdfText)
    }

    /**
     * 获取系统提示
     */
    fun getSystemPrompt(role: String = "paper_assistant"): String {
        return when (role) {
            "paper_assistant" -> prompts?.get("system_paper_assistant") 
                ?: getHardcodedDefaults()["system_paper_assistant"]
                ?: "你是一个学术论文助手，擅长总结和解释学术论文。"
            "qa_assistant" -> prompts?.get("system_qa_assistant")
                ?: getHardcodedDefaults()["system_qa_assistant"]
                ?: "你是一个学术论文问答助手，擅长回答关于学术论文的问题。"
            "translator" -> prompts?.get("system_translator")
                ?: getHardcodedDefaults()["system_translator"]
                ?: "你是一个翻译助手，擅长翻译各种语言。"
            "query_expansion" -> prompts?.get("system_query_expansion")
                ?: getHardcodedDefaults()["system_query_expansion"]
                ?: "你是一个学术搜索助手，擅长提取搜索关键词。"
            else -> "你是一个AI助手。"
        } ?: "你是一个AI助手。"
    }

    /**
     * 获取查询扩展的 Prompt - 将用户自然语言转换为arXiv搜索关键词
     * @param userQuery 用户输入的查询
     */
    fun getQueryExpansionPrompt(userQuery: String): String {
        val template = prompts?.get("prompt_query_expansion")
            ?: getHardcodedDefaults()["prompt_query_expansion"]
            ?: """从以下用户输入中提取适用于arXiv学术论文搜索的英文关键词。
  
要求：
1. 关键词必须是英文
2. 只提取用户问题中存在的关键词，不要自己添加
3. 用英文逗号分隔每个关键词
4. 不要包含任何解释性文字，只输出关键词
5. 如果用户问题只有一个关键词，就返回一个

用户输入：{user_query}

输出格式（直接输出关键词，用逗号分隔）："""
        
        return template.replace("{user_query}", userQuery)
    }

    /**
     * 获取所有可用的 prompt 键
     */
    fun getAvailablePromptKeys(): List<String> {
        return prompts?.keys?.toList() ?: emptyList()
    }

    /**
     * 获取默认的 prompt 值
     */
    fun getDefaultPrompt(key: String): String? {
        return defaultPrompts?.get(key)
    }

    /**
     * 硬编码的默认 prompt
     */
    private fun getHardcodedDefaults(): Map<String, String> {
        return mapOf(
            "system_paper_assistant" to "你是一个学术论文助手，擅长总结和解释学术论文。",
            "system_qa_assistant" to "你是一个学术论文问答助手，擅长回答关于学术论文的问题。",
            "system_translator" to "你是一个翻译助手，擅长翻译各种语言。",
            "prompt_summary" to "请为以下论文生成简洁的中文摘要（200字以内）：\n\n标题：{title}\n作者：{authors}\n摘要：{abstract}",
            "prompt_qa" to "基于以下参考内容，请回答用户的问题。\n\n参考内容：\n{context}\n\n用户问题：{question}\n\n请给出准确、详细的回答。如果参考内容中没有相关信息，请明确告知用户。",
            "prompt_translation" to "请将以下内容翻译成{target_language}：\n\n{text}"
        )
    }
}
