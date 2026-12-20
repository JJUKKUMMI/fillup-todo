package com.example.fillup.ui.common

import android.content.Context
import android.view.LayoutInflater
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import androidx.annotation.StringRes
import com.example.fillup.R
import com.example.fillup.databinding.DialogTextInputBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** 한 줄 텍스트를 입력받는 다이얼로그 (챕터 추가·이름 변경 등). 빈 값이면 확인 버튼이 동작하지 않는다. */
fun showTextInputDialog(
    context: Context,
    @StringRes title: Int,
    @StringRes positive: Int,
    initial: String = "",
    @StringRes hint: Int? = null,
    /** true 면 빈 값도 확인 가능 (예: 라벨 지우기) */
    allowEmpty: Boolean = false,
    maxLength: Int? = null,
    onConfirm: (String) -> Unit,
) {
    val binding = DialogTextInputBinding.inflate(LayoutInflater.from(context))
    maxLength?.let { binding.input.filters = arrayOf(android.text.InputFilter.LengthFilter(it)) }
    binding.input.setText(initial)
    binding.input.setSelection(initial.length)
    hint?.let { binding.input.setHint(it) }

    val dialog = MaterialAlertDialogBuilder(context)
        .setTitle(title)
        .setView(binding.root)
        .setNegativeButton(R.string.action_cancel, null)
        .setPositiveButton(positive, null) // 자동으로 닫히지 않게 리스너는 아래에서 지정
        .create()

    // 하드웨어 Enter 는 완료 콜백을 두 번 부를 수 있어 한 번만 처리되게 막는다
    var confirmed = false
    fun confirm() {
        val text = binding.input.text?.toString()?.trim().orEmpty()
        if ((text.isEmpty() && !allowEmpty) || confirmed) return
        confirmed = true
        onConfirm(text)
        dialog.dismiss()
    }

    dialog.setOnShowListener {
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener { confirm() }
    }
    binding.input.setOnEditorActionListener { _, actionId, _ ->
        if (actionId == EditorInfo.IME_ACTION_DONE) confirm()
        true
    }
    dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
    dialog.show()
    binding.input.requestFocus()
}

/** 삭제 확인 다이얼로그 */
fun showConfirmDialog(
    context: Context,
    title: CharSequence,
    message: CharSequence,
    @StringRes positive: Int = R.string.action_delete,
    onConfirm: () -> Unit,
) {
    MaterialAlertDialogBuilder(context)
        .setTitle(title)
        .setMessage(message)
        .setNegativeButton(R.string.action_cancel, null)
        .setPositiveButton(positive) { _, _ -> onConfirm() }
        .show()
}
