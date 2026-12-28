# Luna Android

Dieser Bereich enthält die reproduzierbare Build-Umgebung aus Stufe 0, die Bestandsinventur und synthetische Golden-Tests, den nativen SQLite-Kern aus Stufe 1, die native Oberfläche aus Stufe 2 sowie den abgeglichenen GroCode-Teilumfang aus Stufe 3. Die APK hat einen Launcher und eine lokale Bedienoberfläche, ist aber noch ein technischer Zwischenstand und kein fertiges Luna-Produkt.

## Festgelegte Versionen

- Linux x86_64
- Temurin JDK 17.0.21.1+2
- Gradle 8.9
- Android Gradle Plugin 8.7.3
- Kotlin 2.0.21
- Android Command-line Tools 11076708
- compileSdk 35 und Build-Tools 35.0.0
- platform-tools 37.0.4
- minSdk 26, targetSdk 35
- Python 3 für die Golden-Tests

Alle Downloads im Setup-Skript sind mit SHA-256 festgeschrieben. Build-Verzeichnisse, `local.properties` und lokale Zugangsdaten werden nicht versioniert.

## Build-Umgebung einrichten

Voraussetzungen: `curl`, `unzip`, `tar`, `sha256sum` und Bash.

Die Android-SDK-Lizenzbedingungen unter <https://developer.android.com/studio/terms> zuerst lesen. Das Setup bricht ohne ausdrückliche Lizenzbestätigung ab.

```sh
cd android
LUNA_ACCEPT_ANDROID_LICENSES=yes tools/setup-build.sh
export JAVA_HOME="$PWD/.build/jdk"
export ANDROID_HOME="$PWD/.build/sdk"
export PATH="$JAVA_HOME/bin:$PATH"
./gradlew :app:assembleDebug
```

Das Setup legt JDK, Gradle und SDK unter `android/.build/` ab. Alternativ kann `LUNA_BUILD_HOME` auf ein anderes lokales Verzeichnis zeigen. Proxy-Zugangsdaten gehören niemals in `gradle.properties` oder andere versionierte Dateien.

## Golden-Tests erzeugen

Die Quelle ist das unveränderte entpackte v3-Paket. Die beiden ZIP-Dateien werden nur für die Inventur benötigt.

```sh
python3 tools/generate_golden.py \
  --quelle /pfad/zu/luna-v3 \
  --paket /pfad/zu/luna-v3.zip \
  --original /pfad/zu/luna-app-01.zip \
  --ausgabe stage0
```

Die erzeugten Dateien enthalten ausschließlich synthetische Testdaten. Personenbezogene Hilfe- und Beispieldaten aus der Python-Quelle werden nicht übernommen.

## Stage 0 prüfen

Ohne Python-Quelle nur Dateistruktur und JSON prüfen:

```sh
python3 tools/verify_stage0.py --stage0 stage0
```

Mit erneuter Erzeugung und Vergleich gegen die Python-Quelle:

```sh
python3 tools/verify_stage0.py \
  --stage0 stage0 \
  --quelle /pfad/zu/luna-v3 \
  --paket /pfad/zu/luna-v3.zip \
  --original /pfad/zu/luna-app-01.zip
```

Weitere Grenzen und Befunde stehen in `stage0/README.md`.

## Stage 1 prüfen

```sh
./gradlew :core:test :app:assembleDebug :app:lintDebug --no-daemon
```

Stufe 1 enthält den nativen SQLite-Kern, den Android-Adapter, die Datenbankkopie und den synthetischen Zahnrad-Test. Details, Testergebnisse und Grenzen stehen in `stage1/README.md`.

## Stage 2 prüfen

```sh
./gradlew :core:test :app:assembleDebug :app:lintDebug --rerun-tasks --no-daemon
```

Stufe 2 bildet die helle Drive-Vorlage „Originaloberfläche 1.29“ als native Android-Ansicht nach. Chat, ausdrückliche Freigaben, Knotenpunkte und Übersichtszähler sind mit dem SQLite-Kern verbunden. Nicht portierte Bereiche sind in der Oberfläche ausdrücklich gekennzeichnet. Quelle, Testergebnisse und Grenzen stehen in `stage2/README.md`.

## Stage 3 prüfen

```sh
./gradlew :core:test :app:assembleDebug :app:lintDebug --rerun-tasks --no-daemon
```

Stufe 3 enthält den nativen GroCode-Teilumfang, den Abgleich gegen Band 3 und beide Python-Referenzen sowie einen lokalen, nur anhängenden Lauf-Nachweis. Der Dialog zeigt Ausgabe, Fehler und den letzten gespeicherten Lauf. Quellen, Referenzbericht, Grenzen und der noch offene Gerätenachweis stehen in `stage3/README.md`.

## Test-APK aus GitHub Actions

Der Workflow `.github/workflows/android-apk.yml` läuft bei Pushes auf `vibe/**`, bei Pull Requests nach `main` und manuell über **Run workflow**. Er verwendet das hash-geprüfte Setup aus `tools/setup-build.sh`, führt die Kern-Tests, Android Lint und den Debug-APK-Bau aus und prüft die APK-Signatur.

Nach einem erfolgreichen Lauf liegt die Test-APK unter **Actions → Luna Test-APK → letzter Lauf → Artifacts → `luna-test-apk`** zum Download bereit. GitHub bewahrt das Artifact 14 Tage auf. Es ist eine signierte Debug-APK für Tests, kein Play-Store-Release und kein Ersatz für einen Test auf einem Android-Gerät.
