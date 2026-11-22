// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package com.android.customization.picker.mode.ui.binder

import android.view.View
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.android.customization.picker.mode.shared.model.ThemeMode
import com.android.customization.picker.mode.shared.model.ThemeModeFailure
import com.android.customization.picker.mode.ui.viewmodel.DarkModeViewModel
import com.android.themepicker.R
import com.android.wallpaper.customization.ui.binder.ToggleButtonColorBinder
import com.android.wallpaper.picker.customization.ui.binder.ColorUpdateBinder
import com.android.wallpaper.picker.customization.ui.viewmodel.ColorUpdateViewModel
import com.google.android.material.button.MaterialButton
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
        val group: MaterialButtonToggleGroup = view.requireViewById(R.id.theme_mode_buttons)
        val buttons =
            ThemeMode.entries.associateWith { group.requireViewById<MaterialButton>(it.buttonId) }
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
                        .collect { canApply -> buttons.values.forEach { it.isEnabled = canApply } }
                }
                launch { viewModel.isApplying.collect { progress.isInvisible = !it } }
                launch {
                    viewModel.availableThemeModes.collect { availableModes ->
                        buttons.forEach { (mode, button) ->
                            button.isVisible = mode in availableModes
                        }
                    }
                }
                launch {
                    viewModel.themeModeFailure.collect { themeModeFailure ->
                        failure.isVisible = themeModeFailure != null
                        failure.text =
                            themeModeFailure?.let { view.context.getString(it.messageId) }
                    }
                }
                launch {
                    viewModel.themeMode.collectLatest { themeMode ->
                        group.check(themeMode.buttonId)
                        val colorBindings =
                            buttons.map { (mode, button) ->
                                val isChecked = mode == themeMode
                                button.icon =
                                    if (isChecked) {
                                        AppCompatResources.getDrawable(
                                            button.context,
                                            com.android.wallpaper.R.drawable.ic_check_secondary_24dp,
                                        )
                                    } else null
                                ToggleButtonColorBinder.bind(
                                    button = button,
                                    isChecked = isChecked,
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
                buttons.forEach { (mode, button) ->
                    button.setOnClickListener { launch { viewModel.applyThemeMode(mode) } }
                }
            }
        }
    }

    private val ThemeMode.buttonId: Int
        get() =
            when (this) {
                ThemeMode.LIGHT -> R.id.theme_mode_light
                ThemeMode.DARK -> R.id.theme_mode_dark
                ThemeMode.DIM -> R.id.theme_mode_dim
            }

    @get:StringRes
    private val ThemeModeFailure.messageId: Int
        get() =
            when (this) {
                ThemeModeFailure.NightModeRefused -> R.string.theme_mode_night_mode_refused
                is ThemeModeFailure.DimOverlayRefused -> R.string.theme_mode_dim_overlay_refused
            }
}
