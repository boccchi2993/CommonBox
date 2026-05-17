package com.guanhua.wupinguanli.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guanhua.wupinguanli.data.AppRepository
import com.guanhua.wupinguanli.data.Item
import com.guanhua.wupinguanli.data.PlaceWithItems
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PlaceViewModel(
    private val repository: AppRepository
) : ViewModel() {

    private val _place = MutableStateFlow<PlaceWithItems?>(null)
    val place: StateFlow<PlaceWithItems?> = _place.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isCreatingPlace = MutableStateFlow(false)
    val isCreatingPlace: StateFlow<Boolean> = _isCreatingPlace.asStateFlow()

    private val _isAdding = MutableStateFlow(false)
    val isAdding: StateFlow<Boolean> = _isAdding.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _addSuccess = MutableStateFlow(false)
    val addSuccess: StateFlow<Boolean> = _addSuccess.asStateFlow()

    fun loadPlace(slug: String) {
        viewModelScope.launch {
            _isLoading.value = true
            repository.fetchPlaceBySlug(slug).fold(
                onSuccess = { _place.value = it },
                onFailure = { _errorMessage.value = it.message }
            )
            _isLoading.value = false
        }
    }

    /** 首次使用标签时创建位置 */
    fun createPlace(slug: String, name: String) {
        viewModelScope.launch {
            _isCreatingPlace.value = true
            repository.createPlace(slug, name).fold(
                onSuccess = { newPlace ->
                    _place.value = PlaceWithItems(
                        id = newPlace.id,
                        slug = newPlace.slug,
                        name = newPlace.name,
                        items = emptyList()
                    )
                },
                onFailure = { _errorMessage.value = it.message }
            )
            _isCreatingPlace.value = false
        }
    }

    /** 添加物品到当前位置 */
    fun addItem(name: String, quantity: String?, note: String?) {
        val placeId = _place.value?.id ?: return
        _addSuccess.value = false
        viewModelScope.launch {
            _isAdding.value = true
            repository.addItem(placeId, name, quantity, note).fold(
                onSuccess = {
                    _addSuccess.value = true
                    loadPlace(_place.value!!.slug)
                },
                onFailure = { _errorMessage.value = it.message }
            )
            _isAdding.value = false
        }
    }

    fun softDeleteItem(itemId: String) {
        viewModelScope.launch {
            repository.softDeleteItem(itemId).fold(
                onSuccess = { _place.value?.let { loadPlace(it.slug) } },
                onFailure = { _errorMessage.value = it.message }
            )
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }
}
