package com.example.mobilki.domain

import kotlinx.coroutines.flow.Flow

interface FootballRepository {
    fun observeFavoriteCompetitions(): Flow<List<SearchCompetition>>
    suspend fun setFavoriteCompetition(competition: SearchCompetition, favorite: Boolean)
    fun observeDay(date: java.time.LocalDate, zone: java.time.ZoneId): Flow<DailySchedule>
    suspend fun loadDay(date: java.time.LocalDate, zone: java.time.ZoneId, refresh: Boolean = false)
    fun observe(): Flow<FootballSnapshot>
    suspend fun synchronize(teamId: Int, season: Int? = null): SyncSummary
    fun observeFavorites(): Flow<List<Team>>
    suspend fun setFavorite(team: Team, favorite: Boolean)
    suspend fun findTeam(teamId: Int): Team
    fun observeSearchCompetitions(): Flow<List<SearchCompetition>>
    fun observeSearchTeams(competitionId: String): Flow<List<Team>>
    suspend fun loadSearchCompetitions(refresh: Boolean = false)
    suspend fun loadSearchTeams(competitionId: String, refresh: Boolean = false)
}

data class SyncSummary(
    val requestCount: Int, val durationMillis: Long, val remainingRequests: Int?,
    val fixtureCount: Int, val competitionCount: Int, val seasons: List<Int>,
)
