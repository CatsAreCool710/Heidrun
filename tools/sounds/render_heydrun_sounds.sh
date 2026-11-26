#!/bin/sh
# Heydrun's own sounds for events irssi-sound has none for, in its style. Pitched an octave
# below the first versions and softened with a low-pass filter, which were high and shrill.
# Nick and topic changes, which come often, are levelled 4 dB below the rest (see README).
set -e
out="$1"
r() { name="$1"; shift; sox -q -V0 -n -r 44100 -b 16 "$out/$name.wav" "$@" channels 1; echo "$name $(stat -c %s "$out/$name.wav")"; }
r snd_notify_online  synth pl C4 pl G4 delay 0 0.1 remix - lowpass 3000 fade p 0 0.55 0.3 norm -3
r snd_notify_offline synth pl G4 pl C4 delay 0 0.1 remix - lowpass 3000 fade p 0 0.55 0.3 norm -3
r snd_invite         synth pl C4 pl E4 pl G4 pl C5 delay 0 0.07 0.14 0.21 remix - lowpass 3000 fade p 0 0.65 0.35 norm -3
r snd_kicked         synth 0.38 saw 330:165 saw 220:110 remix - overdrive 4 lowpass 2200 fade h 0 0.38 0.14 highpass 120 norm -3
r snd_dcc_offer      synth 0.16 sin 659 sin 880 delay 0 0.16 remix - lowpass 2500 fade h 0 0.36 0.2 norm -3
r snd_nick           synth 0.08 tri 500:700 lowpass 2500 fade h 0 0.08 0.04 norm -3
r snd_topic          synth 0.2 sin 350:525 sin 700:1050 remix 1v0.6,2v0.4 lowpass 2500 fade h 0 0.2 0.09 norm -3
r snd_typing         synth 0.03 tri 1200 tri 1800 remix 1v0.7,2v0.3 lowpass 2500 fade h 0 0.03 0.02 pad 0 0.07 repeat 1 highpass 300 norm -3
r snd_bloom          synth pl C4 pl E4 pl G4 pl B4 pl D5 pl G5 delay 0 0.14 0.28 0.42 0.56 0.8 remix - lowpass 2500 reverb 80 60 100 fade p 0.02 3 1.5 norm -3
