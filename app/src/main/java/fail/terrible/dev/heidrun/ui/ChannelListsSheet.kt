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

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.quietExtbanFor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Date
import fail.terrible.dev.heidrun.ui.kit.Heading
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.LocalFeedback

/** A channel's ban, quiet, exception and invite lists as a bottom sheet. Moved from ChatScreen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChannelListsSheet(
    canBan: Boolean,
    chanListTab: Int,
    onChanListTabChange: (Int) -> Unit,
    chatTextStyle: androidx.compose.ui.text.TextStyle,
    isChannel: Boolean,
    onSend: (String) -> Unit,
    scope: kotlinx.coroutines.CoroutineScope,
    selBufName: String,
    selNetId: String,
    selNetName: String,
    selected: String,
    showChanListSheet: Boolean,
    onShowChanListSheetChange: (Boolean) -> Unit,
    state: UiState,
) {
    if (showChanListSheet && isChannel) {
        val banTimeFmt =
            remember { java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.MEDIUM) }

        val listModes = state.connections[selNetId]?.listModes ?: "bqeI"
        val supportsExcept = listModes.contains('e')
        val supportsInvex = listModes.contains('I')
        val extbanPrefix = state.connections[selNetId]?.extbanPrefix
        val extbanTypes = state.connections[selNetId]?.extbanTypes
        // Quiets are a +q list, or on servers where +q is the owner, an extban in the ban list:
        // ~q: on UnrealIRCd, m: on InspIRCd and Ergo. Those are set and taken off as bans.
        val quietExtban = if (listModes.contains('q')) null else quietExtbanFor(extbanPrefix, extbanTypes)
        val supportsQuiet = listModes.contains('q') || quietExtban != null
        val accountExtban = state.connections[selNetId]?.accountExtban
        var banInput by remember(selected, chanListTab) { mutableStateOf("") }

        LaunchedEffect(showChanListSheet, listModes) {
            if (!showChanListSheet) return@LaunchedEffect
            // If the currently selected tab isn't supported by this ircd, fall back to bans.
            if (chanListTab == 1 && !supportsQuiet) onChanListTabChange(0)
            if (chanListTab == 2 && !supportsExcept) onChanListTabChange(0)
            if (chanListTab == 3 && !supportsInvex) onChanListTabChange(0)
        }

        fun refreshCurrentList() {
            when (chanListTab) {
                0 -> onSend("/banlist")
                1 -> if (supportsQuiet) onSend("/quietlist") else onSend("/banlist")
                2 -> if (supportsExcept) onSend("/exceptlist") else onSend("/banlist")
                3 -> if (supportsInvex) onSend("/invexlist") else onSend("/banlist")
            }
        }

        LaunchedEffect(showChanListSheet, selected, chanListTab) {
            if (showChanListSheet) refreshCurrentList()
        }

        data class ListUi(
            val title: String,
            val entries: List<fail.terrible.dev.heidrun.BanEntry>,
            val loading: Boolean,
            val removeLabel: String,
            val removeMode: String,
            val refreshCmd: String,
        )

        val ui = when (chanListTab) {
            0 -> ListUi(
                stringResource(R.string.chat_ban_list),
                state.banlists[selected].orEmpty(),
                state.banlistLoading[selected] == true,
                stringResource(R.string.chat_unban),
                "b",
                "/banlist"
            )

            1 -> ListUi(
                stringResource(R.string.chat_quiet_list),
                state.quietlists[selected].orEmpty(),
                state.quietlistLoading[selected] == true,
                stringResource(R.string.chat_unquiet),
                if (quietExtban != null) "b" else "q",
                "/quietlist"
            )

            2 -> ListUi(
                stringResource(R.string.chat_except_list),
                state.exceptlists[selected].orEmpty(),
                state.exceptlistLoading[selected] == true,
                stringResource(R.string.chat_remove),
                "e",
                "/exceptlist"
            )

            else -> ListUi(
                stringResource(R.string.chat_invex_list),
                state.invexlists[selected].orEmpty(),
                state.invexlistLoading[selected] == true,
                stringResource(R.string.chat_remove),
                "I",
                "/invexlist"
            )
        }

        // Insets are handled by the content, not the sheet: see the note on the channel
        // tools sheet above.
        // Named as a pane, so the screen reader says which sheet opened.
        val sheetTitle = ui.title
        ModalBottomSheet(
            modifier = Modifier.semantics { paneTitle = sheetTitle },
            onDismissRequest = { onShowChanListSheetChange(false) },
            contentWindowInsets = { WindowInsets(0) },
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.92f)
                    .padding(16.dp)
                    .navigationBarsPadding()
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Heading(ui.title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = null)
                    if (ui.loading) {
                        val loadingLabel = stringResource(R.string.a11y_loading)
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp).semantics { contentDescription = loadingLabel },
                            strokeWidth = 2.dp
                        )
                    }
                }
                Text("$selNetName, $selBufName", style = MaterialTheme.typography.bodySmall)

                // Get context once, safely inside the composable scope
                val context = LocalContext.current

                val noQuietSupportStr = stringResource(R.string.chat_no_quiet_support)
                val feedback = LocalFeedback.current
                val noExceptSupportStr = stringResource(R.string.chat_no_except_support)
                val noInvexSupportStr = stringResource(R.string.chat_no_invex_support)

                PrimaryTabRow(selectedTabIndex = chanListTab) {
                    Tab(
                        selected = chanListTab == 0,
                        onClick = { onChanListTabChange(0) }
                    ) { Text(stringResource(R.string.chat_bans_title)) }

                    Tab(
                        selected = chanListTab == 1,
                        onClick = {
                            if (supportsQuiet) {
                                onChanListTabChange(1)
                            } else {
                                feedback(noQuietSupportStr)
                                onChanListTabChange(0)
                            }
                        }
                    ) { Text(stringResource(R.string.chat_quiets_title)) }

                    Tab(
                        selected = chanListTab == 2,
                        onClick = {
                            if (supportsExcept) {
                                onChanListTabChange(2)
                            } else {
                                feedback(noExceptSupportStr)
                                onChanListTabChange(0)
                            }
                        }
                    ) { Text(stringResource(R.string.chat_except_title)) }

                    Tab(
                        selected = chanListTab == 3,
                        onClick = {
                            if (supportsInvex) {
                                onChanListTabChange(3)
                            } else {
                                feedback(noInvexSupportStr)
                                onChanListTabChange(0)
                            }
                        }
                    ) { Text(stringResource(R.string.chat_invex_title)) }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val canRefresh = when (chanListTab) {
                        0 -> true
                        1 -> supportsQuiet
                        2 -> supportsExcept
                        else -> supportsInvex
                    }
                    KitButton(label = stringResource(R.string.chat_refresh), onClick = { refreshCurrentList() }, enabled = canRefresh)
                    KitButton(label = stringResource(R.string.close), onClick = { onShowChanListSheetChange(false) })
                }

                HorizontalDivider()

                if (!ui.loading && ui.entries.isEmpty()) {
                    val unsupportedMsg = when (chanListTab) {
                        1 -> if (!supportsQuiet) stringResource(R.string.chat_no_quiet_server) else null
                        2 -> if (!supportsExcept) stringResource(R.string.chat_no_except_server) else null
                        3 -> if (!supportsInvex) stringResource(R.string.chat_no_invex_server) else null
                        else -> null
                    }
                    Text(unsupportedMsg ?: stringResource(R.string.chat_no_entries), style = chatTextStyle)
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = true),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(ui.entries.distinctBy { it.mask }, key = { it.mask }) { e ->
                            Surface(
                                tonalElevation = 1.dp,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(e.mask, fontWeight = FontWeight.Bold)
                                        val by = e.setBy?.takeIf { it.isNotBlank() }
                                        val at = e.setAtMs?.let { banTimeFmt.format(Date(it)) }
                                        val meta = buildList {
                                            if (by != null) add(stringResource(R.string.chat_set_by, by))
                                            if (at != null) add(stringResource(R.string.chat_set_at, at))
                                        }.joinToString(" ")
                                        if (meta.isNotBlank()) {
                                            Text(meta, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                    // Named with its entry: every row's button reads the same otherwise.
                                    KitButton(label = ui.removeLabel, description = "${ui.removeLabel}, ${e.mask}", onClick = {
                                            scope.launch {
                                                onSend("/mode $selBufName -${ui.removeMode} ${e.mask}")
                                                delay(250)
                                                onSend(ui.refreshCmd)
                                            }
                                        }, enabled = canBan)
                                }
                            }
                        }
                    }
                }

                if (canBan) {
                    HorizontalDivider()
                    Column(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            KitField(
                                value = banInput,
                                onValueChange = { banInput = it },
                                label = stringResource(R.string.chat_add_mask),
                                modifier = Modifier.weight(1f),
                            )
                            KitButton(label = stringResource(R.string.chat_add), onClick = {
                                    val typed = banInput.trim()
                                    // A quiet as an extban is the mask behind its prefix, unless typed with it.
                                    val mask = if (chanListTab == 1 && quietExtban != null &&
                                        !typed.startsWith(quietExtban, ignoreCase = true)) quietExtban + typed else typed
                                    scope.launch {
                                        onSend("/mode $selBufName +${ui.removeMode} $mask")
                                        delay(250)
                                        onSend(ui.refreshCmd)
                                    }
                                    banInput = ""
                                }, enabled = banInput.isNotBlank())
                        }
                        // Extended-ban helpers (EXTBAN / draft/account-extban). Only shown on
                        // the ban and quiet tabs, where extbans apply.
                        if (extbanTypes != null && chanListTab <= 1) {
                            // Not for quiets that are an extban: servers differ in taking one inside another.
                            if (accountExtban != null && !(chanListTab == 1 && quietExtban != null)) {
                                KitButton(label = stringResource(R.string.chat_ban_account), onClick = {
                                        // Treat the field as an account name and wrap it as the
                                        // account extban, e.g. ~a:someone.
                                        val mask = "${extbanPrefix ?: ""}$accountExtban:${banInput.trim()}"
                                        scope.launch {
                                            onSend("/mode $selBufName +${ui.removeMode} $mask")
                                            delay(250)
                                            onSend(ui.refreshCmd)
                                        }
                                        banInput = ""
                                    }, enabled = banInput.isNotBlank())
                            }
                            Text(
                                stringResource(R.string.chat_extban_hint, extbanPrefix ?: "", extbanTypes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
