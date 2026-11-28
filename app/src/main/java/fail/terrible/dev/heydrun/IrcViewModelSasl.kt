/*
* Heydrun, an accessible IRC client for Android, based on HexDroid
* Copyright (C) 2026 boxlabs
* Copyright (C) 2026 Heydrun contributors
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


package fail.terrible.dev.heydrun

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * /sasl: logs in again now with the network's current SASL settings, such as after changing the
 * password or registering an account, without reconnecting.
 */
internal fun IrcViewModel.saslLoginAgain(netId: String, currentKey: String) {
    val say = { t: String -> append(currentKey, from = null, text = "*** $t", isLocal = true, doNotify = false) }
    val c = runtimes[netId]?.client
    val profile = _state.value.networks.firstOrNull { it.id == netId }
    if (c == null || !c.registered || profile == null) {
        say(appContext.getString(R.string.vm_not_connected))
        return
    }
    if (!profile.saslEnabled) {
        say(appContext.getString(R.string.vm_sasl_again_off))
        return
    }
    viewModelScope.launch(Dispatchers.IO) {
        val password = runCatching { repo.secretStore.getSaslPassword(netId) }.getOrNull()
        val base = profile.toIrcConfig(saslPasswordOverride = password).sasl as? SaslConfig.Enabled ?: return@launch
        val sasl = if (base.mechanism == SaslMechanism.ECDSA_NIST256P_CHALLENGE) {
            base.copy(ecdsaSign = SaslEcdsaKeys.signer(netId))
        } else base
        val started = runCatching { c.reauthenticate(sasl) }.getOrDefault(false)
        if (!started) withContext(Dispatchers.Main) { say(appContext.getString(R.string.vm_sasl_again_unavailable)) }
    }
}
