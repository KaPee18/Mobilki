package com.example.mobilki

import com.example.mobilki.fixtures.FixtureFootballSource
import com.example.mobilki.data.toDomain
import com.example.mobilki.data.remote.*
import com.example.mobilki.domain.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class FootballContractTest {
    private fun sample(name: String) = javaClass.classLoader!!.getResource("samples/$name.json")!!.readText()
    private fun body(value: String) = footballJson.parseToJsonElement(value) as JsonObject
    private fun matches(name: String) = decodeFootballData<MatchesResponse>(body(sample(name))).matches
    private val source = FixtureFootballSource { path -> javaClass.classLoader!!.getResource(path)!!.readText() }

    @Test fun `test fixtures use the production football-data adapter`() = runTest {
        val data = source.load(900001, null)
        assertEquals("FC Przykład", data.selectedTeam.name)
        assertEquals(2, data.competitions.size)
        assertEquals(8, data.matches.size)
        assertEquals(3, data.standings.size)
        assertTrue(data.matches.all { it.id.startsWith("football-data:") })
    }
    @Test fun `unknown status stays unknown`() {
        assertEquals(MatchStatus.UNKNOWN, MatchStatus.fromProvider("NEW_STATUS"))
        assertEquals(MatchStatus.SCHEDULED, MatchStatus.fromProvider("TIMED"))
        assertEquals(MatchStatus.TIME_UNCONFIRMED, MatchStatus.fromProvider("SCHEDULED"))
        assertEquals(MatchStatus.LIVE, MatchStatus.fromProvider("PENALTY_SHOOTOUT"))
        assertEquals(MatchStatus.BREAK, MatchStatus.fromProvider("PAUSED"))
        assertEquals(MatchStatus.POSTPONED, MatchStatus.fromProvider("POSTPONED"))
    }
    @Test fun `scheduled placeholder is not a confirmed kickoff`() {
        assertNull(matches("matches-900102").first { it.status == "SCHEDULED" }.toDomain().kickoff)
        assertNull(matches("matches-900101").first { it.status == "POSTPONED" }.toDomain().kickoff)
    }
    @Test fun `scores preserve duration penalties and missing values`() {
        val fixtures = matches("matches-900102").map { it.toDomain() }
        val penalties = fixtures.first { it.status == MatchStatus.AFTER_PENALTIES }
        assertEquals(Score(1, 1), penalties.regularTime)
        assertEquals(Score(3, 4), penalties.penalties)
        assertEquals(Score(3, 2), fixtures.first { it.status == MatchStatus.AFTER_EXTRA_TIME }.extraTime)
        assertEquals("—", Score(null, null).display())
        assertEquals("0 : 0", Score(0, 0).display())
    }
    @Test fun `UTC dates convert across DST`() {
        assertEquals(Instant.parse("2026-10-24T16:00:00Z"), matches("matches-900101").first().toDomain().kickoff)
        val zone = ZoneId.of("Europe/Warsaw")
        val first = Instant.parse("2026-10-25T00:30:00Z").atZone(zone)
        val second = Instant.parse("2026-10-25T01:30:00Z").atZone(zone)
        assertEquals(first.hour, second.hour)
        assertNotEquals(first.offset, second.offset)
    }
    @Test fun `provider error code is handled before deserialization`() {
        val failure = assertThrows(FootballFailure.Http::class.java) {
            decodeFootballData<TeamDto>(body("""{"errorCode":403,"message":"private detail"}"""))
        }
        assertEquals(403, failure.code)
        assertFalse(failure.message!!.contains("private"))
    }
    @Test fun `missing required match fields are rejected`() {
        assertThrows(FootballFailure.InvalidPayload::class.java) {
            decodeFootballData<MatchesResponse>(body("""{"matches":[]}"""))
        }
    }
    @Test fun `malformed known kickoff is rejected`() {
        assertThrows(FootballFailure.InvalidPayload::class.java) {
            matches("matches-900101").first().copy(utcDate = "broken").toDomain()
        }
    }
    @Test fun `unknown opponent has stable match-specific identity`() {
        val fixture = matches("matches-900101").first()
        val first = fixture.copy(awayTeam = TeamDto()).toDomain()
        val second = fixture.copy(id = fixture.id + 1, awayTeam = TeamDto()).toDomain()
        assertEquals("Rywal do ustalenia", first.away.name)
        assertNotEquals(first.away.id, second.away.id)
    }
    @Test fun `home and away split tables do not duplicate total standings`() {
        val table = decodeFootballData<StandingsResponse>(body(sample("standings-900101")))
        val group = table.standings.first()
        val result = table.copy(standings = listOf(group, group.copy(type = "HOME"), group.copy(type = "AWAY"))).toDomain()
        assertEquals(3, result.size)
    }
    @Test fun `penalty match without regular time does not invent a score`() {
        val match = matches("matches-900102").first { it.score.duration == "PENALTY_SHOOTOUT" }
        assertEquals(Score(null, null), match.copy(score = match.score.copy(regularTime = null)).toDomain().regularTime)
    }
}
