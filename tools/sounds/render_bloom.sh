#!/bin/sh
# The About screen's bloom chime: soft bell tones in F major. Each note is a sine with two quiet
# overtones, fading out like a struck chime; a rising arpeggio (F A C F A) settles on a soft F
# major chord, with a little reverb and the top filtered off so nothing is shrill.
set -e
out="$1"
tmp=$(mktemp -d)
bell() { # name, frequency, start in seconds, volume
    sox -q -V0 -n -r 44100 -b 16 "$tmp/$1.wav" synth 2.6 sin "$2" sin "$(awk "BEGIN{print $2*2}")" sin "$(awk "BEGIN{print $2*3.01}")" \
        remix 1v0.62,2v0.25,3v0.13 fade l 0.008 2.6 2.5 vol "$4" pad "$3" channels 1
}
bell n1 349.23 0.00 0.9
bell n2 440.00 0.16 0.85
bell n3 523.25 0.32 0.8
bell n4 698.46 0.48 0.7
bell n5 880.00 0.66 0.6
# The closing chord, softer: F, A and C together.
bell c1 349.23 0.95 0.45
bell c2 440.00 0.95 0.4
bell c3 523.25 0.95 0.35
sox -q -V0 -m "$tmp"/n*.wav "$tmp"/c*.wav "$out/snd_bloom.wav" lowpass 3500 reverb 45 50 70 fade t 0 3.6 0.8 norm -3 channels 1
rm -rf "$tmp"
echo "snd_bloom $(stat -c %s "$out/snd_bloom.wav")"
