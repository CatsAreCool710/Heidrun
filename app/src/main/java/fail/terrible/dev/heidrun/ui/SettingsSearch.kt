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
import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.UiSettings
import fail.terrible.dev.heidrun.ui.SUPPORTED_LANGUAGES
import fail.terrible.dev.heidrun.ui.SettingsCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.util.Locale
import fail.terrible.dev.heidrun.ui.kit.announcedWhenSettled

/**
 * One searchable setting: the label shown on its own row, the category page that
 * holds it, an optional description line, and extra terms it can be found by.
 */
data class SettingsSearchEntry(
    val titleRes: Int,
    val category: SettingsCategory,
    val descRes: Int? = null,
    val keywords: String = "",
)

/**
 * Every setting the search can reach, in the order the categories are listed.
 */
val SETTINGS_SEARCH_INDEX: List<SettingsSearchEntry> = listOf(
    // Appearance
    SettingsSearchEntry(R.string.welcome_language_label, SettingsCategory.APPEARANCE,
        keywords = "language locale translation"),
    SettingsSearchEntry(R.string.theme_label, SettingsCategory.APPEARANCE,
        keywords = "theme dark light matrix terminal colour color"),
    SettingsSearchEntry(R.string.setting_theme_colour, SettingsCategory.APPEARANCE,
        keywords = "accent colour color dynamic material you wallpaper custom"),
    SettingsSearchEntry(R.string.setting_ui_font, SettingsCategory.APPEARANCE,
        keywords = "font typeface custom"),
    SettingsSearchEntry(R.string.setting_chat_font, SettingsCategory.APPEARANCE,
        keywords = "font typeface custom monospace"),
    SettingsSearchEntry(R.string.chat_font_style, SettingsCategory.APPEARANCE,
        keywords = "bold italic"),
    SettingsSearchEntry(R.string.setting_compact_mode, SettingsCategory.APPEARANCE,
        keywords = "density compact"),
    SettingsSearchEntry(R.string.setting_network_tabs, SettingsCategory.APPEARANCE,
        descRes = R.string.setting_network_tabs_desc, keywords = "tabs"),
    SettingsSearchEntry(R.string.setting_network_tabs_bottom, SettingsCategory.APPEARANCE,
        descRes = R.string.setting_network_tabs_bottom_desc, keywords = "tabs bottom"),
    SettingsSearchEntry(R.string.setting_font_size_label, SettingsCategory.APPEARANCE,
        keywords = "text size scale zoom bigger smaller"),
    SettingsSearchEntry(R.string.setting_line_spacing_label, SettingsCategory.APPEARANCE,
        descRes = R.string.setting_line_spacing_desc, keywords = "spacing gap"),
    SettingsSearchEntry(R.string.setting_font_line_height_label, SettingsCategory.APPEARANCE,
        descRes = R.string.setting_font_line_height_desc, keywords = "leading line height"),
    SettingsSearchEntry(R.string.setting_nicklist_font_label, SettingsCategory.APPEARANCE,
        descRes = R.string.setting_nicklist_font_desc, keywords = "nicklist font size"),

    // Chat and messages
    SettingsSearchEntry(R.string.setting_show_nick_icons, SettingsCategory.CHAT,
        keywords = "nick icon avatar presence dot away bot"),
    SettingsSearchEntry(R.string.setting_colorise_nicks, SettingsCategory.CHAT,
        keywords = "nick colour color"),
    SettingsSearchEntry(R.string.setting_own_nick_colour_title, SettingsCategory.CHAT,
        keywords = "own nick colour color"),
    SettingsSearchEntry(R.string.setting_mirc_colours, SettingsCategory.CHAT,
        keywords = "mirc colour color codes"),
    SettingsSearchEntry(R.string.setting_ansi_colours, SettingsCategory.CHAT,
        keywords = "ansi escape colour color"),
    SettingsSearchEntry(R.string.setting_art_detection, SettingsCategory.CHAT,
        keywords = "ascii art"),
    SettingsSearchEntry(R.string.setting_color_channel_events, SettingsCategory.CHAT,
        keywords = "join part quit colour color"),
    SettingsSearchEntry(R.string.setting_group_presence, SettingsCategory.CHAT,
        descRes = R.string.setting_group_presence_desc, keywords = "group fold collapse join part quit"),
    SettingsSearchEntry(R.string.setting_reply_quote_untagged, SettingsCategory.CHAT,
        descRes = R.string.setting_reply_quote_untagged_desc, keywords = "reply quote replies answer"),
    SettingsSearchEntry(R.string.snote_short, SettingsCategory.SNOTES,
        descRes = R.string.snote_short_desc, keywords = "server notice snote short read speech oper"),
    SettingsSearchEntry(R.string.speech_levels_title, SettingsCategory.SPEECH_LEVELS,
        descRes = R.string.speech_levels_desc, keywords = "accessibility screen reader talkback speech speak read aloud levels"),
    SettingsSearchEntry(R.string.snote_group_people, SettingsCategory.SNOTES_PEOPLE,
        keywords = "server notice snote oper connect exit quit nick whois"),
    SettingsSearchEntry(R.string.snote_group_opers, SettingsCategory.SNOTES_OPERS,
        keywords = "server notice snote oper failed override rehash"),
    SettingsSearchEntry(R.string.snote_group_bans, SettingsCategory.SNOTES_BANS,
        keywords = "server notice snote oper kill ban kline gline unban flood"),
    SettingsSearchEntry(R.string.snote_group_servers, SettingsCategory.SNOTES_SERVERS,
        keywords = "server notice snote oper netsplit link"),
    SettingsSearchEntry(R.string.setting_keep_history, SettingsCategory.KEPT_HISTORY,
        descRes = R.string.setting_keep_history_desc, keywords = "history scrollback scroll back keep save store database restart"),
    SettingsSearchEntry(R.string.setting_history_days, SettingsCategory.KEPT_HISTORY,
        keywords = "history days keep delete old retention scrollback"),
    SettingsSearchEntry(R.string.setting_history_delete, SettingsCategory.KEPT_HISTORY,
        keywords = "history delete clear erase scrollback size storage"),
    SettingsSearchEntry(R.string.setting_day_change, SettingsCategory.CHAT,
        keywords = "day changed date heading today yesterday irssi midnight"),
    SettingsSearchEntry(R.string.setting_log_day_changed, SettingsCategory.LOGGING,
        descRes = R.string.setting_log_day_changed_desc, keywords = "log day changed date irssi midnight"),
    SettingsSearchEntry(R.string.setting_log_split, SettingsCategory.LOGGING,
        keywords = "log file new day month rotate split daily monthly"),
    SettingsSearchEntry(R.string.setting_log_events, SettingsCategory.LOGGING,
        descRes = R.string.setting_log_events_desc, keywords = "log joins parts quits events nick mode"),
    SettingsSearchEntry(R.string.setting_log_queries, SettingsCategory.LOGGING,
        keywords = "log private queries messages pm"),
    SettingsSearchEntry(R.string.setting_log_formatting, SettingsCategory.LOGGING,
        descRes = R.string.setting_log_formatting_desc, keywords = "log colours colors bold formatting codes strip"),
    SettingsSearchEntry(R.string.setting_closed_history, SettingsCategory.KEPT_HISTORY,
        keywords = "history close closed conversation buffer delete keep ask part"),
    SettingsSearchEntry(R.string.setting_page_size, SettingsCategory.KEYBOARD,
        keywords = "page up down paging scroll screen half irssi keyboard"),
    SettingsSearchEntry(R.string.setting_time_format, SettingsCategory.CHAT,
        keywords = "time format 12 24 hour clock am pm seconds timestamp phone"),
    SettingsSearchEntry(R.string.setting_time_seconds, SettingsCategory.CHAT,
        keywords = "time seconds timestamp clock"),
    SettingsSearchEntry(R.string.setting_part_closes, SettingsCategory.CHAT,
        descRes = R.string.setting_part_closes_desc, keywords = "part leave close buffer window channel weechat irssi"),
    SettingsSearchEntry(R.string.setting_list_modes_apart, SettingsCategory.CHAT,
        descRes = R.string.setting_list_modes_apart_desc, keywords = "list channel list modes topic unrealircd inspircd"),
    SettingsSearchEntry(R.string.setting_names_layout, SettingsCategory.CHAT,
        keywords = "names nicks columns users list"),
    SettingsSearchEntry(R.string.setting_history_events_sooner, SettingsCategory.KEPT_HISTORY,
        descRes = R.string.setting_history_events_sooner_desc, keywords = "history events joins parts quits delete sooner status"),
    SettingsSearchEntry(R.string.setting_history_event_days, SettingsCategory.KEPT_HISTORY,
        keywords = "history events days joins parts keep delete sooner"),
    SettingsSearchEntry(R.string.setting_history_max_mb, SettingsCategory.KEPT_HISTORY,
        keywords = "history size limit megabytes storage space MB"),
    SettingsSearchEntry(R.string.setting_history_messages_only, SettingsCategory.KEPT_HISTORY,
        descRes = R.string.setting_history_messages_only_desc, keywords = "history scrollback messages only events joins parts load"),
    SettingsSearchEntry(R.string.setting_fold_long_messages, SettingsCategory.CHAT,
        descRes = R.string.setting_fold_long_messages_desc, keywords = "long multiline fold collapse show more lines"),
    SettingsSearchEntry(R.string.setting_fold_netsplits, SettingsCategory.CHAT,
        descRes = R.string.setting_fold_netsplits_desc, keywords = "netsplit netjoin split fold collapse quit join"),
    SettingsSearchEntry(R.string.setting_show_topic_bar, SettingsCategory.APPEARANCE,
        keywords = "topic bar"),
    SettingsSearchEntry(R.string.setting_show_timestamps, SettingsCategory.CHAT,
        keywords = "timestamp time clock"),
    SettingsSearchEntry(R.string.setting_time_when_changed, SettingsCategory.CHAT,
        descRes = R.string.setting_time_when_changed_desc, keywords = "timestamp time clock same repeated blank hide changes minute"),
    SettingsSearchEntry(R.string.setting_show_server_time, SettingsCategory.CHAT,
        descRes = R.string.setting_show_server_time_desc, keywords = "timestamp time clock server-time server time arrival irssi textual"),
    SettingsSearchEntry(R.string.setting_timestamp_format, SettingsCategory.CHAT,
        keywords = "timestamp time format seconds"),
    SettingsSearchEntry(R.string.setting_timestamp_style, SettingsCategory.CHAT,
        keywords = "timestamp brackets"),
    SettingsSearchEntry(R.string.setting_timestamp_colour, SettingsCategory.CHAT,
        keywords = "timestamp colour color"),
    SettingsSearchEntry(R.string.setting_nick_style, SettingsCategory.CHAT,
        keywords = "nick brackets"),
    SettingsSearchEntry(R.string.setting_hide_motd, SettingsCategory.CHAT,
        keywords = "motd hide"),
    SettingsSearchEntry(R.string.setting_show_server_supports, SettingsCategory.CHAT,
        keywords = "005 isupport supports features server"),
    SettingsSearchEntry(R.string.setting_channel_events, SettingsCategory.CHAT,
        keywords = "join part quit nick topic kick mode events hide show"),
    SettingsSearchEntry(R.string.setting_smart_filter, SettingsCategory.CHAT,
        descRes = R.string.setting_smart_filter_desc, keywords = "smart filter join part quit nick quiet idle spoke"),
    SettingsSearchEntry(R.string.setting_hide_hostnames, SettingsCategory.CHAT,
        keywords = "hostname host ident mask join part quit hide"),
    SettingsSearchEntry(R.string.setting_hide_away_notify, SettingsCategory.CHAT,
        keywords = "away hide"),
    SettingsSearchEntry(R.string.setting_away_messages_once, SettingsCategory.CHAT,
        descRes = R.string.setting_away_messages_once_desc, keywords = "away message once repeat 301 reply private"),
    SettingsSearchEntry(R.string.setting_hide_topic_on_entry, SettingsCategory.CHAT,
        keywords = "topic hide"),
    SettingsSearchEntry(R.string.setting_show_buffers_default, SettingsCategory.APPEARANCE,
        keywords = "buffer list sidebar landscape"),
    SettingsSearchEntry(R.string.setting_show_nicklist_default, SettingsCategory.APPEARANCE,
        keywords = "nicklist sidebar landscape"),
    SettingsSearchEntry(R.string.setting_buffer_list_width, SettingsCategory.APPEARANCE,
        keywords = "width wide narrow resize pane sidebar buffer list landscape"),
    SettingsSearchEntry(R.string.setting_nicklist_width, SettingsCategory.APPEARANCE,
        keywords = "width wide narrow resize pane nicklist users"),
    SettingsSearchEntry(R.string.setting_portrait_nicklist_overlay, SettingsCategory.APPEARANCE,
        descRes = R.string.setting_portrait_nicklist_overlay_desc, keywords = "nicklist portrait overlay"),
    SettingsSearchEntry(R.string.setting_paste_guard, SettingsCategory.CHAT,
        descRes = R.string.setting_paste_guard_desc, keywords = "paste flood lines multiline guard"),
    SettingsSearchEntry(R.string.setting_paste_service, SettingsCategory.CHAT,
        descRes = R.string.setting_paste_service_desc, keywords = "paste pastebin upload service"),

    // Media previews
    SettingsSearchEntry(R.string.setting_image_previews, SettingsCategory.MEDIA,
        descRes = R.string.setting_image_previews_desc, keywords = "image preview thumbnail"),
    SettingsSearchEntry(R.string.setting_avatars, SettingsCategory.MEDIA,
        descRes = R.string.setting_avatars_desc, keywords = "avatar picture photo image metadata nicklist notification"),
    SettingsSearchEntry(R.string.setting_network_icons, SettingsCategory.MEDIA,
        descRes = R.string.setting_network_icons_desc, keywords = "network icon logo picture image"),
    SettingsSearchEntry(R.string.setting_link_previews, SettingsCategory.MEDIA,
        descRes = R.string.setting_link_previews_desc, keywords = "link preview title page website url"),
    SettingsSearchEntry(R.string.setting_previews_wifi_only, SettingsCategory.MEDIA,
        descRes = R.string.setting_previews_wifi_only_desc, keywords = "wifi mobile data preview"),

    // Aliases
    SettingsSearchEntry(R.string.settings_custom_aliases, SettingsCategory.ALIASES,
        keywords = "alias command shortcut slash"),

    // Highlights
    SettingsSearchEntry(R.string.setting_highlight_on_nick, SettingsCategory.NOTIFICATIONS,
        keywords = "highlight nick ping mention"),
    SettingsSearchEntry(R.string.setting_extra_highlights, SettingsCategory.NOTIFICATIONS,
        keywords = "highlight words ping mention"),

    // IRC
    SettingsSearchEntry(R.string.setting_review_permissions, SettingsCategory.PRIVACY,
        descRes = R.string.setting_review_permissions_desc, keywords = "permissions notifications battery microphone android"),
    SettingsSearchEntry(R.string.setting_ignore_list, SettingsCategory.PRIVACY,
        descRes = R.string.setting_ignore_list_desc, keywords = "ignore block mute"),
    SettingsSearchEntry(R.string.sysinfo_enabled, SettingsCategory.SYSINFO,
        descRes = R.string.sysinfo_enabled_desc, keywords = "sysinfo system info phone details device extras"),
    SettingsSearchEntry(R.string.sysinfo_group_little, SettingsCategory.SYSINFO_LITTLE,
        keywords = "sysinfo system info parts battery chip display cameras software"),
    SettingsSearchEntry(R.string.sysinfo_group_revealing, SettingsCategory.SYSINFO_REVEALING,
        descRes = R.string.sysinfo_revealing_note, keywords = "sysinfo system info parts network wifi screen reader accessibility server"),
    SettingsSearchEntry(R.string.sysinfo_group_very_revealing, SettingsCategory.SYSINFO_VERY_REVEALING,
        descRes = R.string.sysinfo_very_revealing_note, keywords = "sysinfo system info parts time zone carrier ip address dns device name"),
    SettingsSearchEntry(R.string.np_enabled, SettingsCategory.EXTRAS,
        descRes = R.string.np_enabled_desc, keywords = "np now playing music podcast track extras"),
    SettingsSearchEntry(R.string.setting_np_format, SettingsCategory.EXTRAS,
        descRes = R.string.setting_np_format_desc, keywords = "np now playing format artist title album"),
    SettingsSearchEntry(R.string.settings_scripts, SettingsCategory.EXTRAS,
        descRes = R.string.settings_scripts_desc, keywords = "script hex automation"),
    SettingsSearchEntry(R.string.setting_script_images, SettingsCategory.EXTRAS,
        descRes = R.string.setting_script_images_desc, keywords = "script image picture remote internet"),
    SettingsSearchEntry(R.string.settings_raw_log, SettingsCategory.EXTRAS,
        descRes = R.string.settings_raw_log_desc, keywords = "raw log debug protocol"),
    SettingsSearchEntry(R.string.setting_quit_message, SettingsCategory.IRC,
        keywords = "quit message"),
    SettingsSearchEntry(R.string.setting_part_message, SettingsCategory.IRC,
        keywords = "part leave message"),
    SettingsSearchEntry(R.string.setting_auto_away, SettingsCategory.IRC,
        descRes = R.string.setting_auto_away_desc, keywords = "away idle background auto"),
    SettingsSearchEntry(R.string.setting_connection_status, SettingsCategory.IRC,
        keywords = "connection status notification"),
    SettingsSearchEntry(R.string.setting_keep_alive, SettingsCategory.IRC,
        keywords = "keep alive background service battery"),
    SettingsSearchEntry(R.string.setting_connect_on_start, SettingsCategory.IRC,
        descRes = R.string.setting_connect_on_start_desc, keywords = "startup autoconnect open launch"),
    SettingsSearchEntry(R.string.setting_connect_on_boot, SettingsCategory.IRC,
        descRes = R.string.setting_connect_on_boot_desc, keywords = "boot startup reconnect"),
    SettingsSearchEntry(R.string.setting_boot_wifi_only, SettingsCategory.IRC,
        descRes = R.string.setting_boot_wifi_only_desc, keywords = "wifi boot mobile data"),
    SettingsSearchEntry(R.string.setting_auto_reconnect, SettingsCategory.IRC,
        keywords = "reconnect automatic"),
    SettingsSearchEntry(R.string.setting_znc_push_text, SettingsCategory.IRC,
        descRes = R.string.setting_znc_push_text_desc, keywords = "znc push message text ntfy unifiedpush preview"),
    SettingsSearchEntry(R.string.setting_znc_push_text_length, SettingsCategory.IRC,
        descRes = R.string.setting_znc_push_text_length_desc, keywords = "znc push message length characters preview"),
    SettingsSearchEntry(R.string.setting_webpush, SettingsCategory.IRC,
        descRes = R.string.setting_webpush_desc,
        keywords = "push notifications unifiedpush distributor webpush background wake"),
    SettingsSearchEntry(R.string.setting_reconnect_interval, SettingsCategory.IRC,
        descRes = R.string.setting_reconnect_interval_desc, keywords = "reconnect delay seconds"),
    SettingsSearchEntry(R.string.setting_rejoin_on_kick, SettingsCategory.IRC,
        descRes = R.string.setting_rejoin_on_kick_desc, keywords = "kick rejoin"),
    SettingsSearchEntry(R.string.setting_nick_regain, SettingsCategory.IRC,
        descRes = R.string.setting_nick_regain_desc, keywords = "nick regain reclaim ghost alternate fallback"),

    // Notifications
    SettingsSearchEntry(R.string.dnd_title, SettingsCategory.NOTIFICATIONS,
        descRes = R.string.setting_dnd_desc, keywords = "dnd do not disturb quiet silence mute pause focus"),
    SettingsSearchEntry(R.string.setting_dnd_allow_nicks, SettingsCategory.NOTIFICATIONS,
        descRes = R.string.setting_dnd_allow_nicks_desc, keywords = "dnd allow contacts priority important through"),
    SettingsSearchEntry(R.string.setting_enable_notifications, SettingsCategory.NOTIFICATIONS,
        keywords = "notification alert"),
    SettingsSearchEntry(R.string.setting_notify_highlights, SettingsCategory.NOTIFICATIONS,
        keywords = "notification highlight ping mention"),
    SettingsSearchEntry(R.string.setting_notify_pm, SettingsCategory.NOTIFICATIONS,
        keywords = "notification private message query pm"),
    SettingsSearchEntry(R.string.setting_notify_reactions, SettingsCategory.NOTIFICATIONS,
        keywords = "notification reaction react emoji"),
    SettingsSearchEntry(R.string.setting_repeat_alerts, SettingsCategory.NOTIFICATIONS,
        descRes = R.string.setting_repeat_alerts_desc, keywords = "repeat remind reminder again unread"),
    SettingsSearchEntry(R.string.setting_bubbles, SettingsCategory.NOTIFICATIONS,
        descRes = R.string.setting_bubbles_desc, keywords = "bubble bubbles floating chat head conversation"),
    SettingsSearchEntry(R.string.setting_notify_list_alerts, SettingsCategory.NOTIFICATIONS,
        descRes = R.string.setting_notify_list_alerts_desc, keywords = "notify list monitor watch online friend buddy"),
    SettingsSearchEntry(R.string.setting_sound_highlight, SettingsCategory.NOTIFICATIONS,
        keywords = "sound audio alert"),
    SettingsSearchEntry(R.string.setting_vibrate_highlight, SettingsCategory.NOTIFICATIONS,
        keywords = "vibrate haptic buzz"),
    SettingsSearchEntry(R.string.setting_notif_categories, SettingsCategory.NOTIFICATIONS,
        descRes = R.string.setting_notif_categories_desc, keywords = "notification channel category sound vibration importance android"),
    SettingsSearchEntry(R.string.setting_collect_links, SettingsCategory.CHAT,
        descRes = R.string.setting_collect_links_desc, keywords = "links urls url catcher grabber list web"),
    SettingsSearchEntry(R.string.setting_open_first_unread, SettingsCategory.CHAT,
        descRes = R.string.setting_open_first_unread_desc, keywords = "unread first open buffer conversation jump start"),
    SettingsSearchEntry(R.string.setting_app_sounds, SettingsCategory.SOUNDS,
        descRes = R.string.setting_app_sounds_desc, keywords = "sound audio earcon beep tone in-app"),
    SettingsSearchEntry(R.string.sound_theme, SettingsCategory.SOUNDS,
        descRes = R.string.sound_theme_desc, keywords = "sound pack theme soundpack zip author add remove"),
    SettingsSearchEntry(R.string.setting_sound_stream, SettingsCategory.SOUNDS,
        keywords = "volume channel stream accessibility media alarm notification silent vibrate loud"),
    SettingsSearchEntry(R.string.setting_sound_volume, SettingsCategory.SOUNDS,
        descRes = R.string.setting_sound_volume_desc, keywords = "volume loudness sound level quiet loud app slider"),
    // Each kind of event's sounds, on a page of its own.
    SettingsSearchEntry(R.string.sound_group_messages, SettingsCategory.SOUNDS_MESSAGES,
        keywords = "sound vibration message sent action notice"),
    SettingsSearchEntry(R.string.sound_group_private, SettingsCategory.SOUNDS_PRIVATE,
        keywords = "sound vibration private query mention highlight reaction typing"),
    SettingsSearchEntry(R.string.sound_group_channel, SettingsCategory.SOUNDS_CHANNEL,
        keywords = "sound vibration join part kick quit nick topic netsplit knock"),
    SettingsSearchEntry(R.string.sound_group_you, SettingsCategory.SOUNDS_YOU,
        keywords = "sound vibration op deop voice devoice kicked banned locked invite"),
    SettingsSearchEntry(R.string.sound_group_account, SettingsCategory.SOUNDS_ACCOUNT,
        keywords = "sound vibration nickserv identify identified services memo encryption otr"),
    SettingsSearchEntry(R.string.sound_group_connection, SettingsCategory.SOUNDS_CONNECTION,
        keywords = "sound vibration connected disconnected connection"),
    SettingsSearchEntry(R.string.sound_group_notify_files, SettingsCategory.SOUNDS_NOTIFY_FILES,
        keywords = "sound vibration notify online offline monitor dcc file offer"),
    SettingsSearchEntry(R.string.sound_group_around, SettingsCategory.SOUNDS_AROUND,
        keywords = "sound vibration open close switch buffer conversation copy command unknown error end edge navigation"),
    SettingsSearchEntry(R.string.sound_group_snotes, SettingsCategory.SOUNDS_SNOTES,
        keywords = "sound vibration server notices snotes oper wallops globops locops operwall"),
    // Sound flood protection, a page of its own.
    SettingsSearchEntry(R.string.sound_flood_title, SettingsCategory.SOUND_FLOOD,
        keywords = "sound vibration flood spam limit gap spacing quiet silent too many"),
    SettingsSearchEntry(R.string.setting_limit_sound_floods, SettingsCategory.SOUND_FLOOD,
        descRes = R.string.setting_limit_sound_floods_desc, keywords = "sound vibration flood spam limit protection"),
    SettingsSearchEntry(R.string.setting_catch_up_sound, SettingsCategory.SOUND_FLOOD,
        descRes = R.string.setting_catch_up_sound_desc, keywords = "sound vibration catch up missed bouncer playback push phone off backlog"),
    SettingsSearchEntry(R.string.setting_catch_up_after, SettingsCategory.SOUND_FLOOD,
        descRes = R.string.setting_catch_up_after_desc, keywords = "sound catch up missed old minutes age"),
    SettingsSearchEntry(R.string.setting_sound_gap, SettingsCategory.SOUND_FLOOD,
        descRes = R.string.setting_sound_gap_desc, keywords = "sound time gap spacing between milliseconds seconds delay"),
    SettingsSearchEntry(R.string.setting_alert_gap, SettingsCategory.SOUND_FLOOD,
        descRes = R.string.setting_alert_gap_desc, keywords = "sound vibration time gap spacing mention highlight private query"),
    SettingsSearchEntry(R.string.setting_important_sounds, SettingsCategory.SOUND_FLOOD,
        descRes = R.string.setting_important_sounds_desc, keywords = "sound important login identified encryption kicked banned transfer failed"),
    SettingsSearchEntry(R.string.setting_quiet_floods, SettingsCategory.SOUND_FLOOD,
        descRes = R.string.setting_quiet_floods_desc, keywords = "sound vibration flood quiet silent mention highlight private query spam"),
    SettingsSearchEntry(R.string.setting_flood_count, SettingsCategory.SOUND_FLOOD,
        descRes = R.string.setting_flood_count_desc, keywords = "flood alerts how many count quiet"),
    SettingsSearchEntry(R.string.setting_flood_window, SettingsCategory.SOUND_FLOOD,
        keywords = "flood seconds window within time"),
    SettingsSearchEntry(R.string.setting_flood_lull, SettingsCategory.SOUND_FLOOD,
        descRes = R.string.setting_flood_lull_desc, keywords = "flood lull seconds sound back quiet"),
    SettingsSearchEntry(R.string.vibration_intensity, SettingsCategory.NOTIFICATIONS,
        keywords = "vibrate haptic strength"),

    // Accessibility
    SettingsSearchEntry(R.string.setting_read_messages_aloud, SettingsCategory.ACCESSIBILITY,
        keywords = "accessibility screen reader talkback speech speak announce read aloud"),
    *speechLevelSearchEntries(),
    SettingsSearchEntry(R.string.setting_read_own_messages_aloud, SettingsCategory.ACCESSIBILITY,
        keywords = "accessibility screen reader talkback speech own sent echo"),
    SettingsSearchEntry(R.string.setting_a11y_high_contrast, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_a11y_high_contrast_desc, keywords = "high contrast vision low vision theme"),
    SettingsSearchEntry(R.string.setting_a11y_readable_font, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_a11y_readable_font_desc, keywords = "font atkinson hyperlegible dyslexia readable vision"),
    SettingsSearchEntry(R.string.setting_a11y_bold_text, SettingsCategory.ACCESSIBILITY, keywords = "bold text weight vision"),
    SettingsSearchEntry(R.string.setting_full_strength_text, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_full_strength_text_desc, keywords = "dim grey faded contrast text vision"),
    SettingsSearchEntry(R.string.setting_nick_markers, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_nick_markers_desc, keywords = "colour blind color blindness nick shape symbol marker"),
    SettingsSearchEntry(R.string.setting_thick_focus, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_thick_focus_desc, keywords = "focus outline keyboard switch access indicator"),
    SettingsSearchEntry(R.string.key_group, SettingsCategory.KEYBOARD, keywords = "keyboard shortcuts keys hotkeys bindings irssi alt ctrl"),
    SettingsSearchEntry(R.string.setting_send_on_enter, SettingsCategory.KEYBOARD,
        descRes = R.string.setting_send_on_enter_desc, keywords = "enter return send new line newline multiline physical hardware"),
    SettingsSearchEntry(R.string.setting_onscreen_enter_sends, SettingsCategory.KEYBOARD,
        descRes = R.string.setting_onscreen_enter_sends_desc, keywords = "enter return send new line newline gboard soft on-screen touch keyboard"),
    SettingsSearchEntry(R.string.key_buffer_numbers, SettingsCategory.KEYBOARD,
        keywords = "number keys digits buffer conversation switch alt ctrl shortcut"),
    SettingsSearchEntry(R.string.setting_swipe_to_reply, SettingsCategory.CHAT,
        descRes = R.string.setting_swipe_to_reply_desc, keywords = "swipe reply gesture accidental tremor"),
    SettingsSearchEntry(R.string.setting_larger_targets, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_larger_targets_desc, keywords = "larger touch targets buttons motor tremor size"),
    SettingsSearchEntry(R.string.setting_read_suggestions, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_read_suggestions_desc, keywords = "suggestions completion autocomplete commands nicks emoji read announce"),
    SettingsSearchEntry(R.string.setting_sound_captions, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_sound_captions_desc, keywords = "captions subtitles deaf hard of hearing sound visual"),
    SettingsSearchEntry(R.string.setting_camera_flash, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_camera_flash_desc, keywords = "camera flash light torch led deaf hard of hearing mention"),
    SettingsSearchEntry(R.string.setting_flash_mention, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_flash_mention_desc, keywords = "flash visual deaf hard of hearing mention alert screen"),
    SettingsSearchEntry(R.string.setting_speech_symbols, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_speech_symbols_desc, keywords = "emoji symbols names braille"),
    SettingsSearchEntry(R.string.setting_scripts_speak, SettingsCategory.EXTRAS,
        descRes = R.string.setting_scripts_speak_desc, keywords = "scripts speak speech games voice tts"),
    SettingsSearchEntry(R.string.setting_speech_brief, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_speech_brief_desc, keywords = "brief short verbosity braille display concise"),
    SettingsSearchEntry(R.string.setting_speech_extras, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_speech_extras_desc, keywords = "verbosity bot operator oper display name read receipts reactions position 37 of 400 encrypted braille"),
    SettingsSearchEntry(R.string.setting_read_aloud_extras, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_read_aloud_extras_desc, keywords = "read aloud bot operator display name verbosity"),
    SettingsSearchEntry(R.string.setting_units_in_full, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_units_in_full_desc, keywords = "units abbreviations words kilobytes megabytes seconds average transfers"),
    SettingsSearchEntry(R.string.setting_typing_alert, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_typing_alert_desc, keywords = "typing sound announce private"),
    SettingsSearchEntry(R.string.setting_mention_in_view, SettingsCategory.NOTIFICATIONS,
        descRes = R.string.setting_mention_in_view_desc, keywords = "mention highlight sound open buffer conversation chat in app"),
    SettingsSearchEntry(R.string.setting_bg_sound, SettingsCategory.NOTIFICATIONS,
        descRes = R.string.setting_bg_sound_desc, keywords = "background sound notification android app sounds"),
    SettingsSearchEntry(R.string.wallops_where, SettingsCategory.CHAT,
        keywords = "wallops globops locops operwall server buffer current every all window"),
    SettingsSearchEntry(R.string.setting_errors_shown, SettingsCategory.CHAT,
        descRes = R.string.setting_errors_shown_desc, keywords = "error errors numeric unknown command server buffer current every all window"),
    SettingsSearchEntry(R.string.setting_channel_errors_shown, SettingsCategory.CHAT,
        descRes = R.string.setting_channel_errors_shown_desc, keywords = "error errors channel operator chanop kick ban not on channel cannot send buffer window"),
    SettingsSearchEntry(R.string.setting_invites_where_you_are, SettingsCategory.CHAT,
        descRes = R.string.setting_invites_where_you_are_desc, keywords = "invite invited invitation join channel buffer every all active window"),
    SettingsSearchEntry(R.string.setting_auto_join_invites, SettingsCategory.CHAT,
        descRes = R.string.setting_auto_join_invites_desc, keywords = "invite invited invitation join auto automatically mirc"),
    SettingsSearchEntry(R.string.setting_ask_invites, SettingsCategory.CHAT,
        descRes = R.string.setting_ask_invites_desc, keywords = "invite invited invitation join decline accept ask prompt dialog"),
    SettingsSearchEntry(R.string.setting_reply_names_nick, SettingsCategory.CHAT,
        descRes = R.string.setting_reply_names_nick_desc, keywords = "reply replies quote nick irssi hexchat ircv3"),
    SettingsSearchEntry(R.string.setting_notify_while_open, SettingsCategory.NOTIFICATIONS,
        descRes = R.string.setting_notify_while_open_desc, keywords = "notification foreground open app in app banner"),
    SettingsSearchEntry(R.string.setting_announce_other, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_announce_other_desc, keywords = "announce mention other buffer conversation background speech"),
    SettingsSearchEntry(R.string.setting_caps_lock_check, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_caps_lock_check_desc, keywords = "caps lock capitals shouting upper case warning"),
    SettingsSearchEntry(R.string.setting_speech_buffers, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_speech_buffers_desc, keywords = "read aloud speech every channel all buffers mirc with speech adispeak speak other buffers"),
    SettingsSearchEntry(R.string.setting_buffer_sounds, SettingsCategory.SOUNDS,
        descRes = R.string.setting_buffer_sounds_desc, keywords = "sound every channel all buffers irssi-sound chatter join part message events"),
    SettingsSearchEntry(R.string.setting_sounds_hidden_events, SettingsCategory.SOUNDS,
        descRes = R.string.setting_sounds_hidden_events_desc, keywords = "hidden joins parts quits smart filter sound"),
    SettingsSearchEntry(R.string.setting_app_sounds_android_dnd, SettingsCategory.SOUNDS,
        descRes = R.string.setting_app_sounds_android_dnd_desc, keywords = "do not disturb dnd mode sleep bypass override quiet silence background sounds vibration"),
    SettingsSearchEntry(R.string.setting_app_sounds_background, SettingsCategory.SOUNDS,
        descRes = R.string.setting_app_sounds_background_desc, keywords = "sound background screen off pocket irssi-sound in-app sounds keep alive"),
    SettingsSearchEntry(R.string.setting_vibrate_background, SettingsCategory.SOUNDS,
        descRes = R.string.setting_vibrate_background_desc, keywords = "vibrate vibration haptic buzz background screen off pocket in-app vibration keep alive"),
    SettingsSearchEntry(R.string.setting_read_other_private, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_read_other_private_desc, keywords = "private message query notice nickserv chanserv service other buffer conversation background speech autospeak"),
    SettingsSearchEntry(R.string.setting_busy_summary, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_busy_summary_desc, keywords = "busy channel speech summary count fast flood read aloud"),
    SettingsSearchEntry(R.string.setting_keep_screen_on, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_keep_screen_on_desc, keywords = "screen timeout sleep awake display off wake read aloud"),
    SettingsSearchEntry(R.string.setting_speech_engine, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_speech_engine_desc, keywords = "accessibility screen reader talkback speech tts text to speech voice engine"),
    SettingsSearchEntry(R.string.setting_tts_background, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_tts_background_desc, keywords = "read aloud background closed left away pocket headphones tts text to speech voice"),
    SettingsSearchEntry(R.string.setting_tts_background_reads, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_tts_background_reads_desc, keywords = "read aloud background mentions private messages what tts"),
    SettingsSearchEntry(R.string.setting_tts_background_locked, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_tts_background_locked_desc, keywords = "read aloud background lock screen locked encrypted tts"),
    SettingsSearchEntry(R.string.setting_tts_engine, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_tts_engine_desc, keywords = "tts text to speech engine speech services google samsung espeak rhvoice synthesizer"),
    SettingsSearchEntry(R.string.setting_tts_voice, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_tts_voice_desc, keywords = "tts text to speech voice language accent male female network"),
    SettingsSearchEntry(R.string.setting_voice_rate, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_voice_rate_desc, keywords = "voice speed rate pitch tts text to speech faster slower"),
    SettingsSearchEntry(R.string.setting_voice_volume, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_voice_volume_desc, keywords = "voice volume loud quiet louder quieter tts text to speech"),
    SettingsSearchEntry(R.string.setting_voice_volume_follows, SettingsCategory.ACCESSIBILITY,
        keywords = "voice volume accessibility media stream tts text to speech"),
    SettingsSearchEntry(R.string.setting_try_voice, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_try_voice_desc, keywords = "try test sample hear preview voice tts text to speech"),
    SettingsSearchEntry(R.string.setting_speech_order, SettingsCategory.ACCESSIBILITY,
        keywords = "accessibility screen reader speech order nick first message first"),
    SettingsSearchEntry(R.string.setting_nicklist_name_first, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_nicklist_name_first_desc, keywords = "nicklist users members order role op owner voice mode name first"),
    SettingsSearchEntry(R.string.setting_speech_time, SettingsCategory.ACCESSIBILITY,
        keywords = "accessibility screen reader speech time timestamp"),
    SettingsSearchEntry(R.string.setting_speech_strip_brackets, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_speech_strip_brackets_desc, keywords = "accessibility screen reader speech brackets punctuation symbols"),
    SettingsSearchEntry(R.string.setting_speech_template, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_speech_template_desc, keywords = "accessibility screen reader speech format template"),

    // Logging
    SettingsSearchEntry(R.string.setting_enable_logging, SettingsCategory.LOGGING,
        keywords = "log logging history file"),
    SettingsSearchEntry(R.string.setting_log_server, SettingsCategory.LOGGING,
        keywords = "log server buffer"),
    SettingsSearchEntry(R.string.setting_log_folder, SettingsCategory.LOGGING,
        keywords = "log folder directory storage"),
    SettingsSearchEntry(R.string.setting_logs_export, SettingsCategory.LOGGING,
        keywords = "log export zip save download"),
    SettingsSearchEntry(R.string.setting_logs_delete, SettingsCategory.LOGGING,
        descRes = R.string.setting_logs_delete_body, keywords = "log delete clear erase remove wipe"),
    SettingsSearchEntry(R.string.setting_retention_days, SettingsCategory.LOGGING,
        descRes = R.string.setting_retention_days_hint, keywords = "retention purge delete days"),
    SettingsSearchEntry(R.string.setting_log_encrypted, SettingsCategory.LOGGING,
        descRes = R.string.setting_log_encrypted_desc, keywords = "logs encryption encrypted otr fish"),
    SettingsSearchEntry(R.string.setting_max_scrollback, SettingsCategory.LOGGING,
        keywords = "scrollback lines memory"),

    // Privacy
    SettingsSearchEntry(R.string.setting_send_typing, SettingsCategory.PRIVACY,
        descRes = R.string.setting_send_typing_desc, keywords = "typing indicator"),
    SettingsSearchEntry(R.string.setting_receive_typing, SettingsCategory.PRIVACY,
        descRes = R.string.setting_receive_typing_desc, keywords = "typing indicator"),
    SettingsSearchEntry(R.string.setting_read_receipts, SettingsCategory.PRIVACY,
        descRes = R.string.setting_read_receipts_desc, keywords = "read receipts seen ticks private message"),
    SettingsSearchEntry(R.string.setting_ctcp_replies, SettingsCategory.PRIVACY,
        descRes = R.string.setting_ctcp_replies_desc, keywords = "ctcp version time ping finger clientinfo source"),
    SettingsSearchEntry(R.string.setting_ctcp_version_reply, SettingsCategory.PRIVACY,
        keywords = "ctcp version reply client name"),
    SettingsSearchEntry(R.string.setting_scripts_read_encrypted, SettingsCategory.EXTRAS,
        descRes = R.string.setting_scripts_read_encrypted_desc, keywords = "scripts encryption encrypted otr fish"),

    // Server-side history
    SettingsSearchEntry(R.string.setting_history_limit, SettingsCategory.LOGGING,
        descRes = R.string.setting_history_limit_desc, keywords = "chathistory playback backlog"),
    SettingsSearchEntry(R.string.setting_count_unread, SettingsCategory.LOGGING,
        keywords = "unread badge history"),
    SettingsSearchEntry(R.string.setting_trigger_notif, SettingsCategory.LOGGING,
        keywords = "notification history playback"),

    // File transfers
    SettingsSearchEntry(R.string.setting_enable_dcc, SettingsCategory.MEDIA,
        keywords = "dcc file transfer"),
    SettingsSearchEntry(R.string.setting_dcc_secure, SettingsCategory.MEDIA,
        descRes = R.string.setting_dcc_secure_desc, keywords = "dcc tls secure ssl"),
    SettingsSearchEntry(R.string.setting_download_folder, SettingsCategory.MEDIA,
        keywords = "dcc download folder directory"),
    SettingsSearchEntry(R.string.setting_incoming_port_min, SettingsCategory.MEDIA,
        keywords = "dcc port range incoming"),
    SettingsSearchEntry(R.string.setting_incoming_port_max, SettingsCategory.MEDIA,
        keywords = "dcc port range incoming"),

    // Backup and restore
    SettingsSearchEntry(R.string.settings_export_backup, SettingsCategory.BACKUP,
        descRes = R.string.setting_backup_export_desc, keywords = "backup export save json"),
    SettingsSearchEntry(R.string.settings_restore_backup, SettingsCategory.BACKUP,
        descRes = R.string.setting_restore_desc, keywords = "restore import backup json"),
    // Switches that were missing from the index.
    SettingsSearchEntry(R.string.setting_read_topic_join, SettingsCategory.ACCESSIBILITY,
        descRes = R.string.setting_read_topic_join_desc, keywords = "topic join speak read"),
    SettingsSearchEntry(R.string.setting_collect_own_links, SettingsCategory.CHAT,
        keywords = "links url own collect"),
    SettingsSearchEntry(R.string.setting_auto_away_bouncers, SettingsCategory.IRC,
        descRes = R.string.setting_auto_away_bouncers_desc, keywords = "away auto bouncer znc soju"),
    SettingsSearchEntry(R.string.setting_back_when_you_talk, SettingsCategory.IRC,
        descRes = R.string.setting_back_when_you_talk_desc, keywords = "away back return talk message unmark"),
    SettingsSearchEntry(R.string.setting_away_reply, SettingsCategory.IRC,
        descRes = R.string.setting_away_reply_desc, keywords = "away auto reply answer private message pm query notice"),
    SettingsSearchEntry(R.string.setting_away_reply_again, SettingsCategory.IRC,
        descRes = R.string.setting_away_reply_again_hint, keywords = "away auto reply again limit repeat"),
    SettingsSearchEntry(R.string.setting_away_reply_max, SettingsCategory.IRC,
        descRes = R.string.setting_away_reply_max_hint, keywords = "away auto reply flood limit"),
    SettingsSearchEntry(R.string.setting_away_reply_seconds, SettingsCategory.IRC,
        keywords = "away auto reply flood limit seconds"),
    SettingsSearchEntry(R.string.setting_away_reply_age, SettingsCategory.IRC,
        descRes = R.string.setting_away_reply_age_hint, keywords = "away auto reply old bouncer age"),
    SettingsSearchEntry(R.string.setting_away_told_gap, SettingsCategory.IRC,
        descRes = R.string.setting_away_told_gap_hint, keywords = "away back announce tell channels limit awaytell"),
    SettingsSearchEntry(R.string.setting_znc_autoload_push, SettingsCategory.IRC,
        descRes = R.string.setting_znc_autoload_push_desc, keywords = "znc push module load"),
    SettingsSearchEntry(R.string.setting_znc_autoload_cp, SettingsCategory.IRC,
        descRes = R.string.setting_znc_autoload_cp_desc, keywords = "znc controlpanel module load"),
    SettingsSearchEntry(R.string.setting_dnd_away, SettingsCategory.NOTIFICATIONS,
        descRes = R.string.setting_dnd_away_desc, keywords = "do not disturb away dnd"),
    SettingsSearchEntry(R.string.setting_dnd_allow_private, SettingsCategory.NOTIFICATIONS,
        keywords = "do not disturb private query dnd"),
    SettingsSearchEntry(R.string.setting_app_haptics, SettingsCategory.SOUNDS,
        descRes = R.string.setting_app_haptics_desc, keywords = "vibration haptic"),
    SettingsSearchEntry(R.string.setting_haptic_silent, SettingsCategory.SOUNDS,
        keywords = "vibration silent haptic"),
    SettingsSearchEntry(R.string.setting_haptic_type, SettingsCategory.SOUNDS,
        descRes = R.string.setting_haptic_type_desc, keywords = "vibration haptic type pattern"),
    SettingsSearchEntry(R.string.setting_accept_fish_ecb, SettingsCategory.PRIVACY,
        descRes = R.string.setting_accept_fish_ecb_desc, keywords = "fish blowfish ecb cbc encryption weak"),
    SettingsSearchEntry(R.string.setting_notify_encrypted_text, SettingsCategory.PRIVACY,
        descRes = R.string.setting_notify_encrypted_text_desc, keywords = "fish blowfish otr off-the-record encryption notification lock screen watch hide"),
    SettingsSearchEntry(R.string.setting_otr_answer, SettingsCategory.PRIVACY,
        descRes = R.string.setting_otr_answer_desc, keywords = "otr off-the-record encryption answer request query key fingerprint"),
    SettingsSearchEntry(R.string.setting_confirm_irc_links, SettingsCategory.PRIVACY,
        descRes = R.string.setting_confirm_irc_links_desc, keywords = "irc link open confirm"),
)

/** What a setting needs before its screen shows it. */
sealed interface SearchNeed {
    /** Shown only once there are logs: its result is left out until then. */
    data object Logs : SearchNeed
    /**
     * Shown while the setting [parentRes] is on, as [isOn] reads it: its result says to turn that on
     * first, and opening it goes to that one, at [target].
     */
    class Setting(val parentRes: Int, val target: SettingTarget? = null, val isOn: (UiSettings) -> Boolean) : SearchNeed
    /** Shown only while [isShown], as for a choice made or the phone's Android: left out till then. */
    class Shown(val isShown: (UiSettings) -> Boolean) : SearchNeed
}

/** Whether this result's screen shows it, so it leads somewhere: left out when not. */
internal fun SettingsSearchEntry.shownWith(settings: UiSettings, hasLogs: Boolean): Boolean = when (val n = need) {
    SearchNeed.Logs -> hasLogs
    is SearchNeed.Shown -> n.isShown(settings)
    else -> true
}

/** The indexed settings a screen shows only sometimes, by their title. */
private val SEARCH_NEEDS: Map<Int, SearchNeed> = mapOf(
    R.string.setting_logs_export to SearchNeed.Logs,
    R.string.setting_logs_delete to SearchNeed.Logs,
    R.string.setting_read_own_messages_aloud to readAloudNeed,
    R.string.setting_busy_summary to readAloudNeed,
    R.string.setting_speech_buffers to readAloudNeed,
    R.string.setting_read_topic_join to readAloudNeed,
    R.string.speech_levels_title to readAloudNeed,
    R.string.sysinfo_group_little to sysinfoNeed,
    R.string.sysinfo_group_revealing to sysinfoNeed,
    R.string.sysinfo_group_very_revealing to sysinfoNeed,
    R.string.setting_collect_own_links to SearchNeed.Setting(R.string.setting_collect_links, SettingTargets.collectLinks) { it.collectLinks },
    R.string.setting_show_server_time to timestampsNeed,
    R.string.setting_time_when_changed to timestampsNeed,
    R.string.setting_timestamp_style to timestampsNeed,
    R.string.setting_timestamp_colour to timestampsNeed,
    R.string.setting_auto_away_bouncers to SearchNeed.Setting(R.string.setting_auto_away, SettingTargets.autoAway) { it.away.auto },
    R.string.setting_away_reply_again to SearchNeed.Setting(R.string.setting_away_reply, SettingTargets.awayReply) { it.away.reply },
    R.string.setting_away_reply_max to SearchNeed.Setting(R.string.setting_away_reply, SettingTargets.awayReply) { it.away.reply },
    R.string.setting_away_reply_seconds to SearchNeed.Setting(R.string.setting_away_reply, SettingTargets.awayReply) { it.away.reply },
    R.string.setting_away_reply_age to SearchNeed.Setting(R.string.setting_away_reply, SettingTargets.awayReply) { it.away.reply },
    R.string.setting_znc_push_text to pushNeed,
    R.string.setting_znc_push_text_length to pushNeed,
    // Heidrun's own voice only: the screen reader keeps its own engine, voice, speed and volume.
    R.string.setting_tts_engine to ttsVoiceNeed,
    R.string.setting_tts_voice to ttsVoiceNeed,
    R.string.setting_voice_rate to ttsVoiceNeed,
    R.string.setting_voice_volume to ttsVoiceNeed,
    R.string.setting_voice_volume_follows to ttsVoiceNeed,
    R.string.setting_try_voice to ttsVoiceNeed,
    R.string.setting_tts_background_reads to backgroundSpeechNeed,
    R.string.setting_tts_background_locked to backgroundSpeechNeed,
    R.string.setting_ctcp_version_reply to SearchNeed.Setting(R.string.setting_ctcp_replies, SettingTargets.ctcpReplies) { it.ctcpRepliesEnabled },
    R.string.setting_np_format to SearchNeed.Setting(R.string.np_enabled, SettingTargets.nowPlaying) { it.nowPlayingEnabled },
    R.string.setting_haptic_type to SearchNeed.Setting(R.string.setting_app_haptics, SettingTargets.appHaptics) { it.appHapticsEnabled },
    R.string.setting_znc_autoload_push to pushNeed,
    R.string.vibration_intensity to SearchNeed.Setting(R.string.setting_vibrate_highlight, SettingTargets.vibrateHighlight) { it.vibrateOnHighlight },
    R.string.setting_buffer_sounds to SearchNeed.Setting(R.string.setting_app_sounds, SettingTargets.appSounds) { it.appSoundsEnabled },
    R.string.setting_sounds_hidden_events to SearchNeed.Setting(R.string.setting_app_sounds, SettingTargets.appSounds) { it.appSoundsEnabled },
    R.string.setting_haptic_silent to SearchNeed.Setting(R.string.setting_app_haptics, SettingTargets.appHaptics) { it.appHapticsEnabled },
    R.string.setting_time_format to timestampsNeed,
    R.string.setting_time_seconds to timestampsNeed,
    R.string.setting_history_days to keepHistoryNeed,
    R.string.setting_history_events_sooner to keepHistoryNeed,
    R.string.setting_history_max_mb to keepHistoryNeed,
    R.string.setting_history_event_days to keepHistoryNeed,
    R.string.setting_history_messages_only to keepHistoryNeed,
    R.string.setting_log_split to loggingNeed,
    R.string.setting_log_events to loggingNeed,
    R.string.setting_log_queries to loggingNeed,
    R.string.setting_log_formatting to loggingNeed,
    R.string.setting_log_day_changed to loggingNeed,
    R.string.setting_dcc_secure to dccNeed,
    R.string.setting_download_folder to dccNeed,
    R.string.setting_incoming_port_min to dccNeed,
    R.string.setting_incoming_port_max to dccNeed,
    R.string.sound_theme to SearchNeed.Setting(R.string.setting_app_sounds, SettingTargets.appSounds) { it.appSoundsEnabled },
    R.string.setting_timestamp_format to SearchNeed.Shown { it.showTimestamps && it.timeFormat == fail.terrible.dev.heidrun.TimeFormat.CUSTOM },
    R.string.setting_theme_colour to SearchNeed.Shown { it.themeMode !in themesWithTheirOwnColours },
    R.string.setting_bubbles to SearchNeed.Shown { android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R },
    R.string.setting_catch_up_sound to limitFloodsNeed,
    R.string.setting_sound_gap to limitFloodsNeed,
    R.string.setting_alert_gap to limitFloodsNeed,
    R.string.setting_important_sounds to limitFloodsNeed,
    R.string.setting_quiet_floods to limitFloodsNeed,
    // How old counts as missed, only while it changes what sounds.
    R.string.setting_catch_up_after to SearchNeed.Shown { it.sounds.limitFloods && it.sounds.catchUp != fail.terrible.dev.heidrun.CatchUpSound.EVERY },
    R.string.setting_flood_count to quietFloodsNeed,
    R.string.setting_flood_window to quietFloodsNeed,
    R.string.setting_flood_lull to quietFloodsNeed,
)

private val limitFloodsNeed get() = SearchNeed.Setting(R.string.setting_limit_sound_floods, SettingTargets.limitSoundFloods) { it.sounds.limitFloods }
private val quietFloodsNeed get() = SearchNeed.Setting(R.string.setting_quiet_floods, SettingTargets.quietFloods) { it.sounds.limitFloods && it.sounds.quietFloods }

/** Themes with colours of their own, which show no accent colour to pick. */
private val themesWithTheirOwnColours = setOf(
    fail.terrible.dev.heidrun.data.ThemeMode.MATRIX, fail.terrible.dev.heidrun.data.ThemeMode.TERMINAL,
    fail.terrible.dev.heidrun.data.ThemeMode.HIGH_CONTRAST_DARK, fail.terrible.dev.heidrun.data.ThemeMode.HIGH_CONTRAST_LIGHT,
)

private val readAloudNeed get() = SearchNeed.Setting(R.string.setting_read_messages_aloud, SettingTargets.readAloud) { it.readMessagesAloud }
private val timestampsNeed get() = SearchNeed.Setting(R.string.setting_show_timestamps, SettingTargets.showTimestamps) { it.showTimestamps }
private val pushNeed get() = SearchNeed.Setting(R.string.setting_webpush, SettingTargets.webPush) { it.webPushEnabled }
private val keepHistoryNeed get() = SearchNeed.Setting(R.string.setting_keep_history, SettingTargets.keepHistory) { it.keepHistory }
private val loggingNeed get() = SearchNeed.Setting(R.string.setting_enable_logging, SettingTargets.logging) { it.loggingEnabled }
private val sysinfoNeed get() = SearchNeed.Setting(R.string.sysinfo_enabled, SettingTargets.sysinfo) { it.sysinfoEnabled }
private val dccNeed get() = SearchNeed.Setting(R.string.setting_enable_dcc, SettingTargets.dcc) { it.dccEnabled }
/** Heidrun's own voice: shown while it speaks; see showsTtsVoiceSettings. */
private val ttsVoiceNeed get() = SearchNeed.Shown { fail.terrible.dev.heidrun.showsTtsVoiceSettings(it) }
private val backgroundSpeechNeed get() = SearchNeed.Setting(R.string.setting_tts_background, SettingTargets.backgroundSpeech) { it.speech.inBackground }

/** What [entry] needs before its screen shows it, if anything. */
val SettingsSearchEntry.need: SearchNeed? get() = SEARCH_NEEDS[titleRes] ?: SPEECH_LEVEL_NEEDS[titleRes] ?: SOUND_GROUP_NEEDS[titleRes]

/** Each kind of event's sounds, a page that shows nothing until In-app sounds or In-app vibration is on. */
private val SOUND_GROUP_NEEDS: Map<Int, SearchNeed> = SOUND_GROUPS.associate { (page, _) ->
    page.titleRes to SearchNeed.Setting(R.string.setting_app_sounds, SettingTargets.appSounds) { it.appSoundsEnabled || it.appHapticsEnabled }
}

/** The reading levels' switches, shown while Read messages aloud is on. */
private val SPEECH_LEVEL_NEEDS: Map<Int, SearchNeed> = SPEECH_LEVEL_GROUPS.flatMap { it.second }.associate { r ->
    r.label to readAloudNeed
}

/** A search entry for each reading level's switch, found by its own name or irssi's. */
private fun speechLevelSearchEntries(): Array<SettingsSearchEntry> = SPEECH_LEVEL_GROUPS.flatMap { it.second }.map { r ->
    val names = (listOf(r.level.name) + r.level.aliases).joinToString(" ") { it.lowercase() }
    SettingsSearchEntry(r.label, SettingsCategory.SPEECH_LEVELS, descRes = r.desc,
        keywords = "accessibility screen reader talkback speech speak read aloud level $names")
}.toTypedArray()

/** One indexed setting paired with the folded text it is matched against. */
private typealias SearchRow = Pair<SettingsSearchEntry, String>

/** Combining marks left behind after decomposing accented characters. */
private val COMBINING_MARKS = Regex("\\p{Mn}+")

/** Lower-cased with accents removed, so a match ignores case and diacritics. */
internal fun foldForSearch(text: String): String =
    Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(COMBINING_MARKS, "")

/** Every language the app ships strings for. */
private val SEARCH_LOCALES: List<Locale> =
    SUPPORTED_LANGUAGES.map { Locale.forLanguageTag(it.code) }

/**
 * Strings for one locale, regardless of the language the app is displaying.
 */
private fun localisedResources(context: Context, locale: Locale): Resources {
    val config = Configuration(context.resources.configuration)
    config.setLocale(locale)
    return context.createConfigurationContext(config).resources
}

/**
 * Folds every indexed setting into one searchable string per entry, holding its
 * label, description and category name in each of [resources] plus its extra
 * terms.
 */
private fun buildHaystack(resources: List<Resources>): List<SearchRow> =
    SETTINGS_SEARCH_INDEX.map { entry ->
        val text = buildString {
            for (res in resources) {
                append(res.getString(entry.titleRes))
                append(' ')
                if (entry.descRes != null) {
                    append(res.getString(entry.descRes))
                    append(' ')
                }
                append(res.getString(entry.category.titleRes))
                append(' ')
            }
            append(entry.keywords)
        }
        entry to foldForSearch(text)
    }

@Volatile
@androidx.annotation.VisibleForTesting
internal var allLanguagesHaystack: List<SearchRow>? = null

/**
 * Matches [query] against every indexed setting and returns the entries whose
 * label, description, category name or extra terms contain all of the words
 * typed, in any of the app's languages.
 */
@Composable
fun rememberSettingsSearchResults(query: String): List<SettingsSearchEntry> {
    val context = LocalContext.current
    val res = LocalResources.current
    // Rebuilt on a configuration change so the labels follow the app language.
    val config = LocalConfiguration.current

    // The displayed language is matched straight away, so the first keystroke
    // never waits. The other translations load off the main thread and replace
    // this once ready.
    val displayed = remember(config) { buildHaystack(listOf(res)) }

    val allLanguages by produceState(allLanguagesHaystack, context) {
        if (value == null) {
            value = withContext(Dispatchers.Default) {
                runCatching { buildHaystack(SEARCH_LOCALES.map { localisedResources(context, it) }) }
                    .getOrNull()
                    ?.also { allLanguagesHaystack = it }
            }
        }
    }

    val haystack = allLanguages ?: displayed

    return remember(haystack, query) {
        val words = foldForSearch(query.trim()).split(' ', '\t').filter { it.isNotBlank() }
        if (words.isEmpty()) {
            emptyList()
        } else {
            haystack.filter { (_, text) -> words.all { text.contains(it) } }.map { it.first }
        }
    }
}

/**
 * Flat list of search hits, each showing the setting and the category it lives
 * on. Selecting a row opens that category. A query with no hits shows a struck
 * through magnifier rather than a message.
 */
@Composable
fun SettingsSearchResults(
    found: List<SettingsSearchEntry>,
    settings: UiSettings,
    hasLogs: Boolean,
    onOpen: (SettingsSearchEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    // A result for something its screen isn't showing would lead nowhere.
    val results = found.filter { it.shownWith(settings, hasLogs) }
    if (results.isEmpty()) {
        val none = stringResource(R.string.settings_search_none)
        Column(
            modifier = modifier.fillMaxWidth().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Filled.SearchOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(48.dp),
            )
            // In words as well as the picture, and read out as it appears.
            Text(
                none,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp).announcedWhenSettled(none),
            )
        }
        return
    }

    val count = stringResource(R.string.settings_search_count, results.size)
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // How many matched, read out as the query changes.
        item(key = "count") {
            Text(
                count,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp).announcedWhenSettled(count),
            )
        }
        items(results.size) { index ->
            val entry = results[index]
            SettingsSearchRow(entry = entry, settings = settings, onOpen = onOpen)
        }
    }
}

/**
 * One search hit. Split out so the label and category name are resolved per row
 * rather than inside the list scope.
 */
@Composable
private fun SettingsSearchRow(
    entry: SettingsSearchEntry,
    settings: UiSettings,
    onOpen: (SettingsSearchEntry) -> Unit,
) {
    val category = stringResource(entry.category.titleRes)
    val need = entry.need as? SearchNeed.Setting
    SectionRow(
        label = stringResource(entry.titleRes),
        // Hidden on its screen until another setting is on, so it says which.
        summary = if (need != null && !need.isOn(settings)) {
            category + ". " + stringResource(R.string.kit_turn_on_first, stringResource(need.parentRes))
        } else category,
        icon = entry.category.icon,
        onClick = { onOpen(entry) },
    )
}
