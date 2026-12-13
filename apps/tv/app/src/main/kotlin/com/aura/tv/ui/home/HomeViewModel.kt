package com.aura.tv.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aura.tv.model.CatalogRepository
import com.aura.tv.model.HomeContent
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data object Empty : HomeUiState
    data class Ready(val content: HomeContent) : HomeUiState
}

class HomeViewModel(catalog: CatalogRepository) : ViewModel() {
    val state: StateFlow<HomeUiState> = catalog.home()
        .map { content ->
            // Rubrique vide = masquée (pas de rangée sans contenu).
            val visible = content.copy(sections = content.sections.filter { it.tiles.isNotEmpty() })
            if (visible.featured.isEmpty() && visible.sections.isEmpty()) HomeUiState.Empty else HomeUiState.Ready(visible)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState.Loading)

    companion object {
        fun factory(catalog: CatalogRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { HomeViewModel(catalog) }
        }
    }
}
