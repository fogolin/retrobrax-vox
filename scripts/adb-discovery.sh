#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
#
# Read-only survey of a head unit over ADB: what the vendor apps expose for
# calls, radio, volume and the steering-wheel voice key, and how the mic and
# audio are routed. It changes nothing on the unit.
#
#   adb connect <unit-ip>:<port>      (QF001: 9876; docs/operations/HEAD_UNIT.md)
#   scripts/adb-discovery.sh [-s <serial>] [--keys]
#
# --keys also records 15 s of raw input events: press the steering-wheel voice
# key (and others) while it runs.
#
# Output: discovery/<model>-<timestamp>.txt. Serial numbers, MAC addresses,
# IMEI-like numbers and Wi-Fi names are masked, but read it before sharing.
set -euo pipefail

adb_args=()
keys=0
while [[ $# -gt 0 ]]; do
  case "$1" in
    -s) adb_args=(-s "$2"); shift 2 ;;
    --keys) keys=1; shift ;;
    -h|--help) sed -n '3,17p' "$0"; exit 0 ;;
    *) echo "unknown option: $1" >&2; exit 2 ;;
  esac
done

command -v adb >/dev/null || { echo "error: adb not found (Android SDK platform-tools)" >&2; exit 1; }
adb "${adb_args[@]}" get-state >/dev/null 2>&1 || { echo "error: no device. adb connect <ip>:<port> first (docs/operations/HEAD_UNIT.md)." >&2; exit 1; }

sh_() { adb "${adb_args[@]}" shell "$@" 2>&1 | tr -d '\r' || true; }

root=$(cd "$(dirname "$0")/.." && pwd)
model=$(sh_ getprop ro.product.model | tr -c 'A-Za-z0-9_-' '_' | sed 's/_*$//')
out="$root/discovery/${model:-unit}-$(date +%Y%m%d-%H%M%S).txt"
mkdir -p "$root/discovery"

# Vendor packages on UIS7862 / FYT / MTCD-style units, plus anything that sounds like it.
VENDOR='syu|fyt|microntek|mtc|ts\.|tsrhs|carlauncher|autochips|zhonghong|hct|bt|bluetooth|phone|dialer|radio|fm|canbus|carsetting|voice|assist|toppal|txz'

section() { printf '\n===== %s =====\n' "$1"; }

{
  echo "Retrobrax Vox head-unit discovery, $(date -Iseconds)"

  section "Build"
  sh_ getprop | grep -E '\[(ro\.product\.|ro\.build\.(display|version|fingerprint|description)|ro\.board|ro\.hardware|ro\.fyt|ro\.syu|persist\.(fyt|syu|sys\.mcu)|ro\.vendor\.build|sys\.fyt|ro\.lsec)' || true

  section "Vendor and candidate packages (pm list packages -f)"
  sh_ pm list packages -f | grep -Ei "$VENDOR" | sort || true

  section "Who answers VOICE_COMMAND / ASSIST / voice search"
  for a in android.intent.action.VOICE_COMMAND android.intent.action.ASSIST android.speech.action.WEB_SEARCH android.speech.action.RECOGNIZE_SPEECH; do
    echo "-- $a"; sh_ cmd package query-activities --brief -a "$a"
  done

  section "Who answers DIAL / CALL / media buttons"
  for a in android.intent.action.DIAL android.intent.action.CALL android.intent.action.CALL_BUTTON android.intent.action.MEDIA_BUTTON; do
    echo "-- activities $a"; sh_ cmd package query-activities --brief -a "$a"
    echo "-- receivers  $a"; sh_ cmd package query-receivers --brief -a "$a"
  done

  section "Exported components of vendor packages"
  for p in $(sh_ pm list packages | sed 's/^package://' | grep -Ei "$VENDOR" | sort); do
    echo "---------- $p"
    sh_ dumpsys package "$p" | sed -n '/Activity Resolver Table/,/Key Set Manager/p' | grep -vE '^\s*$' | head -200
    sh_ dumpsys package "$p" | grep -E 'versionName|android.permission.(CALL_PHONE|BLUETOOTH|RECORD_AUDIO|MODIFY_AUDIO)' | sort -u
  done

  section "Media sessions (who handles play/pause/next)"
  sh_ dumpsys media_session | grep -E 'package=|active=|state=|Media button session|Sessions Stack' | head -80

  section "Audio: mode, streams, volume, devices"
  sh_ dumpsys audio | grep -E 'Audio mode|mode owner|STREAM_MUSIC|STREAM_VOICE_CALL|Current:|Muted|Max:|Devices:|- STREAM|Fixed volume|Ringer mode|Audio routes' | head -120

  section "Audio inputs and who is recording"
  sh_ dumpsys media.audio_policy | grep -iE 'input|record|source|mic|- Device|AUDIO_DEVICE_IN' | head -80
  sh_ dumpsys audio | sed -n '/Recording activity/,/^$/p' | head -40

  section "Input devices (steering-wheel keys arrive through one of these)"
  sh_ dumpsys input | grep -E '^\s+[0-9]+: |Name:|Sources:|KeyLayoutFile|Classes:' | head -120

  section "Boot / ignition broadcasts the vendor apps listen to"
  sh_ dumpsys activity broadcasts | grep -oE 'act=[A-Za-z0-9_.]+' | sort | uniq -c | sort -rn | grep -Ei 'acc|boot|power|sleep|wake|mcu|key|voice|fyt|syu|bt|phone|radio|volume' | head -60

  section "Recent logcat lines about keys, voice, MCU, Bluetooth calls"
  sh_ logcat -d -t 3000 | grep -Ei 'keycode|KEY_|voice|speech|mcu|canbus|hfp|headset|call(ing)?state|a2dp|radio|volume' | tail -150

  if [[ "$keys" == 1 ]]; then
    section "Raw input events for 15 s (press the steering-wheel voice key now)"
    echo "Recording 15 s of key events: press the steering-wheel voice key, then volume and next/previous." >&2
    timeout 15 adb "${adb_args[@]}" shell getevent -lt 2>&1 | tr -d '\r' | grep -E 'EV_KEY|add device|name:' || true
  fi

  section "Done"
} | sed -E \
  -e 's/([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}/XX:XX:XX:XX:XX:XX/g' \
  -e 's/(ro\.serialno|ro\.boot\.serialno|serial)([^]]*\]: \[)[^]]*/\1\2<masked>/Ig' \
  -e 's/\b[0-9]{14,16}\b/<number>/g' \
  -e 's/(SSID[=: "]+)[^", ]+/\1<masked>/Ig' \
  > "$out"

echo "Wrote $out ($(wc -l < "$out") lines). Read it before sharing."
