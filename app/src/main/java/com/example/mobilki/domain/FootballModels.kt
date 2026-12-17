package com.example.mobilki.domain

import java.time.Instant

/** IDs remain namespaced even if another provider is added later. */
fun providerId(id: Int) = "football-data:$id"

enum class MatchStatus(val label: String) {
    SCHEDULED("Zaplanowany"), TIME_UNCONFIRMED("Termin do ustalenia"),
    LIVE("Trwa"), BREAK("Przerwa"), FINISHED("Zakończony"),
    AFTER_EXTRA_TIME("Po dogrywce"), AFTER_PENALTIES("Po karnych"),
    POSTPONED("Przełożony"), CANCELLED("Odwołany"), SUSPENDED("Zawieszony"),
    INTERRUPTED("Przerwany"), ABANDONED("Niedokończony"),
    AWARDED("Wynik administracyjny"), WALKOVER("Walkower"), UNKNOWN("Nieznany status");

    companion object {
        fun fromProvider(code: String) = when (code) {
            "TIMED" -> SCHEDULED
            "SCHEDULED" -> TIME_UNCONFIRMED
            "IN_PLAY", "EXTRA_TIME", "PENALTY_SHOOTOUT" -> LIVE
            "PAUSED" -> BREAK
            "FINISHED" -> FINISHED
            "POSTPONED" -> POSTPONED
            "CANCELLED" -> CANCELLED
            "SUSPENDED" -> SUSPENDED
            "AWARDED" -> AWARDED
            else -> UNKNOWN
        }
    }
}

data class Team(val id: String, val name: String, val country: String?, val logo: String?)
data class CompetitionSeason(
    val competitionId: String, val name: String, val country: String?, val type: String,
    val year: Int, val start: String?, val end: String?, val current: Boolean,
    val hasStandings: Boolean,
)
data class Score(val home: Int?, val away: Int?) {
    fun display() = if (home != null && away != null) "$home : $away" else "—"
}
data class FootballMatch(
    val id: String, val competitionId: String, val competitionName: String, val season: Int,
    val round: String?, val home: Team, val away: Team, val kickoff: Instant?,
    val status: MatchStatus, val providerStatus: String,
    val score: Score, val regularTime: Score, val extraTime: Score, val penalties: Score,
    val scheduledDate: java.time.LocalDate? = null,
)
data class Standing(
    val competitionId: String, val season: Int, val group: String, val rank: Int,
    val team: Team, val played: Int, val won: Int, val drawn: Int, val lost: Int,
    val goalsFor: Int?, val goalsAgainst: Int?, val goalDifference: Int, val points: Int,
)
data class FootballSnapshot(
    val teams: List<Team> = emptyList(),
    val competitions: List<CompetitionSeason> = emptyList(),
    val matches: List<FootballMatch> = emptyList(),
    val standings: List<Standing> = emptyList(),
    val syncedAt: Instant? = null,
    val scope: String? = null,
    val selectedTeamId: String? = null,
)

data class SearchCompetition(val id: String, val name: String, val country: String?)

enum class ProviderIssue { PLAN, AUTHENTICATION, QUOTA, PARAMETERS, UNKNOWN }
enum class ConnectionIssue { TLS, DNS, TIMEOUT, UNREACHABLE }

sealed class FootballFailure(message: String) : Exception(message) {
    class MissingKey : FootballFailure("Brak tokenu football-data.org. Dodaj FOOTBALL_DATA_TOKEN do local.properties i przebuduj wersję debug. Token API-Football nie jest obsługiwany.")
    class Http(val code: Int) : FootballFailure(when (code) {
        401 -> "API odrzuciło autoryzację (HTTP 401). Sprawdź klucz oraz aktywność konta i przebuduj wersję debug."
        403 -> "API odmówiło dostępu (HTTP 403). Sprawdź uprawnienia konta oraz ewentualną blokadę w sieci."
        else -> "API zwróciło HTTP $code. Zapisane dane pozostają dostępne."
    })
    class RateLimited(val retryAfterSeconds: Long?) : FootballFailure(
        "Limit zapytań API. " + (retryAfterSeconds?.let { "Spróbuj za około $it s." } ?: "Spróbuj ponownie później."),
    )
    class Provider(val issue: ProviderIssue = ProviderIssue.UNKNOWN) : FootballFailure(when (issue) {
        ProviderIssue.PLAN -> "Ten sezon lub zakres danych nie jest dostępny w Twoim abonamencie API. Wybierz sezon objęty planem."
        ProviderIssue.AUTHENTICATION -> "API odrzuciło token. Sprawdź token i aktywność konta football-data.org, a następnie przebuduj wersję debug."
        ProviderIssue.QUOTA -> "Wyczerpano limit zapytań API. Poczekaj na odnowienie limitu konta."
        ProviderIssue.PARAMETERS -> "API odrzuciło parametry zapytania. Sprawdź ID zespołu oraz sezon."
        ProviderIssue.UNKNOWN -> "API zgłosiło błąd w odpowiedzi. Sprawdź plan, sezon, parametry i limit konta."
    })
    class Connection(val issue: ConnectionIssue) : FootballFailure(when (issue) {
        ConnectionIssue.TLS -> "Nie można potwierdzić certyfikatu HTTPS football-data.org. Sprawdź datę urządzenia, VPN lub filtr HTTPS w sieci. Dane nie zostały odświeżone."
        ConnectionIssue.DNS -> "Nie można odnaleźć serwera football-data.org. Sprawdź internet i ustawienia DNS urządzenia."
        ConnectionIssue.TIMEOUT -> "Serwer football-data.org nie odpowiedział na czas. Spróbuj ponownie później."
        ConnectionIssue.UNREACHABLE -> "Nie można połączyć się z serwerem football-data.org. Sprawdź sieć urządzenia."
    })
    class InvalidPayload : FootballFailure("Niepełna lub niezgodna odpowiedź API. Poprzedni zapis nie został zmieniony.")
    class NoData : FootballFailure("Brak obsługiwanych rozgrywek lub danych dla tego zespołu i sezonu. Sprawdź ID football-data.org i zakres darmowego planu.")
}

/** A date supplied without a confirmed time must not be displayed as midnight. */
fun FootballMatch.localDate(zone: java.time.ZoneId): java.time.LocalDate? =
    kickoff?.atZone(zone)?.toLocalDate() ?: scheduledDate

data class DailySchedule(val matches: List<FootballMatch> = emptyList(), val syncedAt: Instant? = null)

fun DailySchedule.favoriteMatches(date: java.time.LocalDate, zone: java.time.ZoneId,
    teamIds: Set<String>, competitionIds: Set<String>): List<FootballMatch> = matches
    .filter { it.localDate(zone) == date &&
        (it.home.id in teamIds || it.away.id in teamIds || it.competitionId in competitionIds) }
    .distinctBy { it.id }.sortedWith(compareBy<FootballMatch> { it.kickoff == null }.thenBy { it.kickoff }.thenBy { it.id })
