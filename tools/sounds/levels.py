"""Prints peak and active RMS (dBFS) of each 16-bit mono WAV. Arg 1: folder. Arg 2 (optional): 'apply'
with a target RMS in dBFS (arg 3) and peak ceiling (arg 4), rewriting each file at that loudness."""
import math
import pathlib
import struct
import sys
import wave

folder = pathlib.Path(sys.argv[1])


def read(p):
    with wave.open(str(p)) as w:
        n = w.getnframes()
        rate = w.getframerate()
        data = struct.unpack("<%dh" % n, w.readframes(n))
    return rate, [x / 32768 for x in data]


def highpass(s, rate, fc=400.0):
    """A second-order (biquad) high-pass, roughly what a phone speaker cuts."""
    w = 2 * math.pi * fc / rate
    q = 0.7071
    alpha = math.sin(w) / (2 * q)
    cw = math.cos(w)
    b0, b1, b2 = (1 + cw) / 2, -(1 + cw), (1 + cw) / 2
    a0, a1, a2 = 1 + alpha, -2 * cw, 1 - alpha
    b0, b1, b2, a1, a2 = b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0
    out, x1, x2, y1, y2 = [], 0.0, 0.0, 0.0, 0.0
    for x in s:
        y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        out.append(y)
        x2, x1, y2, y1 = x1, x, y1, y
    return out


def phone(s, rate):
    return highpass(highpass(s, rate), rate)


# How much louder than the target a sound may play across the full range, as headphones play it:
# about where message and mention, low sweeps, sit.
HEADPHONE_ROOM = 5.0


def stats(s, rate, weighted=False):
    """Peak and active RMS in dBFS. weighted: "phone" as a phone speaker plays it; "both" that, or
    the full range, as headphones play it, less [HEADPHONE_ROOM], whichever is louder, so a sound
    with real bass, as quit, doesn't boom in headphones."""
    if weighted == "both":
        pk, full = stats(s, rate)
        _, ph = stats(s, rate, weighted="phone")
        return pk, max(ph, full - HEADPHONE_ROOM)
    peak = max(abs(x) for x in s)
    if weighted:
        s = phone(s, rate)
    # Active RMS: 20 ms windows louder than 40 dB below the peak, so silence and tails don't count.
    win = int(rate * 0.02)
    gate = max(abs(x) for x in s) * 0.01
    acc, cnt = 0.0, 0
    for i in range(0, len(s) - win, win):
        chunk = s[i:i + win]
        r = math.sqrt(sum(x * x for x in chunk) / win)
        if r > gate:
            acc += r * r
            cnt += 1
    rms = math.sqrt(acc / cnt) if cnt else 0.0
    db = lambda v: 20 * math.log10(v) if v > 0 else -120
    return db(peak), db(rms)


def write(p, rate, s):
    with wave.open(str(p), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(rate)
        w.writeframes(b"".join(struct.pack("<h", max(-32767, min(32767, int(round(x * 32767))))) for x in s))


files = sorted(folder.glob("snd_*.wav"))
# "phone" as the last argument measures loudness as a phone speaker plays it; "both" that, kept
# within HEADPHONE_ROOM of the target across the full range, as headphones play it.
WEIGHTED = sys.argv[-1] if sys.argv[-1] in ("phone", "both") else False
apply = len(sys.argv) > 2 and sys.argv[2] == "apply"
target = float(sys.argv[3]) if apply else None
ceiling = float(sys.argv[4]) if apply else None
for f in files:
    rate, s = read(f)
    pk, rms = stats(s, rate, weighted=WEIGHTED)
    if apply:
        # Bring the sound to the target loudness. Peaks that would pass the ceiling are rounded
        # off by a soft limiter (tanh), which costs a little loudness, so repeat a few times.
        c = 10 ** (ceiling / 20)
        src = s
        gain = target - rms
        for _ in range(8):
            g = 10 ** (gain / 20)
            out = [c * math.tanh(x * g / c) for x in src]
            _, r2 = stats(out, rate, weighted=WEIGHTED)
            if abs(r2 - target) < 0.1:
                break
            gain += target - r2
        s = out
        write(f, rate, s)
        pk2, rms2 = stats(s, rate, weighted=WEIGHTED)
        print(f"{f.name:22} peak {pk2:6.1f}  rms {rms2:6.1f}  (gain {gain:+.1f} dB)")
    else:
        print(f"{f.name:22} peak {pk:6.1f}  rms {rms:6.1f}  crest {pk - rms:5.1f}")
