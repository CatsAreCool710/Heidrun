# Heidrun documentation

Heidrun is an IRC client for Android, built to work well with TalkBack and other screen readers. It is based on HexDroid by boxlabs.

Heidrun is still in development. Some things may not work as expected, and some wording may be unclear or wrong, in English or in translation. Please [report what you find](https://github.com/CatsAreCool710/Heidrun/issues).

## Using Heidrun

- [Installing Heidrun](install.md): download it, and keep it up to date.
- [Getting started](getting-started.md): connect to a network, join channels and log in to your account.
- [Using Heidrun with a screen reader](screen-readers.md): message actions, reading messages aloud, and keyboard use.
- [Sounds, vibration and alerts](alerts.md): in-app sounds and vibration, captions and flashes, and Heidrun's own Do not disturb.
- [Features](features.md): what Heidrun does.
- [IRC basics](irc-basics.md): channels, nicknames and the commands most people use, for anyone new to IRC.
- [Commands](commands.md): every slash command.
- [Settings reference](reference.md): every setting and network option.
- [Making a sound theme](sound-themes.md): change all of Heidrun's sounds at once, with a zip of your own.
- [Encryption](encryption.md): encrypted channels and private messages.
- [Using ZNC](znc.md): setting up the ZNC bouncer, playback, client IDs and detaching.
- [Push notifications through ZNC](znc-push.md): be told about mentions while Heidrun isn't connected.
- [Using soju](soju.md): the soju bouncer's networks, history, read markers, push and certificates.
- [Using Ergo](ergo.md): Ergo servers' always-on, device names and push.
- [Troubleshooting](troubleshooting.md): connection, notification and battery problems.
- [Privacy](privacy.md): what Heidrun stores and what it sends.
- [Terms of use](terms.md): what you agree to when you talk on IRC through Heidrun, and how to report and block.

## Scripts

- [Installing scripts](installing-scripts.md): browsing the script catalogue, installing and updating scripts, repositories, and /script.
- [Scripting](scripting.md): the `.hex` scripting language.
- [Accessible scripts](scripting-for-screen-readers.md): scripts and screens that work for everyone, screen reader users and deaf and hard-of-hearing people included, with examples.

## For developers

Building Heidrun, the accessibility kit its screens are made from, releasing, and the +AGE and +AGM encryption protocols are documented [in the repository's dev-docs folder](https://github.com/CatsAreCool710/Heidrun/tree/main/dev-docs).

## How Heidrun is made

Much of Heidrun's code, these guides and its translations are written with AI coding tools, mainly Claude, directed by its maintainer, a programmer who uses a screen reader every day. The maintainer reviews all of the AI's code before it goes in, and changes are tested before they're released. AI can still get things wrong in ways that aren't obvious, so if something looks wrong or reads oddly, please report it.

If software made with AI isn't for you, that's completely fine, and no hard feelings: there are plenty of other good IRC clients.

## Getting help

Join #heidrun on irc.stormux.org (port 6697, TLS). Heidrun has it in its network list as Stormux.

You can also email [jticket@terrible.fail](mailto:jticket@terrible.fail) or find Jeremiah on Mastodon, [@jticket@kuupiaq.social](https://kuupiaq.social/@jticket).

[Report problems on GitHub](https://github.com/CatsAreCool710/Heidrun/issues). If something doesn't work with your screen reader, say which screen reader and Android version you use.

## License

Heidrun and these docs are free software under the GNU General Public License, version 3 or later. The scripting guide and the protocol documents come from HexDroid, by boxlabs. The libraries, fonts, sounds and emoji data Heidrun includes, and their licences, are listed in the app under About, Licences.
