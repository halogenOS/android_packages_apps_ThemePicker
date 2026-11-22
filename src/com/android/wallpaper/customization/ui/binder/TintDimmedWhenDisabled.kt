// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package com.android.wallpaper.customization.ui.binder

import android.content.res.ColorStateList
import android.graphics.Color

/** Returns a tint of [color] that is dimmed by [disabledAlpha] while the view is disabled. */
internal fun tintDimmedWhenDisabled(color: Int, disabledAlpha: Float): ColorStateList =
    ColorStateList(
        arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
        intArrayOf(
            Color.valueOf(color).run {
                Color.argb(alpha() * disabledAlpha, red(), green(), blue())
            },
            color,
        ),
    )
