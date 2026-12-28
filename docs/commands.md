# Commands

Type a command in the message field, starting with `/`. As you type, Heidrun suggests matching commands with a short description. New to IRC? Start with [IRC basics](irc-basics.md).

In the usage column, `<angle brackets>` mark something you must give, and `[square brackets]` mark something you can leave out. A `|` separates choices.

To send a message that starts with `/`, use `/say`, start it with `//`, which is sent with one `/` less, or put a space before the `/`: spaces at the start of a message are sent as typed. You can also make your own commands in Settings, Aliases, or with `/alias`.

## Messages

| Command | What it does |
| --- | --- |
| `/me <action>` | Send a CTCP ACTION (/me waves) |
| `/say <text>` | Send text as typed, even if it starts with / |
| `/msg <nick> <message>` | Send a private message |
| `/notice <target> <text>` | Send a NOTICE to a user or channel. It's encrypted with a FiSH key; where Off-the-Record is on, it isn't sent, and Heidrun says so |
| `/react <emoji> [n]` | Add an emoji reaction to a recent message (n = how many back; default 1) |
| `/unreact <emoji> [n]` | Remove your emoji reaction from a recent message |
| `/np [settings \| auto [on\|off]] [-show]` | Send the music or podcast that's playing, by default as `/me is listening to Artist - Title`; `-show` shows it to you without sending it. `/np auto` turns announcing what's playing on or off for this buffer: it's then said here when the track changes. **Now playing format**, in Settings, Extras, changes what's sent; `/np settings` opens it. Needs Android's notification access, which `/np` says where to allow while it's missing, and **Use now playing**, in Settings, Extras, off to start with; off, `/np` says so and sends nothing, and `settings` still opens it. |
| `/nowplaying [-show]` | Another name for /np |
| `/amsg <message>` | Send a message to every channel you're in on this network |
| `/ame <action>` | Send an action to every channel you're in on this network |

## Channels

| Command | What it does |
| --- | --- |
| `/join <channel> [key]` | Join a channel |
| `/part [channel] [reason]` | Leave a channel. With **Close the buffer when you part** on, in Settings, Chat & Messages, its buffer closes too. In a private conversation, it closes the conversation, as `/close` does. `/leave` does the same |
| `/detach [channel]` | Through ZNC or soju: leave a channel here while the bouncer stays in it and keeps its history. `/join` brings it back. Also **Detach from channel** in More actions, and, with a screen reader, a Detach action on the channel in the buffer list. See [ZNC](znc.md#detaching-from-a-channel) and [soju](soju.md#detaching-from-a-channel) |
| `/cycle [channel]` | Rejoin a channel (part then join) |
| `/topic [channel] [new topic]` | Show or set a channel's topic: the one you're in, or the one named. In a private conversation, name the channel. A topic longer than the server allows is cut to fit, and Heidrun says so |
| `/invite <nick> [channel]` | Invite a user to a channel |
| `/knock <channel> [reason]` | Ask for an invite to an invite-only channel |
| `/list [filter]` | List the server's channels; a filter, such as `>50` for those with more than 50 people, is passed to the server |
| `/names [-ops\|-halfops\|-voices\|-normal\|-count] [channel]` | List the people in a channel: `[Users #channel]`, each as `[@nick  ]` in columns as wide as your screen, ops first (Settings > Chat & Messages > /names layout can make the columns smaller, to fit more, or put them on one line), then `#channel: Total of 5 nicks [1 ops, 0 halfops, 1 voices, 3 normal]`. A channel you're in comes from the list Heidrun keeps, any other from the server. `-ops`, `-halfops`, `-voices` and `-normal` list only those, and `-count` only the total. `/n` and `/nicks` do the same |
| `/nlist [on\|off]` | Show or hide the nick list, beside the chat or as the pop-up list, whichever way the chat shows it; on its own it switches. `show` and `hide` work too |

## Buffers and searching

| Command | What it does |
| --- | --- |
| `/clear` | Clear current buffer. `/c` for short |
| `/close [buffer]` | Close the current buffer, or the one named on this network. Its kept history is kept, deleted or asked about, as **When you close a conversation, its history** says, in Settings, History and logs, Kept history |
| `/closekey <net::buffer>` | Close a specific buffer by key |
| `/find [text]` | Find text or a nick in this buffer, and move through the matches with the find bar. With no text, it finds the messages that mention you. Past the oldest match loaded, or with none loaded, it looks in the kept history and brings in the lines around the next one |
| `/grep [text]` | Alias for /find |
| `/search [text]` | Alias for /find |
| `/gsearch <text>` | Search messages across all buffers on this network |
| `/gfind <text>` | Alias for /gsearch |
| `/lastlog [-before N] [-after N] [-count] [-case] <text> [count]` | List the lines in this buffer that have the text, from those loaded and the kept history, oldest first: `-before` and `-after` add lines either side, `-count` says only how many, `-case` matches capitals, and a number shows that many of the newest |
| `/scrollback goto <time or date> \| home \| end \| older \| clear` | Go to a moment in this buffer: `14:05` today, `2026-11-30`, `11-30` this year, or a date and a time, loading the kept history from there; `home`, the oldest line kept; `end`, the newest; `older`, load older messages, as the button at the top of the buffer does, and say when they're in; `clear`, as /clear. `/sb` does the same |
| `/window <number>` | Go to that buffer, counting in the order of the buffer list. `/w` or `/win` for short. `/buffer` does the same as `/window` in each of these |
| `/window goto <name>`, `/window <name>` | Go to the buffer whose name matches best |
| `/window next`, `/window prev` | Go to the next or previous buffer |
| `/window list` | List the buffers with their numbers |
| `/window close` | Close the current buffer. `/wc` for short |
| `/urls [filter]` | Open the Links list, filtered by a buffer, nick or part of a link if given. Needs **Collect links** on; see [The Links list](screen-readers.md#the-links-list) |
| `/url [n]` | Open the newest link in the Links list, or the nth newest: `/url 2` is the one before |
| `/url copy [n]` | Copy the newest link, or the nth newest |
| `/url clear` | Empty the Links list |
| `/j <channel>` | Short for /join |
| `/q <nick> [message]` | Short for /query |

## Speech

These say their answer aloud. See [Speech commands](screen-readers.md#speech-commands).

| Command | What it does |
| --- | --- |
| `/ftts [on\|off\|here]` | Turn reading new messages aloud on or off; alone, the other way. `here` reads every message in this buffer aloud, and again follows the app setting |
| `/tts voice\|reader\|background [on\|off]` | Speak with Heidrun's own voice or through your screen reader. `background on` and `background off` turn Read aloud when Heidrun isn't open on and off; alone, it says which |
| `/ttsrate <0.5 to 3>` | Set how fast Heidrun's own voice speaks; 1 is normal |
| `/ttspitch <0.5 to 2>` | Set the pitch of Heidrun's own voice; 1 is normal |
| `/speak <text>` | Say text aloud |
| `/stfu` | Stop speaking now, and drop what was waiting |
| `/last [#channel] [n]` | Read a recent line, here or in another buffer; 1 is the newest |
| `/again [n]` | Say the last thing read aloud again, wherever it came from, or the `n`th last, up to 20 |
| `/catchup [n]` | Read this buffer's unread lines, oldest first, up to 20 or `n` |
| `/unread` | Say which buffers have unread lines and mentions |
| `/speechignore [nick\|#channel]` | Stop reading a nick or channel aloud, while still showing it; alone, lists them |
| `/speechunignore <nick\|#channel>` | Read a nick or channel aloud again |
| `/count` | Say how many people are here, how many ops, counting halfops, admins and owners, and how many voiced |
| `/lag [all]` | Say this network's lag, as last measured, such as "Lag 0.3 seconds"; `all` says each connected network's |
| `/typing` | Say who's typing here |
| `/spell [word]` | Spell a word, or the last speaker's nick, one character at a time |

## Do not disturb

Heidrun's own Do not disturb holds back its sounds, reading aloud, vibration and flashes until a time or until you turn it off. See [Do not disturb](alerts.md#do-not-disturb).

| Command | What it does |
| --- | --- |
| `/dnd` | Turn Do not disturb on until you turn it off, or off if it's on |
| `/dnd <minutes>` | On for that many minutes, up to a week: `/dnd 30` |
| `/dnd <length>` | On for a length such as `90m`, `2h`, `1d` or `1w` |
| `/dnd until <time>` | On until the clock next reads that time: `/dnd until 14:30` |
| `/dnd off` | Turn it off |
| `/dnd -a`, `/dnd 30 -a` | Turns it on and marks you away while it lasts, even if it was already on |
| `/dnd allow <nick>` | Let a nick through Do not disturb |
| `/dnd deny <nick>` | Stop letting a nick through |
| `/dnd list` | Say who's let through |

## You and other users

| Command | What it does |
| --- | --- |
| `/nick <new nick>` | Change your nickname |
| `/away [message]` | Mark as away [reason] |
| `/back` | Return from away. The server buffer says how long you were away |
| `/awaylist [channel]` | List who is away in this channel, or another you're in, with how long they've been away, when Heidrun saw them go, and their away message. In a channel of many people, open its nicklist once first, so Heidrun asks the server who's away |
| `/awaytell [on\|off\|list]` | Choose whether this channel is told when you use `/away` and `/back`; on its own, it switches. `list` says which channels on this network are told |
| `/whois <nick>` | Query detailed info about a user |
| `/who <mask>` | Query users matching a mask |
| `/ignore [nick [types]]` | Ignore a user; add types to drop only those: PUBLIC, MSGS, NOTICES, CTCPS, INVITES, DCC, EVENTS or ALL (no args, or `list`, = list ignored) |
| `/unignore <nick>` | Remove a user from the ignore list |
| `/silence [+mask \| -mask]` | Show the server's own block list, or add or remove a mask by hand. Ignored people are added for you on servers that offer it |
| `/sasl` | Log in again now with this network's SASL settings, such as after changing the password or registering an account, without reconnecting |
| `/quit [reason]` | Quit IRC and disconnect |
| `/disconnect [reason]` | Another name for /quit |
| `/exit [reason]` | Close Heidrun, as Exit in More actions does: quit every network, with the reason given or your quit message, and close. An `/exit` alias of your own runs instead |

## Channel moderation

| Command | What it does |
| --- | --- |
| `/kick <nick> [reason]` | Kick a user from the channel |
| `/knockout <nick> [minutes] [reason]` | Kick and ban from this channel, lifting the ban after the minutes given, 5 if none. The ban is by host when Heidrun has seen theirs, else by nick |
| `/ban <nick\|mask> [n\|u\|h\|d\|a]` | Ban: host (default), nick, user, domain, account |
| `/unban <nick\|mask> [n\|u\|h\|d\|a]` | Remove the ban `/ban` would have set for that nick and letter, or a mask exactly as typed |
| `/kb <nick> [n\|u\|h\|d\|a] [reason]` | Kick and ban a user (same mask types as /ban) |
| `/kickban <nick> [type] [reason]` | Alias for /kb |
| `/mute <nick\|mask> [n\|u\|h\|d\|a]` | Mute a user so they can't speak: `+q` where the server has a quiet list, otherwise its quiet ban, such as `~q:` or `m:`. Where the server has no way to mute, nothing is sent |
| `/quiet <nick\|mask> [type]` | Alias for /mute |
| `/unmute <nick\|mask> [n\|u\|h\|d\|a]` | Lift the mute `/mute` would have set, the same way |
| `/unquiet <nick\|mask> [type]` | Alias for /unmute |
| `/op <nick> [nick...] [#channel]` | Grant operator (+o) to one or more people, as many to a line as the server allows. The same goes for the commands below |
| `/deop <nick> [nick...] [#channel]` | Remove operator (-o) from a user |
| `/voice <nick> [nick...] [#channel]` | Grant voice (+v) to a user |
| `/devoice <nick> [nick...] [#channel]` | Remove voice (-v) from a user |
| `/halfop <nick> [nick...] [#channel]` | Give someone half-op (+h). `/hop` for short |
| `/dehalfop <nick> [nick...] [#channel]` | Take someone's half-op away. `/dehop` for short |
| `/mode [target] <modes>` | Set channel or user modes. Without a target, modes are the channel's in a channel, and your own anywhere else. Your own modes show in the server buffer as they change, such as "Mode -w for you. Your modes: +ix", and `/umode` alone asks the server for them |

For `/ban`, `/kb`, `/mute`, `/unban` and `/unmute`, the letter chooses what the ban matches: `h` the host (the default), `n` the nick, `u` the username, `d` the domain, or `a` the account. By domain, `dyn1.isp.example` bans `*.isp.example`, an IPv4 address its /24 and an IPv6 address its /64. It never reaches past the domain someone registered, and a hidden host the network gives, such as `bob.users.undernet.org`, is banned as it is. For someone Heidrun hasn't seen yet, it asks the server who they are first. If the server doesn't say within 10 seconds, Heidrun says so and doesn't ban or kick them.

## Channel mode lists

| Command | What it does |
| --- | --- |
| `/banlist` | Show the channel ban list (+b) |
| `/quietlist` | Show the channel's mutes: its `+q` list, or on servers where they're a ban such as `~q:` or `m:`, those from its ban list |
| `/exceptlist` | Show the ban exception list (+e) |
| `/invexlist` | Show the invite exception list (+I) |

## CTCP

| Command | What it does |
| --- | --- |
| `/ctcp <nick> <command>` | Send a CTCP request |
| `/ping <nick>` | CTCP PING a user |
| `/ctcpping <nick>` | Alias for /ping |
| `/version [nick]` | CTCP VERSION query (no arg = server) |
| `/time [server]` | Request server or remote time |
| `/finger <nick>` | CTCP FINGER a user |
| `/userinfo <nick>` | CTCP USERINFO query |
| `/nctcp <nick> <command> [text]`, `/ctcpreply` | Send a CTCP reply |
| `/clientinfo <nick>` | CTCP CLIENTINFO query |

## Server information

| Command | What it does |
| --- | --- |
| `/motd [server]` | Request the server Message of the Day |
| `/admin [server]` | Show server admin info |
| `/info [server]` | Show server software info |
| `/dns <host\|ip>` | Resolve a hostname or IP address |
| `/lagcheck` | Measure the lag to this network now and say it to you; Heidrun also measures it regularly |
| `/mylag` | Measure the lag to this network now and say it in this conversation |
| `/charset [encoding \| auto]` | Show or set this network's text encoding, used from the next connection |
| `/uptime` | Say how long Heidrun and the phone have been running |
| `/cap` | Show the IRCv3 capabilities in use on this network |
| `/whowas <nick>` | Ask the server about someone who has left. `/ww` for short |
| `/lusers` | Ask the server how many people and servers there are |
| `/stats <letter>` | Ask the server for its statistics, by letter, such as `/stats u` for uptime |
| `/links` | Ask the server which servers make up the network |
| `/map` | Ask the server for a map of the network's servers |
| `/reconnect` | Disconnect from this network and connect again |
| `/rmreconns` | Stop every network that's waiting to reconnect, or trying to, and leave it disconnected; one already connected isn't touched |
| `/trust [fingerprint \| list \| reset]` | For a network with Allow invalid certificates on: alone, trust the certificate its connection stopped at, the first one or a changed one, and connect again; with a SHA-256 fingerprint, with or without colons, trust that one too; `list` shows the trusted ones and `reset` forgets them all, so the next connection stops at the server's certificate for you to trust |

## Direct chats and file transfers (DCC)

| Command | What it does |
| --- | --- |
| `/dcc chat <nick>`, `/dcc schat <nick>` | Open a direct chat with someone, `schat` over TLS. `/chat <nick>` is short for `/dcc chat` |
| `/dcc send <nick> [type]` | Choose a file to send to someone, such as `/dcc send alice image/*` to choose from images only. In a private conversation, the nick can be left out |
| `/dcc get [nick] [file]` | Accept a file someone offered: theirs, or the one named, or else the latest |
| `/dcc accept [nick]`, `/dcc reject [nick]` | Accept or refuse a chat someone offered |
| `/dcc close [nick]` | Close a direct chat |
| `/dcc list` | List the files and chats offered to you on this network |
| `/dcc forget <nick>` | Forget the secure DCC certificate kept for someone, after they reinstall or change device. Each person's is kept the first time; a different one later is refused, as someone else may have connected first |

## IRC operators

| Command | What it does |
| --- | --- |
| `/oper <user> <password>` | Authenticate as an IRC operator |
| `/sajoin <nick> <channel>` | Force-join a user (IRCop only) |
| `/sapart <nick> <channel> [reason]` | Force-part a user (IRCop only) |
| `/kill <nick> [reason]` | Kill (disconnect) a user (IRCop only) |
| `/kline <mask> <duration> [reason]` | K-Line: ban by user@host (IRCop). The time goes where the server wants it, and `1d`, `2h` or a number of minutes work on servers that take only minutes; the same for `/dline` |
| `/gline <mask> <duration> [reason]` | G-Line: global ban (IRCop) |
| `/zline <ip> <duration> [reason]` | Z-Line: ban by IP (IRCop) |
| `/dline <ip> <duration> [reason]` | D-Line: deny connection by IP (IRCop) |
| `/eline <mask> <duration> [reason]` | E-Line: ban exception (IRCop) |
| `/qline <mask> <duration> [reason]` | Q-Line: nickname ban (IRCop) |
| `/shun <mask> <duration> [reason]` | Shun: silence a user (IRCop) |
| `/wallops <message>` | Send a WALLOPS message (IRCop) |
| `/globops <message>` | Send a GLOBOPS message (IRCop) |
| `/locops <message>` | Send a LOCOPS message (IRCop) |
| `/operwall <message>` | Send an OPERWALL message (IRCop) |

## Other

| Command | What it does |
| --- | --- |
| `/alias [list \| add <name> <expansion> \| remove <name> \| defaults]` | List, create, or delete an alias. With no argument, lists your aliases. `defaults` brings back any of the [default aliases](#default-aliases) you removed |
| `/unalias <name>` | Delete an alias, as `/alias remove` does |
| `/log [on \| off]` | Say whether chat logs are kept, or turn them on or off |
| `/beep` | Play a short beep |
| `/help [command]` | List every command, your aliases and your scripts' commands, or say how one is typed and what it does |
| `/echo <text>` | Show a line here, only to you |
| `/timer [<name> <times> <seconds> <command> \| <name> off \| off]` | Run a command every so many seconds, that many times, or with 0 until stopped: `/timer drink 0 3600 /me drinks water`. Text without a `/` is sent as a message. `/timer name off` stops one, `/timer off` stops them all, and `/timer` alone lists them |
| `/allserv <command>` | Run a command on every network you're connected to, as typed in its server buffer |
| `/allchan <command>` | Run a command in every channel on this network |
| `/hilight [word \| -word]` | List the words that highlight you, add one, or with `-word` remove it. These are the **Extra highlight words** in Settings, Notifications |
| `/dehilight <word>` | Stop a word highlighting you |
| `/filter [here] [pattern \| -pattern \| clear]` | Hide others' messages that have the text in them, ignoring case; with a `*` in it, the whole message must match, `*` standing for anything. `-pattern` removes one, `clear` removes them all, and alone it lists them. Your own lines and Heidrun's are never hidden. `/filter here` does the same for this channel only, and never hides a message that mentions you. To hide the word "here" everywhere, type `/filter *here*` |
| `/script [list \| load <name> \| unload <name> \| reload \| install <name>]` | List your scripts, turn one on or off, reload them, or install one from the catalogue. See [Installing scripts](installing-scripts.md) |
| `/hexeval <expression>` | Work out a script expression, such as `/hexeval $calc(6 * 7)`, and show what it gives only to you. `/eval` for short |
| `/raw <command>` | Send a raw IRC line to the server |
| `/quote <command>` | Alias for /raw — send a raw IRC line to the server |
| `/sysinfo [part \| safe \| settings] [-show]` | Post your phone's details to the buffer: the parts switched on in Settings, Extras, System info, by default the app version, device and Android version, processor, memory, storage, graphics and uptime. A part's name, such as `battery`, `fold`, `screenreader` or `services`, sends just that one, on or off; `safe` sends the parts you have on but leaves out every one that reveals more, such as your screen reader or IP addresses; `-show` shows it to you without sending it; `settings` opens System info in Settings, to choose the parts. The device is named by maker and model; the name you gave the phone is sent only with the `devicename` part, which is off until you choose it. Needs **Use system info**, at the top of System info, off to start with; off, `/sysinfo` says so and sends nothing, and `settings` still opens it. |
| `/flip` | Flip a table |
| `/set [name] [value] \| -default <name>` | List settings, or one setting, or change it: `/set group_presence on`. `/set -default <name>` resets one. See [Settings by command](reference.md#settings-by-command) |
| `/toggle <name> [on\|off]` | Turn an on/off setting the other way |
| `/chanset [speech\|mute\|highlight\|typing\|pin\|history\|log] [value]` | Show or change this buffer's own settings. `mute` takes on, off, or a length such as `30m`, `8h`, `1d` or `1w`; `highlight` takes words, or default for none of its own; `pin` takes on or off; `history` takes on to always keep this buffer's history, off never to, or default to follow Keep history; `log` does the same for its text log and Keep text logs. |
| `/pin`, `/unpin` | Pin this channel or private conversation to the top of its network in the buffer list, after the server buffer, or unpin it. `/pin up` and `/pin down` move it among the network's pins. |

## Private messages and services

| Command | What it does |
| --- | --- |
| `/query <nick> [message]` | Open a private conversation with a user |
| `/ns <command>` | Alias for /msg NickServ |
| `/cs <command>` | Alias for /msg ChanServ |
| `/as <command>` | Alias for /msg AuthServ |
| `/hs <command>` | Alias for /msg HostServ |
| `/ms <command>` | Alias for /msg MemoServ |
| `/bs <command>` | Alias for /msg BotServ |
| `/x3 <command>` | Alias for /msg X3 |

## Bouncers

These are Heidrun's own shortcuts. Each sends the rest of the line to the bouncer, as a private message to it, and the bouncer answers in the server buffer or a private conversation. After the shortcut and a space, Heidrun suggests some of the bouncer's common commands as you type. What the bouncer accepts, and what each command does, is up to the bouncer, so see its own documentation, linked below.

| Command | What it does |
| --- | --- |
| `/znc <command>` | Send a command to ZNC's *status, as `/msg *status <command>` does |
| `/bitlbee <command>` | Send a command to BitlBee's root, as typing it in `&bitlbee` does, such as `/bitlbee account on` or `/bitlbee set typing_notice true`; its commands are suggested as you type |
| `/playback <command>` | Send a command to ZNC's playback module, `*playback` |
| `/controlpanel <command>` | Send a command to ZNC's controlpanel module, `*controlpanel`. `/cp` for short |
| `/bouncerserv <command>` | Send a command to soju's BouncerServ |
| `/bnc <command>` | Alias for /bouncerserv |
| `/detach [channel]` | Leave a channel here while ZNC or soju stays in it; see [Channels](#channels) |

The bouncers' own commands:

- ZNC: [Using commands](https://wiki.znc.in/Using_commands) on the [ZNC wiki](https://wiki.znc.in/), which also has a page for each module, such as [controlpanel](https://wiki.znc.in/Controlpanel). The playback module isn't part of ZNC; its commands are in its own instructions.
- soju: the BouncerServ commands are in [soju's manual](https://soju.im/doc/soju.1.html), and more is on [soju.im](https://soju.im/).
- Ergo: Ergo is a server, so its services are reached with `/ns` and `/cs` as on other networks. See [Ergo's manual](https://github.com/ergochat/ergo/blob/stable/docs/MANUAL.md) and [ergo.chat](https://ergo.chat/).

What Heidrun itself does with each is in [ZNC](znc.md), [soju](soju.md) and [Ergo](ergo.md).

## IRCv3

| Command | What it does |
| --- | --- |
| `/setname <realname>` | Change your realname without reconnecting (SETNAME cap) |
| `/clientcert list\|delete [fingerprint]` | On soju, list the certificates it logs you in by, with each one's name, fingerprint, when it was added and from where, or unpin one. `delete` alone unpins the one this phone connects with |
| `/bot on\|off` | Mark yourself as a bot, or not, on a server with bot mode, so other clients can show it. Scripts that answer for you can use it. Heidrun uses the mode letter the server names, usually `B` |
| `/persistence [on\|off\|default]` | On Ergo, show whether the server keeps you connected while no app is (always-on), or set it. `default` follows the server's own setting. See [Ergo](ergo.md) |
| `/markread [target] [timestamp]` | Mark a buffer as read (IRCv3 read-marker) |
| `/monitor +nick \| -nick \| C \| L \| S` | Watch for nicks coming online (IRCv3 MONITOR). Where the server has none, it says whether `/notify` works there by WATCH or by ISON |
| `/notify [nick]` | Show the notify list, or add a nick to it; `-nick` takes it off, as `/unnotify` does. Several nicks between commas, such as `alice,bob`, are each added, and `-alice,bob` takes each off |
| `/unnotify <nick>` | Remove a nick from the notify list |
| `/accept <nick> \| -<nick> \| *` | With user mode +g, which blocks private messages from people you haven't accepted, let this nick message you. `/accept -nick` removes them, `/accept *` lists everyone accepted |
| `/mentions` | Open the list of messages that mention you |
| `/register [account] [email] <password>` | Create a services account (IRCv3 account-registration) |
| `/verify [account] <code>` | Complete account verification (email/CAPTCHA code) |
| `/metadata [<key> [value]] \| <target> get\|list\|sync\|clear \| sub\|unsub <key> \| subs` | IRCv3 metadata, such as display-name or avatar: alone, list yours; `<key> <value>` sets one of yours, and `<key>` alone clears it; `<target> get`, `list`, `sync` or `clear` for someone else's or a channel's; `sub` and `unsub` choose the keys you're told about, and `subs` lists them |
| `/redact [target] <msgid> [reason]` | Delete a message for everyone (IRCv3 message-redaction) |

## Encryption

Most people set up encryption from Secure Chat in the More actions menu. See [Encryption](encryption.md). These commands do the same from the message field.

| Command | What it does |
| --- | --- |
| `/otr init` | Start an Off-the-Record conversation here, in a private conversation, or accept one they asked for. `/otr start` also works |
| `/otr finish` | End it. `/otr end` also works |
| `/otr info` | Show how it stands, with their fingerprint and yours |
| `/otr trust`, `/otr distrust` | Trust their fingerprint once you've checked it, or stop trusting it |
| `/otr auth <answer>` | Verify them by a secret you both know, or answer the question they asked |
| `/otr authq <question>? <answer>` | Verify them with a question only they can answer |
| `/otr authabort` | Stop verifying |

## Services commands

After `/ns`, `/cs` and the other services commands, Heidrun suggests the common commands for that service. These are the ones it suggests. Services accept others too: send `HELP` to the service to see them all. Which ones work depends on the network's services. For the bouncers' commands after `/znc`, `/playback`, `/controlpanel` and `/bouncerserv`, see [Bouncers](#bouncers).

### NickServ (/ns)

| Command | What it does |
| --- | --- |
| `IDENTIFY [account] <password>` | Log in to your account |
| `LOGIN [account] <password>` | Alias for IDENTIFY (Anope) |
| `REGISTER <password> <email>` | Register a new nickname |
| `GHOST <nick> [password]` | Kill a ghost session holding your nick |
| `RECOVER <nick> [password]` | Recover a nickname (Atheme) |
| `RELEASE <nick> [password]` | Release a held nickname |
| `GROUP <nick> <password>` | Group this nick to another account (Anope) |
| `UNGROUP <nick>` | Remove a nick from your group |
| `SET <option> <value>` | Set an account option (password, email, …) |
| `CERT [ADD\|DEL\|LIST] [fingerprint]` | Manage CertFP fingerprints |
| `INFO [nick]` | Show account info |
| `LIST <pattern>` | List matching nicknames |
| `DROP <nick> [password]` | Drop (unregister) a nickname |
| `LOGOUT` | Log out of your account |
| `HELP [command]` | Show help |

### ChanServ (/cs)

| Command | What it does |
| --- | --- |
| `REGISTER <channel>` | Register a channel |
| `DROP <channel>` | Unregister a channel |
| `INFO <channel>` | Show channel info |
| `ACCESS <channel> [LIST\|ADD\|DEL] [mask] [level]` | Manage the access list |
| `FLAGS <channel> [target] [flags]` | Manage channel flags (Atheme) |
| `OP <channel> [nick]` | Grant op (+o) |
| `DEOP <channel> [nick]` | Remove op (-o) |
| `VOICE <channel> [nick]` | Grant voice (+v) |
| `DEVOICE <channel> [nick]` | Remove voice (-v) |
| `HALFOP <channel> [nick]` | Grant half-op (+h) |
| `PROTECT <channel> [nick]` | Grant protect (+a) |
| `OWNER <channel> [nick]` | Grant owner (+q) |
| `INVITE <channel> [nick]` | Invite yourself or a nick |
| `UNBAN <channel> [nick]` | Remove bans preventing you or [nick] from joining |
| `KICK <channel> <nick> [reason]` | Kick via services |
| `BAN <channel> <mask>` | Ban via services |
| `QUIET <channel> <mask>` | Quiet (+q on $~a/+q) via services |
| `TOPIC <channel> [topic]` | Set or lock topic |
| `CLEAR <channel> <what>` | Clear bans / users / modes |
| `RECOVER <channel>` | Recover a channel (unban, deop takeover) |
| `SET <channel> <option> <value>` | Set a channel option |
| `HELP [command]` | Show help |

### MemoServ (/ms)

| Command | What it does |
| --- | --- |
| `SEND <nick> <message>` | Send a memo |
| `LIST` | List your memos |
| `READ <number>` | Read memo by number |
| `DELETE <number\|ALL>` | Delete a memo |
| `FORWARD <number> <nick>` | Forward a memo |
| `IGNORE [ADD\|DEL\|LIST] [mask]` | Manage memo ignore list |
| `SET <option> <value>` | Set memo options |
| `HELP [command]` | Show help |

### HostServ (/hs)

| Command | What it does |
| --- | --- |
| `REQUEST <vhost>` | Request a vhost from staff |
| `ON` | Enable your vhost |
| `OFF` | Disable your vhost |
| `TAKE <vhost>` | Take a pre-offered vhost (Atheme) |
| `DROP` | Drop your vhost |
| `INFO [nick]` | Show vhost info |
| `HELP [command]` | Show help |

### BotServ (/bs)

| Command | What it does |
| --- | --- |
| `ASSIGN <channel> <bot>` | Assign a bot to a channel |
| `UNASSIGN <channel>` | Unassign the bot |
| `BOTLIST` | List available bots |
| `INFO <channel\|bot>` | Show bot or channel info |
| `KICK <channel> <option> [args]` | Configure auto-kick triggers |
| `SET <channel> <option> <value>` | Configure bot options |
| `SAY <channel> <text>` | Make the bot say something |
| `ACT <channel> <action>` | Make the bot perform an action |
| `HELP [command]` | Show help |

### AuthServ (/as)

| Command | What it does |
| --- | --- |
| `AUTH <account> <password>` | Authenticate to AuthServ |
| `REGISTER <account> <password> <email>` | Register an account |
| `HELP [command]` | Show help |

### X3 (/x3)

| Command | What it does |
| --- | --- |
| `REGISTER <channel>` | Register a channel |
| `DROP <channel>` | Drop/unregister a channel |
| `INFO <channel\|user>` | Show info about a channel or user |
| `OP <channel> <user>` | Give operator status (+o) |
| `DEOP <channel> <user>` | Remove operator status (-o) |
| `VOICE <channel> <user>` | Give voice (+v) |
| `DEVOICE <channel> <user>` | Remove voice (-v) |
| `HALFOP <channel> <user>` | Give half-op (+h) |
| `INVITE <channel> [user]` | Invite yourself or a user |
| `KICK <channel> <user> [reason]` | Kick a user via services |
| `BAN <channel> <mask>` | Ban a mask via services |
| `UNBAN <channel> [mask]` | Remove a ban |
| `TOPIC <channel> [topic]` | Set channel topic |
| `FLAGS <channel> <user> [flags]` | Manage user flags/privileges |
| `ACCESS <channel> [LIST\|ADD\|DEL] [user] [level]` | Manage access list |
| `HELP [command]` | Show help |

## Default aliases

Heidrun starts with these aliases, short names for other commands. Change or remove any of them with `/alias` or in Settings, Aliases, and `/alias defaults` brings back those you removed.

- `/j` for `/join`, `/q` for `/query`, `/m` for `/msg`, `/t` for `/topic`, `/k` for `/kick`, `/ub` for `/unban` and `/c` for `/clear`.
- `/w` and `/win` for `/window`, `/wc` for `/close`, and `/sb` for `/scrollback`.
- `/n` and `/nicks` for `/names`.
- `/leave` for `/part`, and `/bye` and `/signoff` for `/quit`.
- `/umode` for `/mode` on your own nick.
- `/wi` for `/whois`, `/wii` for `/whois` with the nick twice, which asks the server the nick is on for more, and `/ww` for `/whowas`.
- `/chat` for `/dcc chat`.
- `/describe` and `/action` send an action to a nick or channel: `/describe #rust waves`.
- `/onotice` and `/wallchops` send a notice to the channel's operators.
- `/hop` for `/halfop`, and `/dehop` for `/dehalfop`.
- `/anick` changes your nick, and `/aaway` marks you away, on every network you're connected to.
- `/shelp` asks the server for its own help, as `/quote HELP`.
- `/sv` sends Heidrun's version to the conversation, such as "Heidrun 1.8.3".
- `/eval` for `/hexeval`.

## Commands from scripts

Scripts can add their own commands. Once a script is loaded, its commands are suggested along with the built-in ones. See [Scripting](scripting.md), and [Accessible scripts](scripting-for-screen-readers.md) for examples such as `/roll` and `/remind`.
