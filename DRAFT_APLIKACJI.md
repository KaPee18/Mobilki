# Draft aplikacji do śledzenia piłki nożnej

Data: 30.10.2026. Status: propozycja zakresu i architektury przed implementacją.

## 1. Cel i najważniejsze decyzje

Aplikacja na Androida pozwalająca szybko odpowiedzieć na pytania: „Kiedy grają moje drużyny?”, „Jak zakończyły się ich ostatnie mecze?” oraz „Jak wygląda tabela i terminarz tych rozgrywek?”. Wyróżnikiem jest konfigurowalny widget na ekranie głównym telefonu.

Priorytety:

1. **P0: ulubione zespoły i wspólny terminarz** ich spotkań, rozegranych i przyszłych, we wszystkich dostępnych rozgrywkach.
2. **P0: personalizowany widget**, korzystający z tych samych danych i reguł co aplikacja.
3. **P1: rozgrywki**, ich tabele, sezony, fazy oraz terminarze.

Rekomendacja: Kotlin + Jetpack Compose dla aplikacji, Jetpack Glance dla widgetów, Room jako lokalne źródło danych i football-data.org v4 jako dostawca bieżącego sezonu w darmowym planie. Użytkownik zaakceptował brak Pucharu Króla; zakres aplikacji obejmuje rozgrywki dostępne na koncie, dla Realu La Ligę i Ligę Mistrzów.

Założenia MVP: bez konta użytkownika, ulubione zapisane lokalnie, interfejs po polsku, kluby jako podstawowy typ zespołu. Reprezentacje można dodać później. Wymaganie „wszystkie rozgrywki” oznacza wszystkie rozgrywki klubu dostępne u dostawcy dla wybranego sezonu; aplikacja musi jawnie pokazywać ograniczenia pokrycia.

## 2. Ulubione zespoły i ich terminarze

### Wybór zespołów

- Pierwsze uruchomienie: wyszukanie i zaznaczenie kilku klubów, następnie przejście do terminarza.
- Wyszukiwanie po nazwie z opóźnieniem zapytania i cache; kraj, liga oraz herb lub zastępczy inicjał pomagają rozróżnić podobne nazwy.
- Dodawanie i usuwanie ulubionych także z profilu zespołu; ręczna kolejność drużyn.
- Brak ulubionych: widoczna zachęta do dodania zespołu, bez pustej listy udającej błąd.
- Po usunięciu klubu odświeżają się ekran główny i widgety dziedziczące listę ulubionych.

### Ekran „Moje mecze”

Domyślnie wspólna agenda wszystkich ulubionych, ustawiona na najbliższe spotkania. Przełączniki: **Nadchodzące / Wyniki / Wszystkie**. Wyniki od najnowszych, nadchodzące od najbliższych; w widoku wszystkich punkt startowy przy dzisiejszej dacie i możliwość przejścia w obie strony.

- Grupowanie według dat; szybki powrót do „Dzisiaj”.
- Filtr jednej lub kilku drużyn, rozgrywek oraz sezonu; domyślnie wszystkie rozgrywki.
- Karta meczu: gospodarze i goście, data i godzina albo wynik, status, rozgrywki, opcjonalnie runda.
- Spotkanie dwóch ulubionych zespołów występuje **raz**, identyfikowane po ID meczu.
- Kliknięcie drużyny otwiera jej profil; kliknięcie nazwy rozgrywek prowadzi do ich terminarza; kliknięcie karty otwiera podstawowe szczegóły meczu.
- Poprzednie sezony dostępne na żądanie; nie pobieramy całej historii przy starcie.

### Profil zespołu

Nazwa, herb, kraj, przycisk ulubionych oraz zakładki „Mecze” i „Rozgrywki”. Lista meczów obejmuje ligę, puchar krajowy, rozgrywki międzynarodowe, eliminacje i superpuchary, jeśli dostawca je udostępnia. Mecze towarzyskie mają osobny filtr, domyślnie włączony, aby nie ukrywać dostępnych spotkań.

Lista rozgrywek prowadzi do właściwego sezonu i fazy, a nie zawsze do bieżącej tabeli ligowej.

### Reguły poprawności

- Daty przechowywane w UTC, prezentowane w strefie urządzenia; poprawna zmiana czasu i grupowanie dni po konwersji.
- „Termin do ustalenia” nie otrzymuje wymyślonej godziny. Spotkania bez daty w osobnej sekcji.
- Przełożony mecz zachowuje tożsamość i zmienia termin po synchronizacji.
- Osobne stany: zaplanowany, trwa, przerwa, zakończony, po dogrywce, po karnych, przełożony, odwołany, przerwany, walkower, nieznany.
- Wynik karnych i dogrywki opisany jednoznacznie; brak wyniku nie oznacza 0:0.
- Nieznany status dostawcy nie może automatycznie oznaczać zakończenia meczu.
- Brak przyszłych spotkań: komunikat „Brak opublikowanych spotkań”, bez sugerowania, że klub zakończył sezon.

## 3. Widget jako główna przewaga produktu

### Warianty i konfiguracja

| Wariant | Zawartość | Zastosowanie |
| --- | --- | --- |
| Kompaktowy, orientacyjnie 2×2 | Najbliższy mecz albo ostatni wynik jednej drużyny | Szybki podgląd ulubionego klubu |
| Agenda, orientacyjnie 4×2 lub większy | Kilka przyszłych spotkań i opcjonalnie ostatnie wyniki | Podstawowy widget MVP |
| Rozbudowana agenda, później | Więcej pozycji i dodatkowe filtry | Większy ekran lub wiele klubów |

Rozmiary są orientacyjne: układ musi reagować na rzeczywiste wymiary udostępniane przez launcher, skalę tekstu i zmianę rozmiaru widgetu.

Każda instancja widgetu ma osobną konfigurację:

- Źródło zespołów: wszystkie aktualne ulubione albo własny podzbiór; wybór konkretnego klubu dla wariantu kompaktowego.
- Tryb: następne mecze, ostatnie wyniki lub mieszany. Domyślnie mieszany: ostatni zakończony mecz i najbliższe nadchodzące, bez duplikatów.
- Wszystkie rozgrywki albo wybrane; liczba pozycji ograniczona dostępną przestrzenią.
- Motyw systemowy/jasny/ciemny, akcent kolorystyczny, gęstość listy, widoczność herbów i nazwy rozgrywek.
- Podgląd przed zapisaniem, edycja po dodaniu, wiele niezależnych widgetów.

W MVP priorytetem jest agenda i jej konfigurator. Wariant kompaktowy korzysta z tego samego mechanizmu selekcji meczów.

### Zachowanie

- Kliknięcie meczu otwiera jego szczegóły, nagłówka — odpowiednio przefiltrowane „Moje mecze”.
- Przycisk odświeżania z zabezpieczeniem przed wielokrotnymi równoległymi zapytaniami.
- Widoczna godzina ostatniej udanej synchronizacji; przy starych danych oznaczenie nieaktualności.
- Offline widget nadal pokazuje zapisane mecze. Błąd sieci nie zastępuje całej agendy komunikatem błędu.
- Po usunięciu wszystkich wybranych drużyn pokazuje akcję konfiguracji. Nie dobiera sam innego klubu.
- Zachowanie po restarcie telefonu i aktualizacji aplikacji oraz usunięcie konfiguracji po usunięciu instancji widgetu.

### Aktualizacje i wyniki na żywo

**MVP to wiarygodny podgląd terminarza i zapisanych wyników, bez obietnicy sekundowych aktualizacji w tle.** Android ogranicza okresowe zadania: WorkManager ma minimum 15 minut, a `updatePeriodMillis` widgetu 30 minut; faktyczne wykonanie może nastąpić później. Aktualizacja po interakcji użytkownika i synchronizacji aplikacji może być szybsza. Źródła: [zarządzanie GlanceAppWidget](https://developer.android.com/develop/ui/compose/glance/glance-app-widget), [PeriodicWorkRequest](https://developer.android.com/reference/androidx/work/PeriodicWorkRequest).

Propozycja MVP: jedno wspólne zadanie synchronizacji co około 30–60 minut przy aktywnych widgetach, warunek dostępnej sieci, ręczne odświeżenie oraz aktualizacja po zmianie ulubionych. To konfiguracja harmonogramu, a nie gwarantowane opóźnienie danych. Bez widgetów synchronizacja przede wszystkim po wejściu do aplikacji.

Później: backend wykrywa zmiany wyniku i może sygnalizować je przez FCM. Dostarczenie w tle nadal zależy od Androida; nie zakładamy nadużywania wiadomości o wysokim priorytecie do cichego odświeżania widgetu. Żadnych stałych usług ani dokładnych alarmów tylko po to, by odpytywać wynik co minutę.

## 4. Tabele i terminarze rozgrywek

Ekran „Rozgrywki”: wyszukiwanie ligi/pucharu oraz skróty do rozgrywek ulubionych drużyn. Szczegóły: wybór sezonu i fazy, zakładki **Tabela / Mecze**.

Tabela:

- Pozycja, klub, rozegrane mecze, zwycięstwa, remisy, porażki, bramki, bilans i punkty.
- Wyróżnienie ulubionych i możliwość otwarcia profilu klubu.
- Osobne grupy/fazy zgodnie z danymi; brak mieszania tabel różnych etapów.
- Zachowanie kolejności dostawcy i kar punktowych. Aplikacja nie odtwarza samodzielnie złożonych reguł remisowych.
- Oznaczenia awansu/spadku tylko wtedy, gdy są wiarygodnie dostępne; legenda wyjaśnia kolory.
- Puchar bez tabeli: zakładka ukryta lub komunikat „Ta faza nie ma tabeli”; terminarz według rund pozostaje dostępny. Drabinka graficzna poza MVP.

Terminarz:

- Wszystkie zespoły rozgrywek, podział na kolejki lub rundy, filtrowanie wyników i nadchodzących.
- Domyślnie bieżąca/najbliższa kolejka; możliwość przeglądania całego udostępnionego sezonu.
- Filtr „Tylko ulubione” jako opcja, domyślnie wyłączony.
- Tabela zawiera znacznik aktualizacji; w MVP nie obiecujemy tabeli przeliczanej w trakcie meczu.

## 5. Nawigacja i zakres wydania

Dolna nawigacja: **Moje mecze / Zespoły / Rozgrywki**. Konfigurator widgetów i ustawienia dostępne z menu. Pierwsza użyteczna ścieżka: wybór klubów → wspólna agenda → dodanie widgetu.

MVP zawiera wszystkie trzy priorytety: ulubione, terminarze historyczne i przyszłe, podstawowe szczegóły meczu, konfigurowalną agendę widgetu, tabele i terminarze rozgrywek, cache offline, obsługę błędów i jasny/ciemny motyw.

Po MVP: szybkie wyniki live, powiadomienia o rozpoczęciu i golach, synchronizacja ulubionych między urządzeniami, drabinki pucharowe, eksport do kalendarza. Statystyki zawodników, kursy, newsy, składy i społeczność nie są potrzebne do walidacji głównego pomysłu.

## 6. Technologia i architektura

Repozytorium ma już projekt Android z Kotlinem, Compose i Material 3; obecne `minSdk` to 30. Draft zakłada zachowanie tego minimum, a ewentualne wsparcie starszych urządzeń jako osobną decyzję.

| Obszar | Propozycja | Cel |
| --- | --- | --- |
| UI aplikacji | Kotlin, Jetpack Compose, Material 3, Navigation Compose | Natywne ekrany i nawigacja |
| Widget | Jetpack Glance | Deklaratywny widget Androida; osobne komponenty od UI aplikacji |
| Stan | ViewModel, Coroutines, StateFlow, jednokierunkowy przepływ danych | Przewidywalne odświeżanie ekranów |
| Dane lokalne | Room | Mecze, kluby, rozgrywki, tabele i ulubione |
| Preferencje | DataStore | Ustawienia aplikacji i konfiguracja per widget |
| HTTP | Retrofit/OkHttp, Kotlin Serialization | Komunikacja i mapowanie odpowiedzi |
| Tło | WorkManager | Trwałe zadania synchronizacji z ponawianiem |
| Obrazy | Coil w aplikacji, lokalnie przygotowane obrazy dla widgetu | Cache i ograniczenie kosztów ładowania |
| Wstrzykiwanie zależności | Hilt | Wspólne repozytoria dla ekranów, workerów i widgetu |
| Backend | Mały serwis Kotlin/Ktor, cache i magazyn danych | Ochrona klucza dostawcy, wspólna synchronizacja |

Przepływ: **football-data.org → backend z cache → repozytoria Androida → Room → ViewModel lub model widgetu → UI**. Widget nie uruchamia osobnego pobierania dla każdego wiersza.

Publiczna aplikacja korzysta z backendu, ponieważ klucz w APK można wydobyć także z BuildConfig lub zaszyfrowanych zasobów. Backend ma limitowanie ruchu, walidację parametrów, wspólny cache i kontrolę dostępu; sam ukryty adres endpointu nie jest zabezpieczeniem. Na początku wystarczy jedna usługa i jeden magazyn, bez mikroserwisów. Lokalne dane ulubionych nie wymagają konta; serwer dostaje tylko identyfikatory potrzebne do zapytania.

Prywatny prototyp może korzystać bezpośrednio z API z własnym kluczem deweloperskim, niecommitowanym do repozytorium. To skrót do eksperymentu, nie docelowa dystrybucja.

Na start wystarczy moduł `app` z pakietami `data`, `domain`, `feature` i `widget`; podział na wiele modułów dopiero po pojawieniu się realnej potrzeby. Biblioteki dobrać w stabilnych, wzajemnie zgodnych wersjach na etapie implementacji.

## 7. Model danych i synchronizacja

Minimalne encje:

| Encja | Najważniejsze pola |
| --- | --- |
| Team | Wewnętrzne ID, dostawca i jego ID, nazwa, kraj, herb |
| FavoriteTeam | Team ID, kolejność, data dodania |
| Competition / CompetitionSeason | ID, nazwa, typ, kraj; sezon, daty, dostępne funkcje |
| TeamParticipation | Zespół, rozgrywki i sezon; informacja o zweryfikowanym pokryciu |
| Match | ID dostawcy, sezon rozgrywek, faza/runda, obie drużyny, termin nullable, status, wyniki składowe, fetchedAt |
| StandingRow | Sezon, faza/grupa, pozycja, zespół, statystyki, punkty, fetchedAt |
| WidgetConfig | AppWidget ID, źródło zespołów, filtry, tryb, wygląd |
| SyncState | Zakres danych, ostatnia próba i sukces, kompletność, błąd, termin ponowienia |

Klucze zewnętrzne mają przestrzeń nazw dostawcy. Nie łączymy zespołów na podstawie samej nazwy. Zmiana API wymaga mapowania tożsamości, a adapter dostawcy izoluje jego format odpowiedzi od UI.

### Kompletność terminarza

1. Pobierz tożsamość zespołu i dostępne sezony/rozgrywki.
2. Pobierz mecze zespołu w odpowiednich sezonach **bez ograniczenia do jednej ligi**; wynik musi zawierać wszystkie udostępnione rozgrywki.
3. Nie utożsamiaj bieżącego roku z sezonem: ligi jesień–wiosna i ligi roku kalendarzowego mogą współistnieć. Przy granicy sezonów pobierz sąsiednie sezony i scal wyniki.
4. Pobierz pełny wymagany zakres odpowiedzi zgodnie z obsługą stronicowania danego endpointu; zapisz informację o zakresie i kompletności.
5. Wykonaj upsert po ID meczu; nie usuwaj istniejącego terminarza po nieudanym lub częściowym zapytaniu.
6. Porównaj listę rozgrywek i meczów z pokryciem dostawcy. Eliminacje i fazy o osobnych identyfikatorach muszą wejść do tego samego widoku.
7. Historię starszych sezonów pobieraj po wyborze użytkownika; nadchodzące mecze mogą nie być jeszcze opublikowane.

### Polityka cache — propozycja do pomiarów

- Kluby i metadane: około doby; terminarz odległy od dnia meczu: 6–12 godzin.
- Najbliższe spotkania: odświeżenie po wejściu, jeśli cache ma ponad 15–30 minut.
- Wyniki po zakończeniu: dodatkowa synchronizacja dla korekt, później rzadsza.
- Tabele: 30–60 minut w dni meczowe albo na żądanie; historia rzadziej.
- Live w otwartej aplikacji, dopiero po MVP: wspólne odpytywanie backendu np. co 30–60 sekund, dopasowane do limitów i realnej częstotliwości dostawcy.

TTL to założenia projektu, nie deklaracja świeżości API. Jedno pobranie obsługuje wiele ekranów, użytkowników backendu i widgetów. Żądania tego samego zakresu są łączone. Przy błędach: zachowanie cache, opóźnione ponowienia z losowym rozrzutem, obsługa 429 i limitów; także błędy w treści odpowiedzi HTTP 200.

## 8. Wybór API — football-data.org v4

**Decyzja po próbie (30.10.2026):** zastępujemy API-Football przez football-data.org. Powodem jest dostęp do bieżącego sezonu bez abonamentu. Użytkownik zaakceptował brak Pucharu Króla; darmowe MVP pokazuje wszystkie mecze zespołu w rozgrywkach dostępnych na koncie, bez deklarowania kompletności pozostałych pucharów.

### Zakres i ograniczenia

- Darmowy plan: 12 rozgrywek, terminarze, wyniki i tabele, 10 żądań na minutę; aktualizacje wyników i terminarza mogą być opóźnione.
- Dla Realu: La Liga i Liga Mistrzów; bez Pucharu Króla i innych rozgrywek spoza uprawnień konta.
- Brak wyników live z gwarantowanym małym opóźnieniem. Bieżące dane wystarczają do pierwszej wersji terminarza i widgetu.
- Historia zależy od uprawnień. Domyślnie nie wpisujemy roku — adapter wybiera aktualny sezon każdej rozgrywki według danych dostawcy.
- Wyszukiwanie zespołów w kolejnych etapach należy oprzeć na katalogach drużyn dostępnych rozgrywek; identyfikatory pochodzą od nowego dostawcy.

Źródła: [cennik](https://www.football-data.org/pricing), [pokrycie](https://www.football-data.org/coverage), [dokumentacja v4](https://docs.football-data.org/general/v4/index.html).

### Integracja

- Adres bazowy: `https://api.football-data.org/v4/`, nagłówek `X-Auth-Token`.
- Nowy token w `local.properties` jako `FOOTBALL_DATA_TOKEN`, tylko w debug. Token API-Football nie jest zamienny.
- Zespół: `/teams/{id}`, np. Real Madrid **86**, Barcelona **81**, Arsenal **57**.
- Dostępne rozgrywki: uwierzytelniony `/competitions`, przecięty z `runningCompetitions` zespołu. Nie odpytujemy pucharów spoza uprawnień.
- Pełny opublikowany terminarz: `/competitions/{id}/matches`, następnie wybór spotkań zespołu i deduplikacja po ID. Nie ograniczamy zapytania do ostatnich lub najbliższych N meczów.
- Tabele: `/competitions/{id}/standings`; grupy i fazy pozostają osobne, wiersze HOME/AWAY nie dublują TOTAL. Brak tabeli w fazie pucharowej nie usuwa terminarza.
- Przestrzeń ID `football-data:` i nowa baza `football-data-v4.db`; historyczna baza API-Football pozostaje oddzielona.
- Źródło zwraca modele domenowe. DTO nie przenikają do repozytorium i UI.
- Żądania są rozłożone w czasie, około 6,1 sekundy między nimi. Obsługiwane są HTTP 429, `Retry-After`, `X-RequestCounter-Reset` i `X-RequestsAvailable`. Jedna synchronizacja dwóch rozgrywek to typowo 6 żądań.

### Wynik pierwszej rzeczywistej próby

Nowy token zweryfikowano poprawnie. Dostawca zwrócił sezon **2026/2027**:

| Rozgrywki | Wszystkie opublikowane mecze rozgrywek | Mecze Realu | Wiersze tabeli TOTAL |
| --- | --- | --- | --- |
| La Liga | 380 | 38 | 20 |
| Liga Mistrzów | 144 | 8 | 36 |

Dalsze pary pucharowe mogą pojawić się dopiero po ich wyłonieniu i publikacji. To potwierdzenie dostępności odpowiedzi API; pełne porównanie z oficjalnymi terminarzami i pomiar opóźnienia pozostają zadaniami pilotażu. Szczegóły implementacji i testów: [raport migracji](docs/MIGRACJA_FOOTBALL_DATA.md).

Przy przyszłym rozszerzeniu o kolejne puchary należy ponownie porównać płatne oferty. API-Football pozostaje możliwą alternatywą po wykupieniu aktualnego sezonu; nie jest już domyślnym źródłem aplikacji.

## 9. Kryteria odbioru MVP

- Po wyborze kilku klubów użytkownik widzi ich mecze ligowe i pucharowe, przeszłe i przyszłe, bez ręcznego dodawania rozgrywek.
- Mecz dwóch ulubionych jest jeden; usunięcie jednego klubu nie usuwa spotkania nadal pasującego do drugiego.
- Zmiana sezonu nie gubi spotkań, a przełożenie aktualizuje istniejący mecz.
- Użytkownik potrafi odróżnić brak danych, brak opublikowanych spotkań, błąd sieci i nieaktualny cache.
- Widget pozwala wybrać zespoły, tryb i wygląd; dwie instancje zachowują niezależne ustawienia po restarcie.
- Zapisane mecze działają offline w aplikacji i widgecie, z widoczną datą aktualizacji.
- Kliknięcie widgetu otwiera właściwy mecz lub filtr, także gdy aplikacja wcześniej nie działała.
- Tabela odpowiada wybranemu sezonowi i grupie/fazie; puchar bez tabeli nadal ma terminarz.
- Przetestowane: UTC i zmiana czasu, karne, nieustalony termin, brak tabeli, duplikaty, HTTP 429, błąd w HTTP 200, częściowa odpowiedź i nieznany status.
- Próba na fizycznym telefonie: kilka rozmiarów widgetu, większa czcionka, tryb oszczędzania energii, brak sieci, restart i ręczne odświeżenie. Harmonogram w tle oceniany jako przybliżony.

Założenia do potwierdzenia podczas pilota: docelowe kluby i kraje, wystarczający zakres historii, budżet abonamentu, minimalny Android oraz to, czy użytkownik oczekuje wyników live w widgecie już w pierwszej wersji. Nie blokują przygotowania powyższego MVP.

## 10. Plan implementacji — cztery etapy

Każdy etap kończy się działającym, możliwym do sprawdzenia rezultatem. Całość prac nad widgetem, od prototypu po testy na urządzeniu, jest skupiona w etapie 3.

### Etap 1. Fundament aplikacji i weryfikacja API

**Status realizacji (30.10.2026):** fundament techniczny zaimplementowany i sprawdzony testami; po migracji football-data.org pobiera bieżący sezon Realu (La Liga i Liga Mistrzów), zgodnie z zaakceptowanym zakresem bez Pucharu Króla. Szczegóły: [raport migracji](docs/MIGRACJA_FOOTBALL_DATA.md), uruchomienie: [README](README.md).

**Cel:** przygotować podstawy techniczne i potwierdzić, że dostawca danych realizuje wymagania terminarza.

Zakres:

- Uporządkowanie projektu Kotlin + Jetpack Compose: pakiety danych, logiki i ekranów, nawigacja, motyw Material 3 oraz wstrzykiwanie zależności.
- Konfiguracja klienta HTTP, serializacji, repozytoriów oraz bazy Room; rozdzielenie odpowiedzi API od modeli aplikacji.
- Integracja football-data.org: zespoły, dostępne rozgrywki, bieżące sezony, mecze i tabele.
- Próba kompletności opisana w sekcji 8: liga, puchary, eliminacje, poprzedni sezon oraz liga roku kalendarzowego.
- Mapowanie identyfikatorów, statusów, dat i wyników, w tym dogrywki, karnych i nieustalonego terminu.
- Zapis przykładowych odpowiedzi do dalszego rozwoju i sprawdzenie obsługi błędów oraz limitów zapytań.
- Decyzja o dostawcy na podstawie raportu z próby. Przy bezpośrednim dostępie w prywatnym PoC klucz pozostaje poza repozytorium.

**Rezultat i warunek zakończenia:** aplikacja pobiera, zapisuje i odczytuje przykładowe dane z Room; raport potwierdza pokrycie wybranych klubów albo dokumentuje ograniczenia wymagające rozstrzygnięcia przed etapem 2.

### Etap 1.5. Lekkie odświeżenie UI

Zakres (06.11.2026): spójny zielony motyw w wariancie jasnym i ciemnym, czytelniejsza typografia, zaokrąglone karty, podsumowanie terminarza oraz mocniej wyróżnione wyniki i statusy meczów. Szczegóły techniczne są rozwijane na życzenie, a ekran informacji i komunikaty pobierania mają prostszy język.

Status: wdrożone. Kompilacja i lint przeszły; istniejący test obsługi ekranu wykonano na emulatorze. Układ sprawdzono w obu motywach oraz przy powiększeniu tekstu do 140%.

Pierwsza część tego etapu dopracowała prezentację danych. Pełna wspólna agenda nadal pozostaje zakresem etapu 2.

Uzupełnienie: usunięto demonstrację i dodano dolne zakładki „Ulubione” (startowa), „O aplikacji” i „Wyszukaj”. Można wyszukiwać drużyny po nazwie w wybranych rozgrywkach, zapisywać i usuwać ulubione oraz otwierać terminarz wybranego klubu. Ulubione i katalog są przechowywane lokalnie; migracja bazy zachowuje poprzednie mecze. Pełna wspólna agenda wielu zespołów pozostaje w etapie 2.

Uzupełnienie (Bieżące): czwarta zakładka z dzisiejszą datą, kalendarzem, poziomym paskiem zakładek dni inspirowanym wskazanym przykładem Mobbin. Pokazuje mecze wszystkich ulubionych drużyn i rozgrywek na dany dzień; ulubione rozgrywki można zapisywać gwiazdką w wyszukiwaniu. Mecze są deduplikowane, filtrowane w lokalnej strefie czasowej i zapisywane osobno do odczytu offline. Data i godzina spotkania są mocniej wyróżnione. Pełna agenda wielodniowa i dalsze filtry pozostają w etapie 2.

Rozszerzenie wymagań prowadzącego (20.11.2026): dodano integrację Firebase Authentication (rejestracja i logowanie e-mail/hasło, reset hasła, wylogowanie, utrzymanie sesji przez SDK). Ulubione drużyny i rozgrywki zalogowanego użytkownika są przechowywane w jego kolekcjach Cloud Firestore. Dostęp jest ograniczony regułami do właściciela konta. Bez logowania działa osobna lista lokalna; można ją świadomie skopiować na konto. Konfiguracja własnego projektu i weryfikacja z prawdziwym Firebase pozostają zależne od pliku właściciela `app/google-services.json`; instrukcja w [docs/FIREBASE.md](docs/FIREBASE.md).

Uzupełnienie logowania: po rejestracji wysyłany jest link potwierdzający adres e-mail. Ekran konta obsługuje ponowienie wysyłki i sprawdzenie potwierdzenia; po powrocie do aplikacji odświeżany jest użytkownik i token. Do weryfikacji dostępna jest lokalna lista ulubionych. Chmura i import wymagają potwierdzonego adresu, a reguły Firestore sprawdzają `email_verified`. Aktualny plik reguł trzeba opublikować w konsoli Firebase.

### Etap 2. Ulubione zespoły i wspólny terminarz

**Cel:** uruchomić główną ścieżkę użytkownika od wyboru klubu do przeglądania jego spotkań.

Zakres:

- Pierwsze uruchomienie z wyborem zespołów, wyszukiwanie, dodawanie i usuwanie ulubionych oraz ustawianie ich kolejności.
- Ekran „Moje mecze”: wspólna agenda, przełączniki „Nadchodzące / Wyniki / Wszystkie”, grupowanie po dacie i powrót do dzisiaj.
- Filtry zespołów, rozgrywek i sezonów; terminarz obejmujący wszystkie dostępne rozgrywki bez konieczności ich ręcznego dodawania.
- Profil zespołu, lista jego rozgrywek i podstawowe szczegóły meczu.
- Obsługa sąsiednich sezonów, przełożeń, nieustalonych terminów i deduplikacji meczu dwóch ulubionych.
- Synchronizacja, ręczne odświeżanie, cache offline, informacja o aktualności danych oraz rozróżnienie pustego wyniku od błędu.

**Rezultat i warunek zakończenia:** użytkownik wybiera kilka klubów i wygodnie przegląda ich przyszłe oraz rozegrane spotkania. Dane pozostają dostępne po ponownym uruchomieniu i bez sieci; mecz dwóch ulubionych występuje raz.

### Etap 3. Personalizowany widget — pełna implementacja

**Cel:** zapewnić użyteczny podgląd meczów na ekranie głównym telefonu.

Zakres:

- Dodanie Jetpack Glance i prototyp agendy na zapisanych danych; sprawdzenie układu, zmiany rozmiaru oraz przejść do aplikacji.
- Implementacja agendy i wariantu kompaktowego na wspólnym mechanizmie wyboru meczów.
- Konfigurator z podglądem: wszystkie ulubione lub własny podzbiór, filtry rozgrywek, tryby „Nadchodzące / Wyniki / Mieszany”, motyw, akcent, gęstość i widoczność herbów.
- Niezależna konfiguracja każdej instancji, edycja ustawień i reakcja na zmianę ulubionych.
- Odczyt ze wspólnej bazy Room, synchronizacja przez WorkManager, ręczne odświeżenie oraz aktualizacja po zmianach danych w aplikacji.
- Widoczna godzina synchronizacji, oznaczenie starych danych, działanie offline i stany braku wybranych drużyn.
- Przejścia do właściwego meczu lub przefiltrowanej agendy, także przy zamkniętej aplikacji.
- Obsługa restartu, usunięcia instancji i aktualizacji aplikacji; testy na fizycznym urządzeniu, przy różnych rozmiarach, większym tekście i oszczędzaniu energii.

**Rezultat i warunek zakończenia:** użytkownik dodaje i personalizuje widget, a dwie instancje zachowują osobne ustawienia. Widget pokazuje właściwe mecze, działa na cache i otwiera odpowiedni ekran. Odświeżanie respektuje ograniczenia Androida opisane w sekcji 3; szybkie wyniki live pozostają rozszerzeniem po MVP.

### Etap 4. Rozgrywki i przygotowanie MVP do pilotażu

**Cel:** uzupełnić przeglądanie rozgrywek i przygotować aplikację do udostępnienia testerom.

Zakres:

- Ekran wyszukiwania rozgrywek i skróty do rozgrywek ulubionych zespołów.
- Tabele z wyborem sezonu, fazy i grupy, wyróżnieniem ulubionych oraz zachowaniem kolejności i punktów dostawcy.
- Terminarze całych rozgrywek: kolejki/rundy, wyniki, przyszłe spotkania i opcjonalny filtr ulubionych.
- Obsługa pucharów bez tabeli oraz nawigacja między meczem, zespołem i właściwym sezonem rozgrywek.
- Uruchomienie backendu z ochroną klucza, wspólnym cache, walidacją i limitowaniem ruchu przed zewnętrzną dystrybucją; przełączenie klienta na backend, jeżeli PoC korzystał bezpośrednio z API.
- Monitoring wykorzystania API, błędów i kosztów, weryfikacja warunków publikacji danych oraz przygotowanie wersji pilotażowej.
- Końcowa weryfikacja kryteriów MVP z sekcji 9, kompletności terminarzy i poprawności tabel; poprawki wykryte podczas pilotażu.

**Rezultat i warunek zakończenia:** kompletne MVP gotowe do pilotażu, z tabelami i terminarzami rozgrywek, kluczem dostawcy poza aplikacją oraz kontrolą kosztów i błędów. Publikacja w sklepie jest osobną decyzją.

Backend można przygotować wcześniej, już w etapie 1, jeśli ułatwi integrację. Szczegółowy harmonogram czasowy należy oszacować po próbie API, a nakład na widget doprecyzować po jego prototypie na początku etapu 3.
