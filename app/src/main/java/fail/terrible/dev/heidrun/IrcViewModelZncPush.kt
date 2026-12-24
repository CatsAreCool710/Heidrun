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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * A ZNC push setup waiting on ZNC: first for *status ListMods, to see whether znc-push is
 * loaded and how, then, if it had to be loaded, for LoadMod's answer.
 */
internal class ZncPushSetup(val mode: ZncPushMode, val checkOnly: Boolean = false) {
    enum class Phase { LISTING, ASKING, LOADING }
    enum class Section { GLOBAL, USER, NETWORK }
    var phase = Phase.LISTING
    /** The ListMods table being read, from the heading before it. */
    var section: Section? = null
    var loadedForUser = false
    var loadedForNetwork = false
    var timer: Job? = null
    /** The prompt asking whether push may be loaded, while one is open. */
    var promptId: Long? = null

    /**
     * One *status line of ListMods, formatting already stripped: a heading, an empty-table line,
     * or a row, which ZNC writes as the module's name in bold, then ": args" when it has some.
     * True once the network's table, which comes last, turns out empty, so the list is done.
     */
    fun readListModsLine(text: String): Boolean {
        when {
            text.startsWith("Global modules:") || text == "No global modules loaded." -> section = Section.GLOBAL
            text.startsWith("User modules:") || text == "Your user has no modules loaded." -> section = Section.USER
            text.startsWith("Network modules:") || text == "This network has no modules loaded." -> section = Section.NETWORK
            text.substringBefore(':').trim() == "push" -> when (section) {
                Section.USER -> loadedForUser = true
                Section.NETWORK -> loadedForNetwork = true
                else -> Unit
            }
        }
        return text == "This network has no modules loaded."
    }
}

/** How long to wait for ZNC to start answering, or for LoadMod's answer. */
private const val ZNC_PUSH_NO_ANSWER_MS = 15_000L
/** ListMods has no last line, so it's taken as done once *status has been quiet this long. */
private const val ZNC_PUSH_LIST_QUIET_MS = 2_000L

/** Said in [netId]'s server buffer, and as a toast for the network settings the button is on. */
internal fun IrcViewModel.zncPushSay(netId: String, text: String) = feedback(text, Feedback.RESULT, netId)

/**
 * A step on the way, such as checking or loading: in the server buffer and spoken, without a
 * toast, as toasts queue and the result's would then come seconds late.
 */
internal fun IrcViewModel.zncPushProgress(netId: String, text: String) = feedback(text, Feedback.PROGRESS, netId)

/** [text], from *status, says ZNC couldn't load [module]. */
internal fun zncLoadFailed(text: String, module: String): Boolean =
    text.startsWith("Unable to load") && Regex("(^|[^A-Za-z0-9_-])" + Regex.escape(module) + "([^A-Za-z0-9_-]|$)").containsMatchIn(text)

/**
 * Start setting up [netId]'s ZNC push module: ask *status which modules are loaded, and carry
 * on from its answer in [onZncPushSetupReply].
 */
internal fun IrcViewModel.startZncPushSetup(netId: String, mode: ZncPushMode, checkOnly: Boolean = false) {
    val c = runtimes[netId]?.client ?: run { zncPushSay(netId, appContext.getString(R.string.vm_not_connected)); return }
    zncPushSetups.remove(netId)?.let { old -> old.timer?.cancel(); dropZncLoadPrompt(old.promptId) }
    val setup = ZncPushSetup(mode, checkOnly)
    zncPushSetups[netId] = setup
    zncPushProgress(netId, appContext.getString(R.string.push_znc_checking))
    armZncPushTimer(netId, setup, ZNC_PUSH_NO_ANSWER_MS)
    launchLogged { c.zncCommand("*status", "ListMods") }
}

private fun IrcViewModel.armZncPushTimer(netId: String, setup: ZncPushSetup, ms: Long) {
    setup.timer?.cancel()
    setup.timer = viewModelScope.launch {
        delay(ms)
        if (zncPushSetups[netId] !== setup) return@launch
        // ListMods has finished once a heading was read and *status went quiet.
        if (setup.phase == ZncPushSetup.Phase.LISTING && setup.section != null) {
            decideZncPush(netId, setup)
        } else {
            zncPushSetups.remove(netId)
            zncPushSay(netId, appContext.getString(R.string.push_znc_no_answer))
        }
    }
}

/**
 * A line from [from] on [netId] while its ZNC push setup waits: ListMods' headings and rows,
 * or LoadMod's answer. Only ZNC's English is understood; anything else ends in the no-answer
 * message, which points to setting it up by hand.
 */
internal fun IrcViewModel.onZncPushSetupReply(netId: String, from: String, raw: String) {
    val setup = zncPushSetups[netId] ?: return
    if (!from.equals("*status", ignoreCase = true)) return
    val text = stripIrcFormatting(raw).trim()
    when (setup.phase) {
        // Waiting for the user to say whether push may be loaded.
        ZncPushSetup.Phase.ASKING -> Unit
        ZncPushSetup.Phase.LISTING -> when {
            setup.readListModsLine(text) -> decideZncPush(netId, setup)
            setup.section != null -> armZncPushTimer(netId, setup, ZNC_PUSH_LIST_QUIET_MS)
        }
        // LoadMod's answer is awaited by the request loadZncPush made.
        ZncPushSetup.Phase.LOADING -> Unit
    }
}

/** With what's loaded known: configure push, load it first, or stop. */
private fun IrcViewModel.decideZncPush(netId: String, setup: ZncPushSetup) {
    setup.timer?.cancel()
    if (setup.checkOnly) { reportZncPush(netId, setup); return }
    if (setup.mode == ZncPushMode.USER) { decideZncPushForAccount(netId, setup); return }
    when {
        // Its settings are shared by every network on the account; changing them from here
        // would point all of them at this one.
        setup.loadedForUser -> {
            zncPushSetups.remove(netId)
            zncPushSay(netId, appContext.getString(R.string.push_znc_user_wide))
        }
        setup.loadedForNetwork -> configureZncPush(netId, setup)
        else -> askOrLoadZncPush(netId, setup)
    }
}

/**
 * Send znc-push its settings. The service goes last: until it's set, znc-push reports an
 * error to *push for every highlight, and with it set before the address, for each one
 * that came in between.
 */
private fun IrcViewModel.configureZncPush(netId: String, setup: ZncPushSetup) {
    setup.timer?.cancel()
    zncPushSetups.remove(netId)
    val c = runtimes[netId]?.client ?: run { zncPushSay(netId, appContext.getString(R.string.vm_not_connected)); return }
    val pm = fail.terrible.dev.heidrun.push.WebPushManager
    val endpoint = pm.zncEndpoint(appContext) ?: run { zncPushSay(netId, appContext.getString(R.string.push_znc_no_answer)); return }
    val s = _state.value.settings
    val forAccount = setup.mode == ZncPushMode.USER
    val uri = zncPushUri(endpoint, pm.zncSecret(appContext), netId, withText = s.zncPushText, zncNetwork = forAccount)
    // The account's own copy is loaded by now, so the per-network ones can go: unloading them
    // sooner would leave push nowhere if the account-wide load failed.
    if (forAccount) unloadZncPushCopies(netId, setup)
    viewModelScope.launch {
        val sent = runCatching {
            c.zncCommand("*push", "set message_uri $uri")
            c.zncCommand("*push", "set message_uri_post yes")
            // Only while no client is connected: Heidrun tells you itself while it is, and a
            // ZNC push has no message id to tell the two apart.
            c.zncCommand("*push", "set client_count_less_than 1")
            // With the text asked for: znc-push cuts {message} to message_length, 100 by
            // default; the length chosen in Settings, 300 unless changed.
            if (s.zncPushText) c.zncCommand("*push", "set message_length ${s.zncPushTextLength.coerceIn(50, 1000)}")
            c.zncCommand("*push", "set service url")
        }.isSuccess
        if (!sent) { zncPushSay(netId, appContext.getString(R.string.vm_not_connected)); return@launch }
        pm.rememberZncUri(appContext, netId, uri)
        recordZncPushMode(netId, setup.mode)
        zncPushSay(netId, appContext.getString(if (forAccount) R.string.push_znc_sent_user else R.string.push_znc_sent))
    }
}
/**
 * For the whole account: znc-push mustn't be loaded both ways, so the network's own copy goes,
 * here and on the account's other connected networks; then push is configured, loaded for the
 * account first if it isn't.
 */
private fun IrcViewModel.decideZncPushForAccount(netId: String, setup: ZncPushSetup) {
    // The copies go only once the account's own is there or agreed to, so declining leaves
    // push as it was.
    if (setup.loadedForUser) configureZncPush(netId, setup) else askOrLoadZncPush(netId, setup)
}

/** The per-network copies of push, here and on the account's other connected networks, unloaded. */
private fun IrcViewModel.unloadZncPushCopies(netId: String, setup: ZncPushSetup) {
    val c = runtimes[netId]?.client ?: return
    val nets = _state.value.networks
    val here = nets.firstOrNull { it.id == netId }
    val group = if (here == null) emptyList() else nets.filter { it.id != netId && it.sameZncAccountAs(here) }
    // An explicit --type: without one, UnloadMod takes push's default, network, and with
    // none loaded there just says so.
    if (setup.loadedForNetwork) launchLogged { c.zncCommand("*status", "UnloadMod --type=network push") }
    val unreachable = mutableListOf<String>()
    for (other in group) {
        val oc = runtimes[other.id]?.client
        if (oc != null && hasLiveConnection(other.id)) {
            launchLogged { oc.zncCommand("*status", "UnloadMod --type=network push") }
        } else if (other.zncPushMode == ZncPushMode.NETWORK) {
            unreachable += other.name
        }
    }
    if (unreachable.isNotEmpty()) {
        zncPushSay(netId, appContext.getString(R.string.push_znc_unload_elsewhere, unreachable.joinToString(", ")))
    }
}

/**
 * Remember how push was set up: for the account, on every profile of it; for one network, on
 * that one, and an account-wide mark left on the others goes, as there's no such load now.
 */
private fun IrcViewModel.recordZncPushMode(netId: String, mode: ZncPushMode) {
    viewModelScope.launch {
        savedOrSaid {
            repo.updateNetworks { nets ->
                val here = nets.firstOrNull { it.id == netId } ?: return@updateNetworks nets
                nets.map { n ->
                    when {
                        n.id == netId -> n.copy(zncPushMode = mode)
                        !n.sameZncAccountAs(here) -> n
                        mode == ZncPushMode.USER -> n.copy(zncPushMode = ZncPushMode.USER)
                        n.zncPushMode == ZncPushMode.USER -> n.copy(zncPushMode = ZncPushMode.NONE)
                        else -> n
                    }
                }
            }
        }
    }
}

/**
 * On connecting to a ZNC network push wasn't set up for: if it was set up for the whole account
 * from another of its networks, this one's covered too, so that's recorded; if only network by
 * network, the server buffer says this one isn't, once a run.
 */
internal fun IrcViewModel.checkZncPushCoverage(netId: String) {
    val nets = _state.value.networks
    val here = nets.firstOrNull { it.id == netId } ?: return
    if (here.zncPushMode != ZncPushMode.NONE) return
    val group = nets.filter { it.id != netId && it.sameZncAccountAs(here) }
    when {
        group.any { it.zncPushMode == ZncPushMode.USER } -> launchLogged("noting push covers a network") {
            repo.updateNetworkProfile(netId) { it.copy(zncPushMode = ZncPushMode.USER) }
        }
        group.any { it.zncPushMode == ZncPushMode.NETWORK } && zncPushReminded.add(netId) -> {
            val names = group.filter { it.zncPushMode == ZncPushMode.NETWORK }.joinToString(", ") { it.name }
            append(serverKey(netId), from = null, text = "*** " + appContext.getString(R.string.push_znc_not_here, names),
                isLocal = true, doNotify = false)
        }
    }
}

/**
 * The commands Set up push notifications would send for [mode], for typing or copying: the
 * module loaded the chosen way, then its settings with the service last. Null without a push
 * address yet.
 */
internal fun IrcViewModel.zncPushCommands(netId: String, mode: ZncPushMode): List<String>? {
    val pm = fail.terrible.dev.heidrun.push.WebPushManager
    val endpoint = pm.zncEndpoint(appContext) ?: return null
    val s = _state.value.settings
    val forAccount = mode == ZncPushMode.USER
    val uri = zncPushUri(endpoint, pm.zncSecret(appContext), netId, withText = s.zncPushText, zncNetwork = forAccount)
    return buildList {
        if (forAccount) {
            add("/msg *status unloadmod --type=network push")
            add("/msg *status loadmod --type=user push")
        } else {
            add("/msg *status loadmod push")
        }
        add("/msg *push set message_uri $uri")
        add("/msg *push set message_uri_post yes")
        add("/msg *push set client_count_less_than 1")
        if (s.zncPushText) add("/msg *push set message_length ${s.zncPushTextLength.coerceIn(50, 1000)}")
        add("/msg *push set service url")
    }
}

/**
 * Write [zncPushCommands] into [netId]'s server buffer, each on a line of its own so it can be
 * copied as it is, after asking the push app for an address if there's none yet.
 */
fun IrcViewModel.showZncPushCommands(netId: String, mode: ZncPushMode) {
    if (!_state.value.settings.webPushEnabled) { zncPushSay(netId, appContext.getString(R.string.push_znc_need_setting)); return }
    val cmds = zncPushCommands(netId, mode)
    if (cmds == null) {
        val pm = fail.terrible.dev.heidrun.push.WebPushManager
        if (!pm.registerZnc(appContext)) { zncPushSay(netId, appContext.getString(R.string.setting_webpush_no_distributor)); return }
        pendingZncPushCommands[netId] = mode
        zncPushSay(netId, appContext.getString(R.string.push_znc_asking))
        return
    }
    val key = serverKey(netId)
    zncPushSay(netId, appContext.getString(
        if (mode == ZncPushMode.USER) R.string.push_znc_commands_intro_user else R.string.push_znc_commands_intro))
    for (cmd in cmds) append(key, from = null, text = cmd, isLocal = true, doNotify = false)
}

/**
 * Ask ZNC how its push module is loaded for [netId], say so, and correct what's recorded here,
 * for one set up, changed or removed outside Heidrun.
 */
fun IrcViewModel.checkZncPush(netId: String) = startZncPushSetup(netId, ZncPushMode.NETWORK, checkOnly = true)

private fun IrcViewModel.reportZncPush(netId: String, setup: ZncPushSetup) {
    zncPushSetups.remove(netId)
    val found = when {
        setup.loadedForUser -> ZncPushMode.USER
        setup.loadedForNetwork -> ZncPushMode.NETWORK
        else -> ZncPushMode.NONE
    }
    zncPushSay(netId, appContext.getString(when (found) {
        ZncPushMode.USER -> R.string.push_znc_check_user
        ZncPushMode.NETWORK -> R.string.push_znc_check_network
        ZncPushMode.NONE -> R.string.push_znc_check_none
    }))
    setZncPushMode(netId, found)
}

/** Record [mode] for [netId]; for the whole account, or its removal, on all the account's profiles that had it. */
private fun IrcViewModel.setZncPushMode(netId: String, mode: ZncPushMode) {
    viewModelScope.launch {
        savedOrSaid {
            repo.updateNetworks { nets ->
                val here = nets.firstOrNull { it.id == netId } ?: return@updateNetworks nets
                val wasUser = here.zncPushMode == ZncPushMode.USER
                nets.map { n ->
                    when {
                        n.id == netId -> n.copy(zncPushMode = mode)
                        !n.sameZncAccountAs(here) -> n
                        mode == ZncPushMode.USER -> n.copy(zncPushMode = ZncPushMode.USER)
                        wasUser && n.zncPushMode == ZncPushMode.USER -> n.copy(zncPushMode = ZncPushMode.NONE)
                        else -> n
                    }
                }
            }
        }
    }
}

/** Ask znc-push to send a test, its own way of checking a push gets through. */
fun IrcViewModel.testZncPush(netId: String) {
    val c = runtimes[netId]?.client ?: run { zncPushSay(netId, appContext.getString(R.string.vm_not_connected)); return }
    speakRepliesFrom(netId, "*push")
    launchLogged { c.zncCommand("*push", "send test") }
    zncPushSay(netId, appContext.getString(R.string.push_znc_test_sent))
}

/**
 * Push turned off: ZNC's push module, where Heidrun pointed it at this phone, would go on posting
 * who mentioned you and where, readable by the push server, to an address that's gone. It's
 * unloaded as it was loaded, on [only] or each connected network; one not connected, when it
 * next connects. One you set up yourself, pointed elsewhere, is left alone.
 */
internal fun IrcViewModel.stopZncPush(only: String? = null) {
    val pm = fail.terrible.dev.heidrun.push.WebPushManager
    val done = ArrayList<fail.terrible.dev.heidrun.data.NetworkProfile>()
    for (n in _state.value.networks) {
        if (only != null && n.id != only) continue
        if (n.zncPushMode == ZncPushMode.NONE || pm.zncUriSent(appContext, n.id) == null || !hasLiveConnection(n.id)) continue
        // The account's copy once, however many of its networks are connected.
        if (n.zncPushMode == ZncPushMode.USER && done.any { it.zncPushMode == ZncPushMode.USER && it.sameZncAccountAs(n) }) continue
        done += n
        turnOffZncPush(n.id)
    }
}

/** Unload ZNC's push module the way it was loaded for [netId], and record that it's off. */
fun IrcViewModel.turnOffZncPush(netId: String) {
    val c = runtimes[netId]?.client ?: run { zncPushSay(netId, appContext.getString(R.string.vm_not_connected)); return }
    val here = _state.value.networks.firstOrNull { it.id == netId }
    val forAccount = here?.zncPushMode == ZncPushMode.USER
    launchLogged { c.zncCommand("*status", "UnloadMod --type=${if (forAccount) "user" else "network"} push") }
    // Not Heidrun's to unload again, should you load it yourself later.
    val pm = fail.terrible.dev.heidrun.push.WebPushManager
    pm.forgetZncUri(appContext, netId)
    if (forAccount && here != null) {
        for (n in _state.value.networks) if (n.sameZncAccountAs(here)) pm.forgetZncUri(appContext, n.id)
    }
    zncPushSay(netId, appContext.getString(if (forAccount) R.string.push_znc_off_user else R.string.push_znc_off))
    setZncPushMode(netId, ZncPushMode.NONE)
}

/**
 * Push isn't loaded: nothing is loaded on ZNC without the user's say, so ask first, unless Load
 * ZNC's push module without asking is on.
 */
private fun IrcViewModel.askOrLoadZncPush(netId: String, setup: ZncPushSetup) {
    if (_state.value.settings.zncAutoLoadPush) { loadZncPush(netId, setup); return }
    setup.timer?.cancel()
    setup.phase = ZncPushSetup.Phase.ASKING
    val prompt = ZncLoadPrompt(netId, "push", forAccount = setup.mode == ZncPushMode.USER)
    setup.promptId = prompt.id
    _state.update { it.copy(zncLoadPrompts = it.zncLoadPrompts + prompt) }
}

/** Load push the way it's being set up, then wait for ZNC's answer. */
internal fun IrcViewModel.loadZncPush(netId: String, setup: ZncPushSetup) {
    val c = runtimes[netId]?.client ?: run {
        zncPushSetups.remove(netId)
        zncPushSay(netId, appContext.getString(R.string.vm_not_connected))
        return
    }
    val forAccount = setup.mode == ZncPushMode.USER
    setup.promptId = null
    setup.timer?.cancel()
    setup.phase = ZncPushSetup.Phase.LOADING
    zncPushProgress(netId, appContext.getString(if (forAccount) R.string.push_znc_loading_user else R.string.push_znc_loading))
    // A plain LoadMod loads znc-push for this network, its default.
    launchLogged { c.zncCommand("*status", if (forAccount) "LoadMod --type=user push" else "LoadMod push") }
    // Only for this setup: a newer one started meanwhile isn't settled by its answer.
    val current = { zncPushSetups[netId] === setup }
    awaitBouncer(
        netId,
        listOf(
            BouncerReply("*status", startsWith("Loaded module push")) { if (current()) configureZncPush(netId, setup) },
            BouncerReply("*status", { zncLoadFailed(it, "push") }) { text ->
                if (current()) {
                    zncPushSetups.remove(netId)
                    zncPushSay(netId, appContext.getString(R.string.push_znc_load_failed, text))
                }
            },
        ),
        timeoutMs = ZNC_PUSH_NO_ANSWER_MS,
        onTimeout = {
            if (current()) {
                zncPushSetups.remove(netId)
                zncPushSay(netId, appContext.getString(R.string.push_znc_no_answer))
            }
        },
    )
}

/**
 * The answer to [ZncLoadPrompt]: load the module and carry on, or leave ZNC as it is and say what
 * wasn't done. With [dontAsk], that module is loaded without asking from now on.
 */
fun IrcViewModel.answerZncLoad(promptId: Long, allow: Boolean, dontAsk: Boolean) {
    val p = _state.value.zncLoadPrompts.firstOrNull { it.id == promptId } ?: return
    dropZncLoadPrompt(promptId)
    if (allow && dontAsk) updateSettings {
        if (p.module == "push") copy(zncAutoLoadPush = true) else copy(zncAutoLoadControlpanel = true)
    }
    when (p.module) {
        "push" -> {
            // Only the setup the prompt was opened for, still waiting on it.
            val setup = zncPushSetups[p.netId]?.takeIf { it.promptId == p.id && it.phase == ZncPushSetup.Phase.ASKING } ?: return
            if (allow) loadZncPush(p.netId, setup) else {
                zncPushSetups.remove(p.netId)
                zncPushSay(p.netId, appContext.getString(R.string.push_znc_not_loaded))
            }
        }
        "controlpanel" -> {
            val q = zncControlpanelQueues[p.netId]?.takeIf { it.promptId == p.id } ?: return
            zncControlpanelQueues.remove(p.netId)
            if (allow) { loadZncControlpanel(p.netId, q); return }
            zncPushSay(p.netId, appContext.getString(q.say(R.string.znc_cp_not_loaded, R.string.znc_cp_server_not_loaded)))
        }
    }
}

/** Close the load prompt [id], if it's still open. */
internal fun IrcViewModel.dropZncLoadPrompt(id: Long?) {
    if (id == null) return
    _state.update { st -> st.copy(zncLoadPrompts = st.zncLoadPrompts.filterNot { it.id == id }) }
}

/**
 * The push app gave this phone a new address: point ZNC push at it, on each connected network
 * it's set up for, or pushes would keep going to the old one and stop arriving. A network that
 * wasn't connected then is told when it next connects, [only] it: what each was last told is
 * kept, so one that has the address already isn't told again.
 */
internal fun IrcViewModel.repointZncPush(only: String? = null) {
    val pm = fail.terrible.dev.heidrun.push.WebPushManager
    val endpoint = pm.zncEndpoint(appContext) ?: return
    val s = _state.value.settings
    for (n in _state.value.networks) {
        if (only != null && n.id != only) continue
        if (n.zncPushMode == ZncPushMode.NONE || !hasLiveConnection(n.id) || n.id in pendingZncPushSetup) continue
        val c = runtimes[n.id]?.client ?: continue
        val uri = zncPushUri(endpoint, pm.zncSecret(appContext), n.id, withText = s.zncPushText, zncNetwork = n.zncPushMode == ZncPushMode.USER)
        if (pm.zncUriSent(appContext, n.id) == uri) continue
        launchLogged {
            c.zncCommand("*push", "set message_uri $uri")
            pm.rememberZncUri(appContext, n.id, uri)
        }
    }
}
