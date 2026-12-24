"""Builds the packs kept in packs/ and writes their entries in index.json.

    build_packs.py [--out dist] [--index]

Each folder packs/<id>/ holds pack.json (what the pack is and how the list
shows it), notes/, and optionally assets/, ontology.json and
settings/ai.json. The same input gives the same bytes, so the sha256 in the
list can be checked by anyone. With --index every pack gets its entry: tag
`<id>-<version>` in this repository.
"""
import hashlib
import io
import json
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PACKS = ROOT / "packs"
INDEX = ROOT / "index.json"
REPO = "anthorum/market"
MANIFEST_KEYS = ("unit", "lang", "description", "requires", "commands")
ENTRY_KEYS = ("name", "category", "author", "summary", "adds", "permissions")
FIRST = ("Home", "Classes", "Makers", "AI")
SINGLE_FILES = ("ontology.json", "settings/ai.json")
# Words that must never appear in a setup that is shared with everybody.
SECRET_WORDS = ("key", "token", "secret", "password", "bearer", "auth")


def pack_files(folder):
    """Pack path -> bytes for everything the pack carries."""
    files = {}
    for top in ("notes", "assets"):
        for path in sorted((folder / top).rglob("*")):
            if path.is_file() and not path.name.startswith("."):
                files[path.relative_to(folder).as_posix()] = path.read_bytes()
    for name in SINGLE_FILES:
        if (folder / name).is_file():
            files[name] = (folder / name).read_bytes()
    return files


def problems(folder, spec, files):
    """Every mistake in one pack source, as one line each."""
    found = []
    if spec.get("id") != folder.name:
        found.append("id must be the folder's name")
    for key in ("version", *ENTRY_KEYS):
        if not spec.get(key):
            found.append(f"{key} is missing")
    if not files:
        found.append("the pack has no files")
    ids = set()
    for path, data in files.items():
        if not path.startswith("notes/"):
            continue
        text = data.decode("utf-8")
        if not path.endswith(".typ"):
            found.append(f"{path}: notes are .typ files")
        if '#import "/_system/tylog.typ" as tylog' not in text:
            found.append(f"{path}: the tylog import is missing")
        if text.count("#import") != 1:
            found.append(f"{path}: a note may import only tylog")
        for part in text.split('id: "')[1:]:
            one = part.split('"')[0]
            if not one.startswith(spec.get("id", "") + "-"):
                found.append(f"{path}: id {one} must start with the pack id")
            if one in ids:
                found.append(f"{path}: id {one} is used twice")
            ids.add(one)
    piece = files.get("settings/ai.json")
    if piece is not None:
        low = piece.decode("utf-8").lower()
        found += [
            f"settings/ai.json: must not mention {word}"
            for word in SECRET_WORDS
            if word in low
        ]
    return found


def build(folder):
    """(spec, pack bytes) for one pack folder."""
    spec = json.loads((folder / "pack.json").read_text(encoding="utf-8"))
    files = pack_files(folder)
    found = problems(folder, spec, files)
    if found:
        raise ValueError("\n".join(f"{folder.name}: {line}" for line in found))
    manifest = {
        "schema": 1,
        "id": spec["id"],
        "name": spec["name"],
        "version": spec["version"],
        **{key: spec[key] for key in MANIFEST_KEYS if key in spec},
        "files": [
            {"path": path, "sha256": hashlib.sha256(data).hexdigest()}
            for path, data in files.items()
        ],
    }
    out = io.BytesIO()
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as archive:
        text = json.dumps(manifest, indent=1, ensure_ascii=False)
        for path, data in [("manifest.json", text.encode("utf-8")), *files.items()]:
            # A fixed date, so the same files always give the same pack.
            info = zipfile.ZipInfo(path, date_time=(2020, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = 0o644 << 16
            archive.writestr(info, data)
    return spec, out.getvalue()


def entry(spec, data):
    return {
        "id": spec["id"],
        "kind": "pack",
        **{key: spec[key] for key in ENTRY_KEYS},
        "repo": REPO,
        "tag": f"{spec['id']}-{spec['version']}",
        "version": spec["version"],
        "sha256": hashlib.sha256(data).hexdigest(),
    }


def with_packs(index, entries):
    """The list with these packs: a known id is replaced in place, a new one
    goes before the first built-in extension."""
    result = list(index["entries"])
    for new in entries:
        places = [i for i, old in enumerate(result) if old["id"] == new["id"]]
        if places:
            result[places[0]] = new
            continue
        first = next(
            (i for i, old in enumerate(result) if old["kind"] == "builtin"),
            len(result),
        )
        result.insert(first, new)
    # The packs kept here stay together in the order of FIRST: everyday
    # things before tools, as in the app's Browse.
    places = [i for i, e in enumerate(result) if e.get("repo") == REPO and e["kind"] == "pack"]
    ours = sorted((result[i] for i in places), key=_rank)
    for i, one in zip(places, ours):
        result[i] = one
    return {**index, "entries": result}


def _rank(one):
    category = one.get("category")
    place = FIRST.index(category) if category in FIRST else len(FIRST)
    return (place, one.get("name", ""))


def changed_without_version(index, built):
    """Packs whose files changed while the list still has the same version:
    someone who installed it would never be offered the change."""
    listed = {e["id"]: e for e in index["entries"]}
    return [
        spec["id"]
        for spec, data in built
        if spec["id"] in listed
        and listed[spec["id"]].get("version") == spec["version"]
        and listed[spec["id"]].get("sha256") != hashlib.sha256(data).hexdigest()
    ]


def all_packs():
    return [build(folder) for folder in sorted(PACKS.iterdir()) if folder.is_dir()]


def main():
    out = ROOT / "dist"
    if "--out" in sys.argv:
        out = Path(sys.argv[sys.argv.index("--out") + 1])
    out.mkdir(parents=True, exist_ok=True)
    built = all_packs()
    index = json.loads(INDEX.read_text(encoding="utf-8"))
    stale = changed_without_version(index, built)
    if stale:
        print("\n".join(f"{name}: changed, so raise its version" for name in stale))
        return 1
    for spec, data in built:
        (out / f"{spec['id']}.tylogpack").write_bytes(data)
        print(f"{spec['id']} {spec['version']} {hashlib.sha256(data).hexdigest()}")
    if "--index" in sys.argv:
        index = with_packs(index, [entry(spec, data) for spec, data in built])
        text = json.dumps(index, indent=2, ensure_ascii=False)
        INDEX.write_text(text + "\n", encoding="utf-8")
    return 0


if __name__ == "__main__":
    sys.exit(main())
