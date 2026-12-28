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

package fail.terrible.dev.heidrun.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.data.KnownNetwork
import fail.terrible.dev.heidrun.data.KnownNetworks
import fail.terrible.dev.heidrun.data.NetworkProfile
import fail.terrible.dev.heidrun.ui.kit.FieldKind
import fail.terrible.dev.heidrun.ui.kit.InfoDialog
import fail.terrible.dev.heidrun.ui.kit.KitField
import fail.terrible.dev.heidrun.ui.kit.announcedWhenSettled
import fail.terrible.dev.heidrun.ui.kit.focusHighlight
import fail.terrible.dev.heidrun.ui.kit.readsAs

/**
 * The public networks Heidrun knows, less those in [have], to fill in a new network from: type
 * part of a name and the list narrows. The number of matches is read once typing pauses.
 */
@Composable
internal fun KnownNetworkDialog(have: List<NetworkProfile>, onPick: (KnownNetwork) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(query, have) { KnownNetworks.offered(have, query) }
    val count = stringResource(R.string.settings_search_count, matches.size)
    val noTls = stringResource(R.string.networks_tag_no_tls)
    val keyboard = LocalSoftwareKeyboardController.current
    InfoDialog(
        title = stringResource(R.string.known_networks_choose),
        onDismiss = onDismiss,
        closeLabel = stringResource(R.string.cancel),
        scroll = false,
    ) {
        KitField(
            value = query,
            onValueChange = { query = it },
            label = stringResource(R.string.known_networks_search),
            kind = FieldKind.PLAIN,
            imeAction = ImeAction.Done,
            onImeAction = { keyboard?.hide() },
            leadingIcon = Icons.Filled.Search,
        )
        Text(
            count,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(vertical = 4.dp).announcedWhenSettled(count),
        )
        LazyColumn(Modifier.heightIn(max = 360.dp)) {
            // First in the list, so it scrolls away and leaves the networks the room.
            item(key = "") {
                Text(
                    stringResource(R.string.known_networks_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            items(matches, key = { it.name }) { n ->
                val address = listOfNotNull(n.host, noTls.takeIf { !n.tls }).joinToString(", ")
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .focusHighlight(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) { onPick(n) }
                        .readsAs("${n.name}, $address")
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                ) {
                    Text(n.name, style = MaterialTheme.typography.bodyLarge)
                    Text(address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
