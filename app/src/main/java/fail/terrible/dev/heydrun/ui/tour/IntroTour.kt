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

package fail.terrible.dev.heydrun.ui.tour

import android.content.Context
import fail.terrible.dev.heydrun.AppScreen
import fail.terrible.dev.heydrun.R


enum class IntroTourActionId { ADD_SUPPORT_NETWORK }

data class IntroTourAction(
    val id: IntroTourActionId,
    val label: String,
    val fallbackOnly: Boolean = false,
)
data class IntroTourStep(
    val screen: AppScreen,
    val target: TourTarget? = null,
    // Used when [target] is not currently present (e.g. user removed a default item)
    val fallbackTarget: TourTarget? = null,
    val title: String,
    val body: String,
    // copy to show when we fall back away from [target].
    val fallbackBody: String? = null,
    val action: IntroTourAction? = null,
    /** What the user is asked to do; the step goes on once it's done. Null: read, then Next. */
    val waitFor: TourEvent? = null,
    /** Left out on a wide screen, where the buffer list is always shown. */
    val skipWhenWide: Boolean = false,
)

/**
 * Build the intro tour with localised strings.
 * Falls back to English defaults when called without a context.
 */
fun buildIntroTour(context: Context? = null): List<IntroTourStep> {
    fun s(resId: Int, fallback: String): String = context?.getString(resId) ?: fallback

    return listOf(
        // 1. Networks list — the FAB to add a server
        IntroTourStep(
            screen = AppScreen.NETWORKS,
            target = TourTarget.NETWORKS_ADD_FAB,
            title  = s(R.string.tour_add_network_title, "Your networks"),
            body   = s(R.string.tour_add_network_body,
                "Add network, at the bottom right, adds a server; choose a network in the list to change it. Heydrun comes with a few to start with."),
        ),
        // 2. Networks list — the Connect button
        IntroTourStep(
            screen = AppScreen.NETWORKS,
            target = TourTarget.NETWORKS_CONNECT_BUTTON,
            title  = s(R.string.tour_connect_title, "Connect"),
            body   = s(R.string.tour_connect_body,
                "Choose Connect beside a network to connect to it. You can be connected to several networks at once."),
        ),
        // 3-7. Chat, done for real: each step waits until the user has done what it asks.
        IntroTourStep(
            screen = AppScreen.CHAT,
            target = TourTarget.CHAT_DRAWER_BUTTON,
            title  = s(R.string.tour_switcher_title, "Buffer list"),
            body   = s(R.string.tour_switcher_body,
                "Open the list of your buffers with Buffer list, the button at the top left."),
            waitFor = TourEvent.DRAWER_OPENED,
            skipWhenWide = true,
        ),
        IntroTourStep(
            screen = AppScreen.CHAT,
            target = TourTarget.CHAT_BUFFER_DRAWER,
            title  = s(R.string.tour_close_list_title, "Close the list"),
            body   = s(R.string.tour_close_list_body, "Close the list again: press Back, or swipe it to the left."),
            waitFor = TourEvent.DRAWER_CLOSED,
            skipWhenWide = true,
        ),
        IntroTourStep(
            screen = AppScreen.CHAT,
            target = TourTarget.CHAT_INPUT,
            title  = s(R.string.tour_send_title, "Type a message"),
            body   = s(R.string.tour_send_body,
                "Type something in the message field at the bottom. Nothing is sent until you choose Send."),
            waitFor = TourEvent.INPUT_TYPED,
        ),
        IntroTourStep(
            screen = AppScreen.CHAT,
            target = TourTarget.CHAT_OVERFLOW_BUTTON,
            title  = s(R.string.tour_more_title, "More actions"),
            body   = s(R.string.tour_more_body, "Open More actions, the button at the top right."),
            waitFor = TourEvent.OVERFLOW_OPENED,
        ),
        IntroTourStep(
            screen = AppScreen.CHAT,
            title  = s(R.string.tour_more_title, "More actions"),
            body   = s(R.string.tour_close_more_body, "Close the menu with Back."),
            waitFor = TourEvent.OVERFLOW_CLOSED,
        ),
        // 6. Settings — appearance section
        IntroTourStep(
            screen = AppScreen.SETTINGS,
            target = TourTarget.SETTINGS_APPEARANCE_SECTION,
            title  = s(R.string.tour_settings_title, "Appearance & settings"),
            body   = s(R.string.tour_settings_body,
                "Choose a theme, adjust font size, tweak notification sounds, privacy options, " +
                "and much more. Changes apply instantly — no restart needed."),
        ),
        // 6b. Settings — what there is for screen readers and keyboards
        IntroTourStep(
            screen = AppScreen.SETTINGS,
            title  = s(R.string.tour_a11y_title, "Screen readers and keyboards"),
            body   = s(R.string.tour_a11y_body,
                "Settings, Accessibility can read new messages aloud, play sounds or vibrate, and say who's typing. " +
                "With a keyboard, Ctrl+Shift+1 to Ctrl+Shift+0 read recent messages, Ctrl+Shift+A goes to the next buffer " +
                "with activity, and /set changes any setting. The user guide lists everything."),
        ),
        // 7. Transfers — enable DCC toggle
        IntroTourStep(
            screen = AppScreen.TRANSFERS,
            target = TourTarget.TRANSFERS_ENABLE_DCC,
            title  = s(R.string.tour_dcc_title, "File transfers (DCC)"),
            body   = s(R.string.tour_dcc_body,
                "Enable DCC to send and receive files directly between users. " +
                "If you're behind a router, Passive DCC avoids port-forwarding headaches."),
        ),
        // 8. Transfers — pick file button
        IntroTourStep(
            screen = AppScreen.TRANSFERS,
            target = TourTarget.TRANSFERS_PICK_FILE,
            title  = s(R.string.tour_send_file_title, "Send a file"),
            body   = s(R.string.tour_send_file_body,
                "Enter the target nick, then pick a file from storage. " +
                "Incoming DCC offers also arrive here — accept or reject them from this screen."),
        ),
        // 9. Networks — Stormux support channel
        IntroTourStep(
            screen = AppScreen.NETWORKS,
            target = TourTarget.NETWORKS_SUPPORT_ITEM,
            fallbackTarget = TourTarget.NETWORKS_ADD_FAB,
            title  = s(R.string.tour_support_title, "Need help?"),
            body   = s(R.string.tour_support_body,
                "Connect to Stormux and join #heydrun for support, feature requests, " +
                "or just to chat with other Heydrun users."),
            fallbackBody = s(R.string.tour_support_fallback,
                "Stormux isn't in your list yet — tap Add Stormux to add it, " +
                "then connect and join #heydrun for support."),
            action = IntroTourAction(
                IntroTourActionId.ADD_SUPPORT_NETWORK,
                s(R.string.tour_support_action, "Add Stormux"),
                fallbackOnly = true,
            ),
        ),
        // 10. Settings — replay tour button
        IntroTourStep(
            screen = AppScreen.SETTINGS,
            target = TourTarget.SETTINGS_RUN_TOUR,
            title  = s(R.string.tour_replay_title, "Replay this tour"),
            body   = s(R.string.tour_replay_body,
                "You can run the walkthrough again any time from Settings, under Intro tour. Choose Done to finish."),
        ),
    )
}