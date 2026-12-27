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

package fail.terrible.dev.heidrun.data

import fail.terrible.dev.heidrun.CapPrefs
import fail.terrible.dev.heidrun.ChatFontStyle
import fail.terrible.dev.heidrun.ClosedHistory
import fail.terrible.dev.heidrun.DayChange
import fail.terrible.dev.heidrun.LogSplit
import fail.terrible.dev.heidrun.PageSize
import fail.terrible.dev.heidrun.SaslConfig
import fail.terrible.dev.heidrun.SaslMechanism
import fail.terrible.dev.heidrun.TimeFormat
import fail.terrible.dev.heidrun.UiSettings
import org.json.JSONArray
import org.json.JSONObject

private fun parseFontChoice(raw: String?, fallback: fail.terrible.dev.heidrun.FontChoice): fail.terrible.dev.heidrun.FontChoice {
    val normalized = when (raw) {
        null -> fallback.name
        "DEFAULT", "SERIF", "OPEN_SANS", "OPENSANS" -> fail.terrible.dev.heidrun.FontChoice.OPEN_SANS.name
        "SANS_SERIF", "INTER" -> fail.terrible.dev.heidrun.FontChoice.INTER.name
        "MONOSPACE" -> fail.terrible.dev.heidrun.FontChoice.MONOSPACE.name
        else -> raw
    }
    return runCatching { fail.terrible.dev.heidrun.FontChoice.valueOf(normalized) }.getOrDefault(fallback)
}

/**
 * How settings and network profiles are kept as JSON, apart from where they're kept, so the
 * format can be read and tested without an Android Context.
 */
internal object SettingsJson {

    /** The default aliases a saved settings [o] says were already offered. */
    private fun aliasesSeen(o: JSONObject): Set<String> =
        o.strings("aliasDefaultsSeen")?.filter { it.isNotBlank() }?.toSet() ?: emptySet()

    /** The default alias /exit had, as /quit, before /exit was Exit. */
    private const val OLD_EXIT_ALIAS = "/quit \$*"

    // Settings JSON
    internal fun parseSettings(json: String?): UiSettings {
        if (json.isNullOrBlank()) return UiSettings()
        return try {
            val o = JSONObject(json)
            val themeMode = runCatching {
                ThemeMode.valueOf(o.optString("themeMode", ThemeMode.DARK.name))
            }.getOrDefault(ThemeMode.DARK)
            UiSettings(
                themeMode = themeMode,
                // Settings saved before the colour choice existed: System followed the wallpaper.
                themeColor = o.optString("themeColor", "").takeIf { it.isNotBlank() }
                    ?.let { raw -> runCatching { fail.terrible.dev.heidrun.ThemeColor.valueOf(raw) }.getOrNull() }
                    ?: if (themeMode == ThemeMode.SYSTEM) fail.terrible.dev.heidrun.ThemeColor.DYNAMIC
                       else fail.terrible.dev.heidrun.ThemeColor.DEFAULT,
                compactMode = o.optBoolean("compactMode", false),
                networkTabs = o.optBoolean("networkTabs", false),
                networkTabsAtBottom = o.optBoolean("networkTabsAtBottom", false),

                showTimestamps = o.optBoolean("showTimestamps", true),
                timestampFormat = o.optString("timestampFormat", "HH:mm:ss"),
                timeFormat = runCatching { TimeFormat.valueOf(o.optString("timeFormat", "PHONE")) }.getOrDefault(TimeFormat.PHONE),
                timeSeconds = o.optBoolean("timeSeconds", true),
                timestampStyle = runCatching {
                    fail.terrible.dev.heidrun.TimestampStyle.valueOf(
                        o.optString("timestampStyle", fail.terrible.dev.heidrun.TimestampStyle.SQUARE.name)
                    )
                }.getOrDefault(fail.terrible.dev.heidrun.TimestampStyle.SQUARE),
                timestampColorInt = o.opt("timestampColorInt")?.let { (it as? Int) ?: (it as? Long)?.toInt() },
                nickStyle = runCatching {
                    fail.terrible.dev.heidrun.NickStyle.valueOf(
                        o.optString("nickStyle", fail.terrible.dev.heidrun.NickStyle.ANGLE.name)
                    )
                }.getOrDefault(fail.terrible.dev.heidrun.NickStyle.ANGLE),
                // Numbers are kept to what each setting's screen offers and its use allows, so one from
                // /set or a backup is never shown as set while another is used.
                fontScale = o.optDouble("fontScale", 1.0).toFloat().coerceIn(0.6f, 2f),
                fontChoice = parseFontChoice(o.optString("fontChoice", fail.terrible.dev.heidrun.FontChoice.OPEN_SANS.name), fail.terrible.dev.heidrun.FontChoice.OPEN_SANS),

                chatFontChoice = parseFontChoice(o.optString("chatFontChoice", fail.terrible.dev.heidrun.FontChoice.MONOSPACE.name), fail.terrible.dev.heidrun.FontChoice.MONOSPACE),
                appearance = fail.terrible.dev.heidrun.AppearanceChoices(
                    themeColorCustomInt = o.opt("themeColorCustomInt")?.let { (it as? Int) ?: (it as? Long)?.toInt() },
                    themeBeforeHighContrast = o.optString("themeBeforeHighContrast", "").takeIf { it.isNotEmpty() }
                        ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() },
                    fontBeforeReadable = o.optString("fontBeforeReadable", "").takeIf { it.isNotEmpty() }
                        ?.let { parseFontChoice(it, fail.terrible.dev.heidrun.FontChoice.OPEN_SANS) },
                    chatFontBeforeReadable = o.optString("chatFontBeforeReadable", "").takeIf { it.isNotEmpty() }
                        ?.let { parseFontChoice(it, fail.terrible.dev.heidrun.FontChoice.MONOSPACE) },
                ),

                chatFontStyle = runCatching {
                    ChatFontStyle.valueOf(o.optString("chatFontStyle", ChatFontStyle.REGULAR.name))
                }.getOrDefault(ChatFontStyle.REGULAR),
                // chatLineSpacing is the gap between messages as a fraction of the font size
                // (0.0/0.15/0.45). A stored value >= 1.0 comes from the older leading-multiplier
                // scheme (1.0/1.2/1.45) and is mapped across.
                chatLineSpacing = o.optDouble("chatLineSpacing", 0.15).toFloat().let { v ->
                    when {
                        v < 1.0f -> v.coerceAtLeast(0f)
                        v < 1.1f -> 0.0f
                        v < 1.33f -> 0.15f
                        else -> 0.45f
                    }
                },
                chatFontLineHeight = o.optDouble("chatFontLineHeight", 1.15).toFloat().coerceIn(0.9f, 2f),
                nicklistFontOffset = o.optInt("nicklistFontOffset", 0).coerceIn(-3, 4),
                customFontPath = o.optString("customFontPath", "").takeIf { it.isNotBlank() },
                customChatFontPath = o.optString("customChatFontPath", "").takeIf { it.isNotBlank() },

                showTopicBar = o.optBoolean("showTopicBar", true),
                openAtFirstUnread = o.optBoolean("openAtFirstUnread", false),
                hideTopicOnEntry = o.optBoolean("hideTopicOnEntry", false),
                hideMotdOnConnect = o.optBoolean("hideMotdOnConnect", false),
                showServerSupports = o.optBoolean("showServerSupports", false),
                readMessagesAloud = o.optBoolean("readMessagesAloud", true),
                // Saved before there were levels: the events and notice switches, as levels.
                speechLevels = if (o.has("speechLevels")) {
                    fail.terrible.dev.heidrun.parseSpeechLevels(o.optString("speechLevels"))
                } else {
                    fail.terrible.dev.heidrun.legacySpeechLevels(
                        readEvents = o.optBoolean("readEventsAloud", false),
                        eventsOff = o.optJSONArray("speechEventsOff")?.let { a ->
                            (0 until a.length()).map { i -> a.optString(i) }.toSet()
                        } ?: emptySet(),
                        readNotices = o.optBoolean("readNoticesAloud", true),
                        readServerNotices = o.optBoolean("readServerNoticesAloud", true),
                    )
                },
                readOwnMessagesAloud = o.optBoolean("readOwnMessagesAloud", false),
                speechOrder = runCatching {
                    fail.terrible.dev.heidrun.SpeechOrder.valueOf(
                        o.optString("speechOrder", fail.terrible.dev.heidrun.SpeechOrder.NICK_FIRST.name)
                    )
                }.getOrDefault(fail.terrible.dev.heidrun.SpeechOrder.NICK_FIRST),
                speechTime = runCatching {
                    fail.terrible.dev.heidrun.SpeechTime.valueOf(o.optString("speechTime", fail.terrible.dev.heidrun.SpeechTime.BEFORE.name))
                }.getOrDefault(fail.terrible.dev.heidrun.SpeechTime.BEFORE),
                speechBusySummary = o.optBoolean("speechBusySummary", false),
                announceOtherConversations = o.optBoolean("announceOtherConversations", false),
                readOtherPrivate = o.optBoolean("readOtherPrivate", false),
                speechBrief = o.optBoolean("speechBrief", false),
                speechExtras = o.optJSONArray("speechExtras")?.let { a ->
                    (0 until a.length()).mapNotNull { i ->
                        runCatching { fail.terrible.dev.heidrun.SpeechExtra.valueOf(a.optString(i)) }.getOrNull()
                    }.toSet()
                } ?: fail.terrible.dev.heidrun.SpeechExtra.entries.toSet().let { all ->
                    // Brief wording used to leave out the place in the list too.
                    if (o.optBoolean("speechBrief", false)) all - fail.terrible.dev.heidrun.SpeechExtra.POSITION else all
                },
                readAloudExtras = o.optBoolean("readAloudExtras", false),
                readUnitsInFull = o.optBoolean("readUnitsInFull", false),
                flashOnMention = o.optBoolean("flashOnMention", false),
                largerTargets = o.optBoolean("largerTargets", false),
                readSuggestions = o.optBoolean("readSuggestions", true),
                nicklistNameFirst = o.optBoolean("nicklistNameFirst", false),
                sendOnEnter = o.optBoolean("sendOnEnter", true),
                onScreenEnterSends = o.optBoolean("onScreenEnterSends", false),
                soundCaptions = o.optBoolean("soundCaptions", false),
                confirmIrcLinks = o.optBoolean("confirmIrcLinks", true),
                cameraFlashOnMention = o.optBoolean("cameraFlashOnMention", false),
                thickFocus = o.optBoolean("thickFocus", false),
                nickMarkers = o.optBoolean("nickMarkers", false),
                namesLayout = runCatching {
                    fail.terrible.dev.heidrun.NamesLayout.valueOf(o.optString("namesLayout", fail.terrible.dev.heidrun.NamesLayout.COLUMNS.name))
                }.getOrDefault(fail.terrible.dev.heidrun.NamesLayout.COLUMNS),
                // Saved under a new name since it became off by default.
                swipeToReply = o.optBoolean("swipeToReplyOn", false),
                replyNamesNick = o.optBoolean("replyNamesNick", true),
                replyQuoteUntagged = o.optBoolean("replyQuoteUntagged", false),
                keyBindings = o.optJSONObject("keyBindings")?.let { m ->
                    m.keys().asSequence().associateWith { k -> m.optString(k, "") }
                } ?: emptyMap(),
                // Saved under new names since the defaults moved off Alt, which screen readers take.
                bufferNumberModifier = runCatching { fail.terrible.dev.heidrun.NumberModifier.valueOf(o.optString("bufferNumberKeys", "CTRL")) }
                    .getOrDefault(fail.terrible.dev.heidrun.NumberModifier.CTRL),
                reviewNumberModifier = runCatching { fail.terrible.dev.heidrun.NumberModifier.valueOf(o.optString("reviewNumberKeys", "CTRL_SHIFT")) }
                    .getOrDefault(fail.terrible.dev.heidrun.NumberModifier.CTRL_SHIFT),
                fullStrengthText = o.optBoolean("fullStrengthText", false),
                speechSymbols = runCatching { fail.terrible.dev.heidrun.SpeechSymbols.valueOf(o.optString("speechSymbols", "SCREEN_READER")) }
                    .getOrDefault(fail.terrible.dev.heidrun.SpeechSymbols.SCREEN_READER),
                emojiSkinTone = o.optInt("emojiSkinTone", 0).coerceIn(0, 5),
                typingAlert = runCatching { fail.terrible.dev.heidrun.TypingAlert.valueOf(o.optString("typingAlert", "OFF")) }
                    .getOrDefault(fail.terrible.dev.heidrun.TypingAlert.OFF),
                speechEngine = runCatching {
                    fail.terrible.dev.heidrun.SpeechEngine.valueOf(
                        o.optString("speechEngine", fail.terrible.dev.heidrun.SpeechEngine.SCREEN_READER.name)
                    )
                }.getOrDefault(fail.terrible.dev.heidrun.SpeechEngine.SCREEN_READER),
                keepScreenOn = runCatching { fail.terrible.dev.heidrun.KeepScreenOn.valueOf(o.optString("keepScreenOn", "OFF")) }
                    .getOrDefault(fail.terrible.dev.heidrun.KeepScreenOn.OFF),
                speechTemplate = o.optString("speechTemplate", ""),
                speechStripBrackets = o.optBoolean("speechStripBrackets", true),
                defaultShowNickList = o.optBoolean("defaultShowNickList", true),
                defaultShowBufferList = o.optBoolean("defaultShowBufferList", true),

                bufferPaneFracLandscape = o.optDouble("bufferPaneFracLandscape", 0.22).toFloat(),
                nickPaneFracLandscape = o.optDouble("nickPaneFracLandscape", 0.05).toFloat(),

                // Older settings hold one hideJoinPartQuit switch for all three.
                hideJoins = o.optBoolean("hideJoins", o.optBoolean("hideJoinPartQuit", false)),
                hideParts = o.optBoolean("hideParts", o.optBoolean("hideJoinPartQuit", false)),
                hideQuits = o.optBoolean("hideQuits", o.optBoolean("hideJoinPartQuit", false)),
                hideNickChanges = o.optBoolean("hideNickChanges", false),
                hideTopicChanges = o.optBoolean("hideTopicChanges", false),
                hideKicks = o.optBoolean("hideKicks", false),
                hideModeChanges = o.optBoolean("hideModeChanges", false),
                smartFilter = o.optBoolean("smartFilter", false),
                smartFilterMinutes = o.optInt("smartFilterMinutes", 10).coerceIn(1, 60),
                hideHostnames = o.optBoolean("hideHostnames", false),
                colorChannelEvents = o.optBoolean("colorChannelEvents", true),
                groupPresence = o.optBoolean("groupPresence", false),
                foldNetsplits = o.optBoolean("foldNetsplits", false),
                foldLongMessages = o.optBoolean("foldLongMessages", true),
                hideAwayNotify = o.optBoolean("hideAwayNotify", false),
                awayMessagesOnce = o.optBoolean("awayMessagesOnce", true),

                highlightOnNick = o.optBoolean("highlightOnNick", true),
                extraHighlightWords = o.optJSONArray("extraHighlightWords")?.let { arr ->
                    (0 until arr.length()).mapNotNull { i -> arr.optString(i).takeIf { it.isNotBlank() } }
                } ?: emptyList(),

                notificationsEnabled = o.optBoolean("notificationsEnabled", true),
                notifyOnHighlights = o.optBoolean("notifyOnHighlights", true),
                notifyOnPrivateMessages = o.optBoolean("notifyOnPrivateMessages", true),
                notifyOnReactions = o.optBoolean("notifyOnReactions", false),
                showConnectionStatusNotification = o.optBoolean("showConnectionStatusNotification", true),
                keepAliveInBackground = o.optBoolean("keepAliveInBackground", true),
                webPushEnabled = o.optBoolean("webPushEnabled", false),
                zncPushText = o.optBoolean("zncPushText", false),
                zncPushTextLength = o.optInt("zncPushTextLength", 300).coerceIn(50, 1000),
                zncAutoLoadPush = o.optBoolean("zncAutoLoadPush", false),
                zncAutoLoadControlpanel = o.optBoolean("zncAutoLoadControlpanel", false),
                connectOnBoot = o.optBoolean("connectOnBoot", false),
                connectOnBootWifiOnly = o.optBoolean("connectOnBootWifiOnly", false),
                autoReconnectEnabled = o.optBoolean("autoReconnectEnabled", true),
                autoReconnectDelaySec = o.optInt("autoReconnectDelaySec", 10).coerceIn(
                    fail.terrible.dev.heidrun.connection.ConnectionConstants.RECONNECT_BASE_DELAY_MIN_SEC,
                    fail.terrible.dev.heidrun.connection.ConnectionConstants.RECONNECT_BASE_DELAY_MAX_SEC,
                ),
                // A new key: the old autoConnectOnStartup was saved off and never shown.
                connectOnStart = o.optBoolean("connectOnStart", true),
                rejoinOnKick = o.optBoolean("rejoinOnKick", false),
                playSoundOnHighlight = o.optBoolean("playSoundOnHighlight", true),
                vibrateOnHighlight = o.optBoolean("vibrateOnHighlight", false),
                vibrateIntensity = runCatching {
                    fail.terrible.dev.heidrun.VibrateIntensity.valueOf(
                        o.optString("vibrateIntensity", fail.terrible.dev.heidrun.VibrateIntensity.MEDIUM.name)
                    )
                }.getOrDefault(fail.terrible.dev.heidrun.VibrateIntensity.MEDIUM),
                appSoundsEnabled = o.optBoolean("appSoundsEnabled", false),
                appSoundsInBackground = o.optBoolean("appSoundsInBackground", false),
                appSoundsAndroidDnd = runCatching { fail.terrible.dev.heidrun.AndroidDndSounds.valueOf(o.optString("appSoundsAndroidDnd", "FOLLOW")) }.getOrDefault(fail.terrible.dev.heidrun.AndroidDndSounds.FOLLOW),
                // Saved by names /set can use: sound_flood and alert_flood, in milliseconds.
                sounds = fail.terrible.dev.heidrun.SoundChoices(
                    soundGapMs = o.optLong("soundFlood", 250L).coerceIn(0L, fail.terrible.dev.heidrun.SoundChoices.MAX_GAP_MS),
                    alertGapMs = o.optLong("alertFlood", 250L).coerceIn(0L, fail.terrible.dev.heidrun.SoundChoices.MAX_GAP_MS),
                    quietFloods = o.optBoolean("quietFloods", true),
                    floodCount = o.optInt("quietFloodsCount", 3).coerceIn(1, fail.terrible.dev.heidrun.SoundChoices.MAX_FLOOD_COUNT),
                    catchUp = runCatching { fail.terrible.dev.heidrun.CatchUpSound.valueOf(o.optString("catchUpSound", "ONE")) }
                        .getOrDefault(fail.terrible.dev.heidrun.CatchUpSound.ONE),
                    limitFloods = o.optBoolean("limitSoundFloods", true),
                    importantAlways = o.optBoolean("importantSoundsAlways", true),
                    catchUpMinutes = o.optInt("catchUpMinutes", 2).coerceIn(1, fail.terrible.dev.heidrun.SoundChoices.MAX_CATCH_UP_MINUTES),
                    floodWindowSeconds = o.optInt("quietFloodsSeconds", 10).coerceIn(1, fail.terrible.dev.heidrun.SoundChoices.MAX_FLOOD_SECONDS),
                    floodLullSeconds = o.optInt("quietFloodsLullSeconds", 5).coerceIn(1, fail.terrible.dev.heidrun.SoundChoices.MAX_FLOOD_SECONDS),
                    vibrateInBackground = o.optBoolean("vibrateInBackground", false),
                ),
                capsLockCheck = o.optBoolean("capsLockCheck", true),
                // Once a switch for the buffer you're in.
                invitesShown = runCatching { fail.terrible.dev.heidrun.ShownWhere.valueOf(o.optString("invitesShown")) }
                    .getOrElse {
                        if (o.optBoolean("showInvitesWhereYouAre", true)) fail.terrible.dev.heidrun.ShownWhere.HERE
                        else fail.terrible.dev.heidrun.ShownWhere.SERVER
                    },
                askInvites = o.optBoolean("askInvites", false),
                errorsShown = runCatching { fail.terrible.dev.heidrun.ShownWhere.valueOf(o.optString("errorsShown", "HERE")) }
                    .getOrDefault(fail.terrible.dev.heidrun.ShownWhere.HERE),
                channelErrorsShown = runCatching { fail.terrible.dev.heidrun.ShownWhere.valueOf(o.optString("channelErrorsShown", "HERE_AND_CHANNEL")) }
                    .getOrDefault(fail.terrible.dev.heidrun.ShownWhere.HERE_AND_CHANNEL),
                lineFilters = o.strings("lineFilters")?.filter { it.isNotBlank() }
                    ?: emptyList(),
                autoJoinInvites = o.optBoolean("autoJoinInvites", false),
                npAnnounceAfterSec = o.optInt("npAnnounceAfterSec", 30).coerceAtLeast(0),
                npAnnounceEveryMin = o.optInt("npAnnounceEveryMin", 3).coerceAtLeast(0),
                showServerTime = o.optBoolean("showServerTime", false),
                timeOnlyWhenChanged = o.optBoolean("timeOnlyWhenChanged", false),
                speechBuffers = runCatching { fail.terrible.dev.heidrun.BufferSounds.valueOf(o.optString("speechBuffers", "ON_SCREEN")) }
                    .getOrDefault(fail.terrible.dev.heidrun.BufferSounds.ON_SCREEN),
                bufferSounds = runCatching { fail.terrible.dev.heidrun.BufferSounds.valueOf(o.optString("bufferSounds", "ON_SCREEN")) }
                    .getOrDefault(fail.terrible.dev.heidrun.BufferSounds.ON_SCREEN),
                appSoundsOff = (o.optJSONArray("appSoundsOff")?.let { a ->
                    (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotBlank() } }.toSet()
                } ?: emptySet()) + soundsNewSince(o),
                mentionSoundInView = o.optBoolean("mentionSoundInView", true),
                soundsForHiddenEvents = o.optBoolean("soundsForHiddenEvents", false),
                notifyWhileOpen = o.optBoolean("notifyWhileOpen", true),
                backgroundSoundRoute = runCatching {
                    fail.terrible.dev.heidrun.BackgroundSoundRoute.valueOf(o.optString("notificationSoundRoute", "ANDROID"))
                }.getOrDefault(fail.terrible.dev.heidrun.BackgroundSoundRoute.ANDROID),
                appHapticsOff = (o.optJSONArray("appHapticsOff")?.let { a ->
                    (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotBlank() } }.toSet()
                } ?: emptySet()) + soundsNewSince(o),
                appSoundCustom = o.optJSONObject("appSoundCustom")?.let { m ->
                    m.keys().asSequence().mapNotNull { k -> m.optString(k).takeIf { it.isNotBlank() }?.let { k to it } }.toMap()
                } ?: emptyMap(),
                soundTheme = o.optString("soundTheme", fail.terrible.dev.heidrun.HEIDRUN_THEME),
                notifSoundsApplied = o.optString("notifSoundsApplied", ""),
                appSoundVolume = o.optDouble("appSoundVolume", 0.5).toFloat().coerceIn(0f, 1f),
                appHapticsEnabled = o.optBoolean("appHapticsEnabled", false),
                appHapticType = runCatching { fail.terrible.dev.heidrun.HapticType.valueOf(o.optString("appHapticType", "EFFECTS")) }
                    .getOrDefault(fail.terrible.dev.heidrun.HapticType.EFFECTS),
                appHapticStrength = runCatching { fail.terrible.dev.heidrun.VibrateIntensity.valueOf(o.optString("appHapticStrength", "MEDIUM")) }
                    .getOrDefault(fail.terrible.dev.heidrun.VibrateIntensity.MEDIUM),
                appHapticWhenSilent = o.optBoolean("appHapticWhenSilent", false),
                appSoundStream = runCatching {
                    fail.terrible.dev.heidrun.AppSoundStream.valueOf(o.optString("appSoundStream", "NOTIFICATION"))
                }.getOrDefault(fail.terrible.dev.heidrun.AppSoundStream.NOTIFICATION),

                loggingEnabled = o.optBoolean("loggingEnabled", false),
                logServerBuffer = o.optBoolean("logServerBuffer", false),
                // A year at most, as its field allows and old logs are deleted by; 0 keeps them for ever.
                retentionDays = o.optInt("retentionDays", 14).coerceIn(0, 365),
                logSplit = runCatching { LogSplit.valueOf(o.optString("logSplit", "NONE")) }.getOrDefault(LogSplit.NONE),
                logEvents = o.optBoolean("logEvents", true),
                logQueries = o.optBoolean("logQueries", true),
                logFormatting = o.optBoolean("logFormatting", false),
                logDayChanged = o.optBoolean("logDayChanged", true),
                dayChange = runCatching { DayChange.valueOf(o.optString("dayChange", "HEADING")) }.getOrDefault(DayChange.HEADING),
                pageSize = runCatching { PageSize.valueOf(o.optString("pageSize", "FULL")) }.getOrDefault(PageSize.FULL),
                keepHistory = o.optBoolean("keepHistory", false),
                historyDays = o.optInt("historyDays", 90).coerceIn(0, 3650),
                historyEventsSooner = o.optBoolean("historyEventsSooner", false),
                // 0 is kept, though its field starts at 1: it has always meant events go with the rest.
                historyEventDays = o.optInt("historyEventDays", 7).coerceIn(0, 3650),
                historyMaxMb = o.optInt("historyMaxMb", 0).coerceIn(0, 100_000),
                historyMessagesOnly = o.optBoolean("historyMessagesOnly", false),
                closedHistory = runCatching { ClosedHistory.valueOf(o.optString("closedHistory", "KEEP")) }.getOrDefault(ClosedHistory.KEEP),
                partClosesBuffer = o.optBoolean("partClosesBuffer", false),
                listModesApart = o.optBoolean("listModesApart", false),
                // From 100, which is what's used, though its field starts at 200.
                maxScrollbackLines = o.optInt("maxScrollbackLines", 800).coerceIn(100, 5000),
                logFolderUri = o.optString("logFolderUri", "").takeIf { it.isNotBlank() },

                ircHistoryLimit = o.optInt("ircHistoryLimit", 50).coerceIn(0, 500),
                ircHistoryCountsAsUnread = o.optBoolean("ircHistoryCountsAsUnread", false),
                rawLog = o.optBoolean("rawLog", false),
                ircHistoryTriggersNotifications = o.optBoolean("ircHistoryTriggersNotifications", false),

                dccEnabled = o.optBoolean("dccEnabled", UiSettings().dccEnabled),
                dccSendMode = runCatching {
                    fail.terrible.dev.heidrun.DccSendMode.valueOf(o.optString("dccSendMode", fail.terrible.dev.heidrun.DccSendMode.AUTO.name))
                }.getOrDefault(fail.terrible.dev.heidrun.DccSendMode.AUTO),
                dccSecure = o.optBoolean("dccSecure", false),
                dccIncomingPortMin = o.optInt("dccIncomingPortMin", 5000).coerceIn(1, 65535),
                dccIncomingPortMax = o.optInt("dccIncomingPortMax", 5010).coerceIn(1, 65535),
                dccDownloadFolderUri = o.optString("dccDownloadFolderUri", "").takeIf { it.isNotBlank() },

                // A legacy ctcpVersionReply key is ignored; the VERSION reply is derived from
                // BuildConfig.
                quitMessage = o.optString("quitMessage", UiSettings().quitMessage),
                partMessage = o.optString("partMessage", UiSettings().partMessage),
                snoteRead = o.strings("snoteRead")?.toSet()
                    ?: fail.terrible.dev.heidrun.SNOTE_USUAL_READ,
                snoteShort = o.optBoolean("snoteShort", false),
                snoteHidden = o.strings("snoteHidden")?.toSet()
                    ?: emptySet(),
                snoteSound = o.strings("snoteSound")?.toSet()
                    ?: fail.terrible.dev.heidrun.SNOTE_USUAL_SOUND,
                snoteNotify = o.strings("snoteNotify")?.toSet()
                    ?: emptySet(),
                snoteHere = o.strings("snoteHere")?.toSet()
                    ?: emptySet(),
                wallopsShown = runCatching { fail.terrible.dev.heidrun.ShownWhere.valueOf(o.optString("wallopsShown", "SERVER")) }
                    .getOrDefault(fail.terrible.dev.heidrun.ShownWhere.SERVER),
                snoteEverywhere = o.strings("snoteEverywhere")?.toSet()
                    ?: emptySet(),
                sysinfoEnabled = o.optBoolean("sysinfoEnabled", false),
                sysinfoParts = o.strings("sysinfoParts")?.toSet()
                    // The format text it replaces: the parts it named, in their usual order.
                    ?: o.optString("sysinfoFormat", "").takeIf { it.isNotBlank() }?.let { f ->
                        Regex("""\{([a-z]+)\}""").findAll(f).map { it.groupValues[1] }.filter { it in fail.terrible.dev.heidrun.SYSINFO_PARTS }.toSet().ifEmpty { null }
                    }
                    ?: fail.terrible.dev.heidrun.SYSINFO_USUAL,
                sysinfoSizes = runCatching { fail.terrible.dev.heidrun.SysinfoSizes.valueOf(o.optString("sysinfoSizes", "GB_1024")) }
                    .getOrDefault(fail.terrible.dev.heidrun.SysinfoSizes.GB_1024),
                sysinfoDecimals = o.optInt("sysinfoDecimals", 1).coerceIn(0, 2),
                sysinfoAmounts = runCatching { fail.terrible.dev.heidrun.SysinfoAmounts.valueOf(o.optString("sysinfoAmounts", "PERCENT")) }
                    .getOrDefault(fail.terrible.dev.heidrun.SysinfoAmounts.PERCENT),
                sysinfoUptime = runCatching { fail.terrible.dev.heidrun.SysinfoUptime.valueOf(o.optString("sysinfoUptime", "SHORT")) }
                    .getOrDefault(fail.terrible.dev.heidrun.SysinfoUptime.SHORT),
                sysinfoFahrenheit = o.optBoolean("sysinfoFahrenheit", false),
                sysinfoSeparator = runCatching { fail.terrible.dev.heidrun.SysinfoSeparator.valueOf(o.optString("sysinfoSeparator", "COMMAS")) }
                    .getOrDefault(fail.terrible.dev.heidrun.SysinfoSeparator.COMMAS),
                nowPlayingEnabled = o.optBoolean("nowPlayingEnabled", false),
                nowPlayingFormat = o.optString("nowPlayingFormat", ""),
                // On in settings saved before it was there: it started on until 1.9.9, and an
                // install in use keeps what it had. A new install has no settings saved, so it
                // gets UiSettings' own default, off; every save writes it from then on.
                scriptsReadEncrypted = o.optBoolean("scriptsReadEncrypted", true),
                encryption = fail.terrible.dev.heidrun.EncryptionChoices(
                    acceptFishEcb = o.optBoolean("acceptFishEcb", false),
                    // Asking for everyone, settings saved before it included: answering shows your key.
                    otrAnswer = runCatching { fail.terrible.dev.heidrun.crypto.OtrAnswer.valueOf(o.optString("otrAnswer", "ASK")) }
                        .getOrDefault(fail.terrible.dev.heidrun.crypto.OtrAnswer.ASK),
                    // On in settings saved before it was there, as notifications showed the text
                    // until 1.9.9; a new install gets EncryptionChoices' own default, off.
                    notifyEncryptedText = o.optBoolean("notifyEncryptedText", true),
                ),
                logEncrypted = o.optBoolean("logEncrypted", false),
                colorizeNicks = o.optBoolean("colorizeNicks", true),
                showNickIcons = o.optBoolean("showNickIcons", true),
                // On in settings saved without it: it started on until 1.9.9, and an install in
                // use keeps what it had. A new install has no settings saved, so it gets
                // UiSettings' own default, off; every save writes it from then on.
                ctcpRepliesEnabled = o.optBoolean("ctcpRepliesEnabled", true),
                ctcpVersionReply = o.optString("ctcpVersionReply", ""),
                ctcpUserinfoReply = o.optString("ctcpUserinfoReply", ""),
                nickRegainEnabled = o.optBoolean("nickRegainEnabled", false),
                ownNickColorInt = o.opt("ownNickColorInt")?.let { (it as? Int) ?: (it as? Long)?.toInt() },
                mircColorsEnabled = o.optBoolean("mircColorsEnabled", true),
                ansiColorsEnabled = o.optBoolean("ansiColorsEnabled", true),
                artDetectionEnabled = o.optBoolean("artDetectionEnabled", true),
                welcomeCompleted = o.optBoolean("welcomeCompleted", false),
                termsAccepted = o.optBoolean("termsAccepted", false),
                permissionsStepDone = o.optBoolean("permissionsStepDone", false),
                // Shown only in a new setup: whoever got past permissions before it came is done.
                helpStepDone = o.optBoolean("helpStepDone", o.optBoolean("permissionsStepDone", false)),
                // Also only in a new setup: whoever got past the welcome before they came is done.
                setupStepsDone = o.strings("setupStepsDone")?.toSet()
                    ?: if (o.optBoolean("welcomeCompleted", false)) fail.terrible.dev.heidrun.SetupStep.ALL else emptySet(),
                appLanguage = o.optString("appLanguage", "").takeIf { it.isNotBlank() },
                portraitNicklistOverlay = o.optBoolean("portraitNicklistOverlay", true),
                portraitNickPaneFrac = o.optDouble("portraitNickPaneFrac", 0.20).toFloat(),
                sendTypingIndicator = o.optBoolean("sendTypingIndicator", false),
                readReceiptsEnabled = o.optBoolean("readReceiptsEnabled", false),
                settingsOnePage = o.optBoolean("settingsOnePage", false),
                receiveTypingIndicator = o.optBoolean("receiveTypingIndicator", true),
                imagePreviewsEnabled = o.optBoolean("imagePreviewsEnabled", false),
                avatarsEnabled = o.optBoolean("avatarsEnabled", false),
                networkIconsEnabled = o.optBoolean("networkIconsEnabled", false),
                scriptImagesEnabled = o.optBoolean("scriptImagesEnabled", false),
                imagePreviewsWifiOnly = o.optBoolean("imagePreviewsWifiOnly", true),
                linkPreviewsEnabled = o.optBoolean("linkPreviewsEnabled", false),
                pasteGuardEnabled = o.optBoolean("pasteGuardEnabled", true),
                pasteGuardLines = o.optInt("pasteGuardLines", 5).coerceIn(1, 50),
                pasteServiceUrl = o.optString("pasteServiceUrl", fail.terrible.dev.heidrun.PasteService.DEFAULT_SERVICE),
                notifyListAlerts = o.optBoolean("notifyListAlerts", true),
                repeatAlerts = o.optInt("repeatAlerts", 0).coerceIn(0, 10),
                speech = fail.terrible.dev.heidrun.SpeechChoices(
                    rate = o.optDouble("speechRate", 1.0).toFloat().coerceIn(0.5f, 3f),
                    pitch = o.optDouble("speechPitch", 1.0).toFloat().coerceIn(0.5f, 2f),
                    // Settings saved before these were there get what Heidrun spoke with until
                    // then: the phone's default engine and voice, at the full accessibility volume.
                    engine = o.optString("ttsEngine", ""),
                    voice = o.optString("ttsVoice", ""),
                    volume = o.optDouble("speechVolume", 1.0).toFloat().coerceIn(0.1f, 1f),
                    stream = runCatching { fail.terrible.dev.heidrun.SpeechStream.valueOf(o.optString("speechVolumeFollows", "ACCESSIBILITY")) }
                        .getOrDefault(fail.terrible.dev.heidrun.SpeechStream.ACCESSIBILITY),
                    // Off, as Heidrun stopped reading once it was left before there was a choice.
                    inBackground = o.optBoolean("speechInBackground", false),
                    backgroundReads = runCatching { fail.terrible.dev.heidrun.BackgroundReads.valueOf(o.optString("speechInBackgroundReads", "MENTIONS")) }
                        .getOrDefault(fail.terrible.dev.heidrun.BackgroundReads.MENTIONS),
                    whileLocked = o.optBoolean("speechWhileLocked", false),
                ),
                speechIgnore = o.optJSONArray("speechIgnore")?.let { arr ->
                    (0 until arr.length()).mapNotNull { i -> arr.optString(i).takeIf { it.isNotBlank() } }
                } ?: emptyList(),
                scriptsCanSpeak = o.optBoolean("scriptsCanSpeak", true),
                collectLinks = o.optBoolean("collectLinks", false),
                collectOwnLinks = o.optBoolean("collectOwnLinks", false),
                // Under a name of its own since it started on: until then it started off, and
                // every save wrote that, so an off under its old name isn't a choice.
                readTopicOnJoin = o.optBoolean("readTopicAsYouJoin", true),
                dndUntilMs = o.optLong("dndUntilMs", 0L).coerceAtLeast(0L),
                dndAwayNow = o.optBoolean("dndAwayNow", false),
                dndSetAway = o.optBoolean("dndSetAway", false),
                dndAllowPrivate = o.optBoolean("dndAllowPrivate", false),
                dndAllowNicks = o.optJSONArray("dndAllowNicks")?.let { arr ->
                    (0 until arr.length()).mapNotNull { i -> arr.optString(i).takeIf { it.isNotBlank() } }
                } ?: emptyList(),
                bubblesEnabled = o.optBoolean("bubblesEnabled", true),
                away = fail.terrible.dev.heidrun.AwayChoices(
                    auto = o.optBoolean("autoAwayEnabled", false),
                    autoMinutes = o.optInt("autoAwayMinutes", 10).coerceIn(1, 240),
                    autoMessage = o.optString("autoAwayMessage", ""),
                    autoOnBouncers = o.optBoolean("autoAwayOnBouncers", false),
                    backWhenTalking = o.optBoolean("backWhenYouTalk", false),
                    reply = o.optBoolean("awayReply", false),
                    replyAgainMinutes = o.optInt("awayReplyAgainMinutes", 0).coerceIn(0, 1440),
                    replyMax = o.optInt("awayReplyMax", 4).coerceIn(1, 20),
                    replySeconds = o.optInt("awayReplySeconds", 10).coerceIn(5, 300),
                    replyAgeMinutes = o.optInt("awayReplyAgeMinutes", 5).coerceIn(1, 1440),
                    toldGapMinutes = o.optInt("awayToldGapMinutes", 5).coerceIn(0, 1440),
                ),
                commandAliases = (o.optJSONObject("commandAliases")?.let { ao ->
                    buildMap {
                        ao.keys().forEach { k ->
                            val v = ao.optString(k, "")
                            if (k.isNotBlank() && v.isNotBlank()) put(k.lowercase(), v)
                        }
                    }
                } ?: emptyMap()).let { mine ->
                    // /exit was a default alias for /quit before it was Heidrun's own Exit: still as it
                    // came, it goes, once, so /exit closes Heidrun. One changed is yours, and stays.
                    if ("exit" in aliasesSeen(o) && mine["exit"] == OLD_EXIT_ALIAS) mine - "exit" else mine
                }.let { mine ->
                    // A default alias not offered before is added once; one removed since stays removed.
                    mine + fail.terrible.dev.heidrun.DEFAULT_ALIASES.filterKeys { it !in aliasesSeen(o) && it !in mine }
                },
                // Without "exit", which is no longer a default, so an /exit alias made since is kept.
                aliasDefaultsSeen = aliasesSeen(o) - "exit" + fail.terrible.dev.heidrun.DEFAULT_ALIASES.keys,
            )
        } catch (_: Throwable) {
            UiSettings()
        }
    }

    internal fun toSettingsJson(s: UiSettings): JSONObject {
        val o = JSONObject()
        o.put("themeMode", s.themeMode.name)
        o.put("themeColor", s.themeColor.name)
        if (s.appearance.themeColorCustomInt != null) o.put("themeColorCustomInt", s.appearance.themeColorCustomInt) else o.remove("themeColorCustomInt")
        o.put("compactMode", s.compactMode)
        o.put("networkTabs", s.networkTabs)
        o.put("networkTabsAtBottom", s.networkTabsAtBottom)

        o.put("showTimestamps", s.showTimestamps)
        o.put("timestampFormat", s.timestampFormat)
        o.put("timeFormat", s.timeFormat.name)
        o.put("timeSeconds", s.timeSeconds)
        o.put("timestampStyle", s.timestampStyle.name)
        if (s.timestampColorInt != null) o.put("timestampColorInt", s.timestampColorInt) else o.remove("timestampColorInt")
        o.put("nickStyle", s.nickStyle.name)
        o.put("fontScale", s.fontScale.toDouble())
        o.put("fontChoice", s.fontChoice.name)
        o.put("chatFontChoice", s.chatFontChoice.name)
        s.appearance.themeBeforeHighContrast?.let { o.put("themeBeforeHighContrast", it.name) }
        s.appearance.fontBeforeReadable?.let { o.put("fontBeforeReadable", it.name) }
        s.appearance.chatFontBeforeReadable?.let { o.put("chatFontBeforeReadable", it.name) }
        o.put("chatFontStyle", s.chatFontStyle.name)
        o.put("chatLineSpacing", s.chatLineSpacing.toDouble())
        o.put("chatFontLineHeight", s.chatFontLineHeight.toDouble())
        o.put("nicklistFontOffset", s.nicklistFontOffset)
        o.put("customFontPath", s.customFontPath ?: "")
        o.put("customChatFontPath", s.customChatFontPath ?: "")

        o.put("showTopicBar", s.showTopicBar)
        o.put("openAtFirstUnread", s.openAtFirstUnread)
        o.put("hideTopicOnEntry", s.hideTopicOnEntry)
        o.put("hideMotdOnConnect", s.hideMotdOnConnect)
        o.put("showServerSupports", s.showServerSupports)
        o.put("readMessagesAloud", s.readMessagesAloud)
        o.put("speechLevels", fail.terrible.dev.heidrun.speechLevelsText(s.speechLevels))
        o.put("readOwnMessagesAloud", s.readOwnMessagesAloud)
        o.put("speechOrder", s.speechOrder.name)
        o.put("speechTime", s.speechTime.name)
        o.put("speechEngine", s.speechEngine.name)
        o.put("keepScreenOn", s.keepScreenOn.name)
        o.put("speechBusySummary", s.speechBusySummary)
        o.put("announceOtherConversations", s.announceOtherConversations)
        o.put("readOtherPrivate", s.readOtherPrivate)
        o.put("speechBrief", s.speechBrief)
        o.put("speechExtras", org.json.JSONArray(s.speechExtras.map { it.name }))
        o.put("readAloudExtras", s.readAloudExtras)
        o.put("readUnitsInFull", s.readUnitsInFull)
        o.put("flashOnMention", s.flashOnMention)
        o.put("largerTargets", s.largerTargets)
        o.put("readSuggestions", s.readSuggestions)
        o.put("nicklistNameFirst", s.nicklistNameFirst)
        o.put("sendOnEnter", s.sendOnEnter)
        o.put("onScreenEnterSends", s.onScreenEnterSends)
        o.put("soundCaptions", s.soundCaptions)
        o.put("confirmIrcLinks", s.confirmIrcLinks)
        o.put("cameraFlashOnMention", s.cameraFlashOnMention)
        o.put("thickFocus", s.thickFocus)
        o.put("nickMarkers", s.nickMarkers)
        o.put("namesLayout", s.namesLayout.name)
        o.put("swipeToReplyOn", s.swipeToReply)
        o.put("replyNamesNick", s.replyNamesNick)
        o.put("replyQuoteUntagged", s.replyQuoteUntagged)
        o.put("keyBindings", JSONObject(s.keyBindings))
        o.put("bufferNumberKeys", s.bufferNumberModifier.name)
        o.put("reviewNumberKeys", s.reviewNumberModifier.name)
        o.put("fullStrengthText", s.fullStrengthText)
        o.put("speechSymbols", s.speechSymbols.name)
        o.put("emojiSkinTone", s.emojiSkinTone)
        o.put("typingAlert", s.typingAlert.name)
        o.put("speechTemplate", s.speechTemplate)
        o.put("speechStripBrackets", s.speechStripBrackets)
        o.put("defaultShowNickList", s.defaultShowNickList)
        o.put("defaultShowBufferList", s.defaultShowBufferList)

        o.put("bufferPaneFracLandscape", s.bufferPaneFracLandscape.toDouble())
        o.put("nickPaneFracLandscape", s.nickPaneFracLandscape.toDouble())

        o.put("hideJoins", s.hideJoins)
        o.put("hideParts", s.hideParts)
        o.put("hideQuits", s.hideQuits)
        o.put("hideNickChanges", s.hideNickChanges)
        o.put("hideTopicChanges", s.hideTopicChanges)
        o.put("hideKicks", s.hideKicks)
        o.put("hideModeChanges", s.hideModeChanges)
        o.put("smartFilter", s.smartFilter)
        o.put("smartFilterMinutes", s.smartFilterMinutes)
        o.put("hideHostnames", s.hideHostnames)
        o.put("colorChannelEvents", s.colorChannelEvents)
        o.put("groupPresence", s.groupPresence)
        o.put("foldNetsplits", s.foldNetsplits)
        o.put("foldLongMessages", s.foldLongMessages)
        o.put("hideAwayNotify", s.hideAwayNotify)
        o.put("awayMessagesOnce", s.awayMessagesOnce)

        o.put("highlightOnNick", s.highlightOnNick)
        o.put("extraHighlightWords", JSONArray(s.extraHighlightWords))

        o.put("notificationsEnabled", s.notificationsEnabled)
        o.put("notifyOnHighlights", s.notifyOnHighlights)
        o.put("notifyOnPrivateMessages", s.notifyOnPrivateMessages)
        o.put("notifyOnReactions", s.notifyOnReactions)
        o.put("showConnectionStatusNotification", s.showConnectionStatusNotification)
        o.put("keepAliveInBackground", s.keepAliveInBackground)
        o.put("webPushEnabled", s.webPushEnabled)
        o.put("zncPushText", s.zncPushText)
        o.put("zncPushTextLength", s.zncPushTextLength)
        o.put("zncAutoLoadPush", s.zncAutoLoadPush)
        o.put("zncAutoLoadControlpanel", s.zncAutoLoadControlpanel)
        o.put("connectOnBoot", s.connectOnBoot)
        o.put("connectOnBootWifiOnly", s.connectOnBootWifiOnly)
        o.put("autoReconnectEnabled", s.autoReconnectEnabled)
        o.put("autoReconnectDelaySec", s.autoReconnectDelaySec)
        o.put("connectOnStart", s.connectOnStart)
        o.put("rejoinOnKick", s.rejoinOnKick)
        o.put("playSoundOnHighlight", s.playSoundOnHighlight)
        o.put("vibrateOnHighlight", s.vibrateOnHighlight)
        o.put("vibrateIntensity", s.vibrateIntensity.name)
        o.put("appSoundsEnabled", s.appSoundsEnabled)
        o.put("appSoundsInBackground", s.appSoundsInBackground)
        o.put("appSoundsAndroidDnd", s.appSoundsAndroidDnd.name)
        o.put("soundFlood", s.sounds.soundGapMs)
        o.put("alertFlood", s.sounds.alertGapMs)
        o.put("quietFloods", s.sounds.quietFloods)
        o.put("quietFloodsCount", s.sounds.floodCount)
        o.put("catchUpSound", s.sounds.catchUp.name)
        o.put("limitSoundFloods", s.sounds.limitFloods)
        o.put("importantSoundsAlways", s.sounds.importantAlways)
        o.put("catchUpMinutes", s.sounds.catchUpMinutes)
        o.put("quietFloodsSeconds", s.sounds.floodWindowSeconds)
        o.put("quietFloodsLullSeconds", s.sounds.floodLullSeconds)
        o.put("vibrateInBackground", s.sounds.vibrateInBackground)
        o.put("bufferSounds", s.bufferSounds.name)
        o.put("soundsForHiddenEvents", s.soundsForHiddenEvents)
        o.put("speechBuffers", s.speechBuffers.name)
        o.put("capsLockCheck", s.capsLockCheck)
        o.put("invitesShown", s.invitesShown.name)
        o.put("askInvites", s.askInvites)
        o.put("errorsShown", s.errorsShown.name)
        o.put("channelErrorsShown", s.channelErrorsShown.name)
        o.put("lineFilters", org.json.JSONArray(s.lineFilters))
        o.put("autoJoinInvites", s.autoJoinInvites)
        o.put("npAnnounceAfterSec", s.npAnnounceAfterSec)
        o.put("npAnnounceEveryMin", s.npAnnounceEveryMin)
        o.put("showServerTime", s.showServerTime)
        o.put("timeOnlyWhenChanged", s.timeOnlyWhenChanged)
        o.put("appSoundsOff", JSONArray(s.appSoundsOff.sorted()))
        o.put("appHapticsOff", JSONArray(s.appHapticsOff.sorted()))
        // The sounds there were, so one added later starts off: see soundsNewSince.
        o.put("appSoundsKnown", JSONArray(fail.terrible.dev.heidrun.AppSound.toggles.map { it.toggle }.sorted()))
        o.put("mentionSoundInView", s.mentionSoundInView)
        o.put("notifyWhileOpen", s.notifyWhileOpen)
        o.put("notificationSoundRoute", s.backgroundSoundRoute.name)
        o.put("appSoundCustom", JSONObject(s.appSoundCustom))
        o.put("soundTheme", s.soundTheme)
        o.put("notifSoundsApplied", s.notifSoundsApplied)
        o.put("appSoundVolume", s.appSoundVolume.toDouble())
        o.put("appSoundStream", s.appSoundStream.name)
        o.put("appHapticsEnabled", s.appHapticsEnabled)
        o.put("appHapticType", s.appHapticType.name)
        o.put("appHapticStrength", s.appHapticStrength.name)
        o.put("appHapticWhenSilent", s.appHapticWhenSilent)

        o.put("loggingEnabled", s.loggingEnabled)
        o.put("logServerBuffer", s.logServerBuffer)
        o.put("retentionDays", s.retentionDays)
        o.put("logSplit", s.logSplit.name)
        o.put("logEvents", s.logEvents)
        o.put("logQueries", s.logQueries)
        o.put("logFormatting", s.logFormatting)
        o.put("logDayChanged", s.logDayChanged)
        o.put("dayChange", s.dayChange.name)
        o.put("pageSize", s.pageSize.name)
        o.put("keepHistory", s.keepHistory)
        o.put("historyDays", s.historyDays)
        o.put("historyEventsSooner", s.historyEventsSooner)
        o.put("historyEventDays", s.historyEventDays)
        o.put("historyMaxMb", s.historyMaxMb)
        o.put("historyMessagesOnly", s.historyMessagesOnly)
        o.put("closedHistory", s.closedHistory.name)
        o.put("partClosesBuffer", s.partClosesBuffer)
        o.put("listModesApart", s.listModesApart)
        o.put("maxScrollbackLines", s.maxScrollbackLines)
        o.put("logFolderUri", s.logFolderUri ?: "")

        o.put("ircHistoryLimit", s.ircHistoryLimit)
        o.put("ircHistoryCountsAsUnread", s.ircHistoryCountsAsUnread)
        o.put("rawLog", s.rawLog)
        o.put("ircHistoryTriggersNotifications", s.ircHistoryTriggersNotifications)

        o.put("dccEnabled", s.dccEnabled)
        o.put("dccSendMode", s.dccSendMode.name)
        o.put("dccSecure", s.dccSecure)
        o.put("dccIncomingPortMin", s.dccIncomingPortMin)
        o.put("dccIncomingPortMax", s.dccIncomingPortMax)
        o.put("dccDownloadFolderUri", s.dccDownloadFolderUri ?: "")

        // ctcpVersionReply intentionally not saved - always derived from BuildConfig at runtime.
        o.put("quitMessage", s.quitMessage)
        o.put("partMessage", s.partMessage)
        o.put("sysinfoEnabled", s.sysinfoEnabled)
        o.put("sysinfoParts", org.json.JSONArray(s.sysinfoParts.toList()))
        o.put("sysinfoSizes", s.sysinfoSizes.name)
        o.put("sysinfoDecimals", s.sysinfoDecimals)
        o.put("sysinfoAmounts", s.sysinfoAmounts.name)
        o.put("sysinfoUptime", s.sysinfoUptime.name)
        o.put("sysinfoFahrenheit", s.sysinfoFahrenheit)
        o.put("sysinfoSeparator", s.sysinfoSeparator.name)
        o.put("snoteRead", org.json.JSONArray(s.snoteRead.toList()))
        o.put("snoteHidden", org.json.JSONArray(s.snoteHidden.toList()))
        o.put("snoteShort", s.snoteShort)
        o.put("snoteSound", org.json.JSONArray(s.snoteSound.toList()))
        o.put("snoteNotify", org.json.JSONArray(s.snoteNotify.toList()))
        o.put("snoteHere", org.json.JSONArray(s.snoteHere.toList()))
        o.put("wallopsShown", s.wallopsShown.name)
        o.put("snoteEverywhere", org.json.JSONArray(s.snoteEverywhere.toList()))
        o.put("nowPlayingEnabled", s.nowPlayingEnabled)
        o.put("nowPlayingFormat", s.nowPlayingFormat)
        o.put("scriptsReadEncrypted", s.scriptsReadEncrypted)
        o.put("acceptFishEcb", s.encryption.acceptFishEcb)
        o.put("otrAnswer", s.encryption.otrAnswer.name)
        o.put("notifyEncryptedText", s.encryption.notifyEncryptedText)
        o.put("logEncrypted", s.logEncrypted)
        o.put("colorizeNicks", s.colorizeNicks)
        o.put("showNickIcons", s.showNickIcons)
        o.put("ctcpRepliesEnabled", s.ctcpRepliesEnabled)
        o.put("ctcpVersionReply", s.ctcpVersionReply)
        o.put("ctcpUserinfoReply", s.ctcpUserinfoReply)
        o.put("nickRegainEnabled", s.nickRegainEnabled)
        if (s.ownNickColorInt != null) o.put("ownNickColorInt", s.ownNickColorInt) else o.remove("ownNickColorInt")
        o.put("mircColorsEnabled", s.mircColorsEnabled)
        o.put("ansiColorsEnabled", s.ansiColorsEnabled)
        o.put("artDetectionEnabled", s.artDetectionEnabled)
        o.put("welcomeCompleted", s.welcomeCompleted)
        o.put("termsAccepted", s.termsAccepted)
        o.put("permissionsStepDone", s.permissionsStepDone)
        o.put("helpStepDone", s.helpStepDone)
        o.put("setupStepsDone", JSONArray(s.setupStepsDone.sorted()))
        o.put("appLanguage", s.appLanguage ?: "")
        o.put("portraitNicklistOverlay", s.portraitNicklistOverlay)
        o.put("portraitNickPaneFrac", s.portraitNickPaneFrac.toDouble())
        o.put("sendTypingIndicator", s.sendTypingIndicator)
        o.put("readReceiptsEnabled", s.readReceiptsEnabled)
        o.put("settingsOnePage", s.settingsOnePage)
        o.put("receiveTypingIndicator", s.receiveTypingIndicator)
        o.put("imagePreviewsEnabled", s.imagePreviewsEnabled)
        o.put("avatarsEnabled", s.avatarsEnabled)
        o.put("networkIconsEnabled", s.networkIconsEnabled)
        o.put("scriptImagesEnabled", s.scriptImagesEnabled)
        o.put("imagePreviewsWifiOnly", s.imagePreviewsWifiOnly)
        o.put("linkPreviewsEnabled", s.linkPreviewsEnabled)
        o.put("pasteGuardEnabled", s.pasteGuardEnabled)
        o.put("pasteGuardLines", s.pasteGuardLines)
        o.put("pasteServiceUrl", s.pasteServiceUrl)
        o.put("notifyListAlerts", s.notifyListAlerts)
        o.put("repeatAlerts", s.repeatAlerts)
        o.put("speechRate", s.speech.rate.toDouble())
        o.put("speechPitch", s.speech.pitch.toDouble())
        o.put("ttsEngine", s.speech.engine)
        o.put("ttsVoice", s.speech.voice)
        o.put("speechVolume", s.speech.volume.toDouble())
        o.put("speechVolumeFollows", s.speech.stream.name)
        o.put("speechInBackground", s.speech.inBackground)
        o.put("speechInBackgroundReads", s.speech.backgroundReads.name)
        o.put("speechWhileLocked", s.speech.whileLocked)
        o.put("speechIgnore", JSONArray(s.speechIgnore))
        o.put("scriptsCanSpeak", s.scriptsCanSpeak)
        o.put("collectLinks", s.collectLinks)
        o.put("collectOwnLinks", s.collectOwnLinks)
        o.put("readTopicAsYouJoin", s.readTopicOnJoin)
        o.put("dndUntilMs", s.dndUntilMs)
        o.put("dndAwayNow", s.dndAwayNow)
        o.put("dndSetAway", s.dndSetAway)
        o.put("dndAllowPrivate", s.dndAllowPrivate)
        o.put("dndAllowNicks", JSONArray(s.dndAllowNicks))
        o.put("bubblesEnabled", s.bubblesEnabled)
        o.put("autoAwayEnabled", s.away.auto)
        o.put("autoAwayMinutes", s.away.autoMinutes)
        o.put("autoAwayMessage", s.away.autoMessage)
        o.put("autoAwayOnBouncers", s.away.autoOnBouncers)
        o.put("backWhenYouTalk", s.away.backWhenTalking)
        o.put("awayReply", s.away.reply)
        o.put("awayReplyAgainMinutes", s.away.replyAgainMinutes)
        o.put("awayReplyMax", s.away.replyMax)
        o.put("awayReplySeconds", s.away.replySeconds)
        o.put("awayReplyAgeMinutes", s.away.replyAgeMinutes)
        o.put("awayToldGapMinutes", s.away.toldGapMinutes)
        o.put("aliasDefaultsSeen", JSONArray(s.aliasDefaultsSeen.sorted()))
        o.put("commandAliases", JSONObject().apply {
            s.commandAliases.forEach { (k, v) -> put(k, v) }
        })

        return o
    }

    // Networks JSON
    internal fun parseNetworks(json: String?): List<NetworkProfile> {
        if (json.isNullOrBlank()) return defaultNetworks()
        return try {
            val arr = JSONArray(json)
            val out = mutableListOf<NetworkProfile>()
            for (i in 0 until arr.length()) {
                // Each profile parses on its own: one that can't be read is skipped, and the
                // others are kept, rather than all of them being replaced by the defaults.
                val o = arr.optJSONObject(i) ?: continue
                runCatching {
                    NetworkProfile(
                        id = o.optString("id"),
                        name = o.optString("name", "Network"),
                        host = o.optString("host"),
                        port = o.optInt("port", 6697),
                        useTls = o.optBoolean("useTls", true),
                        allowInsecurePlaintext = o.optBoolean("allowInsecurePlaintext", false),
                        allowInvalidCerts = o.optBoolean("allowInvalidCerts", false),
                        serverPassword = o.optString("serverPassword", "").takeIf { it.isNotBlank() },
    
                        tlsClientCertId = o.optString("tlsClientCertId", "").takeIf { it.isNotBlank() },
                        tlsClientCertLabel = o.optString("tlsClientCertLabel", "").takeIf { it.isNotBlank() },
                        autoClientCert = o.optBoolean("autoClientCert", false),
    
                        nick = o.optString("nick", "HeidrunUser"),
                        altNick = o.optString("altNick", "").takeIf { it.isNotBlank() },
                        username = o.optString("username", "heidrun"),
                        realname = o.optString("realname", "Heidrun IRC for Android"),
    
                        saslEnabled = o.optBoolean("saslEnabled", false),
                        saslMechanism = runCatching {
                            SaslMechanism.valueOf(o.optString("saslMechanism", SaslMechanism.PLAIN.name))
                        }.getOrDefault(SaslMechanism.PLAIN),
                        saslAuthcid = o.optString("saslAuthcid", "").takeIf { it.isNotBlank() },
                        saslPassword = null,
                        saslDisconnectOnFail = o.optBoolean("saslDisconnectOnFail", true),
    
                        caps = CapPrefs(
                            messageTags = o.optBoolean("cap_messageTags", true),
                            serverTime = o.optBoolean("cap_serverTime", true),
                            echoMessage = o.optBoolean("cap_echoMessage", true),
                            labeledResponse = o.optBoolean("cap_labeledResponse", true),
                            batch = o.optBoolean("cap_batch", true),
                            draftChathistory = o.optBoolean("cap_draftChathistory", true),
                            draftEventPlayback = o.optBoolean("cap_draftEventPlayback", true),
                            utf8Only = o.optBoolean("cap_utf8Only", true),
                            accountNotify = o.optBoolean("cap_accountNotify", true),
                            awayNotify = o.optBoolean("cap_awayNotify", true),
                            chghost = o.optBoolean("cap_chghost", true),
                            extendedJoin = o.optBoolean("cap_extendedJoin", true),
                            inviteNotify = o.optBoolean("cap_inviteNotify", true),
                            multiPrefix = o.optBoolean("cap_multiPrefix", true),
                            setname = o.optBoolean("cap_setname", true),
                            userhostInNames = o.optBoolean("cap_userhostInNames", false),
                            draftRelaymsg = o.optBoolean("cap_draftRelaymsg", false),
                            draftReadMarker = o.optBoolean("cap_draftReadMarker", true),
                            accountTag = o.optBoolean("cap_accountTag", true),
                            typingIndicator = o.optBoolean("cap_typingIndicator", true),
                            sojuNoImplicitNames = o.optBoolean("cap_sojuNoImplicitNames", true),
                            standardReplies = o.optBoolean("cap_standardReplies", true),
                            preAway = o.optBoolean("cap_preAway", true),
                            unrealJsonLog = o.optBoolean("cap_unrealJsonLog", true),
                            sojuRead = o.optBoolean("cap_sojuRead", true),
                            whox = o.optBoolean("cap_whox", true),
                            channelRename = o.optBoolean("cap_channelRename", true),
                            extendedMonitor = o.optBoolean("cap_extendedMonitor", true),
                            noImplicitNames = o.optBoolean("cap_noImplicitNames", false),
                            multiline = o.optBoolean("cap_multiline", true),
                            messageRedaction = o.optBoolean("cap_messageRedaction", true),
                            accountRegistration = o.optBoolean("cap_accountRegistration", true),
                            extendedIsupport = o.optBoolean("cap_extendedIsupport", true),
                            metadata2 = o.optBoolean("cap_metadata2", true),
                            filehostUploads = o.optBoolean("cap_filehostUploads", true),
                            webPush = o.optBoolean("cap_webPush", true),
                        ),
    
                        autoJoin = o.optJSONArray("autoJoin")?.let { aj ->
                            (0 until aj.length()).mapNotNull { j ->
                                val line = aj.optString(j)
                                parseAutoJoinLine(line)
                            }
                        } ?: emptyList(),
    
                        autoConnect = o.optBoolean("autoConnect", false),
                        autoReconnect = o.optBoolean("autoReconnect", true),
    
                        ignoredNicks = o.optJSONArray("ignoreList")?.let { ig ->
                            (0 until ig.length()).mapNotNull { j ->
                                ig.optString(j)?.trim()?.takeIf { it.isNotBlank() }
                            }.distinctBy { it.lowercase() }
                        } ?: emptyList(),
                        ignoreLevels = IgnoreRules.decodeLevels(o.optJSONObject("ignoreLevels")),
    
                        notifyList = o.optJSONArray("notifyList")?.let { nl ->
                            (0 until nl.length()).mapNotNull { j ->
                                nl.optString(j)?.trim()?.takeIf { it.isNotBlank() }
                            }.distinctBy { it.lowercase() }
                        } ?: emptyList(),

                        dccAutoAcceptNicks = o.optJSONArray("dccAutoAccept")?.let { aa ->
                            (0 until aa.length()).mapNotNull { j ->
                                aa.optString(j)?.trim()?.takeIf { it.isNotBlank() }
                            }.distinctBy { it.lowercase() }
                        } ?: emptyList(),
    
                        notifyOnErrors = o.optBoolean("notifyOnErrors", false),
                        speech = o.optString("speech", "").takeIf { it.isNotEmpty() }
                            ?.let { runCatching { ChannelSpeech.valueOf(it) }.getOrNull() },
                        highlightIgnoreMasks = o.optJSONArray("highlightIgnoreMasks")?.let { hm ->
                            (0 until hm.length()).mapNotNull { j ->
                                hm.optString(j)?.trim()?.takeIf { it.isNotBlank() }
                            }.distinct()
                        } ?: emptyList(),
    
                        connectModes = o.optString("connectModes", ""),
                        autoCommandDelaySeconds = o.optInt("autoCommandDelaySeconds", 0),
                        serviceAuthCommand = o.optString("serviceAuthCommand", "").takeIf { it.isNotBlank() },
                        identifyAgain = if (o.has("identifyAgain") && !o.isNull("identifyAgain")) o.optBoolean("identifyAgain") else null,
                        nickServName = o.optString("nickServName", ""),
                        nickServHost = o.optString("nickServHost", ""),
                        autoCommandsText = o.optString("autoCommandsText", ""),
    
                        encoding = o.optString("encoding", "auto"),
                        sendPace = runCatching { fail.terrible.dev.heidrun.SendPace.valueOf(o.optString("sendPace", "USUAL")) }.getOrDefault(fail.terrible.dev.heidrun.SendPace.USUAL),
                        sortOrder = o.optInt("sortOrder", 0),
                        isFavourite = o.optBoolean("isFavourite", false),
                        showInSidebar = o.optBoolean("showInSidebar", true),
                        isBouncer = o.optBoolean("isBouncer", false),
                        // Migration: profiles written before BouncerKind existed used
                        // bouncerNetworkName with the soju-style `user/network` syntax.
                        // Default kind to SOJU when only the legacy field is present so existing
                        // setups continue to work unchanged. New profiles always write bouncerKind
                        // explicitly and are unaffected.
                        bouncerKind = run {
                            val raw = o.optString("bouncerKind", "")
                            if (raw.isNotBlank()) {
                                runCatching { fail.terrible.dev.heidrun.BouncerKind.valueOf(raw) }
                                    .getOrDefault(fail.terrible.dev.heidrun.BouncerKind.NONE)
                            } else if (o.optString("bouncerNetworkName", "").isNotBlank()) {
                                fail.terrible.dev.heidrun.BouncerKind.SOJU
                            } else {
                                fail.terrible.dev.heidrun.BouncerKind.NONE
                            }
                        },
                        bouncerNetworkName = o.optString("bouncerNetworkName", "").takeIf { it.isNotBlank() },
                        bouncerNetworkId = o.optString("bouncerNetworkId", "").takeIf { it.isNotBlank() },
                        bouncerClientId = o.optString("bouncerClientId", "").takeIf { it.isNotBlank() },
                        zncPlayback = runCatching {
                            fail.terrible.dev.heidrun.ZncPlayback.valueOf(o.optString("zncPlayback", "MISSED"))
                        }.getOrDefault(fail.terrible.dev.heidrun.ZncPlayback.MISSED),
                        zncClearAfterPlayback = o.optBoolean("zncClearAfterPlayback", false),
                        sojuShareMutes = o.optBoolean("sojuShareMutes", true),
                        sojuSharePins = o.optBoolean("sojuSharePins", true),
                        zncPushMode = runCatching {
                            fail.terrible.dev.heidrun.ZncPushMode.valueOf(o.optString("zncPushMode", "NONE"))
                        }.getOrDefault(fail.terrible.dev.heidrun.ZncPushMode.NONE),
                        tlsTofuFingerprint = o.optString("tlsTofuFingerprint", "").takeIf { it.isNotBlank() },
                        hasConnected = o.optBoolean("hasConnected", false),
                        tlsAcceptedIdentities = run {
                            val arr = o.optJSONArray("tlsAcceptedIdentities") ?: return@run emptySet()
                            buildSet { for (i in 0 until arr.length()) arr.optString(i)?.takeIf { it.isNotBlank() }?.let { add(it) } }
                        },
                        // Absent key means the profile predates the hostname check, so it gets the
                        // grace. The field is always written back, so this only ever fires once.
                        tlsHostnameGrace = o.optBoolean("tlsHostnameGrace", true),
                        // Absent: saved before keys were per network, so it keeps the one it shared.
                        otrOwnKey = o.optBoolean("otrOwnKey", false),
                        tlsTofuFingerprints = run {
                            val arr = o.optJSONArray("tlsTofuFingerprints") ?: return@run emptySet()
                            val s = LinkedHashSet<String>(arr.length())
                            for (i in 0 until arr.length()) {
                                arr.optString(i, "").takeIf { it.isNotBlank() }?.let(s::add)
                            }
                            s
                        },
                        proxyType = run {
                            val raw = o.optString("proxyType", "")
                            if (raw.isNotBlank()) {
                                runCatching { fail.terrible.dev.heidrun.connection.ProxyType.valueOf(raw) }
                                    .getOrDefault(fail.terrible.dev.heidrun.connection.ProxyType.NONE)
                            } else fail.terrible.dev.heidrun.connection.ProxyType.NONE
                        },
                        proxyHost = o.optString("proxyHost", ""),
                        proxyPort = o.optInt("proxyPort", fail.terrible.dev.heidrun.connection.ProxyConfig.TOR_ORBOT_PORT),
                        proxyUsername = o.optString("proxyUsername", "").takeIf { it.isNotBlank() },
                        // proxyPassword is stored encrypted via SecretStore
                        proxyPassword = null,
                    )
                }.getOrNull()?.let { out += it }
            }
            out
        } catch (_: Throwable) { defaultNetworks() }
    }

    internal fun toNetworksJson(list: List<NetworkProfile>): JSONArray {
        val arr = JSONArray()
        for (n in list) {
            val o = JSONObject()
            o.put("id", n.id)
            o.put("name", n.name)
            o.put("host", n.host)
            o.put("port", n.port)
            o.put("useTls", n.useTls)
            o.put("allowInsecurePlaintext", n.allowInsecurePlaintext)
            o.put("allowInvalidCerts", n.allowInvalidCerts)
            o.put("tlsClientCertId", n.tlsClientCertId ?: "")
            o.put("tlsClientCertLabel", n.tlsClientCertLabel ?: "")
            o.put("autoClientCert", n.autoClientCert)

            o.put("nick", n.nick)
            o.put("altNick", n.altNick ?: "")
            o.put("username", n.username)
            o.put("realname", n.realname)

            o.put("saslEnabled", n.saslEnabled)
            o.put("saslMechanism", n.saslMechanism.name)
            o.put("saslAuthcid", n.saslAuthcid ?: "")
            o.put("saslDisconnectOnFail", n.saslDisconnectOnFail)
            // saslPassword is stored encrypted via SecretStore

            o.put("cap_messageTags", n.caps.messageTags)
            o.put("cap_serverTime", n.caps.serverTime)
            o.put("cap_echoMessage", n.caps.echoMessage)
            o.put("cap_labeledResponse", n.caps.labeledResponse)
            o.put("cap_batch", n.caps.batch)
            o.put("cap_draftChathistory", n.caps.draftChathistory)
            o.put("cap_draftEventPlayback", n.caps.draftEventPlayback)
            o.put("cap_utf8Only", n.caps.utf8Only)
            o.put("cap_accountNotify", n.caps.accountNotify)
            o.put("cap_awayNotify", n.caps.awayNotify)
            o.put("cap_chghost", n.caps.chghost)
            o.put("cap_extendedJoin", n.caps.extendedJoin)
            o.put("cap_inviteNotify", n.caps.inviteNotify)
            o.put("cap_multiPrefix", n.caps.multiPrefix)
            o.put("cap_setname", n.caps.setname)
            o.put("cap_userhostInNames", n.caps.userhostInNames)
            o.put("cap_draftRelaymsg", n.caps.draftRelaymsg)
            o.put("cap_draftReadMarker", n.caps.draftReadMarker)
            o.put("cap_accountTag", n.caps.accountTag)
            o.put("cap_typingIndicator", n.caps.typingIndicator)
            o.put("cap_sojuNoImplicitNames", n.caps.sojuNoImplicitNames)
            o.put("cap_standardReplies", n.caps.standardReplies)
            o.put("cap_preAway", n.caps.preAway)
            o.put("cap_unrealJsonLog", n.caps.unrealJsonLog)
            o.put("cap_sojuRead", n.caps.sojuRead)
            o.put("cap_whox", n.caps.whox)
            o.put("cap_channelRename", n.caps.channelRename)
            o.put("cap_extendedMonitor", n.caps.extendedMonitor)
            o.put("cap_noImplicitNames", n.caps.noImplicitNames)
            o.put("cap_multiline", n.caps.multiline)
            o.put("cap_messageRedaction", n.caps.messageRedaction)
            o.put("cap_accountRegistration", n.caps.accountRegistration)
            o.put("cap_extendedIsupport", n.caps.extendedIsupport)
            o.put("cap_metadata2", n.caps.metadata2)
            o.put("cap_filehostUploads", n.caps.filehostUploads)
            o.put("cap_webPush", n.caps.webPush)

            o.put("autoJoin", JSONArray(n.autoJoin.map { it.toLine() }))
            o.put("autoConnect", n.autoConnect)
            o.put("autoReconnect", n.autoReconnect)
            o.put("ignoreList", JSONArray(n.ignoredNicks))
            // Types only for entries still listed.
            val levels = n.ignoreLevels.filterKeys { k -> n.ignoredNicks.any { IgnoreRules.key(it) == k } }
            if (levels.isNotEmpty()) o.put("ignoreLevels", IgnoreRules.encodeLevels(levels))
            o.put("dccAutoAccept", JSONArray(n.dccAutoAcceptNicks))
            if (n.notifyList.isNotEmpty()) o.put("notifyList", JSONArray(n.notifyList))
            o.put("notifyOnErrors", n.notifyOnErrors)
            n.speech?.let { o.put("speech", it.name) }
            if (n.highlightIgnoreMasks.isNotEmpty()) {
                o.put("highlightIgnoreMasks", JSONArray(n.highlightIgnoreMasks))
            }

            o.put("connectModes", n.connectModes)
            o.put("autoCommandDelaySeconds", n.autoCommandDelaySeconds)
            o.put("serviceAuthCommand", n.serviceAuthCommand ?: "")
            n.identifyAgain?.let { o.put("identifyAgain", it) }
            o.put("nickServName", n.nickServName)
            o.put("nickServHost", n.nickServHost)
            o.put("autoCommandsText", n.autoCommandsText)

            o.put("encoding", n.encoding)
            o.put("sendPace", n.sendPace.name)
            o.put("sortOrder", n.sortOrder)
            o.put("isFavourite", n.isFavourite)
            o.put("showInSidebar", n.showInSidebar)
            o.put("isBouncer", n.isBouncer)
            // Always emit bouncerKind so the migration on next read doesn't second-guess us.
            o.put("bouncerKind", n.bouncerKind.name)
            if (!n.bouncerNetworkName.isNullOrBlank()) o.put("bouncerNetworkName", n.bouncerNetworkName)
            if (!n.bouncerNetworkId.isNullOrBlank()) o.put("bouncerNetworkId", n.bouncerNetworkId)
            if (!n.bouncerClientId.isNullOrBlank()) o.put("bouncerClientId", n.bouncerClientId)
            o.put("zncPlayback", n.zncPlayback.name)
            o.put("zncClearAfterPlayback", n.zncClearAfterPlayback)
            o.put("sojuShareMutes", n.sojuShareMutes)
            o.put("sojuSharePins", n.sojuSharePins)
            o.put("zncPushMode", n.zncPushMode.name)
            if (n.tlsTofuFingerprint != null) o.put("tlsTofuFingerprint", n.tlsTofuFingerprint)
            if (n.hasConnected) o.put("hasConnected", true)
            o.put("tlsHostnameGrace", n.tlsHostnameGrace)
            o.put("otrOwnKey", n.otrOwnKey)
            if (n.tlsAcceptedIdentities.isNotEmpty()) {
                val arr = org.json.JSONArray()
                for (id in n.tlsAcceptedIdentities) arr.put(id)
                o.put("tlsAcceptedIdentities", arr)
            }
            if (n.tlsTofuFingerprints.isNotEmpty()) {
                val arr = JSONArray()
                for (fp in n.tlsTofuFingerprints) arr.put(fp)
                o.put("tlsTofuFingerprints", arr)
            }
            // Proxy: persist the non-secret fields. proxyPassword is encrypted in SecretStore.
            if (n.proxyType != fail.terrible.dev.heidrun.connection.ProxyType.NONE) {
                o.put("proxyType", n.proxyType.name)
                o.put("proxyHost", n.proxyHost)
                o.put("proxyPort", n.proxyPort)
                if (!n.proxyUsername.isNullOrBlank()) o.put("proxyUsername", n.proxyUsername)
            }
            arr.put(o)
        }
        return arr
    }

    /**
     * The networks a list that was never saved starts with. Each counts as from before Off-the-Record
     * keys were per network, as an older install that never saved its list has them too: there, one
     * using the key all networks shared keeps it; on a new install, with no shared key, each gets its own.
     */
    internal fun defaultNetworks(): List<NetworkProfile> = listOf(
        // Heidrun's support channel.
        NetworkProfile(
            id = "Stormux",
            name = "Stormux",
            host = "irc.stormux.org",
            port = 6697,
            useTls = true,
            allowInvalidCerts = false,
            serverPassword = null,
            nick = "HeidrunUser",
            altNick = "HeidrunUser",
            username = "heidrun",
            realname = "Heidrun IRC for Android",
            saslEnabled = false,
            saslMechanism = SaslMechanism.PLAIN,
            saslAuthcid = null,
            saslPassword = null,
            caps = CapPrefs(),
            autoJoin = listOf(AutoJoinChannel("#heidrun", null))
        ),
        NetworkProfile(
            id = "AfterNET",
            name = "AfterNET",
            host = "irc.afternet.org",
            port = 6697,
            useTls = true,
            allowInvalidCerts = false,
            serverPassword = null,
            nick = "HeidrunUser",
            altNick = "HeidrunUser",
            username = "heidrun",
            realname = "Heidrun IRC for Android",
            saslEnabled = false,
            saslMechanism = SaslMechanism.PLAIN,
            saslAuthcid = null,
            saslPassword = null,
            caps = CapPrefs(),
            autoJoin = emptyList(),
            showInSidebar = false
        ),
        NetworkProfile(
            id = "Libera",
            name = "Libera.Chat",
            host = "irc.libera.chat",
            port = 6697,
            useTls = true,
            allowInvalidCerts = false,
            serverPassword = null,
            nick = "HeidrunUser",
            altNick = "HeidrunUser",
            username = "heidrun",
            realname = "Heidrun IRC for Android",
            saslEnabled = false,
            saslMechanism = SaslMechanism.PLAIN,
            saslAuthcid = null,
            saslPassword = null,
            caps = CapPrefs(),
            autoJoin = emptyList(),
            showInSidebar = false
        ),
        NetworkProfile(
            id = "Rizon",
            name = "Rizon",
            host = "irc.rizon.net",
            port = 6697,
            useTls = true,
            allowInvalidCerts = false,
            serverPassword = null,
            nick = "Heidrun",
            altNick = "HeidrunUser",
            username = "heidrun",
            realname = "Heidrun IRC for Android",
            saslEnabled = false,
            saslMechanism = SaslMechanism.PLAIN,
            saslAuthcid = null,
            saslPassword = null,
            caps = CapPrefs(),
            autoJoin = emptyList(),
            showInSidebar = false
        ),
        NetworkProfile(
            id = "Undernet",
            name = "Undernet",
            host = "irc.undernet.org",
            port = 6697,
            useTls = true,
            allowInvalidCerts = false,
            serverPassword = null,
            nick = "Heidrun",
            altNick = "HeidrunUser",
            username = "heidrun",
            realname = "Heidrun IRC for Android",
            saslEnabled = false,
            saslMechanism = SaslMechanism.PLAIN,
            saslAuthcid = null,
            saslPassword = null,
            caps = CapPrefs(),
            autoJoin = emptyList(),
            showInSidebar = false
        ),
        NetworkProfile(
            id = "EFnet",
            name = "EFnet",
            host = "irc.efnet.org",
            port = 6697,
            useTls = true,
            allowInvalidCerts = false,
            serverPassword = null,
            nick = "Heidrun",
            altNick = "HeidrunUser",
            username = "heidrun",
            realname = "Heidrun IRC for Android",
            saslEnabled = false,
            saslMechanism = SaslMechanism.PLAIN,
            saslAuthcid = null,
            saslPassword = null,
            caps = CapPrefs(),
            autoJoin = emptyList(),
            showInSidebar = false
        ),
        NetworkProfile(
            id = "QuakeNet",
            name = "QuakeNet",
            host = "irc.quakenet.org",
            port = 6697,
            useTls = true,
            allowInvalidCerts = false,
            serverPassword = null,
            nick = "Heidrun",
            altNick = "HeidrunUser",
            username = "heidrun",
            realname = "Heidrun IRC for Android",
            saslEnabled = false,
            saslMechanism = SaslMechanism.PLAIN,
            saslAuthcid = null,
            saslPassword = null,
            caps = CapPrefs(),
            autoJoin = emptyList(),
            showInSidebar = false
        ),
        NetworkProfile(
            id = "DALnet",
            name = "DALnet",
            host = "irc.dal.net",
            port = 6697,
            useTls = true,
            allowInvalidCerts = false,
            serverPassword = null,
            nick = "Heidrun",
            altNick = "HeidrunUser",
            username = "heidrun",
            realname = "Heidrun IRC for Android",
            saslEnabled = false,
            saslMechanism = SaslMechanism.PLAIN,
            saslAuthcid = null,
            saslPassword = null,
            caps = CapPrefs(),
            autoJoin = emptyList(),
            showInSidebar = false
        )
    // In the order listed, so Stormux, Heidrun's support network, comes first.
    ).mapIndexed { i, n -> n.copy(sortOrder = i, otrOwnKey = false) }

    private fun parseAutoJoinLine(line: String): AutoJoinChannel? {
        val t = line.trim()
        if (t.isBlank()) return null
        val parts = t.split(Regex("\\s+"))
        val chan = parts.getOrNull(0) ?: return null
        val key = parts.getOrNull(1)
        return AutoJoinChannel(chan, key?.takeIf { it.isNotBlank() })
    }
}

/**
 * Sounds in [fail.terrible.dev.heidrun.AppSound.OFF_AT_FIRST] added since these settings were
 * saved, which start off as for someone new: their sound and vibration.
 */
private fun soundsNewSince(o: JSONObject): Set<String> =
    fail.terrible.dev.heidrun.AppSound.OFF_AT_FIRST - o.strings("appSoundsKnown").orEmpty().toSet()

/** [name]'s strings, in order, or null when it isn't there. */
private fun org.json.JSONObject.strings(name: String): List<String>? =
    optJSONArray(name)?.let { a -> (0 until a.length()).map { a.optString(it) } }
