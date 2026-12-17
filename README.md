# Moja piłka — Android

Aplikacja w Kotlinie i Jetpack Compose z danymi football-data.org v4. [Plan aplikacji](DRAFT_APLIKACJI.md), [raport migracji dostawcy](docs/MIGRACJA_FOOTBALL_DATA.md).

[Tutorial od podstaw w Android Studio](docs/TUTORIAL_ANDROID_STUDIO.md) prowadzi przez funkcje aplikacji, kod ekranów, stan i efekty w Compose.

## Uruchomienie

Wymagania: Android Studio, JDK 21, SDK Android 36.1, Android 11 lub nowszy.

1. Utwórz darmowe konto na https://www.football-data.org/client/register.
2. Dodaj do ignorowanego przez Git `local.properties`:

   ```properties
   FOOTBALL_DATA_TOKEN=twoj_token
   ```

   Obsługiwany jest cudzysłów; zmienna środowiskowa `FOOTBALL_DATA_TOKEN` ma pierwszeństwo.
3. Zsynchronizuj Gradle i uruchom wariant debug.

## Nawigacja

Dolny pasek zawiera cztery zakładki:

- **Ulubione** — ekran startowy. Pokazuje zapisane drużyny, ulubione rozgrywki i terminarz wybranego klubu. Kliknięcie rozgrywek otwiera ich mecze dnia. Pierwsze uruchomienie wyświetla przycisk „Wyszukaj drużynę”.
- **Bieżące** — domyślnie dzisiaj; kalendarz, przewijany pasek dni z zaznaczoną datą i przycisk „Dzisiaj”. Pokazuje sumę meczów ulubionych drużyn i rozgrywek z wybranego dnia, bez duplikatów. Rozgrywki oznaczysz gwiazdką pod ich wyborem w „Wyszukaj”; usuniesz także na ekranie „Bieżące”.
- **O aplikacji** — informacje o funkcjach, dostawcy i zakresie danych.
- **Wyszukaj** — wybierz rozgrywki, wpisz nazwę klubu i zaznacz gwiazdkę, aby dodać go do ulubionych. Ponowne zaznaczenie usuwa drużynę z listy.

Listę zespołów pobieramy dla wybranych rozgrywek dostępnych na koncie. Domyślnie wybierana jest La Liga, jeśli jest dostępna. Wpisywanie nazwy filtruje lokalną listę bez kolejnych żądań API, także bez rozróżniania wielkości liter i znaków diakrytycznych. Można odświeżyć listę ręcznie. Pobrane katalogi są zachowywane na urządzeniu.

W „Ulubionych” wybierz „Pokaż terminarz” przy drużynie lub „Odśwież terminarz”. Pierwsze pobranie dwóch rozgrywek może trwać około 30–45 sekund ze względu na darmowy limit 10 żądań/minutę. Wybranie już zapisanego terminarza odczytuje cache.

Obecna wersja pokazuje pełny pobrany terminarz jednej wybranej drużyny. Wszystkie zapisane spotkania są dostępne przez przewijanie listy, bez limitu 20 i bez dodatkowych zapytań API. Dzienna agenda wszystkich ulubionych jest dostępna w „Bieżące”; pełna agenda wielodniowa i dodatkowe filtry pozostają w etapie 2. Tryb demonstracyjny i przyciski wczytywania przykładów zostały usunięte.

## Konto Firebase

W **Ulubione → Konto** można utworzyć konto e-mail/hasło, zalogować się, zresetować hasło i wylogować. Po zalogowaniu i potwierdzeniu adresu e-mail ulubione drużyny i rozgrywki są zapisywane w Cloud Firestore osobno dla każdego użytkownika; bez logowania działa dotychczasowy lokalny zapis. Po rejestracji wysyłany jest link weryfikacyjny. Ekran konta pozwala wysłać go ponownie i sprawdzić potwierdzenie. Do tego czasu dostępna jest lokalna lista; synchronizacja oraz import są dostępne dla potwierdzonego adresu. Istniejące ulubione można skopiować na konto przyciskiem na ekranie konta. Po aktualizacji trzeba ponownie opublikować `firestore.rules`, które wymagają `email_verified`.

Do uruchomienia potrzebny jest własny projekt Firebase, plik `app/google-services.json`, włączony dostawca Email/Password i baza Firestore z regułami z `firestore.rules`. Bez tego aplikacja nadal się kompiluje i działa lokalnie, a ekran konta pokazuje informację o brakującej konfiguracji. Pełna instrukcja: [docs/FIREBASE.md](docs/FIREBASE.md). Konfiguracja Firebase jest niezależna od tokenu football-data.org.

## Dane i zapis

Dla Realu darmowy zakres obejmuje La Ligę i Ligę Mistrzów, bez Pucharu Króla. Pobieramy bieżące sezony wskazane przez dostawcę; wyniki i zmiany terminarza mogą być opóźnione. Przyszłe pary pucharowe pojawiają się po ich publikacji.

Ulubione są zapisane osobno od oglądanego terminarza, więc odświeżenie meczów nie usuwa listy drużyn. Room w wersji 3 ma migracje 1→2→3 zachowujące poprzednie wyniki i ulubione. Dodano ulubione rozgrywki oraz osobny cache meczów dnia. Nie używamy destrukcyjnej migracji. Błąd pobierania zachowuje poprzedni terminarz i zapisane mecze dnia. Nawet pusty dzień jest zapisywany.

Dzienny widok pobiera `/v4/matches` dla zakresu UTC obejmującego cały dzień w strefie urządzenia, następnie filtruje lokalną datę i ulubione. Jeden mecz dwóch ulubionych jest pokazywany raz. Przesuwanie paska dni nie pobiera danych; wybranie daty dotknięciem wczytuje jej mecze. Świeży cache jest używany przez minutę dla dzisiaj i 15 minut dla pozostałych dni; „Odśwież” wymusza pobranie. Obowiązuje zakres danych i historii dostępny w planie API. Data i godzina są wyróżnione na kartach; przy niepotwierdzonej godzinie aplikacja pokazuje znaną datę i „Godzina do ustalenia”.

Token jest osadzany tylko w debug. Wersja release ma pusty token; przed dystrybucją wymagany będzie backend. Nie zapisujemy tokenu w logach ani śledzonych plikach.

## Struktura

- `domain`: modele, kontrakt repozytorium i błędy.
- `data/remote`: DTO, klient Retrofit z `X-Auth-Token`, adapter i kontrola limitów.
- `data/local`: Room, migracje, DAO i transakcje; schematy w `app/schemas`.
- `data`: mapowanie, zapis ulubionych, cache terminarza i katalogów wyszukiwania.
- `feature/diagnostics`: stan ekranów oraz ekrany ulubionych, bieżących meczów, wyszukiwania i informacji.
- `src/sharedTest`: dane i helpery przeznaczone wyłącznie dla testów; nie trafiają do produkcyjnego APK.
- `scripts/probe_api.py`: ograniczona budżetem próba API; odpowiedzi zapisuje w ignorowanym `.local/football-data-probe`.

## Sprawdzenie

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
./gradlew :app:connectedDebugAndroidTest
python3 scripts/probe_api.py --team 86 --max-requests 6 --delay 7
```

Testy API używają MockWebServer. Testy Android sprawdzają m.in. migrację bazy, zachowanie wyników, trwałość ulubionych, katalog wyszukiwania i dolną nawigację, bez wykonywania zewnętrznych żądań.

Przy nierozpoznanych importach wykonaj „Sync Project with Gradle Files” w Android Studio. HTTP 401 oznacza problem z tokenem, 403 — dostępem konta do danych, a 429 — limit zapytań. Błąd TLS/DNS dotyczy połączenia urządzenia z serwerem.

Źródła: [darmowy plan](https://www.football-data.org/pricing), [pokrycie](https://www.football-data.org/coverage), [dokumentacja v4](https://docs.football-data.org/general/v4/index.html).
