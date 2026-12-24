# Anthorum market

The list of extensions for [Anthorum](https://github.com/berlogabob/TypstSeq), and the packs it installs. The app reads `index.json` from this repository in Settings > Extensions > Browse.

| Kind | What it is | Install | Updates |
|---|---|---|---|
| `builtin` | A part of the app: Family tree, Research, AI helpers, Digitisation, News desk, OpenLabTwin, Developer | switches it on | with the app |
| `pack` | Notes and files, such as a course | adds them to the open vault | new version in this list |
| `vault` | A whole vault, such as the tutorial | opens as its own vault, beside yours | a fresh copy; your old copy stays |

Packs hold data only. Nothing in them runs.

## The tutorial

Its files are in the app's repository, in `assets/sample_vault/`, so a change to the app and to its example is one pull request with the same checks. The `tutorial` workflow here looks at the newest app release once a day. When the tutorial changed, it builds the pack, publishes it as a release and updates `index.json`.

## Add your extension

1. Build a `.tylogpack` ([how](https://github.com/berlogabob/TypstSeq/blob/main/docs/modules/README.md)) and attach it, named `<id>.tylogpack`, to a GitHub release of your own public repository.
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
