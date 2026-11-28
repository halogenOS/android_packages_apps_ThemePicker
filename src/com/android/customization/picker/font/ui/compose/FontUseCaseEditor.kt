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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.customization.picker.common.ui.compose.DrillDownFloatingSheet
import com.android.customization.picker.common.ui.compose.ProvideAnimatedColorScheme
import com.android.customization.picker.common.ui.compose.SectionedOptionGrid
import com.android.customization.picker.common.ui.compose.sheetScrollingPartMaxHeight
import com.android.themepicker.R
import com.android.wallpaper.customization.ui.viewmodel.FontPreviewViewModel
import com.android.wallpaper.customization.ui.viewmodel.FontUseCaseDraft
import com.android.wallpaper.customization.ui.viewmodel.FontUseCaseEditorViewModel
import com.android.wallpaper.customization.ui.viewmodel.FontUseCaseFont
import com.android.wallpaper.customization.ui.viewmodel.FontUseCaseRowViewModel
import com.android.wallpaper.customization.ui.viewmodel.FontViewModel
import com.android.wallpaper.customization.ui.viewmodel.TypefaceFamily
import com.android.wallpaper.customization.ui.viewmodel.sectionsOf
import custom.graphics.fonts.FontUseCase
import kotlinx.coroutines.flow.Flow

/**
 * The page that sets a font per use case, and in its place the font list of one use case. Back
 * reaches it only while [isOpen]. While [isApplying], its controls do nothing.
 */
@Composable
internal fun FontUseCaseEditor(
    draft: FontUseCaseDraft,
    editor: FontUseCaseEditorViewModel,
    installedFonts: Flow<List<FontViewModel>>,
    isOpen: Boolean,
    isApplying: Boolean,
    modifier: Modifier,
) {
    val fonts: List<FontViewModel> by
        installedFonts.collectAsStateWithLifecycle(initialValue = emptyList())

    ProvideAnimatedColorScheme {
        AnimatedContent(
            targetState = draft.openUseCase?.useCase,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
        ) { openUseCase ->
            if (openUseCase == null) {
                FontUseCasePage(
                    draft = draft,
                    fonts = fonts,
                    editor = editor,
                    isOpen = isOpen && draft.openUseCase == null,
                    isEnabled = !isApplying,
                    modifier = modifier,
                )
            } else {
                UseCaseFontList(
                    draft = draft,
                    useCase = openUseCase,
                    fonts = fonts,
                    editor = editor,
                    isOpen = isOpen && draft.openUseCase?.useCase == openUseCase,
                    isEnabled = !isApplying,
                    modifier = modifier,
                )
            }
        }
    }
}

@Composable
private fun FontUseCasePage(
    draft: FontUseCaseDraft,
    fonts: List<FontViewModel>,
    editor: FontUseCaseEditorViewModel,
    isOpen: Boolean,
    isEnabled: Boolean,
    modifier: Modifier,
) {
    val rows: List<FontUseCaseRowViewModel> = remember(draft, fonts) { draft.rows(fonts) }

    DrillDownFloatingSheet(
        isOpen = isOpen,
        onCancel = editor::close,
        onConfirm = editor::keep,
        cancelDescription = stringResource(R.string.font_per_use_case_undo),
        confirmDescription = stringResource(R.string.font_per_use_case_keep),
        modifier = modifier,
        isConfirmEnabled = isEnabled,
        isCancelEnabled = isEnabled,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            FontPageTitle(stringResource(R.string.font_per_use_case_title))
            FontPreview(draft.preview)
            Column(
                modifier =
                    Modifier.heightIn(max = sheetScrollingPartMaxHeight())
                        .clip(RoundedCornerShape(16.dp))
                        .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                rows.forEach { row ->
                    UseCaseRow(
                        row = row,
                        isEnabled = isEnabled,
                        onClick = { editor.open(row.useCase) },
                    )
                }
            }
        }
    }
}

@Composable
private fun UseCaseRow(row: FontUseCaseRowViewModel, isEnabled: Boolean, onClick: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .background(colorScheme.surfaceContainer)
                .clickable(enabled = isEnabled, role = Role.Button, onClick = onClick)
                .heightIn(min = 48.dp)
                .padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = row.useCase.label.toString(),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = colorScheme.onSurface,
        )
        row.font?.let { font ->
            Text(
                text = useCaseFontText(font),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            painter =
                painterResource(
                    com.android.settingslib.widget.theme.R.drawable
                        .settingslib_expressive_icon_chevron
                ),
            contentDescription = null,
            tint = colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun useCaseFontText(font: FontUseCaseFont): String =
    when (font) {
        is FontUseCaseFont.Picked -> font.name.asComposeString()
        is FontUseCaseFont.Default ->
            font.defaultName?.let {
                stringResource(R.string.font_use_case_default, it.asComposeString())
            } ?: stringResource(R.string.font_picker_stock_option)
    }

/** The fonts of [useCase], where a tap previews the font for that use case at once. */
@Composable
private fun UseCaseFontList(
    draft: FontUseCaseDraft,
    useCase: FontUseCase,
    fonts: List<FontViewModel>,
    editor: FontUseCaseEditorViewModel,
    isOpen: Boolean,
    isEnabled: Boolean,
    modifier: Modifier,
) {
    val sections =
        remember(draft, useCase, fonts) {
            sectionsOf(TypefaceFamily.of(draft.defaultFamilyOf(useCase)), fonts)
        }
    val pick = draft.pickFor(useCase)
    val label = useCase.label.toString()

    DrillDownFloatingSheet(
        isOpen = isOpen,
        onCancel = editor::undoUseCase,
        onConfirm = editor::keepUseCase,
        cancelDescription = stringResource(R.string.font_use_case_undo),
        confirmDescription = stringResource(R.string.font_use_case_keep),
        modifier = modifier,
        isConfirmEnabled = isEnabled,
        isCancelEnabled = isEnabled,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(top = 18.dp)) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                FontPageTitle(stringResource(R.string.font_use_case_list_title, label))
                FontPreview(draft.previewOf(useCase))
            }
            SectionedOptionGrid(optionSize = FontTileSize) {
                fontSections(
                    sections = sections,
                    isSelected = { it.pick == pick },
                    onClick = { editor.pick(it.pick) },
                    isEnabled = isEnabled,
                )
            }
        }
    }
}

@Composable
private fun FontPageTitle(text: String) {
    Text(
        text = text,
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun FontPreview(preview: FontPreviewViewModel) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colorScheme.surfaceContainer)
                .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.font_sample_title),
            style = MaterialTheme.typography.headlineSmall,
            fontFamily = rememberFontFamily(preview.title),
            color = colorScheme.onSurface,
        )
        Text(
            text = stringResource(R.string.font_sample_body),
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = rememberFontFamily(preview.body),
            color = colorScheme.onSurfaceVariant,
        )
    }
}
