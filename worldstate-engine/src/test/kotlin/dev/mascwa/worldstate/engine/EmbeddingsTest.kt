package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.float
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.nio.file.Path
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant
import kotlin.math.abs

/**
 * The tokenizer and the embedder against Hugging Face's own, from fixtures written by
 * tools/worldstate/make_embedding_fixtures.py. The tests that need the model run where
 * WORLDSTATE_MODEL_DIR points at it; CI also sets WORLDSTATE_REQUIRE_MODEL, so there a missing model
 * fails rather than skips.
 */
class EmbeddingsTest {
    private val fixtures = Json.parseToJsonElement(
        EmbeddingsTest::class.java.getResource("/worldstate/embedding-fixtures.json")!!.readText(),
    ) as JsonObject

    private fun text(o: JsonObject) = o["text"]!!.jsonPrimitive.content

    @Test
    fun theBundledVocabularyIsThePinnedOne() {
        val bytes = WordPiece::class.java.getResourceAsStream("/worldstate/minilm/vocab.txt")!!.use { it.readBytes() }
        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        assertEquals("07eced375cec144d27c900241f3e339478dec958f92fddbc551f295c992038a3", sha)
    }

    // §9.3 step 3: the same tokens as the library the model was trained with, or the vectors drift.
    @Test
    fun theTokenizerMatchesHuggingFaceTokenForToken() {
        val tokenizer = WordPiece.bundled()
        val cases = fixtures["tokens"] as JsonArray
        val wrong = cases.map { it as JsonObject }.mapNotNull { case ->
            val expected = (case["ids"] as JsonArray).map { it.jsonPrimitive.long }
            val actual = tokenizer.ids(text(case)).toList()
            if (actual == expected) null else "${text(case).take(60)}\n  expected $expected\n  actual   $actual"
        }
        assertTrue("${wrong.size} of ${cases.size} differ:\n" + wrong.take(5).joinToString("\n"), wrong.isEmpty())
        assertEquals(44, cases.size)
    }

    @Test
    fun aTextLongerThanTheModelTakesIsCutTo128Tokens() {
        val ids = WordPiece.bundled().ids("word ".repeat(300))
        assertEquals(128, ids.size)
        assertEquals(101L, ids.first())
        assertEquals(102L, ids.last())
    }

    @Test
    fun halfPrecisionKeepsAVectorWithinItsRounding() {
        val v = Embedder.normalised(FloatArray(Embedder.DIMENSIONS) { i -> ((i * 7919) % 101 - 50) / 50f })
        val bytes = Embedder.encode(v)
        assertEquals(768, bytes.size)
        val back = Embedder.decode(bytes)
        val worst = v.indices.maxOf { abs(v[it] - back[it]) }
        assertTrue("worst error $worst", worst < 1e-3f)
        assertTrue(Embedder.cosine(v, back) > 0.9999f)
    }

    // The vectors themselves, batched (which pads the shorter texts) and one at a time.
    @Test
    fun theEmbedderMatchesOnnxRuntimeInPython() {
        val embedder = modelOrSkip()
        embedder.use { e ->
            val cases = (fixtures["vectors"] as JsonArray).map { it as JsonObject }
            val batched = e.embed(cases.map { text(it) })
            cases.forEachIndexed { i, case ->
                val expected = (case["vector"] as JsonArray).map { it.jsonPrimitive.float }.toFloatArray()
                val worst = expected.indices.maxOf { abs(expected[it] - batched[i][it]) }
                assertTrue("${text(case).take(40)}: worst difference $worst", worst < 2e-4f)
                assertTrue(Embedder.cosine(expected, batched[i]) > 0.99999f)
            }
            val alone = e.embed(listOf(text(cases[0])))[0]
            assertTrue(Embedder.cosine(alone, batched[0]) > 0.99999f)
        }
    }

    // The job: every recent article without a vector gets one, once; an old one is left alone.
    @Test
    fun theEmbedJobGivesEachRecentArticleOneVector() {
        val embedder = modelOrSkip()
        val clock = MutableClock(Instant.parse("2026-12-12T10:00:00Z"))
        val config = ConfigLoader.load("staging")
        migratedStore().use { store ->
            val writer = ArticleWriter(store, SourceRules.from(config), emptyList(), config::licenseFor, clock)
            for ((url, title) in listOf(
                "https://reuters.com/a" to "Fed holds interest rates steady as inflation cools",
                "https://apnews.com/b" to "Wildfires force thousands to evacuate in southern California",
            )) writer.write(Candidate(url, title, null, null, "en", "US", clock.instant(), null, "gdelt"))
            clock.advance(Duration.ofDays(8))
            writer.write(Candidate("https://bbc.co.uk/c", "Bitcoin tops 150,000 dollars", null, null, "en", "GB", clock.instant(), null, "gdelt"))
            embedder.use { e ->
                val runner = JobRunner(store, config, clock, null)
                val first = runner.run("embed", Duration.ofMinutes(5), EmbedJob(e))
                assertEquals(JobStatus.OK, first.status)
                assertEquals(mapOf("embedded" to 1L), first.counts)
                val again = runner.run("embed", Duration.ofMinutes(5), EmbedJob(e))
                assertEquals(mapOf("embedded" to 0L), again.counts)
            }
            val blobs = store.query("SELECT canonical_url, length(embedding) FROM source_article ORDER BY canonical_url") {
                it.getString(1) to it.getObject(2)
            }
            assertEquals(listOf("https://apnews.com/b" to null, "https://bbc.co.uk/c" to 768, "https://reuters.com/a" to null), blobs)
        }
    }

    @Test
    fun withoutTheModelTheJobIsSkippedAndSaysWhy() {
        migratedStore().use { store ->
            val r = JobRunner(store, ConfigLoader.load("staging"), MutableClock(Instant.parse("2026-12-12T10:00:00Z")), null)
                .run("embed", Duration.ofMinutes(5), EmbedJob(null))
            assertEquals(JobStatus.SKIPPED, r.status)
            assertTrue(r.error!!, "WORLDSTATE_MODEL_DIR" in r.error!!)
        }
    }

    private fun modelOrSkip(): Embedder {
        val dir = System.getenv("WORLDSTATE_MODEL_DIR")?.takeIf { it.isNotBlank() }?.let { Path.of(it) }
        val embedder = Embedder.open(dir)
        if (embedder == null && System.getenv("WORLDSTATE_REQUIRE_MODEL") == "1") {
            fail("WORLDSTATE_REQUIRE_MODEL is set, but there is no model.onnx in ${dir ?: "WORLDSTATE_MODEL_DIR (unset)"}.")
        }
        assumeTrue("No embedding model: set WORLDSTATE_MODEL_DIR to run this test.", embedder != null)
        return embedder!!
    }
}
