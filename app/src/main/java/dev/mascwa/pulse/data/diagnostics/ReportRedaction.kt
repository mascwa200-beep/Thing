package dev.mascwa.pulse.data.diagnostics

/**
 * What a crash report may say about the activity log.
 *
 * ⚠️ **The repository is public, and so is the `debug-reports` branch every report is uploaded to.**
 * The activity log on the phone is allowed to hold the owner's own words. The verbose log is the
 * owner's choice, and the assistant reads it back. A report, though, is a copy of that log on the open
 * web.
 *
 * 52 reports from June and July 2026 carried the assistant's tool arguments, web searches among them,
 * and one carried a conversation. They were purged (docs/world-state/DECISIONS.md F-03). This is the
 * rule that stops it happening again.
 *
 * ⚠️ **It is an allowlist, not a list of what to hide.** A category is reported word for word only
 * when every label it is written with describes what the app did, never what anybody said. Each entry
 * in [VERBATIM] was checked at its call site.
 *
 * Anything else is withheld by default: chat, and any category added later. A new category reaching
 * the branch would look exactly like the old ones, so nothing would notice it. That is why the default
 * has to be safe.
 */
object ReportRedaction {

    /** Categories whose labels describe the app, not the person. */
    val VERBATIM: Set<String> = setOf("lifecycle", "nav", "network", "home", "provision", "lockboard", "widget")

    /** The assistant's tool calls: `LoggingTool` writes `name(args): status`, or `name: status`. */
    const val TOOL = "tool"

    // A tool's name is an identifier and its status one of two words. The arguments between them are
    // whatever the model asked for, so they are the one part that is never kept.
    // DOT_MATCHES_ALL because an argument can run over several lines.
    private val TOOL_LABEL = Regex("""^([A-Za-z_][A-Za-z0-9_]*)(\(.*\))?: (ok|error)$""", RegexOption.DOT_MATCHES_ALL)

    fun activityLabel(category: String, label: String): String = when {
        category in VERBATIM -> label
        category == TOOL -> toolLabel(label)
        else -> withheld(label)
    }

    /**
     * A tool call keeps its name and outcome, so a report can still say which tool ran and whether it
     * failed. A label of any other shape is withheld whole: that shape was never checked, so this
     * cannot know which part of it is safe.
     */
    private fun toolLabel(label: String): String {
        val m = TOOL_LABEL.matchEntire(label.trim()) ?: return withheld(label)
        val (name, args, status) = m.destructured
        return "$name: $status" + if (args.isNotEmpty()) " (arguments withheld)" else ""
    }

    private fun withheld(label: String): String = "(withheld, ${label.length} characters)"
}
