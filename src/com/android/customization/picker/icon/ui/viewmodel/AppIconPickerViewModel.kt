/*
 * Copyright (C) 2025 The Android Open Source Project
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

package com.android.customization.picker.icon.ui.viewmodel

import android.content.Context
import android.util.Log
import com.android.customization.model.grid.ShapeOptionModel
import com.android.customization.module.logging.ThemesUserEventLogger
import com.android.customization.picker.icon.domain.interactor.AppIconInteractor
import com.android.customization.picker.icon.shared.model.ThemePickerIconStyle
import com.android.themepicker.R
import com.android.wallpaper.config.BaseFlags
import com.android.wallpaper.picker.common.icon.ui.viewmodel.Icon
import com.android.wallpaper.picker.common.text.ui.viewmodel.Text
import com.android.wallpaper.picker.customization.ui.viewmodel.FloatingToolbarTabViewModel
import com.android.wallpaper.picker.option.ui.viewmodel.OptionItemViewModel2
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.scopes.ViewModelScoped
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

class AppIconPickerViewModel
@AssistedInject
constructor(
    @ApplicationContext private val applicationContext: Context,
    private val interactor: AppIconInteractor,
    private val logger: ThemesUserEventLogger,
    @Assisted private val viewModelScope: CoroutineScope,
) {
    //// Shape

    // The currently-set system shape option
    val selectedShape =
        interactor.selectedShapeOption
            .filterNotNull()
            .map { toShapeOptionItemViewModel(it) }
            .shareIn(scope = viewModelScope, started = SharingStarted.Lazily, replay = 1)
    private val overridingShapeKey = MutableStateFlow<String?>(null)
    // If the overriding key is null, use the currently-set system shape option
    val previewingShapeKey =
        combine(overridingShapeKey, selectedShape) { overridingShapeOptionKey, selectedShape ->
            overridingShapeOptionKey ?: selectedShape.key.value
        }

    val shapeOptions: Flow<List<OptionItemViewModel2<ShapeIconViewModel>>> =
        interactor.shapeOptions
            .filterNotNull()
            .map { shapeOptions -> shapeOptions.map { toShapeOptionItemViewModel(it) } }
            .shareIn(scope = viewModelScope, started = SharingStarted.Lazily, replay = 1)

    val isShapeOptionsAvailable: Flow<Boolean> =
        interactor.isShapeOptionsAvailable.shareIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            replay = 1,
        )

    //// Themed icons
    enum class ThemedIconScope { OFF, HOME_SCREEN, HOME_AND_DRAWER }

    val isThemedIconAvailable =
        interactor.isThemedIconAvailable.shareIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            replay = 1,
        )

    private val overridingIsThemedIconEnabled = MutableStateFlow<Boolean?>(null)
    val isThemedIconEnabled =
        interactor.isThemedIconEnabled.shareIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            replay = 1,
        )
    val previewingIsThemeIconEnabled =
        combine(overridingIsThemedIconEnabled, isThemedIconEnabled) {
            overridingIsThemeIconEnabled,
            isThemeIconEnabled ->
            overridingIsThemeIconEnabled ?: isThemeIconEnabled
        }
    val toggleThemedIcon: Flow<suspend () -> Unit> =
        previewingIsThemeIconEnabled.map {
            {
                val newValue = !it
                overridingIsThemedIconEnabled.value = newValue
            }
        }

    private val overridingIsThemedIconOnHomeEnabled = MutableStateFlow<Boolean?>(null)
    val isThemedIconOnHomeEnabled: Flow<Boolean> =
        interactor.isThemedIconOnHomeEnabled.shareIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            replay = 1,
        )
    val previewingIsThemedIconOnHomeEnabled: Flow<Boolean> =
        combine(overridingIsThemedIconOnHomeEnabled, isThemedIconOnHomeEnabled) {
            overriding,
            current ->
            overriding ?: current
        }

    fun setThemedIconOnHomeEnabled(enabled: Boolean) {
        overridingIsThemedIconOnHomeEnabled.value = enabled
    }

    private val overridingIsThemedIconInDrawerEnabled = MutableStateFlow<Boolean?>(null)
    val isThemedIconInDrawerEnabled: Flow<Boolean> =
        interactor.isThemedIconInDrawerEnabled.shareIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            replay = 1,
        )
    val previewingIsThemedIconInDrawerEnabled: Flow<Boolean> =
        combine(overridingIsThemedIconInDrawerEnabled, isThemedIconInDrawerEnabled) {
            overriding,
            current ->
            overriding ?: current
        }

    fun setThemedIconInDrawerEnabled(enabled: Boolean) {
        overridingIsThemedIconInDrawerEnabled.value = enabled
    }

    val drawerOnApply: Flow<(suspend () -> Unit)?> =
        combine(overridingIsThemedIconInDrawerEnabled, isThemedIconInDrawerEnabled) {
            overriding, current ->
            if (overriding != null && overriding != current) {
                {
                    coroutineScope {
                        launch { interactor.applyThemedIconInDrawerEnabled(overriding) }
                        isThemedIconInDrawerEnabled.drop(1).take(1).collect { return@collect }
                    }
                }
            } else {
                null
            }
        }

    val themedIconScope: Flow<ThemedIconScope> =
        combine(previewingIsThemeIconEnabled, previewingIsThemedIconInDrawerEnabled) {
            themed, drawer ->
            when {
                !themed -> ThemedIconScope.OFF
                drawer -> ThemedIconScope.HOME_AND_DRAWER
                else -> ThemedIconScope.HOME_SCREEN
            }
        }.stateIn(viewModelScope, SharingStarted.Lazily, ThemedIconScope.OFF)

    fun setThemedIconScope(scope: ThemedIconScope) {
        when (scope) {
            ThemedIconScope.OFF -> {
                overridingIsThemedIconEnabled.value = false
                overridingIsThemedIconInDrawerEnabled.value = false
            }
            ThemedIconScope.HOME_SCREEN -> {
                overridingIsThemedIconEnabled.value = true
                overridingIsThemedIconInDrawerEnabled.value = false
            }
            ThemedIconScope.HOME_AND_DRAWER -> {
                overridingIsThemedIconEnabled.value = true
                overridingIsThemedIconInDrawerEnabled.value = true
            }
        }
    }

    //// Style
    private val iconStylesModels =
        interactor.iconStyleModels.shareIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(),
            replay = 1,
        )
    val isIconStyleAvailable = iconStylesModels.map { it.size > 1 }

    //// App labels
    private val overridingShouldShowAppLabels = MutableStateFlow<Boolean?>(null)
    private val shouldShowAppLabels: SharedFlow<Boolean> =
        interactor.shouldShowAppLabels.shareIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            replay = 1,
        )
    val previewingShouldShowAppLabels: Flow<Boolean> =
        combine(overridingShouldShowAppLabels, shouldShowAppLabels) {
            overridingShowAppLabels,
            showAppLabels ->
            overridingShowAppLabels ?: showAppLabels
        }
    val toggleShouldShowAppLabels: Flow<() -> Unit> =
        previewingShouldShowAppLabels.map { { overridingShouldShowAppLabels.value = !it } }

    enum class Tab {
        STYLE,
        SHAPE,
        NAMES,
    }

    private val _selectedTab = MutableStateFlow<Tab?>(null)
    val selectedTab =
        combine(isThemedIconAvailable, isShapeOptionsAvailable, _selectedTab) {
            isStyleAvailable,
            isShapeOptionsAvailable,
            selectedTab ->
            selectedTab
                ?: if (isStyleAvailable) {
                    Tab.STYLE
                } else if (isShapeOptionsAvailable) {
                    Tab.SHAPE
                } else {
                    null
                }
        }

    private val isHideAppLabelsEnabled: Boolean =
        BaseFlags.get(applicationContext).isHideAppLabelEnabled()

    val tabs: Flow<List<FloatingToolbarTabViewModel>> =
        combine(isThemedIconAvailable, isShapeOptionsAvailable, selectedTab) {
            isStyleAvailable,
            isShapeOptionsAvailable,
            selectedTab ->
            buildList {
                if (isStyleAvailable) {
                    val isSelected = (selectedTab == Tab.STYLE)
                    add(
                        FloatingToolbarTabViewModel(
                            icon =
                                Icon.Resource(
                                    res = R.drawable.ic_style,
                                    contentDescription = Text.Resource(R.string.app_icons_style),
                                ),
                            text =
                                Text.Resource(R.string.app_icons_style)
                                    .asString(applicationContext),
                            isSelected = isSelected,
                            onClick =
                                if (isSelected) {
                                    null
                                } else {
                                    { _selectedTab.value = Tab.STYLE }
                                },
                        )
                    )
                }
                if (isShapeOptionsAvailable) {
                    val isSelected = (selectedTab == Tab.SHAPE)
                    add(
                        FloatingToolbarTabViewModel(
                            icon =
                                Icon.Resource(
                                    res = R.drawable.ic_shapes,
                                    contentDescription = Text.Resource(R.string.app_icons_shape),
                                ),
                            text =
                                Text.Resource(R.string.app_icons_shape)
                                    .asString(applicationContext),
                            isSelected = isSelected,
                            onClick =
                                if (isSelected) {
                                    null
                                } else {
                                    { _selectedTab.value = Tab.SHAPE }
                                },
                        )
                    )
                }
                if (isHideAppLabelsEnabled) {
                    val isSelected = (selectedTab == Tab.NAMES)
                    add(
                        FloatingToolbarTabViewModel(
                            icon =
                                Icon.Resource(
                                    res = R.drawable.ic_app_names_filled_24px,
                                    contentDescription = Text.Resource(R.string.app_names),
                                ),
                            text = Text.Resource(R.string.app_names).asString(applicationContext),
                            isSelected = isSelected,
                            onClick =
                                if (isSelected) {
                                    null
                                } else {
                                    { _selectedTab.value = Tab.NAMES }
                                },
                        )
                    )
                }
            }
        }

    val shapeAndThemedIconSummary: Flow<AppIconPickerSummaryViewModel> =
        combine(selectedShape, isThemedIconEnabled, isShapeOptionsAvailable) {
            selectedShape,
            isThemedIconEnabled,
            isShapeOptionsAvailable ->
            val selectedShapeString =
                if (isShapeOptionsAvailable) selectedShape.text.asString(applicationContext) else ""
            val appIconThemeString =
                if (isThemedIconEnabled) {
                    applicationContext.getString(R.string.app_icons_theme_themed)
                } else {
                    applicationContext.getString(R.string.app_icons_theme_default)
                }
            AppIconPickerSummaryViewModel(
                description =
                    Text.Loaded(
                        if (selectedShapeString.isEmpty()) {
                            appIconThemeString.replaceFirstChar {
                                if (it.isLowerCase()) it.titlecase(Locale.getDefault())
                                else it.toString()
                            }
                        } else {
                            applicationContext.getString(
                                R.string.app_icons_description,
                                selectedShapeString,
                                appIconThemeString,
                            )
                        }
                    ),
                iconShape = selectedShape.payload,
                icon = null,
                isThemed = isThemedIconEnabled,
            )
        }

    private val themedIconTargets =
        combine(isThemedIconOnHomeEnabled, isThemedIconInDrawerEnabled, ::Pair)

    val iconStyleAndShapeSummary: Flow<AppIconPickerSummaryViewModel2> =
        combine(
            selectedShape,
            themedIconTargets,
            iconStylesModels,
            isThemedIconAvailable,
            isShapeOptionsAvailable,
        ) {
            selectedShape,
            (isHomeThemed, isDrawerThemed),
            iconStylesModels,
            isStyleAvailable,
            isShapeOptionsAvailable ->
            val selectedShapeString =
                if (isShapeOptionsAvailable) selectedShape.text.asString(applicationContext) else ""
            val effectiveIconStyle =
                if (isHomeThemed || isDrawerThemed) {
                    ThemePickerIconStyle.MONOCHROME
                } else {
                    ThemePickerIconStyle.DEFAULT
                }
            val selectedIconStyleModel =
                iconStylesModels.find { it.iconStyle == effectiveIconStyle }
            val appIconThemeString =
                if (isStyleAvailable) {
                    val scopeResId =
                        when {
                            isHomeThemed && isDrawerThemed ->
                                R.string.themed_icon_scope_home_and_drawer
                            isHomeThemed -> R.string.themed_icon_scope_home
                            isDrawerThemed -> R.string.themed_icon_scope_drawer
                            else -> R.string.themed_icon_scope_off
                        }
                    applicationContext.getString(scopeResId)
                } else {
                    null
                }
            AppIconPickerSummaryViewModel2(
                description =
                    Text.Loaded(
                        if (
                            selectedShapeString.isNotEmpty() && !appIconThemeString.isNullOrEmpty()
                        ) {
                            // Show theme and shape, comma separated
                            applicationContext.getString(
                                R.string.app_icons_description,
                                appIconThemeString,
                                selectedShapeString,
                            )
                        } else if (!appIconThemeString.isNullOrEmpty()) {
                            appIconThemeString
                        } else {
                            selectedShapeString
                        }
                    ),
                iconShape = selectedShape.payload,
                iconStyleModel = selectedIconStyleModel,
            )
        }

    val shapeAndThemedIconOnApply: Flow<(suspend () -> Unit)?> =
        combine(
            overridingShapeKey,
            selectedShape,
            overridingIsThemedIconEnabled,
            isThemedIconEnabled,
            overridingShouldShowAppLabels,
            shouldShowAppLabels,
        ) { args: Array<Any?> ->
            val overridingShapeKey = args[0] as String?
            val selectedShape = args[1] as OptionItemViewModel2<ShapeIconViewModel>
            val overridingIsThemedIconEnabled = args[2] as Boolean?
            val currentIsThemedIconEnabled = args[3] as Boolean
            val overridingShouldShowAppLabels = args[4] as Boolean?
            val shouldShowAppLabels = args[5] as Boolean

            val shapeNeedsUpdate =
                overridingShapeKey != null && overridingShapeKey != selectedShape.key.value
            val themedIconNeedsUpdate =
                overridingIsThemedIconEnabled != null &&
                    overridingIsThemedIconEnabled != currentIsThemedIconEnabled
            val shouldShowAppLabelsNeedsUpdate =
                overridingShouldShowAppLabels != null &&
                    overridingShouldShowAppLabels != shouldShowAppLabels
            if (shapeNeedsUpdate || themedIconNeedsUpdate || shouldShowAppLabelsNeedsUpdate) {
                {
                    if (shapeNeedsUpdate) {
                        overridingShapeKey?.let {
                            interactor.applyShape(it)
                            logger.logShapeApplied(it)
                        }
                    }
                    if (themedIconNeedsUpdate) {
                        coroutineScope {
                            launch {
                                overridingIsThemedIconEnabled?.let {
                                    interactor.applyThemedIconEnabled(it)
                                }
                            }
                            isThemedIconEnabled.drop(1).take(1).collect {
                                return@collect
                            }
                            overridingIsThemedIconEnabled?.let { logger.logThemedIconApplied(it) }
                        }
                    }
                    if (shouldShowAppLabelsNeedsUpdate) {
                        overridingShouldShowAppLabels?.let {
                            interactor.applyShouldShowAppLabels(it)
                            // TODO(b/456634299): log apply should show app labels
                        }
                    }
                }
            } else {
                null
            }
        }

    private data class PendingThemedIconUpdate(
        val homeTarget: Boolean?,
        val drawerTarget: Boolean?,
        val finalThemedEnabled: Boolean,
    ) {
        val hasPendingChange: Boolean
            get() = homeTarget != null || drawerTarget != null
    }

    private val pendingThemedIconUpdate =
        combine(
            overridingIsThemedIconOnHomeEnabled,
            isThemedIconOnHomeEnabled,
            overridingIsThemedIconInDrawerEnabled,
            isThemedIconInDrawerEnabled,
        ) { overridingHome, currentHome, overridingDrawer, currentDrawer ->
            val homeTarget = overridingHome?.takeIf { it != currentHome }
            val drawerTarget = overridingDrawer?.takeIf { it != currentDrawer }
            val finalHome = homeTarget ?: currentHome
            val finalDrawer = drawerTarget ?: currentDrawer
            PendingThemedIconUpdate(
                homeTarget = homeTarget,
                drawerTarget = drawerTarget,
                finalThemedEnabled = finalHome || finalDrawer,
            )
        }

    val iconStyleAndShapeOnApply: Flow<(suspend () -> Unit)?> =
        combine(
            combine(overridingShapeKey, selectedShape) { overriding, selected ->
                overriding?.takeIf { it != selected.key.value }
            },
            pendingThemedIconUpdate,
            combine(overridingShouldShowAppLabels, shouldShowAppLabels) { overriding, current ->
                overriding?.takeIf { it != current }
            },
        ) { pendingShape, pendingThemed, pendingShowAppLabels ->
            if (
                pendingShape != null ||
                    pendingThemed.hasPendingChange ||
                    pendingShowAppLabels != null
            ) {
                {
                    if (pendingShape != null) {
                        interactor.applyShape(pendingShape)
                        logger.logShapeApplied(pendingShape)
                    }
                    if (pendingThemed.hasPendingChange) {
                        val applyHome: suspend () -> Unit = {
                            pendingThemed.homeTarget?.let { target ->
                                awaitThemedIconUpdate(isThemedIconOnHomeEnabled, target) {
                                    interactor.applyThemedIconOnHomeEnabled(target)
                                }
                            }
                        }
                        val applyDrawer: suspend () -> Unit = {
                            pendingThemed.drawerTarget?.let { target ->
                                awaitThemedIconUpdate(isThemedIconInDrawerEnabled, target) {
                                    interactor.applyThemedIconInDrawerEnabled(target)
                                }
                            }
                        }
                        if (pendingThemed.homeTarget == false && pendingThemed.drawerTarget == true) {
                            applyDrawer()
                            applyHome()
                        } else {
                            applyHome()
                            applyDrawer()
                        }
                        logger.logThemedIconApplied(pendingThemed.finalThemedEnabled)
                    }
                    if (pendingShowAppLabels != null) {
                        interactor.applyShouldShowAppLabels(pendingShowAppLabels)
                    }
                }
            } else {
                null
            }
        }

    private suspend fun awaitThemedIconUpdate(
        stateFlow: Flow<Boolean>,
        targetValue: Boolean,
        apply: suspend () -> Unit,
    ) = coroutineScope {
        val waitForUpdate = launch {
            try {
                withTimeout(ICON_UPDATE_TIMEOUT) { stateFlow.first { it == targetValue } }
            } catch (e: TimeoutCancellationException) {
                Log.w(TAG, "Timed out waiting for icon update", e)
            }
        }
        launch { apply() }
        try {
            waitForUpdate.join()
        } catch (_: CancellationException) {}
    }

    fun resetPreview() {
        overridingShapeKey.value = null
        overridingIsThemedIconEnabled.value = null
        overridingShouldShowAppLabels.value = null
        overridingIsThemedIconInDrawerEnabled.value = null
        _selectedTab.value = Tab.STYLE
    }

    fun resetPreview2() {
        overridingShapeKey.value = null
        overridingIsThemedIconOnHomeEnabled.value = null
        overridingIsThemedIconInDrawerEnabled.value = null
        overridingShouldShowAppLabels.value = null
        _selectedTab.value = Tab.STYLE
    }

    private fun toShapeOptionItemViewModel(
        option: ShapeOptionModel
    ): OptionItemViewModel2<ShapeIconViewModel> {
        val isSelected =
            previewingShapeKey
                .map { it == option.key }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.Lazily,
                    initialValue = false,
                )

        return OptionItemViewModel2(
            key = MutableStateFlow(option.key),
            payload = ShapeIconViewModel(option.key, option.path),
            text = Text.Loaded(option.title),
            isSelected = isSelected,
            onClicked =
                isSelected.map {
                    if (!it) {
                        { overridingShapeKey.value = option.key }
                    } else {
                        null
                    }
                },
        )
    }

    @ViewModelScoped
    @AssistedFactory
    interface Factory {
        fun create(viewModelScope: CoroutineScope): AppIconPickerViewModel
    }

    companion object {
        const val TAG = "AppIconPickerViewModel"
        val ICON_UPDATE_TIMEOUT = 1000.milliseconds
    }
}
