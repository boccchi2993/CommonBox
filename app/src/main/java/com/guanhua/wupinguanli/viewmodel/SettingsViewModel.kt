package com.guanhua.wupinguanli.viewmodel

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guanhua.wupinguanli.data.AppRepository
import com.guanhua.wupinguanli.data.SettingsDataStore
import com.guanhua.wupinguanli.data.SupabaseApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class SettingsViewModel(
    private val app: Application,
    private val config: SettingsDataStore.AppConfig
) : ViewModel() {

    private val dataStore = SettingsDataStore(app)

    private val _testResult = MutableStateFlow<String?>(null)
    val testResult: StateFlow<String?> = _testResult.asStateFlow()

    private val _isTesting = MutableStateFlow(false)
    val isTesting: StateFlow<Boolean> = _isTesting.asStateFlow()

    private val _isSaved = MutableStateFlow(false)
    val isSaved: StateFlow<Boolean> = _isSaved.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    val currentUrl get() = config.supabaseUrl
    val currentKey get() = config.publishableKey
    val currentHouseholdId get() = config.householdId

    fun testConnection() {
        viewModelScope.launch {
            _isTesting.value = true
            _testResult.value = null
            try {
                val repo = AppRepository(config.supabaseUrl, config.publishableKey, config.householdId)
                repo.fetchPlaces().fold(
                    onSuccess = { _testResult.value = "连接成功" },
                    onFailure = { _testResult.value = "连接失败: ${it.message}" }
                )
            } catch (e: Exception) {
                _testResult.value = "连接失败: ${e.message}"
            }
            _isTesting.value = false
        }
    }

    fun saveConfig(url: String, key: String, householdId: String) {
        viewModelScope.launch {
            try {
                dataStore.saveConfig(url.trim(), key.trim(), householdId.trim())
                _isSaved.value = true
            } catch (e: Exception) {
                _errorMessage.value = "保存失败: ${e.message}"
            }
        }
    }

    fun clearConfig() {
        viewModelScope.launch {
            try {
                dataStore.clearConfig()
                _isSaved.value = true
            } catch (e: Exception) {
                _errorMessage.value = "清除失败: ${e.message}"
            }
        }
    }

    fun importFromJson(jsonText: String): SettingsDataStore.AppConfig? {
        return try {
            val obj = SupabaseApi.json.parseToJsonElement(jsonText).jsonObject
            val url = obj["supabaseUrl"]?.jsonPrimitive?.content ?: return null
            val key = obj["supabaseKey"]?.jsonPrimitive?.content ?: return null
            val hid = obj["householdId"]?.jsonPrimitive?.content ?: return null
            SettingsDataStore.AppConfig(url, key, hid)
        } catch (e: Exception) {
            null
        }
    }

    fun maskString(value: String): String {
        if (value.length <= 8) return "****"
        return value.take(4) + "****" + value.takeLast(4)
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun clearTestResult() {
        _testResult.value = null
    }
}
