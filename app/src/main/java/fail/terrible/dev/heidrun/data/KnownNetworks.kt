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

package fail.terrible.dev.heidrun.data

/** A public network Add network can fill in: over TLS on 6697, or without [tls], on 6667. */
data class KnownNetwork(val name: String, val host: String, val tls: Boolean = true) {
    val port: Int get() = if (tls) 6697 else 6667
}

/** The networks Add network offers, so their addresses needn't be known or typed. */
object KnownNetworks {
    /**
     * By name. Those without TLS offer none, or only with a certificate that isn't valid for
     * them. Each was tried in December 2026.
     */
    val all: List<KnownNetwork> = listOf(
        KnownNetwork("2600net", "irc.scuttled.net"),
        KnownNetwork("AfterNET", "irc.afternet.org"),
        KnownNetwork("Aitvaras", "irc.data.lt"),
        KnownNetwork("AlphaChat", "irc.alphachat.net"),
        KnownNetwork("Aniverse", "irc.aniverse.com"),
        KnownNetwork("AnthroChat", "irc.anthrochat.net"),
        KnownNetwork("AustNet", "irc.austnet.org"),
        KnownNetwork("Azzurra", "irc.azzurra.chat"),
        KnownNetwork("BrasIRC", "irc.brasirc.com.br"),
        KnownNetwork("CanterNet", "irc.canternet.org"),
        KnownNetwork("Chat4all", "irc.chat4all.org", tls = false),
        KnownNetwork("ChatJunkies", "irc.chatjunkies.org"),
        KnownNetwork("ChatSpike", "irc.chatspike.net", tls = false),
        KnownNetwork("CnCIRC", "irc.cncirc.net"),
        KnownNetwork("Coolsmile", "irc.coolsmile.net"),
        KnownNetwork("CyberIRC", "irc.cyberirc.org"),
        KnownNetwork("DALnet", "irc.dal.net"),
        KnownNetwork("Darkfasel", "irc.darkfasel.net"),
        KnownNetwork("DarkMyst", "irc.darkmyst.org"),
        KnownNetwork("DarkScience", "irc.darkscience.net"),
        KnownNetwork("Darkworld", "irc.darkworld.network"),
        KnownNetwork("DigitalIRC", "irc.digitalirc.org"),
        KnownNetwork("EfesNet", "irc.efes.net"),
        KnownNetwork("EFnet", "irc.efnet.org", tls = false),
        KnownNetwork("EntropyNet", "irc.entropynet.net"),
        KnownNetwork("EpiKnet", "irc.epiknet.org"),
        KnownNetwork("Ergo", "irc.ergo.chat"),
        KnownNetwork("EsperNet", "irc.esper.net"),
        KnownNetwork("euIRCnet", "irc.euirc.net"),
        KnownNetwork("EuropNet", "irc.europnet.org"),
        KnownNetwork("GameSurge", "irc.gamesurge.net", tls = false),
        KnownNetwork("GeekNode", "irc.geeknode.org"),
        KnownNetwork("GeekShed", "irc.geekshed.net", tls = false),
        KnownNetwork("German-Elite", "irc.german-elite.net"),
        KnownNetwork("GIMPNet", "irc.gimp.org", tls = false),
        KnownNetwork("GlobalGamers", "irc.globalgamers.net", tls = false),
        KnownNetwork("hackint", "irc.hackint.org"),
        KnownNetwork("Hashmark", "irc.hashmark.net"),
        KnownNetwork("HybridIRC", "irc.hybridirc.com"),
        KnownNetwork("Indymedia", "irc.indymedia.org"),
        KnownNetwork("Interlinked", "irc.interlinked.me"),
        KnownNetwork("IRC-Hispano", "irc.irc-hispano.org", tls = false),
        KnownNetwork("IRC-Nerds", "irc.irc-nerds.net"),
        KnownNetwork("IRC2.hu", "irc.irc2.hu"),
        KnownNetwork("IRC4Fun", "irc.irc4fun.net"),
        KnownNetwork("IRCnet", "open.ircnet.net", tls = false),
        KnownNetwork("IRCsource", "irc.ircsource.net", tls = false),
        KnownNetwork("IrcWorld", "irc.ircworld.org"),
        KnownNetwork("KampungChat", "irc.kampungchat.org"),
        KnownNetwork("KnightIRC", "irc.knightirc.net"),
        KnownNetwork("Kreynet", "irc.krey.net"),
        KnownNetwork("Krstarica", "irc.krstarica.com"),
        KnownNetwork("Libera.Chat", "irc.libera.chat"),
        KnownNetwork("LibertaCasa", "irc.liberta.casa"),
        KnownNetwork("LibraIRC", "irc.librairc.net"),
        KnownNetwork("LinkNet", "irc.link-net.be"),
        KnownNetwork("MagNET", "irc.perl.org", tls = false),
        KnownNetwork("MindForge", "irc.mindforge.org", tls = false),
        KnownNetwork("MIXXnet", "irc.mixxnet.net"),
        KnownNetwork("NullIRC", "irc.nullirc.net"),
        KnownNetwork("OFTC", "irc.oftc.net"),
        KnownNetwork("Orixon", "irc.orixon.org"),
        KnownNetwork("OzOrg", "irc.oz.org", tls = false),
        KnownNetwork("PIRC.pl", "irc.pirc.pl"),
        KnownNetwork("PTirc", "irc.ptirc.org"),
        KnownNetwork("PTnet", "irc.ptnet.org"),
        KnownNetwork("QuakeNet", "irc.quakenet.org", tls = false),
        KnownNetwork("Rezosup", "irc.rezosup.org"),
        KnownNetwork("Rizon", "irc.rizon.net"),
        KnownNetwork("Serenity-IRC", "irc.serenity-irc.net", tls = false),
        KnownNetwork("SimosNap", "irc.simosnap.com"),
        KnownNetwork("SlashNET", "irc.slashnet.org", tls = false),
        KnownNetwork("Snoonet", "irc.snoonet.org"),
        KnownNetwork("SorceryNet", "irc.sorcery.net", tls = false),
        KnownNetwork("SpotChat", "irc.spotchat.org"),
        KnownNetwork("ST-City", "irc.st-city.net"),
        KnownNetwork("Stormux", "irc.stormux.org"),
        KnownNetwork("SwiftIRC", "irc.swiftirc.net"),
        KnownNetwork("synIRC", "irc.synirc.net"),
        KnownNetwork("TechNet", "irc.technet.chat"),
        KnownNetwork("Techtronix", "irc.techtronix.net"),
        KnownNetwork("tilde.chat", "irc.tilde.chat"),
        KnownNetwork("TripSit", "irc.tripsit.me"),
        KnownNetwork("TURLINet", "irc.servx.org"),
        KnownNetwork("Undernet", "irc.undernet.org", tls = false),
        KnownNetwork("Xertion", "irc.xertion.org"),
    )

    /** Those not in [have] yet, by address or name, that [query] matches: names that start with it first. */
    fun offered(have: List<NetworkProfile>, query: String): List<KnownNetwork> {
        val hosts = have.map { it.host.trim().lowercase() }.toSet()
        val names = have.map { it.name.trim().lowercase() }.toSet()
        val q = query.trim()
        return all.filter { it.host.lowercase() !in hosts && it.name.lowercase() !in names }
            .filter { it.name.contains(q, ignoreCase = true) || it.host.contains(q, ignoreCase = true) }
            .sortedBy { !it.name.startsWith(q, ignoreCase = true) }
    }

    /** Networks Heidrun came with set to TLS on 6697, where they don't answer or have no valid certificate. */
    private val cameWithTls = setOf("irc.undernet.org", "irc.efnet.org", "irc.quakenet.org")

    /**
     * [n] without TLS on 6667, if it's one Heidrun came with that couldn't connect over TLS, and
     * its connection is still as it came. One whose certificate was trusted, or that connects by
     * itself, logs in or goes through a proxy, is left as it is.
     */
    internal fun withoutUnusableTls(n: NetworkProfile): NetworkProfile {
        val asItCame = n.host in cameWithTls && n.useTls && n.port == 6697 && !n.allowInvalidCerts &&
            n.tlsTofuFingerprint == null && n.tlsTofuFingerprints.isEmpty() && !n.autoConnect && !n.saslEnabled &&
            n.proxyType == fail.terrible.dev.heidrun.connection.ProxyType.NONE
        return if (asItCame) n.copy(useTls = false, port = 6667) else n
    }
}
