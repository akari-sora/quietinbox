> 繁體中文：[docs/zh-Hant/CONTRIBUTING.md](docs/zh-Hant/CONTRIBUTING.md)

# Contributing

Thanks for helping. A few rules keep this project honest and its users safe.

## Ground rules
- **No reverse-engineered assets.** Do not contribute rule lists, dictionaries, constants, decompiled
  code or fixtures taken from any other app or from research reports about them. Describe behaviour,
  write your own heuristics, and cover them with synthetic fixtures (`core:testing` DSL).
- **No real messages.** Fixtures and bug reports must be synthetic. If you need to share a real
  notification shape, replace every name, id, URI and body with placeholders first.
- **Evidence, not claims.** A merge request that changes a parser must include fixture tests; a merge
  request that claims a real-device result must include the device, OS build, source app version and
  the scenario id from `docs/TEST_MATRIX.md`. "Compiles" is not "done".
- **Keep the invariants.** No `INTERNET`, no acting on source notifications, no cross-stream merging,
  no silent deletion of user data, no body text in logs or diagnostics.

## Workflow
1. Fork and branch from `main`.
2. Build and test as in [docs/BUILDING.md](docs/BUILDING.md). It starts from an empty computer and names the
   checks to run before you send a change. A fork gets no pipeline, so their result on your computer counts.
3. A change of storage, keys, backup or a screen also needs the tests on an emulator (same guide, step 6).
4. Open a merge request on [GitLab](https://gitlab.com/aa22396584/quietinbox/-/merge_requests) with the checklist
   filled in. Crypto, schema and identity/dedup changes need a second reviewer and an ADR update.

## Style
- Kotlin official style, 120 columns, trailing commas.
- Every user-visible string in all 15 catalogues, with the same names and placeholders and the plural forms
  of the language; `python3 tools/check-strings.py` (also a CI gate) must pass. The words to use, and how to
  correct one, are in [docs/LANGUAGES.md](docs/LANGUAGES.md).
- Colour is never the only signal for a state; add text + icon.

## Maintainer
Contact: <aa22396584@gmail.com> (security problems: see [SECURITY.md](SECURITY.md)).
The app ships as `dev.quietinbox.app` (Gradle namespace `dev.quietinbox`) and is published on Google Play,
so the package id is fixed; the name itself has not been through a trademark clearance.
