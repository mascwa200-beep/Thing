package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.time.Duration

/**
 * Headlines in other languages, put into English (U-28: "Build it now"; EC-29, O-04).
 *
 * GDELT's translated feed holds three times what its English file holds, and every headline in it is in its own
 * language: only GDELT's themes, names and places are English. So nothing downstream can read it as it comes.
 * Here the headline is put into English by the fast model, many to a request, and the English headline is what
 * the article is stored with. What it was made from is kept beside it (`article_translation`, V15).
 */
object Translate {
    /** One headline as the model is given it. */
    class Headline(val id: Int, val language: String, val outlet: String, val text: String)

    /** The English a headline may be: longer is refused, as an answer that explains instead of translating. */
    const val MAX_CHARS = 300

    val PROMPT = Prompt(
        id = "translate", version = 1, tier = Tier.FAST, maxTokens = 4000, reasoning = "low",
        task = """
            TASK
            Put each headline in HEADLINES into English.

            RULES
            1. Say what the headline says and nothing more. Do not explain it, complete it or correct it.
            2. Keep every number as the headline writes it.
            3. Write a person, an organization or a place by its usual English name where it has one, and
               otherwise in Latin letters. Write nothing in any other script.
            4. One plain line of English for each headline, at most 200 characters, with no line break in it
               and no note of yours.
            5. A headline that is already in English is returned as it is. For a headline that cannot be read,
               return an empty string.

            OUTPUT
            {"translations": [{"id": number, "english": string}]}
            One object for every id in HEADLINES, each id once.
        """.trimIndent(),
    )

    fun input(batch: List<Headline>): String = buildJsonObject {
        put("HEADLINES", buildJsonArray {
            batch.forEach { h -> add(buildJsonObject { put("id", h.id); put("language", h.language); put("outlet", h.outlet); put("text", h.text) }) }
        })
    }.toString()

    /**
     * The English of every headline [asked], by its id. Every id has to be answered once. An empty string is an
     * answer: the model could not read that headline. A line of English that is too long, broken over lines, or
     * holds letters of another script is refused, and so is the whole answer: a 2xx is not an answer. Digits belong
     * to no script, so a number left in another script's digits is not a fault: it is written in English digits.
     */
    fun read(o: JsonObject, asked: List<Headline>): Checked<Map<Int, String>> {
        val list = o["translations"] as? JsonArray ?: return Checked.fail("translations must be an array.")
        val ids = asked.map { it.id }.toSet()
        val errors = ArrayList<String>()
        val faulty = HashSet<Int>()
        val out = LinkedHashMap<Int, String>()
        list.forEachIndexed { i, e ->
            val item = e as? JsonObject
            val id = (item?.get("id") as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
            val english = (item?.get("english") as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()
            if (id == null || id !in ids) {
                errors += "translations[$i].id is not an id of HEADLINES."
                return@forEachIndexed
            }
            val fault = when {
                id in out || id in faulty -> "id $id is answered twice."
                english == null -> "id $id: english must be a string."
                english.length > MAX_CHARS -> "id $id: the English is over $MAX_CHARS characters. Translate the headline only."
                english.contains('\n') || english.contains('\r') -> "id $id: the English has a line break in it."
                !latin(english) -> "id $id: the English holds letters of another script. Write every name in Latin letters."
                else -> null
            }
            if (fault != null) {
                errors += fault
                faulty += id
            } else {
                // A number the model left in the digits of the headline's own script is the number it is: an English
                // headline came back as "more than ۱۵۰ defense centers" (staging, 2026-12-24).
                // And a number copied in the marks of the headline's language is written as English writes it
                // ("41.000 homes" from a Greek headline, staging, 2026-12-25).
                val from = asked.first { it.id == id }
                out[id] = Voice.numbersInEnglish(Voice.westernDigits(english!!), from.text, from.language)
            }
        }
        val missing = (ids - out.keys - faulty).sorted()
        if (missing.isNotEmpty()) errors += "There is no translation for id ${missing.joinToString(", ")}."
        return if (errors.isEmpty()) Checked.ok(out) else Checked.fail(errors)
    }

    /** Whether every letter of [text] is a Latin one. Digits, signs and punctuation belong to no script. */
    fun latin(text: String): Boolean = text.codePoints().allMatch { c ->
        !Character.isLetter(c) || Character.UnicodeScript.of(c).let {
            it == Character.UnicodeScript.LATIN || it == Character.UnicodeScript.COMMON || it == Character.UnicodeScript.INHERITED
        }
    }

    /**
     * GDELT's codes of the languages a reader is told by name. Any other reads "another language". The first hold
     * production made for want of an English report (2026-12-25) was of a report in Macedonian and read "another
     * language", so the table now names every language met in the feed, and the others GDELT's codes give a name to.
     */
    private val LANGUAGES = mapOf(
        "afr" to "Afrikaans", "ara" to "Arabic", "aze" to "Azerbaijani", "ben" to "Bengali", "bod" to "Tibetan", "bos" to "Bosnian",
        "bul" to "Bulgarian", "cat" to "Catalan", "ces" to "Czech", "dan" to "Danish", "deu" to "German", "ell" to "Greek",
        "est" to "Estonian", "fas" to "Persian", "fin" to "Finnish", "fra" to "French", "glg" to "Galician", "guj" to "Gujarati",
        "heb" to "Hebrew", "hin" to "Hindi", "hrv" to "Croatian", "hun" to "Hungarian", "hye" to "Armenian", "ind" to "Indonesian",
        "isl" to "Icelandic", "ita" to "Italian", "jpn" to "Japanese", "kan" to "Kannada", "kat" to "Georgian", "kaz" to "Kazakh",
        "kor" to "Korean", "lav" to "Latvian", "lit" to "Lithuanian", "mal" to "Malayalam", "mar" to "Marathi", "mkd" to "Macedonian",
        "mon" to "Mongolian", "msa" to "Malay", "nep" to "Nepali", "nld" to "Dutch", "nno" to "Norwegian", "nob" to "Norwegian",
        "nor" to "Norwegian", "pan" to "Punjabi", "pol" to "Polish", "por" to "Portuguese", "ron" to "Romanian", "rus" to "Russian",
        "sin" to "Sinhala", "slk" to "Slovak", "slv" to "Slovenian", "som" to "Somali", "spa" to "Spanish", "sqi" to "Albanian",
        "srp" to "Serbian", "swa" to "Swahili", "swe" to "Swedish", "tam" to "Tamil", "tel" to "Telugu", "tha" to "Thai",
        "tur" to "Turkish", "ukr" to "Ukrainian", "urd" to "Urdu", "vie" to "Vietnamese", "zho" to "Chinese",
    )

    fun languageName(code: String): String = LANGUAGES[code] ?: "another language"

    /**
     * A headline as a payload shows it. One the fast model put into English is not the outlet's own words, and it
     * says so: "Ceasefire agreed in Gaza [translated from German]". The words travel in the headline until the app
     * has a label of its own for them; inside the engine the headline is stored and compared without them.
     */
    fun shown(title: String, language: String?): String = if (language == null) title else "$title [translated from ${languageName(language)}]"

    /** SQL: the language the headline of the article `a` was translated from, or null when it is the outlet's own. */
    const val TRANSLATED_FROM = "(SELECT t.language FROM article_translation t WHERE t.source_article_id = a.id)"

    /** SQL: the outlet's own headline of the article `a`, and what GDELT read in the article, where its headline is a translation. */
    const val ORIGINAL_TITLE = "(SELECT t.original_title FROM article_translation t WHERE t.source_article_id = a.id)"
    const val GDELT_NAMES = "(SELECT t.english_names FROM article_translation t WHERE t.source_article_id = a.id)"

    /** The names kept with a translation (`english_names`), as a list; none where there is no translation. */
    fun names(stored: String?): List<String> = stored?.let { text ->
        (runCatching { kotlinx.serialization.json.Json.parseToJsonElement(text) }.getOrNull() as? kotlinx.serialization.json.JsonArray)
            ?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { n -> n.isString }?.content }
    }.orEmpty()

    /**
     * The places among what GDELT read in an article, each with its place's other names (DEV-36). They are what an
     * English summary of a report in another language may name a place by: the report writes "Deutschland" and
     * "deutsche", and GDELT, which read the whole article, gives "Germany".
     *
     * Only places. GDELT's names of people and organizations come out of a machine's translation of the article:
     * on 2026-12-24 it gave "Antonio Coast" for António Costa, "Jane Shaheen" and "Thomas Massey" for two members of
     * the US Congress, and nothing at all for an article headed with Zelensky's name. A place is another matter: it
     * is a name from a gazetteer, spelled as English spells it. So a place is an entry GDELT wrote with its region
     * or country ("Milan, Lombardia, Italy"), or one that [Places] knows ("Germany", "Russian", "European Union").
     * The other names are the same place as a story may write it: "German" where GDELT gives "Germany".
     */
    fun places(gdeltNames: List<String>): List<String> {
        val table = Places.table()
        val places = gdeltNames.filter { ", " in it || it in table }
        val ids = places.flatMap { listOfNotNull(table[it], table[it.substringAfterLast(", ")]) }.toSet()
        return (places + table.filterValues { it in ids }.keys).distinct()
    }

    /** SQL: the article `a` is not one whose headline is a translation. */
    const val NOT_A_TRANSLATION = "NOT EXISTS (SELECT 1 FROM article_translation t WHERE t.source_article_id = a.id)"

    /**
     * Why a cluster whose reports are all translations is held. The owner, U-30: "Wait for English". A story is
     * written from a report in English; a report in another language corroborates it and is shown among its
     * sources. So it is under every story prompt before the fifth, which no profile writes with.
     */
    const val NOT_READ_YET = "Every report of this event is in another language. Its story is written when a report in English joins it (U-30)."

    /**
     * Why a cluster is held when every report that the act has happened is a translation, though its lead-up was
     * reported in English. After a "not yet" a story rests on the reports of the act alone (U-11), so the lead-up's
     * reports are no reading for it.
     */
    const val ACT_NOT_READ_YET = "Every report that the act has happened is in another language. Its story is written when a report of the act in English joins it (U-30)."

    /**
     * Whether [cluster] holds reports a story would rest on, and every one of them is a translation. An opinion piece
     * is no such report. With [actOnly], neither is a report of a lead-up: after a "not yet" the story rests on the
     * reports of the act alone (`StoryJob.actOnly`), whatever language the lead-up was reported in.
     */
    fun onlyTranslations(store: Store, cluster: String, actOnly: Boolean = false): Boolean {
        val (all, english) = store.query(
            "SELECT COUNT(*), COALESCE(SUM(CASE WHEN $NOT_A_TRANSLATION THEN 1 ELSE 0 END), 0) FROM cluster_member m " +
                "JOIN source_article a ON a.id = m.source_article_id " +
                "WHERE m.cluster_id = ? AND a.is_opinion = 0 AND (? = 0 OR ${StoryJob.NOT_A_LEAD_UP})",
            cluster, actOnly,
        ) { it.getLong(1) to it.getLong(2) }.single()
        return all > 0 && english == 0L
    }

    /** Whether every one of [articles] is a translation. */
    fun allTranslations(store: Store, articles: List<String>): Boolean = articles.isNotEmpty() && articles.all {
        store.long("SELECT COUNT(*) FROM article_translation WHERE source_article_id = ?", it) > 0
    }
}

/**
 * `ingest_gdelt_translated` (U-28; EC-29, O-04): GDELT's translated feed, a quarter hour at a time, as the English
 * one is read ([GdeltIngest]), with its own cursor.
 *
 * All of it cannot be read at US$0: measured on 23 Dec 2026 it holds about 208,000 rows a day, and what the keyword
 * groups flag in it would take about 700 translation requests a day. So three things narrow it, in this order, and
 * only the last asks a model:
 * 1. **The outlet has a tier in the owner's list.** A wider list is the owner's to approve, as the tier list is.
 * 2. **The keyword groups match what GDELT read in the article** (its themes, names and places, in English). The
 *    headline cannot be matched yet: it is in another language.
 * 3. **The headline is put into English** ([Translate]), many to a request, and then has to match a keyword group
 *    itself, as every English headline has to ([GdeltIngest]).
 *
 * The quarter hours of a run are read first and their headlines asked about together, twenty to a request: a
 * quarter hour keeps about three. Nothing is stored until every headline has an answer. When no model answers, the
 * cursor stays and the next run reads the files again; what is already stored is not asked about twice. An answer
 * the model gets wrong twice is passed over, so no headline is asked about without end. A run takes on no further
 * quarter hour once its headlines would fill `pipeline.translate_requests_per_run` requests.
 */
class TranslatedIngest(
    private val http: Transport,
    private val key: String?,
    private val sleep: (Long) -> Unit,
    private val userAgent: String,
) : Job {
    private class Wanted(val row: GdeltFeed.Row, val canonical: String, val domain: String, val original: String)

    /** One quarter hour as read: its rows, those of outlets with a tier, and the headlines to put into English. */
    private class Quarter(val slot: java.time.Instant, val rows: Int, val listed: Int, val wanted: List<Wanted>, val missing: Boolean = false)

    override fun run(context: JobContext): JobResult {
        val config = context.config
        if (!enabled(config)) return JobResult(skipped = "Sources in other languages are switched off in the configuration (sources.gdelt.translated).")
        if (!config.boolean("sources", "gdelt", "enabled", default = true)) {
            return JobResult(skipped = "GDELT is switched off in the configuration (sources.gdelt.enabled).")
        }
        if (key.isNullOrBlank()) return JobResult(skipped = "OPENROUTER_API_KEY is not set.")
        val matcher = HeadlineMatcher(config.listsByKey("pipeline", "queries"))
        if (matcher.isEmpty) return JobResult(skipped = "There are no query sets in pipeline.queries.")
        val store = context.store
        val gapMs = maxOf(5_000L, (config.double("pipeline", "gdelt_min_seconds_between_requests") * 1000).toLong()) + 500
        val feed = GdeltFeed(http, Pacer(context.clock, sleep, gapMs), sleep, userAgent, log = context.log, translated = true)
        val tracking = config.strings("pipeline", "tracking_params")
        val rules = SourceRules.from(config)
        val writer = ArticleWriter(store, rules, tracking, config::licenseFor, context.clock)
        val cursors = Cursors(store, context.clock)
        val client = ModelClient(http, key, store, config, context.clock, sleep, NAME)
        val maxFiles = config.intOr(12, "pipeline", "gdelt_max_files_per_run").coerceAtLeast(1)
        val perRequest = perRequest(config)
        val maxRequests = requestsPerRun(config)

        val newest = when (val listed = feed.newest()) {
            is GdeltFeed.Newest.Ok -> listed.file
            is GdeltFeed.Newest.Failed -> error(listed.detail)
        }
        val slots = GdeltFeed.slots(
            cursors.get("gdelt", CURSOR), newest.slot,
            Duration.ofHours(config.intOr(3, "pipeline", "first_window_hours").toLong()),
            Duration.ofHours(config.intOr(24, "pipeline", "max_backfill_hours").toLong()),
        )
        val counts = sortedMapOf<String, Long>()
        fun add(name: String, n: Long = 1) {
            if (n > 0) counts[name] = (counts[name] ?: 0) + n
        }
        var tried = 0
        var worked = 0
        var lastError: String? = null
        // The quarter hours of this run are read first and their headlines asked about together, so that a request
        // is filled: a quarter hour keeps about three headlines of the tier list's outlets, and a request holds twenty.
        val quarters = ArrayList<Quarter>()
        val seen = HashSet<String>()
        val bound = perRequest * maxRequests
        for (slot in slots) {
            // The run's number of requests bounds the headlines it takes on, between quarter hours and never inside
            // one: a quarter hour is stored whole or not at all, and one that was cut would never be finished.
            if (tried >= maxFiles || context.expired() || quarters.sumOf { it.wanted.size } >= bound) break
            tried++
            val label = "GDELT ${GdeltFeed.stamp(slot)}, translated"
            val read = feed.read(slot, newest.takeIf { it.slot == slot })
            if (read is GdeltFeed.Read.Missing) {
                worked++
                if (slot == newest.slot) {
                    add("pending")
                    context.log("$label: listed but not served yet; the next run reads it.")
                    break
                }
                quarters += Quarter(slot, 0, 0, emptyList(), missing = true)
                continue
            }
            if (read !is GdeltFeed.Read.Ok) {
                lastError = (read as GdeltFeed.Read.Failed).detail
                add("failed")
                context.log("$label failed: $lastError")
                break
            }
            worked++
            // 1 and 2: an outlet with a tier, and an article the keyword groups find in GDELT's English reading of it.
            var listed = 0
            val wanted = read.rows.mapNotNull { row ->
                val canonical = CanonicalUrl.of(row.url, tracking) ?: return@mapNotNull null
                val domain = CanonicalUrl.domain(canonical)
                if (row.language == null || rules.tier(domain) == "TIER_3") return@mapNotNull null
                listed++
                if (!matcher.matches(row.metadata)) return@mapNotNull null
                val original = ArticleWriter.clean(row.title) ?: return@mapNotNull null
                // Read before, in a run that was cut short: its headline is not asked about twice.
                if (store.long("SELECT COUNT(*) FROM source_article WHERE id = ?", ArticleWriter.idFor(canonical)) > 0) return@mapNotNull null
                // GDELT reads a page again in a later quarter hour: once is enough.
                if (!seen.add(canonical)) return@mapNotNull null
                Wanted(row, canonical, domain, original)
            }
            quarters += Quarter(slot, read.rows.size, listed, wanted)
        }
        // 3: the headlines into English. Nothing is stored until every one of them has an answer.
        val english = HashMap<String, Pair<String, String>>()
        var answered = true
        var passed = 0
        for (batch in quarters.flatMap { it.wanted }.chunked(perRequest)) {
            val headlines = batch.mapIndexed { i, w -> Translate.Headline(i + 1, w.row.language!!, w.domain, w.original) }
            when (val answer = client.ask(Translate.PROMPT, Translate.input(headlines)) { o -> Translate.read(o, headlines) }) {
                is Answer.Ok -> batch.forEachIndexed { i, w ->
                    val text = answer.value[i + 1].orEmpty()
                    if (text.isEmpty()) passed++ else english[w.canonical] = text to answer.model
                }
                is Answer.Failed -> {
                    if (GateJob.endsTheRun(answer.reason) || answer.reason.startsWith(ModelClient.NO_ANSWER)) {
                        context.log("the translated feed waits for the next run: ${answer.reason}")
                        answered = false
                    } else {
                        // The model answered, and wrongly, twice. These headlines are passed over, not asked again.
                        context.log("${batch.size} headlines were not put into English: ${answer.reason}")
                        passed += batch.size
                    }
                }
            }
            if (!answered) break
        }
        if (!answered) {
            // The cursor stays before these quarter hours, and the next run reads them again.
            add("pending", quarters.count { !it.missing }.toLong())
        } else {
            var matched = 0
            var stored = 0
            val made = ArrayList<String>()
            store.transaction {
                for (q in quarters) {
                    if (q.missing) add("missing") else add("files")
                    add("rows", q.rows.toLong())
                    add("listed", q.listed.toLong())
                    add("flagged", q.wanted.size.toLong())
                    for (w in q.wanted) {
                        val (text, model) = english[w.canonical] ?: continue
                        add("translated")
                        val headline = ArticleWriter.headline(text, w.domain)
                        val kept = headline != null && matcher.matches(headline)
                        // Every translation is in the run's log, kept or not: what is not kept is stored nowhere,
                        // and a translation can only be judged beside the headline it was made from.
                        made += "translated ${w.row.language} ${w.domain}: ${w.original} => $text" + if (kept) " [kept]" else ""
                        if (!kept) continue
                        matched++
                        val outcome = writer.write(
                            Candidate(
                                url = w.row.url, title = text, lead = null, outletName = null, language = w.row.language,
                                country = null, publishedAt = w.row.published ?: w.row.seen, byline = null,
                                sourceApi = "gdelt", tone = w.row.tone,
                            ),
                        )
                        if (outcome != ArticleWriter.Outcome.STORED) continue
                        stored++
                        store.execute(
                            "INSERT INTO article_translation (source_article_id, language, original_title, english_names, model, prompt, translated_at) " +
                                "VALUES (?, ?, ?, ?, ?, ?, ?)",
                            ArticleWriter.idFor(w.canonical), w.row.language, w.original.take(ArticleWriter.TITLE_CHARS),
                            JsonArray(w.row.names.map { JsonPrimitive(it) }).toString(), model, Translate.PROMPT.name, context.now(),
                        )
                    }
                    cursors.set("gdelt", CURSOR, q.slot)
                }
            }
            made.forEach(context.log)
            add("untranslated", passed.toLong())
            add("matched", matched.toLong())
            add("stored", stored.toLong())
            val read = quarters.filter { !it.missing }
            if (read.isNotEmpty()) {
                context.log(
                    "translated feed: ${read.size} quarter hours, ${read.sumOf { it.rows }} rows, ${read.sumOf { it.listed }} from outlets with a tier, " +
                        "${read.sumOf { it.wanted.size }} flagged, ${english.size} put into English, $matched matched, $stored new",
                )
            }
        }
        add("deferred", (slots.size - tried).toLong())
        counts["requests"] = client.requests
        if (tried > 0 && worked == 0) error("Every translated GDELT file failed. The last said: $lastError")
        return JobResult(counts)
    }

    companion object {
        const val NAME = "ingest_gdelt_translated"
        val TIMEOUT: Duration = Duration.ofMinutes(8)

        /** The cursor's key: the last quarter hour of the translated feed that has been read. */
        const val CURSOR = "gkg_translated"

        /**
         * Headlines in one request, and requests in one run, where the owner's file does not say.
         *
         * Twenty, measured on staging's first run (2026-12-24): forty headlines took the fast model 7,570 of the
         * 8,000 tokens a request has, after a first try that used them all and returned nothing. That is about 190
         * tokens a headline, most of them the model's own thinking, so twenty leaves half the room free.
         */
        const val PER_REQUEST = 20
        const val REQUESTS_PER_RUN = 6
        val PER_REQUEST_RANGE = 1..60
        val REQUESTS_RANGE = 1..20

        /** `sources.gdelt.translated`: whether sources in other languages are read. Off where it is not said. */
        fun enabled(config: EffectiveConfig): Boolean = config.boolean("sources", "gdelt", "translated", default = false)

        private fun whole(config: EffectiveConfig, name: String, fallback: Int, range: IntRange): Int {
            val e = config.at("pipeline", name) ?: return fallback
            return (e as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull?.takeIf { it in range }
                ?: throw ConfigError("pipeline.$name must be a whole number from ${range.first} to ${range.last}, not $e.")
        }

        fun perRequest(config: EffectiveConfig): Int = whole(config, "translate_headlines_per_request", PER_REQUEST, PER_REQUEST_RANGE)

        fun requestsPerRun(config: EffectiveConfig): Int = whole(config, "translate_requests_per_run", REQUESTS_PER_RUN, REQUESTS_RANGE)

        /** Read when the configuration is: a slip in any of the three is refused before a run starts. */
        fun check(config: EffectiveConfig) {
            enabled(config)
            perRequest(config)
            requestsPerRun(config)
        }
    }
}
