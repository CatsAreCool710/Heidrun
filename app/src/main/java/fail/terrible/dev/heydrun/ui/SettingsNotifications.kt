/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
* Copyright (C) 2026 Heydrun contributors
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

@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fail.terrible.dev.heydrun.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.LazyListScope
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.clearAndSetSemantics
import fail.terrible.dev.heydrun.AppSound
import fail.terrible.dev.heydrun.AppSoundStream
import fail.terrible.dev.heydrun.HapticType
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heydrun.R
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import fail.terrible.dev.heydrun.UiSettings
import fail.terrible.dev.heydrun.UiState
import fail.terrible.dev.heydrun.ui.kit.ChoicePicker
import fail.terrible.dev.heydrun.ui.kit.KitButton
import fail.terrible.dev.heydrun.ui.kit.KitField
import fail.terrible.dev.heydrun.ui.kit.LocalFeedback
import fail.terrible.dev.heydrun.ui.kit.SwitchRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The notifications category of the settings screen. */
internal fun LazyListScope.notificationSettings(
    state: UiState,
    s: UiSettings,
    ctx: android.content.Context,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
    onPreviewSound: (AppSound) -> Unit,
    onPreviewHaptic: (AppSound) -> Unit,
    onPreviewHighlightVibration: (Boolean) -> Unit,
) {
if (onePage) item(key = "hdr_NOTIFICATIONS") { OnePageHeader(SettingsCategory.NOTIFICATIONS) }
item(key = "notif_group_dnd") { SettingsSubheading(stringResource(R.string.dnd_title)) }
item(key = "dnd_main") {
    // Heydrun's own Do not disturb: the switch is on until turned off; /dnd sets it for a while.
    val on = fail.terrible.dev.heydrun.dndOn(s.dndUntilMs)
    val until = s.dndUntilMs
    val status = when {
        !on -> null
        until == fail.terrible.dev.heydrun.DND_UNTIL_OFF -> stringResource(R.string.dnd_on)
        else -> stringResource(R.string.dnd_on_until, android.text.format.DateUtils.formatDateTime(ctx, until,
            if (android.text.format.DateUtils.isToday(until)) android.text.format.DateUtils.FORMAT_SHOW_TIME
            else android.text.format.DateUtils.FORMAT_SHOW_TIME or android.text.format.DateUtils.FORMAT_SHOW_DATE))
    }
    SettingToggle(
        stringResource(R.string.dnd_title), on,
        description = listOfNotNull(status, stringResource(R.string.setting_dnd_desc)).joinToString(" "),
    ) {
        onUpdate { if (on) copy(dndUntilMs = 0L, dndAwayNow = false) else copy(dndUntilMs = fail.terrible.dev.heydrun.DND_UNTIL_OFF, dndAwayNow = dndSetAway) }
    }
}
item(key = "dnd_away") {
    SettingToggle(stringResource(R.string.setting_dnd_away), s.dndSetAway, description = stringResource(R.string.setting_dnd_away_desc)) {
        onUpdate { copy(dndSetAway = !dndSetAway) }
    }
}
item(key = "dnd_private") {
    SettingToggle(stringResource(R.string.setting_dnd_allow_private), s.dndAllowPrivate) {
        onUpdate { copy(dndAllowPrivate = !dndAllowPrivate) }
    }
}
item(key = "dnd_nicks") {
    // Edited as text and saved as it's typed; blanks and repeats are left out.
    var text by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(s.dndAllowNicks.joinToString(", ")) }
    Column(Modifier.fillMaxWidth()) {
        KitField(
            value = text,
            onValueChange = { v ->
                text = v
                val nicks = v.split(',', ' ').map { it.trim() }.filter { fail.terrible.dev.heydrun.isIrcName(it) }
                    .distinctBy { it.lowercase(java.util.Locale.ROOT) }
                onUpdate { copy(dndAllowNicks = nicks) }
            },
            label = stringResource(R.string.setting_dnd_allow_nicks),
            hint = stringResource(R.string.setting_dnd_allow_nicks_desc),
        )
    }
}
item(key = "notif_group_alerts") { SettingsSubheading(stringResource(R.string.notif_group_alerts)) }
item(key = "set_59") { SettingToggle(stringResource(R.string.setting_enable_notifications), s.notificationsEnabled) { onUpdate { copy(notificationsEnabled = !notificationsEnabled) } } }
item(key = "set_60") { SettingToggle(stringResource(R.string.setting_notify_highlights), s.notifyOnHighlights) { onUpdate { copy(notifyOnHighlights = !notifyOnHighlights) } } }
item(key = "set_61") { SettingToggle(stringResource(R.string.setting_notify_pm), s.notifyOnPrivateMessages) { onUpdate { copy(notifyOnPrivateMessages = !notifyOnPrivateMessages) } } }
item(key = "notify_reactions") {
    SettingToggle(stringResource(R.string.setting_notify_reactions), s.notifyOnReactions, description = stringResource(R.string.setting_notify_reactions_desc)) {
        onUpdate { copy(notifyOnReactions = !notifyOnReactions) }
    }
}
// Alert again for what's still unread, as Signal's Repeat alerts does.
item(key = "repeat_alerts") {
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(
            label = stringResource(R.string.setting_repeat_alerts),
            choices = listOf(
                0 to stringResource(R.string.repeat_never),
                1 to stringResource(R.string.repeat_1),
                2 to stringResource(R.string.repeat_2),
                3 to stringResource(R.string.repeat_3),
                5 to stringResource(R.string.repeat_5),
                10 to stringResource(R.string.repeat_10),
            ),
            current = s.repeatAlerts,
        ) { v -> onUpdate { copy(repeatAlerts = v) } }
        Text(stringResource(R.string.setting_repeat_alerts_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "set_63") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_notify_list_alerts), s.notifyListAlerts, description = stringResource(R.string.setting_notify_list_alerts_desc)) {
            onUpdate { copy(notifyListAlerts = !notifyListAlerts) }
        }
    }
}
if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
    item(key = "set_62") {
        Column(Modifier.fillMaxWidth()) {
            SettingToggle(stringResource(R.string.setting_bubbles), s.bubblesEnabled, description = stringResource(R.string.setting_bubbles_desc)) {
                onUpdate { copy(bubblesEnabled = !bubblesEnabled) }
            }
        }
    }
}
item(key = "notify_while_open") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_notify_while_open), s.notifyWhileOpen, description = stringResource(R.string.setting_notify_while_open_desc)) {
            onUpdate { copy(notifyWhileOpen = !notifyWhileOpen) }
        }
    }
}
// Anyone can be invited, so these are here rather than with an operator's server notices.
item(key = "notif_group_invites") { SettingsSubheading(stringResource(R.string.notif_group_invites)) }
item(key = "invites_where_you_are") {
    Column(Modifier.fillMaxWidth()) {
        ShownWherePicker(stringResource(R.string.setting_invites_where_you_are), s.invitesShown) { pick ->
            onUpdate { copy(invitesShown = pick) }
        }
        Text(stringResource(R.string.setting_invites_where_you_are_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "auto_join_invites") {
    SettingToggle(stringResource(R.string.setting_auto_join_invites), s.autoJoinInvites, description = stringResource(R.string.setting_auto_join_invites_desc)) {
        onUpdate { copy(autoJoinInvites = !autoJoinInvites) }
    }
}
item(key = "ask_invites") {
    SettingToggle(stringResource(R.string.setting_ask_invites), s.askInvites, description = stringResource(R.string.setting_ask_invites_desc)) {
        onUpdate { copy(askInvites = !askInvites) }
    }
}
item(key = "notif_group_sound") { SettingsSubheading(stringResource(R.string.notif_group_sound)) }
// Android's own settings for each notification category: sound, vibration, importance.
item(key = "notif_categories") {
    Column(Modifier.fillMaxWidth()) {
        // Two sets of sounds, set in two places, which isn't obvious.
        Text(stringResource(R.string.notif_sounds_explain), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 8.dp))
        KitButton(label = stringResource(R.string.setting_notif_categories), onClick = {
                fail.terrible.dev.heydrun.NotificationHelper(ctx).ensureChannels()
                ctx.startActivityOrToast(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            })
        Text(stringResource(R.string.setting_notif_categories_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "notif_apply_app_sounds") { ApplyAppSoundsButton(s) }
item(key = "set_64") { SettingToggle(stringResource(R.string.setting_sound_highlight), s.playSoundOnHighlight) { onUpdate { copy(playSoundOnHighlight = !playSoundOnHighlight) } } }
// The notification sounds as Android has them now, which may be the user's own choice.
item(key = "notif_sound_preview") {
    val quietText = stringResource(R.string.notif_preview_quiet)
    val feedback = LocalFeedback.current
    // Says why nothing plays, when silent mode or Do Not Disturb would keep the notification quiet.
    // The network in view, whose own categories its notifications sound from.
    val soundNetwork = (state.networks.firstOrNull { it.id == state.activeNetworkId } ?: state.networks.firstOrNull())?.name.orEmpty()
    fun preview(pm: Boolean, word: Boolean = false) {
        // On the Sound channel, as these sound while Heydrun is open.
        if (!fail.terrible.dev.heydrun.NotificationHelper(ctx).previewChannelSound(pm = pm, word = word, stream = s.appSoundStream, networkName = soundNetwork)) {
            feedback(quietText)
        }
    }
    // Named by their text, so Voice Access finds each by what it says.
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        KitButton(label = stringResource(R.string.notif_play_mention), onClick = { preview(pm = false) })
        KitButton(label = stringResource(R.string.notif_play_word), onClick = { preview(pm = false, word = true) })
        KitButton(label = stringResource(R.string.notif_play_pm), onClick = { preview(pm = true) })
    }
}
item(key = "mention_in_view") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_mention_in_view), s.mentionSoundInView, description = stringResource(R.string.setting_mention_in_view_desc)) {
            onUpdate { copy(mentionSoundInView = !mentionSoundInView) }
        }
    }
}
item(key = "background_sound_route") {
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(
            label = stringResource(R.string.setting_bg_sound),
            choices = listOf(
                fail.terrible.dev.heydrun.BackgroundSoundRoute.ANDROID to stringResource(R.string.setting_bg_sound_android),
                fail.terrible.dev.heydrun.BackgroundSoundRoute.SAME_AS_APP to stringResource(R.string.setting_bg_sound_same),
            ),
            current = s.backgroundSoundRoute,
        ) { v -> onUpdate { copy(backgroundSoundRoute = v) } }
        Text(stringResource(R.string.setting_bg_sound_desc), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.setting_bg_sound_in_app_note), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "notif_group_vibration") { SettingsSubheading(stringResource(R.string.notif_group_vibration)) }
item(key = "set_65") { SettingToggle(stringResource(R.string.setting_vibrate_highlight), s.vibrateOnHighlight) { onUpdate { copy(vibrateOnHighlight = !vibrateOnHighlight) } } }
// Greyed out until vibrating is on.
item(key = "set_66") {
    VibrateIntensityPicker(current = s.vibrateIntensity, disabledReason = turnOnFirst(s.vibrateOnHighlight, R.string.setting_vibrate_highlight)) { picked ->
        onUpdate { copy(vibrateIntensity = picked) }
    }
}
item(key = "highlight_vibration_preview") {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        KitButton(label = stringResource(R.string.vibrate_preview_mention), onClick = { onPreviewHighlightVibration(false) }, enabled = s.vibrateOnHighlight)
        KitButton(label = stringResource(R.string.vibrate_preview_pm), onClick = { onPreviewHighlightVibration(true) }, enabled = s.vibrateOnHighlight)
    }
}

}

/**
 * The In-app sounds category: Heydrun's own sounds and vibrations, which buffers sound and
 * whether they play in the background, then each event's sound under a heading for its kind.
 */
internal fun LazyListScope.soundSettings(
    s: UiSettings,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
    onPreviewSound: (AppSound) -> Unit,
    onPreviewHaptic: (AppSound) -> Unit,
) {
if (onePage) item(key = "hdr_SOUNDS") { OnePageHeader(SettingsCategory.SOUNDS) }
item(key = "app_sounds") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_app_sounds), s.appSoundsEnabled, description = stringResource(R.string.setting_app_sounds_desc)) {
            onUpdate { copy(appSoundsEnabled = !appSoundsEnabled) }
        }
    }
}
// The volume Heydrun's own sounds play at, shown with them off too: the sound in the open
// buffer and notification sounds at Heydrun's sound volume use it.
item(key = "app_sound_stream") {
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(
            label = stringResource(R.string.setting_sound_stream),
            choices = listOf(
                AppSoundStream.NOTIFICATION to stringResource(R.string.sound_stream_notification),
                AppSoundStream.MEDIA to stringResource(R.string.sound_stream_media),
                AppSoundStream.ACCESSIBILITY to stringResource(R.string.sound_stream_accessibility),
                AppSoundStream.ALARM to stringResource(R.string.sound_stream_alarm),
            ),
            current = s.appSoundStream,
        ) { v -> onUpdate { copy(appSoundStream = v) } }
        // What the chosen channel means: its volume, and when it stays quiet.
        Text(
            stringResource(
                when (s.appSoundStream) {
                    AppSoundStream.NOTIFICATION -> R.string.sound_stream_notification_desc
                    AppSoundStream.MEDIA -> R.string.sound_stream_media_desc
                    AppSoundStream.ACCESSIBILITY -> R.string.sound_stream_accessibility_desc
                    AppSoundStream.ALARM -> R.string.sound_stream_alarm_desc
                }
            ),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
item(key = "app_sound_volume") {
    val volumeLabel = stringResource(R.string.setting_sound_volume)
    val volumeValue = "${(s.appSoundVolume * 100).toInt()}%"
    Column(Modifier.fillMaxWidth()) {
        Text(volumeLabel, style = MaterialTheme.typography.titleSmall, modifier = Modifier.clearAndSetSemantics {})
        RemoteSafeSlider(s.appSoundVolume, { v -> onUpdate { copy(appSoundVolume = v) } }, 0f..1f, 0.1f,
            volumeLabel, volumeValue, steps = 9)
    }
}
// Which buffers sound: the one on screen, the one you're in, or all. Greyed out with sounds off.
item(key = "buffer_sounds") {
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(
            label = stringResource(R.string.setting_buffer_sounds),
            choices = listOf(
                fail.terrible.dev.heydrun.BufferSounds.ON_SCREEN to stringResource(R.string.buffer_sounds_on_screen),
                fail.terrible.dev.heydrun.BufferSounds.CURRENT to stringResource(R.string.buffer_sounds_current),
                fail.terrible.dev.heydrun.BufferSounds.ALL to stringResource(R.string.buffer_sounds_all),
            ),
            current = s.bufferSounds,
            enabled = s.appSoundsEnabled,
            disabledReason = turnOnFirst(s.appSoundsEnabled, R.string.setting_app_sounds),
        ) { v -> onUpdate { copy(bufferSounds = v) } }
        Text(stringResource(R.string.setting_buffer_sounds_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "app_sounds_background") {
    // Android plays an app's sound in the background only from a foreground service, which
    // Keep the connection alive is, so this waits for it.
    SwitchRow(
        label = stringResource(R.string.setting_app_sounds_background),
        checked = s.appSoundsInBackground,
        onCheckedChange = { want -> onUpdate { copy(appSoundsInBackground = want) } },
        description = stringResource(R.string.setting_app_sounds_background_desc),
        enabled = s.keepAliveInBackground,
        disabledReason = stringResource(R.string.kit_turn_on_first_in, stringResource(R.string.setting_keep_alive), stringResource(R.string.settings_cat_connection)),
    )
}
// Every event's own switch at once, rather than thirty switches one by one.
if (s.appSoundsEnabled) item(key = "sound_packs") { SoundPackButtons(onUpdate) }
if (s.appSoundsEnabled) item(key = "app_sounds_all") {
    AllOnOffButtons(
        onLabel = stringResource(R.string.setting_all_sounds_on),
        offLabel = stringResource(R.string.setting_all_sounds_off),
        onAll = { onUpdate { copy(appSoundsOff = emptySet()) } },
        offAll = { onUpdate { copy(appSoundsOff = AppSound.toggles.map { it.toggle }.toSet()) } },
    )
}
item(key = "app_haptics") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_app_haptics), s.appHapticsEnabled, description = stringResource(R.string.setting_app_haptics_desc)) {
            onUpdate { copy(appHapticsEnabled = !appHapticsEnabled) }
        }
    }
}
if (s.appHapticsEnabled) item(key = "app_haptics_all") {
    AllOnOffButtons(
        onLabel = stringResource(R.string.setting_all_vibrations_on),
        offLabel = stringResource(R.string.setting_all_vibrations_off),
        onAll = { onUpdate { copy(appHapticsOff = emptySet()) } },
        offAll = { onUpdate { copy(appHapticsOff = AppSound.toggles.map { it.toggle }.toSet()) } },
    )
}
// Greyed out with vibrations off.
run {
    item(key = "app_haptic_type") {
        ChoicePicker(
            label = stringResource(R.string.setting_haptic_type),
            choices = listOf(
                HapticType.EFFECTS to stringResource(R.string.haptic_type_effects),
                HapticType.PULSES to stringResource(R.string.haptic_type_pulses),
                HapticType.ON_OFF to stringResource(R.string.haptic_type_on_off),
            ),
            current = s.appHapticType,
            enabled = s.appHapticsEnabled,
            disabledReason = turnOnFirst(s.appHapticsEnabled, R.string.setting_app_haptics),
        ) { v -> onUpdate { copy(appHapticType = v) } }
        Text(stringResource(R.string.setting_haptic_type_desc), style = MaterialTheme.typography.bodySmall)
    }
    item(key = "app_haptic_strength") {
        VibrateIntensityPicker(current = s.appHapticStrength, disabledReason = turnOnFirst(s.appHapticsEnabled, R.string.setting_app_haptics)) { picked -> onUpdate { copy(appHapticStrength = picked) } }
    }
    item(key = "app_haptic_silent") {
        SettingToggle(stringResource(R.string.setting_haptic_silent), s.appHapticWhenSilent, disabledReason = turnOnFirst(s.appHapticsEnabled, R.string.setting_app_haptics)) {
            onUpdate { copy(appHapticWhenSilent = !appHapticWhenSilent) }
        }
    }
}
if (s.appSoundsEnabled || s.appHapticsEnabled) {
    // A switch per kind of sound, each with Play and Change, under a heading for its kind. Keys
    // are the setting names, which are unique.
    for ((group, sounds) in SOUND_GROUPS) {
        item(key = "sound_group_$group") { SettingsSubheading(stringResource(group)) }
        for (snd in sounds) {
            item(key = "app_sound_" + snd.toggle) { SoundRow(snd, s, onUpdate, onPreviewSound, onPreviewHaptic) }
        }
    }
}
}

/** Each event's sound, by kind, in the order the In-app sounds page lists them. */
internal val SOUND_GROUPS: List<Pair<Int, List<AppSound>>> = listOf(
    R.string.sound_group_messages to listOf(
        AppSound.MESSAGE, AppSound.OWN_MESSAGE, AppSound.ACTION, AppSound.OWN_ACTION, AppSound.NOTICE, AppSound.OWN_NOTICE,
    ),
    R.string.sound_group_private to listOf(
        AppSound.PRIVATE, AppSound.OWN_PRIVATE, AppSound.MENTION, AppSound.HIGHLIGHT, AppSound.REACTED,
        AppSound.OWN_REACTION, AppSound.TYPING,
    ),
    R.string.sound_group_channel to listOf(
        AppSound.JOIN, AppSound.PART, AppSound.KICK, AppSound.OWN_KICK, AppSound.QUIT, AppSound.NICK, AppSound.TOPIC, AppSound.NETSPLIT, AppSound.KNOCK,
    ),
    R.string.sound_group_you to listOf(
        AppSound.OP, AppSound.DEOP, AppSound.VOICE, AppSound.DEVOICE, AppSound.KICKED, AppSound.BANNED,
        AppSound.LOCKED, AppSound.INVITE,
    ),
    R.string.sound_group_account to listOf(
        AppSound.IDENTIFY, AppSound.IDENTIFIED, AppSound.IDENTIFY_FAILED, AppSound.MEMO,
    ),
    R.string.sound_group_network to listOf(
        AppSound.CONNECTED, AppSound.DISCONNECTED, AppSound.NOTIFY_ONLINE, AppSound.NOTIFY_OFFLINE, AppSound.DCC_OFFER,
    ),
    R.string.snote_title to listOf(
        AppSound.SNOTE_CONNECT, AppSound.SNOTE_EXIT, AppSound.SNOTE_ALERT, AppSound.SNOTE,
    ),
)

/**
 * Gives the notification categories the in-app sounds as set, after saying what it replaces and
 * what may be reset: Android lets an app set a category's sound only by making it again.
 */
@androidx.compose.runtime.Composable
private fun ApplyAppSoundsButton(s: UiSettings) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    val feedback = LocalFeedback.current
    val scope = rememberCoroutineScope()
    var confirm by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        KitButton(label = stringResource(R.string.notif_apply_app_sounds), onClick = { confirm = true })
        Text(stringResource(R.string.notif_apply_app_sounds_desc), style = MaterialTheme.typography.bodySmall)
    }
    if (confirm) {
        fail.terrible.dev.heydrun.ui.kit.ConfirmDialog(
            title = stringResource(R.string.notif_apply_app_sounds_title),
            body = stringResource(R.string.notif_apply_app_sounds_body),
            confirmLabel = stringResource(R.string.notif_apply_app_sounds_confirm),
            onConfirm = {
                confirm = false
                val chosen = s.appSoundCustom
                scope.launch {
                    val n = withContext(Dispatchers.IO) {
                        runCatching { fail.terrible.dev.heydrun.NotificationHelper(ctx).applyAppSounds(chosen) }.getOrDefault(0)
                    }
                    feedback(res.getString(R.string.notif_apply_app_sounds_done, n))
                }
            },
            onDismiss = { confirm = false },
        )
    }
}

/**
 * A sound pack, from a folder or a zip, sets every sound it has a file for at once;
 * Use Heydrun's sounds puts them all back. Each says what it did.
 */
@androidx.compose.runtime.Composable
private fun SoundPackButtons(onUpdate: (UiSettings.() -> UiSettings) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    val feedback = LocalFeedback.current
    val scope = rememberCoroutineScope()
    fun use(load: () -> Map<String, String>) {
        scope.launch {
            val found = withContext(Dispatchers.IO) { runCatching(load).getOrDefault(emptyMap()) }
            if (found.isEmpty()) feedback(res.getString(R.string.sound_pack_none))
            else {
                onUpdate { copy(appSoundCustom = appSoundCustom + found) }
                feedback(res.getString(R.string.sound_pack_set, found.size))
            }
        }
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            use { fail.terrible.dev.heydrun.soundPackFromFolder(ctx, uri) }
        }
    }
    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) use { fail.terrible.dev.heydrun.soundPackFromZip(ctx, uri) }
    }
    val resetLabel = stringResource(R.string.sound_pack_reset)
    val resetDone = stringResource(R.string.sound_pack_reset_done)
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.sound_pack_desc), style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KitButton(label = stringResource(R.string.sound_pack_folder), onClick = { folderPicker.launch(null) })
            KitButton(label = stringResource(R.string.sound_pack_zip), onClick = {
                zipPicker.launch(arrayOf("application/zip", "application/x-zip-compressed"))
            })
            KitButton(label = resetLabel, onClick = { onUpdate { copy(appSoundCustom = emptyMap()) }; feedback(resetDone) })
        }
    }
}

/**
 * Turns every event's sound, or every event's vibration, on or off at once. Each says what it
 * did, since the switches it changes are further down, out of sight and away from focus.
 */
@androidx.compose.runtime.Composable
private fun AllOnOffButtons(onLabel: String, offLabel: String, onAll: () -> Unit, offAll: () -> Unit) {
    val feedback = LocalFeedback.current
    // Named by their text, so Voice Access finds each by what it says.
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        KitButton(label = onLabel, onClick = { onAll(); feedback(onLabel) })
        KitButton(label = offLabel, onClick = { offAll(); feedback(offLabel) })
    }
}
