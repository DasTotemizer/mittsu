package app.mittsu.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.mittsu.ui.components.AccuracyRing
import app.mittsu.ui.components.Kicker
import app.mittsu.ui.components.MittsuCard
import app.mittsu.ui.components.MittsuProgressBar
import app.mittsu.ui.components.SrsDistributionBar
import app.mittsu.ui.components.StatTile
import app.mittsu.ui.theme.MittsuTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

data class ProgressActions(
    val onConnect: () -> Unit = {},
    val onPractiseWeak: () -> Unit = {},
)

@Composable
fun StatsScreen(state: ProgressUiState, actions: ProgressActions) {
    when (state) {
        ProgressUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        ProgressUiState.NotConnected -> NotConnected(actions)
        is ProgressUiState.Ready -> Ready(state.stats, actions)
    }
}

@Composable
private fun NotConnected(actions: ProgressActions) {
    Column(Modifier.fillMaxSize().padding(20.dp).testTag("progress-not-connected")) {
        Text("Progress", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(12.dp))
        Text(
            "Connect your WaniKani account to see your level, SRS stages, accuracy and the reviews you've done in Mittsu.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = actions.onConnect) { Text("Connect WaniKani") }
    }
}

private val shortDay = DateTimeFormatter.ofPattern("d MMM", Locale.UK)

@Composable
private fun Ready(s: ProgressStats, actions: ProgressActions) {
    val accent = MittsuTheme.colors.srsMaster
    LazyColumn(
        Modifier.fillMaxSize().testTag("progress"),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("Progress", style = MaterialTheme.typography.displaySmall)
            Text(
                "From your WaniKani data and the reviews you've done in Mittsu. Works offline.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        s.level?.let { lvl ->
            item {
                MittsuCard(Modifier.fillMaxWidth().testTag("progress-level")) {
                    Kicker("Level ${lvl.level}", color = accent)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (lvl.remaining == 0) "Enough kanji passed to level up" else "${lvl.remaining} more kanji to pass",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Spacer(Modifier.height(10.dp))
                    MittsuProgressBar(lvl.fraction, color = accent)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${lvl.kanjiPassed} of ${lvl.kanjiTotal} kanji passed. WaniKani levels up at ${lvl.needed}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(s.streak.toString(), "day streak", Modifier.weight(1f).testTag("progress-streak"))
                StatTile(s.reviewsThisWeek.toString(), "reviews, 7 days", Modifier.weight(1f).testTag("progress-week"))
                StatTile(s.reviewsLast30Days.toString(), "reviews, 30 days", Modifier.weight(1f))
            }
        }

        item {
            MittsuCard(Modifier.fillMaxWidth().testTag("progress-history")) {
                Kicker("Last ${ProgressStats.DAYS} days in Mittsu", color = accent)
                Spacer(Modifier.height(12.dp))
                DayBars(s.days)
                Spacer(Modifier.height(8.dp))
                Text(
                    buildString {
                        append("${s.days.sumOf { it.reviews }} reviews and ${s.days.sumOf { it.lessons }} lessons")
                        s.recentPerfect?.let { append(". $it% answered right first time") }
                        append(".")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("progress-history-summary"),
                )
            }
        }

        item {
            MittsuCard(Modifier.fillMaxWidth().testTag("progress-accuracy")) {
                Kicker("Accuracy on WaniKani, all time", color = accent)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    LabelledRing(s.meaningAccuracy, "Meaning")
                    LabelledRing(s.readingAccuracy, "Reading")
                }
            }
        }

        item {
            MittsuCard(Modifier.fillMaxWidth()) {
                Kicker("SRS stages", color = accent)
                Spacer(Modifier.height(12.dp))
                SrsDistributionBar(s.srs)
            }
        }

        item {
            MittsuCard(Modifier.fillMaxWidth().testTag("progress-upcoming")) {
                Kicker("Coming up", color = accent)
                Spacer(Modifier.height(8.dp))
                Text("${s.dueNow} due now", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                val max = (s.upcoming.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
                s.upcoming.forEachIndexed { i, (day, n) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (i == 0) "Rest of today" else day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.UK) + " " + day.format(shortDay),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.width(110.dp),
                        )
                        MittsuProgressBar(n.toFloat() / max, Modifier.weight(1f), color = MittsuTheme.colors.real, height = 8.dp)
                        Text(n.toString(), style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(44.dp).padding(start = 8.dp))
                    }
                }
            }
        }

        item {
            MittsuCard(Modifier.fillMaxWidth().testTag("progress-weakest")) {
                Kicker("Trickiest subjects", color = accent)
                Spacer(Modifier.height(8.dp))
                if (s.weakest.isEmpty()) {
                    Text("Nothing stands out yet.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    s.weakest.forEach { w ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(w.characters, style = MaterialTheme.typography.titleLarge, modifier = Modifier.width(88.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(w.meaning, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${w.percentCorrect}%", style = MaterialTheme.typography.titleSmall, color = MittsuTheme.colors.incorrect)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = actions.onPractiseWeak,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("practise-weak"),
                    ) { Text("Practise weak subjects") }
                    Text(
                        "Practice never sends anything to WaniKani.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun LabelledRing(value: Int?, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        AccuracyRing(value?.let { it / 100f })
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun DayBars(days: List<DayActivity>) {
    val bar = MittsuTheme.colors.real
    val perfect = MittsuTheme.colors.correct
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val max = (days.maxOfOrNull { it.reviews } ?: 0).coerceAtLeast(1)
    val description = days.joinToString { "${it.date.format(shortDay)}: ${it.reviews}" }
    Canvas(Modifier.fillMaxWidth().height(96.dp).semantics { contentDescription = description }) {
        val gap = 4.dp.toPx()
        val w = (size.width - gap * (days.size - 1)) / days.size
        val r = CornerRadius(3.dp.toPx())
        days.forEachIndexed { i, d ->
            val x = i * (w + gap)
            drawRoundRect(track, Offset(x, size.height - 3.dp.toPx()), Size(w, 3.dp.toPx()), r)
            if (d.reviews > 0) {
                val h = size.height * d.reviews / max
                drawRoundRect(bar, Offset(x, size.height - h), Size(w, h), r)
                val ph = size.height * d.perfect / max
                if (ph > 0f) drawRoundRect(perfect, Offset(x, size.height - ph), Size(w, ph), r)
            }
        }
    }
    Spacer(Modifier.height(4.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(days.first().date.format(shortDay), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Today", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Legend(bar, "Reviews")
        Spacer(Modifier.width(12.dp))
        Legend(perfect, "Right first time")
    }
}

@Composable
private fun Legend(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.width(8.dp).height(8.dp)) { drawCircle(color) }
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
