import hashlib
import io
import json
import tempfile
import unittest
import zipfile
from pathlib import Path

import build_packs
from build_packs import (
    all_packs,
    build,
    changed_without_version,
    entry,
    problems,
    with_packs,
)
from check_index import pack_problems
from check_index import problems as index_problems

NOTE = '#import "/_system/tylog.typ" as tylog\n#show: tylog.note.with(id: "demo-a")\n'


def source(root, **spec):
    folder = Path(root) / "demo"
    (folder / "notes").mkdir(parents=True)
    (folder / "notes" / "a.typ").write_text(NOTE, encoding="utf-8")
    full = {
        "id": "demo", "name": "Demo", "version": "1.0.0", "category": "Home",
        "author": "A", "summary": "s", "adds": ["a"], "permissions": ["p"],
        **spec,
    }
    (folder / "pack.json").write_text(json.dumps(full), encoding="utf-8")
    return folder


class PacksTest(unittest.TestCase):
    def test_every_pack_here_builds_and_matches_its_entry(self):
        built = all_packs()
        self.assertTrue(built)
        entries = [entry(spec, data) for spec, data in built]
        self.assertEqual(index_problems({"schema": 1, "entries": entries}), [])
        for one, (_, data) in zip(entries, built):
            self.assertEqual(pack_problems(one, data), [])

    def test_the_same_files_give_the_same_bytes(self):
        with tempfile.TemporaryDirectory() as root:
            folder = source(root)
            self.assertEqual(build(folder)[1], build(folder)[1])

    def test_the_manifest_lists_every_file_with_its_hash(self):
        with tempfile.TemporaryDirectory() as root:
            _, data = build(source(root, unit="steps"))
        with zipfile.ZipFile(io.BytesIO(data)) as pack:
            manifest = json.loads(pack.read("manifest.json"))
            self.assertEqual(manifest["unit"], "steps")
            self.assertNotIn("category", manifest)
            for listed in manifest["files"]:
                digest = hashlib.sha256(pack.read(listed["path"])).hexdigest()
                self.assertEqual(digest, listed["sha256"])
            self.assertEqual(
                sorted(pack.namelist()),
                sorted(["manifest.json", *(f["path"] for f in manifest["files"])]),
            )

    def test_an_id_outside_the_pack_or_a_second_import_is_refused(self):
        with tempfile.TemporaryDirectory() as root:
            folder = source(root)
            (folder / "notes" / "b.typ").write_text(
                NOTE.replace("demo-a", "other") + '#import "x.typ"\n',
                encoding="utf-8",
            )
            with self.assertRaises(ValueError) as raised:
                build(folder)
        self.assertIn("must start with the pack id", str(raised.exception))
        self.assertIn("may import only tylog", str(raised.exception))

    def test_a_setup_that_names_a_key_is_refused(self):
        with tempfile.TemporaryDirectory() as root:
            folder = source(root)
            (folder / "settings").mkdir()
            (folder / "settings" / "ai.json").write_text(
                '{"connections": [{"id": "a", "url": "https://x/v1", "token": "t"}]}',
                encoding="utf-8",
            )
            spec = json.loads((folder / "pack.json").read_text(encoding="utf-8"))
            found = problems(folder, spec, build_packs.pack_files(folder))
        self.assertEqual(found, ["settings/ai.json: must not mention token"])

    def test_a_new_pack_goes_before_the_built_ins_and_a_known_one_is_replaced(self):
        index = {"schema": 1, "entries": [
            {"id": "t", "kind": "vault"}, {"id": "family", "kind": "builtin"},
        ]}
        once = with_packs(index, [{"id": "demo", "kind": "pack", "version": "1"}])
        self.assertEqual([e["id"] for e in once["entries"]], ["t", "demo", "family"])
        twice = with_packs(once, [{"id": "demo", "kind": "pack", "version": "2"}])
        self.assertEqual([e.get("version") for e in twice["entries"]], [None, "2", None])

    def test_everyday_packs_come_before_tools(self):
        def one(name, category):
            return {"id": name, "kind": "pack", "repo": build_packs.REPO,
                    "name": name, "category": category}

        index = {"schema": 1, "entries": [
            {"id": "t", "kind": "vault", "repo": build_packs.REPO},
            one("claude", "AI"), one("trip", "Home"),
            {"id": "family", "kind": "builtin"},
            {"id": "other", "kind": "pack", "repo": "someone/else"},
        ]}
        after = with_packs(index, [one("maker", "Makers"), one("books", "Home")])
        self.assertEqual(
            [e["id"] for e in after["entries"]],
            ["t", "books", "trip", "maker", "claude", "family", "other"],
        )

    def test_a_changed_pack_needs_a_new_version(self):
        with tempfile.TemporaryDirectory() as root:
            built = [build(source(root))]
        listed = entry(*built[0])
        index = {"schema": 1, "entries": [listed]}
        self.assertEqual(changed_without_version(index, built), [])
        index = {"schema": 1, "entries": [{**listed, "sha256": "0" * 64}]}
        self.assertEqual(changed_without_version(index, built), ["demo"])


if __name__ == "__main__":
    unittest.main()
