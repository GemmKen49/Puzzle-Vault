# Puzzle Vault

Personal, offline-first Android puzzle platform (Kotlin, Jetpack Compose, Room).
Package / applicationId: `com.dazzle.puzzlev`. Current milestone: **1** (see `docs/CURRENT_STATUS.md`).

## Setup (phone-only workflow)
1. One-time: add `.github/workflows/build.yml` to the repo (GitHub web -> Add file -> Create new file, paste the YAML). Workflow files can never be updated by the ZIP; upload them by hand when they change.
2. Upload `update.zip` to the **repo root** on branch `main` (Add file -> Upload files -> commit to `main`).
3. Actions runs automatically: extract ZIP -> commit extracted files and delete `update.zip` -> run unit tests -> build APK.
4. Download the `PuzzleVault-debug-apk` artifact from the finished run and install it (allow "install unknown apps").
5. If it fails, download the `diagnostics` artifact (or open `diagnostics.txt` in it) and paste the contents to Claude.

Manual run: Actions tab -> "Ingest and Build" -> Run workflow. It builds the selected branch as-is (and ingests `update.zip` first if one is present).

## ZIP rules
- The ZIP is the **whole project** (full replace). Everything in the repo except `.git/`, `.github/` and `update.zip` is replaced.
- Either project files at the ZIP root or inside a single top-level folder both work.
- The run aborts without changes if the ZIP has no `settings.gradle(.kts)`.
- A `.github/` folder inside the ZIP is ignored.

## Signing
`keystore/puzzlev.jks` is committed on purpose (private repo) so every APK is signed with the same key and installs over the previous one. Do not make this repo public without replacing the key.

## Docs
See `docs/`: ARCHITECTURE, ROADMAP, CHANGELOG, API_SPECIFICATION, DATABASE_SCHEMA, CURRENT_STATUS, DEVELOPMENT_NOTES.
