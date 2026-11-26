#!/bin/sh
# Heydrun's own sounds for events irssi-sound has none for, in its style.
set -e
out="$1"
r() { name="$1"; shift; sox -q -V0 -n -r 44100 -b 16 "$out/$name.wav" "$@" channels 1; echo "$name $(stat -c %s "$out/$name.wav")"; }
r snd_notify_online  synth pl C5 pl G5 delay 0 0.09 remix - fade p 0 0.45 0.25 norm -3
r snd_notify_offline synth pl G5 pl C5 delay 0 0.09 remix - fade p 0 0.45 0.25 norm -3
r snd_invite         synth pl C5 pl E5 pl G5 pl C6 delay 0 0.06 0.12 0.18 remix - fade p 0 0.55 0.3 norm -3
r snd_kicked         synth 0.35 saw 660:330 saw 440:220 remix - overdrive 6 fade h 0 0.35 0.12 highpass 300 norm -3
r snd_dcc_offer      synth 0.12 sin 1318 sin 1760 delay 0 0.13 remix - fade h 0 0.3 0.15 norm -3
r snd_nick           synth 0.07 tri 1000:1400 fade h 0 0.07 0.03 norm -3
r snd_topic          synth 0.18 sin 700:1050 sin 1400:2100 remix 1v0.6,2v0.4 fade h 0 0.18 0.08 norm -3
