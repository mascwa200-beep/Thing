package dev.mascwa.worldstate.engine

/**
 * One step of the schema (ARC-18: versioned and reversible). [down] undoes exactly what [up] did, so a
 * test can walk the schema to the top, back to nothing, and up again, comparing what SQLite holds.
 */
class Migration(val version: Int, val name: String, val up: List<String>, val down: List<String>)

class MigrationError(message: String) : Exception(message)

/**
 * The schema, Chapter 13.2 translated for SQLite (DEV-03), one phase at a time.
 *
 * The translation, in one place:
 * - `uuid` is TEXT. Article IDs are name-based (`UUID.nameUUIDFromBytes` of the canonical URL), so
 *   ingesting the same article twice yields the same row (ARC-05).
 * - `timestamptz` is TEXT in UTC, written by [Utc.format] (ARC-17).
 * - An `ENUM` is TEXT with a CHECK listing exactly the spec's values (DAT-02).
 * - `jsonb` and `text[]` are TEXT holding JSON. `vector(384)` is a BLOB of 384 half-precision floats.
 * - `boolean` is INTEGER 0 or 1, checked.
 *
 * The version lives in SQLite's own `user_version`, which is written inside each step's transaction,
 * so a step either lands with its number or does not land at all.
 */
object Migrations {

    /** Phase 1: the news half of 13.2 that ingestion and clustering need, and the engine's bookkeeping. */
    private val V1 = Migration(
        version = 1,
        name = "ingestion",
        up = listOf(
            """
            CREATE TABLE source_article (
              id               TEXT PRIMARY KEY,
              canonical_url    TEXT NOT NULL UNIQUE,
              url              TEXT NOT NULL,
              outlet_domain    TEXT NOT NULL,
              outlet_name      TEXT,
              title            TEXT NOT NULL,
              lead             TEXT,
              language         TEXT,
              country          TEXT CHECK (country IS NULL OR length(country) = 2),
              published_at     TEXT,
              fetched_at       TEXT NOT NULL,
              source_api       TEXT NOT NULL,
              license          TEXT NOT NULL CHECK (license IN
                                 ('DISPLAY_LINK_ONLY','TEXT_PROCESSING_ALLOWED','IMAGE_DISPLAY_ALLOWED')),
              tier             TEXT NOT NULL DEFAULT 'TIER_3' CHECK (tier IN
                                 ('PRIMARY','TIER_1','TIER_2','TIER_3')),
              simhash          INTEGER,
              embedding        BLOB,
              is_opinion       INTEGER NOT NULL DEFAULT 0 CHECK (is_opinion IN (0,1)),
              wire_attribution TEXT,
              text_ref         TEXT,
              text_expires_at  TEXT
            )
            """,
            "CREATE INDEX source_article_published ON source_article (published_at)",
            // DEV-06: an event cluster is what 9.3 groups before the gate. It becomes a story in Phase 2,
            // and `story_id` is where that link will go; Chapter 13.2 has no table for it because there
            // a story row exists from the start, which needs the writer's output.
            """
            CREATE TABLE event_cluster (
              id            TEXT PRIMARY KEY,
              first_seen_at TEXT NOT NULL,
              last_seen_at  TEXT NOT NULL,
              created_at    TEXT NOT NULL,
              updated_at    TEXT NOT NULL,
              version       INTEGER NOT NULL DEFAULT 1 CHECK (version >= 1),
              story_id      TEXT
            )
            """,
            "CREATE INDEX event_cluster_last_seen ON event_cluster (last_seen_at)",
            // One row per clustered article. An article belongs to at most one cluster (UNIQUE), which is
            // what makes re-running the cluster job harmless (ARC-05).
            """
            CREATE TABLE cluster_member (
              cluster_id        TEXT NOT NULL REFERENCES event_cluster(id) ON DELETE CASCADE,
              source_article_id TEXT NOT NULL UNIQUE REFERENCES source_article(id) ON DELETE CASCADE,
              copy_of           TEXT REFERENCES source_article(id) ON DELETE SET NULL,
              is_independent    INTEGER NOT NULL CHECK (is_independent IN (0,1)),
              similarity        REAL,
              rule              TEXT NOT NULL CHECK (rule IN ('SEED','COPY','SIMILAR','GRAY_BAND')),
              joined_at         TEXT NOT NULL,
              PRIMARY KEY (cluster_id, source_article_id)
            )
            """,
            """
            CREATE TABLE job_run (
              id          TEXT PRIMARY KEY,
              job         TEXT NOT NULL,
              started_at  TEXT NOT NULL,
              finished_at TEXT,
              status      TEXT NOT NULL CHECK (status IN ('RUNNING','OK','FAILED','SKIPPED')),
              counts      TEXT,
              cost_usd    REAL,
              error       TEXT,
              run_ref     TEXT
            )
            """,
            "CREATE INDEX job_run_job_started ON job_run (job, started_at)",
            // DAT-17: configuration with who changed it and when.
            """
            CREATE TABLE config (
              key        TEXT PRIMARY KEY,
              value      TEXT NOT NULL,
              updated_at TEXT NOT NULL,
              updated_by TEXT NOT NULL
            )
            """,
            // How far back each source's queries have been read, so an hourly run reads what arrived since
            // the last one and a missed run is caught up (DEV-03). Engine state, not configuration.
            """
            CREATE TABLE ingest_cursor (
              source        TEXT NOT NULL,
              query_key     TEXT NOT NULL,
              covered_until TEXT NOT NULL,
              updated_at    TEXT NOT NULL,
              PRIMARY KEY (source, query_key)
            )
            """,
        ),
        down = listOf(
            "DROP TABLE ingest_cursor",
            "DROP TABLE config",
            "DROP INDEX job_run_job_started",
            "DROP TABLE job_run",
            "DROP TABLE cluster_member",
            "DROP INDEX event_cluster_last_seen",
            "DROP TABLE event_cluster",
            "DROP INDEX source_article_published",
            "DROP TABLE source_article",
        ),
    )

    /** GDELT's tone score for each article, which §9.2 stores and GDELT's files carry (DEV-07). */
    private val V2 = Migration(
        version = 2,
        name = "tone",
        up = listOf("ALTER TABLE source_article ADD COLUMN tone REAL"),
        down = listOf("ALTER TABLE source_article DROP COLUMN tone"),
    )

    /**
     * Every model request (Phase 2): which prompt asked which model, what came back, the tokens and the
     * cost, which is US$0 for the free models. [ModelClient] counts today's rows against the day's ceiling.
     */
    private val V3 = Migration(
        version = 3,
        name = "model_call",
        up = listOf(
            """
            CREATE TABLE model_call (
              id                INTEGER PRIMARY KEY,
              at                TEXT NOT NULL,
              job               TEXT NOT NULL,
              prompt            TEXT NOT NULL,
              model             TEXT NOT NULL,
              http_status       INTEGER,
              outcome           TEXT NOT NULL CHECK (outcome IN ('ANSWERED','EMPTY','BUSY','REFUSED','ERROR','NO_ANSWER')),
              valid             INTEGER CHECK (valid IN (0, 1)),
              prompt_tokens     INTEGER,
              completion_tokens INTEGER,
              cost_usd          REAL NOT NULL DEFAULT 0 CHECK (cost_usd >= 0),
              note              TEXT
            )
            """,
            "CREATE INDEX model_call_at ON model_call(at)",
        ),
        down = listOf("DROP INDEX model_call_at", "DROP TABLE model_call"),
    )

    /**
     * The gate's verdicts (§9.5, §14.3), one row per verdict so a re-gate keeps the first. `members` is the
     * cluster's size when it was judged, which is how a failed cluster that has doubled is found again.
     */
    private val V4 = Migration(
        version = 4,
        name = "gate_verdict",
        up = listOf(
            """
            CREATE TABLE gate_verdict (
              id          INTEGER PRIMARY KEY,
              cluster_id  TEXT NOT NULL,
              at          TEXT NOT NULL,
              members     INTEGER NOT NULL CHECK (members >= 1),
              passed      INTEGER NOT NULL CHECK (passed IN (0, 1)),
              confidence  TEXT NOT NULL CHECK (confidence IN ('LOW','MEDIUM','HIGH')),
              reason      TEXT NOT NULL,
              system      TEXT NOT NULL,
              tectonic    INTEGER NOT NULL CHECK (tectonic IN (0, 1)),
              opinion     INTEGER NOT NULL CHECK (opinion IN (0, 1)),
              prompt      TEXT NOT NULL,
              model       TEXT NOT NULL
            )
            """,
            "CREATE INDEX gate_verdict_cluster ON gate_verdict (cluster_id, at)",
            "CREATE INDEX gate_verdict_at ON gate_verdict (at)",
        ),
        down = listOf("DROP INDEX gate_verdict_at", "DROP INDEX gate_verdict_cluster", "DROP TABLE gate_verdict"),
    )

    /**
     * What fetch and ground (§9.6) read: the outcome, the word count and a hash, and nothing that could hold
     * the text. F-02: full text is read and dropped, and the state file is a public release asset, so this
     * table has no column for it at all.
     */
    private val V5 = Migration(
        version = 5,
        name = "source_fetch",
        up = listOf(
            """
            CREATE TABLE source_fetch (
              article_id  TEXT NOT NULL,
              fetched_at  TEXT NOT NULL,
              outcome     TEXT NOT NULL CHECK (outcome IN ('TEXT','ROBOTS_DISALLOW','HTTP_ERROR','NO_ANSWER','NOT_HTML','NO_TEXT')),
              words       INTEGER NOT NULL DEFAULT 0 CHECK (words >= 0),
              sha256      TEXT CHECK (sha256 IS NULL OR length(sha256) = 64),
              PRIMARY KEY (article_id, fetched_at)
            )
            """,
        ),
        down = listOf("DROP TABLE source_fetch"),
    )

    /** Every step, in order. A new step goes at the end with the next number; a shipped step never changes. */
    val ALL: List<Migration> = listOf(V1, V2, V3, V4, V5)

    val LATEST: Int get() = ALL.last().version

    init {
        ALL.forEachIndexed { i, m -> check(m.version == i + 1) { "migration ${m.name} is out of order" } }
    }

    fun version(store: Store): Int = store.long("PRAGMA user_version").toInt()

    /**
     * Moves the schema to [target], one step per transaction, and returns what it did.
     *
     * ⚠️ A database newer than this engine is refused rather than touched: an older engine stepping it
     * down would drop what the newer one wrote, and an older engine running over it would write rows
     * that do not fit the newer shape.
     */
    fun migrate(store: Store, target: Int = LATEST): List<String> {
        val current = version(store)
        if (current > LATEST) {
            throw MigrationError(
                "The state file is at schema version $current, but this engine only knows up to $LATEST. " +
                    "It was written by a newer engine; refusing to touch it.",
            )
        }
        if (target !in 0..LATEST) throw MigrationError("There is no schema version $target (0 to $LATEST).")
        val done = ArrayList<String>()
        if (target > current) {
            for (m in ALL.filter { it.version in (current + 1)..target }) {
                store.transaction {
                    store.script(m.up)
                    store.script(listOf("PRAGMA user_version = ${m.version}"))
                }
                done += "up ${m.version} ${m.name}"
            }
        } else {
            for (m in ALL.filter { it.version in (target + 1)..current }.reversed()) {
                store.transaction {
                    store.script(m.down)
                    store.script(listOf("PRAGMA user_version = ${m.version - 1}"))
                }
                done += "down ${m.version} ${m.name}"
            }
        }
        return done
    }
}
