#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Plays speech through the app's two recognizers on a PC: does the wake phrase
trigger, and what does the command recognizer write.

Usage:
  listen-bench.py --lang <id> [options] FILE.wav [FILE.wav ...]
  listen-bench.py --lang <id> --voice VOICE.onnx [options] --say "abre o waze" [--say ...]
  listen-bench.py --list-phrases <id>

FILE.wav  16 kHz mono 16-bit, such as the app's diagnostic recordings (vox-*.wav;
          when the vox-*.txt next to it gives pre_roll_ms, the command
          recognizer starts there, after the wake phrase, as in the app)
--say     synthesizes the phrase with a Piper voice (pip install piper-tts) at
          three speeds, at full level and at -30 dB, both with road-like noise:
          a stand-in for a voice, not a measurement of one

For each input it prints:
  wake     whether the pack's wake phrases trigger (a grammar of the phrases +
           "[unk]", 100 ms at a time, matched as WakeWord.kt does) and what the
           grammar recognizer wrote
  command  the full-vocabulary recognizer's guesses, best first, as
           VoiceEngine asks for them (setMaxAlternatives)

Options:
  --model DIR         Vosk model (default app/src/main/assets/models/<id>/)
  --gain X            multiply the audio first (AutoGain.kt goes up to 8)
  --alternatives N    guesses to ask for (default 3, as VoiceEngine)

Needs the vosk Python package (docs/operations/TESTING.md, "Listening bench");
--say also needs piper-tts (which brings numpy). --list-phrases needs neither.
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
    return re.sub(r"[\W_]+", " ", text.lower()).strip()


def fold(text):
    out = []
    for c in clean(text):
        stripped = "".join(m for m in unicodedata.normalize("NFD", c) if unicodedata.category(m) != "Mn")
        out.append(stripped if len(stripped) == 1 else c)
    return "".join(out)


def pack_phrases(lang_id):
    """The wakePhrases of the LanguagePack whose id is lang_id."""
    for name in sorted(os.listdir(LANG_DIR)):
        if not name.endswith(".kt"):
            continue
        with open(os.path.join(LANG_DIR, name), encoding="utf-8") as f:
            src = f.read()
        if not re.search(r'override val id = "%s"' % re.escape(lang_id), src):
            continue
        m = re.search(r"override val wakePhrases = listOf\((.*?)\)", src, re.S)
        if not m:
            raise ValueError(f"{name}: no wakePhrases = listOf(...)")
        return re.findall(r'"((?:[^"\\]|\\.)*)"', m.group(1))
    raise ValueError(f"no language pack with id {lang_id} in {LANG_DIR}")


# --- audio --------------------------------------------------------------------

def read_wav(path):
    """(samples as bytes, command start in bytes) for a 16 kHz mono 16-bit WAV."""
    with wave.open(path, "rb") as w:
        fmt = (w.getnchannels(), w.getsampwidth(), w.getframerate(), w.getcomptype())
        if fmt != (1, 2, RATE, "NONE"):
            raise ValueError(f"{path}: need mono 16-bit {RATE} Hz PCM "
                             f"(ffmpeg -i {path} -ar {RATE} -ac 1 -sample_fmt s16 out.wav)")
        pcm = w.readframes(w.getnframes())
    start = 0
    notes = os.path.splitext(path)[0] + ".txt"
    if os.path.exists(notes):
        with open(notes, encoding="utf-8") as f:
            m = re.search(r"^pre_roll_ms: (\d+)$", f.read(), re.M)
        if m:
            start = int(m.group(1)) * RATE // 1000 * 2
    return pcm, start


def scale(pcm, gain):
    if gain == 1.0:
        return pcm
    import array
    a = array.array("h", pcm)
    if sys.byteorder != "little":
        a.byteswap()
    for i, v in enumerate(a):
        a[i] = max(-32768, min(32767, int(v * gain)))
    if sys.byteorder != "little":
        a.byteswap()
    return a.tobytes()


def synthesize(voice_path, text):
    """Yields (label, 16 kHz PCM bytes) variants of text spoken by a Piper voice."""
    import numpy as np
    from piper import PiperVoice
    from piper.config import SynthesisConfig

    voice = PiperVoice.load(voice_path)
    rng = np.random.default_rng(7)
    sr = voice.config.sample_rate
    taps = np.arange(-64, 65)
    cutoff = 7600 / sr
    lowpass = 2 * cutoff * np.sinc(2 * cutoff * taps) * np.hamming(len(taps))
    lowpass /= lowpass.sum()
    for speed in (0.9, 1.0, 1.15):
        chunks = voice.synthesize(text, SynthesisConfig(length_scale=speed))
        audio = np.concatenate([c.audio_int16_array for c in chunks]).astype(np.float64)
        audio = np.convolve(audio, lowpass, mode="same")
        t = np.arange(0, len(audio) / sr, 1 / RATE)
        audio = np.interp(t, np.arange(len(audio)) / sr, audio)
        audio = np.concatenate([np.zeros(RATE // 2), audio, np.zeros(RATE)])
        rumble = np.cumsum(rng.standard_normal(len(audio)))
        rumble -= np.convolve(rumble, np.ones(400) / 400, mode="same")
        rumble /= np.sqrt(np.mean(rumble ** 2)) + 1e-9
        for level, db in ((1.0, 0), (0.03, -30)):
            mixed = audio * level + rumble * 60
            pcm = np.clip(mixed, -32768, 32767).astype("<i2").tobytes()
            yield f"speed {speed}, {db} dB", pcm


# --- recognizers --------------------------------------------------------------

def wake(model, phrases, pcm):
    from vosk import KaldiRecognizer

    spoken = [clean(p) for p in phrases]
    folded = [fold(p) for p in spoken]
    rec = KaldiRecognizer(model, RATE, json.dumps(spoken + [UNKNOWN], ensure_ascii=False))
    heard = []
    for i in range(0, len(pcm), CHUNK * 2):
        if rec.AcceptWaveform(pcm[i:i + CHUNK * 2]):
            text = json.loads(rec.Result()).get("text", "")
        else:
            text = json.loads(rec.PartialResult()).get("partial", "")
        if text and text not in heard:
            heard.append(text)
        if any(f" {p} " in f" {fold(text)} " for p in folded):
            return True, heard
    return False, heard


def command(model, pcm, alternatives):
    from vosk import KaldiRecognizer

    rec = KaldiRecognizer(model, RATE)
    rec.SetMaxAlternatives(alternatives)
    results = []
    for i in range(0, len(pcm), CHUNK * 2):
        if rec.AcceptWaveform(pcm[i:i + CHUNK * 2]):
            results.append(json.loads(rec.Result()))
    results.append(json.loads(rec.FinalResult()))
    guesses = []
    for r in results:  # the app stops at the first non-empty result; later ones shown after "//"
        texts = [a.get("text", "") for a in r.get("alternatives", [r])]
        texts = [t for t in dict.fromkeys(texts) if t]
        if texts:
            guesses.append(" | ".join(texts))
    return " // ".join(guesses) or "(nothing)"


def main(argv):
    ap = argparse.ArgumentParser(description=__doc__.strip().splitlines()[0])
    ap.add_argument("--lang")
    ap.add_argument("--list-phrases", metavar="ID")
    ap.add_argument("--model")
    ap.add_argument("--voice")
    ap.add_argument("--say", action="append", default=[])
    ap.add_argument("--gain", type=float, default=1.0)
    ap.add_argument("--alternatives", type=int, default=3)
    ap.add_argument("files", nargs="*")
    args = ap.parse_args(argv)

    try:
        if args.list_phrases:
            print("\n".join(pack_phrases(args.list_phrases)))
            return 0
        if not args.lang or not (args.files or args.say):
            ap.error("--lang and FILE.wav or --say are required")
        if args.say and not args.voice:
            ap.error("--say needs --voice VOICE.onnx")
        phrases = pack_phrases(args.lang)
        inputs = []
        for path in args.files:
            pcm, start = read_wav(path)
            inputs.append((path, pcm, start))
    except ValueError as e:
        print(f"listen-bench: {e}", file=sys.stderr)
        return 2

    model_dir = args.model or os.path.join(ROOT, "app", "src", "main", "assets", "models", args.lang)
    if not os.path.isdir(model_dir):
        print(f"listen-bench: no model in {model_dir} (scripts/fetch-models.sh {args.lang})", file=sys.stderr)
        return 2
    try:
        from vosk import Model, SetLogLevel
    except ImportError:
        print("listen-bench: needs the vosk package (docs/operations/TESTING.md, \"Listening bench\")", file=sys.stderr)
        return 2
    SetLogLevel(-1)
    model = Model(model_dir)

    def report(title, pcm, start):
        pcm = scale(pcm, args.gain)
        woke, heard = wake(model, phrases, pcm)
        print(title)
        print(f"  wake:    {'yes' if woke else 'no '}  {' / '.join(heard) or '(nothing)'}")
        print(f"  command: {command(model, pcm[start:], args.alternatives)}")

    for path, pcm, start in inputs:
        report(path, pcm, start)
    for text in args.say:
        for label, pcm in synthesize(args.voice, text):
            report(f'"{text}"  [{label}]', pcm, 0)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
