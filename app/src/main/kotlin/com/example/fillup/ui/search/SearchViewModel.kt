package com.example.fillup.ui.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fillup.FillUpApp
import com.example.fillup.data.repository.FillUpRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class SearchUiState(
    val query: String = "",
    val results: List<SearchItem> = emptyList(),
    val isLoading: Boolean = true,
)

class SearchViewModel(
    repository: FillUpRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val query = savedState.getStateFlow(KEY_QUERY, "")

    val uiState: StateFlow<SearchUiState> = combine(
        query,
        repository.observeAllGoals(),
        repository.observeAllTodos(),
    ) { q, goals, todos ->
        SearchUiState(q, SearchModel.search(q, goals, todos), isLoading = false)
    }.flowOn(Dispatchers.Default) // 목록·통계 계산은 메인 스레드 밖에서
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    fun setQuery(text: String) {
        savedState[KEY_QUERY] = text
    }

    companion object {
        private const val KEY_QUERY = "query"

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FillUpApp
                SearchViewModel(app.repository, createSavedStateHandle())
            }
        }
    }
}
