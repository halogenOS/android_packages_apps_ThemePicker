/*
 * Copyright (C) 2024 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.customization.picker.mode.ui.viewmodel

import android.util.Log
import com.android.customization.module.logging.ThemesUserEventLogger
import com.android.customization.picker.mode.domain.interactor.DarkModeInteractor
import com.android.customization.picker.mode.shared.model.ThemeMode
import com.android.customization.picker.mode.shared.model.ThemeModeFailure
import com.android.customization.picker.mode.shared.model.ThemeModeResult
import com.android.wallpaper.picker.customization.ui.viewmodel.ColorUpdateViewModel
import dagger.hilt.android.scopes.ViewModelScoped
import javax.inject.Inject
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@ViewModelScoped
class DarkModeViewModel
@Inject
constructor(
    private val colorUpdateViewModel: ColorUpdateViewModel,
    private val interactor: DarkModeInteractor,
    private val logger: ThemesUserEventLogger,
) {
    /** Whether the dark theme is applied to the system */
    val isDarkMode = interactor.isDarkMode
    val isEnabled = interactor.isEnabled
    val themeMode = interactor.themeMode
    val availableThemeModes = interactor.availableThemeModes

    private val _isApplying = MutableStateFlow(false)
    val isApplying = _isApplying.asStateFlow()

    private val _themeModeFailure = MutableStateFlow<ThemeModeFailure?>(null)
    val themeModeFailure = _themeModeFailure.asStateFlow()

    private val _overridingIsDarkMode = MutableStateFlow<Boolean?>(null)
    val overridingIsDarkMode = _overridingIsDarkMode.asStateFlow()
    val previewingIsDarkMode =
        combine(overridingIsDarkMode, isDarkMode, isEnabled) { override, current, isEnabled ->
            if (isEnabled) {
                override ?: current
            } else current
        }

    val toggleDarkMode =
        combine(overridingIsDarkMode, isDarkMode) { override, current ->
            // Only set override if its value is different from current, else set to null
            {
                _overridingIsDarkMode.value =
                    if (override == null || override == current) !current else null
            }
        }

    val onApply: Flow<(suspend () -> Unit)?> =
        combine(overridingIsDarkMode, isDarkMode, isEnabled) { override, current, isEnabled ->
            if (override != null && override != current && isEnabled) {
                {
                    // A failure is logged, and the preview remains, so Apply can be tried again.
                    applyAndLog(override) { interactor.setIsDarkMode(override) }
                }
            } else null
        }

    fun resetPreview() {
        _overridingIsDarkMode.value = null
    }

    suspend fun applyThemeMode(mode: ThemeMode) {
        if (isEnabled.first()) {
            _themeModeFailure.value =
                applyAndLog(mode.isNightMode) { interactor.setThemeMode(mode) } as? ThemeModeFailure
        }
    }

    private suspend fun applyAndLog(
        isNightMode: Boolean,
        apply: () -> ThemeModeResult,
    ): ThemeModeResult = coroutineScope {
        _isApplying.value = true
        try {
            // Night mode and overlay changes reach the picker as configuration changes after
            // apply() returns, so the waits subscribe before it runs.
            val nightModeUpdate =
                launch(start = CoroutineStart.UNDISPATCHED) { isDarkMode.drop(1).first() }
            val colorsUpdate =
                launch(start = CoroutineStart.UNDISPATCHED) {
                    colorUpdateViewModel.systemColorsUpdatedNoReplay.first()
                }
            val result = apply()
            val applied = result as? ThemeModeResult.Applied
            nightModeUpdate.joinOrCancel(applied?.hasChangedNightMode == true)
            colorsUpdate.joinOrCancel(applied?.hasChangedSystemColors == true)
            when {
                applied == null -> Log.w(TAG, "The system did not apply the theme: $result")
                applied.hasChangedNightMode -> logger.logDarkThemeApplied(isNightMode)
            }
            result
        } finally {
            _isApplying.value = false
        }
    }

    private suspend fun Job.joinOrCancel(shouldJoin: Boolean) = if (shouldJoin) join() else cancel()

    private companion object {
        const val TAG = "DarkModeViewModel"
    }
}
