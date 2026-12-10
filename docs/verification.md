# Weryfikacja aplikacji — 2026-11-08

## Wynik

Przejrzano warstwy UI, ViewModeli, walidacji i lokalnego zapisu. Końcowe sprawdzenie zakończyło się powodzeniem:

- 40 testów jednostkowych, 0 błędów.
- 11 testów Androida, 0 błędów; emulator Pixel 9, Android 17 / API 37.
- Android Lint: 0 błędów, 24 ostrzeżenia.
- `git diff --check`: bez błędów formatowania patcha.

Polecenie: `./gradlew :app:testDebugUnitTest :app:connectedDebugAndroidTest :app:lintDebug --offline --no-configuration-cache`.

## Znalezione i naprawione

1. Ponawianie niejednoznacznego zapisu auta mogło utworzyć duplikat, bo przy każdej próbie powstawał nowy identyfikator. Nowy test odtworzył błąd przed poprawką. Identyfikator szkicu jest teraz zachowywany w SavedStateHandle, a repozytorium zapisuje samochód po ID bez duplikowania. Osobny test urządzeniowy potwierdza zachowanie istniejącej historii przy ponowionym zapisie auta.
2. Wielokrotne ponowienie odczytu mogło pozostawiać równoległe żądania, a starszy wynik mógł zastąpić nowszy. Każdy ViewModel odczytujący kolekcję anuluje poprzednie żądanie. Test regresji sprawdza odwróconą kolejność odpowiedzi.
3. Dialog aktualizacji przebiegu nie miał przewijania zawartości. Dodano przewijanie, aby formularz mieścił się przy ograniczonej wysokości okna.
4. Dodano jednoznaczny opis dostępności przycisku kalendarza przypomnień.

## Potwierdzone scenariusze

- Walidacja danych auta oraz granic rocznika i przebiegu.
- Wybór starszych roczników (1995, 2004) w faktycznym interfejsie.
- Nawigacja do pojazdu i powrót po usunięciu; oba etapy potwierdzenia, anulowanie i błąd zapisu (testy ViewModelu).
- Wpis serwisowy: formularz → lokalny zapis → historia → podsumowanie kosztów w UI; rzeczywiste wpisywanie kwoty z klawiaturą.
- Dokładność kwot, odróżnienie kosztu nieznanego od zera, daty i wpisy historyczne.
- Przypomnienie według daty: kalendarz, zachowanie szkicu po zamknięciu i ponownym otwarciu, zapis.
- Przypomnienie kilometrowe: zapis → zmiana przebiegu → zmiana statusu → oznaczenie wykonania w UI.
- Przywracanie zadania, progi dat i kilometrów, błędy zapisu i ponawianie.
- Odczyt danych przez nową instancję repozytorium, oddzielenie danych pojazdów, brak duplikatów przy ponowieniu.
- Usunięcie auta wraz z historią i przypomnieniami, odrzucenie zapisu do nieistniejącego auta.
- Odrzucenie zmniejszenia przebiegu również na poziomie repozytorium.

## Pozostałe ograniczenia

Ostrzeżenia Lint dotyczą dostępnych aktualizacji zależności, nieużywanych zasobów szablonu, powielonej etykiety aktywności i sugestii użycia KTX dla SharedPreferences. W repozytoriach jawne `commit()` służy do sprawdzania wyniku zapisu; zamiana na domyślne asynchroniczne `edit` zmieniłaby tę semantykę.

Testy UI uruchomiono na jednym emulatorze. Nie potwierdzają zgodności na wszystkich wspieranych wersjach Androida, wszystkich rozmiarach ekranu ani pełnego odtworzenia procesu przez system. Testy SavedStateHandle sprawdzają odtwarzanie danych formularzy, ale nie zastępują testu zabicia procesu.

Dane pozostają w lokalnym magazynie JSON/SharedPreferences. Nie wdrożono powiadomień systemowych, edycji wpisów i przypomnień, kosztów pozaserwisowych ani OBD-II. Przypomnienia są prezentowane wewnątrz aplikacji zgodnie z opisem UI.

## Aktualizacja: przypomnienia i aktualność licznika

Po wdrożeniu propozycji aktualizacji licznika po serwisie weryfikacja obejmuje 45 testów jednostkowych i 13 testów w emulatorze — wszystkie przeszły. Android Lint nadal zgłasza 0 błędów.

Dodane sprawdzenia: propozycja tylko po udanym zapisie większego przebiegu, brak propozycji dla niższego odczytu, porównanie z bieżącym stanem auta, odtworzenie oczekującej propozycji, błąd aktualizacji i ponowienie, granica 30 dni, odczyt starszego formatu danych bez daty, zapis daty przy potwierdzeniu licznika. Test UI potwierdza zarówno pominięcie propozycji, jak i zaakceptowanie jej oraz zachowanie obu wpisów serwisowych.

## Aktualizacja: odświeżenie UI

Przeszło 45 testów jednostkowych i 17 testów w emulatorze, w tym dotychczasowe przepływy serwisu, przypomnień i licznika po zmianie nawigacji. Lint nie zgłosił błędów blokujących.

Obejrzano zrzuty nowego garażu, ekranu pojazdu w jasnym i ciemnym motywie oraz wariantu o szerokości 320 dp z czcionką 130%. Kontrola wizualna wykryła nadmierne zawijanie marki i etykiety nawigacji — poprawiono rozmiar ilustracji, akcję licznika i etykietę „Terminy”. Testy układu sprawdzają otwarcie auta z karty, dostępność menu i wszystkich sekcji oraz akcję aktualizacji przebiegu. Zrzuty są generowane jako artefakty testowe; nie są częścią zasobów aplikacji.

## Aktualizacja: OBD-II — 2026-11-22

Końcowo przeszło 59 testów jednostkowych i 20 testów w emulatorze Pixel 9 / API 37; Android Lint nie zgłosił błędów blokujących. Zbudowano debug APK. Obejrzano zrzuty panelu demonstracyjnego i ponownie otwartego raportu.

Nowe testy sprawdzają formuły PID, maski dostępnych parametrów z kilku odpowiedzi, echa i komunikaty adaptera, CAN multiline, kontrolę kolejności ramek, DTC dla CAN i starszych protokołów, odróżnienie braku danych od braku kodów, odrzucenie uciętych odpowiedzi, brak komend zapisu, serializację skanu z pollingiem, brak ECU, timeout, anulowanie i utratę sesji. Testy raportów obejmują round trip, idempotentny zapis, zachowanie statusu NO_DATA i oznaczenia DEMO, oddzielenie pojazdów oraz kaskadowe usunięcie danych. Test UI przechodzi z pojazdu do diagnostyki, łączy demo, wykonuje skan, zapisuje go i ponownie otwiera raport po rozłączeniu.

Nie przeprowadzono fizycznego testu Bluetooth LE / ELM327 / ECU. Test demonstracyjny korzysta z rzeczywistego parsera i sesji, ale z syntetycznego transportu; nie dowodzi kompatybilności z konkretnym adapterem BLE. Do weryfikacji na sprzęcie: wyszukiwanie BLE i uprawnienia na Androidzie, połączenie GATT przy włączonym zapłonie, rzeczywiste maski PID i protokół, odłączenie adaptera, timeout, porównanie kodów z niezależnym czytnikiem oraz powrót aplikacji z tła. Bluetooth Classic / SPP, Wi-Fi, freeze frame, VIN i diagnostyka OEM nie należą do tej implementacji.
