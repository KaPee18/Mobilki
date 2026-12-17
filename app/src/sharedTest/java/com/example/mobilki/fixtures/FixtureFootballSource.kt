package com.example.mobilki.fixtures

import com.example.mobilki.data.remote.*
import com.example.mobilki.domain.*
import kotlinx.serialization.json.JsonObject
import retrofit2.Response

/** Only compiled into test targets; no fixture source or fixture JSON is packaged in the app. */
class FixtureFootballSource(private val readAsset: suspend (String) -> String) : FootballSource {
    private suspend fun response(file: String): Response<JsonObject> = Response.success(
        footballJson.parseToJsonElement(readAsset("samples/$file.json")) as JsonObject,
    )
    private val delegate = FootballDataSource(object : FootballDataApi {
        override suspend fun dayMatches(from: String, to: String) = response("matches-900101")
        override suspend fun team(id: Int) = response("team")
        override suspend fun competitions() = response("competitions")
        override suspend fun teams(competition: Int) = Response.success(footballJson.parseToJsonElement(
            """{"count":1,"teams":[{"id":900001,"name":"FC Przykład"}]}"""
        ) as JsonObject)
        override suspend fun matches(competition: Int, season: Int?) = response("matches-$competition")
        override suspend fun standings(competition: Int, season: Int?) = response("standings-$competition")
    }, { true }, initialRequestIntervalMillis = 0)
    override suspend fun loadDay(date: java.time.LocalDate, zone: java.time.ZoneId) = delegate.loadDay(date, zone)
    override suspend fun load(teamId: Int, season: Int?) = delegate.load(teamId, season)
    override suspend fun findTeam(teamId: Int) = delegate.findTeam(teamId)
    override suspend fun searchCompetitions() = delegate.searchCompetitions()
    override suspend fun competitionTeams(competitionId: Int) = delegate.competitionTeams(competitionId)
}
