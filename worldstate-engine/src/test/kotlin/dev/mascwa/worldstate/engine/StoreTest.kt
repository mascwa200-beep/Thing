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
