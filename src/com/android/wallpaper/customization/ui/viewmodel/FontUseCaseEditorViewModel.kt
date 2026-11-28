// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0
package com.android.wallpaper.customization.ui.viewmodel

import com.android.wallpaper.picker.common.text.ui.viewmodel.Text
import custom.graphics.fonts.FontSelection
import custom.graphics.fonts.FontUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The fonts set on the Font per use case page, before ✓ makes them the previewed selection. */
data class FontUseCaseDraft(
    /** The use cases the system lists, in its order, one row each. */
    val useCases: List<FontUseCase>,
    /** The font each use case had when the page opened. */
    val openedFamilies: Map<FontUseCase.Kind, String>,
    /**
     * The font picked for each use case. A use case left out draws in the font
     * [FontSelection.getFamilyFor] gives it.
     */
    val families: Map<FontUseCase.Kind, String> = openedFamilies,
    /**
     * The use case whose font list is open in place of the page, or `null` while the page shows.
     */
    val openUseCase: OpenUseCase? = null,
) {
    val selection: FontSelection
        get() = FontSelection.fromRows(families)

    /**
     * The selection of the page once a row changed, `null` while every row holds the font it opened
     * with.
     */
    val editedSelection: FontSelection?
        get() = selection.takeIf { families != openedFamilies }

    val preview: FontPreviewViewModel
        get() =
            FontPreviewViewModel(
                title = selection.typefaceFamilyFor(FontUseCase.Kind.TITLES, useCases),
                body = selection.typefaceFamilyFor(FontUseCase.Kind.BODY, useCases),
            )

    fun previewOf(useCase: FontUseCase): FontPreviewViewModel =
        selection.typefaceFamilyFor(useCase.kind, useCases).let {
            FontPreviewViewModel(title = it, body = it)
        }

    /** The font [useCase] draws in at Default, given the fonts of the other rows. */
    fun defaultFamilyOf(useCase: FontUseCase): String? =
        withPick(useCase, PickedFont.Default).selection.familyFor(useCase.kind, useCases)

    fun pickFor(useCase: FontUseCase): PickedFont =
        families[useCase.kind]?.let(PickedFont::Family) ?: PickedFont.Default

    /** A row for each use case, with the name of its font among [fonts]. */
    fun rows(fonts: List<FontViewModel>): List<FontUseCaseRowViewModel> =
        useCases.map { useCase ->
            FontUseCaseRowViewModel(
                useCase = useCase,
                font =
                    when (val pick = pickFor(useCase)) {
                        PickedFont.Default ->
                            FontUseCaseFont.Default(
                                defaultFamilyOf(useCase)?.let {
                                    fonts.nameOf(PickedFont.Family(it))
                                }
                            )
                        is PickedFont.Family -> fonts.nameOf(pick)?.let(FontUseCaseFont::Picked)
                    },
            )
        }

    fun open(useCase: FontUseCase) =
        copy(openUseCase = OpenUseCase(useCase, pickBeforeOpen = pickFor(useCase)))

    fun pick(font: PickedFont) = openUseCase?.let { withPick(it.useCase, font) } ?: this

    fun keepOpenUseCase() = copy(openUseCase = null)

    fun undoOpenUseCase() =
        (openUseCase?.let { withPick(it.useCase, it.pickBeforeOpen) } ?: this).copy(
            openUseCase = null
        )

    private fun withPick(useCase: FontUseCase, pick: PickedFont) =
        copy(
            families =
                when (pick) {
                    PickedFont.Default -> families - useCase.kind
                    is PickedFont.Family -> families + (useCase.kind to pick.name)
                }
        )

    companion object {
        /** The page on [selection], where a font for all text starts on every use case. */
        fun of(selection: FontSelection, useCases: List<FontUseCase>) =
            FontUseCaseDraft(useCases = useCases, openedFamilies = selection.toUseCaseFamilies())
    }
}

/** A use case whose font list is open, with the font it had when opened, which ✕ brings back. */
data class OpenUseCase(val useCase: FontUseCase, val pickBeforeOpen: PickedFont)

/** The two sample lines of the font preview, each with the family that draws it. */
data class FontPreviewViewModel(val title: TypefaceFamily, val body: TypefaceFamily)

/**
 * A row of the Font per use case page: the use case and its font, `null` while the picked font has
 * no known name.
 */
data class FontUseCaseRowViewModel(val useCase: FontUseCase, val font: FontUseCaseFont?)

sealed interface FontUseCaseFont {
    data class Picked(val name: Text) : FontUseCaseFont

    /**
     * No pick: the use case draws in the font it falls back to, named [defaultName], `null` for the
     * stock font.
     */
    data class Default(val defaultName: Text?) : FontUseCaseFont
}

/**
 * The Font per use case page and the font list of one use case, which edit a copy of the previewed
 * selection. ✓ on the page hands the edited selection to [onKeep].
 */
class FontUseCaseEditorViewModel(private val onKeep: (FontSelection) -> Unit) {
    private val _draft = MutableStateFlow<FontUseCaseDraft?>(null)
    /** The fonts open on the page, or `null` while the page is closed. */
    val draft = _draft.asStateFlow()

    fun start(selection: FontSelection, useCases: List<FontUseCase>) {
        _draft.value = FontUseCaseDraft.of(selection, useCases)
    }

    fun open(useCase: FontUseCase) = _draft.update { it?.open(useCase) }

    fun pick(font: PickedFont) = _draft.update { it?.pick(font) }

    fun keepUseCase() = _draft.update { it?.keepOpenUseCase() }

    fun undoUseCase() = _draft.update { it?.undoOpenUseCase() }

    fun keep() {
        _draft.value?.editedSelection?.let(onKeep)
        close()
    }

    fun close() {
        _draft.value = null
    }
}
