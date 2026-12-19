package com.example.fillup.ui.focus

import android.Manifest
import android.animation.ValueAnimator
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.PopupMenu
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.fillup.R
import com.example.fillup.data.model.FocusMode
import com.example.fillup.data.model.TimerPreset
import com.example.fillup.databinding.FragmentFocusBinding
import com.example.fillup.focus.FocusEvent
import com.example.fillup.focus.FocusState
import com.example.fillup.focus.FocusStatus
import com.example.fillup.ui.common.showConfirmDialog
import com.example.fillup.ui.common.tabSnackbar
import com.example.fillup.utils.GoalColors
import com.example.fillup.utils.TimeFormat
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import kotlin.math.min

/** 집중 탭: 모드 선택 · 할 일 연결 · 타이머 · 오늘의 집중 */
class FocusFragment : Fragment(R.layout.fragment_focus) {

    private val viewModel: FocusViewModel by viewModels { FocusViewModel.Factory }

    private var _binding: FragmentFocusBinding? = null
    private val binding get() = _binding!!

    /** Android 13+ : 처음 시작할 때 알림 권한을 요청 (거절해도 타이머는 동작) */
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    /** 완료 화면 애니메이션을 결과마다 한 번만 */
    private var animatedResultId: Long? = null
    private var barAnimating = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentFocusBinding.bind(view)

        binding.modePomodoro.setOnClickListener { viewModel.selectMode(FocusMode.POMODORO) }
        binding.modeTimer.setOnClickListener { viewModel.selectMode(FocusMode.TIMER) }
        binding.modeStopwatch.setOnClickListener { viewModel.selectMode(FocusMode.STOPWATCH) }
        binding.btnMinus.setOnClickListener { viewModel.changeTimerMinutes(-FocusState.TIMER_STEP_MINUTES) }
        binding.btnPlus.setOnClickListener { viewModel.changeTimerMinutes(FocusState.TIMER_STEP_MINUTES) }
        binding.todoCard.setOnClickListener { openTodoPicker() }
        binding.btnPlay.setOnClickListener {
            val starting = viewModel.uiState.value.timer.status != FocusStatus.RUNNING
            viewModel.togglePlay()
            if (starting) {
                requestNotificationPermissionIfNeeded()
                offerExactAlarmIfNeeded()
            }
        }
        binding.btnReset.setOnClickListener { viewModel.reset() }
        binding.btnStop.setOnClickListener { stop() }
        binding.btnSkipBreak.setOnClickListener { viewModel.skipBreak() }
        binding.time.setOnClickListener { openTimeEditor() }

        // 집중 완료 화면
        binding.result.resultBtnCompleteTodo.setOnClickListener {
            val result = viewModel.uiState.value.result ?: return@setOnClickListener
            val todo = result.todo
            if (todo != null && !todo.todo.isCompleted) {
                viewModel.completeTodoAndDismiss()
                tabSnackbar(getString(R.string.focus_todo_completed, todo.todo.title)).show()
            } else {
                viewModel.dismissResult() // 연결한 할 일이 없거나 이미 끝낸 경우 '확인'
            }
        }
        binding.result.resultBtnRecordOnly.setOnClickListener { viewModel.dismissResult() }
        binding.result.resultBtnBreak.setOnClickListener { viewModel.startBreak() }

        childFragmentManager.setFragmentResultListener(
            FocusTodoPickerSheet.REQUEST_KEY, viewLifecycleOwner,
        ) { _, result ->
            val id = result.getLong(FocusTodoPickerSheet.RESULT_TODO_ID)
            viewModel.selectTodo(id.takeIf { it != FocusTodoPickerSheet.NONE })
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.uiState.collect(::render) }
                // TODO(Phase 2-8): 집중 완료 화면으로 교체
                launch { viewModel.events.collect(::onTimerEvent) }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.refreshToday()
        viewModel.setScreenVisible(!isHidden)
    }

    override fun onStop() {
        viewModel.setScreenVisible(false)
        super.onStop()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        viewModel.setScreenVisible(!hidden && isResumed)
        if (!hidden) viewModel.refreshToday()
    }

    private fun render(state: FocusUiState) {
        // 방금 끝난 세션이 있으면 타이머 대신 '집중 완료' 화면
        val result = state.result
        binding.result.root.isVisible = result != null
        binding.timerContent.isVisible = result == null
        binding.subtitle.setText(if (result != null) R.string.focus_subtitle_done else R.string.focus_subtitle)
        if (result != null) {
            renderResult(result, state.timer)
            return
        }

        val ctx = requireContext()
        val timer = state.timer
        val idle = timer.status == FocusStatus.IDLE
        val planned = timer.plannedMs

        // 모드 세그먼트 (진행 중에는 바꿀 수 없음)
        listOf(
            binding.modePomodoro to FocusMode.POMODORO,
            binding.modeTimer to FocusMode.TIMER,
            binding.modeStopwatch to FocusMode.STOPWATCH,
        ).forEach { (view: TextView, mode) ->
            val selected = timer.mode == mode
            view.background = if (selected) ContextCompat.getDrawable(ctx, R.drawable.bg_segment_selected) else null
            view.setTextColor(ContextCompat.getColor(ctx, if (selected) R.color.primary else R.color.text_muted))
            view.isEnabled = idle || selected
            view.alpha = if (idle || selected) 1f else 0.4f
            view.isSelected = selected
        }

        // 연결된 할 일
        val todo = state.todo
        if (todo != null) {
            binding.todoDot.isVisible = true
            binding.todoDot.backgroundTintList = ColorStateList.valueOf(todo.goalColor)
            binding.todoContext.text = getString(R.string.today_context, todo.goalTitle, todo.chapterTitle)
            binding.todoTitle.text = todo.todo.title
            binding.todoTitle.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
        } else {
            binding.todoDot.isVisible = false
            binding.todoContext.text = getString(R.string.focus_pick_todo_hint)
            binding.todoTitle.text = getString(R.string.focus_pick_todo)
            binding.todoTitle.setTextColor(ContextCompat.getColor(ctx, R.color.text_muted))
        }

        // 내 타이머 칩 (타이머 모드에서만)
        renderPresets(state, idle)

        // 휴식 중에는 틸 색으로 구분
        val accent = ContextCompat.getColor(ctx, if (timer.isBreak) R.color.goal_teal else R.color.primary)
        val accentSoft = ContextCompat.getColor(ctx, if (timer.isBreak) R.color.goal_teal else R.color.primary_soft)
        val cycling = timer.mode == FocusMode.POMODORO && timer.rounds > 1
        binding.sessionBadge.text = when {
            timer.isBreak && timer.round < timer.rounds ->
                getString(R.string.focus_round_break_badge, timer.round + 1, timer.rounds)
            timer.isBreak -> getString(R.string.focus_break_badge)
            timer.mode == FocusMode.TIMER && timer.presetName != null -> timer.presetName
            cycling && !idle -> getString(R.string.focus_round_badge, timer.round, timer.rounds)
            else -> getString(R.string.focus_session, state.sessionNumber)
        }
        binding.btnSkipBreak.isVisible = timer.isBreak && !idle
        binding.sessionBadge.setTextColor(accent)
        binding.sessionBadge.backgroundTintList =
            ColorStateList.valueOf(if (timer.isBreak) GoalColors.tint(accentSoft) else accentSoft)
        binding.btnPlay.backgroundTintList = ColorStateList.valueOf(accent)

        // 시간 (대기 중 + 목표 시간이 있는 모드면 눌러서 직접 입력)
        val editable = idle && timer.mode != FocusMode.STOPWATCH
        binding.time.isClickable = editable
        binding.time.contentDescription = if (editable) getString(R.string.focus_edit_time) else null
        binding.editHint.isVisible = editable
        val showStepper = idle && timer.mode == FocusMode.TIMER
        binding.btnMinus.visibility = if (showStepper) View.VISIBLE else View.GONE
        binding.btnPlus.visibility = if (showStepper) View.VISIBLE else View.GONE
        binding.time.text = when {
            planned == null -> TimeFormat.clock(state.elapsedMs)
            else -> TimeFormat.clock(state.remainingMs ?: planned, roundUp = true)
        }
        binding.timeCaption.text = when {
            planned == null && idle -> getString(R.string.focus_caption_ready_stopwatch)
            planned == null -> getString(R.string.focus_caption_stopwatch, TimeFormat.korean(state.elapsedMs))
            idle && timer.mode == FocusMode.POMODORO -> getString(
                R.string.focus_caption_ready_pomodoro,
                TimeFormat.korean(timer.pomodoroMinutes * FocusState.MINUTE),
                TimeFormat.korean(timer.breakMinutes * FocusState.MINUTE),
                timer.rounds,
            )
            idle -> getString(R.string.focus_caption_ready, TimeFormat.korean(planned))
            timer.isBreak -> getString(R.string.focus_caption_break, TimeFormat.korean(planned), TimeFormat.korean(state.elapsedMs))
            else -> getString(R.string.focus_caption_planned, TimeFormat.korean(planned), TimeFormat.korean(state.elapsedMs))
        }

        // 칸 바: 1분 = 1칸 (최대 30칸). 스톱워치는 1시간을 12칸(5분)으로 반복
        if (planned != null) {
            val minutes = (planned / FocusState.MINUTE).toInt()
            binding.tickBar.setProgress(min(minutes, MAX_CELLS), state.elapsedMs.toFloat() / planned, accent)
            binding.barEnd.text = TimeFormat.korean(planned)
        } else {
            val hour = 60 * FocusState.MINUTE
            binding.tickBar.setProgress(12, (state.elapsedMs % hour).toFloat() / hour, accent)
            binding.barEnd.text = getString(R.string.focus_bar_minutes, 60)
        }

        // 조작 버튼
        val running = timer.status == FocusStatus.RUNNING
        binding.btnPlay.setImageResource(if (running) R.drawable.ic_pause else R.drawable.ic_play)
        binding.btnPlay.contentDescription = getString(
            when (timer.status) {
                FocusStatus.RUNNING -> R.string.focus_pause
                FocusStatus.PAUSED -> R.string.focus_resume
                FocusStatus.IDLE -> R.string.focus_start
            },
        )
        listOf(binding.btnReset, binding.btnStop).forEach {
            it.isEnabled = !idle
            it.alpha = if (idle) 0.4f else 1f
        }

        // 오늘의 집중
        binding.todayTotal.text = TimeFormat.short(state.todayTotalMs)
        binding.todaySessions.text = getString(R.string.focus_sessions_count, state.todayCompleted)
    }

    private fun renderPresets(state: FocusUiState, idle: Boolean) {
        val timer = state.timer
        val show = timer.mode == FocusMode.TIMER
        binding.presetScroll.isVisible = show
        if (!show) return

        // 목록이 바뀌었을 때만 칩을 다시 만든다 (0.25초마다 render 되므로)
        val key = state.presets to timer.presetName
        if (binding.presetGroup.tag != key) {
            binding.presetGroup.tag = key
            binding.presetGroup.removeAllViews()
            state.presets.forEach { preset ->
                binding.presetGroup.addView(
                    Chip(requireContext(), null, R.attr.focusPresetChipStyle).apply {
                        text = getString(R.string.preset_chip, preset.name, TimeFormat.korean(preset.minutes * FocusState.MINUTE))
                        isCheckable = true
                        isChecked = preset.name == timer.presetName && preset.minutes == timer.timerMinutes
                        setOnClickListener { viewModel.loadPreset(preset) }
                        setOnLongClickListener { showPresetMenu(it, preset); true }
                    },
                )
            }
            binding.presetGroup.addView(
                Chip(requireContext(), null, R.attr.focusPresetChipStyle).apply {
                    text = getString(R.string.preset_add)
                    contentDescription = getString(R.string.preset_add_description)
                    setTextColor(ContextCompat.getColor(context, R.color.primary))
                    setOnClickListener { openSavePreset() }
                },
            )
        }
        // 진행 중에는 다른 타이머로 바꾸거나 저장할 수 없다
        for (i in 0 until binding.presetGroup.childCount) {
            binding.presetGroup.getChildAt(i).apply {
                isEnabled = idle
                alpha = if (idle) 1f else 0.4f
            }
        }
    }

    private fun openTimeEditor() {
        val timer = viewModel.uiState.value.timer
        if (timer.status != FocusStatus.IDLE) return
        when (timer.mode) {
            FocusMode.POMODORO -> showPomodoroDialog(
                requireContext(), timer.pomodoroMinutes, timer.breakMinutes, timer.rounds,
            ) { focus, rest, rounds -> viewModel.setPomodoro(focus, rest, rounds) }
            FocusMode.TIMER -> showTimerDialog(requireContext(), R.string.focus_timer_dialog_title, timer.timerMinutes) { _, minutes ->
                viewModel.setTimerMinutes(minutes)
            }
            FocusMode.STOPWATCH -> Unit
        }
    }

    private fun openSavePreset() {
        val minutes = viewModel.uiState.value.timer.timerMinutes
        showTimerDialog(requireContext(), R.string.preset_save_title, minutes, withName = true) { name, total ->
            viewModel.savePreset(name.orEmpty(), total)
            tabSnackbar(getString(R.string.preset_saved, name)).show()
        }
    }

    private fun showPresetMenu(anchor: View, preset: TimerPreset) {
        PopupMenu(requireContext(), anchor).apply {
            menu.add(0, MENU_EDIT, 0, R.string.preset_edit)
            menu.add(0, MENU_DELETE, 1, R.string.action_delete)
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    MENU_EDIT -> showTimerDialog(
                        requireContext(), R.string.preset_edit_title, preset.minutes,
                        withName = true, name = preset.name,
                    ) { name, total -> viewModel.updatePreset(preset, name.orEmpty(), total) }
                    MENU_DELETE -> showConfirmDialog(
                        requireContext(),
                        getString(R.string.preset_delete_title),
                        getString(R.string.preset_delete_message, preset.name),
                    ) { viewModel.deletePreset(preset) }
                }
                true
            }
        }.show()
    }

    private fun renderResult(result: FocusResult, timer: FocusState) {
        val r = binding.result
        val ctx = requireContext()
        val session = result.session
        val todo = result.todo

        r.resultDuration.text = TimeFormat.clock(session.durationMs)
        r.resultLabel.isVisible = session.label != null
        r.resultLabel.text = session.label

        when {
            todo == null -> {
                r.resultTodoTitle.text = getString(R.string.focus_result_no_todo)
                r.resultTodoTitle.setTextColor(ContextCompat.getColor(ctx, R.color.text_muted))
                r.resultCaption.setText(R.string.focus_result_caption)
                r.resultBtnCompleteTodo.setText(R.string.focus_result_ok)
                r.resultBtnRecordOnly.isVisible = false
            }
            todo.todo.isCompleted -> {
                r.resultTodoTitle.text = todo.todo.title
                r.resultTodoTitle.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
                r.resultCaption.setText(R.string.focus_result_caption_done)
                r.resultBtnCompleteTodo.setText(R.string.focus_result_ok)
                r.resultBtnRecordOnly.isVisible = false
            }
            else -> {
                r.resultTodoTitle.text = todo.todo.title
                r.resultTodoTitle.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
                r.resultCaption.setText(R.string.focus_result_caption_goal)
                r.resultBtnCompleteTodo.setText(R.string.focus_result_complete_todo)
                r.resultBtnRecordOnly.isVisible = true
            }
        }

        // 뽀모도로였다면 휴식 제안
        r.resultBreakCard.isVisible = session.mode == FocusMode.POMODORO
        r.resultBreakCaption.text = getString(R.string.focus_result_break_caption, timer.breakMinutes)
        r.resultBtnBreak.text = getString(R.string.focus_start_break, timer.breakMinutes)

        // 칸 바는 꽉 채운 상태. 새 결과가 처음 보일 때만 채워지는 애니메이션
        val cells = min((session.durationMs / FocusState.MINUTE).toInt().coerceAtLeast(1), MAX_CELLS)
        if (animatedResultId != session.id) {
            animatedResultId = session.id
            r.resultCheckCircle.scaleX = 0f
            r.resultCheckCircle.scaleY = 0f
            r.resultCheckCircle.animate().scaleX(1f).scaleY(1f).setDuration(420)
                .setInterpolator(OvershootInterpolator(2.5f)).start()
            barAnimating = true
            r.resultTickBar.setProgress(cells, 0f)
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 700
                startDelay = 150
                interpolator = DecelerateInterpolator()
                addUpdateListener { _binding?.result?.resultTickBar?.setProgress(cells, it.animatedValue as Float) }
                doOnEnd { barAnimating = false }
            }.start()
        } else if (!barAnimating) {
            r.resultTickBar.setProgress(cells, 1f) // 0.25초마다 다시 그려도 애니메이션을 덮어쓰지 않게
        }
    }

    private fun onTimerEvent(event: FocusEvent) {
        when (event) {
            // 완료 화면은 상태(pendingSessionId)로 그려지므로 여기서는 맨 위로만 올린다
            is FocusEvent.FocusFinished -> {
                binding.root.smoothScrollTo(0, 0)
                if (event.breakStarted) {
                    val timer = viewModel.uiState.value.timer
                    tabSnackbar(
                        getString(R.string.focus_round_done_message, timer.round, timer.rounds, timer.breakMinutes),
                        Snackbar.LENGTH_LONG,
                    ).show()
                }
            }
            is FocusEvent.BreakFinished -> {
                val message = event.nextRound?.let { getString(R.string.focus_next_round_message, it, event.rounds) }
                    ?: getString(R.string.focus_break_finished_message)
                tabSnackbar(message, Snackbar.LENGTH_LONG).show()
            }
        }
    }

    private fun stop() {
        val state = viewModel.uiState.value
        val elapsed = state.elapsedMs
        viewModel.stop()
        if (state.timer.isBreak) return // 휴식은 기록하지 않으므로 알릴 것도 없다
        val message = if (elapsed >= FocusState.MIN_RECORD_MS) {
            getString(R.string.focus_stopped_message, TimeFormat.korean(elapsed))
        } else {
            getString(R.string.focus_too_short)
        }
        tabSnackbar(message).show()
    }

    private fun openTodoPicker() {
        if (childFragmentManager.findFragmentByTag(FocusTodoPickerSheet.TAG) != null) return
        FocusTodoPickerSheet.newInstance(viewModel.uiState.value.timer.todoId)
            .show(childFragmentManager, FocusTodoPickerSheet.TAG)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    /**
     * Android 12+ 에서 '정확한 알람' 이 허용되지 않으면 앱 밖에서의 종료 알림이 최대 수십 분 늦을 수 있다.
     * 목표 시간이 있는 모드로 처음 시작할 때 한 번만 이유를 설명하고 설정으로 안내한다.
     */
    private fun offerExactAlarmIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        if (viewModel.uiState.value.timer.plannedMs == null) return
        val alarmManager = requireContext().getSystemService(AlarmManager::class.java) ?: return
        if (alarmManager.canScheduleExactAlarms()) return
        val prefs = requireContext().getSharedPreferences(PREFS_UI, android.content.Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_EXACT_ASKED, false)) return
        prefs.edit { putBoolean(KEY_EXACT_ASKED, true) }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.focus_exact_alarm_title)
            .setMessage(R.string.focus_exact_alarm_message)
            .setNegativeButton(R.string.focus_exact_alarm_later, null)
            .setPositiveButton(R.string.focus_exact_alarm_allow) { _, _ ->
                startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${requireContext().packageName}".toUri()),
                )
            }
            .show()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    private companion object {
        const val MAX_CELLS = 30
        const val MENU_EDIT = 1
        const val MENU_DELETE = 2
        const val PREFS_UI = "focus_ui"
        const val KEY_EXACT_ASKED = "exact_alarm_asked"
    }
}
