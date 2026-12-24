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

import fail.terrible.dev.heidrun.data.AutoJoinChannel
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/** Saving a network's settings, where its passwords go, and deleting it with all it left behind. */
class VmNetworkSaveDeleteTest : VmTest() {
    private fun VmHarness.profile() = vm.state.value.networks.first { it.id == netId }
    /**
     * Saves the network as [edit] changes it, and waits until it's saved: its passwords are
     * left out of what's stored, so that's compared without them, and without what the app sets
     * itself.
     */
    private fun VmHarness.save(edit: fail.terrible.dev.heidrun.data.NetworkProfile.() -> fail.terrible.dev.heidrun.data.NetworkProfile) {
        val wanted = vm.state.value.networks.first { it.id == netId }.edit()
        vm.saveEditingNetwork(wanted, null, false)
        val stored = wanted.copy(saslPassword = null, serverPassword = null, proxyPassword = null)
        waitFor { vm.state.value.screen == AppScreen.NETWORKS && profile().copy(bouncerNetworkId = stored.bouncerNetworkId, hasConnected = stored.hasConnected) == stored }
    }
    private val secrets get() = { h: VmHarness -> h.repo.secretStore }

    @Test
    fun passwordsGoToTheSecretStoreNotTheProfile() {
        val h = app()
        h.save { copy(saslEnabled = true, saslMechanism = SaslMechanism.PLAIN, saslAuthcid = "me", saslPassword = " sasl-pw ", serverPassword = "server-pw") }
        assertEquals("sasl-pw", secrets(h).getSaslPassword(h.netId))
        assertEquals("server-pw", secrets(h).getServerPassword(h.netId))
        h.waitFor { h.profile().saslEnabled }
        assertNull(h.profile().saslPassword)
        assertNull(h.profile().serverPassword)
    }

    @Test
    fun turningSaslOffOrClearingAFieldForgetsThePassword() {
        val h = app()
        h.save { copy(saslEnabled = true, saslPassword = "sasl-pw", serverPassword = "server-pw") }
        h.save { copy(saslEnabled = false, saslPassword = "sasl-pw", serverPassword = "") }
        // Saved after the screen shows, so waited for.
        h.waitFor { secrets(h).getSaslPassword(h.netId) == null && secrets(h).getServerPassword(h.netId) == null }
    }

    @Test
    fun aProxyPasswordIsKeptOnlyWithAProxy() {
        val h = app()
        h.save { copy(proxyType = fail.terrible.dev.heidrun.connection.ProxyType.NONE, proxyPassword = "proxy-pw") }
        assertNull(secrets(h).getProxyPassword(h.netId))
    }

    @Test
    fun savingLiftsALoginBlockAndOpensTheNetworksList() {
        val h = app()
        h.vm.authBlockedReconnect.add(h.netId)
        h.save { copy(name = "Renamed") }
        assertFalse(h.netId in h.vm.authBlockedReconnect)
        h.waitFor { h.profile().name == "Renamed" }
        assertNull(h.vm.state.value.editingNetwork)
    }

    @Test
    fun aNetworkCantTakeAnotherNetworksNameOrBeSavedWithoutAServer() {
        val h = app()
        h.suspending { h.repo.upsertNetwork(h.profile().copy(id = "other", name = "Other")) }
        h.waitFor { h.vm.state.value.networks.any { it.id == "other" } }
        // Logs and notification channels are kept by name, so a name another has is refused, in the
        // editor, whatever its capitals.
        h.vm.saveEditingNetwork(h.profile().copy(name = "other"), null, false)
        h.waitFor { h.vm.state.value.networkEditError != null }
        assertEquals(h.ctx.getString(R.string.vm_network_name_taken, "other"), h.vm.state.value.networkEditError)
        assertEquals(AppScreen.NETWORK_EDIT, h.vm.state.value.screen)
        // So is a network with no server.
        h.vm.saveEditingNetwork(h.profile().copy(host = ""), null, false)
        h.waitFor { h.vm.state.value.networkEditError == h.ctx.getString(R.string.bouncer_net_host_required) }
        assertEquals("Test", h.profile().name)
        assertEquals("127.0.0.1", h.profile().host)
        // Saving with its own name, unchanged, is fine.
        h.save { copy(realname = "Real") }
    }

    @Test
    fun renamingOneOfTwoNetworksOfOneNameLeavesTheOthersLogs() {
        val h = app()
        // Two of one name, as could be saved before names had to differ.
        h.suspending { h.repo.upsertNetwork(h.profile().copy(id = "twin")) }
        h.waitFor { h.vm.state.value.networks.any { it.id == "twin" } }
        h.vm.logs.append("Test", "#c", "2026-01-01 00:00:00 the twin's line", null)
        h.vm.logs.flushAll()
        h.save { copy(name = "Renamed") }
        h.vm.logs.flushAll()
        assertEquals(listOf("the twin's line"), h.vm.logs.readTail("Test", "#c", 10, null).map { it.substringAfter(' ').substringAfter(' ') })
    }

    /** Lines said while a network is being renamed go in its log with those before, under the new name. */
    @Test
    fun linesSaidWhileANetworkIsRenamedStayInItsLog() {
        val h = app { copy(loggingEnabled = true) }
        h.join("#c", "bob")
        h.hear(":bob!b@h PRIVMSG #c :one")
        h.waitFor { h.logged("#c").any { it.endsWith("one") } }
        val go = h.holdLogs()
        h.hear(":bob!b@h PRIVMSG #c :two")
        h.vm.saveEditingNetwork(h.profile().copy(name = "Renamed"), null, false)
        // The new name is known, and what's said now is logged under it, before the log has moved.
        h.waitFor { h.profile().name == "Renamed" }
        h.hear(":bob!b@h PRIVMSG #c :three")
        go()
        h.waitFor { h.vm.state.value.screen == AppScreen.NETWORKS }
        h.hear(":bob!b@h PRIVMSG #c :four")
        assertEquals(listOf("one", "two", "three", "four"), h.logged("#c", "Renamed").filter { "<bob>" in it }.map { it.substringAfterLast(' ') })
        assertEquals("nothing is left under the old name", emptyList<String>(), h.logged("#c", "Test"))
        // Nothing holds the name once it has settled.
        h.waitFor { h.vm.logNames.isEmpty() }
    }

    /** [changes] made one right after another, without waiting for any to be saved; what's saved in the end. */
    private fun VmHarness.quickly(vararg changes: IrcViewModel.() -> Unit): List<fail.terrible.dev.heidrun.data.NetworkProfile> {
        val was = suspending { repo.networksFlow.first() }
        changes.forEach { vm.it() }
        // Each is saved by the time a change asked for after them is.
        shadowOf(android.os.Looper.getMainLooper()).idle()
        suspending { repo.updateSettings { it } }
        waitFor { vm.networkWritesPending.get() == 0 }
        return suspending { repo.networksFlow.first() }.also { assertEquals(was.map { it.id }.toSet(), it.map { n -> n.id }.toSet()) }
    }

    @Test
    fun twoQuickChangesToANetworkAreBothSaved() {
        val h = app()
        fun saved(vararg changes: IrcViewModel.() -> Unit) = h.quickly(*changes).first { it.id == h.netId }
        saved({ setNetworkAutoConnect(h.netId, true) }, { setNetworkShowInSidebar(h.netId, false) })
            .let { assertEquals(true to false, it.autoConnect to it.showInSidebar) }
        saved({ setNetworkShowInSidebar(h.netId, true) }, { setNetworkAutoConnect(h.netId, false) })
            .let { assertEquals(false to true, it.autoConnect to it.showInSidebar) }
        saved({ toggleFavourite(h.netId) }, { setNetworkAutoConnect(h.netId, true) })
            .let { assertEquals(true to true, it.isFavourite to it.autoConnect) }
        // On and off again: each counts, whatever the screen has caught up with.
        saved({ setNetworkShowInSidebar(h.netId, false) }, { setNetworkShowInSidebar(h.netId, true) })
            .let { assertTrue(it.showInSidebar) }
        saved({ toggleFavourite(h.netId) }, { toggleFavourite(h.netId) }).let { assertTrue(it.isFavourite) }
        saved({ setNetworkAutoConnect(h.netId, false) }, { ignoreNick(h.netId, "troll") })
            .let { assertEquals(false to listOf("troll"), it.autoConnect to it.ignoredNicks) }
        saved({ ignoreNick(h.netId, "pest") }, { setNetworkAutoConnect(h.netId, true) }, { setDccAutoAccept(h.netId, "bob", true) })
            .let { assertEquals(Triple(true, listOf("troll", "pest"), listOf("bob")), Triple(it.autoConnect, it.ignoredNicks, it.dccAutoAcceptNicks)) }
    }

    @Test
    fun movingANetworkKeepsAChangeMadeJustBefore() {
        val h = app()
        // Favourites, so they're first on the list, before those a new install has.
        h.vm.toggleFavourite(h.netId)
        for ((i, id) in listOf("b", "c").withIndex()) h.suspending { h.repo.upsertNetwork(h.profile().copy(id = id, name = id, sortOrder = i + 1, isFavourite = true)) }
        h.waitFor { h.vm.state.value.networks.count { it.isFavourite } == 3 }
        val saved = h.quickly({ setNetworkAutoConnect(h.netId, true) }, { reorderNetworks(0, 2) }, { setNetworkShowInSidebar("b", false) })
        assertEquals(listOf("b", "c", h.netId), saved.filter { it.isFavourite }.sortedBy { it.sortOrder }.map { it.id })
        assertTrue(saved.first { it.id == h.netId }.autoConnect)
        assertFalse(saved.first { it.id == "b" }.showInSidebar)
    }

    @Test
    fun theWelcomeScreensNickAndPlainTextKeepAChangeMadeJustBefore() {
        val h = app(profile = { copy(allowInsecurePlaintext = false) }, registers = false)
        h.waitFor { h.vm.state.value.plaintextWarningNetworkId == h.netId }
        h.suspending { h.repo.upsertNetwork(h.profile().copy(id = "new", nick = "HeidrunUser")) }
        h.waitFor { h.vm.state.value.networks.any { it.id == "new" } }
        val saved = h.quickly({ setNetworkAutoConnect("new", true) }, { updateAllDefaultNetworkNicks("alice") },
            { setNetworkAutoConnect(h.netId, true) }, { allowPlaintextAndConnect(h.netId) })
        saved.first { it.id == "new" }.let { assertEquals("alice" to true, it.nick to it.autoConnect) }
        saved.first { it.id == h.netId }.let { assertEquals(true to true, it.allowInsecurePlaintext to it.autoConnect) }
    }

    @Test
    fun notingThatPushCoversANetworkKeepsAChangeMadeJustBefore() {
        val h = app(profile = { copy(isBouncer = true, bouncerKind = BouncerKind.ZNC) })
        h.suspending { h.repo.upsertNetwork(h.profile().copy(id = "work", name = "Work", bouncerNetworkName = "work", zncPushMode = ZncPushMode.USER)) }
        h.waitFor { h.vm.state.value.networks.any { it.id == "work" } }
        val saved = h.quickly({ setNetworkAutoConnect("work", true) }, { checkZncPushCoverage(h.netId) }, { setNetworkShowInSidebar(h.netId, false) })
        assertTrue(saved.first { it.id == "work" }.autoConnect)
        saved.first { it.id == h.netId }.let { assertEquals(ZncPushMode.USER to false, it.zncPushMode to it.showInSidebar) }
    }

    @Test
    fun aSojuNetIdIsDroppedWhenTheProfilePointsElsewhere() {
        val h = app(profile = { copy(isBouncer = true, bouncerKind = BouncerKind.SOJU, bouncerNetworkName = "Libera", bouncerNetworkId = "7") })
        h.save { copy(name = "Same place") }
        assertEquals("7", h.profile().bouncerNetworkId)
        h.save { copy(bouncerNetworkName = "OFTC") }
        h.waitFor { h.profile().bouncerNetworkId == null }
    }

    @Test
    fun deletingLeavesNothingBehind() {
        val h = app(
            network = { channel("#c", "bob") },
            profile = { copy(autoJoin = listOf(AutoJoinChannel("#c"))) },
        )
        h.waitFor { h.buffer("#c") != null }
        val c = h.vm.bufKey(h.netId, "#c")
        h.repo.secretStore.setSaslPassword(h.netId, "sasl-pw")
        h.repo.secretStore.setServerPassword(h.netId, "server-pw")
        h.vm.setE2eBlowfishPassphrase(h.netId, "#c", "a fish key")
        h.vm.setChannelPrefs(c, h.vm.channelPrefsFor(c).copy(muted = true))
        h.vm.draftStore.put(c, "half typed", 10)

        h.vm.deleteNetwork(h.netId)
        h.waitFor { h.vm.state.value.networks.none { it.id == h.netId } }
        // Settings still save afterwards.
        h.suspending(timeoutMs = 10_000) { h.repo.updateNetworkProfile("nothing") { it } }
        h.waitFor { secrets(h).getSaslPassword(h.netId) == null && secrets(h).getServerPassword(h.netId) == null }
        assertNull(h.vm.getE2eKeyInfo(h.netId, "#c"))
        // Nor does the closing connection bring its server buffer back.
        h.waitFor { h.vm.runtimes[h.netId] == null }
        val until = System.currentTimeMillis() + 1_000
        h.waitFor { System.currentTimeMillis() > until }
        assertTrue(h.vm.state.value.buffers.keys.toString(), h.vm.state.value.buffers.keys.none { it.startsWith("${h.netId}::") })
        assertNull(h.vm.state.value.connections[h.netId])
        // The clean-up's last settings writes run on the main thread: let them finish, so the
        // settings store isn't left mid-write for the next test.
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        h.suspending { h.repo.updateNetworkProfile("nothing") { it } }
        assertEquals("", h.vm.draftStore.get(c).text)
        h.waitFor { h.vm.state.value.channelPrefs.keys.none { it.startsWith(h.netId) } }
        h.waitFor { h.vm.runtimes[h.netId] == null }
    }

    @Test
    fun autoConnectOffLeavesAConnectedNetworkWantedSoItComesBackAfterADrop() {
        val h = app(profile = { copy(autoConnect = true) })
        h.vm.setNetworkAutoConnect(h.netId, false)
        h.waitFor { !h.profile().autoConnect }
        // The switch says only whether it connects when Heidrun starts: the connection stays up,
        // and stays wanted, so Auto-reconnect brings it back after a drop
        // (VmConnectionTest.aConnectionStillComesBackWithConnectAutomaticallyTurnedOff drops it).
        assertTrue(h.netId in h.vm.desiredConnected)
        assertTrue(h.vm.state.value.connections[h.netId]?.connected == true)
    }

    /** A client certificate file from test resources, as the picker gives it. */
    private fun VmHarness.certFile(vararg names: String): android.net.Uri {
        val out = java.io.File(ctx.cacheDir, names.joinToString("+")).apply { delete() }
        for (n in names) out.appendBytes(javaClass.getResourceAsStream("/client_certs/$n")!!.readBytes())
        return android.net.Uri.fromFile(out)
    }

    @Test
    fun aCertificateThatWontImportLeavesTheOneBefore() {
        val h = app()
        val good = ClientCertDraft(ClientCertFormat.PEM_BUNDLE, h.certFile("rsa.crt", "rsa.key"))
        h.vm.saveEditingNetwork(h.profile(), good, false)
        h.waitFor { h.vm.state.value.screen == AppScreen.NETWORKS && h.profile().tlsClientCertId != null }
        val certId = h.profile().tlsClientCertId

        // Its key isn't the certificate's.
        val bad = ClientCertDraft(ClientCertFormat.CERT_AND_KEY, h.certFile("rsa.crt"), keyUri = h.certFile("ec.key"))
        h.vm.saveEditingNetwork(h.profile(), bad, false)
        h.waitFor { h.vm.state.value.networkEditError != null }
        assertTrue(h.vm.state.value.networkEditError!!, "match" in h.vm.state.value.networkEditError!!)
        assertEquals(certId, h.profile().tlsClientCertId)
        assertTrue(secrets(h).loadTlsClientCert(h.netId, certId) != null)
    }

    @Test
    fun saslOnWithItsPasswordClearedForgetsIt() {
        val h = app()
        h.save { copy(saslEnabled = true, saslPassword = "sasl-pw") }
        h.save { copy(saslEnabled = true, saslPassword = "  ") }
        h.waitFor { secrets(h).getSaslPassword(h.netId) == null }
    }

    @Test
    fun proxyAndNickServPasswordsAreKeptAndCleared() {
        val h = app()
        val socks = fail.terrible.dev.heidrun.connection.ProxyType.entries.first { it != fail.terrible.dev.heidrun.connection.ProxyType.NONE }
        h.vm.saveEditingNetwork(h.profile().copy(proxyType = socks, proxyPassword = "proxy-pw", nickServPassword = "ns-pw"), null, false)
        h.waitFor { secrets(h).getProxyPassword(h.netId) == "proxy-pw" && secrets(h).getNickServPassword(h.netId) == "ns-pw" }
        assertNull(h.profile().nickServPassword)
        h.vm.saveEditingNetwork(h.profile().copy(proxyType = socks, proxyPassword = "", nickServPassword = ""), null, false)
        h.waitFor { secrets(h).getProxyPassword(h.netId) == null && secrets(h).getNickServPassword(h.netId) == null }
    }

    @Test
    fun removingTheCertificateForgetsIt() {
        val h = app()
        val good = ClientCertDraft(ClientCertFormat.PEM_BUNDLE, h.certFile("rsa.crt", "rsa.key"))
        h.vm.saveEditingNetwork(h.profile(), good, false)
        h.waitFor { h.vm.state.value.screen == AppScreen.NETWORKS && h.profile().tlsClientCertId != null }
        val certId = h.profile().tlsClientCertId
        h.vm.saveEditingNetwork(h.profile(), null, true)
        h.waitFor { h.profile().tlsClientCertId == null && h.profile().tlsClientCertLabel == null }
        // Removed once the network is saved without it.
        h.waitFor { !java.io.File(h.ctx.filesDir, "client_certs/$certId.bin").exists() }
        assertNull(secrets(h).loadTlsClientCert(h.netId, certId))
    }

    @Test
    fun deletingTheNetworkTakesItsCertificateFile() {
        val h = app()
        val good = ClientCertDraft(ClientCertFormat.PEM_BUNDLE, h.certFile("rsa.crt", "rsa.key"))
        h.vm.saveEditingNetwork(h.profile(), good, false)
        h.waitFor { h.vm.state.value.screen == AppScreen.NETWORKS && h.profile().tlsClientCertId != null }
        val file = java.io.File(h.ctx.filesDir, "client_certs/${h.profile().tlsClientCertId}.bin")
        assertTrue(file.exists())

        h.vm.deleteNetwork(h.netId)
        h.waitFor { h.vm.state.value.networks.none { it.id == h.netId } }
        h.waitFor { !file.exists() }
        // As above: the clean-up's last writes finish before the next test.
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        h.suspending { h.repo.updateNetworkProfile("nothing") { it } }
    }

    @Test
    fun deletingTheNetworkYouAreOnLeavesIt() {
        val h = app()
        h.look("*server*")
        h.waitFor { h.vm.state.value.activeNetworkId == h.netId }
        // Opening it saves it as the network used last, read back once and taken over: read
        // after the delete, it would bring this one back, as no one could delete it so soon.
        h.waitFor { h.vm.lastNetworkRead }
        h.vm.deleteNetwork(h.netId)
        h.waitFor { h.vm.state.value.networks.none { it.id == h.netId } }
        assertTrue(h.vm.state.value.activeNetworkId != h.netId)
        assertFalse(h.vm.state.value.selectedBuffer.startsWith("${h.netId}::"))
        h.waitFor { h.vm.runtimes[h.netId] == null }
    }

    @Test
    fun aNetworkPickedBeforeTheOneUsedLastIsReadStaysPicked() {
        val h = app()
        val base = h.vm.state.value.networks.single { it.id == h.netId }
        h.suspending { h.repo.upsertNetwork(base.copy(id = "other", name = "Other", autoConnect = false)) }
        h.waitFor { h.vm.state.value.networks.any { it.id == "other" } }
        // As when Heidrun is opened from a notification: a network is picked, then the one used
        // last is read in, from before the pick.
        h.vm.lastNetworkRead = false
        h.vm.setActiveNetwork("other")
        h.vm.lastNetworkReadIn(h.netId)
        assertEquals("other", h.vm.state.value.activeNetworkId)
    }

    @Test
    fun theNickChosenAtWelcomeReplacesOnlyTheDefault() {
        val h = app(profile = { copy(nick = "HeidrunUser", altNick = "HeidrunUser", username = "heidrun") })
        h.vm.updateAllDefaultNetworkNicks("Alex")
        h.waitFor { h.profile().nick == "Alex" }
        assertEquals("Alex_", h.profile().altNick)
        assertEquals("alex", h.profile().username)

        val mine = app(profile = { copy(nick = "chosen") })
        mine.vm.updateAllDefaultNetworkNicks("Alex")
        mine.hear(":srv NOTICE me :settled")
        assertEquals("chosen", mine.profile().nick)
    }
}
