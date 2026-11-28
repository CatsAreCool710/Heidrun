"""Renders snd_reacted and snd_own_reaction, the sounds for reactions.

Someone reacting to your message gets two soft plucked bell tones a fifth apart, rising, E5
then B5 overlapping it: bright and brief, unlike the triangle chirps of mentions and highlight
words, so a reaction is told from a message by ear. Your own reaction is one shorter pluck, A4,
as your own messages' sounds are quieter relatives of the others'. Plain Python, so it builds
without SoX:

    python tools/sounds/render_reactions.py <folder>
    python tools/sounds/levels.py <folder> apply -14 -1 phone
"""
import math
import pathlib
import struct
import sys
import wave

RATE = 44100


def pluck(f, dur, decay):
    """A plucked bell tone at f Hz: the fundamental with a soft octave and twelfth, dying away."""
    n = int(dur * RATE)
    out = []
    for i in range(n):
        t = i / RATE
        # A 4 ms rise, so it starts without a click, then an exponential fall.
        env = min(1.0, t / 0.004) * math.exp(-t / decay)
        out.append(env * (0.7 * math.sin(2 * math.pi * f * t)
                          + 0.2 * math.sin(2 * math.pi * 2 * f * t)
                          + 0.1 * math.sin(2 * math.pi * 3 * f * t)))
    return out


def mix(a, b, offset):
    """[b] laid over [a], starting [offset] seconds in."""
    start = int(offset * RATE)
    out = a + [0.0] * max(0, start + len(b) - len(a))
    for i, x in enumerate(b):
        out[start + i] += x
    return out


def write(folder, name, s):
    peak = max(abs(x) for x in s) or 1.0
    s = [x / peak * 10 ** (-3 / 20) for x in s]  # norm -3, as the other recipes
    path = pathlib.Path(folder) / name
    with wave.open(str(path), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(b"".join(struct.pack("<h", int(max(-1.0, min(1.0, x)) * 32767)) for x in s))
    print(path.name, path.stat().st_size)


def main(folder):
    e5, b5, a4 = 659.25, 987.77, 440.0
    write(folder, "snd_reacted.wav", mix(pluck(e5, 0.3, 0.07), pluck(b5, 0.28, 0.08), 0.07))
    write(folder, "snd_own_reaction.wav", pluck(a4, 0.15, 0.04))


if __name__ == "__main__":
    main(sys.argv[1])
