# History

How the project has changed, newest first. Add a line per notable change in
the same PR that makes it, under **Unreleased** until the owner bumps the
version ([operations/RELEASE.md](operations/RELEASE.md)); a release turns that
section into its version heading.

---

## Why this exists

Toppal Voice and similar head-unit assistants are paid, closed, need an
account and activation, and lean on the internet. Retrobrax Vox is an
open (GPL-3.0-or-later), offline-first alternative for Android head units:
"Hey Vox", navigation, music, volume and apps in Brazilian Portuguese and
English, with room for more languages and for optional online features later.

## Timeline

### Unreleased

- Project set up under the Retrobrax brand: package `com.retrobrax.vox`, app
  name "Retrobrax Vox", license GPL-3.0-or-later (the first commit's LICENSE
  was AGPL-3.0 by mistake). 2026-12-02.
- The claude.ai scaffold ("Copiloto") arrived with files misnamed and most of
  the app missing; rebuilt here around the parts that survived
  (`ActionExecutor`, the activities, the parser tests).
- Toolchain, the same versions as Retrobrax Viso: AGP 9.5.3 (built-in
  Kotlin), Kotlin 2.5.0, Kover 0.9.11, Gradle 9.9.4, compileSdk 37, with
  lifecycle 2.11.1 (2.9's lint checks don't load in AGP 9.5's lint), core-ktx
  1.20.0, appcompat 1.8.0 and coroutines 1.11.0. Branch-coverage floor
  80 → 82 %. 2026-12-26.
- Wake word "Hey Vox" on stock Vosk models (grammar mode); pt-BR uses
  "ei vox" / "hei vox" / "ok vox" because the pt model has no "hey".
- Language packs (`LanguagePack`: pt-BR, en-US) with rules, numbers, app
  aliases and spoken replies; parser slots keep accents for replies.
- Latin American Spanish (`es-419`): wake phrases "oye vox" / "hey vox" /
  "ok vox", every M1 command, Spanish UI (`values-es`); a Spanish device
  locale picks it by default. Model `vosk-model-small-es-0.42` (Apache-2.0)
  adds ~40 MB to the release APK. 2026-12-02; brought level on 2026-12-26
  (radio, camera names, "pon … en Spotify", the microphone and look settings).
  Not yet tried on the unit.
- Commands: navigation (Waze / Google Maps, saved home and work), media keys,
  Spotify search, volume (up, down, mute, percent), open app by name. Calls
  stubbed until head-unit discovery.
- HEAD_UNIT.md "First session in the car": the ADB commands in order
  (discovery before install, permissions granted over ADB, the app's log).
  2026-12-02.
- Fixes over the scaffold: `<queries>` for Android 11+ package visibility
  (including the TTS engine), launching the matched activity rather than the
  package default, telling the driver when background starts are blocked,
  "no music app" reply, foreground-service type only on Android 11+,
  overlay-permission screen fallback for stripped ROMs.
- `scripts/wake-bench.py`: counts wake triggers in recordings the way the app
  listens, today's policy (partial results) next to "final results only" with
  confidence, for M3's false-wake work. Recordings live in the git-ignored
  `recordings/`. 2026-12-02.
- Bits-style quality gates: draft-PR CI (`ci.yml`, `verify.yml`,
  `subjects.yml`), gitleaks, Android lint with warnings as errors, Kotlin
  warnings as errors, Kover coverage floors, script tests, commit-msg hook,
  Dependabot with a 3-day cooldown, SHA-pinned actions.
- Dependabot groups fixed: the toolchain group (now with the Gradle wrapper)
  and the Vosk group matched nothing, because the minor/patch group claimed
  every dependency. 2026-12-02.
- Release workflow: version bump on main → verify → signed APK with the
  pinned certificate → tag + GitHub Release with the APK and its sha256.
- GitHub issues for the roadmap milestones (M1–M5, #13–#17) and for each
  owner item in TODO.md (#5–#12, `owner-decision`); the docs link them.
  Labels `dependencies`, `security` and `owner-decision` created
  (Dependabot labels its PRs `dependencies`). 2026-12-02.
- First drive (2026-12-02): it barely woke to "ei vox" without shouting, and
  misheard commands ("abre o Google Maps" → "abriu", "abreu"; Waze and Spotify
  never understood). `scripts/listen-bench.py` (a Piper pt-BR voice through
  Vosk on a PC) showed why: the wake grammar swallows "ei" ("ei vox" woke 4 in
  15 times, "oi vox" and "ok vox" 15 in 15); the small pt model has no
  "waze"/"spotify" ("quase", "suporte") and writes "abre o" as "abril";
  quiet audio loses words that 18 dB of gain brings back. Fixes: "oi vox"
  added and shown first; the command recognizer's three best guesses tried in
  order; pt rules take the misheard verbs, "pra casa" without a verb, and
  aliases for the names the model can't write; automatic gain for quiet mics
  (`AutoGain`); settings for the mic source, a level meter, and opt-in
  diagnostic recordings of the last 20 commands (`CaptureStore`).
- Second round in the car (2026-12-02): "abre a câmera" found no app, "rádio
  89.1" wasn't a command, "aumenta o volume" was understood but nothing moved.
  Radio commands now parse in pt-BR and en-US ("rádio 89.1", "sintoniza a
  rádio noventa e quatro vírgula sete", "liga o rádio", which was taken as a
  call) and open the radio app; tuning waits for discovery. Volume changes are
  checked: when Android's music volume doesn't move, the reply says so and the
  log records what Android reports. An app not found logs the unit's launcher
  labels.
- The owner's unit and its firmware (2026-12-02): `QF001.20261016.192119`
  is Android 10 (API 29) although About says 14, hides developer options but
  runs a root `adbd` on Wi-Fi port 9876 with no prompt, blocks app volume
  changes behind `persist.sys.qf.adjust.volume` (flags `7419` skip it), and
  tunes the radio with the `ailit.set.radio.frequency` broadcast.
  `HEAD_UNIT.md` records it, read from the update package on a PC.
- Fixes from the firmware (2026-12-02): on QF units volume commands move
  the MCU's volume (0–32) through the firmware's `mcu_service`, falling back
  to Android's; "rádio 89.1" tunes the vendor radio with its
  `ailit.set.radio.frequency` broadcast and says "Sintonizando 89,1"; camera
  aliases for the unit's labels ("câmera de ré" → AUX, "câmera frontal" →
  Front Camera, "câmera 360" → 360 Panorama). `docs/FINDINGS.md` gathers
  what the unit and its firmware show, in English, to share with the manual
  project. All to be confirmed on the unit.
- With the manual project's additions to `FINDINGS.md` (factory codes,
  vehicle signals, the background cleaner, the external Bluetooth module,
  the CAN box): Bluetooth calls on the QF unit don't change Android's audio
  mode, so the mic now also pauses on the vendor's `PHONE_CALL_START` /
  `END` broadcasts; `HEAD_UNIT.md` says to choose Vox as the default voice
  app, which also spares it from the vendor's background cleaner.
- The unit checked over ADB (2026-12-03, the manual project's session at
  the car), in `FINDINGS.md`: ADB answered only after factory code
  `77889912`, and a USB mode file gives USB back with ADB kept; the supply
  voltage and the app in front are system properties; what happens at
  engine start (a 3 s ignition drop, the 360° app for 4 s); the wheel keys
  come through the MCU, and the CAN box sends nothing on the 2010 SW4;
  ZLINK holds the voice slot, and wireless Android Auto moves the phone
  onto the unit's own Wi-Fi; the launcher's white icon plate; where the
  boot logo lives.
- The screen in the brand's look (2026-12-26, [DESIGN.md](DESIGN.md)):
  Retrobrax Tabula's night colours, Saira, the rail with the three stripes, the
  Talk button, the display with the microphone's level as a wave, switches and
  chips instead of check boxes and radio buttons, and the Vox icon instead of
  the placeholder "V". Two columns on a head unit, one on a narrow screen. A
  second look, Toyota (the SW4 Companion's), for the owner's car, in debug
  builds only. Seen on an emulator shaped like the unit, not on the unit yet.
  Settings then moved to the rail's foot, as in SW4 Companion, at the owner's
  ask.
- "toca …" plays the unit's own music (2026-12-26): it only knew Spotify,
  which the owner doesn't use, and the vendor's player takes no search. On QF
  units Vox now reads the vendor's library, finds the song by title, artist or
  both, tolerating mishearing, starts the vendor's player on it and says which
  song it is. "toca … no Spotify" goes to Spotify alone, and says so when it
  isn't installed or is turned off (a disabled app used to count as
  installed). From the firmware; seen on an emulator with stand-ins for the
  vendor's apps, to be confirmed on the unit.
- Vox Bench (`bench/`, `scripts/bench.sh`, 2026-12-26): a separate app that
  records the driver and times speech recognizers on the unit, as Retrobrax
  Viso did for its models. Eleven recognizers compared on a PC first
  ([TESTING.md](operations/TESTING.md#recognizers-compared)); three go to the
  unit with Vosk.
