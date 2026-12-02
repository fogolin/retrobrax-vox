# CLAUDE.md

Project notes for Claude Code. Short, turn-to-turn summary; [docs/](docs/)
holds the records behind it ([docs/README.md](docs/README.md) is the index).
When the user says to remember something, add it here.

## What this is

**Retrobrax Vox**: an offline-first voice assistant for Android head units
(built against a UIS7862 unit), replacing paid closed ones like Toppal Voice.
"Hey Vox" (pt-BR: "ei vox") → offline speech-to-text (Vosk) → deterministic
per-language rules → Android intents → spoken reply (system TTS). pt-BR and
en-US today, built to take more languages. Online / paid features (an LLM
fallback) come later through one interface and never block the offline path.
GPL-3.0-or-later. Repo `fogolin/retrobrax-vox`, package `com.retrobrax.vox`.
Architecture: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md); plan:
[docs/roadmap/ROADMAP.md](docs/roadmap/ROADMAP.md).

**Status:** unreleased (`0.0.0`); M1 (basics) built and unit-tested, not yet
run on the head unit.

## Rules

- **Language:** code, comments, docs, commits, issues in English, identifiers
  included. Everything the driver hears or reads at run time is in the active
  language: spoken replies in the language pack (`lang/*.kt`, a missing one
  doesn't compile), UI text in `res/values*/strings.xml` (English default,
  `values-pt`).
- **Offline first:** no command in the core set may need the network.
  `CommandFallback` is the only door to online features.
- **A language is a pack:** `LanguagePack` + `scripts/models.txt` line +
  strings. Wake words must exist in the model's vocabulary
  (`scripts/fetch-models.sh` checks; `LanguagesTest` cross-checks).
- **Every app we look for is declared under `<queries>`** in the manifest
  (Android 11+ hides undeclared apps; it fails silently).
- Pinned toolchain (AGP 9.5.3, Kotlin 2.4.21, Kover 0.9.11, Gradle 9.9.3
  with sha256, Vosk 0.3.75, model zips by sha256, actions by commit SHA):
  upgrade on purpose, together.
- Tests never hit the network. Lint warnings are errors; Kotlin warnings are
  errors. Coverage floors (`nlu`, `lang`) only go up.
- Never commit signing keys or `discovery/` output; settings hold the user's
  addresses and stay on the device (no backup).

## Conventions (same as the Bits repos)

- **PRs open as drafts and stay drafts**, labelled (`enhancement`, `bug`,
  `documentation`, `security`), **assigned to `fogolin`** (issues too). The
  owner marks them ready, which starts the one CI run. Run
  `scripts/ci-local.sh` on the last commit first.
- Commit subjects / PR titles: `type(scope): what` (`.githooks/commit-msg`;
  `scripts/install-hooks.sh` once per clone).
- Everything recorded in `docs/` in the same change; a HISTORY line under
  "Unreleased". **Publishing = bumping `versionName`** in `version.properties`
  on `main`, only when the owner asks (`0.0.0` never publishes;
  [docs/operations/RELEASE.md](docs/operations/RELEASE.md)).
- Owner-only items → [docs/TODO.md](docs/TODO.md) + an `owner-decision` issue.
- Commit or push only when asked.

## Commands

`scripts/ci-local.sh` (everything CI runs) · `./gradlew testDebugUnitTest` ·
`./gradlew koverVerifyDebug` · `./gradlew lintDebug` · `./gradlew assembleDebug` ·
`scripts/fetch-models.sh [id]` · `scripts/test-scripts.sh` ·
`scripts/adb-discovery.sh [--keys]` · `scripts/release-plan.sh` ·
`scripts/install-hooks.sh`.

## Gotchas

- Local builds need a full JDK 17+ (`javac`); on this machine the system Java
  is a JRE, use `JAVA_HOME=~/.jdks/jbr-21.0.11`. `local.properties` points at
  `~/Android/Sdk` (compileSdk 36 is installed there).
- The pt small model has no "hey": its wake phrases are "ei vox", "hei vox",
  "ok vox". "vox" is in both vocabularies (checked 2026-12-02).
- `FOREGROUND_SERVICE_TYPE_MICROPHONE` is API 30: on Android 10 units the
  service starts with type 0 (lint `InlinedApi` caught it).
- Utterance slots keep accents ("legião urbana") for replies; rules match
  folded text. `Utterance` keeps both forms index-aligned.
- Vosk small models aren't in the repo (~120 MB): without
  `scripts/fetch-models.sh` the app builds and says the model is missing.
- AGP 9 has built-in Kotlin: the app module must not apply
  `org.jetbrains.kotlin.android` (the build fails). The root build declares
  it `apply false`, which is what pins the Kotlin version.
- Gradle 9.6+ refuses AGP 8, and AGP 9.5's lint rejects lifecycle 2.9's lint
  checks: toolchain upgrades come with their knock-ons, in one PR.
- Android 14+ won't start a microphone service from BOOT_COMPLETED; the UIS7862
  units run 10–13, where it works. `BootReceiver` logs and gives up on 14+.
