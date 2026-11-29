"""Renders Heydrun's own sounds in irssi-sound's style, and writes every sound's vibration.

irssi-sound (storm/irssi-sound, by Jeremiah Ticket and Storm Dragon, WTFPL) builds every sound
from four textures, each with its own meaning, and Heydrun's own sounds use the same four:

- Two triangle tones a step apart, as join and part: someone or something arriving or leaving.
  Connected, disconnected and file offers.
- Triangle sweeps with a quieter copy two octaves up, as message, action and mention: something
  said or changed. Nick and topic changes, highlight words, typing, and your status in a channel.
- Plucked strings in quick runs through a phaser, as private messages: something for you.
  The notify list, invites, reactions, your account and memos.
- Pink noise through reverb and overdrive, sped up into knocks, as quit and notice: the server,
  or a door shut. Being kicked or banned, a locked channel, a netsplit and knocking.

Each sound is a short score of those notes, and the same score gives its vibration, so what you
feel follows what you hear: a tone or knock is a thud, a pluck a click, a run of plucks a spin, a
sweep a rise or a fall, and a note higher or lower than the last one rises or falls. irssi-sound's
own sounds are rendered by render_irssi_sounds.sh; their vibrations are written out here.

Needs numpy and scipy (pip install numpy scipy). It levels its sounds with levels.py as the rest
are, frequent ones 4 dB quieter, and writes the vibrations to HapticPatterns.kt:

    python tools/sounds/render_heydrun_sounds.py app/src/main/res/raw
"""
import pathlib
import shutil
import subprocess
import sys
import tempfile
import wave

import numpy as np
from scipy.signal import butter, lfilter

RATE = 44100
HERE = pathlib.Path(__file__).resolve().parent
KOTLIN = HERE.parent.parent / "app/src/main/java/fail/terrible/dev/heydrun/HapticPatterns.kt"
RNG = np.random.default_rng(7)  # the same noise every time, so a rebuild changes nothing


def note(name):
    """A note's frequency, as SoX names them: C4, F#3, Bb5."""
    steps = {"C": -9, "D": -7, "E": -5, "F": -4, "G": -2, "A": 0, "B": 2}[name[0]]
    rest = name[1:]
    if rest[0] == "#":
        steps, rest = steps + 1, rest[1:]
    elif rest[0] == "b":
        steps, rest = steps - 1, rest[1:]
    return 440.0 * 2 ** ((steps + 12 * (int(rest) - 4)) / 12)


def times(dur):
    return np.arange(int(round(dur * RATE))) / RATE


# ── SoX's pieces ────────────────────────────────────────────────────────────────────────────

def tri(f0, f1, dur):
    """SoX's synth tri, swept linearly from f0 to f1."""
    t = times(dur)
    f = f0 + (f1 - f0) * t / dur
    return 2 / np.pi * np.arcsin(np.sin(2 * np.pi * np.cumsum(f) / RATE))


def pluck(f, dur):
    """SoX's synth pl: a plucked string (Karplus-Strong), bright at first and dying away."""
    n = int(round(dur * RATE))
    period = max(2, int(round(RATE / f)))
    y = np.zeros(n + period + 1)
    burst = RNG.uniform(-1, 1, period + 1)
    y[:period + 1] = burst - burst.mean()  # no offset, which the string would hold forever
    for start in range(period + 1, len(y), period):
        idx = np.arange(start, min(start + period, len(y)))
        y[idx] = 0.996 * 0.5 * (y[idx - period] + y[idx - period - 1])
    return y[:n] * np.minimum(1, times(dur) / 0.002)


def pink(dur):
    """Pink noise, as synth pinknoise."""
    n = int(round(dur * RATE))
    spectrum = np.fft.rfft(RNG.standard_normal(n))
    f = np.fft.rfftfreq(n, 1 / RATE)
    spectrum[1:] /= np.sqrt(f[1:])
    spectrum[0] = 0
    s = np.fft.irfft(spectrum, n)
    return s / np.abs(s).max()


def highpass(s, fc, order=2):
    b, a = butter(order, fc / (RATE / 2), "high")
    return lfilter(b, a, s)


def lowpass(s, fc, order=2):
    b, a = butter(order, fc / (RATE / 2), "low")
    return lfilter(b, a, s)


def fade_h(s, fade_in, stop, fade_out):
    """SoX's fade h: half-sine in over fade_in, cut at stop, half-sine out over fade_out before it."""
    s = s[:int(round(stop * RATE))].copy()
    t = times(len(s) / RATE)
    if fade_in > 0:
        s *= np.where(t < fade_in, np.sin(np.pi / 2 * t / fade_in), 1)
    if fade_out > 0:
        left = stop - t
        s *= np.where(left < fade_out, np.sin(np.pi / 2 * np.clip(left / fade_out, 0, 1)), 1)
    return s


def fade_p(s, stop, fade_out):
    """SoX's fade p: an inverted parabola out over fade_out, cut at stop."""
    s = s[:int(round(stop * RATE))].copy()
    left = stop - times(len(s) / RATE)
    x = np.clip(left / fade_out, 0, 1)
    return s * np.where(left < fade_out, 1 - (1 - x) ** 2, 1)


def pad(s, after):
    return np.concatenate([s, np.zeros(int(round(after * RATE)))])


def phaser(s, gain_in=0.4, gain_out=0.74, delay_ms=3.0, decay=0.4, speed=0.5):
    """SoX's phaser at its defaults: a short delay swept by a sine, fed back."""
    max_d = int(delay_ms * RATE / 1000)
    buf = np.zeros(max_d + 2)
    out = np.empty_like(s)
    mod = (1 - np.cos(2 * np.pi * speed * times(len(s) / RATE))) / 2 * max_d
    w = 0
    for i, x in enumerate(s):
        d = int(mod[i])
        delayed = buf[(w - d) % len(buf)]
        v = x * gain_in + delayed * decay
        buf[w] = v
        w = (w + 1) % len(buf)
        out[i] = v * gain_out
    return out


def reverb(s, wet=0.5):
    """SoX's reverb, roughly: Schroeder's four combs and two all-passes."""
    out = np.zeros_like(s)
    for ms, g in ((29.7, 0.77), (37.1, 0.75), (41.1, 0.73), (43.7, 0.71)):
        d = int(ms * RATE / 1000)
        a = np.zeros(d + 1)
        a[0], a[d] = 1, -g
        out += lfilter([1], a, s)
    for ms, g in ((5.0, 0.7), (1.7, 0.7)):
        d = int(ms * RATE / 1000)
        b = np.zeros(d + 1)
        b[0], b[d] = -g, 1
        a = np.zeros(d + 1)
        a[0], a[d] = 1, -g
        out = lfilter(b, a, out)
    return s * (1 - wet) + out / 4 * wet


def overdrive(s, gain_db=20):
    return np.tanh(s * 10 ** (gain_db / 20))


def riaa(s):
    """SoX's riaa: a record's playback curve, bass up and treble down."""
    return lowpass(s, 1000, 1)


def speed(s, k):
    """SoX's speed: k times faster and higher."""
    return np.interp(np.arange(0, len(s), k), np.arange(len(s)), s)


def norm(s, db=-3.0):
    peak = np.abs(s).max() or 1.0
    return s / peak * 10 ** (db / 20)


def noise_knock(k, level_db=-20):
    """irssi-sound's own notice: a pink noise burst through reverb, overdrive and riaa, sped up k times."""
    s = norm(fade_h(pink(1.0), 0, 1, 1), level_db)
    s = riaa(overdrive(reverb(pad(s, 1))))
    return norm(speed(s, k))


def noise_slam(dur):
    """irssi-sound's quit, shortened: a burst of pink noise with its reverb tail, overdriven."""
    s = fade_h(pink(dur), 0, dur, dur)
    return norm(highpass(riaa(overdrive(reverb(pad(s, dur)))), 300))


def layered(f0, f1, dur):
    """irssi-sound's message: a triangle sweep with a quieter one two octaves up, deep bass trimmed."""
    return norm(highpass(0.6 * tri(f0, f1, dur) + 0.4 * tri(4 * f0, 4 * f1, dur), 150))


# ── Scores ──────────────────────────────────────────────────────────────────────────────────

# How long each kind of pulse lasts, in ms, where the phone plays it as a plain vibration.
PULSE_MS = {"thud": 90, "click": 40, "rise": 50, "fall": 50, "slowRise": 120, "spin": 60, "lowTick": 15}


class Score:
    """A sound as notes laid out in time, and the vibration those notes make."""

    def __init__(self, strength):
        self.strength = strength
        self.parts = []
        self.feel = []
        self.pitch = None

    def _step(self, at, pitch, first):
        """A note's pulse: first or same pitch as before, [first]; higher, a rise; lower, a fall."""
        kind = first
        if self.pitch is not None and pitch > self.pitch * 1.02:
            kind = "rise"
        elif self.pitch is not None and pitch < self.pitch / 1.02:
            kind = "fall"
        self.pitch = pitch
        self.feel.append((at, kind))

    def add(self, at, sig, gain=1.0):
        self.parts.append((at, sig * gain))
        return self

    def tone(self, at, f, until):
        """A triangle tone from [at], held to [until], as join's."""
        self._step(at, f, "thud")
        return self.add(at, tri(f, f, until - at))

    def sweep(self, at, f0, f1, dur, gain=1.0):
        """A layered sweep, as message's."""
        self.feel.append((at, "fall" if f1 < f0 else ("slowRise" if dur >= 0.15 else "rise")))
        self.pitch = f1
        return self.add(at, layered(f0, f1, dur), gain)

    def pluck(self, at, f, dur=0.5, gain=1.0):
        self._step(at, f, "click")
        return self.add(at, pluck(f, dur), gain)

    def run(self, at, notes, gap=0.01, dur=0.5):
        """Plucks a few ms apart, as private's: felt as one spin."""
        self.feel.append((at, "spin"))
        for i, n in enumerate(notes):
            self.add(at + i * gap, pluck(note(n), dur))
        self.pitch = note(notes[-1])
        return self

    def knock(self, at, k=12, gain=1.0):
        self.feel.append((at, "thud"))
        return self.add(at, noise_knock(k), gain)

    def slam(self, at, dur, gain=1.0):
        self.feel.append((at, "thud"))
        return self.add(at, noise_slam(dur), gain)

    def tick(self, at):
        """typing's tick: a 30 ms triangle pair."""
        self.feel.append((at, "lowTick"))
        t = 0.7 * tri(1200, 1200, 0.03) + 0.3 * tri(1800, 1800, 0.03)
        return self.add(at, fade_h(t, 0, 0.03, 0.02))

    def audio(self):
        n = max(int(round(at * RATE)) + len(s) for at, s in self.parts)
        out = np.zeros(n)
        for at, s in self.parts:
            start = int(round(at * RATE))
            out[start:start + len(s)] += s
        return out

    def pulses(self):
        """The vibration: a pulse per note, notes closer than 40 ms as one, at most four."""
        merged = []
        for at, kind in sorted(self.feel):
            if merged and at - merged[-1][0] < 0.04:
                continue
            merged.append((at, kind))
        merged = merged[:4]
        out = []
        for i, (at, kind) in enumerate(merged):
            ms = PULSE_MS[kind]
            gap = 0
            if i + 1 < len(merged):
                gap = max(40, int(round((merged[i + 1][0] - at) * 1000)) - ms)
            out.append((ms, 1.0 if kind == "lowTick" else self.strength, gap, kind))
        return out


def heydrun_sounds():
    """Heydrun's own sounds: name, score, finished audio, and whether it's a quiet frequent one."""
    out = {}

    def put(name, score, finish=lambda s: s, quiet=False):
        out[name] = (score, norm(finish(score.audio())), quiet)

    # Arriving and leaving: join's two triangle tones, a step more.
    c = Score(0.7)
    for at, f in ((0, 1200), (0.1, 1500), (0.2, 1800)):
        c.tone(at, f, 0.35)
    put("snd_connected", c, lambda s: fade_h(s, 0, 0.35, 0.1))
    d = Score(1.0)
    for at, f in ((0, 1800), (0.1, 1500), (0.2, 1200)):
        d.tone(at, f, 0.35)
    put("snd_disconnected", d, lambda s: fade_h(s, 0, 0.35, 0.1))
    # A file or chat offer: join's tones twice, held out to you.
    o = Score(1.0)
    o.tone(0, 1500, 0.2).tone(0.1, 1800, 0.2).tone(0.3, 1500, 0.5).tone(0.4, 1800, 0.5)
    put("snd_dcc_offer", o, lambda s: fade_h(s, 0, 0.5, 0.1))

    # Said or changed: message's layered sweeps.
    n = Score(0.5)
    n.sweep(0, note("G4"), note("D5"), 0.06).sweep(0.06, note("D5"), note("G4"), 0.06)
    put("snd_nick", n, quiet=True)
    t = Score(0.5)
    t.sweep(0, note("E4"), note("A4"), 0.2).pluck(0.2, note("E5"), 0.25, gain=0.5)
    put("snd_topic", t, lambda s: fade_h(s, 0, 0.45, 0.2), quiet=True)
    h = Score(1.0)
    h.sweep(0, note("D4"), note("A4"), 0.07).sweep(0.12, note("D4"), note("A4"), 0.07)
    h.feel = [(0, "click"), (0.12, "click"), (0.19, "rise")]  # two knocks ending in a rise, unlike voice
    put("snd_highlight", h)
    ty = Score(1.0)
    ty.tick(0).tick(0.1)
    put("snd_typing", ty, lambda s: highpass(s, 300), quiet=True)
    # Your status: a sweep up when given, down when taken; an operator's lands on a pluck.
    op = Score(1.0)
    op.sweep(0, note("C4"), note("G4"), 0.12).pluck(0.14, note("C5"), 0.4)
    put("snd_op", op, lambda s: fade_h(lowpass(s, 3000), 0, 0.5, 0.25))
    de = Score(1.0)
    de.sweep(0, note("G4"), note("C4"), 0.12).pluck(0.14, note("C3"), 0.4)
    put("snd_deop", de, lambda s: fade_h(lowpass(s, 3000), 0, 0.5, 0.25))
    v = Score(0.7)
    v.sweep(0, note("E4"), note("A4"), 0.09).sweep(0.11, note("A4"), note("D5"), 0.09)
    put("snd_voice", v)
    dv = Score(0.7)
    dv.sweep(0, note("D5"), note("A4"), 0.09).sweep(0.11, note("A4"), note("E4"), 0.09)
    put("snd_devoice", dv)

    # For you: private's plucked strings, through its phaser.
    def strings(s, stop, out_len, lp=3000):
        return fade_p(phaser(lowpass(s, lp)), stop, out_len)

    on = Score(1.0)
    on.pluck(0, note("C4")).pluck(0.1, note("G4"))
    put("snd_notify_online", on, lambda s: strings(s, 0.55, 0.3))
    off = Score(1.0)
    off.pluck(0, note("G4")).pluck(0.1, note("C4"))
    put("snd_notify_offline", off, lambda s: strings(s, 0.55, 0.3))
    inv = Score(1.0)
    for i, nm in enumerate(("C4", "E4", "G4", "C5")):
        inv.pluck(0.07 * i, note(nm))
    put("snd_invite", inv, lambda s: strings(s, 0.65, 0.35))
    re = Score(0.7)
    re.pluck(0, note("E5"), 0.3).pluck(0.07, note("B5"), 0.3)
    put("snd_reacted", re, lambda s: strings(s, 0.35, 0.2, 5000))
    own = Score(0.5)
    own.pluck(0, note("A4"), 0.15)
    put("snd_own_reaction", own, lambda s: strings(s, 0.15, 0.08, 5000))
    q = Score(0.7)
    q.pluck(0, note("D4")).pluck(0.12, note("A4")).pluck(0.24, note("D5"), 0.4)
    put("snd_identify", q, lambda s: strings(s, 0.65, 0.3))
    ok = Score(1.0)
    ok.run(0, ["D3", "D4", "F#3", "F#4", "A3", "A4", "D4", "D5"])
    ok.pluck(0.2, note("D5"))
    put("snd_identified", ok, lambda s: strings(s, 0.75, 0.35))
    bad = Score(1.0)
    bad.pluck(0, note("A3")).pluck(0.15, note("D3")).knock(0.3, 8, gain=0.8)
    put("snd_identify_failed", bad, lambda s: strings(s, 0.75, 0.3))
    m = Score(0.7)
    m.pluck(0, note("B4"), 0.3).pluck(0.12, note("E5"), 0.3).pluck(0.35, note("B4"), 0.3).pluck(0.47, note("E5"), 0.3)
    put("snd_memo", m, lambda s: strings(s, 0.8, 0.3))

    # The server, or a door shut: quit's and notice's noise.
    k = Score(1.0)
    k.knock(0, 10).knock(0.15, 10).sweep(0.25, 660, 220, 0.3, gain=0.6)
    put("snd_kicked", k, lambda s: fade_h(s, 0, 0.6, 0.15))
    b = Score(1.0)
    b.slam(0, 0.25).slam(0.3, 0.25)
    put("snd_banned", b, lambda s: fade_h(s, 0, 0.9, 0.3))
    lk = Score(1.0)
    lk.knock(0, 6).pluck(0.25, note("B5"), 0.1, gain=0.6)
    put("snd_locked", lk, lambda s: fade_h(s, 0, 0.45, 0.1))
    ns = Score(1.0)
    ns.tone(0, 1800, 0.3).tone(0.1, 1500, 0.3).tone(0.2, 1200, 0.3)
    ns.slam(0.32, 0.4, gain=0.7)
    put("snd_netsplit", ns, lambda s: fade_h(s, 0, 1.2, 0.4))
    kn = Score(0.7)
    kn.knock(0, 12).knock(0.16, 12).knock(0.32, 12)
    put("snd_knock", kn)
    return out


# irssi-sound's own sounds, rendered by render_irssi_sounds.sh: the vibration each one's notes
# make, written out, as (ms, level, pause after, kind).
IRSSI_PULSES = {
    # message's quick swell into a knock; frequent, so short. Yours fall away.
    "MESSAGE": [(40, 0.5, 0, "rise"), (30, 1.0, 0, "click")],
    "OWN_MESSAGE": [(40, 0.7, 0, "fall")],
    # action's long sweep up, swirling; yours sweeps down.
    "ACTION": [(60, 0.7, 0, "spin"), (30, 1.0, 0, "click")],
    "OWN_ACTION": [(60, 0.5, 0, "spin")],
    # notice is noise sped into knocks: thuds.
    "NOTICE": [(80, 0.7, 0, "thud")],
    "OWN_NOTICE": [(60, 0.5, 0, "thud")],
    # private's run of plucks swirls, then knocks; yours falls.
    "PRIVATE": [(60, 0.7, 60, "spin"), (40, 1.0, 90, "click"), (40, 1.0, 0, "click")],
    "OWN_PRIVATE": [(40, 0.7, 60, "fall"), (30, 0.7, 0, "click")],
    # mention: the strongest, two knocks and a thud.
    "MENTION": [(50, 1.0, 100, "click"), (50, 1.0, 100, "click"), (90, 1.0, 0, "thud")],
    # join lands with a thud and settles; part builds up and thuds out the door; quit, which
    # leaves the whole network, falls between two thuds.
    "JOIN": [(100, 1.0, 0, "thud"), (50, 1.0, 0, "fall")],
    "PART": [(50, 1.0, 0, "rise"), (100, 1.0, 0, "thud")],
    "QUIT": [(100, 1.0, 0, "thud"), (50, 1.0, 60, "fall"), (100, 1.0, 0, "thud")],
}


def kotlin(scores):
    names = {"snd_" + k.lower(): k for k in IRSSI_PULSES}
    rows = {}
    for key, pulses in IRSSI_PULSES.items():
        rows[key] = pulses
    for name, (score, _, _) in scores.items():
        rows[name[len("snd_"):].upper()] = score.pulses()
    del names

    def fmt(p):
        ms, level, gap, kind = p
        lv = ("%g" % level) + "f"
        return f"Pulse({ms}, {lv}, {gap}, p.{kind})"

    seen = {}
    for key, pulses in rows.items():
        sig = tuple((k, lv) for _, lv, _, k in pulses)
        if sig in seen:
            sys.exit(f"{key} would feel the same as {seen[sig]}: {sig}")
        seen[sig] = key

    lines = [
        "/*",
        "* Heydrun, an accessible IRC client for Android, based on HexDroid",
        "* Copyright (C) 2026 Heydrun contributors",
        "*",
        "* This program is free software: you can redistribute it and/or modify",
        "* it under the terms of the GNU General Public License as published by",
        "* the Free Software Foundation, either version 3 of the License, or",
        "* (at your option) any later version.",
        "*",
        "* This program is distributed in the hope that it will be useful,",
        "* but WITHOUT ANY WARRANTY; without even the implied warranty of",
        "* MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the",
        "* GNU General Public License for more details.",
        "*",
        "* You should have received a copy of the GNU General Public License",
        "* along with this program.  If not, see <http://www.gnu.org/licenses/>.",
        "*/",
        "",
        "package fail.terrible.dev.heydrun",
        "",
        "// Written by tools/sounds/render_heydrun_sounds.py from each sound's notes. Run it again",
        "// rather than editing this by hand.",
        "",
        "/** The vibration for [sound], from the notes its sound is made of. */",
        "internal fun hapticPattern(sound: AppSound, p: HapticPrimitives): List<Pulse> = when (sound) {",
    ]
    for key in rows:
        lines.append(f"    AppSound.{key} -> listOf({', '.join(fmt(x) for x in rows[key])})")
    lines += ["}", ""]
    return "\n".join(lines)


def write_wav(path, s):
    data = (np.clip(s, -1, 1) * 32767).astype("<i2").tobytes()
    with wave.open(str(path), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(data)


def main(folder):
    folder = pathlib.Path(folder)
    scores = heydrun_sounds()
    with tempfile.TemporaryDirectory() as tmp:
        tmp = pathlib.Path(tmp)
        (tmp / "normal").mkdir()
        (tmp / "quiet").mkdir()
        for name, (_, audio, quiet) in scores.items():
            write_wav(tmp / ("quiet" if quiet else "normal") / (name + ".wav"), audio)
        levels = str(HERE / "levels.py")
        subprocess.run([sys.executable, levels, str(tmp / "normal"), "apply", "-14", "-1", "phone"], check=True, stdout=subprocess.DEVNULL)
        subprocess.run([sys.executable, levels, str(tmp / "quiet"), "apply", "-18", "-1", "phone"], check=True, stdout=subprocess.DEVNULL)
        for p in sorted(tmp.glob("*/*.wav")):
            shutil.copy(p, folder / p.name)
            print(p.name, p.stat().st_size)
    KOTLIN.write_text(kotlin(scores), encoding="utf-8", newline="\n")
    print("wrote", KOTLIN.name)


if __name__ == "__main__":
    main(sys.argv[1])
