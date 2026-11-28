package com.example.fillup.ui.focus

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.setFragmentResult
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.fillup.FillUpApp
import com.example.fillup.R
import com.example.fillup.data.model.TodoWithContext
import com.example.fillup.databinding.ItemFocusTodoOptionBinding
import com.example.fillup.databinding.SheetFocusPickerBinding
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.launch

/** 집중할 할 일 고르기. 결과: [RESULT_TODO_ID] (연결 안 함이면 -1) */
class FocusTodoPickerSheet : BottomSheetDialogFragment(R.layout.sheet_focus_picker) {

    private var _binding: SheetFocusPickerBinding? = null
    private val binding get() = _binding!!

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = SheetFocusPickerBinding.bind(view)
        val selectedId = requireArguments().getLong(ARG_SELECTED, NONE)
        binding.recycler.layoutManager = LinearLayoutManager(requireContext())

        val repository = (requireActivity().application as FillUpApp).repository
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                repository.observeOpenTodos().collect { todos ->
                    binding.empty.isVisible = todos.isEmpty()
                    binding.recycler.adapter = Adapter(listOf(null) + todos, selectedId)
                }
            }
        }
    }

    private fun choose(todoId: Long?) {
        setFragmentResult(REQUEST_KEY, Bundle().apply { putLong(RESULT_TODO_ID, todoId ?: NONE) })
        dismiss()
    }

    /** 첫 줄(null)은 '연결 안 함' */
    private inner class Adapter(
        private val items: List<TodoWithContext?>,
        private val selectedId: Long,
    ) : RecyclerView.Adapter<Adapter.VH>() {

        inner class VH(val b: ItemFocusTodoOptionBinding) : RecyclerView.ViewHolder(b.root)

        override fun getItemCount() = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(ItemFocusTodoOptionBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: VH, position: Int) {
            val b = holder.b
            val ctx = b.root.context
            val item = items[position]
            if (item == null) {
                b.title.setText(R.string.focus_picker_none)
                b.context.isVisible = false
                b.dot.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.border))
                b.selected.isVisible = selectedId == NONE
                b.row.setOnClickListener { choose(null) }
            } else {
                b.title.text = item.todo.title
                b.context.isVisible = true
                b.context.text = ctx.getString(R.string.today_context, item.goalTitle, item.chapterTitle)
                b.dot.backgroundTintList = ColorStateList.valueOf(item.goalColor)
                b.selected.isVisible = item.todo.id == selectedId
                b.row.setOnClickListener { choose(item.todo.id) }
            }
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        const val TAG = "FocusTodoPickerSheet"
        const val REQUEST_KEY = "focus_todo_picker"
        const val RESULT_TODO_ID = "todoId"
        const val NONE = -1L
        private const val ARG_SELECTED = "selected"

        fun newInstance(selectedTodoId: Long?) = FocusTodoPickerSheet().apply {
            arguments = Bundle().apply { putLong(ARG_SELECTED, selectedTodoId ?: NONE) }
        }
    }
}
