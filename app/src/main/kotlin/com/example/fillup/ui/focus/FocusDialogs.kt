package com.example.fillup.ui.focus

import androidx.appcompat.app.AlertDialog
import android.content.Context
import android.view.LayoutInflater
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import com.example.fillup.R
import com.example.fillup.databinding.DialogPomodoroBinding
import com.example.fillup.databinding.DialogTimerDurationBinding
import com.example.fillup.focus.FocusState
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** 확인 버튼을 눌러도 검증에 실패하면 닫히지 않도록 하는 공통 처리 */
private fun AlertDialog.onConfirm(block: () -> Boolean): () -> Unit {
    var done = false // 하드웨어 Enter 로 두 번 불려도 한 번만 처리
    val confirm = { if (!done && block()) { done = true; dismiss() } }
    setOnShowListener { getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { confirm() } }
    window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
    return confirm
}

/** 뽀모도로 집중·휴식 시간과 반복 횟수 입력. onSave(집중 분, 휴식 분, 반복 횟수) */
fun showPomodoroDialog(
    context: Context,
    focusMinutes: Int,
    breakMinutes: Int,
    rounds: Int,
    onSave: (Int, Int, Int) -> Unit,
) {
    val b = DialogPomodoroBinding.inflate(LayoutInflater.from(context))
    b.inputFocus.setText(focusMinutes.toString())
    b.inputBreak.setText(breakMinutes.toString())
    b.inputRounds.setText(rounds.toString())

    val dialog = MaterialAlertDialogBuilder(context)
        .setTitle(R.string.focus_pomodoro_dialog_title)
        .setView(b.root)
        .setNegativeButton(R.string.action_cancel, null)
        .setPositiveButton(R.string.action_save, null)
        .create()

    fun validate(): Boolean {
        val focus = b.inputFocus.text?.toString()?.toIntOrNull()
        val rest = b.inputBreak.text?.toString()?.toIntOrNull()
        val count = b.inputRounds.text?.toString()?.toIntOrNull()
        val error = when {
            focus == null || focus !in FocusState.MIN_MINUTES..FocusState.MAX_POMODORO_MINUTES ->
                context.getString(R.string.focus_error_focus_range, FocusState.MAX_POMODORO_MINUTES)
            rest == null || rest !in FocusState.MIN_MINUTES..FocusState.MAX_BREAK_MINUTES ->
                context.getString(R.string.focus_error_break_range, FocusState.MAX_BREAK_MINUTES)
            count == null || count !in 1..FocusState.MAX_ROUNDS ->
                context.getString(R.string.focus_error_rounds_range, FocusState.MAX_ROUNDS)
            else -> null
        }
        b.error.isVisible = error != null
        b.error.text = error
        if (error == null) onSave(focus!!, rest!!, count!!)
        return error == null
    }

    val confirm = dialog.onConfirm(::validate)
    b.inputRounds.setOnEditorActionListener { _, actionId, _ ->
        if (actionId == EditorInfo.IME_ACTION_DONE) confirm()
        true
    }
    dialog.show()
    b.inputFocus.requestFocus()
}

/**
 * 타이머 시간 입력. [withName] 이면 '내 타이머' 저장/수정용으로 이름도 받는다.
 * onSave(이름(없으면 null), 총 분)
 */
fun showTimerDialog(
    context: Context,
    @StringRes title: Int,
    minutes: Int,
    withName: Boolean = false,
    name: String = "",
    onSave: (String?, Int) -> Unit,
) {
    val b = DialogTimerDurationBinding.inflate(LayoutInflater.from(context))
    b.layoutName.isVisible = withName
    b.inputName.setText(name)
    b.inputHours.setText((minutes / 60).toString())
    b.inputMinutes.setText((minutes % 60).toString())

    val dialog = MaterialAlertDialogBuilder(context)
        .setTitle(title)
        .setView(b.root)
        .setNegativeButton(R.string.action_cancel, null)
        .setPositiveButton(R.string.action_save, null)
        .create()

    fun validate(): Boolean {
        val hours = b.inputHours.text?.toString()?.toIntOrNull() ?: 0
        val mins = b.inputMinutes.text?.toString()?.toIntOrNull() ?: 0
        val total = hours * 60 + mins
        val trimmedName = b.inputName.text?.toString()?.trim().orEmpty()
        val error = when {
            withName && trimmedName.isEmpty() -> context.getString(R.string.preset_error_name)
            total !in FocusState.MIN_MINUTES..FocusState.MAX_TIMER_MINUTES ->
                context.getString(R.string.focus_error_timer_range)
            else -> null
        }
        b.error.isVisible = error != null
        b.error.text = error
        if (error == null) onSave(trimmedName.takeIf { withName }, total)
        return error == null
    }

    val confirm = dialog.onConfirm(::validate)
    b.inputMinutes.setOnEditorActionListener { _, actionId, _ ->
        if (actionId == EditorInfo.IME_ACTION_DONE) confirm()
        true
    }
    dialog.show()
    (if (withName && name.isEmpty()) b.inputName else b.inputMinutes).requestFocus()
}
