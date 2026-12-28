# Making a sound theme

A sound theme changes Heidrun's in-app sounds all at once. It's a zip of audio files, each named
after the sound it replaces, such as `join.wav` for joins, with a small text file, `theme.txt`,
that gives the theme's name and who made it. A sound the theme has no file for plays Heidrun's own,
so a theme can change just a few sounds or all of them.

Heidrun's own sounds are a theme too, **Heidrun, by Heidrun contributors**, chosen until you
choose another.

## 1. Make or find your sounds

- **Formats**: WAV, OGG, MP3, FLAC, M4A or Opus. WAV and OGG work everywhere.
- **Keep them short**: most of Heidrun's sounds are under a second. A long sound for something that
  happens often, such as new messages, soon gets tiring.
- **Start the sound at once**: leave no silence at the start, or it plays late.
- **Make them about as loud as each other**: Heidrun's own sounds are all levelled to the same
  loudness, so none is much louder than the rest. If yours vary, an audio editor's normalise or
  loudness tool can even them out. **App volume**, in Settings, In-app sounds, turns all of them
  down together.
- **At most 5 MB a sound and 50 MB in all.** A larger sound is left out.

Use only sounds you're allowed to use, especially if you share your theme.

## 2. Name each file

Name each file exactly as below, in lowercase, followed by its extension, such as `mention.ogg` or
`notify_online.wav`. The extension's case doesn't matter, so `notify_online.WAV` works too. If a
theme has two files for the same sound, such as `join.wav` and `join.ogg`, only one is used.

The setting is the sound's name in Settings, In-app sounds, on its kind of event's page.

A theme's sound plays only while **In-app sounds** is on, which it isn't to start with, and its own
setting is on. Most start on once In-app sounds is, but these start off: Wallops, Couldn't
connect, Couldn't send, They're away, Someone goes away, Someone comes back, You're marked away,
You're no longer away, the ones for what you do to others from `own_voice` to `own_nick` below, CTCP requests, Files sent or received, File transfers failed, Encryption on, Encryption off, Lag high, Lag back to normal, and all from `buffer_opened` on below. To hear your file for one
of them, turn its setting on first.

| File name | Setting | Plays when |
|---|---|---|
| `message` | New messages | Someone says something in a channel. |
| `own_message` | Messages you send | You say something in a channel. |
| `action` | Actions | Someone sends an action, as with `/me`. |
| `own_action` | Your actions | You send an action. |
| `notice` | Notices | A notice arrives. |
| `own_notice` | Your notices | You send a notice. |
| `private` | Private messages | Someone sends you a private message. |
| `own_private` | Your private messages | You send a private message. |
| `mention` | Mentions | Someone says your nick. |
| `highlight_word` | Highlight words | A message has one of your highlight words. |
| `join` | Joins | Someone joins a channel. |
| `part` | Parts | Someone leaves a channel. |
| `kick` | Kicks | Someone else is kicked from a channel. |
| `own_kick` | You kick someone | You kick someone from a channel. |
| `quit` | Quits | Someone quits IRC. |
| `typing` | Someone typing | Someone starts typing. |
| `notify_online` | Notify list: online | Someone on your notify list comes online. |
| `notify_offline` | Notify list: offline | Someone on your notify list goes offline. |
| `invite` | Invites | You're invited to a channel. |
| `kicked` | You're kicked | You're kicked from a channel. |
| `dcc_offer` | File and chat offers | Someone offers you a file or a direct chat. |
| `reacted` | Reactions to you | Someone reacts to one of your messages. |
| `own_reaction` | Your reactions | You react to a message. |
| `nick` | Nick changes | Someone changes their nick. |
| `topic` | Topic changes | A channel's topic changes. |
| `connected` | Connected | You connect to a network. |
| `disconnected` | Disconnected | You're disconnected from a network. |
| `op` | You're made an operator | You're made a channel operator. |
| `deop` | You're no longer an operator | Your operator status is taken away. |
| `voice` | You're given voice | You're given voice in a channel. |
| `devoice` | Your voice is taken away | Your voice in a channel is taken away. |
| `banned` | Banned from a channel | You can't join a channel because you're banned. |
| `locked` | A channel needs a key or an invite | You can't join a channel without its key or an invite. |
| `netsplit` | Netsplit | Servers split apart, once for all the quits it brings. |
| `knock` | Someone knocks on a channel | Someone asks to be let into a channel. |
| `identify` | Asked to identify | NickServ asks you to log in to your nick. |
| `identified` | Logged in to your account | You log in to your account, by SASL or NickServ. |
| `identify_failed` | Login failed | Logging in to your account fails. |
| `memo` | A new memo | MemoServ has a new memo for you. |
| `snote_connect` | Someone connects to the server | For operators: a server notice that someone connected. |
| `snote_exit` | Someone leaves the server | For operators: a server notice that someone left. |
| `snote_alert` | A kill, ban, flood or failed oper attempt | For operators: a server notice of trouble. |
| `snote` | Other server notices for operators | For operators: any other server notice. |
| `wallops` | Wallops | A wallops, globops, locops or operwall message. |
| `connect_failed` | Couldn't connect | Connecting to a network fails, once until it connects again. |
| `send_failed` | Couldn't send | The server refuses a message you sent. |
| `away` | They're away | Someone you message is away. |
| `gone_away` | Someone goes away | Someone is marked away, on servers that say so. |
| `back` | Someone comes back | Someone is no longer away. |
| `own_away` | You're marked away | You're marked away, by you, auto-away or Do not disturb. |
| `own_back` | You're no longer away | You're no longer marked away. |
| `own_voice` | You give someone voice | You give someone voice in a channel. |
| `own_devoice` | You take someone's voice away | You take someone's voice in a channel away. |
| `own_op` | You make someone an operator | You make someone a channel operator, or give them half-op, admin or owner. |
| `own_deop` | You take someone's operator status away | You take any of those away. |
| `own_ban` | You ban someone | You ban or quiet someone in a channel. |
| `own_unban` | You unban someone | You take a ban or quiet back. |
| `own_topic` | You change a topic | You change a channel's topic. |
| `own_invite` | You invite someone | Your invite to someone is sent. |
| `own_nick` | Your nick changes | Your own nick changes. |
| `ctcp` | CTCP requests | Someone sends you a CTCP request, such as VERSION. |
| `dcc_done` | Files sent or received | A file transfer finishes. |
| `dcc_failed` | File transfers failed | A file transfer fails. |
| `encrypted` | Encryption on | A conversation becomes encrypted by Off-the-Record. |
| `unencrypted` | Encryption off | Encryption ends in a conversation or channel. |
| `lag_high` | Lag high | Lag to a network goes over 5 seconds. |
| `lag_ok` | Lag back to normal | Lag goes back under 2 seconds. |
| `buffer_opened` | You open a conversation | You open a private chat or another conversation that wasn't open. |
| `buffer_closed` | You close a conversation | You close a conversation. |
| `switched` | You go to another conversation | You go to another conversation that's open. It comes often, so keep it very short. |
| `copied` | Something is copied | Something is copied while Heidrun is open. |
| `edge` | No more messages that way | You review messages with the keyboard shortcuts or a screen reader's actions, and there are no more that way. |
| `command_failed` | A command doesn't work | What you typed isn't a command, or lacks something it needs. |
| `own_join` | You join a channel | You join a channel. While it's off, `join` plays for you too. |
| `own_part` | You leave a channel | You leave a channel. While it's off, `part` plays for you too. |
| `upload_done` | An upload finishes | A file you share finishes uploading. |
| `reminder` | A mention or private message still waiting | Repeat alerts sounds for a mention or private message in the background. While it's off, the message's own sound plays again. |

## 3. Write theme.txt

Every theme needs a plain text file named `theme.txt`, with a `Name:` line and an `Author:` line,
each up to 80 characters. A `Description:` line is optional: a sentence or two on one line, up to
200 characters, saying what the theme sounds like. For example:

```
Name: Retro Beeps
Author: Jane Doe
Description: Short, bright beeps for every event.
```

The name and author are shown as the theme's name in Heidrun, such as "Retro Beeps, by Jane Doe",
and the description under it. A zip without both a name and an author can't be added. Adding a
theme with the same name and author as one you already have replaces it, so to update a theme,
keep its name and author and add the new zip.

Write it in any text editor, such as Notepad on Windows or TextEdit on a Mac (choose **Format**,
**Make Plain Text** first). Save it as UTF-8 if it has letters beyond English.

## 4. Zip it

Put the sounds and `theme.txt` in one zip. Folders inside the zip are fine; only the file names
count. If two files have the same name, the first is used.

- **On Windows**: select the files, open the context menu (Shift+F10 or the Applications key), and
  choose **Send to**, **Compressed (zipped) folder**. On Windows 11, **Compress to**, **ZIP file**
  does the same.
- **On a Mac**: select the files, open the context menu, and choose **Compress**.
- **On Linux**: in a terminal, in the folder, `zip ../retro-beeps.zip *`.
- **On Android**: many file managers can make a zip, often under a **Compress** or **Zip** option
  for the files you've selected.

Then copy the zip to your phone, if you made it elsewhere.

## 5. Add and choose the theme

1. In Settings, open **In-app sounds**. **Sound theme** is shown with **In-app sounds** on.
2. Choose **Add a theme** and pick the zip. Heidrun copies the sounds in, so the zip can be moved or
   deleted afterwards. It says what it added, such as "Added Retro Beeps, by Jane Doe, with 12
   sounds", and chooses the new theme.
3. **Sound theme** lists every theme you've added, with Heidrun's own. Under it, Heidrun says how
   many sounds the chosen theme has, and that the rest are Heidrun's.

Each event's **Preview** plays the sound in use while its sound switch is on, or while both its switches are off, so you can check them one by one. **Change**
still sets a single sound over the theme's; choose **Change** again and **The theme's sound** to go
back to the theme's.

To remove a theme you added, choose it and then **Remove this theme**. Heidrun asks first, then
deletes its sounds and goes back to its own theme. Sounds you set with Change stay.

The theme changes the sounds Heidrun plays while it's open, and in the background with **Play
sounds in the background**. Notifications keep Android's sounds until you choose **Use the sound
theme for notifications**, in Settings, Notifications; after you choose another theme, Heidrun says
there that notifications still have the old sounds, until you choose it again. See
[Changing sounds](reference.md#changing-sounds).

A backup keeps which theme you chose, but not the theme's sounds. On another phone, add the theme
again; until you do, Heidrun's own sounds play.
