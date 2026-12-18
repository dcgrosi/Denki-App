# Stufe 2 – Native Oberfläche nach „Originaloberfläche 1.29“

## Quelle und Abgrenzung

Visuelle Vorlage ist der Drive-Screenshot [Luna_1-29_Originaloberflaeche_Test.png](https://drive.google.com/file/d/1Tvj_flhUbeG114NW7E79L1CNScnaR53g/view?usp=drivesdk), 1200 × 760 Pixel, SHA-256 `9b9fefba91160009e117d95ed97810c5a17220a098cdde3f5ea35c3bc51fd5a4`.

In den geprüften Paketen `Luna-Modulgrund-01.zip`, `Luna-Handy-App-Zusammengebaut-2026-12-18-v3.zip` und `GroCode-Android-Probe.zip` war kein Quelltext dieser 1.29-Ansicht. Die Android-Oberfläche ist deshalb eine neue native Nachbildung, nicht eine Übernahme des Original-Codes. Drive-Originale wurden nicht verändert.

## Umgesetzt

- Launcher-Activity `MainActivity` mit App-Name „Luna“ und eigenem Symbol; Version `0.1.0-stage2`, versionCode 2.
- Native Android-Views ohne Termux, Python, WebView, Cloud und zusätzliche App-Bibliotheken.
- Breite Ansicht mit drei Spalten; unter 840 dp einspaltig mit Chat zuerst. Die Navigationsleiste ist horizontal verschiebbar.
- Bereiche aus der Vorlage: orangefarbener Kopf, „Wartet auf dich“, „Meine Knotenpunkte“, Chat, „Universum“, „Zustand“, „Heute“, „Freigabe“, Entscheidekasten, Eingabe und untere Navigation.
- Lokaler Dialog über `LunaDialogController`: Namen und der begrenzte Zahnrad-Zweig speichern erst nach „ja“; „nein“ verwirft den Kandidaten. Bis zur Entscheidung werden andere Aussagen nicht angenommen.
- Neue Knotenpunkte über einen Dialog mit ausdrücklicher Schaltfläche „Speichern“; Längenprüfung und Duplikatschutz.
- Echte SQLite-Werte für Knoten, Beziehungen, Widersprüche und die heutigen Neuanlagen. Gespeicherte Daten bleiben nach einem Neustart erhalten.
- Datenbankoperationen laufen auf einem eigenen Executor. Die Spaltenansicht wird bei Konfigurationsänderungen neu aufgebaut, ohne die laufende Sitzung zu verwerfen.
- Backups und Geräteübertragungen sind in den XML-Regeln ausgeschlossen; Chat-Eingaben verwenden kein AutoFill.

## Bewusste Abweichungen von der Vorlage

- Der orangefarbene Testhinweis auf die Speicherkopie aus dem Screenshot ist durch einen wahrheitsgemäßen Hinweis auf Stufe 0.1, lokale Speicherung und Freigabe ersetzt.
- Das schwarze Videofenster ist ein dunkler Statusbereich mit echten Zählerwerten. Eine Netzwerkgrafik oder Videowiedergabe wird nicht vorgetäuscht.
- Nicht verbundene Wartebereiche zeigen „–“ statt einer erfundenen Null. Ihr Dialog sagt ausdrücklich, dass die Funktion in Stufe 2 fehlt.
- Diktieren, Foto, Lernen, Texte, Modulimport, GroCode, Kugel, Winzling und die grafische Netzansicht sind noch nicht portiert. Die Schaltflächen geben einen entsprechenden Hinweis.

## Ausgeführte Prüfungen

```sh
./gradlew :core:test :app:assembleDebug :app:lintDebug --rerun-tasks --no-daemon
```

- 48 Gradle-Tasks ausgeführt, `BUILD SUCCESSFUL`.
- 11 JVM-Tests mit echtem SQLite über JDBC: 11 bestanden, 0 Fehler, 0 übersprungen. Davon 6 Tests aus Stufe 1 und 5 neue Tests aus Stufe 2.
- Neue Tests: Freigabe vor dem Speichern, Ablehnung ohne Schreibzugriff, offene Kandidaten können nicht durch andere Aussagen ersetzt werden, Duplikatschutz, Neustart und Übersichtszähler. Die „Heute“-Tests verwenden eine feste UTC-Uhr.
- Android Lint: 0 Befunde.
- CJK-Scan über Kotlin- und XML-Quellen von `app/src` und `core/src`: 0 chinesische Zeichen.
- APK: 859774 Bytes, SHA-256 `de71fdb53d9dda4688a8baa70599a8a1ce1ab59300b907934ac2f5ab4467eeae`.
- `aapt2 dump badging`: minSdk 26, targetSdk 35, Label „Luna“, Launcher `MainActivity`, keine `uses-permission`-Einträge.
- `apksigner verify --verbose`: APK Signature Scheme v2, ein Signierer. Dies ist eine signierte Debug-APK, keine Release-APK.

## Grenzen

- Es war kein Android-Gerät oder Emulator verbunden. Die Activity ist kompiliert und gelintet, aber noch nicht auf Android gestartet; Aussehen und Bedienbarkeit auf einem echten Handy sind daher nicht bestätigt.
- Die JVM-Tests prüfen den Kern mit JDBC, nicht den Android-`SQLiteDatabase`-Adapter und nicht die Activity.
- Ein offener, noch nicht bestätigter Kandidat wird nicht prozesssicher gespeichert. Gespeicherte Daten bleiben erhalten; bei einem Prozessabbruch muss ein offener Vorschlag erneut gestellt werden.
- Der Dialog ist weiterhin ein kleiner vertikaler Test, nicht der vollständige Luna-Dialog. Die fachliche Auflösung widersprüchlicher Antworten ist offen.
- Die 1.29-Ansicht ist visuell nachgebildet, nicht pixelgenau gegen das Original auf einem Gerät geprüft.

## Nächster Schritt

Auf einem einzelnen Testgerät oder Emulator starten, die schmale und breite Ansicht prüfen und dieselben Dialogfälle gegen den Android-Adapter wiederholen. Erst danach weitere Originalbereiche anbinden.
