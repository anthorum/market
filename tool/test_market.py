import hashlib
import io
import json
import unittest
import zipfile

from add_tutorial import TUTORIAL, with_tutorial
from check_index import pack_problems, problems


def pack(**manifest):
    out = io.BytesIO()
    with zipfile.ZipFile(out, "w") as archive:
        archive.writestr("manifest.json", json.dumps(manifest))
    return out.getvalue()


class MarketTest(unittest.TestCase):
    def setUp(self):
        self.data = pack(id=TUTORIAL, version="1.2.0", kind="vault")
        self.index = with_tutorial(
            {"schema": 1, "entries": []}, self.data, "1.2.0", "s-1.2.0", "abc"
        )
        self.entry = self.index["entries"][0]

    def test_the_sample_entry_is_valid_and_replaced_not_doubled(self):
        self.assertEqual(problems(self.index), [])
        again = with_tutorial(self.index, self.data, "1.3.0", "s-1.3.0", "def")
        self.assertEqual([e["version"] for e in again["entries"]], ["1.3.0"])

    def test_bad_entries_are_named(self):
        self.entry["sha256"] = "x"
        self.entry["repo"] = "nowhere"
        twice = {"schema": 1, "entries": [self.entry, self.entry]}
        text = "\n".join(problems(twice))
        for word in ("sha256", "repo", "used twice"):
            self.assertIn(word, text)

    def test_a_pack_must_match_its_entry(self):
        self.assertEqual(pack_problems(self.entry, self.data), [])
        self.assertIn("differs", pack_problems(self.entry, b"other")[0])
        module = pack(id="other", version="1.2.0")
        entry = {**self.entry, "sha256": hashlib.sha256(module).hexdigest()}
        self.assertEqual(len(pack_problems(entry, module)), 2)


if __name__ == "__main__":
    unittest.main()
