package com.example.fillup.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fillup.FillUpApp
import com.example.fillup.data.model.Goal
import com.example.fillup.data.model.GoalGroup
import com.example.fillup.data.model.GoalWithChapters
import com.example.fillup.data.repository.FillUpRepository
import com.example.fillup.utils.DateUtils
import com.example.fillup.utils.GoalColors
import com.example.fillup.utils.ProgressCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.floor

class HomeViewModel(private val repository: FillUpRepository) : ViewModel() {

    private val weekStart = DateUtils.startOfWeek()
    private val lastWeekStart = weekStart - 7 * DateUtils.DAY_MILLIS
    private val nextWeekStart = weekStart + 7 * DateUtils.DAY_MILLIS

    val uiState: StateFlow<HomeUiState> = combine(
        repository.observeGroups(),
        repository.observeActiveGoals(),
        repository.observeCompletedTimes(lastWeekStart, nextWeekStart),
    ) { groups, goals, completedTimes ->
        HomeUiState(
            weekly = buildWeekly(completedTimes),
            items = buildItems(groups, goals),
            isLoading = false,
        )
    }.flowOn(Dispatchers.Default) // 목록·통계 계산은 메인 스레드 밖에서
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun onGroupHeaderClick(header: HomeItem.GroupHeader) {
        val groupId = header.groupId ?: return
        viewModelScope.launch { repository.setGroupExpanded(groupId, !header.expanded) }
    }

    fun updateGroup(groupId: Long, name: String, color: Int) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val group = repository.getGroups().firstOrNull { it.id == groupId } ?: return@launch
            repository.updateGroup(group, name, color)
        }
    }

    /** withGoals 가 false 면 그룹만 지우고 안의 목표는 '그룹 없음' 으로 남긴다 (SET_NULL) */
    fun deleteGroup(groupId: Long, withGoals: Boolean) {
        viewModelScope.launch {
            val group = repository.getGroups().firstOrNull { it.id == groupId } ?: return@launch
            repository.deleteGroup(group, withGoals)
        }
    }

    fun archiveGoal(goalId: Long) {
        viewModelScope.launch { repository.archiveGoal(goalId) }
    }

    fun deleteGoal(goal: Goal) {
        viewModelScope.launch { repository.deleteGoal(goal) }
    }

    private fun buildItems(groups: List<GoalGroup>, goals: List<GoalWithChapters>): List<HomeItem> {
        val cards = goals.map { HomeItem.GoalCard(it.goal, ProgressCalculator.calculate(it)) }
        val cardsByGroup = cards.groupBy { it.goal.groupId }
        val knownGroupIds = groups.map { it.id }.toSet()
        val items = mutableListOf<HomeItem>()

        groups.forEach { group ->
            val groupCards = cardsByGroup[group.id].orEmpty()
            items += HomeItem.GroupHeader(
                groupId = group.id,
                name = group.name,
                color = group.color,
                percent = toPercent(ProgressCalculator.average(groupCards.map { it.progress })),
                expanded = group.isExpanded,
                goalCount = groupCards.size,
            )
            if (group.isExpanded) items += groupCards
        }

        // 그룹이 없거나(null) 사라진 그룹을 가리키는 목표
        val ungrouped = cards.filter { it.goal.groupId == null || it.goal.groupId !in knownGroupIds }
        if (ungrouped.isNotEmpty()) {
            items += HomeItem.GroupHeader(
                groupId = null,
                name = "",
                color = GoalColors.DEFAULT,
                percent = toPercent(ProgressCalculator.average(ungrouped.map { it.progress })),
                expanded = true,
            )
            items += ungrouped
        }

        if (items.isEmpty()) items += HomeItem.Empty
        return items
    }

    private fun buildWeekly(completedTimes: List<Long>): WeeklySummary {
        val perDay = IntArray(7)
        var thisWeek = 0
        var lastWeek = 0
        completedTimes.forEach { t ->
            if (t >= weekStart) {
                thisWeek++
                perDay[DateUtils.weekdayIndex(t)]++
            } else {
                lastWeek++
            }
        }
        return WeeklySummary(
            perDay = perDay.toList(),
            thisWeek = thisWeek,
            lastWeek = lastWeek,
            todayIndex = DateUtils.weekdayIndex(System.currentTimeMillis()),
        )
    }

    private fun toPercent(fraction: Float) = floor(fraction * 100f + 1e-4f).toInt().coerceIn(0, 100)

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FillUpApp
                HomeViewModel(app.repository)
            }
        }
    }
}
