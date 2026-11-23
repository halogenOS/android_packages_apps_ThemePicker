// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package com.android.wallpaper.picker.di.modules

import com.android.customization.picker.mode.data.repository.DarkModeStateRepository
import com.android.settingslib.thememode.DimOverlay
import com.android.settingslib.thememode.ThemeModeRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ThemeModeModule {
    @Provides
    @Singleton
    fun provideThemeModeRepository(
        nightMode: DarkModeStateRepository,
        dimOverlay: DimOverlay,
    ): ThemeModeRepository = ThemeModeRepository(nightMode, dimOverlay)
}
