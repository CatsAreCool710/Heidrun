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

Name each file after the sound it replaces, with its own extension, such as `mention.ogg` or
`notify_online.wav`. Case, spaces, hyphens and underscores don't matter: `Notify-Online.WAV`,
`notify online.wav` and `snd_notify_online.wav` all match Notify list: online. A file whose name
Heidrun doesn't know is left out, so a readme or a picture in the zip does no harm.

These are the names, with each sound as Settings, In-app sounds lists it:

| File name | Sound |
|---|---|
| `message` | New messages |
| `own_message` | Messages you send |
| `action` | Actions |
| `own_action` | Your actions |
| `notice` | Notices |
| `own_notice` | Your notices |
| `private` | Private messages |
| `own_private` | Your private messages |
| `mention` | Mentions |
| `highlight_word` | Highlight words |
| `join` | Joins |
| `part` | Parts |
| `kick` | Kicks |
| `own_kick` | You kick someone |
| `quit` | Quits |
| `typing` | Someone typing |
| `notify_online` | Notify list: online |
| `notify_offline` | Notify list: offline |
| `invite` | Invites |
| `kicked` | You're kicked |
| `dcc_offer` | File and chat offers |
| `reacted` | Reactions to you |
| `own_reaction` | Your reactions |
| `nick` | Nick changes |
| `topic` | Topic changes |
| `connected` | Connected |
| `disconnected` | Disconnected |
| `op` | You're made an operator |
| `deop` | You're no longer an operator |
| `voice` | You're given voice |
| `devoice` | Your voice is taken away |
| `banned` | Banned from a channel |
| `locked` | A channel needs a key or an invite |
| `netsplit` | Netsplit |
| `knock` | Someone knocks on a channel |
| `identify` | Asked to identify |
| `identified` | Logged in to your account |
| `identify_failed` | Login failed |
| `memo` | A new memo |
| `snote_connect` | Someone connects to the server |
| `snote_exit` | Someone leaves the server |
| `snote_alert` | A kill, ban, flood or failed oper attempt |
| `snote` | Other server notices for operators |

A few other names mean the same sounds, so sounds made for mIRC With Speech and AdiIRC work too:

- `highlight` and `hilight` are Mentions, as a highlight on IRC is your nick being said. Highlight
  words are `highlight_word`.
- `nickhighlight` is Mentions too.
- `open`, `privmsg` and `privatemessage` are Private messages.
- `chanmsg` and `channelmessage` are New messages.
- `kick` is Kicks in Heidrun; mIRC With Speech's `kick` means you were kicked, so rename it
  `kicked` if that's what it's for.
- `bann` is Banned from a channel.
- `connect` and `connecting` are Connected; `disconnect` is Disconnected.
- `inputpassword` is Asked to identify, `passwordaccepted` is Logged in to your account and
  `incorrectpassword` is Login failed.
- `dccsend` and `dccchat` are File and chat offers.

When a theme has both Heidrun's name and another for the same sound, Heidrun's wins.

## 3. Write theme.txt

Every theme needs a plain text file named `theme.txt`, with a `Name:` line and an `Author:` line.
A `Description:` line is optional. For example:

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

Each sound's **Play** button plays the sound in use, so you can check them one by one. **Change**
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
