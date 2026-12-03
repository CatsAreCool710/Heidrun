"""Checks each vibration against its sound, as the file plays it.

For every sound it finds the bursts in the audio, in 5 ms steps, smoothed over 20 ms so the
jitter in a noise burst isn't counted as separate hits, and lays them beside the pulses of the
sound's vibration in HapticPatterns.kt. It warns where the vibration has fewer pulses than the
sound has separate bursts, as notice's four would lose their machine-gun feel, or runs on well
past the sound. render_heidrun_sounds.py runs it after writing the vibrations; it also runs alone:

    python tools/sounds/check_haptics.py app/src/main/res/raw
"""
import pathlib
import re
import sys
import wave

import numpy as np

HERE = pathlib.Path(__file__).resolve().parent
KOTLIN = HERE.parent.parent / "app/src/main/java/fail/terrible/dev/heidrun/HapticPatterns.kt"
STEP = 0.005


def bursts(path):
    """(start ms, end ms) of each stretch within 24 dB of the loudest, split at dips of 12 dB."""
    with wave.open(str(path)) as w:
        rate = w.getframerate()
        s = np.frombuffer(w.readframes(w.getnframes()), "<i2").astype(float) / 32768
    win = int(rate * STEP)
    n = len(s) // win
    db = 20 * np.log10(np.sqrt((s[: n * win].reshape(n, win) ** 2).mean(axis=1)) + 1e-7)
    db = np.convolve(db, np.ones(4) / 4, mode="same")
    loud = db > db.max() - 24
    out, i = [], 0
    while i < n:
        if not loud[i]:
            i += 1
            continue
        j, start, peak = i, i, db[i]
        while j < n and (loud[j] or loud[j + 1:j + 4].any()):
            peak = max(peak, db[j])
            if db[j] < peak - 12 and j + 3 < n and db[j + 3] > db[j] + 9:
                out.append((start * 5, j * 5))
                start, peak = j + 1, db[j + 1]
            j += 1
        out.append((start * 5, j * 5))
        i = j + 1
    return [(a, b) for a, b in out if b - a >= 10], len(s) / rate * 1000


def vibrations():
    """Each sound's pulses as (start ms, ms, kind), from HapticPatterns.kt."""
    out = {}
    for name, body in re.findall(r"AppSound\.(\w+) -> listOf\((.*)\)", KOTLIN.read_text(encoding="utf-8")):
        at, pulses = 0, []
        for ms, gap, kind in re.findall(r"Pulse\((\d+), [\d.]+f, (\d+), p\.(\w+)\)", body):
            pulses.append((at, int(ms), kind))
            at += int(ms) + int(gap)
        out[name] = pulses
    return out


def main(folder):
    warnings = 0
    for name, pulses in vibrations().items():
        path = pathlib.Path(folder) / f"snd_{name.lower()}.wav"
        if not path.exists():
            continue
        found, length = bursts(path)
        ends = pulses[-1][0] + pulses[-1][1] if pulses else 0
        notes = []
        if len(pulses) < len(found):
            notes.append(f"{len(found)} bursts but {len(pulses)} pulses")
        if ends > length + 300:
            notes.append(f"vibrates {ends:.0f} ms, sound {length:.0f} ms")
        warnings += bool(notes)
        sound = ", ".join(f"{a}-{b}" for a, b in found)
        feel = ", ".join(f"{k}@{a}" for a, _, k in pulses)
        print(f"{name:16s} sound {sound:34s} feel {feel}" + (f"   ! {'; '.join(notes)}" if notes else ""))
    print(f"{warnings} to look at")


if __name__ == "__main__":
    main(sys.argv[1])
