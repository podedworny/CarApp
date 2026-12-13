# Aplikacja do zarządzania historią serwisową i monitorowania stanu technicznego samochodu

## Opis projektu

Aplikacja umożliwiająca prowadzenie cyfrowej historii serwisowej pojazdu, obejmującej naprawy, wymiany części eksploatacyjnych, przeglądy techniczne oraz koszty utrzymania samochodu. System będzie oferował przypomnienia o zbliżających się czynnościach serwisowych na podstawie dat i przebiegu pojazdu. Dodatkowo aplikacja będzie umożliwiać analizę parametrów pracy silnika, takich jak temperatura czy obroty, na podstawie danych diagnostycznych OBD-II, w celu monitorowania stanu technicznego samochodu i identyfikowania potencjalnych nieprawidłowości.

## Skład zespołu XIX
- Piotr Andres
- Paweł Podedworny

## Technologia
Kotlin + Jetpack Compose

## Aktualny stan aplikacji

Działają: garaż i dodawanie aut, ekran pojazdu, usuwanie z dwoma potwierdzeniami, historia serwisowa z kosztami oraz przypomnienia według daty i przebiegu. Przebieg można aktualizować z ekranu samochodu. Dane są zapisywane lokalnie.

W zakładce **Terminy** można włączyć powiadomienia Androida. Przycisk **Wyślij powiadomienie testowe** pozwala od razu sprawdzić dostarczanie. Aplikacja przypomina w ostatnim tygodniu, dzień przed terminem oraz po osiągnięciu daty lub zapisanego przebiegu. Android ustala godzinę sprawdzania terminów w tle. Oznaczenie zadania jako wykonanego usuwa jego powiadomienie.

W zakładce **Serwis** do każdego zapisanego wpisu można dodać kilka zdjęć faktur i paragonów. Aplikacja przechowuje własne kopie zdjęć i usuwa je razem z samochodem.

## Diagnostyka OBD-II

W ekranie pojazdu wybierz **Diagnostyka OBD-II**. Moduł ma trzy sekcje: dane na żywo, skan błędów i raporty.

Podłącz adapter do auta, włącz zapłon i naciśnij **Połącz z autem**. Jeśli Android poprosi o dostęp do urządzeń lub o parowanie, potwierdź komunikat. Aplikacja sama wyszukuje adapter i dobiera sposób połączenia. Jeśli znajdzie kilka pasujących urządzeń, wybierz swój adapter z listy.

Jeśli adapter tworzy własną sieć, połącz z nią telefon. Po powrocie z ustawień otwartych przyciskiem **Połącz z siecią adaptera** aplikacja ponowi próbę.

- Po połączeniu aplikacja pyta sterownik o obsługiwane parametry i pokazuje dostępne odczyty: RPM, prędkość, temperaturę płynu i dolotu, obciążenie, przepustnicę, przepływ powietrza i napięcie sterownika. Małe wykresy obejmują ostatnie 30 próbek danej sesji.
- Skan odczytuje kody zapisane, oczekujące i trwałe. Brak danych i nieobsługiwany tryb są odróżniane od potwierdzonej pustej listy kodów. Moduł nie kasuje błędów ani nie programuje sterowników.
- Wynik można zapisać przy pojeździe i udostępnić jako tekst. Parametry w raporcie są odczytami z sesji skanowania, a nie danymi freeze frame z chwili wystąpienia usterki. Usunięcie auta usuwa też jego raporty.

Odczyt działa na pierwszym planie. Opuszczenie diagnostyki lub przejście aplikacji do tła rozłącza adapter. Funkcje przetestowano parserami, testami jednostkowymi i testowym adapterem w emulatorze. Test fizycznego połączenia z adapterem i autem pozostaje do wykonania.

## Funkcjonalności

| Priorytet | Funkcjonalność | Status |
|---|---|---|
| Must have | Dodawanie i edycja danych samochodu | ✅ Zrobione |
| Must have | Prowadzenie historii napraw i czynności serwisowych | ✅ Zrobione |
| Must have | Zapisywanie kosztów eksploatacji | ✅ Zrobione |
| Must have | Przypomnienia o przeglądach i wymianach na podstawie daty lub przebiegu | ✅ Zrobione |
| Must have | Prezentacja zapisanych danych w czytelnej formie | ✅ Zrobione |
| Should have | Analiza parametrów pracy silnika na podstawie danych OBD-II | Do zrobienia |
| Should have | Wykresy zmian parametrów w czasie | Do zrobienia |
| Could have | Wykrywanie potencjalnych nieprawidłowości na podstawie odczytów | Do zrobienia |

## Postęp prac
- 08.11 — Garaż, dodawanie aut, ekran pojazdu z 4 zakładkami, historia serwisowa, koszty, przypomnienia, usuwanie z potwierdzeniem, aktualizacja przebiegu, testy jednostkowe
- 11.11 — Edycja danych samochodu z poziomu ekranu pojazdu
- 12.11 — Koszty eksploatacyjne z doborem napędu auta, podstrony kategorii kosztów oraz edycja i usuwanie wpisów serwisowych i eksploatacyjnych
