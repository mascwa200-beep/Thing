package dev.mascwa.pulse.feature.worldstate

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.mascwa.pulse.data.worldstate.ClusterFeed
import dev.mascwa.pulse.data.worldstate.ConsoleManifest
import dev.mascwa.pulse.data.worldstate.WorldStateRepository
import dev.mascwa.pulse.data.worldstate.WorldStateRepository.Environment
import dev.mascwa.pulse.data.worldstate.WorldStateRepository.Load
import dev.mascwa.pulse.feature.common.LcarsButton
import dev.mascwa.pulse.feature.common.NeonPanel
import dev.mascwa.pulse.feature.common.SectionBar
import dev.mascwa.pulse.ui.effects.LocalHaptics
import dev.mascwa.pulse.ui.effects.LocalSounds
import dev.mascwa.pulse.ui.theme.Antonio
import dev.mascwa.pulse.ui.theme.ChakraPetch
import dev.mascwa.pulse.ui.theme.JetBrainsMono
import dev.mascwa.pulse.ui.theme.Pulse
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** How many of a cluster's articles show before ALL is tapped, and how many clusters the band on Breaking shows. */
private const val PREVIEW = 3

/**
 * World State's own tab in News: the engine's status, then the last day's developing events, each a group
 * of articles about the same thing with how many outlets and separate reports it holds.
 *
 * Phase 1 shows the engine's groupings as they are. Stories, with their summaries and checks, take their
 * place here as the later phases build them (U-06: World State is part of the News tab).
 *
 * DSN-11: no sounds, and no haptic of its own.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorldStatePane(
    vm: WorldStateNewsViewModel,
    onOpenConsole: (() -> Unit)?,
    onOpen: (title: String, url: String) -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val feed = state.feed
    val clusters = feed?.clusters?.clusters.orEmpty()
    val developing = clusters.filter { it.developing }
    val singles = clusters.filterNot { it.developing }
    CompositionLocalProvider(LocalSounds provides false, LocalHaptics provides false) {
        PullToRefreshBox(isRefreshing = state.loading && feed != null, onRefresh = vm::refresh) {
            LazyColumn(
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item { Status(state.loading, feed, onOpenConsole, onRefresh = vm::refresh) }
                if (developing.isNotEmpty()) {
                    item { SectionBar("DEVELOPING · ${developing.size}") }
                    items(developing, key = { "cluster:${it.id}" }) { c ->
                        ClusterCard(c, expanded = c.id in state.expanded, onToggle = { vm.toggle(c.id) }, onOpen = onOpen)
                    }
                }
                if (singles.isNotEmpty()) {
                    item {
                        SectionBar(
                            "ONE OUTLET SO FAR · ${singles.size}",
                            trailing = if (state.showSingles) "HIDE" else "SHOW",
                            onTrailing = vm::toggleSingles,
                        )
                    }
                    if (state.showSingles) {
                        items(singles, key = { "single:${it.id}" }) { c ->
                            ClusterCard(c, expanded = c.id in state.expanded, onToggle = { vm.toggle(c.id) }, onOpen = onOpen)
                        }
                    }
                }
                if (clusters.isNotEmpty()) {
                    item {
                        Note(
                            (feed?.clusters?.attribution.orEmpty() + "Phase 1: World State groups the headlines it finds; " +
                                "it does not yet check or summarise them.").joinToString(" "),
                        )
                    }
                } else if (!state.loading && feed?.clusters != null) {
                    item { Note("No events in the last day yet.") }
                }
            }
        }
    }
}

/**
 * The band at the top of Breaking: World State's largest developing events, one tap from their own tab.
 * Draws nothing until there is something reported by more than one outlet.
 */
@Composable
fun WorldStateBand(vm: WorldStateNewsViewModel, onOpenAll: () -> Unit, onOpenCluster: (id: String) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val top = state.feed?.clusters?.clusters.orEmpty().filter { it.developing }.take(PREVIEW)
    if (top.isEmpty()) return
    val c = Pulse.colors
    val now = Instant.now()
    CompositionLocalProvider(LocalSounds provides false, LocalHaptics provides false) {
        NeonPanel(Modifier.fillMaxWidth(), borderColor = c.accent) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "WORLD STATE · DEVELOPING", fontFamily = Antonio, fontSize = 15.sp, color = c.accent,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "ALL ›", fontFamily = JetBrainsMono, fontSize = 11.sp, color = c.accent,
                        modifier = Modifier.clickable(onClick = onOpenAll).padding(4.dp),
                    )
                }
                top.forEach { cluster ->
                    Column(
                        Modifier.fillMaxWidth().clickable { onOpenCluster(cluster.id) },
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            cluster.headline, fontFamily = ChakraPetch, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                            color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        Mono(reach(cluster, now), c.muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun Status(loading: Boolean, feed: WorldStateRepository.Feed?, onOpenConsole: (() -> Unit)?, onRefresh: () -> Unit) {
    val c = Pulse.colors
    val manifest = feed?.let { WorldStateRepository.manifestOf(it.manifest) }
    val now = Instant.now()
    NeonPanel(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("WORLD STATE", fontFamily = Antonio, fontSize = 22.sp, color = c.ink, modifier = Modifier.weight(1f))
                Text(
                    manifest?.health ?: if (loading) "READING…" else "OFFLINE",
                    fontFamily = Antonio, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    color = when (manifest?.health) {
                        "OK" -> c.positive
                        "DEGRADED" -> c.amber
                        else -> c.muted
                    },
                )
            }
            if (manifest != null) {
                val parts = listOfNotNull(
                    manifest.state?.articles?.let { "$it articles" },
                    manifest.state?.clusters?.let { "$it events" },
                    manifest.age(now)?.let { "last run ${ConsoleManifest.ago(it)}" },
                    feed?.environment?.takeIf { it == Environment.STAGING }?.label,
                )
                Mono(parts.joinToString(" · "), c.muted)
            }
            when (val load = feed?.manifest) {
                is Load.Cached -> Mono("Showing the copy saved earlier. ${load.why}", c.amber)
                is Load.Failed -> Mono(load.why, c.negative)
                else -> Unit
            }
            feed?.clustersNote?.let { Mono(it, c.amber) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onOpenConsole != null) LcarsButton("CONSOLE", onClick = onOpenConsole)
                LcarsButton(if (loading) "READING…" else "REFRESH", onClick = onRefresh, enabled = !loading)
            }
        }
    }
}

@Composable
private fun ClusterCard(cluster: ClusterFeed.Cluster, expanded: Boolean, onToggle: () -> Unit, onOpen: (String, String) -> Unit) {
    val c = Pulse.colors
    val now = Instant.now()
    NeonPanel(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(cluster.headline, fontFamily = ChakraPetch, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = c.ink)
            Mono(reach(cluster, now), c.muted)
            val shown = if (expanded) cluster.members else cluster.members.take(PREVIEW)
            shown.forEach { m ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(m.title, m.url) }.padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        (m.outlet ?: "").removePrefix("www."), fontFamily = JetBrainsMono, fontSize = 10.sp,
                        color = if (m.independent) c.accent else c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(104.dp),
                    )
                    Text(
                        m.title, fontSize = 13.sp, color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (cluster.members.size > PREVIEW) {
                Text(
                    if (expanded) "FEWER" else "ALL ${cluster.members.size} ›",
                    fontFamily = JetBrainsMono, fontSize = 11.sp, color = c.accent,
                    modifier = Modifier.clickable(onClick = onToggle).padding(vertical = 4.dp),
                )
            }
        }
    }
}

/** "12 outlets · 3 separate reports · since 08:47 · updated 2 h ago". */
private fun reach(cluster: ClusterFeed.Cluster, now: Instant): String = listOfNotNull(
    if (cluster.outlets == 1) "1 outlet" else "${cluster.outlets} outlets",
    cluster.independent.takeIf { cluster.outlets > 1 }?.let { if (it == 1) "1 separate report" else "$it separate reports" },
    cluster.firstSeenAt?.let { "since ${CLOCK.format(it)}" },
    cluster.lastSeenAt?.let { "updated ${ConsoleManifest.ago(Duration.between(it, now).coerceAtLeast(Duration.ZERO))}" },
).joinToString(" · ")

private val CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())

@Composable
private fun Note(text: String) {
    Text(
        text, fontFamily = JetBrainsMono, fontSize = 9.sp, color = Pulse.colors.muted,
        modifier = Modifier.padding(vertical = 2.dp),
    )
}

@Composable
private fun Mono(text: String, color: Color) {
    Text(text, fontFamily = JetBrainsMono, fontSize = 11.sp, color = color)
}
