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
- Wake word "Hey Vox" on stock Vosk models (grammar mode); pt-BR uses
  "ei vox" / "hei vox" / "ok vox" because the pt model has no "hey".
- Language packs (`LanguagePack`: pt-BR, en-US) with rules, numbers, app
  aliases and spoken replies; parser slots keep accents for replies.
- Latin American Spanish (`es-419`): wake phrases "oye vox" / "hey vox" /
  "ok vox", every M1 command, Spanish UI (`values-es`); a Spanish device
  locale picks it by default. Model `vosk-model-small-es-0.42` (Apache-2.0)
  adds ~40 MB to the release APK. Not yet tried on the unit. 2026-12-02.
- Commands: navigation (Waze / Google Maps, saved home and work), media keys,
  Spotify search, volume (up, down, mute, percent), open app by name. Calls
  stubbed until head-unit discovery.
- Fixes over the scaffold: `<queries>` for Android 11+ package visibility
  (including the TTS engine), launching the matched activity rather than the
  package default, telling the driver when background starts are blocked,
  "no music app" reply, foreground-service type only on Android 11+,
  overlay-permission screen fallback for stripped ROMs.
- Bits-style quality gates: draft-PR CI (`ci.yml`, `verify.yml`,
  `subjects.yml`), gitleaks, Android lint with warnings as errors, Kotlin
  warnings as errors, Kover coverage floors, script tests, commit-msg hook,
  Dependabot with a 3-day cooldown, SHA-pinned actions.
- Release workflow: version bump on main → verify → signed APK with the
  pinned certificate → tag + GitHub Release with the APK and its sha256.
