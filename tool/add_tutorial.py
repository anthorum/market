"""Writes the tutorial's entry in index.json after its pack is built.

    add_tutorial.py <pack file> <version> <tag> <source tree>

`sourceTree` is the git id of the tutorial's folder in the app's repository, so
an app release that did not change it publishes nothing.
"""
import hashlib
import json
import sys
from pathlib import Path

INDEX = Path(__file__).resolve().parent.parent / "index.json"
TUTORIAL = "anthorum-tutorial"


def with_tutorial(index, data, version, tag, tree):
    """The list with a fresh tutorial entry, always the first one."""
    entry = {
        "id": TUTORIAL,
        "kind": "vault",
        "name": "Tutorial",
        "category": "Start here",
        "author": "Anthorum",
        "summary": "A tour of what Anthorum can do, with made-up notes",
        "adds": ["A separate vault with example notes, tasks and boards"],
        "permissions": ["Opens as its own vault and never touches your notes"],
        "repo": "anthorum/market",
        "tag": tag,
        "version": version,
        "sha256": hashlib.sha256(data).hexdigest(),
        "sourceTree": tree,
    }
    others = [e for e in index["entries"] if e["id"] != TUTORIAL]
    return {**index, "entries": [entry, *others]}


if __name__ == "__main__":
    pack, version, tag, tree = sys.argv[1:]
    index = json.loads(INDEX.read_text(encoding="utf-8"))
    index = with_tutorial(index, Path(pack).read_bytes(), version, tag, tree)
    text = json.dumps(index, indent=2, ensure_ascii=False)
    INDEX.write_text(text + "\n", encoding="utf-8")
