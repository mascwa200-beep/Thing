package dev.mascwa.worldstate.engine

/**
 * Which forecast nodes a rejected cluster may bear on (U-11 point 2, DEV-14).
 *
 * The owner keeps the clusters the gate rejects because nothing has happened yet: "When a rejected cluster bears
 * on an active forecast node (a deal nearing, a ceasefire proposed, a rule announced), send it to the evidence
 * step as evidence for that node without making it a story. Prefilter by similarity to node statements so this
 * stays cheap." This is that prefilter, and nothing more. Forecast nodes and the evidence step are Phase 6 (U-08),
 * so until then nothing calls it but its tests; the owner chose "hold now, route later".
 *
 * - **By the best headline, not the centre.** One headline that states a node's subject is what makes a cluster
 *   evidence for it, however the cluster's other headlines word the same event.
 * - **The floor is measured.** On the 1,223 clusters production's gate rejected on 2026-12-15, against twelve
 *   trial statements about that week's storylines: at 0.55 and above a match was on the statement's subject or
 *   next to it, between 0.50 and 0.55 about half were, and below 0.50 few. 125 clusters (10%) cleared 0.55.
 *   Against Appendix D's thirteen seed statements none did, which is right: nothing in that day's news was
 *   about them.
 * - **It only keeps the step cheap.** A match says a cluster is near a node's subject, not that it bears on
 *   the node: "a landing zone for a Canada-U.S. trade deal" clears the floor for a Canada-India node. Whether
 *   it is evidence is the evidence step's question (§9.10).
 * - **Few nodes each.** §9.10 gives a story at most twelve candidate nodes. A cluster that is not a story gets
 *   [TOP], the nearest, so one batched request can carry many clusters.
 */
object EvidencePrefilter {

    /** A forecast node as the prefilter sees it: its id, and the vector of its statement (§11.2). */
    class Node(val id: String, val statement: FloatArray)

    class Match(val nodeId: String, val similarity: Float)

    const val FLOOR = 0.55f
    const val TOP = 3

    /** The nodes, nearest first, whose statement stands at [floor] or more to one of the cluster's [headlines]. */
    fun candidates(headlines: List<FloatArray>, nodes: List<Node>, floor: Float = FLOOR, top: Int = TOP): List<Match> =
        nodes.mapNotNull { node ->
            val best = headlines.maxOfOrNull { Embedder.cosine(it, node.statement) } ?: return@mapNotNull null
            if (best >= floor) Match(node.id, best) else null
        }.sortedWith(compareByDescending<Match> { it.similarity }.thenBy { it.nodeId }).take(top)
}
