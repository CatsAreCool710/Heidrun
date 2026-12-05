/*
* Heidrun, an accessible IRC client for Android, based on HexDroid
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

package fail.terrible.dev.heidrun.script

/**
 * A host that records what scripts do instead of doing it: lines echoed, messages and raw lines
 * sent, app commands, UI intents, log lines and views. Timers wait in [timers] until [runTimers],
 * and HTTP answers with [http], so tests run at once and the same every time.
 */
class FakeHost : ScriptHost {
    data class Line(val network: String?, val buffer: String?, val text: String)

    val echoes = mutableListOf<Line>()
    val sent = mutableListOf<Line>()
    val raw = mutableListOf<String>()
    val commands = mutableListOf<Line>()
    val intents = mutableListOf<Pair<String, List<String>>>()
    val logs = mutableListOf<String>()
    val views = mutableListOf<ScriptView>()
    val timers = mutableListOf<Pair<Long, () -> Unit>>()
    val requests = mutableListOf<ScriptHttpRequest>()
    var http: (ScriptHttpRequest) -> ScriptHttpResponse = { ScriptHttpResponse(true, 200, "{}") }
    var allowNetwork = true
    var myNick = "me"
    var settings = mapOf("lang" to "en")
    var lists: (String, List<String>) -> List<String> = { _, _ -> emptyList() }

    override fun echo(network: String?, buffer: String?, from: String?, text: String) { echoes += Line(network, buffer, text) }
    override fun sendMessage(network: String?, buffer: String, text: String) { sent += Line(network, buffer, text) }
    override fun sendRaw(network: String?, line: String) { raw += line }
    override fun getSetting(key: String): String? = settings[key]
    override fun nick(network: String?): String = myNick
    override fun ircList(network: String?, name: String, args: List<String>): List<String> = lists(name, args)
    override fun activeNetwork(): String = "active"
    override fun activeBuffer(): String = "#active"
    override fun isNetworkAllowed(url: String): Boolean = allowNetwork
    override fun httpRequest(req: ScriptHttpRequest, onResult: (ScriptHttpResponse) -> Unit) { requests += req; onResult(http(req)) }
    override fun runOnScriptThread(block: () -> Unit) = block()
    override fun logDebug(scriptName: String?, message: String) { logs += message }
    override fun appCommand(network: String?, buffer: String?, line: String) { commands += Line(network, buffer, line) }
    override fun uiIntent(kind: String, args: List<String>, network: String?, buffer: String?) { intents += kind to args }
    override fun postDelayed(delayMs: Long, block: () -> Unit) { timers += delayMs to block }
    override fun mountView(view: ScriptView) { views += view }
    override fun capability(name: String, args: List<String>): String = ""
    override fun mediaPick(network: String?, buffer: String?, mimeFilter: String, owner: String, userInitiated: Boolean, onResult: (ScriptMediaRef?) -> Unit) = onResult(null)
    val uploads = mutableListOf<ScriptUploadRequest>()
    var upload: (ScriptUploadRequest) -> ScriptHttpResponse = { ScriptHttpResponse(false, 0, "", "no file") }
    override fun mediaUpload(req: ScriptUploadRequest, onResult: (ScriptHttpResponse) -> Unit) { uploads += req; onResult(upload(req)) }

    /** Saved variables, by script, then name: what a restart would find. */
    val saved = mutableMapOf<String, MutableMap<String, String>>()
    override fun loadScriptVars(script: String): Map<String, String> = saved[script].orEmpty()
    override fun saveScriptVar(script: String, name: String, value: String?) {
        if (value == null) saved[script]?.remove(name) else saved.getOrPut(script) { mutableMapOf() }[name] = value
    }

    /** Runs the timers waiting now; those they set wait for the next call. */
    fun runTimers() { val due = timers.toList(); timers.clear(); due.forEach { it.second() } }
}

/**
 * An engine with [scripts] loaded, by name, over a [FakeHost]; LOAD handlers have run. In test
 * sources `§` stands for `$`, which Kotlin strings would take as a template.
 */
class Hex(vararg scripts: Pair<String, String>, budget: Budget? = null, val host: FakeHost = FakeHost()) {
    val engine = ScriptEngine(host, HexScriptBackend())
    /** Each script's load error, by name; none for a script that loaded. */
    val errors = LinkedHashMap<String, String>()

    init {
        budget?.let { engine.budget = it }
        engine.start()
        for ((name, src) in scripts) engine.loadScript(name, src.replace('§', '$'))?.let { errors[name] = it }
        engine.dispatch("LOAD", EventData(network = "", buffer = ""))
    }

    /** Runs `/[line]` on [network] in [buffer]; false when no script has that command. */
    fun cmd(line: String, network: String = "net", buffer: String = "#chan"): Boolean {
        val l = line.replace('§', '$')
        return engine.runCommand(l.substringBefore(' '), l.substringAfter(' ', ""), network, buffer)
    }

    /** Someone's message arriving, as the app hands it to scripts; the line as it would show, and whether it's hidden. */
    fun text(text: String, from: String = "alice", buffer: String = "#chan", private: Boolean = false, action: Boolean = false): TextResult =
        engine.onText(TextEvent(network = "net", buffer = buffer, from = from, text = text, isAction = action, isPrivate = private, isMine = false))

    /** The text of every line echoed, in order. */
    val out: List<String> get() = host.echoes.map { it.text }

    companion object {
        /** Runs [body] as a command's body and gives what it echoed. */
        fun run(body: String): List<String> {
            val h = Hex("t" to "alias t {\n$body\n}")
            check(h.errors.isEmpty()) { "load error: ${h.errors}" }
            h.cmd("t")
            return h.out
        }

        /** What [expr] expands to, echoed alone. */
        fun eval(expr: String): String = run("echo -a $expr").single()
    }
}
