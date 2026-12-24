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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Every language has every string, and each translation takes the same arguments as the English,
 * so a format call can't crash or show the wrong value in one language only.
 */
class TranslationsTest {

    private val res = File("src/main/res")
    private val placeholder = Regex("""%(\d+\$)?[-#+ 0,(]*\d*(\.\d+)?[sdfxXc]""")

    /** A string's text by name, a plural's by "name#quantity", from the XML files in [dir]. */
    private fun strings(dir: File): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        val files = dir.listFiles { f -> f.extension == "xml" }.orEmpty()
        for (f in files) {
            val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(f).documentElement
            val nodes = root.childNodes
            for (i in 0 until nodes.length) {
                val e = nodes.item(i) as? Element ?: continue
                if (e.getAttribute("translatable") == "false") continue
                val name = e.getAttribute("name")
                when (e.tagName) {
                    "string", "string-array" -> out[name] = e.textContent
                    "plurals" -> {
                        val items = e.getElementsByTagName("item")
                        for (j in 0 until items.length) {
                            val item = items.item(j) as Element
                            out[name + "#" + item.getAttribute("quantity")] = item.textContent
                        }
                    }
                }
            }
        }
        return out
    }

    /** The placeholders in [text], "%%" (a percent sign) left out. */
    private fun args(text: String): List<String> =
        placeholder.findAll(text.replace("%%", "")).map { it.value }.sorted().toList()

    private val base = strings(File(res, "values"))
    private val locales = res.listFiles { f -> f.isDirectory && f.name.matches(Regex("values-[a-z]{2}(-r[A-Z]{2})?")) }
        .orEmpty().sortedBy { it.name }

    /**
     * A library's own strings Heidrun words its own way, read by the library rather than Heidrun's
     * code, and given in each region the library has its own for, besides Heidrun's languages.
     */
    private val libraryStrings = setOf("default_popup_window_title")

    /** Every English string and plural is used by the code, a layout or the manifest, so none is left to translate for nothing. */
    @Test
    fun everyStringIsUsed() {
        val main = File("src/main")
        val code = main.walkTopDown()
            .filter { f ->
                f.isFile && (f.extension == "kt" || f.extension == "java" || f.extension == "xml") &&
                    !(f.parentFile.name.startsWith("values") && (f.name == "strings.xml" || f.name == "plurals.xml"))
            }
            .joinToString("\n") { it.readText() }
        // One pass collects every name the code refers to: a search for each of thousands of names
        // took minutes.
        val used = Regex("""(?:R\.(?:string|plurals|array)\.|@(?:string|plurals|array)/)(\w+)\b""").findAll(code)
            .mapTo(HashSet()) { it.groupValues[1] }
        val unused = base.keys.map { it.substringBefore('#') }.distinct().filterNot { it in libraryStrings }.filterNot { it in used }
        assertEquals(emptyList<String>(), unused)
    }

    @Test
    fun everyLanguageHasEveryString() {
        assertTrue(locales.size >= 15)
        val wrong = mutableListOf<String>()
        val names = base.keys.filterNot { '#' in it }
        val plurals = base.keys.filter { '#' in it }.mapTo(HashSet()) { it.substringBefore('#') }
        for (dir in locales) {
            val loc = strings(dir)
            // A region's folder with only library strings in it isn't one of Heidrun's languages.
            if (loc.isNotEmpty() && loc.keys.all { it in libraryStrings }) continue
            names.filterNot { it in loc }.forEach { wrong += "${dir.name}: $it missing" }
            plurals.filterNot { p -> loc.keys.any { it.startsWith("$p#") } }.forEach { wrong += "${dir.name}: $it missing" }
            loc.keys.filterNot { it in base || ('#' in it && it.substringBefore('#') in plurals) }
                .forEach { wrong += "${dir.name}: $it isn't in English" }
        }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test
    fun backgroundSoundsNameTheWayToPlayThemInDoNotDisturb() {
        // Do Not Disturb keeps them quiet unless the setting after it says Play anyway.
        val wrong = (listOf(File(res, "values")) + locales).filterNot { dir ->
            val s = strings(dir)
            val desc = s["setting_app_sounds_background_desc"] ?: return@filterNot true
            desc.contains(s.getValue("android_dnd_sounds_play"))
        }.map { it.name }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test
    fun backgroundSoundsDontSayTheyWaitForHeidrunAfterARestart() {
        // The phone can play them after a restart without Heidrun being opened, so the
        // description doesn't say they wait for it: Heidrun is named once, for being off screen.
        val wrong = (listOf(File(res, "values")) + locales).filterNot { dir ->
            val desc = strings(dir)["setting_app_sounds_background_desc"] ?: return@filterNot true
            Regex("Heidrun").findAll(desc).count() == 1
        }.map { it.name }
        assertEquals(emptyList<String>(), wrong)
    }

    /**
     * A label drawn right before its value keeps the space at its end. Android drops spaces at
     * either end of a string unless it's in quotes, so "Active: " would show as "Active:FiSH".
     */
    @Test
    fun aLabelBeforeItsValueKeepsItsSpace() {
        val wrong = (listOf(File(res, "values")) + locales).mapNotNull { dir ->
            val text = strings(dir)["enc_active"] ?: return@mapNotNull null
            val shown = if (text.length >= 2 && text.startsWith("\"") && text.endsWith("\"")) text.substring(1, text.length - 1) else text.trim()
            // A full-width colon has its space in it.
            if (shown.endsWith(" ") || shown.endsWith("：")) null else "${dir.name}: \"$shown\""
        }
        assertEquals(emptyList<String>(), wrong)
    }

    /**
     * An English label starts with what it's about, not with "Enable", "Set" or "Manage". A
     * command's description, and a summary, hint or note under a label, can start with a verb.
     */
    @Test
    fun englishLabelsStartWithWhatTheyreAbout() {
        // Buttons that are only the verb, beside what they act on, such as Set beside a topic.
        val verbButtons = setOf("set", "manage", "topic_set")
        val notLabels = Regex("^cmd_|_(desc|help|hint|body|note|intro)$")
        val verb = Regex("""^(Enable|Set|Manage)\b(?! up)""")
        val wrong = base.filter { (name, text) ->
            '#' !in name && name !in verbButtons && !notLabels.containsMatchIn(name) && verb.containsMatchIn(text)
        }.keys
        assertEquals(emptyList<String>(), wrong.toList())
    }

    /** The English calls a conversation with one person a private conversation, not by IRC's word, a query. */
    @Test
    fun aPrivateConversationIsntCalledAQuery() {
        // "Query" in its other senses: a request to the server, a DNS lookup, and /query itself.
        val otherSenses = setOf(
            "chat_server_queries", "core_usage_query", "core_dns_proxy_disabled",
            "cmd_whois", "cmd_who", "cmd_version", "cmd_userinfo", "cmd_clientinfo",
        )
        val word = Regex("""\bquer(y|ies)\b""", RegexOption.IGNORE_CASE)
        val wrong = base.filter { (name, text) -> name !in otherSenses && word.containsMatchIn(text.replace("/query", "")) }.keys
        assertEquals(emptyList<String>(), wrong.toList())
    }

    /** A translation breaks its lines where the English does, so a note isn't run on into what's before it. */
    @Test
    fun translationsKeepTheLineBreaks() {
        val wrong = mutableListOf<String>()
        for (dir in locales) {
            for ((name, text) in strings(dir)) {
                val en = base[name] ?: continue
                val breaks = text.split("\\n").size - 1
                val enBreaks = en.split("\\n").size - 1
                if (breaks != enBreaks) wrong += "${dir.name}: $name has $breaks line breaks, English $enBreaks"
            }
        }
        assertEquals(emptyList<String>(), wrong)
    }

    /**
     * Each plural in a language has the same quantities as that language's others, "other" among
     * them. Android falls back to "other" for a quantity left out, so one missing "other" throws for
     * the counts that reach it, and a Russian plural missing "few" says 3 the way it says 5.
     */
    @Test
    fun everyPluralHasItsLanguagesQuantities() {
        val wrong = mutableListOf<String>()
        for (dir in listOf(File(res, "values")) + locales) {
            val byPlural = strings(dir).keys.filter { '#' in it }
                .groupBy({ it.substringBefore('#') }, { it.substringAfter('#') }).mapValues { it.value.toSet() }
            if (byPlural.isEmpty()) continue
            // The quantities most of the language's plurals have.
            val usual = byPlural.values.groupingBy { it }.eachCount().maxByOrNull { it.value }!!.key
            for ((name, qs) in byPlural) {
                if ("other" !in qs) wrong += "${dir.name}: $name has no other"
                if (qs != usual) wrong += "${dir.name}: $name has ${qs.sorted()}, the language's others ${usual.sorted()}"
            }
        }
        assertEquals(emptyList<String>(), wrong)
    }

    /**
     * In a string formatted with arguments, a percent sign is a placeholder or written "%%": a lone
     * one, as in "50 % de %1$s", throws in that language only.
     */
    @Test
    fun aPercentSignInAFormattedStringIsDoubled() {
        val wrong = mutableListOf<String>()
        for (dir in listOf(File(res, "values")) + locales) {
            for ((name, text) in strings(dir)) {
                val en = base[name] ?: base[name.substringBefore('#') + "#other"] ?: continue
                if (args(en).isEmpty()) continue
                if ('%' in placeholder.replace(text.replace("%%", ""), "")) wrong += "${dir.name}: $name has a lone %"
            }
        }
        assertEquals(emptyList<String>(), wrong)
    }

    /** A string array has as many items in each language as in English, so none is missing or out of place. */
    @Test
    fun stringArraysHaveEveryItem() {
        fun arrays(dir: File): Map<String, Int> = dir.listFiles { f -> f.extension == "xml" }.orEmpty().flatMap { f ->
            val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(f).documentElement
            val nodes = root.getElementsByTagName("string-array")
            (0 until nodes.length).map { i -> (nodes.item(i) as Element).let { it.getAttribute("name") to it.getElementsByTagName("item").length } }
        }.toMap()
        val english = arrays(File(res, "values"))
        val wrong = locales.flatMap { dir ->
            arrays(dir).filter { (name, n) -> english[name] != null && n != english[name] }
                .map { (name, n) -> "${dir.name}: $name has $n items, English ${english[name]}" }
        }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test
    fun translationsTakeTheSameArguments() {
        val wrong = mutableListOf<String>()
        for (dir in locales) {
            for ((name, text) in strings(dir)) {
                if ('#' in name) {
                    // A plural form may leave its count out ("one", "zero"), but takes no others.
                    val allowed = args(base[name.substringBefore('#') + "#other"] ?: continue).toSet()
                    val extra = args(text).filterNot { it in allowed }
                    if (extra.isNotEmpty()) wrong += "${dir.name}: $name has $extra"
                } else {
                    val en = base[name] ?: continue
                    if (args(text) != args(en)) wrong += "${dir.name}: $name has ${args(text)}, English ${args(en)}"
                }
            }
        }
        assertEquals(emptyList<String>(), wrong)
    }
}
