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


package fail.terrible.dev.heidrun

import fail.terrible.dev.heidrun.data.AutoJoinChannel
import fail.terrible.dev.heidrun.data.IgnoreType
import fail.terrible.dev.heidrun.data.NetworkProfile
import fail.terrible.dev.heidrun.data.SettingsJson
import fail.terrible.dev.heidrun.connection.ProxyType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

/**
 * Every setting survives being saved and read back. Each field of [UiSettings] is changed from
 * its default in turn, saved as JSON and parsed again; a field that comes back different isn't
 * being kept, so a new setting can't be added without being saved.
 */
class SettingsRoundTripTest {

    private val fields = UiSettings::class.java.declaredFields.filter { !Modifier.isStatic(it.modifiers) }
        .onEach { it.isAccessible = true }
    private val ctor = UiSettings::class.java.declaredConstructors.first { it.parameterCount == fields.size }

    /**
     * Values a setting only takes from the app, not the user: speech's time OFF follows whether
     * timestamps are shown, so the saved choice is only ever before or after. Reading levels
     * and what's read with each message are their own kinds, not any text.
     */
    private val choices = mapOf<String, Any>(
        "speechTime" to SpeechTime.AFTER,
        "speechLevels" to DEFAULT_SPEECH_LEVELS + SpeechLevel.JOINS,
        "speechExtras" to SpeechExtra.entries.toSet() - SpeechExtra.POSITION,
    )

    /** A value of the same type as [v] that differs from it, or null for a type this test doesn't vary. */
    private fun changed(type: Class<*>, v: Any?): Any? = when {
        type == Boolean::class.javaPrimitiveType -> !(v as Boolean)
        type == java.lang.Boolean::class.java -> if (v == true) false else true
        type == Int::class.javaPrimitiveType -> (v as Int) + 1
        type == java.lang.Integer::class.java -> ((v as Int?) ?: 0) + 1
        type == Long::class.javaPrimitiveType -> (v as Long) + 1
        type == java.lang.Long::class.java -> ((v as Long?) ?: 0L) + 1
        type == Float::class.javaPrimitiveType -> (v as Float) * 0.9f
        type == String::class.java -> ((v as String?) ?: "") + "x"
        type.isEnum -> type.enumConstants.first { it != v }
        Set::class.java.isAssignableFrom(type) -> (v as Set<*>) + "x"
        List::class.java.isAssignableFrom(type) -> (v as List<*>) + "x"
        Map::class.java.isAssignableFrom(type) -> (v as Map<*, *>) + ("k" to "v")
        // Each of its own fields is varied in everyEncryptionChoiceIsKept.
        type == EncryptionChoices::class.java -> (v as EncryptionChoices).copy(acceptFishEcb = !v.acceptFishEcb)
        // Likewise in everyAppearanceChoiceIsKept.
        type == AppearanceChoices::class.java -> (v as AppearanceChoices).copy(themeBeforeHighContrast = fail.terrible.dev.heidrun.data.ThemeMode.SYSTEM)
        // And in everySpeechChoiceIsKept.
        type == SpeechChoices::class.java -> (v as SpeechChoices).copy(voice = "en-gb-x-rjs-local")
        // And in everyAwayChoiceIsKept.
        type == AwayChoices::class.java -> (v as AwayChoices).copy(autoMinutes = 7)
        // And in everySoundChoiceIsKept.
        type == SoundChoices::class.java -> (v as SoundChoices).copy(floodCount = 5)
        else -> null
    }

    @Test
    fun everySettingIsKept() {
        val base = UiSettings()
        val values = fields.map { it.get(base) }
        val lost = mutableListOf<String>()
        val unchecked = mutableListOf<String>()
        for ((i, f) in fields.withIndex()) {
            val next = choices[f.name] ?: changed(f.type, values[i])
            if (next == null) { unchecked += f.name; continue }
            val args = values.toTypedArray().also { it[i] = next }
            val s = ctor.newInstance(*args) as UiSettings
            val back = SettingsJson.parseSettings(SettingsJson.toSettingsJson(s).toString())
            if (f.get(back) != next) lost += "${f.name}: ${next} came back as ${f.get(back)}"
        }
        assertEquals("Settings not kept", emptyList<String>(), lost)
        assertEquals("Settings this test can't vary", emptyList<String>(), unchecked)
    }

    /**
     * A settings file from a newer Heidrun is read rather than started afresh: a setting this one
     * doesn't know is left out, and a choice it has no name for is read as if it weren't saved.
     */
    @Test
    fun aNewerSettingOrChoiceIsReadAroundNotLost() {
        val s = UiSettings().let { it.copy(readMessagesAloud = !it.readMessagesAloud, quitMessage = "kept") }
        val json = SettingsJson.toSettingsJson(s)
        assertEquals(s, SettingsJson.parseSettings(org.json.JSONObject(json.toString()).put("aSettingFromANewerHeidrun", true).toString()))
        // Each choice saved by its name, given a name this version doesn't have.
        val choices = json.keys().asSequence().toList().filter { (json.opt(it) as? String)?.matches(Regex("[A-Z][A-Z0-9_]+")) == true }
        assertTrue(choices.toString(), choices.size >= 10)
        val wrong = choices.filter { key ->
            val unknown = SettingsJson.parseSettings(org.json.JSONObject(json.toString()).put(key, "FROM_A_NEWER_HEIDRUN").toString())
            val missing = SettingsJson.parseSettings(org.json.JSONObject(json.toString()).apply { remove(key) }.toString())
            unknown != missing || unknown.quitMessage != "kept"
        }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test
    fun everyNetworkFieldIsKept() {
        val nf = NetworkProfile::class.java.declaredFields.filter { !Modifier.isStatic(it.modifiers) }
            .onEach { it.isAccessible = true }
        val nctor = NetworkProfile::class.java.declaredConstructors.first { it.parameterCount == nf.size }
        // A proxy chosen and someone ignored, so the fields kept only then are kept.
        val base = SettingsJson.defaultNetworks().first().copy(
            proxyType = ProxyType.entries.first { it != ProxyType.NONE },
            ignoredNicks = listOf("bob"),
        )
        // Kept encrypted in SecretStore, never in the JSON.
        val secrets = setOf("serverPassword", "saslPassword", "proxyPassword", "nickServPassword")
        val values = nf.map { it.get(base) }
        val lost = mutableListOf<String>()
        val unchecked = mutableListOf<String>()
        for ((i, f) in nf.withIndex()) {
            val next = when (f.name) {
                "autoJoin" -> listOf(AutoJoinChannel("#x", "key"))
                "ignoreLevels" -> mapOf("bob" to setOf(IgnoreType.entries.first()))
                "caps" -> (values[i] as CapPrefs).copy(serverTime = !(values[i] as CapPrefs).serverTime)
                else -> changed(f.type, values[i])
            }
            if (f.name in secrets) continue
            if (next == null) { unchecked += f.name; continue }
            val args = values.toTypedArray().also { it[i] = next }
            val n = nctor.newInstance(*args) as NetworkProfile
            val back = SettingsJson.parseNetworks(SettingsJson.toNetworksJson(listOf(n)).toString()).single()
            if (f.get(back) != next) lost += "${f.name}: ${next} came back as ${f.get(back)}"
        }
        assertEquals("Network fields not kept", emptyList<String>(), lost)
        assertEquals("Network fields this test can't vary", emptyList<String>(), unchecked)
    }

    @Test
    fun everyCapChoiceIsKept() {
        val cf = CapPrefs::class.java.declaredFields.filter { !Modifier.isStatic(it.modifiers) }
            .onEach { it.isAccessible = true }
        val cctor = CapPrefs::class.java.declaredConstructors.first { it.parameterCount == cf.size }
        val net = SettingsJson.defaultNetworks().first()
        val values = cf.map { it.get(net.caps) }
        val lost = mutableListOf<String>()
        for ((i, f) in cf.withIndex()) {
            val next = changed(f.type, values[i]) ?: run { lost += "${f.name}: not varied"; null } ?: continue
            val caps = cctor.newInstance(*values.toTypedArray().also { it[i] = next }) as CapPrefs
            val back = SettingsJson.parseNetworks(SettingsJson.toNetworksJson(listOf(net.copy(caps = caps))).toString()).single()
            if (f.get(back.caps) != next) lost += "${f.name}: ${next} came back as ${f.get(back.caps)}"
        }
        assertEquals("Capability choices not kept", emptyList<String>(), lost)
    }

    @Test
    fun everyEncryptionChoiceIsKept() {
        val ef = EncryptionChoices::class.java.declaredFields.filter { !Modifier.isStatic(it.modifiers) }
            .onEach { it.isAccessible = true }
        val ector = EncryptionChoices::class.java.declaredConstructors.first { it.parameterCount == ef.size }
        val base = EncryptionChoices()
        val values = ef.map { it.get(base) }
        val lost = mutableListOf<String>()
        for ((i, f) in ef.withIndex()) {
            val next = changed(f.type, values[i]) ?: run { lost += "${f.name}: not varied"; null } ?: continue
            val e = ector.newInstance(*values.toTypedArray().also { it[i] = next }) as EncryptionChoices
            val back = SettingsJson.parseSettings(SettingsJson.toSettingsJson(UiSettings(encryption = e)).toString())
            if (f.get(back.encryption) != next) lost += "${f.name}: ${next} came back as ${f.get(back.encryption)}"
        }
        assertEquals("Encryption choices not kept", emptyList<String>(), lost)
    }

    @Test
    fun everyAppearanceChoiceIsKept() {
        val af = AppearanceChoices::class.java.declaredFields.filter { !Modifier.isStatic(it.modifiers) }
            .onEach { it.isAccessible = true }
        val actor = AppearanceChoices::class.java.declaredConstructors.first { it.parameterCount == af.size }
        val base = AppearanceChoices()
        val values = af.map { it.get(base) }
        val lost = mutableListOf<String>()
        for ((i, f) in af.withIndex()) {
            val next = changed(f.type, values[i]) ?: run { lost += "${f.name}: not varied"; null } ?: continue
            val a = actor.newInstance(*values.toTypedArray().also { it[i] = next }) as AppearanceChoices
            val back = SettingsJson.parseSettings(SettingsJson.toSettingsJson(UiSettings(appearance = a)).toString())
            if (f.get(back.appearance) != next) lost += "${f.name}: ${next} came back as ${f.get(back.appearance)}"
        }
        assertEquals("Appearance choices not kept", emptyList<String>(), lost)
    }

    @Test
    fun everyAwayChoiceIsKept() {
        val af = AwayChoices::class.java.declaredFields.filter { !Modifier.isStatic(it.modifiers) }
            .onEach { it.isAccessible = true }
        val actor = AwayChoices::class.java.declaredConstructors.first { it.parameterCount == af.size }
        val values = af.map { it.get(AwayChoices()) }
        val lost = mutableListOf<String>()
        for ((i, f) in af.withIndex()) {
            val next = changed(f.type, values[i]) ?: run { lost += "${f.name}: not varied"; null } ?: continue
            val c = actor.newInstance(*values.toTypedArray().also { it[i] = next }) as AwayChoices
            val back = SettingsJson.parseSettings(SettingsJson.toSettingsJson(UiSettings(away = c)).toString())
            if (f.get(back.away) != next) lost += "${f.name}: ${next} came back as ${f.get(back.away)}"
        }
        assertEquals("Away choices not kept", emptyList<String>(), lost)
    }

    @Test
    fun autoAwaySavedBeforeItWasGroupedCarriesOver() {
        val old = org.json.JSONObject().put("autoAwayEnabled", true).put("autoAwayMinutes", 25).put("autoAwayMessage", "out").put("autoAwayOnBouncers", true)
        assertEquals(AwayChoices(true, 25, "out", true), SettingsJson.parseSettings(old.toString()).away)
    }

    @Test
    fun everySpeechChoiceIsKept() {
        val sf = SpeechChoices::class.java.declaredFields.filter { !Modifier.isStatic(it.modifiers) }
            .onEach { it.isAccessible = true }
        val sctor = SpeechChoices::class.java.declaredConstructors.first { it.parameterCount == sf.size }
        val base = SpeechChoices()
        val values = sf.map { it.get(base) }
        val lost = mutableListOf<String>()
        for ((i, f) in sf.withIndex()) {
            val next = changed(f.type, values[i]) ?: run { lost += "${f.name}: not varied"; null } ?: continue
            val c = sctor.newInstance(*values.toTypedArray().also { it[i] = next }) as SpeechChoices
            val back = SettingsJson.parseSettings(SettingsJson.toSettingsJson(UiSettings(speech = c)).toString())
            if (f.get(back.speech) != next) lost += "${f.name}: ${next} came back as ${f.get(back.speech)}"
        }
        assertEquals("Speech choices not kept", emptyList<String>(), lost)
    }

    @Test
    fun everySoundChoiceIsKept() {
        val sf = SoundChoices::class.java.declaredFields.filter { !Modifier.isStatic(it.modifiers) }
            .onEach { it.isAccessible = true }
        val sctor = SoundChoices::class.java.declaredConstructors.first { it.parameterCount == sf.size }
        val base = SoundChoices()
        val values = sf.map { it.get(base) }
        val lost = mutableListOf<String>()
        for ((i, f) in sf.withIndex()) {
            val next = changed(f.type, values[i]) ?: run { lost += "${f.name}: not varied"; null } ?: continue
            val c = sctor.newInstance(*values.toTypedArray().also { it[i] = next }) as SoundChoices
            val back = SettingsJson.parseSettings(SettingsJson.toSettingsJson(UiSettings(sounds = c)).toString())
            if (f.get(back.sounds) != next) lost += "${f.name}: ${next} came back as ${f.get(back.sounds)}"
        }
        assertEquals("Sound choices not kept", emptyList<String>(), lost)
    }

    @Test
    fun soundSpacingIsSavedByItsOwnNamesAndKeptWithinWhatItTakes() {
        // Saved before there was a choice: as the sound gate starts.
        assertEquals(SoundChoices(), SettingsJson.parseSettings("{}").sounds)
        assertEquals(SoundGateSettings(), SoundChoices().gate)
        // By names /set can use: sound_flood and alert_flood, in milliseconds.
        val saved = SettingsJson.toSettingsJson(UiSettings(sounds = SoundChoices(soundGapMs = 500, alertGapMs = 0, quietFloods = false, floodCount = 5, catchUp = CatchUpSound.EVERY)))
        assertEquals(500L, saved.getLong("soundFlood"))
        assertEquals(0L, saved.getLong("alertFlood"))
        assertEquals(false, saved.getBoolean("quietFloods"))
        assertEquals(5, saved.getInt("quietFloodsCount"))
        assertEquals("EVERY", saved.getString("catchUpSound"))
        val more = SettingsJson.toSettingsJson(UiSettings(sounds = SoundChoices(limitFloods = false, catchUpMinutes = 5, floodWindowSeconds = 20, floodLullSeconds = 3)))
        assertEquals(false, more.getBoolean("limitSoundFloods"))
        assertEquals(5, more.getInt("catchUpMinutes"))
        assertEquals(20, more.getInt("quietFloodsSeconds"))
        assertEquals(3, more.getInt("quietFloodsLullSeconds"))
        assertEquals(false, SettingsJson.toSettingsJson(UiSettings(sounds = SoundChoices(importantAlways = false))).getBoolean("importantSoundsAlways"))
        assertEquals(false, SoundChoices(importantAlways = false).gate.importantAlways)
        assertEquals(SoundGateSettings(enabled = false, catchUpAgeMs = 5 * 60_000L, floodWindowMs = 20_000L, floodLullMs = 3_000L),
            SoundChoices(limitFloods = false, catchUpMinutes = 5, floodWindowSeconds = 20, floodLullSeconds = 3).gate)
        // Beyond what Settings offer: up to 5 seconds, never below none, and at least one alert.
        val far = SettingsJson.parseSettings("""{"soundFlood":99999,"alertFlood":-1,"quietFloodsCount":0}""").sounds
        assertEquals(SoundChoices.MAX_GAP_MS, far.soundGapMs)
        assertEquals(0L, far.alertGapMs)
        assertEquals(1, far.floodCount)
        assertEquals(SoundChoices.MAX_FLOOD_COUNT, SettingsJson.parseSettings("""{"quietFloodsCount":50}""").sounds.floodCount)
        val wide = SettingsJson.parseSettings("""{"catchUpMinutes":0,"quietFloodsSeconds":999,"quietFloodsLullSeconds":-3}""").sounds
        assertEquals(1, wide.catchUpMinutes)
        assertEquals(SoundChoices.MAX_FLOOD_SECONDS, wide.floodWindowSeconds)
        assertEquals(1, wide.floodLullSeconds)
        assertEquals(SoundChoices.MAX_CATCH_UP_MINUTES, SettingsJson.parseSettings("""{"catchUpMinutes":60}""").sounds.catchUpMinutes)
    }

    @Test
    fun vibrateInTheBackgroundIsSavedByItsOwnNameAndOffBeforeIt() {
        // Off in settings saved before there was a switch, and by a name /set can use.
        assertEquals(false, SettingsJson.parseSettings("{}").sounds.vibrateInBackground)
        assertEquals(true, SettingsJson.toSettingsJson(UiSettings(sounds = SoundChoices(vibrateInBackground = true))).getBoolean("vibrateInBackground"))
        assertEquals(true, SettingsJson.parseSettings("""{"vibrateInBackground":true}""").sounds.vibrateInBackground)
    }

    @Test
    fun theVoiceIsAsBeforeInSettingsSavedBeforeItsChoices() {
        // Saved with only speed and pitch: the phone's default engine and voice, at full
        // accessibility volume, as Heidrun spoke until there was a choice.
        val old = SettingsJson.parseSettings("""{"speechRate":1.5,"speechPitch":0.8}""")
        assertEquals(SpeechChoices(rate = 1.5f, pitch = 0.8f), old.speech)
        assertEquals("", old.speech.engine)
        assertEquals("", old.speech.voice)
        assertEquals(1f, old.speech.volume)
        assertEquals(SpeechStream.ACCESSIBILITY, old.speech.stream)
        // Saved by their own names, as the rest are.
        val saved = SettingsJson.toSettingsJson(UiSettings(speech = SpeechChoices(engine = "com.example.tts", voice = "v1", volume = 0.5f, stream = SpeechStream.MEDIA)))
        assertEquals("com.example.tts", saved.getString("ttsEngine"))
        assertEquals("v1", saved.getString("ttsVoice"))
        assertEquals(0.5, saved.getDouble("speechVolume"), 0.001)
        assertEquals("MEDIA", saved.getString("speechVolumeFollows"))
    }

    /**
     * Read the topic when you join started off until 1.9.10, and every save wrote it, so an off
     * saved until then is what it started as, not a choice. One made since is kept.
     */
    @Test
    fun readingTheTopicOnJoiningIsOnUnlessTurnedOffSinceItStartedOn() {
        assertEquals(true, UiSettings().readTopicOnJoin)
        assertEquals(true, SettingsJson.parseSettings("""{"readTopicOnJoin":false}""").readTopicOnJoin)
        assertEquals(true, SettingsJson.parseSettings("""{"readTopicOnJoin":true}""").readTopicOnJoin)
        val off = SettingsJson.toSettingsJson(UiSettings(readTopicOnJoin = false)).toString()
        assertEquals(false, SettingsJson.parseSettings(off).readTopicOnJoin)
    }

    @Test
    fun readingAloudWhenHeidrunIsntOpenIsOffInSettingsSavedBeforeIt() {
        // Off, and when on, mentions and private messages only, never on the lock screen.
        val old = SettingsJson.parseSettings("""{"speechRate":1.5}""")
        assertEquals(false, old.speech.inBackground)
        assertEquals(BackgroundReads.MENTIONS, old.speech.backgroundReads)
        assertEquals(false, old.speech.whileLocked)
        // Saved by their own names, so a backup and /set carry them.
        val saved = SettingsJson.toSettingsJson(UiSettings(speech = SpeechChoices(inBackground = true, backgroundReads = BackgroundReads.AS_WHEN_OPEN, whileLocked = true)))
        assertEquals(true, saved.getBoolean("speechInBackground"))
        assertEquals("AS_WHEN_OPEN", saved.getString("speechInBackgroundReads"))
        assertEquals(true, saved.getBoolean("speechWhileLocked"))
        // A choice this Heidrun has no name for reads as mentions and private messages.
        assertEquals(BackgroundReads.MENTIONS, SettingsJson.parseSettings("""{"speechInBackgroundReads":"SOMETHING_NEW"}""").speech.backgroundReads)
    }

    @Test
    fun offTheRecordAsksAboutSomeoneNewInSettingsSavedBeforeTheChoice() {
        // Saved before there was a choice, Off-the-Record answered everyone: now it asks.
        val old = SettingsJson.parseSettings("""{"acceptFishEcb":true}""")
        assertEquals(fail.terrible.dev.heidrun.crypto.OtrAnswer.ASK, old.encryption.otrAnswer)
        assertEquals(true, old.encryption.acceptFishEcb)
    }

    @Test
    fun encryptedTextStaysInNotificationsInSettingsSavedBeforeTheChoice() {
        // Notifications showed it until there was a choice: an install in use keeps that.
        assertEquals(true, SettingsJson.parseSettings("""{"acceptFishEcb":false}""").encryption.notifyEncryptedText)
        assertEquals(false, UiSettings().encryption.notifyEncryptedText)
    }

    @Test
    fun defaultsReadBackAsDefaults() {
        val d = UiSettings()
        assertEquals(d, SettingsJson.parseSettings(SettingsJson.toSettingsJson(d).toString()))
        assertEquals(d, SettingsJson.parseSettings(null))
        assertTrue(fields.isNotEmpty())
    }

    @Test
    fun aSoundAddedSinceTheyWereSavedStartsOff() {
        // Saved before wallops had a sound, with every sound on.
        val old = SettingsJson.parseSettings("""{"appSoundsOff":[],"appHapticsOff":["KICK"]}""")
        assertTrue(AppSound.WALLOPS.toggle in old.appSoundsOff)
        assertEquals(setOf("KICK") + AppSound.OFF_AT_FIRST, old.appHapticsOff)
        // Switched on since, it stays on.
        val on = old.copy(appSoundsOff = emptySet())
        assertEquals(emptySet<String>(), SettingsJson.parseSettings(SettingsJson.toSettingsJson(on).toString()).appSoundsOff)
    }

    @Test
    fun defaultAliasesComeOnceAndARemovedOneStaysRemoved() {
        // Settings from before the defaults: they're added, yours kept.
        val before = SettingsJson.parseSettings("""{"commandAliases":{"hi":"/say hello"}}""")
        assertEquals("/say hello", before.commandAliases["hi"])
        assertEquals("/msg \$*", before.commandAliases["m"])
        // One removed since isn't put back.
        val removed = before.copy(commandAliases = before.commandAliases - "m")
        val again = SettingsJson.parseSettings(SettingsJson.toSettingsJson(removed).toString())
        assertTrue(!again.commandAliases.containsKey("m"))
        assertTrue(again.commandAliases.containsKey("j") || again.commandAliases.containsKey("n"))
    }

    @Test
    fun theOldExitAliasGoesSoExitClosesHeidrun() {
        // Saved as it came, /exit as /quit: it goes, so /exit is Heidrun's own Exit.
        val old = SettingsJson.parseSettings(
            """{"commandAliases":{"exit":"/quit ${'$'}*","bye":"/quit ${'$'}*"},"aliasDefaultsSeen":["bye","exit"]}""")
        assertTrue(old.commandAliases.toString(), "exit" !in old.commandAliases)
        assertEquals("/quit \$*", old.commandAliases["bye"])
        assertTrue(DEFAULT_ALIASES.toString(), "exit" !in DEFAULT_ALIASES)
        // Made your own since, as the same command, it's kept.
        val mine = old.copy(commandAliases = old.commandAliases + ("exit" to "/quit \$*"))
        assertEquals("/quit \$*", SettingsJson.parseSettings(SettingsJson.toSettingsJson(mine).toString()).commandAliases["exit"])
    }

    @Test
    fun anExitAliasOfYourOwnStays() {
        val changed = SettingsJson.parseSettings(
            """{"commandAliases":{"exit":"/quit Laters"},"aliasDefaultsSeen":["exit"]}""")
        assertEquals("/quit Laters", changed.commandAliases["exit"])
    }

    @Test
    fun theOldInviteSwitchCarriesOver() {
        assertEquals(ShownWhere.HERE, SettingsJson.parseSettings("""{"showInvitesWhereYouAre":true}""").invitesShown)
        assertEquals(ShownWhere.SERVER, SettingsJson.parseSettings("""{"showInvitesWhereYouAre":false}""").invitesShown)
        assertEquals(ShownWhere.EVERYWHERE, SettingsJson.parseSettings("""{"invitesShown":"EVERYWHERE","showInvitesWhereYouAre":false}""").invitesShown)
    }

    @Test
    fun briefWordingCarriesOverWithoutThePlaceInTheList() {
        assertEquals(SpeechExtra.entries.toSet(), SettingsJson.parseSettings("{}").speechExtras)
        assertEquals(SpeechExtra.entries.toSet() - SpeechExtra.POSITION, SettingsJson.parseSettings("""{"speechBrief":true}""").speechExtras)
        assertEquals(setOf(SpeechExtra.BOT), SettingsJson.parseSettings("""{"speechBrief":true,"speechExtras":["BOT"]}""").speechExtras)
    }

    @Test
    fun onlyANewSetupShowsTheHelpStep() {
        assertTrue(!SettingsJson.parseSettings("{}").helpStepDone)
        assertTrue(SettingsJson.parseSettings("""{"permissionsStepDone":true}""").helpStepDone)
        assertTrue(!SettingsJson.parseSettings("""{"permissionsStepDone":true,"helpStepDone":false}""").helpStepDone)
    }

    @Test
    fun onlyANewSetupShowsLookAndFeelAndSoundsAndSpeech() {
        assertEquals(emptySet<String>(), SettingsJson.parseSettings("{}").setupStepsDone)
        // Settings from before they came: the welcome is done, so the choosing was too.
        assertEquals(SetupStep.ALL, SettingsJson.parseSettings("""{"welcomeCompleted":true}""").setupStepsDone)
        assertEquals(setOf(SetupStep.LOOK), SettingsJson.parseSettings("""{"welcomeCompleted":true,"setupStepsDone":["LOOK"]}""").setupStepsDone)
    }

    @Test
    fun aSavedNumberOutsideWhatItsSettingAllowsIsReadAsTheNearestAllowed() {
        // As from a backup, or a file saved before /set kept to these: what was used all along.
        val high = SettingsJson.parseSettings(
            """{"fontScale":5,"chatFontLineHeight":3,"nicklistFontOffset":9,"autoReconnectDelaySec":9999,
               "maxScrollbackLines":99999,"ircHistoryLimit":9999,"historyDays":99999,"historyEventDays":99999,
               "historyMaxMb":9999999,"dccIncomingPortMin":70000,"dccIncomingPortMax":70000}"""
        )
        assertEquals(2.0f, high.fontScale)
        assertEquals(2.0f, high.chatFontLineHeight)
        assertEquals(4, high.nicklistFontOffset)
        assertEquals(600, high.autoReconnectDelaySec)
        assertEquals(5000, high.maxScrollbackLines)
        assertEquals(500, high.ircHistoryLimit)
        assertEquals(3650, high.historyDays)
        assertEquals(3650, high.historyEventDays)
        assertEquals(100_000, high.historyMaxMb)
        assertEquals(65535, high.dccIncomingPortMin)
        assertEquals(65535, high.dccIncomingPortMax)
        val low = SettingsJson.parseSettings(
            """{"fontScale":0.1,"chatFontLineHeight":0.1,"chatLineSpacing":-1,"nicklistFontOffset":-9,
               "autoReconnectDelaySec":0,"maxScrollbackLines":1,"ircHistoryLimit":-5,"historyDays":-5,
               "historyEventDays":-5,"historyMaxMb":-5,"dccIncomingPortMin":0,"dccIncomingPortMax":-1,
               "npAnnounceAfterSec":-5,"npAnnounceEveryMin":-5}"""
        )
        assertEquals(0.6f, low.fontScale)
        assertEquals(0.9f, low.chatFontLineHeight)
        assertEquals(0f, low.chatLineSpacing)
        assertEquals(-3, low.nicklistFontOffset)
        assertEquals(5, low.autoReconnectDelaySec)
        assertEquals(100, low.maxScrollbackLines)
        assertEquals(0, low.ircHistoryLimit)
        assertEquals(0, low.historyDays)
        assertEquals(0, low.historyEventDays)
        assertEquals(0, low.historyMaxMb)
        assertEquals(1, low.dccIncomingPortMin)
        assertEquals(1, low.dccIncomingPortMax)
        assertEquals(0, low.npAnnounceAfterSec)
        assertEquals(0, low.npAnnounceEveryMin)
    }

    @Test
    fun savedDaysToKeepLogsAreReadAsAYearAtMost() {
        // What was used all along: more than 365 days deleted logs after 365.
        assertEquals(365, SettingsJson.parseSettings("""{"retentionDays":730}""").retentionDays)
        assertEquals(365, SettingsJson.parseSettings("""{"retentionDays":365}""").retentionDays)
        // None or fewer has always meant for ever.
        assertEquals(0, SettingsJson.parseSettings("""{"retentionDays":-3}""").retentionDays)
        assertEquals(0, SettingsJson.parseSettings("""{"retentionDays":0}""").retentionDays)
    }

    @Test
    fun appVolumeStartsHalfwayAndKeepsWhatWasSaved() {
        assertEquals(0.5f, UiSettings().appSoundVolume)
        assertEquals(0.5f, SettingsJson.parseSettings("{}").appSoundVolume)
        assertEquals(1.0f, SettingsJson.parseSettings("""{"appSoundVolume":1.0}""").appSoundVolume)
    }
}
