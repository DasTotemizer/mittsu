package app.mittsu.holiday

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.mittsu.dashboard.NoticeRow
import app.mittsu.ui.components.Kicker
import app.mittsu.ui.components.MittsuCard
import app.mittsu.ui.theme.MittsuTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

data class HolidayActions(
    val onDates: (LocalDate, LocalDate) -> Unit = { _, _ -> },
    val onKeepWarm: (Int) -> Unit = {},
    val onEaseBackIn: (Boolean) -> Unit = {},
    val onSave: () -> Unit = {},
    val onEndNow: () -> Unit = {},
    val onCancel: () -> Unit = {},
    val onCheckVacation: () -> Unit = {},
    val onOpenVacationSettings: () -> Unit = {},
    val onBack: () -> Unit = {},
)

private val dayFormat = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)
private fun LocalDate.pretty() = format(dayFormat)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HolidayScreen(state: HolidayUiState, actions: HolidayActions) {
    val accent = MittsuTheme.colors.holiday
    var picking by remember { mutableStateOf(false) }
    LazyColumn(
        Modifier.fillMaxSize().testTag("holiday"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            IconButton(onClick = actions.onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            Text("Holiday Mode", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(4.dp))
            Text(
                "Plan a break without the guilt. Mittsu drops your daily goal while you're away and eases you back in afterwards.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        item { StatusCard(state, actions) }
        item { VacationCard(state, actions) }

        item {
            MittsuCard(Modifier.fillMaxWidth().testTag("holiday-plan")) {
                Kicker(if (state.saved == null) "Plan a holiday" else "Your plan", color = accent)
                Spacer(Modifier.height(10.dp))
                val d = state.draft
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Dates", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (d.start != null && d.end != null) "${d.start.pretty()} to ${d.end.pretty()}" else "Not chosen yet",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.testTag("holiday-dates"),
                        )
                    }
                    OutlinedButton(onClick = { picking = true }, modifier = Modifier.testTag("pick-dates")) { Text("Choose") }
                }
                Spacer(Modifier.height(14.dp))
                Text("While I'm away", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HolidayPlan.KEEP_WARM_OPTIONS.forEach { n ->
                        FilterChip(
                            selected = d.keepWarm == n,
                            onClick = { actions.onKeepWarm(n) },
                            label = { Text(if (n == 0) "No goal" else "$n a day") },
                            modifier = Modifier.testTag("keep-warm-$n"),
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MittsuTheme.colors.holidayContainer, selectedLabelColor = accent),
                        )
                    }
                }
                Text(
                    "A few reviews a day keeps things warm. Reviews are optional either way.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Ease back in when I return", style = MaterialTheme.typography.titleSmall)
                        Text("Switches to Gentle Recovery on your first day back.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = d.easeBackIn, onCheckedChange = actions.onEaseBackIn,
                        colors = SwitchDefaults.colors(checkedTrackColor = accent), modifier = Modifier.testTag("ease-back-in"),
                    )
                }
                state.reviewsWaitingOnReturn?.let { n ->
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (n == 0) "Nothing is scheduled to come due by the end of this holiday."
                        else "About $n ${if (n == 1) "review" else "reviews"} will be waiting when you're back, unless WaniKani's Vacation Mode is on. Reviews you do before leaving bring this down.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("holiday-forecast"),
                    )
                }
                if (state.lessonWarning) {
                    Spacer(Modifier.height(8.dp))
                    NoticeRow(
                        Icons.Rounded.Info, MittsuTheme.colors.highlight,
                        "You leave soon. New lessons now would come back as reviews within hours, while you're away.",
                        null, {}, "holiday-lesson-warning",
                    )
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = actions.onSave,
                    enabled = state.canSave,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("save-holiday"),
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    shape = MaterialTheme.shapes.medium,
                ) { Text(if (state.saved == null) "Save holiday" else "Update holiday") }
                if (state.saved != null) {
                    if (state.status is HolidayStatus.Away) {
                        TextButton(onClick = actions.onEndNow, modifier = Modifier.testTag("end-holiday")) { Text("I'm back early") }
                    } else {
                        TextButton(onClick = actions.onCancel, modifier = Modifier.testTag("cancel-holiday")) { Text("Remove this holiday") }
                    }
                }
            }
        }
        item {
            Text(
                "Holiday Mode here only changes Mittsu's suggestions. It does not pause WaniKani's review schedule.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (picking) {
        val toUtc = { date: LocalDate -> date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() }
        val fromUtc = { ms: Long -> Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate() }
        val todayUtc = toUtc(state.today)
        val picker = rememberDateRangePickerState(
            initialSelectedStartDateMillis = state.draft.start?.let(toUtc),
            initialSelectedEndDateMillis = state.draft.end?.let(toUtc),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= todayUtc || utcTimeMillis >= (state.saved?.startDate?.let(toUtc) ?: Long.MAX_VALUE)
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val s = picker.selectedStartDateMillis
                        val e = picker.selectedEndDateMillis ?: s
                        if (s != null && e != null) actions.onDates(fromUtc(s), fromUtc(e))
                        picking = false
                    },
                    enabled = picker.selectedStartDateMillis != null,
                ) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) {
            DateRangePicker(state = picker, modifier = Modifier.weight(1f), title = { Text("Holiday dates", Modifier.padding(start = 24.dp, top = 16.dp)) })
        }
    }
}

@Composable
private fun StatusCard(state: HolidayUiState, actions: HolidayActions) {
    val accent = MittsuTheme.colors.holiday
    val plan = state.saved
    MittsuCard(Modifier.fillMaxWidth().testTag("holiday-status"), containerColor = MittsuTheme.colors.holidayContainer) {
        Text("休", style = MaterialTheme.typography.displayMedium, color = accent)
        Spacer(Modifier.height(6.dp))
        val (title, body) = when (val st = state.status) {
            null -> "No holiday planned" to "Choose your dates below when you know them."
            is HolidayStatus.Planned -> "Holiday in ${st.daysUntil} ${if (st.daysUntil == 1) "day" else "days"}" to
                "${plan!!.startDate.pretty()} to ${plan.endDate.pretty()}. Doing your reviews before you go means less waiting when you're back."
            is HolidayStatus.Away -> "Enjoy your break" to
                "Day ${st.day} of ${st.length}. ${if (plan!!.keepWarm > 0) "A keep-warm goal of ${plan.keepWarm} a day, if you feel like it." else "No daily goal until you're back."}"
            is HolidayStatus.Back -> "Welcome back" to
                (if (plan!!.easeBackIn) "Gentle Recovery is easing you back in with a smaller goal that grows each day." else "Your usual review plan is back on.")
        }
        Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.testTag("holiday-title"))
        Text(body, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun VacationCard(state: HolidayUiState, actions: HolidayActions) {
    val accent = MittsuTheme.colors.holiday
    MittsuCard(Modifier.fillMaxWidth().testTag("vacation-card")) {
        Kicker("WaniKani Vacation Mode", color = accent)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val on = state.vacationSince != null
            Icon(
                if (on) Icons.Rounded.CheckCircle else Icons.Rounded.HelpOutline, null,
                tint = if (on) MittsuTheme.colors.correct else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                when {
                    !state.connected -> "Connect WaniKani to see whether Vacation Mode is on."
                    on -> "On, confirmed by WaniKani since ${state.vacationSince!!.atZone(java.time.ZoneId.systemDefault()).toLocalDate().pretty()}."
                    else -> "Not on, according to WaniKani's account data."
                },
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f).testTag("vacation-status"),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Vacation Mode is what actually pauses WaniKani's schedule, so nothing piles up. It can only be switched on or off on WaniKani's website.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        state.checkFailed?.let { Text("Couldn't check just now: $it", style = MaterialTheme.typography.bodySmall, color = MittsuTheme.colors.incorrect) }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = actions.onOpenVacationSettings,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("vacation-link"),
            colors = ButtonDefaults.buttonColors(containerColor = accent),
            shape = MaterialTheme.shapes.medium,
        ) {
            Text("Open WaniKani settings")
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.padding(start = 8.dp))
        }
        if (state.connected) {
            TextButton(onClick = actions.onCheckVacation, enabled = !state.checking, modifier = Modifier.testTag("check-vacation")) {
                Text(if (state.checking) "Checking…" else "I've changed it, check again")
            }
        }
    }
}
