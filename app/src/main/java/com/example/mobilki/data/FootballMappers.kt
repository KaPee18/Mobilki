package com.example.mobilki.data

import com.example.mobilki.data.local.*
import com.example.mobilki.data.remote.*
import com.example.mobilki.domain.*
import java.time.Instant
import java.time.OffsetDateTime

fun TeamDto.toDomain(fallbackId: String? = null): Team {
    val identity = id?.takeIf { it > 0 }?.let(::providerId) ?: fallbackId ?: throw FootballFailure.InvalidPayload()
    return Team(identity, name ?: "Rywal do ustalenia", area?.name, crest)
}
fun Team.toEntity() = TeamEntity(id, name, country, logo)
fun TeamEntity.toDomain() = Team(id, name, country, logo)
fun ScoreDto.toDomain() = Score(home, away)

fun MatchDto.toDomain(): FootballMatch {
    if (id <= 0 || competition.id <= 0) throw FootballFailure.InvalidPayload()
    val seasonYear = season.startDate.take(4).toIntOrNull() ?: throw FootballFailure.InvalidPayload()
    val status = when {
        status == "FINISHED" && score.duration == "PENALTY_SHOOTOUT" -> MatchStatus.AFTER_PENALTIES
        status == "FINISHED" && score.duration == "EXTRA_TIME" -> MatchStatus.AFTER_EXTRA_TIME
        else -> MatchStatus.fromProvider(status)
    }
    val kickoff = if (status == MatchStatus.TIME_UNCONFIRMED || utcDate == null) null else {
        try { OffsetDateTime.parse(utcDate).toInstant() }
        catch (_: java.time.DateTimeException) { throw FootballFailure.InvalidPayload() }
    }
    val regular = score.regularTime?.toDomain()
        ?: if (score.duration == "REGULAR") score.fullTime.toDomain() else Score(null, null)
    val round = listOfNotNull(stage, group, matchday?.let { "Kolejka $it" }).joinToString(" · ").ifEmpty { null }
    return FootballMatch(providerId(id), providerId(competition.id), competition.name, seasonYear, round,
        homeTeam.toDomain("football-data:unknown:$id:home"), awayTeam.toDomain("football-data:unknown:$id:away"),
        kickoff, status, this.status, score.fullTime.toDomain(), regular, score.extraTime.toDomain(), score.penalties.toDomain(),
        if (status == MatchStatus.TIME_UNCONFIRMED) utcDate?.let {
            try { OffsetDateTime.parse(it).toLocalDate() }
            catch (_: java.time.DateTimeException) { throw FootballFailure.InvalidPayload() }
        } else null)
}

fun FootballMatch.toEntity() = MatchEntity(
    id, competitionId, competitionName, season, round, home.id, away.id,
    kickoff?.epochSecond, status.name, providerStatus,
    score.home, score.away, regularTime.home, regularTime.away,
    extraTime.home, extraTime.away, penalties.home, penalties.away, scheduledDate?.toString(),
)

fun CompetitionDto.toDomain(season: SeasonDto, hasStandings: Boolean, current: Boolean) = CompetitionSeason(
    providerId(id), name, area?.name, type,
    season.startDate.take(4).toIntOrNull() ?: throw FootballFailure.InvalidPayload(),
    season.startDate, season.endDate, current, hasStandings,
)
fun CompetitionSeason.toEntity() = CompetitionSeasonEntity(
    competitionId, year, name, country, type, start, end, current, hasStandings,
)
fun StandingsResponse.toDomain(): List<Standing> = standings.filter { it.type == "TOTAL" }.flatMap { group ->
    group.table.map {
        Standing(providerId(competition.id), season.startDate.take(4).toIntOrNull() ?: throw FootballFailure.InvalidPayload(),
            "${group.stage} · ${group.group ?: "Tabela"}", it.position, it.team.toDomain(),
            it.playedGames, it.won, it.draw, it.lost, it.goalsFor, it.goalsAgainst, it.goalDifference, it.points)
    }
}
fun Standing.toEntity() = StandingEntity(
    competitionId, season, group, team.id, rank, played, won, drawn, lost,
    goalsFor, goalsAgainst, goalDifference, points,
)

fun StoredSnapshot.toDomain(): FootballSnapshot {
    val teamMap = teams.associate { it.id to it.toDomain() }
    return FootballSnapshot(
        teams = teamMap.values.toList(),
        competitions = competitions.map {
            CompetitionSeason(it.competitionId, it.name, it.country, it.type, it.year,
                it.start, it.end, it.current, it.hasStandings)
        },
        matches = matches.map {
            FootballMatch(it.id, it.competitionId, it.competitionName, it.season, it.round,
                teamMap.getValue(it.homeId), teamMap.getValue(it.awayId),
                it.kickoffEpochSecond?.let(Instant::ofEpochSecond), MatchStatus.valueOf(it.status), it.providerStatus,
                Score(it.homeGoals, it.awayGoals), Score(it.regularHome, it.regularAway),
                Score(it.extraHome, it.extraAway), Score(it.penaltiesHome, it.penaltiesAway),
                it.scheduledDate?.let(java.time.LocalDate::parse))
        },
        standings = standings.map {
            Standing(it.competitionId, it.season, it.groupName, it.rank, teamMap.getValue(it.teamId),
                it.played, it.won, it.drawn, it.lost, it.goalsFor, it.goalsAgainst, it.goalDifference, it.points)
        },
        syncedAt = sync?.syncedAtEpochMillis?.let(Instant::ofEpochMilli), scope = sync?.scope,
        selectedTeamId = sync?.selectedTeamId ?: teams.firstOrNull { it.name == sync?.scope?.substringBefore(" · ") }?.id,
    )
}
