// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package com.android.customization.picker.mode.data.overlay

import com.android.settingslib.thememode.DimOverlay
import com.android.settingslib.thememode.DimOverlaySetResult
import com.android.settingslib.thememode.DimOverlayState
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

@Singleton
class FakeDimOverlay @Inject constructor() : DimOverlay {
    private val _state =
        MutableStateFlow<DimOverlayState>(DimOverlayState.Installed(isEnabled = false))
    override val state = _state.asStateFlow()

    override fun setEnabled(isEnabled: Boolean): DimOverlaySetResult =
        when (_state.value.isEnabled) {
            isEnabled -> DimOverlaySetResult.Unchanged
            else -> {
                _state.value = DimOverlayState.Installed(isEnabled)
                DimOverlaySetResult.Changed
            }
        }
}
