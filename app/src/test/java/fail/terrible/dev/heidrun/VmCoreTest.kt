/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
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

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import fail.terrible.dev.heidrun.ui.appLocaleTags
import fail.terrible.dev.heidrun.ui.phoneLocale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The view model's own core: starting up, coming back to the foreground, reading everything,
 * moving between screens and networks, and the lookups the chat screen asks for.
 */
class VmCoreTest : VmTest() {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    private fun setAppLanguage(tags: String) {
        ctx.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tags)
    }

    /** Another network, on the same test server, after the test one. */
    private fun VmHarness.addNetwork(id: String, name: String, sortOrder: Int, change: fail.terrible.dev.heidrun.data.NetworkProfile.() -> fail.terrible.dev.heidrun.data.NetworkProfile = { this }) {
        val base = vm.state.value.networks.first { it.id == netId }
        suspending { repo.upsertNetwork(base.copy(id = id, name = name, sortOrder = sortOrder).change()) }
        waitFor { vm.state.value.networks.any { it.id == id } }
    }

    // The language, once.

    @Test
    fun aLanguageSetToThePhonesOwnFollowsThePhoneAgain() {
        setAppLanguage(phoneLocale().toLanguageTag())
        val h = app()
        h.waitFor { appLocaleTags(ctx).isEmpty() && h.vm.state.value.settings.appLanguage == null }
    }

    @Test
    fun aLanguageChosenApartFromThePhonesStays() {
        setAppLanguage("de")
        app()
        assertEquals("de", appLocaleTags(ctx))
    }

    @Test
    fun moreThanOneLanguageStays() {
        setAppLanguage(phoneLocale().toLanguageTag() + ",de")
        app()
        assertEquals(phoneLocale().toLanguageTag() + ",de", appLocaleTags(ctx))
    }

    @Test
    fun theLanguageMovesOnlyOnce() {
        val h = app()
        setAppLanguage(phoneLocale().toLanguageTag())
        h.suspending { h.vm.moveLanguageToPhoneOnce() }
        assertEquals(phoneLocale().toLanguageTag(), appLocaleTags(ctx))
    }

    // Coming back to the foreground.

    @Test
    fun aConnectionShownAsDownWhileItIsUpIsShownUpAgain() {
        val h = app()
        h.vm._state.update { st ->
            st.copy(connections = st.connections + (h.netId to st.connections.getValue(h.netId).copy(connected = false, status = "x")))
        }
        h.vm.resyncConnectionsOnResume()
        val c = h.vm.state.value.connections.getValue(h.netId)
        assertTrue(c.connected)
        assertEquals(ctx.getString(R.string.vm_status_connected), c.status)
    }

    @Test
    fun aNetworkThatDroppedUnseenIsShownDownAndResumed() {
        val h = app()
        h.addNetwork("other", "Other", 1)
        // Shown as up, wanted up, with nothing behind it.
        h.vm.desiredConnected.add("other")
        h.vm._state.update { st -> st.copy(connections = st.connections + ("other" to NetConnState(connected = true))) }
        h.vm.resyncConnectionsOnResume()
        assertFalse(h.vm.state.value.connections.getValue("other").connected)
        val resuming = "*** " + ctx.getString(R.string.status_resuming)
        h.waitFor { h.vm.state.value.buffers[h.vm.bufKey("other", "*server*")]?.messages.orEmpty().any { it.text == resuming } }
    }

    @Test
    fun aNetworkSetNotToReconnectIsLeftDown() {
        val h = app()
        h.addNetwork("other", "Other", 1) { copy(autoReconnect = false) }
        h.vm.desiredConnected.add("other")
        h.vm.resyncConnectionsOnResume()
        // Past the half second it waits.
        shadowOfMain().idleFor(java.time.Duration.ofSeconds(1))
        assertNull(h.vm.state.value.buffers[h.vm.bufKey("other", "*server*")]?.messages?.firstOrNull { it.text.contains(ctx.getString(R.string.status_resuming)) })
        assertTrue(h.vm.state.value.connections["other"]?.connecting != true)
    }

    private fun shadowOfMain() = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())

    // Reading everything.

    @Test
    fun markingAllReadClearsTheCountsAndPutsTheMarkerAfterTheLastLine() {
        val h = app()
        h.join("#c")
        h.join("#d")
        h.look("#d")
        h.hear(":alice!a@h PRIVMSG #c :hi")
        h.hear(":alice!a@h PRIVMSG #c :me: are you there")
        h.waitFor { (h.buffer("#c")?.highlights ?: 0) > 0 }
        val before = h.buffer("#d")!!.lastReadTimestamp
        h.vm.markAllBuffersRead()
        val c = h.buffer("#c")!!
        assertEquals(0, c.unread)
        assertEquals(0, c.highlights)
        assertEquals(java.time.Instant.ofEpochMilli(c.messages.last().timeMs + 1).toString(), c.lastReadTimestamp)
        // One with nothing new is left as it was.
        assertEquals(before, h.buffer("#d")!!.lastReadTimestamp)
    }

    @Test
    fun backToChatClearsTheOpenConversationsCounts() {
        val h = app()
        h.join("#c")
        h.look("#c")
        val key = h.vm.bufKey(h.netId, "#c")
        h.vm.goTo(AppScreen.SETTINGS)
        h.vm._state.update { st -> st.copy(buffers = st.buffers + (key to st.buffers.getValue(key).copy(unread = 3, highlights = 1))) }
        h.vm.backToChat()
        assertEquals(AppScreen.CHAT, h.vm.state.value.screen)
        assertEquals(0, h.buffer("#c")!!.unread)
        assertEquals(0, h.buffer("#c")!!.highlights)
    }

    // Networks in the drawer and the list.

    @Test
    fun collapseAllThenExpandAll() {
        val h = app()
        h.addNetwork("other", "Other", 1)
        h.vm.toggleNetworkExpanded("other")
        // Some collapsed: all are.
        h.vm.collapseOrExpandAllNetworks()
        assertEquals(h.vm.state.value.networks.map { it.id }.toSet(), h.vm._collapsedNetworkIds.value)
        h.vm.collapseOrExpandAllNetworks()
        assertEquals(emptySet<String>(), h.vm._collapsedNetworkIds.value)
    }

    @Test
    fun aNetworkMovedIsSavedInItsNewPlace() {
        val h = app()
        h.addNetwork("fav", "Fav", 50) { copy(isFavourite = true) }
        fun order() = h.vm.state.value.networks.sortedWith(compareBy({ !it.isFavourite }, { it.sortOrder }, { it.name })).map { it.id }
        val before = order()
        // Favourites first, as the drawer and the list show them.
        assertEquals("fav", before.first())
        h.vm.reorderNetworks(1, before.lastIndex)
        val after = listOf("fav") + before.drop(2) + before[1]
        h.waitFor { order() == after }
        assertEquals(after.indices.toList(), after.map { id -> h.vm.state.value.networks.first { it.id == id }.sortOrder })
        // Past the end, nothing moves.
        h.vm.reorderNetworks(0, after.size)
        h.hear(":srv NOTICE me :settled")
        val saved = h.suspending { h.repo.networksFlow.first() }
        assertEquals(after, saved.sortedBy { it.sortOrder }.map { it.id })
    }

    // The toolbar's search across the network.

    @Test
    fun searchingTheNetworkFindsLinesInEveryConversationInOrder() {
        val h = app()
        h.join("#c")
        h.join("#d")
        h.look("#c")
        h.hear(":alice!a@h PRIVMSG #c :a ripe Kiwi")
        h.hear(":bob!b@h PRIVMSG #d :kiwi season")
        h.hear(":srv NOTICE me :settled")
        h.vm.searchFromToolbar(" kiwi ", global = true)
        val f = h.vm.state.value.findOverlay!!
        assertEquals("kiwi", f.query)
        assertEquals("GLOBAL:${h.netId}", f.bufferKey)
        val ids = (h.buffer("#c")!!.messages + h.buffer("#d")!!.messages).filter { it.text.contains("kiwi", ignoreCase = true) }.sortedBy { it.timeMs }.map { it.id }
        assertEquals(ids, f.matchIds)
        assertEquals(1, f.currentIndex)
    }

    @Test
    fun searchingTheNetworkForNothingFoundSaysSo() {
        val h = app()
        h.join("#c")
        h.look("#c")
        h.vm.searchFromToolbar("mango", global = true)
        assertTrue(h.lines("#c").any { it == "*** " + ctx.getString(R.string.vm_no_matches, "mango") })
        assertNull(h.vm.state.value.findOverlay)
        // Nothing typed finds nothing across the network.
        val count = h.lines("#c").size
        h.vm.searchFromToolbar("  ", global = true)
        assertEquals(count, h.lines("#c").size)
        assertNull(h.vm.state.value.findOverlay)
    }

    // What the chat screen tells it.

    @Test
    fun theNewestLineOnScreenIsKeptForTheConversationShowingIt() {
        val h = app()
        val c = h.vm.bufKey(h.netId, "#c")
        val d = h.vm.bufKey(h.netId, "#d")
        h.vm.onViewingLatest(c, true)
        assertEquals(c, h.vm.viewingLatestKey)
        // Another conversation scrolling up says nothing of this one.
        h.vm.onViewingLatest(d, false)
        assertEquals(c, h.vm.viewingLatestKey)
        h.vm.onViewingLatest(c, false)
        assertNull(h.vm.viewingLatestKey)
    }

    @Test
    fun editingANetworkLoadsItsPasswords() {
        val h = app(profile = { copy(saslPassword = "sasl-pw", serverPassword = "server-pw") })
        h.vm.startEditNetwork(h.netId)
        h.waitFor { h.vm.state.value.screen == AppScreen.NETWORK_EDIT }
        val n = h.vm.state.value.editingNetwork!!
        assertEquals("sasl-pw", n.saslPassword)
        assertEquals("server-pw", n.serverPassword)
        h.vm.cancelEditNetwork()
        assertEquals(AppScreen.NETWORKS, h.vm.state.value.screen)
        assertNull(h.vm.state.value.editingNetwork)
    }

    @Test
    fun aChangeMadeElsewhereWhileTheNetworksAreReadIsKept() {
        val h = app()
        val stop = java.util.concurrent.atomic.AtomicBoolean(false)
        val lost = java.util.concurrent.atomic.AtomicInteger()
        // Another thread changes the state meanwhile, as a restore does when it's done.
        val other = kotlin.concurrent.thread {
            var i = 0
            while (!stop.get()) {
                i++
                h.vm._state.update { it.copy(backupMessage = "$i") }
                if ((h.vm._state.value.backupMessage?.toIntOrNull() ?: 0) < i) lost.incrementAndGet()
            }
        }
        try {
            repeat(200) { n ->
                h.suspending { h.repo.upsertNetwork(h.vm.state.value.networks.first { it.id == h.netId }.copy(realname = "r$n")) }
            }
        } finally {
            stop.set(true)
            other.join()
        }
        assertEquals(0, lost.get())
    }

    @Test
    fun finishingTheWelcomeKeepsWhatWasChosen() {
        val h = app(profile = { copy(nick = "HeidrunUser") }, registers = false)
        h.vm.completeWelcome(null, "newnick", keepEncrypted = true)
        h.waitFor { h.vm.state.value.settings.welcomeCompleted }
        // Nothing kept, so nothing to encrypt.
        assertFalse(h.vm.state.value.settings.logEncrypted)
        h.waitFor { h.vm.state.value.networks.first { it.id == h.netId }.nick == "newnick" }
        h.vm.completeWelcome(null, "newnick", keepHistory = true, keepEncrypted = true)
        h.waitFor { h.vm.state.value.settings.keepHistory }
        assertTrue(h.vm.state.value.settings.logEncrypted)
        assertFalse(h.vm.state.value.settings.loggingEnabled)
    }

    @Test
    fun oldLogsGoForTheirDaysWithLoggingOffToo() {
        val h = app()
        assertFalse(h.vm.state.value.settings.loggingEnabled)
        // Logs kept from when logging was on, with a line from long ago.
        val f = File(File(h.ctx.filesDir, "logs"), h.vm.logs.networkDirName("Test")).apply { mkdirs() }.let { File(it, "#c.txt") }
        val old = java.time.LocalDate.now().minusDays(40)
        val now = java.time.LocalDate.now()
        f.writeText("$old 10:00:00\t<a> long ago\n$now 10:00:00\t<a> today\n")
        h.vm.updateSettings { copy(retentionDays = 7) }
        // The trimmed copy is moved over the log, which on a desktop can leave a moment with no file.
        h.waitFor { runCatching { f.readLines().size == 1 }.getOrDefault(false) }
        assertEquals(listOf("today"), f.readLines().map { it.substringAfter("> ") })
    }

    @Test
    fun addingANetworkOpensTheEditorOnANewOne() {
        val h = app()
        h.vm.startAddNetwork()
        assertEquals(AppScreen.NETWORK_EDIT, h.vm.state.value.screen)
        val first = h.vm.state.value.editingNetwork!!
        assertEquals("irc.example.org", first.host)
        assertEquals(6697, first.port)
        assertTrue(first.useTls)
        assertFalse(h.vm.state.value.networks.any { it.id == first.id })
        // Each new one has an id of its own.
        h.vm.cancelEditNetwork()
        h.vm.startAddNetwork()
        assertTrue(h.vm.state.value.editingNetwork!!.id != first.id)
    }

    @Test
    fun aNicksAwayIsLookedUpOnceAWhileAndNeverYourOwn() {
        val h = app()
        h.join("#c", "alice")
        h.look("#c")
        h.vm.lookUpNickAway("alice")
        h.sent { it.startsWith("WHO alice") }
        h.vm.lookUpNickAway("alice")
        h.vm.lookUpNickAway("me")
        h.hear(":srv NOTICE me :settled")
        h.vm.refreshChannelModesForSelectedBuffer()
        h.sent { it == "MODE #c" }
        assertEquals(1, h.server.pending().count { it.startsWith("WHO alice") })
        assertFalse(h.server.pending().any { it.startsWith("WHO me") })
    }

    @Test
    fun aReadMarkerFromTheServerIsKeptAndNotSentBack() {
        val h = app(caps = "echo-message draft/read-marker")
        h.join("#c")
        val key = h.vm.bufKey(h.netId, "#c")
        h.vm.markBufferRead(key, "2026-12-05T10:00:00.000Z", fromServer = true)
        assertEquals("2026-12-05T10:00:00.000Z", h.buffer("#c")!!.lastReadTimestamp)
        // One the app gives is sent.
        h.vm.markBufferRead(key, "2026-12-05T11:00:00.000Z")
        h.sent { it == "MARKREAD #c timestamp=2026-12-05T11:00:00.000Z" }
        assertFalse(h.server.pending().any { "2026-12-05T10:00:00.000Z" in it && it.startsWith("MARKREAD") })
    }

    // A bouncer's own connection to the network coming back.

    @Test
    fun aBouncerReconnectingDoesntRunTheConnectionSetupAgain() {
        val h = app(profile = { copy(isBouncer = true, bouncerKind = BouncerKind.ZNC, autoCommandsText = "/msg bot hello") })
        h.sent { it == "PRIVMSG bot :hello" }
        h.join("#c", "alice", "bob")
        h.hear(":srv 366 me #c :End of /NAMES list.")
        h.server.send(":srv 001 me :Welcome")
        h.server.send(":srv 005 me CHANTYPES=# PREFIX=(ov)@+ :are supported")
        h.hear(":srv 376 me :End of MOTD")
        // ZNC joins again and passes the join on: the same conversation, its members as they are now.
        h.join("#c", "carol")
        h.hear(":srv 366 me #c :End of /NAMES list.")
        h.waitFor { h.vm.state.value.nicklists[h.vm.bufKey(h.netId, "#c")].orEmpty().map { it.trimStart('@', '+') }.toSet() == setOf("me", "carol") }
        assertEquals(1, h.vm.state.value.buffers.keys.count { it == h.vm.bufKey(h.netId, "#c") })
        assertEquals(1, h.server.pending().count { it == "PRIVMSG bot :hello" })
    }
}
