package com.example.mobilki.data.remote

import kotlinx.serialization.Serializable

@Serializable data class AreaDto(val name: String? = null)
@Serializable data class TeamDto(
    val id: Int? = null, val name: String? = null, val crest: String? = null,
    val area: AreaDto? = null, val runningCompetitions: List<CompetitionDto> = emptyList(),
)
@Serializable data class SeasonDto(
    val startDate: String, val endDate: String? = null, val stages: List<String> = emptyList(),
)
@Serializable data class CompetitionDto(
    val id: Int, val name: String, val code: String? = null, val type: String,
    val area: AreaDto? = null, val currentSeason: SeasonDto? = null,
)
@Serializable data class CompetitionsResponse(val competitions: List<CompetitionDto>, val count: Int? = null)
@Serializable data class TeamsResponse(
    val teams: List<TeamDto>, val count: Int? = null, val competition: CompetitionDto? = null,
)
@Serializable data class ScoreDto(val home: Int? = null, val away: Int? = null)
@Serializable data class MatchScoreDto(
    val duration: String? = null, val fullTime: ScoreDto = ScoreDto(),
    val regularTime: ScoreDto? = null, val extraTime: ScoreDto = ScoreDto(),
    val penalties: ScoreDto = ScoreDto(),
)
@Serializable data class MatchDto(
    val id: Int, val competition: CompetitionDto, val season: SeasonDto,
    val utcDate: String? = null, val status: String, val stage: String? = null,
    val matchday: Int? = null, val group: String? = null,
    val homeTeam: TeamDto, val awayTeam: TeamDto, val score: MatchScoreDto = MatchScoreDto(),
)
@Serializable data class ResultSetDto(val count: Int)
@Serializable data class MatchesResponse(val resultSet: ResultSetDto, val matches: List<MatchDto>)
@Serializable data class StandingRowDto(
    val position: Int, val team: TeamDto, val playedGames: Int, val won: Int, val draw: Int,
    val lost: Int, val points: Int, val goalsFor: Int? = null, val goalsAgainst: Int? = null,
    val goalDifference: Int,
)
@Serializable data class StandingGroupDto(
    val stage: String, val type: String, val group: String? = null, val table: List<StandingRowDto>,
)
@Serializable data class StandingsResponse(
    val competition: CompetitionDto, val season: SeasonDto, val standings: List<StandingGroupDto>,
)
