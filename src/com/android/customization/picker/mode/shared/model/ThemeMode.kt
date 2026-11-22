// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package com.android.customization.picker.mode.shared.model

enum class ThemeMode(val isNightMode: Boolean, val dimOverlayChange: DimOverlayChange) {
    LIGHT(isNightMode = false, dimOverlayChange = DimOverlayChange.KEEP),
    DARK(isNightMode = true, dimOverlayChange = DimOverlayChange.DISABLE),
    DIM(isNightMode = true, dimOverlayChange = DimOverlayChange.ENABLE);

    companion object {
        fun of(isNightMode: Boolean, isDimOverlayEnabled: Boolean): ThemeMode =
            when {
                !isNightMode -> LIGHT
                isDimOverlayEnabled -> DIM
                else -> DARK
            }
    }
}

enum class DimOverlayChange {
    KEEP,
    ENABLE,
    DISABLE,
}
