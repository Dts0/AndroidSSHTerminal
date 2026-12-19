package com.sshtool.ui.settings

import android.os.Bundle
import android.view.DragEvent
import android.view.View
import android.widget.Toast
import androidx.activity.addCallback
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.sshtool.R
import com.sshtool.databinding.FragmentExtraKeyLayoutBinding
import com.sshtool.databinding.ItemExtraKeyGroupBinding
import com.sshtool.ui.terminal.ExtraKey
import com.sshtool.ui.terminal.ExtraKeyLayout
import com.sshtool.ui.terminal.ExtraKeyPreferences
import com.sshtool.ui.terminal.ExtraKeys

class ExtraKeyLayoutFragment : Fragment(R.layout.fragment_extra_key_layout) {
    private var _binding: FragmentExtraKeyLayoutBinding? = null
    private val binding get() = _binding!!
    private lateinit var saved: ExtraKeyLayout
    private lateinit var draft: ExtraKeyLayout
    private var selected = -1
    private var dialog: AlertDialog? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentExtraKeyLayoutBinding.bind(view)
        val preferences = ExtraKeyPreferences(requireContext())
        saved = preferences.load()
        draft = savedInstanceState?.getString(STATE_DRAFT)?.let { ExtraKeyLayout.decode(it) } ?: saved
        selected = savedInstanceState?.getInt(STATE_SELECTED, -1) ?: -1
        binding.toolbar.setNavigationOnClickListener { leaveEditor() }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner) { leaveEditor() }
        binding.save.setOnClickListener {
            preferences.save(draft)
            findNavController().navigateUp()
        }
        binding.reset.setOnClickListener {
            confirm(R.string.keys_reset_confirm, R.string.keys_reset) {
                draft = ExtraKeyLayout.DEFAULT
                selected = -1
                renderPreview()
            }
        }
        ExtraKeys.groups.forEach { (title, keys) ->
            val group = ItemExtraKeyGroupBinding.inflate(layoutInflater, binding.catalog, true)
            group.title.setText(title)
            keys.forEach { key ->
                val chip = Chip(requireContext())
                chip.text = key.label(requireContext())
                chip.contentDescription = key.description(requireContext())
                chip.setOnClickListener { replaceSelected(key) }
                group.options.addView(chip)
            }
        }
        renderPreview()
    }

    private fun replaceSelected(key: ExtraKey) {
        if (selected !in draft.keys.indices) {
            Toast.makeText(requireContext(), R.string.keys_select_first, Toast.LENGTH_SHORT).show()
            return
        }
        draft = draft.replace(selected, key)
        renderPreview()
    }

    private class DragSlot(val index: Int)

    private fun renderPreview() {
        binding.preview.render(draft, preview = true) { index, button, _ ->
            button.isSelected = index == selected
            button.setOnClickListener {
                selected = index
                renderPreview()
            }
            button.setOnLongClickListener {
                it.startDragAndDrop(null, View.DragShadowBuilder(it), DragSlot(index), 0)
            }
            button.setOnDragListener { target, event ->
                val source = event.localState as? DragSlot ?: return@setOnDragListener false
                when (event.action) {
                    DragEvent.ACTION_DRAG_ENTERED -> target.isPressed = true
                    DragEvent.ACTION_DRAG_EXITED, DragEvent.ACTION_DRAG_ENDED -> target.isPressed = false
                    DragEvent.ACTION_DROP -> {
                        draft = draft.swap(source.index, index)
                        selected = index
                        renderPreview()
                    }
                }
                true
            }
        }
    }

    private fun leaveEditor() {
        if (draft.keys == saved.keys) findNavController().navigateUp()
        else confirm(R.string.keys_discard_confirm, R.string.keys_discard) {
            findNavController().navigateUp()
        }
    }

    private fun confirm(message: Int, action: Int, onConfirm: () -> Unit) {
        if (dialog != null) return
        dialog = MaterialAlertDialogBuilder(requireContext())
            .setMessage(message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(action) { _, _ -> onConfirm() }
            .setOnDismissListener { dialog = null }
            .show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_DRAFT, draft.encode())
        outState.putInt(STATE_SELECTED, selected)
    }

    override fun onDestroyView() {
        dialog?.dismiss()
        dialog = null
        _binding = null
        super.onDestroyView()
    }

    private companion object {
        const val STATE_DRAFT = "draft"
        const val STATE_SELECTED = "selected"
    }
}
