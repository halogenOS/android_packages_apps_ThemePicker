// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package com.android.customization.picker.indication.ui.viewmodel

import android.os.Bundle
import android.provider.Settings.Secure.LOCK_SCREEN_INDICATION_ABOVE_UDFPS
import androidx.test.filters.SmallTest
import com.android.customization.picker.indication.data.repository.IndicationPositionRepository
import com.android.customization.picker.indication.shared.model.IndicationPosition
import com.android.systemui.shared.customization.data.SensorLocation
import com.android.systemui.shared.customization.data.content.CustomizationProviderContract
import com.android.systemui.shared.customization.data.content.FakeCustomizationProviderClient
import com.android.systemui.shared.settings.data.repository.FakeSecureSettingsRepository
import com.android.wallpaper.picker.customization.data.repository.CustomizationRuntimeValuesRepository
import com.android.wallpaper.testing.collectLastValue
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@SmallTest
@RunWith(RobolectricTestRunner::class)
class IndicationPositionViewModelTest {

    private lateinit var testScope: TestScope
    private lateinit var client: FakeCustomizationProviderClient
    private lateinit var secureSettings: FakeSecureSettingsRepository
    private lateinit var underTest: IndicationPositionViewModel

    @Before
    fun setUp() {
        val testDispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(testDispatcher)
        testScope = TestScope(testDispatcher)
        client = FakeCustomizationProviderClient()
        secureSettings = FakeSecureSettingsRepository()
        underTest =
            IndicationPositionViewModel(
                IndicationPositionRepository(
                    secureSettingsRepository = secureSettings,
                    customizationRuntimeValuesRepository =
                        CustomizationRuntimeValuesRepository(client),
                )
            )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun udfpsLocationReported_isAvailable() =
        testScope.runTest {
            reportUdfpsLocation(SensorLocation(540, 2000, 100))

            val isAvailable = collectLastValue(underTest.isAvailable)

            assertThat(isAvailable()).isTrue()
        }

    @Test
    fun noUdfpsLocationReported_isNotAvailable() =
        testScope.runTest {
            val isAvailable = collectLastValue(underTest.isAvailable)

            assertThat(isAvailable()).isFalse()
        }

    @Test
    fun nothingChosen_selectsBelowUdfps() =
        testScope.runTest {
            val selectedPosition = collectLastValue(underTest.selectedPosition)

            assertThat(selectedPosition()).isEqualTo(IndicationPosition.BELOW_UDFPS)
        }

    @Test
    fun selectAbove_selectsAboveAndStoresSettingReadBySystemUi() =
        testScope.runTest {
            val selectedPosition = collectLastValue(underTest.selectedPosition)

            underTest.select(IndicationPosition.ABOVE_UDFPS)

            assertThat(selectedPosition()).isEqualTo(IndicationPosition.ABOVE_UDFPS)
            assertThat(secureSettings.getInt(LOCK_SCREEN_INDICATION_ABOVE_UDFPS)).isEqualTo(1)
        }

    @Test
    fun selectBelowAfterAbove_selectsBelowAndStoresSettingReadBySystemUi() =
        testScope.runTest {
            val selectedPosition = collectLastValue(underTest.selectedPosition)
            underTest.select(IndicationPosition.ABOVE_UDFPS)

            underTest.select(IndicationPosition.BELOW_UDFPS)

            assertThat(selectedPosition()).isEqualTo(IndicationPosition.BELOW_UDFPS)
            assertThat(secureSettings.getInt(LOCK_SCREEN_INDICATION_ABOVE_UDFPS)).isEqualTo(0)
        }

    private fun reportUdfpsLocation(location: SensorLocation) {
        client.setRuntimeValues(
            Bundle().apply {
                putString(
                    CustomizationProviderContract.RuntimeValuesTable.KEY_UDFPS_LOCATION,
                    location.encode(),
                )
            }
        )
    }
}
