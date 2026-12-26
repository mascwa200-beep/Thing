package dev.mascwa.pulse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The writes an app owes to disk when it leaves the screen must not end with the screen.
 *
 * ⚠️ **This shipped for four months, and it was most of what the phone ever reported.**
 * `MainActivity.onStop` wrote its twenty stores from `lifecycleScope`. That scope is cancelled when the
 * Activity is destroyed, and an Activity that is closed outright, not just hidden, is stopped and destroyed
 * in one pass of the main thread. The write in flight was cancelled, and every write after it was refused
 * before it began. Each store's `flushNow` first cancels the store's own timed write, so nothing was left
 * to write what the last seconds had changed until the next change. That was lost only when the process
 * died first; it was reported every time.
 *
 * On 24 Dec 2026 the `debug-reports` branch held 782 reports, and 756 of them were this one: "flush.<store>:
 * Job was cancelled ... could not be written to disk", from 41 builds, 2066 (27 Aug 2026) to 2262. Every
 * one of the 744 that say what the app was doing was recorded within 0.2 s of its leaving the screen. Ten
 * came from the standalone nutrition app, which saved in the same way.
 *
 * The rule is read from the source, because nothing on the JVM can destroy an Activity. The readers are pure
 * functions over text, so they are proven on fixtures here as well as run over the real files.
 */
class OnStopWritesOutliveTheScreenTest {

    private val lcars = File("src/main/java/dev/mascwa/pulse/MainActivity.kt")
    private val nutrition = File("../nutrition/src/main/java/dev/mascwa/nutrition/MainActivity.kt")

    /** The body of `onStop` in [source] without its comments, or null when there is none. */
    private fun onStop(source: String): String? {
        val start = source.indexOf("override fun onStop()")
        val open = if (start < 0) -1 else source.indexOf('{', start)
        if (open < 0) return null
        // Comments are not code: the ones in `onStop` name the scope they warn against.
        val code = source.substring(open).lines().joinToString("\n") { it.substringBefore("//") }
        var depth = 0
        for ((i, c) in code.withIndex()) {
            if (c == '{') depth++
            if (c == '}' && --depth == 0) return code.substring(0, i + 1)
        }
        return null
    }

    /** What is wrong with the scope `onStop` launches on, as [body] has it. */
    private fun scopeFaults(body: String): List<String> {
        val out = ArrayList<String>()
        if (!Regex("""\bappScope\s*\.launch\(""").containsMatchIn(body)) out += "the writes are not launched on the application's scope"
        if ("lifecycleScope" in body) out += "onStop uses lifecycleScope, which ends when the Activity is destroyed"
        return out
    }

    /** What is wrong with LCARS's `onStop` written as [source]; empty when nothing is. */
    private fun faults(source: String): List<String> {
        val body = onStop(source) ?: return listOf("there is no onStop")
        val out = ArrayList(scopeFaults(body))
        val launch = Regex("""\bappScope\s*\.launch\(""").find(body)?.range?.first ?: -1
        val writes = Regex("""flush\("(\w+)"\)""").findAll(body).toList()
        if (writes.size < STORES) out += "onStop writes ${writes.size} stores, not the $STORES it owes"
        if (launch >= 0 && writes.any { it.range.first < launch }) out += "a store is written outside the launched block"
        val install = body.indexOf("commitPendingInstall()")
        if (install < 0 || (writes.isNotEmpty() && install < writes.last().range.first)) {
            out += "the pending install is not committed after the last write"
        }
        return out
    }

    /** What is wrong with the nutrition app's `onStop` written as [source]; empty when nothing is. */
    private fun nutritionFaults(source: String): List<String> {
        val body = onStop(source) ?: return listOf("there is no onStop")
        val out = ArrayList(scopeFaults(body))
        val write = body.indexOf("flushAll()")
        val install = body.indexOf(".install()")
        if (write < 0) out += "onStop does not write the stores"
        if (write >= 0 && install in 0 until write) out += "the install is committed before the stores are written"
        return out
    }

    @Test
    fun theRealOnStopWritesOnTheApplicationsScope() {
        assertTrue("run from the app module: ${lcars.absolutePath}", lcars.isFile)
        assertEquals(emptyList<String>(), faults(lcars.readText()))
    }

    @Test
    fun theNutritionAppsOnStopDoesToo() {
        assertTrue("the nutrition app's sources: ${nutrition.absolutePath}", nutrition.isFile)
        assertEquals(emptyList<String>(), nutritionFaults(nutrition.readText()))
    }

    @Test
    fun theReaderSeesEachWayOfGettingItWrong() {
        val right = "app.appScope.launch(Dispatchers.Main.immediate)"
        fun onStop(launch: String, writes: Int = STORES, tail: String = "commitPendingInstall()") = buildString {
            append("override fun onStop() {\n    $launch {\n")
            repeat(writes) { append("        flush(\"store$it\") { store$it.flushNow() }\n") }
            append("        $tail\n    }\n    super.onStop()\n}\n")
        }
        assertEquals(emptyList<String>(), faults(onStop(right)))
        assertEquals(
            listOf(
                "the writes are not launched on the application's scope",
                "onStop uses lifecycleScope, which ends when the Activity is destroyed",
            ),
            faults(onStop("lifecycleScope.launch")),
        )
        assertEquals(
            listOf("onStop writes ${STORES - 1} stores, not the $STORES it owes"),
            faults(onStop(right, writes = STORES - 1)),
        )
        assertEquals(listOf("the pending install is not committed after the last write"), faults(onStop(right, tail = "")))
        assertEquals(
            listOf("a store is written outside the launched block"),
            faults("override fun onStop() {\n    flush(\"early\") { early.flushNow() }\n" + onStop(right).substringAfter("{\n")),
        )
        assertEquals(listOf("there is no onStop"), faults("class MainActivity"))
        // A comment may name the scope it warns against; code after the function is not the function.
        assertEquals(emptyList<String>(), faults(onStop(right).replace("super.onStop()", "super.onStop() // not lifecycleScope")))
        assertEquals(emptyList<String>(), faults(onStop(right) + "fun later() { lifecycleScope.launch { } }\n"))
    }

    @Test
    fun theNutritionReaderSeesEachWayOfGettingItWrong() {
        fun onStop(launch: String, block: String) = "override fun onStop() {\n    super.onStop()\n    $launch {\n        $block\n    }\n}\n"
        val right = "(application as NutritionApplication).appScope.launch(Dispatchers.Main.immediate)"
        val block = "container.flushAll()\n        if (container.updates.hasDownload) { container.updates.install() }"
        assertEquals(emptyList<String>(), nutritionFaults(onStop(right, block)))
        assertEquals(
            listOf(
                "the writes are not launched on the application's scope",
                "onStop uses lifecycleScope, which ends when the Activity is destroyed",
            ),
            nutritionFaults(onStop("lifecycleScope.launch", block)),
        )
        assertEquals(
            listOf("the install is committed before the stores are written"),
            nutritionFaults(onStop(right, "container.updates.install()\n        container.flushAll()")),
        )
        assertEquals(listOf("onStop does not write the stores"), nutritionFaults(onStop(right, "container.updates.install()")))
    }

    private companion object {
        /** The stores LCARS's `onStop` owes a write: the count in `MainActivity` when this was written. */
        const val STORES = 20
    }
}
