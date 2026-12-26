# Architecture

Living doc. How Retrobrax Vox turns speech into actions on a head unit,
offline, and where it grows.

---

## Pipeline

```
mic ─► gain ─► wake word ─► speech-to-text ─► rules ─► (fallback) ─► action ─► spoken reply
       Auto-  Vosk,         Vosk, full        per-      none today    Android    system TTS
       Gain   grammar =     vocabulary,       language  (future:      intents    (language
              wake phrases  3 best guesses    RuleSet   online/paid)              pack text)
```

One foreground service (`VoiceService`) owns the microphone. One audio thread
(`VoiceEngine`) reads 16 kHz PCM from the chosen source (voice recognition by
default; microphone or call in settings), raises it with `AutoGain` when the
mic is quiet, and feeds whichever recognizer the current mode needs:

| Mode | Mic | Recognizer | When |
| --- | --- | --- | --- |
| `WAKE` | open | Vosk restricted to the wake phrases + `[unk]` | Waiting for "Hey Vox" |
| `COMMAND` | open | Vosk, full vocabulary, 3 alternatives | One utterance after the wake word or the talk button |
| `MUTED` | open, audio dropped | none | While we act and speak (our reply must not trigger us) |
| `IDLE` | released | none | Push-to-talk only, or during a phone call (`AudioManager.mode`) |

A turn: wake phrase heard in a partial result → beep, music ducks
(`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`) → command recognizer until an endpoint,
5 s of silence or 12 s → `Assistant.handle(guesses)`: the first guess the
rules understand, best first → reply spoken → focus released → back to `WAKE`.

## Components

| Package | What | Android? | Tested |
| --- | --- | --- | --- |
| `nlu` | `Command`, `Utterance`/`TextNormalizer` (clean + folded, index-aligned), `RuleSet`/`pattern`, `NumberWords`, `AppMatcher` (aliases + edit distance), `MusicMatcher` (a song by title, artist or both), `WakeWord`, `VoskJson`, `Assistant` (one turn) | No | JVM unit tests, coverage floor |
| `lang` | `LanguagePack` (`PtBr`, `EnUs`): wake phrases, rules, numbers, app aliases, spoken phrases | No | JVM unit tests, coverage floor |
| `stt` | `ModelStore` (unpacks the bundled model, or finds a pushed one), `VoiceEngine` (mic + recognizers), `AutoGain` (digital gain), `CaptureStore` (diagnostic recordings) | `VoiceEngine`, `ModelStore` | `AutoGain`, `CaptureStore`: JVM unit tests, coverage floor; the rest on the unit |
| `tts` | `Speaker` (system TextToSpeech, `USAGE_ASSISTANT`) | Yes | On the unit |
| `actions` | `ActionExecutor` (navigation, media keys, songs from the unit's library or a named app, volume checked after each change, app launch, radio app), `QfHeadUnit` (the QF firmware's MCU volume, radio tuning and music library, A17, A20), `CallHandler` (stub) | Yes | On the unit |
| `service` | `VoiceService`, `AssistantState`, `BootReceiver` | Yes | On the unit |
| `ui` | `MainActivity` (settings/status), `ListenNowActivity` (invisible "talk now" entry for the steering-wheel key), `Looks` (the themes to choose from), `Lamp` (the state's lamp), `ChipGroup`, `WaveView`, `SegmentsDrawable` ([DESIGN.md](DESIGN.md)) | Yes | `Lamp` and the looks' roles and contrast: JVM unit tests; the rest on the unit |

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
| A3 | Wake phrases pt-BR "oi vox" / "ok vox" / "ei vox" / "hei vox" ("oi vox" shown), en-US "hey vox" / "ok vox" / "okay vox", es-419 "oye vox" / "hey vox" / "ok vox" | The pt model has no "hey"; the grammar recognizer swallows the short "ei" ("ei vox" woke 4 in 15 times on the listening bench, "oi vox" and "ok vox" 15 in 15; 2026-12-02). False-wake cost of "oi vox" still to measure (M3). "Oye" is how Spanish says it; not on the bench yet |
| A4 | Deterministic regex rules per language | Predictable, testable, instant, offline; LLMs only as a later fallback |
| A5 | Spoken replies in Kotlin language packs, UI in Android resources | Replies follow the chosen voice language, not the device locale; a missing reply is a compile error |
| A6 | Own audio loop instead of Vosk's `SpeechService` | Two recognizers on one mic, muting while speaking, releasing the mic during calls |
| A7 | Launch the matched activity, not the package's default | Vendor packages hold several launcher entries (radio, BT, camera) |
| A8 | "Display over other apps" asked for | Android 10+ silently drops background activity starts otherwise |
| A9 | ARM ABIs only in release (arm64-v8a, armeabi-v7a) | Head units are ARM; saves ~20 MB. arm64 `libvosk.so` is 16 KB-page aligned (checked 2026-12-02) |
| A10 | One universal APK with every model (~140 MB with three) for now | Sideloaded; per-language APKs are on the roadmap |
| A11 | The command recognizer returns 3 guesses; the first one the rules understand wins | The small models often put the right words second ("modo" before "mudo"). Fallbacks see only the best guess, so a later online feature isn't fed a worse one |
| A12 | Rules accept the small model's measured mishearings ("abril" for "abre o", "suporte" for "spotify") | The model can't write words outside its vocabulary ("waze", "spotify") and its language model prefers "abril"/"abreu". Only what the listening bench or a recording showed goes in, each with a test |
| A13 | `AutoGain` before both recognizers: up to 18 dB, drops at once, rises ~4.5 dB/s, never clips | Head-unit mics are far and VOICE_RECOGNITION applies no gain; quiet audio loses words that the same audio raised keeps (listening bench). Not applied while we speak, so the reply doesn't hold it down |
| A14 | Diagnostic recordings off by default; last 20 commands, raw, in the app's own storage; turning off deletes them | They are the driver's voice. Raw (before gain) so the mic's real level shows; the 2.5 s before the command keeps the wake phrase |
| A15 | Volume changes are checked; if Android's music volume didn't move, the reply says so and the log records index, maximum, fixed-volume flag and mode | On the first unit "aumenta o volume" was understood and nothing happened, in silence. Units that own the volume in the MCU need their own control (discovery, M2) |
| A16 | "rádio 89.1" is its own command (`Command.Radio`, FM 87.5–108.0, one decimal), before "toca …" and "liga …" in the rules | "liga o rádio" was parsed as a call. Tuning needs the vendor radio app's interface: the QF radio takes a broadcast (A17); other radio apps open and the reply says it can't tune |
| A17 | Vendor interfaces in one adapter, `actions/QfHeadUnit`, looked up at run time with plain Android as the fallback: the MCU's volume through `mcu_service` (by reflection), radio tuning by the `ailit.set.radio.frequency` broadcast (sent at once and again 1.5 s after opening the radio), and the vendor's `PHONE_CALL_START` / `END` broadcasts as a call for `VoiceEngine` | The QF firmware locks Android's volume calls for apps and keeps the real volume in the MCU; its radio listens only while its screen exists; its Bluetooth calls run on an external module and leave Android's audio mode normal ([FINDINGS.md](FINDINGS.md)). Nothing here may break other units, so every call is optional |
| A18 | The screen follows Retrobrax Tabula through theme attributes, and looks are themes that fill them in | One place to change a colour; the same way as Retrobrax Viso, so a look moves between the apps ([DESIGN.md](DESIGN.md)) |
| A19 | The Toyota look lives in `src/debug`, not behind a setting | It can't go into a release; what isn't compiled in can't ship by mistake |
| A20 | "toca …" plays the unit's own library; another app only when named ("no Spotify"), and then only that one. On QF units Vox reads the vendor scanner's list, picks the song itself (`MusicMatcher`) and starts the vendor's player on the file; without that list it is a play-from-search, as before | The owner's music is local and the car has no internet. The vendor's player takes no play-from-search. Vox starts the player with the path as its data, which is what the player does with the vendor assistant's broadcast: nothing is lost when it isn't running, and odd file names survive ([FINDINGS.md](FINDINGS.md#music-player-and-library)). `CommandExecutor` suspends for this: reading a thousand songs is not for the main thread |
