# Loopsly (Android)

Prosta aplikacja na Androida (Kotlin + Jetpack Compose + Material 3) do zarządzania listą zadań i zadań powtarzalnych z alarmami przypominającymi o zbliżającym się terminie, obsługą **Live Updates API** oraz widżetem na ekran główny.

## Funkcje

- **Lista zadań** z podziałem na filtry: *Wszystkie*, *Aktywne*, *Powtarzalne*, *Z alarmem*, *Live*, *Zakończone*
- **Zadania powtarzalne**: *Codziennie*, *Dni robocze (pon–pt)*, *Co tydzień*, *Co miesiąc*, *Co rok* oraz **Niestandardowe** — wybrane dni tygodnia (np. *Co wtorek*, *Pn, Śr, Pt*, *co 2 tygodnie we wtorek i czwartek*) albo *Co X dni*. Po wykonaniu zadania termin, alarm i pasek postępu Live Update automatycznie przesuwają się na kolejne powtórzenie (z opcją **Cofnij**).
- **Liczenie serii (streak)**: dla zadań powtarzalnych aplikacja zlicza kolejne wykonania i wyświetla ikonę serii (`🔥`) począwszy od **drugiego wykonania** zadania (na karcie, w edytorze, widżecie i w Live Update). Wyłączenie powtarzania zeruje serię.
- **Live Updates API (Android 16/17)**: przycisk **„Ustaw jako Live Update”** na każdej karcie zadania oraz przełącznik w edytorze — czyste promowane powiadomienie (bez paska postępu) z odliczaniem na pasku stanu oraz akcjami **Zrobione** i **Edytuj zadanie**.
- **Usuwanie gestem**: przesuń zadanie w lewo, aby je usunąć (z opcją **Cofnij**).
- **Szybkie oznaczanie wykonania**, edycja po dotknięciu karty oraz usuwanie z opcją **Cofnij**
- **Termin zadania (data i godzina)** z wygodnymi skrótami (*Za 1 godz.*, *Dziś 18:00*, *Jutro 09:00*)
- **Alarm przypominający z wyborem wyprzedzenia przed końcem zadania**:
  - gotowe opcje: *W momencie terminu*, *5 min*, *15 min*, *30 min*, *1 godz.*, *2 godz.*, *1 dzień*
  - **własny czas przed terminem**: dowolna liczba w minutach, godzinach lub dniach
  - podgląd dokładnej godziny zadzwonienia alarmu na żywo i ostrzeżenie, jeśli wyznaczony czas już minął
- **Pełnoekranowy alarm** (`AlarmActivity` + `AlarmService` z dźwiękiem systemowego alarmu i wibracją):
  - przyciski: *Wyłącz alarm*, *Odłóż o 10 min*, *Oznacz jako zrobione*
  - te same akcje dostępne również bezpośrednio w powiadomieniu
- **Automatyczne przywracanie alarmów** po restarcie telefonu, aktualizacji aplikacji oraz zmianie czasu lub strefy czasowej
- **Widżet na ekran główny** (`TaskWidgetProvider` + `TaskWidgetService`):
  - pokazuje aktywne zadania wraz z terminem i godziną alarmu
  - pozwala odhaczyć zadanie bezpośrednio z widżetu
  - przycisk **+** otwiera formularz nowego zadania
  - dotknięcie zadania otwiera jego edycję
  - automatyczny motyw jasny i ciemny

## Struktura projektu

- `app/src/main/java/pl/zadania/alarm/data/` — model `TaskItem`, baza SQLite (`TaskDatabaseHelper`), repozytorium (`TaskRepository`)
- `app/src/main/java/pl/zadania/alarm/alarm/` — planowanie alarmów (`AlarmScheduler`), usługa dźwięku/wibracji (`AlarmService`), powiadomienia (`NotificationHelper`), odbiorniki (`AlarmReceiver`, `BootReceiver`)
- `app/src/main/java/pl/zadania/alarm/ui/` — ekran listy (`TaskListScreen`), arkusz dodawania/edycji (`TaskEditorSheet`), ekran alarmu (`AlarmActivity`), `TaskListViewModel`, motyw Material 3
- `app/src/main/java/pl/zadania/alarm/widget/` — widżet (`TaskWidgetProvider`, `TaskWidgetService`)
- `app/src/main/res/` — układy widżetu, kolory (jasny/ciemny), ikony wektorowe, napisy

## Jak uruchomić

1. Otwórz folder `ZadaniaAlarm` w **Android Studio** (Meerkat lub nowszy, JDK 17+).
2. Poczekaj na synchronizację Gradle (projekt używa `AGP 8.9.1`, `Gradle 8.11.1`, `Kotlin 2.1.20`, `compileSdk 35`, `minSdk 26`).
3. Jeśli Android Studio poprosi o wygenerowanie skryptu `gradlew`, zatwierdź — albo uruchom `gradle wrapper` lokalnie.
4. Kliknij **Run** na emulatorze lub telefonie z Androidem 8.0+.
5. Na ekranie głównym telefonu przytrzymaj wolne miejsce → **Widżety** → **Zadania i Alarmy**, aby dodać widżet.

> **Wskazówka dla Androida 12/13+:** Aplikacja wyświetli u góry baner ułatwiający włączenie powiadomień (`POST_NOTIFICATIONS`) oraz uprawnienia do dokładnych alarmów (`SCHEDULE_EXACT_ALARM`). Bez dokładnych alarmów przypomnienia nadal działają, ale mogą mieć niewielkie opóźnienie systemowe.
