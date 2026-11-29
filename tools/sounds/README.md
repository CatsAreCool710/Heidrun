# Heydrun's sounds

Most of Heydrun's sounds are irssi-sound's (https://git.stormux.org/storm/irssi-sound), by
Jeremiah Ticket and Storm Dragon, released under the WTFPL, rendered from its SoX commands.
Connected, disconnected and typing are Heydrun's own, and so are the sounds for events
irssi-sound has none for: notify list online and offline, invites, being kicked, file and chat
offers, nick changes and topic changes. Those are in `render_heydrun_sounds.sh`, levelled like
the rest, nick and topic changes 4 dB quieter as they come often:

    sh tools/sounds/render_heydrun_sounds.sh <folder>
    python tools/sounds/levels.py <folder> apply -14 -1 phone

Typing is in the same script; it's levelled
with nick and topic changes, 4 dB below the rest.

irssi-sound has one sound for irssi's hilight, which Heydrun keeps for your nick being mentioned.
A highlight word has Heydrun's own relative of it, two quick rising chirps, made in plain Python
so it builds without SoX:

    python tools/sounds/render_highlight.py <folder>
    python tools/sounds/levels.py <folder> apply -14 -1 phone

Reactions are Heydrun's own as well, also plain Python: someone reacting to your message is two
soft plucked bell tones a fifth apart, rising, and your own reaction one shorter, lower pluck:

    python tools/sounds/render_reactions.py <folder>
    python tools/sounds/levels.py <folder> apply -14 -1 phone

Twelve sounds come from mIRC With Speech's Default sound pack: op, deop, voice, devoice, banned, locked, netsplit, knock, identify, identified, identify failed and memo. Unpack its installer with innoextract, without running it, then convert and level them:

    python tools/sounds/import_mws_sounds.py <MWS/Sounds/Default> <folder>
    python tools/sounds/levels.py <folder> apply -14 -1 phone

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

The About screen's bloom chime is soft bell tones in F major, made by `render_bloom.sh`
and levelled 2 dB below the rest:

    sh tools/sounds/render_bloom.sh <folder>
    python tools/sounds/levels.py <folder> apply -16 -1 phone
