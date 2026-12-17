package com.example.mobilki.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "teams")
data class TeamEntity(@PrimaryKey val id: String, val name: String, val country: String?, val logo: String?)

@Entity(tableName = "competition_seasons", primaryKeys = ["competitionId", "year"])
data class CompetitionSeasonEntity(
    val competitionId: String, val year: Int, val name: String, val country: String?,
    val type: String, val start: String?, val end: String?, val current: Boolean, val hasStandings: Boolean,
)

@Entity(tableName = "matches")
data class MatchEntity(
    @PrimaryKey val id: String, val competitionId: String, val competitionName: String,
    val season: Int, val round: String?, val homeId: String, val awayId: String,
    val kickoffEpochSecond: Long?, val status: String, val providerStatus: String,
    val homeGoals: Int?, val awayGoals: Int?, val regularHome: Int?, val regularAway: Int?,
    val extraHome: Int?, val extraAway: Int?, val penaltiesHome: Int?, val penaltiesAway: Int?,
    val scheduledDate: String? = null,
)

@Entity(tableName = "standings", primaryKeys = ["competitionId", "season", "groupName", "teamId"])
data class StandingEntity(
    val competitionId: String, val season: Int, val groupName: String, val teamId: String,
    val rank: Int, val played: Int, val won: Int, val drawn: Int, val lost: Int,
    val goalsFor: Int?, val goalsAgainst: Int?, val goalDifference: Int, val points: Int,
)

@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey val id: Int = 1, val scope: String, val syncedAtEpochMillis: Long,
    val selectedTeamId: String? = null,
)

@Entity(tableName = "favorite_teams")
data class FavoriteTeamEntity(
    @PrimaryKey val id: String, val name: String, val country: String?, val logo: String?,
)

@Entity(tableName = "search_competitions")
data class SearchCompetitionEntity(@PrimaryKey val id: String, val name: String, val country: String?)

@Entity(tableName = "search_teams", primaryKeys = ["competitionId", "id"])
data class SearchTeamEntity(
    val competitionId: String, val id: String, val name: String, val country: String?, val logo: String?,
)

@Entity(tableName = "favorite_competitions")
data class FavoriteCompetitionEntity(@PrimaryKey val id: String, val name: String, val country: String?)

@Entity(tableName = "daily_matches", primaryKeys = ["cacheKey", "fixture_id"])
data class DailyMatchEntity(
    val cacheKey: String,
    @androidx.room.Embedded(prefix = "fixture_") val fixture: MatchEntity,
    @androidx.room.Embedded(prefix = "home_") val home: TeamEntity,
    @androidx.room.Embedded(prefix = "away_") val away: TeamEntity,
)

@Entity(tableName = "day_sync")
data class DaySyncEntity(@PrimaryKey val cacheKey: String, val fetchedAtEpochMillis: Long)

@Dao
interface FootballDao {
    @Query("SELECT id, name, country, logo FROM search_teams WHERE id = :id ORDER BY competitionId LIMIT 1")
    suspend fun findCatalogTeam(id: String): TeamEntity?

    @Query("SELECT * FROM teams WHERE id = :id")
    suspend fun findScheduleTeam(id: String): TeamEntity?

    @Query("SELECT * FROM favorite_competitions ORDER BY name") fun observeFavoriteCompetitions(): Flow<List<FavoriteCompetitionEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putFavoriteCompetition(row: FavoriteCompetitionEntity)
    @Query("DELETE FROM favorite_competitions WHERE id = :id") suspend fun removeFavoriteCompetition(id: String)
    @Query("SELECT * FROM daily_matches WHERE cacheKey = :key") suspend fun dayMatches(key: String): List<DailyMatchEntity>
    @Query("SELECT * FROM day_sync WHERE cacheKey = :key") fun observeDaySync(key: String): Flow<DaySyncEntity?>
    @Query("SELECT * FROM day_sync WHERE cacheKey = :key") suspend fun daySync(key: String): DaySyncEntity?
    @Query("DELETE FROM daily_matches WHERE cacheKey = :key") suspend fun clearDay(key: String)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putDayMatches(rows: List<DailyMatchEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putDaySync(row: DaySyncEntity)
    @Transaction suspend fun replaceDay(key: String, rows: List<DailyMatchEntity>, sync: DaySyncEntity) {
        clearDay(key)
        putDayMatches(rows)
        putDaySync(sync)
    }
    @Transaction suspend fun readDay(key: String): Pair<List<DailyMatchEntity>, DaySyncEntity?> = dayMatches(key) to daySync(key)

    @Query("SELECT * FROM favorite_teams ORDER BY name") fun observeFavorites(): Flow<List<FavoriteTeamEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putFavorite(team: FavoriteTeamEntity)
    @Query("DELETE FROM favorite_teams WHERE id = :id") suspend fun removeFavorite(id: String)
    @Query("SELECT * FROM search_competitions ORDER BY name") fun observeSearchCompetitions(): Flow<List<SearchCompetitionEntity>>
    @Query("SELECT COUNT(*) FROM search_competitions") suspend fun searchCompetitionCount(): Int
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putSearchCompetitions(rows: List<SearchCompetitionEntity>)
    @Query("DELETE FROM search_competitions") suspend fun clearSearchCompetitions()
    @Query("SELECT * FROM search_teams WHERE competitionId = :competitionId ORDER BY name")
    fun observeSearchTeams(competitionId: String): Flow<List<SearchTeamEntity>>
    @Query("SELECT COUNT(*) FROM search_teams WHERE competitionId = :competitionId")
    suspend fun searchTeamCount(competitionId: String): Int
    @Query("DELETE FROM search_teams WHERE competitionId = :competitionId") suspend fun clearSearchTeams(competitionId: String)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putSearchTeams(rows: List<SearchTeamEntity>)

    @Transaction suspend fun replaceSearchCompetitions(rows: List<SearchCompetitionEntity>) {
        clearSearchCompetitions()
        putSearchCompetitions(rows)
    }

    @Transaction suspend fun replaceSearchTeams(competitionId: String, rows: List<SearchTeamEntity>) {
        clearSearchTeams(competitionId)
        putSearchTeams(rows)
    }
    @Query("SELECT * FROM teams ORDER BY name") suspend fun teams(): List<TeamEntity>
    @Query("SELECT * FROM competition_seasons ORDER BY name, year DESC") suspend fun competitions(): List<CompetitionSeasonEntity>
    @Query("SELECT * FROM matches ORDER BY kickoffEpochSecond IS NULL, kickoffEpochSecond, id") suspend fun matches(): List<MatchEntity>
    @Query("SELECT * FROM standings ORDER BY competitionId, season, groupName, rank") suspend fun standings(): List<StandingEntity>
    @Query("SELECT * FROM sync_state WHERE id = 1") fun observeSync(): Flow<SyncStateEntity?>
    @Query("SELECT * FROM sync_state WHERE id = 1") suspend fun syncState(): SyncStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putTeams(rows: List<TeamEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putCompetitions(rows: List<CompetitionSeasonEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putMatches(rows: List<MatchEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putStandings(rows: List<StandingEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putSync(row: SyncStateEntity)
    @Query("DELETE FROM teams") suspend fun clearTeams()
    @Query("DELETE FROM competition_seasons") suspend fun clearCompetitions()
    @Query("DELETE FROM matches") suspend fun clearMatches()
    @Query("DELETE FROM standings") suspend fun clearStandings()

    /** Stage-one inspector shows one selected probe scope. Failed probes never erase the previous scope. */
    @Transaction
    suspend fun replaceSnapshot(
        teams: List<TeamEntity>, competitions: List<CompetitionSeasonEntity>,
        matches: List<MatchEntity>, standings: List<StandingEntity>, sync: SyncStateEntity,
    ) {
        clearStandings()
        clearMatches()
        clearCompetitions()
        clearTeams()
        putTeams(teams)
        putCompetitions(competitions)
        putMatches(matches)
        putStandings(standings)
        putSync(sync)
    }

    @Transaction
    suspend fun readSnapshot(): StoredSnapshot = StoredSnapshot(teams(), competitions(), matches(), standings(), syncState())
}

data class StoredSnapshot(
    val teams: List<TeamEntity>, val competitions: List<CompetitionSeasonEntity>,
    val matches: List<MatchEntity>, val standings: List<StandingEntity>, val sync: SyncStateEntity?,
)

@Database(
    entities = [TeamEntity::class, CompetitionSeasonEntity::class, MatchEntity::class, StandingEntity::class,
        SyncStateEntity::class, FavoriteTeamEntity::class, SearchCompetitionEntity::class, SearchTeamEntity::class, FavoriteCompetitionEntity::class, DailyMatchEntity::class, DaySyncEntity::class],
    version = 3, exportSchema = true,
)
abstract class FootballDatabase : RoomDatabase() {
    abstract fun footballDao(): FootballDao

    companion object {
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE matches ADD COLUMN scheduledDate TEXT")
                db.execSQL("CREATE TABLE IF NOT EXISTS favorite_competitions (id TEXT NOT NULL, name TEXT NOT NULL, country TEXT, PRIMARY KEY(id))")
                db.execSQL("CREATE TABLE IF NOT EXISTS day_sync (cacheKey TEXT NOT NULL, fetchedAtEpochMillis INTEGER NOT NULL, PRIMARY KEY(cacheKey))")
                db.execSQL("CREATE TABLE IF NOT EXISTS daily_matches (cacheKey TEXT NOT NULL, fixture_id TEXT NOT NULL, fixture_competitionId TEXT NOT NULL, fixture_competitionName TEXT NOT NULL, fixture_season INTEGER NOT NULL, fixture_round TEXT, fixture_homeId TEXT NOT NULL, fixture_awayId TEXT NOT NULL, fixture_kickoffEpochSecond INTEGER, fixture_status TEXT NOT NULL, fixture_providerStatus TEXT NOT NULL, fixture_homeGoals INTEGER, fixture_awayGoals INTEGER, fixture_regularHome INTEGER, fixture_regularAway INTEGER, fixture_extraHome INTEGER, fixture_extraAway INTEGER, fixture_penaltiesHome INTEGER, fixture_penaltiesAway INTEGER, fixture_scheduledDate TEXT, home_id TEXT NOT NULL, home_name TEXT NOT NULL, home_country TEXT, home_logo TEXT, away_id TEXT NOT NULL, away_name TEXT NOT NULL, away_country TEXT, away_logo TEXT, PRIMARY KEY(cacheKey, fixture_id))")
            }
        }

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sync_state ADD COLUMN selectedTeamId TEXT")
                db.execSQL("CREATE TABLE IF NOT EXISTS favorite_teams (id TEXT NOT NULL, name TEXT NOT NULL, country TEXT, logo TEXT, PRIMARY KEY(id))")
                db.execSQL("CREATE TABLE IF NOT EXISTS search_competitions (id TEXT NOT NULL, name TEXT NOT NULL, country TEXT, PRIMARY KEY(id))")
                db.execSQL("CREATE TABLE IF NOT EXISTS search_teams (competitionId TEXT NOT NULL, id TEXT NOT NULL, name TEXT NOT NULL, country TEXT, logo TEXT, PRIMARY KEY(competitionId, id))")
            }
        }
    }
}
