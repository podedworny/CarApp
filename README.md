# CarApp — historia serwisowa i diagnostyka OBD-II

CarApp to aplikacja na Androida do prowadzenia cyfrowej książki serwisowej. Dla każdego samochodu możesz zapisywać naprawy, śledzić wydatki i ustawiać przypomnienia. Po podłączeniu adaptera OBD-II możesz też obserwować parametry silnika i zapisywać raporty diagnostyczne. Dane są przechowywane lokalnie na telefonie.

## Skład zespołu XIX

- Piotr Andres
- Paweł Podedworny

## Uruchomienie

Projekt wykorzystuje Kotlin, Jetpack Compose i Material 3. Otwórz projekt w Android Studio, zainstaluj Android SDK Platform 37 i poczekaj na synchronizację Gradle. Uruchom moduł `app` na telefonie lub emulatorze z Androidem 7.0 (API 24) lub nowszym.

W PowerShellu możesz zbudować wersję debug i uruchomić testy jednostkowe z katalogu projektu.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
```

Plik APK znajdziesz w `app/build/outputs/apk/debug/app-debug.apk`.

## Garaż i serwis

W garażu możesz dodawać i edytować samochody oraz ręcznie aktualizować ich przebieg. Usunięcie auta wymaga dwóch potwierdzeń i usuwa też jego historię, zdjęcia oraz raporty.

- **Serwis** — zapisuj naprawy, przeglądy i wymiany części. Do każdego wpisu możesz dodać kilka zdjęć faktur lub paragonów. Aplikacja przechowuje własne kopie zdjęć.
- **Koszty** — przeglądaj wydatki serwisowe i eksploatacyjne według kategorii.
- **Terminy** — ustawiaj przypomnienia według daty lub przebiegu. Po włączeniu powiadomień użyj przycisku **Wyślij powiadomienie testowe**, aby sprawdzić, czy Android je dostarcza.

Aplikacja przypomina o zbliżającym się terminie w ostatnim tygodniu i dzień przed wyznaczoną datą. Sprawdza też, czy upłynął termin lub zapisany przebieg osiągnął wskazany próg. Android ustala godzinę sprawdzania terminów w tle. Oznaczenie zadania jako wykonanego usuwa powiadomienie.

## Diagnostyka OBD-II

### Pierwsze połączenie

1. Podłącz adapter zgodny z ELM327 do samochodu i włącz zapłon.
2. W garażu wybierz samochód, otwórz **Diagnostykę OBD-II** i naciśnij **Połącz z autem**.
3. Zezwól na dostęp do urządzeń w pobliżu, jeśli Android o to poprosi. Aplikacja automatycznie dobiera sposób połączenia. Jeśli znajdzie kilka adapterów, wybierz swój z listy.

Aplikacja obsługuje Bluetooth Classic, Bluetooth Low Energy i Wi-Fi. Jeśli adapter tworzy własną sieć, użyj przycisku **Połącz z siecią adaptera**. Po powrocie z ustawień aplikacja ponowi próbę połączenia.

### VIN i przebieg

Przy pierwszym połączeniu wybierz **Przypisz VIN do auta** i porównaj odczytany numer z polem E w dowodzie rejestracyjnym. Przy kolejnych połączeniach aplikacja sprawdza VIN automatycznie.

Do automatycznej aktualizacji przebiegu potrzebny jest zgodny VIN i dwa spójne odczyty licznika. Aplikacja zachowuje wyższy przebieg zapisany w garażu. Jeśli sterownik nie udostępnia VIN lub przebiegu, nadal możesz korzystać z diagnostyki i aktualizować przebieg ręcznie.

### Dane na żywo, skan i raporty

- **Dane na żywo** — aplikacja obsługuje 14 parametrów i wyświetla te, które udostępnia samochód. Na głównym panelu znajdziesz m.in. obroty, prędkość, temperaturę płynu chłodzącego i poziom paliwa. Rozwiń sekcje szczegółowe, aby sprawdzić np. napięcie sterownika lub przepływ powietrza. Wykresy pokazują do 30 ostatnich odczytów.
- **Skan błędów** — odczytuje kody zapisane, oczekujące i trwałe. Jeśli sterownik zwróci niepełną odpowiedź dla jednego z trybów, raport oznaczy ten wynik i zachowa pozostałe odczyty. Aplikacja nie kasuje błędów ani nie programuje sterowników.
- **Raporty** — zapisz wynik przy pojeździe lub udostępnij go jako tekst. Parametry w raporcie pochodzą z bieżącej sesji. Mogą różnić się od warunków panujących w chwili wystąpienia usterki.

Opuszczenie diagnostyki lub przejście aplikacji do tła rozłącza adapter. Zapisane raporty możesz przeglądać bez połączenia z samochodem.

## Funkcjonalności

| Priorytet | Funkcjonalność | Status |
|---|---|---|
| Must have | Dodawanie i edycja danych samochodu | ✅ Zrobione |
| Must have | Prowadzenie historii napraw i czynności serwisowych | ✅ Zrobione |
| Must have | Zapisywanie kosztów eksploatacji | ✅ Zrobione |
| Must have | Przypomnienia o przeglądach i wymianach na podstawie daty lub przebiegu | ✅ Zrobione |
| Must have | Prezentacja zapisanych danych w czytelnej formie | ✅ Zrobione |
| Should have | Podgląd parametrów pracy silnika przez OBD-II | ✅ Zrobione |
| Should have | Wykresy zmian parametrów w bieżącej sesji | ✅ Zrobione |
| Could have | Wykrywanie potencjalnych nieprawidłowości na podstawie odczytów | Do zrobienia |

## Postęp prac

- 08.11 — Garaż, dodawanie aut, ekran pojazdu z 4 zakładkami, historia serwisowa, koszty, przypomnienia, usuwanie z potwierdzeniem, aktualizacja przebiegu, testy jednostkowe
- 11.11 — Edycja danych samochodu z poziomu ekranu pojazdu
- 12.11 — Koszty eksploatacyjne z doborem napędu auta, podstrony kategorii kosztów oraz edycja i usuwanie wpisów serwisowych i eksploatacyjnych
- 13.12 — Automatyczne łączenie z adapterem OBD-II, wykresy na żywo, raporty diagnostyczne i aktualizacja przebiegu po weryfikacji VIN.
