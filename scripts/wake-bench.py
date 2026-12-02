#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Counts wake-word triggers in recordings, listening the way the app does (M3).

Usage:
  wake-bench.py --lang <id> [options] FILE.wav [FILE.wav ...]
  wake-bench.py --list-phrases <id>

Each file must be a 16 kHz, mono, 16-bit WAV (convert with
`ffmpeg -i in.m4a -ar 16000 -ac 1 -sample_fmt s16 out.wav`). It is fed to a
Vosk recognizer restricted to the language's wake phrases plus "[unk]",
100 ms at a time, as VoiceEngine does in WAKE mode, and every trigger is
reported under two policies:

  partial  what the app does today: a partial or final result containing a
           wake phrase triggers, then the recognizer resets
  final    only final results trigger (the M3 "require a final result"
           option); shows the wake words' lowest Vosk confidence

Options:
  --expect none   (default) the recordings hold no wake phrase: every trigger
                  is a false wake; prints false wakes per hour
  --expect wake   each recording holds the wake phrase: prints how many
                  recordings triggered, and lists the misses
  --model DIR     Vosk model (default app/src/main/assets/models/<id>/, from
                  scripts/fetch-models.sh)
  --phrase TEXT   try another wake phrase instead of the pack's (repeatable)
  --min-conf X    final policy: ignore triggers whose confidence is below X
  --cooldown S    seconds not listened to after a trigger, as the app spends
                  them taking the command and replying (default 5; 0 counts
                  every trigger)

Wake phrases come from the language pack (app/.../lang/*.kt), folded and
matched as WakeWord.kt does. Needs the vosk Python package
(docs/operations/TESTING.md, "False wakes"); everything else is stdlib.
"""
import argparse
import json
import os
import re
import sys
import unicodedata
import wave

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LANG_DIR = os.path.join(ROOT, "app", "src", "main", "java", "com", "retrobrax", "vox", "lang")
RATE = 16000
CHUNK = RATE // 10  # VoiceEngine reads 100 ms at a time
UNKNOWN = "[unk]"


# --- WakeWord.kt and TextNormalizer.kt, in Python -----------------------------

def clean(text):
    """Lowercase, anything but letters and digits turned into single spaces."""
    return re.sub(r"[\W_]+", " ", text.lower()).strip()


def fold(text):
    """clean() then accents removed, one character at a time."""
    out = []
    for c in clean(text):
        stripped = "".join(m for m in unicodedata.normalize("NFD", c) if unicodedata.category(m) != "Mn")
        out.append(stripped if len(stripped) == 1 else c)
    return "".join(out)


class WakeWord:
    def __init__(self, phrases):
        self.spoken = [p for p in (clean(p) for p in phrases) if p]
        if not self.spoken:
            raise ValueError("no wake phrase")
        self.folded = [fold(p) for p in self.spoken]
        self.words = {w for p in self.folded for w in p.split(" ")}

    @property
    def grammar_json(self):
        return json.dumps(self.spoken + [UNKNOWN], ensure_ascii=False)

    def heard_in(self, recognized):
        text = f" {fold(recognized)} "
        return any(f" {p} " in text for p in self.folded)


def pack_phrases(lang_id, lang_dir=LANG_DIR):
    """The wakePhrases of the LanguagePack whose id is lang_id."""
    for name in sorted(os.listdir(lang_dir)):
        if not name.endswith(".kt"):
            continue
        with open(os.path.join(lang_dir, name), encoding="utf-8") as f:
            src = f.read()
        if not re.search(r'override val id = "%s"' % re.escape(lang_id), src):
            continue
        m = re.search(r"override val wakePhrases = listOf\((.*?)\)", src, re.S)
        if not m:
            raise ValueError(f"{name}: no wakePhrases = listOf(...)")
        return re.findall(r'"((?:[^"\\]|\\.)*)"', m.group(1))
    raise ValueError(f"no language pack with id {lang_id} in {lang_dir}")


# --- audio --------------------------------------------------------------------

def open_wav(path):
    """An open wave reader, or ValueError saying what's wrong with the format."""
    w = wave.open(path, "rb")
    fmt = (w.getnchannels(), w.getsampwidth(), w.getframerate(), w.getcomptype())
    if fmt != (1, 2, RATE, "NONE"):
        w.close()
        raise ValueError(
            f"{path}: {fmt[0]} channel(s), {8 * fmt[1]}-bit, {fmt[2]} Hz; need mono 16-bit {RATE} Hz PCM "
            f"(ffmpeg -i {path} -ar {RATE} -ac 1 -sample_fmt s16 out.wav)"
        )
    return w


def clock(seconds):
    m, s = divmod(seconds, 60)
    return f"{int(m)}:{s:04.1f}"


class Trigger:
    def __init__(self, at, text, conf=None):
        self.at, self.text, self.conf = at, text, conf

    def __str__(self):
        conf = "" if self.conf is None else f" conf {self.conf:.2f}"
        return f'{clock(self.at)} "{self.text}"{conf}'


class Policy:
    """One wake recognizer; after a trigger it skips `cooldown` seconds, then resets (back to WAKE mode)."""

    def __init__(self, recognizer, cooldown):
        self.rec, self.cooldown = recognizer, cooldown
        self.deaf_until = -1.0
        self.triggers = []

    def deaf(self, at):
        if at <= self.deaf_until:
            return True
        if self.deaf_until >= 0:
            self.rec.Reset()
            self.deaf_until = -1.0
        return False

    def fire(self, trigger):
        self.triggers.append(trigger)
        self.rec.Reset()
        self.deaf_until = trigger.at + self.cooldown


def listen(vosk, model, wake, path, min_conf, cooldown):
    """(duration in seconds, partial-policy triggers, final-policy triggers, final triggers below min_conf)."""
    partial = Policy(vosk.KaldiRecognizer(model, RATE, wake.grammar_json), cooldown)
    final = Policy(vosk.KaldiRecognizer(model, RATE, wake.grammar_json), cooldown)
    final.rec.SetWords(True)
    low = []

    def judge_final(result, at):
        r = json.loads(result)
        text = r.get("text", "")
        if not wake.heard_in(text):
            return
        confs = [w["conf"] for w in r.get("result", []) if fold(w.get("word", "")) in wake.words]
        t = Trigger(at, text, min(confs) if confs else None)
        if t.conf is not None and t.conf < min_conf:
            low.append(t)
        else:
            final.fire(t)

    with open_wav(path) as w:
        frames = 0
        while True:
            data = w.readframes(CHUNK)
            if not data:
                break
            frames += len(data) // 2
            at = frames / RATE
            if not partial.deaf(at):
                done = partial.rec.AcceptWaveform(data)
                r = json.loads(partial.rec.Result() if done else partial.rec.PartialResult())
                text = r.get("text", r.get("partial", ""))
                if wake.heard_in(text):
                    partial.fire(Trigger(at, text))
            if not final.deaf(at) and final.rec.AcceptWaveform(data):
                judge_final(final.rec.Result(), at)
        # The app never flushes in WAKE mode; a recording can end mid-utterance, so the final policy does.
        if not final.deaf(frames / RATE):
            judge_final(final.rec.FinalResult(), frames / RATE)
    return frames / RATE, partial.triggers, final.triggers, low


def main(argv):
    ap = argparse.ArgumentParser(add_help=False)
    ap.add_argument("-h", "--help", action="store_true")
    ap.add_argument("--list-phrases", metavar="ID")
    ap.add_argument("--lang")
    ap.add_argument("--model")
    ap.add_argument("--phrase", action="append")
    ap.add_argument("--expect", choices=("none", "wake"), default="none")
    ap.add_argument("--min-conf", type=float, default=0.0)
    ap.add_argument("--cooldown", type=float, default=5.0)
    ap.add_argument("files", nargs="*")
    args = ap.parse_args(argv[1:])

    if args.help:
        print(__doc__.strip())
        return 0
    try:
        if args.list_phrases:
            print("\n".join(pack_phrases(args.list_phrases)))
            return 0
        if not args.lang or not args.files:
            print(__doc__.strip(), file=sys.stderr)
            return 2
        wake = WakeWord(args.phrase or pack_phrases(args.lang))
        model_dir = args.model or os.path.join(ROOT, "app", "src", "main", "assets", "models", args.lang)
        if not os.path.isdir(model_dir):
            raise ValueError(f"no model at {model_dir} (scripts/fetch-models.sh {args.lang}, or --model DIR)")
        for path in args.files:
            open_wav(path).close()  # every format problem before the slow part
    except (ValueError, OSError, wave.Error) as e:
        print(f"error: {e}", file=sys.stderr)
        return 2

    try:
        import vosk
    except ImportError:
        print("error: needs the vosk Python package (docs/operations/TESTING.md, \"False wakes\")", file=sys.stderr)
        return 2
    vosk.SetLogLevel(-1)
    model = vosk.Model(model_dir)

    print(f"{args.lang}: {' / '.join(wake.spoken)} · model {os.path.basename(os.path.normpath(model_dir))}"
          f" · cooldown {args.cooldown:g} s")
    total, results = 0.0, []
    for path in args.files:
        seconds, partial, final, low = listen(vosk, model, wake, path, args.min_conf, args.cooldown)
        total += seconds
        results.append((path, partial, final))
        print(f"\n{path} ({clock(seconds)})")
        print(f"  partial: {len(partial)}" + "".join(f"\n    {t}" for t in partial))
        print(f"  final:   {len(final)}" + "".join(f"\n    {t}" for t in final))
        if low:
            print(f"  final, below --min-conf {args.min_conf}: {len(low)}" + "".join(f"\n    {t}" for t in low))

    print()
    if args.expect == "none":
        hours = total / 3600
        for policy, idx in (("partial", 1), ("final", 2)):
            n = sum(len(r[idx]) for r in results)
            rate = f"{n / hours:.1f}/hour" if hours > 0 else "n/a"
            print(f"False wakes, {policy}: {n} in {clock(total)} ({rate})")
    else:
        for policy, idx in (("partial", 1), ("final", 2)):
            missed = [r[0] for r in results if not r[idx]]
            print(f"Woke, {policy}: {len(results) - len(missed)}/{len(results)}" + (f"; missed {', '.join(missed)}" if missed else ""))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
