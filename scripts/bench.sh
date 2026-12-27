#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
#
# Speech recognizers timed on the head unit, with the driver's own voice
# (docs/operations/HEAD_UNIT.md "Measuring recognizers").
#
#   scripts/bench.sh fetch            at home: the library and the models, checked by sha256, then builds the app
#   scripts/bench.sh send <unit-ip>   installs Vox Bench and sends the models and clips (about 1.4 GB, once)
#   scripts/bench.sh open <unit-ip>   closes Vox, which holds the microphone, and opens Vox Bench
#   scripts/bench.sh pull <unit-ip>   brings the results and the recordings to recordings/ (git-ignored: a voice)
#   scripts/bench.sh remove <unit-ip> uninstalls Vox Bench, with its models and recordings
#
# <unit-ip> gets the unit's ADB port, 9876. An address with its port, or a serial such as
# emulator-5582, is used as is.
#
# The models live outside the repo, in $VOX_BENCH (default ~/.cache/vox-bench). ADB=… picks another adb.
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
usage() { sed -n '4,/^set /{/^#/s/^# \{0,1\}//p}' "$0"; exit 2; }
step=${1:-}
cache=${VOX_BENCH:-${XDG_CACHE_HOME:-$HOME/.cache}/vox-bench}
ready="$cache/ready"
list="$root/scripts/bench-models.txt"
apk="$root/bench/build/outputs/apk/debug/bench-debug.apk"
app=com.retrobrax.vox.bench
there="/sdcard/Android/data/$app/files"

sherpa=2.0.4
aar_sha=0a8a733aeec4da28f0a22375606ee1c7d8b9c7125babd707a9a0d4e3a3975087
releases=https://github.com/k2-fsa/sherpa-onnx/releases/download

stop() { echo "error: $1" >&2; exit 1; }
# Says nothing unless it fails; then everything it said.
quietly() { local said; said=$("$@" 2>&1) || stop "$said"; }

# download <url> <file> <sha256>: goes on where it stopped; a wrong file is an error, not used.
download() {
  if [[ ! -f "$2" ]]; then
    echo "downloading $(basename "$2")"
    curl -fL --progress-bar --retry 3 -C - -o "$2.part" "$1"
    mv "$2.part" "$2"
  fi
  echo "$3  $2" | sha256sum --check --quiet || stop "$2 isn't the file measured before (sha256). Delete it to download again."
}

# first <dir> <glob>…: the first file there, by name
first() {
  local dir=$1 f; shift
  for f in "$@"; do
    f=$(cd "$dir" && compgen -G "$f" | head -1) && [[ -n "$f" ]] && { echo "$f"; return; }
  done
  stop "no $* in $dir"
}

fetch() {
  mkdir -p "$cache/dl" "$ready" "$root/bench/libs"
  download "$releases/v$sherpa/sherpa-onnx-static-link-onnxruntime-$sherpa.aar" "$cache/dl/sherpa-onnx-$sherpa.aar" "$aar_sha"
  cp "$cache/dl/sherpa-onnx-$sherpa.aar" "$root/bench/libs/sherpa-onnx.aar"

  local name from sha dir part f
  while read -r name _ from sha; do
    [[ -z "$name" || "$name" == \#* ]] && continue
    dir="$ready/$name"
    [[ -f "$dir/model.json" ]] && { echo "$name: ready"; continue; }
    part="$ready/.$name"; rm -rf "$part"; mkdir -p "$part"
    if [[ "$from" == hf:* ]]; then
      from=${from#hf:}
      for f in encoder.onnx decoder.onnx joiner.onnx tokens.txt; do
        echo "downloading $name/$f"
        curl -fL --progress-bar --retry 3 -o "$part/$f" "https://huggingface.co/${from%@*}/resolve/${from#*@}/$f"
      done
      [[ "$(cd "$part" && cat encoder.onnx decoder.onnx joiner.onnx tokens.txt | sha256sum | cut -d' ' -f1)" == "$sha" ]] ||
        stop "$name isn't the model measured before (sha256)"
    else
      download "$releases/asr-models/$from.tar.bz2" "$cache/dl/$from.tar.bz2" "$sha"
      tar xjf "$cache/dl/$from.tar.bz2" -C "$part" --strip-components=1 --exclude='*/test_wavs*'
    fi
    printf '{"kind":"transducer","encoder":"%s","decoder":"%s","joiner":"%s","tokens":"tokens.txt"}\n' \
      "$(first "$part" 'encoder*.onnx')" "$(first "$part" 'decoder*.onnx')" "$(first "$part" 'joiner*.onnx')" > "$part/model.json"
    mv "$part" "$dir"
    echo "$name: ready"
  done < "$list"

  # Vosk, the one Vox uses today: the same files the app packs.
  "$root/scripts/fetch-models.sh" pt-BR
  rm -rf "$ready/vosk"; cp -r "$root/app/src/main/assets/models/pt-BR" "$ready/vosk"
  echo '{"kind":"vosk"}' > "$ready/vosk/model.json"

  (cd "$root" && ./gradlew -q :bench:assembleDebug)
  echo "ready: $(du -shc "$ready"/*/ | tail -1 | cut -f1) of models. At the car: scripts/bench.sh send <unit-ip>"
}

[[ $# == 1 && "$step" == fetch ]] && { fetch; exit; }
[[ $# == 2 ]] || usage
unit=$2
[[ "$unit" == *:* || "$unit" == emulator-* ]] || unit+=":9876"
adb=${ADB:-$(command -v adb || command -v adb.exe)} || stop "adb not found (Android SDK platform-tools)"
run() { "$adb" -s "$unit" "$@" </dev/null | tr -d '\r'; }
# Windows' adb.exe, from WSL, wants Windows paths.
here() { if [[ "$adb" == *.exe ]]; then wslpath -w "$1"; else echo "$1"; fi; }
[[ "$unit" == emulator-* ]] || "$adb" connect "$unit" </dev/null >/dev/null 2>&1
[[ "$(run get-state 2>/dev/null)" == device ]] || stop "no unit at $unit (docs/operations/HEAD_UNIT.md \"ADB\")"

case "$step" in
  send)
    [[ -f "$apk" && -d "$ready" ]] || stop "scripts/bench.sh fetch first"
    if [[ "$(run shell "p=\$(pm path $app); sha256sum \${p#package:}" | cut -d' ' -f1)" == "$(sha256sum < "$apk" | cut -d' ' -f1)" ]]; then
      echo "Vox Bench: already there"
    else
      run install -r "$(here "$apk")"
    fi
    # Android makes the app's folder, with the right owner, when the app first opens. Only then does it
    # open, and it closes again: someone may be driving with another app on the screen.
    run shell "[ -d $there ] || { am start -W -n $app/.BenchActivity >/dev/null; am force-stop $app; }; mkdir -p $there/models $there/clips"
    for dir in "$ready"/*/; do
      name=$(basename "$dir")
      if [[ "$(run shell "[ -f $there/models/$name/model.json ] && echo yes" || true)" == yes ]]; then echo "$name: already there"; continue; fi
      echo "$name: sending $(du -sh "$dir" | cut -f1)"
      run shell rm -rf "$there/models/$name"
      # model.json last: the app takes a model only with it, so half a model is never measured.
      for f in $(cd "$dir" && find . -type f ! -name model.json | sed 's|^\./||'); do
        run shell mkdir -p "$there/models/$name/$(dirname "$f")"
        quietly run push "$(here "$dir$f")" "$there/models/$name/$f"
      done
      quietly run push "$(here "${dir}model.json")" "$there/models/$name/model.json"
    done
    if [[ -d "$cache/clips" ]]; then
      for set in "$cache/clips"/*/; do quietly run push "$(here "${set%/}")" "$there/clips/"; done
    fi
    run shell "df -h /sdcard | tail -1"
    echo "sent. Then: scripts/bench.sh open $2"
    ;;
  open)
    run shell "am force-stop com.retrobrax.vox.debug; am force-stop com.retrobrax.vox; am force-stop $app; am start -n $app/.BenchActivity >/dev/null"
    echo "Vox is closed: open it again after the measuring"
    ;;
  pull)
    out="$root/recordings/bench-$(date +%Y%m%d-%H%M%S)"
    mkdir -p "$out"
    quietly run pull "$there/report" "$(here "$out")"
    quietly run pull "$there/clips" "$(here "$out")"
    python3 -I "$root/scripts/bench-report.py" "$out"
    echo "$out"
    ;;
  remove) run uninstall "$app" ;;
  *) usage ;;
esac
