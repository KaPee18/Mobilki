# Moja piłka od podstaw

Ten tutorial prowadzi od pierwszego uruchomienia do prześledzenia w kodzie tego, co się dzieje po dotknięciu daty, gwiazdki albo przycisku skanowania. Przykłady pochodzą z aplikacji **Moja piłka**, napisanej w Kotlinie i Jetpack Compose.

Otwórz ten plik w Android Studio z widoku **Project**. W edytorze Markdown możesz czytać tekst w podglądzie lub w trybie dzielonym. Linki prowadzą do plików w tym projekcie. W edytorze możesz przejść do celu przez **Ctrl+klik**. Przy przykładach podaję nazwy funkcji, które możesz wyszukać po otwarciu pliku. [Obsługa plików i linków Markdown w IDE JetBrains](https://www.jetbrains.com/help/idea/markdown.html#links)

## 1. Uruchom aplikację

1. Otwórz katalog `Mobilki` w Android Studio i zsynchronizuj Gradle. Projekt korzysta z JDK 21, SDK Android 36.1 i uruchamia się od Androida 11. Konfigurację znajdziesz w [app/build.gradle.kts](../app/build.gradle.kts).
2. Wybierz wariant **debug** i urządzenie, np. **Medium Phone** z Device Managera lub telefon po USB. Uruchom moduł **app** przyciskiem **Run**.
3. Aby pobierać prawdziwe wyniki i terminarze, dodaj token `FOOTBALL_DATA_TOKEN` do lokalnego `local.properties`. [Instrukcja uruchomienia w README](../README.md#uruchomienie)
4. Aby korzystać z kont Firebase, skonfiguruj `app/google-services.json`, logowanie e-mail i hasło oraz reguły Firestore. Aplikację można uruchomić bez Firebase i zapisywać ulubione na urządzeniu. [Konfiguracja Firebase](FIREBASE.md)

## 2. Co można zrobić w aplikacji

| Funkcja | Jak jej użyć | Gdzie zacząć czytać kod |
| --- | --- | --- |
| Wyszukiwanie | W **Wyszukaj** wybierz rozgrywki i wpisz nazwę klubu. Katalog rozgrywek i drużyn jest pobierany oddzielnie. Wpisywanie tekstu filtruje już wczytaną listę. | [DiagnosticsScreen.kt][screens] — `SearchScreen` i `normalized`. [DiagnosticsViewModel.kt][model] — `openSearch`, `selectCompetition` i `setSearchQuery`. |
| Ulubione drużyny i rozgrywki | Dotknij gwiazdki obok drużyny lub pod wyborem rozgrywek. **Ulubione** to domyślny ekran aplikacji. Możesz tu też usunąć zapisane pozycje. | [DiagnosticsScreen.kt][screens] — `FavoritesScreen` i `FavoriteButton`. [DiagnosticsViewModel.kt][model] — `setFavorite` i `setFavoriteCompetition`. |
| Terminarz drużyny | W **Ulubionych** wybierz klub. Zobaczysz jego rozegrane i przyszłe spotkania ze wszystkich pobranych rozgrywek objętych planem API. Lista pokazuje cały pobrany terminarz. | [DiagnosticsViewModel.kt][model] — `openTeam` i `refresh`. [FootballSource.kt][source] — `load`. |
| Mecze danego dnia | W **Bieżące** wybierz datę na pasku dni lub w kalendarzu. Aplikacja domyślnie pokazuje dzisiaj i łączy mecze ulubionych drużyn oraz rozgrywek. Spotkanie pasujące do obu kryteriów pojawia się raz. | [CurrentScreen.kt][current] — `CurrentScreen` i `DateSelectorTabs`. [FootballModels.kt][models] — `favoriteMatches`. |
| Konto i synchronizacja | Wejdź w **Ulubione → Konto**. Możesz się zarejestrować, zalogować, potwierdzić e-mail, zresetować hasło lub się wylogować. Potwierdzone konto daje dostęp do ulubionych w chmurze. | [AccountScreen.kt][account-screen] i [AccountViewModel.kt][account-model]. |
| Kod QR drużyny | W **Ulubionych** dotknij ikony udostępniania przy klubie. Na drugim urządzeniu otwórz **Wyszukaj → Skanuj kod QR**, użyj aparatu i potwierdź dodanie drużyny. | [TeamQrScreens.kt][qr-screen] — `TeamQrDialog` i `ScanTeamScreen`. [QrCameraPreview.kt][camera] — podgląd i analiza klatek aparatu. |
| Informacje i motyw | Zakładka **O aplikacji** opisuje źródło danych. Motyw jasny lub ciemny jest wybierany na podstawie ustawień Androida. | [DiagnosticsScreen.kt][screens] — `AboutScreen`. [Theme.kt][theme] — `MobilkiTheme`. |

Dostęp do rozgrywek zależy od planu football-data.org. Kod pobiera również tabele dla obsługiwanych rozgrywek i zapisuje je w bazie. Osobny ekran tabel i widget są opisane w [planie projektu](../DRAFT_APLIKACJI.md).

## 3. Od czego zaczyna się wyświetlanie ekranów

1. [AndroidManifest.xml](../app/src/main/AndroidManifest.xml) deklaruje `FootballApplication` i startową `MainActivity`. [FootballApplication.kt][application] udostępnia `AppContainer`.
2. [AppContainer.kt][container] przygotowuje repozytorium i jego zależności. Repozytorium zna Room, klienta football-data.org i, gdy jest skonfigurowane, Firebase. Ekran otrzymuje dane przez ViewModel.
3. W [MainActivity.kt][activity] metoda `onCreate()` wywołuje `setContent`. Wewnątrz `MobilkiTheme` tworzone są `DiagnosticsViewModel` i `AccountViewModel`, a `FootballApp` buduje nawigację.
4. `NavHost` zaczyna od trasy `favorites` i wywołuje `FavoritesScreen`. Dotknięcie **Bieżące** na dolnym pasku wywołuje `selectTab("current")`, a trasa `current` uruchamia `CurrentScreen`.

Funkcja oznaczona `@Composable` opisuje fragment interfejsu. `Text(...)` określa treść, `Column` układa elementy pionowo, `Row` poziomo, a `Button(onClick = ...)` deklaruje akcję przycisku. `LazyColumn` tworzy elementy listy w miarę potrzeb, gdy przewijasz ekran.

Pierwsze wykonanie funkcji dla danego fragmentu UI to **kompozycja**. Jeśli odczytany przez ten fragment stan się zmieni, Compose planuje **rekompozycję** i może ponownie wykonać funkcje, które potrzebują nowych wartości. Dlatego tekst, zaznaczenie daty i lista kart mogą się zmienić w odpowiedzi na nowy stan. [Stan i rekompozycja w Compose](https://developer.android.com/develop/ui/compose/state)

## 4. Odpowiedniki `useState` i `useEffect`

Te funkcje daje **Jetpack Compose**. Kotlin jest językiem, w którym ich używamy.

| Znane z Reacta | Odpowiednik lub najbliższa funkcja w Compose | Zastosowanie w projekcie |
| --- | --- | --- |
| `useState` dla stanu elementu | `remember { mutableStateOf(...) }` | Otwarte menu rozgrywek w `SearchScreen`. `remember` zachowuje wartość między rekompozycjami, a `mutableStateOf` pozwala Compose śledzić jej zmiany. |
| Stan UI do odtworzenia po obrocie | `rememberSaveable { mutableStateOf(...) }` | Otwarcie kalendarza i identyfikator klubu w oknie QR. Dla zapisywalnych typów, np. `Boolean` i `String`, stan może zostać odtworzony po odtworzeniu ekranu przez Androida. |
| Stan używany przez kilka ekranów | `ViewModel` i `StateFlow`, odczyt przez `collectAsStateWithLifecycle()` | Ulubione, katalog wyszukiwania i wybrana data. ViewModel publikuje aktualny stan, a Compose obserwuje go zgodnie z cyklem życia ekranu. |
| `useEffect` zależny od wartości | `LaunchedEffect(klucz1, klucz2)` | Wczytanie meczów po wejściu w **Bieżące** albo po zmianie daty. Compose uruchamia blok jako korutynę, gdy efekt pojawia się w kompozycji. Zmiana klucza uruchamia nową korutynę po anulowaniu poprzedniej. Wyjście efektu z kompozycji też anuluje jego korutynę. |
| `useEffect` z funkcją sprzątającą | `DisposableEffect(...)` i `onDispose` | Podpięcie podglądu aparatu i odpięcie go po wyjściu ze skanera. |

[Stan w Jetpack Compose](https://developer.android.com/develop/ui/compose/state) · [Efekty w Jetpack Compose](https://developer.android.com/develop/ui/compose/side-effects)

### Przykład lokalny z oknem kodu QR

W `FavoritesScreen` zmienna `sharedTeamId` jest początkowo pusta. Ikona udostępniania zapisuje w niej ID klubu. Compose ponownie sprawdza blok, który czyta tę zmienną, znajduje drużynę i wyświetla `TeamQrDialog`. Zamknięcie okna ustawia `sharedTeamId` na `null`, więc dialog znika. [DiagnosticsScreen.kt][screens]

Uproszczony fragment z tego ekranu pokazuje związek między stanem, warunkiem i akcją użytkownika.

```kotlin
var sharedTeamId by rememberSaveable { mutableStateOf<String?>(null) }

state.favorites.firstOrNull { it.id == sharedTeamId }?.let { team ->
    TeamQrDialog(team) { sharedTeamId = null }
}

// W wierszu wybranej drużyny
IconButton(onClick = { sharedTeamId = team.id }) {
    NavigationGlyph("share")
}
```

### Przykład z ViewModel i datą meczu

`DiagnosticsViewModel` ma prywatne `MutableStateFlow(DiagnosticsState())`. Ekran dostaje tylko odczyt `state = mutableState.asStateFlow()`. Metoda `selectDate()` aktualizuje stan przez `copy(...)`. `FootballApp` odczytuje go w Compose, a `CurrentScreen` dostaje nową wartość jako parametr. [DiagnosticsViewModel.kt][model] · [MainActivity.kt][activity]

```kotlin
// FootballApp obserwuje stan ViewModelu
val state by model.state.collectAsStateWithLifecycle()

// CurrentScreen uruchamia akcję po wejściu lub po zmianie kluczy
LaunchedEffect(date, hasFavorites) {
    if (hasFavorites) onEnter()
}
```

Tu `onEnter()` wywołuje `model.refreshCurrent()`. Samo pobieranie jest uruchamiane przez `viewModelScope` w ViewModelu i ma własny cykl życia. W tym projekcie `selectDate()` anuluje poprzednie pobieranie dnia, kiedy użytkownik wybierze inną datę. [CurrentScreen.kt][current] · [DiagnosticsViewModel.kt][model]

## 5. Co wyzwala poszczególne akcje

| Zdarzenie | Miejsce w kodzie | Efekt dla użytkownika |
| --- | --- | --- |
| Otwarcie zakładki **Wyszukaj** | `LaunchedEffect(Unit)` w `SearchScreen` | Przy wejściu kompozycji ekranu `openSearch()` wczytuje katalog z Room lub API. Stały klucz `Unit` wiąże efekt z wejściem ekranu do kompozycji. [DiagnosticsScreen.kt][screens] · [DiagnosticsViewModel.kt][model] |
| Wpisanie litery w wyszukiwarce | `OutlinedTextField(onValueChange = onQuery)` | `setSearchQuery()` zmienia stan, a `remember(state.searchTeams, state.searchQuery)` oblicza pasujące kluby z bieżącej listy. [DiagnosticsScreen.kt][screens] · [DiagnosticsViewModel.kt][model] |
| Dotknięcie gwiazdki | `IconToggleButton(onCheckedChange = ...)` | Repozytorium zapisuje lub usuwa pozycję. Obserwacja ulubionych dostarcza nową listę, a ikona i ekran **Ulubione** aktualizują się. [DiagnosticsScreen.kt][screens] · [DiagnosticsViewModel.kt][model] |
| Otwarcie kalendarza | `onClick = { calendar = true }` | Zmiana lokalnego stanu wyświetla `DatePickerDialog`. Datę zmienia dopiero potwierdzenie wyboru. [CurrentScreen.kt][current] |
| Wybranie daty lub powrót do **Dzisiaj** | `onDate(...)`, `selectDate()` i `LaunchedEffect(date, hasFavorites)` | Zaznaczenie przeskakuje na wybrany dzień, pasek podąża za zaznaczeniem i wczytują się mecze. Przesunięcie palcem po pasku służy do przewijania. Dotknięcie już wybranej daty pozostawia tę samą wartość stanu. [CurrentScreen.kt][current] · [DiagnosticsViewModel.kt][model] |
| Dotknięcie **Odśwież** w **Bieżące** | `onRefresh` podpięte do `refreshCurrent(true)` | Nawet przy tej samej dacie aplikacja próbuje pobrać świeże mecze, pomijając sprawdzenie świeżości zapisu lokalnego. [MainActivity.kt][activity] · [DefaultFootballRepository.kt][repository] |
| Powrót z poczty do aplikacji | `LifecycleEventEffect(Lifecycle.Event.ON_RESUME)` | Aplikacja sprawdza status konta oczekującego na weryfikację. To samo można wywołać w **Konto → Sprawdź potwierdzenie**. [MainActivity.kt][activity] · [AccountViewModel.kt][account-model] |
| Odczyt poprawnego QR przez aparat | `onCode` ustawia `teamId`, a `LaunchedEffect(teamId, attempt)` odszukuje klub | Pojawia się nazwa drużyny i przycisk **Dodaj do ulubionych**. Naciśnięcie przycisku zapisuje drużynę. [TeamQrScreens.kt][qr-screen] |

## 6. Skąd biorą się dane na karcie meczu

Prześledź przypadek **Bieżące → wybór innej daty**. Przepływ ma dwie części. Akcja użytkownika idzie od widoku do logiki, a gotowe dane wracają jako stan.

```text
Kliknięcie dnia → selectDate → nowa data w StateFlow → LaunchedEffect
                     ↓
         refreshCurrent → repozytorium → Room lub football-data.org
                     ↓
         Room → obserwacja dnia → nowy stan → CurrentScreen → MatchCard
```

1. `DateSelectorTabs` zgłasza datę do ViewModelu. `selectDate()` resetuje wynik poprzedniego dnia i przełącza `observeDay()` na nową datę. [CurrentScreen.kt][current] · [DiagnosticsViewModel.kt][model]
2. `LaunchedEffect` uruchamia `refreshCurrent()`, o ile masz ulubione. `loadDay()` sprawdza świeżość danych w Room. Przy starszym lub brakującym zapisie źródło pobiera mecze dla zakresu UTC obejmującego dzień w strefie urządzenia. [DefaultFootballRepository.kt][repository] · [FootballSource.kt][source]
3. [FootballApi.kt][api] definiuje żądania Retrofit. [ApiDtos.kt][dtos] opisuje format odpowiedzi, a [FootballMappers.kt][mappers] tłumaczy dane na modele, takie jak `FootballMatch`, i rekordy zapisywane w Room. [FootballDatabase.kt][db] zawiera tabele, DAO i migracje.
4. Gdy stan dnia dostarczy mecze, `favoriteMatches()` wybiera spotkania pasujące do drużyn **lub** rozgrywek, usuwa powtórzenia i porządkuje listę. `items(matches)` w `CurrentScreen` przekazuje mecze do `MatchCard`, która wyświetla drużyny, wynik, status, datę i godzinę. [FootballModels.kt][models] · [CurrentScreen.kt][current] · [DiagnosticsScreen.kt][screens]

Terminarz całego klubu działa podobnie, ale `synchronize()` zapisuje osobny zestaw danych pobrany dla jednego wybranego zespołu. Lista ulubionych jest zapisywana osobno. [DefaultFootballRepository.kt][repository]

## 7. Jak działają konto, zapis ulubionych i aparat

### Konto Firebase

`AccountScreen` trzyma dane formularza jako stan UI. `AccountViewModel` sprawdza formularz i wywołuje metody warstwy `Accounts`. `FirebaseAccounts` korzysta z Firebase Authentication, a zmiana sesji jest obserwowana jako stan. Po rejestracji aplikacja wysyła link. Po powrocie z poczty `refreshVerification()` ponownie pobiera dane użytkownika i odświeża token dla Firestore. [AccountScreen.kt][account-screen] · [AccountViewModel.kt][account-model] · [FirebaseAccounts.kt][firebase-auth]

`AccountFootballRepository` wybiera źródło ulubionych. W trybie lokalnym korzysta z **Room**, a dla zalogowanego użytkownika z potwierdzonym adresem korzysta z **Cloud Firestore**. Przycisk **Skopiuj lokalne ulubione na konto** pozwala przenieść pozycje do listy danego konta. Reguły po stronie serwera sprawdzają, czy `uid` należy do właściciela listy i czy token zawiera `email_verified`. [AccountFootballRepository.kt][account-repo] · [FirestoreFavorites.kt][firestore] · [firestore.rules](../firestore.rules)

### Skanowanie drużyny aparatem

Kod QR jest rysowany w `Canvas` i zawiera identyfikator drużyny, np. `mobilki:team:v1:football-data:81` dla FC Barcelony. Po zeskanowaniu aplikacja sprawdza format kodu i odszukuje nazwę klubu w danych lokalnych lub w football-data.org. Użytkownik potwierdza zapis na ekranie. [TeamQrCode.kt][qr-code] · [TeamQrScreens.kt][qr-screen] · [DefaultFootballRepository.kt][repository]

Po przyznaniu uprawnienia `QrCameraPreview` wiąże podgląd i analizę klatek CameraX z cyklem życia ekranu. ZXing odczytuje kod z kolejnych klatek, a po pierwszym odczycie `onCode` przekazuje wynik do ekranu. Po zniknięciu podglądu `DisposableEffect` w `onDispose` odłącza analizę i zwalnia zasoby kamery. [QrCameraPreview.kt][camera] · [AndroidManifest.xml](../app/src/main/AndroidManifest.xml)

## 8. Prześledź działanie w debugerze

1. Otwórz [CurrentScreen.kt][current] i ustaw breakpoint wewnątrz `LaunchedEffect(date, hasFavorites)` przy `if (hasFavorites) onEnter()`. Ustaw drugi w [DiagnosticsViewModel.kt][model] na początku `selectDate()`.
2. Uruchom **Debug app**, wybierz co najmniej jedną ulubioną drużynę i wejdź w **Bieżące**. Debuger zatrzyma się w efekcie wejścia na ekran. Wznów wykonanie.
3. Dotknij innego dnia. Najpierw zatrzymasz się w `selectDate()`. Wznów wykonanie i zobacz, że efekt uruchamia się z nową datą. Przewiń pasek bez wybierania dnia i porównaj zachowanie.
4. Otwórz [DiagnosticsScreen.kt][screens] i znajdź `sharedTeamId`. Ustaw breakpoint wewnątrz `onClick` ikony udostępniania. W **Ulubionych** dotknij ikony, wznów wykonanie i zobacz, kiedy pojawi się okno QR.

Jeśli chcesz zobaczyć, jak projekt sprawdza te przypadki automatycznie, zacznij od [DiagnosticsScreenTest.kt][ui-tests] z przykładami kliknięć i asercji UI, [DailyScheduleTest.kt][day-tests] z filtrowaniem meczów i [TeamQrCodeTest.kt][qr-tests] z odczytem kodu z klatki testowej.

[activity]: ../app/src/main/java/com/example/mobilki/MainActivity.kt
[application]: ../app/src/main/java/com/example/mobilki/FootballApplication.kt
[container]: ../app/src/main/java/com/example/mobilki/di/AppContainer.kt
[screens]: ../app/src/main/java/com/example/mobilki/feature/diagnostics/DiagnosticsScreen.kt
[model]: ../app/src/main/java/com/example/mobilki/feature/diagnostics/DiagnosticsViewModel.kt
[current]: ../app/src/main/java/com/example/mobilki/feature/diagnostics/CurrentScreen.kt
[account-screen]: ../app/src/main/java/com/example/mobilki/feature/account/AccountScreen.kt
[account-model]: ../app/src/main/java/com/example/mobilki/feature/account/AccountViewModel.kt
[qr-screen]: ../app/src/main/java/com/example/mobilki/feature/teamqr/TeamQrScreens.kt
[camera]: ../app/src/main/java/com/example/mobilki/feature/teamqr/QrCameraPreview.kt
[qr-code]: ../app/src/main/java/com/example/mobilki/feature/teamqr/TeamQrCode.kt
[theme]: ../app/src/main/java/com/example/mobilki/ui/theme/Theme.kt
[repository]: ../app/src/main/java/com/example/mobilki/data/DefaultFootballRepository.kt
[account-repo]: ../app/src/main/java/com/example/mobilki/data/account/AccountFootballRepository.kt
[firebase-auth]: ../app/src/main/java/com/example/mobilki/data/account/FirebaseAccounts.kt
[firestore]: ../app/src/main/java/com/example/mobilki/data/account/FirestoreFavorites.kt
[models]: ../app/src/main/java/com/example/mobilki/domain/FootballModels.kt
[api]: ../app/src/main/java/com/example/mobilki/data/remote/FootballApi.kt
[source]: ../app/src/main/java/com/example/mobilki/data/remote/FootballSource.kt
[dtos]: ../app/src/main/java/com/example/mobilki/data/remote/ApiDtos.kt
[mappers]: ../app/src/main/java/com/example/mobilki/data/FootballMappers.kt
[db]: ../app/src/main/java/com/example/mobilki/data/local/FootballDatabase.kt
[ui-tests]: ../app/src/androidTest/java/com/example/mobilki/DiagnosticsScreenTest.kt
[day-tests]: ../app/src/test/java/com/example/mobilki/DailyScheduleTest.kt
[qr-tests]: ../app/src/test/java/com/example/mobilki/TeamQrCodeTest.kt
