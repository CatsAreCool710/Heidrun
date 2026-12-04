# Using Heidrun with a screen reader

Heidrun is built to be used with TalkBack and other Android screen readers. This page covers what works differently from a sighted user's description of the app.

If something here doesn't work with your screen reader, please tell us in #heidrun on irc.stormux.org, or [report it on GitHub](https://github.com/CatsAreCool710/Heidrun/issues). Say which screen reader and Android version you use.

## Messages

Each message is one item, read the way Read messages aloud reads it: your read order, time and bracket settings apply when you swipe through messages too. Your screen reader can also say where you are, such as "37 of 400".

The chat has headings: one for each day (Today, Yesterday, or the date) and one at the unread messages saying how many, so your screen reader's heading navigation moves a day at a time or straight to what's new. **Day changes**, in Settings, Chat & Messages, can make the day's heading irssi's "Day changed to 30 Nov 2026" line instead, still a heading, or leave it out.

**Double-tap a message** to open Message actions. Depending on the message and the server, it offers:

- Reactions, on servers that support them: common emoji, Custom reaction, and See who reacted. Custom reaction takes any word or emoji; **Insert emoji**, in its field, opens the emoji picker, with its search and skin tone, and puts the emoji you choose in the field. Reacting says "Reacted with" and the reaction, or that you removed it, and your reaction is on the message at once. A message is read with its reactions after it, such as "Reactions: ❤, reacted by you, Cait". Where the server won't pass reactions on, React isn't offered.
- Reply to, followed by the sender's nick.
- Copy, which copies this message.
- Copy messages…, which lets you select several messages to copy at once. While selecting, each message says whether it's selected, and double-tapping it selects or unselects it.
- Report…, for someone else's message, which sends a report to the channel's operators or copies it for the network's staff, with your reason if you give one, and can ignore them too. See [Terms of use](terms.md).
- Delete message, on servers that support it, which removes the message for everyone. It asks first, and the server decides whose messages you may delete.

Some actions are also on the message itself, in your screen reader's actions menu (in TalkBack, swipe up then right, or tap with three fingers):

- **Reply to**, followed by the sender's nick.
- **Copy**.
- **Custom reaction**, on servers that support reactions.
- **Delete message**, on servers that support it. It asks first.
- **Open**, followed by the address, once for each link in the message.
- **Join**, followed by the channel, once for each #channel the message mentions.
- **Options for**, followed by the sender's nick: whois, private message, ignore and the rest.

Links are real links, so they also appear in TalkBack's Links menu.

A message you've sent that is still on its way says "Sending". One the server refused says "Not delivered", and a notice at the bottom of the screen says so too, with **Send again**.

## Reviewing messages from the message field

You can hear recent messages without leaving the message field. They're read the way Read messages aloud reads them, with your order, time and format settings.

- **With a keyboard:** Ctrl+Shift+1 reads the newest message, Ctrl+Shift+2 the one before, and so on to Ctrl+Shift+0 for the tenth. Ctrl+Shift+Up and Ctrl+Shift+Down step back and forward from there, Ctrl+Shift+Space reads the same message again, Ctrl+Shift+C copies it, and Ctrl+Shift+N reads the newest again. Ctrl+Space stops speech. None of these clash with TalkBack's or SandFly's keys: they work in the message field, where the screen reader's own keys don't.
- **By touch:** explore the messages on screen, or use Jump to unread. With Speak with set to Text-to-speech, the message field has a Stop speaking action.
- **By command:** `/last` reads the newest message, `/last 3` the third newest, and `/last #rust 2` one from another channel. `/catchup` reads this buffer's unread messages, oldest first.

## Speech commands

These work from the message field, like any command, and say their answer aloud.

| Command | What it does |
| --- | --- |
| `/ftts` | Turn Read messages aloud on or off. `/ftts on` and `/ftts off` say which. |
| `/ftts here` | Read every message in this buffer aloud, whatever the app setting. Again, and the buffer follows the app setting once more. |
| `/tts voice`, `/tts reader` | Speak with Heidrun's own voice, or through your screen reader: the Speak with setting. |
| `/ttsrate 1.5`, `/ttspitch 0.8` | Set Heidrun's own voice's speed, from 0.5 to 3, and pitch, from 0.5 to 2; 1 is normal. Your screen reader keeps its own. |
| `/speak <text>` | Say the text aloud. |
| `/stfu` | Stop speaking now, and drop what was waiting to be said. Ctrl+Space does the same. |
| `/last [#channel] [n]` | Read a recent message: the newest, or the one `n` back, here or in another channel on this network. |
| `/catchup [n]` | Read this buffer's unread messages, oldest first, up to 20, or up to `n`. |
| `/unread` | Say which buffers have unread messages and mentions, as Ctrl+Shift+S does. |
| `/speechignore <nick or #channel>` | Stop reading that nick, or that channel's messages, aloud. They still show, and connection alerts and command results there are still read. Alone, it lists who's left out. |
| `/speechunignore <nick or #channel>` | Read them aloud again. |
| `/count` | Say how many people are in this channel, and how many are ops and voiced. |
| `/lag` | Say each connected network's lag, as last measured, such as "Lag to Libera.Chat: 300 ms". `/lagcheck` measures this network's now. |
| `/typing` | Say who's typing here. |
| `/spell [word]` | Spell a word one character at a time. Alone, it spells the nick of the last person who spoke here, for when a name is hard to make out. |

`/speechignore` and `/ftts here` are kept when Heidrun restarts, as settings are.

## The Links list

With **Collect links** on, in Settings, Chat & Messages, Heidrun keeps the links people post on every network in one list, newest first, until it closes. Open it from More actions, Links, or with `/urls`; `/urls alice` opens it filtered to alice. The filter field at the top matches part of a link, a nick, a buffer or a network.

Each link reads as one item: the link, who posted it and in which buffer, the network, and the time, such as "https://example.com, from alice in #rust, Libera.Chat, 14:02". A link from an earlier day has its date too. Double-tap to open it. Its actions are Copy link, Share link, Go to message, which opens the buffer at the message it came in, and Remove. The same are behind the More for this link button beside it. **Clear all**, at the top, asks before emptying the list; the messages stay in their buffers.

From the message field, `/url` opens the newest link without opening the list, `/url 2` the one before, and `/url copy` copies it.

## Jumping

When you jump to your first unread message, to a mention, or to the message a reply answers, your screen reader's focus moves there too. You don't have to find it yourself.

`/mentions` opens a list of the messages that mention you.

## Accessibility settings

Settings, Accessibility has eight groups, each a heading, so heading navigation moves between them. Keyboard shortcuts have a page of their own, Settings, Keyboard.

### Voice

- **Speak with**: Screen reader uses your screen reader's voice. Text-to-speech uses Android's speech engine at the accessibility volume. It reads lines in order; when a line comes from another conversation, or more than 50 are waiting, the ones not yet read are skipped, and it says how many first: "Lines skipped: 3." Android 16 deprecated the way apps ask a screen reader to speak, so if your screen reader ever stops reading new messages, choose Text-to-speech. `/tts voice` and `/tts reader` change it too.
- **Voice speed** and **Voice pitch**: shown only with Speak with set to Text-to-speech. Sliders for Heidrun's own voice, from 0.5 to 3 for speed and 0.5 to 2 for pitch, where 1 is the voice's normal; `/ttsrate` and `/ttspitch` set them by typing. Your screen reader keeps its own speed and pitch.

### Read aloud

- **Read messages aloud**, on by default: speaks new lines in the buffer on screen, while Heidrun is open. Lines fetched from history aren't read. Once it's on, these show below it:
  - **Also read your own messages and actions**: off by default.
  - **Read aloud from**: the buffer on screen, by default; **the buffer you're in, even on other screens**; or **every buffer**. A line from a buffer not on screen starts with where it's from, such as "In #rust, alice: hi" or "Privately, bob: hi", with the network when it isn't the one in view. It works while Heidrun is open, as a screen reader only speaks for the app on screen. Each buffer's own Read aloud choice still applies, and so does each network's, **Read aloud on this network** in the network editor, so a whole network can be quiet at once. With every buffer, muted buffers stay quiet, and what it reads isn't announced again by the other-buffer switches.
  - **Read the topic when you join**: off by default. A channel's topic, and who set it, are read as you join, even with topic changes not read.
  - **Summarise busy buffers**: off by default. When lines come faster than they can be read, Heidrun reads a count once it quiets down, such as "12 more messages in #linux", instead of every line. Mentions are always read.
  - **What's read**, kind by kind, in four groups. `/set speech_levels` knows them by irssi's level names. Mentions of you are always read, and a line that isn't read still shows in the chat.
    - **Messages read aloud**, all on by default: Channel messages, Private messages, Actions (written with `/me`), Channel notices (such as a channel's greeting as you join), Private notices (from people, and from services such as NickServ and ChanServ), CTCP replies, and File transfers and direct chats.
    - **Server lines read aloud**, all on by default: Server replies (WHOIS, the message of the day, and the rest), Server notices (the server's own, including an operator's server notices, which Server notices in Settings, Notifications reads short and kind by kind), Wallops, and Invitations.
    - **Heidrun's lines read aloud**: Heidrun's notices and errors, such as connecting and what went wrong, on by default; and Heidrun's notes, off by default: someone going away, logging in or changing their host, and what scripts echo. In a network's server buffer these notes count as notices, so it reads everything.
    - **Events read aloud**, all off by default: joins, parts, quits, nick changes, topic changes, kicks and mode changes.
- **Keep the screen on**: off by default, and shown whether or not Read messages aloud is on. **While reading aloud** keeps the screen on until a little after the last line Heidrun read should have been said, so it doesn't turn off during a long message or a run of them; **While Heidrun is open** keeps it on all the time Heidrun is on screen. Only while Heidrun is on screen, and it uses more battery.
- **Each buffer's own choice**: in a channel's or query's settings, or with `/chanset speech`, **Read aloud** can follow the app setting, read all messages, read only mentions (channels), or be off. So a busy channel can read only mentions while queries read everything.

#### Reading levels by command

`/set speech_levels` says which are read, by irssi's level names, and changes them:

- `/set speech_levels +JOINS +PARTS` reads joins and parts as well.
- `/set speech_levels -CRAP` stops reading server replies.
- `/set speech_levels ALL -MODES` reads everything but mode changes; `NONE` reads nothing but mentions.
- `/set speech_levels PUBLIC MSGS`, with no `+` or `-`, reads only what's named.
- `/set -default speech_levels` puts back how it started.

`EVENTS` stands for all seven events, a name works without its last S (`JOIN`), and irssi's other spellings work too: `CLIENTNOTICE`, `CLIENTERROR` and `DCCMSGS`.

| Setting | Name |
|---|---|
| Channel messages | `PUBLIC` |
| Private messages | `MSGS` |
| Actions | `ACTIONS` |
| Channel notices | `PUBNOTICES` |
| Private notices | `NOTICES` |
| CTCP replies | `CTCPS` |
| File transfers and direct chats | `DCC` |
| Server replies | `CRAP` |
| Server notices | `SNOTES` |
| Wallops | `WALLOPS` |
| Invitations | `INVITES` |
| Heidrun's notices and errors | `CLIENTNOTICES` |
| Heidrun's notes | `CLIENTCRAP` |
| Joins, Parts, Quits | `JOINS`, `PARTS`, `QUITS` |
| Nick changes, Topic changes | `NICKS`, `TOPICS` |
| Kicks, Mode changes | `KICKS`, `MODES` |

Connecting, connected and disconnected, such as "Connecting to Libera.Chat", are said wherever you are in Heidrun while it's open, so you know at once without the server buffer on screen. Connection alerts, such as a lost or restored connection, are spoken once, not repeated. They're spoken even with reading aloud off, and so are the results of a command you type, such as `/find` finding nothing.

### Messages from other buffers

- **Announce mentions from other buffers**: off by default. While Heidrun is open, mentions from buffers you aren't looking at are read, such as "In #rust, alice: hi", worded by the settings in How messages read, with their sound. So are invites, someone on your notify list coming online or going offline, and failed file transfers, when their buffer isn't on screen, and being kicked from a channel, always. Do not disturb holds them back.
- **Read private messages from other buffers**: off by default. While Heidrun is open, private messages and notices written to you from buffers you aren't looking at are read, such as "Privately, NickServ: …", notices as their reading level says, worded by the settings in How messages read, as a line in view is. Every line of a service's answer is read; with **Summarise busy buffers** on, a flood of them becomes a count. Notices play the notice sound either way. A private buffer opening where you aren't looking is always said, such as "New query with NickServ", unless the message that opened it was just read, as with this switch on.

### How messages read

These change what you hear when you swipe to a message, what a braille display shows, and what's read aloud.

- **Read order**: "Nick, then message" or "Message, then nick".
- **Read nicks before their role**: off by default. In the nicklist, each person is read with their nick first, then their role and whether they're away, as "Jeremiah, owner, away". Off, the role and away are read where your screen reader reads a control's state, which can be first.
- **Read the time**: before the message, after it, or **Don't read it**, in the format the chat shows it. The time is read only while **Show timestamps** is on, under Chat & Messages, so what you hear matches what's on screen. While it's off, this setting is greyed out and says so.
- **Strip brackets**: leaves out the brackets around the time and nick, and around a notice's sender, read as "NickServ: hi", in case your screen reader speaks punctuation. Event lines are read as shown, "* bob has joined" with its star, so your screen reader's punctuation setting decides what you hear.
- **Custom format (advanced)**: your own wording, using `{time}`, `{nick}` and `{message}`. For example, `{nick} says {message}`. Leave it empty to use the choices above.
- **Brief wording**: off by default. Shorter joins, parts and quits for a braille display and for speech: no user@host. The screen still shows it.
- **Also read with each message**: what a message says besides its time, nick and text, when you swipe to it, on a braille display and with the review keys. Each is a switch with a hint below it, and all start on:
  - **Operator**: "[oper]" before a message from an IRC operator.
  - **Bot**: "[bot]" before a message from a bot, as the server marks it.
  - **Encrypted or Off-the-Record**: how a message was encrypted, such as "[encrypted]" or "[Off-the-Record]".
  - **Display name**: the name someone chose besides their nick, after their message, such as "(Robert)", when the server shares one and it isn't just the nick again. The nick is always said.
  - **Read receipts**: "Read" after your message in a query once they've read it.
  - **Reactions**: who reacted with what, after the message.
  - **Place in the list, such as 37 of 400**: where the message is in the conversation.

  The screen still shows them all. Who relayed a message ("via" a bridge), "[not encrypted]" where a conversation is otherwise encrypted, Mentions you, Sending and Not delivered are always said. Anyone who had Brief wording on before keeps it, with Place in the list off.
- **Read aloud says these too**: off by default, so a new message is read aloud as its line, with how it was encrypted. On, it also says what's chosen under Also read with each message, such as "[bot]" first, except reactions and the place in the list.
- **Read units in full**: off by default. File transfer sizes, speeds and times are read as the screen shows them, such as "823 KB/s" and "4m 30s"; many speech engines say these in full already. If yours spells them out letter by letter, turn this on to hear "823 kilobytes per second" and "4 minutes, 30 seconds", and "avg" as "average".
- **Emoji in messages**: as the screen reader reads them, by default, which is every one. **Count repeats** reads a run of the same emoji once, with how many, such as "3 face with tears of joy", still named by your screen reader in your language; **Leave them out** skips them.

Messages that mention you are read with "Mentions you", and marked on screen with a bar down the left edge and the sender in bold.

### Spoken alerts

- **Someone typing**: off by default. When someone starts typing to you in a query while Heidrun is open, play a soft sound, say "alice is typing", or both. Only some servers and apps send typing notices. Each buffer, channels included, can choose its own in its settings or with `/chanset typing sound`. It needs **Show others' typing indicators** on, under Privacy, which lets typing notices through at all; channels stay off unless one is set, whatever this says.
- **Caps Lock check**: on by default. After a message of five or more letters sent all in capitals, Heidrun says "Sent in capitals. Is Caps Lock on?", so a message shouted by accident is caught.

**Scripts can speak**, in Settings, Extras, under Scripts, is on by default. It lets scripts say things such as "your turn" aloud, through your screen reader or Heidrun's voice, while Heidrun is open and Do not disturb is off, and only a few lines at a time. Turn it off to keep scripts quiet. See [Accessible scripts](scripting-for-screen-readers.md).

### Vision

- **High contrast**: switches to the high-contrast version of your light or dark theme, with full-strength text on pure black or white; every pairing is at least 7:1.
- **Easier-to-read font**: Atkinson Hyperlegible for the app and the chat, drawn so letters like I, l and 1 look different.
- **Bold chat text**.
- **Don't dim text**: descriptions, timestamps and unsent messages in the main text colour rather than a fainter one.
- **Shapes before nicks**: a shape such as ● or ▲ before each nick, the same for a nick every time, so people can be told apart without relying on colour. Screen readers don't read it.
- **Thicker focus outline**: a 4 dp outline with a contrasting inner ring round the control you're on, for keyboard and switch users.

Text size, themes and fonts are also in Settings, Appearance; text goes up to 200%. ASCII art can be zoomed by pinching with two fingers, up to four times, and scrolled sideways once zoomed; Zoom in, Zoom out and Reset zoom are also actions.

### Hearing

- **Captions for sounds**: off by default. A short caption at the top of the screen says what each sound is for, such as "Joins: alice"; it shows whether or not sounds are on. Screen readers don't read the captions, as speech and sounds already say these.
- **Camera light for mentions**: off by default. The camera light blinks twice when you're mentioned or sent a private message while Heidrun is open.
- **Flash for mentions**: off by default. A coloured frame shows round the screen for a moment when you're mentioned or sent a private message while Heidrun is open.

### Interaction

- **Larger touch targets**: off by default. Buttons, switches and other controls take touches over at least 56 dp instead of 48, and reply quotes and grouped joins are taller.
- **Read suggestions as you type**: on by default. When you pause typing a /command, @nick or :emoji, the first suggestion and how many there are are read out, such as "/join, 1 of 3".

**Swipe to reply**, in Settings, Chat & Messages, is off by default, so scrolling can't start a reply by accident. Turn it on to reply by swiping a message sideways; Reply is always in each message's actions.

With the phone's **Remove animations** on (Settings, Accessibility), Heidrun's scrolls jump instead of gliding, the message you jump to is highlighted steadily instead of flashing, and the mention flash appears and goes without fading. Short notices such as "Copied" stay on screen for about four seconds.

### Keyboard shortcuts

Settings, Keyboard, a page of its own, has the keyboard shortcuts. Each chat action's key can be changed: activate one, press the new keys, and Save; Reset goes back to the default and Turn off leaves it without a key. A key another action had moves to the new one. The modifier held with the number keys, for buffers 1 to 20 and for reading recent messages, can be Alt, Ctrl, Ctrl+Alt, Alt+Shift, Ctrl+Shift or off. **Reset all keyboard shortcuts** puts every default back. See [Keyboards](#keyboards) for the defaults.

## Sounds and vibration

Heidrun can play a short sound and a vibration for what happens in the buffer on screen: new messages, your own messages, actions, notices, private messages, mentions, highlight words, joins, parts, kicks, kicking someone yourself, quits, someone typing, and connecting and disconnecting. Being kicked, invites, file and chat offers, notices written to you, such as NickServ's, and people on your notify list coming online or going offline sound wherever you are in Heidrun; nick and topic changes only in the buffer on screen. Turn them on in Settings, In-app sounds, with **In-app sounds** and **In-app vibration**; each event's sound is listed there under a heading for its kind, with Play and Change, and a [sound theme](sound-themes.md) can change them all at once. Heidrun's own sounds, in irssi-sound's style, cover what it has none for, including being opped, deopped, voiced or devoiced, being banned or finding a channel locked, a netsplit, a knock, NickServ asking you to identify, logging in or failing to, and a new memo; these sound wherever you are. **Sounds for messages and events** chooses whose messages and events sound: the buffer on screen, the buffer you're in even in the background, or every buffer. With **Play sounds in the background** and Keep the connection alive on, the ones that play wherever you are, and mentions and private messages, play while Heidrun isn't on screen too, instead of notification sounds. Each event has its own sound switch with **Play** and **Change**, and its own vibrate switch with **Preview**, so something can vibrate without a sound or sound without vibrating. **Sound volume** set to Accessibility volume makes the sounds follow your screen reader's volume, and play even when your phone is on vibrate or silent.

A mention of your nick has irssi-sound's hilight sound; a highlight word has its own, two quick rising chirps, so you can tell which it was. While Heidrun is open, mentions and private messages in other buffers play the app's own sounds at the same volume too. While it isn't, their notifications follow Android's ringer and Do Not Disturb by default, as other apps' do; set **Notification sounds in the background**, under Notifications, to **At Heidrun's sound volume** to hear them at your screen reader's volume through silent mode and Do Not Disturb. Losing a connection, a failed login, being kicked or invited, your notify list and failed transfers notify while Heidrun isn't open. The sounds Android plays for notifications are separate from the in-app ones, and are changed in Notification categories, network by network; [Changing sounds](reference.md#changing-sounds) walks through it. The [settings reference](reference.md#how-sounds-and-notifications-work) explains it all.

The vibrations use textures TalkBack doesn't, so they stand out from its taps: a message is a knock, a mention two strong knocks and a thud, a highlight word two knocks and a rise, a private message a swirl and two knocks, a join a thud that settles, a part or kick a swell into a thud, and a quit a fall between two thuds. Every vibration follows its sound's notes: a tone or knock is a thud, a pluck a click, a run of plucks a swirl, a sweep a rise or a fall, and a note higher or lower than the last one rises or falls, so being opped rises and being deopped falls. With a screen reader on, Preview waits for its own tap to finish first.

## Do not disturb

Heidrun has a Do not disturb of its own, for when you want IRC quiet but your phone and screen reader as usual: in a meeting, at night, or while you read something else. It's separate from Android's Do not disturb, which still applies as well.

While it's on, Heidrun holds back:

- reading new messages aloud, reading mentions and private messages from other buffers, and saying a new query has opened,
- its sounds and vibrations, and someone typing,
- the flash and the camera light,
- repeat alerts.

Mention and private message notifications still appear, without sound or vibration, so you can catch up later; push notifications follow it too.

These still get through:

- connection alerts, such as a lost connection, and their sounds,
- errors,
- the results of commands you type, such as `/dnd` itself,
- private messages, if **Let private messages through** is on,
- anyone on your list of nicks let through.

Notifications from the nicks you let through are marked important, so if you add Heidrun's conversations with them to Android's priority conversations, they can come through Android's Do not disturb as well.

Turn it on and off:

- **By command:** `/dnd` turns it on until you turn it off, or off if it's on. `/dnd 30` is for 30 minutes, `/dnd 2h` two hours, `/dnd 1d` a day, and `/dnd until 14:30` until the clock next reads 14:30. `/dnd off` ends it. Add `-a`, as in `/dnd 30 -a`, to be marked away while it lasts.
- **From More actions:** **Turn on Do not disturb**, or **Turn off Do not disturb**, which works as `/dnd` alone.
- **In Settings, Notifications, Do not disturb:** the switch, read with when it ends.

Choose who gets through:

- `/dnd allow alice` lets alice through, and `/dnd deny alice` stops letting her. `/dnd list` says who's let through.
- In the nicklist, or by double-tapping a nick in the chat, **Let through Do not disturb**, or **Stop letting through Do not disturb**.
- In Settings, Notifications, Do not disturb, **Let these nicks through**, separated by commas.

Saying it's on or off is read aloud, and so is its ending at the time you chose: "Do not disturb is off." While it's on, the top bar says Do not disturb under the buffer's name. It stays on if Heidrun restarts, until it ends.

With **Set away while on**, in the same section, Heidrun marks you away on every network with the message "Do not disturb", and back when it ends. A network that connects meanwhile is marked away too. If you were already away, your own away message is left alone.

## Lists and buttons

- Each buffer in the buffer list, and each tab in the buffer bar, has **Close** in its actions menu, rather than a separate button after it.
- Each network in the buffer list is said as expanded or collapsed, and has **Expand** or **Collapse** in its actions menu to show or hide its conversations, rather than a separate button before it. Double-tapping it still opens the network's server buffer.
- Each person in the nicklist has **Open query**, **Whois** and **Mention** in its actions menu; double-tap for everything else.
- **Insert emoji** opens the emoji under the message field, where the keyboard was, with **Show keyboard** and **Delete** first, then Search emoji and the Skin tone drop-down beside it: None, as it starts, or one of five tones, named as your screen reader names them. The conversation and the message field are still there to explore while they show. The button becomes **Show keyboard**, which brings the keyboard back; Back, or touching the message field, closes the emoji too. Each emoji you choose is said as it goes in the field, such as "😀 added", and Delete says what it removed, such as "😀 deleted"; double tap and hold Delete to keep deleting. As you type, the matching emoji take the pages' place, and how many matched is read once you pause, or that none match.
- **Text formatting**, in the top bar, opens under the message field in the same way, with **Show keyboard**, its heading, **Clear all** and **Done** first, then the preview, the styles and the colour tabs, which stay put; only the colours below them scroll. The button is said as expanded while it shows, and pressing it again, Back or Done closes it; the conversation and the message field are still there to explore while it shows. Choosing a colour for selected text, from **Colour** in the field's text menu, closes it.
- Suggestions for a /command, an @nick or a :emoji show in a pop-up attached to the message field, just above it. TalkBack and SandFly say suggestions are available, with the gesture to reach them: swipe right from the field, or from the keyboard the gesture for the previous window. The keyboard stays up. With a contracted braille keyboard, a word reaches the field only once it's finished, so suggestions show for uncontracted braille and other keyboards.
- While suggestions show, the field has **Next suggestion**, **Previous suggestion** and **Use suggestion** in its actions, so you can choose one without leaving it. The one chosen is read out, such as "/join, 1 of 3". With **Read suggestions as you type** on, in Settings > Accessibility, Interaction, as it starts, the first and how many there are are read once you pause typing. In the row itself, each says its place, as 1 of 3. TalkBack doesn't switch to its Actions reading control by itself in a text field, so choose Actions, or use the TalkBack menu.
- Typing a second colon puts in the first emoji suggested, so `:heart:` becomes ❤️, without leaving the message field or a braille keyboard. With nothing suggested, the text stays as typed.

## Reordering

Networks can be dragged into a different order. With a screen reader, use the **Move up** and **Move down** actions instead, or **Move to top** and **Move to bottom** to go all the way, among the favourites or among the rest. They're on each network on the Networks screen, and on the drag handles in the buffer list.

The floating chat window has **Smaller** and **Larger** actions to resize it.

The dividers beside the side panes, in landscape and with the side nicklist in portrait, are named **Resize buffer list** and **Resize nicklist**. They adjust like a slider (in TalkBack, swipe up or down, or use the volume keys), and have **Wider** and **Narrower** actions.

## Keyboards

With a Bluetooth or USB keyboard, Heidrun's keys are irssi-style, held with Ctrl rather than Alt. Screen readers keep Alt for themselves (TalkBack's and SandFly's shortcut key is Alt unless you change it), so keys with Alt would never reach Heidrun; none of them claims Ctrl without its own key held.

| Key | What it does |
| --- | --- |
| Enter | Send the message. With a suggestion chosen with the arrows, use it instead. With **Send on Enter** off, in Settings > Keyboard, start a new line. On the on-screen keyboard, Enter starts a new line unless **On-screen keyboard's Enter sends** is on, in Settings > Keyboard, which makes it Send |
| Ctrl+Enter | Send the message, whether or not Enter does. Change it in Settings > Keyboard, as **Send message** |
| Shift+Enter | Start a new line in the message |
| Tab | While suggestions show, use the one chosen, or the first. Otherwise complete the nick you're typing; press again for the next match. With no match, Tab moves to the next control |
| Shift+Tab | Go back to the previous nick match |
| Escape | Hide the suggestions, cancel a reply, or leave the message field |
| Up arrow | While suggestions show, choose the previous one. Otherwise bring back the message you sent before |
| Down arrow | While suggestions show, choose the next one. Otherwise go forward again through the messages you sent |
| Ctrl+1 to Ctrl+0 | Go to buffer 1 to 10, in the order of the buffer list |
| Ctrl+Alt+1 to Ctrl+Alt+0 | Go to buffer 11 to 20 |
| Ctrl+N, Ctrl+Page Down, Ctrl+Tab | Next buffer |
| Ctrl+P, Ctrl+Page Up, Ctrl+Shift+Tab | Previous buffer |
| Ctrl+Shift+A | Next buffer with unread messages, mentions first |
| Ctrl+X | First buffer of the next network. With text selected, cuts it instead |
| Ctrl+G | Go to a buffer by name |
| Ctrl+Shift+1 to Ctrl+Shift+0 | Read the newest message, or the one 2 to 10 back |
| Ctrl+Shift+Up, Ctrl+Shift+Down | Read the previous or next message |
| Ctrl+Shift+Space | Read the same message again |
| Ctrl+Shift+C | Copy it, as "<nick> text" |
| Ctrl+Shift+N | Read the newest message |
| Ctrl+Space | Stop speaking |
| Ctrl+Shift+S | Say how many buffers are unread, and how many have mentions |
| Ctrl+J | Jump to the first unread message |
| Ctrl+Shift+K | Go to the oldest message kept |
| Ctrl+Shift+J | Jump to the newest message |
| Page Up, Page Down | Scroll long screens, and the messages a screen at a time |
| Ctrl+A, Ctrl+E | Move to the start or end of the message. Ctrl+A twice quickly selects all of it |
| Ctrl+U | Delete from the cursor back to the start |
| Ctrl+W | Delete the word before the cursor |
| Ctrl+B, Ctrl+K, Ctrl+-, Ctrl+O | Put in bold, a colour code, underline, or reset formatting |

Every key that isn't line editing can be changed in Settings, Keyboard, and Previous buffer with activity can be given a key there too. For irssi's own layout, set the number keys for buffers to Alt: Alt+1 to Alt+0, and Alt+Q to Alt+O for 11 to 19. That works best with your screen reader's key set to something other than Alt, such as Meta or Insert. irssi-style commands work too: `/window 3`, `/window goto rust`, `/window next`, `/window prev`, `/window list` and `/window close`, and the short forms `/w`, `/wc`, `/j` and `/q`.

The keys that can be changed are also in Android's keyboard shortcuts list: press Meta+/ (Search+/ on a Chromebook) to hear them, under Heidrun.

Up and Down only recall messages when the cursor is on the first line, so they still move the cursor in a message with several lines.

Links can be reached with the keyboard.

## Editing scripts

The script editor opens from **Edit** on a script, on the Scripts screen (Settings, Extras, then Manage under Scripts, or More actions, Scripts) or on its page in Browse scripts, and from **New script** for one of your own. It's a normal text field, so your screen reader's reading controls move through it by character, word or line. The keyboard doesn't autocorrect or capitalise, so code stays as you type it. **Tools** in the toolbar has the rest, and each has a keyboard shortcut:

| Tool | Shortcut | What it does |
| --- | --- | --- |
| Where am I | Ctrl+L | Says the line, the number of lines and the column |
| Read line | | Reads the line the cursor is on |
| Go to line | Ctrl+G | Moves to a line by number and reads it |
| Find | Ctrl+F | Opens Find. Next and Previous, or F3 and Shift+F3, move to each match, say "Match 2 of 5" and read its line |
| Undo, Redo | Ctrl+Z, Ctrl+Y | Undo and redo, a word or a line at a time |
| Wrap long lines | | On by default, so nothing hides off the edge |

Save, or Ctrl+S, keeps the editor open and says "Saved". If the script then fails to load, the error appears at the top with **Go to error**, which moves to the line it names. Leaving with unsaved changes asks first.

On the Scripts screen, a script that's a game has a **Game** badge, read as part of its row. To write scripts and screens that work well with a screen reader, see [Accessible scripts](scripting-for-screen-readers.md).

## Commands instead of menus

Almost everything in Heidrun's menus is also a slash command, which can be quicker than finding a button. For example `/join #channel`, `/whois nick`, `/find text` or `/close`. See [Commands](commands.md).
