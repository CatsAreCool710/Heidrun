# Heydrun's sounds

Most of Heydrun's sounds are irssi-sound's (https://git.stormux.org/storm/irssi-sound), by
Jeremiah Ticket and Storm Dragon, released under the WTFPL, rendered from its SoX commands.
Every other sound is Heydrun's own, made in irssi-sound's style from the same four textures:
two triangle tones a step apart, as join and part; triangle sweeps layered two octaves up, as
message and mention; plucked strings in runs through a phaser, as private messages; and pink
noise through reverb and overdrive, sped up into knocks, as quit and notice. Each event takes
the texture whose meaning fits it. `render_heydrun_sounds.py` builds SoX's pieces in numpy, so
it runs without SoX, levels its sounds with levels.py as the rest are (nick, topic and typing
4 dB quieter, as they come often), and writes every sound's vibration to `HapticPatterns.kt`
from the same notes, so what you feel follows what you hear:

    python -m venv venv && venv/bin/pip install numpy scipy
    venv/bin/python tools/sounds/render_heydrun_sounds.py app/src/main/res/raw

It stops if two vibrations would have the same shape, their kinds of pulse in order, as
strength alone is too fine to tell apart. irssi-sound's own vibrations are written out in it,
timed from the files and rising or falling as their SoX commands do. Then it runs
`check_haptics.py`, which lays each vibration beside the bursts it finds in its sound and warns
where the vibration misses separate hits, as notice's four quick bursts, or runs on well past
the sound:

    venv/bin/python tools/sounds/check_haptics.py app/src/main/res/raw

To rebuild irssi-sound's, with SoX installed:

    sh tools/sounds/render_irssi_sounds.sh app/src/main/res/raw
    python tools/sounds/levels.py app/src/main/res/raw apply -14 -1 phone

then level quit 4 dB below the rest, as irssi-sound plays it quieter and its overdriven roar
sounds harsh on a phone speaker at full loudness, and render_heydrun_sounds.py again, as the
second levels the whole folder:

    mkdir q && mv app/src/main/res/raw/snd_quit.wav q/
    python tools/sounds/levels.py q apply -18 -1 phone && mv q/snd_quit.wav app/src/main/res/raw/

The first renders irssi-sound's sounds. Phone speakers play almost nothing below about 400 Hz,
so the low ones (message, sent, mention, quit) are rendered with their sweep doubled two octaves
up and the deep bass trimmed; the ear still hears the original pitch. The second evens out
loudness as a phone speaker plays it (400 Hz high-pass), to -14 dB RMS with peaks no higher than
-1 dBFS, softly limiting the few peaks that would clip.

`python tools/sounds/levels.py app/src/main/res/raw phone` shows each sound's peak and
phone-speaker loudness without changing anything.

The About screen's bloom chime is soft bell tones in F major, made by `render_bloom.sh`
and levelled 2 dB below the rest:

    sh tools/sounds/render_bloom.sh <folder>
    python tools/sounds/levels.py <folder> apply -16 -1 phone
