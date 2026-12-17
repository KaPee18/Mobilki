package com.example.mobilki.data.remote

import com.example.mobilki.data.toDomain
import com.example.mobilki.domain.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import retrofit2.Response
import java.time.Clock
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** The repository consumes domain data, never provider-specific response DTOs. */
interface FootballSource {
    suspend fun findTeam(teamId: Int): Team
    suspend fun loadDay(date: java.time.LocalDate, zone: java.time.ZoneId): List<FootballMatch>
    suspend fun load(teamId: Int, season: Int?): SourceSnapshot
    suspend fun searchCompetitions(): List<SearchCompetition>
    suspend fun competitionTeams(competitionId: Int): List<Team>
    val requestCount: Int get() = 0
    val remainingRequests: Int? get() = null
}

data class SourceSnapshot(
    val selectedTeam: Team, val competitions: List<CompetitionSeason>,
    val matches: List<FootballMatch>, val standings: List<Standing>,
)

class FootballDataSource(
    private val api: FootballDataApi,
    private val hasToken: () -> Boolean,
    private val clock: Clock = Clock.systemUTC(),
    private val initialRequestIntervalMillis: Long = 6100,
) : FootballSource {
    private val lock = Mutex()
    private var blockedUntil = 0L
    private var nextRequestAt = 0L
    private val requestInterval = initialRequestIntervalMillis
    override var requestCount = 0; private set
    override var remainingRequests: Int? = null; private set

    private suspend fun request(call: suspend () -> Response<JsonObject>): JsonObject = lock.withLock {
        if (!hasToken()) throw FootballFailure.MissingKey()
        val wait = blockedUntil - clock.millis()
        if (wait > 0) throw FootballFailure.RateLimited((wait + 999) / 1000)
        delay((nextRequestAt - clock.millis()).coerceAtLeast(0))
        requestCount++
        val response = try { call() }
        catch (_: javax.net.ssl.SSLException) { throw FootballFailure.Connection(ConnectionIssue.TLS) }
        catch (_: java.net.UnknownHostException) { throw FootballFailure.Connection(ConnectionIssue.DNS) }
        catch (_: java.net.SocketTimeoutException) { throw FootballFailure.Connection(ConnectionIssue.TIMEOUT) }
        catch (_: java.io.InterruptedIOException) { throw FootballFailure.Connection(ConnectionIssue.TIMEOUT) }
        catch (_: java.io.IOException) { throw FootballFailure.Connection(ConnectionIssue.UNREACHABLE) }
        catch (_: kotlinx.serialization.SerializationException) { throw FootballFailure.InvalidPayload() }
        remainingRequests = response.headers()["X-RequestsAvailable"]?.toIntOrNull()
        val reset = response.headers()["X-RequestCounter-Reset"]?.toLongOrNull()?.coerceIn(1, 3600)
        nextRequestAt = clock.millis() + requestInterval
        if (remainingRequests == 0 && response.code() != 429) {
            // Finish a large synchronization without bursting through the free 10/minute window.
            nextRequestAt = maxOf(nextRequestAt, clock.millis() + (reset ?: 60) * 1000)
        }
        if (response.code() == 429) {
            val header = response.headers()["Retry-After"]
            val seconds = header?.toLongOrNull() ?: runCatching {
                (ZonedDateTime.parse(header, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() - clock.millis() + 999) / 1000
            }.getOrNull() ?: reset ?: 60L
            val timeout = seconds.coerceIn(1, 86400)
            blockedUntil = clock.millis() + timeout * 1000
            response.errorBody()?.close()
            throw FootballFailure.RateLimited(timeout)
        }
        if (!response.isSuccessful) {
            response.errorBody()?.close()
            throw FootballFailure.Http(response.code())
        }
        response.body() ?: throw FootballFailure.InvalidPayload()
    }

    override suspend fun loadDay(date: java.time.LocalDate, zone: java.time.ZoneId): List<FootballMatch> {
        // Cover the whole local day, including games across UTC midnight and DST changes.
        val from = date.atStartOfDay(zone).withZoneSameInstant(java.time.ZoneOffset.UTC).toLocalDate()
        val to = date.plusDays(1).atStartOfDay(zone).withZoneSameInstant(java.time.ZoneOffset.UTC).toLocalDate().plusDays(1)
        val response = decodeFootballData<MatchesResponse>(request { api.dayMatches(from.toString(), to.toString()) })
        if (response.resultSet.count != response.matches.size) throw FootballFailure.InvalidPayload()
        return response.matches.map { it.toDomain() }.filter { it.localDate(zone) == date }.distinctBy { it.id }
    }

    private suspend fun teamDetails(teamId: Int): TeamDto {
        require(teamId > 0)
        val team = decodeFootballData<TeamDto>(request { api.team(teamId) })
        if (team.id != teamId || team.name.isNullOrBlank()) throw FootballFailure.InvalidPayload()
        return team
    }

    override suspend fun findTeam(teamId: Int): Team = teamDetails(teamId).toDomain()

    override suspend fun load(teamId: Int, season: Int?): SourceSnapshot {
        val selectedDto = teamDetails(teamId)
        val selected = selectedDto.toDomain()
        val catalog = decodeFootballData<CompetitionsResponse>(request { api.competitions() })
        if (catalog.count != null && catalog.count != catalog.competitions.size) throw FootballFailure.InvalidPayload()
        val participation = selectedDto.runningCompetitions.map { it.id }.toSet()
        // The authenticated catalog defines permissions. Do not request inaccessible domestic cups.
        val accessible = catalog.competitions.filter { it.id in participation }.distinctBy { it.id }
        if (accessible.isEmpty()) throw FootballFailure.NoData()
        val competitions = mutableListOf<CompetitionSeason>()
        val matches = mutableListOf<FootballMatch>()
        val standings = mutableListOf<Standing>()
        for (competition in accessible) {
            val response = decodeFootballData<MatchesResponse>(request { api.matches(competition.id, season) })
            if (response.resultSet.count != response.matches.size) throw FootballFailure.InvalidPayload()
            val seasonDto = response.matches.firstOrNull()?.season ?: competition.currentSeason ?: throw FootballFailure.NoData()
            val year = seasonDto.startDate.take(4).toIntOrNull() ?: throw FootballFailure.InvalidPayload()
            if (season != null && year != season) throw FootballFailure.NoData()
            if (response.matches.any { it.competition.id != competition.id || it.season.startDate != seasonDto.startDate }) {
                throw FootballFailure.InvalidPayload()
            }
            matches += response.matches.filter { it.homeTeam.id == teamId || it.awayTeam.id == teamId }.map { it.toDomain() }
            var tableAvailable = competition.type in setOf("LEAGUE", "LEAGUE_CUP") || competition.code == "CL"
            if (tableAvailable) {
                val table = try { decodeFootballData<StandingsResponse>(request { api.standings(competition.id, year) }) }
                catch (failure: FootballFailure.Http) { if (failure.code == 404) null else throw failure }
                if (table == null) tableAvailable = false else {
                    if (table.competition.id != competition.id || table.season.startDate != seasonDto.startDate) {
                        throw FootballFailure.InvalidPayload()
                    }
                    standings += table.toDomain()
                }
            }
            competitions += competition.toDomain(seasonDto, tableAvailable, competition.currentSeason?.startDate == seasonDto.startDate)
        }
        return SourceSnapshot(selected, competitions, matches.distinctBy { it.id }, standings)
    }

    override suspend fun searchCompetitions(): List<SearchCompetition> {
        val catalog = decodeFootballData<CompetitionsResponse>(request { api.competitions() })
        if (catalog.count != null && catalog.count != catalog.competitions.size) throw FootballFailure.InvalidPayload()
        return catalog.competitions.distinctBy { it.id }.map {
            SearchCompetition(providerId(it.id), it.name, it.area?.name)
        }
    }

    override suspend fun competitionTeams(competitionId: Int): List<Team> {
        val response = decodeFootballData<TeamsResponse>(request { api.teams(competitionId) })
        if ((response.count != null && response.count != response.teams.size) ||
            (response.competition != null && response.competition.id != competitionId)) throw FootballFailure.InvalidPayload()
        return response.teams.map { it.toDomain().let { team ->
            team.copy(country = team.country ?: response.competition?.area?.name)
        } }.distinctBy { it.id }.sortedBy { it.name }
    }
}
