# Stufe 0 – Befunde und Nachweis

## Bestandsinventur

Die Hashes beziehen sich auf die beim Stage-0-Lauf gelesenen Drive-Stände. Die Originaldateien wurden nur gelesen.

| Paket | Bytes | Dateien | SHA-256 |
| --- | ---: | ---: | --- |
| `Luna-Handy-App-Zusammengebaut-2026-12-18-v3.zip` | 290031 | 29 | `05385c6c576dbb97d474fc4392b7d6961719d2dd6df6287ab00d79f3c4001edb` |
| `Luna-App-01.zip` | 288125 | 27 | `2d894c14a1de64e9077c895673f551dee3e1037a762cb0d34048337bf1961584` |

Der Dateivergleich findet 20 bytegleiche Dateien, sechs veränderte Dateien, drei neue Dateien in v3 und einen alten Dateinamen nur im Original. Der Inhalt des Gerätekompasses ist trotz des korrigierten Dateinamens identisch. Alle Einzelhashes stehen in `inventar.json`.

## Golden-Tests

- `golden/dialoge.json`: fünf synthetische Dialogfälle mit Begrüßung, Name, Person, unbekannt und Zahnrad-Lücke.
- `golden/schema.json`: SQLite `user_version` 3, Spalten der vier Fach-Tabellen und explizit angelegte Indizes.
- `golden/grocode.json`: ein Erfolgsfall und drei Fehlerfälle ohne personenbezogenes Siegel.
- `golden/winzling-klein.json`: vollständige Parameter und Adam-Zustände eines kleinen Modells mit 152 Parametern für elementweise spätere Vergleiche.
- `golden/winzling-produktion.json`: Produktionskonfiguration, 11040 Parameter, Verluste und gerundete numerische Digests.

Die Produktions-Digests verwenden 12 Nachkommastellen. Sie sind kein Beweis späterer bitgenauer Gleichheit auf Android. Dafür sind die kleinen vollständigen Vektoren und eine vorab festzulegende Toleranz vorgesehen.

## Wichtige Befunde

- Der Satz `Zahnrad A treibt Zahnrad B an.` wird von der aktuellen Python-Dialoglogik nicht erkannt. Die Antwort und der leere Speicherzustand sind als `zahnrad_luecke` festgehalten. Der Zahnrad-Übungsfall aus dem Gesamtplan ist damit eine zu bauende Erweiterung, kein bereits funktionierender Golden-Fall.
- Die Hilfe und andere Teile der Python-Quelle enthalten personenbezogene Beispiele. Diese Texte wurden nicht in die Golden-Dateien oder in dieses Repository übernommen.
- Die vorhandene Modulverwaltung kann Python-Code ausführen. Ein solcher Mechanismus ist für die Android-App nicht vorgesehen.

## Ausgeführte Prüfungen

- `tools/setup-build.sh` mit frischem `LUNA_BUILD_HOME`: erfolgreich.
- `./gradlew :app:assembleDebug --no-daemon`: `BUILD SUCCESSFUL`.
- `./gradlew :app:lintDebug --no-daemon`: `BUILD SUCCESSFUL`.
- Resultat: `app-debug.apk`, 5667 Bytes, nur als Build-Nachweis.
- `aapt2 dump badging`: minSdk 26, targetSdk 35, keine `uses-permission`-Einträge.
- `apksigner verify --verbose`: Signatur geprüft, APK Signature Scheme v2, ein Signierer.
- `python3 tools/verify_stage0.py` mit Erneuerung aus der Python-Quelle: sechs Dateien identisch.
- `bash -n tools/setup-build.sh` und Python-Syntaxprüfung: erfolgreich.

## Grenzen

Es gibt noch keinen Luna-Dialog, keinen lokalen Fach-Speicher in der APK, keine Oberfläche und keinen Gerätetest. Die minimale APK hat keinen Launcher und ist nicht als Nutz-App gedacht. Der nächste fachliche Schritt ist Stufe 1 mit lokalem SQLite-Kern und synthetischem Zahnrad-Übungsfall.
