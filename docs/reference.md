# Settings reference

Settings are grouped into categories, and the longer ones into sections with headings, so a screen reader's heading navigation moves between them. To see every category on one page, choose One page at the top of Settings instead of Categories; **Go to section**, at the top, jumps to any category, and the screen reader lands on its heading. Settings also has a search.

### Settings that depend on another

A switch that several settings belong to, such as **Read messages aloud** or **Auto-away**, has them directly below it, shown only while it's on. While it's off, it says "More settings appear below when this is on." Turning it on or off says "Its settings are shown below" or "Its settings are hidden", and the screen reader stays on the switch.

A setting that depends on just one or two others, or on one on another page, stays in its place, greyed out, saying why, such as "Turn on “Show timestamps”, under Chat & Messages, first." One that waits for a setting on another page has a **Go to** button under it that opens that page on the setting, so each setting is changed in one place.

Search finds settings that are hidden this way too, and says what to turn on first; choosing one goes to that switch.

## Accessibility

Eight groups: Voice, Read aloud, Messages from other buffers, How messages read, Spoken alerts, Vision, Hearing and Interaction. Keyboard shortcuts have a page of their own, [Keyboard](#keyboard). Each is described in [Using Heidrun with a screen reader](screen-readers.md#accessibility-settings). Also:

- **Keep the screen on**, under Read aloud: off by default. So the screen doesn't turn off during a long message or a run of them. **While reading aloud** keeps it on until about ten seconds after the last line Heidrun had read should have been said, reckoned from each line's length, as the screen reader doesn't say when it's done; **While Heidrun is open** keeps it on all the time Heidrun is on screen. Only while Heidrun is on screen, as Android allows, and it uses more battery.
- **Voice speed** and **Voice pitch**, under Voice: shown with Speak with set to Text-to-speech. Heidrun's own voice only, from 0.5 to 3 and 0.5 to 2, where 1 is normal; your screen reader keeps its own. Also `/ttsrate` and `/ttspitch`.
- **Caps Lock check**, under Spoken alerts: on by default. After a message of five or more letters sent all in capitals, Heidrun says "Sent in capitals. Is Caps Lock on?", so a message shouted by accident is caught.

## Keyboard

The keyboard shortcuts: which keys with the number keys go to buffers 1 to 20, and which read the last 1 to 10 messages, each action's own key, and **Reset all keyboard shortcuts**.

- **Send on Enter**, on to start with: Enter on a physical keyboard or braille display sends the message. Off, Enter starts a new line, and **Send message** (Ctrl+Enter, as it starts) sends. Shift+Enter starts a new line either way.
- **On-screen keyboard's Enter sends**, off to start with: the on-screen keyboard's Enter key becomes Send, and sends the message. Off, it starts a new line, and the Send button sends.
- **Page Up and Page Down move**: a whole screen (the default), a screen keeping a line in view, or half a screen. With a screen reader on, the line at the top is read once it's moved.
- **Go to the oldest message kept**, Ctrl+Shift+K to start with, loads the kept history back to its first line, as `/sb home` does; **Jump to the newest message**, Ctrl+Shift+J, is the other end.

## Notifications

### How sounds and notifications work

- **While Heidrun is open**, every sound is the app's own, at the **Sound volume** you choose: the buffer on screen, mentions, highlight words, private messages and notices to you in other buffers, and events such as joins, invites and connecting. A notification for another buffer appears silently, and the app plays its sound, vibration and caption instead.
- **While Heidrun isn't open**, alerts are Android notifications. Each kind has its own category in **Notification categories**, where you can change its sound, vibration and importance, or turn it off. By default they follow the phone's ringer and Do Not Disturb, like other apps.
- **The sounds** are irssi-sound's wherever it has one: messages, your own messages, actions, notices, private messages, joins, parts, quits, and the hilight sound, which Heidrun keeps for your nick. A **highlight word** has its own sound in the same style, two quick rising chirps, so you can tell them apart. Every other sound is Heidrun's own, made in irssi-sound's style from the same four textures: two triangle tones a step apart for arriving and leaving (connecting, disconnecting, file and chat offers); layered sweeps for something said or changed (nick and topic changes, typing, your status in a channel); plucked strings through a phaser for something for you (the notify list, invites, reactions, your account, memos); and noise knocks for the server or a shut door (being kicked or banned, a locked channel, a netsplit, a knock). irssi-sound's sounds are by Jeremiah Ticket and Storm Dragon.
- **Notification categories**: Mentions, Mentions (silent), for mentions notified without a sound, Highlight words and Private messages for each network, and under Events: Connection lost, Reconnected, Login failed, Kicked from a channel, Invites (with a Join button), Notify list online and offline, Reactions to you, and Transfer failed; File and chat offers; Errors, for networks where Notify on errors is on; and Server notices for IRC operators. Connection lost is said once when a connection you wanted drops, and Reconnected or Login failed replaces it; a disconnect you ask for doesn't notify. On a network where Notify on errors is on, a server ending the connection with an error comes under Errors, with the server's words, in place of Connection lost. Events notify only while Heidrun isn't open, since the app shows them while it is, except invites and server notices, which with While you're using Heidrun on notify while it's open too. A **Scripts** category holds what your scripts post with `notify`, which is posted while Heidrun is open too; see [Scripting](scripting.md).

### Changing sounds

Heidrun has two sets of sounds, changed in two places. Changing one doesn't change the other.

- **Notification sounds** play while Heidrun isn't on screen. Android keeps them, as it does for every app, so you can use any sound on your phone, including your own ringtones.
  1. In Settings, Notifications, under Sound, choose **Notification categories**. Android's notification settings for Heidrun open.
  2. Each network has its own **Mentions**, **Highlight words** and **Private messages**, listed under the network's name. Choose one.
  3. Choose **Sound** and pick a sound. Do the same for each network you want to change.
  Here you can also change vibration and importance, or turn a category off. Heidrun's **Play mention sound** and the other Play buttons play the sounds of the network you're in.
- **In-app sounds** play while Heidrun is open: the buffer on screen, joins, connecting, and mentions, private messages and notices to you in other buffers. Change them in Settings, In-app sounds, on each kind of event's page under Sounds for each event: each sound has **Change**, to use one of Android's sounds or an audio file instead, or to go back to Heidrun's.

An app can't change a notification category's sound once Android has it, so **Use the sound theme for notifications**, under Sound, makes the categories again with the in-app sounds.

### Do not disturb

Heidrun's own Do not disturb, at the top of Notifications. It's separate from Android's Do not disturb, which still applies. See [Do not disturb](alerts.md#do-not-disturb) for everything it does.

- **Do not disturb**: holds back Heidrun's own sounds, reading aloud, vibration, flashes and repeat alerts, and posts notifications without sound; push notifications follow it too. Connection alerts, errors and the results of commands you type still come through. The switch turns it on until you turn it off, and its description says when it ends. `/dnd 30`, `/dnd 2h` or `/dnd until 14:30` turn it on for a while. It stays on if Heidrun restarts.
- **Set away while on**: marks you away on every network with "Do not disturb" while it's on, and back when it ends. A network you were already away on keeps your own message. `/dnd -a` does it for one time.
- **Let private messages through**: private messages sound, vibrate and are read as usual.
- **Let these nicks through**: nicks whose messages come through as usual, separated by commas. Their notifications are marked important, so Android's priority conversations can let them through its own Do not disturb too. `/dnd allow nick` and `/dnd deny nick` change the list, and so does **Let through Do not disturb** on a person in the nicklist.

### Alerts

- **Show notifications**, **Mentions and highlight words** and **Private messages**, all on by default, choose what notifies you. A notice a person sends you counts as a private message, and its notification is that person's, whichever buffer the notice is shown in, so Reply answers them; one from a service such as NickServ, a bouncer such as ZNC's `*status`, the server, or a bot marked by the IRCv3 `bot` tag doesn't.
- **Reactions to your messages**: off by default. When someone reacts to something you wrote, a notification says so, in its own Reactions to you category, and while Heidrun is open the screen reader says it. Off, you still hear its sound in the app, as its switch in In-app sounds has it.
- **Repeat alerts**: Never by default. If a mention or private message stays unread, Heidrun alerts again every 2 minutes, up to the number of times you choose, while it isn't on screen. Reading, dismissing or muting the buffer stops the repeats, and a newer message starts the count again.
- **Pin a buffer** to the top of its network, after the server buffer: **Pin to top** in More actions or in Channel settings or Query settings, or `/pin`; **Unpin** or `/unpin` undoes it. A pinned buffer shows a pin, read as "Pinned". New pins go after the others; **Move pin up** and **Move pin down** in More actions, or `/pin up` and `/pin down`, change the order, which stays on this phone. With a screen reader, a buffer's actions in the buffer list also have them, named for the buffer: **Pin #heidrun**, **Move #heidrun up** and **Move #heidrun down**.
- **Mute a buffer** from **Channel settings** or **Query settings**, in More actions: Off, for 1 hour, 8 hours, 1 day or 1 week, or until you turn it back on. A notification's Mute for 1 hour does the first. A timed mute shows when it ends.
- **Announce what's playing**, in **Channel settings** or **Query settings**, or `/np auto`: with **Use now playing** on in Settings, Extras, says what's playing there when the track changes, through the Now playing format, as set under Now playing format in Settings, Extras; turning it on says the track playing now too, once it has played a while. Off by default.
- **Notify for every message**, in **Channel settings**: every message in that channel notifies, not only mentions, in its own Channel messages category with the message sound. Muting the channel still silences it.
- **Notify list**: on by default. A notification when someone on a network's notify list comes online or goes offline. Add people with `/notify nick`. It works on every server: by MONITOR where the server offers it, otherwise WATCH, otherwise by asking once a minute (ISON), so there someone may show as online up to a minute late.
- **Conversation bubbles**: on by default, on Android 11 and later. Message notifications can open the conversation as a floating bubble.
- **While you're using Heidrun**: on by default. Mentions and private messages in other buffers, and invites, notify you while Heidrun is open too, posted silently while the app plays the sound. Off, you only hear the sound until you leave the app.

Where an invite shows, and whether to join it, are under Invites in [Chat & Messages](#chat--messages).

### Sound

- **Notification categories** opens Android's settings for Heidrun, where each network's Mentions, Highlight words and Private messages have their own sound, vibration and importance; see [Changing sounds](#changing-sounds). They start with the same sounds as the app.
- **Use the sound theme for notifications**, under it, gives every notification category with a sound the in-app sound as you've set it, your sound theme and Changes included, after asking first. After you change a sound or choose another theme, a line under it says notifications still have the sounds from before, until you choose it again. Android doesn't let an app change a category's sound, so Heidrun makes each one again: it keeps importance, vibration, lights, badge, lock screen and Do Not Disturb, but anything else you set for it in Android's settings is reset. A sound file you chose may not play from a notification on every phone.
- **Sound for mentions and highlight words**, on by default, with **Play mention sound**, **Play highlight word sound** and **Play private message sound** to hear them as Android has them now, including a sound you chose for a category.
- **Sound in the open buffer**: on by default. A mention or private message in the buffer on screen doesn't notify you; this plays its sound anyway, and vibrates if that's on, even with in-app sounds off.
- **Notification sounds in the background**, for mentions, highlight words and private messages while Heidrun isn't on screen. **Like other apps**, the default: your ringer and Do Not Disturb decide. **At Heidrun's sound volume**: they play at the Sound volume set in In-app sounds, so with the accessibility or alarm volume you hear them on silent too. A category set to no sound stays quiet either way. If silent mode would keep a Play button quiet, a notice says how to hear it.

### Vibration

- **Vibrate for mentions and private messages**, off by default, with **Vibration strength** below it once it's on. They use the same patterns as the in-app vibrations, a thud, a rise and a fall for a mention and a swirl and a fall for a private message; **Preview mention** and **Preview private message** let you feel them.

### Highlights

- **Highlight on nick**: on by default. A message containing your nick counts as a mention.
- **Extra highlight words (one per line)**: other words that count as mentions. `/hilight` lists, adds and removes them by typing.

A reply to one of your messages counts as a mention too, with or without your nick in it, on servers that send replies (`+draft/reply`).

### Server notices

- **Server notices for IRC operators** opens a page of its own: what Heidrun does with each kind of server notice the server sends you, on UnrealIRCd, InspIRCd, Solanum (Libera, OFTC) and Ergo. The kinds are in four groups, each a page of its own, opened from a button under Each kind of notice that says how many of its kinds are shown, sound and notify; a screen reader's actions on the button switch the group's sounds or notifications on or off without opening it. People: someone connecting, someone leaving, nick changes and a whois on you; Operators: oper up, a failed oper attempt, oper override and rehash; Bans and kills: kills, bans (K-, G-, Z- and D-Lines and the like), bans removed and floods; Servers: netsplits and servers linking. The page starts with **Back to the usual**, **Read server notices shortened**, and **All sounds on** and **All sounds off**, and **All notifications on** and **All notifications off**, which change every kind at once. On a group's page, each kind is **Show and read aloud**, **Show only** or **Hide**; one that isn't hidden has its own **sound** and **notification** switches, and **Where** it shows: **Server buffer**, the default, **Server buffer and the one you're in**, or **Every buffer**. To start with, every kind is shown and read aloud and none notifies; people connecting, leaving and changing nick make no sound, and the rest do; **Back to the usual** puts that back. A notice is read as the server sends it, or with **Read server notices shortened** on, short, such as "Kill: spammer, by alice, Spamming" or "alice is now bob". A notification is in its own Server notices for IRC operators category, and with While you're using Heidrun on it notifies while Heidrun is open too. This is only in Heidrun: nothing is changed on the server, such as your snomasks, so your bouncer and other clients still get every notice. Reading aloud also needs Server notices on under Read aloud, in Accessibility, and notices not listed here are shown and read as before. On UnrealIRCd, Heidrun asks for `unrealircd.org/json-log`, which UnrealIRCd 6 gives operators by default, and tells each kind by the server's own name for it; elsewhere it goes by the words.

## In-app sounds

**Choose again**, at the top, opens the Sounds and speech screen from setup again: a set of sounds, vibration with them, what helps when they can't be heard, and speech.

Heidrun's own sounds and vibrations have a Settings category of their own.

- **In-app sounds**: off by default. Short sounds for messages and events, from your sound theme, played while Heidrun is open, from the buffers you choose, and with Play sounds in the background, while it isn't too. Once on, each kind has its own switch: new messages, messages you send, actions, your actions, notices, your notices, private messages, your private messages, mentions, highlight words, joins, parts, kicks, kicking someone yourself, quits, someone typing, your notify list coming online and going offline, invites, being kicked, file and chat offers, nick changes, topic changes, connected and disconnected, reactions to you and your reactions. Being kicked, invites, offers and your notify list sound wherever you are in Heidrun; nick and topic changes, like joins, in the buffers Sounds for messages and events chooses. Joins, parts and quits sound only when their line is shown, so hidden or smart-filtered ones stay quiet. An operator's server notices have four sounds, as Server notices for IRC operators, in Settings, Notifications, turns them on kind by kind: someone connecting, someone leaving, trouble (a kill, a ban, a flood or a failed oper attempt), and the rest; a netsplit has the netsplit sound. They sound wherever you are in Heidrun.
- **Sound volume**: **Notification volume** by default. Which of Android's volumes Heidrun's sounds use, shown with In-app sounds off too, since Sound in the open buffer and notification sounds at Heidrun's sound volume use it. It's the base volume for Heidrun's sounds, which App volume below turns down from. It decides both the volume control and when they stay quiet:
  - **Notification volume**: quiet when the phone is on vibrate or silent, or in Do Not Disturb.
  - **Media volume**: plays on vibrate or silent.
  - **Accessibility volume**: your screen reader's volume, so one control sets both. Plays on vibrate or silent, and in Do Not Disturb.
  - **Alarm volume**: plays on silent and usually in Do Not Disturb. It can be loud.
- **App volume**: 50% by default. Turns down only Heidrun's sounds, not anything else on the volume chosen above. That volume is the most they can be: at 100% they play as loud as it, at 50% half as loud. To make them louder, turn that volume up on your phone. With Accessibility volume, for example, turning App volume down makes Heidrun's sounds quieter while your screen reader's speech stays as it was. The sounds are all the same loudness.
- **Sounds for messages and events**, shown with In-app sounds on: which buffers' messages, actions, joins, parts, quits, kicks, and nick and topic changes make their sound. **The buffer on screen**, the default; **The buffer you're in, even in the background**; or **Every buffer**. A muted buffer stays quiet unless it's on screen, and a mention or private message elsewhere sounds once, with its alert.
- **Play sounds for hidden events**: off by default, shown with In-app sounds on. A join, part, quit, nick change or kick that's hidden, by the Hide switches in Chat & Messages or a channel's own, or held back by the smart filter, makes no sound either; on, it still does, from the buffers chosen above. Someone whose events you ignore stays quiet either way.
- **Play sounds in the background**: off by default, and greyed out until Keep the connection alive, under Connection, is on, with **Go to “Keep the connection alive”** under it. In-app sounds play while Heidrun isn't on screen too, instead of notification sounds, on the same Sound channel: mentions, private messages, notices to you, invites, being kicked, your notify list, and connecting and disconnecting. The buffer you're in, or every buffer, sounds too if Sounds for messages and events says so, and notifications still vibrate as Android has them set. Android 17 lets an app play sound in the background only from a foreground service started while it was open, so after the phone restarts they wait until you've opened Heidrun once.
- **When Android's Do Not Disturb is on**, shown with Play sounds in the background, greyed out until it's on: what Heidrun's sounds in the background do while your phone's Do Not Disturb, or a mode such as Sleep, is on. **Follow it**, the default: they stay quiet, unless you've let Heidrun through Do Not Disturb in Android's settings. **Play anyway**: they play through it. Heidrun's own Do not disturb silences them either way, and the debug report's Sounds line says why they're quiet.
- **Sound theme**, shown with In-app sounds on, sets all the in-app sounds at once: Heidrun's own, **Heidrun, by Heidrun contributors**, or one you've added, each shown by its name and author. Under it are the theme's description and how many of the sounds it has; the rest are Heidrun's. **Add a theme** adds one from a zip of sounds named after events, such as `join.wav` or `netsplit.wav`, with a `theme.txt` giving its name and author, and chooses it; adding one with the same name and author again replaces it. **Remove this theme**, for one you've added, deletes it after asking. A backup keeps which theme you chose, but not its sounds. [Making a sound theme](sound-themes.md) shows how to make one.
- **All sounds on** and **All sounds off**, shown with In-app sounds on, set every event's sound switch at once and say what they did.
- **In-app vibration**: off by default. A different vibration for each kind of event, with or without its sound, each with its own switch. Once it's on, **All vibrations on** and **All vibrations off** set every event's vibration switch at once, and **Vibration type**, Haptic effects by default, and **Vibration strength**, Medium by default, set how they feel: **Haptic effects** uses your phone's own thuds, clicks, swirls, rises and falls where it has them, and pulses where it doesn't; **Pulses** is short pulses of different strengths, for a phone without those effects; **On and off** is for a simple motor that can only buzz, with each pulse at least 40 ms and 60 ms apart so they can be told apart. No two events' vibrations share a shape, and each follows its sound: notice is four quick clicks, like its machine-gun bursts, and a quit two thuds and a fall. **Vibrate even on silent**, off by default, keeps them on in silent mode. They use textures TalkBack doesn't (thuds, swirls, rises and falls), so they stand out from its taps: a message is a rise, a mention a thud, a rise and a fall, a private message a swirl and a fall, a join a knock and a rise, a part a knock and a fall, a kick a knock, a fall and two thuds, a reaction to you two knocks, and your own reaction one. With a screen reader on, an event's Preview waits for its tap to finish first.
- **Sounds for each event**, shown with In-app sounds or In-app vibration on: a button for each kind of event, saying how many of its sounds and vibrations are on, that opens a page of its own: Messages; Private messages and mentions; Channel events; Your place in a channel; Services, your account and encryption; Connection; Notify list and files; and Server notices and wallops. A screen reader's actions on a kind's button switch all its sounds or vibrations on or off without opening it. Its page has its own All sounds on and off and All vibrations on and off, then each event, with its sound switch, its vibration switch, **Preview**, which plays what its switches have on, its sound, its vibration or both, or both while both are off, and **Change**, to use one of Android's sounds or an audio file of your own over the theme's, or **The theme's sound** to go back to it. Preview and Change's choices are also actions on each switch. Each kind of server notice also has its own sound switch in Server notices for IRC operators, under Notifications, and plays only with both on; its page says so, with a button that goes there. Besides irssi-sound's, Heidrun has its own, in irssi-sound's style: being made an operator or given voice, and losing either; being banned from a channel, or a channel needing a key or an invite; a netsplit, once for its many quits; someone knocking on a channel; NickServ asking you to identify, logging in to your account (by SASL or NickServ), or the login failing; a new memo from MemoServ; and an operator's server notices: a burst of noise, as the server's notice, then join's or part's two tones as someone connects or leaves, a quick volley ending in a slam for trouble, and a sweep up for the rest. Off until you turn them on, also in irssi-sound's style: wallops; a connection failing, once until it connects; a message the server refused; someone you message being away; a CTCP request; a file transfer finishing or failing; Off-the-Record starting or ending; and lag going over 5 seconds, and back under 2.

## Chat & Messages

### Colours

- **Colourise nicks** and **Show nick icons**: both on by default.
- **My nick colour**: Auto, by default, or a colour you pick, with Reset to go back to Auto.
- **Enable mIRC colours** and **Enable ANSI colours**: on by default. Show the colours people use in their messages.
- **Shrink ASCII/ANSI art**: on by default. Fits text art on screen.
- **Coloured channel events**: on by default.

### Messages

- **Channel events**: a chip for each kind of event, Joins, Parts, Quits, Nick changes, Topic changes, Kicks and Mode changes, selected while it's shown; all are shown to start with. **Hide all** or **Show all** changes every one at once. Your own nick changes and kicks against you are always shown. **Smart filter**, off by default, shows joins, parts, quits and nick changes only for people who spoke recently, within **Spoke within the last** so many minutes, 10 by default. If someone speaks soon after joining, their join is shown then. Below them, **Hide hostnames in join/part/quit messages**, **Hide topic on entry** and **Hide away/back messages**, all off by default. **Show away messages once**, on by default: the server sends someone's away message with each message you send them, and it's shown the first time, then again only when it changes or they've been back. A /whois always shows it. A channel can have its own choice in **Channel settings**: **Same as Settings**, or **Custom for this channel**.
- **Group joins, parts and quits**: off by default. Three or more in a row show as one line, such as "3 joined, 1 left"; activate it to show each one.
- **Fold long messages**: on by default. A message of more than 8 lines shows its first 8 with Show more; it's always read in full.
- **Fold netsplits into one line**: off by default. A netsplit's quits show as one line naming everyone and the two servers, and the joins when they rejoin; member lists update either way.
- **Open buffers at the first unread message**: off by default. A buffer with unread messages opens at the first of them instead of the newest. Jump to unread does the same at any time.
- **Swipe to reply**: off by default, so scrolling can't start a reply by accident. Reply is always in each message's actions.
- **Name who you're replying to**: on by default. Replies are an IRCv3 feature, and clients without it show only the line. So in a channel, a reply starts with the nick it answers, such as "alice: ", and everyone sees who it's for. Not in private messages, or when you've started with their nick yourself.
- **Quote the message where replies aren't supported**: off by default. On a server that can't link a reply to the message it answers, what you send starts with the start of that message, such as "alice: (are you around…) - yes", so others can tell what you answered. Off, it's sent as you typed it, after the nick when the setting above is on.
- **Collect links**: off by default. Keeps the links people post, on every network, in a **Links** list, opened from More actions or with `/urls`. The newest 200 are kept, newest first, until Heidrun closes; a link posted again moves back to the top. Links in encrypted buffers are kept only while **Keep encrypted messages**, in Settings, History and logs, is on. See [The Links list](screen-readers.md#the-links-list).
- **Include your own links**: off by default, and greyed out until Collect links is on. Keeps the links you post too.
- **Close the buffer when you part**: off by default, so a channel you leave with `/part` or `/leave` stays in the list to read back or rejoin. On, it closes, and its history goes as **When you close a conversation, its history** says, under [Kept history](#kept-history). Being kicked never closes it.
- **Channel modes apart in the channel list**: off by default, so a channel's topic in the channel list is as the server sends it, with any modes it puts before it, such as `[+nt]` on UnrealIRCd. On, the modes are shown after the topic, on their own, as "Modes: +nt".
- **/names layout**: Columns by default. Sets how `/names` lists a channel's people: **Columns**, as many as fit across the chat; **Columns, smaller to fit**, in smaller text, down to three quarters of the size, when that fits more columns; or **One line**, every nick on one line that wraps, such as `@carol +dave bob`.

### Invites

- **Where invites show**: an invite to a channel always shows in the server buffer. **Server buffer and the one you're in**, the default, shows it in the buffer you're in too; **Server buffer** shows it only there; **Every buffer** shows it in every buffer of its network.
- **Auto-join on invite**: off by default, as anyone can invite you anywhere. Joins a channel as soon as you're invited, without asking. Not for invites you ignore.
- **Ask to join**: off by default. While Heidrun is open, an invite asks whether to join, with **Join** and **Ignore**. Ignore only closes it: IRC doesn't tell the person who invited you. You can also ignore their further invites, and undo that in the ignore list.

### From the server

What the server tells everyone, as opposed to the server notices for IRC operators, which have a page of their own under Notifications. Its errors and wallops always show in the server buffer, and each is read aloud where it shows, in the buffer on screen.

- **Hide MOTD on connect**: off by default. Hides the server's message of the day.
- **Show what the server supports (005)**: off by default. Shows the lines a server sends as you connect saying what it supports, its 005 lines, in the server buffer as it sends them, such as `CHANTYPES=# PREFIX=(ov)@+ NETWORK=Libera.Chat are supported by this server`.

- **Where errors show**: errors such as Unknown command. **Server buffer and the one you're in**, the default, shows one in the buffer you're in too, so you hear it where you typed what it's about; **Server buffer** shows it only there; **Every buffer** shows it in every buffer of its network.
- **Where channel errors show**: errors about a channel, such as You're not channel operator, No such channel, Cannot send to channel, They aren't on that channel, and They're already on it. **Server buffer, the one you're in, and the channel**, the default, shows one where you are and in that channel too, when it's open; **Server buffer and the channel** shows it in the channel only; and as above, **Server buffer**, **Server buffer and the one you're in**, or **Every buffer**.
- **Where wallops show**: messages to everyone with user mode +w, and operators' WALLOPS, GLOBOPS and LOCOPS. **Server buffer**, the default, **Server buffer and the one you're in**, or **Every buffer**.

### Time and nicks

- **Show timestamps**: on by default. These show below it while it's on:
  - **Show the server's time**: off by default, so a new message shows when it arrived by your phone's clock, and a server whose clock is off doesn't put others' messages out of step with yours. On, every message shows the time the server gave it, yours from its echo. Messages played back from history show the server's time either way. Read aloud uses the same time.
  - **Time format**: as the phone does (the default), following Android's 12- or 24-hour clock; 24-hour; 12-hour; or Custom, with **Custom format**, a Java date pattern such as `HH:mm:ss` or `h:mm a`. Each choice says how 2:05 PM looks in it, and all but Custom have **Show seconds**, on by default.
- **Day changes**: where the day changes between two lines, a heading that says Today, Yesterday or the date (the default); or a line, "Day changed to 30 Nov 2026", with the time in front as the chat shows it; or **Not shown**. Either heading is one a screen reader can move by. The time is read aloud only while Show timestamps is on, in the format shown, before or after the message, or not at all, as **Read the time** says; that setting is under Accessibility, greyed out while timestamps aren't shown.
- **Timestamp brackets**, square by default, and **Timestamp colour**, the same as the message by default: shown while Show timestamps is on.
- **Show the time only when it changes**: off by default, shown while Show timestamps is on. A line at the same time as the one before it, as the time is shown, leaves the time blank, in its place, so the lines stay lined up. What's read aloud doesn't change.
- **Nick brackets**: angle brackets by default. A preview below shows how a line looks.

### Long pastes

- **Ask before sending long pastes**: on by default. Asks what to do when a message would go out as many lines: send them, join them into one line, or upload them as a paste. A paste that starts with a command, such as /quit, is held too, before the command runs, and Send lines sends that line as text.
- **Ask above this many lines**: 5 by default, from 1 to 50. Greyed out while the setting above is off.
- **Paste service**: where pastes are uploaded. The default is pastebin.cloud. It must be an https:// address. Left blank, pastes go to the network's own upload service, where it has one, and never on a network that uses a proxy.

## Appearance

**Choose again**, at the top, opens the Look and feel screen from setup again: the theme, fonts and size, and how chat looks, with sample lines drawn as you choose.

### Language and theme

- **Language**: Heidrun's language, or System to follow your phone.
- **Theme**: Dark, the default, Light, Matrix, Terminal, High contrast dark, High contrast light, or System default. The high-contrast themes put full-strength text on pure black or white, with one strong colour and an outline round every control; every pairing is at least 7:1.
- **Accent colour**: one of several colours, Wallpaper colours (Android 12 and later), or Custom. Not shown with the Matrix, Terminal or high-contrast themes, which have their own.

### Text

- **App font**, Open Sans by default, and **Chat font**, Monospace by default: Open Sans, Inter, Monospace, Atkinson Hyperlegible, or a font file of your own. Atkinson Hyperlegible, from the Braille Institute, draws easily confused letters (I, l and 1; O and 0; b, d, p and q) so they're told apart at a glance. **Chat font style** sets regular, bold, italic or bold italic.
- **Font size**: the size of chat text, from 60% to 200%, 100% by default. Reset to 100% puts it back.
- **Chat line spacing**: Tight, Normal, the default, or Relaxed. The space between one message and the next.
- **Font line height**: Tight, Normal, the default, or Relaxed. The space between the lines of one long message.
- **Nicklist text size**: makes the nicklist's text larger or smaller; widening the nicklist still enlarges it too.

### Layout

- **Compact mode**: off by default. A slimmer top bar, with smaller buttons and title, for more room for messages. Buttons still take touches over the usual area.
- **Network tabs**: off by default. The buffer list shows one network at a time, picked from tabs along the top, instead of every network in one long list. A screen reader reads each tab as its name, its connection and any unread messages.
- **Buffer bar above the message box**: off by default. Switch networks and buffers from a bar just above where you type, in place of the menu button and the buffer list.
- **Show topic bar**: on by default.
- **Landscape layout**: **Show buffer list by default** and **Show nicklist by default**, both on by default. **Buffer list width** and **Nicklist width** set how wide each pane is, as a share of the screen, the same as dragging the divider beside it.
- **Portrait layout**: **Side pane nicklist**, on by default, shows the nicklist as a side pane instead of a popup, and **Nicklist width** sets how wide it is.

## Connection

### Messages you send

- **Quit message** and **Part message**: sent when you leave a network or a channel without giving a reason, with `/quit`, `/part`, closing a channel or leaving Heidrun. The quit message starts as one naming Heidrun with a link to its website, and the part message as "Leaving". Both take [variables](#variables), such as `$J` or `$model`. Through ZNC, a quit only detaches Heidrun from the bouncer, which stays on the network, so nobody there sees it; ZNC's own quit message, in its network settings, is what's shown when ZNC leaves. Networks running Solanum, such as Libera, show "Client Quit" instead of your message if you quit within five minutes of connecting.

### Connection

- **Keep the connection alive**: on by default. Keeps Heidrun connected in the background, with a notification while it runs. Turning it on offers to let Heidrun run unrestricted by battery optimisation. Turning it off turns Reconnect after device restart off too.
- **Show connection status notification**: on by default.
- **Connect when Heidrun starts**: on by default. When you open Heidrun, it connects the networks set to connect automatically. Off, you connect them yourself; Reconnect after device restart still connects them after a restart.
- **Reconnect after device restart**: off by default. Reconnects networks marked auto-connect after your phone restarts, without opening the app. Greyed out until Keep the connection alive is on. **Wait for Wi-Fi**, off by default and greyed out until both are on, holds the connection until Wi-Fi is up instead of connecting over mobile data.
- **Auto-reconnect**: on by default. Retries when the connection drops. **Reconnect interval (seconds)**, 10 by default, from 5 to 600, sets how long it waits: the first retry is at once, the next after twice the interval, and each after that twice as long as the one before, up to 3 minutes, or up to the interval if you set it longer. It's greyed out while Auto-reconnect is off. A network that has never connected stops trying when its host can't be found or refuses the connection, as its host or port is likely wrong; once it has connected, it keeps trying, until you change its host or port.
- **Rejoin on kick**: off by default. Rejoins a channel after you're kicked. A second kick from the same channel within 60 seconds isn't rejoined.
- **Regain primary nick**: off by default. If your nick was taken when you connected, keeps trying to get it back: at once when whoever has it quits or changes nick, and every 30 seconds until then, without messages for each try. It stops when you change nick yourself, or when the server won't let you change nick, as while you're banned on a channel. NickServ isn't asked; to free your nick from an old session, use `/ns GHOST nick` or `/ns RECOVER nick`, depending on the network's services. Not through a bouncer, which keeps the nick itself.
- **Auto-away**: off by default. Marks you away after Heidrun has been in the background for a while, and back when you return. An away status you set yourself is left alone. Once it's on, these show below it: **Minutes in the background**, 10 by default, from 1 to 240; **Away message**, "Away (auto)" when left blank, which takes [variables](#variables); and **Also on bouncer connections**, off by default, because a bouncer usually marks you away itself.

### Push and bouncers

- **Push notifications**: off by default. Lets servers that support it deliver messages through a push app, such as ntfy, so you can be notified without keeping a connection open. Without a push app installed, the switch is off and says one is needed. Once it's on, these show below it, and with more than one push app installed, a button for each, the one in use marked so:
  - **Show message text in ZNC push**: off by default. ZNC's push isn't encrypted, so with this on the message text passes your push server, such as ntfy, where whoever runs it can read it. Turn it on only for a push server you trust or run yourself. After changing it, choose **Set up push notifications** in the ZNC network's settings again. soju's and Ergo's pushes are encrypted and always show the text.
  - **Message length in ZNC push (characters)**: greyed out until the message text is on. How much of a message ZNC sends, 300 characters by default, from 50 to 1000. Choose Set up push notifications again after changing it.
  - **Load ZNC's push module without asking**: off by default. Heidrun asks before loading ZNC's push module on your ZNC; with this on, it loads it without asking. See [Push notifications through ZNC](znc-push.md).
- **Load ZNC's controlpanel module without asking**: off by default. Heidrun uses ZNC's controlpanel module to add, change and delete networks and servers; when it isn't loaded, Heidrun asks before loading it, with **Don't ask again**. With this on, it loads it without asking.

## Extras

What Heidrun does beyond chatting.

### System info

- **System info (/sysinfo)** opens a page of its own. **Use system info**, at its top, is off to start with: off, `/sysinfo` says it's off and sends nothing, `$sysinfo` and the phone's [variables](#variables), such as `$model` or `$battery`, are empty, `/sysinfo` isn't suggested as you type, and the page has only that switch. On, it has **Back to the usual parts**, **How it's written**, and under Parts, a button for each group of parts, saying how many of its parts are on: **Parts that reveal little**, **Parts that reveal more** and **Parts that say who or where you are**. Each opens a page with a switch for each of its parts, in the order `/sysinfo` sends them, and its own all on and all off: **All parts on** and **All parts off** for those that reveal little, **All revealing parts on** and **All revealing parts off** for those that reveal more, and **All of these on** and **All of these off** for those that say who or where you are, so turning on one group leaves the others alone. A screen reader's actions on a group's button do the same without opening it. **How it's written**, above the Parts buttons, sets how values are sent, each choice's default first: **Sizes** in GB counted in 1024s, in 1000s as Android's Settings shows storage, or GiB; **Decimal places**, 1, or 0 or 2; **Memory and storage** as total, used and free with percentages, total, used and free, or the total only; **Time since restart** as "2d 3h 4m 5s", without the seconds, or in words; **Temperature** in °C or °F; and **Between parts**, commas, bars or bullets. Under each switch, and read with it, is what that part sends from your phone, such as "Sends: Cameras: back 50 MP, back 12 MP, front 10 MP", so you know before turning it on. The usual ones are on to start with: Heidrun's version, phone and Android version, processor, memory with any swap and whether the phone is low on it, storage with any SD card or USB storage, graphics, and time since restart. Off until you turn them on, also under Parts that reveal little: battery charge, battery health, temperature and cycles, battery saver and heat, with how near the phone is to slowing itself for heat, charging: from what, voltage, watts and time to full, chip, processor speed, OpenGL ES and Vulkan with its version, video formats decoded and encoded in hardware, the Widevine DRM level and HDCP, resolution, the refresh rates offered and density, screen size, HDR types, wide colour, brightness, dark mode, text size and how long the screen waits before turning off, how many screens and each one's size, resolution and top refresh rate (from Android 16 QPR2 a flip or fold phone's other screen too, while it's off), whether the phone folds and how, brand, board and hardware, NFC, fingerprint, UWB, dual SIM, spatial or low-latency audio and other hardware, number of sensors, cameras and their megapixels, the vibration motor and how many of its eight effects it plays, One UI version on a Samsung, or HyperOS, MIUI, ColorOS, EMUI or vivo's own on those phones, security patch, Google Play system update, kernel, WebView version, performance class and extension level, time awake since restart, data used since restart by the phone and by Heidrun, how many times the phone has started, Heidrun's build, running time, networks and channels, the memory, CPU time, logs and scripts Heidrun is using, and media, ring, notification and accessibility volume. Under **Parts that reveal more**, also off until chosen: how you're online, metered and link speed, the server of the network it's sent on with its encryption, a bouncer seen and lag, the Wi-Fi standard, band, link speed and security (never the network's name), screen reader, accessibility features and tools (such as Voice Access), automation apps (such as Tasker), other services using accessibility (such as Phone Link), where sound plays now (speaker, wired, Bluetooth, USB or a hearing aid, by kind, never by name; a device connected but not playing, such as a hands-free link for calls, isn't said), keyboards attached such as a braille display's keys, the keyboard you type with, mice, game controllers and styluses attached, airplane mode, Bluetooth, NFC, location, Do Not Disturb, sound, data saver and automatic time, languages, clock, temperature unit and first day of the week, screen lock, encryption and StrongBox, developer options with USB and wireless debugging, build number and bootloader, and baseband version. Under **Parts that say who or where you are**, off until each is chosen: time zone, mobile carrier with the SIM's and network's country, roaming and signal, **Private IP addresses**, those only your own network reaches, such as 192.168.x.x, **Public IP addresses**, those reachable from the internet, usually IPv6 (the public IPv4 address a router or carrier shows isn't known to the phone), Private DNS and the DNS servers, which often name your internet provider, and the device name the phone was given in its settings, which is often its owner's. None needs a permission. `/sysinfo` with a part's name sends just that one, and `/sysinfo safe` the parts you have on without any that reveal more; each part is a [variable](#variables) too.

### Now playing

- **Use now playing**, off to start with: off, `/np` says it's off and sends nothing, its [variables](#variables), such as `$track`, are empty, buffers set to **Announce what's playing** say nothing, though each keeps its choice for when it's back on, `/np` isn't suggested as you type, and the rest of Now playing is hidden.
- **Now playing format (/np)**: what `/np` sends. `{track}` is artist - title; the other parts are `{title}`, `{artist}`, `{album}`, `{albumartist}`, `{genre}`, `{year}`, `{tracknumber}`, `{disc}`, `{composer}`, `{show}` (often a podcast's name), `{length}`, `{position}`, `{remaining}`, `{progress}` (such as 1:23/3:45), `{state}`, `{speed}`, `{player}` (the app playing it), `{output}` (where it's heard, such as headphones by name), `{volume}` and `{link}` (a Spotify or YouTube link, where the player gives one). A part the player doesn't give is left out, with its brackets. Start with `/me` to send it as an action. Blank uses `/me is listening to {track}`. Each part is a [variable](#variables) too, `$playstate` for `{state}`.
- **Announce once it has played**, Right away or 15 seconds to 2 minutes, and **At most once every**, Every track or 1 to 15 minutes: for buffers set to **Announce what's playing**, in their settings or with `/np auto`. What's playing is said there through the format when the track changes, after it has played 30 seconds by default, so one you skip isn't, never twice running or while paused, and in each buffer at most once every 3 minutes by default.

### Scripts

- **Scripts**: loads and manages `.hex` scripts. See [Scripting](scripting.md).
- **Let scripts load images**: off by default. Lets scripts show pictures from the internet, such as playing cards, so the sites they come from see your IP address. Not from an address on your phone or home network, and none while a network that uses a proxy is connected.
- **Scripts can speak**: on by default. A script's `speak` is said through your screen reader or Heidrun's voice, for a spoken cue such as "your turn", a few lines at a time at most, while Heidrun is open and Do not disturb is off. See [Accessible scripts](scripting-for-screen-readers.md).
- **Scripts can read encrypted messages**: off by default; Heidrun installed before version 1.9.9 keeps it as it was, which is on unless you turned it off. On, scripts see encrypted channels and queries as you do, so a script such as translate works there too. Off, they see none of the messages you send or receive there, so none can copy them elsewhere. Commands still reach scripts. See [Encryption](encryption.md#scripts-and-encrypted-buffers).

### Troubleshooting

- **Raw protocol log**: off by default. Shows every line sent and received in a Raw buffer for each network. Passwords are hidden. Useful for reporting problems.


## Aliases

Its own page in Settings. **Add an alias**, at the top, opens a page with the alias's name and the command it runs, and **Save**. Each alias is a button, read as its name and command, that opens its page, where it can be changed, or taken away with **Remove**, last.

Your own slash commands. Give each one a name, without the `/`, and the command it runs, also without the `/`. You can also manage them with `/alias`. The command can use `$1` to `$9` for the words after it, `$2-` for the second word on, `$*` for all of them and `$$` for a dollar sign, `$chan` or `$channel` for the buffer you're in, `$net` or `$network` for the network, `$server` for the server's address, `$nick` or `$me` for your nick, and the [variables](#variables), such as `$model`. A command that uses none of the words gets what you typed added after it. Heidrun starts with some aliases of its own; see [Default aliases](commands.md#default-aliases).

## Privacy

- **Ignore list**: hides messages and DCC offers from the nicks you choose, per network. On servers that offer SILENCE (UnrealIRCd, InspIRCd, Hybrid and others), anyone you ignore completely in private, as `/ignore` does by default, is also blocked on the server, so their private messages, notices and invites never reach your phone at all. If the server's list is full, the rest are ignored on your phone only.
- **Review permissions**: opens the permissions screen again, with what each permission is for: notifications, staying connected, devices on your network, now playing and the floating window.
- **Ask before opening IRC links**: on by default. An `irc://` or `ircs://` link from a web page or another app asks before it connects to a saved network or joins a channel.
- **Read FiSH messages in the older ECB mode**: off by default. FiSH's ECB mode shows when parts of a message repeat and can't tell if they were swapped, so such messages are shown as refused, with a line saying so in their place. Heidrun always sends the safer CBC mode; turn this on only for someone whose client can't send CBC.
- **Off-the-Record from someone new**: Ask by default. What happens when someone whose fingerprint you haven't checked or verified on that network asks for an Off-the-Record conversation. **Ask** sends nothing back and says in your private conversation with them that they asked, with **Accept Off-the-Record** among that line's actions; **Answer automatically** starts it at once; **Don't answer** sends nothing back and shows what they sent. Answering tells them you use Off-the-Record and gives them your key. Someone you've verified is always answered. See [Encryption](encryption.md#off-the-record-otr-for-queries-with-other-clients).
- **Send typing indicators**: lets others see when you're typing. Off by default.
- **Show others' typing indicators**: on by default. Shows when someone else is typing in a channel or query.
  On BitlBee, which says so as it connects, directly or through ZNC, typing works with your IM contacts too, as BitlBee's own `TYPING` messages, both ways, once BitlBee is set to send them: `/bitlbee set typing_notice true`, then `/bitlbee save`. A contact who has typed something and stopped shows as pausing.
- **Read receipts**: off by default. In queries, lets people know when you've read their messages, and shows when they've read yours. Shared with HexDroid, it works only when you both use Heidrun or HexDroid with this on; other clients ignore it. It isn't an IRC standard: Heidrun sends a hidden message (a TAGMSG with the `+hexdroid.org/read` tag, naming the newest message you've seen) once you're looking at the newest message with Heidrun open. It passes through the server, so whoever runs it can see when you read. Servers that refuse client tags (CLIENTTAGDENY) don't pass it on. Not to be confused with read markers, which keep your own place in step across your own devices.
- **Answer CTCP requests**: on by default. Replies to VERSION, TIME, PING and similar requests from other people's clients. Turn it off to ignore them. With it on:
  - **VERSION reply**: your own answer to VERSION, up to 200 characters, with [variables](#variables) filled in, such as `Heidrun v$J on $sysname $sysrelease`. Blank sends Heidrun's version.
  - **USERINFO and FINGER reply**: up to 100 characters, with [variables](#variables). Blank sends your real name.

## Media and files

- **Enable image & video previews**: off by default. Allows previews for images and YouTube links. Previews load only when you ask for them, YouTube thumbnails included. Twitter and X links are looked up through fxtwitter.com. Never on a network that uses a proxy.
- **Show avatars**: off by default. Shows the pictures people set for themselves, in the nicklist and in notifications. Heidrun fetches them from the address each person chose, so those sites see your IP address. Only from public addresses, or your own networks' servers, such as a bouncer at home that keeps the avatars uploaded to it. Never on a network that uses a proxy.
- **Show network icons**: off by default. Shows the picture a network sets for itself beside its name, in the buffer list and Networks. Heidrun fetches it from the address the network gives, so that site sees your IP address, with the same limits as avatars.
- **Link previews**: off by default. Shows the title of a linked web page under the message. Heidrun fetches the page itself, so the site sees your IP address. Only https links on the public internet, and never on a network that uses a proxy.
- **Wi-Fi only**: on by default. Loads previews only on Wi-Fi. Greyed out until image and video previews or link previews are on.

### File transfers

- **Enable DCC**: off by default. Once it's on, these show below it:
  - **Use SDCC (TLS encryption)**: off by default. Encrypts the files and chats you start. The other person's client must support it too.
  - **Download folder**: Downloads by default, or a folder you choose, with Reset to go back.
  - **Lowest incoming port** and **Highest incoming port**: 5000 and 5010 by default. The ports Heidrun listens on for transfers.
- **Trusted senders**, on the File transfers screen: nicks whose file offers are accepted without asking, so transfers can finish while you're away. The list is per network and ignores case. You can also choose **Auto-accept files** on a person in the nicklist, or by tapping their name in chat, and **Stop auto-accepting** to undo it. Only trust people you know. A nick isn't an identity, so an offer is accepted without asking only when its sender is logged in to services as that nick, which the server says when it supports account tags; otherwise it waits for you, with a note saying why. Only files that state a size of up to 1 GB are accepted unattended; larger ones, and ones with no size, wait for you. A sender can have three offers waiting at once, and there can be twenty in all; more are ignored, with a note in the server buffer.

## History and logs

The welcome screen asks about **Keep history**, **Keep text logs** (Enable logging) and **Keep encrypted messages**, all off to start with; they can be changed here at any time.

- **Kept history**: opens a page of its own, described [below](#kept-history). On one page, it follows this one.
- **Keep encrypted messages**: off by default, and greyed out until Keep history or Enable logging is on. Off, messages in encrypted channels and queries are kept out of both the history and the chat logs, and they won't be there when you scroll back after a restart. On, they're kept as readable text, like any other, where anyone who gets hold of them can read them. See [Encryption](encryption.md#chat-logs-and-encrypted-buffers).

### Text logs

- **Enable logging**: off by default. A plain text file for each conversation, to export or read in other apps. With Keep history off, a buffer opens with the end of its log instead. `/log on` and `/log off` change it by typing. Once it's on, these show below it:
  - **Log server buffer** (off) and **Log private conversations** (on). The server buffer's log keeps what the server sends, with passwords and channel keys hidden. What people say isn't in it: that's in their own buffers' logs, when those are kept.
  - **Log joins, parts and quits** (on), with nick and mode changes, the topic on joining and CTCPs.
  - **Keep colours and formatting** (off): IRC's colour and bold codes stay in the file, for a viewer that shows them.
  - **Day changed lines in logs** (on): a file not split by day gets a "--- Day changed Mon Nov 30 2026" line as a new day's first line is written. Reading a log back skips these lines. Greyed out while New log file is Each day, since each day then has a file of its own.
  - **New log file**: **One for each conversation** (the default), **Each day**, or **Each month**. A day's or month's file has its date in its name, such as `#rust.2026-11-30.txt` or `#rust.2026-11.txt`; reading back, search and export go through every one.
- **Each conversation**: in its **Channel settings** or **Query settings**, **Text log** follows the app setting, or always or never logs that one, as `/chanset log` does.
- **Log folder**: Internal storage, Heidrun's own, by default, or a folder you choose with **Choose folder**, and **Reset** to go back. Other apps that can read that folder can read the logs. If Heidrun loses access to the folder, as after restoring a backup on a new install, it says so here until you choose it again.
- **Export logs** and **Delete logs**: shown once there are logs in Heidrun's own storage, with how much space they use. Export saves them as a zip; Delete asks first.
- **Keep logs for (days)**: 14 by default, up to 365; 0 keeps them forever. A day's or month's file is deleted once all of it is older; a conversation's one file loses its lines older than that. Checked when Heidrun starts, when you change it, and each day as lines are written. In a log folder you chose, only `.txt` files in each network's folder are logs; anything else you keep there is left alone.
- **Lines kept per buffer**: 800 by default, from 200 to 5000. How many lines each open buffer holds.

### Server history

- **History fetch limit**: 50 by default, up to 500. How many past messages to fetch for each channel when you join, on servers that keep history. 0 turns it off.
- **Count fetched history as unread** and **Trigger notifications for fetched history**: both off by default.

### Kept history

The **Kept history** page, opened from History and logs.

- **Keep history**: off by default. Keeps every conversation on your phone, in Heidrun's own storage where no other app can read it, so a buffer opens with what was said before Heidrun last closed, and reaching the top of a buffer shows the lines before. Once nothing older is kept, a server or bouncer that keeps history is asked for more, as before. Each line is kept once, however it arrives, with its time, sender and kind, so it shows and is read just as it was. Your own command results, the server buffer and messages not yet sent aren't kept. A message its sender deletes is replaced in the history with the deletion notice. Turning it off keeps what's kept until you delete it. Once it's on, these show below it:
  - **Keep history for (days)**: 90 by default; 0 keeps it forever.
  - **Delete events sooner**: off by default. Joins, parts, quits, nick and mode changes, the topic shown on joining and CTCPs go after **Keep events for (days)**, 7 by default, while what people said is kept as long as the rest. Keep events for is greyed out while this is off. Under a size limit, events go first.
  - **Size limit (MB)**: 0, no limit, by default. Past it, the oldest lines are deleted until the history fits, and the file is compacted to about that size. Checked when you change it, each time Heidrun starts, and every 2000 lines kept.
  - **Scroll back through messages only**: off by default. Opening a buffer and scrolling back load what people said without the events between, so each page holds more of the conversation. The events are still kept, and searched.
- **When you close a conversation, its history**: **Is kept**, to start with; **Is deleted**; or **Ask each time**, which offers **Keep history**, **Delete history**, which can't be undone, and **Export first**, with **Don't ask again** to make the answer this setting. Asked only when something is kept for that conversation. Closing on part, with **Close the buffer when you part** in Chat & Messages, follows it too.
- **Closed conversations**: shown when there are any. Those with history kept and no buffer open, each named with its network, with **Open**, to bring it back with its history, **Export history**, for just that one, and **Delete history**, which asks first. With a screen reader each is one stop: double tap opens it, and Export history and Delete history are actions. A network you've deleted has its conversations here too, named as on "a network since deleted", to export or delete but not open.
- **All kept history**: how much space it uses, and once there is some, **Export all history**, which lets you choose what goes in: every conversation, whole networks, or any of each, and **Delete all history**, which deletes it for every network after asking. Deleting a network keeps its history, as it keeps its logs; it's listed under Closed conversations to export or delete.
- **Each conversation**: in its **Channel settings** or **Query settings**, **Kept history** follows the app setting, or always or never keeps that one, as `/chanset history` does, with **Export history** for just that one. With Keep history off, only the ones set to always are kept.
- **Exporting history**: each export opens a sheet of options before you choose where to save. **Time**: all of it, today, the last 7 or 30 days, this year, or between two dates, written year-month-day and both days included; either can be left empty. **Files**: one for each conversation, or one for each day or month of each, in a folder for the conversation. **Include**: messages and notices, actions, joins and parts, quits, and other events such as nick changes, modes, topics and kicks, each on to start with. Under **Writing**: **Keep colours and bold**, as IRC codes, off to start with; **Hide hosts**, which leaves the user@host out of joins, parts and quits; **Hide names**, which writes each nick as nick1, nick2 and so on wherever it's written, a private conversation's file name too, so a log can be shared, hosts with them; **Start each file with what it is**, a line saying which conversation and network, its first day, and when it was exported; **Day changed lines**, on, marking each new day where a file has more than one; and **Times in UTC**, which the days and time range then follow too. **Times**: as Heidrun's logs and WeeChat write them, so Heidrun reads an export back as a log; 12-hour; ISO 8601 with the time zone; HexChat's, such as Dec 02 12:18:03; Unix time in seconds; or your own pattern, in Java's date letters, shown as it would write now. With one file a day, also the time alone, irssi's 12:18, mIRC's [12:18], and ZNC's, KVIrc's and Textual's [12:18:03]; irssi, mIRC, ZNC and HexChat put a space after the time, and the rest a tab. Each is shown with an example. **Zip the files**: always, with more than one file or a password. **Protect the zip with a password**: encrypted with AES-256, which 7-Zip, WinRAR, Keka and ZArchiver open, and Windows File Explorer and Samsung My Files can't. The password isn't kept, so without it the zip can't be opened. Files are named as the logs are, in a folder for each network.
- Reactions are kept with their message, and messages that mention you too: the Mentions list has them again after Heidrun restarts, and opening one older than what's loaded brings in the kept lines around it.
- **Find in conversation**, `/find`, `/lastlog` and `/scrollback` reach into the kept history, and Search logs, in More actions, is called **Search history** with Keep history on. See [Commands](commands.md#buffers-and-searching).

## Backup & Restore

- **Export backup**: saves your networks and settings to a file. With **Include passwords**, the server, SASL and proxy passwords, and each network's services login and on-connect commands, are encrypted with a passphrase you choose. Without it they're left out, and you add them again in each network's settings after restoring. TLS client certificates and Off-the-Record keys aren't included. Restoring a backup with passwords asks for its passphrase, or choose **Restore without passwords**; a backup with no networks keeps the networks you have.
- **Restore backup**: replaces all your networks and settings with the ones in the file. Backups made by HexDroid can be restored too. Afterwards Heidrun names any networks that run commands when they connect, so you can check them first.

## About

- **Need help?**, with **Join the support channel**, #heidrun on irc.stormux.org; **Email**, [jticket@terrible.fail](mailto:jticket@terrible.fail); and **Mastodon**, [@jticket@kuupiaq.social](https://kuupiaq.social/@jticket).
- **Documentation & Support**: the guides on Heidrun's website, among them this one, Getting started, Commands, Screen readers, Encryption, Scripting, Troubleshooting and the changelog; **Report an issue**; **Privacy policy**; and **Open website**.
- **Terms of use**: what you agree to when you talk on IRC through Heidrun.
- **Licences**: Heidrun's licence, and those of the libraries, fonts, sounds and emoji data it includes. **Contributors** names the people who made and tested it.
- **Copy debug info**: a report for a bug report, shown before you take it. It always has the version and build, which commit it was built from, how speech is going (counts only), sounds, scripts, each network's connection details, server, TLS, capabilities and connection history, and recent errors. Each part that can reveal more has its own box, off until ticked: **Include recent raw lines**, the last 100 lines sent and received on each network, with passwords hidden; **Include what was read aloud**, the last 20 lines with their words; **Include changed settings**, those changed from their defaults, with passwords, keys and tokens left out and lists given only as how many; **Include phone details**, your screen reader and other accessibility services, battery and background limits, notification permission and how you're online; and **Include the last crash**, when Heidrun last crashed and where, kept only on your phone, with **Forget the last crash** to delete it. **Hide names**, on to start with, replaces nicks, channels, networks, servers and addresses with stand-ins such as nick1 and #chan1. **Copy** puts it on the clipboard, **Save to file** saves it as a text file where you choose, and **Share** hands it as a file to another app, such as email. Read it through before sharing it publicly.

## More actions

Some items in the More actions menu appear only when they apply. It's in groups, each after a divider: first the conversation you're in (Channel settings or Query settings, Secure Chat, Pin or Unpin and moving the pin, on a bouncer, Detach from channel, and soju channel options on soju, and Close, which closes the conversation as `/close` does); then finding things (Mentions and Notify list, while Buffer bar above the message box is on, on a narrow screen, Links, Find in conversation, Load older messages, when there are older ones to load, Search logs, called Search history with Keep history on, and Channel list); then the network (Edit metadata, Register account, IRCop tools, Networks, Reconnect and Disconnect); then Heidrun's own (Do not disturb, File transfers, Open in a floating window, Scripts, Settings and About); and Exit, last on its own.

A message's actions start with a row of quick reactions, where the server takes them, then Send again where the server refused it, then Reply, its reactions, Copy and Copy messages, Report for someone else's message, with Delete last, and the message's links, and Join for each #channel it mentions, after them. A person's start with Open query, Mention and Whois, and have Report after Ignore. Report sends a report to those who can act on it, as Heidrun runs no network: in a channel, on a server that allows it, to its operators, as a notice only they see; or it copies the report for you to send to the network's staff. It quotes the message and when it was said, in UTC, with your reason if you give one, and can ignore them too. See [Terms of use](terms.md).

- **Edit metadata**: on servers that offer IRCv3 metadata, sets the profile details other clients on the network can see: Display name, Status, Nick colour, Avatar URL, Homepage URL, Pronouns and Bio. Emptying a field and saving removes it from the server.
- **Register account**: on servers that offer IRCv3 account registration, while you aren't logged in, registers an account with the network directly, without services. Fill in the account name (optional), an email, optional unless the server asks for one, and a password. If the server sends a verification code, enter it to finish. **Save this password for automatic login (SASL) next time** saves the account and password as the network's SASL login.
- **Open in a floating window**: opens Heidrun in a floating window over other apps, which can be moved and resized. The first time, Android asks you to allow Heidrun to display over other apps.
- **Turn on Do not disturb**, or **Turn off Do not disturb** while it's on: Heidrun's own Do not disturb, until you turn it off, as `/dnd` does. See [Do not disturb](#do-not-disturb).

Each person in the nicklist, and a nick tapped in the chat, also has **Let through Do not disturb**, or **Stop letting through Do not disturb**, to add them to Let these nicks through or take them off.

## Network options

Each network has its own settings. Choose Edit on a network to change them. On a phone the settings are in sections: choose one to open it, and the button at the top, Back, returns to the list of sections. On the list, Cancel leaves without saving, and asks "Discard changes?" first if you've changed anything; Save keeps them.

- **Connection**: Network name, Host, Port, Server password (PASS), Server type with the bouncer's login fields (see [Bouncers](#bouncers)), and Use TLS. Pasting an `irc://`, `ircs://` or `irc+ssl://` link into Host fills in Host, Port and Use TLS; a `+` before the port also means TLS. The Server password is only for a server or bouncer that asks for one; it isn't your NickServ password. On Undernet it can log you in to X as you connect: enter `+x! username password`, where `+x` hides your address once you're logged in and `!` stops the connection if the login fails, or `-!+x username password` to connect even when X can't be reached.
  - **Sending pace**: how fast lines go when many are sent at once, such as a paste, so the server doesn't disconnect you for flooding. **As most servers expect**, the default, sends a burst, then a line about every 2.2 seconds, a little longer for a long one; **More carefully** is for a strict server, about 3 seconds a line; **Faster** is for a lenient one, about 1.5 seconds; **Off** is for a server without flood limits. Whichever it is, what you type goes before what scripts and now-playing announcements send, and a bouncer, which paces for you, isn't paced.
- **Identity**: Nickname, Alternate nick, Username (ident), Real name and NickServ password. A nick or username is one word, so a space inside one is saved as `_`.
  - **NickServ password**: for a registered nick, on a network where you don't log in with SASL. As you connect, Heidrun sends it to the network's NickServ as `IDENTIFY` with your nickname, before anything else, and channels then wait for NickServ to say you're identified, or that the password is wrong, for up to 10 seconds, so channels that need you identified let you in. With SASL on, the field says SASL logs you in already. It's kept encrypted on the phone, like the other passwords.
  - **Identify again when NickServ asks**: with a NickServ password or a Custom login command, on to start with, but off for a bouncer, whose own NickServ module, such as ZNC's nickserv, can do it there. When NickServ asks you to identify after you've connected, as when services restart or you get your nick back, Heidrun logs in again and says so in the server buffer. Only on the network's own nick, so a password isn't tried for someone else's nick; only to the network's own NickServ, so someone who takes the nick while services are away isn't sent your password; only when you aren't logged in; and not twice within 30 seconds.
  - **Identifying when no login is set**: when a network has neither SASL, a NickServ password nor a Custom login command, and NickServ says your nick is registered and asks you to identify, Heidrun offers to: enter the account's password and choose Identify, or Not now, which isn't asked again until you reconnect. The password is sent only to the network's NickServ, and only when it's the NickServ Heidrun trusts, as for Identify again. **Log in with it each time I connect**, off to start with, keeps it: as the SASL login where the network offers SASL over TLS, else as the NickServ password.
  - **Services host**: with a NickServ password or a Custom login command, the user@host or host NickServ is answered from, such as `NickServ@services.libera.chat`, so a NickServ from anywhere else isn't sent your password. Blank trusts the NickServ that first speaks after you connect.
  - **NickServ's name**: the nick of the network's account service where it isn't NickServ, as ZNC's NickServName, for its sounds, for the NickServ password and for identifying again. Blank for NickServ.
  - **Make a new Off-the-Record key for this network**: for a saved network. Gives it a new Off-the-Record key that no other network shares, after asking, as people who verified your key there need to verify it again; its Off-the-Record conversations end. See [Encryption](encryption.md#off-the-record-otr-for-queries-with-other-clients).
- **Auto-connect**: Connect on app start, Show in channel switcher and Auto-reconnect on disconnect. With Show in channel switcher off, the network is left out of the buffer list and the buffer bar, except while you're in it. Each network on the Networks screen has the same switch.
- **SASL authentication**: logs in to your account as you connect. Turn on Enable SASL, choose the Mechanism, and fill in the Username (authcid) and Password. EXTERNAL logs in with a TLS client certificate instead of a password. ECDSA key logs in with a key Heidrun makes for this network and keeps on the phone: register its public key once with `/msg NickServ SET PUBKEY` and the key (the Copy button gives you the whole command), on networks with Atheme services such as Libera.Chat. SCRAM-SHA-256 and SCRAM-SHA-512 never send your password; with PLAIN chosen, Heidrun switches to SCRAM by itself when the network offers it. **Disconnect if the login fails**, on to start with, quits before finishing connecting when the login is refused or can't be made, as when the server doesn't offer SASL or the mechanism you chose, or no password is saved, so no channel sees you without your account or its hidden host, and Heidrun doesn't reconnect until you fix it and connect again; off, it stays connected without logging in. Not shown for a bouncer, which disconnects you itself.
- **TLS client certificate**: a certificate that identifies you. With **Certificate for this network** on, off to start with, Heidrun makes one just for this network, so you can log in with SASL EXTERNAL. To use one you already have, choose its **Certificate format**: a PEM file holding both the certificate and its private key, a .crt certificate with its .key file, or PKCS#12 (.p12 or .pfx). **Key password (if encrypted)** is for a key that's encrypted. The key can be RSA, EC or Ed25519, the kind Libera.Chat's guide makes; a phone too old for Ed25519 says so when you save.
- **Auto-join channels**: one per line, written `#channel` or `#channel key`.
- **Post-connect commands**: commands to run once connected. **User modes on connect**, empty to start with, are set on you as soon as the server welcomes you, before anything else here and before channels are joined, such as `+x`, which hides your host on many networks, or `-w+R`. **Delay before commands (seconds)** waits before running them. **Custom login command** is for an account service other than NickServ, such as `/msg AuthServ AUTH account password`: it runs first, only while NickServ password is empty, and channels then wait as they do for the NickServ password. In the additional commands, one per line, `;wait 3` at the end of a line pauses 3 seconds after it, and [variables](#variables) are filled in, such as `/me is on a $model`; a line with a password in it, with IDENTIFY, ID, LOGIN, AUTH, PASS, OPER, GHOST, REGAIN, RECOVER, RELEASE or VHOST in it, is sent as written, so a password with a `$` in it isn't changed. The Custom login command is always sent as written, except on QuakeNet: `/msg Q@CServe.quakenet.org AUTH username password` logs in to Q by CHALLENGEAUTH, which proves the password without sending it.
- **Proxy (SOCKS/Tor)**: sends this network's connection through a SOCKS5 or SOCKS4a proxy. The Tor (Orbot) and Tor Browser choices fill in the details for Tor. Addresses are looked up through the proxy, so .onion addresses work.
- **Character encoding**: Auto is recommended. It starts with UTF-8 and detects other encodings.
- **Notifications**: **Notify on errors**, off by default, shows a notification for server and connection errors, including the server ending the connection with one, such as a ban from the server; a brief reconnect never notifies. **Read aloud on this network**: follow the app setting, all messages, only mentions, or off, for the network's buffers without a Read aloud choice of their own; off quiets the whole network at once. **Mute highlights from** lists senders, one per line, whose messages never highlight or notify: a plain nick, an IRC wildcard (`*` and `?`), or a regular expression between slashes, such as `/^(travis|circleci)/`, in RE2 syntax, which has no lookaround or backreferences. Their messages still appear in the channel.
- **IRCv3.x Capabilities**: the IRCv3 features Heidrun asks the server for. Turn on **Advanced IRCv3 caps** to see and change each one; the basic ones are on by default. It also has UTF8ONLY and WHOX, which are server tokens rather than caps, and on a bouncer, Bouncer caps.

### Certificates

- **Allow insecure plaintext**: shown with Use TLS off. Heidrun connects without TLS only with this on, and warns you first.
- **Allow invalid certificates**: for servers with self-signed certificates. With this on, the first connection stops before logging in and shows the server's fingerprint under **Certificate to trust**: check it with whoever runs the server, then choose **Trust this certificate**, or type `/trust`, which connects again. After that, Heidrun warns you if the certificate changes (trust on first use).
- **Pinned certificate fingerprints (trust on first use)**: the certificates remembered that way, listed so you can compare them. They're used only while Allow invalid certificates is on. If the server's certificate changes, **Trust this server too (round-robin DNS)**, or `/trust`, adds the new one beside the others, for an address that leads to several servers, and **Reset & re-pin (clears all)**, or `/trust reset`, forgets them all, so the next connection stops at the server's certificate for you to trust again.
- **Trust these certificate names**: shown when the server's certificate is for another name, listing the names it's for. **Stop trusting these names** takes them off again.
- **STS policy active**: if a server publishes a Strict Transport Security policy, Heidrun always uses TLS for it and doesn't let you bypass certificate errors, until the policy ends. **Forget STS policy for this host** clears it early; Heidrun learns it again on the next TLS connection if the server still sends it.

### Bouncers

**Server type**, in the network's Connection settings, says what kind of server this is:

- **IRC server**, the default: right for most servers. Once connected, a server offering ZNC's or soju's own features is treated as that bouncer, and the editor says what it found, such as "Detected: soju", with a button to set Server type to that bouncer. Ergo's always-on is offered too (see [Ergo](#ergo)).
- **IRC server, never a bouncer**: for a server wrongly taken for a bouncer.
- **ZNC bouncer** or **soju bouncer**: for choosing one of the bouncer's networks or naming this device, which go into the login and so must be set before connecting.
- **Other bouncer (user/network)**: for other bouncers that take `user/network`.

As a bouncer, Heidrun skips auto-join, because the bouncer keeps you in your channels, and asks for the messages you missed.

- **The login**: with ZNC, soju or Other chosen, Heidrun combines your username with the network and client ID as each expects: soju `user/network@clientid`, ZNC `user@clientid/network`, Other `user/network`.
- **Network name (optional)**: which of the bouncer's networks this profile connects to.
- **Client ID (optional)**: a short name for this device, such as `phone`. Bouncers that support it keep separate history for each device.

For soju, SASL is the recommended way to log in; leave the SASL username blank to use the bouncer username. For ZNC, the Server password (PASS) is the usual way, and SASL works only on ZNC versions that accept it from clients, such as ZNC 1.10 with its saslplainauth module. In the Server password, enter just the password. For ZNC, Heidrun adds the username, network and client ID in front when they're set; for soju, it sends them in the login's user name instead, as soju expects.

The guides [Using ZNC](znc.md), [Using soju](soju.md) and [Using Ergo](ergo.md) go through each one.

#### ZNC

- **Playback**: shown for ZNC. With ZNC's playback module loaded, **Missed messages**, the default, plays each channel and query from the last line Heidrun saw in it, even after Heidrun was closed. **Everything ZNC kept** plays the whole of each buffer every time you connect. **Off** doesn't use the module, so ZNC replays its buffers its own way.
- **Clear ZNC's copy after playback**: once a buffer is played here, ZNC forgets those lines, for all your clients. Leave it off if you also use ZNC from another device.
- **Client ID (optional)**: ZNC logs this device in as `user@phone/network`, which modules such as clientbuffer use to keep this device's place apart from your other clients'.
- **Set up push notifications**: shown while connected to ZNC. Asks whether to set up ZNC's push module for this network only or for all networks on the ZNC account, then asks ZNC which modules are loaded, loads push if needed and points it at your push app; ZNC's answers appear in the server buffer. **Show the commands**, in the same dialog, writes those commands into the server buffer to send by hand instead. The network's settings then say how push is set up. The message text is left out unless **Show message text in ZNC push** is on, in Settings, Connection. See [Push notifications through ZNC](znc-push.md).

Heidrun also shows your messages from other clients, and buffextras' lines as the events they were. See [Using ZNC](znc.md) for all of it.

#### soju

- **Bouncer networks**: on the Networks screen, a connected soju or ZNC profile with no network name lists the bouncer's networks, with each one's state, whether Server type is set to the bouncer or it was detected. **Refresh** asks again. With Server type set to soju bouncer or ZNC bouncer, **Import** or **Import all** adds them as profiles here, and on soju, **Add network** and each network's actions add, change or remove them on soju itself.
- **Use this phone's certificate for soju**: shown while logged in to a soju that offers it. Asks soju to remember the certificate Heidrun connects with, so you can log in with SASL EXTERNAL instead of a password.
- **Load older messages**, at the top of a buffer, fetches earlier messages from soju's history, and Search logs searches it too.
- Where you've read up to, buffers muted until you turn them back on, and pinned buffers are kept in step with your other soju clients. **Share mutes with soju** and **Share pins with soju**, in the network's settings, turn the last two off.
- **Upload file**: on servers that offer file uploads, such as soju, the message field has an Upload file button. The file's link goes into your message, so you can add to it before sending.

See [Using soju](soju.md) for all of it.

#### Ergo

Ergo is an IRC server, not a bouncer, but it can keep you connected while no app is (always-on), with history kept on the server. With Server type at IRC server, the network editor shows **Stay connected on the server (always-on)** once connected, to turn it on or off, and `/persistence` does the same by typing. **Device name**, shown there too, names this phone, such as `phone`, so Ergo tracks what it missed apart from your other devices; Heidrun adds it to the login as `account@phone`, only on Ergo and only with SASL PLAIN. See [Using Ergo](ergo.md).

#### Bouncer commands

`/znc`, `/playback`, `/controlpanel` (or `/cp`) and `/bouncerserv` (or `/bnc`) send commands to ZNC and soju, with suggestions as you type, and `/detach` leaves a channel while the bouncer stays in it. See [Commands](commands.md#bouncers).

## Variables

Your own CTCP replies, your quit message, typed or set, your part and auto-away messages from Settings, aliases, and Post-connect commands fill these in as they're sent. The short ones come first; the rest are your phone's, read only when a message uses them, and none needs a permission Heidrun doesn't already have, so the Wi-Fi network's name isn't among them. They're empty while **Use system info**, in Settings, Extras, System info, is off, except `$sysname`, `$sysrelease` and `$sysarch`, which are always filled in; what's playing, `$track` and the other parts of the [Now playing format](#extras), is empty while **Use now playing** is off.

- `$J` (or `$j`) Heidrun's version, such as 1.8.3; `$N` your nick; `$Y` your real name; `$usermode` your user modes, such as +iwx; `$Z` the time, in UTC through a proxy; `$$` a dollar sign.
- `$sysname` Android, `$sysrelease` its version, such as 16, `$sdk` its API level, such as 36, `$patch` the security patch, `$kernel` the kernel version, `$locale` your language, such as en-US.
- `$manufacturer` and `$model`, such as samsung SM-F776U1 (Android doesn't give the name the phone is sold under), `$device` its codename, `$soc` the chip, `$sysarch` the processor type, `$cpu` the cores and processor, `$gpu` the graphics.
- Each `/sysinfo` part as a variable, its value alone: `$app`, Heidrun's name and version, such as Heidrun v1.9.8, `$batteryhealth`, `$power`, `$chip`, `$cpufreq`, `$gles`, `$display`, `$screen`, `$screens`, `$fold`, `$hardware`, `$features`, `$sensors`, `$cameras`, `$haptics`, `$software`, `$sleep`, `$netdetail`, `$accessibility`, `$heidrun`, `$automation`, `$services`, `$audio`, `$keyboards`, `$keyboard`, `$developer`, `$build`, `$baseband`, `$timezone`, `$carrier`, `$privateaddresses`, `$publicaddresses`, `$devicename`, `$traffic`, `$restarts`, `$wifi`, `$charging`, `$codecs`, `$drm`, `$inputs`, `$state`, `$region`, `$security`, `$dns`, `$heidrunuse`, `$volumes` and `$ircserver`, and `$graphics` as `$gpu`.
- `$memory` the memory, `$storage` the free and total storage, `$resolution` and `$refresh` the screen, `$battery` the charge, such as 54%, `$uptime` how long the phone has been on, `$network` how it's online (in an alias, `$network` is the network you're on instead), such as Wi-Fi, and `$screenreader` the screen reader on, such as TalkBack.

So `Heidrun v$J on a $manufacturer $model, $battery` might quit with "Heidrun v1.8.3 on a samsung SM-F776U1, 54%". A variable without a value, or a name Heidrun doesn't know, stays as written; in an alias, one Heidrun knows that has no value is left empty.

## Settings by command

Most app-wide settings can also be read and changed by typing a command. Each is named after the key it's saved under, in lower case with underscores, such as `group_presence` or `speech_engine`, which can differ from its label: Enable logging is `logging_enabled`. `/set` lists them all. Lists, such as aliases and highlight words, the log and download folders, and network settings are changed on their screens. Scripts' options are listed too, as `script.option`.

- `/set` lists every setting and its value. `/set speech` lists the ones whose name contains "speech".
- `/set group_presence on` changes one. Choices are typed as words, such as `/set speech_engine text_to_speech`. A value the setting can't take, such as a number outside what its screen allows, is refused, and the setting stays as it was.
- `/set -default group_presence` puts it back to how it started.
- `/toggle group_presence` turns an on/off setting the other way.
- `/set speech_levels +JOINS -CRAP` changes what's read aloud, with irssi's level names. See [Screen readers](screen-readers.md) for the names.
- `/chanset` shows this buffer's own settings: `/chanset speech mentions` (all, mentions, off or default), `/chanset mute on` or a length such as `/chanset mute 8h` (`30m`, `1d`, `1w`), `/chanset highlight word another` (or default for none of its own), `/chanset typing sound` (off, sound, speak, both or default), `/chanset pin on`, and `/chanset history on` or `/chanset log off` (on, off or default) for its kept history and text log.
