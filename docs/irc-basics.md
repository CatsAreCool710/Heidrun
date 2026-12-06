# IRC basics

IRC is a way of chatting in rooms, called channels, and in private messages. It has been around since 1988 and is still used by open-source projects, communities and groups of friends. This page explains the words you'll meet and the commands most people use. Every command Heidrun has is in [Commands](commands.md).

## Words you'll see

- **Network**: a group of servers you connect to, such as Libera.Chat or Stormux. Each network has its own channels, people and rules.
- **Channel**: a room. Its name starts with `#`, such as `#heidrun`. Anyone can join most channels; some need an invite or a key.
- **Nickname**, or nick: the name others see you by. On most networks you can register it so nobody else can use it.
- **Private message**, or query: a conversation with one person.
- **Operator**, or op: someone who looks after a channel. They can set its topic, remove people and change its modes. In a channel's nick list, an op's nick starts with `@`. A `+` before a nick means voice: they can talk when the channel is moderated. `%` is a half-op, with some of an op's powers, on networks that have them.
- **Services**: bots run by the network. NickServ looks after registered nicknames, and ChanServ registered channels.
- **Bouncer**: a program on a server that stays connected for you and keeps what was said while you were away. See [Using ZNC](znc.md) and [Using soju](soju.md).

## Commands everyone uses

Type a command in the message field, starting with `/`. In the usage, `<angle brackets>` mark something you must give, and `[square brackets]` something you can leave out.

| Command | Example | What it does |
| --- | --- | --- |
| `/join <channel>` | `/join #heidrun` | Join a channel. |
| `/part [channel] [reason]` | `/part` | Leave a channel; on its own, the one you're in. |
| `/msg <nick> <message>` | `/msg alice Hi, got a minute?` | Send someone a private message. |
| `/query <nick>` | `/query alice` | Open a private conversation with someone. |
| `/me <action>` | `/me waves` | Say what you're doing; it's shown as `* alice waves`. |
| `/nick <new nick>` | `/nick alice_away` | Change your nickname. |
| `/whois <nick>` | `/whois alice` | Find out about someone: their name, channels and how long they've been idle. |
| `/topic [new topic]` | `/topic` | Show the channel's topic, or set it if you're allowed to. |
| `/names [channel]` | `/names` | List the people in a channel. |
| `/list` | `/list` | List the network's channels. On a big network this is long. |
| `/away [message]` | `/away Back after lunch` | Say you're away; people who message you get your message. |
| `/back` | `/back` | Say you're back. |
| `/ignore <nick>` | `/ignore spammer` | Stop seeing someone's messages. |
| `/quit [reason]` | `/quit Good night` | Disconnect from the network. |
| `/help [command]` | `/help join` | List every command, or say what one does. |

To register your nickname on a network with NickServ, use `/ns REGISTER <password> <email>`, and then let Heidrun log you in each time you connect, as [Log in to your account](getting-started.md#log-in-to-your-account) shows. Some networks use `/register` instead; the network's website says which.

## Channel modes you'll meet

A channel's modes are letters that say how it works. `/mode #channel` shows them. These are the common ones; networks add their own.

| Mode | Means |
| --- | --- |
| `+i` | Invite only: you need an invite to join. |
| `+k` | Key: you need a password to join, as in `/join #channel password`. |
| `+m` | Moderated: only ops and voiced people can talk. |
| `+n` | No messages from people outside the channel. |
| `+t` | Only ops can change the topic. |
| `+s` | Secret: the channel isn't shown in `/list`. |
| `+l` | Limit: only so many people can be in it. |
| `+R` or `+r` | Registered only: you must be logged in to your account to join. Most networks use `+R`; Libera and Undernet use `+r`. Heidrun's Channel tools uses the right one. |
| `+b` | Ban: a nick or address that can't join. |

## Getting along

- Ask your question straight away rather than asking whether anyone is there, then stay a while: people may be busy or asleep, and answer an hour later.
- For long text, such as an error or some code, put it on a paste site and send the link, rather than many lines at once.
- Ask before messaging someone privately, unless the channel says that's fine.
- Each channel has its own rules, often in its topic. Each network has rules too, on its website.

## Further reading

- [Libera.Chat's guides](https://libera.chat/guides/): registering a nickname, cloaks, and running a channel. Much of it holds on other networks too.
- [IRCHelp.org's guide for new users](https://www.irchelp.org/faq/new2irc.html): IRC from the beginning.
- [Modern IRC](https://modern.ircdocs.horse/) and [IRCv3](https://ircv3.net/): how IRC itself works, for those who want the details or are writing software for it.
- [Commands](commands.md): every command in Heidrun.
