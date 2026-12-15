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

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

/**
 * Your account on a server: registering it (draft/account-registration) and your own metadata (draft/metadata-2).
 */

/** Set one of our own draft/metadata-2 keys (null or blank removes it). */
fun IrcViewModel.setOwnMetadata(netId: String, key: String, value: String?) {
    viewModelScope.launch {
        runCatching { runtimes[netId]?.client?.setOwnMetadata(key, value) }
        // Persist so the value can be re-applied on reconnect. Under the lock: the whole
        // store is written as one blob, so two saves racing would each persist a snapshot
        // taken before the other's change.
        runCatching {
            ensureOwnMetadataLoaded()
            ownMetadataLock.withLock {
                val map = ownMetadataStore.getOrPut(netId) { java.util.concurrent.ConcurrentHashMap() }
                val v = value?.trim()
                if (v.isNullOrEmpty()) map.remove(key) else map[key] = v
                // Not over a store that couldn't be read: kept here, and saved with it next time.
                if (ownMetadataLoaded) repo.writeOwnMetadata(ownMetadataStore.mapValues { it.value.toMap() })
            }
        }
    }
}

/**
 * Ask the server to list our own metadata (METADATA * LIST). Replies arrive as
 * 761 RPL_KEYVALUE and flow into NetConnState.ownMetadata, pre-filling the editor.
 */
fun IrcViewModel.requestOwnMetadata(netId: String) {
    viewModelScope.launch {
        runCatching { runtimes[netId]?.client?.sendMetadata("*", "LIST") }
    }
}

/** True when the connected server keeps metadata for users (soju keeps only its own per-target keys). */
fun IrcViewModel.serverSupportsMetadata(netId: String): Boolean =
    runtimes[netId]?.client?.let { it.hasCap("draft/metadata-2") && !it.isSoju } == true

/** True when the connected server negotiated draft/account-registration. */
fun IrcViewModel.serverSupportsAccountReg(netId: String): Boolean =
    runtimes[netId]?.client?.hasCap("draft/account-registration") == true

/**
 * The comma-separated cap-value flags of draft/account-registration, lowercased
 * (e.g. "email-required", "custom-account-name", "before-connect"). Empty when the
 * cap has no value or is absent.
 */
fun IrcViewModel.accountRegFlags(netId: String): List<String> =
    (runtimes[netId]?.client?.capValue("draft/account-registration") ?: "")
        .split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }

/** Reset the registration dialog's state (on open, and after it closes). */
fun IrcViewModel.clearRegState(netId: String) {
    setNetConn(netId) { it.copy(regState = RegState()) }
}

/** draft/account-registration: send a REGISTER for the guided dialog. */
fun IrcViewModel.registerAccount(netId: String, account: String, email: String, password: String) {
    viewModelScope.launch {
        runCatching { runtimes[netId]?.client?.sendRegister(account, email, password) }
    }
}

/** draft/account-registration: send a VERIFY for the guided dialog. */
fun IrcViewModel.verifyAccount(netId: String, account: String, code: String) {
    viewModelScope.launch {
        runCatching { runtimes[netId]?.client?.sendVerify(account, code) }
    }
}

/**
 * After a successful REGISTER, optionally persist the password so SASL logs the
 * user in automatically next connect. Writes the encrypted SecretStore entry and
 * flips the profile to SASL PLAIN with [account] as the authcid. Opt-in only,
 * driven by an explicit checkbox in the dialog.
 */
fun IrcViewModel.saveSaslCredentialsAfterRegister(netId: String, account: String, password: String) {
    viewModelScope.launch {
        runCatching {
            repo.secretStore.setSaslPassword(netId, password)
            savedOrSaid {
                repo.updateNetworkProfile(netId) { p ->
                    p.copy(
                        saslEnabled = true,
                        saslMechanism = SaslMechanism.PLAIN,
                        saslAuthcid = account.takeIf { it.isNotBlank() } ?: p.saslAuthcid,
                    )
                }
            }
            // The network's settings, if open, show the password too, so saving them keeps it.
            _state.update { st -> st.copy(editingNetwork = st.editingNetwork?.let { if (it.id == netId) it.copy(saslPassword = password) else it }) }
        }
    }
}
