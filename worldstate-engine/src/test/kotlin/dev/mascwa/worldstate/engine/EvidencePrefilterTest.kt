package dev.mascwa.worldstate.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64
import kotlin.math.sqrt

/** U-11 point 2 (DEV-14): which forecast nodes a rejected cluster may bear on, by similarity to their statements. */
class EvidencePrefilterTest {

    /** A unit vector at cosine [c] to [base], leaning along [axis]. */
    private fun at(c: Float, axis: Int = 1): FloatArray = FloatArray(8).also { it[0] = c; it[axis] = sqrt(1 - c * c) }
    private val base = at(1f)

    private fun ids(matches: List<EvidencePrefilter.Match>) = matches.map { it.nodeId }

    // One headline that states a node's subject is enough, however far the cluster's other headlines stand.
    @Test
    fun aNodeIsACandidateWhenOneHeadlineStandsAtTheFloorOrMore() {
        val node = listOf(EvidencePrefilter.Node("n1", base))
        val found = EvidencePrefilter.candidates(listOf(at(0.10f, axis = 2), at(0.60f)), node)
        assertEquals(listOf("n1"), ids(found))
        assertEquals("the best headline's cosine, not the cluster's centre", 0.60f, found.single().similarity, 1e-4f)
        assertEquals("the floor itself counts", listOf("n1"), ids(EvidencePrefilter.candidates(listOf(at(EvidencePrefilter.FLOOR)), node)))
        assertEquals(emptyList<String>(), ids(EvidencePrefilter.candidates(listOf(at(0.54f)), node)))
        assertEquals("a cluster with no vector bears on nothing", emptyList<String>(), ids(EvidencePrefilter.candidates(emptyList(), node)))
        assertEquals(emptyList<String>(), ids(EvidencePrefilter.candidates(listOf(base), emptyList())))
    }

    // A cluster that is not a story gets few nodes, so one batched request can carry many clusters.
    @Test
    fun atMostThreeNodesTheNearestFirst() {
        val nodes = listOf("n5" to 0.56f, "n2" to 0.80f, "n4" to 0.70f, "n1" to 0.80f, "n3" to 0.90f, "n6" to 0.50f)
            .mapIndexed { i, (id, c) -> EvidencePrefilter.Node(id, at(c, axis = i + 1)) }
        val found = EvidencePrefilter.candidates(listOf(base), nodes)
        assertEquals("nearest first, and equal ones by id", listOf("n3", "n1", "n2"), ids(found))
        assertEquals(EvidencePrefilter.TOP, found.size)
        assertEquals(listOf("n3", "n1", "n2", "n4", "n5"), ids(EvidencePrefilter.candidates(listOf(base), nodes, top = 10)))
        assertEquals(listOf("n3"), ids(EvidencePrefilter.candidates(listOf(base), nodes, floor = 0.85f)))
    }

    // The floor on real data: nine clusters production's gate rejected on 2026-12-15, against twelve statements
    // about that week's storylines and Appendix D's thirteen seeds, all with the vectors the engine gives them.
    @Test
    fun onARealDaysRejectedClustersTheFloorKeepsWhatIsNearANodesSubject() {
        val fixture = Json.parseToJsonElement(javaClass.getResource("/worldstate/evidence-prefilter-fixture.json")!!.readText()).jsonObject
        fun vector(text: String) = Embedder.decode(Base64.getDecoder().decode(text))
        val nodes = fixture["nodes"]!!.jsonArray.map { n ->
            EvidencePrefilter.Node(n.jsonObject["id"]!!.jsonPrimitive.content, vector(n.jsonObject["vector"]!!.jsonPrimitive.content))
        }
        assertEquals(25, nodes.size)
        val clusters = fixture["clusters"]!!.jsonArray.map { it.jsonObject }
        assertEquals(9, clusters.size)
        var matched = 0
        for (c in clusters) {
            val id = c["id"]!!.jsonPrimitive.content
            val headlines = c["headlines"]!!.jsonArray.map { vector(it.jsonObject["vector"]!!.jsonPrimitive.content) }
            val expect = c["expect"]!!.jsonArray.map { it.jsonObject["node"]!!.jsonPrimitive.content to it.jsonObject["similarity"]!!.jsonPrimitive.float }
            val found = EvidencePrefilter.candidates(headlines, nodes)
            assertEquals(id, expect.map { it.first }, ids(found))
            for ((want, got) in expect.zip(found)) assertEquals(id, want.second, got.similarity, 1e-3f)
            assertTrue("$id: no seed of Appendix D is near that day's news", found.none { it.nodeId.startsWith("seed-") })
            // What stands under the floor is left out, however close: the fixture says how close it stood.
            val nearest = c["nearest"]!!.jsonObject["similarity"]!!.jsonPrimitive.float
            assertEquals(id, nearest >= EvidencePrefilter.FLOOR, found.isNotEmpty())
            if (found.isNotEmpty()) matched++
        }
        assertEquals("five clear the floor, two stand just under it, and two are far", 5, matched)
        // A deal that is near is what the owner asked to keep: it is evidence for the node that the deal is signed.
        val near = clusters.first { c -> c["headlines"]!!.jsonArray.any { "Near the finish line" in it.jsonObject["title"]!!.jsonPrimitive.content } }
        assertEquals(listOf("trial-02"), near["expect"]!!.jsonArray.map { it.jsonObject["node"]!!.jsonPrimitive.content })
        assertEquals("The United States and India sign a trade deal", fixture["nodes"]!!.jsonArray.first { it.jsonObject["id"]!!.jsonPrimitive.content == "trial-02" }.jsonObject["statement"]!!.jsonPrimitive.content)
    }
}
