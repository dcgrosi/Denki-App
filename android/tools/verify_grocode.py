import argparse
import contextlib
import hashlib
import importlib.util
import io
import itertools
import json
import sqlite3
import tempfile
from pathlib import Path

SUCCESS = "FUNKTION verdopple(x):( x*2⇒y. GIB y. ).\nDRUCKE„Hallo von Luna! Ergebnis: “+verdopple(21).\n"
LOOP = "1⇒zaehler.\nSOLANGE zaehler<=3:DRUCKE„Runde “+zaehler,zaehler+1⇒zaehler.\n"
FULL_EXAMPLE = """WAHR⇒regen,WAHR⇒kalt.
WENN regen,kalt:DRUCKE„nimm Regenjacke“.SONST:DRUCKE„nimm Mantel“.
950⇒preisMitRabatt.
WENN preisMitRabatt>1000:DRUCKE„Mensch entscheidet“.SONST:DRUCKE„antworte selbst“.
0.19⇒FESTsteuersatz.
FUNKTION brutto(netto):netto*(1+FESTsteuersatz)⇒summe,GIB summe.
DRUCKE„Brutto: “+brutto(100)+„ €“.
1⇒zaehler.
SOLANGE zaehler<=3:DRUCKE„Runde “+zaehler,zaehler+1⇒zaehler.
FALSCH⇒kalt.
WENN regen:(WENN kalt:DRUCKE„Jacke“.SONST:DRUCKE„Schirm“.).SONST:DRUCKE„nichts“.
FUNKTION fak(n):(WENN n<=1:GIB 1.SONST:GIB n*fak(n-1).).
DRUCKE„5! = “+fak(5).
GROTECK.
"""
CASES = {
    "erfolg": SUCCESS,
    "band3_schleife": LOOP,
    "division_durch_null": "DRUCKE(1/0).\n",
    "unbekannte_funktion": "DRUCKE(fehlt(1)).\n",
    "undeklariert": "DRUCKE(fehlt).\n",
}


def load(name, path):
    spec = importlib.util.spec_from_file_location(name, path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def run(module, function, program):
    output = io.StringIO()
    error = None
    code = 0
    try:
        with contextlib.redirect_stdout(output):
            getattr(module, function)(program)
    except Exception as exc:
        code = 1
        error = f"{type(exc).__name__}: {exc}"
    return {"code": code, "ausgabe": output.getvalue(), "fehler": error}


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def without_comments(source):
    return "\n".join(line for line in source.splitlines() if not line.startswith("#")) + "\n"


def persistence_probe(module):
    with tempfile.TemporaryDirectory(prefix="luna-grocode-reference-") as directory:
        path = Path(directory) / "lauf.db"
        connection = sqlite3.connect(path)
        connection.execute(
            """CREATE TABLE grocode_lauf(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                zeitpunkt TEXT NOT NULL,
                programm TEXT NOT NULL,
                ausgabe TEXT NOT NULL,
                fehler TEXT,
                status TEXT NOT NULL
            )"""
        )
        first = run(module, "ausführen", SUCCESS)
        connection.execute(
            "INSERT INTO grocode_lauf(zeitpunkt,programm,ausgabe,fehler,status) VALUES (?,?,?,?,?)",
            ("2026-12-18T12:00:00Z", SUCCESS, first["ausgabe"], first["fehler"], "ausgeführt"),
        )
        connection.commit()
        connection.close()
        connection = sqlite3.connect(path)
        restored = connection.execute(
            "SELECT ausgabe,programm FROM grocode_lauf ORDER BY id DESC LIMIT 1"
        ).fetchone()
        assert restored == (first["ausgabe"], SUCCESS)
        second = run(module, "ausführen", "DRUCKE(1/0).\n")
        connection.execute(
            "INSERT INTO grocode_lauf(zeitpunkt,programm,ausgabe,fehler,status) VALUES (?,?,?,?,?)",
            ("2026-12-18T12:01:00Z", "DRUCKE(1/0).\n", second["ausgabe"], second["fehler"], "fehler"),
        )
        connection.commit()
        count = connection.execute("SELECT COUNT(*) FROM grocode_lauf").fetchone()[0]
        original = connection.execute("SELECT ausgabe FROM grocode_lauf WHERE id=1").fetchone()[0]
        connection.close()
        assert count == 2
        assert original == first["ausgabe"]
        return {"neustart_gelesen": True, "eintraege": count, "alte_fassung_unveraendert": True}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--band3", required=True, type=Path)
    parser.add_argument("--handy", required=True, type=Path)
    parser.add_argument("--original", required=True, type=Path)
    parser.add_argument("--modulwahl", required=True, type=Path)
    parser.add_argument("--bericht", type=Path)
    args = parser.parse_args()
    handy = load("grocode_handy", args.handy)
    original = load("grocode_original", args.original)
    band3 = args.band3.read_text(encoding="utf-8")
    modulwahl = args.modulwahl.read_text(encoding="utf-8")
    assert LOOP in band3
    report = {
        "quellen": {
            "band3": {"sha256": digest(args.band3), "schleife_im_original_gefunden": True},
            "handy": {"sha256": digest(args.handy)},
            "original": {"sha256": digest(args.original)},
            "modulwahl": {"sha256": digest(args.modulwahl)},
        },
        "faelle": {},
        "modulwahl": {},
    }
    for name, program in CASES.items():
        handy_result = run(handy, "ausführen", program)
        original_result = run(original, "ausfuehren", program)
        assert handy_result == original_result, (name, handy_result, original_result)
        report["faelle"][name] = {"handy": handy_result, "original": original_result, "identisch": True}
    full_handy = run(handy, "ausführen", FULL_EXAMPLE)
    full_original = run(original, "ausfuehren", FULL_EXAMPLE)
    assert full_handy["code"] == 0
    assert full_original["code"] == 1
    assert "„GROTECK“ ist nicht angesagt" in full_original["fehler"]
    without_seal = FULL_EXAMPLE.replace("GROTECK.\n", "")
    handy_without_seal = run(handy, "ausführen", without_seal)
    original_without_seal = run(original, "ausfuehren", without_seal)
    assert handy_without_seal == original_without_seal
    report["vollbeispiel"] = {
        "handy_mit_siegel": full_handy,
        "original_mit_siegel": full_original,
        "ohne_siegel_identisch": True,
    }
    plain = without_comments(modulwahl)
    combinations = []
    for values in itertools.product([False, True], repeat=5):
        arguments = ",".join("WAHR" if value else "FALSCH" for value in values)
        program = plain + f"DRUCKE durchlass({arguments}).\n"
        handy_result = run(handy, "ausführen", program)
        original_result = run(original, "ausfuehren", program)
        assert handy_result == original_result, (values, handy_result, original_result)
        commented = run(handy, "ausführen", modulwahl + f"DRUCKE durchlass({arguments}).\n")
        assert commented == handy_result
        combinations.append({"werte": values, "ausgabe": handy_result["ausgabe"]})
    comment_error = run(original, "ausfuehren", modulwahl + "DRUCKE durchlass(WAHR,WAHR,WAHR,WAHR,WAHR).\n")
    assert comment_error["code"] == 1
    assert "Das Zeichen „#“ hat in v2 noch keine Bedeutung." in comment_error["fehler"]
    report["modulwahl"] = {
        "kombinationen": len(combinations),
        "original_und_handy_identisch_ohne_kommentar": True,
        "handy_mit_kommentar_identisch": True,
        "original_mit_kommentar": comment_error,
        "ergebnisse": combinations,
    }
    report["persistenter_pruefadapter"] = persistence_probe(handy)
    text = json.dumps(report, ensure_ascii=False, indent=2) + "\n"
    if args.bericht:
        args.bericht.parent.mkdir(parents=True, exist_ok=True)
        args.bericht.write_text(text, encoding="utf-8")
    print("5/5 Grundfälle mit Originalübersetzer v3 und Handy-Interpreter identisch.")
    print("Vollbeispiel ohne GROTECK identisch; Original v3 meldet GROTECK als weitere Grenze.")
    print("32/32 Modulwahl-Kombinationen ohne Kommentarzeile identisch; Handy auch mit Kommentar identisch.")
    print("Originalübersetzer v3 meldet die Kommentarzeile erwartungsgemäß als Grenze.")
    print("SQLite-Prüfadapter: Neustart gelesen, 2 Einträge, alte Fassung unverändert.")


if __name__ == "__main__":
    main()
