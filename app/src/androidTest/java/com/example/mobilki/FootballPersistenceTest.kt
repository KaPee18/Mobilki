package com.example.mobilki

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.mobilki.fixtures.FixtureFootballSource
import com.example.mobilki.data.DefaultFootballRepository
import com.example.mobilki.data.local.FootballDatabase
import com.example.mobilki.data.remote.*
import com.example.mobilki.domain.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class FootballPersistenceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "stage-one-test-${UUID.randomUUID()}.db"
    private lateinit var database: FootballDatabase
    private lateinit var demo: FixtureFootballSource
    private val clock = Clock.fixed(Instant.parse("2026-10-30T12:00:00Z"), ZoneOffset.UTC)

    @Before fun setup() {
        database = Room.databaseBuilder(context, FootballDatabase::class.java, name).build()
        demo = FixtureFootballSource { path -> InstrumentationRegistry.getInstrumentation().context.assets.open(path).bufferedReader().use { it.readText() } }
    }
    @After fun cleanup() { database.close(); context.deleteDatabase(name) }
    private fun repository(source: FootballSource = demo) = DefaultFootballRepository(
        source, database.footballDao(), clock,
    )

    @Test fun snapshotSurvivesClosingAndReopeningRoom() = runTest {
        val result = repository().synchronize(900001, 2026)
        assertEquals(8, result.fixtureCount)
        database.close()
        database = Room.databaseBuilder(context, FootballDatabase::class.java, name).build()
        val snapshot = repository().observe().first()
        assertEquals(8, snapshot.matches.size)
        assertEquals(2, snapshot.competitions.size)
        assertEquals(3, snapshot.standings.size)
        assertEquals(clock.instant(), snapshot.syncedAt)
        assertEquals(Score(3, 4), snapshot.matches.first { it.status == MatchStatus.AFTER_PENALTIES }.penalties)
    }

    @Test fun failedSourceRequestPreservesEntirePreviousSnapshot() = runTest {
        repository().synchronize(900001, 2026)
        val before = repository().observe().first()
        val failing = object : FootballSource by demo {
            override suspend fun load(teamId: Int, season: Int?): SourceSnapshot = throw FootballFailure.Provider()
        }
        try { repository(failing).synchronize(900001, 2026); fail("Expected failure") }
        catch (_: FootballFailure.Provider) { }
        assertEquals(before, repository().observe().first())
    }

    @Test fun duplicateFixturesAreSavedOnce() = runTest {
        val duplicated = object : FootballSource by demo {
            override suspend fun load(teamId: Int, season: Int?): SourceSnapshot {
                val data = demo.load(teamId, season)
                return data.copy(matches = data.matches + data.matches.first())
            }
        }
        repository(duplicated).synchronize(900001, 2026)
        assertEquals(8, repository().observe().first().matches.size)
    }

    @Test fun wrongSeasonResponseCannotReplacePreviousSnapshot() = runTest {
        repository().synchronize(900001, 2026)
        val before = repository().observe().first()
        val wrongSeason = object : FootballSource by demo {
            override suspend fun load(teamId: Int, season: Int?): SourceSnapshot {
                val data = demo.load(teamId, season)
                return data.copy(matches = data.matches.map { it.copy(season = 2025) })
            }
        }
        try { repository(wrongSeason).synchronize(900001, 2026); fail("Expected failure") }
        catch (_: FootballFailure.InvalidPayload) { }
        assertEquals(before, repository().observe().first())
    }

    @Test fun favoritesSurviveReopeningAndRefreshingTheSchedule() = runTest {
        val team = Team("football-data:900001", "FC Przykład", "Polska", null)
        repository().setFavorite(team, true)
        repository().synchronize(900001, 2026)
        database.close()
        database = Room.databaseBuilder(context, FootballDatabase::class.java, name).build()
        assertEquals(listOf(team), repository().observeFavorites().first())
        repository().setFavorite(team, false)
        assertTrue(repository().observeFavorites().first().isEmpty())
        assertEquals(8, repository().observe().first().matches.size)
    }

    @Test fun searchCatalogIsCachedAndFavoriteDataIsIndependent() = runTest {
        repository().loadSearchCompetitions()
        repository().loadSearchTeams("football-data:900101")
        assertEquals(2, repository().observeSearchCompetitions().first().size)
        val team = repository().observeSearchTeams("football-data:900101").first().single()
        repository().setFavorite(team, true)
        repository().synchronize(900001, 2026)
        assertEquals(listOf(team), repository().observeFavorites().first())
        assertEquals(listOf(team), repository().observeSearchTeams("football-data:900101").first())
    }

    @Test fun dailyCacheAndFavoriteCompetitionsSurviveReopenWithoutReplacingTeamSchedule() = runTest {
        val date = java.time.LocalDate.parse("2026-10-24")
        val repo = repository()
        repo.synchronize(900001, 2026)
        val competition = SearchCompetition(providerId(900101), "Liga", "Polska")
        repo.setFavoriteCompetition(competition, true)
        repo.loadDay(date, ZoneOffset.UTC)
        val saved = repo.observeDay(date, ZoneOffset.UTC).first()
        assertEquals(1, saved.matches.size)
        database.close()
        database = Room.databaseBuilder(context, FootballDatabase::class.java, name).build()
        assertEquals(saved, repository().observeDay(date, ZoneOffset.UTC).first())
        assertEquals(listOf(competition), repository().observeFavoriteCompetitions().first())
        assertEquals(8, repository().observe().first().matches.size)
        val failing = object : FootballSource by demo {
            override suspend fun loadDay(date: java.time.LocalDate, zone: java.time.ZoneId): List<FootballMatch> = throw FootballFailure.Connection(ConnectionIssue.UNREACHABLE)
        }
        // A fresh cached day does not hit the network; a failed forced refresh preserves the cache.
        repository(failing).loadDay(date, ZoneOffset.UTC)
        try { repository(failing).loadDay(date, ZoneOffset.UTC, true); fail("Expected offline failure") }
        catch (_: FootballFailure.Connection) { }
        assertEquals(saved, repository().observeDay(date, ZoneOffset.UTC).first())
        repository().setFavoriteCompetition(competition, false)
        assertTrue(repository().observeFavoriteCompetitions().first().isEmpty())
    }

    @Test fun emptyDayIsCachedAndDoesNotEraseOtherDates() = runTest {
        val repo = repository()
        val date = java.time.LocalDate.parse("2026-10-24")
        repo.loadDay(date, ZoneOffset.UTC)
        repo.loadDay(date.plusDays(1), ZoneOffset.UTC)
        val empty = repo.observeDay(date.plusDays(1), ZoneOffset.UTC).first()
        assertNotNull(empty.syncedAt)
        assertTrue(empty.matches.isEmpty())
        assertEquals(1, repo.observeDay(date, ZoneOffset.UTC).first().matches.size)
    }

    @Test fun versionTwoMigrationPreservesFavoritesAndSearchCatalog() = runTest {
        val migrationName = "migration-v2-${UUID.randomUUID()}.db"
        val testContext = InstrumentationRegistry.getInstrumentation().context
        val schema = org.json.JSONObject(testContext.assets.open(
            "com.example.mobilki.data.local.FootballDatabase/2.json").bufferedReader().use { it.readText() }).getJSONObject("database")
        val legacy = context.openOrCreateDatabase(migrationName, 0, null)
        val entities = schema.getJSONArray("entities")
        for (index in 0 until entities.length()) {
            val entity = entities.getJSONObject(index)
            legacy.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName")))
        }
        legacy.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        legacy.execSQL("INSERT INTO room_master_table VALUES(42, ?)", arrayOf(schema.getString("identityHash")))
        legacy.execSQL("INSERT INTO favorite_teams VALUES('football-data:81','Barcelona',NULL,NULL)")
        legacy.execSQL("INSERT INTO search_competitions VALUES('football-data:2014','La Liga',NULL)")
        legacy.version = 2
        legacy.close()
        val upgraded = Room.databaseBuilder(context, FootballDatabase::class.java, migrationName)
            .addMigrations(FootballDatabase.MIGRATION_2_3).build()
        try {
            assertEquals("Barcelona", upgraded.footballDao().observeFavorites().first().single().name)
            assertEquals("La Liga", upgraded.footballDao().observeSearchCompetitions().first().single().name)
            assertTrue(upgraded.footballDao().observeFavoriteCompetitions().first().isEmpty())
        } finally { upgraded.close(); context.deleteDatabase(migrationName) }
    }

    @Test fun versionOneMigrationPreservesSavedMatches() = runTest {
        val migrationName = "migration-${UUID.randomUUID()}.db"
        val testContext = InstrumentationRegistry.getInstrumentation().context
        val schema = org.json.JSONObject(testContext.assets.open(
            "com.example.mobilki.data.local.FootballDatabase/1.json").bufferedReader().use { it.readText() }).getJSONObject("database")
        val legacy = context.openOrCreateDatabase(migrationName, 0, null)
        val entities = schema.getJSONArray("entities")
        for (index in 0 until entities.length()) {
            val entity = entities.getJSONObject(index)
            legacy.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName")))
        }
        legacy.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
        legacy.execSQL("INSERT INTO room_master_table VALUES(42, ?)", arrayOf(schema.getString("identityHash")))
        legacy.execSQL("INSERT INTO teams (id,name,country,logo) VALUES('football-data:86','Real Madrid CF',NULL,NULL)")
        legacy.execSQL("INSERT INTO teams (id,name,country,logo) VALUES('football-data:81','FC Barcelona',NULL,NULL)")
        legacy.execSQL("INSERT INTO matches (id,competitionId,competitionName,season,homeId,awayId,status,providerStatus,homeGoals,awayGoals) VALUES('football-data:1','football-data:2014','La Liga',2026,'football-data:86','football-data:81','FINISHED','FINISHED',2,1)")
        legacy.execSQL("INSERT INTO sync_state VALUES(1, 'Real Madrid CF · bieżące sezony', 1)")
        legacy.version = 1
        legacy.close()
        val upgraded = Room.databaseBuilder(context, FootballDatabase::class.java, migrationName)
            .addMigrations(FootballDatabase.MIGRATION_1_2, FootballDatabase.MIGRATION_2_3).build()
        try {
            val migrated = upgraded.footballDao().readSnapshot()
            assertEquals(1, migrated.matches.size)
            assertEquals(2, migrated.matches.single().homeGoals)
            assertTrue(upgraded.footballDao().observeFavorites().first().isEmpty())
            upgraded.footballDao().putFavorite(com.example.mobilki.data.local.FavoriteTeamEntity("football-data:86", "Real Madrid CF", null, null))
            assertEquals(1, upgraded.footballDao().observeFavorites().first().size)
        } finally {
            upgraded.close()
            context.deleteDatabase(migrationName)
        }
    }
}
