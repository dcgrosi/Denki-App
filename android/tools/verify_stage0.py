#!/usr/bin/env python3
import argparse
import importlib.util
import json
import re
from pathlib import Path


REQUIRED = {
    "inventar.json",
    "golden/dialoge.json",
    "golden/schema.json",
    "golden/grocode.json",
    "golden/winzling-klein.json",
    "golden/winzling-produktion.json",
}
CJK = re.compile(r"[\u3400-\u4dbf\u4e00-\u9fff\uf900-\ufaff]")
FORBIDDEN_TEXT = ("/tmp/", "/workspace/", "drive.google.com", "docs.google.com", "upload://")
FORBIDDEN_KEYS = {"token", "password", "passwd", "secret", "api_key", "apikey", "private_key"}


def load_generator():
    path = Path(__file__).with_name("generate_golden.py")
    spec = importlib.util.spec_from_file_location("stage0_generator", path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def check_keys(value, path=""):
    if isinstance(value, dict):
        for key, item in value.items():
            if key.lower() in FORBIDDEN_KEYS:
                raise ValueError(f"Verbotener Schlüssel: {path}/{key}")
            check_keys(item, f"{path}/{key}")
    elif isinstance(value, list):
        for index, item in enumerate(value):
            check_keys(item, f"{path}/{index}")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--stage0", required=True, type=Path)
    parser.add_argument("--quelle", type=Path)
    parser.add_argument("--paket", type=Path)
    parser.add_argument("--original", type=Path)
    args = parser.parse_args()

    missing = sorted(name for name in REQUIRED if not (args.stage0 / name).is_file())
    if missing:
        raise SystemExit(f"Fehlende Stage-0-Dateien: {missing}")

    documents = {}
    for path in sorted(args.stage0.rglob("*.json")):
        text = path.read_text(encoding="utf-8")
        relative = path.relative_to(args.stage0).as_posix()
        if CJK.search(text):
            raise SystemExit(f"CJK-Zeichen in {relative}")
        if any(term in text for term in FORBIDDEN_TEXT):
            raise SystemExit(f"Lokaler Pfad oder Drive-Verweis in {relative}")
        value = json.loads(text)
        check_keys(value, relative)
        documents[relative] = value

    if args.quelle is not None:
        generator = load_generator()
        expected = generator.generate(args.quelle, args.paket, args.original)
        for relative, value in expected.items():
            if relative not in documents:
                raise SystemExit(f"Erzeugte Datei fehlt: {relative}")
            if documents[relative] != value:
                raise SystemExit(f"Golden-Datei weicht von der Python-Quelle ab: {relative}")
        print(f"Python-Vergleich: {len(expected)} Dateien identisch")

    inventory = documents["inventar.json"]
    for package in inventory["pakete"]:
        if len(package["sha256"]) != 64:
            raise SystemExit("Ungültiger Paket-Hash")
        for item in package["dateien"]:
            if len(item["sha256"]) != 64 or item["bytes"] < 0:
                raise SystemExit("Ungültiger Datei-Eintrag in der Inventur")

    print(f"Stage 0 OK: {len(documents)} JSON-Dateien geprüft")


if __name__ == "__main__":
    main()
