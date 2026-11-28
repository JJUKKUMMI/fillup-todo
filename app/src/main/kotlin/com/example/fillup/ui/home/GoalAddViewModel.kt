package com.example.fillup.ui.home

import androidx.annotation.ColorInt
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fillup.FillUpApp
import com.example.fillup.data.model.GoalGroup
import com.example.fillup.data.repository.FillUpRepository
import com.example.fillup.data.repository.GroupChoice
import com.example.fillup.utils.GoalColors
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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
)

class GoalAddViewModel(private val repository: FillUpRepository) : ViewModel() {

    /** null = 사용자가 아직 고르지 않음 → 첫 번째 그룹(없으면 '그룹 없음')을 기본값으로 */
    private val chosenOption = MutableStateFlow<GroupOption?>(null)
    private val color = MutableStateFlow<Int?>(null)

    val uiState: StateFlow<GoalAddUiState> = combine(
        repository.observeGroups(), chosenOption, color,
    ) { groups, chosen, color ->
        val options = groups.map { GroupOption.Existing(it) } + GroupOption.None + GroupOption.CreateNew
        // 그룹은 id 로 비교 (접힘 상태 등 다른 필드가 바뀌어도 선택 유지, 삭제된 그룹이면 기본값으로)
        val selected = when (chosen) {
            is GroupOption.Existing -> options.firstOrNull {
                it is GroupOption.Existing && it.group.id == chosen.group.id
            }
            else -> chosen
        } ?: options.first()
        GoalAddUiState(options, selected, color)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, GoalAddUiState())

    init {
        viewModelScope.launch {
            if (color.value == null) color.value = repository.suggestGoalColor(GoalColors.palette)
        }
    }

    fun selectColor(@ColorInt value: Int) {
        color.value = value
    }

    fun selectGroup(option: GroupOption) {
        chosenOption.value = option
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
            repository.createGoal(
                title = title,
                color = goalColor,
                group = group,
                label = label.uppercase(),
                firstChapterTitle = firstChapter,
            )
        }
        return null
    }

    enum class SaveError { EMPTY_TITLE, EMPTY_GROUP_NAME }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                GoalAddViewModel((this[APPLICATION_KEY] as FillUpApp).repository)
            }
        }
    }
}
