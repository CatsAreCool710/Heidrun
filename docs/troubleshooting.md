# Troubleshooting

If none of this helps, ask in #heidrun on irc.stormux.org, email [jticket@terrible.fail](mailto:jticket@terrible.fail), or [report the problem on GitHub](https://github.com/CatsAreCool710/Heidrun/issues). See [Reporting a problem](#reporting-a-problem) for what to include.

## Heidrun won't connect

- **Check the address and port.** Most networks use port 6697 for TLS. Port 6667 is usually for unencrypted connections, which need Use TLS turned off.
- **"Insecure connection blocked"**: the network is set up without TLS. Heidrun asks before sending your messages and password unencrypted. If the network has TLS, turn on Use TLS and use its TLS port instead. Otherwise choose Allow & Connect.
- **Certificate errors**: the server's certificate couldn't be checked. This is normal for servers with self-signed certificates. If you trust the server, turn on Allow invalid certificates in the network's settings. The next connection stops at the server's certificate: check its fingerprint with whoever runs the server, then choose **Trust this certificate**, or type `/trust`. Heidrun then warns you if it changes. If the server has a Strict Transport Security policy, certificate errors can't be bypassed.
- **A server on your home network**: on Android 17 and later, connecting to a local address, such as a bouncer at home, needs the Local Network permission. Heidrun asks for it when you connect.
- **Through Tor**: make sure Orbot or Tor Browser is running, and that the network allows Tor connections. Many networks require SASL over Tor. If the proxy isn't running yet, Heidrun says it couldn't reach the proxy and keeps trying, so it connects once you start it.

To see exactly what's going on, turn on Raw protocol log in Settings, Extras, under Troubleshooting. Each network then gets a Raw buffer showing every line sent and received, with passwords hidden.

## Times look wrong, or messages arrive out of order

A server whose clock is off stamps everyone else's messages with its own time. Heidrun shows a new message with the time it arrived, by your phone's clock, and keeps messages in the order they arrived, so this only shows if you turn on **Show the server's time**, in Settings, Chat & Messages, which shows the server's time instead. Heidrun also measures how far off the server's clock is, so its messages aren't taken for history played back. If one network's times are all a minute or two out, tell its admins: their server's clock needs setting.

## Heidrun disconnects in the background

Android stops apps in the background to save battery. To stay connected:

1. Turn on Keep the connection alive in Settings, Connection. It's on to start with. Heidrun then shows a notification while it's connected.
2. When you turn on Keep the connection alive, Heidrun offers to let it run unrestricted in the background. Choose Allow, then allow it in Android's prompt. If your phone has no prompt, Heidrun opens the battery optimisation list instead: find Heidrun there and choose not to optimise it.
3. Some makers, including OnePlus, Samsung and Xiaomi, add their own limits on top of Android's. Choose Tips for your phone to open [dontkillmyapp.com](https://dontkillmyapp.com/)'s page for your phone, which explains them step by step.

If your server supports it, Push notifications can tell you about messages without Heidrun staying connected.

## No notifications

- Check that Android allows Heidrun to show notifications, in Android's settings for the app.
- Check Show notifications, Mentions and highlight words, and Private messages in Settings, Notifications, under Alerts.
- You don't get a notification for messages in the buffer you have open on screen.
- To be notified when a word other than your nick is said, add it under Highlights, in Settings, Notifications, or with `/hilight word`.

## My nick is taken

Heidrun connects with your Alternate nick instead. If Regain primary nick is on, in Settings, Connection, it keeps trying to switch back until it can, except through a bouncer, which keeps the nick itself.

If the nick is yours and registered, someone, or an old connection of yours, may be using it. Use `/ns GHOST nick password` or `/ns RECOVER nick password`, depending on the network's services.

## Logging in fails

- Check the SASL Username and Password. The username is your account name, which may differ from your nick.
- SCRAM-SHA-256, SCRAM-SHA-512 and EXTERNAL need the network to support them. If unsure, use PLAIN: Heidrun switches to SCRAM by itself when the network offers it.
- With EXTERNAL and a certificate Heidrun made, the certificate is new after you reinstall Heidrun or restore a backup. Log in with your password once, then add the new certificate to your account again from the network's certificate settings.

## File transfers fail

When you send a file or start a DCC chat, the other person's client connects to your phone. On mobile data, and on most Wi-Fi networks, your phone can't accept incoming connections, so sending fails even though receiving works.

- On your own Wi-Fi, forward the ports set in Lowest incoming port and Highest incoming port to your phone.
- Your offer gives the address your phone uses for its connection to the IRC server, so with Wi-Fi and mobile data both on, or a VPN, it's the one that connection goes through.
- Set DCC send mode, on the File transfers screen, to Passive, so the other person's client listens and your phone connects to it. This works for files and chats, if their client supports passive DCC. Through a proxy, Heidrun always offers passive.
- Receiving needs your phone to reach the sender. If their network blocks incoming connections, their client may offer passive (reverse) DCC instead, which Heidrun accepts.
- Encrypted transfers (SDCC) only work if both clients support them.

## Too much is being read aloud

- In Settings under Accessibility, What's read aloud, turn off the kinds of line you don't need, under Messages read aloud, Server lines read aloud, Heidrun's lines read aloud and Events read aloud. Or type `/set speech_levels -CRAP -JOINS`, with the names in [Screen readers](screen-readers.md).
- For one busy channel, `/chanset speech mentions` reads only lines that mention you.
- To hide a bot's adverts in one channel, so they aren't read either, type `/filter here` with some of their text; see [Commands](commands.md).
- Turn on Smart filter, in Settings under Chat & Messages, so joins and parts show only for people who spoke recently.
- Change the Read order, or write a shorter Custom format.

## Some keyboard shortcuts don't work

- Heidrun's keys use Ctrl because screen readers keep Alt: TalkBack's and SandFly's shortcut key is Alt unless you change it, and a key held with it goes to the screen reader first. If you've set Heidrun's keys to use Alt, such as the number keys for buffers, set your screen reader's key to something else, such as Meta or Insert.
- Pressing Ctrl on its own stops TalkBack's speech, so a Ctrl shortcut also cuts off whatever was being read. That's expected.
- Change any key in Settings, Keyboard.

## Reporting a problem

1. Open About, then choose Copy debug info. It has your Heidrun version and build, connection details, the server's features and recent errors, with names hidden; tick what else to add, such as the last crash. Copy it, save it to a file, or share it to another app. Check it before sharing.
2. Describe what you did, what you expected, and what happened instead.
3. If it's about accessibility, say which screen reader and Android version you use.
4. Post it in #heidrun on irc.stormux.org, or [on GitHub](https://github.com/CatsAreCool710/Heidrun/issues).
