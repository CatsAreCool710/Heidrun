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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.takeOrElse
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fail.terrible.dev.heidrun.IrcViewModel
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.data.NetworkProfile
import fail.terrible.dev.heidrun.UiMessage
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.focusHighlight
import fail.terrible.dev.heidrun.ui.kit.readsAsBesideButtons
import fail.terrible.dev.heidrun.ui.kit.saidByItsRow

/**
 * The conversation in a floating window: readable, tappable and typable.
 *
 * Everything that will not fit at 300dp goes, but unlike the picture-in-picture view the
 * contents receive touches, so the tabs switch buffers and the composer sends.
 */
@Composable
fun FloatingChat(
    vm: IrcViewModel,
    onDrag: (Float, Float) -> Unit,
    onResize: (Float, Float) -> Unit,
    onKeyboard: (Boolean) -> Unit,
    onOpenApp: () -> Unit,
    onClose: () -> Unit,
    /** Touches on the app behind the window so far. */
    outsideTouches: Int = 0,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val selected = state.selectedBuffer
    val messages = state.buffers[selected]?.messages.orEmpty()
    val listState = rememberLazyListState()

    // The list is reversed, so item 0 is the newest. A buffer switch lands at the newest
    // message; an arriving message only follows when the newest is already in view, so
    // reading back is not interrupted.
    LaunchedEffect(selected) {
        if (messages.isNotEmpty()) runCatching { listState.scrollToItem(0) }
    }
    // Keyed on the newest message: a buffer at its scrollback cap stays the same size.
    LaunchedEffect(messages.lastOrNull()?.id) {
        if (messages.isNotEmpty() && listState.firstVisibleItemIndex <= 1) {
            runCatching { listState.scrollToItem(0) }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(10.dp),
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
    ) {
        Column(Modifier.fillMaxSize()) {
            FloatingHeader(
                title = bufferLabel(selected, state.networks),
                onDrag = onDrag,
                onOpenApp = onOpenApp,
                onClose = onClose,
            )
            FloatingTabs(
                buffers = orderedBuffers(state.buffers.keys, state.networks, state.channelPrefs.filterValues { it.pinned }.mapValues { it.value.pinOrder }),
                selected = selected,
                labelOf = { bufferLabel(it, state.networks) },
                unreadOf = { state.buffers[it]?.unread ?: 0 },
                onSelect = { vm.openBufferInBackground(it) },
            )
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                state = listState,
                reverseLayout = true,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(messages.asReversed(), key = { it.id }) { m -> FloatingLine(m) }
            }
            FloatingComposer(
                // Same path as the main composer, so slash commands and aliases work here too.
                onSend = { vm.sendUserInput(it, selected, pasteGuard = false) },
                onKeyboard = onKeyboard,
                onResize = onResize,
                outsideTouches = outsideTouches,
            )
        }
    }
}

/** Title bar: drag anywhere on it, plus restore and close. */
@Composable
private fun FloatingHeader(
    title: String,
    onDrag: (Float, Float) -> Unit,
    onOpenApp: () -> Unit,
    onClose: () -> Unit,
) {
    // Screen readers can't drag the bar, so it offers moves a step each way as actions.
    val stepPx = with(LocalDensity.current) { 48.dp.toPx() }
    val moveUp = stringResource(R.string.float_move_up)
    val moveDown = stringResource(R.string.float_move_down)
    val moveLeft = stringResource(R.string.float_move_left)
    val moveRight = stringResource(R.string.float_move_right)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 28.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            // One item with the title, so the screen reader lands on it and offers the moves;
            // the buttons in the bar stay separate.
            .semantics(mergeDescendants = true) {
                customActions = listOf(
                    CustomAccessibilityAction(moveUp) { onDrag(0f, -stepPx); true },
                    CustomAccessibilityAction(moveDown) { onDrag(0f, stepPx); true },
                    CustomAccessibilityAction(moveLeft) { onDrag(-stepPx, 0f); true },
                    CustomAccessibilityAction(moveRight) { onDrag(stepPx, 0f); true },
                )
            }
            .readsAsBesideButtons(title)
            .pointerInput(Unit) {
                detectDragGestures { change, drag ->
                    change.consume()
                    onDrag(drag.x, drag.y)
                }
            }
            .padding(horizontal = 6.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).saidByItsRow(),
        )
        // Each button fills the bar's height, a larger target than the icon, and is named.
        Box(
            modifier = Modifier.minimumInteractiveComponentSize().size(28.dp).focusHighlight().clickable(role = Role.Button, onClick = onOpenApp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.OpenInFull,
                contentDescription = stringResource(R.string.bubble_open_app),
                modifier = Modifier.size(16.dp),
            )
        }
        Box(
            modifier = Modifier.minimumInteractiveComponentSize().size(28.dp).focusHighlight().clickable(role = Role.Button, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.close),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/** Tabs, tappable here because the window takes touches. */
@Composable
internal fun FloatingTabs(
    buffers: List<String>,
    selected: String,
    labelOf: (String) -> String,
    unreadOf: (String) -> Int,
    onSelect: (String) -> Unit,
) {
    if (buffers.size < 2) return
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(buffers, key = { it }) { key ->
            val name = labelOf(key)
            val isSelected = key == selected
            val unread = unreadOf(key)
            val unreadText = unreadDescription(unread, 0)
            Box(
                modifier = Modifier
                    // A full touch target tall, 48 dp or 56 dp with Larger touch targets.
                    .heightIn(min = LocalMinimumInteractiveComponentSize.current.takeOrElse { 48.dp })
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    )
                    .focusHighlight(RoundedCornerShape(6.dp))
                    // A tab that says it is selected, with its count in words not "(3)".
                    .selectable(selected = isSelected, role = Role.Tab) { onSelect(key) }
                    .clearAndSetSemantics {
                        contentDescription = if (unread > 0) "$name, $unreadText" else name
                    }
                    .padding(horizontal = 10.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (unread > 0) "$name ($unread)" else name,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected || unread > 0) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}

/** One message, nick and text on a line, shown whole, as it was sent. */
@Composable
internal fun FloatingLine(m: UiMessage) {
    val line = remember(m.text, m.from, m.isAction) { oneLine(m, star = true) }
    Text(
        text = line,
        // The body style, as messages have in the main window; the label style is smaller still.
        style = MaterialTheme.typography.bodySmall,
        color = if (m.from == null) MaterialTheme.colorScheme.onSurfaceVariant
        else MaterialTheme.colorScheme.onSurface,
    )
}

/**
 * The composer.
 *
 * Focus is reported upward so the window can become focusable while typing: an overlay
 * cannot raise the keyboard otherwise, and cannot let touches reach what is behind it while
 * it stays focusable. While it is, Back and every other key come here rather than to the app
 * behind, so Back, or a touch outside the window ([outsideTouches] counts them), leaves the
 * message box and gives them back.
 */
@Composable
internal fun FloatingComposer(
    onSend: (String) -> Unit,
    onKeyboard: (Boolean) -> Unit,
    onResize: (Float, Float) -> Unit,
    outsideTouches: Int = 0,
) {
  Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.fillMaxWidth()) {
    var text by remember { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    // Not focusable while it lets go: with a hardware keyboard, Android gives focus straight
    // back to the first thing that takes it, which is this box.
    var leaving by remember { mutableStateOf(false) }
    fun leave() {
        leaving = true
        focusManager.clearFocus()
        leaving = false
    }
    LaunchedEffect(outsideTouches) { if (outsideTouches > 0) leave() }
    // A label rather than a placeholder, so the field keeps its name once text is typed.
    KitField(
        value = text,
        onValueChange = { text = it.replace("\n", "") },
        label = stringResource(R.string.bubble_message_hint),
        modifier = Modifier
            .weight(1f)
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .focusProperties { canFocus = !leaving }
            .onFocusChanged { onKeyboard(it.isFocused) }
            // The keyboard takes the first Back itself; the next one leaves the box.
            .onPreviewKeyEvent {
                if (it.key != Key.Back) return@onPreviewKeyEvent false
                if (it.type == KeyEventType.KeyUp) leave()
                true
            },
        textStyle = TextStyle(fontSize = 13.sp),
        dense = true,
        imeAction = ImeAction.Send,
        onImeAction = {
            val t = text.trimEnd()
            if (t.isNotBlank()) { onSend(t); text = "" }
        },
    )
    // A Send button too, for keyboards without a send key and for screen readers.
    if (text.isNotBlank()) {
        IconButton(
            onClick = {
                val t = text.trimEnd()
                if (t.isNotBlank()) { onSend(t); text = "" }
            },
            modifier = Modifier.focusHighlight(CircleShape),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Send,
                contentDescription = stringResource(R.string.chat_send_message),
                modifier = Modifier.size(20.dp),
            )
        }
    }
    // Resize grip, in the corner where one is expected. Screen readers can't drag it, so
    // it offers Smaller and Larger as actions, a step each way.
    val resizeLabel = stringResource(R.string.float_resize)
    val smallerLabel = stringResource(R.string.setting_size_smaller)
    val largerLabel = stringResource(R.string.setting_size_larger)
    val stepPx = with(LocalDensity.current) { 48.dp.toPx() }
    // A full touch target; the arrow in it is small.
    Box(
        modifier = Modifier
            .clearAndSetSemantics {
                contentDescription = resizeLabel
                customActions = listOf(
                    CustomAccessibilityAction(smallerLabel) { onResize(-stepPx, -stepPx); true },
                    CustomAccessibilityAction(largerLabel) { onResize(stepPx, stepPx); true },
                )
            }
            .pointerInput(Unit) {
                detectDragGestures { change, drag ->
                    change.consume()
                    onResize(drag.x, drag.y)
                }
            }
            .minimumInteractiveComponentSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "\u21F2",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
  }
}

/**
 * Buffers in the order the drawer shows them: grouped by network, each network's status
 * window first, then its pinned conversations in their order, then the rest by name. [pinned]
 * maps buffer settings keys, as [fail.terrible.dev.heidrun.data.ChannelPrefsCodec.keyFor] makes them,
 * to their pin order.
 *
 * Sorting the keys as plain text put the status window last, because "*" sorts after "#".
 */
internal fun orderedBuffers(keys: Set<String>, networks: List<NetworkProfile>, pinned: Map<String, Int> = emptyMap()): List<String> {
    val netOrder = networks.withIndex().associate { (i, n) -> n.id to i }
    return keys.sortedWith(
        compareBy<String> { netOrder[it.substringBefore("::", "")] ?: Int.MAX_VALUE }
            .thenBy { if (it.substringAfter("::", "") == "*server*") 0 else 1 }
            .thenBy { if (fail.terrible.dev.heidrun.data.ChannelPrefsCodec.keyFor(it) in pinned) 0 else 1 }
            .thenBy { pinned[fail.terrible.dev.heidrun.data.ChannelPrefsCodec.keyFor(it)] ?: 0 }
            .thenBy { it.substringAfter("::", it).lowercase() }
    )
}

/**
 * What to call a buffer in a space this narrow.
 *
 * The status window is stored as "*server*", which means nothing to anyone reading it, so it
 * shows the network's name instead.
 */
internal fun bufferLabel(key: String, networks: List<NetworkProfile>): String {
    val netId = key.substringBefore("::", "")
    val name = key.substringAfter("::", key)
    return when (name) {
        "*server*" -> networks.firstOrNull { it.id == netId }?.name?.ifBlank { null } ?: netId
        "*raw*" -> "raw"
        else -> name
    }
}
