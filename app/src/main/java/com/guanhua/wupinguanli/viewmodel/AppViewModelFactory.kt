package com.guanhua.wupinguanli.viewmodel

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.guanhua.wupinguanli.data.AppRepository
import com.guanhua.wupinguanli.data.SettingsDataStore

class AppViewModelFactory(
    private val application: Application,
    private val config: SettingsDataStore.AppConfig? // null 表示未配置
) : ViewModelProvider.Factory {

    private val repository: AppRepository? = config?.let {
        AppRepository(it.supabaseUrl, it.publishableKey, it.householdId)
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(ConfigViewModel::class.java) -> {
                ConfigViewModel(SettingsDataStore(application)) as T
            }
            modelClass.isAssignableFrom(HomeViewModel::class.java) -> {
                HomeViewModel(repository!!) as T
            }
            modelClass.isAssignableFrom(PlaceViewModel::class.java) -> {
                PlaceViewModel(repository!!) as T
            }
            modelClass.isAssignableFrom(PlacesViewModel::class.java) -> {
                PlacesViewModel(repository!!) as T
            }
            modelClass.isAssignableFrom(SettingsViewModel::class.java) -> {
                SettingsViewModel(application, config!!) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
        }
    }
}
