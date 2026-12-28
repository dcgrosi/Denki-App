# Stufe 3 – GroCode-Abgleich und native Teilübernahme

## Auftrag und Quellen

Dennis hat ausdrücklich nur den GroCode-Abgleich und seine Anwendung in der Handy-App beauftragt. Der Dialogfehler, Kugel, Winzling, Lernen und Modulimport bleiben unverändert beziehungsweise offen.

Gelesene Drive-Originale, alle unverändert:

- [Luna R55](https://docs.google.com/document/d/1z8X_iTVsd_n_acd_m_urcProZGOFIZsTAoXtsv3E1fk/edit): Originalübersetzer und Handy-Interpreter gegen Band 3 prüfen, eine vorhandene Anweisung mit gleichem Ergebnis vergleichen, danach modulweise vorgehen.
- [Die Bibel – Band 3: Die Sprache GroCode](https://docs.google.com/document/d/1zOCN5KEPEZnNN16NezDdfUwdDg2xdmXz/edit?usp=drivesdk), SHA-256 `63141593d913fb57331701628ba9af0e61448af2a8067ca3d216ff54f6de804f`.
- [GroCode-Interpreter 2026-12-09](https://drive.google.com/file/d/1eeQXLM_Drqec3yqaEP9YjZShGzfRIiSv/view?usp=drivesdk), SHA-256 `d23aed69f19936957460a04505d1742c60e2719b5bf5d173e38eca743dc5f540`.
- [GroCode-Übersetzer v3](https://drive.google.com/file/d/126LO_dnA3KQ9Kr0wKUP4wqT4C3GB0S8t/view?usp=drivesdk), SHA-256 `56be8db8bc55d2b8e5b10ca8fdac46cddb0eee7e69d6d32e429b6dbc77b0138c`.
- [GroCode-Android-Probe.zip](https://drive.google.com/file/d/1YapYtjhpOOFWVPlch9raa9CC_LfMh1oX/view?usp=drivesdk) mit `Modulwahl.gro`, SHA-256 der Programmdatei `ec8a97d0aa054e7e25a8df205fc7abc265cdbce2ed6780c32bcd1b20cb7a213c`.
- [Luna-Handy-App v3](https://drive.google.com/file/d/1SopCyEbW_tVZqroa0axYo8A3BpC3gjAM/view?usp=drivesdk), SHA-256 `05385c6c576dbb97d474fc4392b7d6961719d2dd6df6287ab00d79f3c4001edb`.

## Referenzabgleich

`tools/verify_grocode.py` führt die unveränderten Python-Quellen aus und schreibt `stage3/grocode-abgleich.json`.

```sh
python3 tools/verify_grocode.py \
  --band3 /pfad/zu/band3.md \
  --handy /pfad/zu/grocode-interpreter-2026-12-09.py \
  --original /pfad/zu/grocode-uebersetzer-v3.py \
  --modulwahl /pfad/zu/Modulwahl.gro \
  --bericht stage3/grocode-abgleich.json
```

Ergebnis des ausgeführten Abgleichs:

- Die Band-3-Schleife wurde wörtlich in der gelesenen Band-3-Datei gefunden.
- 5/5 Grundfälle liefern bei Originalübersetzer v3 und Handy-Interpreter identische Ausgabe, Fehler und Status: Erfolg, Band-3-Schleife, Division durch null, unbekannte Funktion und nicht angesagter Name.
- Das vollständige Beispiel mit verschachtelter Weiche, Schleife, Funktion und Rekusion ist ohne `GROTECK` zwischen beiden Python-Laufzeiten identisch. Kotlin erreicht mit `GROTECK` dieselbe Ausgabe wie der Handy-Interpreter.
- 32/32 `Modulwahl`-Kombinationen sind ohne Kommentarzeile zwischen beiden Python-Laufzeiten identisch. Der Handy-Interpreter liefert mit Kommentarzeile dieselben 32 Ergebnisse.
- **Gefundene Grenzen:** Der Originalübersetzer v3 weist die vorhandene Kommentarzeile mit `Das Zeichen „#“ hat in v2 noch keine Bedeutung.` ab und kennt `GROTECK` nicht als Befehl. Die native Umsetzung folgt beim Kommentarbehandeln und Siegel dem Handy-Interpreter; diese Unterschiedlichkeit wird nicht wegredet.
- Der Python-Prüfadapter liest nach einem SQLite-Neustart den letzten Lauf, zählt zwei angehängte Einträge und lässt die erste Fassung unverändert.
- Bericht SHA-256: `8bcc3b1592e1906b2dbfe61650e6dba4e41b2acc088b28859cdfa55946e815f7`.

## In der Android-App umgesetzt

- Eigener Kotlin-Interpreter in `core`, ohne Python, Termux, WebView, Cloud oder zusätzliche App-Bibliothek.
- Teilumfang: Kommentare, Text und Zahlen, `⇒`, `FUNKTION`/`GIB`, `WENN`/`SONST`, `SOLANGE`, Blöcke, `DRUCKE`, `GROTECK`, `WAHR`/`FALSCH`/`NICHTS`, `UND`/`ODER`/`NICHT`, Vergleiche und `+ - * /`.
- Schutzgrenzen: höchstens 20000 Zeichen, 100000 Ausführungsschritte und Schleifenrunden sowie 1000 Funktionsaufrufe in der Tiefe.
- Neuer Dialog über **„GroCode öffnen“** und die untere Navigation. Das synthetische v3-Beispiel ist voreingestellt; Ausgabe und GroFehler werden sichtbar gemacht.
- Lokale Tabelle `grocode_lauf` für Programm, Ausgabe, Fehler, Status und Zeitpunkt. Es gibt nur Einfügen und Lesen, kein Überschreiben oder Löschen über die App.
- Beim Öffnen des Dialogs wird der letzte gespeicherte Lauf gelesen und angezeigt. Version `0.1.0-stage3-grocode1`, versionCode 4.

## Persistenz genau abgegrenzt

Der gelesene GroCode-Interpreter hat keinen eingebauten Dauer-Speicher für Variablen. Die neue Tabelle ist deshalb ausdrücklich ein **Prüf- und Laufzeitadapter**: Sie bewahrt Programm-Läufe und ihre Ergebnisse nach einem Neustart. Sie erfindet keine neue GroCode-Speicheranweisung und beweist keine persistent übertragenen Variablen zwischen Python und Kotlin.

## Prüfungen

```sh
./gradlew :core:test :app:assembleDebug :app:lintDebug --rerun-tasks --no-daemon
```

- 48 Gradle-Tasks, `BUILD SUCCESSFUL`.
- 18 JVM-Tests mit echtem SQLite über JDBC: 18 bestanden, 0 Fehler, 0 übersprungen. Davon 7 neue GroCode-Tests.
- Neue Tests: Golden-Erfolg und Band-3-Schleife, vollständiges Band-3-Beispiel, drei Golden-Fehler, 32 Modulwahl-Kombinationen, Kommentare/Siegel, SQLite-Neustart mit ausschließlich angehängten Läufen sowie Längen- und Zeichengrenzen.
- Android Lint: 0 Befunde.
- Lokale APK: 889575 Bytes, SHA-256 `3be7e831b5932a93caa60b6f676f555451d380272eb0973ae4fa63affe4bbe51`, Signatur v2 mit einem Signierer, versionCode 4, minSdk 26/targetSdk 35 und keine `uses-permission`-Einträge.
- CJK-Scan über 31 Auslieferungsdateien: 0 chinesische Zeichen.
- Der Referenzabgleich und der Kotlin-Testlauf sind getrennte Nachweise; die Kotlin-Erwartungswerte stammen aus dem ausgeführten Python-Abgleich.

## Grenzen und nächster Gerätenachweis

- Das ist ein nativer Teilumfang, nicht die vollständige GroCode-Sprache. `FÜR`, `BIS`, `VON`, externe Datenanschlüsse, `Kugelweg.gro` und das Zeichenzugriffs-Programm sind nicht portiert.
- Die JVM-Tests prüfen Interpreter und SQLite über JDBC, nicht den Android-`SQLiteDatabase`-Adapter und nicht die Activity auf einem Gerät.
- Auf dem Testhandy noch prüfen: Beispiel ausführen, einen GroFehler auslösen, App neu starten und den letzten Lauf im Dialog wiederfinden.
- Am vorhandenen Dialog und an den anderen Modulen wurde für diesen Auftrag nichts geändert.
