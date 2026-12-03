# The head unit

Living doc: getting ADB on the unit, the discovery survey, first run, and what
we've learned about the unit. Target: UIS7862 unit (Owtosin QF001 / ROCO
K706) in a Hilux SW4, Android 10–13.

---

## ADB

Most UIS7862 units' USB ports only work as a host (like a charger), so they
don't offer ADB over the cable. The usual route:

1. Turn on USB debugging in the unit's factory settings or developer options.
   The factory-settings password varies by vendor; 8888 and 3368 are common.
2. Put the unit and your computer on the same Wi-Fi.
3. `adb connect <unit-ip>:5555` (some units need `adb tcpip 5555` once from a
   USB connection, or a "network ADB" toggle).

## Discovery

```sh
scripts/adb-discovery.sh --keys      # press the steering-wheel voice key while it records
```

Read-only. Writes `discovery/<model>-<timestamp>.txt` (git-ignored, identifiers
masked). It answers the open questions:

| Question | Where in the output | Unblocks |
| --- | --- | --- |
| Which vendor app owns Bluetooth calls, and what it accepts (intents, broadcasts) | Vendor packages, exported components, DIAL/CALL handlers | `CallHandler` |
| The radio app and its controls | Vendor packages, exported components | Radio commands |
| `STREAM_MUSIC` or the MCU's own volume | Audio section; then try "volume cinquenta" | Volume |
| The voice key's keycode or broadcast | Raw input events (`--keys`), logcat | Catching the key without key mapping |
| Is the mic free during a Bluetooth call | Audio inputs / recording activity, during a call | Call behaviour |
| The ignition (ACC on) broadcast | Boot / ignition broadcasts | Starting after sleep, not only on boot |
| Who answers VOICE_COMMAND / ASSIST today | That section | Whether the stock voice key reaches us |

Record answers here, with the discovery date, as they come in.

## First run

1. Install the APK (release page or `adb install -r`).
2. Open **Retrobrax Vox**, allow the microphone (and notifications on
   Android 13).
3. Tap **Permitir abrir apps em segundo plano** and enable it. Without it,
   Android 10+ blocks opening Waze/Spotify when you use the wake word.
4. Choose the language, set home/work addresses, tap **Salvar e reiniciar**.
5. Steering wheel: in the unit's key-learning / steering settings, map the
   voice key to the app **"Vox: falar"**. It skips the wake word.
6. Check a pt-BR text-to-speech voice is installed (Google TTS or another),
   or replies are silent (the app says so).
7. Add the app to the unit's auto-start / "keep alive" list if the vendor
   launcher has one; some units kill background services on sleep.

## First session in the car

The commands for the first visit, in order. Bring the laptop with the repo and
`adb`, and a Wi-Fi the unit and laptop share (a phone hotspot works).

Build the APK beforehand, on `main`:

```sh
scripts/fetch-models.sh && ./gradlew clean assembleDebug
# app/build/outputs/apk/debug/app-debug.apk: ~115 MB with pt-BR and en-US,
# ~155 MB with es-419 too (every model in scripts/models.txt goes in).
# "clean": debug builds patch the APK in place and keep the space of removed files.
```

Then, at the unit:

```sh
# 1. Connect (see "ADB" above).
adb connect <unit-ip>:5555
adb devices                     # the unit listed as "device"

# 2. Discovery before installing: the app registers VOICE_COMMAND, so this is
#    the only chance to see which app answers the voice key on a stock unit.
scripts/adb-discovery.sh --keys # press the steering-wheel voice key during the 15 s

# 3. Install, and grant from here what "First run" grants by hand.
pkg=com.retrobrax.vox.debug     # the debug build; com.retrobrax.vox for a release
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant $pkg android.permission.RECORD_AUDIO
adb shell pm grant $pkg android.permission.POST_NOTIFICATIONS   # Android 13; an error before it is fine
adb shell appops set $pkg SYSTEM_ALERT_WINDOW allow             # "apps em segundo plano", even with no screen for it
adb shell am start -n $pkg/com.retrobrax.vox.ui.MainActivity

# 4. In a second terminal, keep the app's log open while testing.
adb logcat -s VoiceService VoiceEngine ModelStore Speaker ActionExecutor BootReceiver MainActivity AndroidRuntime:E
```

5. In the app: language, home and work, **Salvar e reiniciar** ("First run"
   steps 4–7 still apply: steering-wheel mapping, TTS voice, auto-start).
6. Go through the checklist in
   [TESTING.md](TESTING.md#on-the-head-unit), noting each result.
7. Before leaving, keep the log with the discovery output. It holds what was
   said (destinations, names), so it stays in the git-ignored `discovery/`:

   ```sh
   adb logcat -d -s VoiceService VoiceEngine ModelStore Speaker ActionExecutor BootReceiver MainActivity AndroidRuntime:E > discovery/first-session-logcat.txt
   ```

Afterwards: answers go in "What we know about the unit" below, checklist
results in the first-run issue
([#10](https://github.com/fogolin/retrobrax-vox/issues/10)), and the
discovery file is shared only after reading it. To remove the app:
`adb uninstall com.retrobrax.vox.debug`.

## What we know about the unit

Nothing measured yet: fill in from the first discovery run.
