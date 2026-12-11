# Heidrun

<div align="center">

<img src="branding/heidrun_logo_1024.png" width="160" height="160" alt="Heidrun's logo: a blue morpho butterfly in a lavender speech bubble on deep purple. Its blue upper wings are two speech bubbles, the left one with the braille letter h; its round blue lower wings have spokes like wheels; its antennae send out sound waves; and a red rose makes the big bubble's tail.">

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)
[![Android](https://img.shields.io/badge/Android-8.0%2B-green.svg)](https://developer.android.com)

**An accessible, overengineered IRC client for Android.**

</div>

---

Heidrun is a free and open source IRC client for Android, built first for screen reader and braille users, and then taken rather too far: it talks, plays sounds, vibrates in a dozen distinct patterns, takes irssi-style keys and commands, and has a setting for nearly everything, which you can also change by typing. It is based on [HexDroid](https://github.com/boxlabss/HexDroid) by boxlabs, and keeps all of HexDroid's features: IRCv3, SASL, TLS, bouncers, DCC file transfers, end-to-end encrypted chat, Tor, scripting and more.

> **Requirements:** Android 8.0 (API 26) or higher &nbsp;·&nbsp; **License:** GPLv3

## Still in development

Heidrun changes quickly. Some things may not work as expected, and some wording may be unclear or wrong, in English or in translation. Please [report what you find](https://github.com/CatsAreCool710/Heidrun/issues). It's written with AI help; see [How Heidrun is made](#how-heidrun-is-made).

---

## Accessibility

### Screen readers and braille

- Every message reads the same whether you swipe to it, hear it read aloud, or feel it on a braille display, in an order and wording you choose: nick first or message first, the time before, after or not at all, or your own template
- **Read messages aloud** through TalkBack or a text-to-speech voice of its own, from the buffer on screen, the buffer you're in, or every buffer, with a choice per buffer and per network (all, only mentions, or nothing), and a short summary instead of every line when a channel gets busy
- **Brief wording** leaves out the user@host on joins, parts and quits, so a line fits a braille display sooner, and **Place in the list** says or leaves out the "37 of 400" position; repeated emoji can be counted ("3 face with tears of joy") or left out
- What's read aloud is chosen kind by kind: channel and private messages, notices, server replies, each event, and the rest, with `/set speech_levels +JOINS -CRAP` taking irssi's names
- Mentions and private messages from other buffers can be read as they arrive, each with its own switch, such as "In #rust, alice: hi"; a new query opening is said, such as "New query with NickServ"; and someone starting to type can be said or sounded
- Speech commands: `/ftts` to turn reading aloud on and off, `/speak`, `/stfu`, `/last` and `/catchup` to read back, `/speechignore` for a noisy nick, `/spell`, `/count`, `/lag`, and the speed and pitch of Heidrun's own voice
- **Do not disturb** of Heidrun's own: `/dnd 30`, `/dnd until 14:30` or More actions quietens its sounds, speech, vibration and flashes, while connection alerts, errors and chosen nicks still get through, and private messages if you choose
- Days and the first unread message are headings, so heading navigation moves through the backlog a day at a time; buffers can open at the first unread
- Messages have screen reader actions: reply, react, copy, delete, open each link, and more; so do buffers (close, and expand or collapse a network) and people in the nicklist (query, whois, mention); failed sends say so and offer Send again; deleting asks first
- Every button, icon and symbol has a spoken name; unread counts, mentions, nick modes and away status are read in words; screens, sheets and dialogs announce themselves, and focus follows you after a jump
- The setup steps and the script editor work with a screen reader

### Sound and vibration

- Short sounds for what happens in the buffer on screen, the buffer you're in, or every buffer, and in the background if you like, mostly from [irssi-sound](https://git.stormux.org/storm/irssi-sound), levelled to be heard through a phone speaker, on the audio channel you choose; sound themes change them all at once
- A distinct vibration for each kind of event, using the phone's rich haptics and textures TalkBack doesn't, so a message, a mention, a private message, a join and a part can be told apart by touch alone
- Each event has its own sound switch and vibration switch, with a Preview that plays what they have on, so anything can sound, vibrate, both, or neither

### Keyboard

- irssi-style keys, held with Ctrl because screen readers keep Alt: Ctrl+1 to Ctrl+0 and Ctrl+Alt+1 to Ctrl+Alt+0 for buffers 1 to 20, Ctrl+N and Ctrl+P, Ctrl+Shift+A for the next with activity, Ctrl+X for the next network, and Ctrl+A, Ctrl+E, Ctrl+U and Ctrl+W in the message field
- Ctrl+Shift+1 to Ctrl+Shift+0 read the last ten messages without leaving the field; Ctrl+G goes to a buffer by name; Ctrl+Shift+S says what's unread
- Every shortcut can be changed, including irssi's own Alt layout for those whose screen reader uses another key, and they're listed in Android's keyboard shortcuts list (Meta+/)
- irssi-style commands: `/window`, `/set`, `/toggle`, `/w`, `/wc`, `/j` and `/q`, and `/chanset` for one buffer

### Low vision

- High contrast dark and light themes, every pairing at least 7:1
- Text up to 200%, and Atkinson Hyperlegible, a font drawn so easily confused letters look different
- A coloured frame flashes round the screen for mentions, for when sounds can't be heard
- Larger touch targets, and the phone's Remove animations is followed

### Everything, by command

Every setting can be read and changed by typing, irssi-style: `/set` lists them, `/set group_presence on` changes one, `/toggle` flips one, and `/set -default` puts one back.

Found something that doesn't work with your screen reader? Please report it, along with the screen reader and Android version you use.

---

## Features

- Multiple network profiles, each with its own nick, SASL, TLS, autojoin, and encoding settings
- Tor and SOCKS proxy support
- Comprehensive IRCv3 support
- Bouncer support (ZNC, soju) with profile discovery; ZNC playback of missed messages, private ones included, chosen per network, plus self-message, buffextras events and `/playback` and `/controlpanel`; soju network management, on-demand history, read and mute sync, push and certificate login; Ergo always-on with `/persistence`
- File uploads from the message field on servers that offer them (soju, Ergo)
- End-to-end encrypted chat per channel or query: automatic `+AGE`, AES-256-GCM (`+AGM`), Blowfish/FiSH (`+OK`), and Off-the-Record (OTR) for queries with irssi-otr, Pidgin and other OTR clients
- Scripting engine: sandboxed `.hex` scripts add commands, react to events, draw native UI, and call HTTP APIs; they can speak, reword what's read aloud, and draw screens that read well with a screen reader
- TOFU certificate pinning, SASL (PLAIN / SCRAM-SHA-256 / SCRAM-SHA-512 / EXTERNAL / ECDSA-NIST256P-CHALLENGE), client certificates
- DCC SEND/CHAT, including TLS-encrypted SSEND/SCHAT. RESUME support for file transfers and IPv6 support
- An optional Links list (URL catcher) across every network, with `/urls` and `/url`
- `irc://` / `ircs://` link handling, image/video previews, mIRC + ANSI colour and ASCII art rendering
- Per-network ignore list, mute list, channel op tools, IRCop panel; Report sends a message or person to a channel's operators, or copies it for the network's staff
- Joins, parts and quits can be hidden, filtered to people who spoke recently, or grouped into one line
- Channel /list, lag indicator, nick `@` and `/command` autocompletion
- Light, dark, Matrix, Terminal and high-contrast themes; adjustable fonts; 16 languages
- History kept on the phone, off until you turn it on: scrollback across restarts, Find in conversation, `/lastlog` and `/scrollback`, a search of everything kept, closed conversations to reopen, and export as text
- Chat logs as text, a file for each conversation or for each day or month, kept as long as you choose
- `/sysinfo`, with a switch for each part and what it sends, those that reveal more off until chosen; and `/np` for what's playing, announced in a buffer if you like. Each is off entirely until you turn it on in Extras
- An emoji picker with search by name in your language, Unicode's latest emoji and a skin tone choice
- Server notices for IRC operators, sorted by kind, each shown and read aloud, shown only or hidden, with its own sound
- Backup/restore: network profiles and settings exported as JSON

---

## Shared with HexDroid

Most of HexDroid's own extras still work between the two apps:

- **Encrypted chats** with `+AGE` and `+OK` work between Heidrun and HexDroid. `+AGM` doesn't any more: Heidrun's is version 2, which ties each message to its sender and refuses old ones replayed live, and HexDroid speaks version 1, which Heidrun reads only from history. Heidrun's plugins for HexChat, irssi and WeeChat, in [`aes-client-plugins`](aes-client-plugins), speak version 2. The protocols are documented in [`dev-docs`](dev-docs/README.md).
- **Read receipts**, a HexDroid feature: in queries, when you both use Heidrun or HexDroid with Read receipts on, each can see when the other has read their messages. It isn't an IRC standard; other clients ignore it.
- **Backups** made by HexDroid can be restored in Heidrun.

---

## Documentation

The guides are in [`docs`](docs/index.md), published at [dev.terrible.fail/heidrun/docs](https://dev.terrible.fail/heidrun/docs/) for the stable release and [dev.terrible.fail/heidrun/docs/dev](https://dev.terrible.fail/heidrun/docs/dev/) for dev builds, with scripts at [dev.terrible.fail/heidrun/scripts](https://dev.terrible.fail/heidrun/scripts/), by `sh tools/site/deploy.sh`. Developer documentation is in [`dev-docs`](dev-docs/README.md), and on the site under Developers.

- [Installing Heidrun](docs/install.md)

- [Getting started](docs/getting-started.md)
- [Using Heidrun with a screen reader](docs/screen-readers.md)
- [Sounds, vibration and alerts](docs/alerts.md)
- [Features](docs/features.md)
- [Commands](docs/commands.md)
- [Settings reference](docs/reference.md)
- [Encryption](docs/encryption.md)
- [Using ZNC](docs/znc.md) and [Push notifications through ZNC](docs/znc-push.md)
- [Using soju](docs/soju.md)
- [Using Ergo](docs/ergo.md)
- [Troubleshooting](docs/troubleshooting.md)
- [Privacy](docs/privacy.md)
- [Scripting](docs/scripting.md)
- [Accessible scripts](docs/scripting-for-screen-readers.md)
- [Installing scripts](docs/installing-scripts.md)

## Install

Download the [latest stable release](https://github.com/CatsAreCool710/Heidrun/releases/latest).

- **Stable:** the [latest release](https://github.com/CatsAreCool710/Heidrun/releases/latest) that isn't marked pre-release.
- **Dev:** pre-releases named like `v1.8.0-dev.300` on the [releases page](https://github.com/CatsAreCool710/Heidrun/releases), built from the `dev` branch on every change. They have the newest features and fixes, and may have new bugs, or features still pretending to be bugs.

Both are the same app, signed with the same key, so you can move from stable to dev, and back to the next stable release, without uninstalling.

**Keeping up to date with [Obtainium](https://github.com/ImranR98/Obtainium):** add Heidrun with [this link](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/CatsAreCool710/Heidrun), or add `https://github.com/CatsAreCool710/Heidrun` in Obtainium yourself. For dev builds, turn on **Include prereleases** in Heidrun's settings in Obtainium.

---

## Quick Start

1. Open **Networks** and choose **Add network** to enter a server hostname and port (`6697` for TLS)
2. Set your nickname; optionally configure SASL credentials
3. Save and choose **Connect**
4. Use `/join #channel` or open **Channel list** to browse

---

## Build from source

```bash
git clone https://github.com/CatsAreCool710/Heidrun.git
cd Heidrun
./gradlew assembleRelease
```

Building a signed release requires all four of `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. Setting only some of them fails the build. Automated or scripted release builds should pass `-PrequireSigning=true`, which fails the build if nothing will sign the output.

---

## Privacy

No ads, analytics, crash reporters, or third-party SDKs. The app communicates only with the IRC servers you configure, and with web addresses you ask it to use, such as link previews and paste and upload services. All data is stored locally and deleted with the app. End-to-end encryption keys never leave the device.

---

## Changelog

See [CHANGELOG.md](CHANGELOG.md). It includes HexDroid's history, which Heidrun shares.

---

## How Heidrun is made

Much of Heidrun's code, guides and translations are written with AI coding tools, mainly Claude, directed by its maintainer, a programmer who uses a screen reader every day. The maintainer reviews all of the AI's code before it goes in. Changes are built and unit-tested before they're committed, and many are tried on a real phone with a screen reader.

Even so, AI can get things wrong in ways that aren't obvious, and most translations haven't been checked by a native speaker yet. If something looks wrong, reads oddly or doesn't work with your screen reader, please report it.

If software made with AI isn't for you, that's completely fine, and no hard feelings: there are plenty of other good IRC clients.

---

## Support

Ask in #heidrun on irc.stormux.org (port 6697, TLS). Stormux is first in Heidrun's network list and joins #heidrun for you. Bugs and feature requests are welcome [on GitHub](https://github.com/CatsAreCool710/Heidrun/issues) too.

You can also email [jticket@terrible.fail](mailto:jticket@terrible.fail), or find Jeremiah on Mastodon, [@jticket@kuupiaq.social](https://kuupiaq.social/@jticket).

## Contributing

Bug reports, translations and pull requests are welcome, especially from screen reader and braille users. [CONTRIBUTING.md](CONTRIBUTING.md) explains how to report a bug, build Heidrun and make a change, and everyone taking part follows the [code of conduct](CODE_OF_CONDUCT.md). AI coding agents also have [AGENTS.md](AGENTS.md).

Work goes to the `dev` branch, which publishes a dev pre-release on every push; `main` holds stable releases. See [dev-docs/releasing.md](dev-docs/releasing.md).

---

## Credits and license

Heidrun is a fork of [HexDroid](https://github.com/boxlabss/HexDroid), © boxlabs and contributors. Thank you to them for the client this is built on.

Heidrun is a modified version of HexDroid, changed throughout since 23 November 2026. Its code is copyright © 2026 boxlabs and © 2026 Heidrun contributors, under the GNU General Public License, version 3 or later, as each source file says.

Most of Heidrun's sounds come from [irssi-sound](https://git.stormux.org/storm/irssi-sound), by Jeremiah Ticket and Storm Dragon, released under the WTFPL. The rest are Heidrun's own, made in irssi-sound's style.

Off-the-Record uses [otr4j](https://github.com/jitsi/otr4j), under the Apache License 2.0.

Every library, font, sound and emoji list Heidrun includes, with its licence, is listed in About, Licences; the texts are in [app/src/main/assets/licenses](app/src/main/assets/licenses).

```
This program is free software: you can redistribute it and/or modify
it under the terms of the GNU General Public License as published by
the Free Software Foundation, either version 3 of the License, or
(at your option) any later version.
```

Full license text in [LICENSE](LICENSE).

## Fonts

Heidrun bundles Open Sans, Inter, JetBrains Mono and Atkinson Hyperlegible, unmodified, each under the SIL Open Font License 1.1. Their licences and copyrights are in [app/src/main/assets/licenses](app/src/main/assets/licenses), which ship inside the app.
