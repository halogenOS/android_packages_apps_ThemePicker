// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package com.android.wallpaper.util.extensions.android.content

import android.content.Context
import android.util.TypedValue

internal val Context.disabledAlpha: Float
    get() =
        TypedValue()
            .also { check(theme.resolveAttribute(android.R.attr.disabledAlpha, it, true)) }
            .float
