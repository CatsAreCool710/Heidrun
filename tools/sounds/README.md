# Heydrun's sounds

Most of Heydrun's sounds are irssi-sound's (https://git.stormux.org/storm/irssi-sound), by
Jeremiah Ticket and Storm Dragon, released under the WTFPL, rendered from its SoX commands.
Connected, disconnected and typing are Heydrun's own, and so are the sounds for events
irssi-sound has none for: notify list online and offline, invites, being kicked, file and chat
offers, nick changes and topic changes. Those are in `render_heydrun_sounds.sh`, levelled like
the rest, nick and topic changes 4 dB quieter as they come often:

    sh tools/sounds/render_heydrun_sounds.sh <folder>
    python tools/sounds/levels.py <folder> apply -14 -1 phone

Typing, too: Typing is a soft double tick, levelled
4 dB below the others because it can come often:

    sox -n -r 44100 -b 16 snd_typing.wav synth 0.025 tri 2400 tri 3600 remix 1v0.7,2v0.3 fade h 0 0.025 0.02 pad 0 0.07 repeat 1 highpass 400 norm -3 channels 1
    python tools/sounds/levels.py <its folder> apply -18 -1 phone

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
