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

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.focused
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import fail.terrible.dev.heidrun.R
import fail.terrible.dev.heidrun.ui.kit.ButtonStyle
import fail.terrible.dev.heidrun.ui.kit.Heading
import fail.terrible.dev.heidrun.ui.kit.KitButton
import fail.terrible.dev.heidrun.ui.kit.tvInitialFocus

private fun notificationsAllowed(ctx: Context): Boolean =
    if (Build.VERSION.SDK_INT >= 33) {
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    } else {
        NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

/** Android 17's local network permission, which earlier versions don't have (always allowed). */
private const val LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"

private fun localNetworkAllowed(ctx: Context): Boolean =
    Build.VERSION.SDK_INT < 37 ||
        ContextCompat.checkSelfPermission(ctx, LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED

private fun nowPlayingAllowed(ctx: Context): Boolean = fail.terrible.dev.heidrun.NowPlayingReader.hasAccess(ctx)

private fun batteryUnrestricted(ctx: Context): Boolean =
    ctx.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(ctx.packageName) == true

/**
 * Second setup step, after the welcome screen: asks for notifications and explains staying
 * connected in the background. Nothing is asked until the user chooses Allow, so the
 * system prompt never appears before they know what it is for.
 */
@Composable
fun PermissionsScreen(onContinue: () -> Unit) {
    val ctx = LocalContext.current
    var notifAllowed by remember { mutableStateOf(notificationsAllowed(ctx)) }
    var notifDenied by remember { mutableStateOf(false) }
    var batteryAllowed by remember { mutableStateOf(batteryUnrestricted(ctx)) }
    var lanAllowed by remember { mutableStateOf(localNetworkAllowed(ctx)) }
    var lanDenied by remember { mutableStateOf(false) }
    var npAllowed by remember { mutableStateOf(nowPlayingAllowed(ctx)) }
    var floatAllowed by remember { mutableStateOf(FloatingWindow.hasPermission(ctx)) }

    // The user may change any of them in Android's settings and come back.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifAllowed = notificationsAllowed(ctx)
                batteryAllowed = batteryUnrestricted(ctx)
                lanAllowed = localNetworkAllowed(ctx)
                npAllowed = nowPlayingAllowed(ctx)
                floatAllowed = FloatingWindow.hasPermission(ctx)
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val requestNotif = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifAllowed = granted
        // Once refused, Android may not show its prompt again, so offer its settings instead.
        notifDenied = !granted
    }

    val requestLan = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        lanAllowed = granted
        lanDenied = !granted
    }

    val title = stringResource(R.string.perm_title)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .semantics { paneTitle = title }
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(48.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.perm_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))

            PermissionCard(
                title = stringResource(R.string.perm_notif_title),
                description = stringResource(R.string.perm_notif_desc),
                allowed = notifAllowed,
                buttonLabel = stringResource(if (notifDenied) R.string.perm_open_settings else R.string.perm_allow),
                buttonDescription = stringResource(if (notifDenied) R.string.perm_open_settings else R.string.perm_allow_notifications),
                firstFocus = true,
            ) {
                if (Build.VERSION.SDK_INT >= 33 && !notifDenied) {
                    requestNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    ctx.startActivityOrToast(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            PermissionCard(
                title = stringResource(R.string.perm_battery_title),
                description = stringResource(R.string.perm_battery_desc),
                allowed = batteryAllowed,
                buttonLabel = stringResource(R.string.perm_allow),
                buttonDescription = stringResource(R.string.perm_allow_battery),
            ) { requestUnrestrictedBattery(ctx) }
            // Some makers add their own battery limits on top of Android's, so say so before
            // offering the tips, as Tasker does.
            val tipsDescription = stringResource(R.string.battery_phone_tips_cd)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.battery_maker_note),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth(),
            )
            KitButton(label = stringResource(R.string.battery_phone_tips), onClick = {
                    ctx.startActivityOrToast(
                        Intent(Intent.ACTION_VIEW, Uri.parse(dontKillMyAppUrl())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }, description = tipsDescription, style = ButtonStyle.TEXT)
            // Android 17 and later ask separately for reaching devices on the home network. It's
            // also asked for when first needed; here it can be allowed ahead, knowing why.
            if (Build.VERSION.SDK_INT >= 37) {
                Spacer(Modifier.height(16.dp))
                PermissionCard(
                    title = stringResource(R.string.perm_lan_title),
                    description = stringResource(R.string.perm_lan_desc),
                    allowed = lanAllowed,
                    buttonLabel = stringResource(if (lanDenied) R.string.perm_open_settings else R.string.perm_allow),
                    buttonDescription = stringResource(if (lanDenied) R.string.perm_open_settings else R.string.perm_allow_lan),
                ) {
                    if (!lanDenied) {
                        requestLan.launch(LOCAL_NETWORK)
                    } else {
                        // Once refused, Android may not ask again: its app page is where to allow it.
                        ctx.startActivityOrToast(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            }
            // Optional: only /np needs it. Android's page for this one listener, or its list.
            Spacer(Modifier.height(16.dp))
            PermissionCard(
                title = stringResource(R.string.perm_np_title),
                description = stringResource(R.string.perm_np_desc),
                allowed = npAllowed,
                buttonLabel = stringResource(R.string.perm_allow),
                buttonDescription = stringResource(R.string.perm_allow_np),
            ) {
                val component = android.content.ComponentName(ctx, fail.terrible.dev.heidrun.NowPlayingListener::class.java)
                val detail = if (Build.VERSION.SDK_INT >= 30) {
                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component.flattenToString())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                } else null
                val list = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (detail == null || detail.resolveActivity(ctx.packageManager) == null) ctx.startActivityOrToast(list)
                else ctx.startActivityOrToast(detail)
            }
            // Optional: only Open in a floating window needs it. Android's page for Heidrun's.
            Spacer(Modifier.height(16.dp))
            PermissionCard(
                title = stringResource(R.string.perm_float_title),
                description = stringResource(R.string.perm_float_desc),
                allowed = floatAllowed,
                buttonLabel = stringResource(R.string.perm_allow),
                buttonDescription = stringResource(R.string.perm_allow_float),
            ) {
                ctx.startActivityOrToast(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", ctx.packageName, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.perm_later),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
        }

        // Outside the scroll, like the welcome screen's, so it is always on screen.
        KitButton(
            label = stringResource(R.string.welcome_continue),
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
            style = ButtonStyle.FILLED,
            large = true,
        )
    }
}

@Composable
private fun PermissionCard(
    title: String,
    description: String,
    allowed: Boolean,
    buttonLabel: String,
    /** The button's name for the screen reader, saying what it allows. */
    buttonDescription: String = buttonLabel,
    firstFocus: Boolean = false,
    onClick: () -> Unit,
) {
    // Once allowed, the button goes, so the screen reader's focus moves to the new status.
    var wasAllowed by remember { mutableStateOf(allowed) }
    var focusStatus by remember { mutableStateOf(false) }
    LaunchedEffect(allowed) {
        if (allowed && !wasAllowed) {
            focusStatus = true
            kotlinx.coroutines.delay(1000)
            focusStatus = false
        }
        wasAllowed = allowed
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Heading(title, style = MaterialTheme.typography.titleMedium, fontWeight = null)
            Text(description, style = MaterialTheme.typography.bodyMedium)
            val status = stringResource(if (allowed) R.string.perm_allowed else R.string.perm_not_allowed)
            Text(
                status,
                style = MaterialTheme.typography.labelLarge,
                color = if (allowed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics {
                    contentDescription = status
                    if (focusStatus) focused = true
                }
            )
            if (!allowed) {
                KitButton(
                    label = buttonLabel,
                    onClick = onClick,
                    modifier = if (firstFocus) Modifier.tvInitialFocus() else Modifier,
                    description = buttonDescription,
                )
            }
        }
    }
}
