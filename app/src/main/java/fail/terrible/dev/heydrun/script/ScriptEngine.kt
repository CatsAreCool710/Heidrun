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

package fail.terrible.dev.heydrun.script

class ScriptEngine(
    private val host: ScriptHost,
    private val backend: ScriptBackend,
) {
    var budget: Budget = Budget(maxInstructions = 2_000_000, maxMillis = 250)

    /** event name (upper-case) -> ordered opaque handler tokens. Owned here, run by the backend. */
    private val eventHandlers = LinkedHashMap<String, MutableList<Any>>()
    /** lower-case command name -> handler token. */
    private val commandHandlers = LinkedHashMap<String, Any>()

    private var started = false

    // The network/buffer of the event currently being dispatched. echo/msg/raw and raised
    // signals route to THIS context instead of the active window, so a handler triggered by a
    // message on network A always writes back to network A even if the user is looking at B.
    // Every call into the engine is made on the main thread, so plain fields are safe here.
    private var curNet: String? = null
    private var curBuf: String? = null

    private inline fun <T> withCtx(network: String?, buffer: String?, block: () -> T): T {
        val pn = curNet; val pb = curBuf
        curNet = network?.ifBlank { null } ?: pn
        curBuf = buffer?.ifBlank { null } ?: pb
        try { return block() } finally { curNet = pn; curBuf = pb }
    }

    /**
     * Run [block] so a script's failure never reaches the app: exceptions and StackOverflowError
     * are logged to the script log and [fallback] returned. Other Errors (OutOfMemoryError and so
     * on) propagate, since they mean the process is unhealthy.
     */
    private inline fun <T> guarded(what: String, fallback: T, block: () -> T): T =
        try {
            block()
        } catch (e: StackOverflowError) {
            host.echo(curNet, curBuf, null, "*** script $what: too deeply nested")
            fallback
        } catch (e: Error) {
            throw e
        } catch (e: Throwable) {
            host.echo(curNet, curBuf, null,
                "*** script $what: ${e.message ?: e.javaClass.simpleName}")
            fallback
        }

    /** File extension scripts use for this backend (so ScriptStore can filter). */
    val scriptExtension: String get() = backend.scriptExtension

    // ---- lifecycle ----------------------------------------------------------

    fun start() {
        if (started) return
        backend.start(callbacks, budget)
        started = true
    }

    /**
     * Bumped on every reload and shutdown. Timers, HTTP requests and file picks capture it when
     * started and are dropped on completion if it has changed, so a reloaded script never gets the
     * callbacks its previous copy scheduled.
     */
    @Volatile private var generation = 0

    fun shutdown() {
        generation++
        namedTimers.clear()
        eventHandlers.clear()
        commandHandlers.clear()
        backend.shutdown()
        // The host owns the threads that run timers and HTTP, so stopping the backend alone
        // leaves them running for the life of the process.
        runCatching { host.shutdown() }
        started = false
    }

    /** Load a script; returns null on success or an error message for the Scripts UI. */
    fun loadScript(name: String, source: String): String? {
        if (!started) start()
        return backend.loadScript(name, source)
    }

    /** Full reload: drop handlers + the interpreter scope, then re-init. Caller re-loads scripts after. */
    fun resetHandlers() {
        generation++
        namedTimers.clear()
        eventHandlers.clear()
        commandHandlers.clear()
        backend.reset()
    }

    // ---- dispatch entry points (called from IrcViewModel) -------------------

    fun onText(ev: TextEvent): TextResult {
        if (!started) return TextResult(ev.text, false)
        val name = if (ev.isAction) "ACTION" else "TEXT"
        val handlers = eventHandlers[name] ?: return TextResult(ev.text, false)
        if (handlers.isEmpty()) return TextResult(ev.text, false)
        // The message is passed through unchanged when a handler fails, so a broken script
        // cannot silently swallow what someone said.
        return guarded("text handler", TextResult(ev.text, false)) {
            withCtx(ev.network, ev.buffer) {
                backend.dispatchTransform(
                    handlers,
                    EventData(
                        network = ev.network, buffer = ev.buffer, from = ev.from, text = ev.text,
                        isAction = ev.isAction, isPrivate = ev.isPrivate, isMine = ev.isMine,
                    ),
                )
            }
        }
    }

    fun onNumeric(ev: NumericEvent): TextResult {
        if (!started) return TextResult(ev.text, false)
        val handlers = eventHandlers["NUMERIC"] ?: return TextResult(ev.text, false)
        if (handlers.isEmpty()) return TextResult(ev.text, false)
        return guarded("numeric handler", TextResult(ev.text, false)) {
            withCtx(ev.network, ev.buffer) {
                backend.dispatchTransform(
                    handlers,
                    EventData(
                        network = ev.network, buffer = ev.buffer, text = ev.text,
                        fields = mapOf("code" to ev.code, "whois" to ev.isWhoisReply.toString()),
                    ),
                )
            }
        }
    }

    fun onInput(ev: InputEvent): TextResult {
        if (!started) return TextResult(ev.text, false)
        val handlers = eventHandlers["INPUT"] ?: return TextResult(ev.text, false)
        if (handlers.isEmpty()) return TextResult(ev.text, false)
        return guarded("input handler", TextResult(ev.text, false)) {
            withCtx(ev.network, ev.buffer) {
                backend.dispatchTransform(
                    handlers,
                    EventData(
                        network = ev.network, buffer = ev.buffer, text = ev.text,
                        fields = mapOf("iscmd" to ev.text.trimStart().startsWith("/").toString()),
                    ),
                )
            }
        }
    }

    /**
     * SPEAK, just before a line is read aloud: a handler can `rewrite` what's said, or `halt` to
     * say nothing. The line still shows as it was.
     */
    fun onSpeak(network: String?, buffer: String?, from: String?, text: String, isPrivate: Boolean, isMine: Boolean = false): TextResult {
        if (!started) return TextResult(text, false)
        val handlers = eventHandlers["SPEAK"] ?: return TextResult(text, false)
        if (handlers.isEmpty()) return TextResult(text, false)
        return guarded("speak handler", TextResult(text, false)) {
            withCtx(network, buffer) {
                backend.dispatchTransform(
                    handlers,
                    EventData(network = network.orEmpty(), buffer = buffer.orEmpty(), from = from, text = text, isPrivate = isPrivate, isMine = isMine),
                )
            }
        }
    }

    fun hasCommand(name: String): Boolean = commandHandlers.containsKey(name.lowercase())

    /**
     * Names of every command a loaded script registered (each script `alias` becomes one). Used to
     * surface user-facing script commands (e.g. /tr) in the command-hint chips. Internal helper
     * aliases conventionally contain '_' and are filtered out by the caller.
     */
    fun commandNames(): List<String> = commandHandlers.keys.toList()

    fun runCommand(name: String, args: String, network: String?, buffer: String?): Boolean {
        val h = commandHandlers[name.lowercase()] ?: return false
        guarded("/$name", Unit) { withCtx(network, buffer) { backend.runCommand(h, args, network, buffer) } }
        return true
    }

    /** Set the global [name] to [value], as a script option switched on the Scripts screen. */
    fun setGlobal(name: String, value: String) { if (started) backend.setVar(name, value) }

    /** What [expr] works out to, as a script would, for /hexeval; a failure is said as for a script. */
    fun evaluate(expr: String, network: String?, buffer: String?): String {
        if (!started) start()
        return guarded("/hexeval", "") { withCtx(network, buffer) { backend.evaluate(expr, network.orEmpty(), buffer.orEmpty()) } }
    }

    /** Generic notify event (JOIN/PART/QUIT/NOTICE/...). Wire from the matching handleEvent branches. */
    fun dispatch(eventName: String, event: EventData) {
        if (!started) return
        val handlers = eventHandlers[eventName.uppercase()] ?: return
        if (handlers.isEmpty()) return
        guarded("$eventName handler", Unit) {
            withCtx(event.network, event.buffer) { backend.dispatchNotify(handlers, event) }
        }
    }

    // ---- the host API as the backend sees it --------------------------------

    private val callbacks = object : EngineCallbacks {
        override fun registerEvent(eventName: String, handler: Any) {
            eventHandlers.getOrPut(eventName.uppercase()) { mutableListOf() }.add(handler)
        }
        override fun registerCommand(name: String, handler: Any) {
            commandHandlers[name.trimStart('/').lowercase()] = handler
        }

        override fun echo(buffer: String?, from: String?, text: String) =
            host.echo(curNet, buffer ?: curBuf, from, text)
        override fun sendMessage(target: String, text: String) =
            host.sendMessage(curNet, target, text)
        override fun sendRaw(line: String) = host.sendRaw(curNet, line)
        override fun setting(key: String): String? = host.getSetting(key)
        override fun nick(): String? = host.nick(curNet)
        override fun ircList(name: String, args: List<String>): List<String> = host.ircList(curNet, name, args)
        override fun ircValue(name: String, args: List<String>): String = host.ircValue(curNet, name, args)
        override fun log(message: String) = host.logDebug(curNet, message)

        override fun httpGet(
            url: String,
            headers: Map<String, String>,
            onResult: (HttpResult) -> Unit,
        ) = doHttp(ScriptHttpRequest(url = url, method = "GET", headers = headers), onResult)

        override fun httpPost(
            url: String,
            body: String,
            contentType: String?,
            headers: Map<String, String>,
            onResult: (HttpResult) -> Unit,
        ) = doHttp(
            ScriptHttpRequest(
                url = url, method = "POST", body = body,
                contentType = contentType, headers = headers,
            ),
            onResult,
        )

        override fun mediaPick(
            mimeFilter: String,
            owner: String,
            userInitiated: Boolean,
            onResult: (MediaRef?) -> Unit,
        ) {
            val gen = generation
            host.mediaPick(curNet, curBuf, mimeFilter, owner, userInitiated) { ref ->
                host.runOnScriptThread {
                    if (gen == generation) onResult(ref?.let { MediaRef(it.token, it.name, it.mime, it.size) })
                }
            }
        }

        override fun mediaUpload(
            url: String,
            token: String,
            field: String?,
            headers: Map<String, String>,
            formFields: Map<String, String>,
            owner: String,
            onResult: (HttpResult) -> Unit,
        ) {
            if (!host.isNetworkAllowed(url)) {
                host.runOnScriptThread { onResult(HttpResult(false, 0, "", "network not permitted: $url")) }
                return
            }
            val gen = generation
            host.mediaUpload(ScriptUploadRequest(url, token, field, headers, formFields, owner)) { resp ->
                host.runOnScriptThread {
                    if (gen == generation) onResult(HttpResult(resp.ok, resp.status, resp.body, resp.error, resp.location))
                }
            }
        }

        override fun raiseEvent(eventName: String, fields: Map<String, String>, args: List<String>) {
            // Re-enter the normal dispatch path so SIGNAL handlers run like any event. The
            // originating network/buffer travels in reserved __net/__buf (set by async callbacks
            // and timers); otherwise inherit the current dispatch context; finally fall back to the
            // active window. This keeps a translation/reply on the network its request came from.
            val net = fields["__net"]?.ifBlank { null } ?: curNet ?: host.activeNetwork()
            val buf = fields["__buf"]?.ifBlank { null } ?: curBuf ?: host.activeBuffer()
            val owner = fields["__owner"]?.ifBlank { null }
            val clean = if (fields.keys.any { it.startsWith("__") }) fields.filterKeys { !it.startsWith("__") } else fields
            dispatch(
                eventName,
                EventData(
                    network = net.orEmpty(),
                    buffer = buf.orEmpty(),
                    fields = clean,
                    args = args,
                    owner = owner,
                ),
            )
        }

        // curNet/curBuf, not null: every other callback here is already origin-scoped, and passing
        // null made the host treat every script command as "the active buffer". A handler firing on
        // network A then executed against whatever the user happened to be looking at on network B,
        // which is exactly what the class comment above says must never happen. It also meant the
        // host's own cross-network guard could never fire, because network was always null.
        override fun appCommand(line: String) = host.appCommand(curNet, curBuf, line)

        // With the network and buffer the script is running in, so notify opens that one.
        override fun uiIntent(kind: String, args: List<String>) = host.uiIntent(kind, args, curNet, curBuf)

        override fun mountView(view: ScriptView) = host.mountView(view)

        override fun capability(name: String, args: List<String>): String = host.capability(name, args)

        override fun scheduleSignal(delayMs: Long, signal: String, args: List<String>) {
            // Host owns the timer; capture the scheduling context now so the delayed signal fires
            // back on the same network/buffer even if the active window has changed by then.
            val net = curNet; val buf = curBuf
            val gen = generation
            host.postDelayed(delayMs) {
                if (gen != generation) return@postDelayed
                val f = HashMap<String, String>(2)
                net?.let { f["__net"] = it }; buf?.let { f["__buf"] = it }
                raiseEvent("SIGNAL:${signal.uppercase()}", f, args)
            }
        }

        override fun scheduleTimer(name: String, delayMs: Long, times: Int, signal: String, args: List<String>): Boolean {
            if (name !in namedTimers && namedTimers.size >= MAX_NAMED_TIMERS) return false
            val token = ++timerSeq
            namedTimers[name] = token
            val net = curNet; val buf = curBuf
            val gen = generation
            // A repeating timer waits at least a little, so one can't keep the main thread busy.
            val every = if (times == 1) delayMs else delayMs.coerceAtLeast(MIN_REPEAT_MS)
            fun arm(left: Int) {
                host.postDelayed(every) {
                    // Stopped, replaced by one of the same name, or the scripts reloaded.
                    if (gen != generation || namedTimers[name] != token) return@postDelayed
                    val last = left == 1
                    if (last) namedTimers.remove(name)
                    val f = HashMap<String, String>(3)
                    net?.let { f["__net"] = it }; buf?.let { f["__buf"] = it }
                    f["timer"] = name
                    raiseEvent("SIGNAL:${signal.uppercase()}", f, args)
                    if (!last && namedTimers[name] == token) arm(if (left == 0) 0 else left - 1)
                }
            }
            arm(times)
            return true
        }

        override fun cancelTimer(name: String): Boolean =
            if (name == "*") namedTimers.isNotEmpty().also { namedTimers.clear() } else namedTimers.remove(name) != null

        override fun timerNames(): List<String> = namedTimers.keys.toList()

        override fun savedVars(script: String): Map<String, String> =
            runCatching { host.loadScriptVars(script) }.getOrDefault(emptyMap())

        override fun saveVar(script: String, name: String, value: String?) {
            runCatching { host.saveScriptVar(script, name, value) }
        }
    }

    /** Named timers running, by name, each with the token of its latest start. */
    private val namedTimers = LinkedHashMap<String, Long>()
    private var timerSeq = 0L

    private companion object {
        /** More than this many named timers at once is a script gone wrong. */
        const val MAX_NAMED_TIMERS = 100
        const val MIN_REPEAT_MS = 250L
    }

    /**
     * Permission check + async request + Main-thread marshalling. The backend's HTTP
     * host function passes a callback that re-enters the interpreter; we guarantee that
     * callback runs on Main (via host.runOnScriptThread) and never before the request
     * actually completes.
     */
    private fun doHttp(req: ScriptHttpRequest, onResult: (HttpResult) -> Unit) {
        if (!host.isNetworkAllowed(req.url)) {
            host.runOnScriptThread { onResult(HttpResult(false, 0, "", "network not permitted: ${req.url}")) }
            return
        }
        val gen = generation
        host.httpRequest(req) { resp ->
            host.runOnScriptThread {
                if (gen == generation) onResult(HttpResult(resp.ok, resp.status, resp.body, resp.error, resp.location))
            }
        }
    }
}

/** Incoming line presented to TEXT/ACTION handlers. */
data class TextEvent(
    val network: String,
    val buffer: String,
    val from: String,
    val text: String,
    val isAction: Boolean,
    val isPrivate: Boolean,
    val isMine: Boolean,
)

/**
 * Server line presented to NUMERIC handlers. [code] is the three digit numeric, or empty
 * for server output that carries none. [buffer] is where the line was about to be printed,
 * which for a WHOIS reply is the buffer the WHOIS was run from. [isWhoisReply] is true when
 * the line was matched to a WHOIS the user ran.
 */
data class NumericEvent(
    val network: String,
    val buffer: String,
    val code: String,
    val text: String,
    val isWhoisReply: Boolean = false,
)

/** Outgoing line presented to INPUT handlers. */
data class InputEvent(
    val network: String,
    val buffer: String,
    val text: String,
)
