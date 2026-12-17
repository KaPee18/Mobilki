# Migracja do football-data.org v4

Data: 30.10.2026. Status: wdrożona i sprawdzona na rzeczywistym API oraz fizycznym telefonie.

## Powód i zaakceptowany zakres

Darmowy plan API-Football nie udostępnił obecnego sezonu. Użytkownik zaakceptował rezygnację z Pucharu Króla na rzecz bezpłatnego dostępu do bieżącej La Ligi i Ligi Mistrzów przez football-data.org.

Aplikacja pokazuje rozgrywki dostępne dla konta, bez obietnicy pełnego terminarza wszystkich pucharów. Dostępne sezony i rozgrywki wynikają z odpowiedzi API. Wyniki i aktualizacje terminarza w darmowym planie mogą być opóźnione.

## Zmiany

- Klient Retrofit wskazuje `https://api.football-data.org/v4/` i wysyła `X-Auth-Token`.
- Konfiguracja używa `FOOTBALL_DATA_TOKEN`; brak automatycznego używania starego klucza API-Football. Token pozostaje lokalny i jest osadzany tylko w debug, w release jest pusty.
- Domyślny zespół to Real Madrid, ID **86**; pole sezonu jest puste, czyli bieżące sezony według dostawcy. Stare ID 541 nie jest mapowane po samej liczbie.
- Adapter pobiera zespół i uwierzytelniony katalog rozgrywek, a następnie wybiera rozgrywki zespołu dostępne na koncie. Nie odpytuje nieudostępnionych pucharów.
- Pobiera pełne opublikowane terminarze tych rozgrywek i wybiera mecze zespołu. Liczba elementów odpowiedzi jest walidowana; nie ma ograniczenia do kilku najbliższych spotkań.
- Tabele uwzględniają wyłącznie TOTAL, z osobną fazą/grupą. HOME/AWAY nie dublują zespołów. Brak tabeli (404) nie usuwa poprawnie pobranych spotkań.
- DTO football-data.org są mapowane na modele domenowe przed repozytorium. Zmieniono statusy, daty sezonów, nazwy i adresy herbów, wynik po dogrywce/karnych oraz format tabel.
- Nowa przestrzeń identyfikatorów `football-data:` i osobna baza `football-data-v4.db`. Stare dane API-Football nie są usuwane ani łączone z nowymi identyfikatorami.
- Żądania są wykonywane sekwencyjnie z odstępem około 6,1 sekundy. Klient respektuje HTTP 429 i nagłówki resetowania/pozostałych żądań. Nie uruchamia pętli automatycznych ponowień.
- Przepisano demonstrację i testy na kontrakt v4, zaktualizowano skrypt próby, README i draft produktu.

## Rzeczywista próba API

Token został dostarczony przez lokalną konfigurację. Żądanie `/teams/86` zwróciło HTTP 200, nazwę `Real Madrid CF` oraz udział w rozgrywkach 2014 i 2001.

Skrypt `python3 scripts/probe_api.py --team 86 --max-requests 6 --delay 7` wykonał sześć poprawnych żądań HTTP 200. Dane dotyczyły sezonu **2026/2027**:

| Zakres | Liczba |
| --- | --- |
| La Liga: wszystkie mecze opublikowane przez dostawcę | 380 |
| La Liga: mecze Realu | 38 |
| Liga Mistrzów: wszystkie opublikowane mecze | 144 |
| Liga Mistrzów: opublikowane mecze Realu | 8 |
| Tabela La Ligi TOTAL | 20 zespołów |
| Tabela Ligi Mistrzów TOTAL | 36 zespołów |

Odpowiedzi i raport znajdują się lokalnie w `.local/football-data-probe/20261030T191841Z/`, poza Git. Dostawca w tej próbie nie zwrócił nagłówka `X-RequestsAvailable`; aplikacja nie wymyśla pozostałego limitu i nadal stosuje odstępy między wywołaniami.

Późniejsze pary fazy pucharowej mogą nie być jeszcze znane. Zwrócona liczba ośmiu meczów Realu w LM opisuje stan opublikowanych danych w chwili próby, nie pełną liczbę spotkań klubu do końca turnieju.

## Sprawdzenie implementacji

- `:app:assembleDebug` i `:app:assembleDebugAndroidTest`: poprawna kompilacja.
- `:app:testDebugUnitTest`: **23 testy, 0 błędów**. Obejmują nowy nagłówek i adresy, bieżący i jawny sezon, wykluczenie niedostępnych rozgrywek, odstępy i reset limitu, 401/429, niepełne odpowiedzi, błędny JSON, TLS/DNS/timeout, mapowanie dat i wyników oraz grupy tabel.
- `:app:lintDebug`: **0 błędów**; pozostają ostrzeżenia dotyczące nowszych zależności/SDK i zasobów szablonu.
- **6 testów Android na fizycznym Samsungu SM-S911B, wszystkie poprawne**: trwałość Room po ponownym otwarciu, zachowanie danych po błędzie, deduplikacja, odrzucenie niewłaściwego sezonu, izolacja źródeł i obsługa ekranu Compose.
- Ręczna próba rzeczywistego pobierania w aplikacji na tym telefonie: **46 meczów, 2 rozgrywki/sezony, 56 wierszy tabel i 51 zespołów zapisanych w Room**. Nie wyłączano TLS ani nie zmieniano sieci urządzenia.
- Po zatrzymaniu procesu i ponownym uruchomieniu aplikacji odczytano ten sam zakres (46 meczów i 56 wierszy tabel) bez ponownego pobierania API.

Pełne porównanie każdego meczu z oficjalnym terminarzem klubowym oraz pomiar opóźnień dostawcy pozostają elementami pilotażu. Implementacja potwierdza działanie uzgodnionego darmowego zakresu na aktualnych danych.

## Źródła

- [Darmowy plan i limity](https://www.football-data.org/pricing).
- [Zakres rozgrywek](https://www.football-data.org/coverage).
- [Zespół i bieżące rozgrywki](https://docs.football-data.org/general/v4/team.html).
- [Mecze i tabele rozgrywek](https://docs.football-data.org/general/v4/competition.html).
- [Statusy, wyniki i nagłówki limitów](https://docs.football-data.org/general/v4/lookup_tables.html).
