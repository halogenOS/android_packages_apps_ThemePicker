// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package com.android.customization.picker.mode.ui.binder

import android.view.View
import android.widget.TextView
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.android.customization.picker.mode.ui.viewmodel.DarkModeViewModel
import com.android.settingslib.thememode.R as ThemeModeR
import com.android.settingslib.thememode.ui.ThemeModeButtons
import com.android.settingslib.thememode.ui.messageId
import com.android.themepicker.R
import com.android.wallpaper.customization.ui.binder.ToggleButtonColorBinder
import com.android.wallpaper.picker.customization.ui.binder.ColorUpdateBinder
import com.android.wallpaper.picker.customization.ui.viewmodel.ColorUpdateViewModel
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.progressindicator.CircularProgressIndicator
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

object ThemeModeBinder {

    fun bind(
        view: View,
        viewModel: DarkModeViewModel,
        colorUpdateViewModel: ColorUpdateViewModel,
        shouldAnimateColor: () -> Boolean,
        lifecycleOwner: LifecycleOwner,
    ) {
        val group: MaterialButtonToggleGroup =
            view.requireViewById(ThemeModeR.id.theme_mode_buttons)
        val themeModeButtons = ThemeModeButtons(group)
        val progress: CircularProgressIndicator = view.requireViewById(R.id.theme_mode_progress)
        val failure: TextView = view.requireViewById(R.id.option_entry_description)

        ColorUpdateBinder.bind(
            setColor = { color -> progress.setIndicatorColor(color) },
            color = colorUpdateViewModel.colorPrimary,
            shouldAnimate = shouldAnimateColor,
            lifecycleOwner = lifecycleOwner,
        )

        lifecycleOwner.lifecycleScope.launch {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    combine(viewModel.isEnabled, viewModel.isApplying) { isEnabled, isApplying ->
                            isEnabled && !isApplying
                        }
                        .collect { canApply -> themeModeButtons.setEnabled(canApply) }
                }
                launch { viewModel.isApplying.collect { progress.isInvisible = !it } }
                launch {
                    viewModel.themeModeFailure.collect { themeModeFailure ->
                        failure.isVisible = themeModeFailure != null
                        failure.text =
                            themeModeFailure?.let { view.context.getString(it.messageId) }
                    }
                }
                launch {
                    viewModel.themeModeState.collectLatest { themeModeState ->
                        themeModeButtons.show(
                            themeModeState,
                            checkIconId = com.android.wallpaper.R.drawable.ic_check_secondary_24dp,
                        )
                        val colorBindings =
                            themeModeButtons.buttons.map { (mode, button) ->
                                ToggleButtonColorBinder.bind(
                                    button = button,
                                    isChecked = mode == themeModeState.selected,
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
                themeModeButtons.setOnThemeModeClickListener { mode ->
                    launch { viewModel.applyThemeMode(mode) }
                }
            }
        }
    }
}
