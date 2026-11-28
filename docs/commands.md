# Commands

Type a command in the message field, starting with `/`. As you type, Heydrun suggests matching commands with a short description.

In the usage column, `<angle brackets>` mark something you must give, and `[square brackets]` mark something you can leave out. A `|` separates choices.

To send a message that starts with `/`, use `/say`. You can also make your own commands in Settings, under Custom aliases, or with `/alias`.

## Messages

| Command | What it does |
| --- | --- |
| `/me <action>` | Send a CTCP ACTION (/me waves) |
| `/say <text>` | Send text as typed, even if it starts with / |
| `/msg <nick> <message>` | Send a private message |
| `/notice <target> <text>` | Send a NOTICE to a user or channel |
| `/react <emoji> [n]` | Add an emoji reaction to a recent message (n = how many back; default 1) |
| `/unreact <emoji> [n]` | Remove your emoji reaction from a recent message |
| `/np [-show]` | Send the music or podcast that's playing, by default as `/me is listening to Artist - Title`; `-show` shows it to you without sending it. **Now playing format**, in Settings, IRC, changes the wording, with `{track}`, `{title}`, `{artist}`, `{album}` and `{player}`. It needs Android's notification access, which you can allow under Settings, Privacy, Review permissions. Also `/nowplaying`. |
| `/amsg <message>` | Send a message to all open channels |
| `/ame <action>` | Send an action to all open channels |

## Channels

| Command | What it does |
| --- | --- |
| `/join <channel> [key]` | Join a channel |
| `/part [channel] [reason]` | Leave a channel |
| `/detach [channel]` | Through ZNC or soju: leave a channel here while the bouncer stays in it and keeps its history. `/join` brings it back. Also **Detach from channel** in More actions, and, with a screen reader, a Detach action on the channel in the buffer list. |
| `/cycle [channel]` | Rejoin a channel (part then join) |
| `/topic [new topic]` | Show or set the channel topic |
| `/invite <nick> [channel]` | Invite a user to a channel |
| `/knock <channel> [reason]` | Ask for an invite to an invite-only channel |
| `/list` | List all channels on the server |
| `/names [channel]` | List users in a channel |

## Buffers and searching

| Command | What it does |
| --- | --- |
| `/clear` | Clear current buffer |
| `/close` | Close the current buffer |
| `/closekey <net::buffer>` | Close a specific buffer by key |
| `/find <text>` | Search messages in the current buffer |
| `/grep <text>` | Alias for /find |
| `/search <text>` | Alias for /find |
| `/gsearch <text>` | Search messages across all buffers on this network |
| `/gfind <text>` | Alias for /gsearch |
| `/window <number>` | Go to buffer number 1 to 20, in the order of the buffer list. `/w` for short |
| `/window goto <name>` | Go to the buffer whose name matches best |
| `/window next`, `/window prev` | Go to the next or previous buffer |
| `/window list` | List the buffers with their numbers |
| `/window close` | Close the current buffer. `/wc` for short |
| `/j <channel>` | Short for /join |
| `/q <nick> [message]` | Short for /query |

## Speech

These say their answer aloud. See [Speech commands](screen-readers.md#speech-commands).

| Command | What it does |
| --- | --- |
| `/ftts [on\|off\|here]` | Turn reading new messages aloud on or off; alone, the other way. `here` reads every message in this buffer aloud, and again follows the app setting |
| `/tts voice\|reader` | Speak with Heydrun's own voice or through your screen reader |
| `/ttsrate <0.5 to 3>` | Set how fast Heydrun's own voice speaks; 1 is normal |
| `/ttspitch <0.5 to 2>` | Set the pitch of Heydrun's own voice; 1 is normal |
| `/speak <text>` | Say text aloud |
| `/stfu` | Stop speaking now, and drop what was waiting |
| `/last [#channel] [n]` | Read a recent line, here or in another buffer; 1 is the newest |
| `/catchup [n]` | Read this buffer's unread lines, oldest first, up to 20 or `n` |
| `/unread` | Say which buffers have unread lines and mentions |
| `/speechignore [nick\|#channel]` | Stop reading a nick or channel aloud, while still showing it; alone, lists them |
| `/speechunignore <nick\|#channel>` | Read a nick or channel aloud again |
| `/count` | Say how many people are here, and how many ops and voiced |
| `/lag` | Say this network's lag |
| `/typing` | Say who's typing here |
| `/spell [word]` | Spell a word, or the last speaker's nick, one character at a time |

## Do not disturb

Heydrun's own Do not disturb holds back its sounds, reading aloud, vibration and flashes until a time or until you turn it off. See [Do not disturb](screen-readers.md#do-not-disturb).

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
| `/back` | Return from away |
| `/whois <nick>` | Query detailed info about a user |
| `/who <mask>` | Query users matching a mask |
| `/ignore [nick]` | Ignore a user (no args = list ignored) |
| `/unignore <nick>` | Remove a user from the ignore list |
| `/silence [+mask \| -mask]` | Show the server's own block list, or add or remove a mask by hand. Ignored people are added for you on servers that offer it |
| `/sasl` | Log in again now with this network's SASL settings, such as after changing the password or registering an account, without reconnecting |
| `/quit [reason]` | Quit IRC and disconnect |
| `/disconnect [reason]` | Another name for /quit |

## Channel moderation

| Command | What it does |
| --- | --- |
| `/kick <nick> [reason]` | Kick a user from the channel |
| `/ban <nick\|mask> [n\|u\|h\|d\|a]` | Ban: host (default), nick, user, domain, account |
| `/unban <nick\|mask>` | Remove a ban (paste exact mask from /banlist for non-nick bans) |
| `/kb <nick> [n\|u\|h\|d\|a] [reason]` | Kick and ban a user (same mask types as /ban) |
| `/kickban <nick> [type] [reason]` | Alias for /kb |
| `/mute <nick\|mask> [n\|u\|h\|d\|a]` | Quiet a user (+q, falls back to +b) |
| `/quiet <nick\|mask> [type]` | Alias for /mute |
| `/unmute <nick\|mask>` | Remove a quiet (-q, or -b on ircds without +q) |
| `/unquiet <nick\|mask>` | Alias for /unmute |
| `/op <nick> [channel]` | Grant operator (+o) to a user |
| `/deop <nick> [channel]` | Remove operator (-o) from a user |
| `/voice <nick> [channel]` | Grant voice (+v) to a user |
| `/devoice <nick> [channel]` | Remove voice (-v) from a user |
| `/mode [target] <modes>` | Set channel or user modes |

For `/ban`, `/kb` and `/mute`, the letter chooses what the ban matches: `h` the host (the default), `n` the nick, `u` the username, `d` the domain, or `a` the account.

## Channel mode lists

| Command | What it does |
| --- | --- |
| `/banlist` | Show the channel ban list (+b) |
| `/quietlist` | Show the quiet/mute list (+q) |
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
| `/clientinfo <nick>` | CTCP CLIENTINFO query |

## Server information

| Command | What it does |
| --- | --- |
| `/motd [server]` | Request the server Message of the Day |
| `/admin [server]` | Show server admin info |
| `/info [server]` | Show server software info |
| `/dns <host\|ip>` | Resolve a hostname or IP address |

## Direct chats and file transfers (DCC)

| Command | What it does |
| --- | --- |
| `/dcc chat\|schat\|send <nick>` | Open a direct DCC chat with a user |

## IRC operators

| Command | What it does |
| --- | --- |
| `/oper <user> <password>` | Authenticate as an IRC operator |
| `/sajoin <nick> <channel>` | Force-join a user (IRCop only) |
| `/sapart <nick> [channel]` | Force-part a user (IRCop only) |
| `/kill <nick> [reason]` | Kill (disconnect) a user (IRCop only) |
| `/kline <mask> <duration> [reason]` | K-Line: ban by user@host (IRCop) |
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
| `/alias [list \| add <name> <expansion> \| remove <name>]` | List, create, or delete an alias cmd. With no argument, lists your aliases |
| `/slap <nick>` | Slap a user with a fish |
| `/raw <command>` | Send a raw IRC line to the server |
| `/quote <command>` | Alias for /raw — send a raw IRC line to the server |
| `/sysinfo [part] [-show]` | Post your phone's details to the buffer: the app version, device and Android version, CPU, memory, storage, graphics and uptime. A part (`app`, `device`, `cpu`, `memory`, `storage`, `graphics`, `uptime` or `battery`) sends just that one; `-show` shows it to you without sending it. **System info format**, in Settings, IRC, picks the parts and their order, such as `{device}, {battery}`. The device is named by maker and model, never by the name you gave the phone. |
| `/flip` | Flip a table |
| `/set [name] [value]` | List settings, or one setting, or change it, as in irssi: `/set group_presence on`. `/set -default <name>` resets one |
| `/toggle <name> [on\|off]` | Turn an on/off setting the other way |
| `/chanset [speech\|mute\|highlight\|typing] [value]` | Show or change this buffer's own settings. `mute` takes on, off, or a length such as `30m`, `8h`, `1d` or `1w`. |

## Private messages and services

| Command | What it does |
| --- | --- |
| `/query <nick> [message]` | Open a query with a user |
| `/ns <command>` | Alias for /msg NickServ |
| `/cs <command>` | Alias for /msg ChanServ |
| `/as <command>` | Alias for /msg AuthServ |
| `/hs <command>` | Alias for /msg HostServ |
| `/ms <command>` | Alias for /msg MemoServ |
| `/bs <command>` | Alias for /msg BotServ |
| `/x3 <command>` | Alias for /msg X3 |

## Bouncers

| Command | What it does |
| --- | --- |
| `/znc <command>` | Send a command to ZNC's *status |
| `/playback <command>` | Send a command to ZNC's playback module |
| `/controlpanel <command>` | Send a command to ZNC's controlpanel module. `/cp` for short |
| `/bouncerserv <command>` | Send a command to soju's BouncerServ |
| `/bnc <command>` | Alias for /bouncerserv |

## IRCv3

| Command | What it does |
| --- | --- |
| `/setname <realname>` | Change your realname without reconnecting (SETNAME cap) |
| `/persistence [on\|off\|default]` | On Ergo, show whether the server keeps you connected while no app is (always-on), or set it. `default` follows the server's own setting |
| `/markread [target] [timestamp]` | Mark a buffer as read (IRCv3 read-marker) |
| `/monitor +nick \| -nick \| C \| L \| S` | Watch for nicks coming online (IRCv3 MONITOR) |
| `/notify [nick]` | Show the notify list, or add a nick to it |
| `/unnotify <nick>` | Remove a nick from the notify list |
| `/accept <nick>` | With user mode +g, which blocks private messages from people you haven't accepted, let this nick message you. `/accept -nick` removes them, `/accept *` lists everyone accepted |
| `/mentions` | Open the list of messages that mention you |
| `/register [account] [email] <password>` | Create a services account (IRCv3 account-registration) |
| `/verify [account] <code>` | Complete account verification (email/CAPTCHA code) |
| `/metadata [target] <sub> \| <key> [value]` | View or set IRCv3 metadata (display-name, avatar) |
| `/redact [target] <msgid> [reason]` | Delete a message for everyone (IRCv3 message-redaction) |

## Encryption

Most people set up encryption from Secure Chat in the More actions menu. See [Encryption](encryption.md). These commands do the same from the message field.

| Command | What it does |
| --- | --- |
| `/agm-key gen [target]` | Make a new +AGM key for this buffer, or for the given channel or nick, and show it so you can share it |
| `/agm-key set <target> <key>` | Use a +AGM key someone shared with you |
| `/agm-key clear <target>` | Remove the +AGM key, so messages are sent unencrypted |
| `/agm-key info [target]` | Show the encryption in use and the key's fingerprint |
| `/age pending` | List people whose +AGE identity changed and is waiting for your decision |
| `/age trust <nick>` | Accept the new +AGE identity for that nick |
| `/age reject <nick>` | Refuse the new +AGE identity and keep the old one |
| `/otr init` | Start an Off-the-Record conversation in this query. `/otr start` also works |
| `/otr finish` | End it. `/otr end` also works |
| `/otr info` | Show how it stands, with their fingerprint and yours |
| `/otr trust`, `/otr distrust` | Trust their fingerprint once you've checked it, or stop trusting it |
| `/otr auth <answer>` | Verify them by a secret you both know, or answer the question they asked |
| `/otr authq <question>? <answer>` | Verify them with a question only they can answer |
| `/otr authabort` | Stop verifying |

## Services and bouncer commands

After `/ns`, `/cs` and the other services commands, Heydrun suggests the common commands for that service. These are the ones it suggests. Services accept others too: send `HELP` to the service to see them all. Which ones work depends on the network's services.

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

### ZNC (/znc)

| Command | What it does |
| --- | --- |
| `Help [filter]` | List available commands |
| `Version` | Print ZNC version |
| `ListNetworks` | List your networks |
| `JumpNetwork <network>` | Switch to another network |
| `AddNetwork <name>` | Add a new network |
| `DelNetwork <name>` | Delete a network |
| `ListServers` | List servers on the current network |
| `AddServer <host> [+port] [pass]` | Add an alternate server |
| `DelServer <host> [port] [pass]` | Remove an alternate server |
| `Connect` | Reconnect this network |
| `Disconnect [message]` | Disconnect this network |
| `Jump [server]` | Cycle to the next/given server |
| `ListChans` | List joined channels |
| `ListClients` | List clients connected to this session |
| `ListMods` | List loaded modules |
| `ListAvailMods` | List available modules |
| `LoadMod <module> [args]` | Load a module |
| `UnloadMod <module>` | Unload a module |
| `ReloadMod <module> [args]` | Reload a module |
| `Attach <#chan>` | Attach to a detached channel |
| `Detach <#chan>` | Detach from a channel (stay joined server-side) |
| `PlayBuffer <#chan>` | Replay a channel buffer |
| `ClearBuffer <#chan>` | Clear a channel buffer |
| `ClearAllChannelBuffers` | Clear all channel buffers |
| `ClearAllQueryBuffers` | Clear all query buffers |
| `SetBuffer <#chan> [lines]` | Set the buffer line limit for a channel |
| `Topics` | Show topics across joined channels |
| `Uptime` | Show ZNC uptime |
| `Traffic` | Show bytes in/out |
| `Rehash` | Reload znc.conf |
| `SaveConfig` | Write znc.conf |
| `ShowMOTD` | Show the ZNC MOTD |

### ZNC playback (/playback)

Buffers can be several, separated by commas, and can use `*` and `?`. Times are seconds since 1970.

| Command | What it does |
| --- | --- |
| `PLAY <buffer(s)> [from] [to]` | Play buffers, optionally from and to a time |
| `LIST [buffer(s)]` | List buffers with their first and last times |
| `CLEAR <buffer(s)>` | Clear buffers on ZNC |
| `LIMIT <client> [limit]` | Set how many lines a client is played |

### ZNC controlpanel (/controlpanel or /cp)

| Command | What it does |
| --- | --- |
| `Help [filter]` | List controlpanel's commands |
| `Get <variable> [username]` | Show a user setting |
| `Set <variable> <username> <value>` | Change a user setting |
| `GetNetwork <variable> [username] [network]` | Show a network setting |
| `SetNetwork <variable> <username> <network> <value>` | Change a network setting |
| `GetChan <variable> [username] <network> <chan>` | Show a channel setting, such as its buffer size |
| `SetChan <variable> <username> <network> <chan> <value>` | Change a channel setting |
| `ListNetworks [username]` | List a user's networks |
| `ListMods <username>` | List a user's modules |
| `LoadModule <username> <module> [args]` | Load a module for a user |
| `UnLoadModule <username> <module>` | Unload a user's module |
| `ListUsers` | List ZNC's users (admin) |

### soju BouncerServ (/bouncerserv or /bnc)

| Command | What it does |
| --- | --- |
| `help [command]` | Show help for a command |
| `network create -addr <uri> -name <name> [-nick <nick>] [-pass <pw>]` | Add a new upstream network |
| `network update <name> [options]` | Update an existing network |
| `network delete <name>` | Delete a network |
| `network status` | List networks and connection status |
| `network quote <name> <raw line>` | Send a raw IRC line on a network |
| `channel status [-network <name>]` | List saved channels |
| `channel update <name> [options]` | Update channel options (-detached, -relay-detached, …) |
| `channel delete <name>` | Delete (leave) a saved channel |
| `certfp generate [-network <name>]` | Generate a client CertFP for upstream |
| `certfp fingerprint [-network <name>]` | Show the current CertFP |
| `sasl status [-network <name>]` | Show SASL status |
| `sasl set-plain [-network <name>] <user> <pass>` | Set PLAIN credentials |
| `sasl reset [-network <name>]` | Remove SASL credentials |
| `user update [options]` | Update your own user (-nick, -realname, -pass) |
| `server status` | Show bouncer statistics (admin) |

## Commands from scripts

Scripts can add their own commands. Once a script is loaded, its commands are suggested along with the built-in ones. See [Scripting](scripting.md), and [Scripting for screen readers](scripting-for-screen-readers.md) for examples such as `/roll` and `/remind`.
