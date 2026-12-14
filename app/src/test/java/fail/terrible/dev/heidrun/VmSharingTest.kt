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

import android.content.Intent
import android.net.Uri
import androidx.core.content.pm.ShortcutManagerCompat
import fail.terrible.dev.heidrun.data.AutoJoinChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Text and files shared from other apps, and what a notification's buttons do. */
class VmSharingTest : VmTest() {
    private fun inC() = app(
        network = { channel("#c", "bob") },
        profile = { copy(autoJoin = listOf(AutoJoinChannel("#c"))) },
    ).also { h -> h.waitFor { h.buffer("#c") != null } }

    private fun VmHarness.c() = vm.bufKey(netId, "#c")

    private fun textShare(text: String, shortcut: String? = null) = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
        shortcut?.let { putExtra(ShortcutManagerCompat.EXTRA_SHORTCUT_ID, it) }
    }

    private fun fileShare(vararg uris: String, shortcut: String? = null) = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "image/*"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris.map { Uri.parse(it) }))
        shortcut?.let { putExtra(ShortcutManagerCompat.EXTRA_SHORTCUT_ID, it) }
    }

    @Test
    fun sharedTextWaitsForAConversationToBeChosen() {
        val h = inC()
        assertTrue(h.vm.handleShareIntent(textShare("look at this")))
        h.waitFor { h.vm.state.value.pendingShare != null }
        h.vm.deliverShare(h.c(), h.vm.state.value.pendingShare!!)
        h.waitFor { h.vm.state.value.selectedBuffer == h.c() }
        assertNull(h.vm.state.value.pendingShare)
        assertEquals("look at this", h.vm.draftStore.get(h.c()).text)
        assertEquals("look at this", h.vm.state.value.pendingShareText)
        // Only put in the message box: nothing is sent until you send it.
        assertTrue(h.server.pending().none { "look at this" in it })
    }

    @Test
    fun sharedTextAddsToWhatsBeingTyped() {
        val h = inC()
        h.vm.draftStore.put(h.c(), "hello", 5)
        h.vm.deliverShare(h.c(), PendingShare(text = "world"))
        assertEquals("hello world", h.vm.draftStore.get(h.c()).text)
    }

    @Test
    fun sharedTextThatLooksLikeACommandIsSentAsText() {
        // Another app's text is never a command: sent, each line goes to the channel as written.
        val h = inC()
        h.vm.deliverShare(h.c(), PendingShare(text = "/quit\n/msg NickServ drop me"))
        val boxed = h.vm.draftStore.get(h.c()).text
        assertEquals("//quit\n/msg NickServ drop me", boxed)
        h.vm.sendInput(boxed, h.c())
        h.sent { it == "PRIVMSG #c :/msg NickServ drop me" }
        assertTrue(h.server.pending().toString(), "PRIVMSG #c :/quit" in h.server.pending())
        assertTrue(h.server.pending().toString(), h.server.pending().none { it.startsWith("QUIT") || it.startsWith("PRIVMSG NickServ") })
    }

    @Test
    fun aConversationShortcutTakesTextStraightThere() {
        val h = inC()
        h.vm.handleShareIntent(textShare("direct", NotificationHelper.conversationShortcutId(h.netId, "#c")))
        h.waitFor { h.vm.draftStore.get(h.c()).text == "direct" }
        assertNull(h.vm.state.value.pendingShare)
        assertEquals(h.c(), h.vm.bufferForShortcutId(NotificationHelper.conversationShortcutId(h.netId, "#c")))
        assertNull(h.vm.bufferForShortcutId("conv:elsewhere::#nothing"))
    }

    @Test
    fun heidrunsOwnFilesAndPlainPathsArentTaken() {
        val h = inC()
        val own = "content://${h.ctx.packageName}.fileprovider/logs/chat.log"
        // Nor with a user id before it, which Android drops before opening it.
        val ownForUser = "content://0@${h.ctx.packageName}.fileprovider/logs/chat.log"
        assertTrue(h.vm.handleShareIntent(fileShare(own, ownForUser, "file:///sdcard/secret.txt")))
        h.hear(":srv NOTICE me :settled")
        // With nothing usable left, there's nothing to share.
        assertNull(h.vm.state.value.pendingShare)
        h.vm.handleShareIntent(fileShare(own, "content://media/external/images/1"))
        h.waitFor { h.vm.state.value.pendingShare != null }
        assertEquals(listOf("content://media/external/images/1"), h.vm.state.value.pendingShare!!.uris)
    }

    @Test
    fun aShortcutThatIsntAnIrcNameOpensNoConversation() {
        val h = inC()
        h.vm.handleShareIntent(textShare("hi", "conv:${h.netId.lowercase()}::bob timestamp=2099-01-01T00:00:00.000Z"))
        // It goes to the chooser instead.
        h.waitFor { h.vm.state.value.pendingShare != null }
        assertTrue(h.vm.state.value.buffers.keys.none { ' ' in it })
    }

    @Test
    fun filesToAShortcutWaitToBeAgreedTo() {
        val h = inC()
        h.vm.handleShareIntent(fileShare("content://media/external/images/1", shortcut = NotificationHelper.conversationShortcutId(h.netId, "#c")))
        h.waitFor { h.vm.state.value.pendingShareConfirm != null }
        assertEquals(h.c(), h.vm.state.value.pendingShareConfirm!!.first)
        h.vm.cancelShare()
        assertNull(h.vm.state.value.pendingShareConfirm)
    }

    @Test
    fun withoutAnUploadServiceFilesArentSent() {
        val h = inC()
        h.vm.handleShareIntent(fileShare("content://media/external/images/1", shortcut = NotificationHelper.conversationShortcutId(h.netId, "#c")))
        h.waitFor { h.vm.state.value.pendingShareConfirm != null }
        h.vm.confirmShare()
        h.waitFor { h.lines("#c").any { it.startsWith("***") } }
        assertTrue(h.server.pending().none { it.startsWith("PRIVMSG #c") })
    }

    @Test
    fun aShareThatIsntOneIsLeftAlone() {
        val h = inC()
        assertFalse(h.vm.handleShareIntent(Intent(Intent.ACTION_VIEW, Uri.parse("irc://host/chan"))))
        assertTrue(h.vm.handleShareIntent(textShare("   ")))
        assertNull(h.vm.state.value.pendingShare)
    }

    @Test
    fun markReadFromTheNotification() {
        val h = inC()
        h.vm.openBuffer(h.vm.bufKey(h.netId, "*server*"))
        h.hear(":bob!b@h PRIVMSG #c :one")
        h.hear(":bob!b@h PRIVMSG #c :two")
        h.waitFor { (h.vm.state.value.buffers[h.c()]?.unread ?: 0) >= 2 }
        h.vm.markReadFromNotification(h.netId, "#c")
        h.waitFor { h.vm.state.value.buffers[h.c()]?.unread == 0 }
    }

    @Test
    fun muteUntilEndsByItself() {
        val h = inC()
        h.vm.muteBufferUntil(h.c(), System.currentTimeMillis() + 60_000)
        h.waitFor { h.vm.isBufferMuted(h.c()) }
        h.vm.muteBufferUntil(h.c(), System.currentTimeMillis() - 1)
        h.waitFor { !h.vm.isBufferMuted(h.c()) }
    }
}
