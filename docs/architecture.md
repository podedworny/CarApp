# Architektura aplikacji

Aplikacja korzysta z jednokierunkowego przepływu danych: ekran wyświetla stan i przekazuje zdarzenia do ViewModelu, który korzysta z repozytorium.

- `MainActivity` uruchamia Compose i pobiera ViewModel.
- `CarApplication` / `AppContainer` tworzą zależności o zasięgu aplikacji (ręczne dependency injection).
- `ui/GarageApp` łączy stan z ekranami i zbiera StateFlow z uwzględnieniem cyklu życia.
- `ui/garage` zawiera ekran garażu, stan i ViewModel obsługujący bieżący przepływ garaż → dodawanie auta.
- `ui/addcar` zawiera formularz oraz jego niezmienny stan. Ekran otrzymuje dane i callbacki, bez dostępu do zapisu.
- `ui/components` zawiera współdzielone elementy interfejsu.
- `domain/model`, `domain/validation` i `domain/repository` zawierają model, reguły walidacji i kontrakt dostępu do danych, bez zależności od Androida.
- `data/LocalCarRepository` i `LocalServiceRepository` implementują lokalny zapis. Wspólny `LocalGarageStorage` serializuje dostęp do danych i wykonuje operacje I/O poza głównym wątkiem. Usunięcie samochodu usuwa jego wpisy serwisowe w tym samym zapisie; zapis wpisu sprawdza istnienie samochodu.

Formularz jest przechowywany w SavedStateHandle. Zapis trwa w viewModelScope, więc obrót ekranu go nie przerywa. Błędy zapisu pozostawiają dane formularza, a anulowanie korutyny nie jest zamieniane w błąd użytkownika. Widok pokazuje nowe auto dopiero po udanym zapisie.

Obecny adapter zachowuje format JSON w SharedPreferences, aby zachować zapisane samochody. Historia serwisowa ma obecnie osobny klucz dla każdego auta. Docelowa migracja do Room powinna przenieść samochody i wpisy, zanim wprowadzimy rozbudowane zapytania, edycję relacji i synchronizację. Ekrany korzystają z interfejsu repozytorium, więc nie wymagają zmian związanych z formatem przechowywania.

Nowe funkcje dodajemy w osobnych pakietach funkcjonalnych z własnym stanem i ViewModelem, gdy mają odrębny cykl życia. Nie dopisujemy historii serwisowej ani kosztów do GarageViewModel. Osobne przypadki użycia wprowadzamy, gdy logika domenowa jest współdzielona lub wykracza poza pojedyncze wywołanie repozytorium.

## Weryfikacja

`./gradlew :app:assembleDebug :app:testDebugUnitTest`

Testy walidacji obejmują granice rocznika i przebiegu. Testy ViewModelu korzystają z repozytorium w pamięci oraz testowego dispatchera i sprawdzają walidację przed zapisem, podwójne kliknięcie, błąd zapisu i ponowienie, błąd odczytu oraz odtwarzanie formularza.

## Historia serwisowa i koszty

`ui/service` ma osobny `VehicleServiceViewModel`, niemutowalny stan i formularz. `VehicleRoute` tworzy ViewModel z kluczem konkretnego auta i zachowuje stan wybranej zakładki przy przejściu do formularza. Szkic formularza jest zachowany w SavedStateHandle również po wyjściu z formularza; po udanym zapisie jest czyszczony.

Wpis zawiera typ, nazwę, datę, przebieg, opcjonalny koszt i notatkę. Data jest zapisana jako północ UTC dla daty kalendarzowej, zgodnie z Material DatePicker. Dzisiejsza data pochodzi z lokalnej strefy czasowej użytkownika. Wpisy historyczne mogą mieć przebieg mniejszy niż przebieg auta; nie zmieniają automatycznie aktualnego licznika.

Kwoty są przechowywane jako liczba groszy (Long). Koszt nieznany (null) nie jest tożsamy z bezpłatną czynnością (0). Podsumowanie kosztów obejmuje obecnie tylko wpisy serwisowe i wyraźnie wskazuje liczbę wpisów bez kwoty. Identyfikator wpisu jest stabilny podczas ponawiania zapisu, aby nie powstały duplikaty.

Testy jednostkowe sprawdzają walidację dat i pieniędzy, sortowanie, szkic formularza oraz błędy i ponawianie zapisu. Testy na urządzeniu używają osobnych magazynów preferencji: sprawdzają ponowny odczyt danych, oddzielenie aut, usuwanie historii z pojazdem i pełny przepływ UI od formularza do kosztów.

`./gradlew :app:connectedDebugAndroidTest`

## Przypomnienia i aktualizacja przebiegu

`ui/reminders` zawiera własny stan, formularz, listę i `ReminderViewModel`. `ReminderRepository` ma lokalny adapter korzystający z tego samego `LocalGarageStorage`, co samochody i historia serwisowa. Usunięcie pojazdu usuwa również jego przypomnienia w jednym zapisie.

Przypomnienie ma datę, docelowy przebieg lub oba progi. Obowiązuje wcześniej osiągnięty próg. Funkcja domenowa oblicza status: zaległe, do wykonania, nadchodzące (30 dni lub 1000 km), zaplanowane lub wykonane. Oznaczenie jako wykonane jest odwracalne i nie tworzy automatycznie wpisu serwisowego ani kosztu. Terminy można zapisywać również jako zaległe.

`VehicleMileageViewModel` obsługuje zmianę licznika niezależnie od formularzy. Repozytorium odrzuca zmniejszenie przebiegu. Po udanym zapisie ekran pojazdu oraz lista garażu otrzymują zapisany samochód, a przypomnienia są ponownie przeliczane. Historyczne przebiegi we wpisach serwisowych pozostają bez zmian. Formularz serwisu podpowiada teraz aktualny przebieg auta.

Datę do obliczania statusów ekran sprawdza co minutę, aby przejście przez północ zmieniało status bez ponownego uruchamiania widoku. To przypomnienia w aplikacji; nie wdrożono jeszcze planowania pracy w tle, kanałów powiadomień ani uprawnień Androida do ich wyświetlania. UI informuje o tym w formularzu i na liście.

Testy obejmują progi i walidację, błędy zapisu i powtórzenia, zachowanie szkicu, oznaczanie wykonania i przywracanie zadania. Test na emulatorze tworzy przypomnienie kilometrowe, aktualizuje przebieg, sprawdza zmianę statusu i oznacza zadanie jako wykonane. Dane testów są oddzielone od właściwego garażu.

## Daty przypomnień i potwierdzanie licznika

Data jest domyślnym i zalecanym terminem przypomnienia. Próg kilometrowy pozostaje opcjonalny. Formularz wyjaśnia, że bez daty przypomnienie zależy od aktualności licznika.

Samochód przechowuje opcjonalną datę potwierdzenia przebiegu (`mileageUpdatedDateMillis`, data kalendarzowa UTC). Nowe auto otrzymuje ją przy dodaniu. Potwierdzenie przebiegu, również bez zmiany wartości, zapisuje dzisiejszą datę. Starsze dane bez pola zachowują datę nieznaną; nie uzupełniamy jej fikcyjnie. Odczyt sprzed co najmniej 30 dni lub bez daty jest oznaczany jako potencjalnie nieaktualny. Statusów kilometrowych nie przedstawiamy wtedy bez informacji o tym ograniczeniu.

Po udanym zapisie wpisu serwisowego z przebiegiem większym niż aktualny zapisany licznik pojawia się osobne pytanie o aktualizację auta. Wpis historyczny nie zmienia licznika automatycznie. Pominięcie pytania zachowuje wpis i stary przebieg. Błąd aktualizacji licznika nie usuwa wpisu serwisowego i pozwala ponowić samą aktualizację. Propozycja jest zachowana w SavedStateHandle, a porównanie używa bieżącego przebiegu przekazanego z ekranu, nie początkowego stanu ViewModelu.

## Uporządkowanie interfejsu

Garaż pokazuje zwarty nagłówek z akcją dodania auta oraz karty z ikoną samochodu, marką, modelem, rocznikiem, tablicą rejestracyjną i przebiegiem. Usunięto powtarzające się wstępy oraz blok opisujący przyszłe funkcje. Data potwierdzenia licznika jest dostępna w pojeździe, zamiast powtarzać ją na każdej karcie garażu.

Ekran pojazdu ma stały nagłówek i dolną nawigację: Przegląd, Serwis, Koszty, Terminy. Przegląd jest wydzielony do VehicleOverview i zawiera ilustrację auta, licznik, skróty oraz koszty serwisu. Zakładki pojazdu i diagnostyki korzystają z `TabHistory`. Strzałka i systemowy gest Wstecz odtwarzają poprzednią zakładkę wraz z pozycją przewijania. Ponowne wybranie odwiedzonej zakładki skraca historię do tego miejsca. Formularze i kategorie kosztów wracają do ekranu, z którego je otwarto. Wspólne komponenty obejmują AppIcon i RegistrationPlate. Grafiki to lokalne wektory Androida, bez sieci ani dodatkowej biblioteki ikon.

Dopasowano neutralne kolory powierzchni, typografię i odstępy w obu motywach. Przy mniejszej szerokości lub większym foncie ilustracja zajmuje mniej miejsca, a aktualizacja licznika ma przycisk z ikoną ołówka. To pozostawia miejsce na markę, model i przebieg.

## OBD-II — pierwszy etap (2026-11-22)

Warstwa `domain/obd` definiuje transport, sesję, modele odczytów i raportów oraz parser odpowiedzi ELM327. `Elm327Session` serializuje komendy mutexem, inicjalizuje adapter, wykrywa dostępne PID-y i odpytuje tylko obsługiwane parametry panelu. Parser obsługuje odpowiedzi bez nagłówków, wielowierszowe wiadomości CAN z numerami linii, różnice w kodowaniu DTC CAN i starszych protokołów, odpowiedzi negatywne oraz brak danych. Ucięte ramki są odrzucane, zamiast być interpretowane jako brak błędów.

`data/obd/BleObdScanner` skanuje urządzenia Bluetooth Low Energy w trybie `SCAN_MODE_LOW_LATENCY` bez filtra sprzętowego (okno 4,5 s), prezentując również urządzenia bez nazwy i sortując potencjalne adaptery przed pozostałymi urządzeniami. `data/obd/BleElmTransport` łączy się przez GATT (`TRANSPORT_LE`, z ponowieniem przy statusie 133), wybiera profil UART (FFF0/FFE0/18F0/Nordic UART lub pierwszy niestandardowy serwis z notify/indicate i write), konfiguruje CCCD, wysyła komendy w blokach po 20 bajtów z potwierdzeniem zapisu i odbiera odpowiedź do znaku `>`; `close()` natychmiast przerywa oczekujące operacje. Transport dopuszcza zamknięty zbiór komend konfiguracji adaptera i odczytu (bez Mode 04 ani zapisu do ECU). Android 12+ wymaga `BLUETOOTH_SCAN` (z `neverForLocation`) i `BLUETOOTH_CONNECT`, starsze wersje używają `BLUETOOTH`, `BLUETOOTH_ADMIN` i `ACCESS_FINE_LOCATION` (z włączoną lokalizacją).

`AdapterScanner` sprawdza urządzenia sparowane, skanuje BLE i w razie potrzeby wyszukuje niesparowane urządzenia Bluetooth Classic. `ObdDevices` grupuje wykryte interfejsy adaptera. Przy jednym dopasowaniu ViewModel próbuje połączeń po kolei. Przy kilku wyświetla nazwy urządzeń. `StreamElmTransport` obsługuje RFCOMM i TCP. Aplikacja używa adresu 192.168.0.10 i portu 35000 w lokalnej sieci Wi-Fi bez potwierdzonego dostępu do internetu.

`ui/obd` ma własny ViewModel, stan połączenia, listę urządzeń, odczyty z ograniczoną historią 30 próbek, skan i historię raportów. Epoch sesji chroni przed opóźnionym wynikiem po rozłączeniu. Polling i skan nie przeplatają komend. Cykl życia ekranu zamyka sesję przy wyjściu z diagnostyki lub przejściu do tła. Nie ma usługi działającej w tle.

`LocalObdReportRepository` przechowuje raporty oddzielnie dla każdego auta pod wspólnym zamkiem magazynu. Zapis jest idempotentny po ID, sprawdza istnienie samochodu i zachowuje status każdego trybu DTC. Usuwanie auta usuwa również jego raporty w tym samym zapisie. Raporty zawierają odczyty z sesji, nie freeze frame. Opisy DTC są ograniczoną listą podstawowych kodów; pozostałe mają jawny komunikat o konieczności sprawdzenia dokumentacji producenta. Nie implementowano pełnej diagnostyki ABS/SRS/OEM.

Transport syntetyczny jest dostępny wyłącznie w testach. Starsze raporty demonstracyjne zachowują oznaczenie przy odczycie i eksporcie.

Referencje implementacji: [dokumentacja ELM327](https://www.elmelectronics.com/wp-content/uploads/2017/01/ELM327DS.pdf), [Bluetooth Low Energy Android](https://developer.android.com/develop/connectivity/bluetooth/ble/ble-overview), [uprawnienia Bluetooth](https://developer.android.com/develop/connectivity/bluetooth/bt-permissions).
