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

package fail.terrible.dev.heidrun.crypto

import net.java.otr4j.OtrEngineHost
import net.java.otr4j.OtrEngineListener
import net.java.otr4j.OtrPolicy
import net.java.otr4j.OtrPolicyImpl
import net.java.otr4j.OtrSessionManagerImpl
import net.java.otr4j.crypto.OtrCryptoEngineImpl
import net.java.otr4j.session.FragmenterInstructions
import net.java.otr4j.session.InstanceTag
import net.java.otr4j.session.Session
import net.java.otr4j.session.SessionID
import net.java.otr4j.session.SessionStatus
import java.security.KeyPair
import java.util.Locale

/** The long-term OTR key and which fingerprints are trusted. */
interface OtrKeyStore {
    /** This device's DSA key pair, made the first time it's asked for. */
    fun keyPair(): KeyPair
    fun isTrusted(networkId: String, nick: String, fingerprint: String): Boolean
    fun setTrusted(networkId: String, nick: String, fingerprint: String, trusted: Boolean)
    /** Whether any fingerprint is trusted for [nick] on [networkId]: someone known, not someone new. */
    fun knows(networkId: String, nick: String): Boolean
}

/** What Off-the-Record does when someone new asks for it: someone with no fingerprint trusted. */
enum class OtrAnswer {
    /** Nothing goes back; the conversation says they asked, and accepting starts it. */
    ASK,
    /** Answered at once, showing them the key. */
    AUTO,
    /** Nothing goes back, and their words are shown as sent. */
    NEVER,
}

/**
 * Off-the-Record (OTR versions 2 and 3) for one network's private conversations, through otr4j.
 * Heidrun never starts OTR by itself. It answers someone who asks for it when they're known, when
 * the user started or accepted it with them, or when [answer] says to answer everyone; anyone
 * else's request, whitespace tag or key exchange never reaches otr4j, which would answer it.
 * A session is kept per nick for as long as the network is, so it survives reconnecting.
 *
 * otr4j isn't thread-safe and its callbacks run inside the call that caused them, so every
 * entry point is synchronized. Lines OTR sends of its own accord, such as the key exchange, go
 * to [inject]; what the user should hear about goes to [events].
 */
class OtrBridge(
    private val networkId: String,
    private val keys: OtrKeyStore,
    /** Whether someone new is answered, read as each of their lines comes. */
    private val answer: () -> OtrAnswer = { OtrAnswer.ASK },
    private val events: (OtrEvent) -> Unit,
    private val inject: (nick: String, line: String) -> Unit,
) {
    enum class State { PLAINTEXT, ENCRYPTED, FINISHED }

    sealed interface OtrEvent {
        val nick: String
        /** An encrypted conversation began, or restarted with new keys. */
        data class Started(override val nick: String, val fingerprint: String, val verified: Boolean) : OtrEvent
        /** We ended it. */
        data class Ended(override val nick: String) : OtrEvent
        /** They ended it; nothing is sent until we end or restart it too. */
        data class EndedByPeer(override val nick: String) : OtrEvent
        /** A message wasn't sent, because they ended the conversation. */
        data class NotSent(override val nick: String) : OtrEvent
        data class Unreadable(override val nick: String) : OtrEvent
        data class Error(override val nick: String, val text: String) : OtrEvent
        /** The next message arrived unencrypted during an encrypted conversation. */
        data class Unencrypted(override val nick: String) : OtrEvent
        /** They want to verify us: answer [question] (or a shared secret, when null). */
        data class SmpAsked(override val nick: String, val question: String?) : OtrEvent
        data class SmpResult(override val nick: String, val success: Boolean) : OtrEvent
        /** Our answer to a question they chose was right: that verifies us to them, not them to us. */
        data class SmpAnswered(override val nick: String) : OtrEvent
        data class SmpAborted(override val nick: String) : OtrEvent
        /** Someone new asked for OTR, and nothing was sent back: [start] accepts. Said once until then. */
        data class Requested(override val nick: String) : OtrEvent
    }

    /** What [receive] made of a line. */
    data class Received(val text: String, val encrypted: Boolean)

    private val crypto = OtrCryptoEngineImpl()
    private val manager = OtrSessionManagerImpl(Host())
    /** Nicks with a session, lower-cased; others' lines are only looked at for OTR markers. */
    private val known = HashSet<String>()
    private val lastState = HashMap<String, State>()
    /** A verification they asked for, awaiting our answer, by nick. */
    private val pendingSmp = HashMap<String, String?>()
    /** Nicks answered without asking: OTR was started, accepted or on with them. */
    private val accepted = HashSet<String>()
    /** Nicks whose request for OTR waits for the user, each said once. */
    private val requests = HashSet<String>()
    /**
     * Characters per fragment, set for the server's line length before each send. The default
     * fits a 512-byte line once the server adds a long nick, user@host and target to relay it.
     */
    private var fragmentSize = 350

    /** A message arriving in fragments, by nick. */
    private class Fragments(val total: Int, var got: Int, val text: StringBuilder)
    private val fragments = HashMap<String, Fragments>()

    init {
        manager.addOtrEngineListener(object : OtrEngineListener {
            override fun sessionStatusChanged(sessionID: SessionID) = onStatusChanged(sessionID)
            override fun multipleInstancesDetected(sessionID: SessionID) {}
            override fun outgoingSessionChanged(sessionID: SessionID) {}
        })
    }

    private fun idFor(nick: String) = SessionID(networkId, nick.lowercase(Locale.ROOT), "irc")

    private fun session(nick: String): Session {
        known += nick.lowercase(Locale.ROOT)
        return manager.getSession(idFor(nick))
    }

    private fun stateOf(s: Session) = when (s.sessionStatus) {
        SessionStatus.ENCRYPTED -> State.ENCRYPTED
        SessionStatus.FINISHED -> State.FINISHED
        else -> State.PLAINTEXT
    }

    @Synchronized
    fun state(nick: String): State =
        if (nick.lowercase(Locale.ROOT) in known) stateOf(session(nick)) else State.PLAINTEXT

    /**
     * Reads a private message from [nick]. Null when it was OTR's own business (key exchange,
     * a fragment, verification), with nothing to show; otherwise the text to show.
     */
    @Synchronized
    fun receive(nick: String, text: String): Received? {
        // OTR's own lines start with "?OTR": a request, an error, an encrypted message or a
        // piece of one. otr4j looks for it anywhere in a line, so "do you use ?OTR" would be
        // read as one of its own and lost, and "try ?OTRv23?" would start a key exchange.
        // Those are someone's words, and are shown as sent.
        val otrish = text.startsWith("?OTR") || text.contains(WHITESPACE_TAG)
        val isKnown = nick.lowercase(Locale.ROOT) in known
        if (!otrish && !isKnown) return Received(text, encrypted = false)
        if (otrish && !answers(nick)) return unanswered(nick, text)
        val s = session(nick)
        if (!otrish && text.contains("?OTR")) return plainFrom(nick, s, text)
        val whole = if (text.startsWith("?OTR|") || text.startsWith("?OTR,")) {
            assemble(nick, text, Integer.toUnsignedLong(s.senderInstanceTag.value)) ?: return null
        } else text
        val encrypted = whole.startsWith("?OTR:")
        val plain = try {
            s.transformReceiving(whole)
        } catch (e: Exception) {
            // Only an encrypted message has nothing to show. Anything else otr4j couldn't
            // read, such as "?OTR" alone or "?OTRv3" with no end, is text someone typed.
            if (!encrypted) return plainFrom(nick, s, text)
            events(OtrEvent.Error(nick, e.message ?: e.toString()))
            return null
        } ?: return null
        // An action travels as "/me ..." only inside OTR. A plain line that starts so is shown as sent.
        return Received(if (encrypted) fromOtrText(plain) else plain, encrypted)
    }

    /** Whether OTR lines from [nick] go to otr4j, which answers them. */
    private fun answers(nick: String): Boolean =
        nick.lowercase(Locale.ROOT) in accepted || answer() == OtrAnswer.AUTO || keys.knows(networkId, nick)

    /**
     * An OTR line from someone new, not to be answered yet. None of it reaches otr4j, which
     * answers a request or a key exchange with our key, an error with a request, and a message it
     * can't read with an error, each telling them we use OTR. A request or key exchange is said
     * once, when the user is to be asked; words someone typed are shown as they sent them.
     */
    private fun unanswered(nick: String, text: String): Received? {
        if (!text.startsWith("?OTR")) {
            // Their words, carrying the whitespace tag that offers OTR: shown without the tag.
            requested(nick)
            return Received(withoutWhitespaceTag(text), encrypted = false)
        }
        val whole = if (text.startsWith("?OTR|") || text.startsWith("?OTR,")) {
            assemble(nick, text, Integer.toUnsignedLong(session(nick).senderInstanceTag.value)) ?: return null
        } else text
        if (whole.startsWith("?OTR:")) {
            when (encodedType(whole)) {
                TYPE_DH_COMMIT -> requested(nick)
                TYPE_DATA -> events(OtrEvent.Unreadable(nick))
            }
            return null
        }
        val versions = queryVersions(whole) ?: return Received(text, encrypted = false)
        if ('2' !in versions && '3' !in versions) return null
        if (answer() == OtrAnswer.NEVER) return Received(text, encrypted = false)
        requested(nick)
        return null
    }

    /** [nick] offered OTR: asked about once, while the user is to be asked. */
    private fun requested(nick: String) {
        if (answer() != OtrAnswer.ASK) return
        if (requests.add(nick.lowercase(Locale.ROOT))) events(OtrEvent.Requested(nick))
    }

    /** [text] as [nick] sent it, unencrypted, said to be so when a conversation is on, as otr4j says it. */
    private fun plainFrom(nick: String, s: Session, text: String): Received {
        if (stateOf(s) != State.PLAINTEXT) events(OtrEvent.Unencrypted(nick))
        return Received(text, encrypted = false)
    }

    /**
     * Puts a fragmented OTR message back together, returning it once the last piece is in.
     * Done here rather than by otr4j, whose 0.23 release reads instance tags as signed numbers
     * and so drops every fragment addressed to a tag of 0x80000000 or more: half of them.
     * Pieces for another of our instances, out of order or malformed are dropped, as OTR says.
     */
    private fun assemble(nick: String, text: String, ownTag: Long): String? {
        val key = nick.lowercase(Locale.ROOT)
        var rest = text.substring(5)
        if (text[4] == '|') {
            val tags = rest.substringBefore(',', "")
            rest = rest.substringAfter(',', "")
            val receiver = tags.substringAfter('|', "").toLongOrNull(16) ?: return null
            if (receiver != 0L && receiver != ownTag) return null
        }
        val parts = rest.split(',')
        val k = parts.getOrNull(0)?.toIntOrNull()
        val n = parts.getOrNull(1)?.toIntOrNull()
        // A cap on pieces and size, so a peer can't make us hold an endless message.
        if (parts.size != 4 || parts[3].isNotEmpty() || k == null || n == null || k < 1 || k > n || n > MAX_FRAGMENTS) {
            fragments.remove(key)
            return null
        }
        val piece = parts[2]
        val pending = fragments[key]
        when {
            k == 1 -> fragments[key] = Fragments(n, 1, StringBuilder(piece))
            pending != null && pending.total == n && pending.got + 1 == k && pending.text.length + piece.length <= MAX_ASSEMBLED_CHARS -> {
                pending.got = k
                pending.text.append(piece)
            }
            else -> {
                fragments.remove(key)
                return null
            }
        }
        if (k < n) return null
        return fragments.remove(key)?.text?.toString()
    }

    /**
     * Encrypts [text] for [nick] in [maxFragment]-byte pieces when an OTR conversation is on.
     * Null when it isn't, so the text goes as usual; empty when it mustn't be sent at all.
     */
    @Synchronized
    fun encrypt(nick: String, text: String, maxFragment: Int): Array<String>? {
        if (nick.lowercase(Locale.ROOT) !in known) return null
        val s = session(nick)
        return when (stateOf(s)) {
            State.PLAINTEXT -> null
            State.FINISHED -> {
                events(OtrEvent.NotSent(nick))
                emptyArray()
            }
            State.ENCRYPTED -> {
                fragmentSize = maxFragment
                try {
                    s.transformSending(toOtrText(text))
                } catch (e: Exception) {
                    events(OtrEvent.Error(nick, e.message ?: e.toString()))
                    emptyArray()
                }
            }
        }
    }

    /** Asks [nick] for an OTR conversation, which also accepts one they asked for. */
    @Synchronized
    fun start(nick: String) = guard(nick) {
        val key = nick.lowercase(Locale.ROOT)
        accepted += key
        requests -= key
        session(nick).startSession()
    }

    /** Ends every conversation that's on or that they ended, telling them, as when our key changes. */
    @Synchronized
    fun endAll() {
        for (key in known.toList()) {
            val s = manager.getSession(idFor(key))
            if (stateOf(s) == State.PLAINTEXT) continue
            guard(key) {
                pendingSmp.remove(key)
                s.endSession()
            }
        }
    }

    /** Requests waiting for the user are forgotten, as when the connection drops. */
    @Synchronized
    fun clearRequests() = requests.clear()

    /** [oldNick] is now [newNick]: what was accepted, or waits to be, is theirs under the new nick. */
    @Synchronized
    fun onNickChange(oldNick: String, newNick: String) {
        val a = oldNick.lowercase(Locale.ROOT)
        val b = newNick.lowercase(Locale.ROOT)
        if (a == b) return
        if (requests.remove(a)) requests += b
        if (accepted.remove(a)) accepted += b
    }

    /** Ends the conversation with [nick], telling them. */
    @Synchronized
    fun end(nick: String) = guard(nick) {
        pendingSmp.remove(nick.lowercase(Locale.ROOT))
        session(nick).endSession()
    }

    /** Starts verifying [nick] by a [secret] both know, with an optional [question]. */
    @Synchronized
    fun verify(nick: String, question: String?, secret: String) = guard(nick) {
        session(nick).initSmp(question?.takeIf { it.isNotBlank() }, secret)
    }

    /** Answers the verification [nick] asked for. False when they hadn't asked. */
    @Synchronized
    fun answer(nick: String, secret: String): Boolean {
        val key = nick.lowercase(Locale.ROOT)
        if (key !in pendingSmp) return false
        val question = pendingSmp.remove(key)
        guard(nick) { session(nick).respondSmp(question, secret) }
        return true
    }

    @Synchronized
    fun abortVerify(nick: String) = guard(nick) {
        pendingSmp.remove(nick.lowercase(Locale.ROOT))
        session(nick).abortSmp()
    }

    /** The question [nick] is waiting on us to answer: null text for a shared secret. */
    @Synchronized
    fun pendingQuestion(nick: String): Pair<Boolean, String?> {
        val key = nick.lowercase(Locale.ROOT)
        return (key in pendingSmp) to pendingSmp[key]
    }

    /** Their key's fingerprint, while a conversation is on. */
    @Synchronized
    fun theirFingerprint(nick: String): String? {
        if (nick.lowercase(Locale.ROOT) !in known) return null
        val key = session(nick).remotePublicKey ?: return null
        return runCatching { format(crypto.getFingerprint(key)) }.getOrNull()
    }

    fun ourFingerprint(): String = format(crypto.getFingerprint(keys.keyPair().public))

    /** Whether [nick]'s current key is one we've trusted, by checking it or verifying. */
    @Synchronized
    fun isVerified(nick: String): Boolean {
        val fp = theirFingerprint(nick) ?: return false
        return keys.isTrusted(networkId, nick, fp)
    }

    @Synchronized
    fun setTrusted(nick: String, trusted: Boolean): Boolean {
        val fp = theirFingerprint(nick) ?: return false
        keys.setTrusted(networkId, nick, fp, trusted)
        return true
    }

    private inline fun guard(nick: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            events(OtrEvent.Error(nick, e.message ?: e.toString()))
        }
    }

    private fun onStatusChanged(id: SessionID) {
        val nick = id.userID
        val now = stateOf(manager.getSession(id))
        val before = lastState.put(nick, now) ?: State.PLAINTEXT
        when {
            now == State.ENCRYPTED -> {
                accepted += nick
                requests -= nick
                val fp = theirFingerprint(nick) ?: ""
                events(OtrEvent.Started(nick, fp, fp.isNotEmpty() && keys.isTrusted(networkId, nick, fp)))
            }
            now == State.FINISHED -> events(OtrEvent.EndedByPeer(nick))
            before != State.PLAINTEXT -> {
                pendingSmp.remove(nick)
                events(OtrEvent.Ended(nick))
            }
        }
    }

    private inner class Host : OtrEngineHost {
        private val policy: OtrPolicy = OtrPolicyImpl(
            OtrPolicy.ALLOW_V2 or OtrPolicy.ALLOW_V3 or OtrPolicy.ERROR_START_AKE or OtrPolicy.WHITESPACE_START_AKE
        )

        override fun injectMessage(sessionID: SessionID, msg: String) = inject(sessionID.userID, msg)
        override fun unreadableMessageReceived(sessionID: SessionID) = events(OtrEvent.Unreadable(sessionID.userID))
        override fun unencryptedMessageReceived(sessionID: SessionID, msg: String) =
            events(OtrEvent.Unencrypted(sessionID.userID))
        override fun showError(sessionID: SessionID, error: String) = events(OtrEvent.Error(sessionID.userID, error))
        override fun smpError(sessionID: SessionID, tlvType: Int, cheated: Boolean) =
            events(OtrEvent.SmpResult(sessionID.userID, success = false))
        override fun smpAborted(sessionID: SessionID) {
            pendingSmp.remove(sessionID.userID)
            events(OtrEvent.SmpAborted(sessionID.userID))
        }
        override fun finishedSessionMessage(sessionID: SessionID, msgText: String) =
            events(OtrEvent.NotSent(sessionID.userID))
        override fun requireEncryptedMessage(sessionID: SessionID, msgText: String) =
            events(OtrEvent.NotSent(sessionID.userID))
        override fun getSessionPolicy(sessionID: SessionID): OtrPolicy = policy
        override fun getFragmenterInstructions(sessionID: SessionID) =
            FragmenterInstructions(FragmenterInstructions.UNLIMITED, fragmentSize)
        override fun getLocalKeyPair(sessionID: SessionID): KeyPair = keys.keyPair()
        override fun getLocalFingerprintRaw(sessionID: SessionID): ByteArray =
            crypto.getFingerprintRaw(keys.keyPair().public)
        override fun askForSecret(sessionID: SessionID, receiverTag: InstanceTag?, question: String?) {
            val q = question?.takeIf { it.isNotBlank() }
            pendingSmp[sessionID.userID] = q
            events(OtrEvent.SmpAsked(sessionID.userID, q))
        }
        override fun verify(sessionID: SessionID, fingerprint: String, approved: Boolean) {
            // otr4j gives approved as false in one case: we answered a question they chose.
            // Whoever asks knows the answer, so that shows them we know it and shows us nothing
            // about them, and their key isn't trusted for it. It is true when we asked, and for
            // a secret with no question, which each side has to know.
            if (!approved) {
                events(OtrEvent.SmpAnswered(sessionID.userID))
                return
            }
            keys.setTrusted(networkId, sessionID.userID, format(fingerprint), true)
            events(OtrEvent.SmpResult(sessionID.userID, success = true))
        }
        // A failed verification is reported, but a fingerprint trusted by checking it stays
        // trusted, so a mistyped answer doesn't undo that.
        override fun unverify(sessionID: SessionID, fingerprint: String) =
            events(OtrEvent.SmpResult(sessionID.userID, success = false))
        override fun getReplyForUnreadableMessage(sessionID: SessionID) =
            "A message couldn't be decrypted. The Off-the-Record conversation may need restarting."
        override fun getFallbackMessage(sessionID: SessionID) =
            "is asking for an Off-the-Record (OTR) encrypted conversation, which needs an OTR-capable client."
        override fun messageFromAnotherInstanceReceived(sessionID: SessionID) {}
        override fun multipleInstancesDetected(sessionID: SessionID) {}
    }

    companion object {
        /** Most pieces, and most characters, an incoming OTR message may be split into. */
        private const val MAX_FRAGMENTS = 64
        private const val MAX_ASSEMBLED_CHARS = 64 * 1024
        /** The start of OTR's whitespace tag, which offers OTR inside an ordinary message. */
        private const val WHITESPACE_TAG = " \t  \t\t\t\t \t \t \t  "
        /** The whitespace tag: its start, then 8 spaces and tabs for each version offered, 1, 2 or 3. */
        private val WHITESPACE_TAGS = Regex(
            Regex.escape(WHITESPACE_TAG) + "(?:" + listOf(" \t \t  \t ", "  \t\t  \t ", "  \t\t  \t\t").joinToString("|") { Regex.escape(it) } + ")*"
        )
        /** A query, "?OTR?" for version 1 and "?OTRv23?" for versions 2 and 3, or both together. */
        private val QUERY = Regex("""^\?OTR(\?)?(?:v([^?]*)\?)?""")
        /** The message types of OTR's encoded messages that matter before answering. */
        private const val TYPE_DH_COMMIT = 0x02
        private const val TYPE_DATA = 0x03

        /** [text] without OTR's whitespace tags, which a client adds and nobody types. */
        internal fun withoutWhitespaceTag(text: String): String = text.replace(WHITESPACE_TAGS, "")

        /** The versions a query offers, as digits; null when [text] isn't a query. */
        internal fun queryVersions(text: String): Set<Char>? {
            val m = QUERY.find(text) ?: return null
            val v1 = m.groupValues[1].isNotEmpty()
            val listed = m.groups[2]?.value
            if (!v1 && listed == null) return null
            return listed.orEmpty().toSet() + if (v1) setOf('1') else emptySet()
        }

        /** An encoded message's type, from its first bytes: version (2), then type (1). */
        private fun encodedType(text: String): Int? = runCatching {
            java.util.Base64.getDecoder().decode(text.substring(5, 9))[2].toInt() and 0xff
        }.getOrNull()

        /** A fingerprint in five groups of eight, as other OTR clients show it. */
        fun format(fp: String): String =
            fp.filter { !it.isWhitespace() }.uppercase(Locale.ROOT).chunked(8).joinToString(" ")

        /** An action travels inside OTR as "/me ...", so OTR clients such as irssi-otr read it as one. */
        internal fun toOtrText(text: String): String =
            if (text.startsWith("\u0001ACTION ") && text.endsWith("\u0001") && text.length > 9) {
                "/me " + text.substring(8, text.length - 1)
            } else text

        internal fun fromOtrText(text: String): String =
            if (text.startsWith("/me ")) "\u0001ACTION ${text.substring(4)}\u0001" else text
    }
}
