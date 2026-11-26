# Heydrun's sounds

Most of Heydrun's sounds are irssi-sound's (https://git.stormux.org/storm/irssi-sound), by
Jeremiah Ticket and Storm Dragon, released under the WTFPL, rendered from its SoX commands.
Connected and disconnected are Heydrun's own.

To rebuild them, with SoX installed:

    sh tools/sounds/render_irssi_sounds.sh app/src/main/res/raw
    python tools/sounds/levels.py app/src/main/res/raw apply -14 -1 phone

The first renders irssi-sound's sounds. Phone speakers play almost nothing below about 400 Hz,
so the low ones (message, sent, mention, quit) are rendered with their sweep doubled two octaves
up and the deep bass trimmed; the ear still hears the original pitch. The second evens out
loudness as a phone speaker plays it (400 Hz high-pass), to -14 dB RMS with peaks no higher than
-1 dBFS, softly limiting the few peaks that would clip.

`python tools/sounds/levels.py app/src/main/res/raw phone` shows each sound's peak and
phone-speaker loudness without changing anything.
