package com.example.mobilki

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModelStore
import com.example.mobilki.domain.*
import com.example.mobilki.feature.diagnostics.DiagnosticsViewModel
import com.example.mobilki.ui.theme.MobilkiTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class DiagnosticsScreenTest {
    @get:Rule val compose = createComposeRule()
    private val store = ViewModelStore()
    private val repository = UiRepository()

    @Before fun setup() {
        val model = DiagnosticsViewModel(repository)
        store.put("ui", model)
        compose.setContent { MobilkiTheme { FootballApp(model, hasApiKey = true) } }
    }
    @After fun cleanup() { store.clear() }

    @Test fun favoriteDisplaysShareableQrAndSearchOpensScanner() {
        repository.favorites.value = listOf(Team(providerId(81), "Barcelona", null, null))
        compose.onNodeWithContentDescription("Udostępnij Barcelona kodem QR").performClick()
        compose.onNodeWithTag("shared-team-qr").assertIsDisplayed()
        compose.onNodeWithText("Zamknij").performClick()
        compose.onNodeWithTag("nav-search").performClick()
        compose.onNodeWithText("Skanuj kod QR").performClick()
        compose.onNodeWithText("‹ Wróć").assertIsDisplayed().performClick()
        compose.onNodeWithTag("nav-search").assertIsSelected()
    }

    @Test fun accountIsReachableAndMissingConfigurationDoesNotBlockLocalMode() {
        compose.onNodeWithTag("open-account").performClick()
        compose.onNodeWithText("Logowanie czeka na konfigurację Firebase").assertIsDisplayed()
        compose.onNodeWithTag("login-password").assertDoesNotExist()
        compose.onNodeWithText("‹ Wróć").performClick()
        compose.onNodeWithText("Zacznij od swoich drużyn").assertIsDisplayed()
    }

    @Test fun currentTabDefaultsToTodayWithCalendarTabsAndDayNavigation() {
        compose.onNodeWithTag("nav-current").performClick().assertIsSelected()
        val format = java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", java.util.Locale.forLanguageTag("pl-PL"))
        val today = java.time.LocalDate.now()
        compose.onNodeWithTag("selected-day").assertTextEquals(today.format(format))
        compose.onNodeWithTag("date-tabs").assertExists()
        compose.onNodeWithTag("date-slider").assertDoesNotExist()
        compose.onNodeWithTag("day-${today.plusDays(1)}").performClick().assertIsSelected()
        compose.onNodeWithTag("selected-day").assertTextEquals(today.plusDays(1).format(format))
        compose.onNodeWithTag("nav-about").performClick()
        compose.onNodeWithTag("nav-current").performClick()
        compose.onNodeWithTag("selected-day").assertTextEquals(today.plusDays(1).format(format))
        compose.onNodeWithTag("today").performClick()
        compose.onNodeWithTag("selected-day").assertTextEquals(today.format(format))
        compose.onNodeWithTag("open-calendar").performClick()
        compose.onNodeWithTag("day-calendar").assertExists()
        compose.onNodeWithText("Anuluj").performClick()
        compose.onNodeWithTag("day-calendar").assertDoesNotExist()
    }

    @Test fun currentShowsFavoriteCompetitionAndTeamOnceAndTabChangesDay() {
        repository.favorites.value = listOf(Team(providerId(81), "Barcelona", null, null))
        repository.favoriteCompetitions.value = listOf(SearchCompetition(providerId(2014), "La Liga", null))
        compose.onNodeWithTag("nav-current").performClick()
        compose.onNodeWithText("Barcelona").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("Barcelona").assertCountEquals(1)
        compose.onNodeWithText("Real Madrid").assertIsDisplayed()
        compose.onNodeWithText("13:00").assertExists()
        compose.onNodeWithTag("date-tabs").performScrollTo()
        compose.onNodeWithTag("day-${java.time.LocalDate.now().plusDays(2)}").performClick().assertIsSelected()
        val format = java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", java.util.Locale.forLanguageTag("pl-PL"))
        compose.onNodeWithTag("selected-day").assertTextEquals(java.time.LocalDate.now().plusDays(2).format(format))
    }

    @Test fun favoritesAreHomeAndAllBottomTabsWorkWithoutDemo() {
        compose.onNodeWithTag("nav-favorites").assertIsSelected()
        compose.onNodeWithText("Zacznij od swoich drużyn").assertIsDisplayed()
        compose.onNodeWithText("Demonstracja").assertDoesNotExist()
        compose.onNodeWithText("Wczytaj przykład").assertDoesNotExist()
        compose.onNodeWithTag("nav-about").performClick().assertIsSelected()
        compose.onNodeWithText("Moja piłka · Twój futbol, pod ręką").assertIsDisplayed()
        compose.onNodeWithTag("nav-search").performClick().assertIsSelected()
        compose.waitUntil { compose.onAllNodesWithText("FC Przykład").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Nazwa drużyny").performTextInput("Przykład")
        compose.onNodeWithContentDescription("Dodaj FC Przykład do ulubionych").performClick()
        compose.waitUntil { repository.favorites.value.isNotEmpty() }
        compose.onNodeWithTag("nav-favorites").performClick()
        compose.onNodeWithText("FC Przykład").assertIsDisplayed()
        compose.onNodeWithContentDescription("Usuń FC Przykład z ulubionych").performClick()
        compose.waitUntil { repository.favorites.value.isEmpty() }
        compose.onNodeWithText("Zacznij od swoich drużyn").assertIsDisplayed()
        compose.onNodeWithTag("nav-search").performClick()
        compose.onNodeWithText("Przykład").assertIsDisplayed()
    }
}

private class UiRepository : FootballRepository {
    override suspend fun findTeam(teamId: Int): Team = teams.value.first { it.id == providerId(teamId) }
    val favorites = MutableStateFlow<List<Team>>(emptyList())
    private val snapshot = MutableStateFlow(FootballSnapshot())
    private val competitions = MutableStateFlow<List<SearchCompetition>>(emptyList())
    private val teams = MutableStateFlow<List<Team>>(emptyList())
    val favoriteCompetitions = MutableStateFlow<List<SearchCompetition>>(emptyList())
    override fun observeFavoriteCompetitions() = favoriteCompetitions
    override suspend fun setFavoriteCompetition(competition: SearchCompetition, favorite: Boolean) {
        favoriteCompetitions.value = favoriteCompetitions.value.filterNot { it.id == competition.id } + if (favorite) listOf(competition) else emptyList()
    }
    override fun observeDay(date: java.time.LocalDate, zone: java.time.ZoneId): kotlinx.coroutines.flow.Flow<DailySchedule> {
        val unknown = Score(null, null)
        val match = FootballMatch(providerId(1), providerId(2014), "La Liga", 2026, null,
            Team(providerId(81), "Barcelona", null, null), Team(providerId(86), "Real Madrid", null, null),
            date.atTime(13, 0).atZone(zone).toInstant(), MatchStatus.SCHEDULED, "TIMED", unknown, unknown, unknown, unknown)
        return MutableStateFlow(DailySchedule(listOf(match, match), java.time.Instant.now()))
    }
    override suspend fun loadDay(date: java.time.LocalDate, zone: java.time.ZoneId, refresh: Boolean) = Unit
    override fun observe() = snapshot
    override fun observeFavorites() = favorites
    override fun observeSearchCompetitions() = competitions
    override fun observeSearchTeams(competitionId: String) = teams
    override suspend fun setFavorite(team: Team, favorite: Boolean) {
        favorites.value = favorites.value.filterNot { it.id == team.id } + if (favorite) listOf(team) else emptyList()
    }
    override suspend fun loadSearchCompetitions(refresh: Boolean) {
        competitions.value = listOf(SearchCompetition("football-data:900101", "Liga testowa", "Polska"))
    }
    override suspend fun loadSearchTeams(competitionId: String, refresh: Boolean) {
        teams.value = listOf(Team("football-data:900001", "FC Przykład", "Polska", null))
    }
    override suspend fun synchronize(teamId: Int, season: Int?): SyncSummary = error("UI navigation must not request a match refresh")
}
