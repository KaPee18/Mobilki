# Firebase — logowanie i ulubione

Integracja korzysta z Firebase Authentication (e-mail/hasło) i Cloud Firestore (ulubione drużyny i rozgrywki). Wejście: przycisk **Konto** na ekranie **Ulubione**. Dostępne są rejestracja, logowanie, reset hasła i wylogowanie. Sesję utrzymuje SDK Firebase po ponownym uruchomieniu aplikacji.

## Jednorazowa konfiguracja właściciela projektu

1. Otwórz [konsolę Firebase](https://console.firebase.google.com/), zaloguj się kontem Google i utwórz projekt. Google Analytics nie jest potrzebne tej funkcji.
2. Dodaj aplikację **Android**. Nazwa pakietu musi wynosić dokładnie `com.example.mobilki`. Dla logowania e-mail/hasło nie trzeba dodawać odcisku SHA certyfikatu.
3. Pobierz **google-services.json** i umieść go w `app/google-services.json`. Nie edytuj wartości ręcznie. Plik jest ignorowany przez Git. Nie potrzebujemy klucza prywatnego konta usługi ani hasła do Twojego konta Google.
4. W **Authentication → Sign-in method** włącz dostawcę **Email/Password** (e-mail i hasło, bez funkcji logowania samym linkiem).
5. W **Firestore Database** utwórz bazę **Cloud Firestore Standard edition** o identyfikatorze `(default)`, w trybie produkcyjnym. Wybierz odpowiedni region, np. europejski. Aplikacja korzysta ze standardowego API Firestore.
6. W **Firestore Database → Rules** wklej cały plik [firestore.rules](../firestore.rules) i kliknij **Publish**. Reguły zezwalają użytkownikowi na odczyt i zapis wyłącznie jego ulubionych; sprawdzają też format rekordów. Nie włączaj publicznych reguł trybu testowego.
7. W Android Studio wykonaj **Sync Project with Gradle Files**, przebuduj i uruchom aplikację. Plugin Google Services włącza się po wykryciu pliku konfiguracyjnego. Nie trzeba wpisywać osobnego klucza Firebase do `local.properties`.
8. W aplikacji: **Ulubione → Konto → Rejestracja**. Utwórz konto testowe własnym adresem i hasłem; następnie dodaj gwiazdkę przy klubie. W konsoli Authentication pojawi się użytkownik, a w Firestore dokument w `users/{uid}/favoriteTeams/{teamId}`.

Opcjonalnie reguły można opublikować przez Firebase CLI: `firebase deploy --only firestore:rules --project TWOJ_ID_PROJEKTU` (konfiguracja znajduje się w `firebase.json`). To publikuje reguły do wskazanego projektu; nie jest potrzebne, jeśli używasz konsoli.

Oficjalne instrukcje: [konfiguracja Androida](https://firebase.google.com/docs/android/setup), [e-mail i hasło](https://firebase.google.com/docs/auth/android/password-auth), [Firestore](https://firebase.google.com/docs/firestore/quickstart), [reguły dostępu](https://firebase.google.com/docs/firestore/security/get-started).

## Zachowanie danych

- Bez logowania dotychczasowe ulubione pozostają w lokalnej bazie Room. Brak konfiguracji Firebase nie blokuje tej funkcji ani uruchomienia aplikacji.
- Po zalogowaniu i potwierdzeniu e-maila źródłem ulubionych są kolekcje danego użytkownika: `users/{uid}/favoriteTeams` i `users/{uid}/favoriteCompetitions`. Nie kopiujemy automatycznie list między kontami.
- Dla potwierdzonego konta przycisk **Skopiuj lokalne ulubione na konto** dodaje lokalne drużyny i rozgrywki do konta. Nie usuwa obecnych ulubionych konta ani lokalnej listy; ponowne użycie nie tworzy duplikatów.
- Wylogowanie przywraca lokalną listę. Logowanie na inne konto przełącza kolekcje i usuwa poprzednią listę z aktualnego widoku.
- Firestore obsługuje cache i kolejkę zapisów offline. Wcześniej pobrane ulubione konta można odczytać bez internetu; nowe konto i logowanie wymagają połączenia. Zapis oczekujący oraz problemy synchronizacji są sygnalizowane na ekranie konta. Pierwszy pusty odczyt z cache nie jest potwierdzeniem pustej listy na serwerze.
- Hasło przekazujemy wyłącznie do SDK Authentication. Nie zapisujemy go w Room, Firestore, logach ani w zapisanym stanie ekranu. W Firestore przechowujemy identyfikator klubu/rozgrywek jako ID dokumentu oraz nazwę, kraj i opcjonalny adres herbu.
- Dane meczów, katalog wyszukiwania i cache dni pozostają wspólne na urządzeniu; nie są przesyłane do Firebase. Token football-data.org pozostaje niezależną konfiguracją.

## Weryfikacja po utworzeniu projektu

1. Rejestracja, wylogowanie, ponowne logowanie i ponowne uruchomienie aplikacji zachowują sesję.
2. Dodanie/usunięcie gwiazdki jest widoczne w Firestore i na drugim urządzeniu zalogowanym tym samym kontem.
3. Konto B nie widzi ani nie zmienia ulubionych konta A. W Rules Playground sprawdź odrzucenie żądania bez uwierzytelnienia i z innym UID oraz zezwolenie na własną kolekcję.
4. Kopiowanie lokalnych ulubionych zachowuje istniejące wpisy i nie tworzy duplikatów.
5. Po wcześniejszym pobraniu ulubionych wyłącz internet, zmień gwiazdkę i przywróć internet: kolejka zapisuje zmianę na serwerze.

Testy automatyczne z atrapami sprawdzają izolację list, przekierowanie zapisów, import i walidację formularza. Pełna weryfikacja prawdziwego Authentication, reguł Firestore i synchronizacji między urządzeniami wymaga skonfigurowanego projektu; atrapy jej nie zastępują.

## Typowe problemy

- **Logowanie czeka na konfigurację**: brak poprawnego `app/google-services.json`; przebuduj aplikację po dodaniu pliku.
- **CONFIGURATION_NOT_FOUND**: w projekcie nie zainicjowano Authentication. Otwórz Authentication, kliknij „Rozpocznij”, włącz Email/Password i zapisz. Sam plik `google-services.json` nie włącza usługi.
- **Email/password nie jest włączone**: sprawdź Authentication → Sign-in method.
- **Brak dostępu do ulubionych**: utwórz bazę `(default)` i opublikuj reguły z repozytorium. Samo logowanie nie tworzy bazy.
- **Nieprawidłowy e-mail lub hasło**: sprawdź dane lub użyj resetu hasła. Komunikat logowania nie ujawnia, czy dany adres jest zarejestrowany.

## Potwierdzanie adresu e-mail

1. Po rejestracji aplikacja wysyła wiadomość weryfikacyjną Firebase w języku polskim przez `sendEmailVerification()` i pokazuje ekran **Potwierdź adres e-mail**. Hasło nie jest ponownie potrzebne do otwarcia linku.
2. Użytkownik klika link w swojej skrzynce, wraca do aplikacji i wybiera **Sprawdź potwierdzenie**. Przy powrocie do aplikacji wykonywane jest też automatyczne sprawdzenie dla oczekujących kont.
3. Aplikacja wykonuje `reload()` oraz `getIdToken(true)`. Dostęp do chmury jest włączany po odświeżeniu tokenu, którego Firestore używa do oceny `email_verified`.
4. **Wyślij link ponownie** umożliwia ponowną wysyłkę; po udanej wysyłce obowiązuje 60-sekundowy odstęp w interfejsie. Błędy wysyłki pozostawiają konto dostępne do ponowienia; nie usuwamy zarejestrowanego użytkownika.
5. Do potwierdzenia adresu działa osobna lokalna lista. Nie pobieramy ulubionych konta z chmury ani nie udostępniamy importu. Po potwierdzeniu przełączamy się na dane konta, zachowując listę lokalną.

**Wymagane wdrożenie w konsoli:** podmień reguły Firestore na aktualny [firestore.rules](../firestore.rules) i kliknij **Publish**. Funkcja `owner(uid)` wymaga teraz również `request.auth.token.email_verified == true`. Sama aktualizacja APK nie zmienia reguł serwera. Reguły obejmują też wcześniej utworzone konta; ich dane pozostają w bazie, ale dostęp wymaga potwierdzenia adresu.

Szablon wiadomości można edytować w **Authentication → Templates → Email address verification**. Standardowy link otwiera stronę Firebase; do tej wersji aplikacji nie trzeba konfigurować przekierowań ani App Links. Weryfikacja potwierdza dostęp do skrzynki; nie gwarantuje, że adres nie jest tymczasowy. Konto bez potwierdzenia może istnieć w Authentication, lecz pozostaje bez dostępu do ulubionych konta.

Oficjalna dokumentacja: [wysłanie weryfikacji](https://firebase.google.com/docs/auth/android/manage-users#send_a_user_a_verification_email), [email_verified w regułach](https://firebase.google.com/docs/rules/rules-and-auth).

## Test rzeczywistego Firebase na urządzeniu

`FirebaseLiveIntegrationTest` jest domyślnie pomijany. Uruchomienie z `firebaseLive=true` tworzy tymczasowe niepotwierdzone konto i usuwa je po teście. Używa osobnej instancji FirebaseApp oraz cache w pamięci i nie zmienia sesji właściciela telefonu ani jego Room. Test nie wysyła wiadomości.

Po zainstalowaniu obu APK (debug i androidTest):

```sh
adb -s NUMER_URZADZENIA shell am instrument -w -e firebaseLive true -e class com.example.mobilki.FirebaseLiveIntegrationTest com.example.mobilki.test/androidx.test.runner.AndroidJUnitRunner
```

Sprawdza, że aplikacja i serwer odmawiają niepotwierdzonemu kontu odczytu i zapisu ulubionych. Opublikuj najpierw aktualne reguły. Pozytywną ścieżkę wysyłki i kliknięcia linku należy sprawdzić na własnym adresie: rejestracja w aplikacji, odbiór wiadomości, kliknięcie linku, powrót, sprawdzenie potwierdzenia i dodanie gwiazdki. Nie ustawiaj ręcznie `emailVerified=true` w testowanej ścieżce użytkownika.

Testy z atrapami obejmują pomyślne potwierdzenie, nieudane wysłanie, ponowienie i odstęp między wysyłkami, blokadę importu oraz przełączenie lokalnych ulubionych na chmurę. Testy UI wymagają odblokowanego ekranu. Instaluj APK przez `adb install -r`; nie odinstalowuj aplikacji z telefonu użytkownika.

## Weryfikacja na Samsungu — 20.11.2026, przed dodaniem wymogu potwierdzenia e-maila

Na fizycznym Samsungu Galaxy S23 (SM-S911B, Android 17) wykonano testy:

- 17 testów istniejących ekranów, kalendarza, wyboru dni i lokalnej bazy przeszło po odblokowaniu telefonu.
- Rzeczywisty test Firebase przeszedł po włączeniu Email/Password, utworzeniu Firestore i opublikowaniu reguł: rejestracja, wylogowanie/ponowne logowanie, zapis i odczyt drużyny oraz rozgrywek przez adapter aplikacji, zapis offline i synchronizacja po włączeniu sieci, odmowa odczytu innego UID, usuwanie ulubionych.
- Tymczasowe konto i jego dokumenty usunięto po teście. Sprawdzono, że UID domyślnej sesji telefonu nie uległ zmianie. Lokalna baza użytkownika nie była czyszczona.
- Początkowe `CONFIGURATION_NOT_FOUND` usunięto przez konfigurację Authentication w konsoli; dodano też czytelny komunikat tego błędu w aplikacji. Początkowy brak API Firestore ustąpił po utworzeniu bazy. Nowe reguły wymagały chwili na propagację; ponowny test na świeżym połączeniu zakończył się powodzeniem.
- Kompilacja i lint po poprawce komunikatu przeszły. Testów UI nie należy uruchamiać przy zablokowanym ekranie: wtedy Compose nie widzi hierarchii widoków, mimo działającego połączenia ADB.

## Testy po dodaniu potwierdzania adresu — 20.11.2026

- Kompilacja debug i APK testowego oraz lint przeszły.
- 44 testy jednostkowe przeszły: m.in. blokada chmury i importu przed potwierdzeniem, zachowanie lokalnych ulubionych, przełączenie po potwierdzeniu, ponowienie po błędzie wysyłki i 60-sekundowy odstęp.
- Na Samsungu przeszło 19 testów ekranów i bazy, w tym ekran potwierdzenia, przyciski sprawdzania/ponowienia oraz ukrycie importu przed weryfikacją.
- Po publikacji aktualnych reguł test rzeczywistego Firebase na Samsungu przeszedł: niepotwierdzone konto nie może odczytać dokumentu ani list drużyn i rozgrywek oraz nie może zapisać ulubionych nawet z pominięciem adaptera aplikacji. Tymczasowe konto testowe usunięto, domyślna sesja telefonu pozostała bez zmian; test nie wysyłał wiadomości. Wcześniejsza próba przed publikacją wykazała, że stare reguły nie wymagały potwierdzenia adresu.
- Odbiór i kliknięcie prawdziwego linku należy potwierdzić na własnej skrzynce. Automatyczne testy formularzy używają atrap i nie potwierdzają dostarczenia wiadomości przez zewnętrzną pocztę.
