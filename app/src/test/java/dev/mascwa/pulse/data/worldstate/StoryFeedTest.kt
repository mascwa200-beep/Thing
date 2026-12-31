package dev.mascwa.pulse.data.worldstate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class StoryFeedTest {

    private val ticker = """
        {"environment": "staging", "generated_at": "2026-12-13T12:00:00Z", "window_hours": 72, "half_life_hours": 24,
         "items": [
           {"id": "old-big", "cluster_id": "c1", "headline": "Big but old", "deck": "d", "crawl": "INCITING INCIDENT: x",
            "role": "INCITING_INCIDENT", "role_label": "INCITING INCIDENT", "system_label": "TECH & AI", "magnitude": "TECTONIC",
            "velocity_label": "arrives now", "sensitive": false, "unconfirmed": false, "first_reported_at": "2026-12-11T12:00:00Z",
            "base_score": 6.0, "storyline": "AI rules", "sources": 4},
           {"id": "new-small", "cluster_id": "c2", "headline": "Small but new", "role_label": "ESCALATION",
            "first_reported_at": "2026-12-13T11:00:00Z", "base_score": 2.6, "unconfirmed": true, "sources": 1},
           {"id": "new-small", "headline": "Named twice"},
           {"id": "no-headline"},
           {"headline": "No id"}
         ]}
    """.trimIndent()

    @Test
    fun cardsAreReadLenientlyAndRankedByRecencyTimesBase() {
        val f = TickerFeed.parse(ticker)!!
        assertEquals(listOf("old-big", "new-small"), f.cards.map { it.id })
        val now = Instant.parse("2026-12-13T12:00:00Z")
        // §3.4: 6.0 × 0.5^(48/24) = 1.5 against 2.6 × 0.5^(1/24) = 2.53.
        assertEquals(listOf("new-small", "old-big"), f.ranked(now).map { it.id })
        assertEquals(1.5, f.cards[0].score(now, 24.0), 1e-9)
        assertTrue(f.cards[1].unconfirmed)
        assertEquals("c1", f.cards[0].clusterId)
        assertNull(TickerFeed.parse("""{"stories": []}"""))
        assertNull(TickerFeed.parse("not json"))
    }

    private val stories = """
        {"generated_at": "2026-12-13T12:00:00Z", "stories": [
          {"id": "st-1", "cluster_id": "c1", "headline": "Estonia passes pay law", "deck": "d", "summary": "s",
           "cover_line": "Pay gaps go public", "broadcast_script": "b", "world_line": "w",
           "key_figures": [{"figure": "1,400", "label": "companies", "attribution": "ministry"}, {"label": "no figure"}],
           "quote": {"text": "the rules add costs", "speaker": "Employers groups", "outlet": "wire.example"},
           "role_label": "ESCALATION", "system_label": "LABOR & ECONOMY", "magnitude": "WAVE", "sensitive": false,
           "storyline": {"title": "Pay transparency laws", "definition": "Laws on pay."},
           "sources": [{"title": "Original", "url": "https://wire.example/1", "outlet": "wire.example", "independent": true},
                       {"title": "Script", "url": "javascript:alert(1)"},
                       {"title": "Again", "url": "https://wire.example/1"}],
           "players": [{"name": "Labour ministry", "kind": "AGENCY", "role_in_story": "counted"}]},
          {"id": "st-2", "headline": "A sensitive story", "sensitive": true, "cover_line": "Never shown",
           "quote": {"text": "never shown", "speaker": "someone"}}
        ]}
    """.trimIndent()

    @Test
    fun storiesAreReadWithTheirSourcesAndSensitiveOnesStayRestrained() {
        val f = StoriesFeed.parse(stories)!!
        val s = f.byId("st-1")!!
        assertEquals(listOf("1,400"), s.keyFigures.map { it.figure })
        assertEquals("the rules add costs", s.quote!!.text)
        assertEquals(listOf("Original"), s.sources.map { it.title })
        assertEquals("Pay transparency laws", s.storyline!!.title)
        assertEquals("Labour ministry", s.players.single().name)
        // §18.1: whatever the payload holds, a sensitive story shows no cover line and no quote.
        val sensitive = f.byId("st-2")!!
        assertNull(sensitive.coverLine)
        assertNull(sensitive.quote)
        assertNull(f.byId("st-3"))
    }
}
