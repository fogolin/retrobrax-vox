# Roadmap

Living doc. Milestones in order; each links its GitHub issue.

---

## M1 — Basics, offline (built; not yet on the unit) ([#13])

"Hey Vox" / talk button / steering-wheel key; navigation (Waze, Maps, saved
places); play / pause / next / previous; "play X" on Spotify; volume up, down,
mute, percent; open app by name; spoken replies; pt-BR and en-US; start on
boot. Done when the [on-unit checklist](../operations/TESTING.md#on-the-head-unit)
passes, then release `0.1.0`.

## M2 — The unit's own features (needs discovery) ([#14])

- Calls through the vendor Bluetooth app ("liga pra mãe"), contacts matched
  with folding like apps.
- Radio: FM presets, "rádio 89.1".
- Volume through the MCU if `STREAM_MUSIC` doesn't move it.
- Voice key caught directly (keycode / broadcast).
- Start on ignition (ACC on), not only on boot.

## M3 — Better listening ([#15])

- Measure false wakes; tune (endpointing, requiring a final result, a
  confidence threshold).
- A trained "hey vox" detector behind `WakeWord` (licensing first:
  [TODO.md](../TODO.md) item 5, [#9]).
- Optional bigger models per language where the unit has the RAM.

## M4 — Distribution ([#16])

- Per-language APKs (one model each, ~45 MB) or downloadable models.
- Google Play: Android App Bundle with model asset packs; store listing in
  pt-BR and English.
- More languages (Spanish is the obvious next for Latin America); each is a
  pack ([ARCHITECTURE.md](../ARCHITECTURE.md#adding-a-language)).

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
