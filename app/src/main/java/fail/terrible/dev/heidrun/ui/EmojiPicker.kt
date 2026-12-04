/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
* Copyright (C) 2026 Heidrun contributors
*
* This program is free software: you can redistribute it and/or modify
* it under the terms of the GNU General Public License as published by
* the Free Software Foundation, either version 3 of the License, or
* (at your option) any later version.
*
* This program is distributed in the hope that it will be useful,
* but WITHOUT ANY WARRANTY; without even the implied warranty of
* MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
* GNU General Public License for more details.
*
* You should have received a copy of the GNU General Public License
* along with this program.  If not, see <http://www.gnu.org/licenses/>.
*/

package fail.terrible.dev.heidrun.ui

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.ui.kit.ChoicePicker
import fail.terrible.dev.heidrun.ui.kit.FieldKind
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.announcedWhenSettled
import fail.terrible.dev.heidrun.ui.kit.focusHighlight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Recently picked emoji, newest first, kept on this device only. */
internal object EmojiRecents {
    private const val PREFS = "heidrun_emoji"
    private const val KEY = "recent"
    private const val MAX = 32
    private const val SEP = "\u001f"

    fun load(ctx: Context): List<String> =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?.split(SEP)?.filter { it.isNotEmpty() }.orEmpty()

    fun add(ctx: Context, emoji: String): List<String> {
        val next = (listOf(emoji) + load(ctx).filter { it != emoji }).take(MAX)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, next.joinToString(SEP)).apply()
        return next
    }

    /**
     * The skin tone 1.9.3 kept here, before it went into settings and backups, taken out so it's
     * moved once; null when there's none.
     */
    fun takeOldTone(ctx: Context): Int? {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.contains(TONE)) return null
        val tone = prefs.getInt(TONE, 0).coerceIn(0, 5)
        prefs.edit().remove(TONE).apply()
        return tone
    }

    private const val TONE = "tone"
}

/** The skin tones to choose from, none first, as CLDR names them. */
private val TONE_LABELS = listOf(
    R.string.emoji_tone_none, R.string.emoji_tone_light, R.string.emoji_tone_medium_light,
    R.string.emoji_tone_medium, R.string.emoji_tone_medium_dark, R.string.emoji_tone_dark,
)

/**
 * Emoji picker in a bottom sheet: a search field, then recently used, then a page per category.
 * Typing in the field puts the emoji that match in place of the pages; clearing it brings them
 * back. Each pick goes to [onPick] and the sheet stays open for more. [tone] is the skin tone
 * setting, which [onTone] changes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmojiPickerSheet(onPick: (String) -> Unit, onDismiss: () -> Unit, tone: Int = 0, onTone: (Int) -> Unit = {}) {
    val ctx = LocalContext.current
    var recents by remember { mutableStateOf(EmojiRecents.load(ctx)) }
    var tab by remember { mutableIntStateOf(if (recents.isEmpty()) 1 else 0) }
    var query by remember { mutableStateOf("") }
    // A tone chosen in 1.9.3, kept on the phone only then, goes into settings.
    LaunchedEffect(Unit) { EmojiRecents.takeOldTone(ctx)?.let { if (tone == 0) onTone(it) } }
    // Names follow the app's language, with English as well.
    val lang = LocalConfiguration.current.locales[0].language
    val data by produceState(EmojiAssets.cached(lang), lang) {
        if (value == null) value = withContext(Dispatchers.Default) { EmojiAssets.load(ctx, lang) }
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val recentLabel = stringResource(R.string.emoji_recent)
    // Named as a pane, so the screen reader says which sheet opened.
    val sheetTitle = stringResource(R.string.chat_cd_emoji)
    ModalBottomSheet(
        modifier = Modifier.semantics { paneTitle = sheetTitle },
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets(0) },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            KitField(
                value = query,
                onValueChange = { query = it },
                label = stringResource(R.string.emoji_search),
                modifier = Modifier.padding(horizontal = 8.dp),
                kind = FieldKind.PLAIN,
                imeAction = ImeAction.Done,
                onImeAction = { keyboard?.hide() },
                leadingIcon = Icons.Filled.Search,
            )
            // Emoji that come in skin tones are shown and typed in this one.
            ChoicePicker(
                label = stringResource(R.string.emoji_tone),
                choices = TONE_LABELS.mapIndexed { i, res -> i to stringResource(res) },
                current = tone,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                onPick = onTone,
            )
            val searching = query.isNotBlank()
            val found = if (searching) {
                remember(data, query) { data?.search(query).orEmpty() }
            } else {
                SecondaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
                    Tab(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        modifier = Modifier
                            .focusHighlight()
                            .semantics { contentDescription = recentLabel },
                        text = { Text("🕘", fontSize = 20.sp, modifier = Modifier.clearAndSetSemantics {}) },
                    )
                    EMOJI_PAGES.forEachIndexed { i, page ->
                        val label = stringResource(page.labelRes)
                        Tab(
                            selected = tab == i + 1,
                            onClick = { tab = i + 1 },
                            modifier = Modifier
                                .focusHighlight()
                                .semantics { contentDescription = label },
                            // The glyph is decoration: the tab's label already names it, and both were read.
                            text = { Text(page.tab, fontSize = 20.sp, modifier = Modifier.clearAndSetSemantics {}) },
                        )
                    }
                }
                if (tab == 0) recents else data?.pages?.get(EMOJI_PAGES[tab - 1].key).orEmpty()
            }
            // Recently used are as they were picked.
            val shown = if (searching || tab != 0) {
                remember(found, tone, data) { data?.let { d -> found.map { d.toned(it, tone) } } ?: found }
            } else found
            if (searching && shown.isNotEmpty()) {
                // How many matched, read out once typing pauses.
                val count = stringResource(R.string.settings_search_count, shown.size)
                Text(
                    count,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).announcedWhenSettled(count),
                )
            }
            if (shown.isEmpty()) {
                Box(Modifier.fillMaxWidth().height(280.dp), contentAlignment = Alignment.Center) {
                    // Nothing while a page is still loading.
                    val empty = when {
                        searching && data != null -> stringResource(R.string.emoji_search_none)
                        !searching && tab == 0 -> stringResource(R.string.emoji_recent_empty)
                        else -> null
                    }
                    if (empty != null) {
                        Text(
                            empty,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = if (searching) Modifier.announcedWhenSettled(empty) else Modifier,
                        )
                    }
                }
            } else {
                // Cells grow with the font size, so large text doesn't clip the emoji, and are
                // never smaller than a 48dp touch target.
                val cell = (46.dp * LocalDensity.current.fontScale).coerceAtLeast(48.dp)
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(cell),
                    modifier = Modifier.fillMaxWidth().height(280.dp).padding(horizontal = 8.dp),
                ) {
                    items(shown, key = { it }) { e ->
                        Box(
                            Modifier
                                .size(cell)
                                .focusHighlight(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button) {
                                    recents = EmojiRecents.add(ctx, e)
                                    onPick(e)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(e, fontSize = 26.sp)
                        }
                    }
                }
            }
        }
    }
}
