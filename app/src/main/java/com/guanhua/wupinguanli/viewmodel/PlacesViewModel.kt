package com.guanhua.wupinguanli.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guanhua.wupinguanli.data.AppRepository
import com.guanhua.wupinguanli.data.PlaceWithItems
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PlacesViewModel(
    private val repository: AppRepository
) : ViewModel() {

    private val _places = MutableStateFlow<List<PlaceWithItems>>(emptyList())
    val places: StateFlow<List<PlaceWithItems>> = _places.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    fun loadPlaces() {
        viewModelScope.launch {
            _isLoading.value = true
            repository.fetchPlaces().fold(
                onSuccess = { _places.value = it },
                onFailure = { _errorMessage.value = it.message }
            )
            _isLoading.value = false
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun softDeletePlace(placeId: String) {
        viewModelScope.launch {
            repository.softDeletePlace(placeId).fold(
                onSuccess = { loadPlaces() },
                onFailure = { _errorMessage.value = it.message }
            )
        }
    }
}
