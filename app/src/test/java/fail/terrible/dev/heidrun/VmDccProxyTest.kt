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

import fail.terrible.dev.heidrun.connection.ProxyType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * DCC on a network that goes through a proxy: nothing is connected to on the proxy's own
 * network, however the other side gives its address, while a public one is reached through it.
 */
class VmDccProxyTest : VmTest() {
    /** A SOCKS5 proxy that notes where each connection was asked to go, then refuses it. */
    private class RecordingProxy {
        private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
        val port get() = server.localPort
        /** Each connection asked for, as "address:port". */
        val asked = CopyOnWriteArrayList<String>()

        init {
            thread(isDaemon = true) {
                while (!server.isClosed) {
                    val s = runCatching { server.accept() }.getOrNull() ?: break
                    thread(isDaemon = true) {
                        runCatching {
                            s.use {
                                val inp = DataInputStream(s.getInputStream())
                                val out = s.getOutputStream()
                                // Greeting: version, the methods offered; no authentication.
                                inp.readUnsignedByte(); repeat(inp.readUnsignedByte()) { inp.readUnsignedByte() }
                                out.write(byteArrayOf(5, 0))
                                // CONNECT: version, command, reserved, address type, address, port.
                                inp.readUnsignedByte(); inp.readUnsignedByte(); inp.readUnsignedByte()
                                val host = when (inp.readUnsignedByte()) {
                                    1 -> ByteArray(4).also { inp.readFully(it) }.let { InetAddress.getByAddress(it).hostAddress }
                                    4 -> ByteArray(16).also { inp.readFully(it) }.let { InetAddress.getByAddress(it).hostAddress }
                                    else -> String(ByteArray(inp.readUnsignedByte()).also { inp.readFully(it) })
                                }
                                asked += "$host:${inp.readUnsignedShort()}"
                                // Refused: connection not allowed by ruleset.
                                out.write(byteArrayOf(5, 2, 0, 1, 0, 0, 0, 0, 0, 0))
                                out.flush()
                            }
                        }
                    }
                }
            }
        }

        fun close() = runCatching { server.close() }
    }

    private val proxy = RecordingProxy()
    @After fun closeProxy() { proxy.close() }

    /** Connected, then put behind the proxy, as DCC reads it for each transfer. */
    private fun proxied(): VmHarness {
        val h = app(settings = { copy(dccEnabled = true, dccIncomingPortMin = 41_900, dccIncomingPortMax = 41_950) })
        h.suspending {
            h.repo.updateNetworkProfile(h.netId) { it.copy(proxyType = ProxyType.SOCKS5, proxyHost = "127.0.0.1", proxyPort = proxy.port) }
        }
        h.waitFor { h.vm.isProxiedNetwork(h.netId) }
        return h
    }

    private fun VmHarness.outgoing(name: String) =
        vm.state.value.dccTransfers.filterIsInstance<DccTransferState.Outgoing>().singleOrNull { it.filename == name }

    /** Sends [name] to bob, who answers the passive offer from [address]; the transfer as it ends. */
    private fun VmHarness.sendToBobAt(address: String, name: String = "report.txt"): DccTransferState.Outgoing {
        val f = File(ctx.cacheDir, name).apply { writeText("hello") }
        vm.sendDccFile(android.net.Uri.fromFile(f), "bob", netId)
        // Through a proxy it's passive, and doesn't give our address.
        val offer = sent { it.startsWith("PRIVMSG bob :\u0001DCC SEND $name ") }
        val fields = offer.trimEnd('\u0001').split(' ')
        assertEquals("0", fields[fields.size - 4])
        val token = fields.last()
        hear(":bob!b@host PRIVMSG me :\u0001DCC SEND $name $address 5000 5 $token\u0001")
        waitFor { outgoing(name)?.done == true }
        return outgoing(name)!!
    }

    @Test
    fun aSendIsntConnectedToAnAddressOnTheProxysNetwork() {
        val h = proxied()
        for ((i, address) in listOf("192.168.1.5", "3232235781", "::ffff:192.168.1.5", "fd00::5").withIndex()) {
            val t = h.sendToBobAt(address, "report$i.txt")
            assertNotNull(address, t.error)
            assertTrue("$address was asked of the proxy: ${proxy.asked}", proxy.asked.isEmpty())
        }
    }

    @Test
    fun aSendToAPublicAddressGoesThroughTheProxy() {
        val h = proxied()
        val t = h.sendToBobAt("93.184.215.14")
        // The proxy refuses it here, but it was asked.
        assertNotNull(t.error)
        assertEquals(listOf("93.184.215.14:5000"), proxy.asked)
    }

    @Test
    fun anOfferFromAnAddressOnTheProxysNetworkIsRefused() {
        val h = proxied()
        h.hear(":bob!b@host PRIVMSG me :\u0001DCC SEND notes.txt ::ffff:192.168.1.5 5000 10\u0001")
        h.vm.acceptDcc(h.vm.state.value.dccOffers.single())
        h.waitFor { h.lines("*server*").any { "192.168.1.5" in it && "bob" in it && "proxy" in it } }
        assertTrue(proxy.asked.isEmpty())
    }

    @Test
    fun aChatOfferFromAnAddressOnTheProxysNetworkIsRefused() {
        val h = proxied()
        h.hear(":bob!b@host PRIVMSG me :\u0001DCC CHAT chat 3232235781 5000\u0001")
        h.vm.acceptDccChat(h.vm.state.value.dccChatOffers.single())
        h.waitFor { h.vm.state.value.buffers.values.flatMap { it.messages }.any { "192.168.1.5" in it.text && "proxy" in it.text } }
        assertTrue(proxy.asked.isEmpty())
    }
}
