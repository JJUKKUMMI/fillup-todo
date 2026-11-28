package com.example.fillup.ui.common

import androidx.fragment.app.Fragment
import com.example.fillup.R
import com.google.android.material.snackbar.Snackbar

/**
 * 탭 화면용 Snackbar: 하단 탭 위에 뜨도록 anchor 를 건다.
 * (그냥 띄우면 화면 맨 아래에 붙어 하단 탭을 가린다)
 */
fun Fragment.tabSnackbar(message: CharSequence, duration: Int = Snackbar.LENGTH_SHORT): Snackbar {
    val snackbar = Snackbar.make(requireView(), message, duration)
    requireActivity().findViewById<android.view.View>(R.id.bottom_nav)
        ?.takeIf { it.isShown }
        ?.let(snackbar::setAnchorView)
    return snackbar
}
