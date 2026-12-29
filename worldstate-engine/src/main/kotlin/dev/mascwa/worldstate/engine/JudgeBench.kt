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
 * the owner's word or under a standing answer of the owner's, before any prompt was written against it. So a judge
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

    data class Source(val outlet: String, val tier: String, val url: String)

    /** Words of [field] that were corrected afterwards, and of which [kinds]. */
    data class Fault(val field: String, val text: String, val kinds: List<String>)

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
                only(so, setOf("outlet", "tier", "url"), "$at: a source")
                Source(
                    so.string("outlet") ?: throw IllegalArgumentException("$at has a source with no outlet."),
                    so.string("tier")?.takeIf { it in TIERS } ?: throw IllegalArgumentException("$at has a source with no tier."),
                    so.string("url")?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                        ?: throw IllegalArgumentException("$at has a source with no link."),
                )
            }
            require(sources.size in 1..3) { "$at has ${sources.size} sources; a story is written from one to three pages." }
            val faults = (o["faults"] as? JsonArray ?: throw IllegalArgumentException("$at: faults must be an array.")).map { f ->
                val fo = f as? JsonObject ?: throw IllegalArgumentException("$at has a fault that is not an object.")
                only(fo, setOf("field", "text", "kinds"), "$at: a fault")
                val (field, words) = standing(fo, lines, at)
                Fault(field, words, kinds(fo["kinds"], "$at: a fault's kinds"))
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
     * A judge of a story's lines as the bench asks it: its [prompt], and [ask], which shows it a case's sources
     * and lines and gives back its answer in the form it is kept in, a list with one entry for each line.
     */
    class Judge(val prompt: Prompt, val ask: (ModelClient, List<StorySource>, List<Item>, Int) -> Answer<String>)

    private fun <T> kept(a: Answer<T>, rows: (T) -> String): Answer<String> = when (a) {
        is Answer.Ok -> Answer.Ok(rows(a.value), a.model, a.attempts)
        is Answer.Failed -> a
    }

    /**
     * The base line: the judge of who said what as it stands. Its prompt was written for a deck and a summary;
     * here it is shown every line.
     */
    val SPEAKER = Judge(SpeakerJudge.PROMPT) { client, sources, items, words ->
        kept(client.ask(SpeakerJudge.PROMPT, SpeakerJudge.input(sources, items.map { it.text }, words)) { SpeakerJudge.read(it, items.size) }) { answer(it, sources) }
    }

    /** The reader of every line for all three kinds of fault ([LinesJudge]). */
    val LINES = Judge(LinesJudge.PROMPT) { client, sources, items, words ->
        kept(client.ask(LinesJudge.PROMPT, LinesJudge.input(sources, items, words)) { LinesJudge.read(it, items, sources.map { s -> s.index }.toSet()) }) {
            LinesJudge.answer(it, sources)
        }
    }

    /** The judges the cases are put to, each in its turn: every case to the first before any to the second. */
    val JUDGES: List<Judge> = listOf(SPEAKER, LINES)

    /** A line a judge is shown: line [n] of a case, which stands in [field]. */
    data class Item(val n: Int, val field: String, val text: String)

    private val OF_SENTENCES = setOf("deck", "broadcast_script", "summary")

    /**
     * Every line of [case] that a reader sees, in the order of [FIELDS]: a headline, a cover line, a crawl and a
     * world line whole, and a deck, a script and a summary sentence by sentence.
     */
    fun items(case: Case): List<Item> {
        val out = ArrayList<Item>()
        for (f in FIELDS) {
            val text = case.lines[f] ?: continue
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
 * gave it, one row for a case and a judge, with the lines it was shown and what each page gave: an outlet, an outcome
 * and a count of words, and no text. No story of this profile is read or changed, and nothing is refused.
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
        val due = judges.flatMap { judge -> all.filter { (it.id to judge.prompt.name) !in kept }.map { it to judge } }.take(perRun)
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
                read.forEach { r -> add(buildJsonObject { put("outlet", r.outlet); put("outcome", r.outcome.name); put("words", r.text?.let(::wordCount) ?: 0) }) }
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
