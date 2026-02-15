package com.example.agentapp.data.remote.llm

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.agentapp.data.local.datastore.PreferencesManager
import com.example.agentapp.domain.model.LLMProviderType
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * 统一的 LLM Provider 实现
 * 支持多种 Provider: ZhiPu, OpenRouter, Tongyi, Baidu
 * 通过 API Key 和 Model 区分不同的服务
 */
class ZhiPuProvider(
    private val context: Context,
    private val dataStore: DataStore<Preferences>
) : LLMProvider {

    private val client = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()

    // 动态获取当前 Provider 类型
    private var currentProviderType: LLMProviderType = LLMProviderType.ZHIPU

    companion object {
        private const val TAG = "ZhiPuProvider"
        
        // ZhiPu API
        const val ZHIPU_BASE_URL = "https://open.bigmodel.cn/api/paas/v4"
        
        // OpenRouter API
        const val OPENROUTER_BASE_URL = "https://openrouter.ai/api/v1"
        
        // Tongyi API
        const val TONGYI_BASE_URL = "https://dashscope.aliyuncs.com/api/v1"
        
        // Baidu API
        const val BAIDU_BASE_URL = "https://qianfan.baidubce.com/v2"

        // 默认模型
        const val DEFAULT_ZHIPU_MODEL = "glm-4"
        const val DEFAULT_OPENROUTER_MODEL = "anthropic/claude-3-haiku:free"
        const val DEFAULT_TONGYI_MODEL = "qwen-turbo"
        const val DEFAULT_BAIDU_MODEL = "ernie-4.0-8k"
    }

    /**
     * 设置当前 Provider 类型
     */
    fun setProviderType(type: LLMProviderType) {
        currentProviderType = type
    }

    override suspend fun chat(messages: List<ChatMessage>): Result<String> {
        return withContext(Dispatchers.IO) {
            try {
                // 动态获取当前选择的 Provider
                val prefs = dataStore.data.first()
                val selectedProviderName = prefs[PreferencesManager.KEY_SELECTED_PROVIDER] ?: LLMProviderType.ZHIPU.name
                currentProviderType = try {
                    LLMProviderType.valueOf(selectedProviderName)
                } catch (e: Exception) {
                    LLMProviderType.ZHIPU
                }

                val apiKey = getApiKey()
                if (apiKey.isBlank()) {
                    Log.e(TAG, "API Key未配置, Provider: ${getDisplayName()}")
                    return@withContext Result.failure(Exception("API Key未配置，请在设置中配置 ${getDisplayName()} 的 API Key"))
                }

                val model = getModel()
                val baseUrl = getBaseUrl()
                
                Log.d(TAG, "========== LLM 调用开始 ==========")
                Log.d(TAG, "Provider: ${getDisplayName()}, Model: $model")
                Log.d(TAG, "Base URL: $baseUrl")
                Log.d(TAG, "API Key前5位: ${apiKey.take(5)}...")
                
                val request = buildRequest(baseUrl, apiKey, model, messages)
                Log.d(TAG, "请求URL: ${request.url}")
                Log.d(TAG, "请求Headers: ${request.headers}")
                Log.d(TAG, "请求Body: ${request.body}")
                
                val response = client.newCall(request).execute()

                Log.d(TAG, "响应码: ${response.code}")
                Log.d(TAG, "响应Headers: ${response.headers}")
                val responseBody = response.body?.string()
                Log.d(TAG, "响应Body: $responseBody")
                Log.d(TAG, "========== LLM 调用结束 ==========")

                if (response.isSuccessful) {
                    if (responseBody != null) {
                        val content = parseResponse(responseBody)
                        if (content != null) {
                            Log.d(TAG, "解析成功, 内容长度: ${content.length}")
                            Result.success(content)
                        } else {
                            Log.e(TAG, "无法解析响应内容")
                            Result.failure(Exception("无法解析响应内容，请检查API Key和模型是否正确"))
                        }
                    } else {
                        Log.e(TAG, "响应体为空")
                        Result.failure(Exception("服务器返回空响应"))
                    }
                } else {
                    // 提供更友好的错误信息
                    val errorMessage = getFriendlyErrorMessage(response.code, responseBody, currentProviderType)
                    Log.e(TAG, "API调用失败: ${response.code} - $responseBody, 友好提示: $errorMessage")
                    Result.failure(Exception(errorMessage))
                }
            } catch (e: Exception) {
                Log.e(TAG, "Exception: ${e.message}", e)
                val errorMessage = getFriendlyExceptionMessage(e, currentProviderType)
                Result.failure(Exception(errorMessage))
            }
        }
    }

    override suspend fun generateEmbedding(text: String): Result<Embedding> {
        return withContext(Dispatchers.IO) {
            try {
                // 动态获取当前选择的 Provider
                val prefs = dataStore.data.first()
                val selectedProviderName = prefs[PreferencesManager.KEY_SELECTED_PROVIDER] ?: LLMProviderType.ZHIPU.name
                currentProviderType = try {
                    LLMProviderType.valueOf(selectedProviderName)
                } catch (e: Exception) {
                    LLMProviderType.ZHIPU
                }

                val apiKey = getApiKey()
                if (apiKey.isBlank()) {
                    Log.e(TAG, "API Key未配置, Provider: ${getDisplayName()}")
                    return@withContext Result.failure(Exception("API Key未配置，请在设置中配置 ${getDisplayName()} 的 API Key"))
                }

                val embeddingModel = getEmbeddingModel()
                val baseUrl = getBaseUrl()
                
                Log.d(TAG, "========== Embedding 调用开始 ==========")
                Log.d(TAG, "Provider: ${getDisplayName()}, Embedding Model: $embeddingModel")
                
                val request = buildEmbeddingRequest(baseUrl, apiKey, embeddingModel, text)
                Log.d(TAG, "请求URL: ${request.url}")
                Log.d(TAG, "请求Headers: ${request.headers}")
                Log.d(TAG, "请求Body: ${request.body}")
                
                val response = client.newCall(request).execute()

                Log.d(TAG, "响应码: ${response.code}")
                val responseBody = response.body?.string()
                Log.d(TAG, "响应Body: $responseBody")
                Log.d(TAG, "========== Embedding 调用结束 ==========")

                if (response.isSuccessful) {
                    if (responseBody != null) {
                        val embeddingResult = parseEmbeddingResponse(responseBody, embeddingModel)
                        if (embeddingResult != null) {
                            Log.d(TAG, "Embedding解析成功, 向量维度: ${embeddingResult.vector.size}")
                            Result.success(embeddingResult)
                        } else {
                            Log.e(TAG, "无法解析embedding响应")
                            Result.failure(Exception("无法解析embedding响应，请检查API Key和模型是否正确"))
                        }
                    } else {
                        Log.e(TAG, "响应体为空")
                        Result.failure(Exception("服务器返回空响应"))
                    }
                } else {
                    val errorMessage = getFriendlyErrorMessage(response.code, responseBody, currentProviderType)
                    Log.e(TAG, "Embedding API调用失败: ${response.code} - $responseBody")
                    Result.failure(Exception(errorMessage))
                }
            } catch (e: Exception) {
                Log.e(TAG, "Embedding Exception: ${e.message}", e)
                Result.failure(Exception(e.message ?: "生成embedding失败"))
            }
        }
    }

    override fun getProviderType(): LLMProviderType = currentProviderType

    override fun isConfigured(): Boolean = false

    override suspend fun isConfiguredAsync(): Boolean {
        return try {
            val apiKey = getApiKey()
            apiKey.isNotBlank()
        } catch (e: Exception) {
            false
        }
    }

    override fun getDisplayName(): String {
        return when (currentProviderType) {
            LLMProviderType.ZHIPU -> "智谱AI"
            LLMProviderType.OPEN_ROUTER -> "OpenRouter"
            LLMProviderType.TONGYI -> "阿里通义"
            LLMProviderType.BAIDU -> "百度文心"
        }
    }

    /**
     * 获取 API Key - 根据当前 Provider 类型读取对应的 Key
     */
    private suspend fun getApiKey(): String {
        return try {
            val prefs = dataStore.data.first()
            val key = when (currentProviderType) {
                LLMProviderType.ZHIPU -> prefs[PreferencesManager.KEY_ZHIPU_API_KEY]
                LLMProviderType.OPEN_ROUTER -> prefs[PreferencesManager.KEY_OPENROUTER_API_KEY]
                LLMProviderType.TONGYI -> prefs[PreferencesManager.KEY_TONGYI_API_KEY]
                LLMProviderType.BAIDU -> prefs[PreferencesManager.KEY_BAIDU_API_KEY]
            }
            key ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    /**
     * 获取模型 - 根据当前 Provider 类型读取对应的模型
     */
    private suspend fun getModel(): String {
        return try {
            val prefs = dataStore.data.first()
            val model = when (currentProviderType) {
                LLMProviderType.ZHIPU -> prefs[PreferencesManager.KEY_ZHIPU_MODEL]
                LLMProviderType.OPEN_ROUTER -> prefs[PreferencesManager.KEY_OPENROUTER_MODEL]
                LLMProviderType.TONGYI -> prefs[PreferencesManager.KEY_TONGYI_MODEL]
                LLMProviderType.BAIDU -> prefs[PreferencesManager.KEY_BAIDU_MODEL]
            }
            
            // 如果没有设置模型，返回默认值
            model ?: when (currentProviderType) {
                LLMProviderType.ZHIPU -> DEFAULT_ZHIPU_MODEL
                LLMProviderType.OPEN_ROUTER -> DEFAULT_OPENROUTER_MODEL
                LLMProviderType.TONGYI -> DEFAULT_TONGYI_MODEL
                LLMProviderType.BAIDU -> DEFAULT_BAIDU_MODEL
            }
        } catch (e: Exception) {
            DEFAULT_ZHIPU_MODEL
        }
    }

    /**
     * 获取 API 基础 URL
     */
    private fun getBaseUrl(): String {
        return when (currentProviderType) {
            LLMProviderType.ZHIPU -> ZHIPU_BASE_URL
            LLMProviderType.OPEN_ROUTER -> OPENROUTER_BASE_URL
            LLMProviderType.TONGYI -> TONGYI_BASE_URL
            LLMProviderType.BAIDU -> BAIDU_BASE_URL
        }
    }

    /**
     * 获取 Embedding 模型
     */
    private fun getEmbeddingModel(): String {
        return when (currentProviderType) {
            LLMProviderType.ZHIPU -> "embedding-3"
            LLMProviderType.OPEN_ROUTER -> "google/gemini-embedding-001"
            LLMProviderType.TONGYI -> "text-embedding-v3"
            LLMProviderType.BAIDU -> "embedding-v1"
        }
    }

    /**
     * 构建聊天请求
     */
    private fun buildRequest(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: List<ChatMessage>
    ): Request {
        return when (currentProviderType) {
            LLMProviderType.ZHIPU -> buildZhiPuRequest(baseUrl, apiKey, model, messages)
            LLMProviderType.OPEN_ROUTER -> buildOpenRouterRequest(baseUrl, apiKey, model, messages)
            LLMProviderType.TONGYI -> buildTongyiRequest(baseUrl, apiKey, model, messages)
            LLMProviderType.BAIDU -> buildBaiduRequest(baseUrl, apiKey, model, messages)
        }
    }

    /**
     * 构建 Embedding 请求
     */
    private fun buildEmbeddingRequest(
        baseUrl: String,
        apiKey: String,
        model: String,
        text: String
    ): Request {
        return when (currentProviderType) {
            LLMProviderType.ZHIPU -> buildZhiPuEmbeddingRequest(baseUrl, apiKey, model, text)
            LLMProviderType.OPEN_ROUTER -> buildOpenRouterEmbeddingRequest(baseUrl, apiKey, model, text)
            LLMProviderType.TONGYI -> buildTongyiEmbeddingRequest(baseUrl, apiKey, model, text)
            LLMProviderType.BAIDU -> buildBaiduEmbeddingRequest(baseUrl, apiKey, model, text)
        }
    }

    /**
     * 构建智谱AI Embedding 请求
     */
    private fun buildZhiPuEmbeddingRequest(
        baseUrl: String,
        apiKey: String,
        model: String,
        text: String
    ): Request {
        val requestBody = mapOf(
            "model" to model,
            "input" to text
        )
        val jsonBody = gson.toJson(requestBody)

        return Request.Builder()
            .url("$baseUrl/embeddings")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(jsonBody.toRequestBody("application/json".toMediaType()))
            .build()
    }

    /**
     * 构建 OpenRouter Embedding 请求
     */
    private fun buildOpenRouterEmbeddingRequest(
        baseUrl: String,
        apiKey: String,
        model: String,
        text: String
    ): Request {
        val requestBody = mapOf(
            "model" to model,
            "input" to text
        )
        val jsonBody = gson.toJson(requestBody)

        return Request.Builder()
            .url("$baseUrl/embeddings")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .addHeader("HTTP-Referer", "https://github.com")
            .addHeader("X-Title", "AgentApp")
            .post(jsonBody.toRequestBody("application/json".toMediaType()))
            .build()
    }

    /**
     * 构建通义千问 Embedding 请求
     */
    private fun buildTongyiEmbeddingRequest(
        baseUrl: String,
        apiKey: String,
        model: String,
        text: String
    ): Request {
        val requestBody = mapOf(
            "model" to model,
            "input" to text
        )
        val jsonBody = gson.toJson(requestBody)

        return Request.Builder()
            .url("$baseUrl/embeddings")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(jsonBody.toRequestBody("application/json".toMediaType()))
            .build()
    }

    /**
     * 构建百度文心 Embedding 请求
     */
    private fun buildBaiduEmbeddingRequest(
        baseUrl: String,
        apiKey: String,
        model: String,
        text: String
    ): Request {
        val requestBody = mapOf(
            "model" to model,
            "input" to text
        )
        val jsonBody = gson.toJson(requestBody)

        return Request.Builder()
            .url("$baseUrl/embeddings")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(jsonBody.toRequestBody("application/json".toMediaType()))
            .build()
    }

    /**
     * 解析 Embedding 响应
     */
    private fun parseEmbeddingResponse(responseBody: String, model: String): Embedding? {
        return try {
            when (currentProviderType) {
                LLMProviderType.ZHIPU -> parseZhiPuEmbedding(responseBody, model)
                LLMProviderType.OPEN_ROUTER -> parseOpenRouterEmbedding(responseBody, model)
                LLMProviderType.TONGYI -> parseTongyiEmbedding(responseBody, model)
                LLMProviderType.BAIDU -> parseBaiduEmbedding(responseBody, model)
            }
        } catch (e: Exception) {
            Log.e(TAG, "解析embedding失败: ${e.message}")
            null
        }
    }

    /**
     * 解析智谱AI Embedding 响应
     */
    private fun parseZhiPuEmbedding(responseBody: String, model: String): Embedding? {
        val response = gson.fromJson(responseBody, ZhiPuEmbeddingResponse::class.java)
        val embeddingData = response.data?.firstOrNull() ?: return null
        val embeddingList = embeddingData.embedding ?: return null
        
        return Embedding(
            vector = embeddingList.map { it.toFloat() }.toFloatArray(),
            model = model
        )
    }

    /**
     * 解析 OpenRouter Embedding 响应
     */
    private fun parseOpenRouterEmbedding(responseBody: String, model: String): Embedding? {
        val response = gson.fromJson(responseBody, ZhiPuEmbeddingResponse::class.java)
        val embeddingData = response.data?.firstOrNull() ?: return null
        val embeddingList = embeddingData.embedding ?: return null
        
        return Embedding(
            vector = embeddingList.map { it.toFloat() }.toFloatArray(),
            model = model
        )
    }

    /**
     * 解析通义千问 Embedding 响应
     */
    private fun parseTongyiEmbedding(responseBody: String, model: String): Embedding? {
        val type = object : TypeToken<TongyiEmbeddingResponse>() {}.type
        val response: TongyiEmbeddingResponse = gson.fromJson(responseBody, type)
        val embeddingData = response.data?.firstOrNull() ?: return null
        
        return Embedding(
            vector = embeddingData.embedding.map { it.toFloat() }.toFloatArray(),
            model = model
        )
    }

    /**
     * 解析百度文心 Embedding 响应
     */
    private fun parseBaiduEmbedding(responseBody: String, model: String): Embedding? {
        val response = gson.fromJson(responseBody, ZhiPuEmbeddingResponse::class.java)
        val embeddingData = response.data?.firstOrNull() ?: return null
        val embeddingList = embeddingData.embedding ?: return null
        
        return Embedding(
            vector = embeddingList.map { it.toFloat() }.toFloatArray(),
            model = model
        )
    }

    /**
     * 构建智谱AI聊天请求
     */
    private fun buildZhiPuRequest(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: List<ChatMessage>
    ): Request {
        val requestBody = ZhiPuRequest(
            model = model,
            messages = messages.map { it.toZhiPuMessage() },
            temperature = 0.7f,
            stream = false
        )

        val jsonBody = gson.toJson(requestBody)

        return Request.Builder()
            .url("$baseUrl/chat/completions")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(jsonBody.toRequestBody("application/json".toMediaType()))
            .build()
    }

    /**
     * 构建 OpenRouter 请求
     */
    private fun buildOpenRouterRequest(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: List<ChatMessage>
    ): Request {
        val requestBody = mapOf(
            "model" to model,
            "messages" to messages.map { 
                mapOf(
                    "role" to when (it.role) {
                        MessageRole.SYSTEM -> "system"
                        MessageRole.USER -> "user"
                        MessageRole.ASSISTANT -> "assistant"
                    },
                    "content" to it.content
                )
            },
            "temperature" to 0.7
        )

        val jsonBody = gson.toJson(requestBody)

        return Request.Builder()
            .url("$baseUrl/chat/completions")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .addHeader("HTTP-Referer", "https://github.com")
            .addHeader("X-Title", "AgentApp")
            .post(jsonBody.toRequestBody("application/json".toMediaType()))
            .build()
    }

    /**
     * 构建阿里通义请求
     */
    private fun buildTongyiRequest(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: List<ChatMessage>
    ): Request {
        val requestBody = mapOf(
            "model" to model,
            "input" to mapOf(
                "messages" to messages.map {
                    mapOf(
                        "role" to when (it.role) {
                            MessageRole.SYSTEM -> "system"
                            MessageRole.USER -> "user"
                            MessageRole.ASSISTANT -> "assistant"
                        },
                        "content" to it.content
                    )
                }
            ),
            "parameters" to mapOf(
                "temperature" to 0.7,
                "result_format" to "message"
            )
        )

        val jsonBody = gson.toJson(requestBody)

        return Request.Builder()
            .url("$baseUrl/services/aigc/text-generation/generation")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(jsonBody.toRequestBody("application/json".toMediaType()))
            .build()
    }

    /**
     * 构建百度文心请求
     */
    private fun buildBaiduRequest(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: List<ChatMessage>
    ): Request {
        val requestBody = mapOf(
            "model" to model,
            "messages" to messages.map {
                mapOf(
                    "role" to when (it.role) {
                        MessageRole.SYSTEM -> "system"
                        MessageRole.USER -> "user"
                        MessageRole.ASSISTANT -> "assistant"
                    },
                    "content" to it.content
                )
            },
            "temperature" to 0.7
        )

        val jsonBody = gson.toJson(requestBody)

        return Request.Builder()
            .url("$baseUrl/chat/completions")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(jsonBody.toRequestBody("application/json".toMediaType()))
            .build()
    }

    /**
     * 解析聊天响应 - 根据不同 Provider 解析
     */
    private fun parseResponse(responseBody: String): String? {
        return when (currentProviderType) {
            LLMProviderType.ZHIPU -> {
                try {
                    val chatResponse = gson.fromJson(responseBody, ZhiPuResponse::class.java)
                    chatResponse.choices?.firstOrNull()?.message?.content
                } catch (e: Exception) {
                    null
                }
            }
            LLMProviderType.OPEN_ROUTER -> {
                try {
                    val chatResponse = gson.fromJson(responseBody, ZhiPuResponse::class.java)
                    chatResponse.choices?.firstOrNull()?.message?.content
                } catch (e: Exception) {
                    null
                }
            }
            LLMProviderType.TONGYI -> {
                try {
                    val response = gson.fromJson(responseBody, TongyiResponse::class.java)
                    response.output?.choices?.firstOrNull()?.message?.content
                } catch (e: Exception) {
                    null
                }
            }
            LLMProviderType.BAIDU -> {
                try {
                    val chatResponse = gson.fromJson(responseBody, ZhiPuResponse::class.java)
                    chatResponse.choices?.firstOrNull()?.message?.content
                } catch (e: Exception) {
                    null
                }
            }
        }
    }

    private fun ChatMessage.toZhiPuMessage(): ZhiPuMessage {
        return ZhiPuMessage(
            role = when (role) {
                MessageRole.SYSTEM -> "system"
                MessageRole.USER -> "user"
                MessageRole.ASSISTANT -> "assistant"
            },
            content = content
        )
    }

    /**
     * 根据HTTP错误码提供友好的错误提示
     */
    private fun getFriendlyErrorMessage(statusCode: Int, responseBody: String?, providerType: LLMProviderType): String {
        return when (statusCode) {
            400 -> {
                when (providerType) {
                    LLMProviderType.OPEN_ROUTER -> "请求格式错误，请检查模型名称是否正确"
                    LLMProviderType.ZHIPU -> "请求格式错误，请检查API Key和模型是否正确"
                    LLMProviderType.TONGYI -> "请求格式错误，请检查API Key和模型是否正确"
                    LLMProviderType.BAIDU -> "请求格式错误，请检查API Key和模型是否正确"
                }
            }
            401 -> "API Key无效或已过期，请检查API Key是否正确"
            403 -> "API Key没有访问权限，请检查API Key权限"
            404 -> "请求的资源不存在，可能是模型名称错误"
            429 -> {
                when (providerType) {
                    LLMProviderType.OPEN_ROUTER -> "请求过于频繁，请稍后再试（建议使用付费套餐以获得更高限流）"
                    LLMProviderType.ZHIPU -> "请求过于频繁，请稍后再试"
                    LLMProviderType.TONGYI -> "请求过于频繁，请稍后再试"
                    LLMProviderType.BAIDU -> "请求过于频繁，请稍后再试"
                }
            }
            500 -> "服务器内部错误，请稍后再试"
            502 -> {
                when (providerType) {
                    LLMProviderType.OPEN_ROUTER -> "服务器网关错误（502）\n\n可能原因：\n• 地区网络限制，无法访问OpenRouter服务器\n• OpenRouter服务器正在维护\n\n解决方案：\n• 建议使用国内LLM服务（智谱AI、通义千问、百度文心）\n• 如需继续使用OpenRouter，请开启VPN/代理"
                    LLMProviderType.ZHIPU -> "服务器网关错误，请稍后再试"
                    LLMProviderType.TONGYI -> "服务器网关错误，请稍后再试"
                    LLMProviderType.BAIDU -> "服务器网关错误，请稍后再试"
                }
            }
            503 -> "服务暂时不可用，请稍后再试"
            504 -> "服务器响应超时，请检查网络连接后重试"
            else -> "请求失败（HTTP $statusCode）: $responseBody"
        }
    }

    /**
     * 根据异常类型提供友好的错误提示
     */
    private fun getFriendlyExceptionMessage(e: Exception, providerType: LLMProviderType): String {
        val message = e.message ?: "未知错误"
        
        return when {
            message.contains("connect", ignoreCase = true) || 
            message.contains("connection", ignoreCase = true) -> {
                when (providerType) {
                    LLMProviderType.OPEN_ROUTER -> "网络连接失败\n\n可能原因：\n• 您的网络无法访问OpenRouter服务器（被防火墙拦截）\n• 网络不稳定\n\n解决方案：\n• 建议切换到国内LLM服务（智谱AI、通义千问、百度文心）\n• 如需继续使用OpenRouter，请开启VPN/代理"
                    LLMProviderType.ZHIPU -> "网络连接失败，请检查网络后重试"
                    LLMProviderType.TONGYI -> "网络连接失败，请检查网络后重试"
                    LLMProviderType.BAIDU -> "网络连接失败，请检查网络后重试"
                }
            }
            message.contains("timeout", ignoreCase = true) -> "请求超时，请检查网络后重试"
            message.contains("ssl", ignoreCase = true) -> "SSL证书错误，可能是网络问题"
            message.contains("no route to host", ignoreCase = true) -> {
                when (providerType) {
                    LLMProviderType.OPEN_ROUTER -> "无法连接到服务器\n\n可能原因：\n• 您的网络无法访问OpenRouter服务器\n\n解决方案：\n• 建议切换到国内LLM服务\n• 或开启VPN/代理"
                    LLMProviderType.ZHIPU -> "无法连接到服务器，请检查网络"
                    LLMProviderType.TONGYI -> "无法连接到服务器，请检查网络"
                    LLMProviderType.BAIDU -> "无法连接到服务器，请检查网络"
                }
            }
            else -> "请求失败: $message"
        }
    }
}

/**
 * ZhiPu/Tongyi/Baidu 请求
 */
data class ZhiPuRequest(
    @SerializedName("model")
    val model: String,
    @SerializedName("messages")
    val messages: List<ZhiPuMessage>,
    @SerializedName("temperature")
    val temperature: Float? = null,
    @SerializedName("stream")
    val stream: Boolean = false
)

/**
 * ZhiPu消息
 */
data class ZhiPuMessage(
    @SerializedName("role")
    val role: String,
    @SerializedName("content")
    val content: String
)

/**
 * ZhiPu响应
 */
data class ZhiPuResponse(
    @SerializedName("id")
    val id: String?,
    @SerializedName("model")
    val model: String?,
    @SerializedName("choices")
    val choices: List<ZhiPuChoice>?,
    @SerializedName("usage")
    val usage: ZhiPuUsage?,
    @SerializedName("created")
    val created: Long?
)

/**
 * ZhiPu选择
 */
data class ZhiPuChoice(
    @SerializedName("index")
    val index: Int?,
    @SerializedName("message")
    val message: ZhiPuMessage?,
    @SerializedName("finish_reason")
    val finishReason: String?
)

/**
 * ZhiPu使用统计
 */
data class ZhiPuUsage(
    @SerializedName("prompt_tokens")
    val promptTokens: Int?,
    @SerializedName("completion_tokens")
    val completionTokens: Int?,
    @SerializedName("total_tokens")
    val totalTokens: Int?
)

/**
 * 通义千问响应
 */
data class TongyiResponse(
    @SerializedName("request_id")
    val requestId: String?,
    @SerializedName("code")
    val code: String?,
    @SerializedName("message")
    val message: String?,
    @SerializedName("output")
    val output: TongyiOutput?
)

data class TongyiOutput(
    @SerializedName("choices")
    val choices: List<TongyiChoice>?
)

data class TongyiChoice(
    @SerializedName("finish_reason")
    val finishReason: String?,
    @SerializedName("message")
    val message: TongyiMessage?
)

data class TongyiMessage(
    @SerializedName("role")
    val role: String?,
    @SerializedName("content")
    val content: String?
)

/**
 * Embedding 响应 - 智谱AI
 */
data class ZhiPuEmbeddingResponse(
    @SerializedName("model")
    val model: String?,
    @SerializedName("data")
    val data: List<ZhiPuEmbeddingData>?
)

data class ZhiPuEmbeddingData(
    @SerializedName("embedding")
    val embedding: List<Double>?
)

/**
 * Embedding 响应 - 通义千问
 */
data class TongyiEmbeddingResponse(
    @SerializedName("request_id")
    val requestId: String?,
    @SerializedName("data")
    val data: List<TongyiEmbeddingData>?
)

data class TongyiEmbeddingData(
    @SerializedName("embedding")
    val embedding: List<Double>
)
