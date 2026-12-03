# Settings, history and logs

For developers. How a setting is added to a page and to the search, the rules every settings page follows, and how the history kept on the phone and the text logs are stored. Paths are under `app/src/main/java/fail/terrible/dev/heidrun/`.

## Adding a setting

1. Add a field to `UiSettings`, in `UiState.kt`, with its default.
2. Save and read it in `data/SettingsJson.kt`. The key it's saved under is also its name for `/set`: `groupPresence` is `group_presence`. Keys that are the app's own bookkeeping, not settings, are listed in `NOT_SETTINGS` in `IrcViewModelSetCommand.kt`. `SettingsRoundTripTest` fails for a field that doesn't come back as it was saved.
3. Put its row on its page, in that page's `ui/Settings*.kt` file, with the kit's parts: `SettingToggle` or `SwitchRow` for a switch, `ChoicePicker` for a choice, `KitNumberField` or `KitField` for a value. Give the row's `item` a stable key.
4. Add a `SettingsSearchEntry` for it to `SETTINGS_SEARCH_INDEX`, in `ui/SettingsSearch.kt`: its title, its page, and its description and extra words to find it by. `SettingsSearchTest` fails for a switch the search can't find.
5. If the row is shown only while another setting is on, add it to `SEARCH_NEEDS` in the same file, as a `SearchNeed.Setting` naming that switch and its `SettingTarget`. The result then says what to turn on first, and opening it goes to that switch. `SearchNeed.Logs` is for a row shown only once there are logs.

## Adding a page

- Each page is a `SettingsCategory`, in `ui/SettingsParts.kt`, with its title, its summary and an icon. Pages in the main list are in the enum's order. A page opened from another names it as its `parent`: System info opens from Extras, Server notices from Notifications, and Kept history from History and logs. Back returns to the parent.
- Its rows are a `LazyListScope` function in a file of its own, such as `keptHistorySettings` in `ui/SettingsKeptHistory.kt`, called from `ui/SettingsScreen.kt` under `if (onePage || current == SettingsCategory.X)`.
- With **One page** chosen, every page is shown in one list, so each function starts with `if (onePage) item { OnePageHeader(SettingsCategory.X) }`, and its sections use `SettingsSubheading`, so they're headings. A page opened from another has a `KitButton` on its parent, shown only `if (!onePage)`, since on one page it follows its parent.
- A command can open a page, and a row on it, with `openSettingsAt(page, key)`, as `/sysinfo settings` and `/np settings` do. Back then returns to the chat.

## How settings pages behave

These keep every page the same for a screen reader user.

- **Three or more settings that belong to one switch are hidden under it** until it's on, directly below it. Pass `reveals = true` to its `SettingToggle` or `SwitchRow`: while it's off, the switch says "More settings appear below when this is on", and turning it on or off says "Its settings are shown below" or "Its settings are hidden", with the screen reader staying on the switch. Read messages aloud, Auto-away, Keep history, Enable logging, Enable DCC and Push notifications work this way.
- **One or two settings that wait for another stay in their place, greyed out, saying why**, with `disabledReason`. `turnOnFirst(on, R.string.label)` gives "Turn on “Collect links” first." for a switch on the same page; `kit_turn_on_first_in` names the page too, and `kit_turn_on_either` names two switches either of which will do.
- **A setting that waits for a switch on another page has a Go to button under it**: `GoToSettingButton(SettingTargets.keepAlive, R.string.setting_keep_alive)` reads "Go to “Keep the connection alive”" and opens that page on the switch. The switch's row carries `Modifier.settingTarget(key)`, so the screen reader lands on it, and its target is listed in `SettingTargets` in `ui/SettingsParts.kt`. So each setting is changed in one place.
- **Every switch can be found by searching**, including those hidden or greyed out.
- **A row of many switches of one kind has all-on and all-off buttons**, `AllOnOffButtons`, such as All sounds on and All sounds off, and each says what it did.

## Kept history

`HistoryStore.kt` keeps the history in Android's own SQLite, in `history.db` in app storage, with write-ahead logging so reading scrollback doesn't wait for a line being kept. It's opened on first use, as `IrcViewModel.history`.

- **The table.** One table, `lines`: the network's id, which a rename doesn't change; the buffer's name; the time; the message id; the sender; the text; whether it's an action, an event or a mention; and `extra`, as JSON, for reactions and the other flags a line is shown with.
- **Each line once.** A line with a message id is kept once per buffer, however it arrives, live or played back. One without is kept once per sender, text and moment, within a few seconds' skew; when it comes back with an id, as your own line does when the server echoes it, the kept copy takes the id.
- **Its lane.** `HistoryStore` isn't thread-safe. Every call runs on `IrcViewModel.historyLane`, one at a time and in order, so a line is kept before the next is looked up. `keepInHistory`, in `IrcViewModelBuffers.kt`, launches on the lane after the line reaches the screen.
- **What's kept.** `keepsHistory(key)`, in `IrcViewModelHistory.kt`: a conversation's own Kept history choice, else Keep history. Joins, parts, quits, nick and mode changes, the topic shown on joining and CTCPs are kept as events (`HISTORY_EVENT_KINDS`).
- **Its limits.** `tidy(HistoryPolicy)` deletes lines past their days, events sooner with Delete events sooner, then the oldest past the size limit, events first, and makes the file smaller. It runs when the limits change, once each start, and every 2000 lines kept.
- **Reading it.** `lines` pages back or forward by time, without events for Scroll back through messages only; `around` gives the lines either side of a moment, for a mention or a search result; `oldest`, `mentions`, `search` and `conversations` serve `/scrollback home`, the Mentions list, Search history and Closed conversations. `loadOlderHistory`, in `IrcViewModelHistory.kt`, pages the kept history first, and asks the server once a buffer's kept lines run out (`keptHistoryDone`). Find in conversation, `/lastlog` and `/scrollback` are in `IrcViewModelScrollback.kt`.
- **Closing.** `requestClose`, in `IrcViewModelBuffers.kt`, does as **When you close a conversation, its history** says: keeps it, deletes it, or sets `closeAsk`, which `ui/CloseHistoryDialog.kt` shows; that calls `finishClose`. Deleting a network deletes its history.
- **Export.** `writeKeptHistoryZip` and `writeConversationText` write lines with `formatLogLine` and name files with `LogWriter`'s names, so an export reads as the logs do.

## Text logs

`LogWriter.kt` writes them, a line at a time on `IrcViewModel.logLane`, one write after another, keeping at most 32 files open.

- **Where.** In app storage, under `logs/<network>/`, or in the folder the user chose, through Android's storage access framework, under `<folder>/<network>/`. If the folder can't be read, as after restoring a backup on a new install, it's marked unreadable and the Log folder setting says so.
- **File names.** One file per conversation, `<buffer>.txt`, with the characters FAT and NTFS storage reject replaced, so the same names work on SD cards and cloud folders. The server buffer is `server.txt`, and a query with someone called server is `server_.txt`. With New log file at Each day or Each month, `datedLogFileName` adds the date: `#rust.2026-11-30.txt` or `#rust.2026-11.txt`. `undatedLogFileName` and `newestLogFilesFirst` let reading back, search and export go through every file of a conversation.
- **Day changed lines.** With Day changed lines in logs on and New log file not Each day, a new day's first line in a file is preceded by "--- Day changed", and reading back skips it.
- **Retention.** `purgeOlderThan(days, folder)`: 0 keeps everything. A day's or month's file is deleted once all of it is older than the cutoff (`datedLogFileEndMs`); a conversation's one file loses the lines older than it, found by the date and time each line starts with. It runs when logging, Keep logs for or the folder change, which includes each start, and with the first line written each day.
