# Roadmap

Living doc. Milestones in order; each links its GitHub issue.

---

## M1 — Basics, offline (built; not yet on the unit) ([#13])

"Hey Vox" / talk button / steering-wheel key; navigation (Waze, Maps, saved
places); play / pause / next / previous; "play X" from the unit's own music,
or on Spotify when named; volume up, down, mute, percent; open app by name;
spoken replies; pt-BR and en-US; start on boot. Done when the
[on-unit checklist](../operations/TESTING.md#on-the-head-unit) passes, then
release `0.1.0`.

## M2 — The unit's own features (needs discovery) ([#14])

- Calls through the vendor Bluetooth app ("liga pra mãe"), contacts matched
  with folding like apps. QF unit: calls run on an external module through
  `com.qf.bluetooth`, whose dial interface isn't traced yet.
- Radio: "rádio 89.1" parses and opens the radio app (2026-12-02) and tunes
  the QF radio by its broadcast (built from the firmware, to confirm on the
  unit). Next: next / previous station and seek (`/customize/radio/*`).
- Volume: the QF unit's MCU volume through `mcu_service` (built from the
  firmware, to confirm; does the knob continue from the new level?).
- Music: "toca X" plays from the unit's own library (built from the firmware,
  to confirm). Next: keep to the artist after the first song (the player goes
  on through its own list), the recognizer's other guesses when the first one
  isn't in the library, albums and genres, other apps by name (YouTube).
- Voice key caught directly (keycode / broadcast).
- Start on ignition (ACC on), not only on boot. On the QF unit the unit
  sleeps, `com.qf.action.ACC_ON` / `ACC_OFF` reach only receivers registered
  at run time, and the vendor's cleaner spares the chosen voice app: first
  see whether the service survives as that app. On Android 14+ a boot
  broadcast can't start the microphone service at all: start it through an
  activity (the overlay permission allows background activity starts).

## M3 — Better listening ([#15])

- Done 2026-12-02, after the first drive: "oi vox" (the grammar swallowed
  "ei"), three recognizer guesses, the model's mishearings in the pt rules,
  automatic gain, mic source / level meter / diagnostic recordings, and
  `scripts/listen-bench.py`. Next: confirm with the driver's recordings.
- Measure false wakes, "oi vox" included (`scripts/wake-bench.py` on
  recordings, [TESTING.md](../operations/TESTING.md#false-wakes)); tune
  (endpointing, requiring a final result, a confidence threshold).
- English app names the small models can't write (Waze, Spotify, WhatsApp):
  aliases cover what we've heard; a stronger offline recognizer for the
  command (Whisper-class, Vosk kept for the wake word) is the real fix, at the
  cost of size and latency on the unit.
- A trained "hey vox" detector behind `WakeWord` (licensing first:
  [TODO.md](../TODO.md) item 5, [#9]).
- Optional bigger models per language where the unit has the RAM.

## M4 — Distribution ([#16])

- Per-language APKs (one model each, ~45 MB) or downloadable models.
- Google Play: Android App Bundle with model asset packs; store listing in
  pt-BR and English.
- More languages; each is a pack
  ([ARCHITECTURE.md](../ARCHITECTURE.md#adding-a-language)). Latin American
  Spanish (es-419) done 2026-12-02; it needs its own on-unit run.

## M5 — Online and paid (optional) ([#17])

- A `CommandFallback` for what the rules don't understand (LLM), opt-in,
  behind a paid tier; the offline commands never depend on it.
- Licensing model decided first ([TODO.md](../TODO.md) items 3–4,
  [#7], [#8]).

[#7]: https://github.com/fogolin/retrobrax-vox/issues/7
[#8]: https://github.com/fogolin/retrobrax-vox/issues/8
[#9]: https://github.com/fogolin/retrobrax-vox/issues/9
[#13]: https://github.com/fogolin/retrobrax-vox/issues/13
[#14]: https://github.com/fogolin/retrobrax-vox/issues/14
[#15]: https://github.com/fogolin/retrobrax-vox/issues/15
[#16]: https://github.com/fogolin/retrobrax-vox/issues/16
[#17]: https://github.com/fogolin/retrobrax-vox/issues/17
