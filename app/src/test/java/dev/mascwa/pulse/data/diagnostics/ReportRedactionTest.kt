package dev.mascwa.pulse.data.diagnostics

import dev.mascwa.pulse.testing.SourceGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Crash reports go to a public branch of a public repository, so what they say about the owner is
 * held here. That covers both the redaction rule and the two places it has to be wired in.
 */
class ReportRedactionTest {

    @Test
    fun aConversationNeverReachesAReport() {
        val said = "meet me at the clinic on Tuesday"
        for (direction in listOf("chat-in", "chat-out")) {
            val shown = ReportRedaction.activityLabel(direction, said)
            assertFalse(shown, shown.contains("clinic"))
            assertEquals("(withheld, ${said.length} characters)", shown)
        }
    }

    @Test
    fun aToolKeepsItsNameAndOutcomeButNeverItsArguments() {
        assertEquals("web: ok (arguments withheld)", ReportRedaction.activityLabel("tool", "web(cheap flights to Lisbon): ok"))
        assertEquals(
            "finding: error (arguments withheld)",
            ReportRedaction.activityLabel("tool", "finding([device] battery health): error"),
        )
        // An argument can carry the very text that ends a label, and can run over lines.
        assertEquals(
            "web: ok (arguments withheld)",
            ReportRedaction.activityLabel("tool", "web(what does \"x): ok\" mean\nin a log): ok"),
        )
        // With the verbose log off there are no arguments, and nothing to withhold.
        assertEquals("web: ok", ReportRedaction.activityLabel("tool", "web: ok"))
    }

    @Test
    fun aToolLabelOfAnyOtherShapeIsWithheldWhole() {
        val odd = "web cheap flights to Lisbon"
        assertEquals("(withheld, ${odd.length} characters)", ReportRedaction.activityLabel("tool", odd))
    }

    @Test
    fun theOperationalCategoriesAreReportedWordForWord() {
        for (category in ReportRedaction.VERBATIM) {
            assertEquals(category, "blocked cleartext egress to example.org", ReportRedaction.activityLabel(category, "blocked cleartext egress to example.org"))
        }
    }

    @Test
    fun aCategoryNobodyHasCheckedIsWithheldByDefault() {
        assertEquals("(withheld, 5 characters)", ReportRedaction.activityLabel("search", "kayak"))
        assertEquals("(withheld, 0 characters)", ReportRedaction.activityLabel("", ""))
    }

    /** The rule is worth nothing if the report is built without it. */
    @Test
    fun theUploaderSendsEveryActivityLabelThroughTheRedaction() {
        val src = SourceGate.stripComments(source("src/main/java/dev/mascwa/pulse/data/diagnostics/DebugUploader.kt"))
        assertTrue(
            "DebugUploader no longer routes activity labels through ReportRedaction.activityLabel",
            src.contains("ReportRedaction.activityLabel(it.category, it.label)"),
        )
        assertFalse("DebugUploader appends a raw activity label", Regex("""append\(\s*it\.label\s*\)""").containsMatchIn(src))
    }

    /**
     * This process's logcat lines are copied into the same reports, so spoken words must not be written
     * there either. Saying how much was heard is enough to debug the recogniser. The sweep covers the
     * whole app, because the next thing that listens may not live in the assistant's package.
     */
    @Test
    fun spokenWordsAreNeverWrittenToLogcat() {
        val dir = File("src/main/java")
        assertTrue("run from the app module: ${dir.absolutePath} is missing", dir.isDirectory)
        val files = SourceGate.kotlinFilesUnder(dir)
        // Self-check: the sweep must reach the voice service, or "no leaks" would mean nothing.
        assertTrue(files.map { it.name }.toString(), files.any { it.name == "ActiveMatrixService.kt" })
        val leaks = files.flatMap { file ->
            SourceGate.stripComments(file.readText()).lines()
                .filter { it.contains("Log.") && WORDS.containsMatchIn(it) }
                .map { "${file.name}: ${it.trim()}" }
        }
        assertTrue(leaks.joinToString("\n"), leaks.isEmpty())
    }

    private companion object {
        /**
         * In this app these names hold what somebody said, or a transcript of it. Their length may be
         * logged, as `${text.length}`; their words may not, braced or bare.
         */
        val WORDS = Regex(
            """\$(?:\{(?:text|cleaned|transcript|prompt|query|command|said|utterance|heard|spoken)\b(?!\.length\b)|(?:text|cleaned|transcript|prompt|query|command|said|utterance|heard|spoken)\b)""",
        )
    }

    private fun source(path: String): String {
        val file = File(path)
        assertTrue("run from the app module: ${file.absolutePath} is missing", file.isFile)
        return file.readText()
    }
}
