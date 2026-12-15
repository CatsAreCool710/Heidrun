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

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.focused
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.ui.kit.readsAs
import fail.terrible.dev.heidrun.ui.kit.focusHighlight

/** The member list's content, as a pane or in the sheet. Moved from ChatScreen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NicklistPane(
    modifier: Modifier = Modifier,
    nickPaneDp: Dp = Dp.Unspecified,
    awayNicks: Set<String>,
    baseNick: (String) -> String,
    bgLum: Float,
    botNicks: Set<String>,
    metadataAvatars: Map<String, String>,
    metadataDisplayNames: Map<String, String>,
    metadataNickColor: (String) -> Color?,
    nickPrefix: (String) -> Char?,
    nicklist: List<String>,
    sortedBaseNicks: List<String>,
    state: UiState,
    openNickActions: (String) -> Unit,
    /** The most used nick actions, offered on each row to screen readers: private chat, whois, mention. */
    onOpenQuery: (String) -> Unit = {},
    onWhois: (String) -> Unit = {},
    onMention: (String) -> Unit = {},
    /** The nick whose row gets focus back after its actions close, briefly; null otherwise. */
    focusNick: String? = null,
) {
    val queryLabel = stringResource(R.string.nick_open_query)
    val whoisLabel = stringResource(R.string.nick_whois)
    val mentionLabel = stringResource(R.string.nick_mention)
    // Linear ramp from 10 sp at the narrowest pane (70 dp) to 20 sp at the widest (280 dp)
    //   70 dp  → 10.0 sp (portrait narrowest)
    //  110 dp  → 11.9 sp (landscape min)
    //  180 dp  → 15.2 sp
    //  280 dp  → 20.0 sp (landscape max)
    // The user offset shifts the whole ramp rather than replacing it, so widening
    // the pane still enlarges the text at any offset.
    val nickFontOffset = state.settings.nicklistFontOffset.coerceIn(-3, 4).toFloat()
    val nickFontSp = (
        if (nickPaneDp == Dp.Unspecified) 14f
        else (10f + (nickPaneDp.value - 70f) * (10f / 210f)).coerceIn(10f, 20f)
    ).plus(nickFontOffset).coerceAtLeast(8f)
    Column(modifier.padding(horizontal = 6.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Text(
            text = pluralStringResource(R.plurals.chat_nicklist_users, nicklist.size, nicklist.size),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = (nickFontSp - 2f).coerceAtLeast(8f).sp),
            modifier = Modifier
                .semantics { heading() }
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        HorizontalDivider()
        // Pre-computed sidebar colours with adjacency-conflict nudge.
        // Declared here (inside NicklistContent) so it captures sortedBaseNicks
        // and bgLum from the outer composable scope without needing to be passed
        // as a parameter. Rebuilds only when the nicklist or theme changes.
        val minContrast = textContrast()
        val nicklistColorMap = remember(sortedBaseNicks, bgLum, minContrast) {
            val colors = NickColors.nicklistColors(sortedBaseNicks, bgLum, minContrast)
            sortedBaseNicks.zip(colors).toMap<String, Color>()
        }

        // Keyed by nick, so the focus stays on a person when someone joins or leaves above them,
        // rather than the next person taking their place under it.
        val nickKeys = remember(nicklist) { occurrenceKeys(nicklist.map { baseNick(it).lowercase() }) }
        LazyColumn(Modifier.fillMaxSize()) {
            items(count = nicklist.size, key = { nickKeys[it] }) { i ->
                val n = nicklist[i]
                val cleaned = baseNick(n)
                val nickDisplayName = metadataDisplayNames[cleaned.lowercase()]
                    ?.takeIf { !it.equals(cleaned, ignoreCase = true) }
                val isAway = awayNicks.contains(cleaned.lowercase())
                val isBot = botNicks.contains(cleaned.lowercase())
                val nickAvatar = metadataAvatars[cleaned.lowercase()]
                val nameFirst = state.settings.nicklistNameFirst
                val rowState = listOfNotNull(
                    nickModeName(nickPrefix(n)),
                    if (isAway) stringResource(R.string.nick_away) else null,
                ).joinToString(", ")
                // Focus back here after this nick's actions close: a FocusRequester for keyboards,
                // with the focused property for screen readers on a touch screen.
                val wantsFocus = focusNick == cleaned.lowercase()
                val botSaid = stringResource(R.string.chat_bot_prefix)
                val rowFocus = remember { FocusRequester() }
                LaunchedEffect(wantsFocus) {
                    if (wantsFocus) {
                        kotlinx.coroutines.delay(100)
                        runCatching { rowFocus.requestFocus() }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(rowFocus)
                        .focusHighlight()
                        // Away users get a dimmed background tint so they read as
                        // "present but not at the keyboard" without hiding them.
                        .background(
                            if (isAway) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            else Color.Transparent
                        )
                        // At least a full touch target tall, even at small nick sizes.
                        .heightIn(min = 48.dp)
                        .combinedClickable(
                            role = Role.Button,
                            onClick = { openNickActions(n) },
                            onLongClick = { openNickActions(n) },
                        )
                        // Read with the mode symbol in words, and the away state that is
                        // otherwise only a tint and a red or green dot: before the nick, "op, away,
                        // alice", or after it, "alice, op, away", with Read nicks before their role
                        // on. In the row's words, not as its state, which braille doesn't show.
                        .semantics {
                            if (wantsFocus) focused = true
                            // As messaging apps' member lists do: the usual actions in the actions
                            // menu, and the full list a double-tap away.
                            customActions = listOf(
                                CustomAccessibilityAction(queryLabel) { onOpenQuery(cleaned); true },
                                CustomAccessibilityAction(whoisLabel) { onWhois(cleaned); true },
                                CustomAccessibilityAction(mentionLabel) { onMention(cleaned); true },
                            )
                        }
                        // Its words on the row itself, as the nick and the robot say them, so a screen
                        // reader can read them by character and word.
                        .readsAs(listOfNotNull(
                            when {
                                rowState.isEmpty() -> cleaned
                                nameFirst -> "$cleaned, $rowState"
                                else -> "$rowState, $cleaned"
                            },
                            botSaid.takeIf { isBot },
                        ).joinToString(", "))
                        // Scales with the nick font so the gap stays proportional down to the
                        // 10sp minimum.
                        .padding(vertical = (nickFontSp * 0.08f).dp)
                ) {
                    // draft/metadata-2 avatar: a small circle before the nick that scales
                    // with the nick font, so it grows when the member pane is widened.
                    // Gated by the metadataAvatars map (previews on, https, unproxied).
                    // A row without an avatar reserves the same width when ANY nick in
                    // the channel has one, so the nicks stay left-aligned with each other
                    // instead of stepping in and out as avatars load.
                    val avatarSize = (nickFontSp + 4f).dp
                    val avatarGap = (nickFontSp * 0.3f).dp
                    if (nickAvatar != null) {
                        var avatarBmp by remember(nickAvatar) { mutableStateOf(RemoteImage.cached(nickAvatar)) }
                        LaunchedEffect(nickAvatar) { if (avatarBmp == null) avatarBmp = RemoteImage.fetch(nickAvatar) }
                        avatarBmp?.let { bmp ->
                            Image(
                                bitmap = bmp,
                                contentDescription = null,
                                filterQuality = FilterQuality.High,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .padding(end = avatarGap)
                                    .size(avatarSize)
                                    .clip(CircleShape)
                                    .alpha(if (isAway) 0.6f else 1f),
                            )
                        } ?: Spacer(Modifier.width(avatarSize + avatarGap))
                    } else if (state.settings.showNickIcons) {
                        // No avatar, so the slot carries presence instead of standing
                        // empty: red for away, green for here.
                        Box(
                            modifier = Modifier
                                .padding(end = avatarGap)
                                .size(avatarSize),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .size(avatarSize * 0.5f)
                                    .clip(CircleShape)
                                    .background(
                                        if (isAway) Color(0xFFD05A5A) else onlineDotColour()
                                    )
                            )
                        }
                    } else if (metadataAvatars.isNotEmpty()) {
                        Spacer(Modifier.width(avatarSize + avatarGap))
                    }
                    Text(
                        n,
                        color = if (state.settings.colorizeNicks)
                            metadataNickColor(cleaned.lowercase())
                                ?: nicklistColorMap[cleaned.lowercase()]
                                ?: NickColors.colorForNick(cleaned.lowercase(), bgLum, minContrast)
                        else Color.Unspecified,
                        fontSize = nickFontSp.sp,
                        lineHeight = (nickFontSp * 1.15f).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        // An away nick is in italics, on top of the row tint. Fading it instead
                        // took the nick colour below the contrast text needs.
                        fontStyle = if (isAway) FontStyle.Italic else null,
                        modifier = Modifier.clearAndSetSemantics {
                            contentDescription = if (nameFirst && rowState.isNotEmpty()) "$cleaned, $rowState" else cleaned
                        },
                    )
// Bot mode: a robot icon marks bot users.
                    if (isBot) {
                        Icon(
                            painter = painterResource(R.drawable.ic_robot_2),
                            contentDescription = stringResource(R.string.chat_bot_prefix),
                            tint = botLabelColour(),
                            modifier = Modifier
                                .padding(start = (nickFontSp * 0.2f).dp)
                                .size((nickFontSp - 1f).coerceAtLeast(9f).dp)
                                .alpha(if (isAway) 0.6f else 1f),
                        )
                    }
                }
            }
        }
    }
}
