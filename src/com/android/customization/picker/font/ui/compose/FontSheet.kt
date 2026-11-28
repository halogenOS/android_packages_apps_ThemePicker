// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0
package com.android.customization.picker.font.ui.compose

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.compose.theme.PlatformTheme
import com.android.customization.picker.common.ui.compose.LabeledOption
import com.android.customization.picker.common.ui.compose.SectionedSheet
import com.android.customization.picker.common.ui.compose.SectionedSheetEditButton
import com.android.customization.picker.common.ui.compose.SectionedSheetFooter
import com.android.customization.picker.common.ui.compose.SectionedSheetHeader
import com.android.customization.picker.common.ui.compose.sectionTitle
import com.android.themepicker.R
import com.android.wallpaper.customization.ui.viewmodel.FontChoiceDetails
import com.android.wallpaper.customization.ui.viewmodel.FontChoiceViewModel
import com.android.wallpaper.customization.ui.viewmodel.FontPickerViewModel
import com.android.wallpaper.customization.ui.viewmodel.FontReadState
import com.android.wallpaper.customization.ui.viewmodel.FontSectionViewModel
import com.android.wallpaper.customization.ui.viewmodel.FontUseCaseDraft
import com.android.wallpaper.customization.ui.viewmodel.FontViewModel
import com.android.wallpaper.customization.ui.viewmodel.TypefaceFamily
import com.android.wallpaper.customization.ui.viewmodel.label
import custom.graphics.fonts.FontSelection

internal val FontTileSize = 64.dp
private val FontTileCornerRadius = 20.dp

/**
 * The Font sheet: fonts in sections, the header with the previewed choice and the row that installs
 * fonts. [onInstallFont] is `null` where the picker cannot open files. The page that sets a font
 * per use case opens in place of the sheet, and its controls do nothing while [isApplying].
 */
@Composable
fun FontSheet(
    viewModel: FontPickerViewModel,
    onInstallFont: (() -> Unit)?,
    isApplying: Boolean,
    modifier: Modifier = Modifier,
) {
    val draft: FontUseCaseDraft? by viewModel.useCaseEditor.draft.collectAsStateWithLifecycle()

    PlatformTheme {
        AnimatedContent(
            targetState = draft,
            contentKey = { it != null },
            transitionSpec = { fadeIn() togetherWith fadeOut() },
        ) { shownDraft ->
            if (shownDraft == null) {
                FontListSheet(
                    viewModel = viewModel,
                    onInstallFont = onInstallFont,
                    modifier = modifier,
                )
            } else {
                FontUseCaseEditor(
                    draft = shownDraft,
                    editor = viewModel.useCaseEditor,
                    installedFonts = viewModel.installedFonts,
                    isOpen = draft != null,
                    isApplying = isApplying,
                    modifier = modifier,
                )
            }
        }
    }
}

@Composable
private fun FontListSheet(
    viewModel: FontPickerViewModel,
    onInstallFont: (() -> Unit)?,
    modifier: Modifier,
) {
    val sections: List<FontSectionViewModel> by
        viewModel.sections.collectAsStateWithLifecycle(initialValue = emptyList())
    val previewedSelection: FontSelection? by
        viewModel.previewedSelection.collectAsStateWithLifecycle()
    val previewedChoice: FontChoiceViewModel? by
        viewModel.previewedChoice.collectAsStateWithLifecycle(initialValue = null)
    val onEditPerUseCase: (() -> Unit)? by
        viewModel.onEditPerUseCase.collectAsStateWithLifecycle(initialValue = null)
    val readState: FontReadState by viewModel.readState.collectAsStateWithLifecycle()
    val choiceHeader: (@Composable () -> Unit)? =
        previewedChoice?.let { { FontSheetHeader(choice = it, onEdit = onEditPerUseCase) } }
    val header: (@Composable () -> Unit)? =
        when (val state = readState) {
            is FontReadState.Failed -> {
                {
                    Column {
                        FontReadFailedRow(
                            isReadingAgain = state.isReadingAgain,
                            onTryAgain = viewModel::refresh,
                        )
                        choiceHeader?.invoke()
                    }
                }
            }
            FontReadState.Reading -> choiceHeader ?: { FontReadingIndicator() }
            FontReadState.Read -> choiceHeader
        }

    SectionedSheet(
        optionSize = FontTileSize,
        header = header,
        footer = { InstallFontRow(onInstallFont) },
        modifier = modifier,
    ) {
        fontSections(
            sections = sections,
            isSelected = { it.allTextSelection == previewedSelection },
            onClick = viewModel::previewFont,
        )
    }
}

/**
 * The state of a failed read of the fonts, with the button that reads them again, or the progress
 * of that read while [isReadingAgain]. The row keeps the touch height of the button either way.
 */
@Composable
private fun FontReadFailedRow(isReadingAgain: Boolean, onTryAgain: () -> Unit) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(start = 20.dp, end = 16.dp, top = 8.dp)
                .heightIn(min = LocalMinimumInteractiveComponentSize.current),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = stringResource(R.string.font_picker_load_failed),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        if (isReadingAgain) {
            FontReadProgress()
        } else {
            TextButton(onClick = onTryAgain) {
                Text(stringResource(com.android.wallpaper.R.string.try_again))
            }
        }
    }
}

/** The progress of the first read of the fonts, in the place of the header. */
@Composable
private fun FontReadingIndicator() {
    Box(
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
        contentAlignment = Alignment.Center,
    ) {
        FontReadProgress()
    }
}

@Composable
private fun FontReadProgress() {
    CircularProgressIndicator(
        modifier = Modifier.size(24.dp),
        color = MaterialTheme.colorScheme.onSurface,
        strokeWidth = 2.5.dp,
    )
}

/** The header of the sheet, with the pencil that opens the page where [onEdit] is not `null`. */
@Composable
private fun FontSheetHeader(choice: FontChoiceViewModel, onEdit: (() -> Unit)?) {
    SectionedSheetHeader(
        name = choice.name?.asComposeString(),
        details = choice.details?.let { fontChoiceDetailsText(it) },
        sample = { FontSample(typefaceFamily = choice.typefaceFamily, fontSize = 30.sp) },
        action =
            onEdit?.let { edit ->
                @Composable {
                    SectionedSheetEditButton(
                        onClick = edit,
                        description = stringResource(R.string.font_per_use_case_open),
                    )
                }
            },
    )
}

@Composable
private fun fontChoiceDetailsText(details: FontChoiceDetails): String =
    when (details) {
        is FontChoiceDetails.Origin -> stringResource(details.origin.label())
        is FontChoiceDetails.FontNames -> {
            val separator = stringResource(R.string.font_name_separator)
            details.names.map { it.asComposeString() }.joinToString(separator)
        }
    }

internal fun LazyGridScope.fontSections(
    sections: List<FontSectionViewModel>,
    isSelected: (FontViewModel) -> Boolean,
    onClick: (FontViewModel) -> Unit,
    isEnabled: Boolean = true,
) {
    sections.forEach { section ->
        sectionTitle(key = section.origin) { stringResource(section.origin.label()) }
        items(section.fonts) { font ->
            FontTile(
                font = font,
                isSelected = isSelected(font),
                isEnabled = isEnabled,
                onClick = { onClick(font) },
            )
        }
    }
}

@Composable
private fun FontTile(
    font: FontViewModel,
    isSelected: Boolean,
    isEnabled: Boolean,
    onClick: () -> Unit,
) {
    LabeledOption(
        label = font.name.asComposeString(),
        isSelected = isSelected,
        onClick = onClick,
        size = FontTileSize,
        cornerRadius = FontTileCornerRadius,
        enabled = isEnabled,
    ) {
        Box(
            modifier = it.background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center,
        ) {
            FontSample(typefaceFamily = font.typefaceFamily, fontSize = 28.sp)
        }
    }
}

/**
 * A short text in [typefaceFamily]. Screen readers skip it, since the name of the font comes with
 * it.
 */
@Composable
private fun FontSample(typefaceFamily: TypefaceFamily, fontSize: TextUnit) {
    Text(
        text = stringResource(R.string.font_sample),
        modifier = Modifier.clearAndSetSemantics {},
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = fontSize,
        fontFamily = rememberFontFamily(typefaceFamily),
        maxLines = 1,
    )
}

@Composable
internal fun rememberFontFamily(typefaceFamily: TypefaceFamily): FontFamily =
    remember(typefaceFamily) { FontFamily(typefaceFamily.createTypeface()) }

@Composable
private fun InstallFontRow(onInstallFont: (() -> Unit)?) {
    val colorScheme = MaterialTheme.colorScheme
    SectionedSheetFooter(
        modifier =
            Modifier.clickable(
                enabled = onInstallFont != null,
                role = Role.Button,
                onClick = { onInstallFont?.invoke() },
            )
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_file_upload_24px),
            contentDescription = null,
            tint = colorScheme.primary,
        )
        Text(
            text = stringResource(R.string.font_picker_install_label),
            color = colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}
