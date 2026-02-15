package com.example.agentapp.data.remote.llm

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.example.agentapp.domain.model.LLMProviderType

/**
 * LLM Provider Factory
 * Creates and manages instances of different LLM providers
 */
object LLMFactory {

    private const val TAG = "LLMFactory"

    /**
     * Create an LLM provider based on the type
     * Note: Uses unified ZhiPuProvider that handles all provider types dynamically
     * The actual provider selection is determined by the saved preference in PreferencesManager
     */
    fun createProvider(
        context: Context,
        dataStore: DataStore<Preferences>,
        type: LLMProviderType
    ): LLMProvider {
        val provider = ZhiPuProvider(context, dataStore)
        provider.setProviderType(type)
        return provider
    }

    /**
     * Get all available providers
     */
    fun getAllProviders(
        context: Context,
        dataStore: DataStore<Preferences>
    ): List<LLMProvider> {
        return listOf(
            ZhiPuProvider(context, dataStore)
        )
    }

    /**
     * Get all available LLM types
     */
    fun getAvailableTypes(): List<LLMProviderType> {
        return LLMProviderType.entries
    }

    /**
     * Get the default LLM type
     */
    fun getDefaultType(): LLMProviderType {
        return LLMProviderType.ZHIPU
    }

    /**
     * Get display name for an LLM type
     */
    fun getDisplayName(type: LLMProviderType): String {
        return when (type) {
            LLMProviderType.OPEN_ROUTER -> "OpenRouter"
            LLMProviderType.ZHIPU -> "智谱AI"
            LLMProviderType.TONGYI -> "通义千问"
            LLMProviderType.BAIDU -> "百度文心"
        }
    }

    /**
     * Get available models for a specific provider type
     * Returns a Pair of (free models, paid models)
     */
    fun getAvailableModels(type: LLMProviderType): Pair<List<String>, List<String>> {
        return when (type) {
            LLMProviderType.OPEN_ROUTER -> Pair(
                // Free models
                listOf(
                    "anthropic/claude-3-haiku:free",
                    "google/gemma-2-9b-it:free",
                    "meta-llama/llama-3.1-8b-instruct:free",
                    "mistralai/Mistral-7B-Instruct-v0.2:free"
                ),
                // Paid models
                listOf(
                    "anthropic/claude-3.5-sonnet",
                    "openai/gpt-4o-mini",
                    "google/gemini-pro-1.5"
                )
            )
            LLMProviderType.ZHIPU -> Pair(
                // Free models (有免费额度)
                listOf(
                    "glm-3-turbo (免费)",
                    "glm-4-flash (免费额度)"
                ),
                // Paid models (付费)
                listOf(
                    "glm-4",
                    "glm-4-plus"
                )
            )
            LLMProviderType.TONGYI -> Pair(
                // 免费/低价模型
                listOf(
                    "qwen-turbo (低价)"
                ),
                // 付费模型
                listOf(
                    "qwen-plus",
                    "qwen-max"
                )
            )
            LLMProviderType.BAIDU -> Pair(
                // 免费/低价模型
                listOf(
                    "ernie-speed-8k (低价)"
                ),
                // 付费模型
                listOf(
                    "ernie-4.0-8k",
                    "ernie-3.5-8k"
                )
            )
        }
    }
    
    /**
     * Get all available models (for backward compatibility)
     */
    fun getAllModels(type: LLMProviderType): List<String> {
        val (free, paid) = getAvailableModels(type)
        return free + paid
    }
}
