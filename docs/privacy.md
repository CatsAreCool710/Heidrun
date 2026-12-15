# Privacy

Heidrun has no ads, no analytics, no crash reporting and no account. The only server of its developers' that Heidrun talks to is its website, and only for its script catalogue, when you use it; they don't receive any of your data.

This page lists everything Heidrun stores and everything it sends, and where.

## What Heidrun stores on your phone

- Your networks and settings, including passwords you save for networks.
- Encryption keys, and the Off-the-Record fingerprints you've verified.
- Certificates Heidrun makes for logging in with SASL EXTERNAL.
- Kept history, if you turn on Keep history, which is off by default: your conversations, in Heidrun's own storage, for as long as you set.
- Chat logs, if you turn on logging. Logging is off by default. Logs are kept in Heidrun's own storage, or in a folder you choose, for as long as you set under Keep logs for. Messages in encrypted channels and private conversations are kept out of both the history and the logs unless you turn on Keep encrypted messages.

These stay on your phone unless you export a backup, logs or history yourself. Uninstalling Heidrun deletes them, except logs saved to a folder you chose.

## What Heidrun sends to IRC servers

Heidrun connects only to the IRC servers you set up, or through the proxy you choose. The server, and the people you chat with, can see:

- Your messages, unless the channel or private conversation is [encrypted](encryption.md).
- Your nick, username and real name. By default, the username is `heidrun` and the real name is "Heidrun IRC for Android". You can change both for each network.
- Your IP address, unless you connect through a proxy, Tor or a bouncer.
- Your account name and password, if you log in. They're sent only to the server, over TLS when TLS is on.
- Your quit message when you leave. By default, it links to Heidrun's website. You can change it in Settings, Connection.
- Heidrun's name and version, or your own VERSION reply if you set one, to anyone who sends a CTCP VERSION request, and your real name, or your own USERINFO reply, to a USERINFO or FINGER request, and your phone's time, which shows your time zone, to a TIME request (in UTC on a network that uses a proxy), if you turn on Answer CTCP requests, in Settings under Privacy. Off by default; Heidrun installed before version 1.9.9 keeps it as it was, which is on unless you turned it off.
- That you're typing, if you turn on Send typing indicators. Off by default.
- Where you've read up to in each channel and conversation, to servers that keep it for your account, such as soju and Ergo, so your other clients there can mark it read too. Other people don't see it.
- That you've read a private message, if you turn on Read receipts. Off by default. Only other Heidrun and HexDroid users see it, but it passes through the server, so whoever runs it can see when you read.
- Your phone's details, when you type `/sysinfo`, and what's playing, when you type `/np`. Nothing is sent on its own, and `/sysinfo` and the phone's variables, such as `$model`, send nothing until you turn on **Use system info**, in Settings, Extras, System info; `/np` and its variables, such as `$track`, nothing until you turn on **Use now playing**, in Settings, Extras.
- The parts of `/sysinfo` you switch on, in Settings, Extras, System info. Those that tell others more, such as your screen reader and accessibility services, how you're online, your time zone, carrier and IP addresses, are off until you turn them on.
- A report, when you choose Report and Send to the channel's operators: who you report, what they said and when, and your reason, as a notice only the channel's operators see. The notice isn't encrypted, so from an encrypted channel, or about an encrypted message, it leaves out what was said.
- Whatever [variables](reference.md#variables) you put in your CTCP replies, quit, part and away messages or aliases, such as your phone's model, battery or screen reader. None is in them unless you add it.

What happens to your messages after that depends on the network. Many networks keep history, and other people may log channels.

## What Heidrun sends elsewhere

Each of these happens only when you turn it on or ask for it.

- **Link previews**, off by default: Heidrun fetches linked web pages to show their titles, so those sites see your IP address. Only https links on the public internet are fetched, and never on a network that uses a proxy.
- **Image and video previews**, off by default: when you open a preview, Heidrun fetches the image or video from the site it's on. YouTube thumbnails come from img.youtube.com, and YouTube videos play in YouTube's own player. Twitter and X links are looked up through api.fxtwitter.com. Never on a network that uses a proxy.
- **Pastes**: when you choose Upload as a paste, the text is sent to your paste service. The default is pastebin.cloud. It isn't offered in an encrypted channel or private conversation, where the text would leave unencrypted.
- **File uploads**: when you choose Upload file in the message field, the file goes to the file host the IRC server names, such as soju's or Ergo's, and anyone with the link can fetch it.
- **Push notifications**, off by default: the IRC server sends your messages through the push app you installed, such as ntfy, and that app's server. soju and Ergo encrypt them so that server can't read them. ZNC's push module can't, so when Heidrun sets it up it asks only for who mentioned you and where, not the message, unless you turn on **Show message text in ZNC push** in Settings, Connection.
- **Avatars**, off by default: with Show avatars on, Heidrun fetches the pictures people set for themselves from the addresses they chose, so those sites see your IP address. Only from public addresses, or your own networks' servers. Never on a network that uses a proxy.
- **Network icons**, off by default: with Show network icons on, Heidrun fetches the picture a network sets for itself from the address it gives, so that site sees your IP address, with the same limits as avatars.
- **Script images**, off by default: with Let scripts load images on, a script's pictures are fetched from the sites it names, so they see your IP address. Not from your phone or home network, and none while a network that uses a proxy is connected.
- **The script catalogue**: Browse scripts, in Scripts, and `/script install` read the list of scripts from Heidrun's website, and fetch the script you choose from it, so the site sees your IP address. The Scripts screen also reads it as it opens, if you have a script from it, to say if one was taken out. Nothing is fetched otherwise. Catalogues you add yourself are read from their own sites.
- **Scripts** you add can make web requests. Of the scripts in Heidrun's catalogue, imgpaste uploads the images you choose to pastebin.cloud, and translate sends lines to a LibreTranslate server only once you set one; it has none by default.
- **Backups, logs and exported history** go only where you save or share them. Passwords in a backup are included only if you choose to, encrypted with a passphrase you set.
- **Debug info**, from About, is copied, saved or shared only when you ask. Names are hidden unless you choose otherwise, and raw lines, what was read aloud, changed settings, phone details and the last crash are each left out unless you tick them. The last crash is kept only on your phone, and can be forgotten from there. Read it before you share it.

## Permissions

- **Notifications**: to tell you about mentions and private messages.
- **Network access**: to connect to IRC servers.
- **Local network**, on Android 17 and later: only to connect to a server or bouncer on your home network, and to send files and chats directly to people on the same network.
- **Notification access**, optional: only so `/np` can see which music or podcast is playing when you type it. Android lists this as notification access because that's the only way it lets an app see what's playing; Heidrun keeps nothing from other apps' notifications.
- **Display over other apps**: only if you use the floating chat window.
- **Run in the background**: to stay connected when Heidrun isn't on screen, with Keep the connection alive, on as it starts. Android shows a notification while it runs.
- **Run at startup**: only if you turn on Reconnect after device restart.
- **Ignore battery optimisations**: lets Heidrun ask Android, when you choose Allow, to leave it running in the background. Android asks you first.
- **Tips for your phone** opens dontkillmyapp.com in your browser; Heidrun sends that site nothing else.

## Contact

Ask questions in #heidrun on irc.stormux.org, by email to [jticket@terrible.fail](mailto:jticket@terrible.fail), or [on GitHub](https://github.com/CatsAreCool710/Heidrun/issues).

This policy covers Heidrun, made by Terrible Fail. Heidrun is based on HexDroid, which has its own privacy policy.
