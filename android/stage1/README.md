# Stufe 1 – Lokaler SQLite-Kern und Zahnrad-Test

## Umgesetzt

- Reines Kotlin-Modul `core` mit gemeinsamer Fachlogik für JVM-Tests und Android.
- Android-Adapter `AndroidSqlDriver` mit `SQLiteDatabase`, Transaktionen und typgerechten Abfragen.
- Luna-Schema 3 mit `eintrag`, `beziehung`, `beleg`, `wirkung` und den beiden Indizes aus Stage 0.
- `DatabaseFile.copy` kopiert eine geschlossene Datenbankdatei byteweise. Quelle und Ziel müssen verschieden sein; ein vorhandenes Ziel wird nicht überschrieben.
- `GearController` mit Kandidat, ausdrücklicher Freigabe, Ablehnung, Vorwärts- und Rückfrage sowie Duplikatschutz.
- Widersprüche bleiben zuerst Kandidaten. Nach einer separaten Bestätigung wird eine neue Fassung mit Status `widerlegt` angehängt; die alte Fassung bleibt unverändert erhalten.

## Ausgeführte Prüfungen

`./gradlew :core:test --no-daemon`:

- 6 Tests, 0 übersprungen, 0 Fehler.
- Freigabe vor dem ersten Schreibzugriff.
- Vorwärts- und Rückfrage.
- Gleiches Ergebnis nach einem Neustart.
- Keine zweite Kante bei wiederholter Bestätigung.
- Ablehnung und unbekannte Eingabe ohne Schreibzugriff.
- Widerspruch erst nach Bestätigung als neue Fassung.
- Datenbankkopie mit byteidentischer Quelle.
- Schema-Version und Beziehungsspalten gegen Stage 0.

Weitere Prüfungen:

- `./gradlew :app:assembleDebug --no-daemon`: `BUILD SUCCESSFUL`.
- `./gradlew :app:lintDebug :core:test --no-daemon`: `BUILD SUCCESSFUL`.
- APK: 828843 Bytes, Version `0.1.0-stage1`.
- `aapt2 dump badging`: minSdk 26, targetSdk 35, keine `uses-permission`-Einträge.
- `apksigner verify --verbose`: APK Signature Scheme v2, ein Signierer.

## Grenzen

- Die sechs Tests laufen mit echtem SQLite über JDBC auf der JVM. Der Android-Adapter ist kompiliert, aber noch nicht auf einem Android-Gerät gelaufen.
- Es gibt weiterhin keine Oberfläche und keinen Launcher. Die APK ist kein fertiges Luna-Produkt.
- Der Zahnrad-Controller ist ein begrenzter vertikaler Test, nicht die vollständige `Tuer` mit ihren 385 Methoden.
- Ein bestätigter Widerspruch wird als neue Fassung angehängt. Die fachliche Auflösung widersprüchlicher Antworten ist noch nicht implementiert.
- `DatabaseFile.copy` erwartet eine geschlossene Quelle. Offene WAL-Dateien und Live-Migrationen sind nicht Teil dieser Stufe.
- GroCode, Kugel, Winzling, Modulimport und die übrigen Dialogfunktionen sind noch nicht portiert.

## Nächster Schritt

Stufe 2 mit einer kleinen Android-Oberfläche und einem klar begrenzten Dialogzweig. Vorher muss der Android-Adapter auf einem echten Gerät oder Emulator gegen dieselben sechs Fälle laufen.
