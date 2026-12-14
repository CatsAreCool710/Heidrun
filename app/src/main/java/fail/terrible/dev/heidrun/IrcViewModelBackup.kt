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

import android.net.Uri
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Restore the backup at [uri]. A backup with encrypted passwords and no [passphrase] waits
 * for one (see [UiState.restorePassphraseUri]) unless [withoutPasswords].
 */
fun IrcViewModel.restoreBackup(uri: android.net.Uri, passphrase: String?, withoutPasswords: Boolean) {
    // The prompt closes while the key is derived; a wrong passphrase brings it back.
    if (passphrase != null || withoutPasswords) {
        _state.update { it.copy(restorePassphraseUri = null, restorePassphraseWrong = false) }
    }
    viewModelScope.launch(Dispatchers.IO) {
        val result = runCatching {
            // Read with a ceiling: a backup is a few hundred kilobytes, and any file can be picked.
            val json = appContext.contentResolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    if (out.size() + n > MAX_BACKUP_BYTES) throw org.json.JSONException("too large")
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }?.toString(Charsets.UTF_8)
                ?: throw java.io.IOException(appContext.getString(R.string.vm_restore_no_input))
            if (passphrase == null && !withoutPasswords && repo.backupHasEncryptedSecrets(json)) {
                _state.update { it.copy(restorePassphraseUri = uri.toString(), restorePassphraseWrong = false) }
                return@launch
            }
            val pass = if (withoutPasswords) null else passphrase?.toCharArray()
            val imported = try {
                repo.importBackup(json, pass)
            } catch (_: fail.terrible.dev.heidrun.data.BackupCrypto.WrongPassphrase) {
                _state.update { it.copy(restorePassphraseUri = uri.toString(), restorePassphraseWrong = true) }
                return@launch
            } finally {
                pass?.fill('\u0000')
            }
            _state.update { it.copy(restorePassphraseUri = null, restorePassphraseWrong = false) }
            val orphanedIds = imported.orphanedIds
            // Clear stored secrets for profiles that existed before the restore but aren't in
            // the backup.
            for (id in orphanedIds) {
                runCatching { repo.secretStore.clearSaslPassword(id) }
                runCatching { repo.secretStore.clearServerPassword(id) }
                runCatching { repo.secretStore.clearProxyPassword(id) }
                runCatching { repo.secretStore.clearNickServPassword(id) }
                runCatching { otrKeys.removeKey(id) }
                // Client cert lookup requires the certId stored on the (now-deleted) profile;
                // we no longer have that reference after the import overwrites NETWORKS_JSON,
                // so cert files under /client_certs/*.bin for deleted profiles may still
                // remain. They'll never be used (loadTlsClientCert requires both netId and
                // certId), but a follow-up housekeeping pass could walk the directory.
            }
            // Disconnect live runtimes for profiles the import deleted, on Main since
            // disconnectNetwork mutates state.
            if (orphanedIds.isNotEmpty()) {
                withContext(Dispatchers.Main) {
                    for (id in orphanedIds) {
                        // Gone, as deleteNetwork marks it, so the disconnect's own events don't
                        // bring back its server buffer and connection after they're dropped.
                        deletedNetworkIds.add(id)
                        // disconnectNetwork is idempotent and safe to call on a netId that
                        // isn't currently connected, so we don't need a connection check.
                        disconnectNetwork(id)
                        // Drop in-memory state for the orphan: buffers, connection record,
                        // chathistory marker tracker. Same purge pattern as deleteNetwork()
                        // — the profile is gone from disk; its UI state should follow.
                        authBlockedReconnect.remove(id)
                        everRegisteredThisSession.remove(id)
                        cleanupNetworkMaps(id, resetReconnectState = true)
                        val prefix = "$id::"
                        chatHistory.forgetNetwork(id)
                        _state.update { st ->
                            val orphanKeys = st.buffers.keys.filter { it.startsWith(prefix) }
                            val newBuffers = if (orphanKeys.isEmpty()) st.buffers
                                             else st.buffers - orphanKeys.toSet()
                            val newConns = if (st.connections.containsKey(id)) st.connections - id
                                           else st.connections
                            val newSelected = if (st.selectedBuffer.startsWith(prefix)) ""
                                              else st.selectedBuffer
                            val newActive = if (st.activeNetworkId == id) {
                                st.networks.firstOrNull { it.id != id }?.id
                            } else st.activeNetworkId
                            syncActiveNetworkSummary(st.copy(
                                buffers = newBuffers,
                                connections = newConns,
                                selectedBuffer = newSelected,
                                activeNetworkId = newActive,
                            ))
                        }
                    }
                }
            }
            val done = appContext.getString(
                if (imported.passwordsRestored) R.string.vm_restore_done else R.string.vm_restore_done_no_passwords)
            // Said, so a backup someone else made can't run commands on connect unseen.
            if (imported.runCommands.isEmpty()) done
            else done + "\n" + appContext.getString(R.string.vm_restore_commands, imported.runCommands.joinToString(", "))
        }
        // A parse error's message can quote the file, passwords and all, so it's never shown.
        val msg = result.getOrElse { e ->
            appContext.getString(R.string.vm_restore_failed,
                if (e is org.json.JSONException) appContext.getString(R.string.vm_restore_not_backup) else e.message)
        }
        _state.update {
            it.copy(
                backupMessage = msg,
                backupIsError = result.isFailure,
                restorePassphraseUri = null,
                restorePassphraseWrong = false,
            )
        }
    }
}

/** The largest file read as a backup: far more than any real one. */
private const val MAX_BACKUP_BYTES = 16 * 1024 * 1024
