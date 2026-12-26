# Findings: the QF001 head unit

What the owner's head unit and its firmware show about building apps for it:
ADB, the real Android version, volume, radio, cameras, the voice key and the
vendor's own broadcasts. Written to be copied as-is into other projects for
the same unit, so it only links to public sources and to paths inside the
firmware.

- **Unit:** Unisoc UIS7862S head unit with QF firmware, in a 2010 Hilux SW4.
  QF is the firmware vendor (`persist.sys.qf.sitong.id=QF786210_qianfeng`;
  the unit's notes say "Yihangda QF"). XDA groups these units as Jitu
  QF001 / ROCO K706; they are not FYT-based.
- **Firmware read:** the official full update package for the build the
  unit runs, `QF001.20261016.192119`, on 2026-12-02. Owner's observations on
  the unit: 2026-11-30 and 2026-12-01.
- **Checked on the unit over ADB:** 2026-12-03, at the car, first with the
  ignition on and then with the engine running (the manual project's
  session). Those results are marked *unit, 2026-12-03*.
- **Status:** everything marked *firmware* was read from the package and not
  yet tried on the unit. Check items below against the unit over ADB
  ([To confirm on the unit](#to-confirm-on-the-unit)) and record the results
  here with the date.

---

## Identity

| Item | Value | Source |
| --- | --- | --- |
| Android | **10 (API 29)**, security patch 2020-06-05 | firmware: `ro.build.version.release=10`, `ro.build.version.sdk=29`; unit, 2026-12-03 |
| What About shows | Android 14 | owner. Not the real version: the vendor overrides the display |
| Build | `QF001.20261016.192119`, built 2026-10-16 | firmware: `ro.build.display.id` |
| Fingerprint | `ROCO/K706/K706:10/QP1A.190711.020/55446:user/release-keys` | firmware: update metadata |
| Platform | `ro.board.platform=ums512` (UIS7862), `ro.qf.platform=7862`, `ro.qf.ota.channel=jituzj02`, `persist.sys.qf.product.name=jitu2` | firmware |
| Build type | `user`, but `ro.debuggable=1`, `ro.secure=0` (a debug build) | firmware: `/system/etc/prop.default` |
| Screen | 1024×600 landscape, density 160 (mdpi): 1024×600 dp | owner; firmware: `ro.sf.lcd_density=160`, `persist.sys.qf.lcd_density=160`; unit, 2026-12-03 (`wm size`, `wm density`) |
| Top bar | Android's own status bar (a `STATUS_BAR` window, 65 px) holding the clock, voltage, volume, home and back. No navigation bar; the bezel has home and back too | unit, 2026-12-03 |
| SELinux | **Permissive** | unit, 2026-12-03 (`getenforce`) |
| GPU | OpenGL ES 3.2 | firmware: `ro.opengles.version=196610` |
| WebView | **Chrome 88** (`com.google.android.webview` 88.0.4324.181, 2021) in the firmware. Chrome and Trichrome are preinstalled too. On the owner's unit Play had updated it to **157.0.8103.50** | firmware: `/product/app/WebViewGoogle/`; unit, 2026-12-03 |
| Bluetooth | An **external module** carries calls and music: `persist.sys.is.ext.bt=true`, `persist.sys.btmodel.choose=sd8761` ([Bluetooth](#bluetooth)) | firmware |
| MCU | `QF05.V02.11.20250311.004121.05` | owner |
| MCU variant | `QF05-11.3.2025-BU32107,TEF6686(NXP)-004121`: ROHM BU32107 audio processor, NXP TEF6686 tuner | owner's MCU version matched to the XDA firmware list |
| Sleep | `persist.sys.qf.use_sleep_mode=true`: ignition off probably sleeps instead of shutting down | firmware |
| Sensors | GPS (on; no fix inside a garage), a magnetometer but no accelerometer, a temperature sensor of its own, and a SIM modem | unit, 2026-12-03 |

**For apps:** target API 29 at most as `minSdk`. An APK with `minSdk` 34
does not install. Android 10 behaviour applies:

- no Wireless debugging;
- a foreground service has no type before API 30;
- the Android 14 limit on starting a microphone service from `BOOT_COMPLETED` does not apply;
- file managers that hold the storage permission can read `Android/data/`;
- Bluetooth uses the old permissions: `BLUETOOTH`, `BLUETOOTH_ADMIN`, and
  `ACCESS_FINE_LOCATION` to scan (`BLUETOOTH_CONNECT` / `BLUETOOTH_SCAN` are
  API 31);
- no `LocaleManager` (API 33), `WindowManager.currentWindowMetrics` (API 30)
  or `Context.RECEIVER_EXPORTED` (API 33);
- web pages in a WebView get Chrome 88: no top-level `await` (89), no `:has()`
  (105). three.js needs WebGL2, which the GPU supports. Play updates the
  WebView where the unit is signed in (157 on the owner's unit);
- the top bar hides like any status bar: `WindowInsetsControllerCompat`
  `hide(systemBars())` with `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE` gives a full
  1024×600 screen, a swipe down shows the bar for a moment, and the bezel
  keys still go home and back (unit, 2026-12-03);
- an app can tell it runs on the unit by `com.qf.framework` being installed
  (declare it under `<queries>`).

## ADB

Developer options are hidden: tapping Build number does nothing, and their
screen doesn't exist (`ActivityNotFoundException`). Wireless debugging is not
listed, and none of the 47 factory settings is an ADB toggle (owner,
2026-11-30). ADB runs anyway:

| Property (firmware) | Value | Meaning |
| --- | --- | --- |
| `service.adb.tcp.port` | `9876` | `adbd` listens on Wi-Fi, port 9876. `/system/build.prop`, commented "qf patch, enable wireless adb port" |
| `persist.sys.usb.config` | `adb` | `adbd` starts at boot (`/init.usb.rc`: `on boot && property:persist.sys.usb.config=*`) |
| `ro.adb.secure` | `0` | No authorization prompt: any computer is accepted |
| `ro.secure`, `ro.debuggable` | `0`, `1` | `adbd` runs as root |

```sh
adb connect <unit-ip>:9876      # IP: Settings → Wi-Fi → the connected network
adb devices                     # lists it as "device"
```

**On the owner's unit the properties weren't enough** (unit, 2026-12-03):

| Step | What happened |
| --- | --- |
| `adb connect <unit-ip>:9876`, then `:5555` | Refused on both. Other open ports (1555, 3152, 7722, 22342, 29665, 34509, 39987, 49161, 57677) are not ADB |
| Factory code `114477` | Toast "关闭开发者选项" (developer options off): they were on already. Typed again: "打开开发者选项" (on) |
| Factory code `77889912` | Toast "切换USB为device模式" (USB to device mode), and the unit restarted |
| `adb connect <unit-ip>:9876` | Connected: model `K706`, `uid=0(root)`, no authorization prompt |

So `adbd` only came up once `77889912` had set `adb_enabled=1`. That code
also cuts the unit's USB devices; [USB mode](#usb-mode) restores them with
ADB kept on.

XDA reports the same for QF001 firmwares, and names an engineer-menu code,
`4455`, in the factory settings password box
([firmware thread](https://xdaforums.com/t/firmware-qf001-roco-k706-head-units-with-uis-7862a-7862s-not-fyt-based.4541261/)).
From WSL2, `adb connect` by IP works, but mDNS discovery doesn't.

If port 9876 doesn't answer, the factory settings password box has codes
for it (*firmware*, [Factory codes](#factory-codes)):
- `77889912` switches the USB port to device mode, turns on developer
  options and sets `adb_enabled=1`. `99887712` switches it back.
- `114477` shows or hides developer options
  (`persist.sys.qf.development`).

**Risk:** this is root with no prompt, so anyone on the same Wi-Fi can take
over the unit, and with it the MCU and the CAN box. Keep the unit on the
owner's own hotspot, never on public or shared Wi-Fi.

## Factory codes

The vendor settings' factory password box
(`com.qf.carsettings`, `fragment.FactorySetFragment.onClick`, which calls
`manager.FactoryPasswordManager`) takes these codes (*firmware*). Several
change system settings, and some erase the unit or flash the MCU. Note the
current state before trying one, and **never type the ones marked danger**.

| Code | Does |
| --- | --- |
| `8888`, or the value of `persist.sys.factory_password` | Factory settings (the 47 items) |
| `2687016` | Factory settings, another level (`onFactorySetting(2)`) |
| `4455` | Engineer mode |
| `114477` | Show / hide developer options |
| `77889912` / `99887712` | USB device mode with developer options and ADB on / back to host mode with them off ([USB mode](#usb-mode)) |
| `789789` | The CAN app's raw data trace screen ([CAN box](#can-box)) |
| `51111` / `15555` | Bluetooth: Android's own only / the external `sd8761` module ([Bluetooth](#bluetooth)) |
| `20231006` / `20231007` | "Double Bluetooth" (module and Android's own) on / off |
| `20231011` / `20231012` | Double Bluetooth plus A2DP routing on / off |
| `20252222` | Microphone settings (`MicSetActivity`) |
| `20250723` / `20250724` | `persist.sys.config.fixusb` true / false |
| `556613` | Screen rotation |
| `00260601` | Rotate display only |
| `00260710` | Android's app list (`MANAGE_APPLICATIONS_SETTINGS`) |
| `00260711` | App details of the current launcher |
| `00251105` / `10251105` | `persist.sys.qf.hw.overlay` false / true |
| `37111111` | Toggle ADAS (`persist.sys.enableADAS`) |
| `15935700` | Sleep mode setting |
| `00009999`, `99990000` | Minimum brightness |
| `77778888` | Airplane mode |
| `1122` / `2211` | Vendor logging on / off |
| `332211`, `336699`, `112233` | CPU temperature, touch panel version, SIM state |
| `11223344` | A "password" dialog, probably to change the factory password |
| **danger** `225588`, `22558800`, `22558899` | Factory reset |
| **danger** `45645600` | MCU online upgrade |
| **danger** `774411` | MCU upgrade limit |

Others in the code, untraced: `5544` (SGPS), `6655` (test), `456456`
(validation tools), `777888` / `01011010` / `20241028` / `20241029` (TXZ),
`12457800` / `87542100` (MPU mode), `20247777` / `77772024`, `20250707`,
`20250911`, `20251111` (iperf), `12212332` (pointer location), `14444` /
`41111` (Bluetooth PCM debug), `996633` (export touch config).

### USB mode

`77889912` and `99887712` go through `FactoryPasswordManager.onDevice`
(*firmware*): `77889912` turns on developer options, `adb_enabled`,
`persist.sys.qf.usb.debug` and USB **device** mode; `99887712` turns all of
them off and puts the port back in **host** mode.

In device mode the unit sees no USB device: `/sys/bus/usb/devices` lists only
the root hub, so a USB stick (the 360° camera's recordings, logo files, APKs)
and USB dongles such as a TPMS receiver vanish (unit, 2026-12-03).

The mode is one file, from `android.qf.os.QFNodePath.getUsbModePath`
(`framework.jar`). Writing `host` to it as root brings USB back and leaves
ADB on, since ADB runs over Wi-Fi (unit, 2026-12-03):

```sh
adb shell cat /sys/devices/platform/soc/soc:aon/5fff0000.usb/musb_mode   # device | host
adb shell 'echo host > /sys/devices/platform/soc/soc:aon/5fff0000.usb/musb_mode'
```

Not traced: whether `persist.sys.qf.usb.debug=true` puts the port back in
device mode after a full reboot. If a stick disappears again, write `host`
again, or type `99887712` (which also turns ADB off).

## Volume

Volume has three layers:

1. **The MCU's master volume, 0–32.** The knob, the steering-wheel keys and
   the vendor's volume bar move it (`com.qf.framework`, class
   `volume.MiscService`, which stops at 32). The audio processor (BU32107)
   applies it.
2. **Android's stream volumes** (`STREAM_MUSIC` and the others). These are
   mix levels inside Android, below the MCU. The system's `AudioService`
   does not pass them on to the MCU. Its only MCU calls:
   - it reads the MCU volume for sound effects;
   - it asks the MCU for a beep;
   - it mutes the MCU from audio-focus handling (`MediaFocusControl`).
3. **The vendor locks Android's volume calls for apps.** The vendor's
   `android.media.AudioManager` (`/system/framework/framework.jar`) checks a
   static `allow_adjust_volume`. That value is read from
   `persist.sys.qf.adjust.volume` and defaults to false. While it is false, these
   calls log "… is disabled" and return without doing anything:
   - `adjustStreamVolume`
   - `adjustSuggestedStreamVolume`
   - `adjustVolume`
   - `setStreamVolume`
   - `setStreamMute`
   - `setMasterMute`

   Exceptions:
   - `setStreamVolume` with `flags` exactly `7419` skips the check.
   - Navigation apps on a vendor list pass (`android.qf.os.QFAudioUtils.isNaviAndAllowAdjustVolume`).
   - The vendor-only `AudioManager.adjustStreamVolume_QF`, `setStreamVolume_QF` and `setStreamMute_QF` have no check.

**Moving the real volume from an app.**
`context.getSystemService("mcu_service")` returns an
`android.qf.mcu.McuManager` (registered in `SystemServiceRegistry`). Its
public methods are:

| Method | Signature | Use |
| --- | --- | --- |
| `RPC_GetVolume` | `()B` | Current level, 0–32 |
| `RPC_SetVolume` | `(B)V` | Set the level |
| `RPC_GetVolumeMute` | `()Z` | Muted? |
| `RPC_SetVolumeMute` | `(Z)V` | Mute or unmute |

- **Access:** the class is not in the public SDK, so call it by
  reflection. Its methods carry no hidden-API restriction flag in the dex,
  and the service (`com.qf.framework.mcu.McuManagerService`, running as
  `android.uid.system`) only logs the caller's PID; it checks no permission.
- **Broadcast:** a set sends `com.qf.action.VOLUME_CHANGED` with the extra
  `EXTRA_VOLUME_VALUE` (int).
- **Retrobrax Vox** does this (`actions/QfHeadUnit.kt` in its repository),
  and falls back to Android's volume on other units.

**Caveats (firmware, to confirm):**
- `MiscService` keeps its own level (`miVolume`) and doesn't read it back
  from `VOLUME_CHANGED`. After an app sets the MCU volume, the next knob step
  may start from the old level.
- Don't use the receiver `com.qf.framework.ext.uart.test.inc` / `dec` /
  `mute` / `unmute` (in `McuManagerService$ExtBroadcastReceiver`, no
  permission). It is a UART test hook: it steps ±2 from its own counter,
  which only it updates, and caps at 30.

### The rest of the MCU service

`android.qf.mcu.IMcuManager` (framework.jar) has more than volume
(*firmware*):
- **Read:** `RPC_GetAmpSwitch`, `RPC_GetChannel`, `RPC_GetEQData`,
  `RPC_GetGisVoiceState` and `RPC_GetMcuVer`.
- **Listen:** `RPC_RequestMcuInfoChangedListener(IMcuListener, String)` and
  `RPC_RemoveMcuInfoChangedListener`. The listener gets raw MCU frames in
  `onMcuInfoChanged(byte[])`.
- **Write:** `RPC_SetChannel`, `RPC_SetEQData`, `RPC_SetAmpSwitch`,
  `RPC_SetVolumeMuteEx`, `RPC_SetGisVoice`, `RPC_SendHeadLightState`,
  `RPC_KeyCommand`, `RPC_SendMcuCmdData`, `RPC_SendMCUData`,
  `RPC_SendMcuMsgData`, `RPC_SendCANInfo`, `RPC_UpdateMCU` and
  `RPC_UsbUpgrade`.

The raw senders and `RPC_UpdateMCU` / `RPC_UsbUpgrade` reach the MCU
directly. Leave them alone.

The vendor's client library (`com.qf.clientsdk`, bundled in its apps) wraps
this. Its `QFVehicleManager` has `getHandBrakeState()` and
`getHeadLightState()` ([Vehicle signals](#vehicle-signals)).

## Radio

| Item | Value |
| --- | --- |
| App | `com.android.fmradio.ext`, label "Radio" / "Rádio", activity `com.android.fmradio.FmMainActivity` |
| Tuner | NXP TEF6686, behind the MCU |
| Tune | Broadcast `ailit.set.radio.frequency`, extras `band` (String, `"fm"`; anything else selects AM) and `freq` (float). For FM, MHz, e.g. `89.1`: the app multiplies it by 100 and checks it against the region's band (`FmUtils.isValidStation`) |
| Other actions | `/customize/radio/next`, `/customize/radio/pre`, `/customize/radio/seek_up`, `/customize/radio/seek_down`, `/customize/radio/band`, `/customize/radio/close`, and `/customize/radio/station` with String extra `com.qf.radio.update_action_key` |
| When it listens | `FmMainActivity` registers the receiver in `onCreate` with no permission, and unregisters in `onDestroy`. Open the app first; a broadcast sent before that is lost |

```sh
adb shell am broadcast -a ailit.set.radio.frequency --es band fm --ef freq 89.1
```

The app also receives `com.qf.action.update_radio_area`,
`com.qf.action.radioTA.exit` and `com.qf.action.ACC_OFF`. It drives the
tuner through `TunerManagerForExt`.

## Music player and library

Read in `QF_MusicPlayer.apk` (V1.00-202205051530, 2026-12-26) and by the
android-auto project (`docs/diagnostics/functionality.md`, "Music player" and
"The stock assistant and local music"). Not tried on the unit.

- **The library** is the vendor scanner's (`carnetos.usbmedia`), a content
  provider with no permission: `content://carnetos.usbservice.provider/AUDIO`.
  Columns: `title`, `artist`, `album`, `genre`, `name`, `filePath`,
  `folderPath`, `duration`, `deleteFlag` and more. The player reads it with
  `deleteFlag = 0`. An unknown artist is empty, null or `<unknown>`. It covers
  the internal memory and the USB sticks.
- **Playing a file.** The player's screen
  (`com.qf.musicplayer/.ui.MainActivity`, single task) takes the file from its
  intent's data (`Uri.getPath()`) and plays it when it resumes. The stock
  assistant broadcasts `com.qf.musicplayer.action.UPDATE_ACTION` with the
  string `path` instead. All the receiver does with it is start that same
  screen with `Uri.parse(path)`, so it needs the player already running, and
  cuts a path at `#` or `?`. Vox starts the screen itself, with the path
  escaped.
- **What comes next.** The player looks the file up in the list it has loaded
  and carries on from there, so "next" is the next one in that list, not the
  same artist's. A file that is gone makes it skip ahead, if it can. The same
  file already playing goes on; paused, it resumes.
- **Play-from-search** (`MEDIA_PLAY_FROM_SEARCH`) it doesn't take. Its media
  session takes media keys only.

## Cameras

| Launcher label | Package / activity | What |
| --- | --- | --- |
| AUX | `com.qf.backcar` / `.MainActivity` | The reverse-camera app's video-input screen |
| Front Camera | `com.qf.backcar` / `.FrontVdoActivity` | Front camera |
| 360 Panorama | `com.st.carkit360camera` / `.MainActivity` | 360° bird's-eye system ("BirdviewHD_ZR") |

None of these labels has a Portuguese translation. The vendor signals
reversing with `com.qf.action.BACKCAR_START` / `BACKCAR_STOP`.

Opening them from an app (*firmware*):
- **360°:**
  - The vendor's quick settings start `com.st.carkit360camera/.MainActivity`
    with an explicit component. Versions: BirdviewHD 2.7-20260630,
    `com.qf.backcar` V1.0-2026.10.10.
  - `persist.sys.360_camera_func` picks between that app and another 360
    system, `com.qf.avm` (`com.qf.ivicar.modules.main.view.MainActivity`),
    which isn't installed here.
  - The CAN app opens the 360 view by broadcasting `com.qf.action.360.ON`;
    `com.qf.backcar`'s `Camera2Service` handles it (`360.OFF` closes).
- **Right camera:** `com.qf.action.USER_BACK_CAM` with int extra `data`
  (1 open, 0 close), or `com.qf.action.RIGHT_CAMERA_OPEN` / `_CLOSE`. The CAN
  app picks one of the two depending on a mode.
- **Reverse state:** the system property `sys.qf.backcar_state`. Reverse
  also sends key codes 289 (in) and 328 (out) (unit, 2026-12-03).
- **At engine start** the unit opens the 360° app by itself for about 4 s,
  then goes back to the app that was in front (unit, 2026-12-03).

## Voice key and the stock assistant

- The vendor settings (`com.qf.carsettings`, "Configurações do Veículo") have
  a **Voz** section with **Software de voz padrão** (default voice app) and
  **Botão de voz** (voice button).
- The list is built from the launcher apps, leaving out `com.qf.*` and the
  launcher (`com.qf.commonfunc`, `Tools.getAllVoiceApps`). Whether the voice button
  then opens the app's main screen or a chosen activity is not yet traced.
  Being the chosen voice app also spares an app from the background cleaner
  ([App slots](#app-slots-and-the-background-cleaner)).
- The stock TXZ assistant is off in this build
  (`persist.sys.qf.txz.ace.enable=false`); only its debug tool
  (`com.txznet.debugtool`) is installed.
- Voice-focus broadcasts exist, `com.qf.action.SPEECH_REQUEST_FOCUS` and
  `SPEECH_ABANDON_FOCUS`, handled in `com.qf.framework` and
  `com.qf.backcar`. Their extras and effect are not traced.

## App slots and the background cleaner

The vendor settings let the owner pick one app per role. Each choice is a
system property (*firmware*, `com.qf.carsettings`):

| Role | Property | Opened by |
| --- | --- | --- |
| Maps | `persist.sys.maps` | untraced (launcher) |
| DVR | `persist.sys.dvr.app` | untraced (launcher) |
| OBD | `persist.sys.obd.app` | `activity.ObdStartupActivity` (launcher's OBD shortcut) |
| TPMS | `persist.sys.tpms.app` | untraced (launcher) |
| Voice | `persist.sys.voice.app` | The voice key, probably ([Voice key](#voice-key-and-the-stock-assistant)) |
| Custom | `persist.sys.custom.app` + `.class` | `activity.CustomAppStartupActivity` |

- **Who's listed.** The pickers (`utils.Tools.getAllObdApps` and its
  siblings) list every **user-installed** app that has a launcher activity,
  plus a few known system packages per role. So a sideloaded app shows up.
  Known defaults:
  - voice: `com.google.android.apps.googleassistant`, `com.zjinnova.zlink`
    and others;
  - OBD: `org.prowl.torque`;
  - TPMS: `com.syt.tmps`.
- **The background cleaner** (`utils.KillApps.killRecentsApp`)
  force-stops background apps (`removeTask` + `forceStopPackage`). It
  skips:
  - the five chosen apps (maps, DVR, OBD, TPMS and voice; the log line
    reads "地图、DVR、OBD、TPMS在后台时，不强制关闭", i.e. "don't force-close
    maps, DVR, OBD, TPMS in the background");
  - the app on screen;
  - the last audio source (`sys.qf.last_audio_src`);
  - a built-in white list.

  **Being the chosen voice app (or OBD app) is how a third-party app
  survives in the background.**
- **On the owner's unit** (unit, 2026-12-03): OBD `com.ovz.carscanner`
  (Car Scanner), TPMS `com.syt.tmps`, voice **`com.zjinnova.zlink`
  (ZLINK, the Android Auto / CarPlay app)**. The owner then gave the OBD slot
  to the manual project's app (SW4 Companion), so it can open itself when the
  car starts. Choosing Retrobrax Vox as the voice app takes that slot from
  ZLINK: check that wireless Android Auto still comes back after a long sleep
  (ZLINK may also be on the built-in white list; not traced).

## Vehicle signals

The MCU reports the harness wires (ACC, illumination, reverse, hand brake)
to `com.qf.framework` (`mcu.DefaultMcuStateListener`). It announces them with
`sendBroadcastAsUser(…, UserHandle.ALL)` and no permission, and keeps the
current value in a system property (*firmware*). They are implicit
broadcasts: register the receiver at run time, because a manifest receiver
won't get them. They only fire on change, so read the property once at
start.

| Signal | Broadcast | Current value |
| --- | --- | --- |
| Ignition | `com.qf.action.ACC_ON` / `com.qf.action.ACC_OFF`, no extras (`onAccOnOffChange`) | `sys.qf.is.acc.on` (`true` / `false`) |
| Headlights | `com.qf.action.headlight_state`, boolean extra `extra_headlight_state` (`onHeadlight`) | `sys.qf.vehicle.headlight_state` |
| Reverse | `com.qf.action.BACKCAR_START` / `BACKCAR_STOP` | `sys.qf.backcar_state` |
| About to sleep | `com.qf.action.READY_GO_SLEEP` | — |
| Hand brake | — | `Settings.Global` `qf.vehilce.handbrake` (sic): the MCU's raw byte, meaning unverified (`McuManagerService.onHandBrakeInfoChanged`). `1` with the ignition on (unit, 2026-12-03) |
| Supply voltage | — (none: poll it) | `sys.qf.update_battery_power`, in tenths of a volt: `118` is 11.8 V, the figure in the status bar (unit, 2026-12-03) |
| App in front | — | `sys.qf.top_pkg_name` (package), `sys.qf.current.activity` (unit, 2026-12-03) |

Two more `Settings.Global` keys from the same library: `qf.vehilce.ampVol`
and `qf.vehilce.steerType`.

These properties are `system_prop` and SELinux is permissive, so an app
reads them by running `getprop <name>` (unit, 2026-12-03).

**With the engine running** (unit, 2026-12-03, a 2010 Hilux SW4). A watcher
recorded every system property and `Settings.Global` change every 2 s, with
logcat, while the owner started the engine and went through the lights, hand
brake, reverse, the wheel keys, a door and the steering wheel:

| Event | What changed |
| --- | --- |
| Cranking | Ignition drops for about 3 s (`sys.qf.is.acc.on` false, `ACC_OFF`, then `ACC_ON`). Bluetooth and the MCU link (`sys.xl.mcuSeral.ok`) go down; the voltage dips 11.8 → 11.1 V |
| Engine running | The 360° app opens by itself for about 4 s ([Cameras](#cameras)) |
| Charging | `sys.qf.update_battery_power` climbs 12.0 → 13.1 V within a minute, then holds 12.7–13.1 V at idle. Read at the unit, after its wiring |
| Headlights | `sys.qf.vehicle.headlight_state` true / false, at once |
| Reverse | `sys.qf.backcar_state` true / false; key codes 289 (in) and 328 (out) |
| Wheel keys | Key events 293 / 294 (volume up / down, the vendor's codes), 87 / 88 (`KEYCODE_MEDIA_NEXT` / `PREVIOUS`) and 3 (home). They come from the wheel's resistor ladder through the MCU (`KeyStudyManager`, analog values), **not** from the CAN box |
| Hand brake, a door, steering | Nothing: no property, setting or log line changed |

The CAN box adds richer data where the car has it ([CAN box](#can-box)); in
this car it added none.

## Vendor broadcasts seen in the code

These actions appear in the vendor apps. Their senders and extras are not
traced, except where the sections above say so. Use them as leads, not facts.

| Action | Likely meaning |
| --- | --- |
| `com.qf.action.ACC_ON`, `com.qf.action.ACC_OFF` | Ignition on / off (used by radio, camera, launcher, settings, Bluetooth, CAN) |
| `com.qf.action.PHONE_CALL_START`, `com.qf.action.PHONE_CALL_END` | Bluetooth call; traced in [Phone calls](#phone-calls) |
| `com.qf.action.SCREEN_ON`, `com.qf.action.SCREEN_OFF`, `com.qf.action.SLEEP_BY_APP`, `com.qf.action.WAKEUP_BY_APP` | Screen and sleep |
| `com.qf.action.NORMAL_KEY` | Key events from the MCU |
| `com.qf.action.VOLUME_CHANGED` | MCU volume set ([Volume](#volume)) |
| `com.qf.action.BACKCAR_START`, `com.qf.action.BACKCAR_STOP` | Reverse camera |
| `com.qf.action.bt.music.play`, `com.qf.action.bt.music.stop` | Bluetooth music |

## Bluetooth

By default the unit runs calls and Bluetooth music through an **external
module**, `sd8761` (`persist.sys.is.ext.bt=true`,
`persist.sys.btmodel.choose=sd8761`; `com.qf.bluetooth` drives it). The
SoC's own Bluetooth is the one Android apps see through `BluetoothAdapter`.

Whether that adapter is on and usable while the module is in charge is
*unverified*. It matters to any app that pairs its own device, such as an
OBD adapter over SPP.

### Phone calls

`com.qf.bluetooth` announces a call on the module with a plain
`sendBroadcast(Intent("com.qf.action.PHONE_CALL_START"))` and ends it with
`com.qf.action.PHONE_CALL_END` (*firmware*):
- no permission, no extras seen;
- senders: `utils.BluetoothUtils.broadcastAllPhoneStart` / `…End`, and
  `com.qf.btsdk.receiver.BTReceiver`;
- it also sets `sys.qf.call_state` and sends a "phone start" key event;
- it **never calls `AudioManager.setMode`**: Android's audio mode stays
  normal during calls on the module, so an app that pauses on
  `MODE_IN_CALL` won't;
- during a ZLINK (CarPlay / Android Auto) call the end broadcast may be
  skipped (log: "but zlink calling so, we return broadcastAllPhoneEnd").

Register for both at run time (implicit broadcasts). Retrobrax Vox pauses its
microphone on them (`VoiceService`).

### Modes

The factory codes switch modes ([Factory codes](#factory-codes)):

| Code | Mode |
| --- | --- |
| `20231006` / `20231007` | "Double Bluetooth" (module for calls, Android's own on as well) on / off (`persist.sys.double_bt`) |
| `20231011` / `20231012` | Double Bluetooth plus A2DP routing (`persist.sys.qf.use.a2dp_route`) on / off |
| `51111` | Android's own Bluetooth only (`is.ext.bt=false`, model `default`) |
| `15555` | Back to the external module |

## Android Auto and CarPlay (ZLINK)

`com.zjinnova.zlink` (ZLINK) runs wired and wireless Android Auto and CarPlay
(`ro.qf.carplay.type=zj`). What the owner's unit holds (unit, 2026-12-03, no
session running):

- `Settings.System`: `ZLINK_CONNECT_TYPE=Zlink`, `ZLINK_CONN_BG=true`,
  `allowAutoBootAndroidAuto=1`, `allowAutoBootCarplay=1` (ZLINK brings
  itself to the front when a phone connects);
- properties: `persist.zlink.bgconn.state=true`, `rw.zlink.bt.name` (the
  Bluetooth name the phone sees), `persist.zlink.config.*`;
- broadcasts: `com.zjinnova.zlink.action.POWER_ON` / `POWER_OFF`;
- it holds the voice slot ([App slots](#app-slots-and-the-background-cleaner)).

**Wireless Android Auto brings its own Wi-Fi** (owner, 2026-12-03). It
doesn't use the phone's hotspot: when it connects, the unit runs its own
Wi-Fi network and the phone joins it, leaving the hotspot. A computer on the
hotspot then loses ADB to the unit. To see what happens during a session,
start a recorder on the unit first, detached from the ADB shell
(`nohup sh <script> &`, as root): a loop that writes `getprop`, the app in
front, `ip addr` and `netstat` whenever they change, plus `logcat -f`. Collect
its files over ADB once the hotspot is back.

Which property or broadcast says "a phone is projecting now", even with ZLINK
behind another app, is not known yet. Until then, ZLINK in front
(`sys.qf.top_pkg_name`) is the only sign.

## CAN box

The CAN decoder box behind the radio talks to `com.qf.vehicle` ("CarAPP",
`QF_Canbus`, V1.11-261016) over a UART. Everything here is *firmware*: the
app's view of the protocol. What a given box and car really send needs a
capture.

**Built-in viewer.** Factory code `789789` opens
`com.qf.vehicle/.activities.DataTraceActivity`, the app's raw data trace.

### The service

`com.qf.vehicle` exports a bound service with **no permission**:

```kotlin
Intent("com.qf.vehicle.service.ACTION_CAN_SERVICE").setPackage("com.qf.vehicle")
```

The binder is `com.qf.vehicle.service.ICanBusServiceFeature`. An AIDL copy
with the same package, descriptor and method order talks to it. Transaction
codes:

| Code | Method | Code | Method |
| --- | --- | --- | --- |
| 1 | `initCanbusSdkConfig(byte, String, String)` | 20 | `removeAcStateEnableCallBack(cb)` |
| 2 | `forwardPackedData(byte[])` | 21 | `addCanbusRawDataCallBack(cb)` |
| 3 | `addAcStateCallBack(cb)` | 22 | `removeCanbusRawDataCallBack(cb)` |
| 4 | `removeAcStateCallBack(cb)` | 23 | `forwardAcState(AcState)` |
| 5 | `addDoorWindowCallBack(cb)` | 24 | `queryCanbusData(byte)` |
| 6 | `removeDoorWindowCallBack(cb)` | 25 | `doCheckSumAndWriteData2Uart4CanBox(byte[])` |
| 7 | `addSWCAngleCallBack(cb)` | 26 | `generateNullProtocal(byte, byte): byte[]` |
| 8 | `removeSWCAngleCallBack(cb)` | 27 | `getProtocalStartOffset(): int` |
| 9 | `addRadarStateCallBack(cb)` | 28 | `getDataType(byte[]): byte` |
| 10 | `removeRadarStateCallBack(cb)` | 29 | `addOriginalCarSettingCallBack(cb)` |
| 11 | `addCarbodyStateCallBack(cb)` | 30 | `removeOriginalCarSettingCallBack(cb)` |
| 12 | `removeCarbodyStateCallBack(cb)` | 31 | `forwardOriginalCarSetting(OriginalCarSetting)` |
| 13 | `addAmpStateCallBack(cb)` | 32 | `forwardTouchBean(TouchBean)` |
| 14 | `removeAmpStateCallBack(cb)` | 33 | `forwardKeyBean(KeyBean)` |
| 15 | `addOriginalCarStateCallBack(cb)` | 34 | `forwardLeapMotorSettings(LeapMotorSettings)` |
| 16 | `removeOriginalCarStateCallBack(cb)` | 35 | `addLeapMotorSettingsCallBack(cb)` |
| 17 | `addCameraStateCallBack(cb)` | 36 | `removeLeapMotorSettingsCallBack(cb)` |
| 18 | `removeCameraStateCallBack(cb)` | 37 | `addTurnLightCallBack(cb)` |
| 19 | `addAcStateEnableCallBack(cb)` | 38 | `removeTurnLightCallBack(cb)` |

The callback, `com.qf.vehicle.service.ICanBusServiceCallback`, has:
- `onGetSrcData(byte[])` = 1;
- `onGetPackedData(byte[])` = 2;
- `onGetLeapMotorSettings` = 3.

They are **not one-way**: the service waits for the callback, so return at
once.

Read-only use means 21/22 (every frame, raw) and the typed `add…CallBack`
calls. 2, 23, 25 and 31–34 write to the box or inject keys and touches.

### Box brands

The car-type setting `[Brand]-[Make]-[Model]-[Years]` picks a provider. The
provider picks the parser package inside `com.qf.vehicle.band.<make>.parse`:

| Setting | Parser | Setting | Parser |
| --- | --- | --- | --- |
| Simple | `xp` | Oudi | `od` |
| Hiworld | `wc` | Daojun | `dj` |
| Raise | `rzc` | Luzhen | `lz` |
| Binary | `bnr` | Xinbas | `xbs` |

Also: Bagoo `bg`, Union `hz`, Huachenyu `hcy`, Cytong `cyt`, Xfeiyang `xfy`,
Mixun `mx`, Bashida `bsd`, Jieyou `jy`, Siyi `sy`, Meitu `mt`
(`defines.AbsFactoryConfig.reloadCanconfig`).

### Simple box, Toyota (`band.toyota.parse.xp`)

**Frame:**
- Format: `2E | type | len | payload[len] | chk`, where
  `chk = ~(type + len + Σpayload) & 0xFF`.
- UART: **38400 baud**.
- The head unit ACKs every frame with one `FF`.
- `2E E1 …` is a box firmware update.
- `Pn` below is payload byte n. Values are big-endian.

**Host to box:**
- Connect: `2E 81 01 01 7C`.
- Query: `2E 90 02 <type> <sub> chk`, e.g. `2E 90 02 41 02 2A`.
- The app only queries `0x28`, `0x25`, `0x26`, `0x1F` and `0x41` subs
  01–03. The box pushes the rest.

| Type | What | Layout |
| --- | --- | --- |
| `0x41` sub 01 | Lights, hand brake, locks | P2 b4 hand brake. P4 b7 low beam, b6 high beam, b5 position. P5 b7 "back light" (reversing lamp?), b6 brake, b5/b4 right/left turn, b3 hazards, b2/b1 rear/front fog. P6 b1/b0 front right/left lock |
| `0x41` sub 02 | Odometer, trips, speed | P1–P3 odometer. P4–P5 range. P6–P8 / P9–P11 trip A / B ×0.1. P12–P13 speed ×0.01 km/h. P14–P15 average speed ×0.1 |
| `0x41` sub 03 | Engine, outside air | P1–P2 rpm. P7 outside temperature, signed °C |
| `0x21` | Trip | P0–P1 average speed ×0.1. P2–P3 driving time, min. P4–P5 range. P6 unit (1 mi, 2 km) |
| `0x22` / `0x23` / `0x27` | Fuel consumption: instant / trip and 5 past trips / last 15 min | P0 unit (0 MPG, 1 km/L, 2 L/100 km), then BE16 ×0.1 values; `FFFF` = none |
| `0x24` | Doors | P0 b7 FR, b6 FL, b5 RR, b4 RL, b3 tailgate. P1 b7 bonnet |
| `0x28` | A/C | P0 b7 power, b6 A/C, b5 recirculation, b3 auto. P1 b3–0 fan. P2/P3 set temperature (1–30 → 17.5 + v/2 °C) |
| `0x29` | Steering angle | Signed 12-bit, ±380 |
| `0x20` | Wheel key | P0 key, P1 1 = down / 0 = up. Vol+ `01`, Vol− `02`, next `03`, prev `04`, source `07`, phone `09`, hang up `0A`, mute `53`, play/pause `54` |
| `0x32` | System info | P0 b7 amp mute, b6 amp on; b2 + b3 open the camera |
| `0x25` | Tyres | P0 b1–0 step (0.1 / 1 / 2.5), b6 warning. P1–P5 LF, RF, LR, RR, spare |

No coolant temperature, fuel level, seat belts or gear in this parser.

**On a 2010 Hilux SW4** (car-specific): this generation keeps doors, lights,
A/C and the trip display off CAN; its CAN serves the engine, transmission
and stability control. The profile the unit uses,
`[Simple]-[Toyota]-[Fortuner]-[15-Newest]`, is for the 2015+ Fortuner. Expect
wheel keys, perhaps speed and rpm, and little else, until a capture shows
otherwise.

**The capture: nothing** (unit, 2026-12-03). The app's settings say
`KeyCanProvider=canprovider_simple_2e`, Toyota, `fortuner_15_all`
(`com.qf.vehicle` shared preferences; feature switches only, no live data).
With the engine running and the owner going through lights, doors, reverse
and the wheel keys, the data trace (`789789`) showed:
- *Receber* (box → unit): empty the whole time;
- *Encaminhar* (unit → box): only the unit's own frames, `2E C4 01 0C` /
  `0D` (the volume level, 12 / 13) and, at ignition off, `2E C0 08 05 40 …`
  and `2E C8 08 00 00 20 00 20 00 20 00`.

Either the box isn't wired to the car's CAN, or it doesn't speak to this car
under that profile. Either way this car gives the unit no speed, rpm, doors
or steering angle; the wheel keys come through the MCU instead
([Vehicle signals](#vehicle-signals)).

The dash display above the radio (Toyota's accessory meter) reads the
outside-temperature sensor itself and computes range and consumption. It
passes the temperature only to the A/C panel and the instrument cluster, so
neither the CAN box, the unit nor the OBD port sees those values.

The trace screen's *Impressão de…* button starts the vendor's log saver
(`init.svc.savelog`, writing to `/sdcard/log/`) and Bluetooth packet logging
(`persist.suding.bt.snoop.enable=1`); leaving the trace screen turns both
off again (unit, 2026-12-03).

## Vendor apps

| Package | Label | Role |
| --- | --- | --- |
| `com.qf.framework` | QFFramework | MCU, volume and key service; persistent, system user |
| `com.qf.carsettings` | Configurações do Veículo | Vendor settings, factory settings, voice app |
| `com.qf.vehicle` | CarAPP | CAN box (vehicle data, ambient light) ([CAN box](#can-box)) |
| `com.qf.bluetooth` | Bluetooth / Bluetooth Music | Phone calls and Bluetooth audio |
| `com.android.fmradio.ext` | Rádio | Radio ([Radio](#radio)) |
| `com.qf.backcar` | AUX / Front Camera | Cameras ([Cameras](#cameras)) |
| `com.st.carkit360camera` | 360 Panorama | 360° cameras |
| `com.qf.soundeffect` | DSP | Equalizer / sound |
| `com.qf.musicplayer` | Music | Local music player ([Music player](#music-player-and-library)) |
| `com.qf.keystudy` | KeyStudy | Steering-wheel key learning |
| `com.qf.commonfunc` | General functional applications | Shared vendor functions (voice app list) |
| `com.zjinnova.zlink` | ZLINK | CarPlay / Android Auto / mirroring ([Android Auto](#android-auto-and-carplay-zlink)) |
| `com.android.launcher.star.blue` | Launcher | Home screen ([Launcher icons](#launcher-icons)) |
| `com.android.settings` | Settings | Android settings (shows "14") |
| `com.google.android.webview` | Android System WebView | Chrome 88 in the firmware |

Google apps are preinstalled (Play Store, Play services, Chrome, Google TTS).

## Launcher icons

The launcher (`com.android.launcher.star.blue`, a Launcher3 fork) draws
every app outside its built-in list small, centred on a white plate
(`com.android.launcher3.Utilities.create3rdIconBitmap`, with a size rule for
product `jitu2`). Only the built-in list (`Constants.DEFAULT_APP_PKG_ARRAY`:
YouTube, Play Store, `com.qf.bluetooth`, `com.qf.videoplayer`,
`com.qf.carsettings`) gets full-tile art, and nothing in an app can join it
(unit, 2026-12-03).

So a dark or coloured icon shows as a small square inside a white frame. An
icon with a white background merges with the plate. Since the unit runs
Android 10, unqualified resources can carry the white icon for the unit and
`-v30` resources the normal one for phones.

## Boot logo

The picture shown at power-up is a BMP in the `logo` partition
(`/dev/block/by-name/logo`, 8 MB). The vendor's logo menu
(`com.qf.carsettings`, `activity.FactoryLogoSettingsActivity.initData`)
lists:
- the built-in logos in `/great/logo/`;
- `.bmp` files at the root of any USB stick (`utils.BitmapUtils.getLogoFromAllUsb`);
- `.bmp` files in **`/data/QF/protect_dir/custom_logo/`**
  (`getLogoFromCustomDir`, checked by `checkLogoFormat`).

Choosing one copies the file as it is and writes it to the partition with
`dd` (`EmmcManager.emmc_exec`); `persist.sys.bootlogo_id` keeps the choice.
`/system/bin/update_bootlogo.sh` is the other path in: it turns a JPEG named
by `persist.sys.bootlogo_key` into a 256-colour BMP and writes it the same
way (unit, 2026-12-03).

A logo kept only on a USB stick drops out of the menu when the stick isn't
seen, for example in USB device mode ([USB mode](#usb-mode)). Copying the BMP
into `custom_logo/` (root, over ADB) keeps it listed without the stick.
Save the partition (`dd if=/dev/block/by-name/logo of=…`) before writing it
by hand.

## Firmware updates

- **Don't flash a modified firmware.** XDA reports these units' recovery
  mode doesn't stay up, and recovering a bricked unit takes ST-Link on the
  MCU
  ([recovery access thread](https://xdaforums.com/t/recovery-access-jitu-qf001-roco-k706-hizpo-ossuret-s4-s8-uis-7862-headunits-no-fyt.4538107/)).
- **MCU files.** XDA lists them as
  `QF0x-<date>-<audio processor>,<tuner>-<code>`. QF01, QF03 and QF05 are
  MCU generations; the Android build `QF001…` is separate. Only a file with
  this board's chips and code (`QF05-…-BU32107,TEF6686(NXP)-004121`) fits.
  Another variant drives chips the board doesn't have, and changing the MCU
  doesn't give ADB.

## How the firmware was read

Nothing from the package was run. The package is a block-based full OTA:

- `system`, `vendor` and `product` are `*.new.dat.br` (brotli) with
  `*.transfer.list`;
- `dynamic_partitions_op_list` lists the partitions;
- `META-INF/com/google/android/updater-script` checks
  `ro.qf.platform == "7862"`.

Steps:
1. Decompress each image and place its blocks as the transfer list says
   (a small sdat2img-style script). The result is three ext4 images.
2. Read files with `debugfs -R "cat <path>" <image>`, without mounting.
3. Read the apps with `aapt2 dump badging | xmltree | resources` and the
   code with `dexdump -d` (Android SDK build-tools).

Paths cited above are inside those images: `system.img` at `/system/...`,
`vendor.img` at `/...`. Keep the package and its extracts out of version
control.

## To confirm on the unit

With `adb connect <ip>:9876`, then record the results above with the date:

- [x] ADB connects as root: `adb shell id` shows `uid=0`. **2026-12-03:** yes, but port 9876 only answered after `77889912` ([ADB](#adb)).
- [x] Android version: `adb shell getprop ro.build.version.sdk` gives `29`. **2026-12-03:** `29`.
- [ ] MCU volume from an app: Retrobrax Vox "volume cinquenta" (pt) /
      "volume fifty" (en). Check whether the vendor bar shows it, and where
      the next knob step starts.
- [ ] `persist.sys.qf.adjust.volume`: `adb shell getprop persist.sys.qf.adjust.volume`.
- [ ] Radio tuning: the `am broadcast` above, with the radio app open.
- [ ] Music library: `adb shell content query --uri content://carnetos.usbservice.provider/AUDIO --projection title:artist:filePath --where "deleteFlag=0"`.
      Are the files copied to `/sdcard/Music` in it, with their titles and
      artists ([Music player](#music-player-and-library))?
- [ ] Which camera each label opens on this unit.
- [ ] The voice button with Retrobrax Vox chosen as default voice app.
- [ ] `ACC_ON` / `ACC_OFF`: when they come around sleep. **2026-12-03:** the
      starter drops the ignition for about 3 s (`ACC_OFF`, then `ACC_ON`);
      around sleep still to see.
- [ ] `PHONE_CALL_START` / `PHONE_CALL_END` on an incoming and an outgoing
      call, through the module and through ZLINK; `getprop sys.qf.call_state`.
- [x] `headlight_state` with the lights on and off; `getprop sys.qf.vehicle.headlight_state`. **2026-12-03:** follows the switch at once.
- [x] WebView version on the unit: `adb shell dumpsys package com.google.android.webview | grep versionName`. **2026-12-03:** 157.0.8103.50 (Play updated it).
- [ ] Bluetooth: does an app see `BluetoothAdapter` and its paired devices with the external module in charge?
- [x] CAN box: factory code `789789` (data trace) while pressing the wheel keys, opening a door and turning the lights on; which frame types arrive. **2026-12-03, 2010 SW4:** none ([CAN box](#can-box)).
- [ ] A sideloaded app appears in the voice and OBD pickers, and survives the background cleaner once chosen.
- [ ] ZLINK: what shows an Android Auto session while ZLINK is behind another app ([Android Auto](#android-auto-and-carplay-zlink)).
- [ ] With ZLINK out of the voice slot, does wireless Android Auto still come back after a long sleep?
- [ ] After a full reboot, is the USB port back in device mode ([USB mode](#usb-mode))?

## References

- XDA:
  - [Firmware: QF001 (ROCO K706) head units with UIS 7862a/7862s (not FYT based)](https://xdaforums.com/t/firmware-qf001-roco-k706-head-units-with-uis-7862a-7862s-not-fyt-based.4541261/)
  - [General discussion: QF001 (ROCO K706) head units with UIS 7862s](https://xdaforums.com/t/general-discussion-qf001-roco-k706-head-units-with-uis-7862s-not-fyt-based-read-first-post-first.4525675/)
  - [Recovery access: Jitu QF001 / Roco K706, Hizpo / Ossuret S4–S8 (UIS 7862)](https://xdaforums.com/t/recovery-access-jitu-qf001-roco-k706-hizpo-ossuret-s4-s8-uis-7862-headunits-no-fyt.4538107/)
- Android:
  - [ADB over Wi-Fi](https://developer.android.com/tools/adb#connect-to-a-device-over-wi-fi)
  - [Android 15 foreground service type changes](https://developer.android.com/about/versions/15/changes/foreground-service-types) (the `BOOT_COMPLETED` microphone limit, Android 14+)
- Firmware files (inside the images):
  - `/system/build.prop`
  - `/system/etc/prop.default`
  - `/init.usb.rc`
  - `/system/framework/framework.jar`: `android.media.AudioManager`, `android.qf.mcu.McuManager`, `android.app.SystemServiceRegistry`
  - `/system/framework/services.jar`: `com.android.server.audio.AudioService`
  - `/system/priv-app/QF_Framework/`
  - `/system/priv-app/QF_FMRadioExt/`
  - `/system/priv-app/QF_BackCar/`
  - `/system/priv-app/QF_CarSettings/`
  - `/system/priv-app/QF_CommonFunc/`
  - `/system/priv-app/QF_Bluetooth/` (`com.qf.bluetooth`): `utils.BluetoothUtils`, `com.qf.btsdk.receiver.BTReceiver`
  - `/system/priv-app/QF_Canbus/` (`com.qf.vehicle`): `service.ICanBusServiceFeature`, `band.toyota.parse.xp.ToyotaDataParser`, `supplier.xp.XpVehicleDataRuleHead2E`
  - `/system/priv-app/QF_CarSettings/`: `fragment.FactorySetFragment`, `manager.FactoryPasswordManager`, `utils.KillApps`, `utils.Tools`
  - `/system/framework/framework.jar`: `android.qf.mcu.IMcuManager`, `android.qf.os.QFNodePath`
  - `/system/priv-app/QF_CarSettings/`: `activity.FactoryLogoSettingsActivity`, `utils.BitmapUtils`
  - `/system/bin/update_bootlogo.sh`
  - The launcher, `com.android.launcher.star.blue`: `com.android.launcher3.Utilities`, `Constants`
  - `/system/app/BirdviewHD_ZR/` (`com.st.carkit360camera`)
  - `/product/app/WebViewGoogle/`
