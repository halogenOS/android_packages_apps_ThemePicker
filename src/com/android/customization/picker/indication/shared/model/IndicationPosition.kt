// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package com.android.customization.picker.indication.shared.model

enum class IndicationPosition(val isAboveUdfps: Boolean) {
    ABOVE_UDFPS(isAboveUdfps = true),
    BELOW_UDFPS(isAboveUdfps = false);

    companion object {
        fun of(isAboveUdfps: Boolean): IndicationPosition =
            entries.single { it.isAboveUdfps == isAboveUdfps }
    }
}
