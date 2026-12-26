#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
#
# Tests for the CI, release and tooling scripts. Offline, no install beyond bash, git
# and python3. Run by verify.yml and scripts/ci-local.sh.
set -uo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
s="$root/scripts"
pass=0
fail=0

ok() {   # ok <name> <command...>: expects exit 0
  local name="$1"; shift
  if "$@" >/dev/null 2>&1; then pass=$((pass + 1)); else fail=$((fail + 1)); echo "FAIL (expected success): $name"; fi
}
ko() {   # ko <name> <command...>: expects a non-zero exit
  local name="$1"; shift
  if "$@" >/dev/null 2>&1; then fail=$((fail + 1)); echo "FAIL (expected failure): $name"; else pass=$((pass + 1)); fi
}
eq() {   # eq <name> <expected> <actual>
  if [[ "$2" == "$3" ]]; then pass=$((pass + 1)); else fail=$((fail + 1)); echo "FAIL: $1: expected [$2], got [$3]"; fi
}

# --- check-subjects.sh --------------------------------------------------------
ok "plain type" "$s/check-subjects.sh" "feat: wake word"
ok "type with scope" "$s/check-subjects.sh" "fix(nlu): parse cento e vinte"
ok "breaking" "$s/check-subjects.sh" "feat(release)!: new signing key"
ok "merge subject" "$s/check-subjects.sh" "Merge branch 'main' into x"
ko "no type" "$s/check-subjects.sh" "Add wake word"
ko "unknown type" "$s/check-subjects.sh" "feature: wake word"
ko "uppercase scope" "$s/check-subjects.sh" "fix(NLU): x"
ko "no space" "$s/check-subjects.sh" "fix:x"
ko "too long" "$s/check-subjects.sh" "fix: $(printf 'x%.0s' {1..100})"
ok "stdin, all good" bash -c "printf 'feat: a\nfix(b): c\n' | '$s/check-subjects.sh'"
ko "stdin, one bad" bash -c "printf 'feat: a\nbad subject\n' | '$s/check-subjects.sh'"
msg=$(mktemp)
printf '# comment\n\ndocs(readme): first run\n\nbody\n' > "$msg"
ok "--file skips comments and blank lines" "$s/check-subjects.sh" --file "$msg"
printf 'oops\n' > "$msg"
ko "--file bad" "$s/check-subjects.sh" --file "$msg"
rm -f "$msg"

# --- ci-changes.sh ------------------------------------------------------------
eq "docs only" "code=false" "$(printf 'docs/HISTORY.md\nREADME.md\n' | "$s/ci-changes.sh")"
eq "code" "code=true" "$(printf 'README.md\napp/build.gradle.kts\n' | "$s/ci-changes.sh")"
eq "workflow is code" "code=true" "$(printf '.github/workflows/ci.yml\n' | "$s/ci-changes.sh")"
eq "nothing" "code=false" "$(printf '' | "$s/ci-changes.sh")"
eq "--all" "code=true" "$("$s/ci-changes.sh" --all)"

# --- release-plan.sh ----------------------------------------------------------
repo=$(mktemp -d)
(
  cd "$repo" || exit 1
  git init -q -b main
  git config user.email t@example.invalid
  git config user.name test
  printf 'versionName=0.0.0\n' > version.properties
  git add . && git commit -qm "chore: start"
) || { echo "FAIL: temp repo"; exit 1; }
plan() { (cd "$repo" && "$s/release-plan.sh" "$@"); }
first=$(git -C "$repo" rev-parse HEAD)

eq "0.0.0 never" "release=false" "$(plan --github --branch main | head -1)"
printf 'versionName=0.1.0\n' > "$repo/version.properties"
git -C "$repo" commit -qam "chore(release): 0.1.0"
eq "bumped on main" "release=true" "$(plan --github --branch main --before "$first" | head -1)"
eq "version" "version=0.1.0" "$(plan --github --branch main | sed -n 2p)"
eq "tag" "tag=v0.1.0" "$(plan --github --branch main | sed -n 3p)"
eq "not main" "release=false" "$(plan --github --branch feature | head -1)"
second=$(git -C "$repo" rev-parse HEAD)
echo "# note" >> "$repo/version.properties"
git -C "$repo" commit -qam "docs: note"
eq "push without a version change" "release=false" "$(plan --github --branch main --before "$second" | head -1)"
eq "manual run (no --before)" "release=true" "$(plan --github --branch main | head -1)"
git -C "$repo" tag v0.1.0
eq "already tagged" "release=false" "$(plan --github --branch main | head -1)"
printf 'versionName=1.2\n' > "$repo/version.properties"
ko "bad version" plan --branch main
rm -rf "$repo"

# --- check-vocab.py (a synthetic OpenFst symbol table) -------------------------
model=$(mktemp -d)
mkdir -p "$model/graph"
python3 -I - "$model/graph/Gr.fst" <<'EOF'
import struct, sys
words = ["<eps>", "ei", "vox", "música"]
out = b"junk" + struct.pack("<i", 2125658996)
name = b"words.txt"
out += struct.pack("<i", len(name)) + name + struct.pack("<q", len(words)) + struct.pack("<q", len(words))
for i, w in enumerate(words):
    b = w.encode()
    out += struct.pack("<i", len(b)) + b + struct.pack("<q", i)
open(sys.argv[1], "wb").write(out)
EOF
ok "vocab has words" python3 -I "$s/check-vocab.py" "$model" ei vox música
ko "vocab missing word" python3 -I "$s/check-vocab.py" "$model" hey vox
ko "no model" python3 -I "$s/check-vocab.py" "$model/nope" vox
rm -rf "$model"

# --- listen-bench.py (what runs without Vosk) ---------------------------------
eq "listen-bench: pack wake phrases" "oi vox,ok vox,ei vox,hei vox" \
  "$(python3 -I "$s/listen-bench.py" --list-phrases pt-BR | paste -sd, -)"
ko "listen-bench: unknown language" python3 -I "$s/listen-bench.py" --list-phrases xx-XX
ko "listen-bench: nothing to play" python3 -I "$s/listen-bench.py" --lang pt-BR
ko "listen-bench: --say without a voice" python3 -I "$s/listen-bench.py" --lang pt-BR --say "oi vox"
wav=$(mktemp --suffix=.wav)
python3 -I - "$wav" <<'EOF'
import sys, wave
with wave.open(sys.argv[1], "wb") as w:
    w.setnchannels(1); w.setsampwidth(2); w.setframerate(8000); w.writeframes(b"\0\0" * 800)
EOF
ko "listen-bench: 8 kHz WAV refused" python3 -I "$s/listen-bench.py" --lang pt-BR "$wav"
rm -f "$wav"

# --- bench.sh, bench-report.py, bench-models.txt (no unit, no network) --------
ko "bench: no step" "$s/bench.sh"
ko "bench: a step without a unit" "$s/bench.sh" send
ko "bench-report: no folder" python3 -I "$s/bench-report.py" "$s/nope"
eq "bench-models: every line whole" "" \
  "$(awk '!/^#/ && NF && (NF != 4 || $4 !~ /^[0-9a-f]{64}$/ || $3 !~ /^(sherpa-onnx-|hf:.+@[0-9a-f]{40}$)/)' "$s/bench-models.txt")"

# --- wake-bench.py (no vosk needed: phrases, matching, argument and file checks)
eq "pack phrases pt-BR" "oi vox,ok vox,ei vox,hei vox" "$(python3 -I "$s/wake-bench.py" --list-phrases pt-BR | paste -sd,)"
eq "pack phrases en-US" "hey vox,ok vox,okay vox" "$(python3 -I "$s/wake-bench.py" --list-phrases en-US | paste -sd,)"
ko "unknown pack" python3 -I "$s/wake-bench.py" --list-phrases xx
ko "no files" python3 -I "$s/wake-bench.py" --lang pt-BR
# Same cases as WakeWordTest.kt, so the Python copy keeps matching the app.
ok "matches like WakeWord.kt" python3 -I -B - "$s/wake-bench.py" <<'EOF'
import importlib.util, sys
spec = importlib.util.spec_from_file_location("wake_bench", sys.argv[1])
wb = importlib.util.module_from_spec(spec)
spec.loader.exec_module(wb)
pt, en = wb.WakeWord(wb.pack_phrases("pt-BR")), wb.WakeWord(wb.pack_phrases("en-US"))
assert pt.grammar_json == '["oi vox", "ok vox", "ei vox", "hei vox", "[unk]"]', pt.grammar_json
assert pt.heard_in("ei vox") and pt.heard_in("[unk] ok vox") and en.heard_in("Hey, Vox!")
assert not en.heard_in("[unk]") and not en.heard_in("hey voxel") and not pt.heard_in("")
assert wb.fold("Legião Urbana") == "legiao urbana" and wb.WakeWord(["Hé VÓX"]).heard_in("he vox")
assert pt.words == {"oi", "ei", "hei", "ok", "vox"}
try:
    wb.WakeWord([" "])
    raise SystemExit("blank phrase accepted")
except ValueError:
    pass
EOF
wav=$(mktemp -d)
python3 -I - "$wav" <<'EOF'
import sys, wave
for name, channels, rate in (("good", 1, 16000), ("stereo", 2, 16000), ("rate", 1, 44100)):
    with wave.open(f"{sys.argv[1]}/{name}.wav", "wb") as w:
        w.setnchannels(channels)
        w.setsampwidth(2)
        w.setframerate(rate)
        w.writeframes(bytes(2 * channels * 1600))
EOF
ko "stereo wav refused" python3 -I "$s/wake-bench.py" --lang pt-BR --model "$wav" "$wav/stereo.wav"
ko "44.1 kHz wav refused" python3 -I "$s/wake-bench.py" --lang pt-BR --model "$wav" "$wav/rate.wav"
ko "missing model" python3 -I "$s/wake-bench.py" --lang pt-BR --model "$wav/nope" "$wav/good.wav"
rm -rf "$wav"

echo "scripts: $pass passed, $fail failed"
[[ "$fail" == 0 ]]
