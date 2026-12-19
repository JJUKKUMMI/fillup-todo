package com.example.fillup.ui.home

import androidx.annotation.ColorInt
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fillup.FillUpApp
import com.example.fillup.data.model.Goal
import com.example.fillup.data.model.GoalGroup
import com.example.fillup.data.repository.FillUpRepository
import com.example.fillup.data.repository.GroupChoice
import com.example.fillup.utils.GoalColors
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 그룹 드롭다운의 한 항목 */
sealed interface GroupOption {
    data class Existing(val group: GoalGroup) : GroupOption
    data object None : GroupOption
    data object CreateNew : GroupOption
}

data class GoalAddUiState(
    val options: List<GroupOption> = emptyList(),
    val selectedOption: GroupOption? = null,
    @param:ColorInt val color: Int? = null,
    val dueDate: Long? = null,
    /** 수정 중인 목표 (새 목표면 null). 불러오기 전에는 null */
    val editing: Goal? = null,
)

/** 목표 추가 + 목표 수정 (goalId 인자가 있으면 수정) */
class GoalAddViewModel(
    private val repository: FillUpRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val editGoalId: Long? = savedStateHandle.get<Long>(GoalAddBottomSheet.ARG_GOAL_ID)?.takeIf { it > 0 }
    val isEditing: Boolean get() = editGoalId != null

    /** null = 사용자가 아직 고르지 않음 → 첫 번째 그룹(없으면 '그룹 없음')을 기본값으로 */
    private val chosenOption = MutableStateFlow<GroupOption?>(null)
    private val color = MutableStateFlow<Int?>(null)
    private val dueDate = MutableStateFlow<Long?>(null)
    private val editing = MutableStateFlow<Goal?>(null)

    val uiState: StateFlow<GoalAddUiState> = combine(
        repository.observeGroups(), chosenOption, color, dueDate, editing,
    ) { groups, chosen, color, due, goal ->
        val options = groups.map { GroupOption.Existing(it) } + GroupOption.None + GroupOption.CreateNew
        // 그룹은 id 로 비교 (접힘 상태 등 다른 필드가 바뀌어도 선택 유지, 삭제된 그룹이면 기본값으로)
        val selected = when (chosen) {
            is GroupOption.Existing -> options.firstOrNull {
                it is GroupOption.Existing && it.group.id == chosen.group.id
            }
            else -> chosen
        } ?: options.first()
        GoalAddUiState(options, selected, color, due, goal)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, GoalAddUiState())

    init {
        viewModelScope.launch {
            val id = editGoalId
            if (id == null) {
                if (color.value == null) color.value = repository.suggestGoalColor(GoalColors.palette)
                return@launch
            }
            // 수정: 지금 값으로 채운다
            val goal = repository.observeGoal(id).first()?.goal ?: return@launch
            if (color.value == null) color.value = goal.color
            if (chosenOption.value == null) {
                chosenOption.value = goal.groupId
                    ?.let { gid -> repository.getGroups().firstOrNull { it.id == gid } }
                    ?.let { GroupOption.Existing(it) }
                    ?: GroupOption.None
            }
            dueDate.value = goal.dueDate
            editing.value = goal
        }
    }

    fun selectColor(@ColorInt value: Int) {
        color.value = value
    }

    fun selectGroup(option: GroupOption) {
        chosenOption.value = option
    }

    fun setDueDate(date: Long?) {
        dueDate.value = date
    }

    /**
     * 입력값을 검증하고 저장한다. 시트가 닫히는 도중에도 저장이 끝나도록 NonCancellable 로 실행.
     * @return 실패 사유. 성공이면 null
     */
    suspend fun save(
        title: String,
        newGroupName: String,
        label: String,
        firstChapter: String,
    ): SaveError? {
        val state = uiState.value
        if (title.isBlank()) return SaveError.EMPTY_TITLE
        val group = when (val option = state.selectedOption) {
            is GroupOption.Existing -> GroupChoice.Existing(option.group.id)
            GroupOption.CreateNew -> {
                if (newGroupName.isBlank()) return SaveError.EMPTY_GROUP_NAME
                GroupChoice.New(newGroupName)
            }
            GroupOption.None, null -> GroupChoice.None
        }
        val goalColor = state.color ?: GoalColors.palette.first()
        withContext(NonCancellable) {
            val goal = state.editing
            if (goal != null) {
                repository.updateGoalDetails(goal, title, goalColor, group, label.uppercase(), state.dueDate)
            } else {
                val id = repository.createGoal(
                    title = title,
                    color = goalColor,
                    group = group,
                    label = label.uppercase(),
                    firstChapterTitle = firstChapter,
                )
                state.dueDate?.let { due ->
                    repository.observeGoal(id).first()?.goal?.let { repository.updateGoal(it.copy(dueDate = due)) }
                }
            }
        }
        return null
    }

    enum class SaveError { EMPTY_TITLE, EMPTY_GROUP_NAME }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                GoalAddViewModel((this[APPLICATION_KEY] as FillUpApp).repository, createSavedStateHandle())
            }
        }
    }
}
