# Using Heydrun with a screen reader

Heydrun is built to be used with TalkBack and other Android screen readers. This page covers what works differently from a sighted user's description of the app.

If something here doesn't work with your screen reader, please tell us in #heydrun on irc.stormux.org, or [report it on GitHub](https://github.com/CatsAreCool710/Heydrun/issues). Say which screen reader and Android version you use.

## Messages

Each message is one item, read the way Read messages aloud reads it: your read order, time and bracket settings apply when you swipe through messages too. Your screen reader can also say where you are, such as "37 of 400".

The chat has headings: one for each day (Today, Yesterday, or the date) and one at the unread messages saying how many, so your screen reader's heading navigation moves a day at a time or straight to what's new.

**Double-tap a message** to open Message actions. Depending on the message and the server, it offers:

- Reactions: common emoji, Custom reaction, and See who reacted.
- Reply to, followed by the sender's nick.
- Copy, which copies this message.
- Copy messages…, which lets you select several messages to copy at once. While selecting, each message says whether it's selected, and double-tapping it selects or unselects it.
- Delete message, which removes your message for everyone, if the server supports it.

Some actions are also on the message itself, in your screen reader's actions menu (in TalkBack, swipe up then right, or tap with three fingers):

- **Reply to**, followed by the sender's nick.
- **Open**, followed by the address, once for each link in the message.
- **Join**, followed by the channel, once for each #channel the message mentions.
- **Options for**, followed by the sender's nick: whois, private message, ignore and the rest.

Links are real links, so they also appear in TalkBack's Links menu.

A message you've sent that is still on its way says "Sending".

## Reviewing messages from the message field

You can hear recent messages without leaving the message field. They're read the way Read messages aloud reads them, with your order, time and format settings.

- **With a keyboard:** Ctrl+1 reads the newest message, Ctrl+2 the one before, and so on to Ctrl+0 for the tenth. Alt+Up and Alt+Down step back and forward from there, and Alt+End reads the newest again. Ctrl+Space stops speech.
- **By touch:** explore the messages on screen, or use Jump to unread. With Speak with set to Text-to-speech, the message field has a Stop speaking action.

## Jumping

When you jump to your first unread message, to a mention, or to the message a reply answers, your screen reader's focus moves there too. You don't have to find it yourself.

`/mentions` opens a list of the messages that mention you.

## Hearing new messages

Heydrun can have your screen reader speak new messages as they arrive, so you don't have to move focus to hear them. Turn it on in Settings, under Accessibility:

- **Read messages aloud**: speaks new messages in the conversation on screen, while Heydrun is open. Messages fetched from history aren't read.
- **Also read joins, parts, nick changes and other events**: off by default. Only events shown in the chat are read. Dropped and restored connections are always read.
- **Also read your own messages and actions**.
- **Read order**: "Nick, then message" or "Message, then nick".
- **Read the time**: before or after the message. The time is only read when Settings shows timestamps, under Chat & Messages.
- **Strip brackets**: leaves out the brackets around the time and nick, in case your screen reader speaks punctuation.
- **Speak with**: Screen reader uses your screen reader's voice. Text-to-speech uses Android's speech engine at the accessibility volume. Android 16 deprecated the way apps ask a screen reader to speak, so if your screen reader ever stops reading new messages, choose Text-to-speech.
- **Announce mentions from other conversations**: off by default. While Heydrun is open, mentions and private messages from conversations you aren't looking at are read, such as "alice in #rust: hi", with their sound. Ctrl+Alt+S reads how many conversations are unread.
- **High contrast** and **Easier-to-read font**, under Vision: shortcuts to the high-contrast themes and Atkinson Hyperlegible in Appearance. High contrast keeps your light or dark choice.
- **Bold chat text**, **Don't dim text** and **Thicker focus outline**, under Vision: bold message text; descriptions, timestamps and unsent messages at full strength rather than faded; and a 4 dp focus outline with a contrasting inner ring for keyboard and switch users.
- **Shapes before nicks**, under Vision: a shape before each nick, the same for a nick every time, so people can be told apart without relying on colour. Screen readers don't read it.
- ASCII art blocks can be zoomed by pinching with two fingers, up to four times, and scrolled sideways once zoomed; Zoom in, Zoom out and Reset zoom are also actions.
- **Swipe to reply**, under Interaction: on by default. Turn it off if replies start by accident while scrolling; Reply stays in each message's actions.
- **Larger touch targets**: off by default. Buttons, switches and other controls take touches over at least 56 dp instead of 48, and reply quotes and grouped joins are taller.
- With the phone's **Remove animations** on (Settings, Accessibility), Heydrun's scrolls jump instead of gliding, and the message you jump to is highlighted steadily instead of flashing.
- **Captions for sounds**: off by default. A short caption at the top of the screen says what each sound is for, such as "Joins: alice", for those who can't hear them; it shows whether or not sounds are on. Screen readers don't read the captions, as speech and sounds already say these.
- **Camera light for mentions**: off by default. The camera light blinks twice when you're mentioned or sent a private message while Heydrun is open.
- **Flash for mentions**: off by default. A coloured frame shows round the screen for a moment when you're mentioned or sent a private message while Heydrun is open, for when you can't hear the sounds. With the phone's Remove animations on, it appears and goes without fading.
- **Emoji in messages**: as the screen reader reads them, by default, which is every one. **Count repeats** reads a run of the same emoji once, with how many, such as "3 face with tears of joy", still named by your screen reader in your language; **Leave them out** skips them. This also changes what a braille display shows.
- **Brief wording**: off by default. Shorter messages for a braille display and for speech: no time, no "37 of 400", and no user@host in joins, parts and quits. The screen still shows them.
- **Someone typing**: off by default. When someone starts typing to you in a private conversation while Heydrun is open, play a soft sound, say "alice is typing", or both. Only some servers and apps send typing notices. Each conversation, channels included, can choose its own in its settings or with `/chanset typing sound`.
- **Summarise busy conversations**: off by default. When lines come faster than they can be read, Heydrun reads a count once it quiets down, such as "12 more messages in #linux", instead of every line. Mentions are always read.
- **Each conversation's own choice**: in a channel's or private conversation's settings, **Read aloud** can follow the app setting, read all messages, read only mentions (channels), or be off. So a busy channel can read only mentions while private conversations read everything.
- **Custom format (advanced)**: your own wording, using `{time}`, `{nick}` and `{message}`. For example, `{nick} says {message}`. Leave it empty to use the choices above.

Connection alerts, such as a lost or restored connection, are spoken once, not repeated. They're spoken even with these settings off, and so are the results of a command you type, such as `/find` finding nothing.

## Sounds

Heydrun can play a short sound for what happens in the conversation on screen: new messages, your own messages, actions, notices, private messages, mentions, joins, parts and quits, and networks connecting and disconnecting. Turn them on in Settings, under Notifications, with Play sounds in the app. Each sound has its own switch, **Play** to hear it, and **Change** to use another sound. **Sound channel** set to Accessibility makes them follow your screen reader's volume, and play even when your phone is on vibrate or silent.

## Lists and buttons

- Every button and icon has a spoken name. Unread counts, mentions, nick modes such as op and voice, and away status are read in words.
- Screens and sheets announce their names when they open, and screen titles are headings, so you can move by heading.
- Lists say which item is selected. Sections say whether they're expanded or collapsed. Buttons that can't be used right now say they're disabled.
- Connection status is announced as it changes.

## Reordering

Networks can be dragged into a different order. With a screen reader, use the **Move up** and **Move down** actions instead. They're on each network on the Networks screen, and on the drag handles in the buffer list.

The floating chat window has **Smaller** and **Larger** actions to resize it.

## Typing

Text fields have labels, and open the right keyboard: a number pad for ports, and a web address keyboard for hosts. The keyboard's Next key moves to the next field, and Done finishes.

## Keyboards

With a Bluetooth or USB keyboard:

| Key | What it does |
| --- | --- |
| Enter | Send the message |
| Shift+Enter | Start a new line in the message |
| Tab | Complete the nick you're typing. Press again for the next match. With no match, Tab moves to the next control |
| Shift+Tab | Go back to the previous nick match |
| Escape | Cancel a reply, or leave the message field |
| Ctrl+1 to Ctrl+0 | Read the newest message, or the one 2 to 10 back |
| Alt+Up, Alt+Down | Read the previous or next message |
| Alt+End | Read the newest message |
| Ctrl+Space | Stop speaking |
| Up arrow | Bring back the message you sent before |
| Down arrow | Go forward again through the messages you sent |
| Page Up, Page Down | Scroll long screens, and the messages a screen at a time |
| Alt+1 to Alt+0 | Go to conversation 1 to 10, in the order of the conversation list |
| Alt+Q to Alt+O | Go to conversation 11 to 19 |
| Alt+A | Next conversation with unread messages, mentions first |
| Ctrl+N, Alt+Right, Ctrl+Page Down, Ctrl+Tab | Next conversation |
| Ctrl+P, Alt+Left, Ctrl+Page Up, Ctrl+Shift+Tab | Previous conversation |
| Ctrl+X | First conversation of the next network. With text selected, cuts it instead |
| Alt+Shift+Down, Alt+Shift+Up | Next or previous conversation with unread messages; going forward, mentions first |
| Ctrl+G | Go to a conversation by name |
| Ctrl+A, Ctrl+E | Move to the start or end of the message. Ctrl+A twice quickly selects all of it |
| Ctrl+U | Delete from the cursor back to the start |
| Ctrl+W | Delete the word before the cursor |
| Ctrl+B, Ctrl+K, Ctrl+-, Ctrl+O | Put in bold, a colour code, underline, or reset formatting |
| Ctrl+Alt+S | Say how many conversations are unread, and how many have mentions |
| Ctrl+J | Jump to the first unread message |
| Ctrl+End | Jump to the newest message |

The keys that change conversation and edit the line are irssi's, so they work as they do there. You can change them in Settings, Accessibility, under Keyboard shortcuts: each action's key (press the new keys, or reset or turn one off), and the modifier held with the number keys for buffers and for reading recent messages. That helps if your screen reader takes some Alt keys first. Line editing and Page Up and Down stay as they are. So do the commands `/window 3`, `/window goto rust`, `/window next`, `/window prev`, `/window list` and `/window close`, and the short forms `/w`, `/wc`, `/j` and `/q`.

Up and Down only recall messages when the cursor is on the first line, so they still move the cursor in a message with several lines.

Links can be reached with the keyboard.

## Editing scripts

The script editor, in Settings under IRC, then Scripts, is a normal text field, so your screen reader's reading controls move through it by character, word or line. The keyboard doesn't autocorrect or capitalise, so code stays as you type it. **Tools** in the toolbar has the rest, and each has a keyboard shortcut:

| Tool | Shortcut | What it does |
| --- | --- | --- |
| Where am I | Ctrl+L | Says the line, the number of lines and the column |
| Read line | | Reads the line the cursor is on |
| Go to line | Ctrl+G | Moves to a line by number and reads it |
| Find | Ctrl+F | Opens Find. Next and Previous, or F3 and Shift+F3, move to each match, say "Match 2 of 5" and read its line |
| Undo, Redo | Ctrl+Z, Ctrl+Y | Undo and redo, a word or a line at a time |
| Wrap long lines | | On by default, so nothing hides off the edge |

Save, or Ctrl+S, keeps the editor open and says "Saved". If the script then fails to load, the error appears at the top with **Go to error**, which moves to the line it names. Leaving with unsaved changes asks first.

## Commands instead of menus

Almost everything in Heydrun's menus is also a slash command, which can be quicker than finding a button. For example `/join #channel`, `/whois nick`, `/find text` or `/close`. See [Commands](commands.md).

## The intro tour

The intro tour shows the main screens one step at a time. Each step moves your screen reader to its title, so swiping reads the step's text and then its buttons: Back, Next (Done on the last), and Skip. The screen behind is hidden while the tour runs. With a keyboard, Page Down goes on, Page Up goes back, and Escape skips. Run it again from Settings, under Intro tour.

Messages that mention you have a coloured bar down their left edge and the sender in bold, and are read with "Mentions you".
