package com.example.mobilki

import com.example.mobilki.data.remote.*
import com.example.mobilki.domain.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import retrofit2.Response

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class FootballDataSourceTest {
    private lateinit var server: MockWebServer
    private lateinit var source: FootballDataSource
    @Before fun setup() {
        server = MockWebServer(); server.start()
        source = FootballDataSource(createFootballDataApi({ "new-token" }, server.url("/v4/").toString()), { true })
    }
    @After fun close() { server.shutdown() }
    private fun sample(name: String) = javaClass.classLoader!!.getResource("samples/$name.json")!!.readText()
    private fun enqueue(name: String) { server.enqueue(MockResponse().setBody(sample(name))) }
    private fun enqueueAll() {
        listOf("team", "competitions", "matches-900101", "standings-900101", "matches-900102").forEach(::enqueue)
    }

    @Test fun `shared team lookup fetches its identity without synchronizing a season`() = runTest {
        enqueue("team")
        assertEquals(providerId(900001), source.findTeam(900001).id)
        assertEquals("/v4/teams/900001", server.takeRequest().path)
        assertEquals(1, server.requestCount)
    }

    @Test fun `daily endpoint covers local day across UTC and filters adjacent days`() = runTest {
        enqueue("matches-900101")
        val date = java.time.LocalDate.parse("2026-10-24")
        val zone = java.time.ZoneId.of("Europe/Warsaw")
        val matches = source.loadDay(date, zone)
        assertEquals(1, matches.size)
        assertEquals(date, matches.single().localDate(zone))
        assertEquals("/v4/matches?dateFrom=2026-10-23&dateTo=2026-10-25", server.takeRequest().path)
        assertEquals(1, server.requestCount)
    }

    @Test fun `daily endpoint accepts empty day but rejects truncated collection`() = runTest {
        server.enqueue(MockResponse().setBody("""{"resultSet":{"count":0},"matches":[]}"""))
        val date = java.time.LocalDate.parse("2026-10-24")
        assertTrue(source.loadDay(date, java.time.ZoneOffset.UTC).isEmpty())
        server.enqueue(MockResponse().setBody("""{"resultSet":{"count":1},"matches":[]}"""))
        try { source.loadDay(date, java.time.ZoneOffset.UTC); fail("Expected incomplete day failure") }
        catch (_: FootballFailure.InvalidPayload) { }
    }

    @Test fun `new token header current seasons and all accessible competitions`() = runTest {
        enqueueAll()
        val data = source.load(900001, null)
        assertEquals(8, data.matches.size)
        assertEquals(2, data.competitions.size)
        val requests = (1..5).map { server.takeRequest() }
        assertTrue(requests.all { it.getHeader("X-Auth-Token") == "new-token" })
        assertTrue(requests.all { it.getHeader("x-apisports-key") == null })
        assertEquals("/v4/teams/900001", requests[0].path)
        assertEquals("/v4/competitions/900101/matches", requests[2].path)
        assertEquals("/v4/competitions/900101/standings?season=2026", requests[3].path)
        assertEquals("/v4/competitions/900102/matches", requests[4].path)
        assertTrue(testScheduler.currentTime >= 24_000)
    }
    @Test fun `search loads authorized competitions and a complete team catalog`() = runTest {
        enqueue("competitions")
        server.enqueue(MockResponse().setBody("""{"count":2,"competition":{"id":900101,"name":"Liga","type":"LEAGUE","area":{"name":"Polska"}},"teams":[{"id":86,"name":"Real Madrid"},{"id":81,"name":"Barcelona"}]}"""))
        assertEquals(2, source.searchCompetitions().size)
        val teams = source.competitionTeams(900101)
        assertEquals(listOf("football-data:81", "football-data:86"), teams.map { it.id })
        assertTrue(teams.all { it.country == "Polska" })
        assertEquals("/v4/competitions", server.takeRequest().path)
        assertEquals("/v4/competitions/900101/teams", server.takeRequest().path)
    }

    @Test fun `partial search team catalog is rejected`() = runTest {
        server.enqueue(MockResponse().setBody("""{"count":2,"teams":[{"id":86,"name":"Real Madrid"}]}"""))
        try { source.competitionTeams(2014); fail("Expected partial catalog failure") }
        catch (_: FootballFailure.InvalidPayload) { }
    }
    @Test fun `competitions outside authenticated catalog are not requested`() = runTest {
        enqueue("team")
        server.enqueue(MockResponse().setBody("""{"count":1,"competitions":[{"id":900101,"name":"Liga","code":"DEMO","type":"LEAGUE"}]}"""))
        enqueue("matches-900101"); enqueue("standings-900101")
        val data = source.load(900001, null)
        assertEquals(1, data.competitions.size)
        assertTrue(data.matches.all { it.competitionId == "football-data:900101" })
        assertEquals(4, server.requestCount)
    }
    @Test fun `explicit season is sent to matches`() = runTest {
        enqueueAll()
        source.load(900001, 2026)
        server.takeRequest(); server.takeRequest()
        assertEquals("/v4/competitions/900101/matches?season=2026", server.takeRequest().path)
    }
    @Test fun `wrong token is rejected without leaking response`() = runTest {
        server.enqueue(MockResponse().setResponseCode(401).setBody("private token data"))
        try { source.load(86, null); fail("Expected auth error") }
        catch (failure: FootballFailure.Http) {
            assertEquals(401, failure.code)
            assertFalse(failure.message!!.contains("private"))
        }
    }
    @Test fun `partial match collection is rejected`() = runTest {
        enqueue("team"); enqueue("competitions")
        server.enqueue(MockResponse().setBody("""{"resultSet":{"count":10},"matches":[]}"""))
        try { source.load(900001, null); fail("Expected invalid payload") }
        catch (_: FootballFailure.InvalidPayload) { }
    }
    @Test fun `429 blocks immediate retry with reset header`() = runTest {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("X-RequestCounter-Reset", "32"))
        repeat(2) {
            try { source.load(86, null); fail("Expected rate limit") }
            catch (failure: FootballFailure.RateLimited) { assertTrue(failure.retryAfterSeconds!! in 1..32) }
        }
        assertEquals(1, server.requestCount)
    }
    @Test fun `missing new token sends no request`() = runTest {
        val noToken = FootballDataSource(createFootballDataApi({ "" }, server.url("/").toString()), { false })
        try { noToken.load(86, null); fail("Expected missing token") }
        catch (failure: FootballFailure.MissingKey) { assertTrue(failure.message!!.contains("FOOTBALL_DATA_TOKEN")) }
        assertEquals(0, server.requestCount)
    }
    @Test fun `zero remaining requests waits for counter reset before next call`() = runTest {
        server.enqueue(MockResponse().setBody(sample("team")).setHeader("X-RequestsAvailable", "0").setHeader("X-RequestCounter-Reset", "45"))
        listOf("competitions", "matches-900101", "standings-900101", "matches-900102").forEach(::enqueue)
        source.load(900001, null)
        assertTrue(testScheduler.currentTime >= 45_000)
    }
    @Test fun `redirect does not forward token`() = runTest {
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", server.url("/other")))
        try { source.load(86, null); fail("Expected redirect rejection") }
        catch (failure: FootballFailure.Http) { assertEquals(302, failure.code) }
        assertEquals(1, server.requestCount)
    }
    @Test fun `invalid JSON has a specific payload error`() = runTest {
        server.enqueue(MockResponse().setBody("<html>not JSON</html>"))
        try { source.load(86, null); fail("Expected payload error") }
        catch (_: FootballFailure.InvalidPayload) { }
    }
    @Test fun `TLS DNS and timeout have distinct diagnostics`() = runTest {
        val errors = listOf(javax.net.ssl.SSLHandshakeException("failed") to ConnectionIssue.TLS,
            java.net.UnknownHostException() to ConnectionIssue.DNS, java.net.SocketTimeoutException() to ConnectionIssue.TIMEOUT)
        for ((error, expected) in errors) {
            val delegate = createFootballDataApi({ "new-token" }, server.url("/").toString())
            val failing = FootballDataSource(object : FootballDataApi by delegate {
                override suspend fun team(id: Int): Response<JsonObject> = throw error
            }, { true })
            try { failing.load(86, null); fail("Expected connection failure") }
            catch (failure: FootballFailure.Connection) { assertEquals(expected, failure.issue) }
        }
        assertEquals(0, server.requestCount)
    }
    @Test fun `missing table in knockout phase does not discard fixtures`() = runTest {
        enqueue("team"); enqueue("competitions"); enqueue("matches-900101")
        server.enqueue(MockResponse().setResponseCode(404)); enqueue("matches-900102")
        val data = source.load(900001, null)
        assertEquals(8, data.matches.size)
        assertTrue(data.standings.isEmpty())
        assertFalse(data.competitions.first().hasStandings)
    }
}
