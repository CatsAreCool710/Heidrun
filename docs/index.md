# Heydrun documentation

Heydrun is an IRC client for Android, built to work well with TalkBack and other screen readers. It is based on HexDroid by boxlabs.

These pages will be published on [Heydrun's website](https://dev.terrible.fail/heydrun). Each page's address is the site's address followed by the file name without `.md`, so `getting-started.md` is the page called getting-started.

## Using Heydrun

- [Getting started](getting-started.md): connect to a network, join channels and log in to your account.
- [Using Heydrun with a screen reader](screen-readers.md): message actions, reading messages aloud, and keyboard use.
- [Features](features.md): what Heydrun does.
- [Commands](commands.md): every slash command.
- [Settings reference](reference.md): every setting and network option.
- [Encryption](encryption.md): encrypted channels and private messages.
- [Using ZNC](znc.md): setting up the ZNC bouncer, playback, client IDs and detaching.
- [Push notifications through ZNC](znc-push.md): be told about mentions while Heydrun isn't connected.
- [Using soju](soju.md): the soju bouncer's networks, history, read markers, push and certificates.
- [Using Ergo](ergo.md): Ergo servers' always-on, device names and push.
- [Troubleshooting](troubleshooting.md): connection, notification and battery problems.
- [Privacy](privacy.md): what Heydrun stores and what it sends.

## For developers

- [Releasing](releasing.md): the dev and stable channels, version numbers, and how to publish a release.
- [The accessibility kit](accessibility-kit.md): the shared parts Heydrun's screens are built from, and why each works the way it does.
- [Scripting](scripting.md): the `.hex` scripting language.
- [Accessible scripts](scripting-for-screen-readers.md): scripts and screens that work for everyone, screen reader users and deaf and hard-of-hearing people included, with examples.
- [+AGE handshake](age-handshake-spec.md), [+AGE wire format](age-wire-format.md) and [+AGM wire format](agm-wire-format.md): the encryption protocols Heydrun shares with HexDroid.

## Getting help

Join #heydrun on irc.stormux.org (port 6697, TLS). Heydrun has it in its network list as Stormux.

[Report problems on GitHub](https://github.com/CatsAreCool710/Heydrun/issues). If something doesn't work with your screen reader, say which screen reader and Android version you use.

## License

Heydrun and these docs are free software under the GNU General Public License, version 3 or later. The scripting guide and the protocol documents come from HexDroid, by boxlabs. The libraries, fonts and sounds Heydrun includes, and their licences, are listed in the app under About, Licences.
