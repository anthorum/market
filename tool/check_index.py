"""Checks index.json; with --remote also that every pack can be downloaded.

A pull request that adds an entry must pass this. The app skips a bad entry,
so an error here is the only place where its author sees it.
"""
import hashlib
import io
import json
import re
import sys
import urllib.request
import zipfile
from pathlib import Path

ID = re.compile(r"[a-z0-9][a-z0-9-]{0,63}")
REPO = re.compile(r"[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")
TAG = re.compile(r"[A-Za-z0-9._-]+")
SHA = re.compile(r"[0-9a-f]{64}")
KINDS = ("builtin", "pack", "vault")


def problems(index):
    """Every mistake in the list, as one line each."""
    if index.get("schema") != 1 or not isinstance(index.get("entries"), list):
        return ["index.json needs schema 1 and a list of entries"]
    found, seen = [], set()
    for entry in index["entries"]:
        name = entry.get("id", "?")

        def bad(text):
            found.append(f"{name}: {text}")

        if not ID.fullmatch(str(name)):
            bad("id must be lowercase letters, digits and dashes")
        if name in seen:
            bad("id is used twice")
        seen.add(name)
        for key in ("name", "summary", "category", "author"):
            if not str(entry.get(key) or "").strip():
                bad(f"{key} is missing")
        for key in ("adds", "permissions"):
            if not entry.get(key):
                bad(f"{key} needs at least one line")
        kind = entry.get("kind")
        if kind not in KINDS:
            bad(f"kind must be one of {', '.join(KINDS)}")
        if kind in ("pack", "vault"):
            for key, pattern in (("repo", REPO), ("tag", TAG), ("sha256", SHA)):
                if not pattern.fullmatch(str(entry.get(key) or "")):
                    bad(f"{key} is missing or malformed")
            if not entry.get("version"):
                bad("version is missing")
    return found


def pack_problems(entry, data):
    """Compares a downloaded pack with its entry."""
    if hashlib.sha256(data).hexdigest() != entry["sha256"]:
        return ["the file at the release differs from sha256"]
    try:
        with zipfile.ZipFile(io.BytesIO(data)) as pack:
            manifest = json.loads(pack.read("manifest.json"))
    except (zipfile.BadZipFile, KeyError, ValueError):
        return ["not a readable pack"]
    wanted = {
        "id": entry["id"],
        "version": entry["version"],
        "kind": "vault" if entry["kind"] == "vault" else "module",
    }
    return [
        f"manifest {key} is {manifest.get(key, 'module')!r}, the list says {value!r}"
        for key, value in wanted.items()
        if manifest.get(key, "module") != value
    ]


def download(entry):
    base = f"https://github.com/{entry['repo']}/releases/download/{entry['tag']}"
    with urllib.request.urlopen(f"{base}/{entry['id']}.tylogpack", timeout=60) as r:
        return r.read()


def main():
    path = Path(__file__).resolve().parent.parent / "index.json"
    index = json.loads(path.read_text(encoding="utf-8"))
    found = problems(index)
    if not found and "--remote" in sys.argv:
        for entry in index["entries"]:
            if entry["kind"] == "builtin":
                continue
            try:
                found += [f"{entry['id']}: {p}" for p in pack_problems(entry, download(entry))]
            except OSError as error:
                found.append(f"{entry['id']}: download failed ({error})")
    print("\n".join(found) or f"{len(index['entries'])} entries are fine")
    return 1 if found else 0


if __name__ == "__main__":
    sys.exit(main())
