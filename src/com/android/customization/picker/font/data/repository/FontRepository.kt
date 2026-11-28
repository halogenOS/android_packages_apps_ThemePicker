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

package com.android.customization.picker.font.data.repository

import android.content.Context
import android.graphics.fonts.FontManager
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.ServiceSpecificException
import android.util.Log
import com.android.customization.picker.font.shared.model.FontOrigin
import com.android.customization.picker.font.shared.model.InstalledFontFamily
import com.android.wallpaper.picker.di.modules.BackgroundDispatcher
import custom.graphics.fonts.FontSelection
import custom.graphics.fonts.FontSelectionManager
import custom.graphics.fonts.FontSelectionSaveResult
import custom.graphics.fonts.FontUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * Single source of truth for the user's installed custom font families, the use cases the system
 * sets fonts for and the fonts the user saved for them.
 *
 * The framework does not expose a reactive channel for overlay state, so mutations flow through
 * this class and update [installedFamilies] / [selection] in-place.
 */
@Singleton
class FontRepository
@Inject
constructor(
    @ApplicationContext private val context: Context,
    @BackgroundDispatcher private val bgDispatcher: CoroutineDispatcher,
) {

    private val fontManager: FontManager? = context.getSystemService(FontManager::class.java)

    private val fontSelectionManager: FontSelectionManager? = FontSelectionManager.find()

    private val _installedFamilies = MutableStateFlow<List<String>?>(null)
    /** The names of the installed families, `null` until read. */
    val installedFamilies: StateFlow<List<String>?> = _installedFamilies.asStateFlow()

    private val _useCases = MutableStateFlow<List<FontUseCase>?>(null)
    /** The use cases the system sets fonts for, in the order it shows them; `null` until read. */
    val useCases: StateFlow<List<FontUseCase>?> = _useCases.asStateFlow()

    private val _selection = MutableStateFlow<FontSelection?>(null)
    /** The saved fonts: one for all text, one per use case, or none; `null` until read. */
    val selection: StateFlow<FontSelection?> = _selection.asStateFlow()

    // Maps the name of each font family provided by a font package preinstalled on the system
    // image to the label of that package. The framework returns only font packages.
    private val displayNames = MutableStateFlow<Map<String, String>>(emptyMap())

    /** The installed families, each with its display name and origin, `null` until read. */
    val families: Flow<List<InstalledFontFamily>?> =
        combine(installedFamilies, displayNames) { families, names ->
            families?.map { family ->
                val shippedName = names[family]
                InstalledFontFamily(
                    name = family,
                    displayName = shippedName ?: family,
                    origin =
                        if (shippedName != null) FontOrigin.INCLUDED
                        else FontOrigin.INSTALLED_BY_USER,
                )
            }
        }

    /**
     * Reads the installed fonts, the use cases and the saved selection. A read that fails keeps the
     * value read before and is logged; the result is the first failure.
     */
    suspend fun refresh(): Result<Unit> =
        withContext(bgDispatcher) {
            listOf(
                    withFontManager { manager ->
                        read(_installedFamilies) { manager.customFontFamilyNames }
                    },
                    withFontManager { manager ->
                        read(displayNames) { manager.customFontFamilyDisplayNames }
                    },
                    withFontSelectionManager { manager ->
                        read(_useCases) { manager.getFontUseCases() }
                    },
                    readSelection(),
                )
                .firstOrNull { it.isFailure } ?: Result.success(Unit)
        }

    suspend fun setSelection(selection: FontSelection): Result<Unit> =
        withContext(bgDispatcher) {
            withFontSelectionManager { manager ->
                runCatching { manager.setFontSelection(selection).requireSaved() }
                    .onSuccess { _selection.value = selection }
                    .onFailure { e -> Log.e(TAG, "setSelection: failed", e) }
            }
        }

    /** Removes [familyName]; the saved selection is read again, since the system drops it there. */
    suspend fun remove(familyName: String): Result<Unit> =
        withContext(bgDispatcher) {
            withFontManager { manager ->
                runCatching { manager.removeCustomFontFamily(familyName).requireSuccess() }
                    .onSuccess {
                        _installedFamilies.update { families ->
                            families?.filterNot { it == familyName }
                        }
                        readSelection()
                    }
            }
        }

    /**
     * Install a single font file pointed at by [uri], clustering it into a family by its embedded
     * typographic family name (augmenting an existing family of that name if present).
     *
     * Returns the resolved family name on success.
     */
    suspend fun installFromUri(uri: Uri): Result<String> =
        installFromUris(listOf(uri)).map { it.first() }

    /**
     * Install one or more font files at once. Each file is clustered into a family by its embedded
     * family name; variants sharing a family (e.g. Regular + Bold) are merged into one. Returns the
     * names of the families that were created or augmented.
     */
    suspend fun installFromUris(uris: List<Uri>): Result<List<String>> =
        withContext(bgDispatcher) {
            withFontManager { manager ->
                Log.d(TAG, "installFromUris: streaming ${uris.size} file(s) through pipes")
                runCatching { installStreams(manager, uris.map { uri -> { openFontStream(uri) } }) }
                    .onFailure { e -> Log.e(TAG, "installFromUris: failed", e) }
            }
        }

    /**
     * Install every font file contained in the ZIP archive at [uri]. Entries that are not font
     * files are ignored. The clustered families are returned.
     */
    suspend fun installFromZip(uri: Uri): Result<List<String>> =
        withContext(bgDispatcher) {
            withFontManager { manager ->
                Log.d(TAG, "installFromZip: expanding $uri")
                runCatching {
                        val fonts = readFontEntriesFromZip(uri)
                        if (fonts.isEmpty()) {
                            throw IOException("No font files found in archive")
                        }
                        installStreams(
                            manager,
                            fonts.map { bytes -> { ByteArrayInputStream(bytes) } },
                        )
                    }
                    .onFailure { e -> Log.e(TAG, "installFromZip: failed", e) }
            }
        }

    /** A failed read leaves [state] as it was. */
    private inline fun <T> read(state: MutableStateFlow<T>, readValue: () -> T): Result<Unit> =
        runCatching(readValue)
            .map { value -> state.value = value }
            .onFailure { e -> Log.e(TAG, "Reading the fonts failed", e) }

    private fun readSelection(): Result<Unit> = withFontSelectionManager { manager ->
        read(_selection) { manager.getFontSelection() }
    }

    private inline fun <T> withFontManager(block: (FontManager) -> Result<T>): Result<T> =
        fontManager?.let(block) ?: Result.failure(IllegalStateException("FontManager unavailable"))

    private inline fun <T> withFontSelectionManager(
        block: (FontSelectionManager) -> Result<T>
    ): Result<T> =
        fontSelectionManager?.let(block)
            ?: Result.failure(IllegalStateException("FontSelectionManager unavailable"))

    private fun Int.requireSuccess() {
        if (this != FontManager.RESULT_SUCCESS) throw ServiceSpecificException(this)
    }

    private fun FontSelectionSaveResult.requireSaved() {
        check(this == FontSelectionSaveResult.SAVED) { "The font selection was not saved: $this" }
    }

    private fun openFontStream(uri: Uri): InputStream =
        context.contentResolver.openInputStream(uri)
            ?: throw IOException("openInputStream returned null for $uri")

    /** Reads the font-file entries out of a ZIP archive into memory. Font files are small. */
    private fun readFontEntriesFromZip(uri: Uri): List<ByteArray> {
        val fonts = mutableListOf<ByteArray>()
        ZipInputStream(openFontStream(uri)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && hasFontExtension(entry.name)) {
                    fonts.add(zip.readBytes())
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return fonts
    }

    private fun hasFontExtension(name: String): Boolean =
        FONT_EXTENSIONS.any { name.substringAfterLast('.', "").equals(it, ignoreCase = true) }

    /**
     * Streams each font source through its own anonymous pipe and hands the read ends to the
     * framework in a single batch install.
     *
     * The font bytes are streamed through pipes rather than handing the original URIs' file
     * descriptors to system_server. An original FD is anchored on the source inode (e.g. a file on
     * `/sdcard`, labelled `fuse:s0`), and SELinux denies system_server `read` on that label
     * regardless of who opened the FD. By copying through a pipe whose inode carries this app's
     * domain (`appdomain:fifo_file`), system_server reads against an already-allowlisted label.
     *
     * Writers run concurrently because the framework drains the read ends sequentially within one
     * binder call and pipe buffers are bounded — a writer whose reader has not been reached yet
     * blocks until then, so they must all be in flight at once.
     */
    private suspend fun installStreams(
        manager: FontManager,
        streams: List<() -> InputStream>,
    ): List<String> = coroutineScope {
        val pipes = streams.map { ParcelFileDescriptor.createReliablePipe() }
        val readSides = pipes.map { it[0] }

        val writers =
            pipes.mapIndexed { index, pipe ->
                val writeSide = pipe[1]
                async(bgDispatcher) {
                    try {
                        FileOutputStream(writeSide.fileDescriptor).use { out ->
                            streams[index]().use { it.copyTo(out) }
                        }
                        writeSide.close()
                    } catch (t: Throwable) {
                        runCatching { writeSide.closeWithError(t.message ?: "font copy failed") }
                        throw t
                    }
                }
            }

        try {
            val families =
                try {
                    manager.installCustomFontFamilyFromFiles(readSides)
                } finally {
                    readSides.forEach { runCatching { it.close() } }
                }
            writers.forEach { it.await() }
            _installedFamilies.update { known -> known?.plus(families)?.distinct() }
            Log.d(TAG, "installStreams: success, families=$families")
            families
        } catch (t: Throwable) {
            writers.forEach { it.cancel() }
            throw t
        }
    }

    companion object {
        private const val TAG = "FontRepository"
        private val FONT_EXTENSIONS = listOf("ttf", "otf", "ttc", "otc")
    }
}
