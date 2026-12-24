package dev.mascwa.pulse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The writes the app owes to disk when it leaves the screen must not end with the screen.
 *
 * ⚠️ **This shipped, and the owner's phone reported it.** `MainActivity.onStop` wrote its twenty stores
 * from `lifecycleScope`. That scope is cancelled when the Activity is destroyed, and closing the app from
 * the recents list destroys it within milliseconds of `onStop`. Every write still queued was cancelled
 * where it stood, and build 2262 reported each as "could not be written to disk" on 21 and 23 Dec 2026:
 * runs of stores from one point of the list to its end, all at one timestamp, each with
 * `Job was cancelled`. What those stores buffer is the diary, the assistant's memory, the health record
 * and the Oracle's learning, none of which can be fetched again.
 *
 * The rule is read from the source, because nothing on the JVM can destroy an Activity. The reader is a
 * pure function over text, so it is proven on fixtures here as well as run over the real file.
 */
class OnStopWritesOutliveTheScreenTest {

    private val activity = File("src/main/java/dev/mascwa/pulse/MainActivity.kt")

    /** What is wrong with an `onStop` written as [source]; empty when nothing is. */
    private fun faults(source: String): List<String> {
        val start = source.indexOf("override fun onStop()")
        if (start < 0) return listOf("there is no onStop")
        val end = source.indexOf("super.onStop()", start)
        if (end < 0) return listOf("onStop never calls super.onStop()")
        // Comments are not code: the one in `onStop` names the scope it warns against.
        val body = source.substring(start, end).lines().joinToString("\n") { it.substringBefore("//") }
        val out = ArrayList<String>()
        val launch = body.indexOf("app.appScope.launch(")
        if (launch < 0) out += "the writes are not launched on the application's scope"
        if ("lifecycleScope" in body) out += "onStop uses lifecycleScope, which ends when the Activity is destroyed"
        val writes = Regex("""flush\("(\w+)"\)""").findAll(body).toList()
        if (writes.size < STORES) out += "onStop writes ${writes.size} stores, not the $STORES it owes"
        if (launch >= 0 && writes.any { it.range.first < launch }) out += "a store is written outside the launched block"
        val install = body.indexOf("commitPendingInstall()")
        if (install < 0 || (writes.isNotEmpty() && install < writes.last().range.first)) {
            out += "the pending install is not committed after the last write"
        }
        return out
    }

    @Test
    fun theRealOnStopWritesOnTheApplicationsScope() {
        assertTrue("run from the app module: ${activity.absolutePath}", activity.isFile)
        assertEquals(emptyList<String>(), faults(activity.readText()))
    }

    @Test
    fun theReaderSeesEachWayOfGettingItWrong() {
        fun onStop(launch: String, writes: Int = STORES, tail: String = "commitPendingInstall()") = buildString {
            append("override fun onStop() {\n    $launch {\n")
            repeat(writes) { append("        flush(\"store$it\") { store$it.flushNow() }\n") }
            append("        $tail\n    }\n    super.onStop()\n}\n")
        }
        assertEquals(emptyList<String>(), faults(onStop("app.appScope.launch(Dispatchers.Main.immediate)")))
        assertEquals(
            listOf(
                "the writes are not launched on the application's scope",
                "onStop uses lifecycleScope, which ends when the Activity is destroyed",
            ),
            faults(onStop("lifecycleScope.launch")),
        )
        assertEquals(
            listOf("onStop writes 19 stores, not the $STORES it owes"),
            faults(onStop("app.appScope.launch(Dispatchers.Main.immediate)", writes = STORES - 1)),
        )
        assertEquals(
            listOf("the pending install is not committed after the last write"),
            faults(onStop("app.appScope.launch(Dispatchers.Main.immediate)", tail = "")),
        )
        assertEquals(
            listOf("a store is written outside the launched block"),
            faults("override fun onStop() {\n    flush(\"early\") { early.flushNow() }\n" + onStop("app.appScope.launch(Dispatchers.Main.immediate)").substringAfter("{\n")),
        )
        assertEquals(listOf("there is no onStop"), faults("class MainActivity"))
    }

    private companion object {
        /** The stores `onStop` owes a write: the count in `MainActivity` when this was written. */
        const val STORES = 20
    }
}
