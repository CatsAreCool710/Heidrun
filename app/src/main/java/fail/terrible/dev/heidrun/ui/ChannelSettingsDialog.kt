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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.TypingAlert
import fail.terrible.dev.heidrun.data.ChannelPrefs
import fail.terrible.dev.heidrun.data.ChannelSpeech
import fail.terrible.dev.heidrun.data.EventPrefs
import fail.terrible.dev.heidrun.ui.kit.Choice
import fail.terrible.dev.heidrun.ui.kit.DialogAction
import fail.terrible.dev.heidrun.ui.kit.Heading
import fail.terrible.dev.heidrun.ui.kit.KitDialog
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.RadioGroup
import fail.terrible.dev.heidrun.ui.kit.SwitchRow
import fail.terrible.dev.heidrun.ui.kit.focusHighlight

/**
 * Settings for one channel or query: muting its notifications, extra highlight words, and (for a
 * channel) its own event visibility. Changes apply on Save.
 */
@Composable
fun ChannelSettingsDialog(
    name: String,
    isChannel: Boolean,
    prefs: ChannelPrefs,
    globalEvents: EventPrefs,
    onSave: (ChannelPrefs) -> Unit,
    onDismiss: () -> Unit,
    /** Saves this conversation's kept history as text; null when none is kept. */
    onExportHistory: (() -> Unit)? = null,
) {
    var muted by remember { mutableStateOf(prefs.muted) }
    var mutedUntil by remember { mutableLongStateOf(prefs.mutedUntilMs.takeIf { it > System.currentTimeMillis() } ?: 0L) }
    var words by remember { mutableStateOf(prefs.highlightWords.joinToString(", ")) }
    var custom by remember { mutableStateOf(prefs.events != null) }
    var events by remember { mutableStateOf(prefs.events ?: globalEvents) }
    var speech by remember { mutableStateOf(prefs.speech) }
    var typing by remember { mutableStateOf(prefs.typing) }
    var pinned by remember { mutableStateOf(prefs.pinned) }
    var notifyAll by remember { mutableStateOf(prefs.notifyAll) }
    var announceNp by remember { mutableStateOf(prefs.announceNowPlaying) }
    var history by remember { mutableStateOf(prefs.history) }
    var log by remember { mutableStateOf(prefs.log) }

    // From the stored settings, so what this dialog doesn't show, such as a pin's place, is kept.
    fun current() = prefs.copy(
        muted = muted,
        highlightWords = words.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
        events = if (isChannel && custom) events else null,
        mutedUntilMs = mutedUntil,
        speech = speech,
        typing = typing,
        pinned = pinned,
        notifyAll = notifyAll,
        announceNowPlaying = announceNp,
        history = history,
        log = log,
    )

    KitDialog(
        title = stringResource(R.string.channel_settings_title, name),
        onDismiss = onDismiss,
        // Reset after Cancel, so it isn't the first button reached.
        secondary = if (!prefs.copy(syncedMute = false, syncedPin = false).isDefault) {
            DialogAction(stringResource(R.string.channel_settings_reset), destructive = true) { onSave(ChannelPrefs()) }
        } else null,
        confirm = DialogAction(stringResource(R.string.save)) { onSave(current()) },
    ) {
        SwitchRow(stringResource(R.string.channel_settings_pin), pinned, { pinned = it },
            description = stringResource(R.string.channel_settings_pin_desc))
        // How long to mute, as messengers offer: off, for a while, or until turned back on.
        Heading(stringResource(R.string.channel_settings_mute))
        Text(
            stringResource(R.string.channel_settings_mute_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val timed = !muted && mutedUntil > System.currentTimeMillis()
        if (timed) {
            // The pause in effect, with its date when it doesn't end today: what is, not a choice.
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val untilText = remember(mutedUntil) { fail.terrible.dev.heidrun.untilText(ctx, mutedUntil) }
            Text(stringResource(R.string.channel_settings_muted_until, untilText))
        }
        // The length chosen here is the one selected; a pause from before is said above, as its
        // length isn't kept.
        var length by remember { mutableStateOf<Long?>(null) }
        Column(Modifier.selectableGroup()) {
            ChoiceRow(stringResource(R.string.mute_off), selected = !muted && !timed) { muted = false; mutedUntil = 0L; length = null }
            for ((res, ms) in MUTE_LENGTHS) {
                ChoiceRow(stringResource(res), selected = timed && length == ms) { muted = false; mutedUntil = System.currentTimeMillis() + ms; length = ms }
            }
            ChoiceRow(stringResource(R.string.mute_always), selected = muted) { muted = true; mutedUntil = 0L; length = null }
        }
        // A private conversation notifies for every message already.
        if (isChannel) {
            SwitchRow(stringResource(R.string.channel_settings_notify_all), notifyAll, { notifyAll = it },
                description = stringResource(R.string.channel_settings_notify_all_desc))
        }
        SwitchRow(stringResource(R.string.channel_settings_announce_np), announceNp, { announceNp = it },
            description = stringResource(R.string.channel_settings_announce_np_desc))
        // Whether this conversation is kept to scroll back through, whatever Keep history says.
        HorizontalDivider()
        Heading(stringResource(R.string.channel_settings_history))
        RadioGroup(
            listOf(
                Choice(null, stringResource(R.string.speech_follow)),
                Choice(true, stringResource(R.string.channel_history_always)),
                Choice(false, stringResource(R.string.channel_history_never)),
            ),
            history,
            onSelect = { history = it },
        )
        if (onExportHistory != null) {
            fail.terrible.dev.heidrun.ui.kit.KitButton(label = stringResource(R.string.setting_history_export), onClick = onExportHistory)
        }
        // Whether this conversation goes in the text logs, whatever Enable logging says.
        Heading(stringResource(R.string.channel_settings_log))
        RadioGroup(
            listOf(
                Choice(null, stringResource(R.string.speech_follow)),
                Choice(true, stringResource(R.string.channel_log_always)),
                Choice(false, stringResource(R.string.channel_log_never)),
            ),
            log,
            onSelect = { log = it },
        )
        // What this conversation reads aloud, whatever the app-wide setting.
        HorizontalDivider()
        Heading(stringResource(R.string.channel_settings_speech))
        RadioGroup(
            listOfNotNull(
                Choice(null, stringResource(R.string.speech_follow)),
                Choice(ChannelSpeech.ALL, stringResource(R.string.speech_all)),
                if (isChannel) Choice(ChannelSpeech.MENTIONS, stringResource(R.string.speech_mentions)) else null,
                Choice(ChannelSpeech.OFF, stringResource(R.string.speech_off)),
            ),
            selected = speech,
            onSelect = { speech = it },
        )
        // When someone starts typing here.
        HorizontalDivider()
        Heading(stringResource(R.string.setting_typing_alert))
        RadioGroup(
            listOf(
                Choice(null, stringResource(R.string.speech_follow)),
                Choice(TypingAlert.SOUND, stringResource(R.string.typing_alert_sound)),
                Choice(TypingAlert.SPEAK, stringResource(R.string.typing_alert_speak)),
                Choice(TypingAlert.BOTH, stringResource(R.string.typing_alert_both)),
                Choice(TypingAlert.OFF, stringResource(R.string.speech_off)),
            ),
            selected = typing,
            onSelect = { typing = it },
        )
        if (isChannel) {
            HorizontalDivider()
            KitField(words, { words = it }, stringResource(R.string.channel_settings_words),
                hint = stringResource(R.string.channel_settings_words_desc))
            HorizontalDivider()
            Heading(stringResource(R.string.setting_channel_events))
            RadioGroup(
                listOf(
                    Choice(false, stringResource(R.string.channel_settings_events_follow)),
                    Choice(true, stringResource(R.string.channel_settings_events_custom)),
                ),
                selected = custom,
                onSelect = { want ->
                    if (want && !custom) events = globalEvents
                    custom = want
                },
            )
            if (custom) {
                ChannelEventChips(
                    prefs = events,
                    onChange = { transform -> events = transform(events) },
                    title = stringResource(R.string.channel_settings_events_custom),
                )
            }
        }
    }
}

/** The mute lengths offered, as Signal and other messengers have them. */
private val MUTE_LENGTHS = listOf(
    R.string.mute_1h to 60 * 60_000L,
    R.string.mute_8h to 8 * 60 * 60_000L,
    R.string.mute_1d to 24 * 60 * 60_000L,
    R.string.mute_1w to 7 * 24 * 60 * 60_000L,
)



/**
 * A choice of how long to pause notifications. Choosing a length starts the pause rather than
 * being kept as the choice, so these aren't a [RadioGroup].
 */
@Composable
private fun ChoiceRow(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .focusHighlight(RoundedCornerShape(8.dp))
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.minimumInteractiveComponentSize())
        Text(label, modifier = Modifier.padding(start = 8.dp))
    }
}
