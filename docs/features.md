# Features

## Made for screen readers

Heidrun is built and tested with TalkBack, for screen reader and braille users first. See [Using Heidrun with a screen reader](screen-readers.md).

- New messages read aloud through the screen reader or a voice of its own, in the wording you choose, per buffer, with busy buffers summarised. What's read is chosen kind by kind, from channel messages and notices to joins and server replies. Mentions and private messages from other buffers, a new private conversation opening, and someone typing can be announced.
- Messages read the same when swiped to or on a braille display, with Brief wording and emoji counted or left out. Days and the first unread are headings; mentions are marked.
- Every message has screen reader actions, as do buffers and the people in the nicklist.
- Keys and commands for a keyboard, on Ctrl so they don't clash with screen readers, Ctrl+Shift+1 to Ctrl+Shift+0 to read recent messages, and every shortcut adjustable and listed in Android's shortcuts list (Meta+/).
- Speech commands: `/ftts`, `/speak`, `/stfu`, `/last`, `/again`, `/catchup`, `/unread`, `/speechignore`, `/spell`, `/count`, `/lag` and more, and Heidrun's own voice's speed and pitch.
- Heidrun's own Do not disturb, for a while or until turned off, with private messages and chosen nicks let through, and away set if you like. See [Do not disturb](alerts.md#do-not-disturb).
- Sounds and a distinct vibration for each event, each with its own switch and preview.
- High contrast themes, text up to 200%, Atkinson Hyperlegible, bold text, shapes before nicks, captions for sounds, a flash and the camera light for mentions, and larger touch targets.

## Networks

- Connect to several networks at once. Each has its own nick, login, channels and settings.
- Stormux, home of Heidrun's support channel, is set up already, along with other popular networks.
- Log in with SASL: PLAIN, SCRAM-SHA-256, SCRAM-SHA-512, EXTERNAL, which uses a client certificate, or an ECDSA key kept on the phone (ECDSA-NIST256P-CHALLENGE). Heidrun can make a certificate for each network.
- Connect through a SOCKS proxy or Tor, including .onion addresses.
- Use a ZNC or soju bouncer, with history replay and a separate history for each device. With soju, manage its networks from the app, load older messages, and keep your read position and mutes in step across devices; Ergo servers can keep you always on without a bouncer. With ZNC, choose per network whether to play back missed messages, everything ZNC kept, or leave it to ZNC; private conversations are played back too, your messages from other devices show up, and buffextras' joins and parts show as events. See [Using ZNC](znc.md), [Using soju](soju.md) and [Using Ergo](ergo.md).
- Open `irc://` and `ircs://` links from other apps.
- Stay connected in the background, reconnect automatically, and reconnect after your phone restarts.
- Push notifications through UnifiedPush, on servers that support it, so you can get messages without staying connected. With ZNC, the znc-push module does the same; see [Push notifications through ZNC](znc-push.md).

## Chatting

- Channels, private messages, notices and actions.
- Replies, emoji reactions and message deletion, on servers that support them, and Send again for a message the server refused.
- Upload a file from the message field, on servers that offer it, such as soju and Ergo.
- Insert emoji from the message field: recently used, a page for each kind, and a search by name or keyword in the app's language or English, such as "thumbs" or "heart". The emoji are Unicode's latest; those your phone can't draw are left out. Choose a skin tone, or None, as it starts, for emoji that come in them. The emoji open where the keyboard was, under the message field, so the conversation and your message stay on screen as you add them; the same button, now Show keyboard, brings the keyboard back, and Back closes them. Above the search, **Show keyboard** does the same, and **Delete** removes the emoji or character before the cursor, whole, again and again while you hold it.
- Text formatting, from its button in the top bar or Colour in the message field's text menu: bold, italic, underline, reverse and the 99 mIRC colours, for the message or the text selected. It opens where the keyboard was, under the message field, as the emoji do, with Show keyboard, Clear all and Done at the top, and the styles and colour tabs under them; only the colours scroll. Its button again, Done, Back or touching the message field closes it.
- Search one buffer with `/find`, or every buffer on a network with `/gsearch`.
- Find in conversation, in More actions or with `/find`: moves through the matches in the buffer, and past the oldest one loaded into the history kept on your phone. Left empty, it finds the messages that mention you. `/lastlog` lists them, and `/scrollback goto` goes to a time or date.
- Search the kept history, the saved logs, and a soju bouncer's history, from More actions, Search history (Search logs without kept history): in this buffer, this network, or everywhere, including channels you've left and networks you've deleted. Each result shows its line with the lines around it, and opens the buffer at that line. Put a phrase in quotes, and narrow it with `from:nick` and `in:#channel`.
- A list of the messages that mention you, with `/mentions`, kept across restarts with Keep history on.
- Keep history on your phone, off to start with, so a buffer opens with what was said before and scrolls back through it: for as many days as you choose, with events going sooner and a size limit if you like, and each conversation kept or left out. A conversation you close keeps its history, loses it, or asks; closed ones are listed to open again, export or delete. Export it all, or one conversation, as text.
- A Links list of what people post, across every network, when you turn it on: open, copy or share a link, or go to its message. `/url` opens the newest.
- Nick completion with Tab, command suggestions as you type `/`, and emoji suggestions as you type `:` and two or more letters of a name, such as `:thumbs`. A second `:` puts in the first, so `:heart:` becomes ❤️ and `:redheart:` does too. With no match, the letters in order still find one, as `:jacol:` finds 🎃. Choose and use one from the message field, with the arrow keys and Tab or Enter, or with its screen reader actions.
- Your own commands, with custom aliases.
- Ask before sending long pastes, with the option to upload them to a paste site.
- Typing indicators and read receipts, both optional, with BitlBee's contacts too, and your own CTCP VERSION and USERINFO replies.
- Times as the phone shows them, 24- or 12-hour, with or without seconds, or your own format, and the day's change as a heading or as a line.
- Image and video previews, and web page titles, when you turn them on.
- mIRC and ANSI colours, and text art that fits on screen.

## IRCv3

Heidrun supports a wide range of IRCv3 features, including chat history, read markers, account registration, message tags, replies, reactions, redaction, multiline messages, MONITOR and Strict Transport Security. The [settings reference](reference.md#network-options) explains how to choose which ones Heidrun asks for.

## Security and privacy

- TLS by default, with a warning before any unencrypted connection.
- End-to-end encryption: FiSH for channels and private messages, and Off-the-Record (OTR) for private conversations with irssi-otr, Pidgin and other OTR clients. See [Encryption](encryption.md).
- About, Licences lists Heidrun's licence and those of every library, font, sound and emoji list it includes.
- Trust on first use for self-signed certificates.
- No ads, no trackers, no account. See [Privacy](privacy.md).

## Channel operators and IRC operators

- Kick, ban, quiet, op and voice with commands or menus, and see the ban, quiet and exception lists.
- An IRCop tools screen and commands for network operators.
- Server notices for IRC operators, told apart by kind on UnrealIRCd, InspIRCd, Solanum and Ergo (people connecting and leaving, kills, bans, floods, netsplits and more): each shown and read, shown only or hidden, with its own sound and notification. Only in Heidrun, so your bouncer and other clients still get them all.

## File transfers

- Send and receive files with DCC, and chat directly with DCC CHAT.
- TLS-encrypted transfers and chats (SDCC), resuming interrupted transfers, and IPv6.

## Scripting

`.hex` scripts can add commands, react to messages and other events, show their own screens, and call web services. Scripts run sandboxed. See [Scripting](scripting.md).

Scripts can show things, get your attention with a notification, a flash, a vibration or a captioned sound, change what's read aloud, and draw screens with headings, named buttons and live text that work for everyone, with or without a screen reader. See [Accessible scripts](scripting-for-screen-readers.md).

## And more

- Themes, fonts and text sizes.
- Chat logs, a file for each conversation or one for each day or month, kept as long as you choose, with export.
- Backup and restore of your networks and settings, including backups made by HexDroid.
- English and 15 other languages.
- Phones, tablets, Chromebooks and Android TV.
