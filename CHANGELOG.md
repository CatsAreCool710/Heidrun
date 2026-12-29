# Changelog
All notable changes to Heidrun are documented here, including HexDroid's history from before the fork. From 1.8.3 on, each version's changes are grouped as Added, Changed, Removed, Fixed and Security, in the style of [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), one line each; the user guide has the details.

## [1.9.10] Unreleased
### Added
- Ten more sounds and vibrations, in irssi-sound's style and off until you turn them on in Settings, In-app sounds. A new page, Getting around Heidrun, has You open a conversation, You close a conversation, You go to another conversation, Something is copied, No more messages that way and A command doesn't work. Channel events has You join a channel and You leave a channel, Notify list and files has An upload finishes, and Private messages and mentions has A mention or private message still waiting, for Repeat alerts in the background. Themes can change them, as `buffer_opened`, `buffer_closed`, `switched`, `copied`, `edge`, `command_failed`, `own_join`, `own_part`, `upload_done` and `reminder`, and scripts can play them.
- Choose a known network, in Connection when you add a network: search about 80 public networks, and the one you choose has its name, host, port and TLS filled in.
- Text-to-speech engine, Voice, Voice volume follows, Voice volume and Try voice, in Settings, Accessibility, Voice, shown with Speak with set to Text-to-speech or Read aloud when Heidrun isn't open on. Heidrun's own voice can be any text-to-speech app installed and any of its voices, each read by language and name, and can follow the media volume rather than the accessibility volume, and be quieter than it. Try voice says a line with them at once. Heidrun already in use speaks as before: the phone's default engine and voice, at the full accessibility volume.
- Read aloud when Heidrun isn't open, in Settings, Accessibility, Voice, off to start with: once you leave Heidrun, mentions and private messages, or what's read while it's open, are read in Heidrun's own text-to-speech voice, whichever Speak with is, as long as Heidrun stays connected in the background. Back in Heidrun, Speak with reads again. It's quiet during calls, waits for a notification's sound to play, and turns other sound down while it speaks. Nothing is read while the phone is locked unless Also while the phone is locked is on, and even then an encrypted message is read only as who sent it and where. Do not disturb, muted buffers, each buffer's Read aloud choice and `/speechignore` still apply. `/tts background on` and `/tts background off` turn it on and off. If text-to-speech can't start, messages wait for it while it's tried again each minute, and one notification says so if it still can't. While Keep the connection alive is off, the switch says it needs it.
- Sound flood protection, in Settings, In-app sounds, a page of its own: Limit floods of sounds, When catching up on missed messages (One sound, No sound or A sound for each message) and Count as missed after, Time between sounds, Time between mentions and private messages, Always play important events, and Quiet floods of alerts, with how many alerts in how long, and the lull before sound comes back. `/set sound_flood` and `/set alert_flood` set the two times in milliseconds. To start with, sounds are spaced out as before.
- Vibrate in the background, in Settings, In-app sounds, beside Play sounds in the background, off to start with: while Heidrun isn't on screen, what can sound there vibrates as In-app vibration has it, with Play sounds in the background on or off, in place of the notification's vibration and Vibrate for mentions and private messages, so nothing vibrates twice. When Android's Do Not Disturb is on applies to it too.
- Repeat last speech: the last thing Heidrun read aloud, said again, wherever it came from: another buffer, a connection alert, a command's answer or a script. `/again` does it, with `/again 2` for the one before and so on up to 20, as do Ctrl+Shift+R, which can be changed in Settings, Keyboard, and Repeat last speech in the message field's actions.
- Filters for one channel, to hide a file bot's adverts and the like only there: `/filter here` with a pattern, or Filters in Channel settings, one per line. What they hide makes no sound or notification, isn't read aloud, counted or logged, and stays out of history. A message that mentions you always shows. `/filter` still works everywhere; to hide the word "here" everywhere, type `/filter *here*`.
- Sounds and vibrations for away, in irssi-sound's style and off until you turn them on: Someone goes away and Someone comes back, in Settings, In-app sounds, Channel events, and You're marked away and You're no longer away, in Services, your account and encryption. Others are heard where the line about them shows, and in any buffer for someone on your notify list, on servers that tell Heidrun who goes away. Themes can change them, as `gone_away`, `back`, `own_away` and `own_back`, and scripts can play them.
- Sounds and vibrations for what you do yourself, in irssi-sound's style and off until you turn them on in Settings, In-app sounds, Channel events: You give someone voice, You take someone's voice away, You make someone an operator, You take someone's operator status away, You ban someone, You unban someone, You change a topic, You invite someone and Your nick changes. Each is heard once the server says it's done, however you did it. Themes can change them, as `own_voice`, `own_devoice`, `own_op`, `own_deop`, `own_ban`, `own_unban`, `own_topic`, `own_invite` and `own_nick`, and scripts can play them.
- How long someone has been away: as they come back, "bob is back (away for 25 minutes)"; in their actions from the nicklist; and with their away message when you write to them or look them up with `/whois`. It's left out when Heidrun didn't see them go. `/awaylist` lists who is away in a channel, for how long, and their away messages. When you come back yourself, the server buffer says how long you were away.
- Mark me back when I talk, in Settings, IRC, Away, off to start with: if you're away and send a message, an action or a reply, you're marked back first.
- Answer private messages while I'm away, in Settings, IRC, Away, off to start with: each person who writes to you privately gets your away message once, as a notice, until you're back. How soon someone is answered again, how many people at once, and how old a message can be are settings too.
- Tell channels you choose when you go away: turn on Say here when I go away in a channel's settings, or use `/awaytell` there. With `/away` and `/back`, it sees an action such as "alice is away: lunch", and "alice is back (away for 25 minutes)", at most once every 5 minutes, which you can change in Settings, IRC, Away.
### Changed
- Kicks, You kick someone and File transfers failed have new sounds and vibrations, easier to tell apart: a kick sounded nearly the same as a part, and a failed transfer much like a finished one.
- Sounds and vibrations are spaced out. A message or event sound within a quarter of a second of another is left out, and so is a mention or private message within a quarter of a second of another, so an event can't take its place. Notifications for the notify list, server notices, invites and file transfer offers are spaced out with the other event sounds: one too soon after another still appears, without its sound or vibration. After 8 mentions or private messages in 10 seconds, the rest are notified silently until none has come for 3 seconds. Your own messages' sounds, connected and disconnected, someone reacting to your message, and important events such as logging in, encryption on and off, a file transfer done and being kicked aren't held back.
- Read the topic when you join, in Settings, Accessibility, Read aloud, is on now, in Heidrun already in use too; turn it off if you'd rather not hear it. It reads the topic of a channel you join yourself, not of each one joined for you as a network connects.
- Your own joins are shown even with Joins hidden in Channel events, as your own nick changes are.
### Fixed
- EFnet, QuakeNet and Undernet, in the networks Heidrun comes with, were set to TLS on port 6697, where they don't answer or have no valid certificate. They're on port 6667 without TLS now, marked No TLS, and Heidrun asks before connecting to one without encryption. In a list you already have, one changes only if you haven't changed how it connects or trusted its certificate.
- A private conversation you had closed could come back after reconnecting through soju or Ergo, with nothing new in it, when the server listed it with a later time than its last message, as soju does when it keeps its history in files. It opens now only when someone has written since you closed it.
- After reconnecting to a bouncer that plays back what you missed oldest first, without marking it as history, each missed mention and private message could notify, play a sound and be read aloud as if new. A message more than 10 minutes older than the server's clock is now taken as history, so it's shown and logged but only notifies with Trigger notifications for fetched history on.
- A notification from push showed the time it arrived, not when the message was sent, so one held back while the phone was off or out of reach looked new. It shows when the message was sent now, as one over the connection does.
- After the phone was off or out of reach, every mention and private message missed meanwhile, pushed or played back by a bouncer, played its sound and vibrated as it arrived, one after another on every network. Now a message more than 2 minutes old when it arrives is caught up on: the first sounds and vibrates, and the rest are notified silently, each at the time it was sent, while a message said meanwhile still sounds.
- Play sounds in the background said that after the phone restarts, its sounds wait until you've opened Heidrun once, but many phones play them straight away. It doesn't say so now; the guide says only that on Android 17 some phones may keep them quiet until then.
- Delete logs, in Settings, Logging, could leave the newest lines: ones still waiting to be written were written again after it. It also said the logs were deleted when some couldn't be. Waiting lines go too now, and it says when something couldn't be deleted.
- Lines said while a network was being renamed could be left in a log under its old name, out of its scrollback. They go in its own log now.
- Turning Auto-reconnect off, for all networks or for one, while a network was waiting to reconnect didn't stop it: it still connected once more. The wait ends at once now, and the network shows as disconnected.
- Opening Heidrun again during the 15-minute pause of an unstable network connected it at once with Connect on app start on, ending the pause. The pause holds now, and the network connects when it's over, or when you connect it.
- Disconnecting a network, or all of them, just as Heidrun was about to connect it by itself, as when you come back to Heidrun, when the phone's network returns or as Heidrun starts, could be undone a moment later. It stays disconnected now.
- Two quick changes to networks could undo each other, such as Connect on app start and then Show in channel switcher, or moving a network just after changing it. Each change is saved over what's stored now, so both are kept.
- After changing New log file, in Settings, Logging, scrollback read back from the log could leave out the newest lines and show older ones: once daily or monthly files were turned off, or changed for one another. Lines are put together by their own times now, whichever files they're in.
- A file you'd stopped sending could still be resumed by the other person: Heidrun agreed to resume it, then sent nothing. Resuming is only for a send still going on now.
- With DCC send mode on Passive, a file nobody accepted within two minutes was shown as Cancelled, with no sound or notification. It's a failed transfer that timed out now, as it is with Auto.
- Choosing the same log folder again, after Heidrun lost access to it, could leave logs going to internal storage, with the warning still there, until Heidrun was restarted. The folder is tried again at once now, and the warning goes if it can be reached.
- A file being received couldn't be cancelled, and never ended, while the storage it was being saved to was stuck. Cancelling ends it within a few seconds now, and one whose storage takes nothing for two minutes fails and says so.
- Joining a channel wasn't read aloud: "Now talking on" waited for joins to be read, which start off, and even with them on it came before the channel opened. It's read now in the channel you're in, whenever messages are read aloud, and no longer leaves the channel you've just opened with an unread line.
- With Hide topic on entry on, `/topic` showed nothing. It shows the topic now, and it's read aloud like any other reply from the server.
- A conversation's own setting, just changed, could go back to how it was until the next change or a restart, though it was saved.
- `/ban` with `d`, by domain, could ban far more people than meant: for bob.me.uk everyone under me.uk, and the same for id.au, duckdns.org and other endings people register names under, and for the hidden hosts Undernet and QuakeNet give, everyone who has one. It stops at the domain someone registered now, and a hidden host is banned as it is. An IPv6 address is banned with its /64, which is one customer's, where a much smaller part was. `/kb`, `/mute`, `/unban` and `/unmute` do the same.
- `/ban` with `a`, by account, matched nobody on InspIRCd 3, as it used that server's letter for a real name. It uses the one for an account now.
- A mask typed as the server writes it, such as `/ban ~account:bob`, or one such as `bob*`, was taken for a nick and looked up. It's sent as typed now, by `/kb`, `/mute`, `/unban` and `/unmute` too, and `/knockout` with any mask lifts the ban it set, where the ban stayed for good.
- `/kline` and `/dline`, and their buttons in IRCop tools, set a permanent ban with the time as its reason on Solanum, charybdis, ratbox, Hybrid, Bahamut and Ergo, which want the time before the mask. It's put where the server wants it now, in a unit it knows.
- With the phone's clock ahead of the server's, a reply sent within that many seconds of your last message, while Heidrun was closed, could be left out when it caught up. What you send is kept with the server's time now, and its message ID.
- With the phone's clock ahead of the server's, even by a few seconds, a reply played back later could go above the message of yours that it answered. What you send, and Heidrun's own lines, are put in order by the server's clock now. The time they show is still your phone's, unless Show the server's time is on.
- With the phone's clock more than a minute off, a message of yours that a bouncer played back without an ID could be shown and kept twice.
- With the phone's clock behind the server's, a conversation could open without its newest kept messages.

## [1.9.9] 2026-12-16
### Added
- Close, for the conversation you're in, in the More actions menu.
- A message's actions list the channels it mentions, to join.
### Changed
- Each event in In-app sounds has one Preview in place of Play and a separate vibration Preview. It plays what the event's switches have on, its sound, its vibration or both, and both while both are off. For a mention, a highlight word and a private message it plays what a real one does: its sound with In-app sounds off too, and its vibration as Vibrate on highlight says with In-app vibration off. With a screen reader on, the sound waits for its tap as the vibration does, so they play together.
- With more than one network connected, their keep-alive pings go out together, and so do the notify list's checks on servers without MONITOR or WATCH, so the phone's radio wakes once for them rather than once for each network.
- Scripts can read encrypted messages, in Settings, Extras, is off in a new install, so no script sees what you send or receive in an encrypted channel or private conversation until you turn it on. Heidrun already in use keeps what it had: on, unless you turned it off.
- A topic longer than the server allows, set with `/topic` or in Channel tools, is still cut to fit, and Heidrun now says that its end was cut off.
- Upload as a paste, in the dialog for a long paste, names the site the text goes to, such as pastebin.cloud or the network's upload service, before you choose it.
- A reason typed after `/quit` is sent as typed, as one after `/part` or `/away` is. Variables such as `$N` for your nick are filled in only in the default quit and part messages from Settings.
- `/exit` closes Heidrun, as Exit in More actions does: it quits every network, with the reason typed after it or your quit message, and closes. It was another name for `/quit`, which still disconnects only the network you're in, as `/bye` and `/signoff` do. An `/exit` alias you made yourself still runs instead.
- Answer CTCP requests, in Settings, Privacy, is off in a new install, so nobody who asks learns your phone's time zone, Heidrun's version or your real name until you turn it on. The requests are still shown. Heidrun already in use keeps what it had: on, unless you turned it off.
- After a failed retry, Heidrun waits the Reconnect interval as set, then twice as long each time, up to 3 minutes or the interval if it's longer; the first wait was twice the interval. Networks that drop together, as when a bouncer restarts, are retried half a second apart rather than all at once.
- A network's Auto-connect switch on the Networks screen is called Connect on app start, as in the network's settings, and says what it decides: whether the network connects when Heidrun starts. Turning it off doesn't end a connection you have, which still comes back after a drop, and after Android closes Heidrun with Keep the connection alive on. Connect when Heidrun starts, in Settings, says that either way, networks that were connected when Android closed Heidrun come back.
- Remove, for a script on the Scripts screen or its page in Browse scripts, asks first, as it deletes the script and what it saved.
- Delete, in a network's details on the Networks screen, asks first, as it deletes the network with its saved passwords, encryption keys and client certificate.
- Import file, on the Scripts screen, asks before a file replaces a script of the same name, and Paste refuses a name you already have, as New script does, instead of either replacing that script and your changes to it.
- The Send page of File transfers says which network a file or DCC chat goes on, in a Network drop-down list of the connected networks, where it used whichever network was open without saying so.
- Network, on the Ignore list and Trusted senders screens, and DCC send mode, on File transfers, are drop-down fields like Heidrun's other choices, rather than a button beside their name.
- A conversation with one person is called a private conversation throughout, not a query: Query settings, in More actions, is Conversation settings, Open query, for a person in the nicklist, is Private message, and one opening is said as "New private conversation with alice".
- Settings named for turning something on are named for what they are: Enable mIRC colours and Enable ANSI colours are mIRC colours and ANSI colours, Enable image & video previews is Image & video previews, Enable DCC is DCC, Enable logging is Keep text logs, as on the welcome screen, a network's Enable SASL is SASL login, and Set away while on, under Do not disturb, is Away during Do not disturb.
### Removed
- +AGE and +AGM encryption are removed. OTR and FiSH remain. On the first start after the update, the keys and identities +AGE and +AGM kept are deleted. A channel or private conversation that used one is no longer encrypted, and says so once, the first time it's shown. Messages from people still using +AGE or +AGM are shown as they were sent.
- Scripts' `age.*` commands and functions, and their `SIGNAL:AGE_*` events, are removed with +AGE.
### Fixed
- Heidrun could close when a network connected again just as its previous connection ended, or when reconnecting with the screen off took longer than expected.
- When the phone's clock was set while connecting, the few seconds after joining a channel or connecting to ZNC, in which lines without a replay mark are taken for a replay, could end at once or run on: replayed lines could notify as new, or new ones be taken for a replay. Those seconds are timed on a clock that can't be set now.
- The lag shown was wrong after the phone's clock was set forward, and `/lagcheck` on a busy connection counted the time its check waited behind lines being sent, so either could play Lag high when the link was fine. Lag is timed from when the check is sent, on a clock that can't be set.
- A server adding or withdrawing a feature while connected, as when its services come back, could now and then end the connection with an error, or make a message you were sending fail, if it came at the moment that feature was being checked. It's taken in safely now.
- On a busy connection, a background request waiting its turn, such as a who-is-here query or a notify list check, could be lost when a script's line and two lines you typed came along while it waited. Without MONITOR or WATCH, a lost check stopped the notify list for the rest of the connection. Each is sent in its turn now.
- On a server that takes a message of several lines as one, a long line cut to fit lost the space at the cut, so two words ran together, such as "quickbrown", and spaces at the end of any of its lines were removed. They're sent as typed now.
- With a Character encoding other than Auto or UTF-8 chosen for a network, lines others sent in UTF-8 were shown in the wrong letters, so emoji and most accented or non-Latin letters were garbled. They're read as UTF-8 now; lines in the chosen encoding are read as before.
- With Character encoding on Auto, text from someone using an older Western European encoding was read as Cyrillic, so "schön" showed as "schцn", and after a few such lines the connection settled on Cyrillic, so your own accented letters were sent as question marks. Such text is read as Western European now, and the connection settles on that.
- With Keep history on, on a server without message ids, a line someone said again within three seconds, such as "lol" twice, or one you sent twice within a minute from another client, was shown and logged but kept in history only once, so it was missing after a restart, in history search and in an export. Each line shown as it's said is kept now.
- On a server without message ids, scrollback read back from the log, kept history or a bouncer's replay showed a line said again within a few seconds only once, such as two identical lines of pasted code or "lol" twice, and lines that differed only in capitals or spacing. Each is shown now.
- On a server whose clock was more than 15 seconds ahead of your phone's, and without message ids, a line you sent twice within a minute, such as "ok", was sent both times but shown, read, logged and kept only once: the second was taken for a replayed copy. Both are shown now.
- Exit, in the menu or the notification, ended Heidrun before the last few seconds of log lines were written to disk, so they were lost, and lines on their way to the kept history could be lost too. Both are written out first now, and a notification for a message that came in while Heidrun was quitting no longer stays behind once it has closed.
- With Keep the connection alive off, swiping Heidrun away from Recents didn't quit its networks: others saw your connection drop instead of your quit message, and the last few seconds of log lines could be lost. It closes as Exit does now. With Keep the connection alive on, swiping it away still leaves you connected.
- Keep logs for (days) wasn't applied while Enable logging was off, so logs kept from before stayed for ever, nor to logs left in internal storage once you chose a log folder. Both are cleared after their days now.
- With logs saved to a folder you chose, Keep logs for (days) trimmed a conversation's log by writing over it, so if Heidrun was ended, or the write failed, part way through, the log was left cut short or empty. The trimmed copy is written beside it now, and takes the log's place only once it's whole; if the folder can't do that, the log is left as it is.
- Two networks could be saved with one name, and logs and notification channels are kept by name: each line in a channel both were in was logged twice, the scrollback of one could show the other's lines, and renaming one moved the other's logs with it and deleted its notification channels. A name another network has is refused now, in the network's settings, and renaming one of two that already share a name leaves the other's logs and channels. A network with no host is refused too, where it saved without a word. A network restored from a backup, or imported from a bouncer, with a name another network has gets a number after its name, such as Libera (2), and Heidrun says so.
- With logs saved to a folder you chose, once Heidrun lost access to it, as after restoring a backup on a new phone, every line was dropped until you chose the folder again, and the only sign was a warning in Settings, Logging. The lines are kept in internal storage meanwhile, and scrollback is read from there.
- In a network's settings, Trust these certificate names, Stop trusting these names, Trust this server too and Reset & re-pin saved the network as it was when the settings were opened, with only that change, and closed them, so everything typed there was lost. They now save only their change and leave the settings open with what you typed, and say what they did.
- Saving a network's settings put back what had changed elsewhere while they were open, as it was when they were opened: someone added to the notify list or ignored, a certificate's names accepted, SASL turned on after registering an account, or the network's name on a bouncer. Only what you changed in the settings is saved over it now, and a password saved after registering shows in them.
- In High contrast light, red text on the grey of a card, such as a field's error in a network's settings and a Delete button there, was 6.7:1, under the 7:1 the theme holds to. It's a darker red now, 7.7:1 on that grey.
- Turning High contrast or Easier-to-read font, in Settings, Accessibility, on and off again left a fixed Dark or Light theme, or Open Sans and Monospace, in place of the theme or fonts you had, such as System default, Matrix or a serif. They're put back now.
- In a conversation's settings, choosing to mute it for a while, such as For 8 hours, left none of the choices selected, so a screen reader read each as not selected and none was marked. The length you choose is selected now.
- Adding or removing someone on the ignore list or Trusted senders said so only as a line in a chat you couldn't see from there. It's said on the screen now too.
- A backup saved with Include passwords could be written without them, saying only that it was saved, if Heidrun was closed while you chose the file. It asks for the passphrase again now.
- A few words were in English whatever the app's language: TLS on or off in a network's details, turbo and tls on a transfer offer, and the sounds' credit in About. They're translated now, and an encrypted offer says encrypted.
- The chosen chip in a row of chips, such as the smart filter's minutes, what an ignore entry hides, the log search's scope, the ban type or a reaction's filter, was shown only by its fill colour. It has a tick now too.
- The handle to drag a network up or down the Networks list was 40 dp, under Android's least for a touch target. It's 48 dp now.
- Save on an alias's page was greyed out, without a word why, while its name or command was missing or the name wasn't one word. Save says what's wrong now, and the field shows it.
- Back to the usual, in Server notices and in System info, put every choice back at once, with no question and nothing said. It asks first now, and says when it's done.
- In the IRCop tools, Kill, K-line, Z-line, G-line, Shun and D-line were sent on one tap; Shun, D-line, SAJOIN, SAPART, WALLOPS, GLOBOPS and LOCOPS also said nothing and left the tools open, so a second tap sent again. The punishments ask first now, showing what will be sent, and every send says so and closes the tools.
- Searching the settings didn't find Voice speed, Review permissions, Number keys go to buffers 1 to 20 with, Message length in ZNC push, Vibration type, Notification sounds in the background, VERSION reply or Now playing format. It finds them now.
- When your saved settings couldn't be read or written for a moment, moving a network in the list, finishing the welcome screen, saving or deleting a network, or Connect on app start on the network list closed Heidrun. It now says your change couldn't be saved, and a network's settings stay open with what you typed, with the network keeping the client certificate it had. It says so too, instead of nothing, for the notify list, the ignore list, /charset, saving a new account's password for logging in, and trusting a server's first certificate.
- A debug report with names hidden still gave the real name of the server you were connected to, on its Server line, and with raw lines, the username and real name you log in with and the network's own name as the server gives it. Those are replaced with stand-ins too now.
- Deleting a network left its imported client certificate on the phone, and restoring a backup without one of your networks left that network's FiSH keys, certificates, ECDSA login key and channel settings, where a network restored later with the same name, as the built-in ones have, could pick them up. They go with the network now.
- When Android's keystore failed for a moment, as it can just after an update, Heidrun could make a new key over the one your saved passwords, client certificates, FiSH keys and Off-the-Record key are kept with, so none of them could be read again; and a password that couldn't be read once was deleted. A new key is made now only when there's none, and a password that can't be read just then is kept for the next time; only one whose key is gone for good is removed.
- A message naming about thirty channels or links, such as a line of `#a #b #c`, closed Heidrun for anyone using a screen reader, and again each time that conversation was opened. The message offers as many of them as actions as there is room for, and its actions sheet lists them all, where it listed five of each.
- `/set` with a value that reads as a number and isn't one, such as `/set font_scale NaN`, `Infinity` or `1e999`, closed Heidrun. It's refused as a value the setting can't take.
- `/set` refused most decimals, such as `/set font_scale 1.1` or `/set speech_rate 1.3`, as values the setting can't take, and listed decimal settings with extra digits, such as 0.15000000596046448. A decimal is taken, and shown as 1.1 or 0.15.
- `/set` took a number outside what a setting allows, such as `/set font_scale 5` or `/set max_scrollback_lines 50`: it answered that it was set, and Settings showed 500%, while 200% was used. Such a number is refused, and one already saved, or in a backup, is read as the nearest the setting allows, which is what was used.
- `/set retention_days 730` was taken, and Keep logs for (days) showed 730, while logs older than 365 days were deleted. More than 365 is refused; 0 still keeps logs for ever.
- A script's view closed Heidrun when it was shown, and each time the script showed it again, if it had a weight of zero or less, padding, a corner or a card size below zero, or a size, padding or gap far too big to lay out. Such a number is put right when the view is read: sizes are kept from 0 to 2000, and a weight that isn't above zero is left out.
- With logs saved to a folder you chose and Keep logs for (days) set, old files of your own in that folder's subfolders were deleted with the old logs: any file not changed within that many days, and any folder, with everything in it. Only `.txt` log files are removed or trimmed now.
- With Private messages off in Notifications and Mentions on, a private message still notified, as a mention, with its sound and repeat alerts. Private messages follow their own switch now.
- A private message in the conversation on screen played the mention sound and vibration, not the private message ones, so the Mentions switch in In-app sounds decided it, and with Do not disturb letting private messages through it was read but made no sound.
- A notice someone sent to you made no sound or vibration when it was shown in the buffer on screen, or in another buffer with While you're using Heidrun off. It sounds as a private message does.
- Someone whose notifications you ignore still notified you by sending a notice. Their notices are shown without a notification, as their messages are.
- Someone you ignore, for CTCP or for everything, could still put any text they liked in the buffer on screen, where it was read aloud, by sending a CTCP reply you hadn't asked for. Their CTCP replies aren't shown now.
- `/ban`, `/kickban` and `/mute` could use an address from messages the server or a bouncer replayed, not the one the person has now, so the ban missed them.
- A message of several lines sent to a channel's operators or voiced people, such as to `@#heidrun`, opened a private conversation with whoever sent it. It's shown in the channel, as a single line to them is.
- Quit on the connection notification didn't stop a network that was waiting to reconnect, which then connected again by itself.
- In a DCC chat, spaces at the start and end of what you typed were removed, and several spaces together became one. It's sent as typed.
- A private message with "?OTR" in it, such as "do you use ?OTR", wasn't shown: an Off-the-Record error was shown in its place, or nothing, and one with "?OTRv23?" in it started an Off-the-Record key exchange. An unencrypted message starting "/me " from someone you'd used Off-the-Record with was shown as an action. Each is shown as sent now; only a message that starts with "?OTR" is read as Off-the-Record's own.
- With Keep the connection alive off, a network that was connected when Heidrun was last closed, or ended by Android, connected by itself the next time Heidrun was opened, even with Connect on app start off for it.
- A network paused for 15 minutes as unstable was reconnected anyway whenever the phone's network came back, when you returned to Heidrun, and when Heidrun restarted with Keep the connection alive on, so the pause did little. It waits out its pause now. Connect in the network list ends the pause, as Reconnect does.
- A channel you closed came back in the buffer list, with an unread count and nobody in it, when someone spoke there in the moment before the server confirmed you had left.
- Load older stopped at a page of history that held only joins, parts and quits: each press fetched that page again, and what was said before it was never reached.
- Kept history dropped a line of yours when you sent the same words again within a minute: both showed on screen, but only the first was there after a restart, in search or in an export.
- A pause for an unstable network could be forgotten when Heidrun started, if it was read while something else was being saved.
- With Play sounds in the background on, a lost or restored connection, a failed file transfer, and someone on your notify list coming online or going offline each sounded twice while Heidrun wasn't open: Heidrun's own sound, and the notification's. The notification makes no sound when Heidrun plays its own.
- A message in a conversation open as a bubble made no sound or vibration while Heidrun itself wasn't in front, and no notification either, as the bubble counts as on screen. It sounds as it does in the buffer on screen.
- A file or chat offer sounded twice while Heidrun was open with in-app sounds on, Heidrun's sound and the notification's, and its notification sounded through Heidrun's Do not disturb. "File received" was notified even with Show notifications off. The notification now makes no sound when Heidrun plays its own or Do not disturb is on, and isn't posted with notifications off.
- Repeat alerts sounded on Android's notification category even when the first alert didn't: with Notification sounds in the background on Heidrun's own volume the repeats were lost on a silent phone, and with Play sounds in the background on they played Android's sound, not yours. A repeat now sounds as the first alert did.
- Summarise busy buffers said nothing at all while a buffer stayed busy, as each new line put the count off again. The count is now read at least every twenty seconds, and not after you've left Heidrun, unless the buffer is open as a bubble, or turned on Do not disturb.
- Lines of ASCII art from different people within a minute were shown as one block, without each line's nick or time and with no reply, react or delete for either. Each person's art is now its own block.
- A reply typed into a notification while Heidrun wasn't running was answered with "agree to the terms of use", though you had. It now says it wasn't sent because Heidrun isn't connected.
- With the text-to-speech voice reading from more than one buffer, a line from another buffer cut off the one being read, so with two busy buffers no line was finished. A line now waits its turn; only changing buffer yourself starts afresh.
- Tapping a notification, or opening an irc:// link to a network you have saved, while Heidrun wasn't running opened the network list: the tap was handled before the saved networks had been read. It now waits for them, and opens the conversation or asks about the link.
- A settings file that was damaged made Heidrun fail at every start until its data was cleared. Heidrun now starts as new, and keeps the damaged file beside the new one.
- A private message that arrived by push, while Heidrun wasn't running, vibrated with the mention pattern. It vibrates as a private message.
- `/lagcheck` typed again within ten seconds was told "didn't answer" early, by the first check's ten seconds running out.
- `/notify alice,bob` said both were added and added neither. Names between commas are now each added, or removed with a leading minus.
- Kick, Ban and Kick and ban in the channel tools did nothing, and said nothing, with no nick entered. They're unavailable until one is.
- On a server that gives messages no ids, the same words from the same person in two channels in the same second were notified once, for one channel only. Each is notified.
- A network connected with Allow invalid certificates on kept the server's strict transport security policy, which then had every later connection refuse that same certificate, pinned or not. A policy is kept only from a connection whose certificate was checked. If a network is already locked out this way, clear its stored policy once in the network editor.
- A notice you sent someone from another of your clients, through a bouncer, appeared in whatever buffer was on screen, without who it was to. It's shown in your conversation with them when one is open, and the server buffer otherwise, with who it was to, as one typed in Heidrun is.
- An action sent as "action" in lower case, or with no words after it, was shown as a message with its control characters. It's shown as an action.
- A long report to a channel's operators was cut off by the server, with nothing to say so. It's sent in as many notices as it takes.
- Each connect and reconnect kept the phone awake for a full minute, however quickly it connected. It's kept awake only until the server has welcomed you.
- Setting the phone's clock forward by more than three minutes, by hand or by a correction from the network, dropped every connection with Ping timeout.
- After the phone's clock was set back, what you typed was held back, typing notifications weren't sent, and the time a long paste would take to send was overstated, until the clock caught up.
- After the phone's clock was set back, a sound could stay silent, and a busy buffer's lines stay uncounted, until the clock caught up.
- After a connection dropped and no reconnect followed, its background work went on: the notify list was still asked after each minute, and on a fallback nick Heidrun kept trying to take your nick back on a connection that had gone.
- ZNC push stopped arriving, with nothing to say so, when the push app gave this phone a new address while that network wasn't connected, and after Push notifications was turned off and on again. The network is told the address when it next connects, and turning Push notifications on asks for ZNC's address again.
- A /me action was copied as something the person said, "<alice> waves", and read and shown that way in a message's actions and the floating window. It's copied and shown as the chat shows it, "* alice waves".
- With two file or chat offers waiting, rejecting or accepting one left the focus on the same button of the next, which read the same, and in the user list someone joining moved another person under the focus. Each offer's buttons name its file and who it's from, and offers and people keep the focus that was on them.
- Every entry's button in a channel's ban, quiet, exception and invite lists read the same to a screen reader. Each says which entry it's for.
- Every Load preview button read the same to a screen reader. Each says which link it's for.
- Wrap long lines, in the script editor's menu, didn't say whether it was on.
- Some text was in English in every language: the SASL failure messages, the name of a detected encoding, "topic cleared", the time in a ban list and "passive" on a file offer. A ban's date and time are written as your language writes them.
- Setting a topic with a line break in it, from Channel tools or by long-pressing the topic, set only the first line, and said the rest in the channel, or ran it as a command if it started with a slash. The whole topic is set now, on one line.
- A line break pasted into a one-line box, such as a kick reason, a channel key or a ban mask in Channel tools or the operator tools, became a second line to the server: a message in the conversation open, or a command if it started with a slash. A line break in a one-line box is a space now, and one at the end of a pasted password is left out.
- Send again, on a message the server refused, ran it as a command when it was bold or coloured and started with a slash, such as "/quit is how you leave" sent as text with "//". It's sent again as text now.
- A reply sent with Reply on a message was lost without a word when the network wasn't connected, or shown as sent though the connection had dropped. A reply to someone who had ended Off-the-Record was shown as sent too, though nothing went. Now it says Not connected, or that it wasn't sent because they ended Off-the-Record, in the conversation and, for a reply from a notification, in the notification too, and puts the reply back in the message box.
- A long message sent with `/msg`, `/notice`, `/query`, `/amsg` or `/ame` was cut off by the server, with nothing to say so, though it was shown whole; with a FiSH key what arrived could not be read at all. It's sent in as many lines as it takes, as a typed message is.
- A message sent while the connection had dropped was cleared from the message box and lost, with only "Not connected" to say why. It's put back in the box, to send again once connected.
- Spaces at the start of the text after `/say` or `/me`, such as an indent, were removed, though a typed message keeps them. One space ends the command's name; any more are sent as typed.
- A message long enough to go in several lines lost its bold, colour or other formatting from the second line on, could show a colour's number as text at the start of a line, and could split an emoji such as a flag, a skin tone or a family, or a letter with its accent, across two lines. Each line now carries on the formatting, and keeps every character whole.
- `/sysinfo` in the server window, or while not connected, showed the line as your own message, though nothing was sent. In the server window it's shown to you, as `-show` shows it; while not connected, it says Not connected.
- Deleting a soju network together with the networks imported from it kept the imported ones when the bouncer's Server type was left on Detect, and they then failed to connect. They're deleted with it.
- A message someone deleted in a private conversation with you stayed readable there and in kept history, and a conversation named after your own nick opened to say it was deleted. It's replaced with "message deleted" in the conversation with them now.
- On Undernet, QuakeNet and other ircu networks, someone who logged in and then joined another channel you're in within three seconds, as many do by script, was left out of its member list. Only the channels they were already in take the login as their new address now. On other servers, someone quitting with the message "Registered" and joining again quickly was taken for a login, and stayed listed in channels they had left.
- Through soju, and on Ergo, a WHOIS reply of one word was lost: a real name, a server's description, the only channel someone is in, or an away message such as "brb", which was replaced with Heidrun's own wording. A one-word real name given when someone joins was lost too. They're shown as sent now.
- A server's error, warning or note whose description was one word, sent without a colon as soju and Ergo can, lost what it was about, such as the file or channel it named, and a refused history request took that word for the channel. Both are read as sent now.
- A file or chat offer sent to a whole channel was taken as an offer to you, with its sound, notification and line in the server buffer, for everyone in the channel. It's shown as the request it is, as other unknown requests are.
- With SASL PLAIN, a password or username with certain characters, such as a fullwidth digit, a Roman numeral, a ligature or a non-breaking space, was changed before it was sent, so a correct password failed, and one in Hebrew or Arabic starting or ending with a digit couldn't be sent at all. They're sent as you typed them now.
- On a network that drops IPv6 without a word, connecting to a server with several addresses could stay on Connecting for minutes, as each IPv6 address was given 30 seconds before the next was tried. Addresses are now tried a quarter of a second apart, IPv6 and IPv4 in turn, and the first to answer is used.
- On a server that echoes what you send, `/ctcp`, `/ping`, `/version`, `/finger`, `/userinfo` and `/clientinfo` to someone opened a private conversation with them, holding your request as a message with its control characters, and to a channel put that line in the channel. A request you sent from another client through a bouncer showed the same way. Neither is shown as a message now; one from another client says what it asked, as `/ctcp` does.
- A hex colour code with fewer than six digits after it took the letters a to f and digits that followed as part of the colour, so "bad" after one vanished, and an unfinished terminal escape hid all the text after it up to the next English letter, so a line in Cyrillic, Greek, Chinese or emoji could show nothing. Someone could send text others saw and you didn't. It's shown as sent now.
- Struck-out and monospace text that someone sends is drawn so, instead of as plain text.
- The channel a private message is about, which the sender's app can attach, was put into the message's text as "[#channel]", so it was logged and kept as if they had typed it, and could hold any words. It's shown and read beside the message now, and before it in its notification, only when it is a channel name, and the message is kept as sent.
- Load older, a mention's context, or a bouncer's playback could bring an old topic change with it, which replaced the topic shown for the channel until the next change or rejoin. The topic shown stays the one the channel has now.
- A channel list still coming in from one network, after you asked for another network's, filled that list with the first network's channels and ended it early, and choosing one joined a channel of that name on the wrong network. The list holds only the network you asked now.
- A nick change from history, such as Load older or a bouncer's playback, was shown in the channels the person is in now rather than the one it happened in, and with Smart filter on it could make Heidrun forget that they had just spoken elsewhere, so their leaving was hidden. It's shown in its own channel now, and changes nothing elsewhere.
- An invite played back from a server's history came as a new one each time a page holding it was loaded, with its sound, notification and highlight. It's shown in the server buffer as an old line now.
- With Keep the connection alive on, after Android ended Heidrun in the background and started its connection service again, the notification said Connecting but nothing connected until you opened Heidrun. The networks that were connected now connect again by themselves, whatever their Connect on app start says, and with none to connect the notification goes.
- When the phone's connection came back, every network waiting to reconnect was dialled in the same moment, and with Wi-Fi and mobile data coming up together a network could be dialled twice, the first attempt cut off by the second. Each network is dialled once now, half a second apart, as when Heidrun starts.
- With Keep the connection alive on, a dropped network that wasn't going to reconnect, as Reconnect automatically was off or reconnecting had stopped for a refused password, ban or certificate, left the connection notification saying Reconnecting and kept Heidrun running in the background. The notification goes, and Heidrun stops running in the background, until you connect again.
- Turning Keep the connection alive off while connected, with Connection status notification on, left Heidrun running in the background until every network had disconnected. It stops at once now, and the status notification stays.
- Disconnecting the last connected network while another network was on screen, as from the Networks screen, or with Quit on the notification while several were connected, could leave the connection notification saying Connected and Heidrun running in the background. It goes with the last network now.
- With Heidrun in the background and the screen off, the wait before trying to reconnect again counted only the time the phone was awake, so a retry due in 20 seconds could wait minutes or hours while the notification said Reconnecting. The phone now wakes for it when it's due; in Doze, Android's deepest sleep, it waits for the next moment Android wakes apps.
- Turning a network's Connect on app start off while it was connected, or off and on again, stopped it reconnecting when the connection later dropped, whatever Auto-reconnect on disconnect said, and turning it on again didn't bring that back until you connected it yourself. Auto-reconnect on disconnect decides that now.
- A server that took the connection and then refused the login, such as one that was full or had banned you, played the Connected and then the Disconnected sound, said Disconnected from it and raised a Connection lost alert, on every retry. It counts as a failed connect now, with the Connect failed sound once until a connect succeeds.
- A message Heidrun had for you while it was in the background, such as the result of something you started before leaving it, was never shown, and Heidrun kept handling it again and again, using battery, until it was back in front. It's shown once as a toast now.
- With While you're using Heidrun off, a mention or private message that sounded while Heidrun was open could notify again, with its sound, when a push for the same message came after, and an invite could notify twice, once by push and once by the connection. Each notifies once now.
- With Speak with set to Text-to-speech, what you asked to hear, such as a review key, `/last` or the unread summary, waited behind up to 50 lines still to be read, and after moving to another conversation the one you left went on being read there. What you ask for is said at once now, and moving to another conversation stops reading the one you left.
- Repeat alerts counted only the time the phone was awake, so with the phone locked on a table the repeats every 2 minutes came late, or several at once when it woke. They're due by the clock now, and wake the phone, as Android allows.
- With Play sounds in the background, or Notification sounds in the background at Heidrun's sound volume, a mention, private message or alert while Heidrun wasn't on screen didn't vibrate as its notification category was set to, so with the phone on vibrate it came with neither sound nor vibration. It vibrates as Android would have now.
- A mention or private message in a muted conversation, or from someone in Mute highlights from, was still read out and sounded from another conversation with Announce mentions from other buffers or Read private messages from other buffers on. Muted ones stay quiet now.
- With While you're using Heidrun off, a mention in another buffer played its sound even with Sound for mentions and highlight words off. It's quiet now, as its notification is.
- With Announce mentions from other buffers on, an invite was said twice, its line where you were and then the alert, and so was being kicked with Kicks read aloud. Each is said once now.
- A timed Do not disturb ended only once the phone had been awake that long, so with it asleep, away and scripts' DND off came late, and "Do not disturb off" could be said aloud with Heidrun closed. It ends by the clock now, waking the phone, and says so only while Heidrun is open.
- Half a second after you left Heidrun, it asked every screen reader to stop speaking, which could cut off what yours was reading in the app you went to. Leaving stops only Heidrun's own voice engine now.
- With Speak with set to Text-to-speech, the voice engine was kept running for as long as Heidrun ran, days in the background with Keep the connection alive. It's let go a minute after you leave Heidrun with nothing to say, and starts again when needed.
- A pushed message or invite from someone on your ignore list still notified, with its sound and text, while Heidrun wasn't connected, through the server's push or ZNC's. It's dropped now, as it is over the connection.
- Turning Push notifications off didn't tell ZNC, whose push module went on posting who mentioned you and where to the push server, at an address your phone no longer had. Where Heidrun set ZNC push up, it's turned off too now, on networks connected then and on the others when they next connect.
- A secure file transfer or chat between two people using Heidrun was refused, as if the other person's certificate had changed, when they connected to you after you had once connected to them, such as when you received a file from them and then sent them one: Heidrun showed no certificate of its own when it connected. It shows the same one either way now, so the one kept for each of you matches.
- A file being received over DCC stayed in progress until you cancelled it when the sender's connection died without closing, as when their phone lost its signal. After two minutes with nothing arriving, the transfer now fails and says why.
- Sending a file again to the same person over DCC, after the first send of it ended, made it two transfers that Heidrun couldn't tell apart: cancelling or clearing one could act on the other, and the second's progress could show on the first.
- When you asked someone to resume a file over DCC, an answer from someone with the same nick on another network was taken as theirs, so the file could be continued from the wrong place and come out wrong. Only an answer from the network you asked on is taken now.
- Show as text on a block of art, and activating a line of grouped joins, parts and quits to show each one, did nothing. Both open the lines now.
- After you went to a mention, a search result or a message from a notification, each message arriving in the next second or so scrolled back to it, flashed it again and moved the screen reader back to it, so in a busy channel you couldn't read on. It goes there once now.
- Choosing a theme or font in Settings, or turning high contrast on or off, rebuilt the whole screen, so Settings went back to its list of categories and the screen reader lost its place. Settings stays where you were now, and the new look is applied as you choose it.
- Not delivered and Mentions you on a message, and a person's role and away in the nicklist, were given to the screen reader only as a state, which a braille display doesn't show. They're part of what the message or the person is read as now, first, as they were said.
- More actions and Launch scripts, at the top of a conversation, were read as plain buttons. They're read as menus now, collapsed or expanded, as the app's other menus are.
- After a picture's preview failed to load, its button was read only as the failure, such as Failed to load preview, without the link or that pressing it tries again. It says both now.
- The sections of a person's actions, Direct connection (DCC), Privileges and Moderation, and React in a message's actions, weren't headings, so a screen reader couldn't move between them by heading. They are now.
- The nicks suggested while you type @ and the start of a nick were smaller to touch than the commands and emoji suggested the same way. Each is at least 48 dp tall now.
- With image previews on, Load preview on an AVIF picture always failed; it loads now on Android 12 and later, and isn't offered before. A preview that had failed loaded again by itself each time it scrolled back into view, and one scrolled away or dismissed while loading went on loading for up to 20 seconds. It loads again only when you press it, and stops when it goes.
- While someone was still pasting a block of art, each new line made it a new block: the screen reader lost its place on it, and its zoom went back to normal. It stays the same block as it grows now.
- After you typed in the floating window, Back and the keys of a keyboard went on going to it, not to the app behind, until it was closed. Back, or a touch on the app behind, leaves its message box now and gives them back.
- The floating window and a conversation's bubble didn't follow Heidrun's own Text size, Don't dim text, Thicker focus outline or Larger touch targets, so text there stayed at the phone's size however large you had set it, and the floating window's messages were in the smallest text Heidrun has. They follow all four now, and the floating window's messages are a size larger.
- In the high contrast themes, nick colours, the colour another person chose for their nick, and the Bot label were held only to the 4.5:1 contrast other themes have, the Bot label about 6.4:1 on white. They're held to the 7:1 of the rest of those themes now.
- In Mentions, every row's remove button was read only as Remove from list, so moving from button to button you couldn't tell which mention each removed. Each says who, where and when now.
- In Links, every row's menu button was read only as More for this link, without saying which link, and after removing a link the screen reader was left with nowhere to be. The button says its link now, and removing one moves to the next, as in Mentions.
- In Text formatting, a style that was on, and the colour tab chosen, were shown only by a change of fill colour, and on a phone each colour was about 27 dp wide, too small to touch reliably. A style that's on has a tick, the chosen tab an outline and bold name, and the colours are at least 48 dp each, six to a row on a phone, with each hue kept in its column.
- In the floating window, a message longer than three lines was cut off with an ellipsis, with no way to see the rest there, its tabs were 32 dp tall and its resize corner 20 dp, too small to touch reliably. Messages are shown whole now, and the tabs and the resize corner are at least 48 dp.
- Typing or pasting past the most a box holds, such as the 32 characters of a custom reaction, could cut an emoji in half, leaving a broken character that was then sent. An emoji now goes in whole or not at all, and one picked for a custom reaction that won't fit says so, where it was left out without a word.
- A link that nothing on the phone could open, as on a TV without a browser, did nothing when activated, with nothing said: in a message, its actions, a link preview, Links, About, and sharing from Links. Each says so now.
- In Go to buffer, Enter went to the first match in the buffer list's order, so typing #linux could open #linux-offtopic, a network's name matched every conversation on it before the one named, and a space after what you typed matched nothing. Matches are listed closest first now, the exact name before those that start with it or have it inside, and spaces around are ignored.
- In Channel tools, Set with the topic box emptied only asked the server for the topic, so a topic couldn't be cleared there. It clears the topic now.
- The paste check's preview cut each line at 120 characters with nothing to show it, so a cut line looked like the whole of it. A cut line ends with an ellipsis now.
- In Turkish, the titles on the About screen were put in capitals with I for i, where Turkish writes İ. They're in capitals as the app's language writes them now.
- On the Encryption screen, what's on ran straight on from Active: with no space, such as "Active:FiSH", in English and most languages. There's a space between them now.
- In Dutch, the welcome screen and a few other places spoke to you formally, as "u", where the rest of the app says "je"; in French, My nick colour said "ton" where the rest says "vous"; and in Turkish, about seventy places spoke to you as "sen" where the rest says "siz". Each now speaks to you as the rest of its language does.
- In Arabic, Chinese, Hungarian, Italian, Japanese, Korean, Polish, Portuguese and Turkish, "services" was left in English in the message about SASL login details made unusable by a screen lock change, and in saying someone isn't logged in to services. It's in each language's own word now.
- In Italian, the topic panel and Screen reader were left in English and Kicks was named two ways; in Spanish and French, Backup saved ran on into its note on one line; and the example under Quote the message where replies aren't supported stayed in English in nine languages. They're translated now, and the note starts its own line.
- In Portuguese, the app mixed the Portuguese of Portugal with that of Brazil, so the same thing had two names, such as ecrã and tela for the screen or palavra-passe and senha for a password. It's in Brazilian Portuguese throughout now.
- In Russian, Ukrainian, Korean, Polish, Spanish, Hungarian and Portuguese, the buttons under Vibrate for mentions and private messages that try the vibration for a mention and for a private message were named with a word for looking at something. They're named with the word for trying it now, as each event's Preview is.
- In Settings, the Manage buttons beside Scripts and the Ignore list were read to a screen reader only as Manage. Each says what it manages now, such as Manage, Scripts.
- When Android ended Heidrun in the background to free memory and you came back to it, it opened at Networks, not where you were, and what you'd typed in a network's settings or a script's editor was gone, as when choosing a certificate file. It reopens the screen you were on now, such as a page of Settings, Scripts, Links or a network's settings with what you'd typed there. Passwords, auto-join channel keys and post-connect commands you'd typed aren't kept, as they can hold a password: Heidrun says so, and in which sections to type them again. A script with unsaved changes opens again in its editor with them, saying "Unsaved changes restored", to keep or discard. Changing the font size or language, or opening a conversation from a notification, with a network's settings open no longer loses what you'd typed there, passwords included.
### Security
- In a script's view, a message, nick or other text from someone else that the script showed in quotes could end the quote and add buttons and pictures of its own: a button that ran any script's command with what they chose, a picture fetched from their own address. It's shown as text now, as it was sent.
- A DCC offer you accepted, or one accepted for you from someone on your trusted list, was connected to at whatever port the sender named, such as port 80 of your router's web page. An offer naming a port below 1024, where no DCC client listens, is refused now.
- A script installed from Heidrun's own repository could be replaced by one of the same name from a repository you added, through Update all or that script's Update, with nothing to say where the update came from, and it stayed on. A script is updated only from the repository it came from now; one of the same name in another repository says so, and has no Update.
- Disconnect if the login fails, in a network's SASL settings, also quits when the login can't be made: the server doesn't offer SASL or the mechanism chosen, or answers capability negotiation as an unknown command and welcomes you without it, no SASL password is saved, PLAIN would go without TLS, or the exchange stops part way. It acted only when the server refused the login, so in those cases Heidrun finished connecting and joined channels without your account or its hidden host.
- A notification for a notice someone sent you was posted for the buffer the notice was shown in, so Reply on it went to that channel, or to whoever's conversation was open, not to the sender. The notification is now the sender's own conversation, and Reply answers them; reading the notice where it's shown clears it.
- With SCRAM-SHA-256 or SCRAM-SHA-512, a server that said the login had succeeded before proving it knows your password was believed. That's a failed login now, as a proof that doesn't check out is, so Disconnect if the login fails quits there too.
- `/notice` to a channel or person with encryption on was sent unencrypted, with nothing said. With a FiSH key it's encrypted now, as a message is; with Off-the-Record, which carries only messages, it isn't sent, and Heidrun says so where you typed it.
- Off-the-Record: answering a question the other person asked to verify you marked them as verified too, though anyone can ask a question they know the answer to. A right answer now verifies you to them only, and Heidrun says so; they're marked as verified when they answer a question of yours, or when you both give the same secret.
- When someone you had an encrypted private conversation with changed nick, the conversation carried on under the new nick but its encryption stayed with the old one, so what you typed next was sent unencrypted, with nothing said. A +OK key now goes to the new nick with them, and where an Off-the-Record conversation can't, Heidrun says in the conversation that encryption isn't on.
- With Log server buffer on, the server buffer's log held every line the server sent as it came: every message in every channel and private conversation, those with logging off included, and passwords, such as the one in a message to NickServ that the server echoes back. It now keeps what the server says, with passwords and channel keys hidden, and leaves out what people say.
- Off-the-Record answered a key exchange from someone whose private messages you ignore, which showed them your Off-the-Record key. They get no answer now.
- Off-the-Record answered anyone who asked for it, or whose message carried its hidden offer, which told them you use Off-the-Record and gave them your key. Someone whose fingerprint you haven't verified on that network gets no answer now until you accept, from the line in your private conversation that says they asked, or with `/otr init`. **Off-the-Record from someone new**, in Settings, Privacy, can answer everyone at once instead, or no one.
- Every network used the same Off-the-Record key, so your fingerprint showed you were the same person on each. A network you add now has a key of its own; one you had keeps the shared key, so nobody has to verify it again, and **Make a new Off-the-Record key for this network**, in the network's settings under Identity, gives it its own.
- A password typed to NickServ or another service as an ordinary message in its conversation, such as "IDENTIFY" and the password, on its own line, among several lines or with Reply on one of its messages, was shown, read aloud and logged in full. It's hidden there now, as it is for `/msg`.
- A command with a tab after it in place of a space, as pasted or shared text can have, skipped Heidrun's own handling: `/me`, a tab and text was sent unencrypted in a conversation with a FiSH key or Off-the-Record on, and others, such as `/quit` and `/ignore`, skipped what Heidrun does for them. A tab after a command is read as a space now.
- Text shared from another app that started with a slash, such as "/quit", was run as a command when you sent it, and so was each line after it that started with one. Shared text is sent as text now, every line of it, as written.
- When a long paste was held in a channel with a FiSH key, or a private conversation with Off-the-Record on, Upload as a paste was offered, and sent the text unencrypted to the paste service, where anyone with the link could read it. It isn't offered in an encrypted conversation now.
- A reply typed in a bubble after the other person changed nick was sent to the conversation open in Heidrun instead, which could be a public channel or another network. So was a `/mylag` result, or a paste's link, whose conversation was closed before it was ready. Nothing is sent now, the bubble keeps what you typed, and Heidrun says it wasn't sent.
- On a ZNC bouncer, private messages and notices from someone on the network using the nick BouncerServ were shown in the server buffer as the bouncer's own replies. BouncerServ is taken for the bouncer only on soju; on ZNC their messages open a private conversation as anyone's do.
- Restoring a backup that points one of your networks at another server, port, TLS setting or proxy kept that network's ECDSA login key, so that server could pass on the real network's login challenge and log in as you with the answer. The key stays behind now, as the passwords do; a new one is made when you open the network's SASL settings, to register again.
- A network restored from an older backup got the one-time pass that networks saved before Heidrun checked certificate names are given: the first time a server's certificate was issued for another name, it was accepted, and your login sent to that server. A restored network gets no such pass now; a network you already have keeps it as before.
- A backup, with or without a passphrase, held the key of each channel joined on connecting in the clear, for anyone with the file to read. Channel keys go in only with Include passwords now, encrypted with the passphrase, and restoring a backup without them keeps the keys your networks have.
- When reading the stored strict transport security policies failed for a moment, they were taken for none, and the next one learned was saved in place of them all, so a server held to TLS could be connected to without it again. Your own metadata, such as an avatar, was lost the same way. What couldn't be read is now read again before anything is saved over it.
- When your saved Off-the-Record key couldn't be read, as after Android's keystore loses its key, a new one was made without a word, and the people you had verified were forgotten the same way. Both are said now, at once and in each network's server buffer, so you know to tell people and verify them again.
- A saved server, proxy or NickServ password that couldn't be read again, as after Android's keystore loses its key, was removed without a word, and connecting went on without it; only a SASL password was said. Each is said now, at once and in the network's server buffer, so you know to enter it again.
- A notification for a FiSH or Off-the-Record message showed its text, where Android shows it on the lock screen, on a watch and to apps that can read notifications, though logs and push hold encrypted messages back. It says Encrypted message now, unless **Encrypted messages in notifications**, in Settings, Privacy, is on; it's on for Heidrun installed before this version, which keeps showing the text as it did.

## [1.9.8] 2026-12-10
### Added
- A Sounds and speech screen in setup, after Look and feel: Heidrun's own sounds as one of six sets, from No sounds to Every sound, then vibration with them, which buffers sound, sounds for hidden events and in the background, captions, flashes and the camera light, and reading messages aloud with the screen reader or text-to-speech. Choose again, at the top of Settings, In-app sounds, opens it again. Anyone updating has already set up, so doesn't see it.
- A Look and feel screen in setup, after the welcome: the theme, starting from System default, the accent colour, the app and chat fonts, each drawn in its own font, the font size, Don't dim text, Larger touch targets, timestamps, nick colours, compact mode and how joins, parts and quits show, with sample chat lines drawn as you choose. Choose again, at the top of Settings, Appearance, opens it again. Anyone updating has already set up, so doesn't see it.
- A Play sounds for hidden events switch in Settings, In-app sounds, off by default: on, joins, parts, quits, nick changes and kicks that are hidden or held back by the smart filter still make their sound.
- On a watch, Reply is offered on a conversation's notification itself.
- Dismissing a conversation's notification on a watch dismisses it on the phone, and the other way round.
- A conversation's notification has icons on Reply, Mark read and Mute, so they show as buttons with pictures on a watch.
- A Show what the server supports (005) switch in Settings > Chat & Messages, under From the server, off by default: on, the lines a server sends as you connect saying what it supports are shown in the server buffer as it sends them.
- `/trust` trusts the certificate a network with Allow invalid certificates on stopped at, the first one or a changed one, and connects again. `/trust` with a SHA-256 fingerprint, with or without colons, trusts that one too, `/trust list` shows the trusted ones and `/trust reset` forgets them all. The messages for a new or changed certificate mention it.
- `/lag all` says each connected network's lag; `/lag` still says this one's.
- A /names layout setting in Settings > Chat & Messages: Columns, as before; Columns, smaller to fit, which draws the list smaller when that fits more columns, as a phone often has room for only one; or One line, every nick on one line that wraps.
- Your own user modes show in the server buffer: all of them after connecting, such as "Your modes: +iwx", and each change, such as "Mode -w for you. Your modes: +ix", with who set it when it wasn't you. The server's answer to `/umode` and your server notice mask are worded too, and `$usermode` gives your modes in aliases and messages. They're read at the Mode changes speech level.
- User modes on connect, in each network's Post-connect commands: modes such as `+x` set on you as soon as you're connected, before channels are joined and the commands run.
- A Show network icons switch in Settings > Media and files, off by default. The icon a network gives, from an address it chooses, was loaded whenever image previews were on, which told that site your IP address.
- New in-app sounds and vibrations, in irssi-sound's style and off until you turn them on: wallops, failing to connect, a message the server refused, someone you message being away, a CTCP request, a file transfer finishing or failing, encryption by OTR or +AGE starting or ending, and lag going over 5 seconds and back under 2. Scripts and sound themes can use them too.
- Three /sysinfo parts, off until chosen: the memory, CPU time, logs and scripts Heidrun is using; media, ring, notification and accessibility volume; and, among those that reveal more, the server of the network it's sent on, with its encryption, a bouncer seen and lag. Memory says when the phone is low on it.
- `$app`, Heidrun's name and version as /sysinfo's app part gives them, such as "Heidrun v1.9.8", in aliases and messages, as each other part is.
### Changed
- In-app sounds is shorter: each kind of event, such as Channel events or Connection, has a page of its own, opened from a button that says how many of its sounds and vibrations are on. A screen reader's actions on the button switch them all on or off, and on each event's switches play it, preview its vibration or change its sound. The page for an operator's server notices says that each kind also has a sound switch in Server notices, and goes there.
- Server notices for IRC operators is shorter: People, Operators, Bans and kills, and Servers each have a page of their own, opened from a button that says how many of its kinds are shown, sound and notify. A screen reader's actions on the button switch the group's sounds or notifications on or off.
- What's read aloud, in Accessibility, is a page of its own, opened from a button that says how many kinds are read. A screen reader's actions on the button read them all or none.
- With a screen reader, each closed conversation in Kept history is one stop: double tap opens it, and Export history and Delete history are actions.
- System info's parts are on three pages, Parts that reveal little, Parts that reveal more, and Parts that say who or where you are, each opened from a button that says how many of its parts are on. A screen reader's actions on the button turn them all on or off.
- A reply from a conversation's notification is added to it as yours, and the notification stays, quietly, where it closed. On a watch too. Mark read still clears it.
- `/slap` is a script now, **slap** in the catalogue: install it from Browse scripts, or type `/script install slap`, to slap someone around a bit with a fish again.
- Regain primary nick is off by default. On, it asks for your nick at once when whoever has it quits or changes nick, and every 30 seconds until then, without giving up. It stops when you change nick yourself or the server won't let you, as while you're banned on a channel, and no longer asks NickServ to GHOST or RECOVER it.
- A domain ban, `/ban nick d`, makes only the first part of the address a `*`: `dyn1.pool.isp.example` gives `*!*@*.pool.isp.example`, where it kept only the last two parts. An address in numbers has its last part made a `*`, as in `192.0.2.*`, where it was banned whole. It still never bans all of a country's `.co.uk` or `.com.au`.
- Once logged in to your account as you connect, as by SASL, the NickServ password and Custom login command aren't sent as well; services only said you were logged in already.
- Certificate for this network, in a network's settings, is off for a new network, so none is made unless you ask. A network that has it on keeps it.
- A partly received DCC file is kept when you reject a new offer of it, and when it's a month old; only the option to resume it goes. It was deleted from your downloads folder.
- App volume, in In-app sounds, starts at 50% on a new install. A volume already saved stays as it is.
- Scripts' regexes use RE2 syntax, matching in time in proportion to the text. Lookaround, backreferences and the x flag in event headers aren't supported, and \w, \d, \s and \b match ASCII only; see the scripting guide.
- Regexes in Mute highlights from use RE2 syntax, as scripts' do: no lookaround or backreferences.
### Removed
- +AGM version 1 messages, which say neither who sent them nor when, are no longer read, even in history. The +AGM wire format now describes version 2 alone.
### Fixed
- A script's message in the server window or the raw log was sent to the server with that window's name as its target, and in a DCC chat it went to the server instead of over the chat. After the connection dropped, it was shown as sent but lost. These now go as typed text does: not sent from the server window or raw log, over the chat in a DCC chat, and said to be not connected.
- `/redact` with only a message ID, typed in the raw log or a DCC chat, sent the redaction with the raw log or DCC chat as its target. It now says to run it from the channel or conversation the message is in; `/redact #channel` with the ID still works from there.
- `/names` with no channel named, typed in a private conversation or a DCC chat, asked the server for the names in a channel called after the nick or the DCC chat. It now says how to use it, as it does in the server buffer.
- A topic, away message, quit message or kick reason longer than the server allows was shortened by characters, but servers count bytes, so text with accents, other scripts or emoji was still cut by the server, sometimes in the middle of a character, and an emoji could be split in two. It's now shortened by bytes, to whole characters.
- `/mode` with modes alone, such as `/mode +x`, typed in a private conversation or the server buffer sent `MODE +x`, which the server refused. Outside a channel, modes on their own are now set on you.
- A space inside the Nickname, Alternate nick or Username split the line that signs you in, so the server took only the first word, and a bouncer lost the network after it. A space inside one is now saved as `_`, and a network saved with one before connects with `_` in its place.
- `/me` typed in the raw log sent the action to the server with `*raw*` as its target, and showed it there. It now says that text typed there is not sent, as a typed message does.
- After the connection dropped, `/me`, `/msg`, `/notice`, `/amsg`, `/sysinfo`, `/flip` and other commands showed what you sent as if it went out, but it was lost. They now say you are not connected, as a typed message does.
- `/topic` in a private conversation sent TOPIC with the other person's nick as the channel, which the server refused. It now says it needs a channel; `/topic #channel` works from anywhere.
- In Appearance, the screen reader said the text size and the nick list text size again on their own between the Smaller and Larger buttons, which already say them. The size between them is now shown but not read.
- In Appearance, the screen reader said the chosen theme colour twice: on its swatch, then again in the line under the swatches. The line is now shown but not read, as the swatch says it.
- `/cycle` in a private conversation sent PART and JOIN with the other person's nick as the channel. It now does nothing there.
- `/part` in a private conversation sent PART with the other person's nick, which the server refused. It now closes the conversation, as `/close` does.
- Your quit message could be lost when quitting or exiting with messages still waiting to go out, or on a busy phone: the connection closed before the QUIT was sent. The QUIT now goes first, and the connection closes once it's out.
- When a server's certificate changes, the message no longer says Reset & re-pin learns the new one by itself: the next connection stops at it for you to trust, as it does. Trusting a certificate says it's trusted, not learned on first use.
- After a bouncer or an always-on server replayed what you missed, such as ZNC's playback, soju's or Ergo's, Heidrun didn't say how many messages it replayed from how many conversations, or what ended the last connection.
- WHOIS on UnrealIRCd, Bahamut and ngIRCd said a registered nick was "logged in as" the server's words, such as "alice is logged in as is identified for this nick". It now shows the server's words after the nick.
- Servers' STS policies saved at almost the same moment could be saved in the wrong order, so one was forgotten the next time Heidrun started.
- Opening Heidrun from a notification could show the network used last instead of the one the notification was about.
- A setting changed as Heidrun was starting could be read back from before the change, so it didn't take effect until another setting was changed or Heidrun restarted.
- A conversation's setting changed as Heidrun was starting, such as `/chanset log off`, could go back for a moment when the saved settings were read in, so a line said then was logged.
- The suggestion for `/sapart` shows that it needs the channel and can take a reason.
- The lock button at the start of the message field shows for a conversation with +AGE on too, not only with a key or Off-the-Record.
- A reply in a channel that you start with their nick yourself isn't named twice, such as "bob: bob: hi", on servers without replies.
- The suggestions for `/amsg` and `/ame` say they reach every channel you're in on this network, not all open channels.
- The suggestions for `/close`, `/grep`, `/search`, `/ignore`, `/unquiet` and `/alias` show what they take: a buffer, text to find, ignore types, a ban type and `defaults`, and that `/grep` and `/search` work without text.
- `/list` with arguments, such as `/list >50`, sends them to the server as typed, rather than listing every channel.
- A `/notice` to a conversation with a key or Off-the-Record is shown and logged as sent plain, as it is: notices go as typed, but were marked encrypted.
- `/msg` and `/amsg` don't show a message as sent where it wasn't: to a conversation with +AGE on, or one whose Off-the-Record conversation has ended.
- Someone you ignore no longer shows as typing, sounds or is said as typing, or reacts to messages, as their messages don't come.
- `/alias add` refuses a name that's one of Heidrun's own commands, such as `list`, which would never run, rather than saying it was saved.
- DCC send mode's Auto says what it does: it tries passive DCC, and the transfer stops if there's no reply. It said it fell back to active.
- A notice from someone that names a channel, such as "come to #c", goes to their conversation or where it would otherwise, not into that channel; a service's, or one starting with the channel in brackets as a bot's welcome does, still goes there.
- Report, Send to the channel's operators, is offered only where the server passes the notice on: when you're voiced or more, or on servers that take it from anyone, such as InspIRCd, Ergo and ircu. Solanum, UnrealIRCd and others refuse it without voice, and Hybrid drops it without a word.
- Ignoring someone through ZNC or another bouncer no longer adds them to the network's SILENCE list, which the bouncer's one connection shares, so it hid them from your other clients and the bouncer's log too, and stayed after you disconnected.
- With Encoding at Automatic, once a connection is taken as UTF-8, a line in an old encoding reads as Windows-1252, where its accented letters showed as replacement characters.
- A DCC file sent without its size is acknowledged in 32 bits, where Heidrun sent 64 bits, which senders misread.
- Rejoining a channel you detached from on ZNC plays what was said while you were away, from the last line you saw there, with the playback module, which holds that back on a rejoin.
- A change made at the moment saved networks were being read could be lost, such as a restore's result, which then never showed.
- Someone away who leaves, or is kicked from, the last channel you share with them is no longer still marked away.
- A nick change by someone whose events you ignore, or one the smart filter held back, played its sound with no line shown.
- A link preview that failed to load, such as one that's Wi-Fi only while you're on mobile data, now tries again when you press it again.
- With the speech engine set to Text-to-speech on a phone where no voice engine can start, messages are read by the screen reader instead of not at all.
- A channel you closed no longer opens again when someone who was in it changes nick and then quits or changes nick again.
- An alias that runs /allchan or /allserv on itself no longer repeats without end until Heidrun stops responding; it's refused, with a message saying why.
- Open conversations at the first unread message, the Jump to unread key and action, and the jump-to-unread button now work as a conversation opens, not only once you've scrolled up.
- Account bans and a script's $account no longer use an account someone has since logged out of, or one from whoever last had a nick before they quit.
- A /timer stops when the conversation it was set in closes, instead of running its command in whichever conversation is open.
- /set no longer turns text into capitals with underscores when the setting's text was in capitals before, such as a part message of BRB.
- History played back while a conversation's saved lines were still loading no longer loses what kind of line it was: joins, parts and quits are grouped and filtered again, and a server notice's copies stay out of the log.
- A private conversation follows someone's nick change when the server gives their nick in another case than the conversation's, and a change of case alone renames it.
- Push notifications no longer show as on but greyed out when no push app is installed, and a push app installed while Settings is open is found when you come back to it.
- On a wide screen, Back from a page within a Settings page, such as Server notices for IRC operators, goes up to that page instead of leaving Settings.
- Typing in Extra highlight words no longer loses a space or blank line you've just typed, or moves the cursor, as each word is saved.
- With a physical keyboard, typing in the emoji search, or another field in a conversation, goes into that field instead of the message field.
- Jump to unread puts the screen reader on the first unread message, and the button gives its time, when lines above it are grouped together, instead of a later message.
- Opening a highlight's notification into another conversation scrolls to the message and moves the screen reader there, instead of sometimes staying at the bottom.
- A conversation's last log lines are written to the file within a few seconds, instead of waiting for its next line or for Heidrun to go to the background.
- When Android restarts Heidrun's connection service after stopping the app, its notification says Connecting instead of Connected before anything has connected.
- An /ison typed while the notify list's check is waiting to be sent shows its answer, instead of the answer being taken as the check's and the check's shown.
- On servers with a Unicode case mapping, such as rfc7613 or rfc8265, nicks like a[b and a{b are no longer taken as the same person, and on rfc1459-strict servers a^b and a~b aren't either.
- Sending a lot, such as a long paste or a script's output, just as a connection drops no longer leaves the sending stuck for good.
- When a connection drops, people who were typing are no longer shown as typing until it's back.
- A pushed message for a channel or private chat is notified when a conversation of the same name on another network is the one on screen.
- Reconnecting to soju no longer announces each of its networks as discovered again.
- /lastlog no longer finds the lines an earlier /lastlog listed.
- A network's notification categories made after you applied Heidrun's sounds to them get those sounds, instead of the ones Heidrun started with.
- Join on an invite notification, and accepting a file from a notification, work after Heidrun was closed and opened again since the notification came.
- History kept on the phone takes less space once old lines go by age, or a conversation's or network's history is deleted, instead of the file staying as large as it ever was.
- Sending a file or starting a DCC chat with someone you're in an OTR conversation with works, instead of the offer being encrypted where their client can't act on it, or not sent once OTR was ended.
- A conversation opening with its kept history shows as many earlier lines as the scrollback setting says, instead of sometimes one fewer on a busy phone.
- A file offered by someone on one network is no longer offered to resume into a part-received file of the same name and size from someone with the same nick on another network.
- /chanset highlight with nothing after it shows the conversation's highlight words instead of removing them; /chanset highlight default removes them.
- /set refuses a number too big for the setting, instead of wrapping it round to a different value.
- Searching the settings no longer finds settings their screen isn't showing: the highest incoming DCC port and the sound theme say what to turn on first, and the timestamp format, accent colour and bubbles are left out while they aren't shown.
- Going back from a page within a settings page, such as a group of sounds or Kept history, puts focus on the button that opened it, instead of the top of the page.
- After deleting logs, focus goes to the line saying none are saved, instead of being lost with the buttons that went.
- After removing an alias, focus goes to the next one in the list, or the one before if it was last, or Add alias once there are none, instead of being lost.
- Resetting a keyboard shortcut to its default takes that key from any action given it since, instead of leaving one key set for two actions.
- Going to a setting, from search, a Go to button or a command, finds it when it's above where the page is scrolled to.
- The description of Play sounds in the background no longer says Do Not Disturb always keeps them quiet; it names the Play anyway choice below it.
- With a reply waiting, closing a message's actions without choosing Reply puts the screen reader back on the message, instead of nowhere.
- When another conversation opens, such as from a notification, a message's actions, a reaction, nick actions, channel tools and the topic editor from the one left are closed, instead of staying open and acting on the new one.
- A topic being written in channel tools or the topic editor is kept when someone changes the channel's topic meanwhile, instead of being replaced.
- Finding across all conversations lands on the right line after moving to another conversation, instead of near it where lines are drawn together.
- The Jump to unread button no longer stays when the first unread message is already on screen, or comes back when you reach the end after reading past it.
- Catching up on reconnecting no longer shows an old nick change, join or other event again each time: it starts after the newest line the server sent while connected, of any kind and whether shown or not, not after the newest message.
- On soju or another server with chat history, private messages sent while you were away now come back when more than 50 conversations have history: Heidrun asked for the 50 that had been quiet longest instead of the 50 most recently active.
- On ZNC, a connection that drops while the playback is arriving no longer loses the rest of it: the next playback starts from where every conversation had caught up, not from the newest line played before the drop, which skipped the channels and private messages still to come. The first connection after updating plays all ZNC holds once; what's already here isn't shown twice.
- Catching up on a channel after a netsplit or other burst of joins and quits no longer stops at them and marks a gap: the next page is asked for after the newest line of any kind, so the messages after the burst arrive.
- Two messages with the same words from the same person a moment apart, such as lol said twice, both show when caught up on or played back, as they did live, instead of one being taken for a copy of the other: each has its own message ID.
- When the last message before a reconnect was one of yours, catching up starts from when the server had it, not from your phone's clock, so a reply sent just after it is no longer skipped when the phone's clock runs ahead.
- On soju, catching up no longer skips messages sent in the same second as the last one fetched: its log files keep whole seconds, so Heidrun now asks from the start of that second and drops the copies.
- On ZNC, rejoining a channel you'd detached from whose name has `[`, `]`, `\` or `^` in it plays what it missed from its own last line, instead of from a time saved for another conversation, which skipped part of it.
- Catching up after a message the server no longer has, such as one from your saved history after the server restarted, no longer finds nothing and stops: an empty answer is asked for again by time.
- On soju, a message sent in the same second as the last line you saw before a reconnect is no longer skipped when catching up. Heidrun remembers the lines of that second, asks from its start, and drops the ones you already had, so a hidden nick change or join isn't shown again either.
### Security
- An +AGE message in a channel is labelled and read as [encrypted], not [encrypted, forward secret]: a channel shares one group key until someone leaves, so only queries are forward secret.
- Report, Send to the channel's operators, no longer quotes a message from an encrypted channel, or one that came encrypted, in its notice, which isn't encrypted and the server could read.
- With image and video previews on, a YouTube link's thumbnail waits for you to load it, as other previews do, instead of loading as the message is shown and telling YouTube your IP address.
- `/age trust`, `/age reject` and `/age pending` are no longer also sent on as a message to the conversation they're typed in, which told the other person your decision.
- A push notification for an Off-the-Record message says it's an encrypted message instead of showing its ciphertext, and OTR's key exchange and later pieces of a long message make none.
- Avatars and network icons are fetched only from public addresses, or your own networks' servers, so an address someone else chose can't reach your phone or home network; a bouncer at home still shows the avatars uploaded to it. Link and image previews no longer even connect to such an address written as numbers, such as https://192.168.1.1/, before refusing it.
- Let scripts load images is off by default, and a script's image is loaded only from an address scripts may reach: not your phone or home network, without following a redirect, and nothing while a network reached through a proxy is connected.
- `/msg` to several targets at once, such as `/msg bob,#c hi`, sent plaintext to one with +AGE, Off-the-Record or a key on. Each encrypted one is now sent on its own, encrypted or refused as when messaged alone; the others still go together.
- Restoring a backup that points one of your networks at another server, port, TLS setting or proxy no longer keeps that network's saved passwords, so a backup someone else made can't send them to its server.
- An +AGM message a server sends again with a time near now is no longer read as new: its time must match when it was sent.
- An +AGE channel message read before Heidrun restarted is no longer read again as new if the server sends it again.
- A server asking SCRAM sign-in for over five million rounds is refused, instead of keeping the phone busy for up to an hour.
- An animated GIF preview is shrunk to about the screen's size as it's decoded, as other pictures are, so a small file claiming huge dimensions can't use up the app's memory. On Android 9 and later.
- A server's STS policy with a very long duration is kept, instead of the number wrapping round so that the policy ended at once and the next connection could go unencrypted.
- A script added with .. in its name starts switched off, as every new script does, instead of running at once.
- A script's regex, in $re_match and the other regex functions or in an event header, can no longer freeze Heidrun: some patterns took minutes against the wrong line.
- A regex in Mute highlights from, or a wildcard in it, the ignore list or a script's event filter, can no longer freeze Heidrun: some took minutes against a nick or line that nearly matched.
- Your network's password is sent with an upload only to a file host on the network's own site, by the public suffix list. Before, a host under a shared name such as duckdns.org or ddns.net counted as the same site, so evil.duckdns.org could get the password of a bouncer at me.duckdns.org.
- Another app can no longer have one of Heidrun's own files, such as a chat log, uploaded through a share by writing a user id such as 0@ before Heidrun's file provider in its address.
- Another app sharing to a conversation can no longer make Heidrun open one whose name has a space or comma in it, which could send a read marker the server would take, or add words to a message when you pressed Send. Such a share goes to the chooser instead.

## [1.9.7] 2026-12-06
### Changed
- Notify on errors also covers a server ending the connection with an error, such as a ban from the server, which notifies under Errors with the server's words in place of Connection lost.
- `/sysinfo`'s software part no longer sends your language; the region part, one of the parts that reveal more, still does.
- On Undernet, QuakeNet and other ircu networks, someone logging in and hiding their address shows as one line saying their new address, where it showed as a quit with "Registered", a join to every channel you share, and their ops or voice given back.
- The nick menu gives and takes halfop on servers that have halfops.
- `/rmreconns` stops every network waiting to reconnect, or trying to, and leaves it disconnected.
### Fixed
- The Encryption screen says +AGE is on for this channel, not this query, for a channel whose name starts with a character other than #, &, + or !, as its heading already did.
- A domain ban, `/ban nick d`, on someone at `user.isp.co.uk` bans `*!*@*.isp.co.uk`, where it banned all of `.co.uk`; the same goes for other countries' second levels, such as `.com.au` and `.net.br`.
- A reply typed over more than one line in a notification shows in the conversation as the one line it was sent as.
- Install from a link no longer replaces a script you already have of the same name, as Browse scripts and `/script install` don't.
- Renaming a network to the same name in other capitals renames its folder of logs in a folder you chose, where it was renamed with " (1)" added and the network's logs went on in a new folder beside it.
- Channels you joined yourself are rejoined after the phone's internet comes back, after `/reconnect`, and after moving to a server's secure port, not only after the server drops the connection.
- A log file deleted from a folder you chose while Heidrun is writing it is made again with the next line, where the lines went on into the deleted file and were lost.
- `/ban`, `/kb` and `/mute` on someone Heidrun hasn't seen say so when the server doesn't say who they are within 10 seconds, where the ban was dropped without a word.
- After someone ends an Off-the-Record conversation, `/me`, `/slap`, `/flip`, `/sysinfo` and a script's messages to them show only that it wasn't sent, as a message does, where the line was also shown as if it had gone.
- `/redact` keeps the spacing in its reason as typed, where several spaces became one.
- `/sysinfo` names a phone's media performance class 30 as 11, the Android whose requirements it meets, where it said 12.
- Waiting for Wi-Fi after connecting on boot no longer counts as failed reconnects: it said "Reconnecting in" in every channel, with longer waits each time, rather than waiting quietly.
- The connection notification said "Connected" in English after connecting, whatever language Heidrun is in, until its next update.
- `/mode +b mask` and other modes typed in a channel without naming one go to that channel, where they were sent with no channel and the server refused them.
- `/markread` in the conversation you're reading tells the server, as does joining a channel from it, where it sent nothing once a line had come in while you read.
- With Fold netsplits on, the one line for a netsplit or netjoin names the two servers, where it left them out; a network that hides its links names none.
- `/mute` mutes on servers where `+q` is the channel owner, such as UnrealIRCd, InspIRCd and Ergo, with the server's own quiet ban, where it set a full ban that kept the person out. A server with no way to mute says so, and `/unmute` takes a mute off the same way.
- `/quietlist` and the Quiets tab show a channel's mutes on servers that keep them in the ban list, such as UnrealIRCd and InspIRCd, where `/quietlist` asked for the owners; on a server with no mutes it says so.
- `/unban` and `/unmute` with a nick lift the mask `/ban` and `/mute` set, the host unless you name another type, where they took off `nick!*@*` and left the ban or mute in place.
- When ZNC's own connection to the network comes back, Heidrun says so, takes up the new server's settings, nick and notify list, and no longer runs its connection setup again: connect commands, a second ISON poll and another playback request.
- A SASL login that BitlBee turns down because its username isn't your nick, or that a server refuses because the account is locked, now fails with the server's reason, where connecting stopped at "Starting SASL".
- On servers with WATCH, a full list now says who couldn't be added, and `WATCH S` shows its list as one line, where both came as raw numerics. `/monitor` on a server without MONITOR says how `/notify` works there instead of only that MONITOR is missing.
- Replies that mean different things on different servers are read by what they say: IRCnet's reop list shows as one rather than as a WHOIS country, an oper's "is uncaptured" on Rizon is no longer taken for a quiet-list entry, and Bahamut's and ngIRCd's secure-connection line shows with the rest of a WHOIS.
- X3 and O3, the services on networks running X3 such as AfterNET, are recognised as services, and a password sent to them, as with `/x3`, is hidden where it's shown.
- The Channel tools switch for registered users only sets +R on UnrealIRCd, InspIRCd, Hybrid, Bahamut and Ergo, where +r is only for services, and is not shown on IRCnet, where +r means something else.
- The nick menu offers Devoice for an op who is also voiced, and Give op for an owner or admin without op; it went by the one rank the nick list shows.
- Halfops can ban and set the channel modes their server lets them from the nick menu and Channel tools, which offered them only to ops.
- Channel tools shows only the mode switches, key and limit the server has, as its CHANMODES lists them; on IRCnet, for one, there was a No colour switch the server refused.
- /halfop and /dehalfop on a server without halfops, and /exceptlist and /invexlist on one without those lists, say so instead of sending a mode the server rejects.
- /catchup reads the lines after the unread divider in the buffer you type it in; it always said there were no unread messages, as the buffer on screen counts none.
- /speechignore with something that isn't a nick or channel, and /speechunignore with nothing, show what isn't read aloud; they said everything was, or that a blank name was read again.
- When ZNC doesn't answer the request to load its controlpanel module, while adding a network or server, Heidrun says what wasn't set; it talked about push notifications and pointed to the push guide.
- Adding a server to a ZNC network says the server wasn't added when controlpanel isn't loaded, fails to load or gets no answer; it said the network was added but its server and nick weren't set.
- A reply from a notification held back until the terms of use are agreed to is titled Reply not sent; it said not connected, though Heidrun was.
- Tapping a notification left from a network since deleted, or an intent from another app naming a network that isn't there, changes nothing; it made that network the active one, with an empty server buffer, and remembered it for next time.
- A TLS handshake cut short, by the server closing or the connection dropping as the phone changes networks, is retried; it was taken for a certificate refused, and auto-reconnect stopped until you reconnected yourself.
- A reconnect interval set above 3 minutes is kept as the longest wait between tries; every wait was held to 3 minutes whatever you set. The guide now says how the waits grow.
- A network you've connected to before is tried again when its server can't be reached as Heidrun starts, where it stopped trying until you connected it yourself; a network that has never connected still stops, until you fix its host or port.
- Pasting a link into a network's Host fills in the server when the link starts with capitals, such as `Ircs://`, where Host became `Ircs:`, and leaves out a nick before an @, as in `ircs://nick@server`, where it was kept as part of the host.
- A received file's notification says where it went: the folder you chose for files by its name, where it said Downloads, and Downloads on Android 8 and 9, where it named the file again. Downloads, and Cancelled on a transfer you stopped, are in your language.
- A file or chat you offer by DCC gives the address your phone uses for its connection to the IRC server, where it gave the first address the phone listed, which with Wi-Fi and mobile data both on, or a VPN, could be one the other person can't reach.
- A file you accept when the folder you chose for files is gone, or Heidrun may no longer use it, fails saying so in your language and how to choose it again or go back to Downloads, where it said "Failed to create file".
- A file that can't be saved because your phone is out of space says so in your language, and to free some up, where it showed Android's own error in English.
- A network that uses a proxy that isn't running, such as Orbot not started yet, says it couldn't reach the proxy and keeps trying, where it said the server refused the connection and, for a network that had never connected, stopped trying.
- A proxy that refuses a connection says why in your language: that it needs a username and password, didn't accept them, isn't the type of proxy set, couldn't reach the server, and so on, where it gave the proxy's reply in English.
- A connection that times out, finds no route to the server, or is dropped as the phone switches between Wi-Fi and mobile data says so in your language, where it showed Android's own error in English.
- Copy debug info with names hidden also hides the names inside raw lines: nicks in a channel's names list, nick changes, kicks, modes, invites and whois replies, account names, hosts, and real names.
### Security
- Through a proxy, DCC never connects to an address on the proxy's own network, so another client can't make the proxy reach into it: not when the address is written another way, such as ::ffff:192.168.1.1, nor when it's the answer to a file you send. An address with a leading zero, such as 010.0.0.1, is refused outright.
- A secure DCC connection from someone whose certificate Heidrun has kept, but without one, is refused, so a stranger connecting first can't get past the check by leaving it out.
- Connecting to a server by its IP address, its certificate must list that address: a name in it, such as *.2.3.4 for 1.2.3.4, no longer counts.

## [1.9.6] 2026-12-04
### Added
- On-screen keyboard's Enter sends, in Keyboard, off as it starts: the on-screen keyboard's Enter key becomes Send, which uses a suggestion you've chosen first, as Enter does. Send on Enter is for Enter on a physical keyboard or braille display.
### Fixed
- The Encryption screen explains +AGE in your language, where it was always in English, and the examples under Announce mentions from other buffers and Read private messages from other buffers match what's said. Settings that send you elsewhere name Connection and Extras, where those settings now are.
### Security
- +AGE pieces that never finish, or an invite in more pieces than allowed, are dropped instead of being held without limit, so another client can't use them to run Heidrun out of memory.

## [1.9.5] 2026-12-04
### Changed
- Insert emoji opens the emoji where the keyboard was, under the message field, instead of over the screen, so the conversation and your message stay on screen and within reach, each emoji showing in the field as you pick it. The button becomes Show keyboard to switch back, and the skin tone sits beside the search. Show keyboard and Delete sit at the top of the emoji, Delete taking a whole emoji at a time, and with a screen reader each emoji is said as it goes in, and each deleted as it goes.
- Text formatting opens where the keyboard was, under the message field, as Insert emoji does, instead of over the screen, with Show keyboard, Clear all and Done at the top and only the colours scrolling, and its button, Done or Back closes it again without bringing up the keyboard. One or the other shows at a time.
- With a screen reader, each network in the buffer list says whether it's expanded or collapsed, and has Expand or Collapse among its actions, instead of a separate button before it.
### Fixed
- A notice sent to you that a server or bouncer plays back later, such as ChanServ's answer, goes to your conversation with its sender, or the server buffer, instead of a channel it names or the buffer on screen, where its old date put it among today's lines. One from before you closed that conversation stays closed.
- A screen reader reads a message, and the rows of settings, conversations, nicks, the channel list, Quick switcher, Licences, Transfers, Networks, Mentions, the notify list, log search, the buffer list's networks and the floating chat's title, by character and by word, where it said nothing.
- Closing a conversation from the buffer list says it's closed, and a screen reader moves to the conversation after it, or the one before, instead of the top of the screen.

## [1.9.4] 2026-12-04
### Added
- Emoji suggestions as you type a colon and a name, such as :thumbs, in your skin tone; a second colon puts in the first, so :heart: becomes ❤️, and a name's letters in order find it, as :jacol finds 🎃.
- Next suggestion, Previous suggestion and Use suggestion, in the message field's actions while suggestions show, with the one chosen read out, as "/join, 1 of 3"; with a keyboard, Down and Up choose one and Tab or Enter uses it.
- Read suggestions as you type, under Interaction, on as it starts: the first suggestion and how many once you pause typing.
- Send on Enter, in Keyboard, on as it starts: off, Enter starts a new line. Ctrl+Enter sends either way.
- Read nicks before their role, under How messages read: the nicklist reads "Jeremiah, owner" rather than the role first.
- Insert emoji, in a custom reaction's field, chooses the reaction from the emoji picker.
- Floating window (optional), in the permissions screen: Allow opens Android's page for displaying over other apps, which Open in a floating window needs.
### Changed
- Suggestions show in a pop-up attached to the message field, which screen readers say is there, with the gesture to reach it.
- The message field is a standard Android text box, so keyboards' Send key sends, and nick suggestions read the nick before its role, as "Caitybug, op".
- Heidrun follows your phone's language unless you choose another, at setup or in Language, where System is now a choice. Updating moves a language set to the phone's own, as setup set it, to following the phone.
### Fixed
- Menus are named Menu as they open, rather than Pop-Up Window.
- Skin tone, in Insert emoji, is kept in backups and comes with you from Heydrun.

## [1.9.3] 2026-12-03
### Added
- Search emoji, in Insert emoji: finds emoji by name or keyword in the app's language and English, such as "thumbs" or "heart", and says how many match once you pause.
- Skin tone, in Insert emoji: None, as it starts, or one of five tones, for the emoji that come in them.
- Use system info and Use now playing, at the top of each in Extras, turn the extra off entirely: its command says it's off, its variables come out empty, and it isn't suggested as you type.
### Changed
- Insert emoji offers every emoji in Unicode Emoji 18.0, from Unicode's CLDR with their names in each of Heidrun's languages, leaving out any your phone can't draw.
- System info and Now playing start off: /sysinfo, /np and their variables, such as $model and $track, say nothing until you turn them on in Extras. Conversations set to announce what's playing keep that setting.
### Fixed
- Coming back to Heidrun leaves the keyboard as it was, open or closed, instead of opening it, which brought the braille keyboard back on every return.

## [1.9.2] 2026-12-03
### Added
- Sound themes: a zip of sounds, each named as the user guide lists, with a theme.txt giving its name, its author and, if you like, a short description, added and chosen under Sound theme, in In-app sounds. Heidrun's own sounds are the Heidrun theme. The user guide's new Making a sound theme page shows how to make one.
- Under Use the sound theme for notifications, a line says when notifications still have the sounds from before your last change.
### Changed
- Use in-app sounds for notifications is now Use the sound theme for notifications, and Heidrun's sound, under Change, is now The theme's sound.
- Sound level is now App volume, and says what it does: it turns down only Heidrun's sounds, from the Sound volume chosen above it, which says it's their base volume.
### Removed
- Sound packs, and Use Heidrun's sounds: a zip of sounds is now added as a sound theme, and Heidrun's theme puts its own back. Sounds a pack set before stay as sounds set with Change; The theme's sound clears one. Other clients' file names no longer match.
### Fixed
- A private conversation you close stays closed when Heidrun reconnects to a server or bouncer that keeps history, like soju, ergo or ZNC, even closed while disconnected, and comes back only when someone writes after you closed it.

## [1.9.1] 2026-12-03
### Added
- Also read with each message, under How messages read: a switch each for Operator, Bot, Encrypted or Off-the-Record, Display name, Read receipts, Reactions and Place in the list, for the list, braille and the review keys. Read aloud says these too, off by default, adds them to messages read aloud.
### Changed
- Brief wording now only leaves out user@host in joins, parts and quits; with it on before, Place in the list starts off.
- A network's Server password is in its Connection settings, after the port, with Server type and the bouncer's login fields next. Auto-connect has just the connecting switches.
- A network's NickServ password has its own field, under Identity, kept encrypted like its other passwords: Heidrun identifies with it as you connect, and saves there the one you give when NickServ asks. The Service auth command is now the Custom login command, for other services, sent only while NickServ password is empty.

## [1.9.0] 2026-12-02
### Changed
- The app is now Heidrun, spelled as the goat of Norse myth, with a new app ID, fail.terrible.dev.heidrun. It installs as a new app: export a backup from the old one, Heydrun, and restore it here.

## [1.8.6] 2026-12-02
### Added
- History exports have options: whole networks or any conversations, a time range, a file for each day or month, which kinds of line, colours and bold kept or not, hosts or names hidden, header and Day changed lines, UTC, how times are written, and a zip protected with an AES-256 password. A conversation's own export is just that conversation.
### Fixed
- A new message no longer makes the screen reader play its scroll sound: the conversation shows it without scrolling to it.
- Voice speed and Voice pitch show only with Speak with set to Text-to-speech, as the user guide says, not greyed out with the screen reader.

## [1.8.5] 2026-12-02
### Added
- /sysinfo parts for charging, video formats in hardware, the Widevine DRM level, other input devices, phone state, region, security and DNS, and more in memory, storage, graphics, heat, display, screen, hardware, software and carrier. None needs a new permission.
### Changed
- /sysinfo's IP addresses are two parts, Private IP addresses and Public IP addresses, each off until chosen.
### Fixed
- The screen reader no longer falls to the message field while you read a busy conversation: new messages don't move the list while it's on a message, and a folded line of joins and leaves stays the same line as it grows.

## [1.8.4] 2026-12-02
### Added
- Terms of use, in About and the user guide: the welcome screen's Agree and continue agrees to them, and anyone who set up earlier is asked once, the first time they send something. Reading never needs them.
- Report, in a message's actions and a person's: sends a report to the channel's operators, as a notice only they see, or copies it for the network's staff, with your reason, and can ignore them too.
- Getting help, the last setup step: the support channel, the user guide, Report an issue, email and Mastodon. About's Need help? has email and Mastodon too.
### Changed
- The welcome screen's terms are shorter: servers are run by others, not Heidrun's maker; follow their rules and etiquette.
### Removed
- The intro tour, and Intro tour in Settings. After the welcome and permissions steps, Heidrun goes straight to your networks.
### Fixed
- Opening a conversation no longer says Loading older messages when Heidrun fetches its history by itself; pressing Load older messages still says so, and when they arrive.
- A channel opened just after turning on Keep history shows its log again, rather than only Now talking.

## [1.8.3] 2026-12-02
### Added
- A new icon and logo: a blue morpho butterfly in a speech bubble, with the braille letter h on one wing, described in words on the About screen. It works as a themed icon in one colour.
- Keep history, in Settings, History and logs, off by default: conversations kept on your phone, where no other app can read them, so a buffer opens with what was said before, even offline. The welcome screen asks about it, text logs and encrypted messages, all off unless chosen.
- Kept history's own page: delete events sooner, a size limit, scroll back through messages only, export as text, and each conversation set to follow, always or never keep (`/chanset history`). Reactions are kept, and the Mentions list outlasts a restart.
- Find in conversation and `/find` reach into kept history; `/find` on its own finds the messages that mention you.
- Search history finds kept lines with the lines around them, from channels left and networks deleted too, and `in:#channel` narrows it, beside `from:nick`.
- `/lastlog`, `/scrollback` (`/sb`), and Load older messages in More actions (`/sb older`).
- Going to a search result, a mention or a time loads every kept line in between, up to 5000.
- Close the buffer when you part, off by default. Closing a conversation keeps its history, deletes it or asks, with Export first.
- Under Show timestamps: Time format, Show the time only when it changes, Day changes, and Show the server's time (off: a message shows when it arrived, by your phone's clock).
- Logging: a file each day or month, joins and the like, private conversations, colours, and day-changed lines, each a setting; `/chanset log` for each conversation.
- Read aloud from the buffer on screen, the buffer you're in, or every buffer, saying where each line is from, such as "In #rust, alice: hi".
- Read aloud on this network, in the network editor: all messages, only mentions or off.
- Keep the screen on, under Read aloud, off by default: while reading aloud, or all the time Heidrun is on screen.
- Caps Lock check, on by default: after a message sent all in capitals, Heidrun asks whether Caps Lock is on.
- Page Up and Page Down move a whole screen, a screen keeping a line in view, or half a screen; with a screen reader, the top line is read. Ctrl+Shift+K goes to the oldest message kept.
- From the server, under Chat & Messages: Hide MOTD on connect, Where wallops show, and Where errors show and Where channel errors show, so an error about what you did is heard where you are.
- Channel modes apart in the channel list, off by default, and Show away messages once, on by default.
- Where invites show, under Chat & Messages, and invite notifications with a Join button while you're using Heidrun.
- Name who you're replying to, on by default, so clients without IRCv3 replies show whom you answered.
- When NickServ asks you to identify on a network with no login set, Heidrun offers to, and can keep the password as the SASL login or Service auth command.
- Identify again when NickServ asks, for each network, on to start with and off for a bouncer.
- Disconnect if the login fails, in each network's SASL settings, on to start with.
- QuakeNet: a Service auth command for Q logs in by CHALLENGEAUTH, so your password is never sent.
- Regain primary nick asks NickServ for your nick when you're logged in, with no password sent.
- A Sending pace for each network, and what you type goes before what scripts and now-playing announcements send.
- `/knockout <nick> [minutes] [reason]`: kick and ban, lifting the ban after the time, 5 minutes if none.
- `/names`, `/n` and `/nicks` list a channel's people in columns, narrowed with `-ops`, `-halfops`, `-voices`, `-normal` and `-count`.
- Server notices for IRC operators, on UnrealIRCd, InspIRCd, Solanum and Ergo: each kind shown and read, shown only, or hidden, with its own sound and notification.
- Twelve new sounds: given or losing op or voice, banned, a channel locked, a netsplit, a knock, NickServ asking you to identify, logging in or failing to, and a new memo; kicks have sounds of their own; and four for server notices. NickServ's answers are recognised on Anope, Atheme, Ergo, OFTC and DALnet, and from Undernet's X, QuakeNet's Q and GameSurge's AuthServ.
- Play sounds in the background, off by default, with Keep the connection alive on; When Do Not Disturb is on chooses whether they follow it.
- Sounds for messages and events from the buffer on screen, the buffer you're in, or every buffer.
- Use in-app sounds for notifications, which gives the notification categories your in-app sounds after asking.
- Sound packs: a folder or zip of sounds named after events; packs for mIRC With Speech, AdiIRC and irssi-sound work too.
- System info, in Settings, Extras: a switch for each `/sysinfo` part with what it sends, All on and off buttons, How it's written for sizes, decimals, times and temperature, `/sysinfo safe` and `/sysinfo settings`.
- Many new `/sysinfo` parts, such as battery health, chip, graphics, screens (a flip phone's cover screen too), cameras, the vibration motor, data used, Wi-Fi details, where sound plays now, keyboards, the screen reader and developer options. Those that reveal more, or say who or where you are, are off until chosen; none needs a permission.
- Variables in CTCP replies, quit, part and away messages, aliases and post-connect commands: irssi's `$J`, `$N`, `$Y` and `$Z`, and your phone's, such as `$model`, `$battery` and `$screenreader`.
- `/np` gives more of what's playing, such as album artist, year, length, progress and a link, each a variable too; Announce what's playing (`/np auto`) says it in a buffer when the track changes.
- BitlBee: typing notices both ways once `typing_notice` is on, and `/bitlbee <command>`.
- New script, on the Scripts screen, writes a script of your own in the editor, and Edit is on each script's page in Browse scripts.
- Scripts have categories and a short summary, games a Game badge, and the catalogue sixteen new scripts.
- Scripts can read `$networks`, `$chans`, `$nicks(#chan)`, `$usercount`, `$topic`, and `$isop`, `$ishop`, `$isvoice` and `$ison`.
- Client certificates with an Ed25519 key, as Libera.Chat's CertFP guide makes, and EC keys written as EC PRIVATE KEY. A phone that can't use Ed25519 says so when you save.

### Changed
- Settings in twelve pages, ordered as they're most used; IRC is now Connection, and Aliases and Keyboard shortcuts have pages of their own. Search finds each setting where it is now.
- More actions are grouped: the conversation first, then finding things, the network, Heidrun's own, and Exit.
- Browse scripts is a short list under a heading for each category, each script with a page of its own; Update all updates every script you haven't changed.
- Heidrun's own sounds are made again in irssi-sound's style, and every sound's vibration follows it, each event with a shape of its own. On and off pulses are at least 40 ms long and 60 ms apart.
- In-app sounds is a Settings category of its own, with Sound volume and Sound level.
- Log encrypted messages is now Keep encrypted messages, and covers kept history too; Join channels you're invited to is now Auto-join on invite.
- Keep logs for deletes whole days or months, and trims old lines from a conversation's one file.
- Spaces at the start of a message are sent as typed, and a line starting with a space is sent as text, not run.
- A paste of many lines that starts with a command is held by Ask before sending long pastes, rather than run at once.
- With a Service auth command, channels wait up to 10 seconds for NickServ's answer before joining.
- Post-connect commands fill in variables, and a line with a password in it is sent as written.
- `/nlist` shows or hides the nick list however the chat shows it.
- The script language: a built-in comes before a script's alias of the same name, `unsetat` removes an entry, a `;` straight after text is text, and `$name` without brackets runs your alias and gives back what it returns.
- Copy debug info shows its report a line at a time, and buttons that change many switches say so at once.

### Fixed
- In the script editor, Where am I, Read line and the other answers are said after the menu closes, instead of being cut off by it.
- A password field with Show password chosen is read by a screen reader.
- Reacting says "Reacted with" and the reaction, a message is read with its reactions, and your reaction shows at once. React isn't offered where the server won't pass reactions on.
- Deleting a connected network, or restoring a backup without it, no longer leaves its server buffer behind.
- Replacing a network's client certificate with a file that can't be used no longer deletes the one it had.
- A client certificate with a key that isn't its own is refused when you save, instead of failing when you connect.
- `/op`, `/deop`, `/voice`, `/devoice`, `/halfop` and `/dehalfop` take several nicks.
- An `irc://` link with `?key=` joins the channel with its key.
- DCC: a sender that sends nothing is a failed transfer, not a received file; an offer can't be accepted with DCC off; a file with spaces in its name can be resumed; a long name keeps its extension; and a message arriving as a send finishes no longer vanishes.
- A WHOIS for someone not online names them, and all of it shows where you asked.
- A notice you sent to a channel is no longer shown twice on servers with echo-message.
- Leaving a conversation marks it read by the server's time, exactly, and only when that's later.
- Quiet lists on Solanum servers, such as Libera, show each quiet with its mask, who set it and when.
- An open ban, quiet, exception or invite list follows changes made while it's open.
- A setting, mute, pin, ignore or DCC auto-accept changed twice quickly no longer goes back to the first change for a moment.
- Someone added to or removed from the notify list as you connect is watched, or not, at once.
- Renaming a network so only its capitals change keeps its logs.
- The network editor opens at its list of sections.
- Encoding auto-detect reads Arabic in windows-1256 and Russian in KOI8-R correctly.
- Commands keep spaces as typed: `/msg`, `/notice`, `/topic`, `/away`, `/quit`, `/raw`, `/oper`, kick and ban reasons, CTCP and the rest.
- Scripts: a comparison with an operator inside a function's arguments, `foreach` over text with runs of spaces, and `foreach` over a call with spaces.
- In-app sounds play from the start, while networks are still connecting.
- Exit waits up to two seconds for every network's quit message.
- The Part message is sent by `/part` without a reason and by closing a channel.
- On a server whose clock is off, live messages are no longer taken for replayed ones, and messages you send no longer stay below the replies.

### Security
- A script's web request redirected to another site no longer takes the script's headers, such as an Authorization token, with it.

## [1.8.2] 2026-11-28
### Heidrun
- Heidrun has a support channel, #heidrun on irc.stormux.org. Stormux, first in the network list, joins it for you; the intro tour has a Need help? step pointing to it, which offers to add Stormux back if you removed it; and About has Join the support channel.

### Fixed
- In a section of the network editor, such as Connection, the button at the top that goes back to the list of sections was read as Cancel, so it seemed there was no way back but the back gesture. It's now read as Back.
- Leaving the network editor without saving, with Cancel or Back, now asks "Discard changes?" when you've changed something, instead of losing the changes at once.
- Turning the phone while typing, such as a braille keyboard switching to landscape, rebuilt the chat screen when it became wide enough for the buffer list beside it, so the message field lost focus and the keyboard closed. The keyboard now stays open.
- With ZNC, Heidrun asked for playback on every channel it joined, as messages to `*playback` that ZNC copied to your other clients, so they opened a query for it; so did setting up push and ZNC networks. It now asks for everything once after connecting, from the newest line seen, and sends its own module commands with ZNC's `ZNC` command, which other clients don't see. Showing the member list no longer asks ZNC for NAMES again, which irssi printed as a member list.
- Regain primary nick no longer runs through a bouncer, which keeps the nick itself, so it doesn't fight the bouncer and your other clients for it. Closing a private message on ZNC clears ZNC's copy of it, so playback doesn't bring it back.

## [1.8.1] 2026-11-28
### Screen readers and braille
- Settings, Accessibility is in a new order: Voice (Speak with, speed and pitch) first, then Read aloud, Messages from other buffers, under a heading of its own, How messages read, and Spoken alerts.

### Fixed
- A notice written to you, such as NickServ's answer to `/ns help`, made no sound and wasn't read when it opened a buffer you weren't looking at. It now plays the notice sound wherever it lands, and a private buffer opening where you aren't looking is said, such as "New query with NickServ". Read private messages from other buffers, in Settings, Accessibility, off by default, also reads it, such as "NickServ privately: …": private messages, and notices written to you, a service's one line per burst. Announce mentions from other buffers now reads only mentions.
- Day headings and the first unread line were shown below the message they belong to, so a screen reader read the day's first message before its heading. They now come before it.

## [1.8.0] 2026-11-28
Heidrun's first release under its own name: HexDroid, taken rather too far for screen reader and braille users.

### Heidrun
- Heidrun is a fork of HexDroid by boxlabs, with its own name, icon, package (`fail.terrible.dev.heidrun`), guides and website (dev.terrible.fail/heidrun). HexDroid's own extras still work between the two: encrypted chats, read receipts, and restoring HexDroid backups.
- Releases come in two channels on GitHub: stable, and dev pre-releases built from the `dev` branch on every change. Obtainium can follow either.
- The setup asks for notifications and unrestricted battery on a permissions step, explaining each, with phone makers' own battery limits and a link to dontkillmyapp.com, instead of at launch.

- Connect when Heidrun starts, in Settings, IRC, on by default: whether the networks set to connect automatically connect when you open Heidrun. Off, you connect them yourself, and Reconnect after device restart still connects them after a restart.
- Settings search finds ten more switches, among them Read the topic when you join, Do not disturb's away and private messages, and Ask before opening IRC links.
### Screen readers and braille
- With events read aloud, each kind (joins, parts, quits, nick changes, topics, kicks, modes) can be on or off, and Read the topic when you join reads a channel's topic and who set it as you join.
- Ctrl+Shift+Space reads the reviewed message again and Ctrl+Shift+C copies it. Go to newest is now Ctrl+Shift+J and Review the newest Ctrl+Shift+N, off keys the screen reader and text editing use. Stop speaking interrupts the screen reader too.
- Reactions have sounds and vibrations of their own, someone reacting to your message and your own reaction, each with its own switches. Reactions to your messages, under Notifications, off by default, also notifies you and has the screen reader say it.
- A notice a person sends you notifies as a private message does; a service's, a bouncer's, the server's and a bot's don't.
- Notify for every message, in a channel's settings, notifies for all of its messages, in a Channel messages category of their own; muting still wins.
- A reply to one of your messages counts as a mention, so it notifies and sounds as one, even without your nick in it.
- Disconnecting yourself shows the server's goodbye in its own words, then Disconnected, instead of the goodbye twice as a "Server error".
- What's read aloud is chosen kind by kind: channel and private messages, actions, channel and private notices, CTCP replies, DCC, server replies, server notices, wallops, invitations, Heidrun's notices and notes, and each event. Mentions are always read. `/set speech_levels +JOINS -CRAP` changes them with irssi's names. These replace the events switch and its event chips, and earlier choices carry over.
- Server and service notices, such as NickServ's, are read aloud as messages rather than held back as events, and in the server buffer everything is read, as in a status window. Connecting says "Connecting to" the network at once.
- Move to top and Move to bottom join Move up and Move down for reordering networks, as drag handle actions and on TV's network page. Stormux is first in the network list.
- More actions ends in groups: Networks, Reconnect and Disconnect; Scripts, Settings and About; then Exit, last.
- Sending while disconnected says Not connected, and no longer marks the buffer unread.
- Announce mentions from other buffers also says invites, the notify list, failed transfers and being kicked, which otherwise only sounded.
- Losing the phone's network, Reconnect and Disconnect tidy up as a server's disconnect does: scripts' on DISCONNECT runs, channels' member lists clear, and messages still waiting for the server's echo are logged.
- A server closing the connection, as for a ping timeout or a ban, shows its reason once instead of twice.
- A failed connection, a failed login and a connection Heidrun stops retrying are said wherever you are too, once, with the network's name.
- Connecting and disconnecting are said wherever you are in Heidrun, "Connected to Libera.Chat" and "Disconnected from Libera.Chat", the Networks screen included; in a buffer on screen, its own line with the reason is read instead.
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
- Speech commands: `/ftts [on|off|here]`, `/tts voice|reader`, `/ttsrate`, `/ttspitch`, `/speak`, `/stfu`, `/last [#chan] [n]`, `/catchup [n]`, `/unread`, `/speechignore` and `/speechunignore` for a nick or channel, `/count`, `/lag`, `/typing` and `/spell [word]`.
- Voice speed and Voice pitch, under Accessibility, Spoken alerts, for Heidrun's own voice; the screen reader keeps its own.

- Dialogs work one way everywhere: Cancel first and the main button last, the title read as a heading, and a main button that can't be used yet saying what's missing instead of sitting greyed out. Risky choices, such as connecting without encryption or accepting files without asking, are marked, and on a TV focus starts on Cancel for them.
- A switch that's off because of another says which to turn on first, as Reconnect after device restart does for Keep the connection alive, and Push notifications says a push app is needed.
- Focus stays in place when a bouncer network's Import becomes "Already imported", or Import all goes.
- `/x3`, `/cp`, `/win`, `/w` and `/nowplaying` appear in the command hints.
### Encryption
- In a conversation with encryption on, a message someone sent unencrypted is marked with an open padlock and [not encrypted], said first when read aloud.
- Log encrypted messages, in Settings, Logging, is on by default; turned off, messages in encrypted conversations stay out of chat logs.
- Scripts can read encrypted messages, in Settings, Privacy, is on by default; turned off, scripts see none of the messages in an encrypted conversation.
- Off-the-Record (OTR 2 and 3) for private conversations, working with irssi-otr, Pidgin and other OTR clients. It sits in Secure Chat beside +AGE, +AGM and FiSH, with the same padlock and [Off-the-Record] before each message; start, end, compare fingerprints and verify by a question there or with irssi-otr's `/otr` commands. Heidrun answers when someone else starts it, keeps it across reconnects, and sends nothing unencrypted after the other side ends it.

### Links
- An optional Links list, as IRC clients' URL catchers keep: Collect links, in Settings, Chat & Messages, off by default, keeps the links people post on every network, and Include your own links adds yours. Open it from More actions or with `/urls [filter]`; each link reads with who posted it, where and when, and can be opened, copied, shared, removed or followed to its message. `/url [n]` opens the newest or nth newest, `/url copy [n]` copies it and `/url clear` empties the list. The newest 200 are kept until Heidrun closes, and links in encrypted buffers only while encrypted messages are logged.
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
- Settings, Notifications, Sound explains that notification sounds are Android's, changed in each network's categories, and in-app sounds Heidrun's; Play now plays the sound your network's notifications really use.
- Repeat alerts, under Notifications, alerts again every 2 minutes for a mention or private message still unread, once up to ten times, as Signal's does.
- Mute a conversation for 1 hour, 8 hours, 1 day, 1 week, or until you turn it back on, in its settings, or with `/chanset mute 8h`. A pause that ends another day shows its date.
- Pin a conversation to the top of its network, from More actions, its settings, its actions in the buffer list or `/pin`. On soju, pins are shared with your other clients through soju.im/pinned, as mutes are; Share mutes with soju and Share pins with soju, in the network's settings, turn either off, at once. Pins can be put in order with Move up and Move down, or `/pin up` and `/pin down`.
- Notifications in Settings is grouped under Alerts, Sound, Vibration and While Heidrun is open, with plainer names: Show notifications, In-app sounds, Sound volume and Sound level, and background sounds Like other apps or At Heidrun's sound volume. Notification categories are named plainly too, such as Mentions and File and chat offers.
- Sounds for what happens in the buffer on screen, mostly from irssi-sound by Jeremiah Ticket and Storm Dragon, plus Heidrun's own for the notify list, invites, being kicked, file offers, nick and topic changes and someone typing. They're levelled to be heard through a phone speaker, on the audio channel you choose (notification, media, accessibility or alarm), and can each be played, changed or turned off.
- All sounds on and All sounds off, and the same for vibrations, under Notifications, While Heidrun is open, set every event's switch at once.
- A distinct vibration for each event, built from the phone's rich haptics in textures TalkBack doesn't use, with its own switch and a Preview for each. Vibrate for mentions and private messages uses the same patterns and can be previewed.
- Highlight words have their own sound, two quick rising chirps, and their own notification category, apart from irssi-sound's hilight, which is kept for your nick.
- While Heidrun is open, every sound is the app's own, at the Sound volume you choose, including mentions and private messages in other conversations, whose notifications appear silently. While it isn't, notifications follow Android's settings by default; Notification sounds in the background can play mentions and private messages at Heidrun's volume instead, so with the accessibility or alarm volume they sound through silent mode and Do Not Disturb.
- New notifications while Heidrun isn't open, each in its own category with its own sound: Connection lost, then Reconnected or Login failed; Kicked from a channel; Invites, with a Join button; Notify list offline as well as online; and Transfer failed.
- Mentions and private messages in the buffer on screen still sound, as most chat apps do, and notifications while Heidrun is open can be turned off in favour of the sound alone. The mention and private message notification sounds can be previewed.
- Heidrun's own Do not disturb, separate from Android's: `/dnd`, `/dnd 30`, `/dnd 2h`, `/dnd until 14:30` or `/dnd off`, with `-a` to set away; More actions and Settings, Notifications, Do not disturb turn it on too. It holds back Heidrun's sounds, reading aloud, vibration, flashes and repeat alerts, and posts notifications, push ones included, without sound, while connection alerts, errors and the results of what you type get through. Private messages and chosen nicks can be let through (`/dnd allow`, `/dnd deny`, `/dnd list`, or Let through Do not disturb on a nick), and those nicks' notifications are marked important for Android's priority conversations. The top bar says when it's on, and it's kept across a restart.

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

- Heidrun asks before loading ZNC's push or controlpanel module on your ZNC, with Don't ask again; Settings, IRC has a switch for each to load it without asking.
### soju and Ergo
- soju: manage its networks from the Networks screen, load older messages on demand, search its history, and keep your read position in step with other devices.
- Upload a file from the message field on servers that offer it, such as soju and Ergo.
- Detach from a channel through ZNC or soju, with `/detach`, More actions or, with a screen reader, the channel's actions in the buffer list: the bouncer stays in it and keeps its history, and `/join` brings it back. soju also gets older read markers through soju.im/read, and file uploads check what types the server takes before sending.
- On a soju that offers soju.im/client-cert, Use this phone's certificate for soju, in the network's settings, asks soju to remember the certificate Heidrun connects with, so SASL EXTERNAL can replace the password.
- Ergo: `/persistence` shows or sets always-on, and after push is set up Heidrun says how to turn it on if Ergo wouldn't push otherwise.
- soju's Bouncer networks Actions can turn a network off and on, set the login soju uses for it (SASL), its connect commands, a login certificate and its auto-away, through BouncerServ, and the list shows which networks are turned off. `/clientcert` lists and unpins the certificates soju logs you in by, and the network's settings have both.
- soju channel options, in a soju channel's More actions, set what soju does while it's detached: which messages show, what rejoins it, and how long it's quiet before soju detaches it.
- soju server (admins) has soju's server status, its users, and adding, turning off and deleting a user, and a notice to everyone.
- ZNC: add networks to your account, add servers to them and delete them from the Bouncer networks section, through *status and controlpanel, which Heidrun loads if needed, after asking. ZNC push can be checked, tested and turned off from the network's settings.
- Server type starts at IRC server, which still recognises ZNC and soju once connected and offers to set the type to the one found; IRC server, never a bouncer, is for a server wrongly taken for one.

### Compatibility
- Older UnrealIRCd servers are asked for every rank in member lists by PROTOCTL NAMESX (and UHNAMES, when that's chosen), as the multi-prefix and userhost-in-names capabilities do elsewhere.
- `/sasl` logs in again with the network's current SASL settings without reconnecting.
- SASL adds SCRAM-SHA-512, preferred when the network offers it, and ECDSA-NIST256P-CHALLENGE: a login key kept in the phone's Keystore, registered once with NickServ.
- The notify list works on servers without MONITOR, using WATCH or, failing that, asking once a minute with ISON.
- On servers with SILENCE, people you ignore in private are blocked on the server too, so their messages never reach the phone.
- Your own CTCP VERSION and USERINFO replies, in Settings, Privacy.
- `/sysinfo` can send one part, such as `/sysinfo memory`, show the details only to you with `-show`, and include the battery; System info format, in Settings, IRC, picks the parts and their order.
- `/np` sends the music or podcast that's playing, worded by a template of your own. It's opt in: it needs Android's notification access, which the permissions screen explains and offers, and Heidrun keeps nothing from other apps' notifications.
- Passive DCC chat, both ways: Heidrun accepts passive chat offers by listening and answering with its port, and offers passive chats itself when DCC send mode is Passive or a proxy is on, instead of refusing to chat through a proxy.
- `/bot on|off` marks you as a bot on servers with bot mode. Being forwarded to another channel (470) is explained, and someone in a query going away or coming back is shown there, which with extended-monitor includes your notify list.
- User mode +g (CALLERID) is explained in words: who was blocked and how to let them through with `/accept`, and why a message to someone with +g wasn't delivered.
- The side-by-side layout goes by width, so cover screens get the phone layout and tablets get the panes upright too. The chat keeps clear of camera cutouts, and folding, switching dark mode or connecting a keyboard no longer restarts the screen.

### Scripts
- Scripts can get your attention in ways you can see, hear or feel: `notify <text>` posts a notification in a new Scripts category, titled with the buffer the script ran in, or the one on screen for a script with none, such as a timer, and opening that buffer when tapped; `flash` flashes the edge of the screen as a mention does; `vibrate` plays Heidrun's mention or private message vibration, or a short knock; and `sound <name>` plays one of Heidrun's sounds, such as `sound mention` or `sound join`, with its caption when captions are on. Each follows its own settings and Do not disturb, and works at most 5 times in 5 seconds; `flash`, `vibrate` and `sound` only while Heidrun is open.
- Scripts can speak a cue that isn't on screen, such as "your turn": `speak <text>`, `speak -i <text>` to interrupt, and `stfu`, through the screen reader or Heidrun's voice. Ordinary output is still shown, with echo, toast or a view, which the screen reader reads; an echo just after a command you typed is read aloud as that command's result, as Heidrun's own are. Scripts can speak, under Accessibility, is on by default; speech is only said while Heidrun is open and Do not disturb is off, at most 5 lines in 5 seconds.
- New events: `on HIGHLIGHT`, a live line that mentions you or a private message, in any buffer; `on TYPING`, someone starting to type; `on BUFFER`, moving to another buffer; and `on DND`, Do not disturb turning on or off, with `$text` on or off.
- `on SPEAK` can reword (`rewrite`) or silence (`halt`) a line just before it's read aloud, leaving the chat as it was, with `$isme` for your own lines; encrypted lines reach it only while Scripts can read encrypted messages is on.
- `dnd on|off|<minutes>` sets Do not disturb, and `$screen.reader`, `$screen.dnd` and `$screen.motion` say whether a screen reader, Do not disturb and Remove animations are on.
- Views: `alt` names a button, `selected` and `disabled` give its state (a selected button is outlined in the theme's primary colour; a disabled one is drawn faded, keeps focus and does nothing), `merge` reads a container as one item, named by `alt`, which can be several words in quotes, and `game` on the root keeps animations with Remove animations on. Ring seats are read in seat order. A `; @game` comment at the top of a script gives it a Game badge on the Scripts screen.
- A new guide, Accessible scripts, on scripts and screens that work for everyone, with or without a screen reader or sound, with examples.
- New guides for ZNC, soju and Ergo, on what Heidrun does with each. The commands page now lists only Heidrun's own bouncer shortcuts, and links to each bouncer's documentation for its commands.

### Fixed
- Heidrun asked servers for capabilities that don't exist, such as monitor, message-ids and unprefixed names of draft specifications, and showed switches for them that did nothing. It now asks only for real capability names.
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
- A Licences screen in About lists Heidrun's licence and those of every library, font and sound it includes, each readable in full.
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
