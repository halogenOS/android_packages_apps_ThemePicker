// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package com.android.customization.picker.indication.ui.binder

import android.view.View
import androidx.annotation.IdRes
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.android.customization.picker.indication.shared.model.IndicationPosition
import com.android.customization.picker.indication.ui.viewmodel.IndicationPositionViewModel
import com.android.themepicker.R
import com.android.wallpaper.customization.ui.binder.ToggleButtonColorBinder
import com.android.wallpaper.picker.customization.ui.viewmodel.ColorUpdateViewModel
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

object IndicationPositionBinder {

    fun bind(
        view: View,
        viewModel: IndicationPositionViewModel,
        colorUpdateViewModel: ColorUpdateViewModel,
        shouldAnimateColor: () -> Boolean,
        lifecycleOwner: LifecycleOwner,
    ) {
        val group: MaterialButtonToggleGroup =
            view.requireViewById(R.id.indication_position_buttons)
        val buttons: Map<IndicationPosition, MaterialButton> =
            IndicationPosition.entries.associateWith { group.requireViewById(it.buttonId) }

        lifecycleOwner.lifecycleScope.launch {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.selectedPosition.collectLatest { selected ->
                        group.check(selected.buttonId)
                        val colorBindings =
                            buttons.map { (position, button) ->
                                button.setIconResource(
                                    if (position == selected) {
                                        com.android.wallpaper.R.drawable.ic_check_secondary_24dp
                                    } else {
                                        0
                                    }
                                )
                                ToggleButtonColorBinder.bind(
                                    button = button,
                                    isChecked = position == selected,
                                    colorUpdateViewModel = colorUpdateViewModel,
                                    shouldAnimateColor = shouldAnimateColor,
                                    lifecycleOwner = lifecycleOwner,
                                )
                            }
                        try {
                            awaitCancellation()
                        } finally {
                            colorBindings.forEach { it.destroy() }
                        }
                    }
                }
                buttons.forEach { (position, button) ->
                    button.setOnClickListener { launch { viewModel.select(position) } }
                }
            }
        }
    }

    @get:IdRes
    private val IndicationPosition.buttonId: Int
        get() =
            when (this) {
                IndicationPosition.ABOVE_UDFPS -> R.id.indication_position_above_udfps
                IndicationPosition.BELOW_UDFPS -> R.id.indication_position_below_udfps
            }
}
