package com.example.fillup.utils

import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.core.content.getSystemService

/** 이 View 에 포커스를 주고 키보드를 연다 (View 가 붙은 뒤 실행되도록 post) */
fun View.showKeyboard() {
    requestFocus()
    post { context.getSystemService<InputMethodManager>()?.showSoftInput(this, 0) }
}

fun View.hideKeyboard() {
    context.getSystemService<InputMethodManager>()?.hideSoftInputFromWindow(windowToken, 0)
}
