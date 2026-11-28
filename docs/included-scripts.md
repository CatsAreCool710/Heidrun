# Included scripts

Heydrun comes with three scripts. They're turned off at first: open **More actions**, then **Scripts**, and turn on the ones you want. Each one's settings are at the top of the script itself, so you change them with **Edit**, then **Reload**. **Revert** puts a script back as it came.

They're also good examples to read before writing your own: each is short, explains itself in comments, and uses a different part of the [scripting language](scripting.md).

## imgpaste: share an image

- `/img` asks you to pick an image, uploads it, and sends its link to the channel or query.
- `/imgme` does the same, but shows the link only to you.

It uploads to [pastebin.cloud](https://pastebin.cloud), a site running phpaste, as a guest. The image's location and other EXIF details are removed by the site. To use your own phpaste site, or an account, change these:

- `%img_ep`: the upload address, ending in `api.php?action=upload`.
- `%img_auth`: your API key as a header line, such as `Authorization: Bearer <key>`. Leave it empty to upload as a guest.

The picker only opens when you type the command, and the script is handed that one file, nothing else on your phone. The images you choose go to the site.

**It shows:** asking for a file, uploading it, and reading the server's JSON answer.

## translate: translate other languages

Lines written in an alphabet you don't read, such as Cyrillic or Chinese for an English reader, get their translation shown underneath, as `↳ alice (ru→en): ...`. `/tr <text>` translates anything you give it.

It needs a [LibreTranslate](https://libretranslate.com) server, and has none set, so nothing is sent until you choose one:

- `%tr_ep`: the server's address. Its plain address is enough.
- `%tr_apikey`: the server's API key. libretranslate.com needs one; a server you run yourself usually doesn't.
- `%tr_auto_samescript`: `1` to also translate languages in your own alphabet, such as French for an English reader. That sends many more lines.

It decides on your phone whether a line is worth translating, so ordinary chat in your own language never goes to the server. The lines it does translate go to the server you set, encrypted conversations included unless you turn off **Scripts can read encrypted messages**, in Settings, Privacy. It translates into Heydrun's language.

**It shows:** reacting to every message, a check done locally before going to the network, and web requests with their errors explained.

## whoisfilter: shorter WHOIS replies

A WHOIS reply can run to fifteen lines. This hides the ones you choose, and leaves everything else the server sends alone.

- `%wf_hide`: the reply numbers to hide. It starts with the less useful ones, such as 378 (connecting from) and 379 (modes); the full list, with what each is, is at the top of the script.
- `%wf_mode`: `keep` to hide everything except the numbers in `%wf_keep` instead.

**It shows:** reacting to the server's numeric replies, and lists.
