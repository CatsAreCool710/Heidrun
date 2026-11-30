# Settings reference

Settings are grouped into categories, and the longer ones into sections with headings, so a screen reader's heading navigation moves between them. To see every category on one page, choose One page at the top of Settings instead of Categories; **Go to section**, at the top, jumps to any category, and the screen reader lands on its heading. Settings also has a search.

### Settings that depend on another

A switch that several settings belong to, such as **Read messages aloud** or **Auto-away**, has them directly below it, shown only while it's on. While it's off, it says "More settings appear below when this is on." Turning it on or off says "Its settings are shown below" or "Its settings are hidden", and the screen reader stays on the switch.

A setting that depends on just one or two others, or on one on another page, stays in its place, greyed out, saying why, such as "Turn on “Show timestamps”, under Chat & Messages, first." One that waits for a setting on another page has a **Go to** button under it that opens that page on the setting, so each setting is changed in one place.

Search finds settings that are hidden this way too, and says what to turn on first; choosing one goes to that switch.

## Accessibility

Eight groups: Voice, Read aloud, Messages from other buffers, How messages read, Spoken alerts, Vision, Hearing and Interaction. Keyboard shortcuts have a page of their own, [Keyboard](#keyboard). Each is described in [Using Heydrun with a screen reader](screen-readers.md#accessibility-settings). Also:

- **Keep the screen on**, under Read aloud: off by default. So the screen doesn't turn off during a long message or a run of them. **While reading aloud** keeps it on until about ten seconds after the last line Heydrun had read should have been said, reckoned from each line's length, as the screen reader doesn't say when it's done; **While Heydrun is open** keeps it on all the time Heydrun is on screen. Only while Heydrun is on screen, as Android allows, and it uses more battery.
- **Voice speed** and **Voice pitch**, under Voice: shown with Speak with set to Text-to-speech. Heydrun's own voice only, from 0.5 to 3 and 0.5 to 2, where 1 is normal; your screen reader keeps its own. Also `/ttsrate` and `/ttspitch`.
- **Caps Lock check**, under Spoken alerts: on by default. After a message of five or more letters sent all in capitals, Heydrun says "Sent in capitals. Is Caps Lock on?", so a message shouted by accident is caught.

## Keyboard

The keyboard shortcuts: which keys with the number keys go to buffers 1 to 20, and which read the last 1 to 10 messages, each action's own key, and **Reset all keyboard shortcuts**.

## Notifications

### How sounds and notifications work

- **While Heydrun is open**, every sound is the app's own, at the **Sound volume** you choose: the buffer on screen, mentions, highlight words, private messages and notices to you in other buffers, and events such as joins, invites and connecting. A notification for another buffer appears silently, and the app plays its sound, vibration and caption instead.
- **While Heydrun isn't open**, alerts are Android notifications. Each kind has its own category in **Notification categories**, where you can change its sound, vibration and importance, or turn it off. By default they follow the phone's ringer and Do Not Disturb, like other apps.
- **The sounds** are irssi-sound's wherever it has one: messages, your own messages, actions, notices, private messages, joins, parts, quits, and the hilight sound, which Heydrun keeps for your nick. A **highlight word** has its own sound in the same style, two quick rising chirps, so you can tell them apart. Every other sound is Heydrun's own, made in irssi-sound's style from the same four textures: two triangle tones a step apart for arriving and leaving (connecting, disconnecting, file and chat offers); layered sweeps for something said or changed (nick and topic changes, typing, your status in a channel); plucked strings through a phaser for something for you (the notify list, invites, reactions, your account, memos); and noise knocks for the server or a shut door (being kicked or banned, a locked channel, a netsplit, a knock). irssi-sound's sounds are by Jeremiah Ticket and Storm Dragon.
- **Notification categories**: Mentions, Highlight words and Private messages for each network, and under Events: Connection lost, Reconnected, Login failed, Kicked from a channel, Invites (with a Join button), Notify list online and offline, Reactions to you, and Transfer failed. Connection lost is said once when a connection you wanted drops, and Reconnected or Login failed replaces it; a disconnect you ask for doesn't notify. Events notify only while Heydrun isn't open, since the app shows them while it is. A **Scripts** category holds what your scripts post with `notify`, which is posted while Heydrun is open too; see [Scripting](scripting.md).

### Changing sounds

Heydrun has two sets of sounds, changed in two places. Changing one doesn't change the other.

- **Notification sounds** play while Heydrun isn't on screen. Android keeps them, as it does for every app, so you can use any sound on your phone, including your own ringtones.
  1. In Settings, Notifications, under Sound, choose **Notification categories**. Android's notification settings for Heydrun open.
  2. Each network has its own **Mentions**, **Highlight words** and **Private messages**, listed under the network's name. Choose one.
  3. Choose **Sound** and pick a sound. Do the same for each network you want to change.
  Here you can also change vibration and importance, or turn a category off. Heydrun's **Play mention sound** and the other Play buttons play the sounds of the network you're in.
- **In-app sounds** play while Heydrun is open: the buffer on screen, joins, connecting, and mentions, private messages and notices to you in other buffers. Change them in Settings, In-app sounds: each sound has **Change**, to use one of Android's sounds or an audio file instead, or to go back to Heydrun's.

Most messengers work the same way. Signal and WhatsApp also have their own sound setting, which replaces Android's category behind the scenes, since an app can't change a category's sound once Android has it.

### Do not disturb

Heydrun's own Do not disturb, at the top of Notifications. It's separate from Android's Do not disturb, which still applies. See [Do not disturb](screen-readers.md#do-not-disturb) for everything it does.

- **Do not disturb**: holds back Heydrun's own sounds, reading aloud, vibration, flashes and repeat alerts, and posts notifications without sound; push notifications follow it too. Connection alerts, errors and the results of commands you type still come through. The switch turns it on until you turn it off, and its description says when it ends. `/dnd 30`, `/dnd 2h` or `/dnd until 14:30` turn it on for a while. It stays on if Heydrun restarts.
- **Set away while on**: marks you away on every network with "Do not disturb" while it's on, and back when it ends. A network you were already away on keeps your own message. `/dnd -a` does it for one time.
- **Let private messages through**: private messages sound, vibrate and are read as usual.
- **Let these nicks through**: nicks whose messages come through as usual, separated by commas. Their notifications are marked important, so Android's priority conversations can let them through its own Do not disturb too. `/dnd allow nick` and `/dnd deny nick` change the list, and so does **Let through Do not disturb** on a person in the nicklist.

### Alerts

- **Show notifications**, **Mentions and highlight words** and **Private messages** choose what notifies you. A notice a person sends you counts as a private message; one from a service such as NickServ, a bouncer such as ZNC's `*status`, the server, or a bot marked by the IRCv3 `bot` tag doesn't.
- **Reactions to your messages**: off by default. When someone reacts to something you wrote, a notification says so, in its own Reactions to you category, and while Heydrun is open the screen reader says it. Off, you still hear its sound in the app, as its switch in In-app sounds has it.
- **Repeat alerts**: Never by default. If a mention or private message stays unread, Heydrun alerts again every 2 minutes, up to the number of times you choose, while it isn't on screen. Reading, dismissing or muting the buffer stops the repeats, and a newer message starts the count again.
- **Pin a buffer** to the top of its network, after the server buffer: **Pin to top** in More actions or in Channel settings or Query settings, or `/pin`; **Unpin** or `/unpin` undoes it. A pinned buffer shows a pin, read as "Pinned". New pins go after the others; **Move pin up** and **Move pin down** in More actions, or `/pin up` and `/pin down`, change the order, which stays on this phone. With a screen reader, a buffer's actions in the buffer list also have them, named for the buffer: **Pin #heydrun**, **Move #heydrun up** and **Move #heydrun down**.
- **Mute a buffer** from **Channel settings** or **Query settings**, in More actions: Off, for 1 hour, 8 hours, 1 day or 1 week, or until you turn it back on. A notification's Mute for 1 hour does the first. A timed mute shows when it ends.
- **Announce what's playing**, in **Channel settings** or **Query settings**, or `/np auto`: says what's playing there when the track changes, through the Now playing format, as set under Now playing format in Settings, Extras. Off by default.
- **Notify for every message**, in **Channel settings**: every message in that channel notifies, not only mentions, in its own Channel messages category with the message sound. Muting the channel still silences it.
- **Notify list**: a notification when someone on a network's notify list comes online or goes offline. Add people with `/notify nick`. It works on every server: by MONITOR where the server offers it, otherwise WATCH, otherwise by asking once a minute (ISON), so there someone may show as online up to a minute late.
- **Conversation bubbles**: message notifications can open the conversation as a floating bubble.
- **While you're using Heydrun**: on by default. Mentions and private messages in other buffers, and invites, notify you while Heydrun is open too, posted silently while the app plays the sound. Off, you only hear the sound until you leave the app.
- **Show invites in the buffer you're in**: on by default. An invite to a channel shows in the buffer on screen too, so you see it where you are, not only in the server buffer.

### Sound

- **Notification categories** opens Android's settings for Heydrun, where each network's Mentions, Highlight words and Private messages have their own sound, vibration and importance; see [Changing sounds](#changing-sounds). They start with the same sounds as the app.
- **Use in-app sounds for notifications**, under it, gives every notification category with a sound the in-app sound as you've set it, Changes and sound packs included, after asking first. Android doesn't let an app change a category's sound, so Heydrun makes each one again: it keeps importance, vibration, lights, badge, lock screen and Do Not Disturb, but anything else you set for it in Android's settings is reset. A sound file you chose may not play from a notification on every phone.
- **Sound for mentions and highlight words**, with **Play mention sound**, **Play highlight word sound** and **Play private message sound** to hear them as Android has them now, including a sound you chose for a category.
- **Sound in the open buffer**: on by default. A mention or private message in the buffer on screen doesn't notify you, as in most chat apps; this plays its sound anyway, and vibrates if that's on, even with in-app sounds off.
- **Notification sounds in the background**, for mentions, highlight words and private messages while Heydrun isn't on screen. **Like other apps**, the default: your ringer and Do Not Disturb decide. **At Heydrun's sound volume**: they play at the Sound volume set in In-app sounds, so with the accessibility or alarm volume you hear them on silent too. A category set to no sound stays quiet either way. If silent mode would keep a Play button quiet, a notice says how to hear it.

### Vibration

- **Vibrate for mentions and private messages**, with **Vibration strength**. They use the same patterns as the in-app vibrations, a thud, a rise and a fall for a mention and a swirl and a fall for a private message; **Preview mention** and **Preview private message** let you feel them.

### Highlights

- **Highlight on nick**: a message containing your nick counts as a mention.
- **Extra highlight words (one per line)**: other words that count as mentions.

A reply to one of your messages counts as a mention too, with or without your nick in it, on servers that send replies (`+draft/reply`).

### Server notices

- **Server notices**, for IRC operators, opens a page of its own: what Heydrun does with each kind of server notice the server sends you, on UnrealIRCd, InspIRCd, Solanum (Libera, OFTC) and Ergo. Under People: someone connecting, someone leaving, nick changes and a whois on you; Operators: oper up, a failed oper attempt, oper override and rehash; Bans and kills: kills, bans (K-, G-, Z- and D-Lines and the like), bans removed and floods; Servers: netsplits and servers linking. Each is **Show and read aloud**, **Show only** or **Hide**, with its own **sound** and **notification** switches. To start with, people connecting, leaving and changing nick are shown only and make no sound, the rest are shown, read and sounded, and none notifies; **Back to the usual** puts that back. **All sounds on** and **All sounds off**, and **All notifications on** and **All notifications off**, change every kind at once. A notice is read as the server sends it, or with **Read server notices shortened** on, short, such as "Kill: spammer, by alice, Spamming" or "alice is now bob". A notification is in its own Server notices category, and with While you're using Heydrun on it notifies while Heydrun is open too. This is only in Heydrun: nothing is changed on the server, such as your snomasks, so your bouncer and other clients still get every notice. Reading aloud also needs Server notices on under Read aloud, in Accessibility, and notices not listed here are shown and read as before. On UnrealIRCd, Heydrun asks for `unrealircd.org/json-log`, which UnrealIRCd 6 gives operators by default, and tells each kind by the server's own name for it; elsewhere it goes by the words.

## In-app sounds

Heydrun's own sounds and vibrations have a Settings category of their own.

- **Sound volume** chooses which of Android's volumes Heydrun's sounds use. That decides both the volume control and when they stay quiet:
  - **Notification volume**: quiet when the phone is on vibrate or silent, or in Do Not Disturb.
  - **Media volume**: plays on vibrate or silent.
  - **Accessibility volume**: your screen reader's volume, so one control sets both. Plays on vibrate or silent, and in Do Not Disturb.
  - **Alarm volume**: plays on silent and usually in Do Not Disturb. It can be loud.
- **Sound level** sets how loud Heydrun's sounds are within that volume. The sounds are all the same loudness.
- **In-app sounds**: off by default. Heydrun's own short sounds for messages and events, played while Heydrun is open, from the buffers you choose, and with Play sounds in the background, while it isn't too. Once on, each kind has its own switch: new messages, messages you send, actions, your actions, notices, your notices, private messages, your private messages, mentions, highlight words, joins, parts, kicks, kicking someone yourself, quits, someone typing, your notify list coming online and going offline, invites, being kicked, file and chat offers, nick changes, topic changes, connected and disconnected, reactions to you and your reactions. Being kicked, invites, offers and your notify list sound wherever you are in Heydrun; nick and topic changes, like joins, only in the buffer on screen. Joins, parts and quits sound only when their line is shown, so hidden or smart-filtered ones stay quiet. An operator's server notices have four sounds, as Server notices in Settings, Notifications turns them on kind by kind: someone connecting, someone leaving, trouble (a kill, a ban, a flood or a failed oper attempt), and the rest; a netsplit has the netsplit sound. They sound wherever you are in Heydrun.
- **Sounds for messages and events**, shown with In-app sounds on: which buffers' messages, actions, joins, parts, quits, kicks, and nick and topic changes make their sound. **The buffer on screen**, the default; **The buffer you're in, even in the background**; or **Every buffer**. A muted buffer stays quiet unless it's on screen, and a mention or private message elsewhere sounds once, with its alert.
- **Play sounds in the background**: off by default, and needs Keep the connection alive. Heydrun's own sounds play while it isn't on screen too, instead of notification sounds, on the same Sound channel: mentions, private messages, notices to you, invites, being kicked, your notify list, and connecting and disconnecting. The buffer you're in, or every buffer, sounds too if Sounds for messages and events says so, and notifications still vibrate as Android has them set. Android's Do Not Disturb keeps them quiet. Android 17 lets an app play sound in the background only from a foreground service started while it was open, so after the phone restarts they wait until you've opened Heydrun once.
- Each sound has **Play**, to hear it, and **Change**, to use one of Android's sounds or an audio file of your own, or to go back to Heydrun's.
- **All sounds on** and **All sounds off**, under In-app sounds, and **All vibrations on** and **All vibrations off**, under In-app vibration, set every event's switch at once and say what they did.
- **In-app vibration**: a different vibration for each kind of event, with or without its sound, each with its own switch and a **Preview**. **Vibration type** and **Vibration strength** set how they feel: **Haptic effects** uses your phone's own thuds, clicks, swirls, rises and falls where it has them, and pulses where it doesn't; **Pulses** is short pulses of different strengths, for a phone without those effects; **On and off** is for a simple motor that can only buzz, with each pulse at least 40 ms and 60 ms apart so they can be told apart. No two events' vibrations share a shape, and each follows its sound: notice is four quick clicks, like its machine-gun bursts, and a quit a thud, its rumble and a fall, and **Vibrate even on silent** keeps them on in silent mode. They use textures TalkBack doesn't (thuds, swirls, rises and falls), so they stand out from its taps: messages are a knock, mentions two strong knocks and a thud, private messages a swirl and two knocks, a join a heavy thud that settles, a part or kick a swell into a thud, a quit a fall between two thuds, a reaction to you a knock that rises, and your own reaction a light tap. With a screen reader on, Preview waits for its tap to finish first.
- **Sound packs**: **Use a sound pack folder** or **Use a sound pack zip** sets every sound the pack has a file for at once, and **Use Heydrun's sounds** puts them all back. A pack is sounds named after events, such as `join.wav` or `netsplit.wav`; packs made for mIRC With Speech, AdiIRC and irssi-sound work too, and Heydrun's own names (`mention`, `notify_online` or `snd_notify_online`) always match. WAV, OGG, MP3, FLAC, M4A and Opus files are used. A folder is read where it is; a zip's sounds are copied into Heydrun, at most 5 MB each. Sounds a pack leaves out keep what they had.
- **Each event's sound**, with its switch, **Play**, **Change** and vibration, under headings: Messages; Private messages and mentions; Channel events; Your place in a channel; Services and your account; Connection, notify list and files; and Server notices. Besides irssi-sound's, Heydrun has its own, in irssi-sound's style: being made an operator or given voice, and losing either; being banned from a channel, or a channel needing a key or an invite; a netsplit, once for its many quits; someone knocking on a channel; NickServ asking you to identify, logging in to your account (by SASL or NickServ), or the login failing; a new memo from MemoServ; and an operator's server notices: a burst of noise, as the server's notice, then join's or part's two tones as someone connects or leaves, a quick volley ending in a slam for trouble, and a sweep up for the rest.

## Chat & Messages

- **Colourise nicks**, **Show nick icons** and **My nick colour**.
- **Enable mIRC colours** and **Enable ANSI colours**: show the colours people use in their messages.
- **Shrink ASCII/ANSI art**: fits text art on screen.
- **Coloured channel events**.
- **Channel events**: a chip for each kind of event, Joins, Parts, Quits, Nick changes, Topic changes, Kicks and Mode changes, selected while it's shown. **Hide all** or **Show all** changes every one at once. Your own nick changes and kicks against you are always shown. A channel can have its own choice in **Channel settings**: **Same as Settings**, or **Custom for this channel**.
- **Show timestamps**, and under it **Time format**: as the phone does (the default), following Android's 12- or 24-hour clock; 24-hour; 12-hour; or Custom, a Java date pattern such as `HH:mm:ss`. Each choice says how 2:05 PM looks in it, and all but Custom have **Show seconds**, on by default. Then **Timestamp colour**, **Timestamp brackets** and **Nick brackets**.
- **Day changes**: where the day changes between two lines, a heading that says Today, Yesterday or the date (the default); or irssi's "Day changed to 30 Nov 2026", with the time in front as the chat shows it; or nothing. Either heading is one a screen reader can move by. The time is read aloud only while Show timestamps is on, in the format shown, before or after the message, or not at all, as **Read the time** says; that setting is under Accessibility, greyed out while timestamps aren't shown.
- **Show the server's time**, under Show timestamps: off by default, so a new message shows when it arrived by your phone's clock, and a server whose clock is off doesn't put others' messages out of step with yours. On, every message shows the time the server gave it, yours from its echo. Messages played back from history show the server's time either way. Read aloud uses the same time.
- **Hide MOTD on connect**: hides the server's message of the day.
- **Close the buffer when you part**: off by default, so a channel you leave with `/part` or `/leave` stays in the list to read back or rejoin. On, it closes, as in irssi, and its history goes as When you close a conversation says. Being kicked never closes it.
- **Collect links**: off by default. Keeps the links people post, on every network, in a **Links** list, opened from More actions or with `/urls`. The newest 200 are kept, newest first, until Heydrun closes; a link posted again moves back to the top. Links in encrypted buffers are kept only while **Keep encrypted messages**, in Settings, History and logs, is on. **Include your own links**, shown once it's on, keeps the ones you post too. See [The Links list](screen-readers.md#the-links-list).
- **Open buffers at the first unread message**: a buffer with unread messages opens at the first of them instead of the newest. Jump to unread does the same at any time.
- **Swipe to reply**: off by default, so scrolling can't start a reply by accident. Reply is always in each message's actions.
- **Name who you're replying to**: on by default. Replies are an IRCv3 feature, and clients without it show only the line. So in a channel, a reply starts with the nick it answers, such as "alice: ", and everyone sees who it's for. Not in private messages, or when you've started with their nick yourself.
- **Quote the message where replies aren't supported**: off by default. On a server that can't link a reply to the message it answers, what you send starts with the start of that message, such as "alice: (are you around…) - yes", so others can tell what you answered. Off, it's sent as you typed it, after the nick when the setting above is on.
- Hiding events: **Hide hostnames in join/part/quit messages**, **Hide topic on entry**, and **Hide away/back messages**. **Smart filter** shows joins, parts, quits and nick changes only for people who spoke recently, within the number of minutes you choose. If someone speaks soon after joining, their join is shown then. **Group joins, parts and quits**, off by default, shows three or more in a row as one line, such as "3 joined, 1 left"; activate it to show each one. **Fold long messages**, on by default, shows a message of more than 8 lines as its first 8 with Show more; it's always read in full. **Fold netsplits into one line**, off by default, shows a netsplit's quits as one line naming everyone and the two servers, and the joins when they rejoin; member lists update either way.
- **Long pastes**: **Ask before sending long pastes** asks what to do when a message would go out as many lines: send them, join them into one line, or upload them as a paste. **Ask above this many lines** sets when it asks. **Paste service** is where pastes are uploaded. The default is pastebin.cloud.

## Appearance

### Language and theme

- **Language**: Heydrun's language, or System to follow your phone.
- **Theme**: Dark, Light, Matrix, Terminal, High contrast dark, High contrast light, or System default. The high-contrast themes put full-strength text on pure black or white, with one strong colour and an outline round every control; every pairing is at least 7:1.
- **Accent colour**: one of several colours, Wallpaper colours, or Custom.

### Text

- **App font** and **Chat font**: Open Sans, Inter, Monospace, Atkinson Hyperlegible, or a font file of your own. Atkinson Hyperlegible, from the Braille Institute, draws easily confused letters (I, l and 1; O and 0; b, d, p and q) so they're told apart at a glance. **Chat font style** sets regular, bold, italic or bold italic.
- **Font size**: the size of chat text, from 60% to 200%. Reset to 100% puts it back.
- **Chat line spacing**: the space between one message and the next.
- **Font line height**: the space between the lines of one long message.
- **Nicklist text size**: makes the nicklist's text larger or smaller; widening the nicklist still enlarges it too.

### Layout

- **Compact mode**: a slimmer top bar, with smaller buttons and title, for more room for messages. Buttons still take touches over the usual area.
- **Network tabs**: the buffer list shows one network at a time, picked from tabs along the top, instead of every network in one long list. A screen reader reads each tab as its name, its connection and any unread messages.
- **Buffer bar above the message box**: switch networks and buffers from a bar just above where you type, in place of the menu button and the buffer list.
- **Show topic bar**.
- **Landscape layout**: **Show buffer list by default** and **Show nicklist by default**. **Buffer list width** and **Nicklist width** set how wide each pane is, as a share of the screen, the same as dragging the divider beside it.
- **Portrait layout**: **Side pane nicklist** shows the nicklist as a side pane instead of a popup, and **Nicklist width** sets how wide it is.

## Connection

- **Quit message** and **Part message**: sent when you leave a network or a channel without giving a reason, with `/quit`, `/part`, closing a channel or leaving Heydrun. Both take [variables](#variables), such as `$J` or `$model`. Through ZNC, a quit only detaches Heydrun from the bouncer, which stays on the network, so nobody there sees it; ZNC's own quit message, in its network settings, is what's shown when ZNC leaves. Networks running Solanum, such as Libera, show "Client Quit" instead of your message if you quit within five minutes of connecting.
- **Auto-away**: marks you away after Heydrun has been in the background for the number of minutes you choose, and back when you return. An away status you set yourself is left alone. **Away message** is what it says, and takes [variables](#variables). **Also on bouncer connections** is off by default, because a bouncer usually marks you away itself.
- **Show connection status notification**.
- **Keep the connection alive**: keeps Heydrun connected in the background.
- **Connect when Heydrun starts**: on by default. When you open Heydrun, it connects the networks set to connect automatically. Off, you connect them yourself; Reconnect after device restart still connects them after a restart.
- **Reconnect after device restart**: reconnects networks marked auto-connect after your phone restarts, without opening the app. Needs Keep the connection alive, and says so while that's off. **Wait for Wi-Fi** holds the connection until Wi-Fi is up.
- **Auto-reconnect** and **Reconnect interval (seconds)**: whether and how often to retry when the connection drops.
- **Push notifications**: lets servers that support it deliver messages through a push app, such as ntfy, so you can be notified without keeping a connection open. Without a push app installed, the switch is off and says one is needed.
  - **Load ZNC's push module without asking**: shown with Push notifications on, and off by default. Heydrun asks before loading ZNC's push module on your ZNC; with this on, it loads it without asking. See [Push notifications through ZNC](znc-push.md).
  - **Show message text in ZNC push**: shown with Push notifications on, and off by default. ZNC's push isn't encrypted, so with this on the message text passes your push server, such as ntfy, where whoever runs it can read it. Turn it on only for a push server you trust or run yourself. After changing it, choose **Set up push notifications** in the ZNC network's settings again. soju's and Ergo's pushes are encrypted and always show the text.
  - **Message length in ZNC push**: shown with the message text on. How much of a message ZNC sends, 300 characters by default, from 50 to 1000. Choose Set up push notifications again after changing it.
- **Load ZNC's controlpanel module without asking**: off by default. Heydrun uses ZNC's controlpanel module to add, change and delete networks and servers; when it isn't loaded, Heydrun asks before loading it, with **Don't ask again**. With this on, it loads it without asking.
- **Rejoin on kick**: rejoins a channel after you're kicked. A second kick within 60 seconds isn't rejoined.
- **Regain primary nick**: if your nick was taken when you connected, keeps trying to get it back for a few minutes. Not through a bouncer, which keeps the nick itself.

## Extras

What Heydrun does beyond chatting.

### System info

- **System info (/sysinfo)** opens a page of its own, with a switch for each part `/sysinfo` sends, in the order it sends them, and **Back to the usual parts**. **All parts on** and **All parts off** turn every part on or off, and **All revealing parts on** and **All revealing parts off** do the same for the parts that reveal more. **How it's written**, above the switches, sets how values are sent, as other clients' sysinfo scripts let you: **Sizes** in GB counted in 1024s as before, in 1000s as Android's Settings shows storage, or GiB; **Decimal places**, 0 to 2; **Memory and storage** as the total only, total, used and free, or with percentages too; **Time since restart** as "2d 3h 4m 5s", without the seconds, or in words; **Temperature** in °C or °F; and **Between parts**, commas, bars or bullets. Under each switch, and read with it, is what that part sends from your phone, such as "Sends: Cameras: back 50 MP, back 12 MP, front 10 MP", so you know before turning it on. The usual ones are on to start with: Heydrun's version, phone and Android version, processor, memory, storage, graphics, and time since restart. Off until you turn them on: battery charge, battery health, temperature and cycles, battery saver and heat, chip, processor speed, OpenGL ES and Vulkan, resolution, refresh rate and density, screen size, HDR, dark mode, text size and how long the screen waits before turning off, how many screens and each one's size, resolution and top refresh rate (from Android 16 QPR2 a flip or fold phone's other screen too, while it's off), whether the phone folds and how, brand, board and hardware, NFC, fingerprint, UWB, dual SIM, AV1 video and other hardware, number of sensors, cameras and their megapixels, the vibration motor and how many of its eight effects it plays, One UI version on a Samsung, security patch, Google Play system update, kernel and language, time awake since restart, and Heydrun's build, running time, networks and channels. Under **Parts that reveal more**, also off until chosen: how you're online, metered and link speed, screen reader, accessibility features and tools (such as Voice Access), automation apps (such as Tasker), other services using accessibility (such as Phone Link), where sound can play (speaker, wired, Bluetooth, USB or a hearing aid, by kind, never by name), keyboards attached such as a braille display's keys, the keyboard you type with, developer options with USB and wireless debugging, build number and bootloader, baseband version, time zone, mobile carrier and IP addresses. None needs a permission. `/sysinfo` with a part's name sends just that one, and `/sysinfo safe` the parts you have on without those that reveal more; each part is a [variable](#variables) too.

### Now playing

- **Now playing format (/np)**: what `/np` sends. `{track}` is artist - title; the other parts are `{title}`, `{artist}`, `{album}`, `{albumartist}`, `{genre}`, `{year}`, `{tracknumber}`, `{disc}`, `{composer}`, `{show}` (often a podcast's name), `{length}`, `{position}`, `{remaining}`, `{progress}` (such as 1:23/3:45), `{state}`, `{speed}`, `{player}` (the app playing it), `{output}` (where it's heard, such as headphones by name), `{volume}` and `{link}` (a Spotify or YouTube link, where the player gives one). A part the player doesn't give is left out, with its brackets. Start with `/me` to send it as an action. Blank uses `/me is listening to {track}`. Each part is a [variable](#variables) too, `$playstate` for `{state}`.
- **Announce once it has played** and **At most once every**: for buffers set to **Announce what's playing**, in their settings or with `/np auto`. What's playing is said there through the format when the track changes, after it has played 30 seconds by default, so one you skip isn't, never twice running or while paused, and in each buffer at most once every 3 minutes by default.

### Scripts

- **Scripts**: loads and manages `.hex` scripts. See [Scripting](scripting.md).
- **Let scripts load images**: lets scripts show pictures from the internet, such as playing cards. On by default.
- **Scripts can speak**: on by default. A script's `speak` is said through your screen reader or Heydrun's voice, for a spoken cue such as "your turn", a few lines at a time at most, while Heydrun is open and Do not disturb is off. See [Accessible scripts](scripting-for-screen-readers.md).
- **Scripts can read encrypted messages**: on by default. Scripts see encrypted channels and queries as you do, so a script such as translate works there too. Off, they see none of the messages you send or receive there, so none can copy them elsewhere. Commands still reach scripts. See [Encryption](encryption.md#scripts-and-encrypted-buffers).

### Custom aliases

Your own slash commands. Give each one a name, without the `/`, and the command it runs, also without the `/`. You can also manage them with `/alias`. The command can use `$1` to `$9` for the words after it and `$*` for all of them, `$chan` or `$channel` for the buffer you're in, `$net` or `$network` and `$server` for the network, `$nick` or `$me` for your nick, and the [variables](#variables), such as `$model`.

### Troubleshooting

- **Raw protocol log**: shows every line sent and received in a Raw buffer for each network. Passwords are hidden. Useful for reporting problems.

## Privacy

- **Ignore list**: hides messages and DCC offers from the nicks you choose, per network. On servers that offer SILENCE (UnrealIRCd, InspIRCd, Hybrid and others), anyone you ignore completely in private, as `/ignore` does by default, is also blocked on the server, so their private messages, notices and invites never reach your phone at all. If the server's list is full, the rest are ignored on your phone only.
- **Review permissions**: opens the permissions screen again, with what each permission is for: notifications, staying connected, and devices on your network.
- **Ask before opening IRC links**: an `irc://` or `ircs://` link from a web page or another app asks before it connects to a saved network or joins a channel.
- **Read FiSH messages in the older ECB mode**: off by default. FiSH's ECB mode shows when parts of a message repeat and can't tell if they were swapped, so such messages are shown as refused, with a line saying so in their place. Heydrun always sends the safer CBC mode; turn this on only for someone whose client can't send CBC.
- **Send typing indicators**: lets others see when you're typing. Off by default.
- **Show others' typing indicators**.
  On BitlBee, which says so as it connects, directly or through ZNC, typing works with your IM contacts too, as BitlBee's own `TYPING` messages, both ways, once BitlBee is set to send them: `/bitlbee set typing_notice true`, then `/bitlbee save`. A contact who has typed something and stopped shows as pausing.
- **Read receipts**: off by default. In queries, lets people know when you've read their messages, and shows when they've read yours. Shared with HexDroid, it works only when you both use Heydrun or HexDroid with this on; other clients ignore it. It isn't an IRC standard: Heydrun sends a hidden message (a TAGMSG with the `+hexdroid.org/read` tag, naming the newest message you've seen) once you're looking at the newest message with Heydrun open. It passes through the server, so whoever runs it can see when you read. Servers that refuse client tags (CLIENTTAGDENY) don't pass it on. Not to be confused with read markers, which keep your own place in step across your own devices.
- **Answer CTCP requests**: replies to VERSION, TIME, PING and similar requests from other people's clients. Turn it off to ignore them. With it on:
  - **VERSION reply**: your own answer to VERSION, up to 200 characters, with [variables](#variables) filled in, such as `Heydrun v$J on $sysname $sysrelease`. Blank sends Heydrun's version.
  - **USERINFO and FINGER reply**: up to 100 characters, with [variables](#variables). Blank sends your real name.

## Media and files

- **Enable image & video previews**: allows previews for images and YouTube links. Previews load only when you ask for them.
- **Link previews**: shows the title of a linked web page under the message. Heydrun fetches the page itself, so the site sees your IP address.
- **Show avatars**: shows the pictures people set for themselves, in the nicklist and in notifications. Heydrun fetches them from the address each person chose, so those sites see your IP address. Never on a network that uses a proxy.
- **Wi-Fi only**: loads previews only on Wi-Fi.

### File transfers

- **Enable DCC**.
- **Use SDCC (TLS encryption)**: encrypts the files and chats you start. The other person's client must support it too.
- **Download folder**.
- **Lowest incoming port** and **Highest incoming port**: the ports Heydrun listens on for transfers.
- **Trusted senders**, on the File transfers screen: nicks whose file offers are accepted without asking, so transfers can finish while you're away. The list is per network and ignores case. You can also choose **Auto-accept files** on a person in the nicklist, or by tapping their name in chat, and **Stop auto-accepting** to undo it. Only trust people you know. A nick isn't an identity, so an offer is accepted without asking only when its sender is logged in to services as that nick, which the server says when it supports account tags; otherwise it waits for you, with a note saying why. Only files that state a size of up to 1 GB are accepted unattended; larger ones, and ones with no size, wait for you. A sender can have three offers waiting at once, and there can be twenty in all; more are ignored, with a note in the server buffer.

## History and logs

The welcome screen asks about the first three settings here; they can be changed at any time.

### Kept history

- **Keep history**: off by default. Keeps every conversation on your phone, in Heydrun's own storage where no other app can read it, so a buffer opens with what was said before Heydrun last closed, and reaching the top of a buffer shows the lines before. Once nothing older is kept, a server or bouncer that keeps history is asked for more, as before. Each line is kept once, however it arrives, with its time, sender and kind, so it shows and is read just as it was. Your own command results, the server buffer and messages not yet sent aren't kept. A message its sender deletes is replaced in the history with the deletion notice. Turning it off keeps what's kept until you delete it.
These are on a page of their own, **Kept history**, opened from History and logs. The rest show once Keep history is on.

- **Keep history for (days)**: 90 by default; 0 keeps it forever.
- **Delete events sooner**: off by default. Joins, parts, quits, nick and mode changes, the topic shown on joining and CTCPs go after **Keep events for (days)**, 7 by default, while what people said is kept as long as the rest. Under a size limit, they go first.
- **Size limit (MB)**: 0, no limit, by default. Past it, the oldest lines are deleted until the history fits, and the file is made that size. Checked when you change it, each time Heydrun starts, and every 2000 lines kept.
- **Scroll back through messages only**: off by default. Opening a buffer and scrolling back load what people said without the events between, so each page holds more of the conversation. The events are still kept, and searched.
- **When you close a conversation, its history**: is kept, to start with; is deleted; or Heydrun asks each time, offering Keep history, Delete history, which can't be undone, and Export first, with Don't ask again to make the answer this setting. Asked only when something is kept for that conversation.
- **Closed conversations**: those with history kept and no buffer open, each with **Open**, to bring it back with its history, **Export**, as a text file, and **Delete**, which asks first. A network you've deleted has its conversations here too, to export or delete.
- **Export history**: the whole kept history as a zip of text files, one for each conversation, named and written as the logs are. Each conversation's settings have **Export history** for just that one.
- **Delete history**: deletes the kept history for every network, after asking. Deleting a network deletes its history too.
- **Each conversation**: in its Channel settings or Conversation settings, **Kept history** follows the app setting, or always or never keeps that one, as `/chanset history` does. With Keep history off, only the ones set to always are kept.
- Reactions are kept with their message, and messages that mention you too: the Mentions list has them again after Heydrun restarts, and opening one older than what's loaded brings in the kept lines around it.
- **Keep encrypted messages**: off by default, so messages in encrypted channels and queries are kept out of both the history and the chat logs, and they won't be there when you scroll back after a restart. On, they're kept as readable text, like any other, where anyone who gets hold of them can read them. See [Encryption](encryption.md#chat-logs-and-encrypted-buffers).

### Text logs

- **Enable logging**: a plain text file for each conversation, to export or read in other apps. With Keep history off, a buffer opens with the end of its log instead. Once it's on, these show below it:
  - **Log server buffer** (off) and **Log private conversations** (on).
  - **Log joins, parts and quits** (on), with nick and mode changes, the topic on joining and CTCPs.
  - **Keep colours and formatting** (off): IRC's colour and bold codes stay in the file, for a viewer that shows them.
  - **Day changed lines in logs** (on): a file not split by day gets irssi's "--- Day changed Mon Nov 30 2026" as a new day's first line is written. Reading a log back skips these lines.
  - **New log file**: one for each conversation (the default), each day, or each month, as irssi, HexChat and mIRC can. A day's or month's file has its date in its name, such as `#rust.2026-11-30.txt`; reading back, search and export go through every one.
- **Each conversation**: in its settings, **Text log** follows Enable logging, or always or never logs that one, as `/chanset log` does.
- **Log folder**: Heydrun's own storage, or a folder you choose. Other apps that can read that folder can read the logs.
- **Export logs** and **Delete logs**.
- **Keep logs for (days)**: how long logs are kept. 0 keeps them forever. A day's or month's file is deleted once all of it is older; a conversation's one file loses its lines older than that. Checked when Heydrun starts and each day as lines are written.
- **Lines kept per buffer**: how many lines each buffer keeps. The default is 800.

### Server history

- **History fetch limit**: how many past messages to fetch when you join a channel, on servers that keep history. 0 turns it off.
- **Count fetched history as unread** and **Trigger notifications for fetched history**.

## Backup & Restore

- **Export backup**: saves your networks and settings to a file. With **Include passwords**, the server, SASL and proxy passwords, and each network's services login and on-connect commands, are encrypted with a passphrase you choose. Without it they're left out, and you add them again in each network's settings after restoring.
- **Restore backup**: replaces all your networks and settings with the ones in the file. Backups made by HexDroid can be restored too. Afterwards Heydrun names any networks that run commands when they connect, so you can check them first.

## Intro tour

Runs the welcome tour again: your networks, connecting, the buffer list, typing a message, More actions, settings, file transfers, screen readers and keyboards, and **Need help?**, which points to #heydrun on irc.stormux.org and offers to add Stormux back if you removed it.

## About

- **Need help?**, with **Join the support channel**, #heydrun on irc.stormux.org.
- **Documentation & Support**: the guides on Heydrun's website, among them this one, Getting started, Commands, Screen readers, Encryption, Scripting, Troubleshooting and the changelog; **Report an issue**; **Privacy policy**; and **Open website**.
- **Licences**: Heydrun's licence, and those of the libraries, fonts and sounds it includes. **Contributors** names the people who made and tested it.
- **Copy debug info**: a report for a bug report, shown before you take it. It always has the version and build, which commit it was built from, how speech is going (counts only), sounds, scripts, each network's connection details, server, TLS, capabilities and connection history, and recent errors. Each part that can reveal more has its own box, off until ticked: **Include recent raw lines**, the last 100 lines sent and received on each network, with passwords hidden; **Include what was read aloud**, the last 20 lines with their words; **Include changed settings**, those changed from their defaults, with passwords, keys and tokens left out and lists given only as how many; **Include phone details**, your screen reader and other accessibility services, battery and background limits, notification permission and how you're online; and **Include the last crash**, when Heydrun last crashed and where, kept only on your phone, with **Forget the last crash** to delete it. **Hide names**, on to start with, replaces nicks, channels, networks, servers and addresses with stand-ins such as nick1 and #chan1. **Copy** puts it on the clipboard, **Save to file** saves it as a text file where you choose, and **Share** hands it as a file to another app, such as email. Read it through before sharing it publicly.

## More actions

Some items in the More actions menu appear only when they apply. It's in groups, each after a divider: first the conversation you're in (Channel settings or Conversation settings, Secure chat, Pin or Unpin and moving the pin, and Detach on a bouncer); then finding things (Mentions and Notify list with network tabs at the bottom, Links, Find in conversation, Search logs, called Search history with Keep history on, and Channel list); then the network (Edit metadata, Register account, IRCop tools, Networks, Reconnect and Disconnect); then Heydrun's own (Do not disturb, File transfers, Open in a floating window, Scripts, Settings and About); and Exit, last on its own.

A message's actions start with Send again where the server refused it, then Reply, its reactions, Copy and Copy messages, with Delete last, and the message's links after them. A person's start with Open query, Mention and Whois.

- **Edit metadata**: on servers that offer IRCv3 metadata, sets the profile details other clients on the network can see: Display name, Status, Nick colour, Avatar URL, Homepage URL, Pronouns and Bio. Emptying a field and saving removes it from the server.
- **Register account**: on servers that offer IRCv3 account registration, while you aren't logged in, registers an account with the network directly, without services. Fill in the account name (optional), an email if the server asks for one, and a password. If the server sends a verification code, enter it to finish. **Save this password for automatic login (SASL) next time** saves the account and password as the network's SASL login.
- **Open in a floating window**: opens Heydrun in a floating window over other apps, which can be moved and resized. The first time, Android asks you to allow Heydrun to display over other apps.
- **Turn on Do not disturb**, or **Turn off Do not disturb** while it's on: Heydrun's own Do not disturb, until you turn it off, as `/dnd` does. See [Do not disturb](#do-not-disturb).

Each person in the nicklist, and a nick tapped in the chat, also has **Let through Do not disturb**, or **Stop letting through Do not disturb**, to add them to Let these nicks through or take them off.

## Network options

Each network has its own settings. Choose Edit on a network to change them. On a phone the settings are in sections: choose one to open it, and the button at the top, Back, returns to the list of sections. On the list, Cancel leaves without saving, and asks "Discard changes?" first if you've changed anything; Save keeps them.

- **Connection**: Network name, Host, Port, Use TLS and Server type (see [Bouncers](#bouncers)).
- **Identity**: Nickname, Alternate nick, Username (ident) and Real name.
- **Auto-connect & Password**: Connect on app start, Show in channel switcher, Auto-reconnect on disconnect, and Server password (PASS). With Show in channel switcher off, the network is left out of the buffer list and the buffer bar, except while you're in it. Each network on the Networks screen has the same switch.
- **SASL authentication**: logs in to your account as you connect. Turn on Enable SASL, choose the Mechanism, and fill in the Username (authcid) and Password. EXTERNAL logs in with a TLS client certificate instead of a password. ECDSA key logs in with a key Heydrun makes for this network and keeps on the phone: register its public key once with `/msg NickServ SET PUBKEY` and the key (the Copy button gives you the whole command), on networks with Atheme services such as Libera.Chat. SCRAM-SHA-256 and SCRAM-SHA-512 never send your password; with PLAIN chosen, Heydrun switches to SCRAM by itself when the network offers it.
- **TLS client certificate**: a certificate that identifies you. Heydrun can make one just for this network, so you can log in with SASL EXTERNAL. To use one you already have, choose its **Certificate format**: a PEM file holding both the certificate and its private key, a .crt certificate with its .key file, or PKCS#12 (.p12 or .pfx). **Key password** is for a key that's encrypted.
- **Auto-join channels**: one per line, written `#channel` or `#channel key`.
- **Post-connect commands**: commands to run once connected. **Delay before commands (seconds)** waits before running them. **Service auth command**, such as `/msg NickServ IDENTIFY password`, runs first, before channels are joined, for networks without SASL. In the additional commands, one per line, `;wait 3` at the end of a line pauses 3 seconds after it, and [variables](#variables) are filled in, such as `/me is on a $model`; a line with a password in it, with IDENTIFY, ID, LOGIN, AUTH, PASS, OPER, GHOST, REGAIN, RECOVER, RELEASE or VHOST in it, is sent as written, so a password with a `$` in it isn't changed. The Service auth command is always sent as written.
- **Identify again when NickServ asks**: with a Service auth command, on to start with, but off for a bouncer, whose own NickServ module, such as ZNC's nickserv, can do it there. When NickServ asks you to identify after you've connected, as when services restart or you get your nick back, Heydrun sends the Service auth command again and says so in the server buffer. Only on the network's own nick, so a password isn't tried for someone else's nick; only to the network's own NickServ, so someone who takes the nick while services are away isn't sent your password; only when you aren't logged in; and not twice within 30 seconds.
- **Services host**: with a Service auth command, the user@host or host NickServ is answered from, such as `NickServ@services.libera.chat`, so a NickServ from anywhere else isn't sent your password. Blank trusts the NickServ that first speaks after you connect.
- **NickServ's name**: the nick of the network's account service where it isn't NickServ, as ZNC's NickServName, for its sounds and for identifying again. Blank for NickServ.
- **Proxy (SOCKS/Tor)**: sends this network's connection through a SOCKS5 or SOCKS4a proxy. The Tor (Orbot) and Tor Browser choices fill in the details for Tor. Addresses are looked up through the proxy, so .onion addresses work.
- **Character encoding**: Auto is recommended. It starts with UTF-8 and detects other encodings.
- **Notifications**: **Notify on errors**, off by default, shows a notification for server and connection errors; a brief reconnect never notifies. **Read aloud on this network**: follow the app setting, all messages, only mentions, or off, for the network's buffers without a Read aloud choice of their own; off quiets the whole network at once. **Mute highlights from** lists senders, one per line, whose messages never highlight or notify: a plain nick, an IRC wildcard (`*` and `?`), or a regular expression between slashes, such as `/^(travis|circleci)/`. Their messages still appear in the channel.
- **IRCv3.x Capabilities**: the IRCv3 features Heydrun asks the server for. The basic ones are on by default; **Advanced IRCv3 caps** shows the rest.

### Certificates

- **Allow insecure plaintext**: shown with Use TLS off. Heydrun connects without TLS only with this on, and warns you first.
- **Allow invalid certificates**: for servers with self-signed certificates. With this on, Heydrun remembers the server's certificate the first time and warns you if it changes (trust on first use).
- **Pinned certificate fingerprints**: the certificates remembered that way, listed so you can compare them. They're used only while Allow invalid certificates is on. If the server's certificate changes, **Trust this server too (round-robin DNS)** adds the new one beside the others, for an address that leads to several servers, and **Reset & re-pin** forgets them all, so the next connection remembers afresh.
- **Trust these certificate names**: shown when the server's certificate is for another name, listing the names it's for. **Stop trusting these names** takes them off again.
- **STS policy active**: if a server publishes a Strict Transport Security policy, Heydrun always uses TLS for it and doesn't let you bypass certificate errors, until the policy ends. **Forget STS policy for this host** clears it early; Heydrun learns it again on the next TLS connection if the server still sends it.

### Bouncers

**Server type**, in the network's Connection settings, says what kind of server this is:

- **IRC server**, the default: right for most servers. Once connected, a server offering ZNC's or soju's own features is treated as that bouncer, and the editor says what it found, such as "Detected: soju", with a button to set Server type to that bouncer. Ergo's always-on is offered too (see [Ergo](#ergo)).
- **IRC server, never a bouncer**: for a server wrongly taken for a bouncer.
- **ZNC bouncer** or **soju bouncer**: for choosing one of the bouncer's networks or naming this device, which go into the login and so must be set before connecting.
- **Other bouncer (user/network)**: for other bouncers that take `user/network`.

As a bouncer, Heydrun skips auto-join, because the bouncer keeps you in your channels, and asks for the messages you missed.

- **The login**: with ZNC, soju or Other chosen, Heydrun combines your username with the network and client ID as each expects: soju `user/network@clientid`, ZNC `user@clientid/network`, Other `user/network`.
- **Network name (optional)**: which of the bouncer's networks this profile connects to.
- **Client ID (optional)**: a short name for this device, such as `phone`. Bouncers that support it keep separate history for each device.

For soju, SASL is the recommended way to log in; leave the SASL username blank to use the bouncer username. For ZNC, the Server password (PASS) is the usual way, and SASL works only on ZNC versions that accept it from clients, such as ZNC 1.10 with its saslplainauth module. In the Server password, enter just the password. For ZNC, Heydrun adds the username, network and client ID in front when they're set; for soju, it sends them in the login's user name instead, as soju expects.

The guides [Using ZNC](znc.md), [Using soju](soju.md) and [Using Ergo](ergo.md) go through each one.

#### ZNC

- **Playback**: shown for ZNC. With ZNC's playback module loaded, **Missed messages**, the default, plays each channel and query from the last line Heydrun saw in it, even after Heydrun was closed. **Everything ZNC kept** plays the whole of each buffer every time you connect. **Off** doesn't use the module, so ZNC replays its buffers its own way.
- **Clear ZNC's copy after playback**: once a buffer is played here, ZNC forgets those lines, for all your clients. Leave it off if you also use ZNC from another device.
- **Client ID**: ZNC logs this device in as `user@phone/network`, which modules such as clientbuffer use to keep this device's place apart from your other clients'.
- **Set up push notifications**: shown while connected to ZNC. Asks whether to set up ZNC's push module for this network only or for all networks on the ZNC account, then asks ZNC which modules are loaded, loads push if needed and points it at your push app; ZNC's answers appear in the server buffer. **Show the commands**, in the same dialog, writes those commands into the server buffer to send by hand instead. The network's settings then say how push is set up. The message text is left out unless **Show message text in ZNC push** is on, in Settings, Connection. See [Push notifications through ZNC](znc-push.md).

Heydrun also shows your messages from other clients, and buffextras' lines as the events they were. See [Using ZNC](znc.md) for all of it.

#### soju

- **Bouncer networks**: on the Networks screen, a connected soju or ZNC profile with no network name lists the bouncer's networks, with each one's state, whether Server type is set to the bouncer or it was detected. **Refresh** asks again. With Server type set to soju bouncer or ZNC bouncer, **Import** or **Import all** adds them as profiles here, and on soju, **Add network** and each network's actions add, change or remove them on soju itself.
- **Use this phone's certificate for soju**: shown while logged in to a soju that offers it. Asks soju to remember the certificate Heydrun connects with, so you can log in with SASL EXTERNAL instead of a password.
- **Load older**, at the top of a buffer, fetches earlier messages from soju's history, and Search logs searches it too.
- Where you've read up to, buffers muted until you turn them back on, and pinned buffers are kept in step with your other soju clients. **Share mutes with soju** and **Share pins with soju**, in the network's settings, turn the last two off.
- **Upload file**: on servers that offer file uploads, such as soju, the message field has an Upload file button. The file's link goes into your message, so you can add to it before sending.

See [Using soju](soju.md) for all of it.

#### Ergo

Ergo is an IRC server, not a bouncer, but it can keep you connected while no app is (always-on), with history kept on the server. With Server type at IRC server, the network editor shows **Stay connected on the server (always-on)** once connected, to turn it on or off, and `/persistence` does the same by typing. **Device name**, shown there too, names this phone, such as `phone`, so Ergo tracks what it missed apart from your other devices; Heydrun adds it to the login as `account@phone`, only on Ergo and only with SASL PLAIN. See [Using Ergo](ergo.md).

#### Bouncer commands

`/znc`, `/playback`, `/controlpanel` (or `/cp`) and `/bouncerserv` (or `/bnc`) send commands to ZNC and soju, with suggestions as you type, and `/detach` leaves a channel while the bouncer stays in it. See [Commands](commands.md#bouncers).

## Variables

Your own CTCP replies, your quit, part and away messages, aliases, and Post-connect commands fill these in as they're sent. irssi's letters come first; the rest are your phone's, read only when a message uses them, and none needs a permission Heydrun doesn't already have, so the Wi-Fi network's name isn't among them.

- `$J` (or `$j`) Heydrun's version, such as 1.8.3; `$N` your nick; `$Y` your real name; `$Z` the time, in UTC through a proxy; `$$` a dollar sign.
- `$sysname` Android, `$sysrelease` its version, such as 16, `$sdk` its API level, such as 36, `$patch` the security patch, `$kernel` the kernel version, `$locale` your language, such as en-US.
- `$manufacturer` and `$model`, such as samsung SM-F776U1 (Android doesn't give the name the phone is sold under), `$device` its codename, `$soc` the chip, `$sysarch` the processor type, `$cpu` the cores and processor, `$gpu` the graphics.
- Each `/sysinfo` part as a variable, its value alone: `$batteryhealth`, `$power`, `$chip`, `$cpufreq`, `$gles`, `$display`, `$screen`, `$screens`, `$fold`, `$hardware`, `$features`, `$sensors`, `$cameras`, `$haptics`, `$software`, `$sleep`, `$netdetail`, `$accessibility`, `$heydrun`, `$services`, `$audio`, `$keyboards`, `$keyboard`, `$developer`, `$build`, `$baseband`, `$timezone`, `$carrier` and `$addresses`, and `$graphics` as `$gpu`.
- `$memory` the memory, `$storage` the free and total storage, `$resolution` and `$refresh` the screen, `$battery` the charge, such as 54%, `$uptime` how long the phone has been on, `$network` how it's online, such as Wi-Fi, and `$screenreader` the screen reader on, such as TalkBack.

So `Heydrun v$J on a $manufacturer $model, $battery` might quit with "Heydrun v1.8.3 on a samsung SM-F776U1, 54%". A variable without a value, or a name Heydrun doesn't know, stays as written; in an alias it's left empty.

## Settings by command

Every setting can also be read and changed by typing a command. Names are the setting's name in lower case with underscores, such as `group_presence` or `speech_engine`.

- `/set` lists every setting and its value. `/set speech` lists the ones whose name contains "speech".
- `/set group_presence on` changes one. Choices are typed as words, such as `/set speech_engine text_to_speech`.
- `/set -default group_presence` puts it back to how it started.
- `/toggle group_presence` turns an on/off setting the other way.
- `/set speech_levels +JOINS -CRAP` changes what's read aloud, with irssi's level names. See [Screen readers](screen-readers.md) for the names.
- `/chanset` shows this buffer's own settings: `/chanset speech mentions` (all, mentions, off or default), `/chanset mute on` or a length such as `/chanset mute 8h` (`30m`, `1d`, `1w`), `/chanset highlight word another`, `/chanset typing sound` (off, sound, speak, both or default), and `/chanset pin on`.
