package dev.mascwa.worldstate.engine

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate

// DEV-03 and ARC-20: the state file between runs, its fallbacks, and its daily snapshots.
class StateTest {
    private val tag = "world-state-staging-data"
    private val token = "gh-" + "test-token-0001"
    private val github = FakeGitHub()
    private val carrier = StateCarrier(github.net, token, github.repository, tag)
    private val publisher = ReleasePublisher(github.net, token, github.repository, pause = {})
    private val dir: Path = Files.createTempDirectory("ws-state")
    private val today = LocalDate.parse("2026-12-12")

    /** A real, closed state file, as a run leaves it: one article, one cluster, a job run and a cursor. */
    private fun stateFile(title: String = "Fed holds interest rates steady"): Path {
        val db = Files.createTempDirectory(dir, "made").resolve("worldstate.db")
        Store.open(db).use { store ->
            Migrations.migrate(store)
            store.insertArticle("a1", title, "reuters.com", "2026-12-12T09:00:00Z")
            store.insertCluster("k1", "2026-12-12T09:00:00Z", "2026-12-12T09:00:00Z")
            store.insertMember("k1", "a1", "SEED", "2026-12-12T10:00:00Z")
            store.execute("INSERT INTO job_run (id, job, started_at, finished_at, status, counts) VALUES ('j1', 'cluster', " +
                "'2026-12-12T10:00:00Z', '2026-12-12T10:00:01Z', 'OK', '{\"seeded\":1}')")
            store.execute("INSERT INTO ingest_cursor VALUES ('gdelt', 'gkg', '2026-12-12T09:45:00Z', '2026-12-12T10:00:00Z')")
        }
        return db
    }

    private fun gz(db: Path) = StateCarrier.gzip(Files.readAllBytes(db))

    private fun title(db: Path) = Store.open(db).use { it.string("SELECT title FROM source_article") }

    /** Everything the file holds, table by table, so two files can be compared by what they say. */
    private fun dump(db: Path): List<String> = Store.open(db).use { store ->
        listOf("v${Migrations.version(store)}") +
            listOf("source_article", "event_cluster", "cluster_member", "job_run", "ingest_cursor", "config").flatMap { table ->
                store.query("SELECT * FROM $table ORDER BY 1") { rs ->
                    table + (1..rs.metaData.columnCount).joinToString("|", ":") { rs.getString(it) ?: "∅" }
                }
            }
    }

    private fun fails(expected: String, block: () -> Unit) {
        try {
            block()
            fail("expected a StateError saying '$expected'")
        } catch (e: StateError) {
            assertTrue(e.message!!, e.message!!.contains(expected))
        }
    }

    // ARC-20: a backup is only a backup once it has been restored. This is the restore, done once per
    // phase by the suite: save a state file, read it back into a new place, and compare what it says.
    @Test
    fun aSavedStateFileIsRestoredWhole() {
        val original = stateFile()
        val saved = carrier.upload(original, publisher, today, "t", "n", "abc")
        assertEquals(github.asset(tag, StateCarrier.STATE).bytes.size.toLong(), saved.bytes)
        assertEquals("application/gzip", github.asset(tag, StateCarrier.STATE).type)
        val restoredInto = dir.resolve("restored/worldstate.db")
        val restored = carrier.download(restoredInto) as StateCarrier.Restored.From
        assertEquals(StateCarrier.STATE, restored.asset)
        assertEquals(saved.bytes, restored.bytes)
        assertEquals("ok", StateCarrier.integrity(restoredInto))
        assertEquals(dump(original), dump(restoredInto))
        assertTrue(dump(original).size > 5)
    }

    @Test
    fun aReleaseWithoutAStateFileIsAFirstRun() {
        val into = dir.resolve("fresh/worldstate.db")
        assertTrue(carrier.download(into) is StateCarrier.Restored.Fresh)
        github.put(tag, "notes.txt", "hello".toByteArray())
        assertTrue(carrier.download(into) is StateCarrier.Restored.Fresh)
        assertFalse(Files.exists(into))
    }

    // A file left by an earlier local run is never taken for this run's state.
    @Test
    fun aFirstRunStartsFromNothingWhateverIsOnDisk() {
        val into = stateFile()
        Files.writeString(into.resolveSibling("worldstate.db-journal"), "stale")
        assertTrue(carrier.download(into) is StateCarrier.Restored.Fresh)
        assertFalse(Files.exists(into))
        assertFalse(Files.exists(into.resolveSibling("worldstate.db-journal")))
    }

    @Test
    fun theFileComesFirstThenItsInterruptedReplacementThenTheNewestSnapshot() {
        val names = setOf(
            "worldstate-2026-12-10.db.gz", "worldstate.db.gz.next", "worldstate.db.gz", "worldstate-2026-12-11.db.gz",
            "v1.manifest.json", "worldstate-latest.db.gz",
        )
        assertEquals(
            listOf("worldstate.db.gz", "worldstate.db.gz.next", "worldstate-2026-12-11.db.gz", "worldstate-2026-12-10.db.gz"),
            StateCarrier.candidates(names),
        )
    }

    // The new file is uploaded whole before the old one is deleted, so when a run dies between the
    // delete and the rename, the `.next` it leaves is the newest whole copy.
    @Test
    fun aRunThatDiedBeforeItsRenameIsReadFromItsNextFile() {
        github.put(tag, "worldstate.db.gz.next", gz(stateFile("next")))
        github.put(tag, "worldstate-2026-12-11.db.gz", gz(stateFile("snapshot")))
        val into = dir.resolve("next/worldstate.db")
        assertEquals("worldstate.db.gz.next", (carrier.download(into) as StateCarrier.Restored.From).asset)
        assertEquals("next", title(into))
    }

    @Test
    fun withTheFileGoneTheNewestSnapshotIsRead() {
        github.put(tag, "worldstate-2026-12-10.db.gz", gz(stateFile("older")))
        github.put(tag, "worldstate-2026-12-11.db.gz", gz(stateFile("newer")))
        val into = dir.resolve("snap/worldstate.db")
        assertEquals("worldstate-2026-12-11.db.gz", (carrier.download(into) as StateCarrier.Restored.From).asset)
        assertEquals("newer", title(into))
    }

    @Test
    fun anUploadThatBrokeOffIsNeverRead() {
        github.put(tag, "worldstate.db.gz.next", gz(stateFile("broken")).copyOf(100), state = "starter")
        github.put(tag, "worldstate-2026-12-11.db.gz", gz(stateFile("snapshot")))
        val into = dir.resolve("starter/worldstate.db")
        assertEquals("worldstate-2026-12-11.db.gz", (carrier.download(into) as StateCarrier.Restored.From).asset)
    }

    // A damaged copy stops the run rather than being replaced by an older one or a new file: it may be a
    // dropped connection, and the next run reads it again.
    @Test
    fun aDamagedOrCutOffFileStopsTheRun() {
        github.put(tag, StateCarrier.STATE, StateCarrier.gzip("this is not a database, it is a sentence".toByteArray()))
        github.put(tag, "worldstate-2026-12-11.db.gz", gz(stateFile("snapshot")))
        fails("is damaged") { carrier.download(dir.resolve("damaged/worldstate.db")) }

        val cut = FakeGitHub()
        val whole = gz(stateFile())
        cut.put(tag, StateCarrier.STATE, whole.copyOf(whole.size - 9))
        fails("not a whole gzip file") { StateCarrier(cut.net, token, cut.repository, tag).download(dir.resolve("cut/worldstate.db")) }
    }

    @Test
    fun aDamagedFileIsNeverSaved() {
        val junk = dir.resolve("junk.db")
        Files.writeString(junk, "this is not a database, it is a sentence")
        fails("Refusing to save a damaged state file") { carrier.upload(junk, publisher, today, "t", "n", null) }
        assertTrue("nothing reached GitHub", github.net.calls.isEmpty())
    }

    // ARC-20: the day's first save also keeps a dated copy, and a fortnight of them is kept.
    @Test
    fun theDaysFirstSaveTakesASnapshotAndAFortnightIsKept() {
        github.put(tag, StateCarrier.STATE, gz(stateFile("yesterday")))
        val old = (0L until 14L).map { StateCarrier.snapshotName(LocalDate.parse("2026-11-28").plusDays(it)) }
        old.forEach { github.put(tag, it, gz(stateFile(it))) }

        val first = carrier.upload(stateFile("first"), publisher, today, "t", "n", "abc")
        assertEquals("worldstate-2026-12-12.db.gz", first.snapshot)
        assertEquals(listOf("worldstate-2026-11-28.db.gz"), first.pruned)
        assertEquals((old.drop(1) + "worldstate-2026-12-12.db.gz" + StateCarrier.STATE).sorted(), github.names(tag))
        val snapshot = github.asset(tag, "worldstate-2026-12-12.db.gz").bytes
        assertArrayEquals(github.asset(tag, StateCarrier.STATE).bytes, snapshot)

        val second = carrier.upload(stateFile("second"), publisher, today, "t", "n", "abc")
        assertNull(second.snapshot)
        assertEquals(emptyList<String>(), second.pruned)
        assertEquals(15, github.names(tag).size)
        assertArrayEquals("the day's snapshot is its first save", snapshot, github.asset(tag, "worldstate-2026-12-12.db.gz").bytes)
        // The old file was deleted only after its replacement was whole on the release.
        val upload = github.log.lastIndexOf("upload $tag/worldstate.db.gz.next")
        val delete = github.log.lastIndexOf("delete $tag/worldstate.db.gz")
        assertTrue(github.log.toString(), upload in 0 until delete)
        assertEquals("rename $tag/worldstate.db.gz.next -> worldstate.db.gz", github.log.last())
    }

    @Test
    fun theStateNeverGoesToAnAppsRelease() {
        for (bad in listOf("latest", "sky-latest", "nutrition-latest")) {
            try {
                StateCarrier(github.net, token, github.repository, bad)
                fail("'$bad' was accepted")
            } catch (expected: IllegalArgumentException) {
            }
        }
    }
}
