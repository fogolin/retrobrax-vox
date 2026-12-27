# The head unit

Living doc: getting ADB on the unit, the discovery survey, first run, and what
we've learned about the unit. Target: the owner's UIS7862S unit (QF001
firmware, sold as Owtosin / ROCO K706) in a Hilux SW4. It runs Android 10
although About says 14 ([below](#what-we-know-about-the-unit)).

---

## ADB

The owner's unit has **no developer options**: tapping Build number does
nothing, the Developer options screen doesn't exist (`ActivityNotFoundException`
from an activity launcher), Wireless debugging isn't listed, and none of the
47 factory settings is an ADB toggle (checked 2026-11-30).

It needs no menu: the firmware is a debug build whose `adbd` already listens
on Wi-Fi, **port 9876, as root, with no authorization prompt**. XDA's QF001
threads report it, and the unit's own build says so (`QF001.20261016.192119`,
read 2026-12-02): `service.adb.tcp.port=9876` ("qf patch, enable wireless adb
port"), `ro.secure=0`, `ro.adb.secure=0`, `ro.debuggable=1`,
`persist.sys.usb.config=adb`. Tried on 2026-12-03: the port refused until
factory code `77889912` (step 4), then it connected as root with no prompt
([FINDINGS.md](../FINDINGS.md#adb)).

1. Put the unit and the computer on the same Wi-Fi: your own phone hotspot.
2. The unit's IP: Settings → Wi-Fi → the connected network's details.
3. `adb connect <ip>:9876`; `adb devices` should then list it as `device`.
4. If the port doesn't answer, the factory settings password box has codes
   that turn ADB on (`77889912`, which also switches the USB port to device
   mode; `99887712` undoes it) or show developer options (`114477`). See
   [FINDINGS.md](../FINDINGS.md#factory-codes) first: some codes erase the
   unit or flash the MCU. On the owner's unit `77889912` was needed, and the
   unit restarts after it.
5. Device mode hides USB sticks and dongles. To get them back and keep ADB,
   write `host` to the USB mode file ([FINDINGS.md](../FINDINGS.md#usb-mode)).
   During wireless Android Auto the phone leaves its hotspot for the unit's
   own Wi-Fi, so ADB from a computer on the hotspot drops until it's over.

Root ADB without pairing means **anyone on the same Wi-Fi can take over the
unit**, and whatever it reaches (the MCU, the CAN box). Keep the unit on your
own hotspot, never on public or shared Wi-Fi.

From WSL2 (this machine): `adb connect` by IP works (outgoing connection);
mDNS discovery doesn't cross WSL's NAT, and USB needs `usbipd-win` or the
Windows `adb.exe`.

Other units: Developer options (Build number seven times, or the vendor's
factory settings; 8888 and 3368 are common passwords) → USB debugging. On
Android 11+, Wireless debugging → pair with a code (`adb pair <ip>:<port>`,
then `adb connect` to the port the screen shows,
[developer.android.com](https://developer.android.com/tools/adb#connect-to-a-device-over-wi-fi));
on Android 10, a "network ADB" toggle and `adb connect <ip>:5555`. Most
UIS7862 USB ports are host-only, so a cable rarely helps.

APKs also install from a USB stick (factory setting #28, install from
unknown sources, is on).

Don't flash a modified firmware: XDA reports these units' recovery mode
doesn't stay up, and unbricking takes the MCU's ST-Link pins.

Sources:
[QF001 firmware thread](https://xdaforums.com/t/firmware-qf001-roco-k706-head-units-with-uis-7862a-7862s-not-fyt-based.4541261/),
[general discussion](https://xdaforums.com/t/general-discussion-qf001-roco-k706-head-units-with-uis-7862s-not-fyt-based-read-first-post-first.4525675/),
[recovery access](https://xdaforums.com/t/recovery-access-jitu-qf001-roco-k706-hizpo-ossuret-s4-s8-uis-7862-headunits-no-fyt.4538107/).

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

With `--keys`, during the 15 s press the voice key, turn the volume knob both
ways, and press the radio / band key if there is one: the vendor's volume and
radio controls are the open questions after the first drives.

Record answers here, with the discovery date, as they come in.

## First run

1. Install the APK (release page or `adb install -r`).
2. Open **Retrobrax Vox**, allow the microphone (and notifications on
   Android 13).
3. Tap **Permitir abrir apps em segundo plano** and enable it. Without it,
   Android 10+ blocks opening Waze/Spotify when you use the wake word.
4. Choose the language, set home/work addresses, tap **Salvar e reiniciar**.
5. Steering wheel: in the unit's key-learning / steering settings, map the
   voice key to the app **"Vox: falar"**. It skips the wake word. On the QF
   unit the voice button opens the app chosen in **Configurações do
   Veículo → Voz → Software de voz padrão**; choose Retrobrax Vox there
   ([FINDINGS.md](../FINDINGS.md#voice-key-and-the-stock-assistant)).
6. Check a pt-BR text-to-speech voice is installed (Google TTS or another),
   or replies are silent (the app says so).
7. Keep it alive: some units kill background apps. On the QF unit the
   vendor's background cleaner force-stops every app except the chosen maps,
   DVR, OBD, TPMS and **voice** apps, so choosing Retrobrax Vox as
   **Software de voz padrão** (step 5) is also what keeps it running
   ([FINDINGS.md](../FINDINGS.md#app-slots-and-the-background-cleaner)).
   Elsewhere, add it to the vendor's auto-start / "keep alive" list if there
   is one.

## Microphone

If it only hears you when you shout, in the app's **Microfone** section:

1. Watch **Nível do microfone** (the mic's peak before the gain) in
   silence, then while you talk normally from the driver's seat: speech
   should lift the bar well above the silence. The gain shown is what
   `AutoGain` adds (up to +18 dB).
2. Try each source (**Reconhecimento de voz**, **Microfone**, **Chamada**),
   **Salvar e reiniciar** after each, and keep the one where speech stands
   out most from silence. "Chamada" may bring the unit's echo and noise
   cancelling; what each source does is up to the unit's audio HAL.
3. Keep **Aumentar microfone baixo** on unless the level sits near 0 dB.
4. Some units have a mic gain or mic selection (internal / external) in the
   factory settings; worth a look if the bar barely moves on every source.
   On the QF unit, factory code `20252222` opens the microphone settings
   ([FINDINGS.md](../FINDINGS.md#factory-codes)).

Record which source and levels worked under "What we know about the unit".

### Diagnostic recordings

Turn on **Salvar o áudio dos últimos 20 comandos**, save, and drive: say the
wake phrase and commands as you naturally would, including the ones that
fail. Then, with ADB:

```sh
pkg=com.retrobrax.vox.debug    # com.retrobrax.vox for a release build
adb pull /sdcard/Android/data/$pkg/files/captures discovery/captures
```

Each `vox-*.wav` (raw mic, 16 kHz) has a `vox-*.txt` with what was heard, the
command, the source and gain setting. Replay them on a PC
([TESTING.md](TESTING.md#listening-bench)):
`listen-bench.py --lang pt-BR discovery/captures/*.wav`. They are your voice:
they stay in `discovery/` (git-ignored); turn the setting off when done.

## Measuring recognizers

Which speech recognizer understands the driver best on this unit, and how long
each takes. **Vox Bench** (`bench/`) is an app of its own, never released: it
records the driver reading the phrases, then runs every recognizer over them,
one at a time in a process of its own, with Vox's gain before and Vox's rules
judging the answer. What the PC already showed:
[TESTING.md](TESTING.md#recognizers-compared).

At home, once (about 1.4 GB of models in `~/.cache/vox-bench`, outside the
repo, each checked by its sha256 in `scripts/bench-models.txt`):

```sh
scripts/bench.sh fetch
```

At the car, parked, with the laptop on the unit's Wi-Fi ("ADB" above):

```sh
scripts/bench.sh send <unit-ip>    # the app, the models, the synthetic clips; once
scripts/bench.sh open <unit-ip>    # closes Vox (it holds the microphone), opens Vox Bench
```

Sending took 16 minutes over a phone's hotspot (2026-12-26). Start
it parked: the first install opens Vox Bench for a moment. The rest leaves the
screen alone and can go on while someone drives. Run it again if the connection
drops: models already there are skipped. Then the laptop isn't needed until
`pull`: Vox Bench opens from the launcher too (stop Vox first).

1. **Pessoa 1** is whoever speaks; tap it for another person.
2. Engine off: **Gravar, motor desligado**. Read each phrase when it turns
   green; 20 phrases, about 2 minutes. **Do it twice**: a second reading is
   what a voice profile (ROADMAP M3) is tried on.
3. Engine and fan on: **Gravar, motor e ar ligados**, twice too.
4. **Medir**, and stay on that screen. The table fills in as each recognizer
   ends: phrases right, the wait after the phrase, memory, time to load.
   At most 4 minutes each. All of them took 10 minutes on an emulator with 40
   clips; expect 10 to 20 here with four readings (*assumed*). Once somebody has
   read, the synthetic clips are left out.
   For real conditions let Viso show and record meanwhile.
5. Back on the laptop:

```sh
scripts/bench.sh pull <unit-ip>    # results and recordings into recordings/ (git-ignored: it is a voice)
scripts/bench-report.py recordings/bench-<date> --phrases    # what each one wrote
scripts/bench.sh remove <unit-ip>  # when done: the app, 1.4 GB of models and the recordings
```

Open Vox again afterwards.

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

From the owner's notes on the unit (2026-11-30 and 2026-12-01) and its
firmware (2026-12-02, [FINDINGS.md](../FINDINGS.md)):

| Field | Value |
| --- | --- |
| SoC | Unisoc UIS7862S |
| Android | **10 (API 29)**, security patch 2020-06-05; About shows 14, the build says `ro.build.version.release=10`, `sdk=29` |
| Firmware | `QF001.20261016.192119` (Yihangda QF); the same build is on XDA |
| MCU | `QF05.V02.11.20250311.004121.05`: XDA's `QF05-11.3.2025-BU32107,TEF6686(NXP)-004121`, i.e. a ROHM BU32107 audio processor and an NXP TEF6686 tuner behind the MCU. Don't change it ([FINDINGS.md](../FINDINGS.md#firmware-updates)) |
| Screen | 1024×600, landscape, density 160 (1024×600 dp) |
| Developer options / ADB menus | Hidden; ADB on Wi-Fi port 9876 once factory code `77889912` has turned it on ([ADB](#adb)) |
| Install from unknown sources | On (factory setting #28) |
| Steering-wheel keys | CAN box setting `[Simple]-[Toyota]-[Fortuner]-[15-Newest]`; without a decoder box they are learned in factory setting #2 |

What it means for Vox:

- Android 10: start on boot works (the Android 14 limit doesn't apply), the
  microphone service runs without a type, and file managers holding the
  storage permission can read `Android/data/`.
- `persist.sys.qf.use_sleep_mode=true`: ignition off probably sleeps rather
  than shuts down, so the service may survive, if the background cleaner
  spares it (step 7 of First run). `com.qf.action.ACC_ON` / `ACC_OFF` mark
  ignition, for a receiver registered at run time only. Not yet observed.
- Bluetooth calls run on an external module and don't change Android's audio
  mode; Vox pauses the mic on the vendor's `PHONE_CALL_START` / `END`
  broadcasts instead ([FINDINGS.md](../FINDINGS.md#phone-calls)).
- The firmware locks Android's volume calls for apps and keeps the real
  volume in the MCU: that's why "aumenta o volume" moved nothing. Vox now
  moves the MCU's volume, and tunes the radio with the vendor's broadcast
  ([FINDINGS.md](../FINDINGS.md#volume)); both are to be confirmed on the
  unit.

Details from the firmware (ADB properties, the volume lock and the MCU
volume, radio tuning, cameras, the voice key, vendor broadcasts and apps,
firmware updates) are in [FINDINGS.md](../FINDINGS.md), written to be shared
with other projects for this unit.

Discovery answers go here, with their date.
