package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.Duration
import java.time.Instant
import java.util.Locale

/** One article a story is written from, as the prompt's SOURCES list numbers it. */
class StorySource(
    val index: Int, val articleId: String, val outlet: String, val tier: String, val date: String?, val title: String, val text: String?,
    /**
     * Of a report in another language (U-28, DEV-36): the language, by GDELT's code; the outlet's own headline, of
     * which [title] is a translation; and the places GDELT read in the article, by their English names.
     */
    val language: String? = null, val originalTitle: String? = null, val places: List<String> = emptyList(),
) {
    /**
     * The outlet's own words, which are all that a check reads: its headline and its text. Of a report in another
     * language the headline is the outlet's own, never the translation the writer is shown: a model's words
     * ground nothing a model writes.
     */
    val own: List<String> get() = listOfNotNull(if (language == null) title else originalTitle, text)
}

/**
 * §18.3 (ETH-09): what a draft says of an image, an audio recording or a video of uncertain origin that the story
 * rests on. A draft has one only when it says there is such evidence. With [hold] the story is held and not
 * published. Without it, [verifiedBy] is the Tier 1 outlet or the primary source whose own words say it was verified.
 */
class MediaEvidence(val hold: String?, val verifiedBy: String?)

/** A draft that passed every check (§9.8), ready to store. */
class StoryDraft(
    val role: PlotRole, val secondaryRole: PlotRole?, val followsFrom: String?,
    val system: WorldSystem, val secondarySystems: List<WorldSystem>,
    val breadth: Int, val depth: Int, val durability: Int, val velocity: Velocity,
    val storylineId: String?, val newStorylineTitle: String?, val newStorylineDefinition: String?,
    val places: JsonArray, val sectors: List<String>, val groups: List<Triple<String, String, Int?>>,
    val players: List<Triple<String, PlayerKind, String>>, val sensitiveFlags: List<String>,
    val headline: String, val deck: String, val summary: String, val coverLine: String?, val script: String,
    val crawl: String, val keyFigures: JsonArray, val quote: JsonObject?, val worldLine: String,
    val media: MediaEvidence? = null,
)

/**
 * Classify, write, verify and hold (§9.7, §9.8), for each cluster the gate passed (Phase 2, P2.4).
 *
 * - **Corroboration first (§9.4).** A cluster resting on a single Tier 3 source is held for the owner before
 *   any model is asked, because the free daily allowance is better spent on stories that can publish.
 * - **Fetched text lives for this run only (DEV-09).** Up to three articles; titles alone when none gives
 *   text, flagged `limited_source_text`.
 * - **One call writes the story (DEV-10).** Classification and text come back together, because the free
 *   allowance (DEV-05) cannot carry two calls per story beside the gate; the golden sets measure the result.
 * - **Every check of §9.8** runs in code, with §14.13's one retry carrying the reasons. A second failure
 *   holds the draft, with its reasons, in `review_task`.
 * - **A fault of form does not lose a story (DEV-19, the owner's U-13).** On the retry, a fault in a part §9.7
 *   calls optional (the quote, the cover line) drops that part and the story publishes without it. A draft
 *   refused twice for form alone (a length, a count) is held as §14.13 says and tried again at later runs,
 *   [FORM_RETRIES] times; any other hold waits for its cluster to grow. Facts are as strict as ever.
 * - **A story is re-written when the act arrives** (§9.3 step 4, PIP-07): [StoryRewrite], before the waiting
 *   clusters are taken up.
 * - **The sources' strength is kept.** A story without corroboration for a turning point or a tectonic
 *   magnitude publishes with a lower role or magnitude, and one with thin sources publishes Unconfirmed.
 */
class StoryJob(
    private val http: Transport,
    private val key: String?,
    private val sleep: (Long) -> Unit,
    private val fetcher: (EffectiveConfig) -> Fetcher,
) : Job {

    override fun run(context: JobContext): JobResult {
        val store = context.store
        val config = context.config
        val now = context.now()
        // The owner's word first (DEV-29): a join named in `pipeline.story_unjoin` is taken apart before anything
        // is settled. It asks no model, and the cluster is taken up again in this very run.
        val unjoined = StoryAttach.toUnjoin(config).count { cluster ->
            when (val u = StoryAttach.unjoin(store, cluster, now)) {
                is StoryAttach.Unjoined.Done -> {
                    context.log("story: cluster $cluster no longer belongs to ${u.story}, which loses ${u.sources.size} of its sources (pipeline.story_unjoin).")
                    true
                }
                is StoryAttach.Unjoined.Refused -> {
                    context.log("story: cluster $cluster stays where it is: ${u.why}")
                    false
                }
                StoryAttach.Unjoined.NotJoined -> false
            }
        }
        // The owner's word again (U-42, DEV-51): a part of a published story named in `pipeline.story_corrections` is
        // corrected before anything is settled. It asks no model; it reads the story's own sources again, and a
        // correction already made reads nothing.
        val corrected = StoryCorrection.named(config).count { c ->
            val outcome = StoryCorrection.apply(store, config, c, now, { EntityExtractor.bundled() }) { articles ->
                fetched(store, fetcher(config), Fetcher.chooseAmong(store, articles, MAX_ARTICLES), now)
            }
            when (outcome) {
                StoryCorrection.Outcome.Done -> {
                    context.log("story: ${c.story}'s ${c.field} is corrected on the owner's word (pipeline.story_corrections): ${c.note}")
                    true
                }
                is StoryCorrection.Outcome.Refused -> {
                    context.log("story: the correction of ${c.story}'s ${c.field} is not made: ${outcome.why}")
                    false
                }
                StoryCorrection.Outcome.Already -> false
            }
        }
        if (key.isNullOrBlank()) return JobResult(skipped = "OPENROUTER_API_KEY is not set.")
        val passed = waiting(store, config, now)
        val extractor = EntityExtractor.bundled()
        val counts = sortedMapOf("waiting" to passed.size.toLong(), "attached" to 0L, "written" to 0L, "held" to 0L, "unconfirmed" to 0L, "corroboration_holds" to 0L)
        // What the run gave this job, so its record says which limit it ran under (U-18).
        counts["minutes"] = (Duration.between(now, context.deadline).seconds + 30) / 60
        if (unjoined > 0) counts["unjoined"] = unjoined.toLong()
        if (corrected > 0) counts["corrected"] = corrected.toLong()

        // U-14: what costs no request does not wait behind the slow work. In production two re-writes and one
        // cluster used the job's twelve minutes while 51 clusters waited, most of them needing no model at all.
        // So before anything is asked, every waiting cluster that is the same event as a story at the clusterer's
        // own similarity joins it. The single sources are held after the slow work (see the end of the run).
        val waiting = settleUnasked(store, config, passed, now, extractor, counts, holds = false)

        // After the joins, because a cluster that has just joined a story may be what makes it due.
        val rewrites = StoryRewrite.due(store, config, now)
        // A run that only made a correction says so in its record, and is no skipped run.
        if (passed.isEmpty() && rewrites.isEmpty() && corrected == 0) return JobResult(skipped = "No passed cluster is waiting for its story.")
        val client = ModelClient(http, key, store, config, context.clock, sleep, NAME)
        val fetch = fetcher(config)
        val prompt = prompt(config)
        if (rewrites.isNotEmpty()) counts["rewrites_due"] = rewrites.size.toLong()
        var stopped = false

        // U-14: a run's number (`pipeline.stories_per_run`: eight since U-19, five before) are the clusters given
        // to the writer. One that is attached to a story, or held as a single source, costs little and uses none
        // of them. Taking five clusters of any outcome left the queue growing while most of the five never
        // reached the writer (26 of the first 34 under gate v3). The loop ends before it asks anything about one
        // more, so no request is spent on a cluster that cannot be written in this run.
        val perRun = perRun(config)
        var toWriter = 0
        val readsAlone = ReportsAlone.on(config)

        /** Gives [clusters] to the writer in their order, until the run's number, the job's time or a silent model ends the writing. */
        fun writeFrom(clusters: List<String>) {
            for (cluster in clusters) {
                if (stopped || context.expired() || toWriter >= perRun) break
                // §9.3 step 4 (DEV-11): the same event as a story already written joins that story, unwritten.
                val decision = StoryAttach.decide(store, config, cluster, now, extractor, client)
                if (decision is StoryAttach.Decision.Attach) {
                    StoryAttach.attach(store, cluster, decision.storyId, now)
                    counts.merge("attached", 1L) { a, b -> a + b }
                    continue
                }
                // DEV-55: the reports this story would be written from are each read by the gate by itself first
                // ([ReportsAlone]). One that is still unread keeps the cluster waiting: nothing is held, and the
                // next run's gate reads it.
                if (readsAlone && ReportsAlone.unread(store, config, cluster).isNotEmpty()) {
                    counts.merge("awaiting_readings", 1L) { a, b -> a + b }
                    continue
                }
                // Where every report was read as the lead-up, none reports the act. The pass was given to them
                // together, and the cluster is held until a report of the act joins it.
                if (readsAlone && ReportsAlone.noneReportsTheAct(store, cluster)) {
                    hold(store, cluster, store.long("SELECT COUNT(*) FROM cluster_member WHERE cluster_id = ?", cluster).toInt(), "HOLD", ReportsAlone.NONE, null, now)
                    counts.merge("lead_up_holds", 1L) { a, b -> a + b }
                    continue
                }
                // U-11, U-13: where the gate has called some of the cluster's articles reports of a lead-up, the story
                // is built from the others, which report the act.
                val act = actOnly(store, cluster)
                val members = members(store, cluster, act)
                // What a hold records, and what [waiting] compares when it asks whether a held cluster has grown: the
                // whole cluster. After a "not yet", `members` is only the act's reports, and a hold that recorded their
                // number would find the cluster "grown" at once and take it up again every run.
                val size = store.long("SELECT COUNT(*) FROM cluster_member WHERE cluster_id = ?", cluster).toInt()
                val corroboration = Corroborate.outcome(members.map { Corroborate.Source(it.tier, it.independent, it.opinion) })
                if (corroboration == Corroboration.HOLD) {
                    holdSingleSource(store, cluster, now)
                    counts.merge("corroboration_holds", 1L, { a, b -> a + b })
                    continue
                }
                // U-30 (the owner: "Wait for English"): the writer is given no translated report, and a cluster whose
                // reports are all translations has nothing it may read. It is held, and written when an English report
                // has joined it. That is so under every prompt before the fifth. Under the fifth the writer reads them
                // and the checks read the outlets' own words (DEV-36); no profile writes with it.
                // After a "not yet" the reports that count are the act's: where those are all translations the cluster
                // is held the same way, though its lead-up was reported in English. The writer is never asked with
                // nothing to read.
                // More candidates than pages wanted: a page that copies one already read gives its place to the next (DEV-54).
                val chosen = Fetcher.choose(store, cluster, MAX_ARTICLES + Fetcher.SPARES, act, translations = readsLanguages(prompt))
                if (chosen.isEmpty() && Translate.onlyTranslations(store, cluster, act)) {
                    hold(store, cluster, size, "HOLD", if (act) Translate.ACT_NOT_READ_YET else Translate.NOT_READ_YET, null, now)
                    counts.merge("translated_holds", 1L) { a, b -> a + b }
                    continue
                }
                // U-10: under the owner's definition the gate's kind travels with the cluster and can fix its role.
                val gateKind = if (config.gateDefinition().namesKinds) gateKind(store, cluster) else null
                toWriter++
                chosen.count { it.language != null }.takeIf { it > 0 }?.let { n -> counts.merge("translated_reports", n.toLong()) { a, b -> a + b } }
                val written = write(context, client, fetch, extractor, prompt, chosen, gateKind, notStory = null, now = now)
                if (written.copies > 0) counts.merge("copies_passed_over", written.copies.toLong()) { a, b -> a + b }
                when (val answer = written.answer) {
                    is Answer.Ok -> {
                        val media = answer.value.media
                        val mediaHold = media?.hold
                        if (mediaHold != null) {
                            // §18.3 (ETH-09): held, and not published. The cluster is written again when it has grown,
                            // which is when a Tier 1 outlet or a primary source may have verified what it rests on.
                            hold(store, cluster, size, "HOLD", mediaHold, null, now)
                            context.log("story: $cluster is held: $mediaHold")
                            counts.merge("media_holds", 1L) { a, b -> a + b }
                        } else {
                            if (media != null) {
                                context.log("story: $cluster rests on an image, audio or video that ${media.verifiedBy} verified (§18.3).")
                                counts.merge("media_verified", 1L) { a, b -> a + b }
                            }
                            val big = Corroborate.carriesBigClaims(members.map { Corroborate.Source(it.tier, it.independent, it.opinion) })
                            save(store, config, cluster, members, answer.value, corroboration == Corroboration.UNCONFIRMED, big, written.limited, answer.model, now, prompt.name)
                            counts.merge("written", 1L, { a, b -> a + b })
                            if (corroboration == Corroboration.UNCONFIRMED) counts.merge("unconfirmed", 1L, { a, b -> a + b })
                        }
                    }
                    is Answer.Failed -> {
                        // Nothing was wrong with the draft: no request could be sent, or no model answered. The
                        // cluster waits for the next run, and so does every other, rather than spend requests.
                        if (waitsForTheNextRun(answer)) {
                            context.log("story: $cluster waits for the next run: ${answer.reason}")
                            stopped = true
                            break
                        }
                        // A draft the model could not finish is no fault of the cluster's: like a fault of form it is
                        // tried again at the next runs and not held until the cluster grows (DEV-19).
                        hold(store, cluster, size, "HOLD", answer.reason, null, now, formOnly = written.formOnly || answer.reason.startsWith(ModelClient.CUT_OFF))
                        counts.merge("held", 1L, { a, b -> a + b })
                    }
                }
        
            }
        }

        // §9.11's urgent path, as far as an hourly run has one (PIP-38, EC-10; DEV-33): a cluster that looks TECTONIC
        // on the gate's HIGH confidence and a strong source's report is written before anything else is asked, the
        // re-writes included. A model that gives it no answer ends the run's writing, as for any cluster.
        val urgent = urgent(store, waiting)
        if (urgent.isNotEmpty()) {
            counts["urgent"] = urgent.size.toLong()
            writeFrom(urgent)
        }

        // §9.3 step 4 (U-13): a story written before the act is re-written from the reports of the act, with the
        // writer and the checks of a new story. First, because a headline that says an act is still to come is
        // wrong on the ticker now.
        var rewritesTried = 0
        for (due in rewrites) {
            if (stopped || context.expired() || rewritesTried >= setting(config, "rewrites_per_run", StoryRewrite.PER_RUN)) break
            val reports = StoryRewrite.reports(store, due.storyId, due.clusters)
            val members = reports.map { it.member }
            val corroboration = Corroborate.outcome(members.map { Corroborate.Source(it.tier, it.independent, it.opinion) })
            // §9.4: a single Tier 3 report of the act re-writes nothing. The story waits for a second source.
            if (corroboration == Corroboration.HOLD) continue
            // U-30: reports of the act that are all translations re-write nothing. The writer is not given them, and
            // an opinion piece among them is no report to read either. The story waits for a report in English.
            val chosenReports = Fetcher.chooseAmong(store, members.map { it.articleId }, MAX_ARTICLES + Fetcher.SPARES)
            if (chosenReports.isEmpty() && Translate.allTranslations(store, members.filter { !it.opinion }.map { it.articleId })) {
                counts.merge("rewrites_await_english", 1L) { x, y -> x + y }
                continue
            }
            rewritesTried++
            val cluster = StoryRewrite.mainCluster(store, due.clusters, reports)
            val gateKind = if (config.gateDefinition().namesKinds) gateKind(store, cluster) else null
            val written = write(context, client, fetch, extractor, prompt, chosenReports, gateKind, notStory = due.storyId, now = now)
            if (written.copies > 0) counts.merge("copies_passed_over", written.copies.toLong()) { x, y -> x + y }
            when (val answer = written.answer) {
                is Answer.Ok -> {
                    // A re-write is of the same event: a cluster joined in error brings the reports of another act,
                    // and must not be able to replace the story's event with its own (StoryRewrite.strayed).
                    val strayed = StoryRewrite.strayed(store, due.storyId, answer.value, extractor)
                    val mediaHold = answer.value.media?.hold
                    if (strayed.isNotEmpty()) {
                        val reason = "${StoryRewrite.ANOTHER_EVENT}: it does not name ${strayed.joinToString(", ")}."
                        StoryRewrite.strayedTry(store, due.storyId, reports.size, reason, now)
                        context.log("story: the re-write of ${due.storyId} was refused and the story stays as it was: $reason")
                        counts.merge("rewrites_refused", 1L) { x, y -> x + y }
                        counts.merge("rewrites_strayed", 1L) { x, y -> x + y }
                    } else if (mediaHold != null) {
                        // §18.3 (ETH-09): a re-write that rests on unverified media replaces nothing.
                        StoryRewrite.refused(store, due.storyId, reports.size, mediaHold, now)
                        context.log("story: the re-write of ${due.storyId} was refused and the story stays as it was: $mediaHold")
                        counts.merge("rewrites_refused", 1L) { x, y -> x + y }
                        counts.merge("media_holds", 1L) { x, y -> x + y }
                    } else {
                        val big = Corroborate.carriesBigClaims(members.map { Corroborate.Source(it.tier, it.independent, it.opinion) })
                        StoryRewrite.apply(
                            store, config, due.storyId, cluster, reports, answer.value, corroboration == Corroboration.UNCONFIRMED, big, written.limited,
                            answer.model, now, prompt.name,
                        )
                        counts.merge("rewritten", 1L) { x, y -> x + y }
                    }
                }
                is Answer.Failed -> {
                    if (waitsForTheNextRun(answer)) {
                        context.log("story: the re-write of ${due.storyId} waits for the next run: ${answer.reason}")
                        // When no model answered, that may be this request alone. The re-writes end for this
                        // run and this one takes its turn again after the others, but the waiting clusters are
                        // still taken up: one re-write must not keep every new story out, run after run. If no
                        // model answers them either, the job ends there, as it always did.
                        if (answer.reason.startsWith(ModelClient.NO_ANSWER)) {
                            StoryRewrite.unanswered(store, due.storyId, reports.size, answer.reason, now)
                            break
                        }
                        stopped = true
                    } else {
                        StoryRewrite.refused(store, due.storyId, reports.size, answer.reason, now)
                        context.log("story: the re-write of ${due.storyId} was refused and the story stays as it was: ${answer.reason}")
                        counts.merge("rewrites_refused", 1L) { x, y -> x + y }
                    }
                }
            }
        }

        writeFrom(waiting - urgent.toSet())
        // U-14: and what the slow work did not reach is settled where that costs no request. A cluster joins a
        // story at similarity, and one with no story to join that rests on a single Tier 3 source is held (§9.4).
        // After the slow work, not before it: such a cluster can still join a story written in this run, and a
        // held cluster is taken up again only when it grows. The time limit does not end this pass, which asks
        // nothing.
        val unasked = settleUnasked(store, config, waiting(store, config, now), now, extractor, counts, holds = true)
        // Then what the fast model can settle, which its own count bounds and not the time limit.
        counts["still_waiting"] = settleAsked(store, config, unasked, now, extractor, client, counts).size.toLong()
        counts["requests"] = client.requests
        return JobResult(counts)
    }

    /**
     * U-14: settles the clusters that need no model and returns the others in their order. A cluster that is the
     * same event as a story at the clusterer's own similarity joins it. With [holds], a cluster with no story to
     * join whose reports are a single Tier 3 source is held. Both are what the job's loop does when it reaches
     * such a cluster; here they do not wait for it.
     */
    private fun settleUnasked(
        store: Store, config: EffectiveConfig, clusters: List<String>, now: Instant, extractor: EntityExtractor,
        counts: MutableMap<String, Long>, holds: Boolean,
    ): List<String> = clusters.filter { cluster ->
        val free = StoryAttach.free(store, config, cluster, now, extractor)
        when {
            free is StoryAttach.Decision.Attach -> {
                StoryAttach.attach(store, cluster, free.storyId, now)
                counts.merge("attached", 1L) { a, b -> a + b }
                false
            }
            holds && free == StoryAttach.Decision.New && singleSource(store, cluster) -> {
                holdSingleSource(store, cluster, now)
                counts.merge("corroboration_holds", 1L) { a, b -> a + b }
                false
            }
            else -> true
        }
    }

    /**
     * U-14, fixed forward on 2026-12-17: what the fast model can settle does not wait behind the writer either.
     *
     * In production's run of 11:48 UTC that day two re-writes took eleven of the job's twelve minutes, one cluster
     * reached the writer and 17 were left waiting. Nine of the 17 were further reports of two trade deals that
     * already had stories. The attach judge settles such a cluster in seconds, but it was asked only when the loop
     * reached the cluster. So after the slow work every cluster still waiting that has a story to be compared with is put
     * to the judge, the one closest to a story first, up to `pipeline.attach_asks_per_run` questions. One the
     * judge calls the same event joins that story. One it calls new is held if it rests on a single Tier 3 source
     * (§9.4) and otherwise waits for the writer, as in the loop. After the slow work for the reason the holds
     * are: a cluster can still join a story written in this run.
     *
     * An answer that cannot be used settles nothing and ends the pass. A cluster the judge calls new is asked
     * about again at the next run if it is still waiting: no record of the answer is kept, and by then there may
     * be another story to compare it with.
     */
    private fun settleAsked(
        store: Store, config: EffectiveConfig, clusters: List<String>, now: Instant, extractor: EntityExtractor,
        client: ModelClient, counts: MutableMap<String, Long>,
    ): List<String> {
        val limit = setting(config, "attach_asks_per_run", ASKS_PER_RUN)
        // A cluster with no candidate story has nothing to be asked about and waits for the writer. The closest
        // first, as the likeliest to join; the sort is stable, so equals keep the queue's order.
        val closest = clusters
            .mapNotNull { c -> StoryAttach.candidates(store, config, c, now, extractor).maxOfOrNull { it.cosine }?.let { c to it } }
            .sortedByDescending { it.second }.map { it.first }
        val settled = HashSet<String>()
        var asked = 0
        for (cluster in closest) {
            // Read again at its turn: a cluster that joined a moment ago has moved its story's centre.
            val candidates = StoryAttach.candidates(store, config, cluster, now, extractor)
            var decision = StoryAttach.free(config, candidates)
            if (decision == null) {
                if (asked >= limit) break
                asked++
                decision = StoryAttach.ask(store, cluster, candidates, client) ?: break
            }
            if (decision is StoryAttach.Decision.Attach) {
                StoryAttach.attach(store, cluster, decision.storyId, now)
                counts.merge("attached", 1L) { a, b -> a + b }
                settled += cluster
            } else if (singleSource(store, cluster)) {
                holdSingleSource(store, cluster, now)
                counts.merge("corroboration_holds", 1L) { a, b -> a + b }
                settled += cluster
            }
        }
        if (asked > 0) counts["joins_asked"] = asked.toLong()
        return clusters.filterNot { it in settled }
    }

    /** §9.4, as the loop applies it: the reports a story of this cluster would rest on are a single Tier 3 source. */
    private fun singleSource(store: Store, cluster: String): Boolean =
        Corroborate.outcome(members(store, cluster, actOnly(store, cluster)).map { Corroborate.Source(it.tier, it.independent, it.opinion) }) == Corroboration.HOLD

    /** The hold records the whole cluster's size, which is what [waiting] compares when it asks whether it has grown. */
    private fun holdSingleSource(store: Store, cluster: String, now: Instant) {
        val size = store.long("SELECT COUNT(*) FROM cluster_member WHERE cluster_id = ?", cluster).toInt()
        hold(store, cluster, size, "CORROBORATION", "A single Tier 3 source (§9.4): held until it is corroborated.", null, now)
    }

    /** What one writing came to: the answer, whether no source gave text, and whether a refusal was for form alone. */
    /** [copies]: how many pages were passed over because their text copied a page already read (DEV-54). */
    private class Written(val answer: Answer<StoryDraft>, val limited: Boolean, val formOnly: Boolean, val copies: Int)

    /**
     * Fetches the chosen articles and asks the writer once, with §14.13's one retry. The retry reads the draft
     * with [read]'s `dropOptional`, so a fault in an optional part costs the part and not the story (DEV-19).
     * [notStory] is the story being re-written, which cannot follow from itself.
     */
    private fun write(
        context: JobContext, client: ModelClient, fetch: Fetcher, extractor: EntityExtractor, prompt: Prompt,
        chosen: List<Fetcher.Candidate>, gateKind: ConsequenceKind?, notStory: String?, now: Instant,
    ): Written {
        val store = context.store
        val config = context.config
        var copies = 0
        val sources = fetched(store, fetch, chosen, now, keep = MAX_ARTICLES) { copies++ }
        val storylines = storylines(store)
        val candidates = candidates(store).filter { it[0] != notStory }
        val (input, reading) = asking(sources, storylines, candidates, config, extractor, gateKind, prompt)
        val limited = reading.limited
        // The retry is the second request, whether or not the first answer could be read as a draft. And a hold is
        // of form only when the draft refused last was: an answer that was no draft at all is not a fault of form.
        var lastRead = 0
        val answer = client.askCounted(prompt, input) { o, attempt ->
            lastRead = attempt
            read(o, reading, dropOptional = attempt >= 2)
        }
        val formOnly = answer is Answer.Failed && answer.attempts == lastRead && reading.formOnly
        return Written(answer, limited, formOnly, copies)
    }

    class Member(val articleId: String, val tier: String, val independent: Boolean, val opinion: Boolean)

    /** What the reader of a draft checks against. [gateKind] is the gate's U-10 kind, when it gave one. */
    class Context(
        val sources: List<StorySource>, val storylines: Set<String>, val candidates: Set<String>, val limited: Boolean,
        val config: EffectiveConfig, val sourceTexts: List<String>, val extractor: EntityExtractor,
        val gateKind: ConsequenceKind? = null,
        /** Whether the prompt asks about media of uncertain origin (§18.3): the fourth story prompt and later ones. */
        val asksMedia: Boolean = false,
        /** What a draft's numbers are looked for in. It is [sourceTexts] unless a source is a report in another language (DEV-36). */
        val figureTexts: List<String> = sourceTexts,
        /** Whether the prompt asks if what the story reports was already going on (U-33, DEV-44): the eighth story prompt and later ones. */
        val asksUnderway: Boolean = false,
    ) {
        /** Whether the draft [read] last refused failed for form alone: a length or a count, and nothing else (DEV-19). */
        var formOnly: Boolean = false
            internal set

        /**
         * Whether any draft read with this context said that the story rests on media of uncertain origin. The
         * retry is read with the same context, so what the first draft said the second cannot take back.
         */
        var mediaCentral: Boolean = false
            internal set
    }


    companion object {
        const val NAME = "story"

        /** The job's time where `pipeline.story_minutes` is not set. */
        val TIMEOUT: Duration = Duration.ofMinutes(12)

        /** What `pipeline.story_minutes` may be. A run's other jobs and the workflow's two hours are its ceiling. */
        val MINUTES = 1..45

        /**
         * How long the job may go on starting work (`pipeline.story_minutes`, U-18). The owner gave it 25 minutes:
         * a draft takes two to five, so twelve held three or four, and in three runs running two re-writes took
         * them all while about twenty clusters waited. It is the time for starting a cluster or a re-write: a
         * draft in flight is finished, and the questions after the slow work have their own count
         * ([ASKS_PER_RUN]). A value that is not a whole number of minutes in [MINUTES] is refused when the
         * configuration is read, so a slip cannot run a job past the workflow's own limit.
         */
        fun timeout(config: EffectiveConfig): Duration {
            val e = config.at("pipeline", "story_minutes") ?: return TIMEOUT
            val minutes = (e as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull?.takeIf { it in MINUTES }
                ?: throw ConfigError("pipeline.story_minutes must be a whole number from ${MINUTES.first} to ${MINUTES.last}, not $e.")
            return Duration.ofMinutes(minutes.toLong())
        }

        const val MAX_ARTICLES = 3

        /** The clusters a run gives the writer where `pipeline.stories_per_run` is not set. */
        const val PER_RUN = 5

        /** What `pipeline.stories_per_run` may be. Each cluster is a model request, or two with its retry. */
        val PER_RUN_RANGE = 1..20

        /**
         * How many clusters a run gives the writer (`pipeline.stories_per_run`; U-14, U-19). The owner raised it
         * from five to eight when the job got 25 minutes (U-18): with that time a run reached its five, so the
         * five and not the clock ended a run's writing, and 25 minutes hold about eight drafts. Read strictly,
         * as [timeout] is.
         */
        fun perRun(config: EffectiveConfig): Int {
            val e = config.at("pipeline", "stories_per_run") ?: return PER_RUN
            return (e as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull?.takeIf { it in PER_RUN_RANGE }
                ?: throw ConfigError("pipeline.stories_per_run must be a whole number from ${PER_RUN_RANGE.first} to ${PER_RUN_RANGE.last}, not $e.")
        }

        /**
         * How many waiting clusters a run puts to the attach judge after its slow work (`pipeline.attach_asks_per_run`).
         * In production's first run with them a question took the fast model about 36 seconds (two were cut off at
         * the token limit and asked again), so twelve took seven minutes.
         */
        const val ASKS_PER_RUN = 12

        /** DEV-19: how often a draft that was refused for form alone is tried again, at later runs. */
        const val FORM_RETRIES = 3

        /**
         * Nothing was wrong with the draft: no request could be sent, or no model answered. The work waits for
         * the next run, and so does everything after it, rather than spend requests that will not be answered.
         */
        fun waitsForTheNextRun(answer: Answer.Failed): Boolean =
            answer.attempts == 0 || answer.reason.startsWith("Today's ceiling") || answer.reason.startsWith(ModelClient.NO_ANSWER) ||
                answer.reason.startsWith(ModelClient.NONE_SERVED) || answer.reason.startsWith("OpenRouter refused the key")

        val PROMPT = Prompt(
            id = "story", version = 1, tier = Tier.MAIN, maxTokens = 8000, reasoning = "medium",
            task = """
                TASK
                Classify this story using the TAXONOMY, then write its reader-facing text in plain news
                voice (the house rules). Use only facts in SOURCES.

                CLASSIFY
                Choose exactly one primary plot role and at most one secondary role. For FALLOUT or REVERSAL,
                name the earlier story from CANDIDATE_STORIES it follows from or undoes. Choose one primary
                world system and at most two secondary systems. Score breadth, depth and durability with the
                rubric; do not inflate. Match an existing storyline from STORYLINES when one fits; otherwise
                propose a new storyline with a plain descriptive title (no invented words) and a one-sentence
                definition. List only places, sectors, groups and players that the SOURCES support.

                TAXONOMY
                Plot roles:
                - FORESHADOWING: a small, early sign of a larger change that has not arrived.
                - INCITING_INCIDENT: the event that starts a new storyline; no existing storyline captures it.
                - ESCALATION: raises the stakes in a storyline already underway, in the same direction.
                - TURNING_POINT: changes a storyline's direction, or opens or closes branches.
                - FALLOUT: a consequence of an earlier story; must name it.
                - REVERSAL: undoes or rolls back an earlier change; must name it.
                - WORLD_DETAIL: shows how the changed world now works day to day.
                World systems: TECH_AI (computing, AI, robotics, technology); LABOR_ECONOMY (jobs, wages,
                prices, markets, trade); POWER_GOVERNANCE (governments, legislatures, courts, regulation);
                RIGHTS_SOCIETY (civil rights, norms, demographics, culture); CLIMATE_ENVIRONMENT (climate,
                energy transition, ecosystems, disasters as structural change); HEALTH_BIOLOGY (medicine,
                public health, biotechnology, aging); INFRASTRUCTURE_CITIES (transport, housing, utilities,
                logistics); INFORMATION_MEDIA (news, platforms, misinformation, privacy, speech);
                CONFLICT_SECURITY (war, defense, alliances, cybersecurity); SCIENCE_FRONTIERS (space, oceans,
                fundamental science, new materials).
                Magnitude, each 0 to 3. breadth: 0 fewer than about 10,000 people or one organization; 1 a
                city, a region or one sector; 2 a country or a major industry; 3 several countries or the
                world. depth: 0 marginal; 1 noticeable; 2 substantial; 3 transformative. durability: 0 easily
                reversed; 1 reversible with effort; 2 hard to reverse; 3 effectively permanent.
                Velocity: NOW, MONTHS, YEARS, DECADES.
                Sectors: ${Vocabulary.SECTORS.joinToString(", ")}.
                Affected groups: ${Vocabulary.GROUPS.joinToString(", ")}.
                Player kinds: ${PlayerKind.entries.joinToString(", ")}. A PUBLIC_FIGURE acts in a public
                role; never list a private individual.

                WRITE
                headline: at most 90 characters. deck: one sentence, at most 30 words. summary: 120-220
                words, inverted pyramid. cover_line: at most 6 words, literally true, or null if the story is
                sensitive. broadcast_script: 2-4 short sentences, at most 70 words, written to be read aloud.
                crawl: at most 90 characters, beginning with the label of the primary role: FORESHADOWING,
                INCITING INCIDENT, ESCALATION, POSSIBLE TURNING POINT, FALLOUT, REVERSAL or WORLD DETAIL.
                key_figures: 2-4 figures that appear in SOURCES, each attributed (none when SOURCES give
                titles only). quote: at most one, under 15 words, copied exactly from a SOURCE, attributed,
                or null; always null for sensitive stories. world_line: one factual sentence on what this
                changes at world scale, or "Too early to say."

                OUTPUT
                {"classification": {"primary_role": role, "secondary_role": role | null, "role_reason": one
                  sentence, "follows_from_story_id": id from CANDIDATE_STORIES | null, "primary_system":
                  system, "secondary_systems": [system], "breadth": 0-3, "depth": 0-3, "durability": 0-3,
                  "velocity": velocity, "magnitude_reason": one sentence,
                  "storyline": {"existing_id": id from STORYLINES | null, "new_title": string | null,
                  "new_definition": string | null},
                  "places": [{"country": ISO 3166-1 alpha-2, "subdivision": string | null, "city": string | null}],
                  "sectors": [sector], "affected_groups": [{"group": group, "effect_summary": string,
                  "source_index": number}], "players": [{"name": string, "kind": kind, "role_in_story": string}],
                  "sensitive": {"death_or_violence": boolean, "disaster_casualties": boolean,
                  "health_of_individuals": boolean, "minors_involved": boolean, "election_candidates": boolean},
                  "confidence": "LOW" | "MEDIUM" | "HIGH"},
                 "text": {"headline": string, "deck": string, "summary": string, "cover_line": string | null,
                  "broadcast_script": string, "crawl": string, "key_figures": [{"figure": string, "label":
                  string, "attribution": string, "source_index": number}], "quote": {"text": string, "speaker":
                  string, "outlet": string, "source_index": number} | null, "world_line": string}}
            """.trimIndent(),
        )

        private const val ROLE_ANCHOR = "- WORLD_DETAIL: shows how the changed world now works day to day."

        /** U-10's role rule, placed under the taxonomy's roles in `prompt.story.v2`. */
        const val GATE_RULE = "GATE, when the input has it, gives the kind the gate found in this cluster. When GATE.kind is " +
            "FIRST_OR_PILOT, the primary role is FORESHADOWING; when it is NEW_NORMAL, the primary role is WORLD_DETAIL. " +
            "Otherwise choose the primary role from the taxonomy. GATE is not a source: take no fact from it."

        /**
         * The story prompt under the owner's definition (U-10). It is [PROMPT] with the gate's reading added to the
         * input and its role rule added to the taxonomy. Everything else, TURNING_POINT's rules included, is unchanged.
         */
        val PROMPT_V2 = Prompt(
            id = "story", version = 2, tier = PROMPT.tier, maxTokens = PROMPT.maxTokens, reasoning = PROMPT.reasoning,
            task = PROMPT.task.also { require(it.split(ROLE_ANCHOR).size == 2) { "The story prompt's role anchor must occur once." } }
                .replace(ROLE_ANCHOR, "$ROLE_ANCHOR\n$GATE_RULE"),
        )

        private const val OUTPUT_ANCHOR = "\nOUTPUT\n"

        /**
         * What the checks refuse, said to the writer before it writes (U-14). Each line stands for a check of
         * [read] or of [Voice], and names the faults production's drafts were refused for: under `prompt.story.v2`
         * 5 drafts in 27 passed, and the 22 refusals named a number or a name that is not in the sources (10), a
         * length or a count (10), "will" (10) and an id or a group that is not offered (4). The checks themselves
         * are unchanged. The two word lists are [Voice]'s own, so the passage cannot name fewer words than the
         * check refuses; the prompt's digest is pinned, so a change to either list is seen as a change to a
         * shipped prompt.
         */
        val CHECKS: String = listOf(
            "CHECKS",
            "A program reads your answer and refuses it if any of these is broken. Go through them before you answer.",
            "1. Words, outside direct quotations. Never write: ${Voice.FORECAST_WORDS.joinToString(", ")}. For a step " +
                "that is scheduled or announced, say who announced it and write \"is scheduled to\", \"is due to\" or " +
                "\"plans to\", or the present tense with its date (\"takes effect on 1 March\"). For \"certain goods\" " +
                "write \"some goods\". Never write: ${Voice.FORBIDDEN_WORDS.joinToString(", ")}. Write \"crisis\" only " +
                "in a sentence that says an authority declared one. No exclamation marks.",
            "2. Numbers. Every number in headline, deck, summary, cover_line, broadcast_script, crawl, world_line and " +
                "key_figures must be written in SOURCES: digits, percentages, amounts, and numbers in words from two " +
                "upward. Do not add, subtract, convert, round or count things yourself. A year, a day of a month, a " +
                "clock time and an ordinal such as 12th are free. If you are not sure a number is in SOURCES, leave it out.",
            "3. Names. In the summary, write the name of each person, organization and place the way SOURCES write it. " +
                "Do not spell out an abbreviation that SOURCES only abbreviate, and do not join a name or an " +
                "abbreviation to another word with a hyphen unless SOURCES do.",
            "4. Lengths. headline: at most 90 characters; 12 words or fewer keeps it safe. crawl: at most 90 " +
                "characters with its label; the label and 10 words or fewer keeps it safe. deck: at most 30 words. " +
                "summary: 120 to 220 words. cover_line: at most 6 words. broadcast_script: 2 to 4 sentences and at " +
                "most 70 words; write abbreviations there without full stops (\"US\", not \"U.S.\"), because a full " +
                "stop before a capital letter is counted as the end of a sentence. key_figures: 2 to 4 (none when " +
                "SOURCES give titles only), each with its attribution and the source_index of a SOURCE.",
            "5. Lists. Each sector and each affected group is copied exactly from the taxonomy's lists; a sector is " +
                "not a group. storyline.existing_id is an id from STORYLINES, or null. follows_from_story_id is an id " +
                "from CANDIDATE_STORIES, or null: never a storyline's id, and never one you made up.",
            "6. The quote. At most 14 words, copied letter for letter from the SOURCE whose source_index it gives, " +
                "with its speaker; or null. A story with any sensitive flag true has cover_line null and quote null.",
        ).joinToString("\n")

        /**
         * The story prompt with what the checks refuse written into it (U-14). It is [PROMPT_V2] with [CHECKS]
         * placed before OUTPUT, and nothing else changed. Staging tries it first; production moves to it only on
         * the owner's word (`pipeline.story_prompt`).
         */
        val PROMPT_V3 = Prompt(
            id = "story", version = 3, tier = PROMPT.tier, maxTokens = PROMPT.maxTokens, reasoning = PROMPT.reasoning,
            task = PROMPT_V2.task.also { require(it.split(OUTPUT_ANCHOR).size == 2) { "The story prompt's OUTPUT heading must occur once." } }
                .replace(OUTPUT_ANCHOR, "\n$CHECKS\n$OUTPUT_ANCHOR"),
        )

        /** Where the OUTPUT shape ends the classification's sensitive flags. A later version adds its field after them. */
        private const val SHAPE_ANCHOR = "\"election_candidates\": boolean},\n"

        /** The field the fourth story prompt adds to the classification. */
        const val MEDIA_SHAPE = "\"media_evidence\": {\"central\": boolean, \"verified\": {\"source_index\": number, \"words\": string} | null},"

        /**
         * §18.3 (ETH-09): what the writer is asked about an image, an audio recording or a video the story rests on.
         * It says whether there is one of uncertain origin and, where a SOURCE says it was verified, which SOURCE
         * and in which words. Whether that is enough is not the writer's to say ([mediaOf]), so the passage does not
         * say what follows from an answer, and names no tier.
         */
        val MEDIA: String = listOf(
            "MEDIA",
            "classification.media_evidence says whether this story rests on an image, an audio recording or a video " +
                "of uncertain origin.",
            "central is true when both of these are so. First: the image, recording or video is the main evidence that " +
                "the event happened as SOURCES tell it. Without it, SOURCES would have no account of the event from a " +
                "named witness, official, organization or document. Second: SOURCES do not say who made it, or it " +
                "reached the public without a name to it: it circulated on social media, it was leaked, or an unnamed " +
                "person passed it to an outlet. In every other case central is false. A picture or a clip that " +
                "accompanies a report is not such evidence. Nor is a broadcast, nor footage or imagery that a named " +
                "government, agency, company or outlet made or released itself, nor a document or a data set, whatever " +
                "its origin.",
            "central stays true when a SOURCE says the image, recording or video has been verified. Say that in " +
                "verified: give the source_index of the SOURCE that says so, and in words the part of its text that " +
                "says it is verified or authentic and who verified it, at most 30 words, copied letter for letter. " +
                "Where no SOURCE says so, verified is null. Where central is false, verified is null.",
        ).joinToString("\n")

        /**
         * The story prompt that asks about media of uncertain origin (§18.3, ETH-09; A5 of the audit of Phases 0 to
         * 2). It is [PROMPT_V3] with [MEDIA] placed before the passage on the checks and [MEDIA_SHAPE] added to the
         * OUTPUT shape, and nothing else changed. Staging tries it first; production moves to it only on the
         * owner's word (`pipeline.story_prompt`).
         */
        val PROMPT_V4 = Prompt(
            id = "story", version = 4, tier = PROMPT.tier, maxTokens = PROMPT.maxTokens, reasoning = PROMPT.reasoning,
            task = PROMPT_V3.task.also {
                require(it.split("\n$CHECKS\n").size == 2) { "The story prompt's passage on the checks must occur once." }
                require(it.split(SHAPE_ANCHOR).size == 2) { "The OUTPUT shape's sensitive flags must end once." }
            }.replace("\n$CHECKS\n", "\n$MEDIA\n\n$CHECKS\n").replace(SHAPE_ANCHOR, "$SHAPE_ANCHOR  $MEDIA_SHAPE\n"),
        )

        /** Whether [prompt] asks the writer about media of uncertain origin: the fourth story prompt and every later one. */
        fun asksMedia(prompt: Prompt): Boolean = prompt.id == PROMPT.id && prompt.version >= PROMPT_V4.version

        /**
         * EC-29 (U-28, DEV-36): what the writer is told of a SOURCE in another language. It reads the outlet's own
         * text and writes in English, and the passage says how the checks on numbers, names and the quote are read
         * for such a SOURCE, because they read the outlet's own words and never a translation:
         * - a number is in the SOURCE's digits, read as its language writes numbers ([Voice.figuresInEnglish]);
         * - a place goes by its English name, which the check finds among the places GDELT read in the article
         *   ([Translate.places]);
         * - a person or an organization is named only where the SOURCE writes the name as English does, and is
         *   otherwise described: nothing a machine reads can say how "Selenskyj", "Poutine" or a name in another
         *   script is spelled in English;
         * - no quote: words in another language are no quote for an English reader.
         */
        val LANGUAGES: String = listOf(
            "SOURCES IN OTHER LANGUAGES",
            "A SOURCE that has a language is a report in that language. Its text and its original_title are the " +
                "outlet's own words. Its title is a translation of original_title, made for you to read. Read such a " +
                "SOURCE as you read the others, and write every part of your answer in English.",
            "The program checks your answer against the outlet's own words, never against a translation. For what " +
                "you take from a SOURCE that has a language, checks 2, 3 and 6 are read this way.",
            "Numbers. Give a number in the digits the SOURCE writes it in, read as its language writes numbers: " +
                "\"3,8 Prozent\" is 3.8 percent, and \"1.500\" in a German text is 1,500. Leave out a number that the " +
                "SOURCE writes in words, or in a unit that English does not have.",
            "Places. Write a country, a region or a city by its English name: \"Germany\" for \"Deutschland\".",
            "People and organizations. Write a name only where the SOURCE writes it in the same letters as English " +
                "does, as it does \"Bundestag\" and most surnames. Where its language spells or abbreviates the name " +
                "in another way, or writes it in another script, leave the name out and say who or what it is: " +
                "\"the country's president\", \"the central bank\".",
            "The quote. Take no quote from a SOURCE that has a language.",
        ).joinToString("\n")

        /**
         * The story prompt under which the writer reads reports in other languages (EC-29, U-28; A11 of the audit of
         * Phases 0 to 2). It is [PROMPT_V4] with [LANGUAGES] placed after the passage on the checks, and nothing
         * else changed. Staging tries it first; production moves to it only on the owner's word.
         */
        val PROMPT_V5 = Prompt(
            id = "story", version = 5, tier = PROMPT.tier, maxTokens = PROMPT.maxTokens, reasoning = PROMPT.reasoning,
            task = PROMPT_V4.task.also {
                require(it.split("\n$CHECKS\n").size == 2) { "The story prompt's passage on the checks must occur once." }
            }.replace("\n$CHECKS\n", "\n$CHECKS\n\n$LANGUAGES\n"),
        )

        /**
         * Whether the writer is given reports in other languages: under the fifth story prompt, which tells it how
         * to read them. Under every other prompt it is given none ([Fetcher.choose]); the sixth is built on the
         * fourth, so its writer waits for a report in English as the owner chose (U-30).
         */
        fun readsLanguages(prompt: Prompt): Boolean = prompt.id == PROMPT.id && prompt.version == PROMPT_V5.version

        /**
         * U-37 (2026-12-25): what the owner ruled after the story sets' first score, each ruling in the owner's own
         * words. Against the owner's labels the writer's own classes missed three of §21.2's four targets (plot
         * role 0.45, world system 0.78, class of magnitude 0.59 exact), and the misses were of these kinds:
         * - the role: 40 of 55 were stories about something already going on, which the writer called an inciting
         *   incident or a world detail because the app held no storyline for it (U-33);
         * - the class: on 38 of 41 the writer scored the larger matter and came out a class higher;
         * - the system: seven stories about sanctions were filed under government;
         * - and production's first story under the fourth prompt stated flatly what its source called "highly
         *   likely".
         * The passage says how the rulings stand beside the taxonomy and adds nothing to them: a sentence that
         * narrows one of the owner's tests is a ruling, and these four are the rulings.
         */
        val RULINGS: String = listOf(
            "RULINGS",
            "These four are the owner's rulings. Read them with the TAXONOMY and the house rules; where they differ " +
                "from either, the rulings stand.",
            "The plot role. A story about something that was already going on in the world is judged by that: an " +
                "outbreak in its seventh month is an ESCALATION, even where the app has no storyline for it yet. " +
                "INCITING INCIDENT is kept for the event that starts something.",
            "Magnitude. Score the event this story reports, not the larger matter it belongs to.",
            "The world system. A measure one state takes against another in a conflict, such as a sanction or an " +
                "entry ban, belongs to CONFLICT_SECURITY.",
            "Certainty. Where a source says likely, suspected or alleged, the story says so too, in its headline as well.",
        ).joinToString("\n")

        /**
         * The story prompt that carries the owner's four rulings (U-37). It is [PROMPT_V4] with [RULINGS] placed
         * before the passage on media, and nothing else changed. It is not built on the fifth, so its writer is
         * given no report in another language (U-30). Staging tries it first and the story set scores it there
         * (`golden_story`); production moves to it only on the owner's word (`pipeline.story_prompt`).
         */
        val PROMPT_V6 = Prompt(
            id = "story", version = 6, tier = PROMPT.tier, maxTokens = PROMPT.maxTokens, reasoning = PROMPT.reasoning,
            task = PROMPT_V4.task.also {
                require(it.split("\n$MEDIA\n").size == 2) { "The story prompt's passage on media must occur once." }
            }.replace("\n$MEDIA\n", "\n$RULINGS\n\n$MEDIA\n"),
        )

        /** One passage of the taxonomy as the first story prompt gives it: from [from] through [through]. */
        private fun shortened(from: String, through: String): String {
            val task = PROMPT.task
            val start = task.indexOf(from)
            val end = if (start < 0) -1 else task.indexOf(through, start)
            require(start >= 0 && end >= 0) { "The first story prompt's taxonomy has no passage from \"$from\"." }
            return task.substring(start, end + through.length)
        }

        /** The plot roles, the world systems and the magnitude rubric as the first six story prompts give them: Chapter 10's, shortened. */
        val ROLES_SHORTENED: String = shortened("Plot roles:\n", ROLE_ANCHOR)
        val SYSTEMS_SHORTENED: String = shortened("World systems: ", "fundamental science, new materials).")
        val MAGNITUDE_SHORTENED: String = shortened("Magnitude, each 0 to 3. ", "3 effectively permanent.")

        /** §10.1's table as the specification wrote it: each plot role with its definition, its test and its example. */
        val ROLES_AS_WRITTEN: String = listOf(
            "Plot roles. Each has a definition, a test to apply and an example (invented):",
            "- FORESHADOWING: A small, early sign of a larger change that has not arrived. Test: Direct effects are small, but it is an early instance of something that would be large if it spread. Example: One town pilots robot mail delivery.",
            "- INCITING_INCIDENT: The event that starts a new storyline. Test: No existing storyline captures it; it opens a new trajectory. Example: The first state requires AI systems to disclose themselves.",
            "- ESCALATION: Raises the stakes in a storyline already underway. Test: Same direction as the storyline, at larger scale or speed. Example: A third state passes a disclosure law.",
            "- TURNING_POINT: Changes a storyline's direction, or opens or closes branches. Test: After it, at least one future's branch structure or odds change materially. Always starts provisional. Example: The first fully robotic car plant opens.",
            "- FALLOUT: A consequence of an earlier story. Test: Causally downstream of a known story. Must link to it. Example: A union calls a strike vote after the plant opens.",
            "- REVERSAL: Undoes or rolls back an earlier change. Test: Negates a prior story: repeal, cancellation, overturned ruling, closure. Must link to it. Example: A court strikes down the disclosure law.",
            "- WORLD_DETAIL: Shows how the changed world now works day to day. Test: Describes new everyday infrastructure, products or behavior that follow from a storyline. Example: A city paints lanes for delivery robots.",
        ).joinToString("\n")

        /** §10.2's table as the specification wrote it: all that each world system covers. */
        val SYSTEMS_AS_WRITTEN: String = listOf(
            "World systems. Each covers:",
            "- TECH_AI: Computing, artificial intelligence, robotics, consumer and industrial technology.",
            "- LABOR_ECONOMY: Jobs, wages, work arrangements, prices, markets, trade, cost of living.",
            "- POWER_GOVERNANCE: Governments, legislatures, courts, elections as institutions, regulation, public administration.",
            "- RIGHTS_SOCIETY: Civil rights, social norms, demographics, family, religion as social institution, culture.",
            "- CLIMATE_ENVIRONMENT: Climate, energy transition, ecosystems, pollution, disasters as structural change.",
            "- HEALTH_BIOLOGY: Medicine, public health systems, biotechnology, aging, food systems as health.",
            "- INFRASTRUCTURE_CITIES: Transport, housing, utilities, urban form, logistics networks.",
            "- INFORMATION_MEDIA: News, platforms, misinformation, privacy, surveillance, speech.",
            "- CONFLICT_SECURITY: War, defense, alliances, cybersecurity, policing as institution.",
            "- SCIENCE_FRONTIERS: Space, oceans, fundamental science, new materials and energy physics.",
        ).joinToString("\n")

        /** §10.3's rubric as the specification wrote it: with what each of the three levels measures. */
        const val MAGNITUDE_AS_WRITTEN: String = "Magnitude, each 0 to 3. " +
            "breadth (who is directly affected): 0 fewer than about 10,000 people, or one organization; 1 a city, a region, or one sector; " +
            "2 a country, or a major industry; 3 several countries, or the world. " +
            "depth (how much their lives change): 0 marginal; 1 noticeable; 2 substantial; 3 transformative. " +
            "durability (how hard it is to undo): 0 easily reversed; 1 reversible with effort; 2 hard to reverse; 3 effectively permanent."

        /**
         * The story prompt whose TAXONOMY is Chapter 10's own (DEV-43). §14.4 says the TAXONOMY holds the "plot
         * roles, systems, magnitude rubric, vocabularies", and §10.1 gives every plot role a definition, a test and
         * an example. The first six prompts carried the definitions alone, shortened, with a shorter list of what
         * each world system covers and without what a level of magnitude measures. The labelers whose labels the
         * story set is scored against were given all three tables in full
         * (`docs/world-state/drafts/story-labelers-brief-2.md`). So the writer was scored on tests it had never
         * been shown.
         *
         * Found on 2026-12-26, when the sixth prompt had answered 30 of the set's stories: plot role 17 right (the
         * writer's own classes on the same 30: 12), world system 20 (23), class of magnitude 18 (15). Nine of its
         * thirteen wrong roles were stories the owner's labels call an ESCALATION: it called six an INCITING
         * INCIDENT, two a WORLD DETAIL and one a turning point. §10.1's examples draw that line: "The first state
         * requires AI systems to disclose themselves" against "A third state passes a disclosure law".
         *
         * It is [PROMPT_V6] with those three passages as the specification wrote them, and nothing else changed:
         * the owner's four rulings stand in it as they did. No definition, test or example in it is the
         * engineer's. Staging tries it and the story set scores it there; production moves only on the owner's
         * word.
         */
        val PROMPT_V7 = Prompt(
            id = "story", version = 7, tier = PROMPT.tier, maxTokens = PROMPT.maxTokens, reasoning = PROMPT.reasoning,
            task = listOf(ROLES_SHORTENED to ROLES_AS_WRITTEN, SYSTEMS_SHORTENED to SYSTEMS_AS_WRITTEN, MAGNITUDE_SHORTENED to MAGNITUDE_AS_WRITTEN)
                .fold(PROMPT_V6.task) { task, (short, written) ->
                    require(task.split(short).size == 2) { "Each shortened passage of the story prompt's taxonomy must occur once." }
                    task.replace(short, written)
                },
        )

        /** What the OUTPUT shape gains under a prompt that asks whether what the story reports was already going on. */
        const val UNDERWAY_SHAPE = "\"underway\": {\"already\": boolean, \"shown_by\": string | null},"

        /** Where the OUTPUT shape's classification begins: [UNDERWAY_SHAPE] goes first, so it is answered before the role. */
        private const val CLASSIFICATION_ANCHOR = "{\"classification\": {\"primary_role\": role,"

        /** How a draft is refused that says the matter was already going on and calls the story an inciting incident (U-33). */
        const val UNDERWAY_REFUSAL = "underway.already is true, so the primary role is not INCITING_INCIDENT."

        /**
         * U-33 put as a question the writer answers before it chooses the role (DEV-44). The owner's ruling: "A
         * story about something that was already going on in the world is judged by that ... even where the app
         * has no storyline for it yet. INCITING INCIDENT is kept for the event that starts something."
         *
         * The sixth and seventh prompts carried that ruling as a sentence, and the writer went on calling such
         * stories inciting incidents: of the seventh's first 15 it called eight one where the owner's labels have
         * two, and six of its seven wrong roles were of that kind. The labelers were told how the ruling meets the
         * app's list ("where the story's own text shows that what it reports was already going on in the world, that
         * is a storyline already underway too, whether or not the app's list holds it"), and their notes show them
         * asking exactly this of each story: "the text says an April 2026 list of 48 preceded it, so the designations
         * were already going on".
         *
         * So the writer is asked the same thing, as a field of its own, and what follows from a "yes" is a check
         * ([read]), as the gate's kind is. The passage's words are the engineer's; the ruling and the role it keeps
         * an inciting incident for are the owner's.
         */
        val UNDERWAY: String = listOf(
            "UNDERWAY",
            "The owner's ruling on the plot role turns on one question, so answer it in classification.underway before you " +
                "choose the role: was what this story reports already going on in the world before this event?",
            "already is true when SOURCES themselves show that it was, whether or not STORYLINES, the app's own list, holds " +
                "a storyline for it. It is true as well when you match the story to a storyline in STORYLINES. Otherwise " +
                "it is false.",
            "When already is true, give in shown_by the words of SOURCES that show it, at most 20 words, or the id of the " +
                "storyline. When already is false, shown_by is null.",
            "When already is true, the primary role is not INCITING_INCIDENT, which is kept for the event that starts " +
                "something: choose from the other roles.",
        ).joinToString("\n")

        /**
         * The story prompt that asks whether what a story reports was already going on (U-33, DEV-44). It is
         * [PROMPT_V7] with [UNDERWAY] placed after the owner's rulings and [UNDERWAY_SHAPE] put first in the OUTPUT
         * shape's classification, and nothing else changed. Staging tries it and the story set scores it there;
         * production moves only on the owner's word.
         */
        val PROMPT_V8 = Prompt(
            id = "story", version = 8, tier = PROMPT.tier, maxTokens = PROMPT.maxTokens, reasoning = PROMPT.reasoning,
            task = PROMPT_V7.task.also {
                require(it.split("\n$RULINGS\n").size == 2) { "The story prompt's rulings must occur once." }
                require(it.split(CLASSIFICATION_ANCHOR).size == 2) { "The OUTPUT shape's classification must begin once." }
            }.replace("\n$RULINGS\n", "\n$RULINGS\n\n$UNDERWAY\n")
                .replace(CLASSIFICATION_ANCHOR, CLASSIFICATION_ANCHOR.replace("{\"primary_role\"", "{$UNDERWAY_SHAPE \"primary_role\"")),
        )

        /**
         * [UNDERWAY] with its question put so that it is not read of the event alone (DEV-45). Under the eighth
         * prompt the writer answered "no" for a central bank's rate rise that its source set down to "persistent
         * inflation", and for a wage rise its source called the commission's "regular review": the event was new,
         * so "was what this story reports already going on" read as no. The labelers called both an escalation, as
         * a further step in something already going on. The question now asks that, says what a step is, and
         * keeps "no" for a story whose SOURCES show nothing of the kind. Nothing else of the passage differs.
         */
        val UNDERWAY_STEP: String = listOf(
            "UNDERWAY",
            "The owner's ruling on the plot role turns on one question, so answer it in classification.underway before you " +
                "choose the role: was this event a further step in something that was already going on in the world before it?",
            "already is true when SOURCES themselves show that it was: they speak of something that had begun before this " +
                "event and was still going on, and the event continues it, repeats it, answers it or adds to it. It is true " +
                "whether or not STORYLINES, the app's own list, holds a storyline for it, and it is true as well when you " +
                "match the story to a storyline in STORYLINES. It is false only where SOURCES show nothing of the kind.",
            "When already is true, give in shown_by the words of SOURCES that show it, at most 20 words, or the id of the " +
                "storyline. When already is false, shown_by is null.",
            "When already is true, the primary role is not INCITING_INCIDENT, which is kept for the event that starts " +
                "something: choose from the other roles by their tests.",
        ).joinToString("\n")

        /**
         * The story prompt whose question is [UNDERWAY_STEP] (DEV-45). It is [PROMPT_V8] with that passage in place
         * of [UNDERWAY], and nothing else changed: the field and the checks are the eighth's. Staging tries it and
         * the story set scores it there; production moves only on the owner's word.
         */
        val PROMPT_V9 = Prompt(
            id = "story", version = 9, tier = PROMPT.tier, maxTokens = PROMPT.maxTokens, reasoning = PROMPT.reasoning,
            task = PROMPT_V8.task.also {
                require(it.split("\n$UNDERWAY\n").size == 2) { "The eighth story prompt's question must occur once." }
            }.replace("\n$UNDERWAY\n", "\n$UNDERWAY_STEP\n"),
        )

        /** U-38 (2026-12-27): the owner's ruling on the world system, in the owner's words. */
        const val WORLD_SYSTEM_RULING = "Choose it by what the event changes or governs, not by the kind of body that acted."

        private const val RULINGS_FOUR = "These four are the owner's rulings."
        private const val RULINGS_SYSTEM = "The world system. "

        /**
         * The owner's rulings with U-38's beside the four of U-37. Under the eighth prompt 14 of the story set's 22
         * wrong systems were a story filed under POWER_GOVERNANCE that the owner's labels file by what the act is
         * about (a farm law under LABOR_ECONOMY, a state's law on AI under TECH_AI), and none went the other way.
         * The ruling stands first under the world system's heading, and the one on sanctions after it as it stood:
         * every story about sanctions in the set was filed as the labels file it.
         */
        val RULINGS_V10: String = RULINGS.also {
            require(it.split(RULINGS_FOUR).size == 2 && it.split(RULINGS_SYSTEM).size == 2) { "The rulings' count and the heading of the world system must each occur once." }
        }.replace(RULINGS_FOUR, "These five are the owner's rulings.").replace(RULINGS_SYSTEM, "$RULINGS_SYSTEM$WORLD_SYSTEM_RULING ")

        /**
         * The story prompt that carries the owner's ruling on the world system (U-38, DEV-47). It is [PROMPT_V8] with
         * [RULINGS_V10] in place of [RULINGS], and nothing else changed: the question of U-33, Chapter 10's tables and
         * the checks are the eighth's. It is not built on the ninth, whose rewording was no better. Staging tries it
         * and the story set scores it there; production moves only on the owner's word.
         */
        val PROMPT_V10 = Prompt(
            id = "story", version = 10, tier = PROMPT.tier, maxTokens = PROMPT.maxTokens, reasoning = PROMPT.reasoning,
            task = PROMPT_V8.task.also {
                require(it.split("\n$RULINGS\n").size == 2) { "The eighth story prompt's rulings must occur once." }
            }.replace("\n$RULINGS\n", "\n$RULINGS_V10\n"),
        )

        /**
         * Whose words a sentence may be given to (DEV-53). House rule 2 is the specification's: "Attribute figures to
         * whoever stated them". Where a source states a figure in its own voice beside a speaker it quotes, the
         * writer gave the figure to that speaker. On 2026-12-27 production published three such sentences in the
         * five stories it wrote that day: a minister "told" parliament of a hunger strike that the source reports in
         * another paragraph; a prime minister "said" what the source states after his quotation ends; an agency
         * "said" a comparison the source makes itself. Every number and name in them stood in the sources, so every
         * check passed. On staging the judge of who said what (DEV-52) put up, by the letter, 7 sentences in 3 of
         * the first 8 stories it read.
         *
         * The passage says who "whoever stated them" is, and nothing else: no check reads it, and it stands apart
         * from [CHECKS], which lists only what a program refuses. Its words are the engineer's.
         */
        val SPEAKERS: String = listOf(
            "SPEAKERS",
            "House rule 2 has you attribute a figure to whoever stated it. Whoever stated it is the one SOURCES give it " +
                "to, and no one else.",
            "Write that a person or a body said, told, announced, reported or warned of something only where a SOURCE " +
                "gives those words to that same person or body: inside a quotation of theirs, or in a sentence the " +
                "SOURCE itself gives to them, as in \"the ministry said\" or \"according to the agency\".",
            "What a SOURCE states in its own voice, giving it to no one, is that outlet's own report. Write it without " +
                "a speaker, or give it to the outlet by name. Never give it to a person or a body that the SOURCE " +
                "quotes or names before or after it.",
            "Never join what a SOURCE has a speaker say with what SOURCES state elsewhere: a sentence of yours that " +
                "names a speaker holds only what SOURCES have that speaker say.",
        ).joinToString("\n")

        /**
         * The story prompt that tells the writer whose words a sentence may be given to (DEV-53). It is
         * [PROMPT_V10] with [SPEAKERS] placed before [CHECKS], and nothing else changed: the rulings, the question of
         * U-33, Chapter 10's tables and the checks are the tenth's. Staging tries it; the story set scores it there
         * before production could move, which is only on the owner's word.
         */
        val PROMPT_V11 = Prompt(
            id = "story", version = 11, tier = PROMPT.tier, maxTokens = PROMPT.maxTokens, reasoning = PROMPT.reasoning,
            task = PROMPT_V10.task.also {
                require(it.split("\n$CHECKS\n").size == 2) { "The story prompt's checks must occur once." }
            }.replace("\n$CHECKS\n", "\n$SPEAKERS\n\n$CHECKS\n"),
        )

        /** Whether [prompt] asks if what the story reports was already going on: the eighth story prompt and every later one. */
        fun asksUnderway(prompt: Prompt): Boolean = prompt.id == PROMPT.id && prompt.version >= PROMPT_V8.version

        /** What a draft says of it, where it says: for the story set's log, which keeps no draft. */
        fun underwayOf(draft: JsonObject): Boolean? = bool((draft["classification"] as? JsonObject)?.get("underway") as? JsonObject, "already")

        /** How a hold's reason begins when a story rests on media of uncertain origin that no strong source verified (§18.3). */
        const val MEDIA_UNVERIFIED = "The story rests on an image, audio or video of uncertain origin"

        /** Words that say an image, a recording or a video was checked and found to be what it is said to be. */
        private val VERIFIED_WORDS = Regex(
            "\\b(?:verif(?:y|ied|ies|ying|ication)|authenticat(?:e|ed|es|ing|ion)|authentic|confirm(?:s|ed|ing|ation)?|" +
                "geolocat(?:e|ed|es|ing|ion)|corroborat(?:e|ed|es|ing|ion)|genuine)\\b",
            RegexOption.IGNORE_CASE,
        )

        /** Words that take it back, as in "could not independently verify". With one of them the words verify nothing. */
        private val UNVERIFIED_WORDS = Regex(
            "\\b(?:not|cannot|unable|never|without|unverified|unconfirmed|unauthenticated|fake|faked|doctored|manipulated|fabricated|" +
                "yet to|no way)\\b|n['’]t\\b",
            RegexOption.IGNORE_CASE,
        )

        /** Whether [words] stand in [source]'s own headline or text, letter for letter apart from case, quotation marks and spacing. */
        private fun standsIn(source: StorySource?, words: String): Boolean {
            fun norm(s: String) = s.lowercase(Locale.ROOT).replace(Regex("[\"“”’']"), "").replace(Regex("\\s+"), " ").trim()
            return source != null && words.isNotEmpty() && norm(source.own.joinToString(" ")).contains(norm(words))
        }

        /**
         * §18.3 (ETH-09): "Stories whose central evidence is an image, audio or video of uncertain origin are held
         * unless a Tier 1 outlet or primary source has verified it."
         *
         * The writer has said that the story rests on such evidence, and [given] is what it says of its
         * verification. Whether that is enough is decided here, and the writer is never told how. The SOURCE it
         * names has to be a Tier 1 outlet's or a primary source's own report: another outlet's word that one of them
         * verified it is not theirs. The words have to stand in that report. And they have to say that it was
         * verified, not that it could not be, which is what outlets write of footage they pass on unchecked.
         * Anything less is a hold.
         *
         * A hold is not a fault of the draft, and the writer is not asked to mend it: a writer asked to mend it can
         * answer that the story rests on no such evidence after all. For the same reason what an earlier draft of
         * the same request said stands ([Context.mediaCentral]). A held cluster is written again when it has grown,
         * which is when a strong source may have verified what it rests on.
         */
        fun mediaOf(given: JsonObject?, sources: List<StorySource>): MediaEvidence {
            val verified = given?.get("verified") as? JsonObject
                ?: return MediaEvidence("$MEDIA_UNVERIFIED, and no source is named as having verified it (§18.3).", null)
            val source = sources.firstOrNull { it.index == int(verified, "source_index") }
                ?: return MediaEvidence("$MEDIA_UNVERIFIED, and the source named as having verified it is not one of SOURCES (§18.3).", null)
            if (source.tier != "TIER_1" && source.tier != "PRIMARY") {
                return MediaEvidence("$MEDIA_UNVERIFIED, and only ${source.outlet} (${source.tier}) is named as having verified it: neither a Tier 1 outlet nor a primary source (§18.3).", null)
            }
            val words = str(verified, "words").orEmpty()
            if (!standsIn(source, words)) {
                return MediaEvidence("$MEDIA_UNVERIFIED, and the words given as its verification are not in the report of ${source.outlet} (§18.3).", null)
            }
            if (!VERIFIED_WORDS.containsMatchIn(words) || UNVERIFIED_WORDS.containsMatchIn(words)) {
                return MediaEvidence("$MEDIA_UNVERIFIED, and the words given from ${source.outlet} do not say that it was verified (§18.3).", null)
            }
            return MediaEvidence(null, source.outlet)
        }

        /**
         * The story prompt that goes with the gate's definition: v1 under specification 1.0's, and under the
         * owner's definitions (U-10 onward), whose gate names a kind for every pass, the version that
         * `pipeline.story_prompt` names: v2 where it names none, v3 where a profile has been moved to it (U-14).
         * U-11's sixth kind needed no new story prompt: [GATE_RULE] sets a role for two kinds and leaves every
         * other to the taxonomy.
         */
        fun prompt(config: EffectiveConfig): Prompt = when {
            !config.gateDefinition().namesKinds -> PROMPT
            config.storyPrompt() == "v11" -> PROMPT_V11
            config.storyPrompt() == "v10" -> PROMPT_V10
            config.storyPrompt() == "v9" -> PROMPT_V9
            config.storyPrompt() == "v8" -> PROMPT_V8
            config.storyPrompt() == "v7" -> PROMPT_V7
            config.storyPrompt() == "v6" -> PROMPT_V6
            config.storyPrompt() == "v5" -> PROMPT_V5
            config.storyPrompt() == "v4" -> PROMPT_V4
            config.storyPrompt() == "v3" -> PROMPT_V3
            else -> PROMPT_V2
        }

        /**
         * The kind the gate gave the cluster's newest passing verdict (U-10), or null when that verdict names none,
         * as every verdict of specification 1.0's prompt does. Only the kind is passed on: the gate's reason was
         * written from headlines alone, and the writer must take its facts from SOURCES.
         */
        fun gateKind(store: Store, cluster: String): ConsequenceKind? = store.query(
            """
            SELECT k.kind FROM gate_verdict g LEFT JOIN gate_kind k ON k.verdict_id = g.id
            WHERE g.cluster_id = ? AND g.passed = 1 ORDER BY g.at DESC, g.id DESC LIMIT 1
            """,
            cluster,
        ) { r -> r.getString(1)?.let { k -> ConsequenceKind.entries.firstOrNull { it.name == k } } }.firstOrNull()

        private fun setting(config: EffectiveConfig, name: String, fallback: Int): Int =
            config.at("pipeline", name)?.jsonPrimitive?.intOrNull?.takeIf { it > 0 } ?: fallback

        private fun limit(config: EffectiveConfig, name: String): JsonElement =
            config.at("limits", name) ?: throw ConfigError("limits.$name is missing")

        private fun limitInt(config: EffectiveConfig, name: String) = limit(config, name).jsonPrimitive.content.toDouble().toInt()

        private fun limitRange(config: EffectiveConfig, name: String): IntRange {
            val a = limit(config, name) as JsonArray
            return a[0].jsonPrimitive.content.toDouble().toInt()..a[1].jsonPrimitive.content.toDouble().toInt()
        }

        /**
         * Clusters the gate passed that have no story and no open review task, newest first, inside the
         * ticker's window. A held cluster is tried again only when it has grown since it was held, except that a
         * draft held for form alone is tried again at later runs, [FORM_RETRIES] times (DEV-19). A cluster
         * that has taken in another since the gate read it waits for the gate to read it again (DEV-15).
         *
         * The pass must be the deployed gate's own (U-12): when `pipeline.gate_definition` moves, what an earlier
         * definition's prompt passed is not written up on that pass. It waits for the gate to read it again
         * ([GateJob.due]), so a stricter gate takes effect at once and not when the old passes run out.
         */
        fun waiting(store: Store, config: EffectiveConfig, now: Instant): List<String> {
            val window = now.minus(Duration.ofHours(config.double("ticker", "window_hours").toLong()))
            return store.query(
                """
                SELECT c.id,
                       (SELECT COUNT(*) FROM cluster_member m WHERE m.cluster_id = c.id) AS members,
                       (SELECT MAX(t.members) FROM review_task t WHERE t.cluster_id = c.id AND t.status = 'OPEN') AS held_at,
                       (SELECT COUNT(*) FROM review_task t JOIN review_form f ON f.task_id = t.id
                        WHERE t.cluster_id = c.id AND t.status = 'OPEN') AS open_form,
                       (SELECT COUNT(*) FROM review_task t JOIN review_form f ON f.task_id = t.id WHERE t.cluster_id = c.id) AS form_holds
                FROM event_cluster c
                WHERE c.story_id IS NULL AND c.last_seen_at >= ?
                  AND (SELECT g.passed FROM gate_verdict g WHERE g.cluster_id = c.id ORDER BY g.at DESC, g.id DESC LIMIT 1) = 1
                  AND (SELECT g.prompt FROM gate_verdict g WHERE g.cluster_id = c.id ORDER BY g.at DESC, g.id DESC LIMIT 1) = ?
                  AND NOT EXISTS (SELECT 1 FROM cluster_merge x WHERE x.survivor_id = c.id AND x.at >
                        (SELECT g.at FROM gate_verdict g WHERE g.cluster_id = c.id ORDER BY g.at DESC, g.id DESC LIMIT 1))
                ORDER BY c.last_seen_at DESC, c.id
                """,
                window, GateJob.prompt(config).name,
            ) { r ->
                val heldAt = r.getInt("held_at").takeUnless { r.wasNull() }
                val formAgain = r.getInt("open_form") > 0 && r.getInt("form_holds") <= FORM_RETRIES
                if (heldAt == null || r.getInt("members") > heldAt || formAgain) r.getString("id") else null
            }.filterNotNull()
        }

        /**
         * §9.11's urgent path, as far as an hourly run has one (PIP-38, EC-10; DEV-33): of [clusters], which wait for
         * the writer, those the deployed gate passed with HIGH confidence as looking TECTONIC that hold a report of
         * the act from a Tier 1 outlet or a primary source, in the order given.
         *
         * The specification processes such a cluster synchronously and batches the rest. Here a run is hourly
         * (DEV-03) and nothing in it is synchronous, so what is left of the rule is its order: these are written
         * first, before the re-writes and before every other cluster, however old their newest article. Until
         * 2026-12-24 they waited their turn. Production had passed 23 such clusters by then; eleven became stories
         * of their own, and one of the eleven waited 477 minutes for the writer.
         */
        fun urgent(store: Store, clusters: List<String>): List<String> = clusters.filter { cluster ->
            store.long(
                """
                SELECT COUNT(*) FROM gate_verdict g
                WHERE g.id = (SELECT x.id FROM gate_verdict x WHERE x.cluster_id = ? ORDER BY x.at DESC, x.id DESC LIMIT 1)
                  AND g.passed = 1 AND g.confidence = 'HIGH' AND g.tectonic = 1
                  AND EXISTS (SELECT 1 FROM cluster_member m JOIN source_article a ON a.id = m.source_article_id
                              WHERE m.cluster_id = g.cluster_id AND a.is_opinion = 0 AND a.tier IN ('TIER_1', 'PRIMARY') AND $NOT_A_LEAD_UP)
                """,
                cluster,
            ) > 0
        }

        /** SQL: the member `m` is not recorded as a report of a lead-up (`lead_up_report`, V12). */
        const val NOT_A_LEAD_UP = "NOT EXISTS (SELECT 1 FROM lead_up_report l WHERE l.source_article_id = m.source_article_id)"

        /**
         * U-11 and U-13 (DEV-14, DEV-20): whether the cluster's story rests on part of the cluster only. When the
         * gate calls a cluster "not yet", every article it holds then is recorded as a report of the lead-up
         * ([GateJob]). What joins afterwards is what the gate then passes: the reports of the act itself. The
         * story is theirs. It is dated from them and fetched from them, and §9.4 counts only them, so an outlet
         * that reported only the lead-up does not corroborate the act.
         *
         * The record is each article's own, so this holds through a merge in either direction: the lead-up's
         * articles stay the lead-up's whichever cluster survives. Until DEV-20 it was one time per cluster, the
         * newest "not yet" verdict's, which a merge lost with the absorbed cluster's verdicts.
         *
         * False when no article of the cluster is so recorded, which is always so before U-11, and when every one
         * is. Then the whole cluster stands, as before.
         */
        fun actOnly(store: Store, cluster: String): Boolean {
            val (all, leadUps) = store.query(
                "SELECT COUNT(*), COALESCE(SUM(CASE WHEN $NOT_A_LEAD_UP THEN 0 ELSE 1 END), 0) FROM cluster_member m WHERE m.cluster_id = ?",
                cluster,
            ) { it.getInt(1) to it.getInt(2) }.single()
            return leadUps in 1 until all
        }

        /**
         * The articles a cluster's story rests on. With [actOnly] they are the ones not recorded as reports of a
         * lead-up, and independence (§9.3 step 5) is counted among them alone, in the order they joined: an
         * outlet whose lead-up report made it a source of the cluster is a source again when it reports the act.
         */
        fun members(store: Store, cluster: String, actOnly: Boolean = actOnly(store, cluster)): List<Member> {
            if (!actOnly) {
                return store.query(
                    """
                    SELECT a.id, a.tier, m.is_independent, a.is_opinion
                    FROM cluster_member m JOIN source_article a ON a.id = m.source_article_id WHERE m.cluster_id = ?
                    """,
                    cluster,
                ) { Member(it.getString(1), it.getString(2), it.getInt(3) == 1, it.getInt(4) == 1) }
            }
            val held = ArrayList<Item>()
            return store.query(
                """
                SELECT a.id, a.tier, a.is_opinion, m.rule, a.outlet_domain, a.wire_attribution, COALESCE(a.published_at, a.fetched_at) AS at
                FROM cluster_member m JOIN source_article a ON a.id = m.source_article_id
                WHERE m.cluster_id = ? AND $NOT_A_LEAD_UP ORDER BY m.joined_at, m.is_independent DESC, at, a.id
                """,
                cluster,
            ) { r ->
                val item = Item(r.getString(1), Utc.parse(r.getString(7)), r.getString(5), r.getString(6), null, null, emptySet())
                val independent = Clusterer.independent(item, JoinRule.valueOf(r.getString(4)), held)
                held += item
                Member(r.getString(1), r.getString(2), independent, r.getInt(3) == 1)
            }
        }

        /**
         * Fetches [chosen] in their order until [keep] pages are kept, and numbers those as the prompt's SOURCES
         * list does. A page whose text copies one already kept is passed over and the next candidate takes its
         * place ([Fetcher.copies], DEV-54): three copies of one text tell the writer what one tells it. Each page
         * kept has its fetch recorded. A page passed over is told to [passedOver] and is not recorded, so that the
         * fetches recorded at one instant stay the pages a story was written from ([SpeakerScreenJob.writtenFrom]).
         */
        internal fun fetched(
            store: Store, fetch: Fetcher, chosen: List<Fetcher.Candidate>, now: Instant, keep: Int = chosen.size,
            passedOver: (Fetcher.Candidate) -> Unit = {},
        ): List<StorySource> {
            val kept = ArrayList<StorySource>()
            for (c in chosen) {
                if (kept.size >= keep) break
                val got = fetch.fetch(c.id, c.url, c.outlet, c.tier, c.publishedAt, c.title)
                val text = got.text
                if (text != null && kept.any { k -> k.text?.let { Fetcher.copies(it, text) } == true }) {
                    passedOver(c)
                    continue
                }
                Fetcher.record(store, got, now)
                kept += StorySource(kept.size + 1, c.id, c.outlet, c.tier, c.publishedAt, c.title, text, c.language, c.originalTitle, Translate.places(c.gdeltNames))
            }
            return kept
        }

        /**
         * §7.5, "re-runs grounding checks": what is wrong with [text] as new words in a story's [field], by the
         * checks a draft's field goes through. Its words (Chapter 17); its numbers and, in the summary, its names
         * against [sources], read again (§9.8); and the field's length, where [whole] is the field as it would
         * stand and [was] as it stands. A field that was outside its limit already may stay as far outside, never
         * further: stories written under earlier limits can be corrected too.
         */
        internal fun fieldFaults(
            field: String, text: String, whole: String, was: String, sources: List<StorySource>, config: EffectiveConfig, extractor: EntityExtractor,
        ): List<String> {
            val e = ArrayList<String>()
            e += Voice.words(field, text)
            val figureTexts = sources.flatMap { s -> s.own.map { words -> s.language?.let { Voice.figuresInEnglish(words, it) } ?: words } }
            val ungrounded = Voice.ungroundedNumbers(text, Voice.sourceValues(figureTexts))
            if (ungrounded.isNotEmpty()) e += "These numbers are not in SOURCES: ${ungrounded.joinToString(", ")} (§9.8)."
            if (field == "summary") {
                val names = Voice.ungroundedEntities(text, sources.flatMap { it.own + it.places } + sources.map { it.outlet }, extractor)
                if (names.isNotEmpty()) e += "The new words name what SOURCES do not: ${names.joinToString(", ")} (§9.8)."
            }
            fun atMost(size: Int, before: Int, limit: Int, unit: String) {
                if (size > limit && size > before) e += "$field would be $size $unit; the limit is $limit."
            }
            when (field) {
                "headline" -> atMost(whole.length, was.length, limitInt(config, "headline_chars"), "characters")
                "deck" -> atMost(Voice.wordCount(whole), Voice.wordCount(was), limitInt(config, "deck_words"), "words")
                "cover_line" -> atMost(Voice.wordCount(whole), Voice.wordCount(was), limitInt(config, "cover_line_words"), "words")
                "broadcast_script" -> atMost(Voice.wordCount(whole), Voice.wordCount(was), limitInt(config, "script_words"), "words")
                "crawl" -> atMost(whole.length, was.length, limitInt(config, "crawl_chars"), "characters")
                "summary" -> {
                    val range = limitRange(config, "summary_words")
                    val (size, before) = Voice.wordCount(whole) to Voice.wordCount(was)
                    if ((size > range.last && size > before) || (size < range.first && size < before)) {
                        e += "summary would be $size words; it must be ${range.first} to ${range.last}."
                    }
                }
            }
            return e
        }

        /** The active storylines the classifier may match, newest first: (id, title, definition). */
        fun storylines(store: Store, max: Int = 40): List<Triple<String, String, String>> = store.query(
            "SELECT id, title, definition FROM storyline WHERE status = 'ACTIVE' ORDER BY created_at DESC, id LIMIT ?",
            max,
        ) { Triple(it.getString(1), it.getString(2), it.getString(3)) }

        /** Recent stories a FALLOUT or REVERSAL may name: (id, date, headline, role). Never one folded into another (U-23). */
        fun candidates(store: Store, max: Int = 12): List<List<String>> = store.query(
            "SELECT id, first_reported_at, headline, primary_role FROM story WHERE ${StoryFold.standing()} ORDER BY first_reported_at DESC, id LIMIT ?",
            max,
        ) { listOf(it.getString(1), it.getString(2), it.getString(3), it.getString(4)) }

        /**
         * The writer's request for these sources, and what its answer is read against. One making of both, for the
         * story job and for the story set's run (§21.2, DEV-39), so that the set measures the request as deployed.
         */
        fun asking(
            sources: List<StorySource>, storylines: List<Triple<String, String, String>>, candidates: List<List<String>>,
            config: EffectiveConfig, extractor: EntityExtractor, gateKind: ConsequenceKind?, prompt: Prompt,
        ): Pair<String, Context> {
            val limited = sources.none { it.text != null }
            val input = input(sources, storylines, candidates, setting(config, "prompt_words_per_article", 2000), gateKind)
            // What a draft's names are looked for in: each outlet's own words and, for a report in another language, the
            // places GDELT read in it. What its numbers are looked for in: the outlets' own words alone, a report in
            // another language read with its own digits and marks (DEV-36). A translated headline is in neither.
            val sourceTexts = sources.flatMap { it.own + it.places }
            val figureTexts = sources.flatMap { s -> s.own.map { words -> s.language?.let { Voice.figuresInEnglish(words, it) } ?: words } }
            return input to Context(
                sources, storylines.map { it.first }.toSet(), candidates.map { it[0] }.toSet(), limited, config, sourceTexts, extractor, gateKind,
                asksMedia(prompt), figureTexts, asksUnderway(prompt),
            )
        }

        fun input(
            sources: List<StorySource>, storylines: List<Triple<String, String, String>>, candidates: List<List<String>>, wordsPerArticle: Int,
            gateKind: ConsequenceKind? = null,
        ): String =
            buildJsonObject {
                if (gateKind != null) put("GATE", buildJsonObject { put("kind", gateKind.name) })
                put("STORYLINES", buildJsonArray {
                    storylines.forEach { (id, title, definition) -> add(buildJsonObject { put("id", id); put("title", title); put("definition", definition) }) }
                })
                put("CANDIDATE_STORIES", buildJsonArray {
                    candidates.forEach { c -> add(buildJsonObject { put("id", c[0]); put("date", c[1]); put("headline", c[2]); put("role", c[3]) }) }
                })
                put("SOURCES", buildJsonArray {
                    sources.forEach { s ->
                        add(buildJsonObject {
                            put("index", s.index); put("outlet", s.outlet); put("tier", s.tier); put("date", s.date)
                            // DEV-36: a report in another language says so, and gives the outlet's own headline beside its translation.
                            if (s.language != null) { put("language", Translate.languageName(s.language)); put("original_title", s.originalTitle) }
                            put("title", s.title); put("text", s.text?.let { Fetcher.capWords(it, wordsPerArticle) })
                        })
                    }
                })
            }.toString()

        // ── Reading and verifying a draft (§9.8, §14.13) ──────────────────────────────────────────────

        private fun str(o: JsonObject?, k: String): String? = (o?.get(k) as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()
        private fun bool(o: JsonObject?, k: String): Boolean? = (o?.get(k) as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
        private fun int(o: JsonObject?, k: String): Int? = (o?.get(k) as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
        private fun isNull(o: JsonObject?, k: String): Boolean { val v = o?.get(k); return v == null || v is JsonNull }
        private inline fun <reified E : Enum<E>> enumOf(s: String?): E? = storedValue<E>(s)

        /** What a refusal says of a value that is none of [values]: what was written and what there is, so that the retry can choose. */
        private fun notOneOf(field: String, written: String?, values: List<String>): String =
            "$field is ${written?.let { "\"${it.take(40)}\"" } ?: "missing"}; it must be one of ${values.joinToString(", ")}."

        /**
         * Reads and verifies a draft. [dropOptional] is for §14.13's retry (DEV-19): a fault in a part §9.7 calls
         * optional, the quote or the cover line, then drops that part and is no fault of the draft. A first draft
         * is refused with such a fault listed, so the retry can mend it. On a refusal, [Context.formOnly] says
         * whether every fault was of form: a length or a count.
         */
        fun read(o: JsonObject, c: Context, dropOptional: Boolean = false): Checked<StoryDraft> {
            c.formOnly = false
            val e = ArrayList<String>()
            // The faults of form among `e`: lengths and counts (§9.8's "Lengths" row).
            var forms = 0
            fun form(fault: String) { e += fault; forms++ }
            val cl = o["classification"] as? JsonObject ?: return Checked.fail("classification must be an object.")
            val tx = o["text"] as? JsonObject ?: return Checked.fail("text must be an object.")

            val role = enumOf<PlotRole>(str(cl, "primary_role")) ?: run { e += notOneOf("primary_role", str(cl, "primary_role"), PlotRole.entries.map { it.name }); null }
            val secondary = if (isNull(cl, "secondary_role")) null else enumOf<PlotRole>(str(cl, "secondary_role")) ?: run { e += "secondary_role is not a plot role."; null }
            val follows = if (isNull(cl, "follows_from_story_id")) null else str(cl, "follows_from_story_id")
            if (follows != null && follows !in c.candidates) e += "follows_from_story_id $follows is not in CANDIDATE_STORIES."
            if (role != null && role.needsEarlierStory && follows == null) e += "A $role must name the earlier story in follows_from_story_id."
            // U-10: a first or pilot foreshadows, and a new normal is world detail; the gate's kind fixes the role.
            val required = c.gateKind?.role
            if (role != null && required != null && role != required) e += "The gate classed this cluster as ${c.gateKind}, so its primary role must be $required."
            val system = enumOf<WorldSystem>(str(cl, "primary_system")) ?: run { e += notOneOf("primary_system", str(cl, "primary_system"), WorldSystem.entries.map { it.name }); null }
            val secondaries = (cl["secondary_systems"] as? JsonArray)?.map { enumOf<WorldSystem>((it as? JsonPrimitive)?.content) } ?: run { e += "secondary_systems must be an array."; emptyList() }
            if (secondaries.any { it == null }) e += "secondary_systems has an unknown system."
            val secondarySystems = secondaries.filterNotNull().distinct().filter { it != system }
            if (secondarySystems.size > 2) e += "secondary_systems has more than two systems."
            val levels = listOf("breadth", "depth", "durability").map { k -> int(cl, k)?.takeIf { it in 0..3 } ?: run { e += "$k must be a whole number from 0 to 3."; 0 } }
            val velocity = enumOf<Velocity>(str(cl, "velocity")) ?: run { e += "velocity is missing or unknown."; Velocity.NOW }
            val line = cl["storyline"] as? JsonObject
            val existing = if (isNull(line, "existing_id")) null else str(line, "existing_id")
            val newTitle = str(line, "new_title")?.takeIf { it.isNotEmpty() }
            val newDefinition = str(line, "new_definition")?.takeIf { it.isNotEmpty() }
            when {
                line == null -> e += "storyline must be an object."
                existing != null && existing !in c.storylines -> e += "storyline.existing_id $existing is not in STORYLINES."
                existing == null && (newTitle == null || newDefinition == null) -> e += "storyline needs an existing_id, or a new_title and new_definition."
            }
            // U-33 (DEV-44): under a prompt that asks, the draft says whether what it reports was already going on in
            // the world, and by the owner's ruling such a story is not an inciting incident. A story the draft itself
            // matches to a storyline was going on: §10.1's own test for an inciting incident is that none captures it.
            if (c.asksUnderway) {
                val underway = cl["underway"] as? JsonObject
                when (bool(underway, "already")) {
                    null -> e += "underway.already must be true or false."
                    true -> {
                        if (str(underway, "shown_by").isNullOrEmpty()) e += "underway.shown_by must give the words of SOURCES, or the storyline's id, that show it."
                        if (role == PlotRole.INCITING_INCIDENT) e += UNDERWAY_REFUSAL
                    }
                    false -> if (existing != null && existing in c.storylines) e += "The story is matched to storyline $existing, so underway.already is true."
                }
            }
            // TAX-22: a place names a country by its ISO 3166-1 code, and the code has to be a real one. Two capital
            // letters were enough until 2026-12-24, and one of production's 338 places was "EU", which is no country.
            // On the retry such a place is left out and the story keeps its others: a tag is lost, never a fact (DEV-19).
            val listed = (cl["places"] as? JsonArray) ?: run { e += "places must be an array."; JsonArray(emptyList()) }
            val placeFaults = ArrayList<String>()
            val named = listed.filterIndexed { i, p ->
                val country = str(p as? JsonObject, "country")
                (country != null && country in Vocabulary.COUNTRIES).also { known ->
                    if (!known) placeFaults += "places[$i].country ${country ?: "is missing: it"} is not an ISO 3166-1 alpha-2 country code. " +
                        "Give each country the SOURCES name by its two-letter code, such as GB or IN; a union or a region is not a country."
                }
            }
            if (!dropOptional) e += placeFaults
            val places = if (dropOptional) JsonArray(named) else listed
            val sectors = (cl["sectors"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content } ?: run { e += "sectors must be an array."; emptyList() }
            sectors.filter { it !in Vocabulary.SECTORS }.forEach { e += "sector $it is not in the list." }
            val groups = (cl["affected_groups"] as? JsonArray)?.mapNotNull { g ->
                val go = g as? JsonObject
                val slug = str(go, "group"); val effect = str(go, "effect_summary"); val index = int(go, "source_index")
                when {
                    slug == null || slug !in Vocabulary.GROUPS -> { e += "affected group ${slug ?: "?"} is not in the list."; null }
                    effect.isNullOrEmpty() -> { e += "affected group $slug has no effect_summary."; null }
                    index != null && c.sources.none { it.index == index } -> { e += "affected group $slug cites source $index, which is not in SOURCES."; null }
                    else -> Triple(slug, effect, index)
                }
            } ?: run { e += "affected_groups must be an array."; emptyList() }
            val players = (cl["players"] as? JsonArray)?.mapNotNull { p ->
                val po = p as? JsonObject
                val name = str(po, "name"); val kind = enumOf<PlayerKind>(str(po, "kind")); val roleIn = str(po, "role_in_story")
                if (name.isNullOrEmpty() || kind == null || roleIn.isNullOrEmpty()) { e += "players needs a name, a known kind and a role_in_story."; null } else Triple(name, kind, roleIn)
            } ?: run { e += "players must be an array."; emptyList() }
            val sensitive = cl["sensitive"] as? JsonObject
            val flags = listOf("death_or_violence", "disaster_casualties", "health_of_individuals", "minors_involved", "election_candidates")
            val sensitiveFlags = flags.filter { k -> bool(sensitive, k) ?: run { e += "sensitive.$k must be true or false."; false } }
            if (enumOf<Confidence>(str(cl, "confidence")) == null) e += "confidence must be LOW, MEDIUM or HIGH."
            // §18.3 (ETH-09): under a prompt that asks, the draft says whether the story rests on an image, audio or
            // video of uncertain origin. That it says so is checked here, like any field. What follows from the answer
            // is not a fault the writer is told of: see [mediaOf].
            val mediaGiven = if (c.asksMedia) cl["media_evidence"] as? JsonObject else null
            if (c.asksMedia) {
                when (bool(mediaGiven, "central")) {
                    null -> e += "media_evidence.central must be true or false."
                    true -> c.mediaCentral = true
                    false -> Unit
                }
            }

            // The text, against §9.8's lengths (B.3 limits) and voice rules.
            val headline = str(tx, "headline") ?: run { e += "headline is missing."; "" }
            val deck = str(tx, "deck") ?: run { e += "deck is missing."; "" }
            val summary = str(tx, "summary") ?: run { e += "summary is missing."; "" }
            val coverGiven = if (isNull(tx, "cover_line")) null else str(tx, "cover_line")
            val script = str(tx, "broadcast_script") ?: run { e += "broadcast_script is missing."; "" }
            val crawl = str(tx, "crawl") ?: run { e += "crawl is missing."; "" }
            val worldLine = str(tx, "world_line") ?: run { e += "world_line is missing."; "" }
            val cfg = c.config
            val values = Voice.sourceValues(c.figureTexts)
            // DEV-19: on the retry a cover line with any fault is dropped, and the story publishes without one.
            val cover = coverGiven?.takeUnless {
                dropOptional && (Voice.wordCount(it) > limitInt(cfg, "cover_line_words") || sensitiveFlags.isNotEmpty() ||
                    Voice.words("cover_line", it).isNotEmpty() || Voice.ungroundedNumbers(it, values).isNotEmpty())
            }
            // A length that is refused names a mark inside the limit to write to, as the summary's does (2026-12-18):
            // on 2026-12-19 a crawl of 99 characters came back from its retry at 93. The limits are as they were.
            val headlineChars = limitInt(cfg, "headline_chars")
            if (headline.length > headlineChars) form("headline is ${headline.length} characters; the limit is $headlineChars. Cut it to ${headlineChars * 9 / 10} or fewer.")
            if (Voice.wordCount(deck) > limitInt(cfg, "deck_words")) form("deck is ${Voice.wordCount(deck)} words; the limit is ${limitInt(cfg, "deck_words")}.")
            val summaryWords = limitRange(cfg, "summary_words")
            val summaryCount = Voice.wordCount(summary)
            if (summaryCount !in summaryWords) {
                // Production, 2026-12-18: five of thirteen refusals in an afternoon were a summary of 227 to 235 words,
                // three of them on the retry, which had been told only the limit. A model counts words roughly, so the
                // refusal names a mark inside the limit to write to. The limit itself is as it was.
                val mark = if (summaryCount > summaryWords.last) "Cut it to ${summaryWords.last * 9 / 10} words or fewer." else "Write at least ${summaryWords.first * 11 / 10} words."
                form("summary is $summaryCount words; it must be ${summaryWords.first} to ${summaryWords.last}. $mark")
            }
            if (cover != null && Voice.wordCount(cover) > limitInt(cfg, "cover_line_words")) form("cover_line is over ${limitInt(cfg, "cover_line_words")} words.")
            val scriptSentences = limitRange(cfg, "script_sentences")
            // The refusal says how the script was read: a full stop before a capital letter or a digit ends a sentence
            // for this count ("Dec. 23", "Gov. Smith"), and the writer's retry can only mend an end it is shown. It
            // also lets the refusals be read: in production on 2026-12-18 this fault stood alone in 5 of 11 drafts.
            val scriptRead = Voice.sentences(script)
            if (scriptRead.size !in scriptSentences) {
                form(
                    "broadcast_script must be ${scriptSentences.first} to ${scriptSentences.last} sentences; it was read as ${scriptRead.size}: " +
                        scriptRead.joinToString(" | ") { if (it.length > 120) it.take(119) + "…" else it }.take(700),
                )
            }
            if (Voice.wordCount(script) > limitInt(cfg, "script_words")) form("broadcast_script is over ${limitInt(cfg, "script_words")} words.")
            val crawlChars = limitInt(cfg, "crawl_chars")
            if (crawl.length > crawlChars) form("crawl is ${crawl.length} characters; the limit is $crawlChars. Cut it to ${crawlChars * 9 / 10} or fewer, counting its role label.")
            if (role != null && !crawl.uppercase(Locale.ROOT).startsWith(role.label)) e += "crawl must begin with ${role.label}."
            if (sensitiveFlags.isNotEmpty() && cover != null) e += "A sensitive story has no cover_line (§18.1)."

            val figures = tx["key_figures"] as? JsonArray ?: run { e += "key_figures must be an array."; JsonArray(emptyList()) }
            val figureRange = if (c.limited) 0..limitRange(cfg, "key_figures").last else limitRange(cfg, "key_figures")
            if (figures.size !in figureRange) form("key_figures must hold ${figureRange.first} to ${figureRange.last} figures.")
            figures.forEachIndexed { i, f ->
                val fo = f as? JsonObject
                if (str(fo, "figure").isNullOrEmpty() || str(fo, "attribution").isNullOrEmpty()) e += "key_figures[$i] needs a figure and an attribution."
                val index = int(fo, "source_index")
                if (index == null || c.sources.none { it.index == index }) e += "key_figures[$i] must cite a source in SOURCES."
            }
            val quoteFaults = ArrayList<String>()
            val quoteGiven = if (isNull(tx, "quote")) null else tx["quote"] as? JsonObject ?: run { quoteFaults += "quote must be an object or null."; null }
            if (quoteGiven != null) {
                if (sensitiveFlags.isNotEmpty()) quoteFaults += "A sensitive story has no quote (§18.1)."
                val text = str(quoteGiven, "text").orEmpty()
                if (Voice.wordCount(text) > limitInt(cfg, "quote_words_max")) quoteFaults += "quote is over ${limitInt(cfg, "quote_words_max")} words."
                val source = c.sources.firstOrNull { it.index == int(quoteGiven, "source_index") }
                // DEV-36: words in another language are no quote for an English reader, and a translation of them is not the speaker's words.
                if (source?.language != null) quoteFaults += "quote is taken from a SOURCE in another language."
                if (!standsIn(source, text)) quoteFaults += "quote is not found word for word in the source it cites."
                if (str(quoteGiven, "speaker").isNullOrEmpty()) quoteFaults += "quote needs a speaker."
            }
            // DEV-19: on the retry a quote with any fault is dropped, and the story publishes without one.
            val quote = quoteGiven.takeUnless { dropOptional && quoteFaults.isNotEmpty() }
            if (!dropOptional) e += quoteFaults

            val fields = listOf("headline" to headline, "deck" to deck, "summary" to summary, "cover_line" to cover,
                "broadcast_script" to script, "crawl" to crawl, "world_line" to worldLine)
            fields.forEach { (name, value) -> e += Voice.words(name, value) }
            val figureText = figures.mapNotNull { (it as? JsonObject)?.let { fo -> listOfNotNull(str(fo, "figure"), str(fo, "label")).joinToString(" ") } }
            val ungrounded = (fields.mapNotNull { it.second } + figureText).flatMap { Voice.ungroundedNumbers(it, values) }.distinct()
            if (ungrounded.isNotEmpty()) e += "These numbers are not in SOURCES: ${ungrounded.joinToString(", ")} (§9.8)."
            // An outlet is in SOURCES by its address, which is how the writer is shown it: "according to Euronews" names
            // nothing the sources do not hold. Until 2026-12-18 the name was looked for in the titles and texts alone,
            // and an article does not name its own outlet. The addresses ground names only, never a number.
            val names = Voice.ungroundedEntities(summary, c.sourceTexts + c.sources.map { it.outlet }, c.extractor)
            if (names.isNotEmpty()) e += "The summary names what SOURCES do not: ${names.joinToString(", ")} (§9.8)."

            if (e.isNotEmpty() || role == null || system == null) {
                c.formOnly = e.isNotEmpty() && forms == e.size
                return Checked.fail(e.ifEmpty { listOf("The draft is incomplete.") })
            }
            return Checked.ok(
                StoryDraft(
                    role, secondary, follows, system, secondarySystems, levels[0], levels[1], levels[2], velocity,
                    existing, newTitle, newDefinition, places, sectors.distinct(), groups, players, sensitiveFlags,
                    headline, deck, summary, cover, script, crawl, figures, quote, worldLine,
                    if (c.asksMedia && c.mediaCentral) mediaOf(mediaGiven, c.sources) else null,
                ),
            )
        }

        // ── Storing ───────────────────────────────────────────────────────────────────────────────────

        fun storyId(cluster: String): String = "st-" + sha256(cluster).take(16)

        fun slug(title: String): String =
            title.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "-").trim('-').take(60).ifEmpty { "storyline" }

        fun save(
            store: Store, config: EffectiveConfig, cluster: String, members: List<Member>, d: StoryDraft, unconfirmed: Boolean, big: Boolean,
            limited: Boolean, model: String, now: Instant, promptName: String = PROMPT.name,
        ) {
            store.transaction {
                val storyline = d.storylineId ?: run {
                    var s = slug(d.newStorylineTitle!!)
                    var n = 2
                    while (store.long("SELECT COUNT(*) FROM storyline WHERE slug = ?", s) > 0) s = "${slug(d.newStorylineTitle)}-${n++}"
                    val id = "sl-$s"
                    store.execute(
                        "INSERT INTO storyline (id, slug, title, definition, status, created_at) VALUES (?, ?, ?, ?, 'ACTIVE', ?)",
                        id, s, d.newStorylineTitle, d.newStorylineDefinition, now,
                    )
                    id
                }
                val p = published(d, big)
                val role = p.role
                val secondaryRole = p.secondaryRole
                val magnitude = p.magnitude
                val crawl = p.crawl
                // First reported when the first of its own articles was: after a "not yet", the act's first report,
                // not the first word that it was coming. A story dated from the lead-up ranks as old news.
                val act = actOnly(store, cluster)
                val first = store.string(
                    """
                    SELECT MIN(COALESCE(a.published_at, a.fetched_at)) FROM cluster_member m JOIN source_article a ON a.id = m.source_article_id
                    WHERE m.cluster_id = ? AND (? = 0 OR $NOT_A_LEAD_UP)
                    """,
                    cluster, act,
                ) ?: Utc.format(now)
                val id = storyId(cluster)
                store.execute(
                    """
                    INSERT INTO story (id, cluster_id, storyline_id, status, headline, deck, summary, cover_line, broadcast_script, crawl,
                                       world_line, key_figures, quote, primary_role, secondary_role, follows_from_id, primary_system,
                                       secondary_systems, breadth, depth, durability, magnitude, velocity, places, sectors,
                                       sensitive_flags, limited_source_text, unconfirmed, first_reported_at, published_at, updated_at,
                                       base_score, model, prompt)
                    VALUES (?, ?, ?, 'LIVE', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    id, cluster, storyline, d.headline, d.deck, d.summary, d.coverLine, d.script, crawl, d.worldLine,
                    d.keyFigures.toString(), d.quote?.toString(), role.name, secondaryRole?.name, d.followsFrom, d.system.name,
                    JsonArray(d.secondarySystems.map { JsonPrimitive(it.name) }).toString(), d.breadth, d.depth, d.durability,
                    magnitude.name, d.velocity.name, d.places.toString(), JsonArray(d.sectors.map { JsonPrimitive(it) }).toString(),
                    JsonArray(d.sensitiveFlags.map { JsonPrimitive(it) }).toString(), limited, unconfirmed, first, now, now,
                    StoryPayload.baseScore(config, role, magnitude), model, promptName,
                )
                for (m in members) {
                    store.execute("INSERT INTO story_source (story_id, source_article_id, is_independent) VALUES (?, ?, ?)", id, m.articleId, m.independent)
                }
                for ((name, kind, roleIn) in d.players) {
                    val pid = "pl-" + sha256("${kind.name}:${name.lowercase(Locale.ROOT)}").take(16)
                    store.execute("INSERT OR IGNORE INTO player (id, name, kind) VALUES (?, ?, ?)", pid, name, kind.name)
                    store.execute("INSERT OR IGNORE INTO story_player (story_id, player_id, role_in_story) VALUES (?, ?, ?)", id, pid, roleIn)
                }
                for ((slug, effect, index) in d.groups) {
                    store.execute("INSERT OR IGNORE INTO story_group (story_id, group_slug, effect_summary, source_index) VALUES (?, ?, ?, ?)", id, slug, effect, index)
                }
                store.execute("UPDATE event_cluster SET story_id = ? WHERE id = ?", id, cluster)
                store.execute("UPDATE review_task SET status = 'RESOLVED' WHERE cluster_id = ? AND status = 'OPEN'", cluster)
                // Written on the pass of a gate that requires the act, the story rests on the act and is never due
                // for a re-write ([StoryRewrite]). A story written under an earlier gate has no such row.
                if (config.gateDefinition().marksNotYet) {
                    store.execute("INSERT INTO story_act (story_id, cluster_id, at) VALUES (?, ?, ?)", id, cluster, now)
                }
            }
        }

        /** The role, magnitude and crawl a draft publishes with, given what its sources can carry (§9.4, §10.3). */
        class Published(val role: PlotRole, val secondaryRole: PlotRole?, val magnitude: Magnitude, val crawl: String)

        fun published(d: StoryDraft, big: Boolean): Published {
            val role = if (big) d.role else Corroborate.lowerRole(d.role, d.secondaryRole)
            // §9.4 covers a proposed TURNING_POINT wherever it is proposed: sources that cannot carry it as the
            // primary role cannot carry it as the secondary one either.
            val secondaryRole = d.secondaryRole?.takeIf { big || it != PlotRole.TURNING_POINT }
            val raw = Magnitude.of(d.breadth, d.depth, d.durability)
            val magnitude = if (big) raw else Corroborate.lowerMagnitude(raw)
            // The crawl begins with the role the story publishes with.
            val crawl = if (role == d.role) d.crawl else role.label + d.crawl.substring(minOf(d.crawl.length, d.role.label.length))
            return Published(role, secondaryRole, magnitude, crawl)
        }

        /**
         * Holds a cluster for the owner's queue (§7.5, §14.13). [formOnly] marks a draft whose every fault was of
         * form, which [waiting] takes up again at later runs (DEV-19).
         */
        fun hold(store: Store, cluster: String, members: Int, kind: String, reason: String, draft: String?, now: Instant, formOnly: Boolean = false) {
            store.transaction {
                store.execute("UPDATE review_task SET status = 'RESOLVED' WHERE cluster_id = ? AND status = 'OPEN'", cluster)
                store.execute(
                    "INSERT INTO review_task (kind, cluster_id, members, created_at, reason, draft, status) VALUES (?, ?, ?, ?, ?, ?, 'OPEN')",
                    kind, cluster, members, now, reason.take(1000), draft,
                )
                if (formOnly) store.execute("INSERT INTO review_form (task_id) VALUES (last_insert_rowid())")
            }
        }
    }
}
