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

@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.boxlabs.hexdroid.ui

import androidx.compose.foundation.lazy.LazyListScope
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import com.boxlabs.hexdroid.AppSound
import com.boxlabs.hexdroid.AppSoundStream
import com.boxlabs.hexdroid.HapticType
import com.boxlabs.hexdroid.SpeechEngine
import com.boxlabs.hexdroid.actionFor
import com.boxlabs.hexdroid.keyFor
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import com.boxlabs.hexdroid.ChatFontStyle
import com.boxlabs.hexdroid.FontChoice
import com.boxlabs.hexdroid.NickStyle
import com.boxlabs.hexdroid.R
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.boxlabs.hexdroid.SmartFilter
import com.boxlabs.hexdroid.ThemeColor
import com.boxlabs.hexdroid.PasteService
import com.boxlabs.hexdroid.data.eventPrefs
import com.boxlabs.hexdroid.data.withEventPrefs
import com.boxlabs.hexdroid.TimestampStyle
import com.boxlabs.hexdroid.UiSettings
import com.boxlabs.hexdroid.UiState
import com.boxlabs.hexdroid.VibrateIntensity
import com.boxlabs.hexdroid.SpeechOrder
import com.boxlabs.hexdroid.SpeechTime
import com.boxlabs.hexdroid.data.ThemeMode
import com.boxlabs.hexdroid.ui.tour.TourTarget
import com.boxlabs.hexdroid.ui.tour.tourTarget
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.vector.ImageVector
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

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

item(key = "set_59") { SettingToggle(stringResource(R.string.setting_enable_notifications), s.notificationsEnabled) { onUpdate { copy(notificationsEnabled = !notificationsEnabled) } } }
item(key = "set_60") { SettingToggle(stringResource(R.string.setting_notify_highlights), s.notifyOnHighlights) { onUpdate { copy(notifyOnHighlights = !notifyOnHighlights) } } }
item(key = "set_61") { SettingToggle(stringResource(R.string.setting_notify_pm), s.notifyOnPrivateMessages) { onUpdate { copy(notifyOnPrivateMessages = !notifyOnPrivateMessages) } } }
if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
    item(key = "set_62") {
        Column(Modifier.fillMaxWidth()) {
            SettingToggle(stringResource(R.string.setting_bubbles), s.bubblesEnabled) {
                onUpdate { copy(bubblesEnabled = !bubblesEnabled) }
            }
            Text(stringResource(R.string.setting_bubbles_desc), style = MaterialTheme.typography.bodySmall)
        }
    }
}
item(key = "set_63") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_notify_list_alerts), s.notifyListAlerts) {
            onUpdate { copy(notifyListAlerts = !notifyListAlerts) }
        }
        Text(stringResource(R.string.setting_notify_list_alerts_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "set_64") { SettingToggle(stringResource(R.string.setting_sound_highlight), s.playSoundOnHighlight) { onUpdate { copy(playSoundOnHighlight = !playSoundOnHighlight) } } }
// The notification sounds as Android has them now, which may be the user's own choice.
item(key = "notif_sound_preview") {
    val mentionLabel = stringResource(R.string.notif_play_mention_cd)
    val pmLabel = stringResource(R.string.notif_play_pm_cd)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(
            onClick = { com.boxlabs.hexdroid.NotificationHelper(ctx).previewChannelSound(pm = false) },
            modifier = Modifier.focusHighlight(RoundedCornerShape(50)).semantics { contentDescription = mentionLabel },
        ) { Text(stringResource(R.string.notif_play_mention)) }
        OutlinedButton(
            onClick = { com.boxlabs.hexdroid.NotificationHelper(ctx).previewChannelSound(pm = true) },
            modifier = Modifier.focusHighlight(RoundedCornerShape(50)).semantics { contentDescription = pmLabel },
        ) { Text(stringResource(R.string.notif_play_pm)) }
    }
}
item(key = "mention_in_view") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_mention_in_view), s.mentionSoundInView) {
            onUpdate { copy(mentionSoundInView = !mentionSoundInView) }
        }
        Text(stringResource(R.string.setting_mention_in_view_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "notify_while_open") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_notify_while_open), s.notifyWhileOpen) {
            onUpdate { copy(notifyWhileOpen = !notifyWhileOpen) }
        }
        Text(stringResource(R.string.setting_notify_while_open_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "set_65") { SettingToggle(stringResource(R.string.setting_vibrate_highlight), s.vibrateOnHighlight) { onUpdate { copy(vibrateOnHighlight = !vibrateOnHighlight) } } }
if (s.vibrateOnHighlight) {
    item(key = "set_66") {
        VibrateIntensityPicker(current = s.vibrateIntensity) { picked ->
            onUpdate { copy(vibrateIntensity = picked) }
        }
    }
    item(key = "highlight_vibration_preview") {
        val mentionLabel = stringResource(R.string.vibrate_preview_mention_cd)
        val pmLabel = stringResource(R.string.vibrate_preview_pm_cd)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = { onPreviewHighlightVibration(false) },
                modifier = Modifier.focusHighlight(RoundedCornerShape(50)).semantics { contentDescription = mentionLabel },
            ) { Text(stringResource(R.string.vibrate_preview_mention)) }
            OutlinedButton(
                onClick = { onPreviewHighlightVibration(true) },
                modifier = Modifier.focusHighlight(RoundedCornerShape(50)).semantics { contentDescription = pmLabel },
            ) { Text(stringResource(R.string.vibrate_preview_pm)) }
        }
    }
}

// The permissions screen again, with what each permission is for.
item(key = "review_permissions") {
    Column(Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { onUpdate { copy(permissionsStepDone = false) } },
            modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
        ) { Text(stringResource(R.string.setting_review_permissions)) }
        Text(stringResource(R.string.setting_review_permissions_desc), style = MaterialTheme.typography.bodySmall)
    }
}

// Android's own settings for each notification category: sound, vibration, importance.
item(key = "notif_categories") {
    Column(Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = {
                com.boxlabs.hexdroid.NotificationHelper(ctx).ensureChannels()
                ctx.startActivityOrToast(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            },
            modifier = Modifier.focusHighlight(RoundedCornerShape(50)),
        ) { Text(stringResource(R.string.setting_notif_categories)) }
        Text(stringResource(R.string.setting_notif_categories_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "app_sounds") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_app_sounds), s.appSoundsEnabled) {
            onUpdate { copy(appSoundsEnabled = !appSoundsEnabled) }
        }
        Text(stringResource(R.string.setting_app_sounds_desc), style = MaterialTheme.typography.bodySmall)
    }
}
item(key = "app_haptics") {
    Column(Modifier.fillMaxWidth()) {
        SettingToggle(stringResource(R.string.setting_app_haptics), s.appHapticsEnabled) {
            onUpdate { copy(appHapticsEnabled = !appHapticsEnabled) }
        }
        Text(stringResource(R.string.setting_app_haptics_desc), style = MaterialTheme.typography.bodySmall)
    }
}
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
if (s.appSoundsEnabled || s.appHapticsEnabled) {
    // A switch per kind of sound, each with Play and Change. Keys are the setting
    // names, which are unique.
    for (snd in AppSound.toggles) {
        item(key = "app_sound_" + snd.toggle) { SoundRow(snd, s, onUpdate, onPreviewSound, onPreviewHaptic) }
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
}

}
