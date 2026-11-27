/*
* HexDroidIRC - An IRC Client for Android
* Copyright (C) 2026 boxlabs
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

package com.boxlabs.hexdroid.ui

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
import com.boxlabs.hexdroid.R
import com.boxlabs.hexdroid.UiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A channel's ban, quiet, exception and invite lists as a bottom sheet. Moved from ChatScreen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChannelListsSheet(
    canBan: Boolean,
    chanListTabState: androidx.compose.runtime.MutableState<Int>,
    chatTextStyle: androidx.compose.ui.text.TextStyle,
    isChannel: Boolean,
    onSend: (String) -> Unit,
    scope: kotlinx.coroutines.CoroutineScope,
    selBufName: String,
    selNetId: String,
    selNetName: String,
    selected: String,
    showChanListSheetState: androidx.compose.runtime.MutableState<Boolean>,
    state: UiState,
) {
    var chanListTab by chanListTabState
    var showChanListSheet by showChanListSheetState
    if (showChanListSheet && isChannel) {
        val banTimeFmt =
            remember { SimpleDateFormat("EEE MMM dd HH:mm:ss yyyy", Locale.getDefault()) }

        val listModes = state.connections[selNetId]?.listModes ?: "bqeI"
        val supportsQuiet = listModes.contains('q')
        val supportsExcept = listModes.contains('e')
        val supportsInvex = listModes.contains('I')
        val extbanPrefix = state.connections[selNetId]?.extbanPrefix
        val extbanTypes = state.connections[selNetId]?.extbanTypes
        val accountExtban = state.connections[selNetId]?.accountExtban
        var banInput by remember(selected, chanListTab) { mutableStateOf("") }

        LaunchedEffect(showChanListSheet, listModes) {
            if (!showChanListSheet) return@LaunchedEffect
            // If the currently selected tab isn't supported by this ircd, fall back to bans.
            if (chanListTab == 1 && !supportsQuiet) chanListTab = 0
            if (chanListTab == 2 && !supportsExcept) chanListTab = 0
            if (chanListTab == 3 && !supportsInvex) chanListTab = 0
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
            val entries: List<com.boxlabs.hexdroid.BanEntry>,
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
                "q",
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
            onDismissRequest = { showChanListSheet = false },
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
                    Text(
                        ui.title,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f).semantics { heading() }
                    )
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
                val noExceptSupportStr = stringResource(R.string.chat_no_except_support)
                val noInvexSupportStr = stringResource(R.string.chat_no_invex_support)

                PrimaryTabRow(selectedTabIndex = chanListTab) {
                    Tab(
                        selected = chanListTab == 0,
                        onClick = { chanListTab = 0 }
                    ) { Text(stringResource(R.string.chat_bans_title)) }

                    Tab(
                        selected = chanListTab == 1,
                        onClick = {
                            if (supportsQuiet) {
                                chanListTab = 1
                            } else {
                                Toast.makeText(
                                    context,  // ← use the captured context here
                                    noQuietSupportStr,
                                    Toast.LENGTH_LONG
                                ).show()
                                chanListTab = 0
                            }
                        }
                    ) { Text(stringResource(R.string.chat_quiets_title)) }

                    Tab(
                        selected = chanListTab == 2,
                        onClick = {
                            if (supportsExcept) {
                                chanListTab = 2
                            } else {
                                Toast.makeText(
                                    context,
                                    noExceptSupportStr,
                                    Toast.LENGTH_LONG
                                ).show()
                                chanListTab = 0
                            }
                        }
                    ) { Text(stringResource(R.string.chat_except_title)) }

                    Tab(
                        selected = chanListTab == 3,
                        onClick = {
                            if (supportsInvex) {
                                chanListTab = 3
                            } else {
                                Toast.makeText(
                                    context,
                                    noInvexSupportStr,
                                    Toast.LENGTH_LONG
                                ).show()
                                chanListTab = 0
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
                    OutlinedButton(enabled = canRefresh, onClick = { refreshCurrentList() }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) {
                        Text(stringResource(R.string.chat_refresh))
                    }
                    OutlinedButton(onClick = { showChanListSheet = false }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))) { Text(stringResource(R.string.close)) }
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
                                            if (at != null) add("at $at")
                                        }.joinToString(" ")
                                        if (meta.isNotBlank()) {
                                            Text(meta, style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                    OutlinedButton(
                                        enabled = canBan,
                                        onClick = {
                                            scope.launch {
                                                onSend("/mode $selBufName -${ui.removeMode} ${e.mask}")
                                                delay(250)
                                                onSend(ui.refreshCmd)
                                            }
                                        }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))
                                    ) { Text(ui.removeLabel) }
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
                            OutlinedTextField(
                                value = banInput,
                                onValueChange = { banInput = it },
                                label = { Text(stringResource(R.string.chat_add_mask)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                enabled = banInput.isNotBlank(),
                                onClick = {
                                    val mask = banInput.trim()
                                    scope.launch {
                                        onSend("/mode $selBufName +${ui.removeMode} $mask")
                                        delay(250)
                                        onSend(ui.refreshCmd)
                                    }
                                    banInput = ""
                                }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))
                            ) { Text(stringResource(R.string.chat_add)) }
                        }
                        // Extended-ban helpers (EXTBAN / draft/account-extban). Only shown on
                        // the ban and quiet tabs, where extbans apply.
                        if (extbanTypes != null && chanListTab <= 1) {
                            if (accountExtban != null) {
                                OutlinedButton(
                                    enabled = banInput.isNotBlank(),
                                    onClick = {
                                        // Treat the field as an account name and wrap it as the
                                        // account extban, e.g. ~a:someone.
                                        val mask = "${extbanPrefix ?: ""}$accountExtban:${banInput.trim()}"
                                        scope.launch {
                                            onSend("/mode $selBufName +${ui.removeMode} $mask")
                                            delay(250)
                                            onSend(ui.refreshCmd)
                                        }
                                        banInput = ""
                                    }, modifier = Modifier.focusHighlight(RoundedCornerShape(50))
                                ) { Text(stringResource(R.string.chat_ban_account)) }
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
