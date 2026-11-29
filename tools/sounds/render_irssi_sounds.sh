#!/bin/sh
# Renders irssi-sound's SoX commands (storm/irssi-sound, by Jeremiah Ticket and Storm Dragon,
# WTFPL) to WAVs for Heydrun. Each line is the script's own command with `play -qnV0` swapped
# for writing a 44.1 kHz 16-bit file, mixed to mono at the end. Final levels are 12 dB above
# irssi-sound's, which suit a desktop but are faint on a phone; the notice, quiet by design,
# is brought up to -10 dBFS.
#
# Phone speakers play almost nothing below about 400 Hz. The message, sent and mention sounds
# (E3 to B3, A3 to D3) and the quit rumble lived down there, so on a phone they lost 15 to 20 dB
# against the others. Each now has its sweep doubled two octaves up, quieter, and the inaudible
# deep bass trimmed (highpass); the ear still hears the original low pitch from the harmonics.
# levels.py then evens out loudness as a phone speaker plays it.
#
# Quit's overdriven roar is high-passed twice, as one filter left a third of it below 300 Hz,
# which a phone speaker can't play but distorts trying to, and it's levelled 4 dB below the
# rest (see README), as irssi-sound has it quieter than the others.
set -e
out="$1"
r() { name="$1"; shift; sox -q -V0 -n -r 44100 -b 16 "$out/$name.wav" "$@" channels 1; echo "$name $(stat -c %s "$out/$name.wav")"; }

r snd_join        synth tri 1500 tri 1800 delay 0 .12 fade h 0 .2 remix - norm -3
r snd_part        synth tri 1800 tri 1500 delay 0 .12 fade h 0 .2 remix - norm -1
r snd_quit        synth pi fade h 0 1 1 pad 0 1 reverb overdrive riaa highpass 300 highpass 300 norm -3
r snd_message     synth 0.09 tri E3:B3 tri E5:B5 remix 1v0.6,2v0.4 highpass 150 norm -3
r snd_own_action  synth 0.25 tri G5:E1 tri B5:D1 remix - norm -3
r snd_own_private synth pl G2 pl G3 pl B2 pl B3 pl D3 pl D4 pl G3 pl G4 pl D4 pl D4 pl G4 pl G4 delay 0 0.01 0.02 0.03 0.04 0.05 0.06 0.07 0.08 0.09 0.1 0.11 remix - phaser fade p 0 0.5 0.3 norm -3
r snd_action      synth 0.25 tri E1:G5 tri D1:B5 remix - norm -3
r snd_own_message synth 0.09 tri B3:E3 tri B5:E5 remix 1v0.6,2v0.4 highpass 150 norm -3
r snd_own_notice  synth pi fade h 0 1 1 norm -20 pad 0 1 reverb overdrive riaa speed 32 repeat 3 norm -3
r snd_notice      synth pi fade h 0 1 1 norm -35 pad 0 1 reverb overdrive riaa speed 32 reverse repeat 3 norm -10
r snd_private     synth pl G4 pl G4 pl D4 pl D4 pl D4 pl D3 pl G4 pl G3 pl B3 pl B2 pl G3 pl G2 delay 0 0.01 0.02 0.03 0.04 0.05 0.06 0.07 0.08 0.09 0.1 0.11 remix - phaser fade p 0 0.5 0.3 norm -1
r snd_mention     synth 0.5 tri A3:D3 tri D3:A3 tri A5:D5 tri D5:A5 remix 1v0.3,2v0.3,3v0.2,4v0.2 highpass 150 norm -3
