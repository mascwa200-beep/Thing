package dev.mascwa.worldstate.engine

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive

/** A configuration the engine will not run with, said in a sentence an owner can act on. */
class ConfigError(message: String) : Exception(message)

/**
 * The twelve build phases of Chapter 20, Phase 0 aside, each behind its own flag (G-09).
 *
 * The flag keys are what the app will read from `v1.flags.json`, so they are part of the payload
 * contract: add a phase at the end, never rename one.
 */
enum class Phase(val number: Int, val key: String) {
    INGESTION(1, "ingestion"),
    PUBLISHING(2, "publishing"),
    TICKER(3, "ticker"),
    STORY_DEPTH(4, "story_depth"),
    EVIDENCE_BOARD(5, "evidence_board"),
    FUTURES(6, "futures"),
    HINDSIGHT(7, "hindsight"),
    SIGNALS(8, "signals"),
    PARTICIPATION(9, "participation"),
    COMMUNITY(10, "community"),
    OPERATIONS(11, "operations"),
}

/** The environments the engine can run as. Each has a profile, `<name>.json`. */
val ENVIRONMENTS: List<String> = listOf("staging", "production")

/**
 * Whether [tag] is one of World State's own releases.
 *
 * ⚠️ This is the rule that keeps the engine off the apps' releases. `latest`, `nutrition-latest`,
 * `sky-latest` and `desktop-latest` are what four self-updating applications read, and one of them
 * installs whatever it finds there without asking. A profile naming one of them, or a publisher handed
 * one, is refused rather than trusted. One definition, used by both.
 */
fun isWorldStateTag(tag: String): Boolean = Regex("world-state(-[a-z0-9]+)*").matches(tag)

/** The configuration a run actually uses: B.3, then the owner's decisions, then the environment's profile. */
class EffectiveConfig(val tree: JsonObject) {

    /** The value at [path], one segment per key. B.3's `engine.version` is one key with a dot in it. */
    fun at(vararg path: String): JsonElement? {
        var node: JsonElement = tree
        for (key in path) node = (node as? JsonObject)?.get(key) ?: return null
        return node
    }

    fun string(vararg path: String): String {
        val p = at(*path) as? JsonPrimitive
        if (p == null || !p.isString || p.content.isBlank()) {
            throw ConfigError("The configuration needs a text value at ${path.joinToString(".")}.")
        }
        return p.content
    }

    fun double(vararg path: String): Double =
        (at(*path) as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
            ?: throw ConfigError("The configuration needs a number at ${path.joinToString(".")}.")

    fun boolean(vararg path: String, default: Boolean): Boolean {
        val node = at(*path) ?: return default
        return (node as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
            ?: throw ConfigError("${path.joinToString(".")} must be true or false.")
    }

    val environment: String get() = string("environment")
    val releaseTag: String get() = string("release_tag")

    /**
     * The release the state file lives on (DEV-03): the payload release's tag plus `-data`, so
     * `world-state-data` in production and `world-state-staging-data` in staging. Derived rather than
     * configured, so it can never be the payload release, never another environment's, and never fail
     * the World State tag rule that [releaseTag] has already passed.
     */
    val stateTag: String get() = "$releaseTag-data"
    val configVersion: String get() = string("engine.version")
    val probeInference: Boolean get() = boolean("health", "probe_inference", default = false)

    /** Every phase, in build order. One the configuration does not mention is off. */
    val flags: Map<Phase, Boolean>
        get() = Phase.entries.associateWith { boolean("flags", it.key, default = false) }

    fun render(): String = PrettyJson.encodeToString(JsonObject.serializer(), tree)

    private companion object {
        @OptIn(ExperimentalSerializationApi::class)
        val PrettyJson = Json { prettyPrint = true; prettyPrintIndent = "  " }
    }
}

object ConfigLoader {

    /** Reads a bundled configuration file, or null if there is none by that name. */
    fun resource(name: String): String? =
        ConfigLoader::class.java.getResourceAsStream("/worldstate/config/$name")
            ?.use { it.readBytes().toString(Charsets.UTF_8) }

    fun load(environment: String, read: (String) -> String? = ::resource): EffectiveConfig {
        if (environment !in ENVIRONMENTS) {
            throw ConfigError("There is no '$environment' environment. Use one of: ${ENVIRONMENTS.joinToString(", ")}.")
        }
        val layers = listOf("default.json", "owner.json", "$environment.json").map { name ->
            val text = read(name) ?: throw ConfigError("The configuration file $name is missing.")
            val parsed = try {
                Json.parseToJsonElement(text)
            } catch (e: Exception) {
                throw ConfigError("$name is not valid JSON: ${e.message}")
            }
            parsed as? JsonObject ?: throw ConfigError("$name must hold one JSON object.")
        }
        val merged = layers.map { stripNotes(it) as JsonObject }.reduce { base, over -> merge(base, over) as JsonObject }
        return validate(EffectiveConfig(merged), environment)
    }

    /**
     * [over] laid on [base]. Two objects merge key by key, so a layer names only what it changes;
     * anything else, arrays included, is replaced whole. An array is replaced rather than appended to,
     * because a list in B.3 is a complete statement (the tracking parameters, the review days), and
     * appending would leave no way to remove an entry.
     */
    fun merge(base: JsonElement, over: JsonElement): JsonElement {
        if (base !is JsonObject || over !is JsonObject) return over
        val out = LinkedHashMap<String, JsonElement>(base)
        for ((key, value) in over) out[key] = out[key]?.let { merge(it, value) } ?: value
        return JsonObject(out)
    }

    /** Drops every key beginning with `_`, at any depth: those are notes for whoever edits the file. */
    fun stripNotes(element: JsonElement): JsonElement = when (element) {
        is JsonObject -> JsonObject(
            element.filterKeys { !it.startsWith("_") }.mapValues { stripNotes(it.value) },
        )
        is JsonArray -> JsonArray(element.map { stripNotes(it) })
        else -> element
    }

    private fun validate(config: EffectiveConfig, environment: String): EffectiveConfig {
        if (config.environment != environment) {
            throw ConfigError(
                "The $environment profile says it is '${config.environment}'. " +
                    "Each profile has to name its own environment, or a copied file would run as the wrong one.",
            )
        }
        val tag = config.releaseTag
        if (!isWorldStateTag(tag)) {
            throw ConfigError(
                "The release tag '$tag' is not one of World State's. The engine only publishes to tags " +
                    "beginning 'world-state', so it can never write over an app's own release.",
            )
        }
        val known = Phase.entries.map { it.key }.toSet()
        val flags = config.at("flags")
        if (flags != null && flags !is JsonObject) throw ConfigError("flags must be an object of phase names.")
        val unknown = (flags as? JsonObject)?.keys.orEmpty() - known
        if (unknown.isNotEmpty()) {
            throw ConfigError(
                "Unknown phase flag ${unknown.sorted().joinToString(", ")}. The phases are: " +
                    known.joinToString(", ") + ". A misspelt flag would otherwise stay off without saying so.",
            )
        }
        // Read every flag now, so a flag that is not true or false fails here and not halfway through a run.
        check(config.flags.size == Phase.entries.size)
        // And the gate's definition, so a value the engine does not know is refused before anything runs.
        config.gateDefinition()
        config.storyPrompt()
        config.mergePrompt()
        JobLimits.check(config)
        TranslatedIngest.check(config)
        ModelClient.budgetFactor(config)
        ModelClient.budgetCeiling(config)
        StoryJob.timeout(config)
        StoryJob.perRun(config)
        GoldenGateJob.definitions(config)
        GoldenStoryJob.casesPerRun(config)
        GoldenStoryJob.tier(config)
        config.configVersion
        config.double("budget", "alert_usd_per_day")
        val stop = config.double("budget", "stop_usd_per_day")
        // O-11 was answered "Free", and DEV-05 meets it with OpenRouter's free models. A free model's ID
        // ends in ':free', and its paid twin has the same name without it, so while the stop is US$0 a
        // model without the suffix is refused here, before any run can call it. Raising the stop is the
        // owner's decision, which is why B.3's own defaults (paid models under a US$10 stop) stay valid.
        if (stop == 0.0) {
            val notFree = config.models().filterKeys { it != "provider" }.filterValues { !it.endsWith(":free") }
            if (notFree.isNotEmpty()) {
                throw ConfigError(
                    "The daily stop is US\$0 (O-11), so every model must be a free one, with an ID ending ':free'. " +
                        "Not free: " + notFree.entries.joinToString(", ") { "${it.key} = ${it.value}" } + ".",
                )
            }
        }
        return config
    }
}

/**
 * Which definition of "world-changing" the gate and the story writer use (`pipeline.gate_definition`):
 * - `"spec-1.0"`, or absent: specification 1.0's §9.5, as it stood before the owner amended it;
 * - `"u10"`: the owner's consequence definition (U-10, DEV-13);
 * - `"u11"`: that definition as the owner tightened it after reviewing its golden set (U-11, DEV-14). Something
 *   has to have happened, a national act has to change something, a new normal has to be observable, and a
 *   validated finding is a kind of its own;
 * - `"u12"`: U-11's definition with three rulings written in, each one the owner gave while reviewing the first
 *   golden set (U-12, DEV-18). It is a candidate: staging scores it, and no environment gates by it until the
 *   owner says so;
 * - `"u21"`: U-12's definition with the owner's ruling that an act or a figure of one state, province, county or
 *   city passes only when it matters beyond that place (U-21). A candidate in the same way;
 * - `"u21b"`: the same ruling kept to acts of a government, after `"u21"` was seen to turn down a plant in one
 *   place (DEV-26). A candidate in the same way.
 */
enum class GateDefinition(val key: String) {
    SPEC_1_0("spec-1.0"),
    U10("u10"),
    U11("u11"),
    U12("u12"),
    U21("u21"),
    U21B("u21b"),
    ;

    /** The owner's definitions give every world-changing verdict a [ConsequenceKind]; specification 1.0's gives none. */
    val namesKinds: Boolean get() = this != SPEC_1_0

    /**
     * From U-11 on, the prompt also asks of each rejection whether it was "not yet": the cluster would be
     * world-changing once the act it reports had happened. Such a cluster is read again as it grows, and its day's
     * pass rate counts clusters and not verdicts ([GateJob]).
     */
    val marksNotYet: Boolean get() = this == U11 || this == U12 || this == U21 || this == U21B
}

/**
 * The gate's definition in this configuration. Any value the engine does not know, of any type, is refused, so a
 * mistyped value can never quietly run the wrong definition. A mistyped key is caught by the test that reads both
 * real profiles (`GateTest`).
 */
fun EffectiveConfig.gateDefinition(): GateDefinition {
    val d = at("pipeline", "gate_definition") ?: return GateDefinition.SPEC_1_0
    val name = (d as? JsonPrimitive)?.takeIf { it.isString }?.content
    return GateDefinition.entries.firstOrNull { it.key == name } ?: throw ConfigError(
        "pipeline.gate_definition must be one of ${GateDefinition.entries.joinToString(", ") { "\"${it.key}\"" }}, not $d. " +
            "A value the engine does not know would otherwise run the wrong gate without saying so.",
    )
}

/**
 * `pipeline.story_prompt`: which story prompt goes with the owner's gate definitions, "v2" (also what an absent
 * value means), "v3" (U-14) or "v4" (§18.3's question on media of uncertain origin, ETH-09). Any other value is
 * refused, so a mistyped one can never quietly run another prompt.
 * Under specification 1.0's definition the story prompt is the first one, whatever this says.
 */
fun EffectiveConfig.storyPrompt(): String {
    val d = at("pipeline", "story_prompt") ?: return "v2"
    val name = (d as? JsonPrimitive)?.takeIf { it.isString }?.content
    // "v5" (DEV-36) is v4 with the passage on SOURCES in other languages: the only one under which the writer reads them.
    // "v6" (U-37, DEV-40) is v4 with the owner's four rulings.
    // "v7" (DEV-43) is v6 with the taxonomy as Chapter 10 wrote it: every role's test and example.
    // "v8" (DEV-44) is v7 with U-33 put as a question the writer answers before it chooses the role.
    // "v9" (DEV-45) is v8 with its question asked of the matter the event belongs to, not of the event alone.
    // "v10" (U-38, DEV-47) is v8 with the owner's ruling on the world system beside the four of U-37.
    // "v11" (DEV-53) is v10 with a passage on whose words a sentence may be given to.
    if (name == null || name !in setOf("v2", "v3", "v4", "v5", "v6", "v7", "v8", "v9", "v10", "v11")) {
        throw ConfigError("pipeline.story_prompt must be \"v2\" to \"v10\", not $d.")
    }
    return name
}

/**
 * `pipeline.merge_prompt`: which version of the merge judge's prompt is deployed, "v1" (also what an absent value
 * means), "v2" (U-12, U-13) or "v3" (U-20). Any other value is refused, so a mistyped one can never quietly run
 * another prompt.
 */
fun EffectiveConfig.mergePrompt(): String {
    val d = at("pipeline", "merge_prompt") ?: return "v1"
    val name = (d as? JsonPrimitive)?.takeIf { it.isString }?.content
    if (name != "v1" && name != "v2" && name != "v3" && name != "v4") throw ConfigError("pipeline.merge_prompt must be \"v1\", \"v2\", \"v3\" or \"v4\", not $d.")
    return name
}

/** The model names, as the provider knows them (DEV-04, DEV-05). */
fun EffectiveConfig.models(): Map<String, String> = linkedMapOf(
    "provider" to (at("models", "provider")?.jsonPrimitive?.content ?: "anthropic"),
    "fast" to string("models", "fast"),
    "main" to string("models", "main"),
    "strongest" to string("models", "strongest"),
    "escalation" to string("models", "escalation"),
)
