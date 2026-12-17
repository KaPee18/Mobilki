package com.example.mobilki.feature.diagnostics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.mobilki.domain.*
import com.example.mobilki.feature.teamqr.TeamQrDialog
import java.text.Normalizer
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private val panelShape = RoundedCornerShape(24.dp)

@Composable
fun FavoritesScreen(state: DiagnosticsState, onSearch: () -> Unit, onOpenTeam: (Team) -> Unit,
    onRemove: (Team) -> Unit, onRefresh: () -> Unit, onCurrent: () -> Unit,
    onRemoveCompetition: (SearchCompetition) -> Unit, onAccount: () -> Unit, accountMessage: String? = null) {
    var sharedTeamId by rememberSaveable { mutableStateOf<String?>(null) }
    state.favorites.firstOrNull { it.id == sharedTeamId }?.let { team ->
        TeamQrDialog(team) { sharedTeamId = null }
    }
    LazyColumn(Modifier.fillMaxSize().testTag("favorites-list"), contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { ScreenHeading("Ulubione", "Twoje drużyny, wyniki i terminarze") }
                TextButton(onClick = onAccount, modifier = Modifier.testTag("open-account")) { Text("Konto") }
            }
            accountMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (state.favoriteCompetitions.isNotEmpty()) {
            item { SectionHeading("Twoje rozgrywki", state.favoriteCompetitions.size.toString()) }
            items(state.favoriteCompetitions, key = { "favorite-league:${it.id}" }) { competition ->
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable(onClick = onCurrent).padding(vertical = 16.dp)) {
                            Text(competition.name, style = MaterialTheme.typography.titleMedium)
                            Text("Pokaż mecze dnia", style = MaterialTheme.typography.bodySmall)
                        }
                        IconToggleButton(checked = true, onCheckedChange = { onRemoveCompetition(competition) },
                            modifier = Modifier.semantics { contentDescription = "Usuń ${competition.name} z ulubionych rozgrywek" }) {
                            NavigationGlyph("favorites", true)
                        }
                    }
                }
            }
        }
        if (state.favorites.isEmpty()) {
            item {
                Surface(shape = panelShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("Zacznij od swoich drużyn", style = MaterialTheme.typography.titleLarge)
                        Text("Wyszukaj klub i zaznacz gwiazdkę. Twoje ulubione będą czekać tutaj także po ponownym uruchomieniu aplikacji.")
                        Button(onClick = onSearch) { Text("Wyszukaj drużynę") }
                    }
                }
            }
        } else {
            item { SectionHeading("Twoje drużyny", state.favorites.size.toString()) }
            items(state.favorites, key = { "favorite:${it.id}" }) { team ->
                Surface(shape = RoundedCornerShape(18.dp),
                    color = if (team.id == state.activeTeamId) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface) {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable(enabled = !state.loading) { onOpenTeam(team) }.padding(vertical = 16.dp)) {
                            Text(team.name, style = MaterialTheme.typography.titleMedium)
                            Text("Pokaż terminarz", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { sharedTeamId = team.id }, modifier = Modifier.semantics {
                            contentDescription = "Udostępnij ${team.name} kodem QR"
                        }) { NavigationGlyph("share") }
                        FavoriteButton(team, true) { onRemove(team) }
                    }
                }
            }
            item {
                Button(onClick = onRefresh, enabled = !state.loading, shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 50.dp)) {
                    Text(if (state.loading) "Aktualizuję terminarz…" else "Odśwież terminarz")
                }
                if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                state.message?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
            }
            val hasSelectedData = state.snapshot.selectedTeamId == state.activeTeamId
            if (hasSelectedData) {
                if (state.snapshot.matches.isEmpty()) item { Text("Brak opublikowanych spotkań w pobranym zakresie.") }
                if (state.snapshot.competitions.isNotEmpty()) {
                    item { SectionHeading("Rozgrywki", state.snapshot.competitions.size.toString()) }
                    items(state.snapshot.competitions, key = { "competition:${it.competitionId}:${it.year}" }) { competition ->
                        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
                            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                Text(competition.name, style = MaterialTheme.typography.titleMedium)
                                Text("Sezon ${competition.year}", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                if (state.snapshot.matches.isNotEmpty()) {
                    item { SectionHeading("Mecze", state.snapshot.matches.size.toString()) }
                    items(state.snapshot.matches, key = { "match:${it.id}" }) { MatchCard(it) }
                }
            } else if (!state.loading) {
                item { Text("Wybierz drużynę lub odśwież terminarz, aby pobrać jej mecze.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        item { SourceAttribution() }
    }
}

@Composable
fun SearchScreen(state: DiagnosticsState, hasApiKey: Boolean, onQuery: (String) -> Unit,
    onEnter: () -> Unit, onCompetition: (String) -> Unit, onRefresh: () -> Unit, onFavorite: (Team, Boolean) -> Unit,
    onFavoriteCompetition: (SearchCompetition, Boolean) -> Unit, onScanQr: () -> Unit) {
    LaunchedEffect(Unit) { onEnter() }
    var menuOpen by remember { mutableStateOf(false) }
    val selected = state.searchCompetitions.firstOrNull { it.id == state.searchCompetitionId }
    val favorites = state.favorites.map { it.id }.toSet()
    val results = remember(state.searchTeams, state.searchQuery) {
        val query = normalized(state.searchQuery.trim())
        state.searchTeams.filter { query.isEmpty() || normalized(it.name).contains(query) }
    }
    LazyColumn(Modifier.fillMaxSize().testTag("search-list"), contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { ScreenHeading("Wyszukaj", "Znajdź drużynę i dodaj ją do ulubionych") }
        item { OutlinedButton(onClick = onScanQr) { Text("Skanuj kod QR") } }
        item {
            OutlinedTextField(state.searchQuery, onValueChange = onQuery, label = { Text("Nazwa drużyny") },
                singleLine = true, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(),
                leadingIcon = { NavigationGlyph("search") })
        }
        item {
            Box {
                OutlinedButton(onClick = { menuOpen = true }, enabled = state.searchCompetitions.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Text(selected?.name ?: "Wybierz rozgrywki")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, modifier = Modifier.heightIn(max = 360.dp)) {
                    state.searchCompetitions.forEach { choice ->
                        DropdownMenuItem(text = { Text(choice.name) }, onClick = { menuOpen = false; onCompetition(choice.id) })
                    }
                }
            }
            selected?.let { choice ->
                val checked = state.favoriteCompetitions.any { it.id == choice.id }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconToggleButton(checked = checked, onCheckedChange = { onFavoriteCompetition(choice, it) },
                        modifier = Modifier.semantics { contentDescription =
                            if (checked) "Usuń ${choice.name} z ulubionych rozgrywek" else "Dodaj ${choice.name} do ulubionych rozgrywek" }) {
                        NavigationGlyph("favorites", checked)
                    }
                    Text("Ulubione rozgrywki", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Text("Szukaj w wybranych rozgrywkach dostępnych na Twoim koncie.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            if (!hasApiKey) Text("Brak tokenu football-data.org. Skonfiguruj go i przebuduj aplikację.", color = MaterialTheme.colorScheme.error)
            if (state.searchLoading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Wczytuję listę drużyn…", style = MaterialTheme.typography.bodySmall)
            }
            state.searchMessage?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            TextButton(onClick = onRefresh, enabled = !state.searchLoading) { Text("Odśwież listę drużyn") }
        }
        if (results.isEmpty() && !state.searchLoading) {
            item { Text(if (state.searchQuery.isBlank()) "Brak pobranych drużyn. Wczytaj listę dostępnych rozgrywek."
                else "Nie znaleziono drużyny. Zmień nazwę lub rozgrywki.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(results, key = { it.id }) { team ->
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 16.dp)) {
                        Text(team.name, style = MaterialTheme.typography.titleMedium)
                        team.country?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    FavoriteButton(team, team.id in favorites) { onFavorite(team, team.id !in favorites) }
                }
            }
        }
        item { SourceAttribution() }
    }
}

private fun normalized(value: String): String = Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
    .replace(Regex("\\p{M}+"), "").replace('ł', 'l')

@Composable
private fun ScreenHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.headlineLarge)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun FavoriteButton(team: Team, favorite: Boolean, onClick: () -> Unit) {
    IconToggleButton(checked = favorite, onCheckedChange = { onClick() }, modifier = Modifier.semantics {
        contentDescription = if (favorite) "Usuń ${team.name} z ulubionych" else "Dodaj ${team.name} do ulubionych"
    }) { NavigationGlyph("favorites", favorite) }
}

@Composable
fun NavigationGlyph(kind: String, filled: Boolean = false) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val unit = size.minDimension / 24f
        val stroke = 1.8f * unit
        when (kind) {
            "share" -> {
                val left = Offset(5f * unit, 12f * unit)
                val upper = Offset(19f * unit, 5f * unit)
                val lower = Offset(19f * unit, 19f * unit)
                drawLine(color, left, upper, strokeWidth = stroke)
                drawLine(color, left, lower, strokeWidth = stroke)
                listOf(left, upper, lower).forEach { drawCircle(color, radius = 3f * unit, center = it) }
            }
            "favorites" -> {
                val path = Path()
                repeat(10) { index ->
                    val angle = (-90 + index * 36) * Math.PI / 180
                    val radius = (if (index % 2 == 0) 10f else 4.6f) * unit
                    val x = center.x + (cos(angle) * radius).toFloat()
                    val y = center.y + (sin(angle) * radius).toFloat()
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                if (filled) drawPath(path, color) else drawPath(path, color, style = Stroke(stroke))
            }
            "current" -> {
                drawRect(color, Offset(3f * unit, 5f * unit), androidx.compose.ui.geometry.Size(18f * unit, 16f * unit), style = Stroke(stroke))
                drawLine(color, Offset(3f * unit, 10f * unit), Offset(21f * unit, 10f * unit), stroke)
                listOf(7f, 17f).forEach { x -> drawLine(color, Offset(x * unit, 2f * unit), Offset(x * unit, 7f * unit), stroke) }
                drawCircle(color, 2f * unit, Offset(12f * unit, 15.5f * unit))
            }
            "search" -> {
                drawCircle(color, 6.5f * unit, Offset(10f * unit, 10f * unit), style = Stroke(stroke))
                drawLine(color, Offset(15f * unit, 15f * unit), Offset(21f * unit, 21f * unit), stroke)
            }
            else -> {
                drawCircle(color, 9f * unit, style = Stroke(stroke))
                drawCircle(color, 1f * unit, Offset(center.x, 7.5f * unit))
                drawLine(color, Offset(center.x, 11f * unit), Offset(center.x, 17f * unit), stroke)
            }
        }
    }
}

@Composable
private fun SourceAttribution() {
    Text("Dane: football-data.org · Aktualizacje mogą być opóźnione.", style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SectionHeading(title: String, count: String) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(count, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun MatchCard(match: FootballMatch) {
    val live = match.status == MatchStatus.LIVE || match.status == MatchStatus.BREAK
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(match.competitionName, style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TeamLabel(match.home.name)
                    TeamLabel(match.away.name)
                }
                Text(if (match.score.home != null && match.score.away != null) match.score.display() else "vs",
                    style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(match.localDate(ZoneId.systemDefault())?.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")) ?: "Data do ustalenia",
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(match.kickoff?.atZone(ZoneId.systemDefault())?.format(DateTimeFormatter.ofPattern("HH:mm")) ?: "Godzina do ustalenia",
                            style = if (match.kickoff != null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold)
                    }
                }
                Surface(shape = RoundedCornerShape(8.dp),
                    color = if (live) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    contentColor = if (live) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant) {
                    Text(match.status.label, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall)
                }
            }
            if (match.penalties.home != null) Text("Karne: ${match.penalties.display()}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TeamLabel(name: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                Text(name.firstOrNull()?.uppercase() ?: "?", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary)
            }
        }
        Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun AboutScreen() {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item { ScreenHeading("O aplikacji", "Moja piłka · Twój futbol, pod ręką") }
        item {
            Surface(shape = panelShape, color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("Wyniki i terminarze", style = MaterialTheme.typography.titleMedium)
                    Text("Wyszukuj drużyny, zapisuj ulubione drużyny i rozgrywki. W zakładce Bieżące wybierz dzień w kalendarzu lub na pasku dni i zobacz ich mecze.")
                    Text("Ulubione i pobrane mecze pozostają na urządzeniu. Dostęp do nowych danych wymaga połączenia z internetem.")
                }
            }
        }
        item { Text("Źródło danych", style = MaterialTheme.typography.titleLarge) }
        item { Text("Data provided by football-data.org\nhttps://www.football-data.org\n\nDarmowy plan obejmuje m.in. La Ligę i Ligę Mistrzów, bez Pucharu Króla. Wyniki i zmiany terminarza mogą być opóźnione.",
            color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
