package dev.mascwa.worldstate.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NormalizeTest {
    private val tracking = listOf("utm_*", "fbclid", "gclid", "ref", "cmpid")
    private fun canon(url: String) = CanonicalUrl.of(url, tracking)

    // PIP-04, §9.3 step 1.
    @Test
    fun theHostIsLoweredAndWwwDropped() {
        assertEquals("https://example.com/News/Story", canon("https://WWW.Example.COM/News/Story"))
    }

    @Test
    fun trackingParametersGoAndTheRestAreSorted() {
        assertEquals(
            "https://example.com/a?id=7&page=2",
            canon("https://example.com/a?utm_source=x&page=2&fbclid=abc&utm_medium=y&id=7&gclid=g&ref=home&cmpid=c"),
        )
        assertEquals("https://example.com/a?ref_id=1", canon("https://example.com/a?ref_id=1"))
    }

    @Test
    fun theFragmentTrailingSlashAndDefaultPortGo() {
        assertEquals("https://example.com/a", canon("http://example.com:80/a/#comments"))
        assertEquals("https://example.com:8443/a", canon("https://example.com:8443/a/"))
        assertEquals("https://example.com/", canon("https://example.com"))
    }

    @Test
    fun ampAndMobileVariantsMeetTheirOriginal() {
        val original = "https://example.com/world/story-1"
        for (variant in listOf(
            "https://amp.example.com/world/story-1",
            "https://m.example.com/world/story-1",
            "https://mobile.example.com/world/story-1",
            "https://example.com/amp/world/story-1",
            "https://example.com/world/story-1/amp",
            "https://example.com/world/story-1?amp=1",
            "https://example.com/world/story-1?outputType=amp",
            "https://www-example-com.cdn.ampproject.org/c/s/www.example.com/world/story-1",
        )) {
            assertEquals(variant, original, canon(variant))
        }
        assertEquals("https://example.com/a/story.html", canon("https://example.com/a/story.amp.html"))
    }

    @Test
    fun aWordThatMerelyStartsWithAmpOrMIsLeftAlone() {
        assertEquals("https://example.com/sport/amp-team", canon("https://example.com/sport/amp-team"))
        assertEquals("https://m.co/x", canon("https://m.co/x"))
        assertEquals("https://example.com/example", canon("https://example.com/example"))
    }

    @Test
    fun anythingButAnHttpAddressIsRefused() {
        assertNull(canon("ftp://example.com/a"))
        assertNull(canon("mailto:someone@example.com"))
        assertNull(canon("not a url"))
        assertNull(canon("https:///no-host"))
    }

    // PIP-05: copies within Hamming distance 3 count as one source.
    @Test
    fun theSameTextIsACopyWhateverItsCaseAndPunctuation() {
        val a = SimHash.of("Senate passes the AI safety bill, 61-38")!!
        val b = SimHash.of("SENATE PASSES THE AI SAFETY BILL 61 38")!!
        assertEquals(0, SimHash.distance(a, b))
    }

    @Test
    fun differentStoriesAreNotCopies() {
        val pairs = listOf(
            "Senate passes the AI safety bill" to "Floods displace thousands in southern Brazil",
            "Central bank raises interest rates by half a point" to "Central bank holds interest rates steady",
        )
        for ((x, y) in pairs) {
            val d = SimHash.distance(SimHash.of(x)!!, SimHash.of(y)!!)
            assertTrue("'$x' / '$y' were $d apart", d > 3)
        }
    }

    @Test
    fun wordOrderCountsSoTheReverseStoryIsNotACopy() {
        val d = SimHash.distance(SimHash.of("Israel strikes Iran")!!, SimHash.of("Iran strikes Israel")!!)
        assertTrue("$d apart", d > 3)
    }

    @Test
    fun anEmptyTextHasNoSimHash() {
        assertNull(SimHash.of("  -- ,,  "))
    }

    @Test
    fun theOutletsNameIsCutFromTheEndOfATitle() {
        assertEquals("Fed holds interest rates steady", ComparableText.title("Fed holds interest rates steady - Reuters", "reuters.com"))
        assertEquals("Fed holds interest rates steady", ComparableText.title("Fed holds interest rates steady | AP News", "apnews.com"))
        assertEquals("Storm hits the coast tonight", ComparableText.title("Storm hits the coast tonight - CNN", "edition.cnn.com"))
        assertEquals("Storm hits the coast tonight", ComparableText.title("Storm hits the coast tonight | The Guardian", "theguardian.com", "The Guardian"))
        // A wire copy on two sites compares as one text once each site's name is cut.
        val a = SimHash.of(ComparableText.title("Fed holds interest rates steady - Reuters", "reuters.com"))!!
        val b = SimHash.of(ComparableText.title("Fed holds interest rates steady | Yahoo News", "news.yahoo.com"))!!
        assertEquals(0, SimHash.distance(a, b))
    }

    @Test
    fun aLastSegmentThatIsNotTheOutletStays() {
        assertEquals("Ukraine war: latest updates", ComparableText.title("Ukraine war: latest updates", "bbc.co.uk"))
        assertEquals("Breaking - Reuters", ComparableText.title("Breaking - Reuters", "reuters.com"))
        assertEquals("Markets rally on jobs data - breaking news", ComparableText.title("Markets rally on jobs data - breaking news", "news.yahoo.com"))
    }

    private val entities = EntityExtractor.bundled()

    // §9.3 step 3: same event needs a shared named entity.
    @Test
    fun aTitleCaseHeadlineYieldsOnlyItsNames() {
        assertEquals(setOf("senate"), entities.of("Senate Passes New Law On Housing", null))
    }

    @Test
    fun aRunOfNamesIsKeptWholeAndWordByWord() {
        assertEquals(setOf("joe", "biden", "joe biden", "beijing"), entities.of("Joe Biden's visit to Beijing", null))
    }

    @Test
    fun aCommaSplitsARun() {
        assertEquals(setOf("paris", "texas"), entities.of("Paris, Texas", null))
    }

    @Test
    fun acronymsAndCodesAreNamesButTopicsAndDatesAreNot() {
        assertEquals(setOf("us", "nato", "g7"), entities.of("US and NATO leaders meet at G7 on Monday about AI", null))
    }

    @Test
    fun theLeadAddsItsNames() {
        assertEquals(setOf("brazil", "porto alegre", "porto", "alegre"),
            entities.of("Floods displace thousands", "Rain in Porto Alegre, Brazil, forced evacuations."))
    }

    private val rules = SourceRules(
        tiers = mapOf(
            "PRIMARY" to listOf(".gov", "europa.eu"),
            // Listed before Tier 1 on purpose: the longest entry must win whatever order the owner wrote them in.
            "TIER_2" to listOf(".co.uk"),
            "TIER_1" to listOf("reuters.com", "bbc.co.uk", "nytimes.com"),
        ),
        opinionSegments = setOf("opinion", "commentisfree", "editorial"),
        wirePatterns = listOf("AP|\\(AP\\)|Associated Press|apnews\\.com", "Reuters|\\bReuters\\b|reuters\\.com", "AFP"),
    )

    // PIP-20: the owner's list decides; unknown domains are Tier 3.
    @Test
    fun theLongestMatchingEntryDecidesTheTier() {
        assertEquals("TIER_1", rules.tier("reuters.com"))
        assertEquals("TIER_1", rules.tier("uk.reuters.com"))
        assertEquals("PRIMARY", rules.tier("congress.gov"))
        assertEquals("PRIMARY", rules.tier("ec.europa.eu"))
        assertEquals("TIER_1", rules.tier("bbc.co.uk"))
        assertEquals("TIER_1", rules.tier("news.bbc.co.uk"))
        assertEquals("TIER_2", rules.tier("example.co.uk"))
        assertEquals("TIER_3", rules.tier("notreuters.com"))
        assertEquals("TIER_3", rules.tier("example.org"))
    }

    // PIP-12: opinion is recognised by its section.
    @Test
    fun anOpinionSectionIsRecognisedByAWholePathSegment() {
        assertTrue(rules.isOpinion("https://nytimes.com/2026/12/12/opinion/ai.html"))
        assertTrue(rules.isOpinion("https://theguardian.com/commentisfree/2026/dec/12/x"))
        assertFalse(rules.isOpinion("https://example.com/news/opinion-poll-shows-lead"))
        assertFalse(rules.isOpinion("https://example.com/world/story"))
    }

    // §9.3 step 5: the same wire attribution makes two articles one source.
    @Test
    fun aWireIsFoundInTheDomainOrTheText() {
        assertEquals("AP", rules.wireAttribution("apnews.com", "Storm hits coast"))
        assertEquals("AP", rules.wireAttribution("example.com", "WASHINGTON (AP) — The Senate passed"))
        assertEquals("Reuters", rules.wireAttribution("example.com", null, "By Reuters staff"))
        assertEquals("AFP", rules.wireAttribution("example.com", "Paris (afp) — strike"))
        assertNull(rules.wireAttribution("example.com", "An original report"))
    }

    @Test
    fun countriesAndLanguagesBecomeIsoCodes() {
        assertEquals("US", Countries.iso2("United States"))
        assertEquals("GB", Countries.iso2("United Kingdom"))
        assertEquals("CZ", Countries.iso2("Czech Republic"))
        assertEquals("DE", Countries.iso2("Germany"))
        assertNull(Countries.iso2("Atlantis"))
        assertNull(Countries.iso2(null))
        assertEquals("en", Languages.iso639("English"))
        assertEquals("es", Languages.iso639("Spanish"))
        assertNull(Languages.iso639("Klingon"))
    }

    // Production, 2026-12-18: "U.S. life expectancy hit another record high in 2025" named nothing, so its cluster
    // shared no name with the story on the same report, whose headlines write "US". Each value here was read
    // from the shipped function first.
    @Test
    fun aHeadlinesNamesAreReadHoweverTheyAreWritten() {
        fun single(title: String) = entities.ofHeadline(title).filter { ' ' !in it }.toSet()
        assertEquals("the plain reading, which the story check keeps", emptySet<String>(), entities.of("U.S. life expectancy hit another record high in 2025", null))
        assertEquals(setOf("us"), single("U.S. life expectancy hit another record high in 2025"))
        assertEquals(single("US life expectancy hit another record high in 2025"), single("U.S. life expectancy hit another record high in 2025"))
        assertEquals(setOf("gaza", "uk", "un"), single("U.K. and U.N. agree on aid for Gaza"))
        assertEquals(setOf("washington", "dc"), single("Rally in Washington, D.C. draws thousands"))
        assertEquals(setOf("usa", "us"), single("Made in the U.S.A."))
        // A hyphen between two words is read as a space as well.
        assertEquals(setOf("china", "us-china", "us"), single("U.S.-China trade deal signed"))
        assertEquals(setOf("india-eu", "delhi", "india", "eu"), single("India-EU trade deal signed in Delhi"))
        assertEquals(setOf("covid-19", "covid", "trump"), single("Covid-19 cases rise as anti-Trump rally grows"))
        // A lone abbreviation is not initials, and a headline that names nothing still names nothing.
        val plain = "St. Louis is No. 1 at 9 a.m., e.g. today"
        assertEquals(entities.of(plain, null), entities.ofHeadline(plain))
        assertEquals(plain, EntityExtractor.undotted(plain))
        assertEquals(emptySet<String>(), entities.ofHeadline("Floods displace thousands"))
        // These readings only add: this holds by how ofHeadline is built, and is stated here for the reader.
        for (title in listOf("U.S.-China trade deal signed", "India-EU trade deal signed in Delhi", "The U.S. Senate passes a budget")) {
            assertTrue(title, entities.ofHeadline(title).containsAll(entities.of(title, null)))
        }
    }

    // Production, 2026-12-19: two clusters on one day's sanctions on Cuba stood at 0.83 to each other and shared no
    // name as headlines were read, so the story was written twice in one run. Each value here was read from the
    // shipped function first.
    @Test
    fun aPlaceIsOneNameHoweverAHeadlineNamesIt() {
        fun places(title: String) = Places.named(EntityExtractor.undotted(title)).toList()
        assertEquals(listOf("cuba", "us"), places("Cuba's GDP collapses, US imposes new sanctions: What we know | Politics News"))
        assertEquals(listOf("us", "cuba"), places("United States Expands Sanctions Targeting Cuban Regime, Including State and Private Enterprises"))
        assertEquals(listOf("us", "cuba"), places("U.S. sanctions 11 entities and five people linked to the Cuban regime"))
        // The longer name is read: a region or a neighbour is not the country inside its name.
        assertEquals(listOf("south_sudan", "sudan"), places("South Sudanese refugees reach Sudan as Sudanese army advances"))
        assertEquals(listOf("latin_america", "us", "uk"), places("Latin American leaders meet Americans and Britons in Brussels"))
        assertEquals(
            listOf("papua_new_guinea", "guinea_bissau", "equatorial_guinea", "guinea"),
            places("Papua New Guinea and Guinea-Bissau sign pact with Equatorial Guinea; Guinea objects"),
        )
        assertEquals(listOf("ivory_coast", "saint_kitts", "un"), places("Côte d'Ivoire and St. Kitts and Nevis vote at the United Nations"))
        assertEquals(listOf("korea", "congo"), places("South Koreans and North Korean envoys meet in the Democratic Republic of the Congo"))
        assertEquals(listOf("south_africa"), places("South Africans vote in record numbers"))
        // The words of one name stand together: a semicolon between them makes two things of them.
        assertEquals(listOf("guinea"), places("Protests grow in Guinea; Bissau talks stall"))
        assertEquals(listOf("netherlands", "switzerland", "philippines", "uk"), places("Dutch, Swiss and Filipino nurses join UK's NHS"))
        // A name is matched as it is written: "us" and "turkey" in small letters are not places.
        assertEquals(emptyList<String>(), places("tell us more about turkey prices and china plates"))
        assertEquals(emptyList<String>(), places("Floods displace thousands"))
        // A headline's names hold its places beside what the plain reading gives.
        val title = "United States Expands Sanctions Targeting Cuban Regime, Including State and Private Enterprises"
        assertEquals(setOf("cuban"), entities.of(title, null))
        assertEquals(setOf("cuban", "us", "cuba"), entities.ofHeadline(title).filter { ' ' !in it }.toSet())
    }

    @Test
    fun thePlaceTableIsWellFormed() {
        val table = Places.table()
        assertTrue("${table.values.toSet().size} places", table.values.toSet().size >= 200)
        assertEquals(listOf("us", "us", "cuba", "netherlands", "kyrgyzstan"), listOf("United States", "American", "Cuban", "Dutch", "Kyrgyz").map { table[it] })
        // An id is one word, so it stays among the single-word names a cluster and a story are compared by.
        assertTrue(table.values.all { Regex("[a-z]+(_[a-z]+)*").matches(it) })
        // A name is written as a headline writes it: with a capital letter at its start.
        assertEquals(emptyList<String>(), table.keys.filterNot { it.first().isUpperCase() })
        // A line that is not "id = name, name", and a name listed twice, are refused when the file is read.
        fun refused(text: String) = runCatching { Places.parse(text) }.exceptionOrNull() is IllegalArgumentException
        assertEquals(mapOf("Cuba" to "cuba", "Cuban" to "cuba"), Places.parse("# a comment\ncuba = Cuba, Cuban\n"))
        assertTrue(refused("cuba = Cuba, Cuba"))
        assertTrue("a name belongs to one place only", refused("cuba = Cuba\nhaiti = Cuba"))
        assertTrue(refused("Cuba, Cuban"))
        assertTrue(refused("Cuba = Cuba"))
        assertTrue(refused("cuba = Cuba,, Cuban"))
    }

    // §9.3 step 5 counts outlets. A sub-site of a Tier 1 or Tier 2 outlet is that outlet, which is how its edition
    // in another language is stored. A primary source's hosts stay apart, and so does every host without a tier.
    @Test
    fun aSubSiteOfATieredOutletIsThatOutlet() {
        val rules = SourceRules.from(ConfigLoader.load("production"))
        assertEquals(
            listOf("euronews.com", "euronews.com", "euronews.com", "dw.com", "bbc.co.uk", "ec.europa.eu", "ecb.europa.eu", "1061fmtalk.iheart.com", "whitehouse.gov"),
            listOf("es.euronews.com", "ARABIC.Euronews.com", "euronews.com", "dw.com", "bbc.co.uk", "ec.europa.eu", "ecb.europa.eu", "1061fmtalk.iheart.com", "whitehouse.gov").map(rules::outlet),
        )
        // The outlet keeps the tier its sub-site had.
        assertEquals(listOf("TIER_2", "TIER_2"), listOf("es.euronews.com", rules.outlet("es.euronews.com")).map(rules::tier))
    }
}
