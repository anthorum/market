# Anthorum market

The list of extensions for [Anthorum](https://github.com/anthorum/anthorum), and the packs it installs. The app reads `index.json` from this repository in Settings > Extensions > Browse.

| Kind | What it is | Install | Updates |
|---|---|---|---|
| `builtin` | A part of the app: Family tree, Research, Flashcards, Save from the web, Books and PDFs, Book highlights, AI helpers, Digitisation, News desk, OpenLabTwin, Developer | switches it on | with the app |
| `pack` | Notes and files, such as a course | adds them to the open vault | new version in this list |
| `vault` | A whole vault, such as the tutorial | opens as its own vault, beside yours | a fresh copy; your old copy stays |

Packs hold data only. Nothing in them runs.

## The tutorial

Its files are in the app's repository, in `assets/sample_vault/`, so a change to the app and to its example is one pull request with the same checks. The `tutorial` workflow here looks at the newest app release once a day. When the tutorial changed, it builds the pack, publishes it as a release and updates `index.json`.

## Packs kept here

The packs by Anthorum are in `packs/<id>/`: `pack.json` (name, version and how the list shows it), `notes/`, and for an AI setup `settings/ai.json`. All their content is made up. The `packs` workflow builds each one, lets the app's checker read it, publishes it as a release `<id>-<version>` and writes its entry in `index.json`. A change to a pack needs a new `version` in its `pack.json`.

Try it: `python3 tool/build_packs.py` writes the packs to `dist/`.

## Add your extension

1. Build a `.tylogpack` ([how](https://github.com/anthorum/anthorum/blob/main/docs/modules/README.md)) and attach it, named `<id>.tylogpack`, to a GitHub release of your own public repository.
2. Add an entry to `index.json` here and open a pull request:

```json
{
  "id": "chem-lessons",
  "kind": "pack",
  "name": "Chemistry lessons",
  "category": "Classes",
  "author": "Your name",
  "summary": "Thirty short lessons",
  "adds": ["Thirty notes with tasks"],
  "permissions": ["Writes notes under projects/chem-lessons/"],
  "repo": "owner/chem-lessons",
  "tag": "v1.0.0",
  "version": "1.0.0",
  "sha256": "<sha256 of the pack>"
}
```

The check downloads the pack and compares it with the entry. A new version is a new pull request that changes `tag`, `version` and `sha256`, so what Browse installs has always been reviewed. Someone who already installed your pack is also offered newer releases from your own repository.

Try it first: `python3 tool/check_index.py --remote`.

`bluetooth-test/` is no extension: it is a small app that measures Bluetooth between two phones (its own README).
