package com.example.agentapp.data.local.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.agentapp.domain.model.LLMProviderType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// Extension property to create DataStore
val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * Preferences Manager
 * Manages user preferences including LLM settings
 */
class PreferencesManager(private val context: Context) {

    // 使用 private 避免与 getDataStore() 方法冲突
    private val _dataStore = context.dataStore
    
    /**
     * Get DataStore instance (public method)
     */
    fun getDataStore() = _dataStore

    companion object {
        private const val TAG = "PreferencesManager"
        
        // Preference keys
        val KEY_SELECTED_PROVIDER = stringPreferencesKey("selected_provider")
        val KEY_ZHIPU_API_KEY = stringPreferencesKey("zhipu_api_key")
        val KEY_ZHIPU_MODEL = stringPreferencesKey("zhipu_model")
        val KEY_OPENROUTER_API_KEY = stringPreferencesKey("openrouter_api_key")
        val KEY_OPENROUTER_MODEL = stringPreferencesKey("openrouter_model")
        val KEY_TONGYI_API_KEY = stringPreferencesKey("tongyi_api_key")
        val KEY_TONGYI_MODEL = stringPreferencesKey("tongyi_model")
        val KEY_BAIDU_API_KEY = stringPreferencesKey("baidu_api_key")
        val KEY_BAIDU_MODEL = stringPreferencesKey("baidu_model")
        
        // QA 设置
        val KEY_CHUNK_COUNT = intPreferencesKey("chunk_count")
        const val DEFAULT_CHUNK_COUNT = 3
        
        // AI搜索设置
        val KEY_AI_SEARCH_NEED_CONFIRM = booleanPreferencesKey("ai_search_need_confirm")
        const val DEFAULT_AI_SEARCH_NEED_CONFIRM = false  // 默认不需要确认
    }

    /**
     * Get selected provider type
     */
    val selectedProvider: Flow<LLMProviderType> = _dataStore.data.map { preferences ->
        val providerName = preferences[KEY_SELECTED_PROVIDER] ?: LLMProviderType.ZHIPU.name
        try {
            LLMProviderType.valueOf(providerName)
        } catch (e: Exception) {
            LLMProviderType.ZHIPU
        }
    }

    /**
     * Set selected provider type
     */
    suspend fun setSelectedProvider(provider: LLMProviderType) {
        _dataStore.edit { preferences ->
            preferences[KEY_SELECTED_PROVIDER] = provider.name
        }
    }

    /**
     * Get API key for a specific provider
     */
    fun getApiKey(provider: LLMProviderType): Flow<String?> = _dataStore.data.map { preferences ->
        when (provider) {
            LLMProviderType.ZHIPU -> preferences[KEY_ZHIPU_API_KEY]
            LLMProviderType.OPEN_ROUTER -> preferences[KEY_OPENROUTER_API_KEY]
            LLMProviderType.TONGYI -> preferences[KEY_TONGYI_API_KEY]
            LLMProviderType.BAIDU -> preferences[KEY_BAIDU_API_KEY]
        }
    }

    /**
     * Save API key for a specific provider
     */
    suspend fun saveApiKey(provider: LLMProviderType, apiKey: String) {
        _dataStore.edit { preferences ->
            when (provider) {
                LLMProviderType.ZHIPU -> preferences[KEY_ZHIPU_API_KEY] = apiKey
                LLMProviderType.OPEN_ROUTER -> preferences[KEY_OPENROUTER_API_KEY] = apiKey
                LLMProviderType.TONGYI -> preferences[KEY_TONGYI_API_KEY] = apiKey
                LLMProviderType.BAIDU -> preferences[KEY_BAIDU_API_KEY] = apiKey
            }
        }
    }

    /**
     * Get model for a specific provider
     */
    fun getModel(provider: LLMProviderType): Flow<String?> = _dataStore.data.map { preferences ->
        when (provider) {
            LLMProviderType.ZHIPU -> preferences[KEY_ZHIPU_MODEL]
            LLMProviderType.OPEN_ROUTER -> preferences[KEY_OPENROUTER_MODEL]
            LLMProviderType.TONGYI -> preferences[KEY_TONGYI_MODEL]
            LLMProviderType.BAIDU -> preferences[KEY_BAIDU_MODEL]
        }
    }

    /**
     * Save model for a specific provider
     */
    suspend fun saveModel(provider: LLMProviderType, model: String) {
        _dataStore.edit { preferences ->
            when (provider) {
                LLMProviderType.ZHIPU -> preferences[KEY_ZHIPU_MODEL] = model
                LLMProviderType.OPEN_ROUTER -> preferences[KEY_OPENROUTER_MODEL] = model
                LLMProviderType.TONGYI -> preferences[KEY_TONGYI_MODEL] = model
                LLMProviderType.BAIDU -> preferences[KEY_BAIDU_MODEL] = model
            }
        }
    }

    /**
     * Check if a provider is configured (has API key)
     */
    fun isProviderConfigured(provider: LLMProviderType): Flow<Boolean> = _dataStore.data.map { preferences ->
        when (provider) {
            LLMProviderType.ZHIPU -> !preferences[KEY_ZHIPU_API_KEY].isNullOrBlank()
            LLMProviderType.OPEN_ROUTER -> !preferences[KEY_OPENROUTER_API_KEY].isNullOrBlank()
            LLMProviderType.TONGYI -> !preferences[KEY_TONGYI_API_KEY].isNullOrBlank()
            LLMProviderType.BAIDU -> !preferences[KEY_BAIDU_API_KEY].isNullOrBlank()
        }
    }

    /**
     * Get chunk count for QA
     */
    fun getChunkCount(): Flow<Int> = _dataStore.data.map { preferences ->
        preferences[KEY_CHUNK_COUNT] ?: DEFAULT_CHUNK_COUNT
    }

    /**
     * Save chunk count for QA
     */
    suspend fun saveChunkCount(count: Int) {
        _dataStore.edit { preferences ->
            preferences[KEY_CHUNK_COUNT] = count.coerceIn(1, 10)
        }
    }

    /**
     * Get AI search need confirm setting
     */
    fun getAiSearchNeedConfirm(): Flow<Boolean> = _dataStore.data.map { preferences ->
        preferences[KEY_AI_SEARCH_NEED_CONFIRM] ?: DEFAULT_AI_SEARCH_NEED_CONFIRM
    }

    /**
     * Save AI search need confirm setting
     */
    suspend fun saveAiSearchNeedConfirm(needConfirm: Boolean) {
        _dataStore.edit { preferences ->
            preferences[KEY_AI_SEARCH_NEED_CONFIRM] = needConfirm
        }
    }

    /**
     * Clear all preferences
     */
    suspend fun clearAll() {
        _dataStore.edit { preferences ->
            preferences.clear()
        }
    }
}
