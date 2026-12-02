# Changelog
All notable changes to Heydrun are documented here, including HexDroid's history from before the fork.

## [1.8.3] Unreleased
### Heydrun
- A new icon and logo: a blue morpho butterfly in a speech bubble, with the braille letter h on one wing, round lower wings with spokes like wheels, antennae sending out sound waves, and a red rose for the bubble's tail. The logo's upper wings are two speech bubbles. It's described in words on the About screen, the website and the README, and works as a themed icon in one colour.

### Settings
- System info has a heading of its own, Parts that say who or where you are, for the time zone, mobile carrier and IP addresses, moved from Parts that reveal more, and a new Device name part: the name the phone was given in its settings, often its owner's. New parts too: data used since restart, the phone's and Heydrun's, and how many times the phone has started; under the revealing ones, the Wi-Fi standard, band, link speed and security, never its name. Software names HyperOS, MIUI, ColorOS, EMUI and vivo's own, as it did One UI. Each is off until chosen, with its own All on and All off, which the revealing parts' buttons leave alone.
- From the server, a new part of Chat & Messages, gathers what the server tells everyone: Hide MOTD on connect, Where wallops show (moved from Server notices, as anyone with +w gets wallops) and the two settings below. Server notices is now Server notices for IRC operators, as it's only theirs.
- Where errors show and Where channel errors show, under Chat & Messages, From the server: the server's errors were only in the server buffer, so one about what you typed, such as You're not channel operator after a /kick, wasn't heard where you were. Now they show in the buffer you're in too, and those about a channel in that channel as well, by default; each can be the server buffer only, the channel, or every buffer.
- Channel modes apart in the channel list, under Chat & Messages, off by default: where the server puts a channel's modes before its topic, such as [+nt] on UnrealIRCd, they're shown after it, on their own. Off, the topic is as the server sends it.
- A paste of many lines that starts with a command, such as /quit, is held by Ask before sending long pastes before the command runs, and Send lines sends it as text. Before, the command ran at once.
- Show away messages once, under Channel events, on by default: someone's away message, which the server sends with each message to them, is shown the first time and again only when it changes or they've been back. A /whois always shows it.
- When Android's Do Not Disturb is on, in In-app sounds under Play sounds in the background: Follow it, the default, keeps Heydrun's sounds in the background quiet during Do Not Disturb or a mode such as Sleep, unless Heydrun is let through it in Android's settings; Play anyway plays them through it. The debug report says why they're quiet.
- Aliases has a page of its own in Settings, out of Extras: Add an alias at the top, each alias a button that opens its own page, and Remove last. Its help is translated.
- More actions in groups: the conversation you're in first, then finding things, the network, Heydrun's own, and Exit. A message's actions put Reply near the top and Delete last; a person's put Mention before Whois.
- Settings in twelve pages, ordered as they're most used: Accessibility, Keyboard, Notifications, In-app sounds, Chat & Messages, Appearance, Connection, Extras, Privacy, Media and files, History and logs, and Backup & Restore. Keyboard shortcuts have a page of their own. Extras holds System info, Now playing, scripts (all their settings together), aliases and the raw protocol log. Highlights and Server notices are under Notifications, the ignore list under Privacy, where the panes show and the topic bar under Appearance, file transfers with media, and server history with logs. IRC is now Connection. Search finds each setting where it is now.
- Keep history, in Settings, History and logs, off by default: conversations kept on your phone, where no other app can read them, so a buffer opens with what was said before and you can scroll back through it, even offline. Once nothing older is kept, a server that keeps history is asked, as before. Search logs searches it too. Kept for 90 days unless you choose otherwise, with Delete history. The welcome screen asks about history, text logs and encrypted messages, all off unless chosen.
- Kept history has a page of its own in History and logs, with Delete events sooner (off by default), a size limit, Scroll back through messages only (off), Export all history, as text files, and each conversation set to follow it, always keep or never keep, in its settings or with `/chanset history`. Reactions are kept, and the Mentions list outlasts a restart.
- Find in conversation, in More actions and `/find`, reaches into the kept history past what's loaded; `/lastlog` and `/scrollback` (`/sb`) work as irssi's. Search history finds kept lines with the lines around them, opens them where they were, and still finds lines from channels left and networks deleted.
- Close the buffer when you part, under Chat & Messages, off by default. Closing a conversation keeps its history, deletes it, or asks, with Export first; Kept history lists closed conversations to open, export or delete, and each conversation's settings can export its own.
- Find in conversation left empty, or `/find` on its own, finds the messages that mention you, older ones in the kept history too.
- `in:#channel` in Search history and Search logs, beside `from:nick`, narrows it to one conversation.
- Going to a search result, a mention, a time or an older match before what's loaded brings in every kept line between, up to 5000, so none is skipped.
- Load older messages in More actions, and `/sb older`, from anywhere in a conversation, saying when the older lines are in or that there are none.
- Page Up and Page Down move a whole screen by default, or, under Keyboard, a screen keeping a line in view, as before, or half a screen; with a screen reader on, the line at the top is read. Go to the oldest message kept, Ctrl+Shift+K.
- Show the time only when it changes, under Show timestamps, off by default.
- Time format, under Show timestamps: as the phone does (12- or 24-hour), 24-hour, 12-hour, each with or without seconds, or a pattern of your own, used for the chat, the unread marker and reading aloud.
- Day changes: Today, Yesterday or the date as a heading, irssi's "Day changed to" line as a heading with the time in front, or nothing.
- Logging, once on: a new file each day or month, joins and the like, private conversations, colours and formatting, and irssi's day-changed lines, each a setting; each conversation can follow, always or never log, with `/chanset log`. Keep logs for now deletes whole days or months, and trims old lines from a conversation's one file; before, a quiet log went whole and a busy one was never trimmed.
- Log encrypted messages is now Keep encrypted messages, and covers the kept history as well as the logs.
- The invite settings are under Chat & Messages, and Join channels you're invited to is now Auto-join on invite.
- System info has All parts on and off, and All revealing parts on and off; `/sysinfo safe` sends the parts you have on without those that reveal more. `/sysinfo settings` opens System info, and `/np settings` the Now playing settings. Server notices has All sounds on and off, and All notifications on and off.
- Buttons that turn many switches on or off say so at once, and a new message replaces the one showing rather than waiting for it to go.
- `/nlist` shows or hides the nick list however the chat shows it, as the pop-up list too, where before it changed only the side panel's setting. `/names`, and `/n` and `/nicks` with it, lists a channel's people as irssi does, in columns that fit the screen with the total after, from Heydrun's own list for a channel you're in; `-ops`, `-halfops`, `-voices`, `-normal` and `-count` narrow it.

### Screen readers and braille
- In the script editor, Where am I, Read line and the other answers are said after the menu closes, where before the screen reader read the menu closing instead. Copy debug info shows its report a line at a time, where it was one item to read all at once.
- Keep the screen on, in Settings, Accessibility, under Read aloud, off by default: while reading aloud, so a long message or a run of them isn't cut off by the screen turning off, or all the time Heydrun is on screen.
- Read aloud from, under Read aloud: the buffer on screen, the buffer you're in, or every buffer, as mIRC With Speech and AdiSpeak read them, with where each line from another buffer is from, such as "In #rust, alice: hi".
- Read aloud on this network, in the network editor: all messages, only mentions or off for a whole network, under each buffer's own choice.
- Caps Lock check, on by default: after a message sent all in capitals, Heydrun asks whether Caps Lock is on.

### Scripts
- Browse scripts is a short list: one button for each script, its name, summary and whether it's installed, under a heading for each category, with a category to show and a search. Each opens a page of its own with what it does, its commands and their help, what it reaches, and Install, Update, Turn on or off, Edit and Remove; Back from the editor returns to it. Repositories and installing from a link have their own page, and Update all updates every script you haven't changed.
- New script, on the Scripts screen, names a script of your own and opens the editor to write it, with Where am I, Go to line and Find, where Paste had only a small box. A name already installed is refused, saying to edit that one instead.
- Scripts have categories, Fun, Games, Text effects, Tools, Channel moderation and Music and media, and a short summary. A script in Games has the Game badge, in place of @game.
- Sixteen new scripts in the catalogue: rps, roulette, hangman and slots; fortune, quote and karma; smallcaps; calc, seen, weather, define, remind and tell; greet and poll.
- The script language: a built-in function or field comes before a script's alias of the same name, so a script's /calc no longer takes $calc() from every script. unsetat takes an entry out of a map or list. A ; straight after text is text, so a message can have one; a note after code still needs a space before it. An alias used without brackets gives back its list or map.

### IRC
- When NickServ says your nick is registered and asks you to identify, on a network with no login set, Heydrun offers to: enter the password and choose Identify. Ticked, Log in with it each time I connect keeps it, as the SASL login where the network offers SASL over TLS, else as the Service auth command. Not now isn't asked again until you reconnect.
- Disconnect if the login fails, in each network's SASL settings and on to start with: when SASL login fails, Heydrun quits before finishing connecting, so no channel sees you without your account or its hidden host, and doesn't reconnect until you've fixed it. Off, it carries on connected without logging in, as before.
- QuakeNet: with a Service auth command of `/msg Q@CServe.quakenet.org AUTH username password`, Heydrun logs in to Q by CHALLENGEAUTH, with HMAC-SHA-256, so your password is never sent, and channels wait for Q's answer as they do for NickServ's.
- Regain primary nick asks NickServ to free your nick when you're logged in to your account, as by SASL: GHOST on Atheme and Ergo, then RECOVER on Anope, with no password sent. An old session of yours, left from a reconnect, no longer holds it for minutes until the server drops it.
- With a Service auth command, channels wait to be joined until NickServ says you're identified, or that the password is wrong, for up to 10 seconds, rather than being joined before it has answered, when a channel that needs you identified would turn you away.
- Spaces at the start of a message are sent as typed, so an indent in code or text art is kept, and a line that starts with a space, such as " /quit", is sent as text rather than run. Before, they were dropped. Spaces at the end still are.
- What you type goes before what scripts and now-playing announcements send, so a busy script never holds up your reply. And each network has a Sending pace, in its Connection settings: as most servers expect (the default, as before), more carefully, faster, or off.
- Scripts can see where you are on IRC: `$networks`, `$chans`, `$nicks(#chan)`, `$usercount`, `$topic`, and `$isop`, `$ishop`, `$isvoice` and `$ison` for a nick in a channel, as mIRC scripts can, so a brag script can count your channels, ops and people.
- How /sysinfo writes its values, in System info's How it's written, as other clients' sysinfo scripts let you choose: sizes in GB counted in 1024s, in 1000s or GiB; 0 to 2 decimal places; memory and storage as the total, with used and free, or with percentages; time since restart as 2d 3h 4m 5s, without seconds or in words; temperature in °C or °F; and commas, bars or bullets between parts. Each starts as it always was.
- /sysinfo has more parts: cameras and their megapixels, and the vibration motor; and under Parts that reveal more, where sound can play (a hearing aid among them), keyboards attached such as a braille display's, the keyboard you type with, and developer options with USB and wireless debugging. Software adds One UI on a Samsung and the Play system update; features add dual SIM and AV1; screen adds how long it waits before turning off; build adds the bootloader. Under each part's switch in System info, read with it, is what it sends from your phone.
- /sysinfo's Screens part, and $screens: how many screens and each one's size, resolution and top refresh rate, and whether it's off; from Android 16 QPR2, a flip or fold phone's other screen too, while it's off. No permission needed.
- /np has more of what's playing: album artist, genre, year, track and disc number, composer, show, length, position, time left and progress, playing or paused, speed, where it's heard, volume, and a Spotify or YouTube link; one the player doesn't give leaves no empty brackets. Each is a variable too.
- Announce what's playing, per buffer, in its settings or with /np auto, as AMIP does: what's playing is said there when the track changes, once it has played a while, never twice running or while paused, and at most once every few minutes, as set in Settings, Extras, Now playing.
- BitlBee: typing works both ways with your IM contacts, as BitlBee's own TYPING messages, once `typing_notice` is on in BitlBee, directly or through ZNC; and `/bitlbee <command>` sends to its root, with its commands suggested as you type.
- Variables, as in irssi, in your own CTCP replies, quit, part and away messages, and aliases: irssi's `$J` for the version, `$N`, `$Y` and `$Z`, and your phone's, such as `$model`, `$battery`, `$network` and `$screenreader`. None needs a new permission, and each is sent only where you put it.
- /sysinfo has a page of its own, Settings, Extras, System info, with a switch for each part in place of the format text, and many new parts: battery health and power, chip, processor speed, OpenGL ES and Vulkan, display and screen, whether the phone folds and how, hardware and its features, sensors, security patch and kernel, time awake, Heydrun's own build and connections, and, under Parts that reveal more, off until chosen: how you're online, screen reader, accessibility features and tools, automation apps such as Tasker, other services using accessibility, build, baseband, time zone, carrier and IP addresses. None needs a permission; each is a variable too.
- Identify again when NickServ asks, for each network in its editor, with its Service auth command: when NickServ asks you to identify after you've connected, as when services restart or you get your nick back, the command is sent again, on the network's own nick only, only to its own NickServ, and not twice within 30 seconds. On to start with, but off for a bouncer, whose own NickServ module can do it. With it, NickServ's name, for networks where it's called something else, and the services host NickServ is answered from; blank trusts the NickServ that first speaks after connecting.
- Post-connect commands fill in variables, as quit messages do; a line with a password in it, such as identifying, /oper or GHOST, is sent as written, so a password with a $ in it isn't changed.
- /sysinfo names the screen reader on, by its own name, as Heydrun now asks Android to show it the accessibility services on, which needs no permission.
- Server notices, for IRC operators, in Settings, Notifications: each kind of server notice, on UnrealIRCd, InspIRCd, Solanum (Libera, OFTC) and Ergo, is shown and read aloud, shown only or hidden, with its own sound and notification: people connecting, leaving and changing nick, a whois on you, oper up and failed attempts, oper override, rehash, kills, bans and their removal, floods, netsplits and servers linking. A notice is read short, such as "Kill: spammer, by alice, Spamming". People coming and going are shown only to start with. Nothing changes on the server, so a bouncer and other clients, such as irssi, still get every notice. On UnrealIRCd, Heydrun asks for `unrealircd.org/json-log` and goes by the server's own name for each.

### Sound and vibration
- Kicks have sounds of their own, no longer part's: someone kicked, part's two tones and the door slammed behind them, and you kicking someone, your shove and part's tones as they go, each with its own vibration. Parts keep part's sound, and its switch is now just Parts.
- Play sounds in the background, in Settings, In-app sounds, off by default: with Keep the connection alive on, Heydrun's own sounds play while it isn't on screen too, instead of notification sounds, as irssi-sound does. Android's Do Not Disturb keeps them quiet, and after the phone restarts they wait until Heydrun has been opened once, as Android 17 requires.
- Use in-app sounds for notifications, in Settings, Notifications, under Notification categories: gives the notification categories the in-app sounds as you've set them, after asking first, as Android only lets an app change a category's sound by making it again. Importance, vibration, lights, badge, lock screen and Do Not Disturb are kept; anything else set in Android's settings is reset.
- In-app sounds have a Settings category of their own, with each event's sound under a heading for its kind.
- Twelve new sounds: being made an operator or given voice and losing either, being banned or finding a channel locked, a netsplit, a knock, NickServ asking you to identify, logging in or failing to, and a new memo.
- Four sounds for an operator's server notices, in irssi-sound's style: someone connecting, someone leaving, trouble such as a kill, ban or flood, and the rest, each with a vibration of its own.
- Heydrun's own sounds are made again in irssi-sound's style, from the same four textures: two triangle tones for arriving and leaving, layered sweeps for something said or changed, plucked strings for something for you, and noise knocks for the server or a shut door.
- Every sound's vibration follows the sound: irssi-sound's are timed from the sounds themselves, and Heydrun's own come from their notes, a tone or knock a thud, a pluck a click, a run of plucks a spin, and a note higher or lower than the last a rise or a fall.
- Sound volume and Sound level are in Settings, In-app sounds, with the sounds they set; Notifications says where each set of sounds is changed.
- Sound packs: a folder or zip of sounds named after events sets them all at once; packs for mIRC With Speech, AdiIRC and irssi-sound work too.
- Sounds for messages and events, in Settings, In-app sounds: the buffer on screen, as before; the buffer you're in, even in the background; or every buffer, as irssi-sound and AdiIRC play them.


### Fixed
- System info's sound part says where sound plays now. It named everything connected, so with a Bluetooth hands-free link for calls it said Bluetooth while sound came from the speaker, and never said speaker at all.
- System info's Wi-Fi security called WPA3 enterprise "WPA enterprise", and its 192-bit form plain "WPA3 enterprise". Both are named as Android names them now.
- A script's web request that's redirected to another site no longer takes the script's headers with it. A token sent with `-h`, such as an Authorization header, went to wherever the site redirected, and in the clear if that was an http:// address. Headers now follow a redirect only within the same site.
- A client certificate with an Ed25519 key, as Libera.Chat's CertFP guide makes, can be used. It couldn't be read at all before, and even read, Android only ever asked for an RSA or EC key, so the certificate was never sent. A phone whose Android can't use Ed25519 says so when you save, and suggests Certificate for this network instead.
- Replacing a network's client certificate with a file that couldn't be used deleted the certificate it had, so it connected with none. The old one now stays until the new one is in.
- A client certificate chosen with a key that isn't its own is refused when you save the network, saying the key doesn't match. Before, it was saved, and the server only turned it away when connecting. A certificate file with its chain in another order works too: the one the key is for goes first.
- A client certificate's key in the form `openssl ec` and `openssl ecparam -genkey` write, beginning EC PRIVATE KEY, is accepted. Before, only the PRIVATE KEY form was, and Heydrun asked for that.
- A conversation whose name ends in a date, such as #release.2020-01-01, has a log of its own. Its log file was taken for one day's file of #release: deleted whole once that date was older than Keep logs for, and read back as #release's lines.
- Restoring a backup without a network you were connected to no longer leaves that network's server buffer behind, saying Disconnected, for a network that's gone.
- A file offered over DCC whose sender connected and hung up without sending any of it is a failed transfer, not a received one. Before, Heydrun said the file was received and a script's FILERCVD event got the path of a file that wasn't there.
- A password field with Show password chosen is no longer marked as a password, so a screen reader reads what's in it. The dots Android draws kept the mark after Show.
- Deleting a connected network no longer leaves its server buffer behind, saying Disconnected, for a network that's gone.
- /op, /deop, /voice, /devoice, /halfop and /dehalfop take several nicks, sent as many to a line as the server allows. Before, a second nick was taken for the channel, so `/op bob carol` sent a mode to a channel named carol.
- An IRC link written `irc://server/#channel?key=secret` joins #channel with its key. The key was read as part of the channel's name, so the join failed.
- /knockout lifts the ban it set when the time is up. It banned by host but lifted a ban by nick, which didn't match, so the ban stayed for good.
- With DCC turned off, a file someone offers can no longer be accepted, as a chat already couldn't: Heydrun says DCC is off in settings, and the offer waits until it's on.
- On Ergo, NickServ refusing your password ("Authentication failed: ...") played no Identify failed sound, and accepting it ("You're now logged in as") was missed too. Both are recognised now, as Anope's and Atheme's were. So are OFTC's NickServ, DALnet's (its "This nick is owned by someone else", and IDENTIFY sent to NickServ@services.dal.net), and the services that do NickServ's job under their own names: Undernet's X, QuakeNet's Q and GameSurge's AuthServ.
- A WHOIS for someone not online said only "No such nick/channel", not who, and its End of WHOIS went to the server buffer rather than where you asked. Now it says the nick, as the server does, and all of it is where you asked. "No such server" and "No such nickname" say what they name too.
- A notice you sent to a channel with /notice was shown twice on servers with echo-message: once as you sent it, and again as the server sent it back.
- Your reaction is on the message as soon as you choose it, so the message is read with it. Before, it only appeared once the server sent it back, which some servers don't, so a reaction could make its sound and still never show. Where the server won't pass reactions on, as its CLIENTTAGDENY says, React isn't offered at all, rather than saying "Reacted with" for something that went nowhere.
- Leaving a conversation told the server you had read up to the last line shown, Heydrun's own lines too, by the phone's clock rather than the server's: a phone clock running ahead could mark later messages read on your other devices. It also left out the milliseconds when they were zero, which strict servers refuse, and sent it again with nothing new. Now it sends the time of the last message from the server, exactly, and only when it's later.
- The quiet list on Libera and other Solanum servers showed every quiet as one entry, "q". Each is now listed with its mask, who set it and when.
- A channel's ban, quiet, exception or invite list left open now follows changes made while it's open, by you or anyone else.
- A conversation's settings changed quickly, such as muted and unmuted, or pins moved one after another, could go back to an earlier change for a moment while they were saved.
- Someone unignored just after being ignored, or ignored for only some things such as notices, could be ignored again, or for everything, for a moment while the change was saved, so a message then was hidden. The same held for DCC auto-accept.
- A setting changed twice quickly, such as Do not disturb turned on and off, could go back to the first change for a moment while it was saved, so a message then was held back as if Do not disturb were still on.
- Someone added to the notify list just as you connected wasn't watched until you reconnected, and someone removed then came back.
- Renaming a network so only its capitals changed, such as Libera to libera, left its logs where Heydrun no longer looked, so it seemed to have none. They now move with it.
- A DCC file whose name has spaces, sent without quotes, couldn't be resumed: the resume request was misread. And a received file with a name over 120 characters lost its extension when shortened; it now keeps it.
- A message arriving just as a DCC send finished could vanish from its buffer.
- The network editor opened on the page you'd last had open, such as Connection, even after saving and coming back, so you had to go back to its list of sections first. It now opens at that list each time; a trip elsewhere in the middle of editing still comes back to where you were.
- With the encoding on auto-detect, Arabic in windows-1256 is no longer read as Cyrillic, nor Russian in KOI8-R as windows-1251 with every word's case swapped.
- Commands send their text as typed: /msg, /notice, /topic, /away, /quit, /raw, /oper, /register, kick and ban reasons, CTCP, metadata and the services shorthands no longer close up spaces, so ASCII art, code, a raw line, or a password with two spaces in a row arrive as typed.
- Scripts: a comparison no longer splits on an operator inside a function's arguments, such as `$replace(%s,==,-) == x`; `foreach` over text skips runs of spaces instead of giving empty words; and `foreach` takes a call with spaces in it, such as `$split(a b c)`, as its collection.
- In-app sounds play from the start: with networks connecting as Heydrun opened, no sound, the connected sound included, played until they had connected, as the sounds were still loading.
- Reacting to a message said nothing to a screen reader, and the message was read without its reactions, so a heart you'd added went unnoticed. Reacting now says "Reacted with" and the reaction, and a message is read with its reactions, yours first, as Google Messages does.
- A reply in a channel showed in irssi and HexChat, which don't support IRCv3 replies, as a plain line with no sign of whom it answered. Name who you're replying to, in Settings, Chat & Messages, on by default, starts it with their nick.
- An invite while Heydrun was open only added a line to the server buffer, so someone in a channel saw nothing. It now shows in the buffer you're in too, as in HexChat and irssi, as Where invites show, under Chat & Messages, sets, and notifies with its Join button, with While you're using Heydrun, under Notifications; both do by default.
- Exit could end Heydrun before your quit message was sent; it now waits for every network's, up to two seconds.
- Part message, in Settings, Connection, was never sent; `/part` without a reason and closing a channel now send it.
- Notices and your own, being opped and voiced, and other pairs vibrated alike, differing only in strength: every event's vibration now has its own shape and follows its sound, notice four quick clicks like its machine-gun bursts. The file and chat offer has a sound of its own, no longer close to a join's, and someone quitting sounds cleaner on a phone speaker, quieter as in irssi-sound.
- On and off, the vibration type for a phone with a simple motor, makes each pulse at least 40 ms and 60 ms apart, so they don't run together; the vibration types are described in Settings.
- On a server whose clock is off, live messages and notices are no longer taken for replayed ones, which kept NickServ's and MemoServ's sounds quiet: Heydrun measures the server's clock from the welcome, PING and PONG, as Textual does, and behind a bouncer from the echo of each message you send.
- Show the server's time, in Settings, Chat, under Show timestamps, off by default: a new message shows when it arrived, by your phone's clock, as in irssi, rather than the server's time beside your own lines' phone time. On, every message shows the server's time, yours from its echo, as in Textual.
- Messages you send no longer stay at the bottom of a channel while replies collect above them, on a server whose clock runs behind: a live line keeps the place it arrived in.

## [1.8.2] 2026-11-28
### Heydrun
- Heydrun has a support channel, #heydrun on irc.stormux.org. Stormux, first in the network list, joins it for you; the intro tour has a Need help? step pointing to it, which offers to add Stormux back if you removed it; and About has Join the support channel.

### Fixed
- In a section of the network editor, such as Connection, the button at the top that goes back to the list of sections was read as Cancel, so it seemed there was no way back but the back gesture. It's now read as Back.
- Leaving the network editor without saving, with Cancel or Back, now asks "Discard changes?" when you've changed something, instead of losing the changes at once.
- Turning the phone while typing, such as a braille keyboard switching to landscape, rebuilt the chat screen when it became wide enough for the buffer list beside it, so the message field lost focus and the keyboard closed. The keyboard now stays open.
- With ZNC, Heydrun asked for playback on every channel it joined, as messages to `*playback` that ZNC copied to your other clients, so irssi opened a query for it; so did setting up push and ZNC networks. It now asks for everything once after connecting, from the newest line seen, as Textual does, and sends its own module commands with ZNC's `ZNC` command, which other clients don't see. Showing the member list no longer asks ZNC for NAMES again, which irssi printed as a member list.
- Regain primary nick no longer runs through a bouncer, which keeps the nick itself, so it doesn't fight the bouncer and your other clients for it. Closing a private message on ZNC clears ZNC's copy of it, as Textual does, so playback doesn't bring it back.

## [1.8.1] 2026-11-28
### Screen readers and braille
- Settings, Accessibility is in a new order: Voice (Speak with, speed and pitch) first, then Read aloud, Messages from other buffers, under a heading of its own, How messages read, and Spoken alerts.

### Fixed
- A notice written to you, such as NickServ's answer to `/ns help`, made no sound and wasn't read when it opened a buffer you weren't looking at. It now plays the notice sound wherever it lands, as irssi-sound does, and a private buffer opening where you aren't looking is said, such as "New query with NickServ". Read private messages from other buffers, in Settings, Accessibility, off by default, also reads it, such as "NickServ privately: …": private messages, and notices written to you, a service's one line per burst. Announce mentions from other buffers now reads only mentions.
- Day headings and the first unread line were shown below the message they belong to, so a screen reader read the day's first message before its heading. They now come before it.

## [1.8.0] 2026-11-28
Heydrun's first release under its own name: HexDroid, taken rather too far for screen reader and braille users.

### Heydrun
- Heydrun is a fork of HexDroid by boxlabs, with its own name, icon, package (`fail.terrible.dev.heydrun`), guides and website (dev.terrible.fail/heydrun). HexDroid's own extras still work between the two: encrypted chats, read receipts, and restoring HexDroid backups.
- Releases come in two channels on GitHub: stable, and dev pre-releases built from the `dev` branch on every change. Obtainium can follow either.
- The setup asks for notifications and unrestricted battery on a permissions step, explaining each, with phone makers' own battery limits and a link to dontkillmyapp.com, instead of at launch.

- Connect when Heydrun starts, in Settings, IRC, on by default: whether the networks set to connect automatically connect when you open Heydrun. Off, you connect them yourself, and Reconnect after device restart still connects them after a restart.
- Settings search finds ten more switches, among them Read the topic when you join, Do not disturb's away and private messages, and Ask before opening IRC links.
### Screen readers and braille
- With events read aloud, each kind (joins, parts, quits, nick changes, topics, kicks, modes) can be on or off, and Read the topic when you join reads a channel's topic and who set it as you join.
- Ctrl+Shift+Space reads the reviewed message again and Ctrl+Shift+C copies it. Go to newest is now Ctrl+Shift+J and Review the newest Ctrl+Shift+N, off keys the screen reader and text editing use. Stop speaking interrupts the screen reader too.
- Reactions have sounds and vibrations of their own, someone reacting to your message and your own reaction, each with its own switches. Reactions to your messages, under Notifications, off by default, also notifies you and has the screen reader say it.
- A notice a person sends you notifies as a private message does; a service's, a bouncer's, the server's and a bot's don't.
- Notify for every message, in a channel's settings, notifies for all of its messages, in a Channel messages category of their own; muting still wins.
- A reply to one of your messages counts as a mention, so it notifies and sounds as one, even without your nick in it.
- Disconnecting yourself shows the server's goodbye in its own words, as irssi and HexChat do, then Disconnected, instead of the goodbye twice as a "Server error".
- What's read aloud is chosen kind by kind, as irssi's message levels under plainer names: channel and private messages, actions, channel and private notices, CTCP replies, DCC, server replies, server notices, wallops, invitations, Heydrun's notices and notes, and each event. Mentions are always read. `/set speech_levels +JOINS -CRAP` changes them with irssi's names. These replace the events switch and its event chips, and earlier choices carry over.
- Server and service notices, such as NickServ's, are read aloud as messages rather than held back as events, and in the server buffer everything is read, as in a status window. Connecting says "Connecting to" the network at once.
- Move to top and Move to bottom join Move up and Move down for reordering networks, as drag handle actions and on TV's network page. Stormux is first in the network list.
- More actions ends in groups: Networks, Reconnect and Disconnect; Scripts, Settings and About; then Exit, last.
- Sending while disconnected says Not connected, and no longer marks the buffer unread.
- Announce mentions from other buffers also says invites, the notify list, failed transfers and being kicked, which otherwise only sounded.
- Losing the phone's network, Reconnect and Disconnect tidy up as a server's disconnect does: scripts' on DISCONNECT runs, channels' member lists clear, and messages still waiting for the server's echo are logged.
- A server closing the connection, as for a ping timeout or a ban, shows its reason once instead of twice.
- A failed connection, a failed login and a connection Heydrun stops retrying are said wherever you are too, once, with the network's name.
- Connecting and disconnecting are said wherever you are in Heydrun, "Connected to Libera.Chat" and "Disconnected from Libera.Chat", the Networks screen included; in a buffer on screen, its own line with the reason is read instead.
- Read new messages aloud, on by default, through the screen reader or a text-to-speech voice of its own, with the word order, time, brackets and a template of your choosing. Each buffer can read everything, only mentions, or nothing. Busy buffers can be summarised instead of read line by line. Events and your own messages can be read too.
- Messages are read the same way when you swipe to them or feel them on a braille display. Brief wording leaves out the time, the "37 of 400" position and user@host on joins. Repeated emoji can be counted ("3 face with tears of joy") or left out.
- Mentions and private messages from other buffers can be announced, such as "alice in #rust: hi", and someone starting to type can be said or sounded, per buffer.
- Each day and the first unread message are headings; buffers can open at the first unread. Messages that mention you are marked with a bar and a bold sender, and read with "Mentions you".
- Every message has screen reader actions: reply, react, copy, open each link, nick and channel. Failed sends say "Not delivered" and offer Send again; deleting asks first. Jumps move screen reader focus too.
- Every button, symbol and status has a spoken name; unread counts, mentions, nick modes, away, encryption and reply quotes are read in words; screens, sheets and dialogs announce themselves; headings, list positions, expand and collapse, and disabled states are all reported. Bullets, which screen readers read as "bullet", are gone from what's shown.
- The script editor, intro tour, setup steps, colour picker, channel list, log search and transfers were reworked for screen readers.
- The intro tour is interactive, as SandFly's tutorial is: some steps ask you to open the buffer list and close it, type in the message field, and open More actions and close it, and go on once you have. Each step is spoken, with Done after a task, and the screen stays usable throughout, for sighted users and screen readers alike.
- Back closes the buffer list instead of leaving the app with it open.
- Messages also have Copy, Custom reaction and Delete in their actions menu; buffers and tabs have Close; people in the nicklist have Open query, Whois and Mention. A refused message shows a notice with Send again.
- Drop-downs say whether they're open and which choice is current, settings switches are read with their description, fields with a limit count their characters, and every IRC colour has a name. Focus returns to what opened a sheet when it closes.
- The dividers beside the side panes are named and adjust like a slider, with Wider and Narrower actions; their touch strips are 24 dp, and Settings, Chat has width sliders for each pane.
- Network tabs show the connection by shape as well as colour, mention badges show @, your own reactions are outlined, and ASCII art has zoom buttons as well as pinch.
- Each network's drag handle is named for it and says where a move put it; each tour step is read once; the floating window's tabs are larger; errors in the bouncer network form and the hex colour field are announced.
- Password fields have a Show button and follow Android's Show passwords; the overflow menu's rows are full size; away nicks and two icons keep full contrast.
- Speech commands, as in mIRC With Speech and AddiSpeak: `/ftts [on|off|here]`, `/tts voice|reader`, `/ttsrate`, `/ttspitch`, `/speak`, `/stfu`, `/last [#chan] [n]`, `/catchup [n]`, `/unread`, `/speechignore` and `/speechunignore` for a nick or channel, `/count`, `/lag`, `/typing` and `/spell [word]`.
- Voice speed and Voice pitch, under Accessibility, Spoken alerts, for Heydrun's own voice; the screen reader keeps its own.

- Dialogs work one way everywhere: Cancel first and the main button last, the title read as a heading, and a main button that can't be used yet saying what's missing instead of sitting greyed out. Risky choices, such as connecting without encryption or accepting files without asking, are marked, and on a TV focus starts on Cancel for them.
- A switch that's off because of another says which to turn on first, as Reconnect after device restart does for Keep the connection alive, and Push notifications says a push app is needed.
- Focus stays in place when a bouncer network's Import becomes "Already imported", or Import all goes.
- `/x3`, `/cp`, `/win`, `/w` and `/nowplaying` appear in the command hints.
### Encryption
- In a conversation with encryption on, a message someone sent unencrypted is marked with an open padlock and [not encrypted], said first when read aloud.
- Log encrypted messages, in Settings, Logging, is on by default; turned off, messages in encrypted conversations stay out of chat logs.
- Scripts can read encrypted messages, in Settings, Privacy, is on by default; turned off, scripts see none of the messages in an encrypted conversation.
- Off-the-Record (OTR 2 and 3) for private conversations, working with irssi-otr, Pidgin and other OTR clients. It sits in Secure Chat beside +AGE, +AGM and FiSH, with the same padlock and [Off-the-Record] before each message; start, end, compare fingerprints and verify by a question there or with irssi-otr's `/otr` commands. Heydrun answers when someone else starts it, keeps it across reconnects, and sends nothing unencrypted after the other side ends it.

### Links
- An optional Links list, as IRC clients' URL catchers keep: Collect links, in Settings, Chat & Messages, off by default, keeps the links people post on every network, and Include your own links adds yours. Open it from More actions or with `/urls [filter]`; each link reads with who posted it, where and when, and can be opened, copied, shared, removed or followed to its message. `/url [n]` opens the newest or nth newest, `/url copy [n]` copies it and `/url clear` empties the list. The newest 200 are kept until Heydrun closes, and links in encrypted buffers only while encrypted messages are logged.
- Scripts get an `on URL` event for each link added, with `$url`.

### Keyboard
- irssi-style keys, held with Ctrl because TalkBack, SandFly and other screen readers keep Alt: Ctrl+1 to Ctrl+0 and Ctrl+Alt+1 to Ctrl+Alt+0 for buffers 1 to 20, Ctrl+Shift+A for the next with activity, Ctrl+N and Ctrl+P, Ctrl+X for the next network, and Ctrl+A (twice to select all), Ctrl+E, Ctrl+U, Ctrl+W, Ctrl+B, Ctrl+K, Ctrl+- and Ctrl+O in the message field.
- Ctrl+Shift+1 to Ctrl+Shift+0 read the last ten messages without leaving the message field; Ctrl+Shift+Up and Down step through them; Ctrl+Space stops speech. Ctrl+G goes to a buffer by name, Ctrl+Shift+S says what's unread, Ctrl+J jumps to the first unread, Page Up and Down scroll.
- Every chat shortcut can be changed in Settings, Accessibility, Keyboard shortcuts, including the modifier held with the number keys; choosing Alt gives irssi's own layout.
- irssi-style commands: `/window`, `/w`, `/wc`, `/j` and `/q`, and `/set`, `/toggle` and `/chanset`, which read and change every setting by typing.
- The chat's shortcuts are listed in Android's keyboard shortcuts list (Meta+/), with the keys you've chosen.

### Sound and vibration
- Settings are sorted into sections with headings in Appearance, Chat and IRC, as in Notifications and Accessibility; Swipe to reply moves to Chat. One-page settings has Go to section, and jumps straight to a section, putting the screen reader on its heading.
- Network tabs read as the network's name, connection and unread count, in that order, and a network's lag reads in seconds ("Lag 0.3 seconds").
- **Read units in full**, under Accessibility, Reading, off by default, reads file transfer sizes, speeds and times as words ("823 kilobytes per second, 4 minutes, 30 seconds left"), for speech engines that spell "KB/s" out letter by letter.
- Settings, Notifications, Sound explains that notification sounds are Android's, changed in each network's categories, and in-app sounds Heydrun's; Play now plays the sound your network's notifications really use.
- Repeat alerts, under Notifications, alerts again every 2 minutes for a mention or private message still unread, once up to ten times, as Signal's does.
- Mute a conversation for 1 hour, 8 hours, 1 day, 1 week, or until you turn it back on, in its settings, or with `/chanset mute 8h`. A pause that ends another day shows its date.
- Pin a conversation to the top of its network, from More actions, its settings, its actions in the buffer list or `/pin`. On soju, pins are shared with your other clients through soju.im/pinned, as mutes are; Share mutes with soju and Share pins with soju, in the network's settings, turn either off, at once. Pins can be put in order with Move up and Move down, or `/pin up` and `/pin down`.
- Notifications in Settings is grouped under Alerts, Sound, Vibration and While Heydrun is open, with plainer names: Show notifications, In-app sounds, Sound volume and Sound level, and background sounds Like other apps or At Heydrun's sound volume. Notification categories are named plainly too, such as Mentions and File and chat offers.
- Sounds for what happens in the buffer on screen, mostly from irssi-sound by Jeremiah Ticket and Storm Dragon, plus Heydrun's own for the notify list, invites, being kicked, file offers, nick and topic changes and someone typing. They're levelled to be heard through a phone speaker, on the audio channel you choose (notification, media, accessibility or alarm), and can each be played, changed or turned off.
- All sounds on and All sounds off, and the same for vibrations, under Notifications, While Heydrun is open, set every event's switch at once.
- A distinct vibration for each event, built from the phone's rich haptics in textures TalkBack doesn't use, with its own switch and a Preview for each. Vibrate for mentions and private messages uses the same patterns and can be previewed.
- Highlight words have their own sound, two quick rising chirps, and their own notification category, apart from irssi-sound's hilight, which is kept for your nick.
- While Heydrun is open, every sound is the app's own, at the Sound volume you choose, including mentions and private messages in other conversations, whose notifications appear silently. While it isn't, notifications follow Android's settings by default; Notification sounds in the background can play mentions and private messages at Heydrun's volume instead, so with the accessibility or alarm volume they sound through silent mode and Do Not Disturb.
- New notifications while Heydrun isn't open, each in its own category with its own sound: Connection lost, then Reconnected or Login failed; Kicked from a channel; Invites, with a Join button; Notify list offline as well as online; and Transfer failed.
- Mentions and private messages in the buffer on screen still sound, as most chat apps do, and notifications while Heydrun is open can be turned off in favour of the sound alone. The mention and private message notification sounds can be previewed.
- Heydrun's own Do not disturb, separate from Android's: `/dnd`, `/dnd 30`, `/dnd 2h`, `/dnd until 14:30` or `/dnd off`, with `-a` to set away; More actions and Settings, Notifications, Do not disturb turn it on too. It holds back Heydrun's sounds, reading aloud, vibration, flashes and repeat alerts, and posts notifications, push ones included, without sound, while connection alerts, errors and the results of what you type get through. Private messages and chosen nicks can be let through (`/dnd allow`, `/dnd deny`, `/dnd list`, or Let through Do not disturb on a nick), and those nicks' notifications are marked important for Android's priority conversations. The top bar says when it's on, and it's kept across a restart.

### Vision, hearing and interaction
- High contrast dark and light themes (every pairing at least 7:1), text up to 200%, Atkinson Hyperlegible, bold chat text, Don't dim text, a thicker focus outline, and shapes before nicks for telling people apart without colour.
- Captions for sounds, a flash round the screen and the camera light for mentions, for those who can't hear them.
- Larger touch targets, swipe to reply is off by default (Reply is in every message's actions), short notices stay longer, and the phone's Remove animations is followed. ASCII art can be pinch-zoomed.
- Joins, parts and quits can be grouped into one line, such as "3 joined, 1 left".

### ZNC
- Playback is chosen per network: missed messages (the default), everything ZNC kept, or left to ZNC. Missed messages start from the last line seen in each buffer, remembered across restarts, and private conversations are played too, which ZNC otherwise holds back. ZNC's copy can be cleared after playback.
- Your messages from other clients arrive through znc.in/self-message, and buffextras' joins, parts and other lines show as the events they were.
- `/playback` and `/controlpanel` (`/cp`), with hints. The Client ID's use for clientbuffer is explained, and the guide shows how to get push notifications through znc-push and ntfy.
- On Ergo, a Device name in the network's settings is added to the SASL PLAIN login (account@phone), so Ergo tracks what each device missed while always-on.
- Set up push notifications, in a ZNC network's settings, points znc-push at your UnifiedPush app, with a key only the phone knows. It asks whether to set it up for this network only or for all networks on the ZNC account, which also covers networks added later; asks ZNC which modules are loaded, loads push if needed, and says why if ZNC can't; and sets the service last, so no mention errors in between. Each network says how push is set up, and a ZNC network connected without it is pointed out. Show the commands writes the same steps into the server buffer, to send by hand. As those pushes aren't encrypted, they say who and where, not the message, unless Show message text in ZNC push (up to 300 characters), under Push notifications in Settings, IRC, is on; it's off by default, as the text then passes the push server readable, so it's only for a push server you trust or run yourself.

- Heydrun asks before loading ZNC's push or controlpanel module on your ZNC, with Don't ask again; Settings, IRC has a switch for each to load it without asking.
### soju and Ergo
- soju: manage its networks from the Networks screen, load older messages on demand, search its history, and keep your read position in step with other devices.
- Upload a file from the message field on servers that offer it, such as soju and Ergo.
- Detach from a channel through ZNC or soju, with `/detach`, More actions or, with a screen reader, the channel's actions in the buffer list: the bouncer stays in it and keeps its history, and `/join` brings it back. soju also gets older read markers through soju.im/read, and file uploads check what types the server takes before sending.
- On a soju that offers soju.im/client-cert, Use this phone's certificate for soju, in the network's settings, asks soju to remember the certificate Heydrun connects with, so SASL EXTERNAL can replace the password.
- Ergo: `/persistence` shows or sets always-on, and after push is set up Heydrun says how to turn it on if Ergo wouldn't push otherwise.
- soju's Bouncer networks Actions can turn a network off and on, set the login soju uses for it (SASL), its connect commands, a login certificate and its auto-away, through BouncerServ, and the list shows which networks are turned off. `/clientcert` lists and unpins the certificates soju logs you in by, and the network's settings have both.
- soju channel options, in a soju channel's More actions, set what soju does while it's detached: which messages show, what rejoins it, and how long it's quiet before soju detaches it.
- soju server (admins) has soju's server status, its users, and adding, turning off and deleting a user, and a notice to everyone.
- ZNC: add networks to your account, add servers to them and delete them from the Bouncer networks section, through *status and controlpanel, which Heydrun loads if needed, after asking. ZNC push can be checked, tested and turned off from the network's settings.
- Server type starts at IRC server, which still recognises ZNC and soju once connected and offers to set the type to the one found; IRC server, never a bouncer, is for a server wrongly taken for one.

### Compatibility
- Older UnrealIRCd servers are asked for every rank in member lists by PROTOCTL NAMESX (and UHNAMES, when that's chosen), as the multi-prefix and userhost-in-names capabilities do elsewhere.
- `/sasl` logs in again with the network's current SASL settings without reconnecting.
- SASL adds SCRAM-SHA-512, preferred when the network offers it, and ECDSA-NIST256P-CHALLENGE: a login key kept in the phone's Keystore, registered once with NickServ.
- The notify list works on servers without MONITOR, using WATCH or, failing that, asking once a minute with ISON.
- On servers with SILENCE, people you ignore in private are blocked on the server too, so their messages never reach the phone.
- Your own CTCP VERSION and USERINFO replies, as irssi's `ctcp_version_reply` and `ctcp_userinfo_reply`, in Settings, Privacy.
- `/sysinfo` can send one part, such as `/sysinfo memory`, show the details only to you with `-show`, and include the battery; System info format, in Settings, IRC, picks the parts and their order.
- `/np` sends the music or podcast that's playing, worded by a template of your own. It's opt in: it needs Android's notification access, which the permissions screen explains and offers, and Heydrun keeps nothing from other apps' notifications.
- Passive DCC chat, both ways: Heydrun accepts passive chat offers by listening and answering with its port, and offers passive chats itself when DCC send mode is Passive or a proxy is on, instead of refusing to chat through a proxy.
- `/bot on|off` marks you as a bot on servers with bot mode. Being forwarded to another channel (470) is explained, and someone in a query going away or coming back is shown there, which with extended-monitor includes your notify list.
- User mode +g (CALLERID) is explained in words: who was blocked and how to let them through with `/accept`, and why a message to someone with +g wasn't delivered.
- The side-by-side layout goes by width, so cover screens get the phone layout and tablets get the panes upright too. The chat keeps clear of camera cutouts, and folding, switching dark mode or connecting a keyboard no longer restarts the screen.

### Scripts
- Scripts can get your attention in ways you can see, hear or feel: `notify <text>` posts a notification in a new Scripts category, titled with the buffer the script ran in, or the one on screen for a script with none, such as a timer, and opening that buffer when tapped; `flash` flashes the edge of the screen as a mention does; `vibrate` plays Heydrun's mention or private message vibration, or a short knock; and `sound <name>` plays one of Heydrun's sounds, such as `sound mention` or `sound join`, with its caption when captions are on. Each follows its own settings and Do not disturb, and works at most 5 times in 5 seconds; `flash`, `vibrate` and `sound` only while Heydrun is open.
- Scripts can speak a cue that isn't on screen, such as "your turn": `speak <text>`, `speak -i <text>` to interrupt, and `stfu`, through the screen reader or Heydrun's voice. Ordinary output is still shown, with echo, toast or a view, which the screen reader reads; an echo just after a command you typed is read aloud as that command's result, as Heydrun's own are. Scripts can speak, under Accessibility, is on by default; speech is only said while Heydrun is open and Do not disturb is off, at most 5 lines in 5 seconds.
- New events: `on HIGHLIGHT`, a live line that mentions you or a private message, in any buffer; `on TYPING`, someone starting to type; `on BUFFER`, moving to another buffer; and `on DND`, Do not disturb turning on or off, with `$text` on or off.
- `on SPEAK` can reword (`rewrite`) or silence (`halt`) a line just before it's read aloud, leaving the chat as it was, with `$isme` for your own lines; encrypted lines reach it only while Scripts can read encrypted messages is on.
- `dnd on|off|<minutes>` sets Do not disturb, and `$screen.reader`, `$screen.dnd` and `$screen.motion` say whether a screen reader, Do not disturb and Remove animations are on.
- Views: `alt` names a button, `selected` and `disabled` give its state (a selected button is outlined in the theme's primary colour; a disabled one is drawn faded, keeps focus and does nothing), `merge` reads a container as one item, named by `alt`, which can be several words in quotes, and `game` on the root keeps animations with Remove animations on. Ring seats are read in seat order. A `; @game` comment at the top of a script gives it a Game badge on the Scripts screen.
- A new guide, Accessible scripts, on scripts and screens that work for everyone, with or without a screen reader or sound, with examples.
- New guides for ZNC, soju and Ergo, on what Heydrun does with each. The commands page now lists only Heydrun's own bouncer shortcuts, and links to each bouncer's documentation for its commands.

### Fixed
- Heydrun asked servers for capabilities that don't exist, such as monitor, message-ids and unprefixed names of draft specifications, and showed switches for them that did nothing. It now asks only for real capability names.
- Ergo was taken for a ZNC bouncer, skipping auto-join. soju was sent the server password with the user name in front, which soju doesn't read. A ZNC found by detection didn't fill in its network list, and networks imported from a bouncer lost the client ID.
- A nick the server refuses or holds during connecting (432, 437) is retried with the alternate nick, then Guest and four digits, instead of waiting for the registration timeout.
- Passwords and push keys in commands sent to BouncerServ, *push, *controlpanel and *status are shown as dots in the server buffer and its log.
- soju found by detection, rather than set as the Server type, couldn't have its networks managed and didn't refresh them on connect. soju's certificate list showed names with their escapes, and said nothing when empty. Checking for ZNC's push module could be fooled by a module whose arguments said push.
- A song title can't run a command through /np, or send a CTCP: control and direction characters from the media app become spaces, and /say escapes text with the same check sending uses.
- Backups keep the services login and on-connect commands only when passwords are included, encrypted with them. After a restore, the networks that run commands on connect are named. A damaged backup's error no longer quotes the file.
- A services password typed with /msg NickServ IDENTIFY, or run on connect, is hidden in the line that shows it, so it isn't logged or read aloud.
- In encrypted buffers, a plain notice and a line that failed to decrypt are marked as not encrypted, a /msg echo counts as encrypted for the log, and scripts set not to read encrypted messages don't see escaped or multi-line ones either.
- Repeat alerts stop when they or notifications are turned off. Unknown CTCPs no longer use up the reply limit.
- DCC offers are limited per sender and in all, and trusted senders' files are accepted unattended only up to 1 GB. Image previews refuse local addresses and https-to-http redirects, as link titles do.
- Mention and private message notifications played the wrong sound after sounds were added; sounds are now linked by name.
- Renaming a network lost its log history from the scrollback and search, and left its notification categories behind.
- Encryption key fingerprints no longer depend on the order schemes are listed in the code.
- A Licences screen in About lists Heydrun's licence and those of every library, font and sound it includes, each readable in full.
- Upload as a paste goes to the paste service (pastebin.cloud by default) instead of the network's file host, which asked for a login on servers where you were not authenticated. Clearing the paste service setting uses the file host again.

- Nicks on the notify list and the ignore list, and DCC offers, are matched as the server matches them, so an entry saved as `foo{m}` now matches `Foo[m]` on servers where those are one nick.
- A client certificate's key password was shown as it was typed; it's hidden now, with Show to check it.
- The copied +AGM key and Blowfish passphrase are marked sensitive, so Android 13 and later leave them out of the clipboard preview.
- Ten fields with an error, among them the port, the welcome nick, the paste service and registration's, read that error on reaching them, not only "Invalid input".
- Moving a network in the list says where it went in a way every screen reader hears, instead of through an announcement Android 16 deprecates.
- Outlined buttons on cards, such as the setup's Allow, have an outline that can be seen.
## [1.7.9] 2026-11-23
- A network's webpush capability, in its advanced capabilities, wasn't kept, so it was always on, and had no switch; it has both now.
- The chat bubble's buttons showed no focus outline.
### Added
- Notify list for each network. Add someone with `/notify <nick>` or from their nick actions, remove them with `/unnotify <nick>`, or manage the list from the people button above the conversation list. On servers with MONITOR the list shows who is online, private chats with someone on it show a presence dot, and an optional notification says when they come online (Settings > Notifications). Lists are kept with the network and in backups.
- Mentions, from the @ button above the conversation list or `/mentions`: every channel message that highlighted you this session, across all networks, newest first. Tap one to open the conversation at that message.
- Share to HexDroid from other apps. Text, images and videos can be shared to any channel or private chat; files are uploaded through the network's file host and their links put in the message box. Recent conversations appear as direct share targets.
- Mark read and Mute for 1 hour actions on message notifications. A paused conversation shows in its Channel settings with a Resume button, and push notifications follow the pause too.
- Paste guard, on by default. A message that would go out as more than 5 lines (adjustable) asks first, with how long sending will take, and offers to send it as lines, join it into one line, or upload it as a paste. Uploads use the network's file host, or otherwise pastebin.cloud, which can be changed or turned off in Settings > Chat & Messages. Nothing is uploaded on a proxied network.
- Auto-away (Settings > IRC, off by default): marks you away after HexDroid has been in the background for a set number of minutes and back when you return, with your own away message. It leaves an away status you set yourself alone and skips bouncers unless you turn that on.
- Accent colour (Settings > Appearance): HexDroid blue, wallpaper colours on Android 12 and later, six preset colours or a colour of your own. Text colours are adjusted to stay readable.
- Emoji button inside the message box, with recently used emoji, and the upload button now sits inside the box too.
- Link previews (Settings > Media, off by default): the title and description of a linked https page under the message. They follow the Wi-Fi only setting and are never fetched on a proxied network or from private addresses.
- `/say <text>` and a leading `//` send text that starts with `/` as a message.
- Conversation bubbles can be turned off in Settings > Notifications, which removes the bubble button from message notifications and closes open bubbles.

### Fixed
- A read marker from another client now clears the unread and highlight counts and the notification.
- Text starting with `/` that isn't a command, such as a path or a smiley, is sent as a message instead of failing as an unknown command.
- Pasting several lines that start with a command no longer drops the lines after the first.
- Text typed in the server window shows a hint instead of being sent to the server as a raw line.
- A command typed after a colour code is recognised as a command.

## [1.7.8] 2026-11-01
### Added
- Secure DCC chat (SCHAT) `/dcc schat <nick>` always offers a secure chat and `/dcc chat` follows the SDCC setting. The chat shows the certificate fingerprint.
- Added `/dcc accept`, `/dcc reject` and `/dcc close`
- `/dcc send <nick>` asks you to pick a file and offers it to them over DCC. Add a type such as `image/*` to narrow file selection.
  In a private message or DCC chat the nick can be left out, for every `/dcc` command.
- See who reacted to a message. Long-press a reaction, or pick See who reacted from the message menu, for a list of everyone who reacted with a filter for each reaction. Tap a name to open their actions. Screen readers also read out who reacted with each reaction.
- Choose which channel events show in chat: joins, parts, quits, nick changes, topic changes, kicks and mode changes, each on its own or all at once, from the Channel events card in Chat settings. Your own nick changes and kicks against you always show. The old join/part/quit switch carries over.
- Smart filter for channel events: joins, parts, quits and nick changes show only for people who spoke in the last 5, 10, 30 or 60 minutes. If someone speaks soon after joining, their join (and any nick change since) is shown at the time it happened.
- Settings for each channel and private chat, from Channel settings or PM settings in the chat menu: mute its notifications, add highlight words for it, and give a channel its own event settings and smart filter. Muting also silences push notifications for it. These settings are included in backups.
- Conversation notifications. Each channel or private message gets one notification holding its recent messages, with each sender's name and avatar: their IRCv3 avatar when they have set one, under the same rules as the member list (image previews on, never on a proxied network), otherwise a coloured initial. A channel's notification shows who last highlighted you rather than the channel's initial. Android lists them as conversations, so one can be made a priority conversation, and on Android 11 and later they can open as a bubble you can read and reply in.
- Search logs, from the chat menu. Search this conversation, this network or every log; all words must appear, quotes match a phrase and `from:nick` keeps one person's messages. Each result shows the lines around it and can open the conversation at that line when it is still in the scrollback.
- Ignore entries can be limited to what they drop: channel messages, private messages, notices, CTCP, invites, DCC offers, and joins, parts and quits. Choose them in the ignore list, or with `/ignore <mask> <types>` using PUBLIC, MSGS, NOTICES, CTCPS, INVITES, DCC, EVENTS or ALL. A CTCP request from someone ignored for CTCP gets no automatic reply.
- Backups can include the server, SASL and proxy passwords, encrypted with a passphrase you choose. Restoring such a backup asks for the passphrase, or restores everything else without the passwords.
- Copy debug info, in About: the app version and device, each network's state, negotiated capabilities and server settings, recent errors and, if you choose, the last 100 raw lines on each network with passwords hidden. It is shown for checking before it is copied.
- Manage soju networks from the app. The Bouncer networks section of a soju profile can add, edit and delete networks on soju, and a network you add can be imported as a profile straight away. Deleting a network can delete its profile too.
- Search logs also searches the history soju keeps, for the conversations the search covers. Those results are marked Bouncer, results already in your logs appear once, and opening one loads the messages around it if they aren't in the scrollback.
- Mutes are shared with soju. Muting a channel or private chat here mutes it for your other soju clients and the other way round, and a change made on either side while the other was away is kept when they next connect.

### Changed
- Lines you type are sent ahead of background requests.
- Server replies are matched to their requests instead of by time limits, so slow replies still land in the right place. Messages the server refuses are marked as not sent.
- soju: imported networks follow renames, and HexDroid doesn't hold back what it sends on servers with soju.im/SAFERATE.

### Fixed
- SDCC and DCC: SSEND failing when HexDroid was the listening side or with self-signed certificates, corrupted resumes, lowercase DCC offers being ignored, and DCC chat notifications and replies.
- Crashes on devices without a file picker, such as some Android TV boxes, and when a stored password was corrupted.
- Your own messages showing twice when the server was slow to echo them or after a multi-line paste.
- A channel's modes and creation date appearing in chat a while after joining.
- The server password always being sent with a leading, and one-word soju messages raising no push notification.
- Encrypted messages replayed by a bouncer showing as ciphertext.
- Web Push alerting for notices, so services and bots pinged after every bouncer reconnect.
- Android 17 not asking for the Local Network permission for a LAN server given by hostname, a LAN proxy, or passive DCC from a LAN peer.
- irc:// links to a network you already have now connect and join the channel, without adding it to auto-join.
- A reply from a notification that couldn't be sent is now kept in the message box.
- Away status missing for people already away in large channels, and on a busy network sometimes forgotten for everyone.
- soju printing an error for each metadata key on connect, and reconnecting endlessly when it needs an account.
- Many smaller fixes to reconnecting, notifications, logs, history and translations.

## [1.7.7] 2026-10-06
### Added
- Delete logs option when no folder is selected, Export logs as .zip
- Expanded .hex engine (docs at https://hexdroid.org/scripting)
- Each network now gets its own TLS client certificate, so you can auth with SASL EXTERNAL.
- Option to hide hostnames in join, part and quit messages (Settings > Chat).

### Fixed
- Replies now go over +AGE.
- Notifications, their actions and their channel names always being in English, and the connection notification saying "Connected to" while reconnecting.
- Replying from a notification now quotes the message on servers that support replies.
- ANSI art losing a colour reset written as an empty parameter, and colon-style ANSI colours.
- Push notifications showing ACTION for a /me

## [1.7.6] 2026-09-26
### Added
- Select text in the message box to make it bold, italic, underlined or coloured, and the message box now shows formatting as it will look.
- Optional read receipts for private messages (Settings > Privacy, off by default). When both people use HexDroid with it on, a double tick shows your message has been read.
- A one-page option for Settings and the network editor, showing every category on a single page as before 1.7.3.
- A "Regain primary nick" option in Settings > IRC.
- Delete message on any message where the server supports deletion. The server decides whether you're allowed.
- "Unshrink" link above ASCII art, for anything misdetected as art.
- Scripts can react to `JOIN`, `PART`, `QUIT`, `KICK`, `NICK`, `NOTICE`, `CONNECT` and `DISCONNECT`, and read the time with `$ctime`, `$ticks` and `$time`.

### Changed
- Bans, kickbans and mutes use `*!*@host` by default and usually apply instantly without a WHOIS. The channel tools let you ban by host, nick, account or domain, and account bans use the server's own syntax.
- Typing indicators are no longer sent while you type a command, and others' indicators clear sooner when they stop typing.
- Read markers for private messages now sync with your other clients on servers that support read markers.
- `/markread` marks up to the newest message rather than the current time.
- `/setname` works out of the box on new networks.
- ASCII art always uses a monospace font, scrolls sideways when it's too wide, and resizing the member list beside it is smooth.
- Outgoing text is always UTF-8 on networks that require it.
- The app is about 1 MB smaller.

### Fixed
- Networks reconnecting on their own after a manual disconnect, or on Wi-Fi return or app resume with auto-reconnect turned off.
- `/who` showing no results when typed.
- Keyed channels you joined yourself failing to rejoin after a reconnect or kick. The key you joined with is now remembered.
- A channel you were kicked from being rejoined on the next reconnect when Rejoin on kick is off.
- Your away status being lost after a reconnect on servers without pre-away.
- Channels with `!` or `+` prefixes being treated as private messages, and op controls on networks with non-standard prefixes.
- Reactions and replies breaking when a reaction contains spaces or other special characters.
- Long multiline messages occasionally being rejected for exceeding the server's size limit.
- Number fields in Settings jumping to their limits while typing.
- Lines with emoji, such as weather bots, being mistaken for ASCII art.

## [1.7.5] 2026-09-17
- **Share images from scripts.** The included `imgpaste.hex` adds `/img` and `/imgme` to pick a photo and post a link. HexDroid always asks before a script can open the file picker, and a script only gets the one file you chose.
- **More capable scripts.** Scripts can make richer web requests and see why one failed, send `/me` actions, and hide server replies they don't need (see the included `whoisfilter.hex`).
- **Script fixes.** Scripts no longer overwrite each other's settings or run over each other, a typo can no longer freeze script loading, and a variable at the end of a sentence now shows its value.
- **Chat history reworked.** History from the server now appears in order below your saved scrollback, without repeating your own messages, joins, parts or quits. Rejoining a channel fetches what you missed while away, and any stretch that couldn't be fetched is marked.
- **Channel greetings show on every join.**
- **Reactions appear on the message.** A reaction to a message that isn't loaded fetches that message instead of showing a message ID.
- **Faster scrollback loading** for long-running channels.
- **The member list stays accurate** while history is replayed.
- **Safer file uploads.** Your password only goes to an upload server that belongs to the same network, failed uploads say why, and the link is kept if you switch channels mid-upload.
- **The network editor uses the same layout as Settings** on phones.
- **All WHOIS replies appear where you ran WHOIS.**
- **`/ctcp` sends your text as typed.**
- **Fixed:** new aliases not saving, coloured text art breaking apart, and private messages sometimes opening a window for your own nick.
- **Fixed:** a wrong phone clock affecting which messages count as new, and the read marker jumping backwards.
- **Fixed:** a crash when long-pressing some lines, a crash while loading scrollback, a stall during log cleanup, and resources left behind after closing the app.

## [1.7.4] - 2026-09-06
- **Ability to draw over other apps** Tap the menu and "Float"
- **New privacy setting to stop answering CTCP requests.** Halt replies to VERSION, TIME, PING and similar. The setting is in Settings > Privacy.
- **Higher-quality sampling for network icons and avatars.** Remote images are decoded at their source size and drawn at 16 to 24dp, so the reduction now uses better filtering. 
- **`/away` always marks you away, and `/back` returns.**
- **Away state now survives a reconnect.** 
- **Reactions now show a count, and the row ends with a button to add another.** No need to go back through the message menu.

## [1.7.3] - 2026-08-22
- **Chathistory** Ability to load older messages for servers that support `chathistory before`, with `chathistory targets` support so conversations that happened while you were offline are picked up when you connect
- **Input** Text typed in the message field on one channel and left unsent stays there when you switch away, and comes back when you return with the cursor where you left it.
- **Push notifications** Servers that support webpush (or bouncers such as soju) can now reach you through a push distributor of your choosing and be notified of a highlight or a private message. Off by default, and it needs a distributor app installed. Built on UnifiedPush.
- **UI improvements** Settings are searchable and categorised. Network settings redesigned with smoother drag and drop reordering.
- **Timestamp and nick formatting** Ability to change timestamp colour and brackets for timestamps and nicks.
- **Tab complete** With a physical keyboard ie Chromebook, Tab completes nicks against the nicklist and repeat presses cycle through the matches, Shift+Tab to go backwards.
- **Wait for Wi-Fi on boot** Connect on boot can now hold until an unmetered network is up rather than connecting over mobile data.
- **More Android TV reach** Better navigation with a remote.
- **Bug fix** The custom font family was rebuilt on every recomposition, so every line of chat resolved its own Typeface from the font file instead of reusing a cached one.

## [1.7.2] - 2026-08-16
- **Fix CAP NAK sending CAP END without checking saslInProgress**
- **Fix SCRAM-SHA-256 skipping SASLprep/PRECIS on the password**
- **Fix casemapping for channels like #foo[bar]**
- **Implement send side draft/multiline, with "show more" for large paragraphs**
- **Include a new reconnect on reboot option for "Keep the connection alive"**
- **Include an option to add raw logging for debugging. Keeps credentials removed.**
- **Include options to change chat spacing and font line height.**
- **Fix bug with channel op UI mode selector. Some UI improvements.**

## [1.7.1] - 2026-08-06
- **Fix Android TV banner**

## [1.7.0] - 2026-08-03
- **IRCv3.x additions** Added several new IRCv3 capabilities: FILEHOST, network icons, metadata2, message deletion, extended-isupport, strict transport security and more.
- **Expanded translations**
- **Add auto accept file transfer option (nicklist)**
- **Fix focus related issues with Android TV**

## [1.6.9] - 2026-07-20
- Improve art detection with an option to disable it completely.
- Improve auto reconnection and selecting of text in input box.
- Fix bug where tapping a highlight would sometimes not scroll to the message.
- Fix bug where the reply fallback wouldn't show in private messages.
- Add Android 17 and Android TV support

## [1.6.8] - 2026-07-14
- **+AGE encryption** Added "+AGE" (Authenticated Group Exchange), an identity-based, forward-secret E2E scheme alongside +AGM and FiSH. Each device has a pinned identity (Ed25519 sign + X25519 DH using BouncyCastle. PMs get a Signal-style handshake (NEGOTIATING/ESTABLISHED states, forward-secret ratchet, reliability retry loop) and channels get real encrypted "tables" via a shared group key. 
- **hex scripting** Added a sandboxed .hex scripting system (parser, backend, view renderer) that ships inside the APK. Scripts react to chat events, talk to the network, draw UI, and call HTTP/JSON. Script aliases register as slash-commands (e.g. /tr), script launchers appear in the chat UI, and mounted script views render as overlays (for game scripts in the future). Games can run over +AGE-encrypted channels via a script bridge. Manage from Settings > Scripts. See docs/hex-scripting.md.
- **Network tabs** New Setting to show networks as a horizontal tab strip instead of the vertical tree.
- **Conversation switcher** New Settings option to pin a network/channel switcher just above the message input.
- **IRCv3 labeled-response** Own messages are now correlated to their server echo by exact label (echo-message + labeled-response)
- **DCC over IPv6 link-local** now works when transfering files between local devices.
- **Bug fix: foreground-service crash** Fixed a ForegroundServiceDidNotStartInTimeException process crash. A non-debounced isActivityStarted signal now gates startForegroundService(), so the FGS watchdog is no longer armed while the app is actually going to the background.
- **Bug fix:** SASL on InspIRCd. PLAIN aborted with unexpected server challenge "" on servers that send the challenge as a trailing parameter. Affects EXTERNAL and SCRAM too.
- **Bug fix:** now honour CLIENTTAGDENY instead of drawing 412 on every keystroke. Reactions too, which is user-visible: they'll silently stop on servers that deny the tag.


## [1.6.7] - 2026-06-14
- **New commands** Add /clear, /alias [list | add <name> <expansion> | remove <name>] and /slap <target>
- **Log retention** "0" keeps logs indefinitely
- **Media** Optimise image/gif's for Image Previews
- **Nick regaining** Client attempts to regain primary nick after a reconnect
- **Bug fixes** Font styles & topic display settings weren't being saved after restart. Fix strict RFC2812 trailing param for MODE and others (InspIRCd). No longer show yourself as typing.
- **Hungarian translation** Added by Greg M. [https://github.com/cyberdyne-sys]

---
## [1.6.6] - 2026-06-06
- **DCC**  Add support for file transfers larger than 4.3GB, IPv6 and proxy support. 
- **Notifications** Added new per network Notification setting, ignore notifications/highlights per nick/IRC wildcard or regex.
- **Connections** Added Tor and SOCKS5/4a support. Fixed a ping bug causing EOF on older RFC1459 IRCd's (ircd 2.9.x)
- **Channel lists** Improved /list with ELIST support for larger networks.
- **Media previews** Added an option to play X videos inline from X posts (Settings > Media Previews).

## [1.6.5] - 2026-06-01

### Notification Settings
- **Transient reconnect notifications** no longer clutter app notifications. Instead, reconnections display on the current buffer. An option to enable error notifications added.
- **Mute notifications** Per network ignore highlights from users. Use nick, * ? wildcards, or /regex/

### DCC RESUME support

- **Interrupted DCC downloads can now be resumed.** When a file transfer fails partway, the partial bytes are remembered (sender + filename + size) along with the path on disk. A subsequent offer of the same file from the same peer shows a **Resume** button next to **Accept** / **Reject**.
- **Honour incoming `DCC RESUME` on outgoing sends.** If a peer requests resume of one of our outgoing sends, we now reply with `DCC ACCEPT` and start from the agreed offset. 
- **Partial state survives app restarts.** Partial transfers persist to `${filesDir}/dcc_partials.json` via a tmp-rename, are pruned after 30 days, and tolerate file corruption (a bad JSON is treated as empty rather than crashing). Rejecting an incoming offer also deletes its partial bytes on disk so the user has a clear way to reclaim the space.

## [1.6.4] - 2026-05-25
- **Blowfish interoperability**: Fix
- **Other improvements**


## [1.6.3] - 2026-05-23

### Added Secure Chat
- **AES-256-GCM with Blowfish fallback**: Added 256-bit, per message authenticated per message encryption. +AGM with +OK fallback for interoperability with other clients. A new option appears in `menu` for Secure Chat, when you're on a channel/PM. +AGM is currently only available for HexDroid (and HexChat), See https://hexdroid.boxlabs.uk/encryption and `aes-client-plugins/docs/agm-wire-format` for more (if you're a developer and want to implement this into another client) See `/aes-client-plugins/hexchat` to add support to HexChat

### Crashes fixed

- **Backup-restore crash after picking the server**: a `SecurityException` thrown by `ContentResolver.query` when the saved `logFolderUri` from a restored backup didn't carry its SAF permission grant.
- **Settings warning for permission-lost log folder**: when LogWriter discovers the saved URI is unreadable, the Settings/Log folder row now shows an `errorContainer`-coloured warning with a one-tap re-pick CTA. Picking the same (or a new) folder grants a fresh persistable permission and clears the warning immediately.
- **Samsung One UI PendingIntent SecurityException**: `PendingIntent.getActivity / getBroadcast` rate-limited under load on certain OEM builds, producing a fatal `SecurityException` from `buildConnectionNotification`. Added stable per-purpose request codes (`CONNECTION_PI_REQUEST_CODE`, `CONNECTION_QUIT_PI_REQUEST_CODE`, `CONNECTION_EXIT_PI_REQUEST_CODE`) so the same code is reused across status updates rather than allocating fresh, plus a `safePi { }` companion helper that wraps every `getActivity` / `getBroadcast` call in `runCatching` and returns nullable. All callers now handle the nullable PendingIntent with `?.let { b.setContentIntent(it) }`.
- **Bitmap drawing crash in ImagePreview**: `BitmapFactory.decodeByteArray` is now called with explicit `Options(inPreferredConfig = Bitmap.Config.ARGB_8888, inPremultiplied = true, inMutable = false)` and the rendering guard `!s.bitmap.isRecycled && s.bitmap.width > 0 && s.bitmap.height > 0` runs before `Image(bitmap = ..)`, preventing "trying to use a recycled bitmap" / "Trying to draw too large bitmap" exceptions.
- **LazyColumn "key was already used" crash on channel merge / busy buffers**: `DisplayItem.key` is now a type-tagged string ("S:<id>" / "A:<firstId>:<size>") instead of a Long arithmetic key that could collide.
- **`events()` flow crashes**: the `client.events().collect { ... }` block is now wrapped in `try/catch` that produces a clean `Disconnected` handler invocation on any throw instead of taking the process down. `CancellationException` is re-thrown so structured-concurrency cleanup still works.
- **`NotificationReplyReceiver` crash dialog**: `onReceive` was unguarded, a throw from `RemoteInput.getResultsFromIntent`, the `HexDroidApp` cast, the ViewModel call, or `NotificationManagerCompat.notify` surfaced as the "Unfortunately, HexDroid has stopped" system dialog.
- **Profile-save crash on keystore invalidation**: `secretStore.setSaslPassword` / `setServerPassword` go through Android Keystore, which throws `IllegalStateException` / `InvalidKeyException` after a lock-screen change, fingerprint reset, or OEM keystore corruption from an OTA. Bubbled up from `saveEditingNetwork`'s coroutine and crashed the app the moment the user tapped Save. Now wrapped in `runCatching`; failure surfaces as an in-screen error on the edit screen with the credential state untouched so the user can retry.

### Concurrency

- **HashMap corruption under multi-network use** each IRC network's events flow runs on its own `Dispatchers.IO` coroutine, so the moment two networks are active every event handler races against its sibling on a thread-pool worker. A dozen of the `IrcViewModel`'s field-level maps and sets were plain `mutableMapOf()` / `mutableSetOf()` Java HashMap is documented as undefined-behaviour under concurrent mutation and a concurrent `put` during `resize()` can leave the internal node chain pointing into a cycle, producing infinite `get()` loops that the user sees as an ANR. 21 maps and sets converted to `ConcurrentHashMap` / `ConcurrentHashMap.newKeySet()`: `runtimes`, `desiredConnected`, `autoReconnectJobs`, `reconnectAttempts`, `stableConnectionJobs`, `manualDisconnecting`, `noNetworkNotice`, `authBlockedReconnect`, `pingTimeoutTimestamps`, `flapPaused`, `pendingCloseAfterPart`, `chanNickCase`, `chanNickStatus`, `nickAwayState`, `recentKickRejoins`, `recentJoinAtMs`, `dccChatSessions`, `pendingPassiveDccSends`, `outgoingSendJobs`, `pendingSendsByNet`, `receivedTypingExpiryJobs`.
- **`_state.value` read-modify-write race fixed**: the `val st = _state.value; ..; _state.value = st.copy(...)` patterns scattered through `handleEvent` were not atomic, a concurrent UI tap (on Main) could land its own write between the read and the write, and the event handler would clobber it with state derived from the pre-tap snapshot. User-visible: rare "tapped a buffer and it bounced back" / "unread badge cleared then came back". Event handling now hops to `Dispatchers.Main.immediate` before touching state, so there is exactly one thread that ever writes `_state.value` and the read-modify-write sequence is atomic by construction.
- **Log disk writes off Main**: with handleEvent now on Main.immediate, `logs.append(...)` (synchronous BufferedWriter / SAF OutputStream) would otherwise run on the UI thread for every received message. Both call sites (the per-message append and the `ServerLine` raw-log path) now dispatch the disk write to `Dispatchers.IO` via `viewModelScope.launch` so a slow flush can't cause UI jank or push into ANR territory.
- **LogWriter thread-safety**: `appendSaf` was unguarded, two concurrent writes to the same SAF stream could interleave bytes mid-line. `appendSaf`, `flushAll`, `readTailInternal`, and `readTailSaf` are now all locked per-key via the existing `writeLockFor()` map, matching the internal-path lock pattern. `purgeOlderThan` / `purgeOlderThanSaf` evict the lock entry on file deletion so the lock map can't grow unboundedly across long sessions that churn through many files.

### SASL / bouncer

- **soju SASL authentication regression from 1.6.2 fixed**: in 1.6.2 the SASL authcid fallback chain changed from "nick" to "username (if set) > nick", which silently broke every profile created in 1.6.1 where the `username` field still held the placeholder default "hexdroid" (the field wasn't visibly tied to SASL in the old UI). soju rejected the unknown account with 904 and the new `AuthFailed` halt-auto-reconnect behaviour prevented the silent retry that would have masked it. Migration guard added: both PLAIN and SCRAM authcid fallbacks now treat the literal default "hexdroid" as unset, so legacy profiles fall through to nick (1.6.1 behaviour) while new profiles where the user explicitly set the bouncer username keep the 1.6.2 design intent.
- **`cloneBouncerNetwork` PASS-to-SASL auto-upgrade hardened**: importing a bouncer upstream silently corrupted credentials when the parent profile used a hand-formatted PASS line like `eck/afternet:secret` (the whole string was copied into the SASL password slot, producing `\0authcid\0eck/afternet:secret` on the wire). Now detects the hand-formatted shape (a `/` before the first `:` same heuristic `effectivePassLine` uses) and refuses the SASL upgrade for those, copying the PASS through verbatim with a status-message hint. Also clears `saslAuthcid` when auto-upgrading from a PASS-only parent so a stale leftover authcid can't short-circuit `effectiveAuthIdentity` and SASL the clone as the OLD network's identity.
- **`refreshBouncerNetworks` symmetric pre-wipe for SOJU**: was previously asymmetric. ZNC wiped its cached upstream list before re-fetching but SOJU didn't, leaving stale entries in the UI for networks that were removed via `sojuctl` while we were offline./ Both paths now pre-wipe.
- **Bouncer-network sort consistency**: the sort key (`it.name ?: it.id`) and the dedupe / render predicates (`name.takeIf { isNotBlank() }`) had different definitions of "no name", so an upstream with `name = ""` sorted as an empty string (first in the list) but rendered via the unnamed-string-resource fallback. Now both use the same blank-→-null treatment. Also switched `lowercase()` to `lowercase(Locale.ROOT)` so the order is stable across Turkish vs English locales (the dotless-`I` fold).

### Encoding

- **5-minute auto-detect timeout**: the encoding auto-detector previously ran for the entire connection lifetime, so a single odd character could flip a settled-on-UTF-8 stream over to Cyrillic mid-session. The detector now force-locks to the leader (or UTF-8) after 5 minutes and raised the leader thresholds (`MIN_EVIDENCE_LINES` 2 > 4, `LEAD_THRESHOLD` 2 > 4) so transient noise can't flip the lock.

### Other fixes

- **Empty NOTICE bodies no longer render as blank `from:` lines**: same fix as the 1.6.2 ChatMessage empty-text guard, now applied to the NOTICE path in both the IrcCore emitter and the IrcViewModel handler. Triggered in the wild by ZNC bootstrapping notices (`NOTICE * :`), services-bot keepalive pings, and encoding-mangled NOTICEs that decode to empty after auto-detect.
- **Quit handler defensiveness**: removed the `allChannelTargets` fallback that could spam a QUIT line in every channel buffer when the parser's per-channel routing came back empty. Quit lines now only appear in channels where the quitting nick was actually visible.

---
## [1.6.2] - 2026-06-06

### Chathistory marker
- **New** Added a chathistory marker similar to the scrollback one. Shows the date of last messages.

### AWAY notify suppression
- **New "Hide away/back notifications" setting.** Added to Settings to suppress the inline `* user is away` / `* user is back` lines emitted by the away-notify IRCv3 capability.

### Coloured channel events
- **New setting.** Joins, parts, quits, kicks, and nick changes are now colour-coded by default, green for joins, orange for parts, brown for quits, red for kicks, cyan for nick changes. Helps visual scanning on busy channels.
-  Toggle in Settings "Coloured channel events" if you prefer plain output.

### Bouncer (soju + ZNC) multinetwork
- **Discover-and-clone import.** When connected through a soju or ZNC bouncer without a network chosen, the Networks screen now shows a "Bouncer networks" section listing every upstream the bouncer reports (name, host, connection-state).
Tap **Import** on any upstream and HexDroid creates a new local profile that inherits the bouncer host/port/TLS/SASL credentials and binds to that upstream via `bouncerNetworkName`
  - **soju** path: structured `BOUNCER NETWORK` push protocol (`soju.im/bouncer-networks`).
  - **ZNC** path: opportunistically scrapes the `*status ListNetworks` table reply. 
- **Refresh.** A refresh button on each section sends `BOUNCER LISTNETWORKS` (soju) or `PRIVMSG *status :ListNetworks` (ZNC)

### Sidebar
- **Toolbar** Added toggle/clear unread chats/search buttons

### Memory
- **`recentJoinAtMs` and `pingTimeoutTimestamps` weren't purged on disconnect.**  Both are now cleared in `cleanupNetworkMaps` so per-network state lifecycle is consistent.

### IRCv3 multiline (`draft/multiline`)
- **implemented for messages longer than 512 bytes or containing line breaks** when the server supports the multiline cap

### Notice routing
- **Service-bot welcome notices route to the channel they greet you in.** When you join a channel and the network's services bot (X3, ChanServ, etc) sends a welcome notice to your nick instead of the channel, the notice is now scanned for any channel name you have an open buffer for and routed there.

### Concurrency
- **Race on outbound writes fixed.** `writeLine` was called from at least four IO-pool coroutines (writer queue, PING loop, PONG handler, registration sequence).
Two concurrent `outputStream.write(...)` calls on the same `SSLOutputStream` could interleave their byte arrays, producing a malformed IRC line that some servers tolerate and others kill the connection on,
and corrupting the TLS record stream so the peer drops with `decryption_failed`. Most likely manifestation: rare unexplained disconnects under heavy outbound traffic. Writes are now serialised by a per-connection `Mutex`.
- **`ConcurrentModificationException` in network-callback handlers fixed.** `onAvailable` and `onLost` iterated over `desiredConnected` while the loop body called `connectNetwork`/`disconnectNetwork`, which mutate the same set via downstream coroutines.
On a rapid mobile/WiFi handover the iteration could collide with a queued mutation. Both callbacks now snapshot `desiredConnected.toList()` before iterating.

### Bouncer / playback
- **Cross-path duplicate-on-reconnect.** PMs received while disconnected from a ZNC bouncer were displaying twice with the same timestamp on reconnect because ZNC's automatic `*playback` dump and a subsequent CHATHISTORY LATEST request both replayed the line, and the `*playback` dump arrives without a `BATCH` wrapper so it wasn't classified as history at the time of first delivery. The msgid-based dedup in 1.6.1 didn't catch this because the two paths can carry different msgids. Now: the content fingerprint `(timeMs, from, text-hashCode)` is computed for *every* message with a sender (not just history-without-msgid), so a future replay of any retained line dedupes against it regardless of which path delivered the original.
- **SASL failure no longer logged twice per failure.** The 904/905/906 handler was emitting both an `EmitError` AND an `EmitAuthFailed`, so each numeric produced a "ERROR" line *and* an "AUTH" line.
- **SASL failure no longer logged again after MOTD.** Bouncers (notably soju when forwarding upstream-IRC SASL outcomes) deliver a second 906 for the same conceptual auth failure once the bouncer-side MOTD finishes. A new `saslAuthFailedEmitted` flag in the SASL state machine suppresses the relayed second numeric so you see one auth-fail line per session, not one for the bouncer + one for the upstream.

### WHOIS
- **Numerics 330, 338, 378, 379, 671 now formatted properly.** `/whois <nick>` was producing lines like `[330] Jordan Eck is logged in as` and `[671] Jordan is connected via SSL` because the formatter had no cases for these and they fell through to the bracketed-numeric default. Now formatted as `Jordan Eck is logged in as Jordan`, `Jordan is using a secure connection`, etc.

### Connection robustness
- **Auto-reconnect halts on authentication failure.** When the server rejects credentials via 464 (PASS) HexDroid now stops the reconnect loop until you take manual action.

### Other
- Added `/quote` (same as `/raw`) sends a verbatim IRC line to the server.

---
## [1.6.1] - 2026-04-19

### Bouncer support
- **Correct soju vs ZNC username syntax.** New "Bouncer type" dropdown on the network edit screen. soju uses `user/network@clientid`; ZNC uses `user@clientid/network`. Previously HexDroid only emitted the soju-style form, which silently misrouted ZNC per-client buffers.
- Separate **Network name** and **Client ID** fields (was a single field).
- `/znc <cmd>` and `/bouncerserv <cmd>` (alias `/bnc`) slash commands.
- `BouncerServ` replies routed to the server buffer.
- Spec-correct `BOUNCER NETWORK` parsing: handles the `*` deletion sentinel and reports unconfigured upstreams as a hint.
- **Subcommand hints** for `/ns`, `/cs`, `/ms`, `/hs`, `/bs`, `/as` (services) and `/znc`, `/bouncerserv`, `/bnc` (bouncer control). Type the parent command plus a space and a chip row of sub-verbs appears — narrowing as you type — so common commands like `ListNetworks`, `JumpNetwork`, `network status`, `IDENTIFY`, `GHOST` are one tap away. Verbs sourced from the authoritative docs (Atheme/Anope for services, `wiki.znc.in` for ZNC, `soju(1)` for BouncerServ).

### Bouncer bug fixes
- **Double playback on ZNC ≥1.7** — `znc.in/server-time-iso` is no longer requested when the server already supports `server-time`.
- **Stray `*playback` query window** — our own echoed `PLAY` commands are filtered so they don't open a query buffer.
- **Duplicate playback on reconnect** — `PLAY` and `CHATHISTORY LATEST` are skipped when a JOIN is part of buffer replay.
- **Oversized IRC lines** (>32 KiB) are now dropped with a one-shot notice instead of disconnecting. Limit raised from 8 KiB to 32 KiB.
- **Duplicate self-messages** from echo-message + chathistory overlap — msgid-based second-layer dedup.
- **SASL status messages shown twice** — 903–908 numerics were emitted both as a Status/Error event by the SASL state machine AND as raw ServerText by the generic numeric handler. Now suppressed in the generic path so each event appears exactly once.
- **`*status` / bouncer module NOTICEs opened query buffers** — ZNC replies to `/msg *status` (and the new `/znc` shorthand) with NOTICE, not PRIVMSG. The NOTICE handler didn't know about pseudo-user routing, so each reply created a `*status` query window. Routing now applies to both PRIVMSG and NOTICE.
- **Incomplete pseudo-user list** — the routing fixed above now matches any nick starting with `*` (ZNC's reserved module prefix) rather than a hardcoded list. `*playback`, `*clientbuffer`, `*log`, and any user-loaded ZNC module now route correctly to the server buffer.

### TLS
- **TOFU fingerprint pinning now enforced.** Learn-on-first-connect (when "Allow invalid certs" is on), verify-on-subsequent-connect, refuse mismatches with a clear warning. Fingerprints are normalised so hand-pasted values (uppercase, missing colons) still work.
- Shared `SSLContext` cache enables TLS session resumption on reconnect.

### Connection
- **Rejoin on kick** setting (off by default). Rejoin once after 1.5s; a second kick within 60 seconds is suppressed to avoid loops against +i/+k/+b modes.
- Autoconnect fan-out staggered by 500 ms to avoid bouncer rate limits.

### Other fixes
- Typing indicators no longer sent to DCC chat buffers (was producing `401` noise).
- Orphaned SASL/server passwords in `SecretStore` are cleaned up when `importBackup` removes their profiles.
- **Chat crash on channel merge** — fixed an `IllegalArgumentException` from `LazyColumn` that could fire when two buffers with case-variant names (e.g. `#Channel` and `#channel`) merged. The chat display-item cache was keyed on `(count, newest-id, oldest-id)`, which could stay stable across a sort that reordered interior messages, producing duplicate LazyColumn keys. Cache now keys on the message list by reference identity.
- **"Internal OpenSSL error or protocol error"** shown as a raw library message after Play Store updates — the mapping now walks the exception cause chain and matches the BoringSSL state-machine-confusion signature that fires when the previous process was killed without a TLS close_notify. Rendered as "TLS session interrupted — connection will retry", and the existing exponential backoff handles the rest.
- **`/ban nick`, `/kick nick`, `/kb nick` were silently broken** — the parser treated the first arg as the channel name and required `/ban #channel nick` to actually do anything. Fixed: nick comes first by default, optional channel can come either before or after, matching the existing `/op` / `/voice` convention.

### Channel-op improvements
- **Mask-aware bans** — `/ban`, `/kb`, `/mute` now accept a mask-type keyword: `nick` (default, `nick!*@*`), `user` (`*!ident@*`), `host` (`*!*@host`), `domain` (`*!*@*.example.com`), `account` (IRCv3 extban `$a:account`). Examples: `/ban spammer host`, `/kb spammer account flood`. The host/user/domain/account types issue a WHOIS in the background and apply the ban once the reply arrives; if the user is offline or services-unauthenticated, falls back to a nick mask with a status message.
- **Raw masks pass through** — `/ban *!*@evil.example` or `/unban $a:troublemaker` now work; previously the literal mask was wrapped in another `nick!*@*`.
- **`/mute` and `/unmute` (aliases `/quiet`, `/unquiet`)** — set/clear `+q` on ircds that support it, fall back to `+b` otherwise. Same mask-type syntax as `/ban`.

### Backup format
- Bumped to **v3**. Adds `bouncerKind`, `bouncerClientId`, `tlsTofuFingerprint` on profiles and `rejoinOnKick` in settings. `minCompatVersion` stays at 1 — older builds can still open v3 backups, they just won't understand the new fields.

### Breaking
- `effectiveAuthIdentity` no longer appends `/network` when the username already contains `@`. Users who hand-rolled `myname@phone` as a workaround should move the `@phone` portion to the new **Client ID** field.

---
## [1.6.0] - 2026-04-15
- **Improvements** several improvements to app performance. 
- **Bug fixes** DCC outgoing, welcome splash and more

## [1.5.9] - 2026-04-10
- **Improvements** several improvements to app performance
- **Bug fixes** SASL, CTCP and replies. incoming Secure DCC file transfer offers

## [1.5.8] - 2026-03-30
- **UI** improvements: reply gestures, scroll to unread marker
- **SDCC** add SSEND support for encrypted file transfers 
- **IRCv3** Improve replies and typing support
- **Other** Improvements for RAM usage and more

## [1.5.7] - 2026-03-21
- **ASCII Rendering** for bots that provide ascii/ansii art, render this in groups to fit the chat screen with no line spaces.
- **Nick colours** improve nick colours by splitting hues so each nick has a unique one. Also add option to select a custom colour in Settings
- **irc:// links** IRC links eg: irc:// or ircs:// (for SSL ports)
- **/LIST improved** added sorting by name/users to the channel list
- **Notifications** Tapping a highlighted message now scrolls to that message.
- **Bug fixes** /join #channel [key] would not parse if there was a [key] - improve IntroTour

## [1.5.6] - 2026-03-13
- **Inline Media** - Added inline image previews with a "Load preview" button and inline YouTube videos (using https://github.com/PierfrancescoSoffritti/android-youtube-player)
- Images are capped to 5MB. Two options added to Settings (Enable, Wifi only) - disabled by default
- **Labels for SASL certs** - Make clear you can either select .crt/.pem bundles, crt + key OR PKCS12 .p12/.pfx
- **Unread marker** - Bug fix: unread marker would display too often, now it only displays if you scroll up past the visible messages
- **Fixes** - Improved scrolling, ANSI colour support, alerts in the notification drawer, and input cursor

## [1.5.5] - 2026-03-07

### UI
- **Nicklist font scales with panel width** - Dragging the nicklist divider now also adjusts the nick font size so nicks stay on one line across the full drag range.
- **Better colour code support** - Added more control codes and improved the font style picker
- **DCC Chat notifications** - Incoming DCC CHAT offers show a notification that deep-links directly to the `DCCCHAT:peer` buffer, with an "Open Transfers" action button for accept/reject.
- **Transfers screen DCC chat cards** - Pending offers show a badge count, stand-out colouring, and an "Accept & Open" one-tap button.
- Added readline marker
- **Chromebook / hardware keyboard Enter sends the message** — pressing Enter on a physical keyboard now sends, matching desktop chat conventions. **Shift+Enter** inserts a newline for multi-line composition. Up/Down arrow still recall input history but only when the cursor is on the first/last line, so they don't fight cursor movement during multi-line edits.

### IRCv3
- **caps** - added several, including typing indicators (disabled by default)
- `away-notify` fully implemented - `AWAY` messages drive live status lines in every channel where the nick is present. Away state is seeded from WHOX flags on join and cleaned up on `QUIT`, `NICK`, and disconnect.
- `extended-join` account display - JOIN lines show `[logged in as account]` when the user is authenticated with services.
- WHOX away flags parsed from 354 replies to seed initial away state for all channel members.
- `draft/relaymsg` receive handler - relay bot messages are attributed to the relayed nick, including ACTION and reply-tag support.
- `draft/channel-rename` race condition fixed - map mutations no longer execute twice on CAS retry inside `StateFlow.update {}`.
- `CAP NEW` / `CAP DEL` events now emitted and displayed in the server buffer.
- `ChannelRenamed`, `MessageReaction`, `ChannelModeChanged` event handlers added.
- `WhoxReply` handler now correctly seeds away state from the WHOX `isAway` field.

### Translations
- All translations are complete. Arabic, Chinese, Dutch, French, German, Italian, Japanese, Korean, Polish, Portuguese, Russian, Spanish, Turkish

### Commands
- **`/setname`** - Change your realname via `SETNAME` (requires `setname` CAP).
- **`/query` command** - `/query <nick>` opens a PM buffer and switches to it immediately. `/query <nick> <message>` also sends the message.
- **Command completion additions** - `query`, `ns`, `cs`, `as`, `hs`, `ms`, `bs` are now listed in the `/`-completion bar above the input field.
- **Nick `@` mention completion** - Type `@` followed by characters in a channel buffer to get a nick completion popup. Tapping inserts `nick: ` at the start of a line or `@nick ` mid-sentence.

### Bug Fixes
- **Auto scroll** - Tapping a buffer while it is still loading no longer disables auto-scroll.
- **Font size slider** - Tapping the slider caused the settings screen to jump to the top. Also improved font size range.
- Post-connect commands with leading/trailing whitespace are now trimmed before dispatch.
- Passive DCC offers with `port == 0` but no token no longer crash; a readable error is shown.

### Security
- **TOFU certificate pinning** - Replaced the all-or-nothing `allowInvalidCerts` toggle with Trust On First Use fingerprint pinning. First connect learns and persists the SHA-256 fingerprint; subsequent connects verify it. A fingerprint change aborts the connection with a clear warning.
- **Secret migration reliability** - SASL password migration flags are now always written regardless of errors, preventing indefinite retry on each launch.

---

## [1.5.4] - 2026-02-22

### App

- Fixed compilation warnings and deprecations
- Themed adaptive icon with monochrome layer for Android 13+
- Battery improvements: Compose now uses `collectAsStateWithLifecycle`

### UI

- Drag-and-drop network reordering in the Networks screen and sidebar
- New "Matrix" theme (green-on-black)
- MOTD on connect resizes to fit the server buffer
- Improved message input box

### Tools

- Improved channel op tools panel
- Added IRCop tools (displayed in the menu when the user has umode +o)
- Added backup/restore: export all network configurations and settings to a JSON file

### Connection

- Fixed SSL handshake failures on certain MediaTek, MIUI, and OneUI devices
- Improved bouncer support (ZNC, soju)

---

## [1.5.3] and earlier

See [GitHub Releases](https://github.com/boxlabss/HexDroid/releases) for earlier release notes.
