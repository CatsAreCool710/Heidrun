"""Renders Heidrun's own sounds in irssi-sound's style, and writes every sound's vibration.

irssi-sound (storm/irssi-sound, by Jeremiah Ticket and Storm Dragon, WTFPL) builds every sound
from four textures, each with its own meaning, and Heidrun's own sounds use the same four:

- Two triangle tones a step apart, as join and part: someone or something arriving or leaving.
  Connected, disconnected and file offers.
- Triangle sweeps with a quieter copy two octaves up, as message, action and mention: something
  said or changed. Nick and topic changes, highlight words, typing, and your status in a channel.
- Plucked strings in quick runs through a phaser, as private messages: something for you.
  The notify list, invites, reactions, your account and memos.
- Pink noise through reverb and overdrive, sped up into knocks, as quit and notice: the server,
  or a door shut. Being kicked or banned, a locked channel, a netsplit and knocking, and an
  operator's server notices.

Each sound is a short score of those notes, and the same score gives its vibration, so what you
feel follows what you hear: a tone or knock is a thud, a pluck a click, a run of plucks a spin, a
sweep a rise or a fall, and a note higher or lower than the last one rises or falls. irssi-sound's
own sounds are rendered by render_irssi_sounds.sh; their vibrations are written out here.

Needs numpy and scipy (pip install numpy scipy). It levels its sounds with levels.py as the rest
are, frequent ones 4 dB quieter, and writes the vibrations to HapticPatterns.kt:

    python tools/sounds/render_heidrun_sounds.py app/src/main/res/raw
"""
import pathlib
import shutil
import subprocess
import sys
import tempfile
import wave
import zlib

import numpy as np
from scipy.signal import butter, lfilter

RATE = 44100
HERE = pathlib.Path(__file__).resolve().parent
KOTLIN = HERE.parent.parent / "app/src/main/java/fail/terrible/dev/heidrun/HapticPatterns.kt"
RNG = np.random.default_rng(7)  # reseeded per sound by Score, so a rebuild changes nothing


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
    """irssi-sound's quit, shortened: a burst of pink noise with its reverb tail, overdriven, bass and all."""
    s = fade_h(pink(dur), 0, dur, dur)
    return norm(riaa(overdrive(reverb(pad(s, dur)))))


def layered(f0, f1, dur):
    """irssi-sound's message: a triangle sweep with a quieter one two octaves up, for phone speakers."""
    return norm(0.6 * tri(f0, f1, dur) + 0.4 * tri(4 * f0, 4 * f1, dur))


# ── Scores ──────────────────────────────────────────────────────────────────────────────────

# How long each kind of pulse lasts, in ms, where the phone plays it as a plain vibration.
PULSE_MS = {"thud": 90, "click": 40, "rise": 50, "fall": 50, "slowRise": 120, "spin": 60, "lowTick": 15}


class Score:
    """A sound as notes laid out in time, and the vibration those notes make."""

    def __init__(self, strength, name):
        global RNG
        # Each sound's own noise, so changing one sound leaves the others as they were.
        RNG = np.random.default_rng(zlib.crc32(name.encode()))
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

    def tick(self, at, f=1200, dur=0.03):
        """typing's tick: a triangle pair of 30 ms or less."""
        self.feel.append((at, "lowTick"))
        t = 0.7 * tri(f, f, dur) + 0.3 * tri(1.5 * f, 1.5 * f, dur)
        return self.add(at, fade_h(t, 0, dur, min(0.02, 0.7 * dur)))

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


def heidrun_sounds():
    """Heidrun's own sounds: name, score, finished audio, and whether it's a quiet frequent one."""
    out = {}

    def put(name, score, finish=lambda s: s, quiet=False):
        out[name] = (score, norm(finish(score.audio())), quiet)

    # Arriving and leaving: join's two triangle tones, a step more.
    c = Score(0.7, "snd_connected")
    for at, f in ((0, 1200), (0.1, 1500), (0.2, 1800)):
        c.tone(at, f, 0.35)
    put("snd_connected", c, lambda s: fade_h(s, 0, 0.35, 0.1))
    d = Score(1.0, "snd_disconnected")
    for at, f in ((0, 1800), (0.1, 1500), (0.2, 1200)):
        d.tone(at, f, 0.35)
    put("snd_disconnected", d, lambda s: fade_h(s, 0, 0.35, 0.1))

    # Said or changed: message's layered sweeps.
    n = Score(0.5, "snd_nick")
    n.sweep(0, note("G4"), note("D5"), 0.06).sweep(0.06, note("D5"), note("G4"), 0.06)
    put("snd_nick", n, quiet=True)
    t = Score(0.5, "snd_topic")
    t.sweep(0, note("E4"), note("A4"), 0.2).pluck(0.2, note("E5"), 0.25, gain=0.5)
    put("snd_topic", t, lambda s: fade_h(s, 0, 0.45, 0.2), quiet=True)
    h = Score(1.0, "snd_highlight")
    h.sweep(0, note("D4"), note("A4"), 0.07).sweep(0.12, note("D4"), note("A4"), 0.07)
    h.feel = [(0, "click"), (0.12, "click"), (0.19, "rise")]  # two knocks ending in a rise, unlike voice
    put("snd_highlight", h)
    ty = Score(1.0, "snd_typing")
    ty.tick(0).tick(0.1)
    put("snd_typing", ty, lambda s: highpass(s, 300), quiet=True)
    # Your status: a sweep up when given, down when taken; an operator's lands on a pluck.
    op = Score(1.0, "snd_op")
    op.sweep(0, note("C4"), note("G4"), 0.09).sweep(0.11, note("G4"), note("C5"), 0.09).pluck(0.22, note("C5"), 0.4)
    put("snd_op", op, lambda s: fade_h(lowpass(s, 3000), 0, 0.5, 0.25))
    de = Score(1.0, "snd_deop")
    de.sweep(0, note("C5"), note("G4"), 0.09).sweep(0.11, note("G4"), note("C4"), 0.09).pluck(0.22, note("C4"), 0.4)
    put("snd_deop", de, lambda s: fade_h(lowpass(s, 3000), 0, 0.5, 0.25))
    v = Score(0.7, "snd_voice")
    v.sweep(0, note("E4"), note("A4"), 0.09).sweep(0.11, note("A4"), note("D5"), 0.09)
    put("snd_voice", v)
    dv = Score(0.7, "snd_devoice")
    dv.sweep(0, note("D5"), note("A4"), 0.09).sweep(0.11, note("A4"), note("E4"), 0.09)
    put("snd_devoice", dv)

    # For you: private's plucked strings, through its phaser.
    def strings(s, stop, out_len, lp=3000):
        return fade_p(phaser(lowpass(s, lp)), stop, out_len)

    # Someone you watch: a sweep landing on a pluck, up as they come online, down as they go.
    on = Score(1.0, "snd_notify_online")
    on.sweep(0, note("C4"), note("G4"), 0.1, gain=0.7).pluck(0.12, note("G4"))
    put("snd_notify_online", on, lambda s: strings(s, 0.6, 0.3))
    off = Score(1.0, "snd_notify_offline")
    off.sweep(0, note("G4"), note("C4"), 0.1, gain=0.7).pluck(0.12, note("C4"))
    put("snd_notify_offline", off, lambda s: strings(s, 0.6, 0.3))
    # A file or chat offer: a quick strum up, then one note plucked twice, held out to you.
    o = Score(1.0, "snd_dcc_offer")
    o.run(0, ["C3", "E3", "G3", "C4", "E4", "G4"], gap=0.02).pluck(0.25, note("G4"), 0.3).pluck(0.4, note("G4"), 0.3)
    put("snd_dcc_offer", o, lambda s: strings(s, 0.75, 0.3))
    inv = Score(1.0, "snd_invite")
    for i, nm in enumerate(("C4", "E4", "G4", "C5")):
        inv.pluck(0.07 * i, note(nm))
    put("snd_invite", inv, lambda s: strings(s, 0.65, 0.35))
    re = Score(0.7, "snd_reacted")
    re.pluck(0, note("B5"), 0.3).pluck(0.09, note("B5"), 0.3)  # a double tap
    put("snd_reacted", re, lambda s: strings(s, 0.35, 0.2, 5000))
    own = Score(0.5, "snd_own_reaction")
    own.pluck(0, note("A4"), 0.15)
    put("snd_own_reaction", own, lambda s: strings(s, 0.15, 0.08, 5000))
    q = Score(0.7, "snd_identify")
    q.pluck(0, note("D4")).pluck(0.12, note("A4")).pluck(0.24, note("D5"), 0.4)
    put("snd_identify", q, lambda s: strings(s, 0.65, 0.3))
    ok = Score(1.0, "snd_identified")
    ok.run(0, ["D3", "D4", "F#3", "F#4", "A3", "A4", "D4", "D5"])
    ok.pluck(0.2, note("A5")).pluck(0.35, note("A5"), 0.4)
    put("snd_identified", ok, lambda s: strings(s, 0.75, 0.35))
    bad = Score(1.0, "snd_identify_failed")
    bad.pluck(0, note("A3")).pluck(0.15, note("D3")).knock(0.3, 8, gain=0.8)
    put("snd_identify_failed", bad, lambda s: strings(s, 0.75, 0.3))
    m = Score(0.7, "snd_memo")
    m.pluck(0, note("B4"), 0.3).pluck(0.12, note("E5"), 0.3).pluck(0.35, note("B4"), 0.3).pluck(0.47, note("E5"), 0.3)
    put("snd_memo", m, lambda s: strings(s, 0.8, 0.3))

    # The server, or a door shut: quit's and notice's noise.
    k = Score(1.0, "snd_kicked")
    # Kicked: a knock, a fall, and the door slammed behind you.
    k.knock(0, 10).sweep(0.12, 660, 220, 0.25, gain=0.6).knock(0.4, 8)
    put("snd_kicked", k, lambda s: fade_h(s, 0, 0.7, 0.15))
    # Someone else kicked: thrown down, a long fast fall, the crash as they land and a bounce.
    # Not part's two tones: a kick isn't leaving, and with them it was taken for a part.
    kk = Score(0.7, "snd_kick")
    kk.sweep(0, 1760, 220, 0.13).slam(0.13, 0.16).knock(0.36, 9, gain=0.6)
    put("snd_kick", kk, lambda s: fade_h(s, 0, 0.65, 0.2))
    # Kicking someone yourself: your boot, and they're flung up and come down.
    ok_ = Score(0.5, "snd_own_kick")
    ok_.knock(0, 8).sweep(0.13, 220, 880, 0.16).sweep(0.3, 880, 220, 0.1)
    put("snd_own_kick", ok_, lambda s: fade_h(s, 0, 0.4, 0.03))
    b = Score(1.0, "snd_banned")
    b.slam(0, 0.25).slam(0.3, 0.25)
    put("snd_banned", b, lambda s: fade_h(s, 0, 0.9, 0.3))
    lk = Score(1.0, "snd_locked")
    lk.knock(0, 6).pluck(0.25, note("B5"), 0.1, gain=0.6)
    put("snd_locked", lk, lambda s: fade_h(s, 0, 0.45, 0.1))
    ns = Score(1.0, "snd_netsplit")
    ns.tone(0, 1800, 0.3).tone(0.1, 1500, 0.3).tone(0.2, 1200, 0.3)
    ns.slam(0.32, 0.4, gain=0.7)
    put("snd_netsplit", ns, lambda s: fade_h(s, 0, 1.2, 0.4))
    kn = Score(0.7, "snd_knock")
    kn.knock(0, 12).knock(0.16, 12).knock(0.32, 12)
    put("snd_knock", kn)

    # An operator's server notices: notice's quick bursts of noise, as the server speaking, then
    # what it's about. Someone connecting or leaving: a burst and join's or part's two tones.
    sc = Score(0.5, "snd_snote_connect")
    sc.knock(0, 14, gain=0.6).tone(0.07, 1200, 0.2).tone(0.17, 1500, 0.3)
    put("snd_snote_connect", sc, lambda s: fade_h(s, 0, 0.3, 0.08), quiet=True)
    se = Score(0.5, "snd_snote_exit")
    se.knock(0, 14, gain=0.6).tone(0.07, 1500, 0.2).tone(0.17, 1200, 0.3)
    # Felt as the server's click before the step, so neither feels like quit or join.
    sc.feel[0] = (0, "click")
    se.feel[0] = (0, "click")
    put("snd_snote_exit", se, lambda s: fade_h(s, 0, 0.3, 0.08), quiet=True)
    # Trouble, a kill, a ban, a flood: notice's machine gun, faster, ending on a slam.
    sa = Score(1.0, "snd_snote_alert")
    sa.knock(0, 12).knock(0.055, 12).knock(0.11, 12).slam(0.17, 0.3, gain=0.8)
    put("snd_snote_alert", sa, lambda s: fade_h(s, 0, 0.6, 0.2))
    # The rest: two bursts and a sweep up, as something changed.
    sn = Score(0.7, "snd_snote")
    sn.knock(0, 14, gain=0.7).knock(0.065, 14, gain=0.7).sweep(0.14, note("E4"), note("A4"), 0.1, gain=0.6)
    put("snd_snote", sn, lambda s: fade_h(s, 0, 0.3, 0.06))
    # Wallops, a message to the operators: the server's two bursts, then message's sweeps, said.
    wa = Score(0.7, "snd_wallops")
    wa.knock(0, 14, gain=0.7).knock(0.065, 14, gain=0.7)
    wa.sweep(0.14, note("E4"), note("A4"), 0.07, gain=0.6).sweep(0.23, note("A4"), note("E5"), 0.07, gain=0.6)
    put("snd_wallops", wa, lambda s: fade_h(s, 0, 0.35, 0.08))
    # Couldn't connect: connected's tones, stepping up, and quit's door shut on them.
    cf = Score(1.0, "snd_connect_failed")
    cf.tone(0, 1200, 0.3).tone(0.1, 1500, 0.3).slam(0.22, 0.25, gain=0.7)
    put("snd_connect_failed", cf, lambda s: fade_h(s, 0, 0.6, 0.2))
    # Couldn't send: your message's sweep falling, and the server's knock turning it away.
    sf = Score(1.0, "snd_send_failed")
    sf.sweep(0, note("A4"), note("E4"), 0.08).knock(0.1, 8)
    put("snd_send_failed", sf, lambda s: fade_h(s, 0, 0.4, 0.15))
    # They're away: private's plucks, soft, stepping down and staying there.
    aw = Score(0.5, "snd_away")
    aw.pluck(0, note("A4"), 0.3).pluck(0.15, note("E4"), 0.3).pluck(0.3, note("E4"), 0.4)
    put("snd_away", aw, lambda s: strings(s, 0.6, 0.3), quiet=True)
    # Someone goes away: message's sweep, falling, and They're away's two plucks, staying there.
    ga = Score(0.5, "snd_gone_away")
    ga.sweep(0, note("A4"), note("E4"), 0.1, gain=0.6).pluck(0.14, note("E4"), 0.3).pluck(0.28, note("E4"), 0.4)
    put("snd_gone_away", ga, lambda s: strings(s, 0.55, 0.3), quiet=True)
    # Someone comes back: the same, rising and staying up.
    ba = Score(0.5, "snd_back")
    ba.sweep(0, note("E4"), note("A4"), 0.1, gain=0.6).pluck(0.14, note("A4"), 0.3).pluck(0.28, note("A4"), 0.4)
    put("snd_back", ba, lambda s: strings(s, 0.55, 0.3), quiet=True)
    # You go away: part's two tones, lower and softer, landing on away's pluck.
    oa = Score(0.5, "snd_own_away")
    oa.tone(0, note("A5"), 0.12).tone(0.12, note("E5"), 0.24).pluck(0.24, note("E5"), 0.3)
    put("snd_own_away", oa, lambda s: fade_h(s, 0, 0.45, 0.2))
    # You're back: the same tones stepping up, as join's do.
    ob = Score(0.5, "snd_own_back")
    ob.tone(0, note("E5"), 0.12).tone(0.12, note("A5"), 0.24).pluck(0.24, note("A5"), 0.3)
    put("snd_own_back", ob, lambda s: fade_h(s, 0, 0.45, 0.2))
    # What you do to others and to channels. Each has a tune of its own, not the one for the same
    # done to you, so you can tell which it was. Giving voice and taking it away: voice's and
    # devoice's sweeps an octave up, a pluck between.
    ov = Score(0.5, "snd_own_voice")
    ov.sweep(0, note("E5"), note("A5"), 0.07).pluck(0.09, note("A5"), 0.12).sweep(0.2, note("A5"), note("D6"), 0.07)
    put("snd_own_voice", ov, lambda s: fade_h(s, 0, 0.27, 0.03))
    od = Score(0.5, "snd_own_devoice")
    od.sweep(0, note("D6"), note("A5"), 0.07).pluck(0.09, note("A5"), 0.12).sweep(0.2, note("A5"), note("E5"), 0.07)
    put("snd_own_devoice", od, lambda s: fade_h(s, 0, 0.27, 0.03))
    # Making someone an operator, and no longer: four tones climbing, or falling, like a ladder.
    oo = Score(0.5, "snd_own_op")
    ox = Score(0.5, "snd_own_deop")
    for i, (up, down) in enumerate(zip(("C5", "E5", "G5", "C6"), ("C6", "G5", "E5", "C5"))):
        until = 0.1 * i + (0.09 if i < 3 else 0.15)
        oo.tone(0.1 * i, note(up), until)
        ox.tone(0.1 * i, note(down), until)
    put("snd_own_op", oo, lambda s: fade_h(s, 0, 0.45, 0.12))
    put("snd_own_deop", ox, lambda s: fade_h(s, 0, 0.45, 0.12))
    # Banning someone: a sweep down, your pluck, and the door slammed.
    on = Score(0.5, "snd_own_ban")
    on.sweep(0, note("A4"), note("E4"), 0.08).pluck(0.1, note("E4"), 0.12).slam(0.2, 0.1)
    put("snd_own_ban", on, lambda s: fade_h(s, 0, 0.45, 0.15))
    # Unbanning them: the bolt drawn back, your pluck, and a sweep up as the door opens.
    ou = Score(0.5, "snd_own_unban")
    ou.knock(0, 12, gain=0.8).pluck(0.11, note("A4"), 0.2).sweep(0.24, note("A4"), note("E5"), 0.09)
    put("snd_own_unban", ou, lambda s: fade_h(s, 0, 0.33, 0.03))
    # Changing a topic: a double pluck, then a slow sweep up.
    ot = Score(0.5, "snd_own_topic")
    ot.pluck(0, note("E5"), 0.12).pluck(0.1, note("E5"), 0.12).sweep(0.2, note("A4"), note("E5"), 0.2)
    put("snd_own_topic", ot, lambda s: fade_h(s, 0, 0.4, 0.05), quiet=True)
    # Inviting someone: one glide up to a held note, asking. Unbroken, and with none of join's
    # tones, so it isn't taken for something and then a join.
    oi = Score(0.5, "snd_own_invite")
    oi.sweep(0, note("G4"), note("G5"), 0.14).tone(0.14, note("G5"), 0.36)
    put("snd_own_invite", oi, lambda s: fade_h(s, 0, 0.36, 0.2))
    # Your nick changing: a pluck, then nick's two sweeps the other way round.
    oq = Score(0.5, "snd_own_nick")
    oq.pluck(0, note("G4"), 0.1).sweep(0.1, note("D5"), note("G4"), 0.06).sweep(0.17, note("G4"), note("D5"), 0.06)
    put("snd_own_nick", oq, lambda s: fade_h(s, 0, 0.23, 0.02), quiet=True)
    # A CTCP request: the server's two bursts, then a pluck, as asked of you.
    ct = Score(0.5, "snd_ctcp")
    ct.knock(0, 14, gain=0.6).knock(0.065, 14, gain=0.6).pluck(0.14, note("E5"), 0.3)
    put("snd_ctcp", ct, lambda s: fade_h(s, 0, 0.4, 0.15), quiet=True)
    # A file sent or received: the offer's strum up, landing on two plucks rising.
    dd = Score(1.0, "snd_dcc_done")
    dd.run(0, ["C4", "E4", "G4", "C5"], gap=0.02).pluck(0.2, note("E5"), 0.3).pluck(0.32, note("G5"), 0.4)
    put("snd_dcc_done", dd, lambda s: strings(s, 0.7, 0.3))
    # A file transfer failed: the offer's strum come apart, falling a note at a time to a knock.
    df = Score(1.0, "snd_dcc_failed")
    df.pluck(0, note("G4"), 0.3).pluck(0.13, note("E4"), 0.3).pluck(0.26, note("C4"), 0.3).knock(0.4, 8, gain=0.8)
    put("snd_dcc_failed", df, lambda s: fade_h(s, 0, 0.62, 0.15))
    # Encryption on, a conversation now yours alone: private's plucks rising, and a lock's knock.
    en = Score(0.7, "snd_encrypted")
    en.pluck(0, note("E5"), 0.3).pluck(0.09, note("A5"), 0.3).knock(0.2, 10, gain=0.5)
    put("snd_encrypted", en, lambda s: strings(s, 0.55, 0.3))
    # Encryption off: private's plucks falling away, no lock.
    un = Score(0.7, "snd_unencrypted")
    un.pluck(0, note("A5"), 0.3).pluck(0.09, note("E5"), 0.3).pluck(0.18, note("A4"), 0.4)
    put("snd_unencrypted", un, lambda s: strings(s, 0.55, 0.3))
    # Lag high: connected's tones, held and stepping down, slowing.
    lh = Score(0.7, "snd_lag_high")
    lh.tone(0, 1500, 0.12).tone(0.15, 1500, 0.27).tone(0.3, 1200, 0.42).tone(0.45, 1200, 0.6)
    put("snd_lag_high", lh, lambda s: fade_h(s, 0, 0.6, 0.15))
    # Lag back to normal: the same tones, stepping up.
    lo = Score(0.7, "snd_lag_ok")
    lo.tone(0, 1200, 0.12).tone(0.15, 1200, 0.27).tone(0.3, 1500, 0.42).tone(0.45, 1500, 0.6)
    put("snd_lag_ok", lo, lambda s: fade_h(s, 0, 0.6, 0.15))
    # Getting around: soft and short, as they come often and while a screen reader talks. A
    # conversation opened: a latch's tick, and a sweep up as the door opens.
    bo = Score(0.5, "snd_buffer_opened")
    bo.tick(0, 1000).sweep(0.045, note("C5"), note("C6"), 0.1)
    put("snd_buffer_opened", bo, lambda s: fade_h(s, 0, 0.145, 0.05), quiet=True)
    # Closed: the same sweep falling shut, and the latch.
    bc = Score(0.5, "snd_buffer_closed")
    bc.sweep(0, note("C6"), note("C5"), 0.1).tick(0.115, 1000)
    put("snd_buffer_closed", bc, lambda s: fade_h(s, 0, 0.145, 0.02), quiet=True)
    # Going to another: one tick, the shortest of all, and silence, as levels.py can't measure less.
    sw = Score(0.5, "snd_switched")
    sw.tick(0, 800, 0.02)
    put("snd_switched", sw, lambda s: pad(s, 0.04), quiet=True)
    # Something copied: two quick ticks, the second higher.
    cp = Score(0.5, "snd_copied")
    cp.tick(0, 1400, 0.02).tick(0.04, 2100, 0.025)
    cp.feel = [(0, "lowTick"), (0.06, "click")]  # apart enough to feel, and unlike typing
    put("snd_copied", cp, quiet=True)
    # No more messages that way: a dull bump, with a little fall in it for phone speakers, which
    # hardly play the bump.
    ed = Score(0.5, "snd_edge")
    ed.feel = [(0, "thud")]
    ed.add(0, lowpass(noise_knock(12)[:int(0.07 * RATE)], 700))
    ed.add(0, fade_h(tri(700, 500, 0.05), 0, 0.05, 0.04), 0.8)
    put("snd_edge", ed, lambda s: fade_h(s, 0, 0.07, 0.05), quiet=True)
    # A command that didn't work: two low tones, the second a little lower, as "uh-uh", each with
    # one two octaves up for phone speakers. Quiet, as the reason is often read out over it.
    co = Score(0.5, "snd_command_failed")
    co.tone(0, 300, 0.05).tone(0.08, 283, 0.16)
    co.add(0, tri(1200, 1200, 0.05), 0.7).add(0.08, tri(1132, 1132, 0.08), 0.7)
    put("snd_command_failed", co, lambda s: fade_h(s, 0, 0.16, 0.03), quiet=True)
    # You join a channel, and leave one: your pluck, as your nick changing starts with, then
    # join's and part's step, lower.
    oj = Score(0.5, "snd_own_join")
    oj.pluck(0, note("D5"), 0.12, gain=1.2).tone(0.1, 1000, 0.19).tone(0.19, 1200, 0.36)
    oj.feel = [(0, "lowTick"), (0.1, "click"), (0.19, "rise")]  # join's own, after a tick
    put("snd_own_join", oj, lambda s: fade_h(s, 0, 0.36, 0.14))
    op_ = Score(0.5, "snd_own_part")
    op_.pluck(0, note("D5"), 0.12, gain=1.2).tone(0.1, 1200, 0.19).tone(0.19, 1000, 0.36)
    op_.feel = [(0, "lowTick"), (0.1, "click"), (0.19, "fall")]
    put("snd_own_part", op_, lambda s: fade_h(s, 0, 0.36, 0.14))
    # An upload finished: a short strum, as a finished file's, and a sweep up as it's sent off.
    up = Score(0.7, "snd_upload_done")
    up.run(0, ["C4", "G4", "C5"], gap=0.02, dur=0.16).sweep(0.16, note("E5"), note("E6"), 0.2)
    put("snd_upload_done", up, lambda s: fade_h(s, 0, 0.36, 0.08))
    # A mention or private message still waiting: mention's two sweeps crossing, soft and once,
    # and a pluck twice.
    rm = Score(0.7, "snd_reminder")
    rm.sweep(0, note("E4"), note("B4"), 0.2, gain=0.45).sweep(0, note("B4"), note("E4"), 0.2, gain=0.45)
    rm.pluck(0.24, note("B4"), 0.3).pluck(0.4, note("B4"), 0.35)
    rm.feel = [(0, "slowRise"), (0.24, "click"), (0.4, "click")]
    put("snd_reminder", rm, lambda s: strings(s, 0.75, 0.35))
    return out


# irssi-sound's own sounds, rendered by render_irssi_sounds.sh: their vibrations, as
# (ms, level, pause after, kind). The timing is measured from the files, with
# haptics_from_audio.py; whether a pulse rises or falls comes from each sound's SoX command.
IRSSI_PULSES = {
    # message: one 90 ms chirp, up; yours down.
    "MESSAGE": [(50, 0.5, 0, "rise")],
    "OWN_MESSAGE": [(50, 0.5, 0, "fall")],
    # action: a 250 ms whoosh up from deep bass; yours down.
    "ACTION": [(120, 0.7, 0, "slowRise")],
    "OWN_ACTION": [(50, 0.5, 50, "fall"), (50, 0.5, 50, "fall"), (50, 0.5, 0, "fall")],
    # notice: four bursts of noise about 65 ms apart, each swelling, like a machine gun; yours
    # the same four, each hitting and dying away, lighter.
    "NOTICE": [(20, 0.7, 50, "click"), (20, 0.7, 50, "click"), (20, 0.7, 50, "click"), (20, 0.7, 0, "click")],
    "OWN_NOTICE": [(20, 1.0, 50, "tick"), (20, 1.0, 50, "tick"), (20, 1.0, 50, "tick"), (20, 1.0, 0, "tick")],
    # private: a cascade of plucks down, ringing out; yours up.
    "PRIVATE": [(60, 1.0, 60, "spin"), (50, 1.0, 0, "fall")],
    "OWN_PRIVATE": [(60, 0.5, 60, "spin"), (50, 0.5, 0, "rise")],
    # mention: half a second of two sweeps crossing, up and down at once, the strongest.
    "MENTION": [(90, 1.0, 60, "thud"), (50, 1.0, 60, "rise"), (50, 1.0, 0, "fall")],
    # join: two tones stepping up at 120 ms; part stepping down.
    "JOIN": [(40, 0.7, 80, "click"), (50, 0.7, 0, "rise")],
    "PART": [(40, 0.7, 80, "click"), (50, 0.7, 0, "fall")],
    # quit: an explosion, a second of overdriven roar dying away over half a second more.
    "QUIT": [(100, 1.0, 120, "thud"), (100, 1.0, 200, "thud"), (50, 1.0, 0, "fall")],
}


# Sounds whose file is named otherwise than their AppSound: a highlight word's keeps its file's
# name, as notification categories made with it link to it.
ENUM_NAMES = {"snd_highlight": "HIGHLIGHT_WORD"}


def kotlin(scores):
    rows = {}
    for key, pulses in IRSSI_PULSES.items():
        rows[key] = pulses
    for name, (score, _, _) in scores.items():
        rows[ENUM_NAMES.get(name, name[len("snd_"):].upper())] = score.pulses()

    def fmt(p):
        ms, level, gap, kind = p
        lv = ("%g" % level) + "f"
        return f"Pulse({ms}, {lv}, {gap}, p.{kind})"

    # Strength alone is too fine to tell two apart, under a screen reader's own taps above
    # all, so every vibration needs its own shape: its kinds of pulse, in order.
    seen = {}
    for key, pulses in rows.items():
        shape = tuple(k for _, _, _, k in pulses)
        if shape in seen:
            sys.exit(f"{key} would feel like {seen[shape]}, differing only in strength: {' '.join(shape)}")
        seen[shape] = key

    lines = [
        "/*",
        "* Heidrun, an accessible IRC client for Android, based on HexDroid",
        "* Copyright (C) 2026 Heidrun contributors",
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
        "package fail.terrible.dev.heidrun",
        "",
        "// Written by tools/sounds/render_heidrun_sounds.py from each sound's notes. Run it again",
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
    scores = heidrun_sounds()
    with tempfile.TemporaryDirectory() as tmp:
        tmp = pathlib.Path(tmp)
        (tmp / "normal").mkdir()
        (tmp / "quiet").mkdir()
        for name, (_, audio, quiet) in scores.items():
            write_wav(tmp / ("quiet" if quiet else "normal") / (name + ".wav"), audio)
        levels = str(HERE / "levels.py")
        subprocess.run([sys.executable, levels, str(tmp / "normal"), "apply", "-14", "-1", "both"], check=True, stdout=subprocess.DEVNULL)
        subprocess.run([sys.executable, levels, str(tmp / "quiet"), "apply", "-18", "-1", "both"], check=True, stdout=subprocess.DEVNULL)
        for p in sorted(tmp.glob("*/*.wav")):
            shutil.copy(p, folder / p.name)
            print(p.name, p.stat().st_size)
    KOTLIN.write_text(kotlin(scores), encoding="utf-8", newline="\n")
    print("wrote", KOTLIN.name)
    # Each vibration beside its sound's bursts, as the files play them.
    subprocess.run([sys.executable, str(HERE / "check_haptics.py"), str(folder)], check=True)


if __name__ == "__main__":
    main(sys.argv[1])
