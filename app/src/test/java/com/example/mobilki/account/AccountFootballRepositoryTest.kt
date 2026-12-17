package com.example.mobilki.account

import com.example.mobilki.data.account.AccountFootballRepository
import com.example.mobilki.domain.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class AccountFootballRepositoryTest {
    private val guestTeam = Team(providerId(81), "Barcelona", null, null)
    private val teamA = Team(providerId(86), "Real Madrid", null, null)
    private val teamB = Team(providerId(57), "Arsenal", null, null)
    private val league = SearchCompetition(providerId(2014), "La Liga", "Hiszpania")

    @Test fun `changing accounts isolates favorites and logout restores unchanged guest list`() = runTest {
        val local = LocalFavorites().apply { teams.value = listOf(guestTeam) }
        val accounts = FakeAccounts()
        val cloud = FakeCloud().apply {
            teams("a").value = listOf(teamA)
            teams("b").value = listOf(teamB)
        }
        val repo = AccountFootballRepository(local, accounts, cloud)
        var observed = emptyList<Team>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repo.observeFavorites().collect { observed = it } }
        runCurrent(); assertEquals(listOf(guestTeam), observed)
        accounts.login("a"); runCurrent(); assertEquals(listOf(teamA), observed)
        accounts.login("b"); runCurrent(); assertEquals(listOf(teamB), observed)
        accounts.signOut(); runCurrent(); assertEquals(listOf(guestTeam), observed)
        assertEquals(listOf(guestTeam), local.teams.value)
        assertEquals(listOf(teamA), cloud.teams("a").value)
    }

    @Test fun `star writes and removals target current account only`() = runTest {
        val local = LocalFavorites()
        val accounts = FakeAccounts()
        val cloud = FakeCloud()
        val repo = AccountFootballRepository(local, accounts, cloud)
        repo.setFavorite(guestTeam, true)
        accounts.login("a")
        repo.setFavorite(teamA, true)
        repo.setFavoriteCompetition(league, true)
        accounts.login("b")
        repo.setFavorite(teamB, true)
        repo.setFavoriteCompetition(league, true)
        repo.setFavorite(teamB, false)
        repo.setFavoriteCompetition(league, false)
        assertEquals(listOf(guestTeam), local.teams.value)
        assertEquals(listOf(teamA), cloud.teams("a").value)
        assertEquals(listOf(league), cloud.competitions("a").value)
        assertTrue(cloud.teams("b").value.isEmpty())
        assertTrue(cloud.competitions("b").value.isEmpty())
    }

    @Test fun `explicit import merges idempotently without copying another account or deleting local data`() = runTest {
        val local = LocalFavorites().apply { teams.value = listOf(guestTeam); competitions.value = listOf(league) }
        val accounts = FakeAccounts()
        val cloud = FakeCloud().apply { teams("a").value = listOf(teamA) }
        val repo = AccountFootballRepository(local, accounts, cloud)
        accounts.login("a")
        repo.importLocalFavorites(); repo.importLocalFavorites()
        assertEquals(setOf(guestTeam, teamA), cloud.teams("a").value.toSet())
        assertEquals(2, cloud.teams("a").value.size)
        assertEquals(listOf(league), cloud.competitions("a").value)
        assertEquals(listOf(guestTeam), local.teams.value)
        accounts.login("b")
        assertTrue(cloud.teams("b").value.isEmpty())
    }

    @Test fun `unverified account stays local and verification unlocks only its own cloud data`() = runTest {
        val local = LocalFavorites().apply { teams.value = listOf(guestTeam) }
        val accounts = FakeAccounts().apply { login("a", verified = false) }
        val cloud = FakeCloud().apply { teams("a").value = listOf(teamA) }
        val repo = AccountFootballRepository(local, accounts, cloud)
        var observed = emptyList<Team>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repo.observeFavorites().collect { observed = it } }
        runCurrent()
        assertEquals(listOf(guestTeam), observed)
        repo.setFavorite(teamB, true)
        repo.setFavoriteCompetition(league, true)
        assertEquals(setOf(guestTeam, teamB), local.teams.value.toSet())
        assertEquals(listOf(teamA), cloud.teams("a").value)
        assertTrue(cloud.competitions("a").value.isEmpty())
        try { repo.importLocalFavorites(); fail("Unverified import must be blocked") }
        catch (_: IllegalStateException) { }
        accounts.markVerifiedOnRefresh = true
        accounts.refreshVerification(); runCurrent()
        assertEquals(listOf(teamA), observed)
        assertEquals(setOf(guestTeam, teamB), local.teams.value.toSet())
        accounts.login("a", verified = false); runCurrent()
        assertEquals(setOf(guestTeam, teamB), observed.toSet())
    }

    @Test fun `refreshing verified session reconnects cloud listeners`() = runTest {
        val accounts = FakeAccounts().apply { login("a") }
        val cloud = FakeCloud().apply { teams("a").value = listOf(teamA) }
        val repo = AccountFootballRepository(LocalFavorites(), accounts, cloud)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { repo.observeFavorites().collect {} }
        runCurrent()
        val initial = cloud.subscriptions
        accounts.refreshVerification(); runCurrent()
        assertTrue(cloud.subscriptions > initial)
    }

    @Test fun `signed out import fails before sending data`() = runTest {
        val repo = AccountFootballRepository(LocalFavorites(), FakeAccounts(), FakeCloud())
        try { repo.importLocalFavorites(); fail("Expected authentication requirement") }
        catch (_: IllegalStateException) { }
    }
}

internal class FakeAccounts : Accounts {
    override val state = MutableStateFlow(AccountState(configured = true))
    var lastEmail: String? = null
    var lastAction: String? = null
    var verificationSends = 0
    var verificationRefreshes = 0
    var markVerifiedOnRefresh = false
    var verificationSendFails = false
    fun login(uid: String, verified: Boolean = true) { state.value = AccountState(true, AccountUser(uid, "$uid@example.com", verified)) }
    override suspend fun signIn(email: String, password: String) { lastEmail = email; lastAction = "signIn"; login(email) }
    override suspend fun register(email: String, password: String) { lastEmail = email; lastAction = "register"; login(email, verified = false) }
    override suspend fun resetPassword(email: String) { lastEmail = email; lastAction = "reset" }
    override suspend fun sendVerificationEmail() {
        verificationSends++
        if (verificationSendFails) throw java.io.IOException("private error")
    }
    override suspend fun refreshVerification() {
        verificationRefreshes++
        state.value = state.value.copy(user = state.value.user?.let {
            if (markVerifiedOnRefresh) it.copy(emailVerified = true) else it
        }, sessionRevision = state.value.sessionRevision + 1)
    }
    override fun signOut() { state.value = AccountState(true) }
}

private class FakeCloud : AccountFavorites {
    var subscriptions = 0
    private val teamLists = mutableMapOf<String, MutableStateFlow<List<Team>>>()
    private val competitionLists = mutableMapOf<String, MutableStateFlow<List<SearchCompetition>>>()
    fun teams(uid: String) = teamLists.getOrPut(uid) { MutableStateFlow(emptyList()) }
    fun competitions(uid: String) = competitionLists.getOrPut(uid) { MutableStateFlow(emptyList()) }
    override fun observeTeams(uid: String) = teams(uid).onStart { subscriptions++ }
    override fun observeCompetitions(uid: String) = competitions(uid)
    override suspend fun setTeam(uid: String, team: Team, favorite: Boolean) {
        teams(uid).value = teams(uid).value.filterNot { it.id == team.id } + if (favorite) listOf(team) else emptyList()
    }
    override suspend fun setCompetition(uid: String, competition: SearchCompetition, favorite: Boolean) {
        competitions(uid).value = competitions(uid).value.filterNot { it.id == competition.id } + if (favorite) listOf(competition) else emptyList()
    }
}

private class LocalFavorites : FootballRepository {
    override suspend fun findTeam(teamId: Int): Team = teams.value.first { it.id == providerId(teamId) }
    val teams = MutableStateFlow<List<Team>>(emptyList())
    val competitions = MutableStateFlow<List<SearchCompetition>>(emptyList())
    override fun observeFavorites() = teams
    override fun observeFavoriteCompetitions() = competitions
    override suspend fun setFavorite(team: Team, favorite: Boolean) {
        teams.value = teams.value.filterNot { it.id == team.id } + if (favorite) listOf(team) else emptyList()
    }
    override suspend fun setFavoriteCompetition(competition: SearchCompetition, favorite: Boolean) {
        competitions.value = competitions.value.filterNot { it.id == competition.id } + if (favorite) listOf(competition) else emptyList()
    }
    override fun observe() = flowOf(FootballSnapshot())
    override fun observeDay(date: LocalDate, zone: ZoneId) = flowOf(DailySchedule())
    override suspend fun loadDay(date: LocalDate, zone: ZoneId, refresh: Boolean) = Unit
    override suspend fun synchronize(teamId: Int, season: Int?): SyncSummary = error("Unrelated API must not be called")
    override fun observeSearchCompetitions() = flowOf(emptyList<SearchCompetition>())
    override fun observeSearchTeams(competitionId: String) = flowOf(emptyList<Team>())
    override suspend fun loadSearchCompetitions(refresh: Boolean) = Unit
    override suspend fun loadSearchTeams(competitionId: String, refresh: Boolean) = Unit
}
