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

    /**
     * U-16 (DEV-23, the owner: "Allow it when attributed"): the three forecast words that are allowed in a sentence
     * that says who said it. "The minister said the law will take effect in March" states that the minister said
     * so, not that it is going to happen (G-02), and house rule 7 asks for exactly that: announced steps as
     * announcements, attributed to whoever announced them. Every other forecast word, and every judgment word,
     * is refused outside quotes as before.
     */
    val ATTRIBUTABLE: Set<String> = setOf("will", "won't", "going to")

    /**
     * Words of saying. A sentence that holds one, outside quotes, reports what someone said. The list is kept to
     * words that are rarely anything else: "states" and "claims" are left out because they are nouns as often as
     * verbs ("several states will ban", "jobless claims will rise"), and so is "adds".
     */
    val ATTRIBUTIONS: List<String> = listOf(
        "said", "says", "say", "saying", "told", "tells", "announced", "announces", "declared", "declares",
        "warned", "warns", "pledged", "pledges", "promised", "promises", "vowed", "vows", "insisted", "insists",
        "argued", "argues", "confirmed", "confirms", "wrote", "writes", "according to", "in a statement",
    )

    /** Text with every direct quotation taken out: the word rules apply outside quotes only (§17.1). */
    fun outsideQuotes(text: String): String = text.replace(Regex("[\"“][^\"”]*[\"”]"), " ")

    /** The longest sentence a refusal gives back. */
    private const val SENTENCE_MAX = 240

    /** What to write in place of a refused word. The writer reads this with the refusal, on its one retry. */
    private fun instead(word: String): String = when {
        word == "certain" -> "Of a kind of thing write \"some\"; of what is to come, write what was announced and by whom."
        word in ATTRIBUTABLE -> "Say in the same sentence who said it, or write what is scheduled or planned in the present tense with its date."
        word in FORECAST_WORDS -> "Write what was announced, scheduled or planned, and by whom, or the present tense with its date."
        else -> "State the fact and leave the judgment out."
    }

    /**
     * §17.1 and §17.3 over one field of the draft. Each refusal gives the sentence back and says what to write
     * instead: told only the word, the writer kept it on its retry, and "will" in a broadcast script was the one
     * fault left in most refused drafts (staging and production, 2026-12-17).
     *
     * U-16: a word of [ATTRIBUTABLE] is a fault only in a sentence that holds no word of [ATTRIBUTIONS].
     */
    fun words(field: String, text: String?): List<String> {
        if (text.isNullOrBlank()) return emptyList()
        val outside = outsideQuotes(text)
        fun plain(s: String) = s.lowercase(Locale.ROOT).replace('’', '\'')
        fun whole(w: String) = Regex("(?<![\\p{L}'-])${Regex.escape(w)}(?![\\p{L}'-])")
        val all = sentences(outside)
        fun attributed(sentence: String) = ATTRIBUTIONS.any { whole(it).containsMatchIn(plain(sentence)) }
        val errors = ArrayList<String>()
        for (w in FORBIDDEN_WORDS + FORECAST_WORDS) {
            if (!whole(w).containsMatchIn(plain(outside))) continue
            val holding = all.filter { whole(w).containsMatchIn(plain(it)) }
            val faulty = if (w in ATTRIBUTABLE) holding.filterNot(::attributed) else holding
            // Every sentence that holds the word says who said it: nothing is stated as going to happen.
            if (w in ATTRIBUTABLE && holding.isNotEmpty() && faulty.isEmpty()) continue
            val sentence = faulty.firstOrNull()?.take(SENTENCE_MAX)
            errors += "$field uses \"$w\", which the house voice does not allow (§17.1, §17.3)" + (sentence?.let { ", in “$it”" } ?: ".") + " " + instead(w)
        }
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
    /** The months as outlets abbreviate them, which may carry a full stop: "Dec. 23". */
    private val SHORT_MONTHS = MONTHS.filter { it.length <= 4 && it !in setOf("may", "june", "july") }
    private val SPELLED = mapOf(
        "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9,
        "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15,
        "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19, "twenty" to 20, "thirty" to 30,
        "forty" to 40, "fifty" to 50, "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90,
        "hundred" to 100,
    )
    private val SCALE = mapOf("thousand" to 1e3, "million" to 1e6, "billion" to 1e9, "trillion" to 1e12)

    /** A scale written against the number, as outlets do: "$920m", "£2bn", "$27T", "350K". */
    private val ATTACHED = mapOf(
        "k" to 1e3, "m" to 1e6, "mn" to 1e6, "mln" to 1e6, "mil" to 1e6, "b" to 1e9, "bn" to 1e9, "bln" to 1e9,
        "t" to 1e12, "tn" to 1e12, "trn" to 1e12,
    )

    /**
     * A number, with what may stand against it: a percent sign, a scale in words, or a scale in letters.
     *
     * A number is read whatever follows it. Until 2026-12-17 one with a letter straight after it was not read at
     * all, so "838MW", "$920m" and "£2bn" in a source did not exist for the check, and a draft's correct
     * "838 megawatts" was refused as "not in SOURCES": the same six figures of megawatts were refused in draft
     * after draft, under two prompts, in both environments. The same gap left a draft's own "950MW" unchecked.
     * Letters that are not a scale ("MW", "km", "C") are a unit and change nothing: "838MW" is 838. A word that
     * only begins like a scale or a percentage ("12 millionaires", "5 percentage points") is not one.
     *
     * Still not read: a number with letters in front of it. That keeps "G20", "A320" and "H5N1" names, and it
     * leaves a currency code written against the number ("Sh3bn", "N70,000") unread: 10 of production's 14,190
     * headlines on 2026-12-17, against 315 with a unit or a scale behind the number.
     */
    private val NUMBER = Regex(
        "(?<![\\p{L}\\d.,])(\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?|\\d+(?:\\.\\d+)?)(?:\\s*(%|(?:percent|per cent)(?![\\p{L}\\d])))?" +
            "(?:\\s+(thousand|million|billion|trillion)(?![\\p{L}\\d])|(trn|tn|bln|bn|mln|mil|mn|k|m|b|t)(?![\\p{L}\\d]))?(?!\\d)",
        RegexOption.IGNORE_CASE,
    )

    /** The scale a match of [NUMBER] carries, in words or in letters; 1 when it carries none. */
    private fun scaleOf(m: MatchResult): Double =
        SCALE[m.groupValues[3].lowercase(Locale.ROOT)] ?: ATTACHED[m.groupValues[4].lowercase(Locale.ROOT)] ?: 1.0

    /** The words a number below a hundred is written in. "one" counts only inside a longer number. */
    private val UNITS = mapOf("one" to 1) + SPELLED.filterValues { it < 20 }
    private val TENS = SPELLED.filterValues { it in 20..90 }
    private val NUMBER_WORD = Regex(
        "(?<![\\p{L}\\d])(?:${(UNITS.keys + TENS.keys + "hundred" + SCALE.keys).joinToString("|")})(?![\\p{L}\\d])",
        RegexOption.IGNORE_CASE,
    )

    /** What may stand between two words of one number: a hyphen, a space, or "and" ("four hundred and seventy"). */
    private val WITHIN_NUMBER = Regex("-|\\s+(?:and\\s+)?")

    /**
     * Every number written in words, read as the number it is: "ninety-eight" is 98, "four hundred and seventy"
     * is 470, and "thirteen thousand six hundred twenty-five" is 13,625.
     *
     * Until 2026-12-18 each word was read alone, so "four hundred seventy" was 4, 100 and 70. A draft that wrote
     * a source's 470 in words, as a script for the ear does, was refused for three numbers the sources did not
     * hold, and a source's "ninety-eight" grounded a draft's 90 and its 8. It is the fault of "838MW" again: a
     * number the check could not read.
     *
     * Unchanged: a number in words starts counting at two. "one" alone is a pronoun far more often than a count,
     * so "one", "one million" and a scale alone are not read; "one hundred" and "twenty-one" are. Words that only
     * stand side by side are separate numbers ("two and three", "fifty-fifty", "two hundred and three hundred").
     * A number followed by one scale is read with the scale and without it, as a number in digits is.
     * Not read: a decimal in words ("thirty-seven point nine" is 37 and 9).
     */
    private fun spelled(text: String): List<Figure> {
        val out = ArrayList<Figure>()
        val words = NUMBER_WORD.findAll(text).toList()
        var i = 0
        while (i < words.size) {
            // The longest chain of number words with nothing but a hyphen, a space or "and" between them.
            var end = i
            while (end + 1 < words.size && WITHIN_NUMBER.matches(text.substring(words[end].range.last + 1, words[end + 1].range.first))) end++
            val chain = words.subList(i, end + 1).map { it.value.lowercase(Locale.ROOT) }
            var k = 0
            while (k < chain.size) {
                val from = k
                var total = 0.0
                var lastScale = Double.POSITIVE_INFINITY
                var bare: Double? = null
                while (k < chain.size) {
                    val groupStart = k
                    // A number below a hundred. After "hundred", a unit that another "hundred" follows starts the next number.
                    fun below100(afterHundred: Boolean): Double? {
                        val word = chain.getOrNull(k) ?: return null
                        val tens = TENS[word]
                        if (tens != null) {
                            k++
                            val unit = chain.getOrNull(k)?.let { UNITS[it] }?.takeIf { it < 10 }
                            if (unit == null || (afterHundred && chain.getOrNull(k + 1) == "hundred")) return tens.toDouble()
                            k++
                            return (tens + unit).toDouble()
                        }
                        val unit = UNITS[word] ?: return null
                        if (afterHundred && chain.getOrNull(k + 1) == "hundred") return null
                        k++
                        return unit.toDouble()
                    }
                    var group = below100(afterHundred = false)
                    if (chain.getOrNull(k) == "hundred") {
                        k++
                        group = (group ?: 1.0) * 100 + (below100(afterHundred = true) ?: 0.0)
                    }
                    val scale = chain.getOrNull(k)?.let { SCALE[it] }
                    if (scale != null && scale < lastScale) {
                        // "two million", or the thousands of "thirteen thousand six hundred": more may follow a scale.
                        bare = if (lastScale == Double.POSITIVE_INFINITY) group ?: 1.0 else null
                        total += (group ?: 1.0) * scale
                        lastScale = scale
                        k++
                        continue
                    }
                    // A scale that is not smaller than the last belongs, with its number, to the next one: "two million three million".
                    if (scale != null) k = groupStart else if (group != null) { total += group; bare = null }
                    break
                }
                val span = chain.subList(from, k)
                if (span.any { it in SPELLED }) {
                    val written = text.substring(words[i + from].range.first, words[i + k - 1].range.last + 1)
                    out += Figure(written, setOfNotNull(total, bare))
                }
            }
            i = end + 1
        }
        return out
    }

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
            val scaled = m.groupValues[3].isNotEmpty() || m.groupValues[4].isNotEmpty()
            val isYear = raw.length == 4 && !raw.contains(',') && value in 1900.0..2100.0 && m.groupValues[2].isEmpty() && !scaled
            // A month abbreviated with its full stop is still a month: "Dec. 23" is a date as "December 23" is. Until
            // 2026-12-18 the full stop hid the month, and the day was checked as a number. Only an abbreviation takes
            // the stop: after "in May." a number starts a new sentence and is a number.
            val beforeNumber = before.trimEnd()
            val besideMonth = MONTHS.any { beforeNumber.endsWith(it) || after.trimStart().startsWith(it) } ||
                SHORT_MONTHS.any { beforeNumber.endsWith("$it.") }
            val clock = after.startsWith(":") || before.endsWith(":") || Regex("^\\s*(a\\.m\\.|p\\.m\\.|am\\b|pm\\b)").containsMatchIn(after)
            val ordinal = Regex("^(st|nd|rd|th)\\b").containsMatchIn(lower.substring(end))
            if (isYear || (besideMonth && value <= 31 && !scaled) || clock || ordinal) continue
            out += Figure(m.value.trim(), setOf(value, value * scaleOf(m)))
        }
        out += spelled(text)
        return out
    }

    /**
     * Languages that write the decimal mark as a comma and group thousands with a full stop, a space or an
     * apostrophe: "3,8 Prozent", "1.500 Soldaten", "15 000 personnes". GDELT's codes. Spanish is here by Spain's and
     * South America's use; Mexico writes numbers as English does, and a Mexican "1,500" is then not read, which
     * refuses a draft and lets nothing through.
     */
    private val DECIMAL_COMMA = setOf(
        "aze", "bel", "bos", "bul", "cat", "ces", "dan", "deu", "ell", "est", "fin", "fra", "glg", "hrv", "hun", "hye", "ind", "isl",
        "ita", "kat", "kaz", "lav", "lit", "mkd", "nld", "nno", "nob", "nor", "pol", "por", "ron", "rus", "slk", "slv", "spa", "sqi",
        "srp", "swe", "tur", "ukr", "vie",
    )

    /** "1.500", "15 000", "1'500", "1.234.567,89": thousands in groups of three, and a decimal part after a comma. */
    private val GROUPED = Regex("(?<![\\p{L}\\d.,])(\\d{1,3}(?:[.\\u00A0\\u202F\\u2009 '’]\\d{3})+)(?:,(\\d+))?(?!\\d)")

    /** "3,8": a decimal comma. */
    private val DECIMAL = Regex("(?<![\\p{L}\\d.,])(\\d+),(\\d+)(?!\\d)")

    /** "41.000" or "1.234.567,89", as a language with a decimal comma writes thousands. */
    private val FOREIGN_GROUPED = Regex("(?<![\\p{L}\\d.,])\\d{1,3}(?:\\.\\d{3})+(?:,\\d+)?(?![\\d.,]*\\d)")

    /** "3,8" or "36,65": a decimal comma with one or two places. Three places may be thousands, as Mexico writes them, and are left alone. */
    private val FOREIGN_DECIMAL = Regex("(?<![\\p{L}\\d.,])\\d+,\\d{1,2}(?![\\d.,]*\\d)")

    /**
     * An English headline made from [original] in [language], with the numbers that the translator copied in the
     * original's marks written as English writes them: "41.000 homes" from a Greek headline is 41,000 homes, and
     * "3,8 percent" from a German one is 3.8 percent. Only a number that stands in the original letter for letter
     * is touched, and only where the language writes a decimal comma. Any other was already put into English.
     */
    fun numbersInEnglish(english: String, original: String, language: String): String {
        if (language !in DECIMAL_COMMA) return english
        val source = westernDigits(original)
        fun copied(m: MatchResult) = source.contains(m.value)
        val grouped = FOREIGN_GROUPED.replace(english) { m ->
            if (!copied(m)) m.value
            else m.value.substringBefore(',').replace('.', ',') + m.value.substringAfter(',', "").let { if (it.isEmpty()) "" else ".$it" }
        }
        return FOREIGN_DECIMAL.replace(grouped) { m -> if (!copied(m)) m.value else m.value.replace(',', '.') }
    }

    /**
     * [text] with every digit written as English writes it: "۱۵۰", "١٥٠" and "１５０" are 150. The Arabic decimal
     * mark becomes a full stop and the Arabic thousands mark goes. Nothing else changes.
     */
    fun westernDigits(text: String): String = buildString(text.length) {
        for (c in text) append(if (c !in '0'..'9' && Character.isDigit(c)) ('0' + Character.digit(c, 10)) else c)
    }.replace('\u066B', '.').replace("\u066C", "")

    /**
     * The own words of a source in [language] (GDELT's code), with their numbers written as English writes them,
     * so that the numeric check reads them (DEV-36). Only the numbers change, and nothing is translated:
     * - a digit of any script becomes the digit it is: "٧" and "７" are 7;
     * - in a language that writes a decimal comma, "3,8" becomes 3.8 and "1.500", "15 000" and "1'500" become 1500,
     *   15000 and 1500. A first group of more than three digits is no group ("2026 300" stays two numbers).
     *
     * A number in words, or with a unit English lacks ("13,5万"), is not read: a draft that converts it is refused.
     * This is for a report in another language only. An English source is read as it always was.
     */
    fun figuresInEnglish(text: String, language: String): String {
        val digits = westernDigits(text)
        if (language !in DECIMAL_COMMA) return digits
        val grouped = GROUPED.replace(digits) { m ->
            m.groupValues[1].filter { it in '0'..'9' } + m.groupValues[2].let { if (it.isEmpty()) "" else ".$it" }
        }
        return DECIMAL.replace(grouped) { m -> "${m.groupValues[1]}.${m.groupValues[2]}" }
    }

    /** Every value the sources state, normalised the same way, so "40 percent" there grounds "40%" here. */
    fun sourceValues(sources: List<String>): Set<Double> =
        sources.flatMap { s -> figuresIncludingDates(s) }.toHashSet()

    private fun figuresIncludingDates(text: String): List<Double> {
        val out = ArrayList<Double>()
        for (m in NUMBER.findAll(text)) {
            val value = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: continue
            out += value; out += value * scaleOf(m)
        }
        spelled(text).forEach { out += it.values }
        return out
    }

    /** §9.8 numeric grounding: each figure in [text] must appear among [values]. */
    fun ungroundedNumbers(text: String, values: Set<Double>): List<String> =
        figures(text).filter { f -> f.values.none { v -> values.any { kotlin.math.abs(it - v) < 1e-9 * maxOf(1.0, kotlin.math.abs(v)) } } }
            .map { it.written }.distinct()

    // ── Entities ─────────────────────────────────────────────────────────────────────────────────────────

    /** [text] without its accents: "niño" and "nino" are one name. Letters that are not a base and a mark ("ø", "ß") stay. */
    private fun unaccented(text: String): String = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    /** Initials written with full stops: "U.S.", "U.N.". */
    private val DOTTED = Regex("(?<![\\p{L}\\d])(?:\\p{L}\\.){2,}")

    /**
     * §9.8 entity grounding: every named organisation, place and person in [summary] must appear in the
     * sources by name. Names come from Phase 1's [EntityExtractor] (capitalised words that are not plain
     * English, acronyms and codes, with their runs), and each must occur as a whole word in the sources.
     *
     * A name is read however it is joined or dotted (2026-12-18):
     * - **A hyphen between a name and another word is read as a space.** "Indonesia-EU" names Indonesia and the
     *   EU, and "Reagan-era" names Reagan: the compound is grounded when the sources write it whole, or when
     *   every part of it that is a name is in the sources. Until then the compound was one name of its own, and
     *   a draft was refused for "indonesia-eu" from sources that named both. Written with a space the same
     *   words passed, so nothing is let through that a space did not already let through.
     * - **Initials are the same name with their full stops or without them:** a source's "U.S." grounds "US".
     * - **A name is the same with its accents or without them:** a source's "El Nino" grounds "El Niño". Outlets
     *   in English drop them and a writer puts them back; a draft was refused for "ávila, niño" (production).
     *
     * Not read, and still refused: an abbreviation the sources only spell out ("EU" from "European Union"),
     * and a name the sources never write (the country of a story told by its own outlets).
     */
    fun ungroundedEntities(summary: String, sources: List<String>, extractor: EntityExtractor): List<String> {
        val text = unaccented(sources.joinToString("\n").lowercase(Locale.ROOT).replace('’', '\''))
        val haystack = text + "\n" + DOTTED.findAll(text).joinToString(" ") { it.value.replace(".", "") }
        fun found(name: String) = Regex("(?<![\\p{L}\\d])${Regex.escape(unaccented(name))}(?![\\p{L}\\d])").containsMatchIn(haystack)
        // The parts of a hyphen-joined name as the summary writes them, since only a capitalised part can be a name.
        fun partsFound(name: String): Boolean {
            if ('-' !in name) return false
            val written = Regex("(?<![\\p{L}\\p{N}])${Regex.escape(name)}(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
                .findAll(summary.replace('’', '\'')).map { it.value }.toList()
            return written.isNotEmpty() && written.all { w -> w.split('-').filter { extractor.isEntity(it) }.all { found(it.lowercase(Locale.ROOT)) } }
        }
        // Each named word must occur somewhere in the sources. A run ("mark carney") is then grounded when
        // all its words are, which is how a source naming "Carney" and "Mark Carney" elsewhere is read.
        return extractor.of(summary, null).filter { ' ' !in it }.filterNot { found(it) || partsFound(it) }
    }
}
