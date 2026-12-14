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

import fail.terrible.dev.heidrun.IrcViewModel.AgeUiInfo
import fail.terrible.dev.heidrun.IrcViewModel.E2eImportResult
import fail.terrible.dev.heidrun.IrcViewModel.E2eKeyInfo

/**
 * Encryption a conversation uses, as the encryption dialog shows and changes it: keys of the keyed schemes (AGM, Blowfish), and +AGE.
 */

fun IrcViewModel.getE2eKeyInfo(networkId: String, target: String): E2eKeyInfo? {
    val entry = e2eKeyStore.get(networkId, target) ?: return null
    val fp = fail.terrible.dev.heidrun.crypto.E2eFingerprint.compute(entry.scheme, entry.key)
    val b64 = android.util.Base64.encodeToString(entry.key, android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING)
    return E2eKeyInfo(entry.scheme, fp, b64)
}

fun IrcViewModel.getAgeUiInfo(networkId: String, target: String): AgeUiInfo {
    val p = ageP
    val store = ageStore
    val isChan = isChannelTarget(target)
    if (p == null || store == null) return AgeUiInfo(false, "", isChan, false, null, false, false)

    val me = runCatching { ageIdentityStore.loadOrCreate(p) }.getOrNull()
    val myFp = me?.let {
        fail.terrible.dev.heidrun.crypto.AgeFingerprint.display(
            fail.terrible.dev.heidrun.crypto.AgeFingerprint.of(p, it.publicBundle()))
    } ?: ""

    var peerKnown = false; var peerFp: String? = null; var peerVerified = false
    if (!isChan) {
        val pin = runCatching { store.lookupByNick(target) }.getOrNull()
        if (pin != null) {
            peerKnown = true
            val fpBytes = fail.terrible.dev.heidrun.crypto.AgeFingerprint.of(p, pin)
            peerFp = fail.terrible.dev.heidrun.crypto.AgeFingerprint.display(fpBytes)
            peerVerified = store.isVerified(fail.terrible.dev.heidrun.crypto.AgeFingerprint.hex(fpBytes))
        }
    }
    val enabled = ageEnabledPrefs.getBoolean(ageKey(networkId, target), false)
    return AgeUiInfo(myFp.isNotEmpty(), myFp, isChan, peerKnown, peerFp, peerVerified, enabled)
}

fun IrcViewModel.enableAge(networkId: String, target: String) {
    ageEnabledPrefs.edit().putBoolean(ageKey(networkId, target), true).apply()
    ageP?.let { runCatching { ageIdentityStore.loadOrCreate(it) } }   // ensure we have an identity to announce
    val bridge = ageBridgeFor(networkId)
    if (isChannelTarget(target)) bridge?.enableChat(target)  // channels: announce + hostless key agreement
    else {
        bridge?.enablePm(target)                             // 1:1 PM: announce + X3DH handshake
        // Start the reliability retry loop now, so the handshake completes (and shows Established)
        // even if the user enables without sending a message. No-op once the ratchet is up.
        if (bridge != null && !bridge.pmReady(target)) scheduleAgePmGrace(networkId, target, bridge)
    }
    // The message field's lock shows it.
    bumpE2eKeyVersion()
    // A channel's is on at once; a private conversation's once its handshake is done.
    if (isChannelTarget(target)) playAppSound(AppSound.ENCRYPTED, target)
}

fun IrcViewModel.disableAge(networkId: String, target: String) {
    val wasOn = ageEnabledPrefs.getBoolean(ageKey(networkId, target), false)
    ageEnabledPrefs.edit().remove(ageKey(networkId, target)).apply()
    if (wasOn) playAppSound(AppSound.UNENCRYPTED, target)
    ageBridgeFor(networkId)?.disableChat(target)
    ageBridgeFor(networkId)?.disablePm(target)
    bumpE2eKeyVersion()
}

/**
 * [oldNick] is now [newNick]. Encryption is kept by nick, and they're still the same person, so
 * it follows them: their key, and +AGE's switch, move to the new nick, and what's typed next
 * isn't sent in the clear. An Off-the-Record conversation can't move; that it's no longer on is
 * said in the conversation.
 */
internal fun IrcViewModel.followEncryption(netId: String, oldNick: String, newNick: String) {
    // A change of case alone is the same key.
    if (isChannelTarget(oldNick) || oldNick.equals(newNick, ignoreCase = true)) return
    if (!isEncryptedConversation(netId, oldNick)) return
    e2eKeyStore.get(netId, oldNick)?.let { entry ->
        if (e2eKeyStore.get(netId, newNick) == null) e2eKeyStore.set(netId, newNick, entry)
        // Whoever takes the nick they left isn't them.
        e2eKeyStore.clear(netId, oldNick)
    }
    if (ageEnabledPrefs.getBoolean(ageKey(netId, oldNick), false)) {
        ageEnabledPrefs.edit().remove(ageKey(netId, oldNick)).putBoolean(ageKey(netId, newNick), true).apply()
        // Its session was made with the old nick, so it's agreed again; what's typed until then is held.
        ageBridgeFor(netId)?.let { bridge ->
            bridge.disablePm(oldNick)
            bridge.enablePm(newNick)
            if (!bridge.pmReady(newNick)) scheduleAgePmGrace(netId, newNick, bridge)
        }
    }
    bumpE2eKeyVersion()
    if (isEncryptedConversation(netId, newNick)) return
    val text = appContext.getString(R.string.vm_nick_change_encryption_off, oldNick, newNick)
    val key = resolveBufferKey(netId, newNick)
    if (_state.value.buffers.containsKey(key)) append(key, from = null, text = "*** $text", isLocal = true, doNotify = false)
    playAppSound(AppSound.UNENCRYPTED, newNick)
    if (_state.value.selectedBuffer == key) feedback(text, Feedback.ERROR)
}

fun IrcViewModel.markAgeContactVerified(networkId: String, target: String) {
    val p = ageP ?: return
    val store = ageStore ?: return
    val pin = runCatching { store.lookupByNick(target) }.getOrNull() ?: return
    store.markVerified(fail.terrible.dev.heidrun.crypto.AgeFingerprint.hex(
        fail.terrible.dev.heidrun.crypto.AgeFingerprint.of(p, pin)))
}

/**
 * Generate a fresh 256-bit AES-GCM key for [target] on [networkId] and store it.
 * Returns the key info so the dialog can display the fingerprint and copyable
 * base64 immediately. Overwrites any existing key (the dialog confirms first).
 */
fun IrcViewModel.generateE2eKey(networkId: String, target: String): E2eKeyInfo {
    val key = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
    e2eKeyStore.set(networkId, target, fail.terrible.dev.heidrun.crypto.E2eKeyStore.Entry(
        fail.terrible.dev.heidrun.crypto.E2eScheme.AGM, key))
    bumpE2eKeyVersion()
    return E2eKeyInfo(
        fail.terrible.dev.heidrun.crypto.E2eScheme.AGM,
        fail.terrible.dev.heidrun.crypto.E2eFingerprint.compute(fail.terrible.dev.heidrun.crypto.E2eScheme.AGM, key),
        android.util.Base64.encodeToString(key, android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING),
    )
}

fun IrcViewModel.importE2eKey(networkId: String, target: String, b64: String): E2eImportResult {
    val cleaned = b64.trim().replace(Regex("\\s+"), "")
    if (cleaned.isEmpty()) return E2eImportResult.Failure(appContext.getString(R.string.vm_key_empty))
    val keyBytes = try {
        android.util.Base64.decode(cleaned, android.util.Base64.DEFAULT)
    } catch (_: IllegalArgumentException) {
        return E2eImportResult.Failure(appContext.getString(R.string.vm_key_not_base64))
    }
    if (keyBytes.size != 32) {
        return E2eImportResult.Failure(appContext.getString(R.string.vm_key_wrong_length, keyBytes.size))
    }
    return try {
        e2eKeyStore.set(networkId, target, fail.terrible.dev.heidrun.crypto.E2eKeyStore.Entry(
            fail.terrible.dev.heidrun.crypto.E2eScheme.AGM, keyBytes))
        bumpE2eKeyVersion()
        val fp = fail.terrible.dev.heidrun.crypto.E2eFingerprint.compute(fail.terrible.dev.heidrun.crypto.E2eScheme.AGM, keyBytes)
        E2eImportResult.Success(E2eKeyInfo(
            fail.terrible.dev.heidrun.crypto.E2eScheme.AGM, fp,
            android.util.Base64.encodeToString(keyBytes, android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING),
        ))
    } catch (t: Throwable) {
        E2eImportResult.Failure(appContext.getString(R.string.vm_key_store_failed, t.message ?: t::class.java.simpleName))
    }
}

fun IrcViewModel.clearE2eKeyForTarget(networkId: String, target: String) {
    e2eKeyStore.clear(networkId, target)
    bumpE2eKeyVersion()
}

/**
 * Set a Blowfish key for [target] from a passphrase used directly as the key, the way HexChat's
 * fishlim takes it, so keys made with it match. Passphrases over 56 bytes are rejected
 * rather than truncated. Returns the key info, or a failure reason.
 */
fun IrcViewModel.setE2eBlowfishPassphrase(networkId: String, target: String, passphrase: String): E2eImportResult {
    val raw = passphrase.toByteArray(Charsets.UTF_8)
    if (raw.isEmpty()) return E2eImportResult.Failure(appContext.getString(R.string.vm_pass_empty))
    if (raw.size < 4) return E2eImportResult.Failure(appContext.getString(R.string.vm_pass_too_short))
    if (raw.size > 56) return E2eImportResult.Failure(appContext.getString(R.string.vm_pass_too_long, raw.size))
    return try {
        e2eKeyStore.set(networkId, target, fail.terrible.dev.heidrun.crypto.E2eKeyStore.Entry(
            fail.terrible.dev.heidrun.crypto.E2eScheme.BLOWFISH, raw))
        bumpE2eKeyVersion()
        val fp = fail.terrible.dev.heidrun.crypto.E2eFingerprint.compute(fail.terrible.dev.heidrun.crypto.E2eScheme.BLOWFISH, raw)
        // The "key bytes" surfaced to the dialog for Blowfish are the
        // passphrase the user typed. Showing them back is useful for the
        // "reveal key" flow so the user can re-copy the passphrase for
        // the friend they share it with later.
        E2eImportResult.Success(E2eKeyInfo(
            fail.terrible.dev.heidrun.crypto.E2eScheme.BLOWFISH, fp,
            android.util.Base64.encodeToString(raw, android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING),
        ))
    } catch (t: Throwable) {
        E2eImportResult.Failure(appContext.getString(R.string.vm_key_store_failed, t.message ?: t::class.java.simpleName))
    }
}

/**
 * Says once, in [target]'s conversation and out loud, that +AGE or +AGM was on there, that both
 * were removed and that its messages are no longer encrypted. Not said where FiSH or
 * Off-the-Record encrypts it now. [notSent] when it's said instead of sending a message. True
 * when it was said now.
 */
internal fun IrcViewModel.sayEncryptionRemoved(netId: String, target: String, notSent: Boolean): Boolean {
    val scheme = removedEncryption.pending(netId, target) ?: return false
    removedEncryption.said(netId, target)
    if (localEncryption(netId, target) != null) return false
    val text = appContext.getString(
        if (notSent) R.string.vm_encryption_removed_not_sent else R.string.vm_encryption_removed, scheme, target)
    append(resolveBufferKey(netId, target), from = null, text = "*** $text", isLocal = true, doNotify = false)
    if (AppVisibility.isForeground) android.os.Handler(android.os.Looper.getMainLooper()).post { feedback(text, Feedback.ERROR) }
    return true
}

/**
 * True, having said why, when a message to [target] isn't sent as +AGE or +AGM was on there
 * before both were removed: once, so it isn't sent unencrypted unawares. Sent again, it goes.
 */
internal fun IrcViewModel.encryptionRemovedHoldsBack(netId: String, target: String): Boolean =
    sayEncryptionRemoved(netId, target, notSent = true)
