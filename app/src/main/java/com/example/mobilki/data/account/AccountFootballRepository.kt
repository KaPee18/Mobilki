package com.example.mobilki.data.account

import com.example.mobilki.domain.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*

/** Switch only favorite storage; shared match/search caches retain their original implementation. */
@OptIn(ExperimentalCoroutinesApi::class)
class AccountFootballRepository(
    private val local: FootballRepository,
    private val accounts: Accounts,
    private val cloud: AccountFavorites,
) : FootballRepository by local {
    private val owner get() = accounts.state.map { state ->
        state.verifiedUser?.let { it.uid to state.sessionRevision }
    }.distinctUntilChanged()
    override fun observeFavorites(): Flow<List<Team>> = owner.flatMapLatest { session ->
        val uid = session?.first
        if (uid == null) local.observeFavorites() else cloud.observeTeams(uid).onStart { emit(emptyList()) }
    }
    override fun observeFavoriteCompetitions(): Flow<List<SearchCompetition>> = owner.flatMapLatest { session ->
        val uid = session?.first
        if (uid == null) local.observeFavoriteCompetitions() else cloud.observeCompetitions(uid).onStart { emit(emptyList()) }
    }
    override suspend fun setFavorite(team: Team, favorite: Boolean) {
        val uid = accounts.state.value.verifiedUser?.uid
        if (uid == null) local.setFavorite(team, favorite) else cloud.setTeam(uid, team, favorite)
    }
    override suspend fun setFavoriteCompetition(competition: SearchCompetition, favorite: Boolean) {
        val uid = accounts.state.value.verifiedUser?.uid
        if (uid == null) local.setFavoriteCompetition(competition, favorite) else cloud.setCompetition(uid, competition, favorite)
    }
    suspend fun importLocalFavorites() {
        val uid = accounts.state.value.verifiedUser?.uid ?: error("Zaloguj się i potwierdź e-mail, aby skopiować ulubione.")
        val teams = local.observeFavorites().first()
        val competitions = local.observeFavoriteCompetitions().first()
        for (team in teams) {
            check(accounts.state.value.verifiedUser?.uid == uid)
            cloud.setTeam(uid, team, true)
        }
        for (competition in competitions) {
            check(accounts.state.value.verifiedUser?.uid == uid)
            cloud.setCompetition(uid, competition, true)
        }
    }
}
