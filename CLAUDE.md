# CLAUDE.md

Project notes for Claude Code. Short, turn-to-turn summary; [docs/](docs/)
holds the records behind it ([docs/README.md](docs/README.md) is the index).
When the user says to remember something, add it here.

## What this is

**Retrobrax Vox**: an offline-first voice assistant for Android head units
(built against the owner's UIS7862S unit: QF001 firmware, Android 10 that
shows itself as 14), replacing paid closed ones like Toppal Voice.
"Hey Vox" (pt-BR: "oi vox") → offline speech-to-text (Vosk) → deterministic
per-language rules → Android intents → spoken reply (system TTS). pt-BR, en-US
and es-419 (Latin American Spanish) today. Online / paid features (an LLM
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
- **Screens use theme roles** (`voxSurface`, `voxTextMuted`…, styles in
  `res/values/styles.xml`), never a colour or a font: Retrobrax Tabula, always
  night, two looks ([docs/DESIGN.md](docs/DESIGN.md)). Colours come from
  `../retrobrax-site/public/brand/tabula.tokens.json`; the handoff's tables are
  older. The Toyota look stays in `src/debug`, never in a release.
- **Every app we look for is declared under `<queries>`** in the manifest
  (Android 11+ hides undeclared apps; it fails silently).
- Pinned toolchain (AGP 9.5.3, Kotlin 2.5.0, Kover 0.9.11, Gradle 9.9.4 with
  sha256, compileSdk 37, Vosk 0.3.75, model zips by sha256, actions by commit
  SHA): upgrade on purpose, together.
- Tests never hit the network. Lint warnings are errors; Kotlin warnings are
  errors. Coverage floors (`nlu`, `lang`) only go up.
- Never commit signing keys, `discovery/` output or `recordings/` audio; settings hold the user's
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
`scripts/listen-bench.py` ·
`scripts/adb-discovery.sh [--keys]` · `scripts/release-plan.sh` ·
`scripts/wake-bench.py --lang <id> <wav>…` (false wakes; needs `vosk`) ·
`scripts/bench.sh fetch|send|open|pull|remove` (recognizers timed on the unit) ·
`scripts/install-hooks.sh`.

## Gotchas

- Local builds need a full JDK 17+ (`javac`); on this machine the system Java
  is a JRE, use `JAVA_HOME=~/.jdks/jbr-21.0.11`. `local.properties` points at
  `~/Android/Sdk` (compileSdk 37 is installed there).
- The pt small model has no "hey": its wake phrases are "oi vox", "ok vox",
  "ei vox", "hei vox". "ei" is mostly swallowed by the grammar recognizer
  ("vox" alone comes out); "oi"/"ok" trigger reliably (listening bench,
  2026-12-02). Spanish uses "oye vox", "hey vox", "ok vox". "vox" is in all
  three vocabularies.
- The small pt model has no "waze", "spotify", "deezer": it writes "quase",
  "suporte", "dizer", and "abre o" as "abril"/"abreu". `PtBr` rules and
  aliases take these; `scripts/listen-bench.py` replays audio (synthetic or
  the app's diagnostic recordings) through both recognizers on a PC.
- The small es model has "spotify" but no "waze" or "deezer"; what it writes
  instead isn't measured yet.
- Tests parse with every language at once, first match wins (pt, en, es).
  Spanish tests use a Spanish-only parser: Portuguese rules would catch some
  Spanish phrases first ("pausa", "anterior").
- `FOREGROUND_SERVICE_TYPE_MICROPHONE` is API 30: on Android 10 units the
  service starts with type 0 (lint `InlinedApi` caught it).
- Utterance slots keep accents ("legião urbana") for replies; rules match
  folded text. `Utterance` keeps both forms index-aligned.
- `bench/` (Vox Bench, never released) is part of the build only when
  `bench/libs/sherpa-onnx.aar` exists (`scripts/bench.sh fetch`): CI doesn't
  build it, so after changing `nlu`, `lang` or `stt`, build it here too.
- Vosk small models aren't in the repo (~120 MB): without
  `scripts/fetch-models.sh` the app builds and says the model is missing.
- AGP 9 has built-in Kotlin: the app module must not apply
  `org.jetbrains.kotlin.android` (the build fails). The root build declares
  it `apply false`, which is what pins the Kotlin version.
- Gradle 9.6+ refuses AGP 8, and AGP 9.5's lint rejects lifecycle 2.9's lint
  checks: toolchain upgrades come with their knock-ons, in one PR.
- Android 14+ won't start a microphone service from BOOT_COMPLETED;
  `BootReceiver` logs and gives up there. The owner's unit is Android 10
  (API 29) whatever About says, so it works there.
- The owner's unit hides developer options, but its firmware runs a root
  `adbd` on Wi-Fi port 9876 with no prompt: `adb connect <ip>:9876`. On
  2026-12-03 it answered only after factory code `77889912`, which also puts
  USB in device mode (FINDINGS "USB mode" restores it with ADB kept). Its
  firmware locks Android's volume calls for apps (the real volume is the
  MCU's, `mcu_service`) and tunes the radio by broadcast; `QfHeadUnit` uses
  both. Its Bluetooth calls (external module) leave Android's audio mode
  normal: `VoiceService` pauses on the vendor's `PHONE_CALL_START` / `END`.
  Firmware facts live in [docs/FINDINGS.md](docs/FINDINGS.md), shared with
  the manual project.
