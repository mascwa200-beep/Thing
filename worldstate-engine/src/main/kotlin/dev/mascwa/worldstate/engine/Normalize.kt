package dev.mascwa.worldstate.engine

import java.net.URI
import java.net.URISyntaxException
import java.net.URLDecoder
import java.text.Normalizer
import java.util.Locale

/**
 * §9.3 step 1: one URL per article, whatever variant it was found under (PIP-04).
 *
 * The spec's rules — lowercase the host, drop `www.`, drop tracking parameters, drop the fragment,
 * normalise AMP and mobile variants — plus three of this engine's own, each because two spellings of one
 * address would otherwise count as two articles: `http` becomes `https`, a trailing slash goes, and the
 * remaining parameters are sorted.
 *
 * Only [canonical_url] is rewritten; the article keeps the address it was found under in `url`, so a
 * link is never sent somewhere the publisher did not put it.
 */
object CanonicalUrl {

    /** The canonical form of [raw], or null when it is not an http(s) address with a host. */
    fun of(raw: String, trackingParams: List<String>): String? {
        val uri = try {
            URI(raw.trim())
        } catch (e: URISyntaxException) {
            return null
        }
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        var host = uri.host?.lowercase()?.trimEnd('.')?.takeIf { it.isNotEmpty() } ?: return null
        var path = uri.rawPath.orEmpty()

        // Google's AMP cache: https://www-example-com.cdn.ampproject.org/c/s/www.example.com/path
        if (host.endsWith(".cdn.ampproject.org")) {
            AMP_CACHE.matchEntire(path)?.let { m ->
                host = m.groupValues[1].lowercase()
                path = m.groupValues[2]
            }
        }
        host = host.removePrefix("www.")
        // A mobile or AMP subdomain, but only on a host with a domain left after it: `m.co` stays.
        for (prefix in VARIANT_HOSTS) {
            if (host.startsWith(prefix) && host.count { it == '.' } >= 2) {
                host = host.removePrefix(prefix)
                break
            }
        }
        path = AMP_SEGMENT.replace(path, "")
        path = AMP_SUFFIX.replace(path, "")
        if (path.length > 1) path = path.trimEnd('/')
        if (path.isEmpty()) path = "/"

        val params = uri.rawQuery.orEmpty().split('&').filter { it.isNotEmpty() }.filterNot { param ->
            val name = decode(param.substringBefore('=')).lowercase()
            val value = decode(param.substringAfter('=', "")).lowercase()
            isTracking(name, trackingParams) || name == "amp" || (name == "outputtype" && value == "amp")
        }.sorted()
        val query = if (params.isEmpty()) "" else "?" + params.joinToString("&")
        val port = uri.port.takeIf { it != -1 && it != 80 && it != 443 }?.let { ":$it" }.orEmpty()
        return "https://$host$port$path$query"
    }

    /** The outlet's domain as stored: the canonical host, with no port. */
    fun domain(canonical: String): String = URI(canonical).host

    /** A configured name ending `*` matches as a prefix (`utm_*`); any other matches exactly. Case is ignored. */
    fun isTracking(name: String, trackingParams: List<String>): Boolean = trackingParams.any { p ->
        val pattern = p.lowercase()
        if (pattern.endsWith("*")) name.startsWith(pattern.dropLast(1)) else name == pattern
    }

    private fun decode(s: String): String = runCatching { URLDecoder.decode(s, Charsets.UTF_8) }.getOrDefault(s)

    private val AMP_CACHE = Regex("^/(?:c|v|i)(?:/s)?/([^/]+)(/.*)?$")
    private val AMP_SEGMENT = Regex("/amp(?=/|$)")
    private val AMP_SUFFIX = Regex("\\.amp(?=\\.html?$|$)")
    private val VARIANT_HOSTS = listOf("amp.", "m.", "mobile.")
}

/**
 * §9.3 step 2: a 64-bit SimHash of an article's normalised title and lead (PIP-05). Two texts within
 * Hamming distance 3 are copies of one text, and copies count as one source.
 *
 * Features are the words and the pairs of neighbouring words, so word order counts as well as
 * vocabulary. Each feature is hashed with FNV-1a and then mixed, because FNV alone spreads the low bits
 * of a short string poorly, and a SimHash needs every one of its 64 bits to be an even coin.
 */
object SimHash {

    fun of(text: String): Long? {
        val words = tokens(text)
        if (words.isEmpty()) return null
        val features = words + words.zipWithNext { a, b -> "$a $b" }
        val weights = IntArray(64)
        for (f in features) {
            val h = hash64(f)
            for (bit in 0 until 64) weights[bit] += if ((h ushr bit) and 1L == 1L) 1 else -1
        }
        var out = 0L
        for (bit in 0 until 64) if (weights[bit] > 0) out = out or (1L shl bit)
        return out
    }

    fun distance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    /** Lowercased words, with accents and compatibility forms folded, punctuation dropped. */
    fun tokens(text: String): List<String> =
        WORD.findAll(Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT))
            .map { it.value }.toList()

    private fun hash64(s: String): Long {
        var h = -0x340d631b7bdddcdbL // FNV-1a offset basis
        for (b in s.toByteArray(Charsets.UTF_8)) {
            h = h xor (b.toLong() and 0xff)
            h *= 0x100000001b3L
        }
        // splitmix64's finaliser.
        h = (h xor (h ushr 30)) * -0x40a7b892e31b1a47L
        h = (h xor (h ushr 27)) * -0x6b2fb644ecceee15L
        return h xor (h ushr 31)
    }

    private val WORD = Regex("[\\p{L}\\p{N}]+")
}

/**
 * The text an article is compared by: its title without the outlet's name tacked on the end, and its
 * lead. GDELT titles are the page's `<title>`, which usually ends " - Reuters" or " | AP News"; left in,
 * two outlets carrying one wire story look like two texts, and one outlet's unrelated stories look alike.
 *
 * Only a last segment that names the outlet is cut: it must contain the domain's own name (`reuters` for
 * reuters.com) or the configured outlet name, and the title must keep at least three words without it.
 */
object ComparableText {
    fun title(title: String, domain: String, outletName: String? = null): String {
        val m = SUFFIX.find(title) ?: return title.trim()
        val head = title.substring(0, m.range.first).trim()
        val tail = m.groupValues[1].lowercase(Locale.ROOT).replace(" ", "")
        // Every label of the host but the top-level one, so `edition.cnn.com` offers "cnn".
        val labels = domain.lowercase(Locale.ROOT).split('.').dropLast(1)
            .filter { it.length >= 3 && it !in GENERIC_LABELS }
        val names = labels + listOfNotNull(outletName?.lowercase(Locale.ROOT)?.replace(" ", ""))
        val namesOutlet = names.any { it.isNotEmpty() && tail.contains(it) }
        return if (namesOutlet && SimHash.tokens(head).size >= 3) head else title.trim()
    }

    fun of(title: String, lead: String?, domain: String, outletName: String? = null): String =
        listOfNotNull(title(title, domain, outletName), lead?.trim()?.takeIf { it.isNotEmpty() }).joinToString(". ")

    private val SUFFIX = Regex("\\s+[-|–—:]\\s+([^-|–—]{2,60})$")

    /** Host labels that name a section or a country, never an outlet: "Breaking news" is not news.yahoo.com. */
    private val GENERIC_LABELS = setOf(
        "www", "amp", "mobile", "news", "edition", "english", "world", "global", "online", "com", "org",
        "net", "gov", "int", "edu",
    )
}

/**
 * §9.3 step 3 asks that two articles share at least one named entity. With no tagger on the runner, an
 * entity here is a capitalised word that is not a plain English word, or an acronym, or a code like
 * "G7", together with each run of such words ("Joe Biden" gives "joe biden", "joe" and "biden").
 *
 * "Not a plain English word" is two lists built from the keyboard's word list
 * (tools/worldstate/build_common_words.py): the 5,000 most frequent words, and every other word that
 * never appears capitalised there. Between them they make this work on headlines, where the first word
 * and every word of a Title Case headline are capitalised whatever they are: "Senate Passes New Law"
 * yields only "senate", because the list also holds "Senate" as a name; "Floods Displace Thousands"
 * yields nothing.
 *
 * It costs some real names that are also common words ("House", "Bank", "Court"), which errs towards
 * keeping stories apart — the direction the 100-cluster spot-check rewards.
 */
class EntityExtractor(private val common: Set<String>, private val neverProper: Set<String> = emptySet()) {

    fun of(title: String, lead: String?): Set<String> {
        val out = LinkedHashSet<String>()
        for (text in listOfNotNull(title, lead)) {
            var run = ArrayList<String>()
            fun flush() {
                if (run.size > 1) out += run.joinToString(" ")
                run = ArrayList()
            }
            var last = -1
            for (m in TOKEN.findAll(text)) {
                val raw = m.value.removeSuffix("'s").removeSuffix("’s")
                // A run continues only across plain spaces: "Paris, Texas" is two entities.
                if (last >= 0 && text.substring(last, m.range.first).isNotBlank()) flush()
                last = m.range.last + 1
                if (isEntity(raw)) {
                    val key = raw.lowercase(Locale.ROOT)
                    out += key
                    run += key
                } else {
                    flush()
                }
            }
            flush()
        }
        return out
    }

    /**
     * The names of a headline, read however they are written: "U.S." is "US" as "U.K." is "UK", and a hyphen
     * between two words is read as a space as well, so "U.S.-China" and "India-EU" name both.
     *
     * [of] reads "U.S." as the letters U and S, which are no name, and "India-EU" as the one name "india-eu".
     * So a cluster whose headlines write "U.S." shared no name with a story whose headlines write "US" and was
     * never offered that story: production's second cluster on the life-expectancy report stood at 0.93 to the
     * story and was given to the writer four times (2026-12-18). Everything [of] reads is kept; these readings
     * only add to it. The story check still reads a draft with [of], so what it asks of a draft is unchanged.
     *
     * A place is read as one name however the headline names it ([Places]): "Cuba", "Cuban" and "Cubans" are
     * "cuba", and "US", "United States" and "American" are "us".
     */
    fun ofHeadline(title: String): Set<String> {
        val undotted = undotted(title)
        return of(title, null) + of(undotted, null) + of(HYPHEN_BETWEEN_WORDS.replace(undotted, " "), null) + Places.named(undotted)
    }

    fun isEntity(token: String): Boolean {
        if (token.length < 2 || !token[0].isUpperCase()) return false
        val lower = token.lowercase(Locale.ROOT)
        if (lower in STOP) return false
        val letters = token.filter { it.isLetter() }
        val acronym = letters.length in 2..6 && letters.all { it.isUpperCase() }
        val alphanumeric = token.any { it.isDigit() } && token.any { it.isLetter() }
        return acronym || alphanumeric || (lower !in common && lower !in neverProper)
    }

    companion object {
        private val TOKEN = Regex("[\\p{L}\\p{N}]+(?:[-'’][\\p{L}\\p{N}]+)*")
        private val DOTTED_INITIALS = Regex("(?<![\\p{L}\\p{N}])(?:\\p{Lu}\\.){2,}")

        private val HYPHEN_BETWEEN_WORDS = Regex("(?<=[\\p{L}\\p{N}])-(?=[\\p{L}\\p{N}])")

        /** "U.S." as "US": two or more capital letters, each with its full stop. A lone "St." or "No." is left alone. */
        fun undotted(text: String): String = DOTTED_INITIALS.replace(text) { it.value.replace(".", "") }

        /**
         * Capitalised words that are never an event's entity: dates, and the labels outlets put on
         * headlines. "AI" and "CEO" are here because they are topics and titles, not entities: two
         * unrelated stories about two companies' AI models would otherwise share one.
         */
        val STOP: Set<String> = setOf(
            "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday",
            "january", "february", "march", "april", "may", "june", "july", "august", "september",
            "october", "november", "december", "jan", "feb", "mar", "apr", "jun", "jul", "aug", "sep",
            "sept", "oct", "nov", "dec",
            "breaking", "live", "update", "updates", "watch", "video", "exclusive", "opinion",
            "analysis", "explainer", "factbox", "podcast", "newsletter", "photos", "editorial", "review",
            "ai", "ceo", "cfo", "tv", "gdp", "ipo", "faq", "q&a", "pm", "am",
        )

        /** The bundled word lists (tools/worldstate/build_common_words.py). */
        fun bundled(): EntityExtractor = EntityExtractor(words("common-words.txt"), words("never-proper-words.txt"))

        private fun words(name: String): Set<String> {
            val text = EntityExtractor::class.java.getResourceAsStream("/worldstate/$name")
                ?.use { it.readBytes().toString(Charsets.UTF_8) }
                ?: error("$name is missing from the engine's resources")
            return text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.toHashSet()
        }
    }
}

/**
 * Places as headlines name them (`worldstate/places.txt`): a country by its name, its adjective or its people.
 *
 * A cluster is offered a story only where their headlines share a name (DEV-11). "Cuba's GDP collapses, US imposes
 * new sanctions" names "cuba" and "us"; "United States Expands Sanctions Targeting Cuban Regime" named only
 * "cuban". The two clusters stood at 0.83 to each other, shared no name, and production wrote the story twice in
 * one run (2026-12-19). Here both name the places "cuba" and "us".
 *
 * A name is matched as the file writes it, capitals included: "US" is the country and "us" is not. Where one name
 * holds another the longer is read, so "South Sudanese" is not Sudan and "Latin American" is not the United States.
 * A plural in "s" is read as its singular. Used only by [EntityExtractor.ofHeadline].
 */
object Places {
    private class Name(val words: List<String>, val id: String)

    private val WORD = Regex("[\\p{L}\\p{N}]+")
    private val ID = Regex("[a-z]+(?:_[a-z]+)*")

    /** What may stand between two words of one name: "Guinea-Bissau", "Côte d'Ivoire", "St. Kitts". */
    private val GAP = Regex("[ \\-'’.]{1,2}")

    private val table: Map<String, String> by lazy {
        parse(
            Places::class.java.getResourceAsStream("/worldstate/places.txt")?.use { it.readBytes().toString(Charsets.UTF_8) }
                ?: error("places.txt is missing from the engine's resources"),
        )
    }
    private val byFirstWord: Map<String, List<Name>> by lazy {
        table.map { (written, id) -> Name(written.split(' '), id) }.groupBy { key(it.words.first()) }
            .mapValues { (_, names) -> names.sortedByDescending { it.words.size } }
    }

    /** What makes two words the same word: every letter and its case. "US" is the country; "us" and "Us" are not. */
    private fun key(word: String): String = word

    /** Every name of the file, its words joined by single spaces, with its place's id. */
    fun table(): Map<String, String> = table

    /** The ids of the places [text] names, in the order it names them. */
    fun named(text: String): Set<String> {
        val tokens = WORD.findAll(text).toList()
        val out = LinkedHashSet<String>()
        var i = 0
        while (i < tokens.size) {
            val word = tokens[i].value
            val name = byFirstWord[key(word)]?.firstOrNull { fits(it, tokens, i, text) }
                ?: word.takeIf { it.length > 3 && it.endsWith('s') }?.let { byFirstWord[key(it.dropLast(1))] }?.firstOrNull { it.words.size == 1 }
            if (name == null) { i++; continue }
            out += name.id
            i += name.words.size
        }
        return out
    }

    private fun fits(name: Name, tokens: List<MatchResult>, at: Int, text: String): Boolean {
        if (at + name.words.size > tokens.size) return false
        for (k in name.words.indices) {
            val token = tokens[at + k]
            val last = k == name.words.lastIndex
            val same = key(token.value) == key(name.words[k])
            val plural = last && k > 0 && key(token.value) == key(name.words[k] + "s")
            if (!same && !plural) return false
            if (k > 0 && !GAP.matches(text.substring(tokens[at + k - 1].range.last + 1, token.range.first))) return false
        }
        return true
    }

    /** Reads the file's text, and refuses a line that is not "id = name, name" and a name that is listed twice. */
    internal fun parse(text: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (line in text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }) {
            val id = line.substringBefore('=').trim()
            require('=' in line && ID.matches(id)) { "places.txt: not \"id = name, name\": $line" }
            val names = line.substringAfter('=').split(',').map { it.trim() }
            require(names.none { it.isEmpty() }) { "places.txt: a name is missing in: $line" }
            for (written in names) {
                val words = WORD.findAll(written).map { it.value }.toList()
                require(words.isNotEmpty()) { "places.txt: \"$written\" holds no word" }
                require(out.put(words.joinToString(" "), id) == null) { "places.txt: \"$written\" is listed twice" }
            }
        }
        return out
    }
}

/**
 * What the configuration says about an outlet: its tier (§9.4, PIP-20), whether an address is opinion
 * (PIP-12), and which wire service a story carries (§9.3 step 5).
 */
class SourceRules(
    tiers: Map<String, List<String>>,
    private val opinionSegments: Set<String>,
    wirePatterns: List<String>,
) {
    private val tierEntries: List<Pair<String, String>> = tiers.flatMap { (tier, domains) ->
        require(tier in TIERS) { "unknown tier $tier" }
        domains.map { it.lowercase(Locale.ROOT).trim() to tier }
    }.sortedByDescending { it.first.length }

    private val wires: List<Pair<String, List<Regex>>> = wirePatterns.mapNotNull { entry ->
        val parts = entry.split('|').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return@mapNotNull null
        val label = parts.first()
        val patterns = (if (parts.size == 1) listOf(Regex.escape(label)) else parts.drop(1))
            .map { Regex(it, RegexOption.IGNORE_CASE) }
        label to patterns
    }

    /**
     * The tier of [domain]. The longest matching entry wins, so `bbc.co.uk` can sit in Tier 1 while
     * `.co.uk` sits nowhere. An entry starting with a dot is a suffix (`.gov`); any other matches the
     * domain itself and its subdomains. Unknown domains are Tier 3 (PIP-20).
     */
    fun tier(domain: String): String {
        val d = domain.lowercase(Locale.ROOT)
        for ((key, tier) in tierEntries) {
            val hit = if (key.startsWith(".")) d.endsWith(key) else d == key || d.endsWith(".$key")
            if (hit) return tier
        }
        return "TIER_3"
    }

    /**
     * The Tier 1 and Tier 2 entries that are an outlet's own address, the longest first. A suffix entry (`.gov`)
     * and a primary source's entry name a family of institutions, not one outlet.
     */
    private val outlets: List<String> = tiers.filterKeys { it == "TIER_1" || it == "TIER_2" }.values.flatten()
        .map { it.lowercase(Locale.ROOT).trim() }.filter { !it.startsWith(".") }.sortedByDescending { it.length }

    /**
     * The outlet a host belongs to, which is how an article is stored and its source counted (§9.3 step 5). A
     * sub-site of a Tier 1 or Tier 2 outlet is that outlet: `es.euronews.com` is Euronews in Spanish, and an
     * outlet's report in another language is no second source beside its own (U-30: such reports corroborate).
     * Every other host is its own outlet. A primary source's hosts stay apart: the European Central Bank and the
     * Commission both stand under `europa.eu`, and they are two sources.
     */
    fun outlet(host: String): String {
        val h = host.lowercase(Locale.ROOT)
        return outlets.firstOrNull { h.endsWith(".$it") } ?: h
    }

    /** Whether a path segment of [url] names an opinion section. */
    fun isOpinion(url: String): Boolean {
        val path = runCatching { URI(url).rawPath }.getOrNull().orEmpty().lowercase(Locale.ROOT)
        return path.split('/').any { it in opinionSegments }
    }

    /** The first wire service whose pattern matches the domain or any of [texts], or null. */
    fun wireAttribution(domain: String, vararg texts: String?): String? {
        val haystacks = listOf(domain) + texts.filterNotNull()
        return wires.firstOrNull { (_, patterns) -> patterns.any { p -> haystacks.any { p.containsMatchIn(it) } } }?.first
    }

    companion object {
        val TIERS = listOf("PRIMARY", "TIER_1", "TIER_2", "TIER_3")
    }
}

/** GDELT names a source's country in English; the schema stores ISO 3166 alpha-2. */
object Countries {
    private val byName: Map<String, String> = buildMap {
        for (code in Locale.getISOCountries()) put(Locale("", code).getDisplayCountry(Locale.ENGLISH).lowercase(Locale.ROOT), code)
        // GDELT's spellings where they differ from Java's.
        putAll(
            mapOf(
                "czech republic" to "CZ", "burma" to "MM", "ivory coast" to "CI", "cote d'ivoire" to "CI",
                "macedonia" to "MK", "swaziland" to "SZ", "vatican city" to "VA", "palestine" to "PS",
                "occupied palestinian territory" to "PS", "south korea" to "KR", "north korea" to "KP",
                "russia" to "RU", "iran" to "IR", "syria" to "SY", "laos" to "LA", "vietnam" to "VN",
                "taiwan" to "TW", "bolivia" to "BO", "venezuela" to "VE", "tanzania" to "TZ",
                "democratic republic of the congo" to "CD", "republic of the congo" to "CG",
                "the bahamas" to "BS", "the gambia" to "GM", "united states" to "US", "united kingdom" to "GB",
                "hong kong" to "HK", "macau" to "MO", "east timor" to "TL", "kosovo" to "XK",
            ),
        )
    }

    fun iso2(name: String?): String? = name?.trim()?.lowercase(Locale.ROOT)?.let { byName[it] }
}

/** GDELT names a language in English; the schema stores the ISO 639-1 code where there is one. */
object Languages {
    private val byName: Map<String, String> = Locale.getISOLanguages().associateBy {
        Locale(it).getDisplayLanguage(Locale.ENGLISH).lowercase(Locale.ROOT)
    }

    fun iso639(name: String?): String? = name?.trim()?.lowercase(Locale.ROOT)?.let { byName[it] }
}
