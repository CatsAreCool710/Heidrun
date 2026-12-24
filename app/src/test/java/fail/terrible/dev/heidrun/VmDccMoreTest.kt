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

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import java.io.BufferedReader
import java.io.DataInputStream
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * DCC as it goes both ways: a file fetched from someone who offers it, chats they offer and
 * chats offered to them by passive DCC, what's refused, and looking after the transfers list.
 */
class VmDccMoreTest : VmTest() {
    private val open = mutableListOf<java.io.Closeable>()
    @After fun hangUp() { open.forEach { runCatching { it.close() } } }

    private fun dcc(mode: DccSendMode = DccSendMode.ACTIVE, enabled: Boolean = true) = app(settings = {
        copy(dccEnabled = enabled, dccSendMode = mode, dccIncomingPortMin = 42_400, dccIncomingPortMax = 42_500)
    })

    /**
     * One of this machine's private IPv4 addresses. A peer is never reached on loopback, so one
     * that's dialled listens here; null where there's none.
     */
    private fun lan(): Inet4Address? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { it.isSiteLocalAddress && runCatching { ServerSocket(0, 1, it).close() }.isSuccess }
    }.getOrNull()

    private fun Inet4Address.asLong() = address.fold(0L) { n, b -> (n shl 8) or (b.toLong() and 0xff) }

    private fun listenOn(addr: Inet4Address) = ServerSocket(0, 1, addr).also { it.soTimeout = 10_000; open += it }

    private fun VmHarness.ctcp(from: String, body: String) = hear(":$from!u@host PRIVMSG me :\u0001$body\u0001")

    private fun VmHarness.incoming(offer: DccOffer) =
        vm.state.value.dccTransfers.filterIsInstance<DccTransferState.Incoming>().single { it.offer == offer }

    private fun VmHarness.chatKey(nick: String) = vm.bufKey(netId, "DCCCHAT:$nick")
    private fun VmHarness.chatting(nick: String) = vm.dccChatSessions.containsKey(chatKey(nick))
    private fun VmHarness.chatSays(nick: String, text: String) = lines("DCCCHAT:$nick").any { text in it }

    private fun Socket.say(line: String) { getOutputStream().write("$line\r\n".toByteArray()); getOutputStream().flush() }

    @Test
    fun anOfferedFileIsFetchedFromTheSender() {
        val addr = lan()
        assumeTrue("no private IPv4 address to listen on", addr != null)
        val data = ByteArray(5_000) { (it * 3).toByte() }
        val ss = listenOn(addr!!)
        val h = dcc()
        h.ctcp("bob", "DCC SEND song.bin ${addr.asLong()} ${ss.localPort} ${data.size}")
        val offer = h.vm.state.value.dccOffers.single()
        assertFalse(offer.isPassive)
        h.vm.acceptDcc(offer)
        thread(isDaemon = true) {
            runCatching {
                ss.accept().use { s ->
                    s.getOutputStream().write(data)
                    s.getOutputStream().flush()
                    val acks = DataInputStream(s.getInputStream())
                    while ((acks.readInt().toLong() and 0xffffffffL) < data.size) Unit
                }
            }
        }
        h.waitFor { h.incoming(offer).let { it.done || it.error != null } }
        val t = h.incoming(offer)
        assertNull(t.error)
        assertEquals(data.size.toLong(), t.received)
        assertNotNull(t.savedPath)
        assertTrue(h.vm.state.value.dccOffers.isEmpty())
    }

    @Test
    fun aFileIsNeverFetchedFromLoopbackOrAnUnusableAddress() {
        val h = dcc()
        for ((from, ip, word) in listOf(
            Triple("bob", "2130706433", "loopback"),
            Triple("carol", "3758096385", "multicast"),
        )) {
            h.ctcp(from, "DCC SEND $word.bin $ip 5000 10")
            val offer = h.vm.state.value.dccOffers.single { it.from == from }
            h.vm.acceptDcc(offer)
            h.waitFor { h.incoming(offer).error != null }
            assertTrue(h.incoming(offer).error!!, word in h.incoming(offer).error!!)
            assertFalse(h.incoming(offer).done)
        }
    }

    @Test
    fun bobsPassiveChatIsAnsweredWithWhereToConnect() {
        val h = dcc()
        h.ctcp("bob", "DCC CHAT chat 2130706433 0 55")
        val offer = h.vm.state.value.dccChatOffers.single()
        assertTrue(offer.isPassive)
        h.vm.acceptDccChat(offer)
        val reply = h.sent { it.startsWith("PRIVMSG bob :\u0001DCC CHAT chat ") }
        val f = reply.trimEnd('\u0001').split(' ')
        assertEquals("55", f.last())
        val bob = Socket("127.0.0.1", f[f.size - 2].toInt()).also { open += it }
        h.waitFor { h.chatting("bob") }
        bob.say("hello by passive")
        h.waitFor { h.chatSays("bob", "hello by passive") }
        assertTrue(h.vm.state.value.dccChatOffers.isEmpty())
    }

    @Test
    fun bobsChatIsConnectedTo() {
        val addr = lan()
        assumeTrue("no private IPv4 address to listen on", addr != null)
        val ss = listenOn(addr!!)
        val h = dcc()
        h.ctcp("bob", "DCC CHAT chat ${addr.asLong()} ${ss.localPort}")
        h.vm.acceptDccChat(h.vm.state.value.dccChatOffers.single())
        // Taken off the main thread, which the app connects from.
        var bob: Socket? = null
        thread(isDaemon = true) { bob = ss.accept().also { open += it } }
        h.waitFor { h.chatting("bob") && bob != null }
        h.vm.sendDccChatLine(h.chatKey("bob"), "hi bob", isAction = false)
        assertEquals("hi bob", BufferedReader(InputStreamReader(bob!!.getInputStream())).readLine())
    }

    @Test
    fun aChatOnLoopbackIsntConnectedTo() {
        val h = dcc()
        h.ctcp("bob", "DCC CHAT chat 2130706433 5000")
        h.vm.acceptDccChat(h.vm.state.value.dccChatOffers.single())
        h.waitFor { h.chatSays("bob", "DCC CHAT connect failed") }
        assertTrue(h.lines("DCCCHAT:bob").toString(), h.chatSays("bob", "loopback"))
        assertFalse(h.chatting("bob"))
    }

    @Test
    fun aPassiveChatWeOfferIsConnectedWhenBobAnswers() {
        val addr = lan()
        assumeTrue("no private IPv4 address to listen on", addr != null)
        val h = dcc(DccSendMode.PASSIVE)
        h.vm.startDccChatFlow("bob", secure = false, netIdArg = h.netId)
        val offer = h.sent { it.startsWith("PRIVMSG bob :\u0001DCC CHAT chat ") }.trimEnd('\u0001').split(' ')
        assertEquals("0", offer[offer.size - 2])
        val token = offer.last()

        // Someone else with the token is an offer of their own, not the answer.
        h.ctcp("carol", "DCC CHAT chat 2130706433 5000 $token")
        assertEquals(listOf("carol"), h.vm.state.value.dccChatOffers.map { it.from })

        val ss = listenOn(addr!!)
        var bob: Socket? = null
        thread(isDaemon = true) { bob = ss.accept().also { open += it } }
        h.ctcp("bob", "DCC CHAT chat ${addr.asLong()} ${ss.localPort} $token")
        h.waitFor { h.chatting("bob") && bob != null }
        bob!!.say("answered")
        h.waitFor { h.chatSays("bob", "answered") }
        assertEquals(listOf("carol"), h.vm.state.value.dccChatOffers.map { it.from })
    }

    @Test
    fun aPassiveChatAnsweredFromLoopbackIsntConnectedTo() {
        val h = dcc(DccSendMode.PASSIVE)
        h.vm.startDccChatFlow("bob", secure = false, netIdArg = h.netId)
        val token = h.sent { it.startsWith("PRIVMSG bob :\u0001DCC CHAT chat ") }.trimEnd('\u0001').split(' ').last()
        h.ctcp("bob", "DCC CHAT chat 2130706433 5000 $token")
        h.waitFor { h.chatSays("bob", "DCC CHAT offer failed") }
        assertTrue(h.chatSays("bob", "loopback"))
        assertFalse(h.chatting("bob"))
    }

    @Test
    fun aFinishedTransferCanBeClearedButNotOneGoingOn() {
        val h = dcc()
        h.ctcp("bob", "DCC SEND failed.bin 2130706433 5000 10")
        val failed = h.vm.state.value.dccOffers.single()
        h.vm.acceptDcc(failed)
        h.waitFor { h.incoming(failed).error != null }
        h.ctcp("carol", "DCC SEND waiting.bin 2130706433 0 10 9")
        val waiting = h.vm.state.value.dccOffers.single()
        h.vm.acceptDcc(waiting)
        h.sent { it.startsWith("PRIVMSG carol :\u0001DCC SEND waiting.bin ") }

        h.vm.clearDccTransfer(h.incoming(waiting))
        h.vm.clearDccTransfer(h.incoming(failed))
        assertEquals(listOf("waiting.bin"),
            h.vm.state.value.dccTransfers.filterIsInstance<DccTransferState.Incoming>().map { it.offer.filename })
        h.vm.cancelIncomingDcc(waiting)
    }

    @Test
    fun anOfferIsDeclinedFromItsNotification() {
        val h = dcc()
        h.ctcp("bob", "DCC SEND notes.txt 2130706433 5000 10")
        h.vm.declineDccFromNotification(h.netId, "BOB", "other.txt")
        assertEquals(1, h.vm.state.value.dccOffers.size)
        h.vm.declineDccFromNotification(h.netId, "BOB", "notes.txt")
        assertTrue(h.vm.state.value.dccOffers.isEmpty())
        h.waitFor { h.lines("*server*").any { "Rejected DCC offer: notes.txt" in it } }
    }

    @Test
    fun choosingAFileToSend() {
        val h = dcc()
        h.vm.requestDccSendPick("@bob", h.netId, confirm = true)
        val pick = h.vm.dccSendPick.value!!
        assertEquals("bob", pick.nick)
        assertEquals(h.vm.state.value.networks.first { it.id == h.netId }.name, pick.networkName)
        assertTrue(pick.confirm)
        h.vm.dccSendPickLaunched("another")
        assertFalse(h.vm.dccSendPick.value!!.launched)
        h.vm.dccSendPickLaunched(pick.id)
        assertTrue(h.vm.dccSendPick.value!!.launched)

        // Declined: nothing is sent.
        h.vm.dccSendPickResult(null)
        assertNull(h.vm.dccSendPick.value)
        // No picker: it says so.
        h.vm.requestDccSendPick("bob", h.netId)
        h.vm.dccSendPickUnavailable()
        assertNull(h.vm.dccSendPick.value)
        h.waitFor { h.lines("*server*").any { "No file picker" in it } }
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.server.pending().none { "DCC SEND" in it })
    }

    @Test
    fun withDccOffNoFileIsAskedFor() {
        val h = dcc(enabled = false)
        h.vm.requestDccSendPick("bob", h.netId)
        assertNull(h.vm.dccSendPick.value)
        h.waitFor { h.lines("*server*").any { "DCC is disabled" in it } }
    }

    @Test
    fun aSendCanBeCancelledWhileItWaits() {
        val h = dcc()
        val file = java.io.File.createTempFile("send", ".txt").apply { writeText("hello bob"); deleteOnExit() }
        h.vm.sendDccFile(android.net.Uri.fromFile(file), "bob", h.netId)
        val offer = h.sent { it.startsWith("PRIVMSG bob :\u0001DCC SEND ") }
        val name = offer.substringAfter("DCC SEND ").substringBefore(' ')
        val out = { h.vm.state.value.dccTransfers.filterIsInstance<DccTransferState.Outgoing>().single() }
        h.waitFor { out().filename == name }
        h.vm.cancelOutgoingDcc(out())
        h.waitFor { out().error != null }
        assertEquals(h.ctx.getString(R.string.dcc_cancelled), out().error)
        h.waitFor { h.lines("*server*").any { "DCC send cancelled" in it } }
        h.vm.clearDccTransfer(out())
        assertTrue(h.vm.state.value.dccTransfers.isEmpty())
    }

    private val hello by lazy { java.io.File.createTempFile("send", ".txt").apply { writeText("hello bob"); deleteOnExit() } }

    /** The file offered to bob, once a resume of it can be asked for. */
    private fun VmHarness.offerHello(): DccTransferState.Outgoing {
        vm.sendDccFile(android.net.Uri.fromFile(hello), "bob", netId)
        waitFor { vm.liveOutgoingSends.isNotEmpty() }
        return vm.state.value.dccTransfers.filterIsInstance<DccTransferState.Outgoing>().last()
    }

    private fun aCancelledSendCantBeResumed(mode: DccSendMode) {
        val h = dcc(mode)
        fun cancel(t: DccTransferState.Outgoing) {
            h.vm.cancelOutgoingDcc(t)
            h.waitFor { h.vm.state.value.dccTransfers.any { it is DccTransferState.Outgoing && it.id == t.id && it.error != null } }
        }
        cancel(h.offerHello())
        assertEquals(emptyMap<String, IrcViewModel.LiveOutgoingSend>(), h.vm.liveOutgoingSends.toMap())

        // One that a newer send of the same file has taken the place of leaves that one there.
        val older = h.offerHello()
        val (key, live) = h.vm.liveOutgoingSends.entries.single()
        val newer = live.copy(port = 1, token = 2, resumeRequest = kotlinx.coroutines.CompletableDeferred())
        h.vm.liveOutgoingSends[key] = newer
        cancel(older)
        assertEquals(mapOf(key to newer), h.vm.liveOutgoingSends.toMap())
    }

    @Test
    fun aCancelledActiveSendCantBeResumed() = aCancelledSendCantBeResumed(DccSendMode.ACTIVE)

    @Test
    fun aCancelledPassiveSendCantBeResumed() = aCancelledSendCantBeResumed(DccSendMode.PASSIVE)

    private fun aPassiveOfferNobodyAnswersTimesOut(mode: DccSendMode) {
        val h = dcc(mode)
        val sending = h.offerHello()
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(125))
        val out = { h.vm.state.value.dccTransfers.filterIsInstance<DccTransferState.Outgoing>().single { it.id == sending.id } }
        h.waitFor { out().done }
        // A failure, said as one, not a send you cancelled.
        val timedOut = h.ctx.getString(R.string.vm_dcc_timeout, "bob")
        assertEquals(timedOut, out().error)
        h.waitFor { h.lines("*server*").any { timedOut in it } }
        assertTrue(h.lines("*server*").none { "DCC send cancelled" in it })
    }

    @Test
    fun aPassiveOfferNobodyAnswersTimesOut() = aPassiveOfferNobodyAnswersTimesOut(DccSendMode.PASSIVE)

    @Test
    fun anAutomaticOfferNobodyAnswersTimesOut() = aPassiveOfferNobodyAnswersTimesOut(DccSendMode.AUTO)

    @Test
    fun aPinnedCertificateCanBeForgotten() {
        val h = dcc()
        h.vm.dccPins().set(dccPeer(h.netId, "Bob"), "ab:cd")
        assertEquals("ab:cd", h.vm.dccPins().get(dccPeer(h.netId, "BOB")))
        assertTrue(h.vm.forgetDccPin(h.netId, "bob"))
        assertNull(h.vm.dccPins().get(dccPeer(h.netId, "bob")))
        assertFalse(h.vm.forgetDccPin(h.netId, "bob"))
    }

    @Test
    fun theLocalNetworkAnswerGoesOnOrSaysWhy() {
        val h = dcc()
        val done = mutableListOf<String>()
        h.vm.askDccLanPermission(then = { done += "accepted" }, denied = { done += "refused" })
        assertTrue(h.vm.state.value.dccLanPermissionAsk)
        h.vm.onDccLanPermissionResult(true)
        assertFalse(h.vm.state.value.dccLanPermissionAsk)
        h.vm.askDccLanPermission(then = { done += "accepted" }, denied = { done += "refused" })
        h.vm.onDccLanPermissionResult(false)
        // A second answer, with nothing asked, does nothing.
        h.vm.onDccLanPermissionResult(true)
        assertEquals(listOf("accepted", "refused"), done)
    }
}
