# Scripting for screen readers

This guide is about writing `.hex` scripts that work well for people who listen to Heydrun rather than look at it: what to say, when to say it, how to build a screen that reads well, and how to check it with TalkBack. It ends with complete examples to copy and change.

The language itself is described in [Scripting](scripting.md). Everything used here is in it.

## Four ways to tell someone something

A script can put a line in the chat, show a notice, change a view, or speak. They suit different things.

| Way | What happens | Use it for |
| --- | --- | --- |
| `echo <buffer> <text>` | A line appears in the chat and stays there. It has no sender, so it's read aloud only when **Read messages aloud** and **Also read joins, parts, nick changes and other events** are both on. | A record: results, errors, help text. Something the person can come back to. |
| `toast <text>` | A short notice at the bottom of the screen, gone in a few seconds. TalkBack usually reads it. | A quick "done" or "saved" after a button. |
| `text "…" live` in a view | Read out whenever it changes, while the view is on screen. | What just happened in a game or a form: the score, whose turn it is, a result. |
| `speak <text>` | Said now, through the voice chosen in **Speak with**. | Something worth interrupting for: your turn, a reminder you asked for, an answer you're waiting on. |

When in doubt, echo. A line in the chat can be found again with a swipe, `/last` or `/find`; speech is gone once it's said.

Don't speak and echo the same thing if the person also has events read aloud, or they'll hear it twice. And don't speak what a `live` text already says.

## Speaking

```
speak Your turn.
speak -i The game is starting now!
stfu
```

- `speak <text>` says the text through **Speak with**: your screen reader, or Heydrun's own voice with its **Voice speed** and **Voice pitch**. With Speak with set to Screen reader and no screen reader running, nothing is said.
- `speak -i <text>` stops whatever is being said first, the screen reader included, then says the text.
- `stfu` stops speaking, as the `/stfu` command does.

A script's speech is only said when all of these are true:

- **Scripts can speak** is on, in Settings, Accessibility, under Spoken alerts. It's on by default.
- Heydrun is open. A script can't speak from the background; a notification does that job.
- Heydrun's Do not disturb is off.
- The script hasn't spoken five times in the last five seconds. Lines past that are dropped, not saved for later.

Colour and bold codes are taken out, and only the first 500 characters are said. A line that isn't said makes no error, so a script carries on as usual.

### Speech etiquette

- **Speak rarely.** Every spoken line interrupts something: a message being read, a menu the person is in, a sentence they're typing. Speak only what they'd want to be interrupted for.
- **Use `-i` only for what can't wait.** It cuts off whatever was being said, which may be the very message that caused it. "Your turn" is worth it. "Bob joined" isn't.
- **Say the important word first.** "Your turn in #uno" beats "In #uno, it is now your turn", because people often stop listening, or interrupt, after the first few words.
- **Keep it short.** One sentence. Detail belongs in the chat, with echo.
- **Don't count on being heard.** Speech can be off, rate limited, or held by Do not disturb. Anything that matters should also be in the chat or on screen.
- **Respect Do not disturb.** Speech is held already, but a script that does anything else to get attention, such as sending a message to make someone's phone sound, should check `$screen.dnd` first.

## Knowing who's listening

Three read-only values say how the person is using their phone. They're read when the script asks, so they're always current.

| Field | Value |
| --- | --- |
| `$screen.reader` | `1` while a screen reader, such as TalkBack, is on; otherwise `0`. |
| `$screen.dnd` | `1` while Heydrun's Do not disturb is on; otherwise `0`. |
| `$screen.motion` | `0` when the phone's **Remove animations** is on; otherwise `1`. |

Use `$screen.reader` to say more, or less. For example, a script that decorates its output with emoji might leave them out for a screen reader, where each one is read by name:

```
if ($screen.reader == 1) { echo $chan Score: %score }
else { echo $chan 🏆 Score: %score 🏆 }
```

A script can also turn Do not disturb on and off itself:

```
dnd on        ; on until it's turned off
dnd 25        ; on for 25 minutes (1 to 10080, a week)
dnd off
```

It works as `/dnd` does, setting away too when **Set away while on** is on. A value it doesn't understand is ignored. This alias starts a 25 minute focus session:

```
alias focus {
  dnd 25
  toast Do not disturb for 25 minutes
}
```

Toast is used rather than speak here: once Do not disturb is on, a script's speech is held.

## Changing what's read aloud: the SPEAK event

`on SPEAK` runs just before Heydrun reads a line from the buffer on screen aloud: a new message when **Read messages aloud**, or the buffer's own Read aloud choice, reads it; an event, when events are read; the result of a command you typed; a connection alert. A handler can:

- `rewrite <text>` to say something else instead,
- `halt` to say nothing at all,
- or return, to leave it as it was.

The line in the chat is never changed, only what's said.

In a SPEAK handler:

- `$text` is the whole line as it would be spoken, worded by your settings in How messages read: the encryption note, such as [not encrypted], where there is one, the nick, the time if it's read, and the message. So match it loosely, with `isin`, `iswm` or a filter such as `on SPEAK:*http*`, rather than comparing it whole.
- `$nick` is who sent it, and is empty for events, alerts and command results.
- `$chan`, `$network`, `$isprivate` and `$me` work as in other events.

SPEAK doesn't run for mentions announced from other buffers, for `/speak`, `/last` or `/catchup`, or for a script's own `speak`. Lines from an encrypted channel or query only reach it while **Scripts can read encrypted messages** is on, in Settings, Privacy.

A SPEAK handler runs for every line read aloud, so keep it quick.

To stop reading a nick or a channel altogether, there's no need for a script: `/speechignore nick` does it. SPEAK is for the cleverer cases, such as a bot that should only be read when it mentions you.

## Views that read well

A view is read the way it's written: top to bottom, and left to right within a row. A screen reader user meets it one item at a time, without the layout to help, so each item has to make sense on its own.

### Name the screen with a heading

```
text "Higher or lower" heading bold
```

The first heading names the screen, and is said when it opens. Headings also let people jump between parts of a long view. Give each part a heading, but not every line.

### Give every button a name it can say

A button is read as its label. A label of symbols reads badly, if at all: "▲" may be read as "black up-pointing triangle". Give it `alt`:

```
button "▲" hl_guess higher alt "Higher"
button "♠" pick_suit s alt "Spades"
```

The label still shows on screen; the `alt` is what's said. Write the name of what the button does, not what it looks like.

### Say what state a button is in

- `selected` marks a button as chosen, such as a held card, a picked seat or your current answer. It's read as selected.
- `disabled` marks a button that can't be used right now. It stays where it is and can still be reached, so the person learns it exists, but it's read as disabled and a tap does nothing.

Prefer `disabled` to leaving a button out. A button that comes and goes moves everything after it, and the person loses their place.

Because a view's body is filled in before it's read, a variable can hold a state:

```
set %hl_off disabled
...
button "▲" hl_guess higher alt "Higher" %hl_off
```

While `%hl_off` is empty, the button is usable; set it to `disabled`, draw the view again, and it isn't.

### Group what belongs together

`merge` on a container reads everything in it as one item:

```
row merge gap 6 {
  text "Score"
  text "%score"
}
```

That's read as "Score, 3", in one swipe, instead of "Score" and then a lone "3". Use it for a label and its value, or a player's name, chips and cards.

`alt` on a merged container names the whole group instead of reading what's in it. On a container, `alt` takes a single word for now, without quotes.

### Use live text for what changes

```
text "%status" live
```

A `live` text is read whenever it changes, without the person having to find it. Use one, near the top, for what just happened. Two live texts that change together are read one after the other, and a live text that changes every second, such as a timer, never lets anything else be heard.

When a tap changes several things, put them in one live sentence: "A queen. Right! Score 3." rather than a live card, a live result and a live score.

### Pictures and cards

- An `image` is skipped unless it has `alt "…"` saying what it shows. Leave `alt` off for decoration.
- A `card` is read as one name, such as "Queen of hearts", "Face-down card" or "Empty", not as its rank and suit symbols.
- A `ring` reads its children in the order they're written, child 0 first, whatever their place around the table. Write seats in the order people take turns.

### Don't chatter

- Draw the view again when something changes, not on a timer.
- Say each thing once: in a live text, or with speak, not both.
- Keep labels short. "Fold", not "Click here to fold your hand".

## Games

Three things mark a script as a game:

- A `; @game` comment among the first comment lines of the file, before any code, puts a **Game** badge beside it on the Scripts screen.
- `game` on the outermost container of its view keeps the view's animations when the phone's **Remove animations** is on, as Android games do. Other views follow that setting: cards appear without dropping in. `game` only works on the outermost container, so the view needs a single one, such as a `column`, holding everything else.
- `$screen.motion` tells the script whether Remove animations is on, should it want to do less itself.

Whose turn it is matters most in a game. Put it in a live text while the game is on screen, and use `speak -i` for "your turn" when the person may be somewhere else in Heydrun.

## Testing with TalkBack

Turn your script on in Settings, IRC, Scripts, and reload it after each change. Then:

1. **Open it and listen.** The first thing said should be the screen's name, from its first heading.
2. **Swipe right through everything**, from the top. Is the order the order things happen in? Does each item make sense on its own? Is any button read as a symbol, or as just "button"?
3. **Move by heading.** In recent versions of TalkBack, swipe up then down to choose Headings, then swipe down to move. Each part should have one.
4. **Double-tap each button**, and listen. You should hear what happened, from a live text or the chat, once. Note where focus is afterwards.
5. **Check states.** A chosen button should say selected; one that can't be used, disabled. Double-tap a disabled one: nothing should happen.
6. **Explore by touch**, dragging a finger round the screen, to find anything a swipe skipped, or anything read twice.
7. **Try the settings that change speech**: Speak with set to Screen reader and to Text-to-speech, Scripts can speak off, Do not disturb on, and Remove animations on.
8. **Try it fast.** Tap a button many times quickly. Speech past five lines in five seconds is dropped; make sure nothing important was in it.

If something isn't working, `log <text>` writes to the script log, and an error there is often why a view or a line is missing.

## Examples

Each example is a complete script. Paste one into a new script on the Scripts screen, save, and turn it on. Globals start with a short prefix, such as `%hl_`, because all scripts share them.

### Dice roller

`/roll` rolls a six-sided die; `/roll 2d6` rolls two; `/roll d20` one twenty-sided die. The roll goes to the channel as an action, and you hear the result.

```
; dice.hex: /roll, /roll 2d6 or /roll d20
alias roll {
  set -l %count 1
  set -l %sides 6
  if ($1 iswm *d*) {
    set -l %parts $split($lower($1), d)
    set -l %count $get(%parts, 0)
    set -l %sides $get(%parts, 1)
  }
  if ($len(%count) == 0) { set -l %count 1 }
  set -l %count $clamp($int(%count), 1, 10)
  set -l %sides $clamp($int(%sides), 2, 100)
  set -l %rolls $list()
  set -l %i 0
  while (%i < %count) {
    push %rolls $rand(1, %sides)
    inc %i
  }
  set -l %total $sum(%rolls)
  me rolls %count d%sides: $join(%rolls, ", "). Total %total.
  speak You rolled $join(%rolls, ", "). Total %total.
}
```

- `alias roll` makes the `/roll` command. What you type after it is `$1`.
- The two `set -l` lines start with one six-sided die. `-l` keeps these values to this command, so they can't clash with another script's.
- `if ($1 iswm *d*)` checks for something like `2d6`. `$split` cuts it at the `d`, and `$get` takes the two halves: 0 is the first, 1 the second.
- `d20` has nothing before the `d`, so the next line makes an empty count 1.
- `$clamp($int(…), 1, 10)` turns the count into a whole number from 1 to 10, so `/roll 500d6` or `/roll xd6` can't flood the channel. The sides go from 2 to 100.
- The `while` loop rolls once per die. `$rand(1, %sides)` picks a number from 1 to the number of sides, and `push` adds it to the list.
- `$sum` adds them up.
- `me` sends the roll to the channel as an action, such as "rolls 2 d6: 4, 6. Total 10."
- `speak` tells you the same, without waiting for the channel. If you have your own messages read aloud, you'll hear the action too; take the `speak` line out if so.

### Your turn

Says at once when someone in a channel says it's your turn, even while something else is being read.

```
; yourturn.hex: speak at once when someone says it's your turn.
on TEXT:*turn* {
  if ($isme == true) { return }
  if (!($me isin $text)) { return }
  speak -i $nick says it's your turn in $chan
}
```

- `on TEXT:*turn*` runs for incoming lines with "turn" anywhere in them. The filter ignores case.
- The first `if` skips your own lines, such as ones you sent from another device.
- The second skips lines that don't contain your nick, so another player's turn stays quiet. `isin` is case-sensitive, which suits game bots, as they write nicks exactly.
- `speak -i` interrupts whatever is being said, the bot's own line included, and says, for example, "UnoBot says it's your turn in #uno".

This only speaks while Heydrun is open. When it isn't, the line mentions your nick, so it notifies you as any mention does.

### Shorter joins and quits

When events are read aloud, says "alice joined #rust" instead of "alice, tilde alice at some long host, has joined #rust".

```
; shorter.hex: joins, parts and quits in fewer words, when they're read aloud.
on SPEAK {
  if ($len($nick) > 0) { return }
  set -l %t $re_replace($text, " \(\S+\) has", " has")
  set -l %t $replace(%t, has joined, joined)
  set -l %t $replace(%t, has left, left)
  set -l %t $replace(%t, has quit, quit)
  rewrite %t
}
```

- `on SPEAK` runs just before a line is read aloud.
- A message has a sender in `$nick`; events don't. The first line leaves messages alone.
- `$re_replace` takes out the user@host in brackets before "has". The pattern is in quotes so its brackets and spaces are kept as written.
- The three `$replace` lines shorten the wording. They only match Heydrun's English wording; in another language, change the words to match what you hear.
- `rewrite` says the shorter version. The chat still shows the full line.

**Brief wording** and **Hide hostnames in join/part/quit messages** also take out the user@host, without a script; this one shortens the rest.

### A quiet bot

Doesn't read a busy bot aloud, unless it mentions you.

```
; quietbot.hex: don't read FactBot aloud, unless it mentions you.
on SPEAK {
  if ($lower($nick) != factbot) { return }
  if ($me isin $text) { return }
  halt
}
```

- `$lower($nick)` makes the comparison ignore case, as `==` and `!=` don't. Write the bot's nick in lower case.
- Any line from someone else is left alone.
- A line from the bot that contains your nick is read as usual.
- `halt` says nothing for the rest. They still show in the chat.

To silence the bot completely, `/speechignore FactBot` does it without a script.

### Say "link" for web addresses

```
; links.hex: say "link" instead of reading out a web address.
on SPEAK:*http* {
  rewrite $re_replace($text, "https?://\S+", "link")
}
```

- `on SPEAK:*http*` runs only for lines containing "http".
- The pattern matches `http://` or `https://` and everything up to the next space, and `rewrite` says "link" in its place. The link itself is still in the message, and in its Open action.

### Reminder

`/remind 10 the tea is ready` puts a line in the chat and says it in ten minutes.

```
; remind.hex: /remind <minutes> <what>
alias remind {
  if ($0 < 2) { echo $chan Usage: /remind <minutes> <what> | return }
  set -l %mins $int($1)
  if (%mins < 1) { echo $chan Give the minutes as a number, such as /remind 10 tea | return }
  timer $calc(%mins * 60000) remind_due $2-
  echo $chan I'll remind you in %mins minutes: $2-
}

on SIGNAL:remind_due {
  echo $chan Reminder: $1-
  speak Reminder: $1-
}
```

- `$0` is how many words followed `/remind`. With fewer than two, it shows how to use it and stops; `|` puts two statements on one line.
- `$int` makes the minutes a whole number; anything that isn't a number becomes 0, which the next line turns away.
- `timer` waits that many milliseconds (60000 to a minute), then runs `SIGNAL:remind_due`, handing it everything after the minutes, `$2-`.
- The echo confirms it, in the chat, where you can check it later.
- When the time comes, `on SIGNAL:remind_due` puts the reminder in the same buffer you set it from, and says it. Plain `speak`, without `-i`, waits for what's being said to finish.

A reminder is lost if scripts are reloaded or Android closes Heydrun. It's only spoken while Heydrun is open and Do not disturb is off; the chat line is there either way.

### Higher or lower

A small card game with a view built for a screen reader. Open it from the script launchers, under Higher or lower.

```
; @game
; higher.hex: guess whether the next card is higher or lower. Aces are low.

on LOAD {
  set %hl_faces $list(A, 2, 3, 4, 5, 6, 7, 8, 9, T, J, Q, K)
  set %hl_names $list(an ace, a 2, a 3, a 4, a 5, a 6, a 7, an 8, a 9, a 10, a jack, a queen, a king)
  set %hl_suits $list(s, h, d, c)
  sidebar add higher hl_new Higher or lower
}

alias hl_new {
  set %hl_score 0
  set %hl_off
  set %hl_hi
  set %hl_lo
  hl_deal
  set %hl_msg You have $get(%hl_names, %hl_card). Higher or lower?
  hl_draw
}

alias hl_deal {
  set %hl_card $rand(13)
  set %hl_face $get(%hl_faces, %hl_card)$pick(%hl_suits)
}

alias hl_guess {
  if (%hl_off == disabled) { return }
  set -l %was %hl_card
  hl_deal
  set -l %name $get(%hl_names, %hl_card)
  if ($1 == higher) {
    set %hl_hi selected
    set %hl_lo
  }
  else {
    set %hl_lo selected
    set %hl_hi
  }
  if (%hl_card == %was) {
    set %hl_msg It's %name, the same. That one's free.
  }
  elseif ((%hl_card > %was && $1 == higher) || (%hl_card < %was && $1 == lower)) {
    inc %hl_score
    set %hl_msg It's %name. Right! Score %hl_score.
  }
  else {
    set %hl_off disabled
    set %hl_msg It's %name. Wrong. You scored %hl_score.
  }
  hl_draw
}

alias hl_draw {
  view {
    column game gap 12 pad 16 {
      text "Higher or lower" heading bold textsize 20
      card %hl_face width 72
      text "%hl_msg" live
      row merge gap 6 {
        text "Score"
        text "%hl_score"
      }
      row gap 8 {
        button "▲" hl_guess higher alt "Higher" %hl_hi %hl_off
        button "▼" hl_guess lower alt "Lower" %hl_lo %hl_off
      }
      button "New game" hl_new
    }
  }
}
```

The script:

- `; @game`, as the first line, gives the script a Game badge on the Scripts screen.
- `on LOAD` keeps three lists: the card faces the renderer draws (T is ten), the same cards as words for speech, and the four suits. `sidebar add` puts Higher or lower among the script launchers.
- `hl_new` starts a game: score 0, both buttons usable and neither chosen. `set` with no value empties a variable.
- `hl_deal` picks a card: a number from 0 to 12 for its rank, which is also its place in both lists, and a face such as `Qh` for the queen of hearts.
- `hl_guess` runs when a button is tapped, with `higher` or `lower` as `$1`. After a wrong guess it does nothing, as the buttons are disabled.
- It remembers the old card in `%was`, deals a new one, and marks the button you tapped as selected and the other not.
- Then it compares the ranks. The same card is free, a right guess adds a point, and a wrong one ends the game, disabling both buttons.
- Every outcome becomes one sentence in `%hl_msg`, starting with the new card, so it's the first thing heard.

The view:

- `column game` holds everything, so `game` is on the outermost container: the card drops in even with Remove animations on.
- The heading names the screen, "Higher or lower", when it opens.
- The card is read as its name, such as "Queen of hearts".
- The live text is read after each tap, such as "It's a queen. Right! Score 3." That's the only thing that speaks.
- `row merge` reads the score as one item, "Score, 3".
- The arrow buttons are read as "Higher" and "Lower", from `alt`. `%hl_hi`, `%hl_lo` and `%hl_off` fill in `selected` and `disabled` when they're set, and nothing when they're empty.
- New game is always there, and starts again.

### Away notes during Do not disturb

While Do not disturb is on, tells anyone who sends you a private message that you'll read it later, once an hour per person at most.

```
; dndnote.hex: during Do not disturb, say you'll answer later.
on LOAD { set %dn_told $map() }

on TEXT {
  if ($isprivate != true) { return }
  if ($isme == true) { return }
  if ($screen.dnd != 1) { return }
  set -l %who $lower($nick)
  set -l %last $get(%dn_told, %who)
  if ($len(%last) > 0) {
    if ($calc($ctime - %last) < 3600) { return }
  }
  setat %dn_told %who $ctime
  notice $nick I'm not reading IRC just now. I'll see your message later.
}
```

- `on LOAD` makes an empty map, to remember when each person was last told.
- `on TEXT` runs for every incoming message. The first three lines let through only private messages, from someone else, while Do not disturb is on.
- `%who` is the nick in lower case, so Alice and alice count as one person.
- `$get` looks up when they were last told. Nothing there means never.
- If it was less than an hour ago (3600 seconds), it stops, so a chatty friend gets one note, not one per line.
- `setat` remembers now, `$ctime`, and `notice` sends the note. A notice is used because, by IRC custom, nothing answers a notice automatically, so two away scripts can't answer each other for ever.

People let through Do not disturb get the note too. To leave them out, check their nick before sending.
