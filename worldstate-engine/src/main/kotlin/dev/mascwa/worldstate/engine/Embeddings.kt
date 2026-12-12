package dev.mascwa.worldstate.engine

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.LongBuffer
import java.nio.file.Files
import java.nio.file.Path
import java.text.Normalizer
import java.time.Duration
import kotlin.math.sqrt

/**
 * BERT's uncased WordPiece tokenizer, as `sentence-transformers/all-MiniLM-L6-v2` was trained with: its
 * `tokenizer.json` is a BertNormalizer (clean the text, space out CJK ideographs, strip accents, then
 * lowercase), a BertPreTokenizer (split on spaces, every punctuation mark a token of its own) and WordPiece
 * with `##` continuations, at most 100 characters a word and 128 tokens a text.
 *
 * Written out rather than taken from a library because the only Java one is a native binding, and the
 * engine already carries one native runtime. It is checked token for token against Hugging Face's own
 * tokenizer (EmbeddingsTest, fixtures from tools/worldstate/make_embedding_fixtures.py).
 *
 * The Rust library's punctuation and format classes come from Unicode 9.0. In the Supplemental Punctuation
 * block that means nothing after U+2E44 is punctuation, and this follows it; a mark added since in another
 * script's block is still split or dropped here and not there. Headlines rarely carry one. An unassigned
 * character is kept by both and becomes [UNK].
 */
class WordPiece(private val vocab: Map<String, Int>, private val maxTokens: Int = 128) {
    private val unk = vocab.getValue("[UNK]")
    private val cls = vocab.getValue("[CLS]")
    private val sep = vocab.getValue("[SEP]")

    /** The token IDs for [text], [CLS] first and [SEP] last, at most [maxTokens] in all. */
    fun ids(text: String): LongArray {
        val pieces = ArrayList<Int>()
        for (word in basic(text)) {
            pieces += wordPiece(word)
            if (pieces.size >= maxTokens - 2) break
        }
        val body = pieces.take(maxTokens - 2)
        return LongArray(body.size + 2).also { out ->
            out[0] = cls.toLong()
            body.forEachIndexed { i, id -> out[i + 1] = id.toLong() }
            out[out.size - 1] = sep.toLong()
        }
    }

    /** The normaliser and the pre-tokenizer, in the library's order, one code point at a time. */
    fun basic(text: String): List<String> {
        val cleaned = StringBuilder(text.length + 8)
        text.codePoints().forEach { cp ->
            when {
                cp == 0 || cp == 0xFFFD || isOther(cp) -> {}
                isWhitespace(cp) -> cleaned.append(' ')
                isCjk(cp) -> cleaned.append(' ').appendCodePoint(cp).append(' ')
                else -> cleaned.appendCodePoint(cp)
            }
        }
        // Accents go before lowercasing, and lowercasing is per character with no context, as in Rust's
        // char::to_lowercase: a final capital sigma becomes σ, never ς.
        val lowered = StringBuilder(cleaned.length)
        Normalizer.normalize(cleaned, Normalizer.Form.NFD).codePoints().forEach { cp ->
            when {
                Character.getType(cp) == Character.NON_SPACING_MARK.toInt() -> {}
                cp < 0x80 -> lowered.append(Character.toLowerCase(cp.toChar()))
                else -> lowered.append(String(Character.toChars(cp)).lowercase())
            }
        }
        val out = ArrayList<String>()
        for (token in lowered.split(' ')) {
            if (token.isEmpty()) continue
            val current = StringBuilder()
            token.codePoints().forEach { cp ->
                if (isPunctuation(cp)) {
                    if (current.isNotEmpty()) { out += current.toString(); current.setLength(0) }
                    out += String(Character.toChars(cp))
                } else {
                    current.appendCodePoint(cp)
                }
            }
            if (current.isNotEmpty()) out += current.toString()
        }
        return out
    }

    /**
     * Longest match first. The vocabulary holds no character outside the Basic Multilingual Plane, so a
     * candidate that splits a surrogate pair simply never matches, and a word holding such a character
     * ends as [UNK], as in the library.
     */
    private fun wordPiece(word: String): List<Int> {
        if (word.codePointCount(0, word.length) > MAX_WORD_CHARS) return listOf(unk)
        val out = ArrayList<Int>()
        var start = 0
        while (start < word.length) {
            var end = word.length
            var found: Int? = null
            while (start < end) {
                val id = vocab[(if (start > 0) "##" else "") + word.substring(start, end)]
                if (id != null) { found = id; break }
                end--
            }
            if (found == null) return listOf(unk)
            out += found
            start = end
        }
        return out
    }

    companion object {
        private const val MAX_WORD_CHARS = 100

        /** The bundled vocabulary of `all-MiniLM-L6-v2` (resources/worldstate/minilm, Apache-2.0). */
        fun bundled(maxTokens: Int = 128): WordPiece {
            val stream = WordPiece::class.java.getResourceAsStream("/worldstate/minilm/vocab.txt")
                ?: error("The tokenizer's vocabulary is missing from the engine's resources.")
            val lines = stream.bufferedReader(Charsets.UTF_8).use { it.readLines() }
            return WordPiece(lines.withIndex().associate { (i, w) -> w to i }, maxTokens)
        }

        /**
         * Controls, format characters, private use and lone surrogates, except the three controls that count
         * as spaces. Unassigned code points stay: the library keeps them (they end as [UNK]).
         */
        private fun isOther(cp: Int): Boolean {
            if (cp == '\t'.code || cp == '\n'.code || cp == '\r'.code) return false
            return when (Character.getType(cp)) {
                Character.CONTROL.toInt(), Character.FORMAT.toInt(), Character.PRIVATE_USE.toInt(),
                Character.SURROGATE.toInt() -> true
                else -> false
            }
        }

        private fun isWhitespace(cp: Int): Boolean =
            cp == '\t'.code || cp == '\n'.code || cp == '\r'.code || Character.isWhitespace(cp) || Character.isSpaceChar(cp)

        private fun isPunctuation(cp: Int): Boolean {
            if (cp in 33..47 || cp in 58..64 || cp in 91..96 || cp in 123..126) return true
            if (cp in 0x2E45..0x2E7F) return false // assigned after Unicode 9.0: not punctuation to the library
            return when (Character.getType(cp)) {
                Character.CONNECTOR_PUNCTUATION.toInt(), Character.DASH_PUNCTUATION.toInt(),
                Character.START_PUNCTUATION.toInt(), Character.END_PUNCTUATION.toInt(),
                Character.INITIAL_QUOTE_PUNCTUATION.toInt(), Character.FINAL_QUOTE_PUNCTUATION.toInt(),
                Character.OTHER_PUNCTUATION.toInt() -> true
                else -> false
            }
        }

        /** The CJK ideograph blocks BERT spaces out; kana and hangul are not among them. */
        private fun isCjk(cp: Int): Boolean =
            cp in 0x4E00..0x9FFF || cp in 0x3400..0x4DBF || cp in 0x20000..0x2A6DF || cp in 0x2A700..0x2B73F ||
                cp in 0x2B740..0x2B81F || cp in 0x2B820..0x2CEAF || cp in 0xF900..0xFAFF || cp in 0x2F800..0x2FA1F
    }
}

/**
 * Sentence embeddings on the runner (§9.3 step 3, DEV-04): `all-MiniLM-L6-v2` through ONNX Runtime,
 * mean-pooled over the attention mask and scaled to unit length, so cosine similarity is a dot product.
 */
class Embedder private constructor(
    private val env: OrtEnvironment,
    private val session: OrtSession,
    private val tokenizer: WordPiece,
) : AutoCloseable {

    /** One unit vector per text, in order. Texts are run [batch] at a time, padded to the longest. */
    fun embed(texts: List<String>, batch: Int = 32): List<FloatArray> = texts.chunked(batch).flatMap { embedBatch(it) }

    private fun embedBatch(texts: List<String>): List<FloatArray> {
        val ids = texts.map { tokenizer.ids(it) }
        val width = ids.maxOf { it.size }
        val n = ids.size
        val input = LongArray(n * width)
        val mask = LongArray(n * width)
        ids.forEachIndexed { row, tokens ->
            tokens.forEachIndexed { col, id ->
                input[row * width + col] = id
                mask[row * width + col] = 1
            }
        }
        val shape = longArrayOf(n.toLong(), width.toLong())
        OnnxTensor.createTensor(env, LongBuffer.wrap(input), shape).use { inputIds ->
            OnnxTensor.createTensor(env, LongBuffer.wrap(mask), shape).use { attention ->
                OnnxTensor.createTensor(env, LongBuffer.wrap(LongArray(n * width)), shape).use { types ->
                    val feed = mapOf("input_ids" to inputIds, "attention_mask" to attention, "token_type_ids" to types)
                    session.run(feed).use { result ->
                        val output = result.get("last_hidden_state").orElseGet { result.get(0) }
                        @Suppress("UNCHECKED_CAST")
                        val hidden = output.value as Array<Array<FloatArray>>
                        return List(n) { row -> pool(hidden[row], ids[row].size) }
                    }
                }
            }
        }
    }

    /** The mean of the real tokens' vectors; padding sits after them and is left out. */
    private fun pool(tokens: Array<FloatArray>, length: Int): FloatArray {
        val dim = tokens[0].size
        val out = FloatArray(dim)
        for (t in 0 until length) for (d in 0 until dim) out[d] += tokens[t][d]
        for (d in 0 until dim) out[d] /= length
        return normalised(out)
    }

    override fun close() {
        session.close()
    }

    companion object {
        const val DIMENSIONS = 384

        /**
         * The embedder, or null when [dir] has no `model.onnx`. The workflow downloads the model at a pinned
         * revision and checks its hash; the vocabulary is bundled.
         */
        fun open(dir: Path?): Embedder? {
            val model = dir?.resolve("model.onnx")?.takeIf { Files.isRegularFile(it) } ?: return null
            val env = OrtEnvironment.getEnvironment()
            val session = OrtSession.SessionOptions().use { options ->
                options.setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 4))
                env.createSession(model.toString(), options)
            }
            return Embedder(env, session, WordPiece.bundled())
        }

        fun normalised(v: FloatArray): FloatArray {
            var sum = 0.0
            for (x in v) sum += x.toDouble() * x
            val norm = sqrt(sum).toFloat()
            if (norm > 0f) for (i in v.indices) v[i] /= norm
            return v
        }

        /** Dot product: the cosine similarity of two unit vectors. */
        fun cosine(a: FloatArray, b: FloatArray): Float {
            var s = 0f
            for (i in a.indices) s += a[i] * b[i]
            return s
        }

        /** Half-precision floats, little-endian: 768 bytes a vector instead of 1,536. */
        fun encode(v: FloatArray): ByteArray {
            val buf = ByteBuffer.allocate(v.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (x in v) buf.putShort(java.lang.Float.floatToFloat16(x))
            return buf.array()
        }

        fun decode(bytes: ByteArray): FloatArray {
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            return FloatArray(bytes.size / 2) { java.lang.Float.float16ToFloat(buf.getShort()) }
        }
    }
}

/**
 * §9.3 step 3: a vector for each article that has none, from its title and lead (the outlet's name taken
 * off the title, as for SimHash). Only articles fetched within the attach window are worth a vector: older
 * ones can no longer join a cluster.
 *
 * Skipped, saying so, when the model is not on the runner; clustering then works from SimHash copies
 * alone, and its counts say so.
 */
class EmbedJob(private val embedder: Embedder?, private val batch: Int = 64) : Job {
    override fun run(context: JobContext): JobResult {
        val e = embedder ?: return JobResult(
            skipped = "The embedding model is not on this runner (WORLDSTATE_MODEL_DIR), so nothing was embedded.",
        )
        val window = Duration.ofDays(context.config.intOr(7, "pipeline", "attach_window_days").toLong())
        val since = Utc.format(context.now().minus(window))
        val rows = context.store.query(
            "SELECT id, title, lead, outlet_domain, outlet_name FROM source_article " +
                "WHERE embedding IS NULL AND fetched_at >= ? ORDER BY fetched_at, id",
            since,
        ) { Pending(it.getString(1), ComparableText.of(it.getString(2), it.getString(3), it.getString(4), it.getString(5))) }
        var embedded = 0L
        for (chunk in rows.chunked(batch)) {
            if (context.expired()) break
            val vectors = e.embed(chunk.map { it.text }, batch)
            context.store.transaction {
                chunk.zip(vectors).forEach { (row, v) ->
                    context.store.execute("UPDATE source_article SET embedding = ? WHERE id = ?", Embedder.encode(v), row.id)
                }
            }
            embedded += chunk.size
        }
        val counts = sortedMapOf("embedded" to embedded)
        if (rows.size > embedded) counts["deferred"] = rows.size - embedded
        return JobResult(counts)
    }

    private class Pending(val id: String, val text: String)
}
