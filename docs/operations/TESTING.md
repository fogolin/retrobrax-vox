# Testing and quality gates

Living doc: the suite, how to run it, what CI runs and when, commit subjects,
the PR flow, and what only the head unit can tell us. Ported from the Bits
repos, sized for one Android app.

---

## TL;DR

```sh
scripts/install-hooks.sh       # once per clone: commit-msg hook
scripts/ci-local.sh            # every CI step, in order; ALL=1 to not skip docs-only
./gradlew testDebugUnitTest    # JVM unit tests
./gradlew koverVerifyDebug     # same + coverage floors
scripts/test-scripts.sh        # CI / release script tests
```

Run `scripts/ci-local.sh` on the last commit before marking a PR ready.
Locally, Gradle needs a full JDK 17+ (`JAVA_HOME`) and `local.properties`
with `sdk.dir`.

## Test layout

| Where | What | Runs in | Count (2026-12-02) |
| --- | --- | --- | --- |
| `app/src/test/.../nlu/CommandParserTest.kt` | Every command in pt-BR and en-US, fillers ("por favor", "please"), wake phrase said with the command, accents kept in slots, numbers and max/min, one language at run time, unknown and empty input | JVM | 11 |
| `.../nlu/AppMatcherTest.kt` | Exact, alias ("configurações" → Settings), word subset ("google maps" → Maps), misheard ("uaze", "spotfy"), no match | JVM | 3 |
| `.../nlu/NumberWordsTest.kt` | pt and en number words, "por cento"/"percent", digits, clamping | JVM | 3 |
| `.../nlu/TextNormalizerTest.kt` | Cleaning, folding, clean/folded alignment | JVM | 3 |
| `.../nlu/WakeWordTest.kt` | Grammar JSON per language, detection, Vosk result JSON | JVM | 4 |
| `.../nlu/AssistantTest.kt` | One turn; fallback only for non-empty unknown text | JVM | 3 |
| `.../lang/LanguagesTest.kt` | Unique BCP 47 ids, lookup, every reply written in every language, folded alias keys, wake words listed in `scripts/models.txt` | JVM | 5 |
| `scripts/test-scripts.sh` | `check-subjects.sh`, `ci-changes.sh`, `release-plan.sh` (temp git repo), `check-vocab.py` (synthetic FST), `wake-bench.py` (pack phrases, matching as `WakeWord.kt` does, WAV and model checks; no Vosk needed) | bash | 38 |

### Design

- **Meaning is pure Kotlin.** `nlu` and `lang` have no Android imports, so
  every decision about what the driver meant runs as a plain JVM test.
  Android glue (`stt`, `tts`, `actions`, `service`, `ui`) stays thin and is
  checked on the unit.
- **No network, ever.** Unit tests read only repository files
  (`scripts/models.txt`). Model vocabulary checks happen in
  `scripts/fetch-models.sh`, which downloads by sha256.
- **Every language, every phrase.** `Phrases` is an interface each pack
  implements, so a missing reply doesn't compile; `LanguagesTest` checks none
  is blank.

### Coverage

Kover over `com.retrobrax.vox.nlu` and `com.retrobrax.vox.lang`
(`app/build.gradle.kts`): lines ≥ 95 %, branches ≥ 80 % (measured
2026-12-02: 100 % / 82.9 %). **Floors only go up**: raise them when coverage
rises, never lower them to pass.

### Static checks

- Android lint, `warningsAsErrors = true` (`lintDebug`, `lintRelease`).
  Disabled on purpose: "newer version available" checks (Dependabot's job)
  and `ChromeOsAbiSupport` (head units are ARM).
- Kotlin `allWarningsAsErrors`.

## CI

| Workflow | When | What |
| --- | --- | --- |
| `ci.yml` | PR opened ready / marked ready; by hand | `changes` (docs-only?) → `verify.yml` |
| `verify.yml` | Called by `ci.yml` and `release.yml` | `basics`: gitleaks over the whole history, script tests. `checks` (code only): lint, unit tests, coverage floors, debug build |
| `subjects.yml` | PR opened / edited / ready | PR title and commit subjects |
| `release.yml` | `version.properties` changed on main; by hand | [RELEASE.md](RELEASE.md) |

Same economy as the Bits repos: drafts run nothing, a ready PR runs once,
docs-only PRs only scan for secrets, no run on pushes to main (the release
re-runs the suite). With the repository variable `RUNNER` set, jobs run on that
self-hosted label (it needs a JDK 17 and an Android SDK with `ANDROID_HOME`).
On a failed `checks` job the lint and test reports are uploaded as the
`reports` artifact (7 days).

## Commit subjects

`type(scope): what`, type one of `feat fix perf refactor docs test ci build
chore style ops security revert`, scope lowercase, ≤ 100 characters.
`.githooks/commit-msg` checks locally; `subjects.yml` checks the PR.
Common scopes: `nlu`, `lang`, `stt`, `tts`, `actions`, `service`, `ui`,
`release`, `ci`, `deps`, `docs`.

## The PR flow

1. Branch, commit, `scripts/ci-local.sh`.
2. `gh pr create --draft --assignee fogolin --label <kind>` with a
   `type(scope): what` title; fill the template's checklist.
3. The owner marks it ready → one CI run. Push fixes while ready → nothing
   runs; `gh pr ready --undo && gh pr ready` to re-run.

## Dependency updates

Dependabot, weekly, 3-day cooldown: the Android toolchain (AGP + Kotlin +
Kover) as one group, Vosk alone (native library: test on the unit), the rest
as one minor/patch PR, and the pinned actions. Its PRs run CI only when the
owner starts it.

## False wakes

`scripts/wake-bench.py` (M3) plays recordings through the wake recognizer the
way the app listens: 100 ms at a time, grammar = wake phrases + `[unk]`. It
counts triggers under two policies: `partial`, what the app does today, and
`final`, only final results, with the wake words' confidence. After a trigger
it skips 5 s (`--cooldown`), the time the app spends taking the command and
replying.

Once, in a virtualenv outside the repo (Vosk is only for this tool; CI
doesn't install it):

```bash
python3 -m venv ~/.venvs/vox-bench
~/.venvs/vox-bench/bin/pip install vosk==0.3.45
scripts/fetch-models.sh pt-BR
```

Record drives with the radio and people talking (a phone on the dash will do),
into `recordings/`: git-ignored, because it is private audio. Then convert them
to 16 kHz mono WAV:

```bash
ffmpeg -i drive.m4a -ar 16000 -ac 1 -sample_fmt s16 recordings/drive.wav
```

```bash
bench=~/.venvs/vox-bench/bin/python
$bench -I scripts/wake-bench.py --lang pt-BR recordings/drive*.wav                    # false wakes per hour
$bench -I scripts/wake-bench.py --lang pt-BR --expect wake recordings/ei-vox-*.wav    # clips of the wake phrase that trigger
$bench -I scripts/wake-bench.py --lang pt-BR --phrase "ok vox" recordings/drive*.wav  # try another phrase
```

Limits: the PC runs Vosk 0.3.45 (Python), not the unit's vosk-android 0.3.75,
and a phone mic is not the unit's mic. Use the numbers to compare phrases and
policies with each other, then confirm on the unit (the 30-minute count
below). With a grammar this small, Vosk's word confidence often reads 1.00:
check that `--min-conf` separates anything before relying on it.

## On the head unit

What the JVM can't check. Before a release, on the UIS7862 unit:

- [ ] First start: mic permission, model loads, status "Diga \"ei vox\"".
- [ ] "Ei Vox" wakes it with music playing, windows closed and open; count
      false wakes over a 30-minute drive.
- [ ] "me leva pra casa", "me leva para o aeroporto de Congonhas" open Waze
      (and Maps when chosen) navigating.
- [ ] "toca Legião Urbana" starts Spotify playing; pausa / continua /
      próxima / anterior work with Spotify and the unit's own player.
- [ ] "aumenta o volume", "volume cinquenta", "mudo" move the unit's volume
      (if not: the vendor MCU owns volume; discovery item).
- [ ] "abre o Waze", "abre a câmera", "abre o rádio" open the right screen.
- [ ] Replies are spoken in pt-BR; music ducks while it talks.
- [ ] With the screen closed (wake word), apps still open (background
      permission granted).
- [ ] Steering-wheel voice key mapped to "Vox: falar" starts listening.
- [ ] During a Bluetooth call the mic is released (status "Pausado") and
      comes back after.
- [ ] After ignition off/on, the service is running again.
- [ ] Same in English with the language switched.
