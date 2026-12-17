package com.example.mobilki.data

import com.example.mobilki.data.local.*
import com.example.mobilki.data.remote.FootballSource
import com.example.mobilki.domain.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock

class DefaultFootballRepository(
    private val source: FootballSource,
    private val store: FootballDao,
    private val clock: Clock = Clock.systemUTC(),
) : FootballRepository {
    private val lock = Mutex()
    override fun observeFavoriteCompetitions() = store.observeFavoriteCompetitions().map { rows ->
        rows.map { SearchCompetition(it.id, it.name, it.country) }
    }

    override suspend fun setFavoriteCompetition(competition: SearchCompetition, favorite: Boolean) {
        require(competition.id.startsWith("football-data:") && competition.id.substringAfter(':').toIntOrNull()?.let { it > 0 } == true)
        if (favorite) store.putFavoriteCompetition(FavoriteCompetitionEntity(competition.id, competition.name, competition.country))
        else store.removeFavoriteCompetition(competition.id)
    }

    override fun observeDay(date: java.time.LocalDate, zone: java.time.ZoneId): kotlinx.coroutines.flow.Flow<DailySchedule> {
        val key = "$date|${zone.id}"
        return store.observeDaySync(key).map {
            val (rows, sync) = store.readDay(key)
            DailySchedule(rows.map { row -> StoredSnapshot(listOf(row.home, row.away), emptyList(),
                listOf(row.fixture), emptyList(), null).toDomain().matches.single() },
                sync?.fetchedAtEpochMillis?.let(java.time.Instant::ofEpochMilli))
        }
    }

    override suspend fun loadDay(date: java.time.LocalDate, zone: java.time.ZoneId, refresh: Boolean) = lock.withLock {
        val key = "$date|${zone.id}"
        val age = store.daySync(key)?.let { clock.millis() - it.fetchedAtEpochMillis }
        val ttl = if (date == java.time.LocalDate.now(clock.withZone(zone))) 60_000L else 900_000L
        if (!refresh && age != null && age in 0 until ttl) return@withLock
        val matches = source.loadDay(date, zone).distinctBy { it.id }
        if (matches.any { it.localDate(zone) != date }) throw FootballFailure.InvalidPayload()
        store.replaceDay(key, matches.map { DailyMatchEntity(key, it.toEntity(), it.home.toEntity(), it.away.toEntity()) },
            DaySyncEntity(key, clock.millis()))
    }

    override fun observe() = store.let { dao ->
        dao.observeSync().map { dao.readSnapshot().toDomain() }
    }

    override suspend fun synchronize(teamId: Int, season: Int?): SyncSummary = lock.withLock {
        require(teamId > 0 && (season == null || season in 1900..2100))
        val before = source.requestCount
        val started = System.nanoTime()
        val data = source.load(teamId, season)
        val selected = data.selectedTeam
        val competitions = data.competitions
        val fixtures = data.matches.distinctBy { it.id }
        val standings = data.standings
        val knownSeasons = competitions.map { it.competitionId to it.year }.toSet()
        if (competitions.isEmpty()) throw FootballFailure.NoData()
        if (selected.id != providerId(teamId) || fixtures.any {
                (it.competitionId to it.season) !in knownSeasons ||
                    (it.home.id != selected.id && it.away.id != selected.id)
            } || standings.any { (it.competitionId to it.season) !in knownSeasons } ||
            (season != null && competitions.any { it.year != season })) throw FootballFailure.InvalidPayload()
        val teams = (fixtures.flatMap { listOf(it.home, it.away) } + standings.map { it.team } + selected)
            .groupBy { it.id }.map { (_, versions) ->
                versions.last().let { last -> last.copy(
                    country = versions.lastOrNull { it.country != null }?.country,
                    logo = versions.lastOrNull { it.logo != null }?.logo,
                ) }
            }
        store.replaceSnapshot(
            teams.map { it.toEntity() }, competitions.map { it.toEntity() },
            fixtures.map { it.toEntity() }, standings.map { it.toEntity() },
            SyncStateEntity(scope = "${selected.name} · ${season?.let { "sezon $it" } ?: "bieżące sezony"}", syncedAtEpochMillis = clock.millis(), selectedTeamId = selected.id),
        )
        SyncSummary(source.requestCount - before, (System.nanoTime() - started) / 1_000_000,
            source.remainingRequests, fixtures.size, competitions.size, competitions.map { it.year }.distinct().sortedDescending())
    }

    override fun observeFavorites() = store.observeFavorites().map { rows ->
        rows.map { Team(it.id, it.name, it.country, it.logo) }
    }

    override suspend fun findTeam(teamId: Int): Team {
        require(teamId > 0)
        val id = providerId(teamId)
        val cached = store.findCatalogTeam(id) ?: store.findScheduleTeam(id)
        return cached?.toDomain() ?: lock.withLock { source.findTeam(teamId) }
    }

    override suspend fun setFavorite(team: Team, favorite: Boolean) {
        require(team.id.startsWith("football-data:") && team.id.substringAfter(':').toIntOrNull()?.let { it > 0 } == true)
        if (favorite) store.putFavorite(FavoriteTeamEntity(team.id, team.name, team.country, team.logo))
        else store.removeFavorite(team.id)
    }

    override fun observeSearchCompetitions() = store.observeSearchCompetitions().map { rows ->
        rows.map { SearchCompetition(it.id, it.name, it.country) }
    }

    override fun observeSearchTeams(competitionId: String) = store.observeSearchTeams(competitionId).map { rows ->
        rows.map { Team(it.id, it.name, it.country, it.logo) }
    }

    override suspend fun loadSearchCompetitions(refresh: Boolean) = lock.withLock {
        if (!refresh && store.searchCompetitionCount() > 0) return@withLock
        val choices = source.searchCompetitions()
        if (choices.isEmpty()) throw FootballFailure.NoData()
        store.replaceSearchCompetitions(choices.map { SearchCompetitionEntity(it.id, it.name, it.country) })
    }

    override suspend fun loadSearchTeams(competitionId: String, refresh: Boolean) = lock.withLock {
        require(competitionId.startsWith("football-data:"))
        if (!refresh && store.searchTeamCount(competitionId) > 0) return@withLock
        val id = competitionId.substringAfter(':').toIntOrNull() ?: throw FootballFailure.InvalidPayload()
        val teams = source.competitionTeams(id)
        store.replaceSearchTeams(competitionId, teams.map { SearchTeamEntity(competitionId, it.id, it.name, it.country, it.logo) })
    }
}
