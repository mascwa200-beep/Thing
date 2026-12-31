package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.time.Duration
import java.time.Instant

/**
 * A bench for the judges of a story's lines: stories of production's as they stood when they were read by hand,
 * with links to the pages they were written from and what was found in them (U-49, DEV-57).
 *
 * It is not a golden set. A golden set's labels are two blind labelers', made from the owner's words, and a prompt
 * is scored against it before anything moves (DEV-43). These readings are one reader's, who also writes the judges'
 * prompts. What makes them worth keeping is where they come from: a fault here is a correction on record, made on
 * the owner's word or under a standing answer of the owner's, and found by a reading by hand; where a judge's answer
 * led the reader to one, the fault says so ([JudgeBench.Fault.ledBy]). So a judge
 * can be asked what it finds in stories whose faults are known, which no judge of who said what had been. A count
 * against the bench is a working aid, and nothing is decided by it.
 *
 * No article text is kept (F-02): a case holds the story's own lines and links to its pages.
 */
object JudgeBench {
    const val NAME = "judge-cases"

    /** The lines of a story that a reader sees, in the order a judge is shown them. */
    val FIELDS = listOf("headline", "deck", "cover_line", "crawl", "world_line", "broadcast_script", "summary")

    /**
     * What a reading can find: a speaker given what the reports do not have them say (U-47), a speaker's claim said
     * as plain fact (U-51), a line that states as fact what no report says (U-52).
     */
    val KINDS = listOf("speaker", "claim", "unsupported")

    private val REQUIRED = listOf("headline", "deck", "summary")
    private val TIERS = setOf("PRIMARY", "TIER_1", "TIER_2", "TIER_3")
    private val STORY_ID = Regex("st-[0-9a-f]{16}")
    private val CASE_KEYS = setOf("id", "written", "prompt", "read", "lines", "sources", "faults", "left")
    private val DIGEST = Regex("[0-9a-f]{64}")
    private val PROMPT_NAME = Regex("prompt\\.[a-z_]+\\.v[0-9]+")

    /**
     * A page a story was written from, and what its text came to when the story was written: a count of [words] and
     * a digest, [sha256], and no text. A page that was not read, or that reads differently now, is no fair witness
     * that words stand in no report.
     */
    data class Source(val outlet: String, val tier: String, val url: String, val words: Int, val sha256: String)

    /**
     * Words of [field] that were corrected afterwards, and of which [kinds]. [ledBy] names the judge whose answer led
     * the reader to them, where one did: such a fault is on record because that judge put it up, so it is no fair
     * hit of that judge.
     */
    data class Fault(val field: String, val text: String, val kinds: List<String>, val ledBy: String?)

    /** Words of [field] that were seen and left as not untrue, and [why]. */
    data class Left(val field: String, val text: String, val why: String)

    /**
     * A story as it stood when it was read: its [lines] by field (a story may have no cover line), the pages it was
     * written from, and what the reading found. [read] says which kinds it was read for.
     */
    data class Case(
        val id: String, val written: String, val prompt: String, val read: List<String>,
        val lines: Map<String, String?>, val sources: List<Source>, val faults: List<Fault>, val left: List<Left>,
    )

    /** Reads a bench strictly: a slip in it would be counted as a judge's miss or a judge's false alarm. */
    fun parse(text: String, name: String = NAME): List<Case> {
        val root = Json.parseToJsonElement(text) as? JsonObject ?: throw IllegalArgumentException("$name is not a JSON object.")
        only(root, setOf("_note", "cases"), name)
        root.string("_note") ?: throw IllegalArgumentException("$name has no _note saying what it is.")
        val list = root["cases"] as? JsonArray ?: throw IllegalArgumentException("$name: cases must be an array.")
        require(list.isNotEmpty()) { "$name has no cases." }
        val seen = HashSet<String>()
        return list.mapIndexed { i, e ->
            val o = e as? JsonObject ?: throw IllegalArgumentException("$name: case $i is not an object.")
            val id = o.string("id")?.takeIf { STORY_ID.matches(it) } ?: throw IllegalArgumentException("$name: case $i has no story id.")
            val at = "$name: $id"
            only(o, CASE_KEYS, at)
            require(seen.add(id)) { "$at appears twice." }
            val written = o.string("written")?.takeIf { runCatching { Instant.parse(it) }.isSuccess }
                ?: throw IllegalArgumentException("$at does not say when it was written.")
            val prompt = o.string("prompt")?.takeIf { it.startsWith("prompt.story.v") }
                ?: throw IllegalArgumentException("$at does not name the story prompt that wrote it.")
            val read = kinds(o["read"], "$at: read")
            val lo = o["lines"] as? JsonObject ?: throw IllegalArgumentException("$at has no lines.")
            only(lo, FIELDS.toSet(), "$at: lines")
            val lines = FIELDS.associateWith { f ->
                lo[f].takeUnless { it is JsonNull }?.let { v ->
                    (v as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
                        ?: throw IllegalArgumentException("$at: $f must be text or null.")
                }
            }
            for (f in REQUIRED) require(lines[f] != null) { "$at has no $f." }
            val sources = (o["sources"] as? JsonArray ?: throw IllegalArgumentException("$at has no sources.")).map { s ->
                val so = s as? JsonObject ?: throw IllegalArgumentException("$at has a source that is not an object.")
                only(so, setOf("outlet", "tier", "url", "words", "sha256"), "$at: a source")
                Source(
                    so.string("outlet") ?: throw IllegalArgumentException("$at has a source with no outlet."),
                    so.string("tier")?.takeIf { it in TIERS } ?: throw IllegalArgumentException("$at has a source with no tier."),
                    so.string("url")?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                        ?: throw IllegalArgumentException("$at has a source with no link."),
                    (so["words"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull?.takeIf { it > 0 }
                        ?: throw IllegalArgumentException("$at has a source that does not say how many words its page gave."),
                    so.string("sha256")?.takeIf { DIGEST.matches(it) }
                        ?: throw IllegalArgumentException("$at has a source with no digest of its page's text."),
                )
            }
            require(sources.size in 1..3) { "$at has ${sources.size} sources; a story is written from one to three pages." }
            val faults = (o["faults"] as? JsonArray ?: throw IllegalArgumentException("$at: faults must be an array.")).map { f ->
                val fo = f as? JsonObject ?: throw IllegalArgumentException("$at has a fault that is not an object.")
                only(fo, setOf("field", "text", "kinds", "led_by"), "$at: a fault")
                val (field, words) = standing(fo, lines, at)
                val ledBy = fo["led_by"].takeUnless { it is JsonNull }?.let { v ->
                    (v as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { PROMPT_NAME.matches(it) }
                        ?: throw IllegalArgumentException("$at has a fault led by $v, which is no judge's prompt.")
                }
                Fault(field, words, kinds(fo["kinds"], "$at: a fault's kinds"), ledBy)
            }
            val left = (o["left"] as? JsonArray ?: throw IllegalArgumentException("$at: left must be an array.")).map { l ->
                val l2 = l as? JsonObject ?: throw IllegalArgumentException("$at has words left that are not an object.")
                only(l2, setOf("field", "text", "why"), "$at: words left")
                val (field, words) = standing(l2, lines, at)
                Left(field, words, l2.string("why") ?: throw IllegalArgumentException("$at leaves words without saying why."))
            }
            Case(id, written, prompt, read, lines, sources, faults, left)
        }
    }

    const val KEY = "bench_cases_per_run"

    /** How many cases a run may put to a judge. Each is one request, of a minute or three. */
    val PER_RUN = 0..8

    /** `pipeline.bench_cases_per_run`, read strictly. Where it is not set no case is put to any judge. */
    fun perRun(config: EffectiveConfig): Int {
        val e = config.at("pipeline", KEY) ?: return 0
        val n = (e as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
        if (n == null || n !in PER_RUN) throw ConfigError("pipeline.$KEY must be a whole number from ${PER_RUN.first} to ${PER_RUN.last}, not $e.")
        return n
    }

    /**
     * A judge of a story's lines as the bench asks it: its [prompt], when that prompt's text was [fixed], and [ask],
     * which shows it a case's sources and lines and gives back its answer in the form it is kept in, a list with one
     * entry for each line.
     */
    class Judge(val prompt: Prompt, val fixed: Instant, val ask: (ModelClient, List<StorySource>, List<Item>, Int) -> Answer<String>)

    private fun <T> kept(a: Answer<T>, rows: (T) -> String): Answer<String> = when (a) {
        is Answer.Ok -> Answer.Ok(rows(a.value), a.model, a.attempts)
        is Answer.Failed -> a
    }

    /**
     * The base line: the judge of who said what as it stands. Its prompt was written for a deck and a summary;
     * here it is shown every line. Its text is that of 27 Dec, 16:46 UTC.
     */
    val SPEAKER = Judge(SpeakerJudge.PROMPT, Instant.parse("2026-12-27T16:46:17Z")) { client, sources, items, words ->
        kept(client.ask(SpeakerJudge.PROMPT, SpeakerJudge.input(sources, items.map { it.text }, words)) { SpeakerJudge.read(it, items.size) }) { answer(it, sources) }
    }

    /**
     * The reader of every line for all three kinds of fault ([LinesJudge]). Its text was final at 16:40 UTC on 29 Dec,
     * nine minutes before the commit that carries it.
     */
    val LINES = Judge(LinesJudge.PROMPT, Instant.parse("2026-12-29T16:40:00Z")) { client, sources, items, words ->
        kept(client.ask(LinesJudge.PROMPT, LinesJudge.input(sources, items, words)) { LinesJudge.read(it, items, sources.map { s -> s.index }.toSet()) }) {
            LinesJudge.answer(it, sources)
        }
    }

    /** The judges the cases are put to. The one added last is the one being measured. */
    val JUDGES: List<Judge> = listOf(SPEAKER, LINES)

    /**
     * Whether [case] is a fair test of [judge]: its story was written after the judge's prompt was fixed, so whoever
     * wrote the prompt cannot have read the story first.
     */
    fun fresh(case: Case, judge: Judge): Boolean = Instant.parse(case.written).isAfter(judge.fixed)

    /**
     * The pairs of a case and a judge that have no answer yet, in the order they are asked; [kept] holds a case's id
     * with a judge's prompt. The fair tests go first, the judge added last before the others; then every other pair,
     * judge by judge. Within a judge the bench's order stands.
     */
    fun due(cases: List<Case>, judges: List<Judge>, kept: Set<Pair<String, String>>): List<Pair<Case, Judge>> {
        val open = judges.flatMap { judge -> cases.filter { (it.id to judge.prompt.name) !in kept }.map { it to judge } }
        val (fair, rest) = open.partition { (case, judge) -> fresh(case, judge) }
        return judges.asReversed().flatMap { judge -> fair.filter { it.second === judge } } + rest
    }

    /** A line a judge is shown: line [n] of a case, which stands in [field]. */
    data class Item(val n: Int, val field: String, val text: String)

    private val OF_SENTENCES = setOf("deck", "broadcast_script", "summary")

    /**
     * Every line of [case] that a reader sees, in the order of [FIELDS]: a headline, a cover line, a crawl and a
     * world line whole, and a deck, a script and a summary sentence by sentence.
     */
    fun items(case: Case): List<Item> = items(case.lines)

    /** The same for a story's lines by field. */
    fun items(lines: Map<String, String?>): List<Item> {
        val out = ArrayList<Item>()
        for (f in FIELDS) {
            val text = lines[f] ?: continue
            val parts = if (f in OF_SENTENCES) SpeakerJudge.sentences(text, "") else listOf(text.trim())
            parts.forEach { out += Item(out.size + 1, f, it) }
        }
        return out
    }

    /** What a judge said, as it said it, and whether the words it gives stand in the page it names. */
    fun answer(findings: List<SpeakerJudge.Finding>, sources: List<StorySource>): String = buildJsonArray {
        findings.forEach { f ->
            add(buildJsonObject {
                put("n", f.n)
                put("speaker", f.speaker)
                put("whose", f.whose)
                put("source", f.source)
                put("words", f.words)
                put("stands", SpeakerJudge.stands(sources.firstOrNull { it.index == f.source }, f.words))
            })
        }
    }.toString()

    /** The bench bundled with the engine. */
    fun bundled(): List<Case> =
        JudgeBench::class.java.getResourceAsStream("/worldstate/bench/$NAME.json")!!.use { parse(it.readBytes().toString(Charsets.UTF_8)) }

    private fun only(o: JsonObject, keys: Set<String>, where: String) {
        require(o.keys == keys) { "$where must hold ${keys.joinToString(", ")} and nothing else, not ${o.keys.joinToString(", ")}." }
    }

    /** The words an entry names, which have to stand in the field it names, letter for letter. */
    private fun standing(o: JsonObject, lines: Map<String, String?>, where: String): Pair<String, String> {
        val field = o.string("field")?.takeIf { it in FIELDS } ?: throw IllegalArgumentException("$where names a field that is not one of a story's.")
        val words = (o["text"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("$where names no words of its $field.")
        require(lines[field]?.contains(words) == true) { "$where: its $field does not hold \"${words.take(60)}\"." }
        return field to words
    }

    private fun kinds(e: JsonElement?, where: String): List<String> {
        val list = (e as? JsonArray)?.map { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
            ?: throw IllegalArgumentException("$where must be a list.")
        require(list.isNotEmpty() && list.all { it in KINDS } && list.toSet().size == list.size) {
            "$where must name one or more of ${KINDS.joinToString(", ")}, each once, not $e."
        }
        return list.filterNotNull()
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
}

/**
 * Puts the bench's cases to the judges of a story's lines and keeps what each says (U-49, DEV-57).
 *
 * A case is a story of production's with links to the pages it was written from. The pages are read again here, with
 * the engine's own reader, and the judge is shown every line of the story beside them. What it answers is kept as it
 * gave it, one row for a case and a judge, with the lines it was shown and what each page gave: an outlet, an outcome,
 * a count of words and a digest of its text, and no text. No story of this profile is read or changed, and nothing
 * is refused.
 *
 * A case none of whose pages can be read is put to no judge and keeps no row: it waits for a run that can read them.
 * Where no model answers, or the day's ceiling stops the request, there is no answer to keep either, and the run
 * asks no more ([StoryJob.waitsForTheNextRun]). An answer that could not be read after the client's retry is the
 * judge's own failure with that case; it is kept as such, so that the case is not asked about at every run.
 */
class JudgeBenchJob(
    private val http: Transport,
    private val key: String?,
    private val sleep: (Long) -> Unit,
    private val cases: () -> List<JudgeBench.Case> = JudgeBench::bundled,
    private val judges: List<JudgeBench.Judge> = JudgeBench.JUDGES,
    private val fetcher: (EffectiveConfig) -> Fetcher,
) : Job {

    override fun run(context: JobContext): JobResult {
        val store = context.store
        val config = context.config
        val perRun = JudgeBench.perRun(config)
        if (perRun == 0) return JobResult(skipped = "The bench's cases are put to no judge here (pipeline.${JudgeBench.KEY}).")
        if (key.isNullOrBlank()) return JobResult(skipped = "OPENROUTER_API_KEY is not set.")
        val kept = store.query("SELECT case_id, judge FROM bench_answer") { it.getString(1) to it.getString(2) }.toSet()
        val all = cases()
        val due = JudgeBench.due(all, judges, kept).take(perRun)
        if (due.isEmpty()) return JobResult(skipped = "Every case of the bench has been put to every judge.")
        val client = ModelClient(http, key, store, config, context.clock, sleep, NAME)
        val fetch = fetcher(config)
        val words = SpeakerScreenJob.wordsPerArticle(config)
        val now = context.now()
        val counts = sortedMapOf("due" to due.size.toLong(), "answered" to 0L, "unread" to 0L, "unusable" to 0L)
        for ((case, judge) in due) {
            if (context.expired()) break
            val items = JudgeBench.items(case)
            val read = case.sources.mapIndexed { i, s -> fetch.fetch("bench-${i + 1}", s.url, s.outlet, s.tier, null, "") }
            val sources = read.mapIndexed { i, r -> StorySource(i + 1, r.articleId, r.outlet, r.tier, null, "", r.text) }
            if (sources.none { it.text != null }) {
                counts["unread"] = counts.getValue("unread") + 1
                context.log("$NAME: none of ${case.id}'s pages could be read (${read.joinToString(", ") { "${it.outlet} ${it.outcome}" }}); it waits.")
                continue
            }
            val pages = buildJsonArray {
                read.forEach { r -> add(buildJsonObject { put("outlet", r.outlet); put("outcome", r.outcome.name); put("words", r.text?.let(::wordCount) ?: 0); put("sha256", r.hash) }) }
            }.toString()
            val shown = buildJsonArray { items.forEach { add(buildJsonObject { put("n", it.n); put("field", it.field); put("text", it.text) }) } }.toString()
            fun keep(model: String?, answer: String, note: String?) = store.execute(
                "INSERT INTO bench_answer (case_id, judge, at, model, items, pages, answer, note) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                case.id, judge.prompt.name, now, model, shown, pages, answer, note,
            )
            when (val a = judge.ask(client, sources, items, words)) {
                is Answer.Ok -> {
                    counts["answered"] = counts.getValue("answered") + 1
                    keep(a.model, a.value, null)
                }
                is Answer.Failed -> {
                    if (StoryJob.waitsForTheNextRun(a)) {
                        counts["unanswered"] = 1
                        break
                    }
                    counts["unusable"] = counts.getValue("unusable") + 1
                    keep(null, "[]", "${SpeakerScreenJob.UNUSABLE}${a.reason}".take(300))
                }
            }
        }
        counts["requests"] = client.requests
        return JobResult(counts)
    }

    companion object {
        const val NAME = "judge_bench"
        val TIMEOUT: Duration = Duration.ofMinutes(20)
    }
}
