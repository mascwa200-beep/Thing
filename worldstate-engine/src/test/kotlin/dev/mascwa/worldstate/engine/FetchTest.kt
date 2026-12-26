package dev.mascwa.worldstate.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FetchTest {

    private val ua = "world-state-engine/1 (personal, non-commercial)"

    private fun words(n: Int, word: String = "word") = (1..n).joinToString(" ") { "$word$it" }

    private fun page(body: String, type: String = "text/html; charset=utf-8") =
        HttpAnswer(200, mapOf("Content-Type" to listOf(type)), body.toByteArray())

    private val article = """
        <html><head><title>T</title><script>var tracking = "do not keep";</script></head>
        <body><nav>Subscribe now for full access</nav>
        <article><h1>Headline</h1><p>${words(60, "alpha")}</p><aside><p>Read more: our newsletter</p></aside><script>var inline = "x";</script><p>${words(60, "beta")}</p></article>
        <footer>Copyright notice</footer></body></html>
    """.trimIndent()

    // RFC 9309: the group naming this engine wins over '*'; within it, the longest match decides.
    @Test
    fun robotsRulesFollowTheStandard() {
        val text = """
            User-agent: *
            Disallow: /private
            Allow: /private/open

            User-agent: other-bot
            User-agent: world-state-engine
            Disallow: /news/paywall
        """.trimIndent()
        val mine = Robots.parse(text, Fetcher.PRODUCT_TOKEN)
        assertTrue("our group does not disallow it", mine.allows("/private/page"))
        assertFalse(mine.allows("/news/paywall/story-1"))
        val star = Robots.parse(text, "another-engine")
        assertFalse(star.allows("/private/page"))
        assertTrue("the longer Allow wins", star.allows("/private/open/page"))
        assertTrue(star.allows("/"))
    }

    @Test
    fun wildcardsAnchorsTiesAndEmptyRules() {
        val r = Robots.parse("User-agent: *\nDisallow: /*.pdf$\nDisallow: /x\nAllow: /x\nDisallow:\n", "e")
        assertFalse(r.allows("/files/report.pdf"))
        assertTrue("\$ anchors the end", r.allows("/files/report.pdf?page=2"))
        assertTrue("Allow wins a tie of equal length", r.allows("/x/y"))
        assertTrue(Robots.parse("User-agent: *\nDisallow:\n", "e").allows("/anything"))
        assertTrue("no group at all allows everything", Robots.parse("Sitemap: /s.xml\n", "e").allows("/a"))
    }

    @Test
    fun anArticleIsReadFromItsMainTextAndItsTextIsNeverKeptBeyondTheResult() {
        val net = FakeTransport { call ->
            when (call.url) {
                "https://news.example/robots.txt" -> HttpAnswer(404)
                else -> page(article)
            }
        }
        val got = Fetcher(net, ua, 6000).fetch("a1", "https://news.example/2026/story", "news.example", "TIER_1", null, "Headline")
        assertEquals(FetchOutcome.TEXT, got.outcome)
        assertEquals(120, got.words)
        val text = got.text!!
        assertTrue(text.startsWith("alpha1") && text.contains("beta60"))
        assertFalse("navigation, asides, scripts and footers are dropped", text.contains("Subscribe") || text.contains("Read more") || text.contains("tracking") || text.contains("Copyright"))
        assertEquals(64, got.hash!!.length)
        assertEquals(ua, net.calls.last().headers["User-Agent"])
    }

    @Test
    fun robotsIsReadOncePerHostAndAnUnreadableOneDisallowsEverything() {
        val net = FakeTransport { call ->
            when (call.url) {
                "https://down.example/robots.txt" -> HttpAnswer(503)
                else -> throw AssertionError("a disallowed page was requested: ${call.url}")
            }
        }
        val f = Fetcher(net, ua, 6000)
        repeat(2) { i ->
            assertEquals(FetchOutcome.ROBOTS_DISALLOW, f.fetch("a$i", "https://down.example/story-$i", "down.example", "TIER_2", null, "T").outcome)
        }
        assertEquals(1, net.calls.size)
        val silent = FakeTransport { throw java.io.IOException("no route") }
        assertEquals(FetchOutcome.ROBOTS_DISALLOW, Fetcher(silent, ua, 6000).fetch("b", "https://x.example/s", "x.example", "TIER_3", null, "T").outcome)
    }

    @Test
    fun pagesThatAreNotArticlesGiveNoText() {
        fun outcome(answer: HttpAnswer) = Fetcher(FakeTransport { call ->
            if (call.url.endsWith("/robots.txt")) HttpAnswer(404) else answer
        }, ua, 6000).fetch("a", "https://p.example/s", "p.example", "TIER_2", null, "T")
        assertEquals(FetchOutcome.HTTP_ERROR, outcome(HttpAnswer(403)).outcome)
        assertEquals(FetchOutcome.NOT_HTML, outcome(page("%PDF-1.7", "application/pdf")).outcome)
        val stub = outcome(page("<html><body><article><p>${words(30)}</p></article></body></html>"))
        assertEquals(FetchOutcome.NO_TEXT, stub.outcome)
        assertNull(stub.text); assertNull(stub.hash); assertEquals(0, stub.words)
    }

    @Test
    fun theTextIsCappedAtTheConfiguredWords() {
        val net = FakeTransport { call -> if (call.url.endsWith("/robots.txt")) HttpAnswer(404) else page(article) }
        val got = Fetcher(net, ua, 100).fetch("a", "https://news.example/s", "news.example", "TIER_1", null, "T")
        assertEquals(100, got.words)
        assertTrue(got.text!!.endsWith("beta40"))
    }

    @Test
    fun aPageWithoutAnArticleElementIsReadFromItsLongestBlock() {
        val html = "<html><body><div class='menu'><p>Home</p><p>World</p></div>" +
            "<div class='body'><p>${words(50, "x")}</p><p>${words(50, "y")}</p></div></body></html>"
        val net = FakeTransport { call -> if (call.url.endsWith("/robots.txt")) HttpAnswer(404) else page(html) }
        val got = Fetcher(net, ua, 6000).fetch("a", "https://plain.example/s", "plain.example", "TIER_2", null, "T")
        assertEquals(100, got.words)
        assertFalse(got.text!!.contains("Home"))
    }

    private fun text(html: String): String? = Fetcher.mainText(org.jsoup.Jsoup.parse(html), 6000)

    // A body in pieces. The page has no article element and its text is split across blocks that look alike. Until
    // 2026-12-17 only the largest piece was read: 132 words of smh.com.au's 860, and the tally a draft needed stood
    // in the rest. The pieces are known by their tag and class and by standing together.
    @Test
    fun aBodySplitAcrossBlocksThatLookAlikeIsReadWhole() {
        // Side by side, as on smh.com.au, with an advertisement between them and a teaser below.
        val siblings = "<html><body><main><div class='lead box'><p>${words(50, "a")}</p></div><div class='ad'><p>Advertisement</p></div>" +
            "<div class='lead box'><p>${words(30, "b")}</p><p>${words(30, "c")}</p></div><div class='lead box'><p>${words(20, "d")}</p></div></main>" +
            "<div class='more'><p>${words(25, "q")}</p></div></body></html>"
        val s = text(siblings)!!
        assertEquals(130, wordCount(s))
        assertTrue("in the page's order: $s", s.startsWith("a1 ") && s.endsWith(" d20"))
        assertFalse(s.contains("Advertisement") || Regex("\\bq\\d").containsMatchIn(s))
        // Each piece in a wrapper of its own, as on newindianexpress.com, with a card among them. A block of the
        // same class in another column is too far off to be part of the body.
        val cousins = "<html><body><div class='page'><div class='col'><div class='story'>" +
            "<div class='el'><div class='text'><p>${words(40, "a")}</p></div></div>" +
            "<div class='el'><div class='card'><p>${words(12, "k")}</p></div></div>" +
            "<div class='el'><div class='text'><p>${words(60, "b")}</p></div></div></div></div>" +
            "<div class='rail'><div class='text'><p>${words(30, "r")}</p></div></div></div></body></html>"
        val c = text(cousins)!!
        assertEquals(100, wordCount(c))
        assertFalse(Regex("\\b[kr]\\d").containsMatchIn(c))
        // A block with no class is known by nothing, and stands alone.
        val plain = "<html><body><div><p>${words(50, "x")}</p><p>${words(40, "y")}</p></div><div><p>${words(45, "z")}</p></div></body></html>"
        assertEquals(90, wordCount(text(plain)!!))
    }

    // Where a page holds several article elements, the first that holds an article is read. An empty card ahead of
    // it is passed over (jpost.com gave 101 words of 428), and a longer article after it is the next story.
    @Test
    fun theFirstArticleElementThatHoldsAnArticleIsRead() {
        val card = "<article class='card'><h2>Elsewhere</h2><p>${words(15, "card")}</p></article>"
        val html = "<html><body>$card<article><p>${words(90, "this")}</p></article><article><p>${words(200, "next")}</p></article></body></html>"
        val t = text(html)!!
        assertEquals(90, wordCount(t))
        assertTrue(t.startsWith("this1 "))
        // Cards that are article elements do not hide a body that is in none of them (orissapost.com gave nothing of 828).
        val cards = "<html><body>$card$card<div class='content'><p>${words(60, "body")}</p><p>${words(60, "more")}</p></div>$card</body></html>"
        val b = text(cards)!!
        assertEquals(120, wordCount(b))
        assertFalse(b.contains("card"))
        // An article element with no paragraphs at all is read as it stands, as it always was. One whose paragraphs
        // are a stub is not: its other text is not an article.
        assertEquals(100, wordCount(text("<html><body><article><div>${words(100, "w")}</div></article></body></html>")!!))
        assertNull(text("<html><body><article><p>${words(30)}</p><div>${words(100, "w")}</div></article></body></html>"))
    }

    // §9.6: at most three, highest tier first, the most independent: one per outlet, originals before wire
    // copies, never opinion.
    @Test
    fun theArticlesFetchedAreTheBestTiersFromDistinctOutlets() {
        migratedStore().use { store ->
            fun add(id: String, outlet: String, tier: String, published: String, wire: String? = null, opinion: Boolean = false) {
                store.execute(
                    """
                    INSERT INTO source_article (id, canonical_url, url, outlet_domain, title, published_at, fetched_at, source_api,
                                                license, tier, is_opinion, wire_attribution)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 'gdelt', 'DISPLAY_LINK_ONLY', ?, ?, ?)
                    """,
                    id, "https://$outlet/$id", "https://$outlet/$id", outlet, "Title $id", published, published, tier, opinion, wire,
                )
            }
            add("t3", "blog.example", "TIER_3", "2026-12-13T09:00:00Z")
            // The wire copy is the newest Tier 1 article, and still comes after every original.
            add("wire", "regional.example", "TIER_1", "2026-12-13T11:30:00Z", wire = "AP")
            add("orig", "national.example", "TIER_1", "2026-12-13T08:00:00Z")
            add("orig-again", "national.example", "TIER_1", "2026-12-13T11:00:00Z")
            add("t2", "trade.example", "TIER_2", "2026-12-13T07:00:00Z")
            add("op", "paper.example", "TIER_1", "2026-12-13T12:00:00Z", opinion = true)
            store.insertCluster("c", "2026-12-13T07:00:00Z", "2026-12-13T12:00:00Z")
            for (id in listOf("t3", "wire", "orig", "orig-again", "t2", "op")) store.insertMember("c", id, "SIMILAR", "2026-12-13T12:00:00Z")
            val chosen = Fetcher.choose(store, "c", 3)
            assertEquals(listOf("orig-again", "wire", "t2"), chosen.map { it.id })
        }
    }

    // F-02: the state file is public, so a fetch leaves its outcome, word count and hash, never its text.
    @Test
    fun onlyTheOutcomeWordsAndHashOfAFetchAreKept() {
        migratedStore().use { store ->
            val net = FakeTransport { call -> if (call.url.endsWith("/robots.txt")) HttpAnswer(404) else page(article) }
            val got = Fetcher(net, ua, 6000).fetch("a1", "https://news.example/s", "news.example", "TIER_1", null, "T")
            Fetcher.record(store, got, java.time.Instant.parse("2026-12-13T12:00:00Z"))
            val columns = store.query("PRAGMA table_info(source_fetch)") { it.getString("name") }.toSet()
            assertEquals(setOf("article_id", "fetched_at", "outcome", "words", "sha256"), columns)
            val row = store.query("SELECT article_id, outcome, words, sha256 FROM source_fetch") {
                listOf(it.getString(1), it.getString(2), it.getInt(3), it.getString(4))
            }.single()
            assertEquals(listOf("a1", "TEXT", 120, got.hash), row)
        }
    }

    @Test
    fun wordsAndHashesAreStable() {
        assertEquals(3, wordCount("  one\ntwo   three "))
        assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824", sha256("hello"))
        assertNotNull(Fetcher.mainText(org.jsoup.Jsoup.parse(article), 6000))
    }
}
