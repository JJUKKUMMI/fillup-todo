package com.example.fillup.ui.common

import androidx.annotation.StringRes

/**
 * 화면이 닫힌 뒤에도 보여야 하는 알림 (예: 목표를 보관하고 상세 화면을 닫은 뒤 '되돌리기').
 * MainActivity 가 구현하고, 그때 보이는 화면 위(하단 탭 바로 위)에 Snackbar 로 띄운다.
 */
interface AppMessenger {
    fun showAppMessage(message: String, @StringRes actionLabel: Int? = null, action: (() -> Unit)? = null)
}
