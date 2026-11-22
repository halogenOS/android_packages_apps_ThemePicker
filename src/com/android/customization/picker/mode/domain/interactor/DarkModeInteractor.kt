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

package com.android.customization.picker.mode.domain.interactor

import android.util.Log
import com.android.customization.picker.mode.data.overlay.DimOverlaySetResult
import com.android.customization.picker.mode.data.overlay.DimOverlayState
import com.android.customization.picker.mode.data.repository.DarkModeRepository
import com.android.customization.picker.mode.data.repository.DarkModeSetResult
import com.android.customization.picker.mode.shared.model.DimOverlayChange
import com.android.customization.picker.mode.shared.model.ThemeMode
import com.android.customization.picker.mode.shared.model.ThemeModeFailure
import com.android.customization.picker.mode.shared.model.ThemeModeResult
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

@Singleton
class DarkModeInteractor @Inject constructor(private val repository: DarkModeRepository) {
    val isEnabled = repository.isEnabled
    val isDarkMode = repository.isDarkMode

    val themeMode =
        combine(isDarkMode, repository.dimOverlayState) { isDarkMode, dimOverlayState ->
            ThemeMode.of(isDarkMode, dimOverlayState.isEnabled)
        }

    val availableThemeModes =
        repository.dimOverlayState.map { dimOverlayState ->
            ThemeMode.entries.filter {
                it.dimOverlayChange != DimOverlayChange.ENABLE ||
                    dimOverlayState is DimOverlayState.Installed
            }
        }

    fun setIsDarkMode(isActive: Boolean): ThemeModeResult =
        setNightMode(isActive, hasChangedDimOverlay = false)

    fun setThemeMode(mode: ThemeMode): ThemeModeResult =
        when (mode.dimOverlayChange) {
            DimOverlayChange.KEEP -> setNightMode(mode.isNightMode, hasChangedDimOverlay = false)
            DimOverlayChange.ENABLE ->
                setDimOverlayAndNightMode(
                    isDimOverlayEnabled = true,
                    isNightMode = mode.isNightMode,
                )
            DimOverlayChange.DISABLE ->
                setDimOverlayAndNightMode(
                    isDimOverlayEnabled = false,
                    isNightMode = mode.isNightMode,
                )
        }

    private fun setDimOverlayAndNightMode(
        isDimOverlayEnabled: Boolean,
        isNightMode: Boolean,
    ): ThemeModeResult =
        when (val dimOverlayResult = repository.setIsDimOverlayEnabled(isDimOverlayEnabled)) {
            is DimOverlaySetResult.Refused ->
                ThemeModeFailure.DimOverlayRefused(dimOverlayResult.cause)
            DimOverlaySetResult.Unchanged -> setNightMode(isNightMode, hasChangedDimOverlay = false)
            DimOverlaySetResult.Changed ->
                setNightMode(isNightMode, hasChangedDimOverlay = true).also { result ->
                    if (result == ThemeModeFailure.NightModeRefused) {
                        restoreDimOverlay(isEnabled = !isDimOverlayEnabled)
                    }
                }
        }

    private fun setNightMode(isNightMode: Boolean, hasChangedDimOverlay: Boolean): ThemeModeResult =
        when (repository.setIsDarkMode(isNightMode)) {
            DarkModeSetResult.ALREADY_SET ->
                ThemeModeResult.Applied(
                    hasChangedNightMode = false,
                    hasChangedDimOverlay = hasChangedDimOverlay,
                )
            DarkModeSetResult.CHANGED ->
                ThemeModeResult.Applied(
                    hasChangedNightMode = true,
                    hasChangedDimOverlay = hasChangedDimOverlay,
                )
            DarkModeSetResult.REFUSED -> ThemeModeFailure.NightModeRefused
        }

    private fun restoreDimOverlay(isEnabled: Boolean) {
        val result = repository.setIsDimOverlayEnabled(isEnabled)
        if (result is DimOverlaySetResult.Refused) {
            Log.w(TAG, "The system did not restore the dim overlay", result.cause)
        }
    }

    private companion object {
        const val TAG = "DarkModeInteractor"
    }
}
