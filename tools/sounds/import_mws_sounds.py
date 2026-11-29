"""Converts the event sounds Heydrun takes from mIRC With Speech's Default sound pack to Heydrun's
format: 16-bit mono WAV at 44.1 kHz, named as Heydrun names them. Arg 1: the pack's folder
(MWS/Sounds/Default from the installer, unpacked with innoextract). Arg 2: the folder to write.
Level them afterwards, as the rest are:

    python tools/sounds/import_mws_sounds.py <MWS/Sounds/Default> <folder>
    python tools/sounds/levels.py <folder> apply -14 -1 phone

Plain Python, no packages: channels are averaged, 8-bit samples centred, and the rate changed by
linear interpolation, which is plenty for sounds this short.
"""
import pathlib
import struct
import sys
import wave

# mIRC With Speech's name for each sound, and Heydrun's.
SOUNDS = {
    "Op.wav": "snd_op.wav",
    "Deop.wav": "snd_deop.wav",
    "voice.wav": "snd_voice.wav",
    "devoice.wav": "snd_devoice.wav",
    "bann.wav": "snd_banned.wav",
    "Locked.wav": "snd_locked.wav",
    "netsplit.wav": "snd_netsplit.wav",
    "knock.wav": "snd_knock.wav",
    "InputPassword.wav": "snd_identify.wav",
    "PasswordAccepted.wav": "snd_identified.wav",
    "IncorrectPassword.wav": "snd_identify_failed.wav",
    "memo.wav": "snd_memo.wav",
}
RATE = 44100


def read_mono(path):
    with wave.open(str(path)) as w:
        ch, width, rate, n = w.getnchannels(), w.getsampwidth(), w.getframerate(), w.getnframes()
        raw = w.readframes(n)
    if width == 1:
        samples = [(b - 128) / 128 for b in raw]
    elif width == 2:
        samples = [x / 32768 for x in struct.unpack("<%dh" % (len(raw) // 2), raw)]
    else:
        raise SystemExit(f"{path.name}: {width * 8}-bit samples aren't handled")
    mono = [sum(samples[i:i + ch]) / ch for i in range(0, len(samples) - ch + 1, ch)]
    return rate, mono


def resample(s, rate):
    if rate == RATE or not s:
        return s
    out_n = int(len(s) * RATE / rate)
    out = []
    for i in range(out_n):
        pos = i * rate / RATE
        j = int(pos)
        f = pos - j
        a = s[j]
        b = s[j + 1] if j + 1 < len(s) else a
        out.append(a + (b - a) * f)
    return out


def write(path, s):
    with wave.open(str(path), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(struct.pack("<%dh" % len(s), *(max(-32768, min(32767, int(x * 32767))) for x in s)))


def main():
    src, dst = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2])
    dst.mkdir(parents=True, exist_ok=True)
    by_lower = {p.name.lower(): p for p in src.iterdir()}
    for theirs, ours in SOUNDS.items():
        p = by_lower.get(theirs.lower())
        if p is None:
            raise SystemExit(f"{theirs} isn't in {src}")
        rate, s = read_mono(p)
        write(dst / ours, resample(s, rate))
        print(f"{theirs} -> {ours}")


if __name__ == "__main__":
    main()
