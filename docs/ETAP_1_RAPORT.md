> Raport historyczny pierwszej integracji API-Football. Aktualny dostawca to football-data.org; patrz [raport migracji](MIGRACJA_FOOTBALL_DATA.md) i [README](../README.md).

# Etap 1 — fundament aplikacji i próba API

Data: 30.10.2026.

## Status

Warstwa techniczna została zaimplementowana. **Weryfikacja kompletności rzeczywistych terminarzy pozostaje nierozstrzygnięta z powodu błędu TLS w środowisku wykonania.** API-Football jest dostawcą wstępnie wybranym; raport nie potwierdza jeszcze jego pokrycia ani przydatności konkretnego abonamentu. Etap nie ma pełnego odbioru danych produkcyjnych.

## Zaimplementowany zakres

- Projekt Compose z nawigacją między ekranem diagnostycznym a informacją o prototypie; ViewModel i StateFlow.
- Klient API-Football v3: pobranie i wyszukiwanie zespołów, dostępne sezony zespołu, rozgrywki zespołu/sezonu, mecze wszystkich rozgrywek i tabele.
- DTO oddzielone od modeli domenowych i encji Room. Identyfikatory mają prefiks dostawcy.
- Baza Room: zespoły, sezony rozgrywek, mecze, wiersze tabel i informacja o ostatniej udanej synchronizacji; wyeksportowany schemat wersji 1.
- Repozytorium pobiera cały zakres przed transakcyjnym zapisem. Błąd lub niezgodna odpowiedź zachowuje poprzednie dane.
- Osobne bazy dla demonstracji i API; jawnie syntetyczne przykłady lig, pucharów, wyników i statusów.
- Obsługa nieznanego statusu, UTC, niepotwierdzonego terminu TBD, przełożenia, karnych i dogrywki; brak wyniku odróżniony od 0:0.
- Walidacja błędów wewnątrz HTTP 200, liczby wyników i kompletności odpowiedzi; HTTP 429 z respektowaniem `Retry-After`, bez automatycznej pętli żądań.
- Dane o liczbie wywołań, czasie synchronizacji i dostępnym limicie dobowym, jeśli dostawca poda nagłówek.
- Klucz pobierany z lokalnej konfiguracji wyłącznie do wariantu debug, bez logowania i bez śledzenia przez Git.
- Powtarzalny skrypt próby API z limitem żądań, odstępem między nimi, zatrzymaniem po błędzie sieci/TLS lub 401/403/429 i lokalnym zapisem udanych odpowiedzi.

## Decyzje architektoniczne

W etapie 1 wstrzykiwanie zależności realizuje jawny `AppContainer` i konstruktory. Dla jednego modułu i jednego ViewModelu pozwala to zachować mały, testowalny graf bez dodatkowego procesora Hilt. Hilt z draftu pozostaje możliwym rozszerzeniem przy rozbudowie aplikacji; kontrakty repozytorium nie zależą od kontenera.

Ekran diagnostyczny pokazuje jeden wybrany zespół/sezon. Ponowne udane pobranie zastępuje ten zakres. Gromadzenie danych dla wielu ulubionych, scalanie sezonów i pełna agenda należą do etapu 2. Wszystkie prace nad widgetem pozostają w etapie 3.

Endpointy używane w tym etapie nie przyjmują parametru `page` w ich udokumentowanym kontrakcie. Odpowiedź deklarująca więcej niż jedną stronę jest odrzucana jako niepełna, zamiast zapisywać część terminarza lub wysyłać nieobsługiwany parametr.

## Próba rzeczywistego dostawcy

Klucz znaleziono w ignorowanym `local.properties`, pod nazwą `API_FOOTBALL`, zapisany w cudzysłowie. Odczyt obsługuje tę postać bez zmiany lokalnego pliku.

Wykonano próbę połączenia ze statusem konta oraz ograniczoną próbę endpointu `/teams?id=339` skryptem `probe_api.py --max-requests 1`. Obie zatrzymały się podczas weryfikacji certyfikatu, przed uzyskaniem poprawnej odpowiedzi HTTP od API:

```text
SSLCertVerificationError: CERTIFICATE_VERIFY_FAILED
unable to get local issuer certificate
```

Diagnostyka TLS wskazała certyfikat dla `v3.football.api-sports.io` wystawiony przez `Infoblox, Inc.`. To obserwacja z bieżącego środowiska, nie potwierdzony błąd infrastruktury API-Football. Nie wyłączano weryfikacji TLS i nie wysłano klucza przez niezaufane połączenie. Nie udało się ustalić poprawności klucza, planu, faktycznego limitu ani odpowiedzi meczowych. Nie wiadomo, czy próby zużyły limit dostawcy; brak potwierdzonej odpowiedzi.

Lokalny raport skryptu: `.local/api-probe/20261030T181943Z/report.json` — jeden wpis `failure: tls_verification`. Katalog jest ignorowany przez Git, aby przyszłe odpowiedzi pozostały lokalne.

| Próba | Planowany zakres | Wynik |
| --- | --- | --- |
| Polska — Legia, ID 339 | Liga, puchar, ewentualne rozgrywki międzynarodowe, sezony 2026 i 2025 | Niezweryfikowane: TLS |
| Anglia — Arsenal, ID 42 | Liga, puchary krajowe i rozgrywki międzynarodowe | Niezweryfikowane: TLS |
| Hiszpania — Real Madrid, ID 541 | Liga, puchar, superpuchar i rozgrywki międzynarodowe | Niezweryfikowane: TLS |
| Szwecja — Malmö FF, ID 372 | Sezon roku kalendarzowego i puchary | Niezweryfikowane: TLS |
| Tabele i fazy | Liga, format grupowy/faza ligowa oraz puchar bez tabeli | Kontrakt sprawdzony lokalnie; rzeczywiste pokrycie niezweryfikowane |

Identyfikatory w tabeli są punktami wejścia do próby, a nazwy należy potwierdzić odpowiedzią `/teams`. Udział klubów w konkretnych rozgrywkach i sezonach wymaga porównania z ich oficjalnymi terminarzami. Starszy sezon należy dobrać do uprawnień konta; dostęp do katalogu sezonów nie oznacza dostępu do meczów każdego z nich.

## Warunek zamknięcia weryfikacji API

1. Uruchomić skrypt w środowisku z poprawnie weryfikowanym połączeniem do API; zachować limit żądań adekwatny do konta.
2. Potwierdzić nazwy zespołów i dostępne sezony; sprawdzić odpowiedzi dla ligi, pucharów, eliminacji i sąsiednich sezonów.
3. Porównać pełną listę meczów z oficjalnym terminarzem klubowym, w tym przełożenia i terminy nieustalone.
4. Zapisać liczbę braków, różnice dat/wyników, opóźnienia i koszt wywołań. Sprawdzić rzeczywiste tabele, grupy i puchar bez tabeli.
5. Zatwierdzić API-Football lub przeprowadzić tę samą próbę w Sportmonks, jeśli podstawowe rozgrywki nie są kompletne.

## Źródła techniczne

- [API-Football v3 — kontrakt endpointów i statusy](https://www.api-football.com/documentation_v3).
- [Room — oficjalna dokumentacja i wydania](https://developer.android.com/jetpack/androidx/releases/room).
- [Android Gradle Plugin — wbudowany Kotlin](https://developer.android.com/build/migrate-to-built-in-kotlin).

## Wyniki kompilacji i testów

- `:app:assembleDebug` i `:app:assembleDebugAndroidTest`: poprawna kompilacja APK aplikacji i testów.
- `:app:testDebugUnitTest`: **22 testy, 0 błędów** po poprawce diagnostyki sieci. Testy kontraktu JSON, mapowania statusów, dat UTC i zmiany czasu, wyników oraz komunikacji HTTP przez MockWebServer; dodatkowo rozróżnianie TLS, DNS, timeoutu, błędu klucza i limitu.
- `:app:connectedDebugAndroidTest`: **6 testów, 0 błędów** na izolowanym emulatorze Android 17 / API 37. Pięć testów repozytorium/Room oraz test ekranu Compose, wczytania przykładu, odtworzenia Activity i nawigacji.
- `:app:lintDebug`: **0 błędów**; ostrzeżenia dotyczą m.in. dostępnych nowszych zależności/SDK i nieużywanych zasobów szablonu. Nie rozszerzano zakresu do aktualizacji całego stosu.
- `:app:generateReleaseBuildConfig`: potwierdzono pusty klucz API w konfiguracji `release`.
- `git diff --check`: bez błędów formatowania w śledzonych zmianach; lokalny klucz i katalog odpowiedzi API są ignorowane przez Git.

Pierwsza próba testu UI wykryła problem Espresso 3.5.1 z usuniętym `InputManager.getInstance` w Androidzie 17. Zaktualizowano Espresso do 3.7.0, AndroidX Test Runner do 1.7.0 i rozszerzenie JUnit do 1.3.0; ponowna próba wszystkich sześciu testów przeszła. Poprawkę opisują [oficjalne wydania AndroidX Test](https://developer.android.com/jetpack/androidx/releases/test).

Nie przeprowadzono testu na fizycznym telefonie ani pomiarów jakości, opóźnień i kosztu rzeczywistych danych dostawcy. Testy lokalne potwierdzają implementację kontraktu i trwałość danych, nie rzeczywiste pokrycie rozgrywek.

## Poprawka po zgłoszeniu błędów IDE i pobierania

30.10.2026 użytkownik zgłosił nierozpoznane importy Compose Navigation/ViewModel oraz ogólny komunikat „Brak połączenia z API” dla zespołu 541 i sezonów 2026, 2025 oraz 2024.

- Kompilacja Gradle przechodziła poprawnie; log IDE wskazywał użycie starego modelu z pominięciem synchronizacji. Uruchomiono rzeczywistą akcję „Sync Project with Gradle Files” w Android Studio. Synchronizacja zakończyła się sukcesem w około 13 sekund, a błędy importów zniknęły w edytorze.
- Zastąpiono ogólny błąd sieci rozróżnieniem problemów TLS, DNS, timeoutu i niedostępności serwera. Odpowiedzi dostawcy rozróżniają teraz odrzucenie klucza, abonament, limit i parametry, bez wyświetlania surowej odpowiedzi mogącej zawierać dane wrażliwe.
- Ponowne `testDebugUnitTest`, `assembleDebug` oraz `lintDebug` przeszły poprawnie. Dodano cztery testy diagnostyki; liczba testów jednostkowych wzrosła z 18 do 22.
- Zainstalowano poprawione APK na uruchomionym emulatorze użytkownika, bez czyszczenia danych. Dla zespołu 541 i sezonu 2026 ręczna próba wykazała teraz jednoznacznie: „Nie można potwierdzić certyfikatu HTTPS API-Football”. To potwierdza blokadę także w aplikacji Android, niezależnie od wcześniejszej próby skryptem.
- Problem pobierania pozostaje zależny od poprawnego połączenia HTTPS w sieci. Nie wyłączano walidacji certyfikatów i nie zmieniano DNS ani ustawień zabezpieczeń użytkownika. Weryfikacja rzeczywistego pokrycia API pozostaje otwarta.
