package com.example.mobilki

import com.example.mobilki.data.remote.*
import com.example.mobilki.data.toDomain
import com.example.mobilki.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class DailyScheduleTest {
    private val home = Team(providerId(81), "Barcelona", null, null)
    private val away = Team(providerId(86), "Real", null, null)
    private val zone = ZoneId.of("Europe/Warsaw")
    private val date = LocalDate.parse("2026-10-25")
    private fun match(id: Int = 1, time: String = "2026-10-24T22:30:00Z") = FootballMatch(
        providerId(id), providerId(2014), "La Liga", 2026, null, home, away,
        Instant.parse(time), MatchStatus.SCHEDULED, "TIMED", Score(null, null),
        Score(null, null), Score(null, null), Score(null, null))

    @Test fun `local day includes both sides of autumn DST and excludes neighboring days`() {
        val early = match(1, "2026-10-24T22:30:00Z")
        val late = match(2, "2026-10-25T22:30:00Z")
        val before = match(3, "2026-10-24T21:59:00Z")
        val after = match(4, "2026-10-25T23:00:00Z")
        assertEquals(listOf(early, late), DailySchedule(listOf(after, early, before, late))
            .favoriteMatches(date, zone, setOf(home.id), emptySet()))
    }

    @Test fun `favorite team or competition qualifies with each fixture only once`() {
        val m = match()
        val schedule = DailySchedule(listOf(m, m))
        assertEquals(listOf(m), schedule.favoriteMatches(date, zone, setOf(away.id), setOf(m.competitionId)))
        assertEquals(listOf(m), schedule.favoriteMatches(date, zone, emptySet(), setOf(m.competitionId)))
        assertTrue(schedule.favoriteMatches(date, zone, emptySet(), emptySet()).isEmpty())
        assertTrue(schedule.favoriteMatches(date, zone, setOf("other"), setOf("other")).isEmpty())
    }

    @Test fun `scheduled match retains date without inventing kickoff time`() {
        val dto = MatchDto(id = 1, competition = CompetitionDto(id = 2014, name = "La Liga", type = "LEAGUE"),
            season = SeasonDto(startDate = "2026-07-01"), utcDate = "2026-10-25T00:00:00Z", status = "SCHEDULED",
            homeTeam = TeamDto(id = 81, name = "Barcelona"), awayTeam = TeamDto(id = 86, name = "Real"))
        val m = dto.toDomain()
        assertNull(m.kickoff)
        assertEquals(date, m.scheduledDate)
        assertEquals(listOf(m), DailySchedule(listOf(m)).favoriteMatches(date, zone, setOf(home.id), emptySet()))
    }
}
