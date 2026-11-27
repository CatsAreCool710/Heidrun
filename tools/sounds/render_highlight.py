"""Renders snd_highlight, the sound for a highlight word, in irssi-sound's style.

irssi-sound has one sound for irssi's hilight, which Heydrun keeps for your nick being
mentioned (snd_mention: one half-second triangle sweep between A3 and D3, with its octave).
A highlight word gets this relative of it instead, so the two can be told apart by ear: two
quick rising triangle chirps, D4 to A4 with the octave above, the second a fourth higher.
Plain Python, so it builds without SoX:

    python tools/sounds/render_highlight.py app/src/main/res/raw
    python tools/sounds/levels.py app/src/main/res/raw apply -14 -1 phone
"""
import math
import pathlib
import struct
import sys
import wave

RATE = 44100


def tri(phase):
    """A triangle wave, -1 to 1, for a phase in cycles."""
    p = phase % 1.0
    return 4 * p - 1 if p < 0.5 else 3 - 4 * p


def chirp(f0, f1, dur):
    """A triangle sweep from f0 to f1 Hz (exponential, as SoX's f0:f1), with its octave."""
    n = int(dur * RATE)
    out, ph1, ph2 = [], 0.0, 0.0
    for i in range(n):
        t = i / n
        f = f0 * (f1 / f0) ** t
        ph1 += f / RATE
        ph2 += 2 * f / RATE
        # Half-sine fades in and out, as SoX's "fade h".
        env = math.sin(math.pi * min(1.0, t / 0.15) / 2) * math.sin(math.pi * min(1.0, (1 - t) / 0.4) / 2)
        out.append(env * (0.6 * tri(ph1) + 0.4 * tri(ph2)))
    return out


def lowpass(s, fc=3000.0):
    """One-pole low-pass, softening the edge as Heydrun's other sounds are."""
    a = math.exp(-2 * math.pi * fc / RATE)
    y, out = 0.0, []
    for x in s:
        y = (1 - a) * x + a * y
        out.append(y)
    return out


def main(folder):
    d4, a4, g4, d5 = 293.66, 440.0, 392.0, 587.33
    s = chirp(d4, a4, 0.11) + [0.0] * int(0.04 * RATE) + chirp(g4, d5, 0.14)
    s = lowpass(s)
    peak = max(abs(x) for x in s) or 1.0
    s = [x / peak * 10 ** (-3 / 20) for x in s]  # norm -3, as the SoX recipes
    path = pathlib.Path(folder) / "snd_highlight.wav"
    with wave.open(str(path), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(b"".join(struct.pack("<h", int(max(-1.0, min(1.0, x)) * 32767)) for x in s))
    print(path.name, path.stat().st_size)


if __name__ == "__main__":
    main(sys.argv[1])
