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
| `app/src/test/.../nlu/CommandParserTest.kt` | Every command in pt-BR, en-US and es-419 (Spanish on its own parser), fillers ("por favor", "please"), wake phrase said with the command, accents kept in slots, numbers and max/min, one language at run time, unknown and empty input, transcripts as the small pt model writes them ("abril google maps", "toca no suporte"), radio ("rádio 89.1", "liga o rádio" is not a call), the app named in "toca … no spotify" | JVM | 18 |
| `.../nlu/MusicMatcherTest.kt` | A song by title, artist, or both; the studio take before the live one; any song for an artist; misheard and split words ("metálica", "cold play"); nothing for half a name; rows without tags read from the file name; what is said back | JVM | 7 |
| `.../nlu/AppMatcherTest.kt` | Exact, alias ("configurações" → Settings), word subset ("google maps" → Maps), misheard ("uaze", "spotfy", "youtube mouse"), names the pt model can't write ("quase" → Waze, "suporte" → Spotify), the QF unit's camera labels ("câmera de ré" → AUX, "câmera 360" → 360 Panorama), no match | JVM | 5 |
| `.../nlu/NumberWordsTest.kt` | pt, en and es number words ("veinticinco" is one word), "por cento"/"percent"/"por ciento", digits, clamping, one decimal ("oitenta e nove ponto um") | JVM | 5 |
| `.../nlu/TextNormalizerTest.kt` | Cleaning, folding, clean/folded alignment | JVM | 3 |
| `.../nlu/WakeWordTest.kt` | Grammar JSON per language, detection ("vox" alone is not), Vosk result JSON with and without alternatives | JVM | 5 |
| `.../nlu/AssistantTest.kt` | One turn; the first understood guess wins; fallback only for non-empty unknown text, with the best guess | JVM | 5 |
| `.../lang/LanguagesTest.kt` | Unique BCP 47 ids, lookup, every reply written in every language, frequencies read in the language ("89,1" / "89.1", also while tuning), folded alias keys, wake words listed in `scripts/models.txt` | JVM | 6 |
| `.../stt/AutoGainTest.kt` | Gain up to the ceiling, no clipping, slow rise, never below 1, dBFS | JVM | 7 |
| `.../stt/CaptureStoreTest.kt` | WAV header and samples, notes file, keeps the newest, clear | JVM | 2 |
| `.../ui/LooksTest.kt` | Read from the resources: every look fills in every role, texts at 4.5:1 and controls at 3:1, nothing of the Toyota look in `src/main` | JVM | 3 |
| `.../ui/LampTest.kt` | The lamp of each state: green only while Vox can hear | JVM | 2 |
| `scripts/test-scripts.sh` | `check-subjects.sh`, `ci-changes.sh`, `release-plan.sh` (temp git repo), `check-vocab.py` (synthetic FST), `listen-bench.py` and `wake-bench.py` (pack phrases, matching as `WakeWord.kt` does, argument, WAV and model checks; no Vosk needed) | bash | 43 |

### Design

- **Meaning is pure Kotlin.** `nlu` and `lang` have no Android imports, so
  every decision about what the driver meant runs as a plain JVM test; so do
  `stt.AutoGain` and `stt.CaptureStore`. Android glue (the rest of `stt`,
  `tts`, `actions`, `service`, `ui`) stays thin and is checked on the unit.
- **No network, ever.** Unit tests read only repository files
  (`scripts/models.txt`). Model vocabulary checks happen in
  `scripts/fetch-models.sh`, which downloads by sha256.
- **Every language, every phrase.** `Phrases` is an interface each pack
  implements, so a missing reply doesn't compile; `LanguagesTest` checks none
  is blank.

### Coverage

Kover over `com.retrobrax.vox.nlu`, `com.retrobrax.vox.lang`, `AutoGain` and
`CaptureStore` (`app/build.gradle.kts`): lines ≥ 95 %, branches ≥ 82 %
(measured 2026-12-02: 99.7 % / 83.3 %). **Floors only go up**: raise them when coverage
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

Dependabot, weekly, 3-day cooldown: the Android toolchain (AGP, Kotlin,
Kover and the Gradle wrapper, majors included) as one group, Vosk alone
(native library: test on the unit), the rest as one minor/patch PR, and the
pinned actions. The minor/patch group excludes the other two by name: without
that, Dependabot puts their minor updates in it and their majors in PRs of
their own. Its PRs run CI only when the
owner starts it.

## Listening bench

`scripts/listen-bench.py` plays audio through the app's two recognizers on a
PC, the way `VoiceEngine` does (100 ms at a time; wake grammar = the pack's
phrases + `[unk]`; command recognizer with 3 alternatives): does the wake
phrase trigger, and what does the command recognizer write. Input is either
the app's diagnostic recordings ([HEAD_UNIT.md](HEAD_UNIT.md#diagnostic-recordings))
or phrases synthesized by a [Piper](https://github.com/rhasspy/piper) voice,
at three speeds, at full level and at -30 dB, with road-like noise.

Once, in a virtualenv outside the repo (CI doesn't install these):

```bash
python3 -m venv ~/.venvs/vox-bench
~/.venvs/vox-bench/bin/pip install vosk==0.3.45 piper-tts
scripts/fetch-models.sh pt-BR
v=https://huggingface.co/rhasspy/piper-voices/resolve/main/pt/pt_BR/faber/medium
curl -LO $v/pt_BR-faber-medium.onnx -LO $v/pt_BR-faber-medium.onnx.json
```

```bash
bench=~/.venvs/vox-bench/bin/python
$bench -I scripts/listen-bench.py --lang pt-BR discovery/captures/*.wav      # the car's recordings
$bench -I scripts/listen-bench.py --lang pt-BR --voice pt_BR-faber-medium.onnx \
  --say "abre o Waze" --say "oi vox"                                        # synthetic
$bench -I scripts/listen-bench.py --lang pt-BR --gain 8 quiet.wav           # with AutoGain's ceiling
```

What it showed on 2026-12-02 (vosk-model-small-pt-0.3, Piper "faber"), after
the first drive:

| Finding | Numbers | Change |
| --- | --- | --- |
| The wake grammar swallows "ei": "vox" alone comes out | Triggers in 15 tries (3 speeds × 3 levels): "ei vox" 4, "hei vox" 3, "oi vox" 15, "ok vox" 15 | "oi vox" added and shown first (A3) |
| "abre o" written "abril", "abreu", "abriu", "abri" | In most of the "abre o …" tries | Verbs in `PtBr` (A12) |
| No "waze", "spotify", "deezer" in the vocabulary | Waze → "quase", "base", "ásia"; Spotify → "suporte", "esporte(s)", "pote"; Deezer → "dizer" | `PtBr.appAliases`, Spotify suffix in "toca … no spotify" |
| Other verbs | "próxima" → "passe uma"; "abaixa o" → "abaixo o"; "aumenta o" → "aumento do"; "mudo" → "modo" (with "mudo" a later guess) | Verbs in `PtBr`; 3 guesses (A11) |
| Quiet audio loses the verb | At -30 dB "abre o google maps" → "o google maps"; the same raised 18 dB → "abre o google maps" | `AutoGain` (A13) |

Limits: a synthetic voice is not the driver's, the PC runs Vosk 0.3.45
(Python) and the unit vosk-android 0.3.75, and the noise is generated. Use it
to find and compare, then confirm with recordings from the car; add only
mishearings seen there, each with a `CommandParserTest` line.

## Recognizers compared

2026-12-26, on a PC: 18 driver's phrases, three Brazilian Piper voices, each
clean and with cabin-like noise at 5 dB, two threads. "Right" is Vox's own
rules, app names and song matching reaching what was meant; the rules were
written around Vosk's mistakes, which favours it.

| Recognizer | Clean, of 54 | Noise, of 54 | Peak RAM | Work per second of speech | Licence |
| --- | --- | --- | --- | --- | --- |
| Vosk small pt 0.3 (today's) | 25 | 19 | 0.2 GB | 0.48 s | Apache-2.0 |
| **Parakeet Ultra** int8 | **42** | **35** | 0.8 GB | 0.12 s | CC BY 4.0 |
| Parakeet v3 int8 | 40 | 34 | 0.9 GB | 0.10 s | CC BY 4.0 |
| GigaAM Multilingual v2 int8 | 43 | 35 | 1.9 GB | 0.57 s | MIT |
| Nemotron 3.5 streaming int8, held to pt-BR | 35 | 22 | 1.0 GB | 0.49 s | OpenMDW 1.1 |
| NVIDIA FastConformer pt int8 | 34 | 23 | 0.3 GB | 0.04 s | CC BY-NC 4.0: not usable |
| TranscribePsy 250M int8 | 31 | 21 | 0.5 GB | 0.07 s | Apache-2.0 |
| Parakeet Redux int4 / int8 | 29 / 27 | 21 / 12 | 0.5 / 0.8 GB | 0.21 / 0.13 s | CC BY 4.0 |
| Whisper small / base int8 | 29 / 20 | 20 / 11 | 0.9 / 0.4 GB | 0.58 / 0.17 s | Apache-2.0 |
| Rumble 2 Flash int8 | 17 | 14 | 1.0 GB | 0.21 s | Apache-2.0 |

- GigaAM is as good as Parakeet Ultra, but needs more memory than the unit has
  free (1.3 GB, 13 minutes after a start).
- Parakeet guesses the language: one voice came out in Russian or English now
  and then. Nemotron can be held to Portuguese.
- Favouring app and artist names while decoding (hotwords, 18 or 131 of them)
  changed one phrase in 108.
- No recognizer got "toca Djavan no Spotify".
- Cohere Transcribe 2.0 Nano holds a language too, but doesn't run in
  sherpa-onnx 2.0.4 (it is newer): try it again with the next release. ZIPA
  writes phonemes, not words. Moonshine has no Portuguese of its own.
- The unit's GPU and DSP are no help (measured with Retrobrax Viso, 2026-12-23,
  in the android-auto notes): the GPU is no faster than the processor and takes
  frames from the cameras' recording; the DSP runs none of the models tried.

Next: the same on the unit, with the driver's voice
([HEAD_UNIT.md](HEAD_UNIT.md#measuring-recognizers)). `bench/synth.py` makes the
synthetic clips.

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

- [ ] First start: mic permission, model loads, status "Diga \"oi vox\"".
- [ ] "Oi Vox" and "Ok Vox" wake it at a normal voice with music playing,
      windows closed and open; count false wakes over a 30-minute drive.
- [ ] Microphone: the level bar moves with normal speech; note the source
      that works best ([HEAD_UNIT.md](HEAD_UNIT.md#microphone)).
- [ ] "me leva pra casa", "me leva para o aeroporto de Congonhas" open Waze
      (and Maps when chosen) navigating.
- [ ] "toca <artist>" and "toca <song>" from the owner's library play in the
      unit's player, with the player closed and already playing, and the reply
      names the song that plays. Note how long the first one after a start
      takes, whether the song covers the reply, and what "próxima" plays next.
      Nothing found: the log line "No song for …" says how many songs were
      read; "No usable music library" means the list couldn't be.
- [ ] A song from a USB stick, and one with "#" or "?" in its file name.
- [ ] pausa / continua / próxima / anterior work with the unit's own player.
- [ ] "toca Legião Urbana no Spotify" with Spotify off says it isn't available
      and leaves the music alone.
- [ ] "aumenta o volume", "volume cinquenta", "mudo" move the unit's volume
      and the vendor's volume bar follows; then turn the knob one step: does
      it continue from the new level? On a QF unit they move the MCU's volume
      (log `MCU volume … did not take`, or `MCU volume call failed`);
      elsewhere Android's (`Volume … did not take`).
- [ ] "abre o Waze", "abre a câmera", "abre a câmera de ré", "abre o rádio"
      open the right screen (if not, the log line "No app for …" lists the
      unit's app names).
- [ ] "liga o rádio" opens the radio; "rádio 89.1" opens it, says
      "Sintonizando 89,1" and tunes, both when the radio was closed and when
      it was already open.
- [ ] Replies are spoken in pt-BR; music ducks while it talks.
- [ ] With the screen closed (wake word), apps still open (background
      permission granted).
- [ ] Steering-wheel voice key mapped to "Vox: falar" starts listening.
- [ ] During a Bluetooth call the mic is released (status "Pausado") and
      comes back after; on the QF unit the log shows "Vendor Bluetooth call
      started" / "ended". Also during a call through ZLINK (CarPlay /
      Android Auto), where the vendor may skip the "ended" broadcast.
- [ ] With Retrobrax Vox chosen as the default voice app, it is still
      listening after the unit has been off for a while.
- [ ] After ignition off/on, the service is running again.
- [ ] Same in English, then in Spanish ("oye vox"), with the language
      switched.
- [ ] The screen, day and night: everything read at arm's length, in the sun
      too; the wave moves with the voice while it listens and stops after;
      both looks drawn at once when chosen ([DESIGN.md](../DESIGN.md)).
- [ ] The addresses can be typed with the unit's keyboard open.
