package dev.mascwa.worldstate.engine

import java.util.Locale

/**
 * The checks §9.8 runs on every written story, as pure functions. Each returns the reasons a draft fails,
 * worded for the one retry (§14.13), or nothing when it passes.
 */
object Voice {

    /** §17.1 rule 5: judgment adjectives and alarm words, whole words, case-insensitive, outside quotes. */
    val FORBIDDEN_WORDS: List<String> = listOf(
        "shocking", "stunning", "historic", "unprecedented", "alarming", "terrifying", "devastating", "catastrophic",
        "game-changing", "revolutionary", "groundbreaking", "massive", "huge", "slams", "blasts", "destroys",
        "bombshell", "explosive", "chilling", "nightmare", "doom", "doomed", "apocalypse", "apocalyptic", "dystopian",
        "utopian",
    )

    /**
     * §17.3: words that state the future as fact. A story reports announcements, attributed (house rule 7), so
     * these are refused outside quotes. "confirmed" is left out: §17.3 forbids it about unresolved forecasts,
     * and a news story may report what an authority confirmed.
     */
    val FORECAST_WORDS: List<String> = listOf(
        "will", "won't", "going to", "certain", "guaranteed", "inevitable", "sure to", "bound to", "destined",
        "predicts that", "no chance", "can't fail",
    )

    /** Text with every direct quotation taken out: the word rules apply outside quotes only (§17.1). */
    fun outsideQuotes(text: String): String = text.replace(Regex("[\"“][^\"”]*[\"”]"), " ")

    /** The longest sentence a refusal gives back. */
    private const val SENTENCE_MAX = 240

    /** What to write in place of a refused word. The writer reads this with the refusal, on its one retry. */
    private fun instead(word: String): String = when {
        word == "certain" -> "Of a kind of thing write \"some\"; of what is to come, write what was announced and by whom."
        word in FORECAST_WORDS -> "Write what was announced, scheduled or planned, and by whom, or the present tense with its date."
        else -> "State the fact and leave the judgment out."
    }

    /**
     * §17.1 and §17.3 over one field of the draft. Each refusal gives the sentence back and says what to write
     * instead: told only the word, the writer kept it on its retry, and "will" in a broadcast script was the one
     * fault left in most refused drafts (staging and production, 2026-12-17). The check itself is as it was.
     */
    fun words(field: String, text: String?): List<String> {
        if (text.isNullOrBlank()) return emptyList()
        val outside = outsideQuotes(text)
        fun plain(s: String) = s.lowercase(Locale.ROOT).replace('’', '\'')
        fun whole(w: String) = Regex("(?<![\\p{L}'-])${Regex.escape(w)}(?![\\p{L}'-])")
        val found = (FORBIDDEN_WORDS + FORECAST_WORDS).filter { w -> whole(w).containsMatchIn(plain(outside)) }
        val errors = found.map { w ->
            val sentence = sentences(outside).firstOrNull { whole(w).containsMatchIn(plain(it)) }?.take(SENTENCE_MAX)
            "$field uses \"$w\", which the house voice does not allow (§17.1, §17.3)" + (sentence?.let { ", in “$it”" } ?: ".") + " " + instead(w)
        }.toMutableList()
        // "crisis" only when an authority has formally declared one, attributed (§17.1 rule 5).
        for (sentence in sentences(outsideQuotes(text))) {
            val s = sentence.lowercase(Locale.ROOT)
            if (Regex("\\bcris[ie]s\\b").containsMatchIn(s) && !s.contains("declar")) {
                errors += "$field calls something a crisis without an authority's formal declaration (§17.1)."
                break
            }
        }
        if (outsideQuotes(text).contains('!')) errors += "$field has an exclamation mark (§17.1)."
        return errors
    }

    fun wordCount(text: String): Int = text.split(Regex("\\s+")).count { it.any(Char::isLetterOrDigit) }

    /** Sentences, split after . ! or ? followed by a space and a capital or a quote; abbreviations survive. */
    fun sentences(text: String): List<String> =
        text.trim().split(Regex("(?<=[.!?])\\s+(?=[\"“A-Z0-9])")).map { it.trim() }.filter { it.isNotEmpty() }

    // ── Numbers ──────────────────────────────────────────────────────────────────────────────────────────

    private val MONTHS = listOf(
        "january", "february", "march", "april", "may", "june", "july", "august", "september", "october",
        "november", "december", "jan", "feb", "mar", "apr", "jun", "jul", "aug", "sep", "sept", "oct", "nov", "dec",
    )
    private val SPELLED = mapOf(
        "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9,
        "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15,
        "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19, "twenty" to 20, "thirty" to 30,
        "forty" to 40, "fifty" to 50, "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90,
        "hundred" to 100,
    )
    private val SCALE = mapOf("thousand" to 1e3, "million" to 1e6, "billion" to 1e9, "trillion" to 1e12)
    private val NUMBER = Regex(
        "(?<![\\p{L}\\d.,])(\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?|\\d+(?:\\.\\d+)?)(?:\\s*(%|percent|per cent))?" +
            "(?:\\s+(thousand|million|billion|trillion))?(?![\\p{L}\\d])",
        RegexOption.IGNORE_CASE,
    )
    private val SPELLED_NUMBER = Regex("\\b(${SPELLED.keys.joinToString("|")})(?:\\s+(thousand|million|billion|trillion))?\\b", RegexOption.IGNORE_CASE)

    /** A number as written, and the value it stands for after normalisation (3,200 = 3200; 1.5 million = 1500000). */
    class Figure(val written: String, val values: Set<Double>)

    /**
     * Every number in [text], except dates: a four-digit year from 1900 to 2100, a day beside a month name,
     * a clock time, and an ordinal ("12th"). Exempt by §9.8 as well: issue numbers and source counts, which a
     * story's text does not carry.
     */
    fun figures(text: String): List<Figure> {
        val out = ArrayList<Figure>()
        val lower = text.lowercase(Locale.ROOT)
        for (m in NUMBER.findAll(text)) {
            val raw = m.groupValues[1]
            val start = m.range.first
            val end = m.range.last + 1
            val value = raw.replace(",", "").toDoubleOrNull() ?: continue
            val before = lower.substring(maxOf(0, start - 12), start)
            val after = lower.substring(end, minOf(lower.length, end + 12))
            val isYear = raw.length == 4 && !raw.contains(',') && value in 1900.0..2100.0 && m.groupValues[2].isEmpty() && m.groupValues[3].isEmpty()
            val besideMonth = MONTHS.any { before.trimEnd().endsWith(it) || after.trimStart().startsWith(it) }
            val clock = after.startsWith(":") || before.endsWith(":") || Regex("^\\s*(a\\.m\\.|p\\.m\\.|am\\b|pm\\b)").containsMatchIn(after)
            val ordinal = Regex("^(st|nd|rd|th)\\b").containsMatchIn(lower.substring(end))
            if (isYear || (besideMonth && value <= 31 && m.groupValues[3].isEmpty()) || clock || ordinal) continue
            val scale = SCALE[m.groupValues[3].lowercase(Locale.ROOT)] ?: 1.0
            out += Figure(m.value.trim(), setOf(value, value * scale))
        }
        for (m in SPELLED_NUMBER.findAll(text)) {
            val value = SPELLED.getValue(m.groupValues[1].lowercase(Locale.ROOT)).toDouble()
            val scale = SCALE[m.groupValues[2].lowercase(Locale.ROOT)] ?: 1.0
            out += Figure(m.value.trim(), setOf(value, value * scale))
        }
        return out
    }

    /** Every value the sources state, normalised the same way, so "40 percent" there grounds "40%" here. */
    fun sourceValues(sources: List<String>): Set<Double> =
        sources.flatMap { s -> figuresIncludingDates(s) }.toHashSet()

    private fun figuresIncludingDates(text: String): List<Double> {
        val out = ArrayList<Double>()
        for (m in NUMBER.findAll(text)) {
            val value = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: continue
            val scale = SCALE[m.groupValues[3].lowercase(Locale.ROOT)] ?: 1.0
            out += value; out += value * scale
        }
        for (m in SPELLED_NUMBER.findAll(text)) {
            val value = SPELLED.getValue(m.groupValues[1].lowercase(Locale.ROOT)).toDouble()
            val scale = SCALE[m.groupValues[2].lowercase(Locale.ROOT)] ?: 1.0
            out += value; out += value * scale
        }
        return out
    }

    /** §9.8 numeric grounding: each figure in [text] must appear among [values]. */
    fun ungroundedNumbers(text: String, values: Set<Double>): List<String> =
        figures(text).filter { f -> f.values.none { v -> values.any { kotlin.math.abs(it - v) < 1e-9 * maxOf(1.0, kotlin.math.abs(v)) } } }
            .map { it.written }.distinct()

    // ── Entities ─────────────────────────────────────────────────────────────────────────────────────────

    /**
     * §9.8 entity grounding: every named organisation, place and person in [summary] must appear in the
     * sources by name. Names come from Phase 1's [EntityExtractor] (capitalised words that are not plain
     * English, acronyms and codes, with their runs), and each must occur as a whole word in the sources.
     */
    fun ungroundedEntities(summary: String, sources: List<String>, extractor: EntityExtractor): List<String> {
        val haystack = sources.joinToString("\n").lowercase(Locale.ROOT).replace('’', '\'')
        // Each named word must occur somewhere in the sources. A run ("mark carney") is then grounded when
        // all its words are, which is how a source naming "Carney" and "Mark Carney" elsewhere is read.
        return extractor.of(summary, null).filter { ' ' !in it }
            .filterNot { Regex("(?<![\\p{L}\\d])${Regex.escape(it)}(?![\\p{L}\\d])").containsMatchIn(haystack) }
    }
}
