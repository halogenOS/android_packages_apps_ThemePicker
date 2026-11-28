/*
 * Copyright (C) 2026 The halogenOS Project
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

package com.android.customization.picker.font.domain.interactor

import android.net.Uri
import com.android.customization.picker.font.data.repository.FontRepository
import custom.graphics.fonts.FontSelection
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FontInteractor @Inject constructor(private val repository: FontRepository) {

    val families = repository.families
    val useCases = repository.useCases
    val selection = repository.selection

    suspend fun refresh(): Result<Unit> = repository.refresh()

    suspend fun setSelection(selection: FontSelection): Result<Unit> =
        repository.setSelection(selection)

    suspend fun remove(familyName: String): Result<Unit> = repository.remove(familyName)

    suspend fun installFromUri(uri: Uri): Result<String> = repository.installFromUri(uri)

    suspend fun installFromUris(uris: List<Uri>): Result<List<String>> =
        repository.installFromUris(uris)

    suspend fun installFromZip(uri: Uri): Result<List<String>> = repository.installFromZip(uri)
}
