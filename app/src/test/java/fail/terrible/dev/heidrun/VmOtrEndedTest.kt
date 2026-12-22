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

import fail.terrible.dev.heidrun.crypto.OtrBridge
import fail.terrible.dev.heidrun.crypto.OtrBridge.State
import fail.terrible.dev.heidrun.crypto.OtrAnswer
import fail.terrible.dev.heidrun.crypto.OtrKeyStore
import fail.terrible.dev.heidrun.data.AutoJoinChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator

/**
 * Once bob ends an Off-the-Record conversation, nothing typed to him goes out, and none of it is
 * shown as if it had: a message, an action, or a line a command writes for you.
 */
class VmOtrEndedTest : VmTest() {
    private class Keys : OtrKeyStore {
        private val kp = KeyPairGenerator.getInstance("DSA").apply { initialize(1024) }.generateKeyPair()
        override fun keyPair() = kp
        override fun isTrusted(networkId: String, nick: String, fingerprint: String) = false
        override fun setTrusted(networkId: String, nick: String, fingerprint: String, trusted: Boolean) {}
        override fun knows(networkId: String, nick: String) = false
    }

    /** In a private conversation with bob, who has started OTR with us and then ended it. */
    private fun endedByBob(caps: String = "echo-message", sounds: Boolean = false, end: Boolean = true): VmHarness {
        val h = app(
            caps = caps,
            network = { channel("#c", "bob") },
            // Its sounds each play, however soon one comes after the other.
            soundGate = SoundGateSettings(soundGapMs = 0),
            // Unpaced, as the key exchange's long lines would otherwise wait their turn for seconds.
            profile = { copy(autoJoin = listOf(AutoJoinChannel("#c")), sendPace = SendPace.OFF) },
            settings = {
                copy(sysinfoEnabled = true, sysinfoParts = setOf("app"))
                    .let { if (sounds) it.copy(appSoundsEnabled = true, appSoundsOff = emptySet()) else it }
            },
        )
        h.waitFor { h.buffer("#c") != null }
        h.hear(":bob!b@h PRIVMSG me :hi")
        h.waitFor { h.buffer("bob") != null }

        // Bob's side, his lines passed to the app as the server would and the app's to him.
        val toApp = ArrayDeque<String>()
        val bob = OtrBridge("theirs", Keys(), answer = { OtrAnswer.AUTO }, events = {}) { _, line -> toApp += line }
        var relayed = 0
        fun pump(until: () -> Boolean) = h.waitFor {
            val fromApp = h.server.pending().filter { it.startsWith("PRIVMSG bob :") }
            fromApp.drop(relayed).forEach { bob.receive("me", it.substringAfter(" :")) }
            relayed = fromApp.size
            while (toApp.isNotEmpty()) h.server.send(":bob!b@h PRIVMSG me :${toApp.removeFirst()}")
            until()
        }
        h.type("/otr init")
        pump { h.vm.otrState(h.netId, "bob") == State.ENCRYPTED && bob.state("me") == State.ENCRYPTED }
        if (!end) return h
        bob.end("me")
        pump { h.vm.otrState(h.netId, "bob") == State.FINISHED }
        // Its note is written just after, and mustn't be counted as what a test's typing added.
        h.waitFor { h.lines("bob").any { "bob ended the Off-the-Record" in it } }
        return h
    }

    private fun VmHarness.type(line: String) = vm.sendInput(line, vm.bufKey(netId, "bob"))

    /** What typing [line] adds to the conversation, once its note is there. */
    private fun VmHarness.typed(line: String): List<String> {
        val before = lines("bob").size
        val toBob = { server.pending().count { it.startsWith("PRIVMSG bob ") } }
        val sentBefore = toBob()
        type(line)
        waitFor { lines("bob").drop(before).any { it.startsWith("*** Not sent:") } }
        hear(":srv NOTICE me :settled")
        assertEquals(line, sentBefore, toBob())
        return lines("bob").drop(before).filterNot { "settled" in it || it.startsWith("sync-") }
    }

    @Test
    fun startingAndEndingSoundAsEncryptionOnAndOff() {
        val h = endedByBob(sounds = true)
        assertTrue(h.played(AppSound.ENCRYPTED))
        h.waitFor { h.played(AppSound.UNENCRYPTED) }
    }

    @Test
    fun aMessageIsntSent() {
        val h = endedByBob()
        assertEquals(1, h.typed("hello").size)
    }

    @Test
    fun anActionIsntShownAsSent() {
        val h = endedByBob()
        val added = h.typed("/me waves")
        assertTrue(added.toString(), added.none { "waves" in it })
        assertEquals(1, added.size)
    }

    @Test
    fun aSaidLineIsntShownAsSent() {
        val h = endedByBob()
        assertEquals(1, h.typed("/say /plain words").size)
    }

    @Test
    fun aMsgIsntShownAsSent() {
        val h = endedByBob()
        assertEquals(1, h.typed("/msg bob words").size)
    }

    @Test
    fun systemInfoIsntShownAsSent() {
        val h = endedByBob()
        assertEquals(1, h.typed("/sysinfo").size)
    }

    @Test
    fun aTableFlipIsntShownAsSent() {
        val h = endedByBob()
        assertEquals(1, h.typed("/flip").size)
    }

    @Test
    fun aScriptsMessageIsntShownAsSent() {
        // Without echo-message, where a script's line is shown as it's sent.
        val h = endedByBob(caps = "")
        val before = h.lines("bob").size
        val toBob = { h.server.pending().count { it.startsWith("PRIVMSG bob ") } }
        val sentBefore = toBob()
        h.vm.scriptSendMessage(h.netId, "bob", "from a script")
        h.waitFor { h.lines("bob").drop(before).any { it.startsWith("*** Not sent:") } }
        h.hear(":srv NOTICE me :settled")
        assertEquals(sentBefore, toBob())
        assertTrue(h.lines("bob").drop(before).toString(), h.lines("bob").none { "from a script" in it })
    }

    /** Typing /notice to bob: OTR carries no notice, so nothing goes, and it says so here. */
    private fun VmHarness.noticeRefused() {
        look("bob")
        type("/notice bob the secret")
        val refused = ctx.getString(R.string.core_notice_not_encrypted, "bob")
        waitFor { lines("bob").any { refused in it } }
        hear(":srv NOTICE me :settled")
        assertTrue(server.pending().toString(), server.pending().none { it.startsWith("NOTICE bob") })
        assertTrue(lines("bob").toString(), lines("bob").none { ">bob< the secret" in it })
    }

    @Test
    fun aNoticeIsntSentPlainDuringOffTheRecord() = endedByBob(end = false).noticeRefused()

    @Test
    fun aNoticeIsntSentOnceEnded() = endedByBob().noticeRefused()

    @Test
    fun aNickChangeThatEndsOffTheRecordIsSaid() {
        val h = endedByBob(end = false)
        h.hear(":bob!b@h NICK robert")
        h.waitFor { h.buffer("robert") != null }
        // The conversation was with bob's nick, and can't follow him: what's typed next would go plain.
        val said = h.ctx.getString(R.string.vm_nick_change_encryption_off, "bob", "robert")
        h.waitFor { h.lines("robert").any { said in it } }
    }

    @Test
    fun aReplyIsntShownAsSent() {
        // Reply on one of bob's messages, or from a notification, once he's ended it.
        val h = endedByBob()
        val before = h.lines("bob").size
        val toBob = { h.server.pending().count { it.startsWith("PRIVMSG bob ") } }
        val sentBefore = toBob()
        h.vm.sendToBuffer(h.netId, "bob", "still there?", from = "bob", originalText = "hi")
        h.hear(":srv NOTICE me :settled")
        assertTrue(h.lines("bob").drop(before).toString(), h.lines("bob").none { "still there?" in it })
        h.waitFor { h.lines("bob").drop(before).any { it.startsWith("*** Not sent:") } }
        assertEquals(sentBefore, toBob())
    }

    @Test
    fun aReplyFromANotificationIsntShownThereAsSent() {
        val h = endedByBob()
        // The receiver finds the app's view model through HeidrunApp.
        HeidrunApp::class.java.getDeclaredField("ircViewModelDelegate").apply { isAccessible = true }
            .set(h.ctx as HeidrunApp, lazyOf(h.vm))
        val before = h.lines("bob").size
        h.background()
        h.hear(":bob!b@h PRIVMSG me :are you there")
        val nm = h.ctx.getSystemService(android.app.NotificationManager::class.java)
        val tag = NotificationHelper.notifTagFor(h.netId, "bob")
        fun conversation() = nm.activeNotifications
            .firstOrNull { it.tag == tag && it.id == NotificationHelper.NOTIF_ID_CONVERSATION }?.notification
        h.waitFor { conversation() != null }
        val action = conversation()!!.actions.first { it.title.toString() == h.ctx.getString(R.string.notif_reply) }
        val intent = android.content.Intent(org.robolectric.Shadows.shadowOf(action.actionIntent).savedIntent)
        androidx.core.app.RemoteInput.addResultsToIntent(
            arrayOf(androidx.core.app.RemoteInput.Builder(NotificationHelper.EXTRA_REPLY_TEXT).build()), intent,
            android.os.Bundle().apply { putCharSequence(NotificationHelper.EXTRA_REPLY_TEXT, "still there?") },
        )
        NotificationReplyReceiver().onReceive(h.ctx, intent)
        h.waitFor { h.lines("bob").drop(before).any { it.startsWith("*** Not sent:") } }
        h.hear(":srv NOTICE me :settled")
        // Not shown as yours in the notification, which says it wasn't sent.
        assertTrue(h.notifications().toString(), h.notifications().none { "still there?" in it })
        assertTrue(h.notifications().toString(), h.notifications().any { h.ctx.getString(R.string.vm_otr_not_sent, "bob") in it })
        // It waits in the conversation's message box.
        assertEquals("still there?", h.vm.draftStore.get(h.vm.bufKey(h.netId, "bob")).text)
    }
}
