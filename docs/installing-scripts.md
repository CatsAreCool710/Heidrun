# Installing scripts

Scripts add commands and features to Heidrun: games, text effects, translations, image sharing and
more. Heidrun comes with none; you add the ones you want, from
[Heidrun's script catalogue](https://dev.terrible.fail/heidrun/scripts/) or anywhere else.

## Browse scripts

Open **Settings**, then **Extras**, choose **Manage** under Scripts, and choose **Browse scripts**. **More actions**, then
**Scripts**, opens the same screen. Each script says:

- what it does, its version, who wrote it, and its licence
- the commands it adds
- what it reaches beyond Heidrun: the internet, a file you pick, notifications, raw IRC lines, or
  nothing at all

Choose **Install**. Every script installs **switched off**, so you can read it first: **Edit**, on its
page or on the Scripts screen, shows its source, and **Turn on**, or its switch on the Scripts screen,
turns it on. A script that offers options of its
own shows them under it, as switches or fields, once it's on.

**Remove**, on its page or on the Scripts screen, asks first, then deletes the script and what it
saved from your phone.

When a newer version is in the catalogue, Browse scripts offers **Update**. If you've edited the
script since you installed it, the button says the update replaces your edits. A script is updated
only from the repository it came from: another repository listing a script of the same name says yours
came from another repository, and has no Update. A script of your own
with the same name as one in the catalogue is never replaced. A script taken out of the catalogue says so,
with the reason, both in Browse scripts and under it on the Scripts screen, so you can decide whether
to keep it. For that, the Scripts screen reads the catalogue once when it opens, if you have a script from
it; with none, nothing is fetched until you open Browse scripts.

## Repositories

Heidrun's own repository is reviewed: every script in it was checked and read before it was added.
Choose **Repositories and links**, at the bottom of Browse scripts. There, under **Repositories**, you can add others by the address of their
`index.json`, such as one your channel or network keeps, and remove any you added. Scripts from a
repository you added say they weren't reviewed by Heidrun, so read one before turning it on.

Anyone can run a repository: see [running your own](https://github.com/CatsAreCool710/heidrun-scripts/blob/main/docs/your-own-repository.md).

## Other ways to add one

- **Install from a link**, on that same Repositories and links page, downloads a `.hex` script from an
  `https://` address. It's named as its `@name` header says, or else after the file, and isn't
  installed if you already have a script of that name.
- **Import file** on the Scripts screen adds one from your phone. If you already have a script of
  that name, it asks before the file replaces it.
- **Paste** adds one you've copied, under a name you don't already have; to change one you have,
  use its **Edit**.
- **New script** on the Scripts screen asks for a name, then opens the editor to write one. It's
  saved when you first choose Save.

These start switched off too.

## /script

`/script` does the same by typing:

| command | does |
|---|---|
| `/script` or `/script list` | lists your scripts, each on or off, with its version, and why one that's on didn't load |
| `/script load <name>` | turns a script on |
| `/script unload <name>` | turns it off |
| `/script reload` | reloads them all |
| `/script install <name>` | installs a script from the catalogues, Heidrun's first, switched off |

## What's fetched, and when

Heidrun reads the catalogues only when you open Browse scripts or type `/script install`, and as the
Scripts screen opens if you have a script from one, never in the background. It uses `https://` only, reads the catalogue and its scripts from Heidrun's site rather
than GitHub, and checks each script against the checksum in its catalogue before installing it.
While any network goes through a proxy, such as Tor, it fetches nothing, as scripts' own requests
don't; it never reaches your phone or your local network.

## Writing your own

[Scripting](scripting.md) describes the language, and
[Scripting for screen readers](scripting-for-screen-readers.md) walks through writing one. To share
yours, send it to [heidrun-scripts](https://github.com/CatsAreCool710/heidrun-scripts) by pull request.
