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

    /**
     * Stories, storylines and the owner's review queue (§13.2, the subset Phase 2 writes). Lists are JSON
     * text; `model` and `prompt` record what wrote each story (DAT-03). A held draft is a `review_task`, not a
     * story, so nothing unverified can be published from this table.
     */
    private val V6 = Migration(
        version = 6,
        name = "stories",
        up = listOf(
            """
            CREATE TABLE storyline (
              id          TEXT PRIMARY KEY,
              slug        TEXT NOT NULL UNIQUE,
              title       TEXT NOT NULL,
              definition  TEXT NOT NULL,
              status      TEXT NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','QUIET')),
              created_at  TEXT NOT NULL
            )
            """,
            """
            CREATE TABLE story (
              id                  TEXT PRIMARY KEY,
              cluster_id          TEXT NOT NULL UNIQUE,
              storyline_id        TEXT,
              status              TEXT NOT NULL CHECK (status IN ('LIVE','CORRECTED','RETRACTED')),
              headline            TEXT NOT NULL,
              deck                TEXT NOT NULL,
              summary             TEXT NOT NULL,
              cover_line          TEXT,
              broadcast_script    TEXT NOT NULL,
              crawl               TEXT NOT NULL,
              world_line          TEXT NOT NULL,
              key_figures         TEXT NOT NULL DEFAULT '[]',
              quote               TEXT,
              primary_role        TEXT NOT NULL,
              secondary_role      TEXT,
              role_status         TEXT NOT NULL DEFAULT 'PROVISIONAL',
              follows_from_id     TEXT,
              primary_system      TEXT NOT NULL,
              secondary_systems   TEXT NOT NULL DEFAULT '[]',
              breadth             INTEGER NOT NULL CHECK (breadth BETWEEN 0 AND 3),
              depth               INTEGER NOT NULL CHECK (depth BETWEEN 0 AND 3),
              durability          INTEGER NOT NULL CHECK (durability BETWEEN 0 AND 3),
              magnitude           TEXT NOT NULL CHECK (magnitude IN ('RIPPLE','WAVE','TECTONIC')),
              velocity            TEXT NOT NULL CHECK (velocity IN ('NOW','MONTHS','YEARS','DECADES')),
              places              TEXT NOT NULL DEFAULT '[]',
              sectors             TEXT NOT NULL DEFAULT '[]',
              sensitive_flags     TEXT NOT NULL DEFAULT '[]',
              limited_source_text INTEGER NOT NULL DEFAULT 0 CHECK (limited_source_text IN (0,1)),
              unconfirmed         INTEGER NOT NULL DEFAULT 0 CHECK (unconfirmed IN (0,1)),
              first_reported_at   TEXT NOT NULL,
              published_at        TEXT,
              updated_at          TEXT NOT NULL,
              version             INTEGER NOT NULL DEFAULT 1,
              base_score          REAL,
              model               TEXT NOT NULL,
              prompt              TEXT NOT NULL
            )
            """,
            "CREATE INDEX story_first_reported ON story (first_reported_at)",
            """
            CREATE TABLE story_source (
              story_id          TEXT NOT NULL,
              source_article_id TEXT NOT NULL,
              is_independent    INTEGER NOT NULL CHECK (is_independent IN (0,1)),
              PRIMARY KEY (story_id, source_article_id)
            )
            """,
            "CREATE TABLE player (id TEXT PRIMARY KEY, name TEXT NOT NULL, kind TEXT NOT NULL)",
            "CREATE TABLE story_player (story_id TEXT NOT NULL, player_id TEXT NOT NULL, role_in_story TEXT NOT NULL, PRIMARY KEY (story_id, player_id))",
            "CREATE TABLE story_group (story_id TEXT NOT NULL, group_slug TEXT NOT NULL, effect_summary TEXT NOT NULL, source_index INTEGER, PRIMARY KEY (story_id, group_slug))",
            """
            CREATE TABLE review_task (
              id          INTEGER PRIMARY KEY,
              kind        TEXT NOT NULL CHECK (kind IN ('HOLD','CORROBORATION')),
              cluster_id  TEXT NOT NULL,
              members     INTEGER NOT NULL,
              created_at  TEXT NOT NULL,
              reason      TEXT NOT NULL,
              draft       TEXT,
              status      TEXT NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN','RESOLVED'))
            )
            """,
            "CREATE INDEX review_task_cluster ON review_task (cluster_id, status)",
        ),
        down = listOf(
            "DROP INDEX review_task_cluster", "DROP TABLE review_task", "DROP TABLE story_group", "DROP TABLE story_player",
            "DROP TABLE player", "DROP TABLE story_source", "DROP INDEX story_first_reported", "DROP TABLE story", "DROP TABLE storyline",
        ),
    )

    /**
     * Phase 2 · P2.6: golden-set runs (§21.2, TST-03). A run is one prompt version and one configured model on
     * one set's inputs; its answers are kept per case, so a corrected reference is rescored without a request.
     */
    private val V7 = Migration(
        version = 7,
        name = "golden_runs",
        up = listOf(
            """
            CREATE TABLE golden_run (
              id          INTEGER PRIMARY KEY,
              set_name    TEXT NOT NULL,
              inputs      TEXT NOT NULL,
              prompt      TEXT NOT NULL,
              model       TEXT NOT NULL,
              started_at  TEXT NOT NULL,
              UNIQUE (set_name, inputs, prompt, model)
            )
            """,
            """
            CREATE TABLE golden_prediction (
              run_id   INTEGER NOT NULL REFERENCES golden_run(id),
              case_id  TEXT NOT NULL,
              passed   INTEGER NOT NULL,
              model    TEXT NOT NULL,
              at       TEXT NOT NULL,
              PRIMARY KEY (run_id, case_id)
            )
            """,
        ),
        down = listOf("DROP TABLE golden_prediction", "DROP TABLE golden_run"),
    )

    /**
     * U-10 (DEV-13): the consequence kind of each world-changing verdict under the owner's definition, and what
     * each golden answer said beyond pass or fail: its kind, when it named one, and its reason, which is what a
     * reviewer reads to see why a prompt erred. Side tables rather than new columns: SQLite's DROP COLUMN does not
     * give back the table's exact CREATE text, and ARC-18 asks every step's down to restore the schema exactly.
     */
    private val V8 = Migration(
        version = 8,
        name = "gate_kind",
        up = listOf(
            """
            CREATE TABLE gate_kind (
              verdict_id  INTEGER PRIMARY KEY REFERENCES gate_verdict(id),
              kind        TEXT NOT NULL
            )
            """,
            """
            CREATE TABLE golden_detail (
              run_id   INTEGER NOT NULL REFERENCES golden_run(id),
              case_id  TEXT NOT NULL,
              kind     TEXT,
              reason   TEXT NOT NULL,
              PRIMARY KEY (run_id, case_id)
            )
            """,
        ),
        down = listOf("DROP TABLE golden_detail", "DROP TABLE gate_kind"),
    )

    /**
     * U-11 (DEV-14): which rejections were "nothing has happened yet". The owner keeps those clusters as possible
     * evidence for a forecast node, and the gate reads such a cluster again as it grows. One row marks a verdict, or
     * a golden answer, that said so; no row means it did not, or that its prompt never asked. Side tables, for V8's
     * reason.
     */
    private val V9 = Migration(
        version = 9,
        name = "gate_not_yet",
        up = listOf(
            """
            CREATE TABLE gate_not_yet (
              verdict_id  INTEGER PRIMARY KEY REFERENCES gate_verdict(id)
            )
            """,
            """
            CREATE TABLE golden_not_yet (
              run_id   INTEGER NOT NULL REFERENCES golden_run(id),
              case_id  TEXT NOT NULL,
              PRIMARY KEY (run_id, case_id)
            )
            """,
        ),
        down = listOf("DROP TABLE golden_not_yet", "DROP TABLE gate_not_yet"),
    )

    /**
     * U-11 point 6 (DEV-15): one event, one cluster.
     * - `cluster_pair`: two clusters that may be one event, waiting to be asked about, or kept because the answer
     *   was "different". The smaller id is always `a_id`, so a pair has one row whichever cluster proposed it. A
     *   pair answered "same" has no row: its clusters are one, and the merge log holds the answer.
     * - `cluster_search`: the version at which a cluster was last searched for such pairs, how many times it has
     *   since heard "different", and whether it may ask once more.
     * - `cluster_merge`: the log of every merge, with the answer that made it, and what is left of the absorbed
     *   cluster. The gate reads a cluster again when it has a row here newer than its last verdict.
     * - `cluster_merge_member`: every article a merge moved, or whose independence it counted differently, with
     *   what it was before. A merge cannot be taken apart from a count, so the articles are kept by name.
     */
    private val V10 = Migration(
        version = 10,
        name = "cluster_merge",
        up = listOf(
            """
            CREATE TABLE cluster_pair (
              id          INTEGER PRIMARY KEY,
              a_id        TEXT NOT NULL,
              b_id        TEXT NOT NULL,
              proposer    TEXT NOT NULL,
              similarity  REAL NOT NULL,
              a_article   TEXT NOT NULL,
              b_article   TEXT NOT NULL,
              found_at    TEXT NOT NULL,
              state       TEXT NOT NULL DEFAULT 'PENDING' CHECK (state IN ('PENDING','DIFFERENT')),
              judged_at   TEXT,
              prompt      TEXT,
              model       TEXT,
              reason      TEXT,
              UNIQUE (a_id, b_id),
              CHECK (a_id < b_id)
            )
            """,
            "CREATE INDEX cluster_pair_state ON cluster_pair (state, similarity)",
            """
            CREATE TABLE cluster_search (
              cluster_id  TEXT PRIMARY KEY REFERENCES event_cluster(id) ON DELETE CASCADE,
              version     INTEGER NOT NULL,
              tries       INTEGER NOT NULL DEFAULT 0,
              retry       INTEGER NOT NULL DEFAULT 0 CHECK (retry IN (0,1))
            )
            """,
            """
            CREATE TABLE cluster_merge (
              id                      INTEGER PRIMARY KEY,
              absorbed_id             TEXT NOT NULL,
              survivor_id             TEXT NOT NULL,
              at                      TEXT NOT NULL,
              similarity              REAL NOT NULL,
              members                 INTEGER NOT NULL,
              absorbed_first_seen_at  TEXT NOT NULL,
              absorbed_last_seen_at   TEXT NOT NULL,
              prompt                  TEXT NOT NULL,
              model                   TEXT NOT NULL,
              reason                  TEXT NOT NULL
            )
            """,
            "CREATE INDEX cluster_merge_survivor ON cluster_merge (survivor_id, at)",
            """
            CREATE TABLE cluster_merge_member (
              merge_id           INTEGER NOT NULL REFERENCES cluster_merge(id) ON DELETE CASCADE,
              source_article_id  TEXT NOT NULL,
              moved              INTEGER NOT NULL CHECK (moved IN (0,1)),
              was_independent    INTEGER NOT NULL CHECK (was_independent IN (0,1)),
              PRIMARY KEY (merge_id, source_article_id)
            )
            """,
        ),
        down = listOf(
            "DROP TABLE cluster_merge_member", "DROP INDEX cluster_merge_survivor", "DROP TABLE cluster_merge",
            "DROP TABLE cluster_search", "DROP INDEX cluster_pair_state", "DROP TABLE cluster_pair",
        ),
    )

    /**
     * §9.3 step 4, PIP-07 (U-13, DEV-19): a story is re-written when the act it was waiting for is reported, and
     * a draft that fails for form alone is tried again. Side tables, for V8's reason.
     * - `story_act`: the cluster whose pass a story's text rests on, when a gate that requires the act gave that
     *   pass (gate v3 and later). A story with no row was written before such a gate read it. It is due for a
     *   re-write once a cluster with such a pass is attached to it. The step fills it for the stories that exist.
     * - `story_revision`: what a re-write replaced, text and sources, so that nothing is lost (HND-12) and a
     *   re-write can be read back. One row per replaced version.
     * - `tag_event`: DAT-05, shaped as the specification's table. Every tag a re-write changes writes a row.
     * - `story_try`: a re-write that was refused, how often, and how many reports of the act the story had
     *   then. It is tried a bounded number of times, and again when more reports arrive.
     * - `review_form`: marks a held draft whose only faults were of form (a length, a count). Such a hold is
     *   tried again at later runs; any other hold waits for its cluster to grow, as before.
     */
    private val V11 = Migration(
        version = 11,
        name = "story_rewrite",
        up = listOf(
            """
            CREATE TABLE story_act (
              story_id    TEXT PRIMARY KEY REFERENCES story(id),
              cluster_id  TEXT NOT NULL,
              at          TEXT NOT NULL
            )
            """,
            """
            INSERT INTO story_act (story_id, cluster_id, at)
            SELECT s.id, s.cluster_id, COALESCE(s.published_at, s.updated_at) FROM story s
            WHERE EXISTS (SELECT 1 FROM gate_verdict g WHERE g.cluster_id = s.cluster_id AND g.passed = 1
                          AND g.prompt IN ('prompt.gate.v3', 'prompt.gate.v4'))
            """,
            """
            CREATE TABLE story_revision (
              story_id     TEXT NOT NULL REFERENCES story(id),
              version      INTEGER NOT NULL,
              replaced_at  TEXT NOT NULL,
              reason       TEXT NOT NULL,
              story        TEXT NOT NULL,
              sources      TEXT NOT NULL,
              PRIMARY KEY (story_id, version)
            )
            """,
            """
            CREATE TABLE tag_event (
              id          INTEGER PRIMARY KEY,
              story_id    TEXT NOT NULL REFERENCES story(id),
              field       TEXT NOT NULL,
              old_value   TEXT,
              new_value   TEXT NOT NULL,
              reason      TEXT NOT NULL,
              evidence    TEXT NOT NULL DEFAULT '[]',
              actor       TEXT NOT NULL CHECK (actor IN ('ENGINE','OWNER')),
              created_at  TEXT NOT NULL
            )
            """,
            "CREATE INDEX tag_event_story ON tag_event (story_id, created_at)",
            """
            CREATE TABLE story_try (
              story_id  TEXT PRIMARY KEY REFERENCES story(id),
              tries     INTEGER NOT NULL,
              reports   INTEGER NOT NULL,
              at        TEXT NOT NULL,
              reason    TEXT NOT NULL
            )
            """,
            "CREATE TABLE review_form (task_id INTEGER PRIMARY KEY REFERENCES review_task(id))",
        ),
        down = listOf(
            "DROP TABLE review_form", "DROP TABLE story_try", "DROP INDEX tag_event_story", "DROP TABLE tag_event",
            "DROP TABLE story_revision", "DROP TABLE story_act",
        ),
    )

    /**
     * U-13 (DEV-20): the reports of a lead-up, article by article. When the gate calls a cluster "not yet", every
     * article the cluster holds then reported only that something was coming, and a story is built from the others
     * ([StoryJob.actOnly]). The mark belongs to the article, so it goes wherever a merge takes the article. The one
     * time per cluster it replaces ([gate_not_yet] and the verdict's time) was lost when the cluster was merged
     * away, and could not say which of a merged cluster's articles reported the act.
     *
     * The step fills it from the marks that exist: each article that was in a cluster when the gate called it
     * "not yet". An article that a merge brought in after that verdict was not there to be read, and is left out.
     * `source` says who called it a lead-up: the gate, or (with the second merge prompt) the merge judge.
     */
    private val V12 = Migration(
        version = 12,
        name = "lead_up_report",
        up = listOf(
            """
            CREATE TABLE lead_up_report (
              source_article_id TEXT PRIMARY KEY REFERENCES source_article(id) ON DELETE CASCADE,
              marked_at         TEXT NOT NULL,
              source            TEXT NOT NULL CHECK (source IN ('GATE','JUDGE'))
            )
            """,
            """
            INSERT INTO lead_up_report (source_article_id, marked_at, source)
            SELECT m.source_article_id, MIN(g.at), 'GATE'
            FROM gate_verdict g JOIN gate_not_yet n ON n.verdict_id = g.id
                 JOIN cluster_member m ON m.cluster_id = g.cluster_id AND m.joined_at <= g.at
            WHERE NOT EXISTS (SELECT 1 FROM cluster_merge_member mm JOIN cluster_merge x ON x.id = mm.merge_id
                              WHERE mm.source_article_id = m.source_article_id AND mm.moved = 1
                                AND x.survivor_id = g.cluster_id AND x.at > g.at)
            GROUP BY m.source_article_id
            """,
        ),
        down = listOf("DROP TABLE lead_up_report"),
    )

    /**
     * V13: two stories of one event become one (U-23, DEV-28).
     *
     * `story_fold` is one row for each story that was folded into another on the judge's word. The folded story's
     * own row, text and sources are left exactly as they were, so nothing of it is lost and a fold can be taken
     * apart; it is the row here that takes it out of every reader's sight ([StoryFold.standing]). A status would
     * have been a change to the `story` table, which no step makes (ARC-18), and `RETRACTED` is §7.5's word for an
     * error that stays visible, which a second telling of one event is not.
     *
     * `moved` is what the fold changed elsewhere, as JSON: the clusters it gave the surviving story, the sources it
     * added to it and the stories it pointed from the folded one to the survivor. `story_apart` is each pair the
     * judge called two events, so that the question is not put again. `headlines` and `sources` are how close the
     * two stood, by their own headlines and by the articles they rest on.
     */
    private val V13 = Migration(
        version = 13,
        name = "story_fold",
        up = listOf(
            """
            CREATE TABLE story_fold (
              folded_id TEXT PRIMARY KEY REFERENCES story(id) ON DELETE CASCADE,
              into_id   TEXT NOT NULL REFERENCES story(id) ON DELETE CASCADE,
              at        TEXT NOT NULL,
              headlines REAL NOT NULL,
              sources   REAL,
              prompt    TEXT NOT NULL,
              model     TEXT NOT NULL,
              reason    TEXT NOT NULL,
              moved     TEXT NOT NULL,
              CHECK (folded_id <> into_id)
            )
            """,
            "CREATE INDEX story_fold_into ON story_fold (into_id)",
            """
            CREATE TABLE story_apart (
              a_id      TEXT NOT NULL REFERENCES story(id) ON DELETE CASCADE,
              b_id      TEXT NOT NULL REFERENCES story(id) ON DELETE CASCADE,
              at        TEXT NOT NULL,
              headlines REAL NOT NULL,
              sources   REAL,
              prompt    TEXT NOT NULL,
              model     TEXT NOT NULL,
              reason    TEXT NOT NULL,
              PRIMARY KEY (a_id, b_id),
              CHECK (a_id < b_id)
            )
            """,
        ),
        down = listOf("DROP TABLE story_apart", "DROP TABLE story_fold"),
    )

    /**
     * V14: a join that was taken apart (DEV-29).
     *
     * A cluster joins a story on the attach judge's word or at the clusterer's own similarity, and its articles
     * become the story's sources. When that was wrong, `pipeline.story_unjoin` names the cluster and the story job
     * takes it out again ([StoryAttach.unjoin]). One row here for each such pair: it keeps the cluster from being
     * offered that story again, and `sources` holds, as JSON, the articles the join had made the story's sources
     * and the un-join took away.
     */
    private val V14 = Migration(
        version = 14,
        name = "story_join_apart",
        up = listOf(
            """
            CREATE TABLE story_join_apart (
              cluster_id TEXT NOT NULL REFERENCES event_cluster(id) ON DELETE CASCADE,
              story_id   TEXT NOT NULL REFERENCES story(id) ON DELETE CASCADE,
              at         TEXT NOT NULL,
              sources    TEXT NOT NULL,
              PRIMARY KEY (cluster_id, story_id)
            )
            """,
        ),
        down = listOf("DROP TABLE story_join_apart"),
    )

    /**
     * V15: a headline put into English (U-28; EC-29, O-04).
     *
     * An article found in GDELT's translated feed is stored with its English headline, which is what every later
     * step reads. This side table keeps what that headline was made from: the article's own headline, its
     * language as GDELT codes it, the names GDELT read in it, and which model and prompt made the English. A row
     * here is also how every step knows an article's headline is a translation and not the outlet's own words.
     * A side table, as every change since V11 is: dropping it restores the schema exactly.
     */
    private val V15 = Migration(
        version = 15,
        name = "article_translation",
        up = listOf(
            """
            CREATE TABLE article_translation (
              source_article_id TEXT PRIMARY KEY REFERENCES source_article(id) ON DELETE CASCADE,
              language          TEXT NOT NULL,
              original_title    TEXT NOT NULL,
              english_names     TEXT NOT NULL,
              model             TEXT NOT NULL,
              prompt            TEXT NOT NULL,
              translated_at     TEXT NOT NULL
            )
            """,
        ),
        down = listOf("DROP TABLE article_translation"),
    )

    /**
     * V16: a question the merge judge could not answer (DEV-37).
     *
     * The merge job asks about several pairs in one request. When the judge runs out of room on a request, nothing
     * says which of its pairs it could not settle, and the same batch stood first in the queue at every run. This
     * side table keeps, for a waiting pair, how many requests that held it came back with no usable answer, and
     * under which prompt. After one the pair is asked alone; after two it is not asked again under that prompt.
     * The row goes with its pair.
     */
    private val V16 = Migration(
        version = 16,
        name = "cluster_pair_try",
        up = listOf(
            """
            CREATE TABLE cluster_pair_try (
              pair_id INTEGER PRIMARY KEY REFERENCES cluster_pair(id) ON DELETE CASCADE,
              tries   INTEGER NOT NULL,
              prompt  TEXT NOT NULL,
              last_at TEXT NOT NULL
            )
            """,
        ),
        down = listOf("DROP TABLE cluster_pair_try"),
    )

    /**
     * §21.2's story sets, asked again (DEV-39, TST-03): what one story prompt and one model classed each case of
     * the story set as, when it was put to them again. The gate's set keeps a yes or a no for each case
     * (`golden_prediction`); a story case's answer is a role, a system and three levels, so it has a table of its
     * own. `tries` counts the askings that were answered with no classes to read: after three the case is left.
     * `usable` says whether the whole draft passed every check after the one retry, and `faults` why it did not.
     */
    private val V17 = Migration(
        version = 17,
        name = "golden_story_answer",
        up = listOf(
            """
            CREATE TABLE golden_story_answer (
              run_id     INTEGER NOT NULL REFERENCES golden_run(id),
              case_id    TEXT NOT NULL,
              tries      INTEGER NOT NULL,
              role       TEXT,
              system     TEXT,
              breadth    INTEGER,
              depth      INTEGER,
              durability INTEGER,
              usable     INTEGER NOT NULL,
              faults     TEXT,
              model      TEXT NOT NULL,
              at         TEXT NOT NULL,
              PRIMARY KEY (run_id, case_id)
            )
            """,
        ),
        down = listOf("DROP TABLE golden_story_answer"),
    )

    /**
     * A candidate check that refuses nothing (U-43, DEV-52): what the judge of who said what found in a standing
     * story. One row for each story and version of the judge's prompt: how many sentences were put to it, how many
     * it would not give to their speaker (`put_up`; NULL where there was no usable answer, and `note` says why) and,
     * for each of those, the sentence, whose the judge says it is and the source's words it read (`findings`, a
     * JSON list). Nothing reads this table but the measurement.
     */
    private val V18 = Migration(
        version = 18,
        name = "story_screen",
        up = listOf(
            """
            CREATE TABLE story_screen (
              story_id  TEXT NOT NULL REFERENCES story(id),
              judge     TEXT NOT NULL,
              at        TEXT NOT NULL,
              model     TEXT,
              sentences INTEGER NOT NULL,
              put_up    INTEGER,
              findings  TEXT NOT NULL DEFAULT '[]',
              note      TEXT,
              PRIMARY KEY (story_id, judge)
            )
            """,
        ),
        down = listOf("DROP TABLE story_screen"),
    )

    /**
     * DEV-55: what the gate said of one report read by itself ([ReportsAlone]). Before a story is written, each
     * report it would be written from is put to the gate as a cluster of one. A report the gate calls "not yet"
     * is recorded in `lead_up_report` as well; this row is what says a report need not be read again. It is the
     * article's own, like that mark, so a merge cannot lose it. `cluster_id` is where the report stood when it
     * was read, kept for the reader of the record.
     */
    private val V19 = Migration(
        version = 19,
        name = "report_reading",
        up = listOf(
            """
            CREATE TABLE report_reading (
              source_article_id TEXT PRIMARY KEY REFERENCES source_article(id) ON DELETE CASCADE,
              cluster_id        TEXT NOT NULL,
              read_at           TEXT NOT NULL,
              passed            INTEGER NOT NULL CHECK (passed IN (0, 1)),
              not_yet           INTEGER NOT NULL CHECK (not_yet IN (0, 1)),
              reason            TEXT NOT NULL,
              prompt            TEXT NOT NULL,
              model             TEXT NOT NULL
            )
            """,
        ),
        down = listOf("DROP TABLE report_reading"),
    )

    /**
     * V20 (U-49, DEV-56): what became of a new story when it was put to the judge of who said what before it was
     * published. One row for each time a story's text was read so: CLEAN where the judge gave every sentence to
     * its speaker, REPAIRED where sentences were written again and took the old ones' place, KEPT where the story
     * stayed as the writer left it though the judge put sentences up, UNREAD where its sources could not be read
     * as the writer read them. `detail` holds each sentence the writer's model was asked to write again: the old
     * words, the new, and why the new were or were not taken.
     */
    private val V20 = Migration(
        version = 20,
        name = "story_repair",
        up = listOf(
            """
            CREATE TABLE story_repair (
              story_id TEXT NOT NULL REFERENCES story(id),
              at       TEXT NOT NULL,
              outcome  TEXT NOT NULL CHECK (outcome IN ('CLEAN','REPAIRED','KEPT','UNREAD')),
              put_up   INTEGER NOT NULL,
              repaired INTEGER NOT NULL,
              detail   TEXT NOT NULL DEFAULT '[]',
              note     TEXT,
              judge    TEXT NOT NULL,
              prompt   TEXT NOT NULL,
              model    TEXT,
              PRIMARY KEY (story_id, at)
            )
            """,
        ),
        down = listOf("DROP TABLE story_repair"),
    )

    /** Every step, in order. A new step goes at the end with the next number; a shipped step never changes. */
    /**
     * V21 (U-49, DEV-56): what the repair would have done with a story that is published already, tried and not
     * done. A trial changes no story: it is the measure of the repair on sentences whose faults are known. One row
     * for a story and a repair prompt: WOULD_REPAIR where new sentences would have been taken, WOULD_KEEP where
     * none would, UNREAD where its sources could not be read as the writer read them. `detail` is as
     * `story_repair` keeps it.
     */
    private val V21 = Migration(
        version = 21,
        name = "story_repair_trial",
        up = listOf(
            """
            CREATE TABLE story_repair_trial (
              story_id TEXT NOT NULL REFERENCES story(id),
              at       TEXT NOT NULL,
              outcome  TEXT NOT NULL CHECK (outcome IN ('WOULD_REPAIR','WOULD_KEEP','UNREAD')),
              put_up   INTEGER NOT NULL,
              repaired INTEGER NOT NULL,
              detail   TEXT NOT NULL DEFAULT '[]',
              note     TEXT,
              judge    TEXT NOT NULL,
              prompt   TEXT NOT NULL,
              model    TEXT,
              PRIMARY KEY (story_id, prompt)
            )
            """,
        ),
        down = listOf("DROP TABLE story_repair_trial"),
    )
    /**
     * V22 (U-49, DEV-57): what a judge of a story's lines said of a case of the bench of known faults. One row for
     * a case and a judge: the lines it was shown (`items`), what each page gave beside them (`pages`: an outlet, an
     * outcome and a count of words, and no text), and its `answer` as it gave it. A row with a note and no model is
     * an answer that could not be used. It names no story: a case is a story of production's, and only a profile
     * that sets `pipeline.bench_cases_per_run` fills this table.
     */
    private val V22 = Migration(
        version = 22,
        name = "bench_answer",
        up = listOf(
            """
            CREATE TABLE bench_answer (
              case_id TEXT NOT NULL,
              judge   TEXT NOT NULL,
              at      TEXT NOT NULL,
              model   TEXT,
              items   TEXT NOT NULL,
              pages   TEXT NOT NULL,
              answer  TEXT NOT NULL DEFAULT '[]',
              note    TEXT,
              PRIMARY KEY (case_id, judge)
            )
            """,
        ),
        down = listOf("DROP TABLE bench_answer"),
    )
    /**
     * V23 (U-49, DEV-59): what the reader of every line said of a story of this profile, kept for a reading by hand.
     * One row for a story, a judge and an asking: the story's `version` then, the lines it was shown (`items`), what
     * each page gave beside them (`pages`: an outlet, a count of words and a digest, and no text), how many lines it
     * would not pass (`put_up`), and its `answer`, in which a line that was passed keeps none of a page's words. A row
     * with a note and no model is a story set apart, or an answer that could not be used. Only a profile that sets
     * `pipeline.lines_screen_per_run` fills this table, and nothing reads it but the person who reads its rows.
     */
    private val V23 = Migration(
        version = 23,
        name = "lines_screen",
        up = listOf(
            """
            CREATE TABLE lines_screen (
              story_id TEXT NOT NULL REFERENCES story(id),
              judge    TEXT NOT NULL,
              at       TEXT NOT NULL,
              version  INTEGER NOT NULL,
              model    TEXT,
              items    TEXT NOT NULL,
              pages    TEXT NOT NULL,
              put_up   INTEGER,
              answer   TEXT NOT NULL DEFAULT '[]',
              note     TEXT,
              PRIMARY KEY (story_id, judge, at)
            )
            """,
        ),
        down = listOf("DROP TABLE lines_screen"),
    )
    /**
     * V24 (U-49, DEV-60): what came of trying a repair made from the reader's findings on a story that is published
     * already. One row for a story, a version of the repair's prompt and the row of the screen it rests on
     * (`screen_at`): the outcome, how many lines the reader had put up and how many would be written again, and for
     * each line asked about its old words, its new ones and what became of it (`detail`; the story's own lines, and
     * none of a page's words). No story is changed by it. Only a profile that sets
     * `pipeline.lines_mend_trials_per_run` fills this table, and nothing reads it but the person who reads its rows.
     */
    private val V24 = Migration(
        version = 24,
        name = "lines_mend_trial",
        up = listOf(
            """
            CREATE TABLE lines_mend_trial (
              story_id  TEXT NOT NULL REFERENCES story(id),
              prompt    TEXT NOT NULL,
              screen_at TEXT NOT NULL,
              at        TEXT NOT NULL,
              judge     TEXT NOT NULL,
              model     TEXT,
              outcome   TEXT NOT NULL,
              put_up    INTEGER NOT NULL,
              mended    INTEGER NOT NULL,
              detail    TEXT NOT NULL DEFAULT '[]',
              note      TEXT,
              PRIMARY KEY (story_id, prompt, screen_at)
            )
            """,
        ),
        down = listOf("DROP TABLE lines_mend_trial"),
    )
    val ALL: List<Migration> = listOf(V1, V2, V3, V4, V5, V6, V7, V8, V9, V10, V11, V12, V13, V14, V15, V16, V17, V18, V19, V20, V21, V22, V23, V24)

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
