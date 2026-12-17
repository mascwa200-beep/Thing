package dev.mascwa.worldstate.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.nio.file.Files
import java.sql.SQLException

class StoreTest {

    /** What SQLite holds, as the statements that would rebuild it, in a stable order. */
    private fun schema(store: Store): List<String> = store.query(
        "SELECT type || ' ' || name || ': ' || COALESCE(sql, '') FROM sqlite_master " +
            "WHERE name NOT LIKE 'sqlite_%' ORDER BY type, name",
    ) { it.getString(1) }

    @Test
    fun anEmptyFileMigratesToTheNewestSchema() {
        Store.inMemory().use { store ->
            assertEquals(0, Migrations.version(store))
            val done = Migrations.migrate(store)
            assertEquals(Migrations.LATEST, Migrations.version(store))
            assertEquals(Migrations.ALL.map { "up ${it.version} ${it.name}" }, done)
            val tables = store.query("SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name") { it.getString(1) }
            assertTrue(tables.containsAll(listOf("source_article", "event_cluster", "cluster_member", "job_run", "config", "ingest_cursor")))
        }
    }

    @Test
    fun migratingTwiceDoesNothingTheSecondTime() {
        Store.inMemory().use { store ->
            Migrations.migrate(store)
            assertEquals(emptyList<String>(), Migrations.migrate(store))
        }
    }

    // ARC-18: every step is reversible. Each step's down restores exactly the schema before its up.
    @Test
    fun everyStepDownRestoresTheSchemaBeforeIt() {
        Store.inMemory().use { store ->
            for (m in Migrations.ALL) {
                val before = schema(store)
                Migrations.migrate(store, m.version)
                Migrations.migrate(store, m.version - 1)
                assertEquals("migration ${m.version} ${m.name} did not undo itself", before, schema(store))
                Migrations.migrate(store, m.version)
            }
        }
    }

    @Test
    fun allTheWayDownLeavesNothingAndTheWayBackUpWorks() {
        Store.inMemory().use { store ->
            Migrations.migrate(store)
            val top = schema(store)
            Migrations.migrate(store, 0)
            assertEquals(emptyList<String>(), schema(store))
            assertEquals(0, Migrations.version(store))
            Migrations.migrate(store)
            assertEquals(top, schema(store))
        }
    }

    // V11 (U-13): the step marks the stories that already rest on an act, which are those whose own cluster a gate
    // that requires the act had passed. A story of an earlier gate gets no mark: it is due for a re-write when its
    // act is reported. This is production's state on the day the step ships: one story of gate v3 among the first gate's.
    @Test
    fun theRewriteStepMarksTheStoriesThatAlreadyRestOnAnAct() {
        Store.inMemory().use { store ->
            Migrations.migrate(store, 10)
            fun story(id: String, prompt: String, passed: Boolean = true) {
                store.insertCluster("c-$id", "2026-12-16T09:00:00Z", "2026-12-16T10:00:00Z")
                store.execute(
                    "INSERT INTO gate_verdict (cluster_id, at, members, passed, confidence, reason, system, tectonic, opinion, prompt, model) " +
                        "VALUES (?, '2026-12-16T11:00:00Z', 1, ?, 'HIGH', 'r', 'LABOR_ECONOMY', 0, 0, ?, 'm:free')",
                    "c-$id", passed, prompt,
                )
                store.execute(
                    "INSERT INTO story (id, cluster_id, status, headline, deck, summary, broadcast_script, crawl, world_line, primary_role, " +
                        "primary_system, breadth, depth, durability, magnitude, velocity, first_reported_at, published_at, updated_at, model, prompt) " +
                        "VALUES (?, ?, 'LIVE', 'h', 'd', 's', 'b', 'c', 'w', 'ESCALATION', 'LABOR_ECONOMY', 1, 1, 1, 'RIPPLE', 'NOW', " +
                        "'2026-12-16T09:00:00Z', '2026-12-16T12:00:00Z', '2026-12-16T13:00:00Z', 'm:free', 'prompt.story.v1')",
                    id, "c-$id",
                )
            }
            story("first", "prompt.gate.v1")
            story("second", "prompt.gate.v2")
            story("third", "prompt.gate.v3")
            story("fourth", "prompt.gate.v4")
            // A cluster such a gate read and rejected gave its story no pass to rest on.
            story("rejected", "prompt.gate.v3", passed = false)
            Migrations.migrate(store)
            assertEquals(
                listOf(Triple("fourth", "c-fourth", "2026-12-16T12:00:00Z"), Triple("third", "c-third", "2026-12-16T12:00:00Z")),
                store.query("SELECT story_id, cluster_id, at FROM story_act ORDER BY 1") { Triple(it.getString(1), it.getString(2), it.getString(3)) },
            )
            // The step touches no story, and its down leaves them as they were.
            Migrations.migrate(store, 10)
            assertEquals(5L, store.long("SELECT COUNT(*) FROM story WHERE headline = 'h'"))
        }
    }

    // V12 (DEV-20): the step records, for every "not yet" that exists, the articles the cluster held then. An article
    // that joined later is not recorded, nor is one that a merge brought in after that verdict: it was not there to
    // be read. A later "not yet" records what was there by then, and the first record of an article stands.
    @Test
    fun theLeadUpStepRecordsTheArticlesOfEveryNotYet() {
        Store.inMemory().use { store ->
            Migrations.migrate(store, 11)
            fun article(id: String, cluster: String, joined: String) {
                store.insertArticle(id, "Title of $id", "$id.example", "2026-12-16T08:00:00Z")
                store.insertMember(cluster, id, "SIMILAR", joined)
            }
            fun verdict(cluster: String, at: String, notYet: Boolean) {
                store.execute(
                    "INSERT INTO gate_verdict (cluster_id, at, members, passed, confidence, reason, system, tectonic, opinion, prompt, model) " +
                        "VALUES (?, ?, 1, 0, 'HIGH', 'r', 'LABOR_ECONOMY', 0, 0, 'prompt.gate.v3', 'm:free')",
                    cluster, at,
                )
                if (notYet) store.execute("INSERT INTO gate_not_yet (verdict_id) VALUES (last_insert_rowid())")
            }
            store.insertCluster("c", "2026-12-16T09:00:00Z", "2026-12-16T16:00:00Z")
            store.insertCluster("d", "2026-12-16T09:00:00Z", "2026-12-16T16:00:00Z")
            article("a1", "c", "2026-12-16T10:00:00Z")
            article("a2", "c", "2026-12-16T11:00:00Z")
            article("a3", "c", "2026-12-16T13:00:00Z")
            // a4 joined another cluster at 09:00, and a merge at 14:00 brought it into c.
            article("a4", "c", "2026-12-16T09:00:00Z")
            store.execute(
                "INSERT INTO cluster_merge (absorbed_id, survivor_id, at, similarity, members, absorbed_first_seen_at, absorbed_last_seen_at, prompt, model, reason) " +
                    "VALUES ('gone', 'c', '2026-12-16T14:00:00Z', 0.7, 1, '2026-12-16T09:00:00Z', '2026-12-16T09:00:00Z', 'prompt.merge.v1', 'm:free', 'r')",
            )
            store.execute("INSERT INTO cluster_merge_member (merge_id, source_article_id, moved, was_independent) VALUES (last_insert_rowid(), 'a4', 1, 1)")
            // In d, a plain rejection: nothing was called a lead-up.
            article("b1", "d", "2026-12-16T10:00:00Z")
            verdict("c", "2026-12-16T12:00:00Z", notYet = true)
            verdict("d", "2026-12-16T12:00:00Z", notYet = false)
            fun records() = store.query("SELECT source_article_id, marked_at, source FROM lead_up_report ORDER BY 1") {
                Triple(it.getString(1), it.getString(2), it.getString(3))
            }
            Migrations.migrate(store)
            assertEquals(listOf(Triple("a1", "2026-12-16T12:00:00Z", "GATE"), Triple("a2", "2026-12-16T12:00:00Z", "GATE")), records())
            // The same file, had the gate said "not yet" again at 15:00: a3 and a4 were there by then.
            Migrations.migrate(store, 11)
            verdict("c", "2026-12-16T15:00:00Z", notYet = true)
            Migrations.migrate(store)
            assertEquals(
                listOf("a1" to "2026-12-16T12:00:00Z", "a2" to "2026-12-16T12:00:00Z", "a3" to "2026-12-16T15:00:00Z", "a4" to "2026-12-16T15:00:00Z"),
                records().map { it.first to it.second },
            )
        }
    }

    @Test
    fun aFileFromANewerEngineIsRefusedNotTouched() {
        Store.inMemory().use { store ->
            Migrations.migrate(store)
            store.script(listOf("PRAGMA user_version = ${Migrations.LATEST + 1}"))
            val before = schema(store)
            try {
                Migrations.migrate(store)
                fail("a newer schema was accepted")
            } catch (e: MigrationError) {
                assertTrue(e.message!!, e.message!!.contains("newer engine"))
            }
            assertEquals(before, schema(store))
        }
    }

    // DAT-02: an enumeration holds exactly the spec's values.
    @Test
    fun anEnumerationRefusesAValueTheSpecDoesNotList() {
        migratedStore().use { store ->
            val insert = "INSERT INTO source_article (id, canonical_url, url, outlet_domain, title, fetched_at, " +
                "source_api, license, tier) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)"
            store.execute(insert, "a", "https://x.com/a", "https://x.com/a", "x.com", "T", "2026-12-12T00:00:00Z", "gdelt", "DISPLAY_LINK_ONLY", "TIER_1")
            for ((license, tier) in listOf("FULL_TEXT" to "TIER_1", "DISPLAY_LINK_ONLY" to "TIER_4")) {
                try {
                    store.execute(insert, "b", "https://x.com/b", "https://x.com/b", "x.com", "T", "2026-12-12T00:00:00Z", "gdelt", license, tier)
                    fail("$license / $tier was accepted")
                } catch (e: SQLException) {
                    assertTrue(e.message!!, e.message!!.contains("CHECK"))
                }
            }
        }
    }

    @Test
    fun aTransactionThatThrowsLeavesNothingBehind() {
        migratedStore().use { store ->
            try {
                store.transaction {
                    store.execute("INSERT INTO config (key, value, updated_at, updated_by) VALUES ('k', '1', 'now', 'test')")
                    error("boom")
                }
            } catch (e: IllegalStateException) {
                // expected
            }
            assertEquals(0L, store.long("SELECT COUNT(*) FROM config"))
        }
    }

    @Test
    fun aFileOnDiskKeepsWhatWasCommittedAcrossOpens() {
        val dir = Files.createTempDirectory("ws-store")
        val path = dir.resolve("state.db")
        Store.open(path).use { store ->
            Migrations.migrate(store)
            store.execute("INSERT INTO config (key, value, updated_at, updated_by) VALUES ('k', '1', 'now', 'test')")
        }
        // DELETE journalling: the database is one file, with no -wal or -shm beside it to upload.
        assertEquals(listOf("state.db"), Files.list(dir).use { s -> s.map { it.fileName.toString() }.toList() })
        Store.open(path).use { store ->
            assertEquals(Migrations.LATEST, Migrations.version(store))
            assertEquals("1", store.string("SELECT value FROM config WHERE key = 'k'"))
        }
    }
}
