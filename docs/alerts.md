# Sounds, vibration and alerts

Heidrun can let you know what's happening with sounds, vibration, captions, a flash round the screen and the camera light, and hold them all back with its own Do not disturb. How these fit with Android's notifications is in the [settings reference](reference.md#how-sounds-and-notifications-work).

## Sounds and vibration

Heidrun can play a short sound and a vibration for what happens in the buffer on screen: new messages, your own messages, actions, notices, private messages, mentions, highlight words, joins, parts, kicks, kicking someone yourself, quits, and nick and topic changes. Being kicked, invites, file and chat offers, notices written to you, such as NickServ's, people on your notify list coming online or going offline, and connecting and disconnecting sound wherever you are in Heidrun, and someone typing wherever you are while Heidrun is open. Turn them on in Settings, In-app sounds, with **In-app sounds** and **In-app vibration**; each kind of event has a page there, under Sounds for each event, listing its events with Preview and Change, and a [sound theme](sound-themes.md) can change them all at once. Heidrun's own sounds, in irssi-sound's style, cover what it has none for, including being opped, deopped, voiced or devoiced, being banned or finding a channel locked, a netsplit, a knock, NickServ asking you to identify, logging in or failing to, and a new memo; these sound wherever you are. Others are off until you turn them on: wallops, failing to connect or to send, someone you write to being away, someone going away or coming back, being marked away yourself and back again, what you do yourself (giving or taking away voice or op, banning and unbanning, changing a topic, inviting someone and changing your nick), CTCP requests, file transfers finishing or failing, encryption on or off, high lag, and getting around Heidrun (opening, closing and going between conversations, copying, reaching the last message as you review them, and a command that doesn't work). Joining and leaving a channel yourself, an upload finishing, and a repeat alert in the background can have sounds of their own too. **Sounds for messages and events** chooses whose messages and events sound: the buffer on screen, the buffer you're in even in the background, or every buffer. With **Play sounds in the background** and Keep the connection alive on, the ones that play wherever you are, and mentions and private messages, play while Heidrun isn't on screen too, instead of notification sounds. With **Vibrate in the background** on, they vibrate there too, as In-app vibration has them, instead of with their notifications' vibration, with or without their sounds. Each event has a sound switch and a vibrate switch of its own, so something can vibrate without a sound or sound without vibrating. Its **Preview** plays what those switches have on, or both while both are off, and **Change** picks another sound for it. **Sound volume** set to Accessibility volume makes the sounds follow your screen reader's volume, and play even when your phone is on vibrate or silent.

A mention of your nick and a highlight word have sounds of their own, so you can tell which it was; with Heidrun's own sounds, a mention is irssi-sound's hilight sound and a highlight word two quick rising chirps. While Heidrun is open, mentions and private messages in other buffers play the in-app sounds at the same volume too. While it isn't, their notifications follow Android's ringer and Do Not Disturb by default, as other apps' do; set **Notification sounds in the background**, under Notifications, to **At Heidrun's sound volume** to hear them at your screen reader's volume through silent mode and Do Not Disturb. Losing a connection, a failed login, being kicked or invited, your notify list and failed transfers notify while Heidrun isn't open. The sounds Android plays for notifications are separate from the in-app ones, and are changed in Notification categories, network by network; [Changing sounds](reference.md#changing-sounds) walks through it. The [settings reference](reference.md#how-sounds-and-notifications-work) explains it all.

So that sounds don't pile up, Heidrun spaces them out, as **Sound flood protection**, in Settings, In-app sounds, sets; to start with, as follows. After a message or event sound, another within a quarter of a second is left out (**Time between sounds**). That includes the notifications for people on your notify list coming online or going offline, server notices, invites and file transfer offers: one held back still appears, without sound or vibration. Mentions and private messages have their own quarter second, so an event can't take their place (**Time between mentions and private messages**). Important events, such as logging in, encryption starting or ending, a file transfer done or being kicked, always play, however soon they come (**Always play important events**). After 8 mentions or private messages in 10 seconds, the rest are notified without sound and vibration until none has come for 3 seconds (**Quiet floods of alerts**). When you come back after missing messages, such as after your phone was off, a mention or private message more than 2 minutes old when it arrives, by push or played back by your bouncer, is catching up: the first of them sounds and vibrates, and the rest, on every network, are notified without sound and vibration, each showing when it was sent (**When catching up on missed messages** and **Count as missed after**). A message said meanwhile still sounds. Your own messages' sounds, connected and disconnected, someone reacting to your message, and Preview are never held back. **Limit floods of sounds**, off, turns all of this off. See [In-app sounds](reference.md#in-app-sounds) for each setting.

The vibrations use textures TalkBack doesn't, so they stand out from its taps: a message is a rise, a mention a thud, a rise and a fall, a highlight word two knocks and a rise, a private message a swirl and a fall, a join a knock and a rise, a part a knock and a fall, a kick a fall and two thuds, and a quit two thuds and a fall. Every vibration follows the notes of Heidrun's own sound for it, and stays the same with a sound theme: a tone or knock is a thud, a pluck a click, a run of plucks a swirl, a sweep a rise or a fall, and a note higher or lower than the last one rises or falls, so being opped rises and being deopped falls. With a screen reader on, Preview waits for its own tap to finish first.

## Captions, flashes and the camera light

In Settings, Accessibility, under Hearing:

- **Captions for sounds**: off by default. A short caption at the top of the screen says what each sound is for, such as "Joins: alice"; it shows whether or not sounds are on. Screen readers don't read the captions, as speech and sounds already say these.
- **Camera light for mentions**: off by default. The camera light blinks twice when you're mentioned or sent a private message while Heidrun is open.
- **Flash for mentions**: off by default. A coloured frame shows round the screen for a moment when you're mentioned or sent a private message while Heidrun is open.

## Mention and private message notifications

Each conversation has one notification, with the messages it has for you, and three buttons:

- **Reply**: type or say a reply without opening Heidrun. It's added to the notification as yours, and the notification stays, without sounding again, so you can see what you sent and reply again.
- **Mark as read**: marks the conversation read, here and on your bouncer or server where it keeps read markers, and clears the notification.
- **Mute for 1 hour**: no notifications for that conversation for an hour, and clears this one.

On a smartwatch paired with your phone, these notifications show on the watch too, with no Heidrun app on the watch. Reply is offered on the notification itself, and dismissing a notification on the watch dismisses it on the phone, and the other way round.

## Do not disturb

Heidrun has a Do not disturb of its own, for when you want IRC quiet but your phone and screen reader as usual: in a meeting, at night, or while you read something else. It's separate from Android's Do not disturb, which still applies as well.

While it's on, Heidrun holds back:

- reading new messages aloud, reading mentions and private messages from other buffers, and saying a new private conversation has opened,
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

With **Away during Do not disturb**, in the same section, Heidrun marks you away on every network with the message "Do not disturb", and back when it ends. A network that connects meanwhile is marked away too. If you were already away, your own away message is left alone.
