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

package com.android.wallpaper.customization.ui.viewmodel

import android.content.Context
import android.net.Uri
import com.android.customization.picker.font.domain.interactor.FontInteractor
import com.android.customization.picker.font.shared.model.FontOrigin
import com.android.customization.picker.font.shared.model.InstalledFontFamily
import com.android.themepicker.R
import com.android.wallpaper.picker.common.text.ui.viewmodel.Text
import custom.graphics.fonts.FontSelection
import custom.graphics.fonts.FontUseCase
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.scopes.ViewModelScoped
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The state of the read of the fonts, the use cases and the saved selection. */
sealed interface FontReadState {
    /** A read runs, and the read before it, if any, succeeded. */
    data object Reading : FontReadState

    /** The last read failed; [isReadingAgain] while the next read runs. */
    data class Failed(val isReadingAgain: Boolean) : FontReadState

    /** The last read succeeded. */
    data object Read : FontReadState
}

class FontPickerViewModel
@AssistedInject
constructor(
    @ApplicationContext private val context: Context,
    private val interactor: FontInteractor,
    @Assisted private val viewModelScope: CoroutineScope,
) {

    /** Emits when a font change was successfully applied and the system should be restarted. */
    val restartRequired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emits when saving the previewed selection failed. */
    val applyFailed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private val _readState = MutableStateFlow<FontReadState>(FontReadState.Reading)
    val readState: StateFlow<FontReadState> = _readState.asStateFlow()

    private var read: Job? = null

    /** The use cases the system lists, once read. */
    private val useCases = interactor.useCases.filterNotNull()

    private val pendingSelection = MutableStateFlow<FontSelection?>(null)

    val useCaseEditor = FontUseCaseEditorViewModel(onKeep = { pendingSelection.value = it })

    /**
     * The selection being previewed: the one of the Font per use case page once a row changed
     * there, else the pick awaiting Apply, else the saved one; `null` until the saved one is read.
     */
    val previewedSelection: StateFlow<FontSelection?> =
        combine(useCaseEditor.draft, pendingSelection, interactor.selection) { draft, pending, saved
                ->
                draft?.editedSelection ?: pending ?: saved
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The installed families by name, once read. */
    val installedFonts: Flow<List<FontViewModel>> =
        interactor.families
            .filterNotNull()
            .map { families ->
                // The framework lists the families in an unspecified order.
                families
                    .sortedWith(
                        compareBy(String.CASE_INSENSITIVE_ORDER, InstalledFontFamily::displayName)
                            .thenBy(InstalledFontFamily::name)
                    )
                    .map(::describeFont)
            }
            .shareIn(viewModelScope, SharingStarted.Lazily, replay = 1)

    /**
     * The previewed choice, as the Font sheet header and the Font entry of the Style page name it.
     */
    val previewedChoice: Flow<FontChoiceViewModel> =
        combine(previewedSelection.filterNotNull(), useCases, installedFonts, ::describeChoice)
            .shareIn(viewModelScope, SharingStarted.Lazily, replay = 1)

    /** The fonts of the Font sheet in sections, the default font first, leaving out empty ones. */
    val sections: Flow<List<FontSectionViewModel>> =
        combine(installedFonts, useCases) { fonts, useCases ->
                sectionsOf(
                    defaultTypefaceFamily = FontSelection.EMPTY.sampleTypefaceFamily(useCases),
                    fonts = fonts,
                )
            }
            .shareIn(viewModelScope, SharingStarted.Lazily, replay = 1)

    /** Opens the Font per use case page on the previewed selection, `null` until it is read. */
    val onEditPerUseCase: Flow<(() -> Unit)?> =
        combine(previewedSelection, useCases) { previewed, useCases ->
            previewed?.let { { useCaseEditor.start(it, useCases) } }
        }

    /** Saves the pick awaiting Apply; the action returns whether it saved. */
    val onApply: Flow<(suspend () -> Boolean)?> =
        combine(previewedSelection, interactor.selection) { previewed, saved ->
            previewed?.takeIf { saved != null && it != saved }?.let { { apply(it) } }
        }

    /**
     * Saves [selection]. Once saved, the page closes and the restart dialog shows. A failure shows
     * the toast and keeps the pick and the open page, so Apply can run again.
     */
    private suspend fun apply(selection: FontSelection): Boolean =
        interactor
            .setSelection(selection)
            .onSuccess {
                useCaseEditor.close()
                pendingSelection.value = null
                restartRequired.tryEmit(Unit)
            }
            .onFailure { applyFailed.tryEmit(Unit) }
            .isSuccess

    /** Reads the fonts, the use cases and the saved selection again, unless a read runs. */
    fun refresh() {
        if (read?.isActive == true) return
        read =
            viewModelScope.launch {
                _readState.update { last ->
                    if (last is FontReadState.Failed) last.copy(isReadingAgain = true)
                    else FontReadState.Reading
                }
                _readState.value =
                    interactor
                        .refresh()
                        .fold(
                            onSuccess = { FontReadState.Read },
                            onFailure = { FontReadState.Failed(isReadingAgain = false) },
                        )
            }
    }

    /** Removes [familyName], and only that font from the pick awaiting Apply. */
    suspend fun remove(familyName: String): Result<Unit> =
        interactor.remove(familyName).onSuccess {
            pendingSelection.update { pending ->
                pending?.withoutFamilies { family -> family == familyName }
            }
        }

    suspend fun installFromUri(uri: Uri): Result<String> = interactor.installFromUri(uri)

    /**
     * Installs the user's picked file(s). A single ZIP archive is expanded into its font entries;
     * otherwise each URI is treated as a font file and the set is installed as one batch, with
     * variants clustered into families by the framework.
     */
    suspend fun installFromUris(uris: List<Uri>): Result<List<String>> {
        if (uris.isEmpty()) return Result.success(emptyList())
        if (uris.size == 1 && isZip(uris.first())) {
            return interactor.installFromZip(uris.first())
        }
        return interactor.installFromUris(uris)
    }

    private fun isZip(uri: Uri): Boolean {
        val type = context.contentResolver.getType(uri)
        if (type == "application/zip" || type == "application/x-zip-compressed") {
            return true
        }
        val extension = uri.lastPathSegment?.substringAfterLast('.', "")
        return extension.equals("zip", ignoreCase = true)
    }

    fun resetPreview() {
        useCaseEditor.close()
        pendingSelection.value = null
    }

    fun previewFont(font: FontViewModel) {
        pendingSelection.value = font.allTextSelection
    }

    /**
     * The name, details and sample of [selection]: a single font as itself, the empty selection as
     * Default and a font per use case under one name, both with the fonts other than the stock one
     * they draw text in, or the origin of the stock font where there are none.
     */
    private fun describeChoice(
        selection: FontSelection,
        useCases: List<FontUseCase>,
        fonts: List<FontViewModel>,
    ): FontChoiceViewModel {
        selection.allTextFamily?.let { family ->
            val font = fonts.firstOrNull { it.pick == PickedFont.Family(family) }
            return FontChoiceViewModel(
                name = font?.name,
                details = font?.origin?.let(FontChoiceDetails::Origin),
                typefaceFamily = TypefaceFamily.Named(family),
            )
        }
        val names =
            useCases
                .mapNotNull { selection.familyFor(it.kind, useCases) }
                .distinct()
                .mapNotNull { fonts.nameOf(PickedFont.Family(it)) }
        return FontChoiceViewModel(
            name =
                Text.Resource(
                    if (selection.isEmpty) R.string.font_picker_stock_option
                    else R.string.font_per_use_case_name
                ),
            details =
                names.takeIf { it.isNotEmpty() }?.let(FontChoiceDetails::FontNames)
                    ?: FontChoiceDetails.Origin(FontOrigin.INCLUDED),
            typefaceFamily = selection.sampleTypefaceFamily(useCases),
        )
    }

    private fun describeFont(family: InstalledFontFamily) =
        FontViewModel(
            pick = PickedFont.Family(family.name),
            typefaceFamily = TypefaceFamily.Named(family.name),
            name = Text.Loaded(family.displayName),
            origin = family.origin,
        )

    @ViewModelScoped
    @AssistedFactory
    interface Factory {
        fun create(viewModelScope: CoroutineScope): FontPickerViewModel
    }
}
