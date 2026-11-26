# Heydrun

<div align="center">

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)
[![Android](https://img.shields.io/badge/Android-8.0%2B-green.svg)](https://developer.android.com)

**An accessible IRC client for Android, made for screen reader users.**

</div>

---

Heydrun is a free and open source IRC client for Android, built to work well with TalkBack and other screen readers. It is based on [HexDroid](https://github.com/boxlabss/HexDroid) by boxlabs, and keeps all of HexDroid's features: IRCv3, SASL, TLS, bouncers, DCC file transfers, end-to-end encrypted chat, Tor, scripting and more.

> **Requirements:** Android 8.0 (API 26) or higher &nbsp;·&nbsp; **License:** GPLv3

---

## Accessibility

- New messages and connection alerts can be read aloud, without the same alert being spoken twice
- Messages have screen reader actions: reply, react, copy, open each link, and more, without hunting for small buttons
- Links in messages are real links, so they show up in TalkBack's Links menu
- Every button, icon and symbol has a spoken name; unread counts, mentions, nick modes and away status are read in words
- Screens and sheets announce their names, titles are headings, and connection status is announced as it changes
- Lists say which item is selected, sections say whether they're expanded or collapsed, and disabled controls say so
- After jumping to unread messages, a mention or a replied-to message, screen reader focus moves there too
- Reordering networks with drag handles also works with Move up and Move down actions
- Text fields have labels, the right keyboard (number pad for ports, URL keyboard for hosts) and Next/Done keys
- Keyboard users can reach links, and Page Up and Page Down scroll long screens

Found something that doesn't work with your screen reader? Please report it, along with the screen reader and Android version you use.

---

## Features

- Multiple network profiles, each with its own nick, SASL, TLS, autojoin, and encoding settings
- Tor and SOCKS proxy support
- Comprehensive IRCv3 support
- Bouncer support (ZNC, soju) with profile discovery
- End-to-end encrypted chat per channel/PM: automatic `+AGE`, AES-256-GCM (`+AGM`), and Blowfish/FiSH (`+OK`)
- Scripting engine: sandboxed `.hex` scripts add commands, react to events, draw native UI, and call HTTP APIs
- TOFU certificate pinning, SASL (PLAIN / SCRAM-SHA-256 / EXTERNAL), client certificates
- DCC SEND/CHAT, including TLS-encrypted SSEND/SCHAT. RESUME support for file transfers and IPv6 support
- `irc://` / `ircs://` link handling, image/video previews, mIRC + ANSI colour and ASCII art rendering
- Per-network ignore list, mute list, channel op tools, IRCop panel
- Channel /list, lag indicator, nick `@` and `/command` autocompletion
- Material Design 3 light, dark, and Matrix themes; adjustable fonts; 15 languages
- Backup/restore: network profiles and settings exported as JSON

---

## Works with HexDroid

Heydrun speaks the same protocols as HexDroid, so you can chat with HexDroid users as normal:

- **Encrypted chats** (`+AGE`, `+AGM`, `+OK`) work between Heydrun and HexDroid. `+AGM` also works with HexDroid's plugins for HexChat, irssi and WeeChat, in [`aes-client-plugins`](aes-client-plugins). The protocols are documented in [`docs`](docs).
- **Read receipts** work between Heydrun and HexDroid users.
- **Backups** made by HexDroid can be restored in Heydrun.

Heydrun and HexDroid install as separate apps, so you can have both.

---

## Documentation

The guides are in [`docs`](docs/index.md), and will be published at [dev.terrible.fail/heydrun](https://dev.terrible.fail/heydrun):

- [Getting started](docs/getting-started.md)
- [Using Heydrun with a screen reader](docs/screen-readers.md)
- [Features](docs/features.md)
- [Commands](docs/commands.md)
- [Settings reference](docs/reference.md)
- [Encryption](docs/encryption.md)
- [Troubleshooting](docs/troubleshooting.md)
- [Privacy](docs/privacy.md)
- [Scripting](docs/scripting.md)

## Install

Heydrun's APKs are on the [releases page](https://github.com/CatsAreCool710/Heydrun/releases).

- **Stable:** the latest release that isn't marked pre-release.
- **Dev:** pre-releases named like `v1.8.0-dev.300`, built from the `dev` branch on every change. They have the newest features and fixes, and may have new bugs.

Both are the same app, signed with the same key, so you can move from stable to dev, and back to the next stable release, without uninstalling.

**Keeping up to date with [Obtainium](https://github.com/ImranR98/Obtainium):** add Heydrun with [this link](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/CatsAreCool710/Heydrun), or add `https://github.com/CatsAreCool710/Heydrun` in Obtainium yourself. For dev builds, turn on **Include prereleases** in Heydrun's settings in Obtainium.

---

## Quick Start

1. Open **Networks** and choose **Add network** to enter a server hostname and port (`6697` for TLS)
2. Set your nickname; optionally configure SASL credentials
3. Save and choose **Connect**
4. Use `/join #channel` or open **Channel list** to browse

---

## Build from source

```bash
git clone https://github.com/CatsAreCool710/Heydrun.git
cd Heydrun
./gradlew assembleRelease
```

Building a signed release requires all four of `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. Setting only some of them fails the build. Automated or scripted release builds should pass `-PrequireSigning=true`, which fails the build if nothing will sign the output.

---

## Privacy

No ads, analytics, crash reporters, or third-party SDKs. The app communicates only with the IRC servers you configure, and with web addresses you ask it to use, such as link previews and paste and upload services. All data is stored locally and deleted with the app. End-to-end encryption keys never leave the device.

---

## Changelog

See [CHANGELOG.md](CHANGELOG.md). It includes HexDroid's history, which Heydrun shares.

---

## Contributing

Work goes to the `dev` branch, which publishes a dev pre-release on every push; `main` holds stable releases. See [docs/releasing.md](docs/releasing.md).

Bug reports and pull requests are welcome, especially from screen reader users. Bug reports should include:

- Device model and Android version
- Screen reader and its version, if you use one
- Heydrun version (Settings → About)
- Steps to reproduce

Translations are in the string resources under `app/src/main/res/values-*/`.

Fixes that aren't specific to Heydrun are offered back to HexDroid where they fit.

---

## Credits and license

Heydrun is a fork of [HexDroid](https://github.com/boxlabss/HexDroid), © boxlabs and contributors. Thank you to them for the client this is built on.

Most of Heydrun's sounds come from [irssi-sound](https://git.stormux.org/storm/irssi-sound), by Jeremiah Ticket and Storm Dragon, released under the WTFPL.

```
This program is free software: you can redistribute it and/or modify
it under the terms of the GNU General Public License as published by
the Free Software Foundation, either version 3 of the License, or
(at your option) any later version.
```

Full license text in [LICENSE](LICENSE).

## Fonts

Heydrun bundles Open Sans, Inter, JetBrains Mono and Atkinson Hyperlegible, unmodified, each under the SIL Open Font License 1.1. Their licences and copyrights are in [app/src/main/assets/licenses](app/src/main/assets/licenses), which ship inside the app.
