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

import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import fail.terrible.dev.heidrun.ui.AppRoot
import fail.terrible.dev.heidrun.ui.FloatingWindow

class MainActivity : ComponentActivity() {

    private lateinit var vm: IrcViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Edge-to-edge
        // Android 15+ enforces edge-to-edge for apps targeting SDK 35. For older Android versions, we
        // opt-in by drawing behind system bars and letting Compose handle insets.
        configureEdgeToEdgeCompat()

        vm = (application as HeidrunApp).ircViewModel
        // A recreated activity still carries the intent it was first started with; acting on it
        // again would repeat a notification action such as Quit.
        if (savedInstanceState == null) processIntent(intent)
        // Brought back after Android ended Heidrun: the screen it was on, before anything is shown.
        savedInstanceState?.getBundle(KEPT_SCREEN_STATE)?.let { vm.reopenScreen(it) }

        // Keep the screen on, as the setting has it.
        lifecycleScope.launch {
            vm.keepScreenOnNow.collect { on ->
                if (on) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }

        setContent {
            AppRoot(
                vm,
                // Ends once every network has sent its QUIT, so the quit message gets out.
                onExit = { vm.exitApp() },
            )
        }
    }

    /**
     * Show or hide the floating overlay, asking for the permission when it is missing. The overlay
     * lives on the application context so it outlasts this activity, so nothing passed to it may
     * hold the activity.
     */
    fun toggleFloatingWindow() {
        val app = applicationContext
        if (FloatingWindow.isShowing) {
            FloatingWindow.hide(app)
            return
        }
        if (!FloatingWindow.hasPermission(this)) {
            android.widget.Toast.makeText(
                this, getString(R.string.float_needs_permission), android.widget.Toast.LENGTH_LONG
            ).show()
            FloatingWindow.requestPermission(this)
            return
        }
        FloatingWindow.show(app, vm) {
            app.startActivity(
                android.content.Intent(app, MainActivity::class.java)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        moveTaskToBack(true)
    }

    /**
     * The chat's keys in Android's keyboard shortcuts list (Meta+/), as Google's own apps list
     * theirs, so they can be found without opening settings. Built from the keys chosen in
     * settings, so a changed key shows as it is and one turned off isn't listed.
     */
    override fun onProvideKeyboardShortcuts(
        data: MutableList<android.view.KeyboardShortcutGroup>,
        menu: android.view.Menu?,
        deviceId: Int,
    ) {
        super.onProvideKeyboardShortcuts(data, menu, deviceId)
        if (!::vm.isInitialized) return
        val settings = vm.state.value.settings
        val items = ChatAction.entries.mapNotNull { action ->
            val combo = settings.keyFor(action) ?: return@mapNotNull null
            var mods = 0
            if (combo.ctrl) mods = mods or android.view.KeyEvent.META_CTRL_ON
            if (combo.alt) mods = mods or android.view.KeyEvent.META_ALT_ON
            if (combo.shift) mods = mods or android.view.KeyEvent.META_SHIFT_ON
            if (combo.meta) mods = mods or android.view.KeyEvent.META_META_ON
            android.view.KeyboardShortcutInfo(getString(action.labelRes), combo.keyCode, mods)
        }
        if (items.isNotEmpty()) data.add(android.view.KeyboardShortcutGroup(getString(R.string.app_name), items))
    }

    @Suppress("DEPRECATION")
    private fun configureEdgeToEdgeCompat() {
        // Prefer the platform API (API 30+). Avoid WindowCompat.enableEdgeToEdge()/setDecorFitsSystemWindows()
        // to prevent Play Console's Android 15 "deprecated edge-to-edge APIs/parameters" warning.
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
        } else {
            // Pre-R: layout behind status/nav bars using legacy flags.
            window.decorView.systemUiVisibility =
                window.decorView.systemUiVisibility or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }

    
    private fun processIntent(intent: android.content.Intent?) {
        if (intent == null) return
        // Reopening from Recents replays the original launch intent.
        if (intent.flags and android.content.Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val action = intent.getStringExtra(NotificationHelper.EXTRA_ACTION)
            ?.takeIf { NotificationHelper.hasActionToken(this, intent) }
        when (action) {
            NotificationHelper.ACTION_QUIT -> vm.disconnectAll()
            NotificationHelper.ACTION_JOIN -> {
                val net = intent.getStringExtra(NotificationHelper.EXTRA_NETWORK_ID)
                val chan = intent.getStringExtra(NotificationHelper.EXTRA_JOIN_CHANNEL)
                if (net != null && chan != null) vm.joinFromNotification(net, chan)
            }
            NotificationHelper.ACTION_EXIT -> vm.exitApp()
        }
        vm.handleIntent(intent)
    }


    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::vm.isInitialized) outState.putBundle(KEPT_SCREEN_STATE, vm.keptScreen())
    }

    override fun onDestroy() {
        // Swiped away from Recents: Android finishes this window, and the task has already gone
        // from Recents. With Keep the connection alive off no service runs to be told, so this is
        // what's told. Back on Android 11 and older finishes it too, but leaves the task there.
        if (isFinishing && !isChangingConfigurations && ::vm.isInitialized && !taskInRecents()) {
            vm.onSwipedAway()
        }
        // This window's editor goes with it, so what's typed in its passwords is let go of; made
        // again for a change of font size or language, it's kept for the new one.
        if (isFinishing && ::vm.isInitialized) vm.networkEditSecrets.drop()
        super.onDestroy()
    }

    /** Whether this window's task is still in Recents; when it can't be told, taken as so. */
    private fun taskInRecents(): Boolean = runCatching {
        val am = getSystemService(android.app.ActivityManager::class.java)
        am.appTasks.any { task -> runCatching { task.taskInfo?.let(::idOf) == taskId }.getOrDefault(false) }
    }.getOrDefault(true)

    /** A task's number: TaskInfo.taskId from Android 10, and before it the same number as id. */
    private fun idOf(info: android.app.ActivityManager.RecentTaskInfo): Int =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) info.taskId
        else @Suppress("DEPRECATION") info.id

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        processIntent(intent)
    }

    companion object {
        /** The screen Heidrun is on, in the saved state (see keptScreen). */
        internal const val KEPT_SCREEN_STATE = "fail.terrible.dev.heidrun.screen"
    }
}