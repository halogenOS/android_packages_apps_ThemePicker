/*
 * SPDX-FileCopyrightText: 2025 The Android Open Source Project
 * SPDX-FileCopyrightText: The halogenOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.customization.picker.common.ui.compose

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.android.wallpaper.picker.customization.ui.viewmodel.ColorUpdateViewModel

@Immutable
interface CustomColorScheme {
    val primary: Color
    val primaryContainer: Color
    val onPrimary: Color
    val onPrimaryFixedVariant: Color
    val secondaryFixedDim: Color
    val secondaryContainer: Color
    val onSecondaryContainer: Color
    val tertiary: Color
    val tertiaryFixed: Color
    val surfaceBright: Color
    val surfaceDim: Color
    val onSurface: Color
    val onSurfaceVariant: Color
}

val defaultCustomColorScheme =
    object : CustomColorScheme {
        override val primary: Color = Color.Transparent
        override val primaryContainer: Color = Color.Transparent
        override val onPrimary: Color = Color.Transparent
        override val onPrimaryFixedVariant: Color = Color.Transparent
        override val secondaryFixedDim: Color = Color.Transparent
        override val secondaryContainer: Color = Color.Transparent
        override val onSecondaryContainer: Color = Color.Transparent
        override val tertiary: Color = Color.Transparent
        override val tertiaryFixed: Color = Color.Transparent
        override val surfaceBright: Color = Color.Transparent
        override val surfaceDim: Color = Color.Transparent
        override val onSurface: Color = Color.Transparent
        override val onSurfaceVariant: Color = Color.Transparent
    }

val LocalAnimatedColorScheme = compositionLocalOf { defaultCustomColorScheme }

/**
 * Provides [content] with [LocalAnimatedColorScheme], animated to each [MaterialTheme.colorScheme].
 */
@Composable
fun ProvideAnimatedColorScheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        value = LocalAnimatedColorScheme provides updateTransitionData(MaterialTheme.colorScheme),
        content = content,
    )
}

@Composable
private fun updateTransitionData(colorScheme: ColorScheme): CustomColorScheme {
    val transition = updateTransition(colorScheme)
    val primary = transition.animateThemeColor { state -> state.primary }
    val primaryContainer = transition.animateThemeColor { state -> state.primaryContainer }
    val onPrimary = transition.animateThemeColor { state -> state.onPrimary }
    val onPrimaryFixedVariant =
        transition.animateThemeColor { state -> state.onPrimaryFixedVariant }
    val secondaryFixedDim = transition.animateThemeColor { state -> state.secondaryFixedDim }
    val secondaryContainer = transition.animateThemeColor { state -> state.secondaryContainer }
    val tertiary = transition.animateThemeColor { state -> state.tertiary }
    val tertiaryFixed = transition.animateThemeColor { state -> state.tertiaryFixed }
    val onSecondaryContainer = transition.animateThemeColor { state -> state.onSecondaryContainer }
    val surfaceBright = transition.animateThemeColor { state -> state.surfaceBright }
    val surfaceDim = transition.animateThemeColor { state -> state.surfaceDim }
    val onSurface = transition.animateThemeColor { state -> state.onSurface }
    val onSurfaceVariant = transition.animateThemeColor { state -> state.onSurfaceVariant }
    return remember(transition) {
        object : CustomColorScheme {
            override val primary: Color by primary
            override val primaryContainer: Color by primaryContainer
            override val onPrimary: Color by onPrimary
            override val onPrimaryFixedVariant: Color by onPrimaryFixedVariant
            override val secondaryFixedDim: Color by secondaryFixedDim
            override val secondaryContainer: Color by secondaryContainer
            override val onSecondaryContainer: Color by onSecondaryContainer
            override val tertiary: Color by tertiary
            override val tertiaryFixed: Color by tertiaryFixed
            override val surfaceBright: Color by surfaceBright
            override val surfaceDim: Color by surfaceDim
            override val onSurface: Color by onSurface
            override val onSurfaceVariant: Color by onSurfaceVariant
        }
    }
}

@Composable
private fun Transition<ColorScheme>.animateThemeColor(
    targetValueByState: @Composable (state: ColorScheme) -> Color
): State<Color> {
    return animateColor(
        transitionSpec = {
            tween(
                durationMillis = ColorUpdateViewModel.COLOR_ANIMATION_DURATION_MILLIS.toInt(),
                easing = LinearEasing,
            )
        },
        targetValueByState = targetValueByState,
    )
}
