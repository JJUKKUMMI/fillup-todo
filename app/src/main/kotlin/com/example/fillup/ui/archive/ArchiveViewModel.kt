package com.example.fillup.ui.archive

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fillup.FillUpApp
import com.example.fillup.data.model.Goal
import com.example.fillup.data.repository.FillUpRepository
import com.example.fillup.utils.GoalProgress
import com.example.fillup.utils.ProgressCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 보관함 카드 한 장 */
data class ArchivedGoal(val goal: Goal, val progress: GoalProgress)

data class ArchiveUiState(
    val goals: List<ArchivedGoal> = emptyList(),
    val isLoading: Boolean = true,
)

class ArchiveViewModel(private val repository: FillUpRepository) : ViewModel() {

    val uiState: StateFlow<ArchiveUiState> = repository.observeArchivedGoals()
        .map { list ->
            ArchiveUiState(list.map { ArchivedGoal(it.goal, ProgressCalculator.calculate(it)) }, isLoading = false)
        }
        .flowOn(Dispatchers.Default) // 목록·통계 계산은 메인 스레드 밖에서
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ArchiveUiState())

    fun unarchive(goal: Goal) {
        viewModelScope.launch { repository.unarchiveGoal(goal.id) }
    }

    fun archive(goal: Goal) {
        viewModelScope.launch { repository.archiveGoal(goal.id) }
    }

    fun delete(goal: Goal) {
        viewModelScope.launch { repository.deleteGoal(goal) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { ArchiveViewModel((this[APPLICATION_KEY] as FillUpApp).repository) }
        }
    }
}
