# Denki 2.0

**Windows · Prüfung offen.** Bitte die Installationsdatei vorerst nicht ausführen und Windows-Warnungen beachten. [Prüfstand](#virenprüfung) · [Öffentliche Projektübersicht](https://github.com/dcgrosi/dcgrosi/blob/main/Projekte.md)

Der am **01.09.2026** gegründete [GroTeck Hausmeisterservice](https://groteck.de/) ist betrieblicher Ursprung und Auftraggeber der eigenen GroTeck-Projekte.

[![Neueste Version](https://img.shields.io/github/v/release/dcgrosi/Denki-App?label=Version)](https://github.com/dcgrosi/Denki-App/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/dcgrosi/Denki-App/total?label=Downloads)](https://github.com/dcgrosi/Denki-App/releases)

**Denki 2.0 – lokale, mitlernende KI für Windows.** Erfunden von Dennis C. Großer · GroTeck\

Persönliche Forscherkennung: [ORCID 0009-0001-0727-9505](https://orcid.org/0009-0001-0727-9505).
Ausgearbeitet mit Kimi, Opus und Luna

Denki merkt sich, was du ihr sagst – aber nur, wenn du „ja“ sagst. Alles bleibt auf deinem PC.

## Versionsdaten

**[Versionshinweise zu Denki 2.0](https://github.com/dcgrosi/Denki-App/releases/latest)** · Windows 10 oder 11 (64 Bit)

| Datei | Größe | SHA-256 |
| --- | --- | --- |
| `Denki-Installation-2.exe` | ca. 23 MB | `505e8157e383e3829d8127891e71088aac7a2c4a8b0a401d18303f695259ba30` |

## Virenprüfung

Am 29.12.2026 wurde der [VirusTotal-Bericht](https://www.virustotal.com/gui/file/505e8157e383e3829d8127891e71088aac7a2c4a8b0a401d18303f695259ba30) mit der von [GitHub für Version 2.0](https://github.com/dcgrosi/Denki-App/releases/tag/v2.0) angegebenen SHA-256-Prüfsumme abgeglichen. Die Kennungen stimmen überein.

Die Analyse vom 17.10.2026 weist zwei Meldungen bei 54 Anbietern aus (Trapmine und Zillya). Der frühere Vermerk vom 02.10.2026 bezog sich auf 71 Anbieter. Die Ursache bleibt offen. Ein neuer Scan und eine abschließende Bewertung stehen aus.

## Sprachmodell (freiwillig)

Ohne Sprachmodell versteht Denki feste Sätze („hilfe“ zeigt sie). Mit Sprachmodell versteht Denki
auch freie Sätze und kann plaudern.

Entwickelt mit: [Boldt-1B-IT-Preview](https://huggingface.co/Boldt/Boldt-1B-IT-Preview) – deutsches
Sprachmodell der Humboldt-Universität zu Berlin (Lizenz: Apache 2.0)

Das Modell ist nicht enthalten. So kommt es dazu:

1. [GGUF-Datei herunterladen](https://huggingface.co/flozen1981/boldt-1b-it-preview-gguf/resolve/main/boldt-1b-it-preview-Q4_K_M.gguf)
   (ca. 740 MB, umgewandelt von flozen1981 – nicht vom Hersteller)
2. In Denki auf „Modell“ klicken und die Datei wählen

Andere GGUF-Modelle funktionieren grundsätzlich auch.
Antworten des Sprachmodells (grau) können falsch sein und werden nie gespeichert.

## Datenschutz

Denki selbst verschickt keine Daten. Das Sprachmodell läuft nur auf deinem PC.

## Voraussetzungen

Windows 10 oder 11 (64 Bit). Startet das Sprachmodell nicht: „Microsoft Visual C++ Redistributable (x64)“
von Microsoft installieren.

## Deinstallieren

Windows → Einstellungen → Apps → Denki. Dein Gedächtnis bleibt dabei erhalten.

## Lizenzen

Denki enthält freie Bauteile (Python, Tcl/Tk, SQLite, llama.cpp, LLVM OpenMP). Die Lizenztexte liegen
im Installationsordner in `LIZENZEN.txt`.

Kostenlos und ohne Gewähr. Nutzung auf eigene Verantwortung.

## Android-App (LUNA stage0–3)

Im Ordner [`android/`](android/) liegt das native Android-Projekt (Kotlin, Gradle): GroCode-Interpreter, Luna-Dialog, Winzling, Golden Tests. Bau über `.github/workflows/android-apk.yml` oder lokal mit `android/tools/setup-build.sh`. Siehe [android/README.md](android/README.md).

Persönliche Forscherkennung: [ORCID 0009-0001-0727-9505](https://orcid.org/0009-0001-0727-9505).

29.12.2026	ORCID-Zuordnung ergänzt; Originalinhalt erhalten	Navi	GroTeck	Denki-App
