# Architecture

Living doc. How Retrobrax Vox turns speech into actions on a head unit,
offline, and where it grows.

---

## Pipeline

```
mic ─► wake word ─► speech-to-text ─► rules ─► (fallback) ─► action ─► spoken reply
       Vosk,         Vosk, full        per-      none today    Android    system TTS
       grammar =     vocabulary        language  (future:      intents    (language
       wake phrases  (one utterance)   RuleSet   online/paid)              pack text)
```

One foreground service (`VoiceService`) owns the microphone. One audio thread
(`VoiceEngine`) reads 16 kHz PCM and feeds whichever recognizer the current
mode needs:

| Mode | Mic | Recognizer | When |
| --- | --- | --- | --- |
| `WAKE` | open | Vosk restricted to the wake phrases + `[unk]` | Waiting for "Hey Vox" |
| `COMMAND` | open | Vosk, full vocabulary | One utterance after the wake word or the talk button |
| `MUTED` | open, audio dropped | none | While we act and speak (our reply must not trigger us) |
| `IDLE` | released | none | Push-to-talk only, or during a phone call (`AudioManager.mode`) |

A turn: wake phrase heard in a partial result → beep, music ducks
(`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`) → command recognizer until an endpoint,
5 s of silence or 12 s → `Assistant.handle(text)` → reply spoken → focus
released → back to `WAKE`.

## Components

| Package | What | Android? | Tested |
| --- | --- | --- | --- |
| `nlu` | `Command`, `Utterance`/`TextNormalizer` (clean + folded, index-aligned), `RuleSet`/`pattern`, `NumberWords`, `AppMatcher` (aliases + edit distance), `WakeWord`, `VoskJson`, `Assistant` (one turn) | No | JVM unit tests, coverage floor |
| `lang` | `LanguagePack` (`PtBr`, `EnUs`): wake phrases, rules, numbers, app aliases, spoken phrases | No | JVM unit tests, coverage floor |
| `stt` | `ModelStore` (unpacks the bundled model, or finds a pushed one), `VoiceEngine` (mic + recognizers) | Yes | On the unit |
| `tts` | `Speaker` (system TextToSpeech, `USAGE_ASSISTANT`) | Yes | On the unit |
| `actions` | `ActionExecutor` (navigation, media keys, Spotify search, volume, app launch), `CallHandler` (stub) | Yes | On the unit |
| `service` | `VoiceService`, `AssistantState`, `BootReceiver` | Yes | On the unit |
| `ui` | `MainActivity` (settings/status), `ListenNowActivity` (invisible "talk now" entry for the steering-wheel key) | Yes | On the unit |

The rule is: **decisions in `nlu`/`lang` (pure Kotlin, unit-tested); Android
glue thin.** Anything with an `if` about meaning belongs in a pure class.

## Language packs

A `LanguagePack` holds everything language-specific. Rules are regexes on
folded text (lowercase, no accents), ordered specific → general, anchored, the
first match wins. Slots come back from the *clean* text, so a reply reads
"Tocando legião urbana", not "legiao".

### Adding a language

1. `lang/<Xx>.kt`: a `LanguagePack` (copy `EnUs`), added to `Languages.all`.
2. `scripts/models.txt`: its Vosk small model, the zip's sha256, the wake words.
3. `scripts/fetch-models.sh <id>`: downloads, checks the sha256 and that every
   wake word is in the model's vocabulary.
4. `res/values-<lang>/strings.xml` for the UI.
5. Tests: a `CommandParserTest` block in that language; `LanguagesTest` covers
   the rest (every phrase written, wake words listed).

## Extension points

- **`CommandFallback`** (`nlu/Assistant.kt`): consulted only when the rules
  return `Unknown`. Future online / paid features (LLM understanding, cloud
  search) implement it. None exists today; the offline path never waits on one.
- **`CallHandler`**: calls go through the vendor's Bluetooth app; the
  implementation waits for discovery ([operations/HEAD_UNIT.md](operations/HEAD_UNIT.md)).
- **Wake word**: `WakeWord` + the WAKE mode. A trained detector (openWakeWord,
  Porcupine) would replace the grammar recognizer there; see
  [TODO.md](TODO.md) for the licensing question.

## Decisions

| # | Decision | Why |
| --- | --- | --- |
| A1 | Vosk small models, offline | Free (Apache-2.0), on-device, ~31–40 MB per language, grammar mode doubles as a wake-word detector |
| A2 | Wake word = grammar-restricted Vosk, not a trained model | Works today with stock models; "vox" is in every model's vocabulary; no licensing questions. Trade-off: more false triggers than a trained detector |
| A3 | Wake phrases pt-BR "ei vox" / "hei vox" / "ok vox", en-US "hey vox" / "ok vox" / "okay vox", es-419 "oye vox" / "hey vox" / "ok vox" | The pt model has no "hey"; "oye" is how Spanish says it. Checked against the vocabularies 2026-12-02 |
| A4 | Deterministic regex rules per language | Predictable, testable, instant, offline; LLMs only as a later fallback |
| A5 | Spoken replies in Kotlin language packs, UI in Android resources | Replies follow the chosen voice language, not the device locale; a missing reply is a compile error |
| A6 | Own audio loop instead of Vosk's `SpeechService` | Two recognizers on one mic, muting while speaking, releasing the mic during calls |
| A7 | Launch the matched activity, not the package's default | Vendor packages hold several launcher entries (radio, BT, camera) |
| A8 | "Display over other apps" asked for | Android 10+ silently drops background activity starts otherwise |
| A9 | ARM ABIs only in release (arm64-v8a, armeabi-v7a) | Head units are ARM; saves ~20 MB. arm64 `libvosk.so` is 16 KB-page aligned (checked 2026-12-02) |
| A10 | One universal APK with every model (~140 MB with three) for now | Sideloaded; per-language APKs are on the roadmap |
