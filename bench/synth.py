#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Makes the bench's synthetic clips: each phrase of phrases.txt said by Piper voices, with
cabin-like noise 5 dB under the voice. The same clips on the PC and on the unit tie the two
together; they stand in for a voice, they don't measure one.

Usage: synth.py OUT_DIR VOICE.onnx [VOICE.onnx ...]     (e.g. ~/.cache/vox-bench/clips/synthetic)

Needs piper-tts, which brings numpy (docs/operations/TESTING.md, "Listening bench").
"""
import os
import sys
import wave

RATE = 16000
SNR_DB = 5
PHRASES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "src", "main", "assets", "phrases.txt")


def main(argv):
    if len(argv) < 2:
        print(__doc__.strip(), file=sys.stderr)
        return 2
    import numpy as np
    from piper import PiperVoice

    out, voices = argv[0], argv[1:]
    os.makedirs(out, exist_ok=True)
    with open(PHRASES, encoding="utf-8") as f:
        phrases = [line.strip() for line in f if line.strip() and not line.startswith("#")]
    rng = np.random.default_rng(7)
    for path in voices:
        voice = PiperVoice.load(path)
        rate = voice.config.sample_rate
        taps = np.arange(-64, 65)
        cutoff = 7600 / rate
        lowpass = 2 * cutoff * np.sinc(2 * cutoff * taps) * np.hamming(len(taps))
        lowpass /= lowpass.sum()
        for i, line in enumerate(phrases):
            want, _, spelled = line.partition("|")
            said = np.concatenate([c.audio_int16_array for c in voice.synthesize(spelled or want)]).astype(float)
            said = np.convolve(said, lowpass, mode="same")
            said = np.interp(np.arange(0, len(said) / rate, 1 / RATE), np.arange(len(said)) / rate, said)
            loud = np.sqrt(np.mean(said ** 2))
            said = np.concatenate([np.zeros(RATE // 2), said, np.zeros(RATE // 2)])
            rumble = np.cumsum(rng.standard_normal(len(said)))
            rumble -= np.convolve(rumble, np.ones(400) / 400, mode="same")
            rumble /= np.sqrt(np.mean(rumble ** 2))
            noise = (0.8 * rumble + 0.6 * rng.standard_normal(len(said))) * loud / 10 ** (SNR_DB / 20)
            pcm = np.clip((said + noise) * 0.7, -32768, 32767).astype("<i2")
            name = os.path.join(out, f"{os.path.basename(path).split('.')[0]}-{i:02d}")
            with wave.open(name + ".wav", "wb") as w:
                w.setnchannels(1)
                w.setsampwidth(2)
                w.setframerate(RATE)
                w.writeframes(pcm.tobytes())
            with open(name + ".txt", "w", encoding="utf-8") as f:
                f.write(want)
    print(f"{len(phrases) * len(voices)} clips in {out}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
