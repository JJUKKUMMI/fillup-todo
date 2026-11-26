package com.example.fillup.ui.common

import android.os.Bundle
import android.view.View
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.fragment.app.Fragment
import com.example.fillup.R
import com.example.fillup.databinding.FragmentPlaceholderBinding

/** Phase 2/3 에서 구현할 탭(오늘·집중·캘린더·통계)의 임시 화면 */
class PlaceholderFragment : Fragment(R.layout.fragment_placeholder) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentPlaceholderBinding.bind(view)
        val args = requireArguments()
        binding.title.setText(args.getInt(ARG_TITLE))
        binding.icon.setImageResource(args.getInt(ARG_ICON))
    }

    companion object {
        private const val ARG_TITLE = "title"
        private const val ARG_ICON = "icon"

        fun newInstance(@StringRes title: Int, @DrawableRes icon: Int) = PlaceholderFragment().apply {
            arguments = Bundle().apply {
                putInt(ARG_TITLE, title)
                putInt(ARG_ICON, icon)
            }
        }
    }
}
