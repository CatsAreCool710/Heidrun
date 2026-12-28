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

import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Takes text or files shared from another app. A share made to a conversation shortcut goes
 * straight there; any other share opens the chooser. Returns false when [intent] is not a share.
 */
internal fun IrcViewModel.handleShareIntent(intent: Intent): Boolean {
    val action = intent.action
    if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return false
    // Some apps share a CharSequence, which getStringExtra would read as null.
    val text = runCatching { intent.getCharSequenceExtra(Intent.EXTRA_TEXT) }.getOrNull()
        ?.toString()?.trim()?.takeIf { it.isNotBlank() }
    val uris: List<Uri> = runCatching {
        if (action == Intent.ACTION_SEND_MULTIPLE) {
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else {
            listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        }
    }.getOrDefault(emptyList())
        .filter { it.scheme.equals("content", ignoreCase = true) }
        // Never this app's own files: another app could otherwise point a share at our chat logs
        // and have them uploaded, as Android's guidance on URIs from other apps' intents warns.
        // By host, as Android drops a user id such as 0@ before the authority when opening one.
        .filterNot { it.authority?.substringAfterLast('@').equals(appContext.packageName + ".fileprovider", ignoreCase = true) }
        .take(MAX_SHARED_FILES)
    if (text == null && uris.isEmpty()) return true

    val share = PendingShare(text = text, uris = uris.map { it.toString() }, mimeType = intent.type)
    val shortcutId = runCatching { intent.getStringExtra(ShortcutManagerCompat.EXTRA_SHORTCUT_ID) }.getOrNull()
    if (shortcutId == null || _state.value.networks.isNotEmpty()) {
        routeShare(share, shortcutId)
    } else {
        // Started by the share: the saved networks are still loading.
        viewModelScope.launch {
            withTimeoutOrNull(SHARE_NETWORKS_WAIT_MS) { _state.first { it.networks.isNotEmpty() } }
            routeShare(share, shortcutId)
        }
    }
    return true
}

/** Longest wait for saved networks before a direct share falls back to the chooser. */
private const val SHARE_NETWORKS_WAIT_MS = 5_000L

/** Sends [share] to the conversation [shortcutId] stands for, or opens the chooser. */
private fun IrcViewModel.routeShare(share: PendingShare, shortcutId: String?) {
    val target = shortcutId?.let { bufferForShortcutId(it) }
    if (target != null && share.uris.isNotEmpty()) {
        // Files go to a file host as soon as they're delivered, so they wait for the user, as a
        // messenger's attachment waits for Send. The conversation opens first, as Android asks of
        // a direct share, with the question over it. Text only fills the message box.
        if (_state.value.screen != AppScreen.CHAT) backToChat()
        openBuffer(target)
        _state.update { it.copy(pendingShareConfirm = target to share) }
    } else if (target != null) {
        deliverShare(target, share)
    } else {
        if (_state.value.screen != AppScreen.CHAT) backToChat()
        _state.update { it.copy(pendingShare = share) }
    }
}

/** Most files taken from one share. */
private const val MAX_SHARED_FILES = 10

/** The buffer a conversation shortcut id stands for, or null when no network matches. */
internal fun IrcViewModel.bufferForShortcutId(id: String): String? {
    val st = _state.value
    st.buffers.keys.firstOrNull { k ->
        val (n, b) = splitKey(k)
        NotificationHelper.conversationShortcutId(n, b) == id
    }?.let { return it }
    // Not open: the id is "conv:" and the buffer key, lowercased.
    val rest = id.removePrefix("conv:")
    for (net in st.networks) {
        val prefix = net.id.lowercase(Locale.ROOT) + "::"
        // Any app can send this, so only an IRC name opens a conversation.
        if (rest.startsWith(prefix)) return rest.removePrefix(prefix).takeIf { isIrcName(it) }?.let { resolveBufferKey(net.id, it) }
    }
    return null
}

/** Drops a share the user dismissed from the chooser. */
fun IrcViewModel.cancelShare() {
    _state.update { it.copy(pendingShare = null, pendingShareConfirm = null) }
}

/** Uploads the files shared to a conversation shortcut, once the user agrees. */
fun IrcViewModel.confirmShare() {
    val (target, share) = _state.value.pendingShareConfirm ?: return
    _state.update { it.copy(pendingShareConfirm = null) }
    deliverShare(target, share)
}

/**
 * Opens [targetKey] and puts the share in its message box. Files are uploaded to the network's
 * FILEHOST service first and their links added; without a usable one they are not sent.
 */
fun IrcViewModel.deliverShare(targetKey: String, share: PendingShare) {
    _state.update { it.copy(pendingShare = null) }
    openBuffer(targetKey)
    val (netId, _) = splitKey(targetKey)

    // Added after what the message box already holds, which is saved as its draft.
    fun fill(extra: List<String>) {
        val add = (listOfNotNull(share.text) + extra).joinToString(" ").trim()
        if (add.isEmpty()) return
        val existing = draftStore.get(targetKey).text
        // Another app's text is never a command: at the start of the box, "/quit" goes as "//quit",
        // so it and every line after it are sent as text.
        val merged = if (existing.isBlank()) SlashInput.escapeIfCommand(add) else existing.trimEnd() + " " + add
        draftStore.put(targetKey, merged, merged.length)
        if (_state.value.selectedBuffer == targetKey) {
            _state.update { it.copy(pendingShareText = merged, pendingShareTarget = targetKey) }
        }
    }

    if (share.uris.isEmpty()) {
        fill(emptyList())
        return
    }
    if (filehostUsable(netId) || _state.value.connections[netId]?.connecting != true) {
        uploadShared(targetKey, share, ::fill)
        return
    }
    // The network is still connecting: its upload service is known once it has registered.
    viewModelScope.launch {
        withTimeoutOrNull(SHARE_CONNECT_WAIT_MS) {
            _state.first { filehostUsable(it, netId) || it.connections[netId]?.connecting != true }
        }
        if (!filehostUsable(netId) && _state.value.connections[netId]?.connected == true) {
            withTimeoutOrNull(SHARE_ISUPPORT_WAIT_MS) { _state.first { filehostUsable(it, netId) } }
        }
        uploadShared(targetKey, share, ::fill)
    }
}

/** Longest wait for a connecting network before shared files are given up on. */
private const val SHARE_CONNECT_WAIT_MS = 30_000L

/** Longest wait after connecting for the server to name its upload service. */
private const val SHARE_ISUPPORT_WAIT_MS = 5_000L

/** Uploads [share]'s files to [targetKey]'s network and hands their links to [fill]. */
private fun IrcViewModel.uploadShared(targetKey: String, share: PendingShare, fill: (List<String>) -> Unit) {
    val (netId, _) = splitKey(targetKey)
    if (!filehostUsable(netId)) {
        append(targetKey, from = null, isLocal = true, doNotify = false,
            text = "*** " + appContext.getString(R.string.share_no_upload))
        fill(emptyList())
        return
    }
    append(targetKey, from = null, isLocal = true, doNotify = false,
        text = "*** " + appContext.resources.getQuantityString(R.plurals.share_uploading, share.uris.size, share.uris.size))
    val links = ArrayList<String>()
    fun next(i: Int) {
        if (i >= share.uris.size) {
            fill(links)
            return
        }
        uploadFileToFilehost(netId, Uri.parse(share.uris[i])) { url, error ->
            if (url != null) links += url
            else append(targetKey, from = null, isLocal = true, doNotify = false,
                text = "*** " + (error ?: appContext.getString(R.string.paste_upload_failed, "?")))
            next(i + 1)
        }
    }
    next(0)
}

/** Marks [buffer] read from its notification: here, on the server, and in the shade. */
fun IrcViewModel.markReadFromNotification(netId: String, buffer: String) {
    val key = resolveBufferKey(netId, buffer)
    stampReadMarker(key)
    markBufferSeen(key)
    val (_, name) = splitKey(key)
    notifier.cancelBuffer(netId, name)
    if (name != buffer) notifier.cancelBuffer(netId, buffer)
}

/** Silences [bufferKey]'s notifications until [untilMs] and clears what is showing. */
fun IrcViewModel.muteBufferUntil(bufferKey: String, untilMs: Long) {
    storeChannelPrefs(bufferKey, channelPrefsFor(bufferKey).copy(mutedUntilMs = untilMs))
    syncPushNotifyPolicy()
    val (netId, name) = splitKey(bufferKey)
    notifier.cancelBuffer(netId, name)
}

/**
 * The FILEHOST upload behind [uploadFileToFilehost] and [uploadBytesToFilehost]. [describe]
 * gives the name, MIME type and size (or -1), and [open] the content; both run off the main thread.
 */
internal fun IrcViewModel.uploadToFilehost(
    netId: String,
    describe: () -> Triple<String?, String?, Long>,
    open: () -> java.io.InputStream?,
    onDone: (url: String?, error: String?) -> Unit,
) {
    val cfg = runtimes[netId]?.client?.config
    val uploadUrl = _state.value.connections[netId]?.filehostUrl
    if (cfg == null || uploadUrl.isNullOrBlank()) {
        onDone(null, appContext.getString(R.string.vm_upload_unsupported))
        return
    }
    if (!cfg.capPrefs.filehostUploads) {
        onDone(null, appContext.getString(R.string.vm_upload_disabled))
        return
    }
    if (cfg.proxy.enabled) {
        onDone(null, appContext.getString(R.string.vm_upload_no_proxy))
        return
    }
    val saslCfg = cfg.sasl as? SaslConfig.Enabled
    val baseUser = saslCfg?.authcid?.takeIf { it.isNotBlank() } ?: cfg.nick
    val username = cfg.effectiveAuthIdentity(baseUser)
    val secret = when {
        saslCfg == null -> cfg.serverPassword
        saslCfg.mechanism == SaslMechanism.PLAIN -> saslCfg.password ?: cfg.serverPassword
        else -> cfg.serverPassword
    }
    val uploadHost = runCatching { java.net.URI(uploadUrl.trim()).host }.getOrNull().orEmpty()
    val sameSite = FilehostUpload.sameSite(uploadHost, cfg.host)
    val password = secret?.takeIf { sameSite }
    val withheldReason = when {
        secret != null && !sameSite -> "the upload host $uploadHost is not part of ${cfg.host}"
        secret == null && saslCfg != null && saslCfg.mechanism != SaslMechanism.PLAIN ->
            "logins using ${saslCfg.mechanism.name.replace('_', '-')} do not share their password"
        else -> null
    }
    viewModelScope.launch(Dispatchers.IO) {
        val result = try {
            val (name, mime, size) = describe()

            fun send(declaredLength: Long): FilehostUpload.Result {
                val stream = open()
                    ?: return FilehostUpload.Result(null, appContext.getString(R.string.vm_file_open_failed))
                return stream.use { inp ->
                    FilehostUpload.upload(
                        uploadUrl = uploadUrl,
                        username = username,
                        password = password,
                        fileName = name,
                        mimeType = mime,
                        contentLength = declaredLength,
                        input = inp,
                        connectionUsesTls = cfg.useTls,
                        withheldReason = withheldReason,
                    )
                }
            }

            val first = send(size)
            // A provider's reported SIZE can disagree with what the stream actually
            // yields: cloud-backed documents report a stale or approximate size, and a
            // file edited between the query and the read is a different length. The
            // fixed-length request then refuses the body mid-write. Resend without a
            // declared length rather than making the user pick the file again.
            if (first.ok || !FilehostUpload.isLengthMismatch(first.error)) first
            else send(-1L)
        } catch (t: Throwable) {
            FilehostUpload.Result(null, appContext.getString(R.string.vm_upload_failed, t.message ?: t.javaClass.simpleName))
        }
        withContext(Dispatchers.Main) {
            if (result.ok) playAppSound(AppSound.UPLOAD_DONE)
            onDone(result.url, result.error)
        }
    }
}

fun IrcViewModel.shareFile(path: String) {
    val uri: android.net.Uri = if (path.startsWith("content://")) {
        // MediaStore or SAF path - already a content URI, use directly.
        android.net.Uri.parse(path)
    } else {
        // Filesystem path, wrap with FileProvider so other apps can read it.
        val f = File(path)
        if (!f.exists()) return
        // getUriForFile throws IllegalArgumentException when the path isn't under one of the
        // FileProvider's configured roots. Treat that as "can't share" instead of crashing.
        runCatching {
            FileProvider.getUriForFile(appContext, appContext.packageName + ".fileprovider", f)
       }.getOrElse {
            toastShareError()
            return
        }
    }
    val mime = appContext.contentResolver.getType(uri) ?: "*/*"
    // Try, in order: open directly (ACTION_VIEW), then a share chooser (ACTION_SEND) each
    // first WITH a read-permission grant, then WITHOUT it.
    //
    // The grant is needed for our own FileProvider URIs. But for SAF / MediaStore content://
    // URIs we don't own (DCC downloads on Android 10+ are saved via MediaStore and stored as
    // content:// URIs), asking the system to grant access on our behalf makes
    // UriGrantsManagerService.checkGrantUriPermission throw SecurityException at startActivity.
    val clip = android.content.ClipData.newRawUri("", uri)

    fun tryStart(action: String, withGrant: Boolean, asChooser: Boolean): Boolean {
        val base = Intent(action).apply {
            if (action == Intent.ACTION_VIEW) {
                setDataAndType(uri, mime)
            } else {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
            }
            if (withGrant) {
                // Setting ClipData makes the grant reliably cover the data/stream URI across
                // OEM implementations, not just the bare data field.
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val toLaunch = (if (asChooser) Intent.createChooser(base, appContext.getString(R.string.vm_open_with)) else base)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            appContext.startActivity(toLaunch)
            true
        } catch (_: android.content.ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            // Can't grant this URI (SAF/MediaStore URI we don't own) fall through to retry.
            false
        } catch (_: RuntimeException) {
            false
        }
    }

    if (tryStart(Intent.ACTION_VIEW, withGrant = true, asChooser = false)) return
    if (tryStart(Intent.ACTION_SEND, withGrant = true, asChooser = true)) return
    // Grant-less retries: for content:// URIs the target can resolve on its own.
    if (tryStart(Intent.ACTION_VIEW, withGrant = false, asChooser = false)) return
    if (tryStart(Intent.ACTION_SEND, withGrant = false, asChooser = true)) return
    toastShareError()
}
