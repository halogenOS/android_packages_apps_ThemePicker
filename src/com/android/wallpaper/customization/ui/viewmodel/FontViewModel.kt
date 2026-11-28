// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0
package com.android.wallpaper.customization.ui.viewmodel

import android.graphics.Typeface
import androidx.annotation.StringRes
import com.android.customization.picker.font.shared.model.FontOrigin
import com.android.themepicker.R
import com.android.wallpaper.picker.common.text.ui.viewmodel.Text
import custom.graphics.fonts.FontSelection
import custom.graphics.fonts.FontUseCase

/** A font the user can pick: the default of what it is picked for, or an installed family. */
sealed interface PickedFont {
    data object Default : PickedFont

    data class Family(val name: String) : PickedFont
}

/** A family that draws text: a font family the system knows, or the stock font. */
sealed interface TypefaceFamily {
    fun createTypeface(): Typeface

    data class Named(val name: String) : TypefaceFamily {
        override fun createTypeface(): Typeface = Typeface.create(name, Typeface.NORMAL)
    }

    /**
     * The stock font as the system ships it. Taken from the font map, since a name resolves through
     * the font overlay of the user in this process.
     */
    data object Stock : TypefaceFamily {
        override fun createTypeface(): Typeface =
            Typeface.getSystemFontMap()[Typeface.DEFAULT_FAMILY] ?: Typeface.DEFAULT
    }

    companion object {
        /** The family that draws text set in [family], where `null` stands for the stock font. */
        fun of(family: String?): TypefaceFamily = family?.let(::Named) ?: Stock
    }
}

/**
 * The font [kind] draws in under this selection, with the defaults of [useCases], as the system
 * resolves it; `null` for the stock font.
 */
fun FontSelection.familyFor(kind: FontUseCase.Kind, useCases: List<FontUseCase>): String? =
    getFamilyFor(kind) { defaultKind -> useCases.first { it.kind == defaultKind }.defaultFamily }

fun FontSelection.typefaceFamilyFor(
    kind: FontUseCase.Kind,
    useCases: List<FontUseCase>,
): TypefaceFamily = TypefaceFamily.of(familyFor(kind, useCases))

fun FontSelection.sampleTypefaceFamily(useCases: List<FontUseCase>): TypefaceFamily =
    typefaceFamilyFor(FontUseCase.Kind.TITLES, useCases)

data class FontViewModel(
    val pick: PickedFont,
    /** The family that draws the sample of the font. */
    val typefaceFamily: TypefaceFamily,
    val name: Text,
    val origin: FontOrigin,
) {
    val allTextSelection: FontSelection
        get() =
            when (pick) {
                PickedFont.Default -> FontSelection.EMPTY
                is PickedFont.Family -> FontSelection.forAllText(pick.name)
            }

    companion object {
        /** The Default tile, with its sample drawn in [typefaceFamily]. */
        fun defaultFont(typefaceFamily: TypefaceFamily) =
            FontViewModel(
                pick = PickedFont.Default,
                typefaceFamily = typefaceFamily,
                name = Text.Resource(R.string.font_picker_stock_option),
                origin = FontOrigin.INCLUDED,
            )
    }
}

data class FontSectionViewModel(val origin: FontOrigin, val fonts: List<FontViewModel>)

/**
 * The Default tile, its sample drawn in [defaultTypefaceFamily], and [fonts], in sections by
 * origin, in the order of [FontOrigin.sectionRank], without empty ones.
 */
fun sectionsOf(
    defaultTypefaceFamily: TypefaceFamily,
    fonts: List<FontViewModel>,
): List<FontSectionViewModel> =
    (listOf(FontViewModel.defaultFont(defaultTypefaceFamily)) + fonts)
        .groupBy { it.origin }
        .toSortedMap(compareBy { it.sectionRank })
        .map { (origin, sectionFonts) ->
            FontSectionViewModel(origin = origin, fonts = sectionFonts)
        }

/** The name of [pick] among these fonts, or `null` for a family none of them is. */
fun List<FontViewModel>.nameOf(pick: PickedFont): Text? =
    when (pick) {
        PickedFont.Default -> Text.Resource(R.string.font_picker_stock_option)
        is PickedFont.Family -> firstOrNull { it.pick == pick }?.name
    }

/**
 * What a selection sets, as the Font sheet header and the Font entry of the Style page name it.
 * [name] and [details] are `null` for a font for all text of no known name.
 */
data class FontChoiceViewModel(
    val name: Text?,
    val details: FontChoiceDetails?,
    /** The family that draws the sample of the choice. */
    val typefaceFamily: TypefaceFamily,
)

/** The line under the name of a [FontChoiceViewModel]. */
sealed interface FontChoiceDetails {
    /** One font for all text, from [origin]. */
    data class Origin(val origin: FontOrigin) : FontChoiceDetails

    /** The fonts the choice draws text in, each once, in the order of the use cases. */
    data class FontNames(val names: List<Text>) : FontChoiceDetails
}

/** The title of the section of fonts of this origin, also shown under the name of each font. */
@StringRes
fun FontOrigin.label(): Int =
    when (this) {
        FontOrigin.INSTALLED_BY_USER -> R.string.font_origin_installed_by_user
        FontOrigin.INCLUDED -> R.string.font_origin_included
    }
