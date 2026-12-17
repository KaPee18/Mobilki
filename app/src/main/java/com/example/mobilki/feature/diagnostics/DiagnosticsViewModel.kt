package com.example.mobilki.feature.diagnostics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mobilki.domain.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class DiagnosticsState(
    val selectedDate: java.time.LocalDate = java.time.LocalDate.now(),
    val favoriteCompetitions: List<SearchCompetition> = emptyList(),
    val daily: DailySchedule = DailySchedule(),
    val dailyLoading: Boolean = false,
    val dailyMessage: String? = null,
    val snapshot: FootballSnapshot = FootballSnapshot(),
    val favorites: List<Team> = emptyList(),
    val activeTeamId: String? = null,
    val loading: Boolean = false,
    val message: String? = null,
    val summary: SyncSummary? = null,
    val searchQuery: String = "",
    val searchCompetitions: List<SearchCompetition> = emptyList(),
    val searchCompetitionId: String? = null,
    val searchTeams: List<Team> = emptyList(),
    val searchLoading: Boolean = false,
    val searchMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class DiagnosticsViewModel(private val repository: FootballRepository) : ViewModel() {
    suspend fun findSharedTeam(teamId: Int): Team =
        state.value.favorites.firstOrNull { it.id == providerId(teamId) } ?: repository.findTeam(teamId)

    suspend fun addSharedTeam(team: Team) = repository.setFavorite(team, true)

    private val mutableState = MutableStateFlow(DiagnosticsState())
    val state = mutableState.asStateFlow()
    private val competition = MutableStateFlow<String?>(null)
    private var searchJob: Job? = null
    private var searchGeneration = 0
    private val selectedDate = MutableStateFlow(state.value.selectedDate)
    private var dayJob: Job? = null
    private var dayGeneration = 0


    init {
        viewModelScope.launch {
            repository.observeFavoriteCompetitions().collect { rows ->
                mutableState.update { it.copy(favoriteCompetitions = rows) }
            }
        }
        viewModelScope.launch {
            selectedDate.flatMapLatest { date ->
                repository.observeDay(date, java.time.ZoneId.systemDefault()).map { date to it }
            }.collect { (date, daily) -> mutableState.update {
                if (it.selectedDate == date) it.copy(daily = daily) else it
            } }
        }

        viewModelScope.launch {
            repository.observe().collect { snapshot -> mutableState.update { it.copy(snapshot = snapshot) } }
        }
        viewModelScope.launch {
            repository.observeFavorites().collect { favorites ->
                mutableState.update { old -> old.copy(favorites = favorites,
                    activeTeamId = old.activeTeamId?.takeIf { id -> favorites.any { it.id == id } } ?: favorites.firstOrNull()?.id)
                }
            }
        }
        viewModelScope.launch {
            repository.observeSearchCompetitions().collect { choices ->
                mutableState.update { it.copy(searchCompetitions = choices) }
                if (competition.value !in choices.map { it.id }) {
                    val selected = choices.firstOrNull { it.id == "football-data:2014" } ?: choices.firstOrNull()
                    competition.value = selected?.id
                    mutableState.update { it.copy(searchCompetitionId = selected?.id) }
                }
            }
        }
        viewModelScope.launch {
            competition.filterNotNull().flatMapLatest { id -> repository.observeSearchTeams(id).map { id to it } }
                .collect { (id, teams) -> mutableState.update {
                    if (it.searchCompetitionId == id) it.copy(searchTeams = teams) else it
                } }
        }
    }

    fun selectDate(date: java.time.LocalDate) {
        if (date == state.value.selectedDate) return
        ++dayGeneration
        dayJob?.cancel()
        mutableState.update { it.copy(selectedDate = date, daily = DailySchedule(), dailyLoading = false, dailyMessage = null) }
        selectedDate.value = date
    }

    fun refreshCurrent(refresh: Boolean = false) {
        if (state.value.favorites.isEmpty() && state.value.favoriteCompetitions.isEmpty()) return
        if (dayJob?.isActive == true) return
        val date = state.value.selectedDate
        val generation = ++dayGeneration
        mutableState.update { it.copy(dailyLoading = true, dailyMessage = null) }
        dayJob = viewModelScope.launch {
            try { repository.loadDay(date, java.time.ZoneId.systemDefault(), refresh) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) {
                if (generation == dayGeneration) mutableState.update { it.copy(dailyMessage = failureMessage(failure)) }
            } finally {
                if (generation == dayGeneration) mutableState.update { it.copy(dailyLoading = false) }
            }
        }
    }

    fun setFavoriteCompetition(competition: SearchCompetition, favorite: Boolean) {
        viewModelScope.launch {
            try { repository.setFavoriteCompetition(competition, favorite) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { mutableState.update { it.copy(searchMessage = "Nie udało się zapisać ulubionych rozgrywek.") } }
        }
    }

    fun setSearchQuery(value: String) { mutableState.update { it.copy(searchQuery = value) } }

    fun openSearch(refresh: Boolean = false) {
        if (searchJob?.isActive == true) return
        startSearch(refresh, null)
    }

    fun selectCompetition(id: String) {
        if (id == state.value.searchCompetitionId) return
        competition.value = id
        mutableState.update { it.copy(searchCompetitionId = id, searchTeams = emptyList(), searchMessage = null) }
        startSearch(false, id)
    }

    private fun startSearch(refresh: Boolean, selectedId: String?) {
        val generation = ++searchGeneration
        searchJob?.cancel()
        mutableState.update { it.copy(searchLoading = true, searchMessage = null) }
        searchJob = viewModelScope.launch {
            try {
                repository.loadSearchCompetitions(refresh)
                val choices = repository.observeSearchCompetitions().first()
                val id = (selectedId ?: state.value.searchCompetitionId)?.takeIf { candidate -> choices.any { it.id == candidate } }
                    ?: choices.firstOrNull { it.id == "football-data:2014" }?.id ?: choices.firstOrNull()?.id
                    ?: throw FootballFailure.NoData()
                competition.value = id
                mutableState.update { it.copy(searchCompetitionId = id) }
                repository.loadSearchTeams(id, refresh)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                mutableState.update { it.copy(searchMessage = failureMessage(failure)) }
            } finally {
                if (generation == searchGeneration) mutableState.update { it.copy(searchLoading = false) }
            }
        }
    }

    fun setFavorite(team: Team, favorite: Boolean) {
        viewModelScope.launch {
            try { repository.setFavorite(team, favorite) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                mutableState.update { it.copy(message = "Nie udało się zapisać ulubionych. Spróbuj ponownie.",
                    searchMessage = "Nie udało się zapisać ulubionych. Spróbuj ponownie.") }
            }
        }
    }

    fun openTeam(team: Team) {
        if (state.value.loading) return
        mutableState.update { it.copy(activeTeamId = team.id, message = null) }
        if (state.value.snapshot.selectedTeamId != team.id || state.value.snapshot.syncedAt == null) refresh()
    }

    fun refresh() {
        val input = state.value
        if (input.loading) return
        val id = input.activeTeamId?.substringAfter(':')?.toIntOrNull() ?: return
        mutableState.update { it.copy(loading = true, message = null, summary = null) }
        viewModelScope.launch {
            try {
                val summary = repository.synchronize(id, null)
                mutableState.update { it.copy(loading = false, summary = summary, message = "Terminarz został zaktualizowany.") }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { mutableState.update { it.copy(loading = false, message = failureMessage(failure)) } }
        }
    }
}

private fun failureMessage(failure: Exception): String = when (failure) {
    is FootballFailure -> failure.message ?: "Nie udało się pobrać danych."
    is java.io.IOException -> "Brak połączenia z API. Zapisane dane pozostają dostępne."
    else -> "Nie udało się przetworzyć danych. Spróbuj ponownie później."
}
