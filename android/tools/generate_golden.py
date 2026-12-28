#!/usr/bin/env python3
import argparse
import contextlib
import hashlib
import importlib.util
import io
import json
import random
import sys
import tempfile
import zipfile
from pathlib import Path


def sha256_bytes(data):
    return hashlib.sha256(data).hexdigest()


def sha256_file(path):
    return sha256_bytes(Path(path).read_bytes())


def zip_hashes(path):
    with zipfile.ZipFile(path) as archive:
        return {
            info.filename: {
                "bytes": info.file_size,
                "sha256": sha256_bytes(archive.read(info)),
            }
            for info in archive.infolist()
            if not info.is_dir()
        }


def package_inventory(path):
    files = zip_hashes(path)
    return {
        "name": Path(path).name,
        "bytes": Path(path).stat().st_size,
        "sha256": sha256_file(path),
        "dateien": [
            {"pfad": name, **values} for name, values in sorted(files.items())
        ],
    }


def build_inventory(paket, original):
    current = zip_hashes(paket)
    baseline = zip_hashes(original)
    common = current.keys() & baseline.keys()
    old_compass = "eingang/Ger├ñtekompass.json"
    new_compass = "eingang/Gerätekompass.json"
    compass_equal = False
    if old_compass in baseline and new_compass in current:
        with zipfile.ZipFile(original) as before, zipfile.ZipFile(paket) as after:
            compass_equal = before.read(old_compass) == after.read(new_compass)
    return {
        "pakete": [package_inventory(paket), package_inventory(original)],
        "vergleich": {
            "identisch": sorted(name for name in common if current[name] == baseline[name]),
            "veraendert": sorted(name for name in common if current[name] != baseline[name]),
            "nur_v3": sorted(current.keys() - baseline.keys()),
            "nur_original": sorted(baseline.keys() - current.keys()),
            "geraetekompass_inhalt_identisch": compass_equal,
        },
    }


def load_python_source(source):
    sys.path.insert(0, str(source))
    import handy
    import luna
    import winzling
    return handy, luna, winzling


def dialogue_cases(handy):
    cases = []

    def run(name, steps, greeting=False, expected_gap=False):
        with tempfile.TemporaryDirectory() as folder:
            storage, door = handy.oeffnen(folder)
            case = {"name": name, "schritte": []}
            if expected_gap:
                case["erwartete_luecke"] = True
            if greeting:
                case["begruessung"] = door.begruessung()
                case["offen_nach_begruessung"] = door.offen()
            for text in steps:
                case["schritte"].append({
                    "eingabe": text,
                    "ausgabe": door.eingabe_text(text),
                    "offen": door.offen(),
                    "zaehle": storage.zaehle(),
                })
            storage.db.close()
            cases.append(case)

    run("begruessung", [], greeting=True)
    run("name", ["Ich bin Ada.", "ja", "Wer bin ich?"])
    run("person", ["Ada ist eine Person.", "ja", "Was weißt du über Ada?"])
    run("unbekannt", ["Was ist Luna?"])
    run("zahnrad_luecke", ["Zahnrad A treibt Zahnrad B an."], expected_gap=True)
    return cases


def schema_case(luna):
    with tempfile.TemporaryDirectory() as folder:
        storage = luna.Speicher(str(Path(folder) / "wissen.db"))
        db = storage.db
        tables = {}
        for table in ("eintrag", "beziehung", "beleg", "wirkung"):
            tables[table] = [
                {
                    "cid": row[0],
                    "name": row[1],
                    "typ": row[2],
                    "notnull": row[3],
                    "standard": row[4],
                    "pk": row[5],
                }
                for row in db.execute(f"PRAGMA table_info({table})")
            ]
        indexes = [
            row[0]
            for row in db.execute(
                "SELECT name FROM sqlite_master WHERE type = 'index' AND sql IS NOT NULL ORDER BY name"
            )
        ]
        result = {
            "user_version": db.execute("PRAGMA user_version").fetchone()[0],
            "tabellen": tables,
            "indizes": indexes,
        }
        storage.schliessen()
        return result


def grocode_cases(source):
    path = source / "grocode-interpreter-2026-12-09.py"
    spec = importlib.util.spec_from_file_location("stage0_grocode", path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    programs = {
        "erfolg": "FUNKTION verdopple(x):( x*2⇒y. GIB y. ).\nDRUCKE„Hallo von Luna! Ergebnis: “+verdopple(21).\n",
        "division_durch_null": "DRUCKE(1/0).\n",
        "unbekannte_funktion": "DRUCKE(fehlt(1)).\n",
        "undeklariert": "DRUCKE(fehlt).\n",
    }
    cases = []
    for name, program in programs.items():
        output = io.StringIO()
        error = None
        code = 0
        try:
            with contextlib.redirect_stdout(output):
                module.ausführen(program)
        except Exception as exc:
            code = 1
            error = f"{type(exc).__name__}: {exc}"
        cases.append({
            "name": name,
            "programm": program,
            "code": code,
            "ausgabe": output.getvalue(),
            "fehler": error,
        })
    return cases


def train_small(winzing):
    names = ("T_FENSTER", "D_INNEN", "KOEPFE", "FFN_BREITE", "LERNRATE")
    previous = {name: getattr(winzing, name) for name in names}
    try:
        winzing.T_FENSTER = 4
        winzing.D_INNEN = 4
        winzing.KOEPFE = 2
        winzing.FFN_BREITE = 8
        winzing.LERNRATE = 2e-3
        alphabet = "ab "
        core = winzing.Kern(len(alphabet), seed=1)
        inputs, targets = next(winzing.beispiele("ab ba", alphabet, 1, random.Random(0)))
        predicted, cache = core.vorwaerts(inputs)
        before = core.verlust(predicted, targets)
        gradients = core.rueckwaerts(inputs, targets, cache, predicted)
        core.adam_schritt(gradients, 1)
        predicted_after, _ = core.vorwaerts(inputs)
        after = core.verlust(predicted_after, targets)
        parameters = {name: getattr(core, name) for name in core.NAMEN}
        adam = {
            name: {"moment": values[0], "geschwindigkeit": values[1]}
            for name, values in core.adam.items()
        }
        return {
            "konfiguration": {
                "T_FENSTER": 4,
                "D_INNEN": 4,
                "KOEPFE": 2,
                "FFN_BREITE": 8,
                "LERNRATE": 2e-3,
                "SEED": 1,
            },
            "alphabet": alphabet,
            "text": "ab ba",
            "eingabe_ids": inputs,
            "ziel_ids": targets,
            "verlust_vorher": before,
            "verlust_nachher": after,
            "parameter_zahl": core.parameter_zahl(),
            "parameter": parameters,
            "adam": adam,
        }
    finally:
        for name, value in previous.items():
            setattr(winzing, name, value)


def rounded(value):
    if isinstance(value, float):
        return round(value, 12)
    if isinstance(value, list):
        return [rounded(item) for item in value]
    if isinstance(value, dict):
        return {key: rounded(item) for key, item in value.items()}
    return value


def numerical_digest(value):
    payload = json.dumps(
        rounded(value), ensure_ascii=False, sort_keys=True, separators=(",", ":"), allow_nan=False
    ).encode("utf-8")
    return sha256_bytes(payload)


def production_case(source, winzing):
    from mobil import Lernanschluss

    with tempfile.TemporaryDirectory() as folder:
        learning = Lernanschluss(Path(folder) / "gewichte")
        before, after = learning.lernen("Luna lernt lokal.")
        parameters = {name: getattr(learning.kern, name) for name in learning.kern.NAMEN}
        adam = {
            name: {"moment": values[0], "geschwindigkeit": values[1]}
            for name, values in learning.kern.adam.items()
        }
        return {
            "konfiguration": {
                "T_FENSTER": winzing.T_FENSTER,
                "D_INNEN": winzing.D_INNEN,
                "KOEPFE": winzing.KOEPFE,
                "FFN_BREITE": winzing.FFN_BREITE,
                "LERNRATE": winzing.LERNRATE,
                "SEED": winzing.SEED,
            },
            "alphabet": learning.alphabet,
            "text": "Luna lernt lokal.",
            "schritte": learning.n,
            "parameter_zahl": learning.kern.parameter_zahl(),
            "verlust_vorher": before,
            "verlust_nachher": after,
            "rundung_fuer_digest": 12,
            "parameter_sha256": numerical_digest(parameters),
            "adam_sha256": numerical_digest(adam),
        }


def generate(source, paket=None, original=None):
    source = Path(source).resolve()
    handy, luna, winzing = load_python_source(source)
    files = {
        "golden/dialoge.json": dialogue_cases(handy),
        "golden/schema.json": schema_case(luna),
        "golden/grocode.json": grocode_cases(source),
        "golden/winzling-klein.json": train_small(winzing),
        "golden/winzling-produktion.json": production_case(source, winzing),
    }
    if paket is not None or original is not None:
        if paket is None or original is None:
            raise ValueError("Paket und Original müssen gemeinsam angegeben werden")
        files["inventar.json"] = build_inventory(Path(paket), Path(original))
    return files


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--quelle", required=True, type=Path)
    parser.add_argument("--paket", type=Path)
    parser.add_argument("--original", type=Path)
    parser.add_argument("--ausgabe", required=True, type=Path)
    args = parser.parse_args()
    files = generate(args.quelle, args.paket, args.original)
    for relative, value in sorted(files.items()):
        target = args.ausgabe / relative
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(
            json.dumps(value, ensure_ascii=False, indent=2, sort_keys=True, allow_nan=False) + "\n",
            encoding="utf-8",
        )
        print(target)


if __name__ == "__main__":
    main()
