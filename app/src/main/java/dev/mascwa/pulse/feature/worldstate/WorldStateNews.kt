package dev.mascwa.pulse.feature.worldstate

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import dev.mascwa.pulse.data.worldstate.StoriesFeed
import dev.mascwa.pulse.data.worldstate.TickerFeed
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

/** How many of a cluster's articles show before ALL is tapped, and how many items the band on Breaking shows. */
private const val PREVIEW = 3

/**
 * World State's own tab in News (U-06): the engine's status, then the written stories (Phase 2), each with its
 * plot tag, world system and magnitude, opened in place to read in full; then the developing events not yet
 * written, and those only one outlet has reported.
 *
 * The Live Ticker of Phase 3 replaces the story list's simple ranking (§3.4's recency × base score here).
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
    val now = Instant.now()
    val cards = feed?.ticker?.ranked(now).orEmpty()
    // A cluster with a written story is shown as its story, not again as a group of headlines.
    val written = cards.mapNotNull { it.clusterId }.toSet()
    val clusters = feed?.clusters?.clusters.orEmpty().filter { it.id !in written }
    val developing = clusters.filter { it.developing }
    val singles = clusters.filterNot { it.developing }
    CompositionLocalProvider(LocalSounds provides false, LocalHaptics provides false) {
        PullToRefreshBox(isRefreshing = state.loading && feed != null, onRefresh = vm::refresh) {
            LazyColumn(
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item { Status(state.loading, feed, cards.size, onOpenConsole, onRefresh = vm::refresh) }
                if (cards.isNotEmpty()) {
                    item { SectionBar("STORIES · ${cards.size}") }
                    items(cards, key = { "story:${it.id}" }) { card ->
                        StoryCard(
                            card, now,
                            opened = state.opened == card.id,
                            story = state.stories?.byId(card.id),
                            loading = state.storiesLoading,
                            note = state.storiesNote,
                            onToggle = { vm.open(card.id) },
                            onOpen = onOpen,
                        )
                    }
                }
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
                if (cards.isNotEmpty() || clusters.isNotEmpty()) {
                    item {
                        Note(
                            (feed?.clusters?.attribution.orEmpty() + "Stories are written by World State's engine from the " +
                                "articles listed under each, and checked against them: every number and name must appear " +
                                "in its sources. It does not yet forecast.").joinToString(" "),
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
 * The band at the top of Breaking: World State's top stories, one tap from their own tab; its largest developing
 * events until it has written any. Draws nothing until there is something to show.
 */
@Composable
fun WorldStateBand(
    vm: WorldStateNewsViewModel,
    onOpenAll: () -> Unit,
    onOpenCluster: (id: String) -> Unit,
    onOpenStory: (id: String) -> Unit = { vm.open(it); onOpenAll() },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val now = Instant.now()
    val stories = state.feed?.ticker?.ranked(now).orEmpty().take(PREVIEW)
    val clusters = state.feed?.clusters?.clusters.orEmpty().filter { it.developing }.take(PREVIEW)
    if (stories.isEmpty() && clusters.isEmpty()) return
    val c = Pulse.colors
    CompositionLocalProvider(LocalSounds provides false, LocalHaptics provides false) {
        NeonPanel(Modifier.fillMaxWidth(), borderColor = c.accent) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (stories.isNotEmpty()) "WORLD STATE · TOP STORIES" else "WORLD STATE · DEVELOPING",
                        fontFamily = Antonio, fontSize = 15.sp, color = c.accent, modifier = Modifier.weight(1f),
                    )
                    Text(
                        "ALL ›", fontFamily = JetBrainsMono, fontSize = 11.sp, color = c.accent,
                        modifier = Modifier.clickable(onClick = onOpenAll).padding(4.dp),
                    )
                }
                if (stories.isNotEmpty()) {
                    stories.forEach { card ->
                        Column(
                            Modifier.fillMaxWidth().clickable { onOpenStory(card.id) },
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Mono(card.roleLabel, if (card.sensitive) c.muted else c.accent)
                            Text(
                                card.headline, fontFamily = ChakraPetch, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                                color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                } else {
                    clusters.forEach { cluster ->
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
}

@Composable
private fun Status(loading: Boolean, feed: WorldStateRepository.Feed?, stories: Int, onOpenConsole: (() -> Unit)?, onRefresh: () -> Unit) {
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
                    "$stories ${if (stories == 1) "story" else "stories"}",
                    manifest.state?.articles?.let { "$it articles" },
                    manifest.age(now)?.let { "last run ${ConsoleManifest.ago(it)}" },
                    feed.environment.takeIf { it == Environment.STAGING }?.label,
                )
                Mono(parts.joinToString(" · "), c.muted)
            }
            when (val load = feed?.manifest) {
                is Load.Cached -> Mono("Showing the copy saved earlier. ${load.why}", c.amber)
                is Load.Failed -> Mono(load.why, c.negative)
                else -> Unit
            }
            feed?.clustersNote?.let { Mono(it, c.amber) }
            feed?.tickerNote?.let { Mono(it, c.amber) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onOpenConsole != null) LcarsButton("CONSOLE", onClick = onOpenConsole)
                LcarsButton(if (loading) "READING…" else "REFRESH", onClick = onRefresh, enabled = !loading)
            }
        }
    }
}

/**
 * One written story: its plot tag (muted when sensitive, §18.1), system and magnitude, headline and deck, and
 * whether its sources are thin. Opened, it reads in full: summary, figures, quote, what it changes, the storyline
 * it belongs to, and the articles it was written from.
 */
@Composable
private fun StoryCard(
    card: TickerFeed.Card,
    now: Instant,
    opened: Boolean,
    story: StoriesFeed.Story?,
    loading: Boolean,
    note: String?,
    onToggle: () -> Unit,
    onOpen: (String, String) -> Unit,
) {
    val c = Pulse.colors
    NeonPanel(Modifier.fillMaxWidth(), borderColor = if (opened) c.accent else c.lineSoft) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    card.roleLabel, fontFamily = JetBrainsMono, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    color = if (card.sensitive) c.muted else c.background,
                    modifier = Modifier
                        .background(if (card.sensitive) c.lineSoft else c.accent, RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
                Text(
                    listOfNotNull(card.systemLabel, card.magnitude).joinToString(" · "),
                    fontFamily = JetBrainsMono, fontSize = 10.sp, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (card.unconfirmed) Text("UNCONFIRMED", fontFamily = JetBrainsMono, fontSize = 10.sp, color = c.amber)
            }
            Text(
                card.headline, fontFamily = ChakraPetch, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = c.ink,
                modifier = Modifier.clickable(onClick = onToggle),
            )
            if (card.deck.isNotEmpty()) Text(card.deck, fontSize = 13.sp, color = c.muted, modifier = Modifier.clickable(onClick = onToggle))
            Mono(
                listOfNotNull(
                    if (card.sources == 1) "1 source" else "${card.sources} sources",
                    card.firstReportedAt?.let { "first reported ${ConsoleManifest.ago(Duration.between(it, now).coerceAtLeast(Duration.ZERO))}" },
                    card.storyline,
                ).joinToString(" · "),
                c.muted,
            )
            if (opened) {
                when {
                    story != null -> StoryBody(story, onOpen)
                    loading -> Mono("Reading the story…", c.muted)
                    else -> Mono(note ?: "This story is not in the published list yet.", c.amber)
                }
            }
            Text(
                if (opened) "CLOSE" else "READ ›", fontFamily = JetBrainsMono, fontSize = 11.sp, color = c.accent,
                modifier = Modifier.clickable(onClick = onToggle).padding(vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun StoryBody(story: StoriesFeed.Story, onOpen: (String, String) -> Unit) {
    val c = Pulse.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        story.coverLine?.let { Text(it.uppercase(), fontFamily = Antonio, fontSize = 15.sp, color = c.accent) }
        Text(story.summary, fontSize = 14.sp, color = c.ink)
        if (story.keyFigures.isNotEmpty()) {
            story.keyFigures.forEach { f ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(f.figure, fontFamily = Antonio, fontSize = 20.sp, color = c.accent)
                    Column(Modifier.weight(1f)) {
                        Text(f.label, fontSize = 12.sp, color = c.ink)
                        if (f.attribution.isNotEmpty()) Mono(f.attribution, c.muted)
                    }
                }
            }
        }
        story.quote?.let { q ->
            Text("“${q.text}”", fontFamily = ChakraPetch, fontSize = 14.sp, color = c.ink)
            Mono("— ${q.speaker}" + (q.outlet?.let { ", via $it" } ?: ""), c.muted)
        }
        story.worldLine?.let { Mono("WHAT IT CHANGES  $it", c.ink) }
        story.velocityLabel?.let { Mono(it.uppercase(), c.muted) }
        story.storyline?.let { l -> Mono("STORYLINE  ${l.title}" + (l.definition?.let { " · $it" } ?: ""), c.muted) }
        if (story.limitedSourceText) Mono("Written from headlines alone: the articles could not be read.", c.amber)
        Mono("SOURCES", c.accent)
        story.sources.forEach { s ->
            Row(
                Modifier.fillMaxWidth().clickable { onOpen(s.title, s.url) }.padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    (s.outlet ?: "").removePrefix("www."), fontFamily = JetBrainsMono, fontSize = 10.sp,
                    color = if (s.independent) c.accent else c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(104.dp),
                )
                Text(s.title, fontSize = 13.sp, color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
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
