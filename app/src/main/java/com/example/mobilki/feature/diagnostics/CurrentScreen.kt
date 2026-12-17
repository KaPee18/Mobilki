package com.example.mobilki.feature.diagnostics

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.mobilki.domain.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val polishDay = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.forLanguageTag("pl-PL"))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CurrentScreen(state: DiagnosticsState, onDate: (LocalDate) -> Unit, onEnter: () -> Unit,
    onRefresh: () -> Unit, onSearch: () -> Unit, onFavoriteCompetition: (SearchCompetition, Boolean) -> Unit) {
    val date = state.selectedDate
    val zone = ZoneId.systemDefault()
    val teamIds = state.favorites.map { it.id }.toSet()
    val competitionIds = state.favoriteCompetitions.map { it.id }.toSet()
    val matches = remember(state.daily, date, teamIds, competitionIds, zone) {
        state.daily.favoriteMatches(date, zone, teamIds, competitionIds)
    }
    val hasFavorites = teamIds.isNotEmpty() || competitionIds.isNotEmpty()
    LaunchedEffect(date, hasFavorites) { if (hasFavorites) onEnter() }
    var calendar by rememberSaveable { mutableStateOf(false) }

    if (calendar) {
        // Material DatePicker stores dates at midnight UTC, independently of device time zone.
        val picker = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(onDismissRequest = { calendar = false },
            confirmButton = { TextButton(enabled = picker.selectedDateMillis != null, onClick = {
                picker.selectedDateMillis?.let { onDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                calendar = false
            }) { Text("Wybierz") } },
            dismissButton = { TextButton(onClick = { calendar = false }) { Text("Anuluj") } }) {
            DatePicker(picker, modifier = Modifier.testTag("day-calendar"))
        }
    }

    LazyColumn(Modifier.fillMaxSize().testTag("current-list"), contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Text("Bieżące", style = MaterialTheme.typography.headlineLarge)
            Text("Mecze Twoich ulubionych drużyn i rozgrywek", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { calendar = true }, modifier = Modifier.testTag("open-calendar"),
                        contentPadding = PaddingValues(horizontal = 0.dp)) {
                        Text(date.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.forLanguageTag("pl-PL")))
                            .replaceFirstChar { it.titlecase(Locale.forLanguageTag("pl-PL")) },
                            style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.width(8.dp))
                        NavigationGlyph("current")
                    }
                    TextButton(onClick = { onDate(LocalDate.now()) }, modifier = Modifier.testTag("today")) { Text("Dzisiaj") }
                }
                Text(date.format(polishDay), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("selected-day"))
                DateSelectorTabs(date, onDate)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        if (state.favoriteCompetitions.isNotEmpty()) {
            item { Text("Ulubione rozgrywki", style = MaterialTheme.typography.titleMedium) }
            items(state.favoriteCompetitions, key = { "favorite-competition:${it.id}" }) { competition ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(competition.name, modifier = Modifier.weight(1f))
                    IconToggleButton(checked = true, onCheckedChange = { onFavoriteCompetition(competition, false) },
                        modifier = Modifier.semantics { contentDescription = "Usuń ${competition.name} z ulubionych rozgrywek" }) { NavigationGlyph("favorites", true) }
                }
            }
        }
        if (!hasFavorites) {
            item {
                Text("Dodaj ulubioną drużynę lub oznacz gwiazdką rozgrywki w zakładce Wyszukaj.")
                Button(onClick = onSearch) { Text("Wyszukaj") }
            }
        } else {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Mecze · ${matches.size}", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = onRefresh, enabled = !state.dailyLoading) { Text("Odśwież") }
                }
                if (state.dailyLoading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Wczytuję mecze dnia…", style = MaterialTheme.typography.bodySmall)
                }
                state.dailyMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                state.daily.syncedAt?.let {
                    Text("Zapis z ${DateTimeFormatter.ofPattern("dd.MM HH:mm").withZone(zone).format(it)}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (matches.isEmpty() && !state.dailyLoading && state.daily.syncedAt != null) {
                item { Text("Brak meczów ulubionych w tym dniu w dostępnych rozgrywkach.") }
            }
            items(matches, key = { "daily:${it.id}" }) { MatchCard(it) }
        }
        item { Text("Dane: football-data.org · Godziny w strefie ${zone.id}. Aktualizacje mogą być opóźnione.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** Horizontal date tabs: swiping browses dates, only tapping a tab changes the schedule. */
@Composable
private fun DateSelectorTabs(selectedDate: LocalDate, onDate: (LocalDate) -> Unit) {
    val radius = 366
    var anchorDay by rememberSaveable { mutableLongStateOf(selectedDate.toEpochDay()) }
    val anchor = LocalDate.ofEpochDay(anchorDay)
    val firstDay = anchor.minusDays(radius.toLong())
    val selectedIndex = (selectedDate.toEpochDay() - firstDay.toEpochDay()).toInt()
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = radius - 3)
    val today = LocalDate.now()
    val weekdayFormat = remember { DateTimeFormatter.ofPattern("EEE", Locale.forLanguageTag("pl-PL")) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Seven days on standard screens, with a 48dp minimum touch target on narrow screens.
        val tabWidth = (maxWidth / 7).coerceAtLeast(48.dp)
        val visibleDays = (maxWidth / tabWidth).toInt().coerceAtLeast(1)
        LaunchedEffect(selectedDate, anchorDay, visibleDays) {
            if (selectedIndex !in 0..radius * 2) anchorDay = selectedDate.toEpochDay()
            else listState.animateScrollToItem((selectedIndex - visibleDays / 2).coerceAtLeast(0))
        }
        LazyRow(state = listState, modifier = Modifier.fillMaxWidth().testTag("date-tabs").selectableGroup()) {
            items(count = radius * 2 + 1, key = { firstDay.plusDays(it.toLong()).toEpochDay() }) { index ->
                val day = firstDay.plusDays(index.toLong())
                val selected = day == selectedDate
                val accent = MaterialTheme.colorScheme.primary
                Column(Modifier.width(tabWidth).selectable(selected = selected, role = Role.Tab,
                    onClick = { if (!selected) onDate(day) }).testTag("day-$day")
                    .semantics { contentDescription = day.format(polishDay) }.padding(top = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (day == today) "DZIŚ" else day.format(weekdayFormat).uppercase(Locale.forLanguageTag("pl-PL")),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected || day == today) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1)
                    Surface(shape = CircleShape,
                        color = if (selected) accent else MaterialTheme.colorScheme.surface,
                        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface) {
                        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                            Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium,
                                fontWeight = if (selected || day == today) FontWeight.Bold else FontWeight.Medium)
                        }
                    }
                    Box(Modifier.width(24.dp).height(3.dp).background(
                        if (selected) accent else androidx.compose.ui.graphics.Color.Transparent, CircleShape))
                }
            }
        }
    }
}
