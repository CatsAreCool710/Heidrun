# Heidrun's sounds

Most of Heidrun's sounds are irssi-sound's (https://git.stormux.org/storm/irssi-sound), by
Jeremiah Ticket and Storm Dragon, released under the WTFPL, rendered from its SoX commands.
Every other sound is Heidrun's own, made in irssi-sound's style from the same four textures:
two triangle tones a step apart, as join and part; triangle sweeps layered two octaves up, as
message and mention; plucked strings in runs through a phaser, as private messages; and pink
noise through reverb and overdrive, sped up into knocks, as quit and notice. Each event takes
the texture whose meaning fits it. `render_heidrun_sounds.py` builds SoX's pieces in numpy, so
it runs without SoX, levels its sounds with levels.py as the rest are (nick, topic and typing
4 dB quieter, as they come often), and writes every sound's vibration to `HapticPatterns.kt`
from the same notes, so what you feel follows what you hear:

    python -m venv venv && venv/bin/pip install numpy scipy
    venv/bin/python tools/sounds/render_heidrun_sounds.py app/src/main/res/raw

It stops if two vibrations would have the same shape, their kinds of pulse in order, as
strength alone is too fine to tell apart. irssi-sound's own vibrations are written out in it,
timed from the files and rising or falling as their SoX commands do. Then it runs
`check_haptics.py`, which lays each vibration beside the bursts it finds in its sound and warns
where the vibration misses separate hits, as notice's four quick bursts, or runs on well past
the sound:

    venv/bin/python tools/sounds/check_haptics.py app/src/main/res/raw

To rebuild irssi-sound's, with SoX installed, render and level them in a folder of their own,
so the other sounds keep their levels, quit 4 dB below the rest as irssi-sound plays it quieter,
then move them in and render_heidrun_sounds.py again:

    mkdir i q && sh tools/sounds/render_irssi_sounds.sh i && mv i/snd_quit.wav q/
    python tools/sounds/levels.py i apply -14 -1 both && python tools/sounds/levels.py q apply -18 -1 both
    mv i/*.wav q/*.wav app/src/main/res/raw/

Phone speakers play almost nothing below about 400 Hz, so the low ones (message, sent, mention,
quit) are rendered with their sweep doubled two octaves up as well, for a phone speaker, and
keep their own bass, for headphones and bigger speakers. levels.py evens out loudness as a phone
speaker plays it (400 Hz high-pass), to -14 dB RMS with peaks no higher than -1 dBFS, softly
limiting the few peaks that would clip; with `both`, no sound plays more than 5 dB above that
across the full range, as headphones play it, so one with real bass, as quit, doesn't boom
there, though a phone speaker plays it quieter.

`python tools/sounds/levels.py app/src/main/res/raw both` shows each sound's peak and loudness
without changing anything; `phone` or no last word for a phone speaker's or the full range's alone.

The About screen's bloom chime is soft bell tones in F major, made by `render_bloom.sh`
and levelled 2 dB below the rest:

    sh tools/sounds/render_bloom.sh <folder>
    python tools/sounds/levels.py <folder> apply -16 -1 phone
