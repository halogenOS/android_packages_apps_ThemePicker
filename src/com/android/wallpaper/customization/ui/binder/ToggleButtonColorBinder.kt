// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package com.android.wallpaper.customization.ui.binder

import androidx.lifecycle.LifecycleOwner
import com.android.wallpaper.picker.customization.ui.binder.ColorUpdateBinder
import com.android.wallpaper.picker.customization.ui.viewmodel.ColorUpdateViewModel
import com.android.wallpaper.util.extensions.android.content.disabledAlpha
import com.google.android.material.button.MaterialButton

object ToggleButtonColorBinder {

    interface Binding {
        /** Destroys the binding in spite of lifecycle state. */
        fun destroy()
    }

    fun bind(
        button: MaterialButton,
        isChecked: Boolean,
        colorUpdateViewModel: ColorUpdateViewModel,
        shouldAnimateColor: () -> Boolean,
        lifecycleOwner: LifecycleOwner,
    ): Binding {
        val disabledAlpha = button.context.disabledAlpha
        val bindingContainer =
            ColorUpdateBinder.bind(
                setColor = { color ->
                    button.backgroundTintList = tintDimmedWhenDisabled(color, disabledAlpha)
                },
                color =
                    if (isChecked) colorUpdateViewModel.colorPrimary
                    else colorUpdateViewModel.colorSurfaceContainerHighest,
                shouldAnimate = shouldAnimateColor,
                lifecycleOwner = lifecycleOwner,
            )
        val bindingContent =
            ColorUpdateBinder.bind(
                setColor = { color ->
                    val tint = tintDimmedWhenDisabled(color, disabledAlpha)
                    button.setTextColor(tint)
                    button.iconTint = tint
                },
                color =
                    if (isChecked) colorUpdateViewModel.colorOnPrimary
                    else colorUpdateViewModel.colorOnSurface,
                shouldAnimate = shouldAnimateColor,
                lifecycleOwner = lifecycleOwner,
            )
        return object : Binding {
            override fun destroy() {
                bindingContainer.destroy()
                bindingContent.destroy()
            }
        }
    }
}
