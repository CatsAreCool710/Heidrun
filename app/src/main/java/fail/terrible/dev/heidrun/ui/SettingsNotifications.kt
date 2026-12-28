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

@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package fail.terrible.dev.heidrun.ui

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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import fail.terrible.dev.heidrun.AppSound
import fail.terrible.dev.heidrun.AppSoundStream
import fail.terrible.dev.heidrun.HapticType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.R
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.UiState
import fail.terrible.dev.heidrun.ui.kit.ActionRow
import fail.terrible.dev.heidrun.ui.kit.ChoicePicker
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.LocalFeedback
import fail.terrible.dev.heidrun.ui.kit.SwitchRow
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
    // Heidrun's own Do not disturb: the switch is on until turned off; /dnd sets it for a while.
    val on = fail.terrible.dev.heidrun.dndOn(s.dndUntilMs)
    val until = s.dndUntilMs
    val status = when {
        !on -> null
        until == fail.terrible.dev.heidrun.DND_UNTIL_OFF -> stringResource(R.string.dnd_on)
        else -> stringResource(R.string.dnd_on_until, fail.terrible.dev.heidrun.untilText(ctx, until))
    }
    SettingToggle(
        stringResource(R.string.dnd_title), on,
        description = listOfNotNull(status, stringResource(R.string.setting_dnd_desc)).joinToString(" "),
    ) {
        onUpdate { if (on) copy(dndUntilMs = 0L, dndAwayNow = false) else copy(dndUntilMs = fail.terrible.dev.heidrun.DND_UNTIL_OFF, dndAwayNow = dndSetAway) }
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
                val nicks = v.split(',', ' ').map { it.trim() }.filter { fail.terrible.dev.heidrun.isIrcName(it) }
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
item(key = "notif_group_sound") { SettingsSubheading(stringResource(R.string.notif_group_sound)) }
// Android's own settings for each notification category: sound, vibration, importance.
item(key = "notif_categories") {
    Column(Modifier.fillMaxWidth()) {
        // Two sets of sounds, set in two places, which isn't obvious.
        Text(stringResource(R.string.notif_sounds_explain), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 8.dp))
        KitButton(label = stringResource(R.string.setting_notif_categories), onClick = {
                fail.terrible.dev.heidrun.NotificationHelper(ctx).ensureChannels()
                ctx.startActivityOrToast(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            })
        Text(stringResource(R.string.setting_notif_categories_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "notif_apply_app_sounds") { ApplyAppSoundsButton(s, onUpdate) }
item(key = "set_64") { SettingToggle(stringResource(R.string.setting_sound_highlight), s.playSoundOnHighlight) { onUpdate { copy(playSoundOnHighlight = !playSoundOnHighlight) } } }
// The notification sounds as Android has them now, which may be the user's own choice.
item(key = "notif_sound_preview") {
    val quietText = stringResource(R.string.notif_preview_quiet)
    val feedback = LocalFeedback.current
    // Says why nothing plays, when silent mode or Do Not Disturb would keep the notification quiet.
    // The network in view, whose own categories its notifications sound from.
    val soundNetwork = (state.networks.firstOrNull { it.id == state.activeNetworkId } ?: state.networks.firstOrNull())?.name.orEmpty()
    fun preview(pm: Boolean, word: Boolean = false) {
        // On the Sound channel, as these sound while Heidrun is open.
        if (!fail.terrible.dev.heidrun.NotificationHelper(ctx).previewChannelSound(pm = pm, word = word, stream = s.appSoundStream, networkName = soundNetwork)) {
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
                fail.terrible.dev.heidrun.BackgroundSoundRoute.ANDROID to stringResource(R.string.setting_bg_sound_android),
                fail.terrible.dev.heidrun.BackgroundSoundRoute.SAME_AS_APP to stringResource(R.string.setting_bg_sound_same),
            ),
            current = s.backgroundSoundRoute,
        ) { v -> onUpdate { copy(backgroundSoundRoute = v) } }
        Text(stringResource(R.string.setting_bg_sound_desc), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.setting_bg_sound_in_app_note), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "notif_group_vibration") { SettingsSubheading(stringResource(R.string.notif_group_vibration)) }
item(key = "set_65") { SettingToggle(stringResource(R.string.setting_vibrate_highlight), s.vibrateOnHighlight, modifier = Modifier.settingTarget("set_65"), reveals = true) { onUpdate { copy(vibrateOnHighlight = !vibrateOnHighlight) } } }
// Shown with vibrating on.
if (s.vibrateOnHighlight) {
    item(key = "set_66") {
        VibrateIntensityPicker(current = s.vibrateIntensity) { picked ->
            onUpdate { copy(vibrateIntensity = picked) }
        }
    }
    item(key = "highlight_vibration_preview") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            KitButton(label = stringResource(R.string.vibrate_preview_mention), onClick = { onPreviewHighlightVibration(false) })
            KitButton(label = stringResource(R.string.vibrate_preview_pm), onClick = { onPreviewHighlightVibration(true) })
        }
    }
}

}

/**
 * The In-app sounds category: Heidrun's own sounds and vibrations, which buffers sound and
 * whether they play in the background, then each event's sound under a heading for its kind.
 */
internal fun LazyListScope.soundSettings(
    s: UiSettings,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
    onPreviewSound: (AppSound) -> Unit,
    onPreviewHaptic: (AppSound) -> Unit,
    onOpenGroup: (SettingsCategory) -> Unit = {},
) {
if (onePage) item(key = "hdr_SOUNDS") { OnePageHeader(SettingsCategory.SOUNDS) }
// The setup step's choices again, all on one screen.
item(key = "sound_again") {
    ActionRow(label = stringResource(R.string.firstrun_choose_again), description = stringResource(R.string.firstrun_sound_title), onClick = { onUpdate { copy(setupStepsDone = setupStepsDone - fail.terrible.dev.heidrun.SetupStep.SOUNDS) } })
}
item(key = "app_sounds") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_app_sounds), s.appSoundsEnabled, description = stringResource(R.string.setting_app_sounds_desc), modifier = Modifier.settingTarget("app_sounds"), reveals = true) {
            onUpdate { copy(appSoundsEnabled = !appSoundsEnabled) }
        }
    }
}
// The volume Heidrun's own sounds play at, shown with them off too: the sound in the open
// buffer and notification sounds at Heidrun's sound volume use it.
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
        // What the chosen channel means: its volume, when it stays quiet, and that App volume
        // turns Heidrun down from it.
        Text(
            stringResource(
                when (s.appSoundStream) {
                    AppSoundStream.NOTIFICATION -> R.string.sound_stream_notification_desc
                    AppSoundStream.MEDIA -> R.string.sound_stream_media_desc
                    AppSoundStream.ACCESSIBILITY -> R.string.sound_stream_accessibility_desc
                    AppSoundStream.ALARM -> R.string.sound_stream_alarm_desc
                }
            ) + " " + stringResource(R.string.sound_stream_base),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
item(key = "app_sound_volume") {
    val volumeLabel = stringResource(R.string.setting_sound_volume)
    val volumeValue = "${Math.round(s.appSoundVolume * 100)}%"
    Column(Modifier.fillMaxWidth()) {
        Text(volumeLabel, style = MaterialTheme.typography.titleSmall, modifier = Modifier.clearAndSetSemantics {})
        RemoteSafeSlider(s.appSoundVolume, { v -> onUpdate { copy(appSoundVolume = v) } }, 0f..1f, 0.1f,
            volumeLabel, volumeValue, steps = 9)
        Text(stringResource(R.string.setting_sound_volume_desc), style = MaterialTheme.typography.bodySmall)
    }
}
// Which buffers sound: the one on screen, the one you're in, or all.
if (s.appSoundsEnabled) item(key = "buffer_sounds") { BufferSoundsSetting(s, onUpdate) }
if (s.appSoundsEnabled) item(key = "hidden_event_sounds") {
    SettingToggle(stringResource(R.string.setting_sounds_hidden_events), s.soundsForHiddenEvents,
        description = stringResource(R.string.setting_sounds_hidden_events_desc)) {
        onUpdate { copy(soundsForHiddenEvents = !soundsForHiddenEvents) }
    }
}
item(key = "app_sounds_background") {
    // Android plays an app's sound in the background only from a foreground service, which
    // Keep the connection alive is, so this waits for it.
    Column(Modifier.fillMaxWidth()) {
    SwitchRow(
        label = stringResource(R.string.setting_app_sounds_background),
        checked = s.appSoundsInBackground,
        onCheckedChange = { want -> onUpdate { copy(appSoundsInBackground = want) } },
        description = stringResource(R.string.setting_app_sounds_background_desc),
        enabled = s.keepAliveInBackground,
        disabledReason = stringResource(R.string.kit_turn_on_first_in, stringResource(R.string.setting_keep_alive), stringResource(R.string.settings_cat_connection)),
    )
    if (!s.keepAliveInBackground) GoToSettingButton(SettingTargets.keepAlive, R.string.setting_keep_alive)
    }
}
// Its own switch, so the background can have sounds, vibration or both; it waits for the same.
item(key = "vibrate_background") {
    SwitchRow(
        label = stringResource(R.string.setting_vibrate_background),
        checked = s.sounds.vibrateInBackground,
        onCheckedChange = { want -> onUpdate { copy(sounds = sounds.copy(vibrateInBackground = want)) } },
        description = stringResource(R.string.setting_vibrate_background_desc),
        enabled = s.keepAliveInBackground,
        disabledReason = stringResource(R.string.kit_turn_on_first_in, stringResource(R.string.setting_keep_alive), stringResource(R.string.settings_cat_connection)),
    )
}
// While the phone's own Do Not Disturb is on: a clear choice, following it by default. It's for
// the sounds and the vibration in the background alike.
item(key = "app_sounds_android_dnd") {
    val inBackground = s.appSoundsInBackground || s.sounds.vibrateInBackground
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(
            label = stringResource(R.string.setting_app_sounds_android_dnd),
            choices = listOf(
                fail.terrible.dev.heidrun.AndroidDndSounds.FOLLOW to stringResource(R.string.android_dnd_sounds_follow),
                fail.terrible.dev.heidrun.AndroidDndSounds.PLAY to stringResource(R.string.android_dnd_sounds_play),
            ),
            current = s.appSoundsAndroidDnd,
            enabled = inBackground,
            disabledReason = turnOnFirst(inBackground, R.string.setting_app_sounds_background),
        ) { v -> onUpdate { copy(appSoundsAndroidDnd = v) } }
        Text(stringResource(R.string.setting_app_sounds_android_dnd_desc), style = MaterialTheme.typography.bodySmall)
    }
}
if (s.appSoundsEnabled) item(key = "sound_theme") { SoundThemePicker(s, onUpdate) }
// Every event's own switch at once, rather than thirty switches one by one.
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
        SettingToggle(stringResource(R.string.setting_app_haptics), s.appHapticsEnabled, description = stringResource(R.string.setting_app_haptics_desc), modifier = Modifier.settingTarget("app_haptics"), reveals = true) {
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
// Shown with vibrations on.
if (s.appHapticsEnabled) {
    item(key = "app_haptic_type") {
        ChoicePicker(
            label = stringResource(R.string.setting_haptic_type),
            choices = listOf(
                HapticType.EFFECTS to stringResource(R.string.haptic_type_effects),
                HapticType.PULSES to stringResource(R.string.haptic_type_pulses),
                HapticType.ON_OFF to stringResource(R.string.haptic_type_on_off),
            ),
            current = s.appHapticType,
        ) { v -> onUpdate { copy(appHapticType = v) } }
        Text(stringResource(R.string.setting_haptic_type_desc), style = MaterialTheme.typography.bodySmall)
    }
    item(key = "app_haptic_strength") {
        VibrateIntensityPicker(current = s.appHapticStrength) { picked -> onUpdate { copy(appHapticStrength = picked) } }
    }
    item(key = "app_haptic_silent") {
        SettingToggle(stringResource(R.string.setting_haptic_silent), s.appHapticWhenSilent) {
            onUpdate { copy(appHapticWhenSilent = !appHapticWhenSilent) }
        }
    }
}
// How sounds are spaced out, shown with In-app sounds off too, as notification sounds follow it.
// Above the events, so it isn't after them all. On one page, its page follows this one.
if (!onePage) item(key = "sound_flood_open") {
    CountsButton(
        title = stringResource(R.string.sound_flood_title),
        counts = stringResource(if (s.sounds.limitFloods) R.string.sound_flood_on else R.string.sound_flood_off),
        onOpen = { onOpenGroup(SettingsCategory.SOUND_FLOOD) },
        actions = emptyList(),
        targetKey = SettingsCategory.SOUND_FLOOD.openerKey,
    )
}
// Each kind of event has a page of its own, opened from here; on one page they follow this one.
if (!onePage && (s.appSoundsEnabled || s.appHapticsEnabled)) {
    item(key = "sound_groups") { SettingsSubheading(stringResource(R.string.sound_groups_heading)) }
    for ((page, sounds) in SOUND_GROUPS) {
        item(key = "sound_group_" + page.name) { SoundGroupButton(page, sounds, s, onUpdate) { onOpenGroup(page) } }
    }
}
}

/**
 * One kind of event's page: its own All on and All off, then a switch per event, each with
 * Preview and Change. Keys are the setting names, which are unique.
 */
internal fun LazyListScope.soundGroupSettings(
    page: SettingsCategory,
    s: UiSettings,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onePage: Boolean,
    onPreviewSound: (AppSound) -> Unit,
    onPreviewHaptic: (AppSound) -> Unit,
    onOpen: (SettingsCategory) -> Unit,
) {
    val sounds = SOUND_GROUPS.firstOrNull { it.first == page }?.second ?: return
    val toggles = sounds.map { it.toggle }.toSet()
    if (onePage) item(key = "hdr_${page.name}") { OnePageHeader(page) }
    if (s.appSoundsEnabled) item(key = "${page.name}_sounds_all") {
        AllOnOffButtons(
            onLabel = stringResource(R.string.setting_all_sounds_on),
            offLabel = stringResource(R.string.setting_all_sounds_off),
            onAll = { onUpdate { copy(appSoundsOff = appSoundsOff - toggles) } },
            offAll = { onUpdate { copy(appSoundsOff = appSoundsOff + toggles) } },
        )
    }
    if (s.appHapticsEnabled) item(key = "${page.name}_haptics_all") {
        AllOnOffButtons(
            onLabel = stringResource(R.string.setting_all_vibrations_on),
            offLabel = stringResource(R.string.setting_all_vibrations_off),
            onAll = { onUpdate { copy(appHapticsOff = appHapticsOff - toggles) } },
            offAll = { onUpdate { copy(appHapticsOff = appHapticsOff + toggles) } },
        )
    }
    // Each kind of server notice also has its own sound switch there, and plays only with both on.
    if (page == SettingsCategory.SOUNDS_SNOTES) item(key = "sounds_snotes_also") {
        Column(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.sound_snotes_also), style = MaterialTheme.typography.bodySmall)
            KitButton(label = stringResource(R.string.settings_go_to, stringResource(R.string.snote_title)),
                onClick = { onOpen(SettingsCategory.SNOTES) }, style = ButtonStyle.TEXT)
        }
    }
    for (snd in sounds) {
        item(key = "app_sound_" + snd.toggle) { SoundRow(snd, s, onUpdate, onPreviewSound, onPreviewHaptic) }
    }
}

/**
 * A kind of event's button on In-app sounds, saying how many of its sounds and vibrations are on.
 * Its All on and All off are actions too, so a screen reader can switch them without opening it.
 */
@androidx.compose.runtime.Composable
private fun SoundGroupButton(
    page: SettingsCategory,
    sounds: List<AppSound>,
    s: UiSettings,
    onUpdate: (UiSettings.() -> UiSettings) -> Unit,
    onOpen: () -> Unit,
) {
    val title = stringResource(page.titleRes)
    val toggles = sounds.map { it.toggle }.toSet()
    val counts = listOfNotNull(
        if (s.appSoundsEnabled) stringResource(R.string.sound_group_sounds_on, toggles.count { it !in s.appSoundsOff }, toggles.size) else null,
        if (s.appHapticsEnabled) stringResource(R.string.sound_group_vibrations_on, toggles.count { it !in s.appHapticsOff }, toggles.size) else null,
    ).joinToString(", ")
    CountsButton(title, counts, onOpen, targetKey = page.openerKey, actions = listOfNotNull(
        if (s.appSoundsEnabled) stringResource(R.string.setting_all_sounds_on) to { onUpdate { copy(appSoundsOff = appSoundsOff - toggles) } } else null,
        if (s.appSoundsEnabled) stringResource(R.string.setting_all_sounds_off) to { onUpdate { copy(appSoundsOff = appSoundsOff + toggles) } } else null,
        if (s.appHapticsEnabled) stringResource(R.string.setting_all_vibrations_on) to { onUpdate { copy(appHapticsOff = appHapticsOff - toggles) } } else null,
        if (s.appHapticsEnabled) stringResource(R.string.setting_all_vibrations_off) to { onUpdate { copy(appHapticsOff = appHapticsOff + toggles) } } else null,
    ))
}

/**
 * A button opening a page of settings, read with how many of them are on, such as "Sounds on:
 * 3 of 9", and with [actions], each a label and what it does, to change them without opening it.
 * [targetKey]: its row's key, so it takes the focus as a setting gone to does, as on coming back.
 */
@androidx.compose.runtime.Composable
internal fun CountsButton(title: String, counts: String, onOpen: () -> Unit, actions: List<Pair<String, () -> Unit>>, targetKey: String? = null) {
    val feedback = LocalFeedback.current
    val custom = actions.map { (label, act) -> CustomAccessibilityAction(label) { feedback(label); act(); true } }
    Column(Modifier.fillMaxWidth()) {
        KitButton(label = title, onClick = onOpen, description = if (counts.isEmpty()) title else "$title, $counts",
            modifier = (if (targetKey != null) Modifier.settingTarget(targetKey) else Modifier).semantics { customActions = custom })
        // Read with the button, so not again on its own.
        if (counts.isNotEmpty()) Text(counts, style = MaterialTheme.typography.bodySmall, modifier = Modifier.clearAndSetSemantics {})
    }
}

/** Each event's sound, by kind: a page for each, in the order In-app sounds lists them. */
internal val SOUND_GROUPS: List<Pair<SettingsCategory, List<AppSound>>> = listOf(
    SettingsCategory.SOUNDS_MESSAGES to listOf(
        AppSound.MESSAGE, AppSound.OWN_MESSAGE, AppSound.ACTION, AppSound.OWN_ACTION, AppSound.NOTICE, AppSound.OWN_NOTICE, AppSound.SEND_FAILED,
    ),
    SettingsCategory.SOUNDS_PRIVATE to listOf(
        AppSound.PRIVATE, AppSound.OWN_PRIVATE, AppSound.MENTION, AppSound.HIGHLIGHT_WORD, AppSound.REACTED,
        AppSound.OWN_REACTION, AppSound.TYPING, AppSound.AWAY, AppSound.CTCP, AppSound.REMINDER,
    ),
    SettingsCategory.SOUNDS_CHANNEL to listOf(
        AppSound.JOIN, AppSound.PART, AppSound.KICK, AppSound.OWN_KICK, AppSound.QUIT, AppSound.NICK, AppSound.TOPIC, AppSound.NETSPLIT, AppSound.KNOCK,
        AppSound.GONE_AWAY, AppSound.BACK, AppSound.OWN_JOIN, AppSound.OWN_PART,
        AppSound.OWN_VOICE, AppSound.OWN_DEVOICE, AppSound.OWN_OP, AppSound.OWN_DEOP,
        AppSound.OWN_BAN, AppSound.OWN_UNBAN, AppSound.OWN_TOPIC, AppSound.OWN_INVITE, AppSound.OWN_NICK,
    ),
    SettingsCategory.SOUNDS_YOU to listOf(
        AppSound.OP, AppSound.DEOP, AppSound.VOICE, AppSound.DEVOICE, AppSound.KICKED, AppSound.BANNED,
        AppSound.LOCKED, AppSound.INVITE,
    ),
    SettingsCategory.SOUNDS_ACCOUNT to listOf(
        AppSound.IDENTIFY, AppSound.IDENTIFIED, AppSound.IDENTIFY_FAILED, AppSound.MEMO, AppSound.ENCRYPTED, AppSound.UNENCRYPTED,
        AppSound.OWN_AWAY, AppSound.OWN_BACK,
    ),
    SettingsCategory.SOUNDS_CONNECTION to listOf(
        AppSound.CONNECTED, AppSound.DISCONNECTED, AppSound.CONNECT_FAILED, AppSound.LAG_HIGH, AppSound.LAG_OK,
    ),
    SettingsCategory.SOUNDS_NOTIFY_FILES to listOf(
        AppSound.NOTIFY_ONLINE, AppSound.NOTIFY_OFFLINE, AppSound.DCC_OFFER, AppSound.DCC_DONE, AppSound.DCC_FAILED, AppSound.UPLOAD_DONE,
    ),
    SettingsCategory.SOUNDS_AROUND to listOf(
        AppSound.BUFFER_OPENED, AppSound.BUFFER_CLOSED, AppSound.SWITCHED, AppSound.COPIED,
        AppSound.EDGE, AppSound.COMMAND_FAILED,
    ),
    SettingsCategory.SOUNDS_SNOTES to listOf(
        AppSound.SNOTE_CONNECT, AppSound.SNOTE_EXIT, AppSound.SNOTE_ALERT, AppSound.SNOTE, AppSound.WALLOPS,
    ),
)

/**
 * Gives the notification categories the in-app sounds as set, after saying what it replaces and
 * what may be reset: Android lets an app set a category's sound only by making it again.
 */
@androidx.compose.runtime.Composable
private fun ApplyAppSoundsButton(s: UiSettings, onUpdate: (UiSettings.() -> UiSettings) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    val feedback = LocalFeedback.current
    val scope = rememberCoroutineScope()
    var confirm by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        KitButton(label = stringResource(R.string.notif_apply_app_sounds), onClick = { confirm = true })
        Text(stringResource(R.string.notif_apply_app_sounds_desc), style = MaterialTheme.typography.bodySmall)
        // Given once, the categories keep those sounds: say so when the theme or a sound has changed since.
        val now = fail.terrible.dev.heidrun.soundsFingerprint(fail.terrible.dev.heidrun.soundsInUse(ctx, s))
        if (s.notifSoundsApplied.isNotEmpty() && s.notifSoundsApplied != now) {
            Text(stringResource(R.string.notif_sounds_out_of_date), style = MaterialTheme.typography.bodySmall)
        }
    }
    if (confirm) {
        fail.terrible.dev.heidrun.ui.kit.ConfirmDialog(
            title = stringResource(R.string.notif_apply_app_sounds_title),
            body = stringResource(R.string.notif_apply_app_sounds_body),
            confirmLabel = stringResource(R.string.notif_apply_app_sounds_confirm),
            onConfirm = {
                confirm = false
                val chosen = fail.terrible.dev.heidrun.soundsInUse(ctx, s)
                scope.launch {
                    val n = withContext(Dispatchers.IO) {
                        runCatching { fail.terrible.dev.heidrun.NotificationHelper(ctx).applyAppSounds(chosen) }.getOrDefault(0)
                    }
                    if (n > 0) onUpdate { copy(notifSoundsApplied = fail.terrible.dev.heidrun.soundsFingerprint(chosen)) }
                    feedback(res.getString(R.string.notif_apply_app_sounds_done, n))
                }
            },
            onDismiss = { confirm = false },
        )
    }
}

/**
 * The sound theme: Heidrun's own or one added from a zip, by name and author, with what it has;
 * Add a theme, and Remove for an added one. Each says what it did.
 */
@androidx.compose.runtime.Composable
private fun SoundThemePicker(s: UiSettings, onUpdate: (UiSettings.() -> UiSettings) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    val feedback = LocalFeedback.current
    val scope = rememberCoroutineScope()
    var themes by remember { mutableStateOf(fail.terrible.dev.heidrun.installedThemes(ctx)) }
    var removing by remember { mutableStateOf<fail.terrible.dev.heidrun.SoundTheme?>(null) }
    // A theme no longer installed, such as after restoring a backup on another phone, is Heidrun's.
    val current = themes.firstOrNull { it.id == s.soundTheme }
    fun label(t: fail.terrible.dev.heidrun.SoundTheme) = res.getString(R.string.sound_theme_by, t.info.name, t.info.author)
    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching { fail.terrible.dev.heidrun.installThemeZip(ctx, uri) }
                    .getOrDefault(fail.terrible.dev.heidrun.ThemeInstall.NoSounds)
            }
            when (r) {
                is fail.terrible.dev.heidrun.ThemeInstall.Added -> {
                    themes = fail.terrible.dev.heidrun.installedThemes(ctx)
                    onUpdate { copy(soundTheme = r.theme.id) }
                    feedback(res.getString(R.string.sound_theme_added, label(r.theme), r.theme.sounds.size))
                }
                fail.terrible.dev.heidrun.ThemeInstall.NoInfo -> feedback(res.getString(R.string.sound_theme_no_info))
                fail.terrible.dev.heidrun.ThemeInstall.NoSounds -> feedback(res.getString(R.string.sound_theme_none))
            }
        }
    }
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(
            label = stringResource(R.string.sound_theme),
            choices = listOf(fail.terrible.dev.heidrun.HEIDRUN_THEME to
                stringResource(R.string.sound_theme_by, "Heidrun", stringResource(R.string.sound_theme_heidrun_author))) +
                themes.map { it.id to label(it) },
            current = current?.id ?: fail.terrible.dev.heidrun.HEIDRUN_THEME,
        ) { v -> onUpdate { copy(soundTheme = v) } }
        // What the theme is, and how much of it is its own.
        Text(
            if (current == null) stringResource(R.string.sound_theme_heidrun_desc)
            else listOfNotNull(
                current.info.description,
                stringResource(R.string.sound_theme_coverage, current.sounds.size, fail.terrible.dev.heidrun.AppSound.toggles.size),
            ).joinToString(" "),
            style = MaterialTheme.typography.bodySmall,
        )
        Text(stringResource(R.string.sound_theme_desc), style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KitButton(label = stringResource(R.string.sound_theme_add), onClick = {
                zipPicker.launch(arrayOf("application/zip", "application/x-zip-compressed"))
            })
            if (current != null) KitButton(label = stringResource(R.string.sound_theme_remove), onClick = { removing = current })
        }
    }
    removing?.let { t ->
        fail.terrible.dev.heidrun.ui.kit.ConfirmDialog(
            title = stringResource(R.string.sound_theme_remove_title, label(t)),
            body = stringResource(R.string.sound_theme_remove_body),
            confirmLabel = stringResource(R.string.sound_theme_remove),
            onConfirm = {
                removing = null
                fail.terrible.dev.heidrun.removeTheme(ctx, t.id)
                themes = fail.terrible.dev.heidrun.installedThemes(ctx)
                onUpdate { copy(soundTheme = fail.terrible.dev.heidrun.HEIDRUN_THEME) }
                feedback(res.getString(R.string.sound_theme_removed, label(t)))
            },
            onDismiss = { removing = null },
        )
    }
}

/**
 * Turns a set of switches on or off at once, such as every event's sound. Each says what it did,
 * since the switches it changes are further down, out of sight and away from focus: before the
 * change, so it's said at once rather than after the screen reader has gone through every switch
 * the change redrew.
 */
@androidx.compose.runtime.Composable
internal fun AllOnOffButtons(onLabel: String, offLabel: String, onAll: () -> Unit, offAll: () -> Unit) {
    val feedback = LocalFeedback.current
    // Named by their text, so Voice Access finds each by what it says.
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        KitButton(label = onLabel, onClick = { feedback(onLabel); onAll() })
        KitButton(label = offLabel, onClick = { feedback(offLabel); offAll() })
    }
}

/** Which buffers sound: the one on screen, the one you're in, or all. */
@Composable
internal fun BufferSoundsSetting(s: UiSettings, onUpdate: (UiSettings.() -> UiSettings) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        ChoicePicker(
            label = stringResource(R.string.setting_buffer_sounds),
            choices = listOf(
                fail.terrible.dev.heidrun.BufferSounds.ON_SCREEN to stringResource(R.string.buffer_sounds_on_screen),
                fail.terrible.dev.heidrun.BufferSounds.CURRENT to stringResource(R.string.buffer_sounds_current),
                fail.terrible.dev.heidrun.BufferSounds.ALL to stringResource(R.string.buffer_sounds_all),
            ),
            current = s.bufferSounds,
        ) { v -> onUpdate { copy(bufferSounds = v) } }
        Text(stringResource(R.string.setting_buffer_sounds_desc), style = MaterialTheme.typography.bodySmall)
    }
}
