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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.Socket
import kotlin.concurrent.thread
import org.robolectric.Shadows.shadowOf

/**
 * A file offered by passive DCC, accepted and received through the app: it answers with the port
 * it listens on, takes the file when the sender connects, and says whether it came.
 */
class VmDccTransferTest : VmTest() {
    private fun dcc() = app(settings = { copy(dccEnabled = true, dccIncomingPortMin = 41_700, dccIncomingPortMax = 41_800,
        appSoundsEnabled = true, appSoundsOff = emptySet()) })

    /** bob offering [file] of [size] bytes by passive DCC, token 77, and it accepted. */
    private fun VmHarness.acceptPassive(file: String, size: Long): DccOffer {
        hear(":bob!b@host PRIVMSG me :\u0001DCC SEND $file 2130706433 0 $size 77\u0001")
        val offer = vm.state.value.dccOffers.single()
        assertTrue(offer.isPassive)
        vm.acceptDcc(offer)
        return offer
    }

    /** The port the app says, in its CTCP reply to bob, that it listens on for [file]. */
    private fun VmHarness.listeningPort(file: String): Int {
        val reply = sent { it.startsWith("PRIVMSG bob :\u0001DCC SEND $file ") }
        val f = reply.trimEnd('\u0001').split(' ')
        // DCC SEND <file> <addr> <port> <size> <token>
        assertEquals("77", f.last())
        return f[f.size - 3].toInt()
    }

    private fun VmHarness.incoming(offer: DccOffer) =
        vm.state.value.dccTransfers.filterIsInstance<DccTransferState.Incoming>().single { it.offer == offer }

    @Test
    fun aPassiveFileIsReceivedAndSaidToBeDone() {
        val h = dcc()
        val data = ByteArray(300) { it.toByte() }
        val offer = h.acceptPassive("notes.bin", 300)
        val port = h.listeningPort("notes.bin")
        // Past the offer's sound: a file takes longer to come than the test's does.
        h.pastTheSoundGap()
        val sender = thread(isDaemon = true) {
            Socket("127.0.0.1", port).use { s ->
                s.getOutputStream().write(data)
                s.shutdownOutput()
                // Read the ACKs until the app closes.
                runCatching { while (s.getInputStream().read() >= 0) Unit }
            }
        }
        h.waitFor { h.incoming(offer).let { it.done || it.error != null } }
        sender.join(2_000)
        val t = h.incoming(offer)
        assertEquals(null, t.error)
        assertTrue(t.done)
        assertEquals(300L, t.received)
        assertNotNull(t.savedPath)
        assertTrue(h.lines("*server*").toString(), h.lines("*server*").any { "notes.bin" in it && port.toString() in it })
        val saved = h.ctx.getString(R.string.notif_dcc_file_done_text, "notes.bin", h.ctx.getString(R.string.dcc_saved_downloads))
        h.waitFor { h.notifications().any { saved in it } }
        h.waitFor { h.played(AppSound.DCC_DONE) }
        assertFalse(h.played(AppSound.DCC_FAILED))
    }

    @Test
    fun aFolderThatsGoneFailsTheTransferAndSaysSo() {
        // The folder you chose, since deleted or its permission taken back.
        val h = app(settings = { copy(dccEnabled = true, dccIncomingPortMin = 41_700, dccIncomingPortMax = 41_800,
            dccDownloadFolderUri = "content://com.android.externalstorage.documents/tree/primary%3AGone") })
        val offer = h.acceptPassive("notes.bin", 300)
        h.waitFor { h.incoming(offer).error != null }
        val t = h.incoming(offer)
        assertFalse(t.done)
        assertEquals(h.ctx.getString(R.string.vm_dcc_folder_unusable), t.error)
    }

    @Test
    fun aPhoneOutOfSpaceIsSaidInWords() {
        val h = dcc()
        val full = h.ctx.getString(R.string.vm_dcc_storage_full)
        // As Android reports a write to a full phone, and wrapped by what was writing.
        val ioe = java.io.IOException("write failed: ENOSPC (No space left on device)")
        assertEquals(full, h.vm.dccErrorText(ioe))
        assertEquals(full, h.vm.dccErrorText(java.io.IOException("Couldn't save", ioe)))
        // Anything else is as it was reported.
        assertEquals("Connection reset", h.vm.dccErrorText(java.net.SocketException("Connection reset")))
    }

    @Test
    fun aReceivedFileIsSaidToBeWhereItWent() {
        val h = dcc()
        val downloads = h.ctx.getString(R.string.dcc_saved_downloads)
        assertEquals(downloads, h.vm.dccSavedWhere("content://media/external/downloads/12"))
        // Android 8 and 9 write to Downloads by path.
        assertEquals(downloads, h.vm.dccSavedWhere("/storage/emulated/0/Download/notes.bin"))
        // A folder you chose, by its name, not Downloads.
        val doc = "content://com.android.externalstorage.documents/tree/primary%3AIRC%2FFrom%20chat/document/primary%3AIRC%2FFrom%20chat%2Fnotes.bin"
        assertEquals("From chat", h.vm.dccSavedWhere(doc))
        // The top of the storage has no name of its own.
        val top = "content://com.android.externalstorage.documents/tree/primary%3A/document/primary%3Anotes.bin"
        assertEquals(h.ctx.getString(R.string.setting_dcc_downloads_custom), h.vm.dccSavedWhere(top))
    }

    @Test
    fun aSenderThatSendsNothingIsAFailedTransfer() {
        val h = dcc()
        val offer = h.acceptPassive("empty.bin", 300)
        val port = h.listeningPort("empty.bin")
        h.pastTheSoundGap()
        thread(isDaemon = true) { Socket("127.0.0.1", port).close() }
        h.waitFor { h.incoming(offer).let { it.done || it.error != null } }
        val t = h.incoming(offer)
        assertFalse("taken as received", t.done)
        assertTrue(t.error!!, "0" in t.error!!)
        h.waitFor { h.played(AppSound.DCC_FAILED) }
        assertFalse(h.played(AppSound.DCC_DONE))
    }

    @Test
    fun cancellingStopsTheListenAndSaysCancelled() {
        val h = dcc()
        val offer = h.acceptPassive("later.bin", 300)
        h.listeningPort("later.bin")
        h.vm.cancelIncomingDcc(offer)
        h.waitFor { h.incoming(offer).error != null }
        assertEquals(h.ctx.getString(R.string.dcc_cancelled), h.incoming(offer).error)
        assertFalse(h.incoming(offer).done)
        // You stopped it: no failure sound.
        Thread.sleep(300)
        assertFalse(h.played(AppSound.DCC_FAILED))
    }

    @Test
    fun aFileOfferSoundsOnceWhileHeidrunIsOpen() {
        val h = dcc()
        h.clearSounds()
        h.hear(":bob!b@host PRIVMSG me :\u0001DCC SEND notes.bin 2130706433 0 300 77\u0001")
        val title = h.ctx.getString(R.string.notif_dcc_incoming_file_title, "bob")
        val posted = { shadowOf(h.ctx.getSystemService(android.app.NotificationManager::class.java)).allNotifications
            .firstOrNull { it.extras.getCharSequence("android.title")?.toString() == title } }
        h.waitFor { posted() != null }
        // Heidrun's own sound for the offer played, so its notification makes none.
        assertTrue(h.played(AppSound.DCC_OFFER))
        assertEquals(android.app.Notification.GROUP_ALERT_SUMMARY, posted()!!.groupAlertBehavior)
    }

    @Test
    fun aFileThatCameIsntNotifiedWithNotificationsOff() {
        val h = app(settings = { copy(dccEnabled = true, dccIncomingPortMin = 41_700, dccIncomingPortMax = 41_800,
            appSoundsEnabled = true, appSoundsOff = emptySet(), notificationsEnabled = false) })
        val offer = h.acceptPassive("notes.bin", 300)
        val port = h.listeningPort("notes.bin")
        // Past the offer's sound: a file takes longer to come than the test's does.
        h.pastTheSoundGap()
        val sender = thread(isDaemon = true) {
            Socket("127.0.0.1", port).use { s ->
                s.getOutputStream().write(ByteArray(300))
                s.shutdownOutput()
                runCatching { while (s.getInputStream().read() >= 0) Unit }
            }
        }
        h.waitFor { h.incoming(offer).let { it.done || it.error != null } }
        sender.join(2_000)
        h.waitFor { h.played(AppSound.DCC_DONE) }
        // Show notifications is off: the sound and the line say it, and nothing is posted.
        assertTrue(h.notifications().toString(), h.notifications().none { "notes.bin" in it })
    }
}
