package dev.mascwa.pulse.feature.worldstate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.mascwa.pulse.data.worldstate.ConsoleManifest
import dev.mascwa.pulse.data.worldstate.WorldStateRepository.Environment
import dev.mascwa.pulse.data.worldstate.WorldStateRepository.Load
import dev.mascwa.pulse.feature.common.LcarsButton
import dev.mascwa.pulse.feature.common.LcarsChip
import dev.mascwa.pulse.feature.common.NeonPanel
import dev.mascwa.pulse.feature.common.PulseScaffold
import dev.mascwa.pulse.feature.common.SectionBar
import dev.mascwa.pulse.ui.effects.LocalHaptics
import dev.mascwa.pulse.ui.effects.LocalSounds
import dev.mascwa.pulse.ui.theme.Antonio
import dev.mascwa.pulse.ui.theme.JetBrainsMono
import dev.mascwa.pulse.ui.theme.Pulse
import java.time.Duration
import java.time.Instant
import java.util.Locale

/**
 * The World State owner console, Phase 1's skeleton: health, daily cost, the state file, jobs and sources,
 * as the engine's last run wrote them into `v1.manifest.json` (12.8).
 *
 * A separate screen, kept out of the reader (ARC-08). The queues of the mock-up (C.13: held stories,
 * nodes under review, futures proposals, reports) arrive with the phases that create them.
 */
@Composable
fun WorldStateConsoleScreen(vm: WorldStateConsoleViewModel, onBack: () -> Unit, onOpen: (title: String, url: String) -> Unit) {
    val state by vm.state.collectAsState()
    // DSN-11: World State makes no sounds, and the console has no haptic of its own.
    CompositionLocalProvider(LocalSounds provides false, LocalHaptics provides false) {
        PulseScaffold(title = "OWNER CONSOLE", onBack = onBack) { innerPadding ->
            val load = state.load
            val manifest = when (load) {
                is Load.Live -> load.manifest
                is Load.Cached -> load.manifest
                else -> null
            }
            LazyColumn(
                Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Environment.entries.forEach { environment ->
                            LcarsChip(
                                environment.label,
                                selected = environment == state.environment,
                                onClick = { vm.select(environment) },
                            )
                        }
                    }
                }
                item { Header(state.environment, state.loading, load, manifest, onRefresh = vm::refresh) }
                if (manifest != null) {
                    item { SectionBar("DAILY COST") }
                    item { Budget(manifest.budget) }
                    val stateFile = manifest.state
                    if (stateFile != null) {
                        item { SectionBar("STATE FILE") }
                        item { StateFile(stateFile) }
                    }
                    val pipeline = manifest.pipeline
                    if (pipeline != null) {
                        item { SectionBar("PIPELINE") }
                        item { Pipeline(pipeline) }
                        if (pipeline.review.isNotEmpty()) {
                            item { SectionBar("REVIEW QUEUE · ${pipeline.reviewOpen ?: pipeline.review.size}") }
                            items(pipeline.review, key = { "review:${it.key}" }) { ReviewRow(it, onOpen) }
                        }
                    }
                    item { SectionBar("JOBS · ${manifest.jobs.size}") }
                    if (manifest.jobs.isEmpty()) {
                        item { Note("This manifest lists no jobs: the engine that wrote it predates the run command.") }
                    }
                    items(manifest.jobs, key = { "job:${it.name}" }) { JobRow(it) }
                    item { SectionBar("SOURCES · ${manifest.probes.size}") }
                    items(manifest.probes, key = { "probe:${it.name}" }) { ProbeRow(it) }
                }
                item {
                    Note(
                        "Read from the engine's public manifest on GitHub. No key is used, and nothing about " +
                            "this phone is sent.",
                    )
                }
            }
        }
    }
}

@Composable
private fun Header(environment: Environment, loading: Boolean, load: Load?, manifest: ConsoleManifest?, onRefresh: () -> Unit) {
    val c = Pulse.colors
    val now = Instant.now()
    NeonPanel(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Mono("WORLD STATE · ${environment.label}", c.muted, Modifier.weight(1f))
                manifest?.budget?.spentUsdToday?.let { Mono(String.format(Locale.US, "\$%.2f today", it), c.ink) }
            }
            Text(
                manifest?.health ?: if (loading) "READING…" else "NO MANIFEST",
                fontFamily = Antonio, fontSize = 30.sp, fontWeight = FontWeight.Bold,
                color = healthColour(manifest?.health),
            )
            if (manifest != null) {
                val parts = listOfNotNull(
                    manifest.age(now)?.let { "written ${ConsoleManifest.ago(it)}" },
                    manifest.runNumber?.let { "run #$it" },
                    manifest.commit?.take(7)?.let { "commit $it" },
                )
                if (parts.isNotEmpty()) Mono(parts.joinToString(" · "), c.muted)
            }
            when (load) {
                is Load.Cached -> Mono(
                    "Showing the copy saved ${ConsoleManifest.ago(Duration.between(load.savedAt, now).coerceAtLeast(Duration.ZERO))}. ${load.why}",
                    c.amber,
                )
                is Load.Failed -> Mono(load.why, c.negative)
                else -> Unit
            }
            LcarsButton(if (loading) "READING…" else "REFRESH", onClick = onRefresh, enabled = !loading)
        }
    }
}

@Composable
private fun Budget(budget: ConsoleManifest.Budget?) {
    val c = Pulse.colors
    NeonPanel(Modifier.fillMaxWidth()) {
        if (budget == null) {
            Mono("This manifest carries no budget.", c.muted)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Mono("Spent today ${usd(budget.spentUsdToday)}", c.ink, Modifier.weight(1f))
                    Mono(budget.state ?: "?", if (budget.state == "OK") c.positive else c.negative)
                }
                Mono("Alert at ${usd(budget.alertUsdPerDay)} · stop at ${usd(budget.stopUsdPerDay)} a day", c.muted)
            }
        }
    }
}

@Composable
private fun StateFile(state: ConsoleManifest.State) {
    val c = Pulse.colors
    NeonPanel(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Mono(
                listOfNotNull(
                    state.articles?.let { "$it articles" },
                    state.clusters?.let { "$it clusters" },
                    state.savedBytes?.let { ConsoleManifest.size(it) },
                ).joinToString(" · "),
                c.ink,
            )
            Mono(
                state.restoredFrom?.let { "Carried on from $it" } ?: "Started a new state file this run",
                if (state.restoredFrom == null || state.restoredFrom.startsWith("worldstate.db.gz")) c.muted else c.amber,
            )
            state.snapshot?.let { Mono("Today's snapshot: $it", c.muted) }
            state.releaseTag?.let { Mono("Kept on the release $it", c.faint) }
        }
    }
}

/** Phase 2's pipeline at a glance: the gate's day against its band, today's model requests, live stories. */
@Composable
private fun Pipeline(p: ConsoleManifest.Pipeline) {
    val c = Pulse.colors
    NeonPanel(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val verdicts = p.gateVerdicts ?: 0
            val passed = p.gatePassed ?: 0
            val band = if (p.band.size == 2) "${Math.round(p.band[0] * 100)}–${Math.round(p.band[1] * 100)}%" else "the band"
            val rate = if (verdicts > 0) " (${Math.round(passed * 100.0 / verdicts)}%)" else ""
            Mono(
                "Gate: $passed of $verdicts passed in 24 h$rate · " + when (p.gateInBand) {
                    true -> "inside $band"
                    false -> "OUTSIDE $band"
                    null -> "too few to judge"
                },
                if (p.gateInBand == false) c.amber else c.ink,
            )
            // 12.8: three whole days outside the band is an alert, whatever the last 24 hours say.
            if (p.gateAlert) {
                Mono("ALERT: outside $band on each of the last ${p.daysOutsideBand} whole days. The gate prompt needs a review.", c.negative, bold = true)
            } else if (p.daysOutsideBand > 0) {
                Mono("Outside $band on ${if (p.daysOutsideBand == 1) "the last whole day" else "the last ${p.daysOutsideBand} whole days"}. Three in a row is an alert.", c.amber)
            }
            GateChart(p)
            Mono("Model requests today: ${p.requestsToday ?: 0} of ${p.ceiling ?: "?"} · free models, US\$0", c.ink)
            Mono("Live stories: ${p.storiesLive ?: 0} · review queue: ${p.reviewOpen ?: 0} open", c.ink)
        }
    }
}

/**
 * The gate's pass rate by day (PIP-11): one bar a day, oldest first, with the band shaded behind them. A day
 * outside the band is amber. Today is drawn as an outline, because it is not over, and a day on which the gate
 * judged nothing leaves a gap. The days before the gate's first verdict are not drawn at all.
 */
@Composable
private fun GateChart(p: ConsoleManifest.Pipeline) {
    val days = p.days.dropWhile { it.clusters == 0L }
    val rates = days.mapNotNull { it.rate }
    if (rates.isEmpty()) return
    val c = Pulse.colors
    val ink = c.ink
    val amber = c.amber
    val shade = c.lineSoft
    val top = ConsoleManifest.chartTop(days, p.band)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Canvas(Modifier.fillMaxWidth().height(56.dp).padding(top = 4.dp)) {
            if (p.band.size == 2) {
                val upper = size.height * (1f - (p.band[1] / top).toFloat().coerceIn(0f, 1f))
                val lower = size.height * (1f - (p.band[0] / top).toFloat().coerceIn(0f, 1f))
                drawRect(shade, topLeft = Offset(0f, upper), size = Size(size.width, lower - upper), alpha = 0.45f)
            }
            val slot = size.width / days.size
            val bar = slot * 0.7f
            days.forEachIndexed { i, day ->
                val rate = day.rate ?: return@forEachIndexed
                val height = (size.height * (rate / top).toFloat().coerceIn(0f, 1f)).coerceAtLeast(1.dp.toPx())
                drawRect(
                    if (p.outside(rate)) amber else ink,
                    topLeft = Offset(i * slot + (slot - bar) / 2f, size.height - height),
                    size = Size(bar, height),
                    style = if (i == days.lastIndex) Stroke(width = 1.dp.toPx()) else Fill,
                )
            }
        }
        Row {
            Mono(days.first().label, c.muted, Modifier.weight(1f))
            Mono("${days.last().label}, so far", c.muted)
        }
        Mono("Pass rate by day (UTC): ${ConsoleManifest.percent(rates.min())} to ${ConsoleManifest.percent(rates.max())}. Shaded: the band.", c.muted)
    }
}

/**
 * One held story in the review queue (PIP-34): why it is held, and its sources.
 *
 * The draft the checks refused is not shown, and the engine keeps none. Everything this console reads is a public
 * file, and a refused draft is text that failed the fact checks; the owner chose reasons and sources only
 * (World State DECISIONS.md, U-28).
 */
@Composable
private fun ReviewRow(r: ConsoleManifest.Review, onOpen: (title: String, url: String) -> Unit) {
    val c = Pulse.colors
    NeonPanel(Modifier.fillMaxWidth(), borderColor = c.lineSoft) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Mono(if (r.kind == "CORROBORATION") "WAITING FOR A SECOND SOURCE" else "HELD DRAFT", c.amber, bold = true)
            Text(r.headline, fontSize = 13.sp, color = c.ink)
            r.reason?.let { Mono(it, c.muted) }
            // PIP-34: the held story's sources, the strongest first. A tap opens the report.
            r.sources.forEach { s ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(s.title, s.url) }.padding(vertical = 3.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Mono(s.tierLabel, if (s.strong) c.positive else c.muted, Modifier.width(64.dp))
                    Column(Modifier.weight(1f)) {
                        Mono(s.outlet, c.ink)
                        Text(s.title, fontSize = 11.sp, color = c.muted)
                    }
                }
            }
            if (r.sourcesNotShown > 0) Mono("and ${r.sourcesNotShown} more", c.muted)
        }
    }
}

@Composable
private fun JobRow(job: ConsoleManifest.Job) {
    val c = Pulse.colors
    val status = job.status?.uppercase(Locale.US) ?: "?"
    val colour = when {
        job.alert -> c.negative
        status == "OK" -> c.positive
        status == "SKIPPED" -> c.muted
        else -> c.amber
    }
    NeonPanel(Modifier.fillMaxWidth(), borderColor = if (job.alert) c.negative else c.lineSoft) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Mono(job.name, c.ink, Modifier.weight(1f), bold = true)
                Mono(status, colour)
            }
            if (job.counts.isNotEmpty()) Mono(ConsoleManifest.counts(job.counts), c.muted)
            job.note?.let { Mono(it, c.muted) }
            if (job.failuresInARow > 0) {
                Mono(
                    "${job.failuresInARow} failed runs in a row" + if (job.alert) " — alert" else "",
                    if (job.alert) c.negative else c.amber,
                )
            }
        }
    }
}

@Composable
private fun ProbeRow(probe: ConsoleManifest.Probe) {
    val c = Pulse.colors
    val colour = when (probe.outcome) {
        "REACHABLE" -> c.positive
        "SKIPPED" -> c.muted
        else -> c.negative
    }
    NeonPanel(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Mono(probe.name, c.ink, Modifier.weight(1f), bold = true)
                Mono(probe.outcome ?: "?", colour)
            }
            probe.detail?.let { Mono(it, c.muted) }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text, fontFamily = JetBrainsMono, fontSize = 9.sp, color = Pulse.colors.muted,
        modifier = Modifier.padding(vertical = 2.dp),
    )
}

@Composable
private fun Mono(text: String, color: Color, modifier: Modifier = Modifier, bold: Boolean = false) {
    Text(
        text, modifier = modifier, fontFamily = JetBrainsMono, fontSize = 11.sp, color = color,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    )
}

@Composable
private fun healthColour(health: String?): Color = when (health) {
    "OK" -> Pulse.colors.positive
    "DEGRADED" -> Pulse.colors.amber
    else -> Pulse.colors.muted
}

private fun usd(value: Double?): String = value?.let { String.format(Locale.US, "\$%.2f", it) } ?: "?"
