package com.example.fillup.ui.home

import android.content.Context
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Filter
import android.widget.Filterable
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.example.fillup.R
import com.example.fillup.databinding.ItemGroupOptionBinding

/**
 * 그룹 드롭다운 어댑터.
 * AutoCompleteTextView 의 기본 필터는 입력된 텍스트로 목록을 걸러서
 * (예: 화면 회전 후) 항목이 하나만 보이는 문제가 있으므로, 항상 전체 목록을 돌려주는 필터를 쓴다.
 */
class GroupOptionAdapter(private val context: Context) : BaseAdapter(), Filterable {

    private var options: List<GroupOption> = emptyList()

    fun submit(newOptions: List<GroupOption>) {
        if (newOptions == options) return
        options = newOptions
        notifyDataSetChanged()
    }

    fun labelOf(option: GroupOption): String = when (option) {
        is GroupOption.Existing -> option.group.name
        GroupOption.None -> context.getString(R.string.group_option_none)
        GroupOption.CreateNew -> context.getString(R.string.group_option_new)
    }

    /** 색 점 색상. null 이면 점을 표시하지 않음 */
    fun dotColorOf(option: GroupOption): Int? = when (option) {
        is GroupOption.Existing -> option.group.color
        GroupOption.None -> ContextCompat.getColor(context, R.color.text_muted)
        GroupOption.CreateNew -> null
    }

    override fun getCount() = options.size
    override fun getItem(position: Int): GroupOption = options[position]
    override fun getItemId(position: Int) = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val binding = convertView?.let { ItemGroupOptionBinding.bind(it) }
            ?: ItemGroupOptionBinding.inflate(LayoutInflater.from(context), parent, false)
        val option = getItem(position)
        binding.name.text = labelOf(option)
        val dotColor = dotColorOf(option)
        binding.dot.isVisible = dotColor != null
        dotColor?.let { binding.dot.backgroundTintList = ColorStateList.valueOf(it) }
        binding.name.setTextColor(
            ContextCompat.getColor(
                context,
                if (option == GroupOption.CreateNew) R.color.primary else R.color.text_primary,
            ),
        )
        return binding.root
    }

    override fun getFilter(): Filter = object : Filter() {
        override fun performFiltering(constraint: CharSequence?) = FilterResults().apply {
            values = options
            count = options.size
        }

        override fun publishResults(constraint: CharSequence?, results: FilterResults?) =
            notifyDataSetChanged()

        override fun convertResultToString(resultValue: Any?): CharSequence =
            (resultValue as? GroupOption)?.let(::labelOf).orEmpty()
    }
}
