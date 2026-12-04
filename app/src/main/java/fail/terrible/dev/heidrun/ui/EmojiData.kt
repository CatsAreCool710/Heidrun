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

package fail.terrible.dev.heidrun.ui

import android.content.Context
import android.graphics.Paint
import android.os.Build
import fail.terrible.dev.heidrun.BuildConfig
import fail.terrible.dev.heidrun.R
import java.io.File

/** One page of the emoji picker: its key in assets/emoji/emoji.tsv, the glyph on its tab and its name. */
internal class EmojiPage(val key: String, val tab: String, val labelRes: Int)

/** The picker's pages, in order. */
internal val EMOJI_PAGES: List<EmojiPage> = listOf(
    EmojiPage("smileys", "😀", R.string.emoji_smileys),
    EmojiPage("people", "👋", R.string.emoji_people),
    EmojiPage("nature", "🐶", R.string.emoji_nature),
    EmojiPage("food", "🍔", R.string.emoji_food),
    EmojiPage("activities", "⚽", R.string.emoji_activities),
    EmojiPage("travel", "🚗", R.string.emoji_travel),
    EmojiPage("objects", "💡", R.string.emoji_objects),
    EmojiPage("symbols", "❤️", R.string.emoji_symbols),
    EmojiPage("flags", "🏁", R.string.emoji_flags),
)

/** What one emoji is called in one language, folded for matching, each word after a space. */
internal class EmojiWords(val name: String, val keywords: String)

private val NOT_WORD = Regex("[^\\p{L}\\p{N}]+")

/** [text] folded as settings search folds it, with a space before each word and one at the end. */
private fun wordsOf(text: String): String = " " + foldForSearch(text).replace(NOT_WORD, " ").trim() + " "

/** Scripts written without spaces between words, where a match can start anywhere. */
private val SPACELESS = setOf(
    Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA,
    Character.UnicodeScript.KATAKANA, Character.UnicodeScript.HANGUL,
)

/**
 * The emoji the picker offers, by page, and what each is called in the languages searched: the
 * app's, then English.
 */
internal class EmojiData(
    val pages: Map<String, List<String>>,
    private val words: List<Map<String, EmojiWords>>,
    private val tones: Map<String, List<String>> = emptyMap(),
) {
    private val all: List<String> = EMOJI_PAGES.flatMap { pages[it.key].orEmpty() }

    /** [emoji] in skin tone [tone], 1 light to 5 dark, where it has one; as it is for 0, none. */
    fun toned(emoji: String, tone: Int): String = tones[emoji]?.getOrNull(tone - 1) ?: emoji

    /**
     * Emoji whose name or keywords hold every word of [query], each matched from the start of a
     * word ("thu" finds thumbs up), or anywhere in Chinese, Japanese and Korean. Those matched by
     * name come first, then by keywords, each in the picker's order.
     */
    fun search(query: String): List<String> {
        val typed = foldForSearch(query).split(NOT_WORD).filter { it.isNotEmpty() }
        if (typed.isEmpty()) return emptyList()
        fun hit(hay: String) = typed.all { w ->
            val anywhere = w.codePoints().anyMatch { Character.UnicodeScript.of(it) in SPACELESS }
            if (anywhere) hay.contains(w) else hay.contains(" $w")
        }
        val byName = ArrayList<String>()
        val byKeyword = ArrayList<String>()
        for (e in all) {
            val known = words.mapNotNull { it[e] }
            when {
                known.any { hit(it.name) } -> byName += e
                known.any { hit(it.name + it.keywords) } -> byKeyword += e
            }
        }
        return byName + byKeyword
    }

    /** Each emoji's names in the languages searched, letters and digits alone: "redheart". */
    private val squashedNames: Map<String, List<String>> by lazy {
        all.associateWith { e -> words.mapNotNull { it[e]?.name?.replace(" ", "") } }
    }

    /**
     * What ":[query]" suggests, best first: the emoji named [query], spaces and punctuation aside
     * ("redheart" is ❤️); then those [search] finds with a name holding each word whole, shortest
     * name first, so "heart" puts ❤️ red heart before 💔 broken heart; then the rest it finds.
     * When it finds none, those whose name starts with [query]'s first letter and holds the rest
     * in order, as "jacol" does jack-o-lantern, shortest first.
     */
    fun suggest(query: String): List<String> {
        val q = foldForSearch(query).replace(NOT_WORD, "")
        if (q.isEmpty()) return emptyList()
        val typed = foldForSearch(query).split(NOT_WORD).filter { it.isNotEmpty() }
        fun shortest(e: String) = squashedNames[e].orEmpty().minOfOrNull { it.length } ?: Int.MAX_VALUE
        val exact = all.filter { e -> squashedNames[e].orEmpty().any { it == q } }
        val found = search(query)
        val whole = found.filter { e -> words.any { w -> w[e]?.name?.let { n -> typed.all { " $it " in n } } == true } }
            .sortedBy(::shortest)
        return (exact + whole + found).distinct().ifEmpty { loosely(q) }
    }

    /** Emoji whose name starts with [q]'s first letter and holds the rest of it in order. */
    private fun loosely(q: String): List<String> {
        if (q.length < 2) return emptyList()
        fun inOrder(name: String): Boolean {
            var i = 0
            for (c in name) if (i < q.length && c == q[i]) i++
            return i == q.length
        }
        return all.mapNotNull { e ->
            squashedNames[e].orEmpty().filter { it.startsWith(q[0]) && inOrder(it) }.minOfOrNull { it.length }?.let { e to it }
        }.sortedBy { it.second }.map { it.first }
    }

    companion object {
        /** Parses emoji.tsv, keeping only what [draws] says this phone can draw. */
        fun pagesFrom(lines: Sequence<String>, draws: (String) -> Boolean): Map<String, List<String>> =
            lines.mapNotNull { line -> line.split('\t').takeIf { it.size >= 2 } }
                .filter { draws(it[1]) }
                .groupBy({ it[0] }, { it[1] })

        /** Each emoji's five skin tones from emoji.tsv, where the phone draws all five. */
        fun tonesFrom(lines: Sequence<String>, draws: (String) -> Boolean): Map<String, List<String>> =
            lines.mapNotNull { line -> line.split('\t').takeIf { it.size == 3 } }
                .map { it[1] to it[2].split(' ') }
                .filter { (_, toned) -> toned.size == 5 && toned.all(draws) }
                .toMap()

        /** Parses one language's names: emoji, name, keywords split by |. */
        fun wordsFrom(lines: Sequence<String>): Map<String, EmojiWords> =
            lines.mapNotNull { line -> line.split('\t').takeIf { it.size == 3 } }
                .associate { (e, name, keywords) -> e to EmojiWords(wordsOf(name), wordsOf(keywords.replace('|', ' '))) }
    }
}

/** Whether the phone's fonts draw an emoji as one glyph, so newer emoji aren't shown as boxes. */
internal fun phoneDraws(): (String) -> Boolean {
    val paint = Paint()
    return { paint.hasGlyph(it) }
}

/** The emoji data from assets/emoji, loaded once per language. Load it off the main thread. */
internal object EmojiAssets {
    @Volatile private var loaded: Pair<String, EmojiData>? = null

    /** What's already loaded for [lang], if anything, so reopening the picker doesn't wait. */
    fun cached(lang: String): EmojiData? = loaded?.takeIf { it.first == lang }?.second

    /** Drops what's loaded, so a test's own load isn't an earlier test's. */
    @androidx.annotation.VisibleForTesting
    internal fun forget() {
        loaded = null
    }

    /** [draws] says what the phone can draw; left out, it's the phone's own answer, kept by [EmojiDrawCache]. */
    fun load(ctx: Context, lang: String, draws: ((String) -> Boolean)? = null): EmojiData {
        cached(lang)?.let { return it }
        fun lines(name: String): List<String>? =
            runCatching { ctx.assets.open("emoji/$name").bufferedReader().use { it.readLines() } }.getOrNull()
        val emoji = lines("emoji.tsv").orEmpty()
        val words = listOf(lang, "en").distinct().mapNotNull { l -> lines("$l.tsv")?.let { EmojiData.wordsFrom(it.asSequence()) } }
        fun build(d: (String) -> Boolean) =
            EmojiData(EmojiData.pagesFrom(emoji.asSequence(), d), words, EmojiData.tonesFrom(emoji.asSequence(), d))
        val data = if (draws != null) build(draws) else EmojiDrawCache.using(ctx, phoneDraws(), ::build)
        return data.also { loaded = lang to it }
    }
}

/**
 * The emoji this phone can't draw, kept in the app's cache, so a launch asks the phone about
 * those few instead of all of them. It's asked about all of them again after an Android or app
 * update, or once one it couldn't draw draws, as when the emoji font is updated.
 */
internal object EmojiDrawCache {
    private const val FILE = "emoji-cant-draw.txt"

    private fun key() = "${Build.VERSION.SDK_INT} ${Build.TIME} ${BuildConfig.VERSION_CODE}"

    /** Runs [use] with what the phone draws, as [phone] says or as kept, and keeps what it couldn't. */
    fun <T> using(ctx: Context, phone: (String) -> Boolean, use: ((String) -> Boolean) -> T): T {
        val file = File(ctx.cacheDir, FILE)
        val key = key()
        val kept = runCatching { file.readLines() }.getOrNull()
        if (kept != null && kept.firstOrNull() == key) {
            val cant = kept.drop(1).toHashSet()
            if (cant.none(phone)) return use { it !in cant }
        }
        val cant = LinkedHashSet<String>()
        val result = use { e -> phone(e).also { if (!it) cant += e } }
        runCatching { file.writeText((listOf(key) + cant).joinToString("\n", postfix = "\n")) }
        return result
    }
}
