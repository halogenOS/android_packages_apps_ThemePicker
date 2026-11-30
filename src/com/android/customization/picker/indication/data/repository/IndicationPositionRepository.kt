// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package com.android.customization.picker.indication.data.repository

import android.provider.Settings.Secure.LOCK_SCREEN_INDICATION_ABOVE_UDFPS
import com.android.customization.picker.indication.shared.model.IndicationPosition
import com.android.systemui.shared.settings.data.repository.SecureSettingsRepository
import com.android.wallpaper.picker.customization.data.repository.CustomizationRuntimeValuesRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class IndicationPositionRepository
@Inject
constructor(
    private val secureSettingsRepository: SecureSettingsRepository,
    private val customizationRuntimeValuesRepository: CustomizationRuntimeValuesRepository,
) {
    val position: Flow<IndicationPosition> =
        secureSettingsRepository.boolSetting(LOCK_SCREEN_INDICATION_ABOVE_UDFPS).map {
            IndicationPosition.of(isAboveUdfps = it)
        }

    suspend fun setPosition(position: IndicationPosition) {
        secureSettingsRepository.setBoolean(
            LOCK_SCREEN_INDICATION_ABOVE_UDFPS,
            position.isAboveUdfps,
        )
    }

    suspend fun isUdfpsPresent(): Boolean =
        customizationRuntimeValuesRepository.getUdfpsLocation() != null
}
