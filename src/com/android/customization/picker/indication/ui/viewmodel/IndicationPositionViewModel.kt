// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package com.android.customization.picker.indication.ui.viewmodel

import com.android.customization.picker.indication.data.repository.IndicationPositionRepository
import com.android.customization.picker.indication.shared.model.IndicationPosition
import dagger.hilt.android.scopes.ViewModelScoped
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

@ViewModelScoped
class IndicationPositionViewModel
@Inject
constructor(private val repository: IndicationPositionRepository) {

    val isAvailable: Flow<Boolean> = flow { emit(repository.isUdfpsPresent()) }

    val selectedPosition: Flow<IndicationPosition> = repository.position

    suspend fun select(position: IndicationPosition) {
        repository.setPosition(position)
    }
}
