# Security and privacy

Living doc: what the app handles, why it asks for each permission, and how the
build is protected.

---

## Data

- **Audio never leaves the unit.** Speech is recognized on the device by
  Vosk; nothing is recorded to storage unless the driver turns on
  diagnostic recordings (below). The app has no INTERNET permission today: a
  network feature added later must add it on purpose and be recorded here.
- **Diagnostic recordings** (setting, off by default): the audio of the last
  20 commands, with the 2.5 s before each (the wake phrase), as WAV files plus
  a text file of what was heard and the mic settings, in the app's own
  external storage (`Android/data/<package>/files/captures/`: ADB can read
  it, and on firmwares that leave ADB open on Wi-Fi, like QF001's, so can
  anyone on the same network; on Android 11+ other apps can't, on Android 10 apps holding the storage
  permission can; uninstalling removes it). Turning the
  setting off and saving deletes them. Pulled copies go to the git-ignored
  `discovery/`.
- **Stored:** settings in app-private SharedPreferences (language, home and
  work addresses, toggles). Backups are off (`allowBackup="false"`,
  `fullBackupContent="false"`, `dataExtractionRules` excluding everything for
  cloud backup and device transfer).
- **Logs:** the recognized text and the parsed command are logged at INFO
  (`VoiceService`) for diagnosis over ADB. They can contain a destination or
  a contact name; logcat is readable only by ADB or system apps.
- **Discovery output** (`scripts/adb-discovery.sh`) masks MAC addresses,
  serial numbers, long numbers and Wi-Fi names, and goes to the git-ignored
  `discovery/`. Read it before sharing.
- **Vox Bench** (`bench/`, a tool, never released) keeps the driver's readings
  in its own folder on the unit until it is uninstalled; `scripts/bench.sh pull`
  copies them to `recordings/`.
- **Recordings** for `scripts/wake-bench.py` hold voices and conversations;
  they go in the git-ignored `recordings/` and stay on the machine that made
  them.

## Permissions

| Permission | Why |
| --- | --- |
| `RECORD_AUDIO` | Wake word and commands |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE` | Listen while other apps are in front |
| `POST_NOTIFICATIONS` | The service's ongoing notification (Android 13+) |
| `RECEIVE_BOOT_COMPLETED` | Start with the unit (setting) |
| `SYSTEM_ALERT_WINDOW` | Granted by the user; lets Android 10+ open Waze / Spotify from the background. No overlay is ever drawn |

`<queries>` names only what `ActionExecutor` and `Speaker` look for: Waze,
Google Maps, Spotify, the QF radio app, the QF music player and its library, launcher activities (open app by name), `geo:` viewers,
play-from-search, and TTS engines. No `QUERY_ALL_PACKAGES`.

On QF units the app also calls the firmware's MCU service (`mcu_service`,
volume only: read, set, mute) and sends the radio app a package-targeted
tune broadcast; no permission is involved ([../FINDINGS.md](../FINDINGS.md)).
For "toca …" it reads the vendor's music library (titles, artists, file
paths), which the firmware leaves open to every app. The list is dropped after
each command: not stored, not sent.

While it runs, `VoiceService` also registers a receiver for the vendor's
call broadcasts (`com.qf.action.PHONE_CALL_START` / `END`). Any app can send
them; the most one can do is pause or resume listening.

Exported components: `MainActivity` and `ListenNowActivity` (launcher /
voice-command entries; they start listening, nothing else), `BootReceiver`
(acts only on boot and package-replaced broadcasts). `VoiceService` is not
exported.

## Supply chain

- Gradle distribution pinned by sha256; `gradle-wrapper.jar` matches Gradle's
  published checksum, and `setup-gradle` validates it in CI.
- Plugins and libraries at exact versions; Dependabot proposes updates after
  a 3-day cooldown; nothing new runs in CI until the owner starts it.
- GitHub Actions pinned by commit SHA; gitleaks pinned by version and sha256,
  scanning the whole history on every PR and release.
- Speech models downloaded by sha256 (`scripts/models.txt`), never committed.
- Release APKs are signed with one key whose certificate fingerprint the
  release workflow checks; each release publishes the APK's sha256.
- The job holding the signing key has read-only repository access and writes
  no Gradle cache; only `publish` can write (the tag and the Release).
