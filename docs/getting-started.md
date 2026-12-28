# Getting started

## First run

The first time you open Heidrun, it asks for your language, your phone's to start with, and a nickname. Keep your phone's and Heidrun follows it, as System does in Settings > Appearance; choose another and Heidrun keeps to that one. It also shows the [terms of use](terms.md): **Agree and continue** agrees to them. Anyone who set Heidrun up before they were added is asked once, the first time they send something. Your nickname is used on all the built-in networks. Heidrun takes up to 16 characters here. IRC itself has no single limit: the original standard allowed 9, and each network now sets its own and tells Heidrun when you connect. On a network with a lower limit, the server cuts your nickname short or asks for another, and Heidrun follows.

Under Keeping conversations, it also offers **Keep history**, to keep conversations on the phone to scroll back through, **Keep text logs**, and **Keep encrypted messages**. All three are off to start with. You can change them later in Settings, History and logs.

Next, **Look and feel** shows three sample chat lines, a join, a message and an action, drawn as you choose, and changes Heidrun as you go:

- **Theme**: System default to start with, which follows your phone's light or dark, or Light, Dark, a high contrast theme, Matrix or Terminal, and an **Accent colour** for buttons, switches and headings with the themes that take one.
- **Text and controls**: the **App font** and **Chat font**, each font's name drawn in that font, including Atkinson Hyperlegible, which makes easily confused letters such as I, l and 1 easy to tell apart; the font size; **Don't dim text**; and **Larger touch targets**.
- **Chat**: **Show timestamps**, **Colourise nicks**, **Compact mode**, and how joins, parts and quits show: **Show each one**, **Group them**, **Only for people who spoke recently**, or **Hide them**. Kicks and nick changes still show with Hide them.

Choose Continue when you're done. Everything here is also in Settings, under Appearance and Chat & Messages, and **Choose again**, at the top of Appearance, opens this screen again.

Next, **Sounds and speech**:

- **Sounds**: Heidrun's own sounds, as one of six sets, each with everything in the one before. **No sounds**, the default, plays none; notifications still sound as Android has them set. **Essentials** is connecting and disconnecting, anything that failed, mentions, highlight words, private messages and being kicked. **Conversations** adds messages, actions, notices, reactions, invites, bans, memos, files, your notify list, being identified and encryption. **Conversations and channels** adds ops and voice, topics, knocks, identifying, and what you send yourself. **Conversations, channels and who comes and goes** adds joins, parts, quits, kicks, nick changes and netsplits. **Every sound** adds typing, away, what you do to others and to channels, CTCP, lag, getting around Heidrun, server notices and wallops. Each sound can be switched on or off afterwards, on its kind's page in In-app sounds.
- With a set chosen: **Vibrate with them**, a vibration of its own for each sound that's on; **Sounds for messages and events**, which buffers sound; **Play sounds for hidden events**; and **Play sounds in the background**.
- **Hearing**: **Captions for sounds**, **Flash for mentions** and **Camera light for mentions**.
- **Speech**: **Read messages aloud** and **Speak with**. With Screen reader, messages are read only while a screen reader is on; Text-to-speech reads them in Android's own voice, for anyone, at the rate and pitch shown with it.

Choose Continue when you're done. Everything here is also in Settings, under In-app sounds and Accessibility, and **Choose again**, at the top of In-app sounds, opens this screen again.

Then the Permissions screen offers these. Nothing is asked until you choose it:

- **Notifications**: choose Allow, and Android asks whether Heidrun may show notifications. Allow it if you want to hear about mentions and private messages while Heidrun is in the background.
- **Stay connected**: choose Allow, and Android asks whether Heidrun may always run in the background. Allow it, so Android doesn't close Heidrun with the screen off. **Tips for your phone** opens [dontkillmyapp.com](https://dontkillmyapp.com/)'s page for your phone's maker, which covers the extra settings some makers add.
- **Devices on your network**, on Android 17 and later: choose Allow if you connect to a server or bouncer on your home network, or send files and chats directly to people on the same network. Servers on the internet don't need it.
- **Now playing (optional)**: only `/np`, which sends the music or podcast that's playing, needs it. Allow opens Android's notification access for Heidrun, which it uses only to see what's playing when you type `/np`. `/np` also needs **Use now playing**, in Settings, Extras, which is off to start with. If Android says the setting is restricted, open Heidrun's app info, choose More options, then Allow restricted settings.
- **Floating window (optional)**: only **Open in a floating window**, in More actions, needs it. Allow opens Android's page for letting Heidrun display over other apps, which some phones call Appear on top.

Choose Continue when you're done. You can change them later in Android's settings.

Last, **Getting help** lists where to ask: **Join the support channel**, #heidrun on irc.stormux.org, where Jeremiah and others can help; the user guide; **Report an issue** on GitHub; email, [jticket@terrible.fail](mailto:jticket@terrible.fail); and Mastodon, [@jticket@kuupiaq.social](https://kuupiaq.social/@jticket). About has them all again, under **Need help?**

## Connect to a network

1. Open the Networks screen. Heidrun comes with a few networks already set up, with Stormux at the top.
2. Choose a network, then choose Connect.
3. When you're connected, Heidrun opens the network's server buffer, where the server's messages appear.

You can be connected to several networks at once.

Stormux joins #heidrun for you when it connects. That's Heidrun's support channel, so you can ask questions there.

## Add a network

On the Networks screen, choose Add network. For one of about 80 public networks, such as OFTC or Snoonet, open **Connection** and choose **Choose a known network**: search for it, choose it, and Heidrun fills in its name, host, port and TLS. Set your nickname under **Identity**, then choose Save.

A few networks, among them EFnet, QuakeNet and Undernet, are marked **No TLS**: what you send there isn't encrypted, and Heidrun asks before it connects to one for the first time.

For any other network, the fields you need are:

- Under **Connection**:
  - **Network name**: what Heidrun calls the network. Each network needs a name of its own, as its logs are kept under it.
  - **Host**: the server's address, for example irc.libera.chat.
  - **Port**: usually 6697 for TLS.
  - **Server password (PASS)**: only if the server, or your bouncer, asks for one. Most networks don't, and it isn't your NickServ password.
  - **Server type**: leave it at IRC server for a network. For a bouncer, choose ZNC or soju; see [Use a bouncer](#use-a-bouncer).
  - **Use TLS**: leave this on unless the network has no TLS.
- Under **Identity**: **Nickname** and **Alternate nick**, used if your nickname is taken, and **NickServ password** if your nickname is registered; see [Log in to your account](#log-in-to-your-account).
- Under **Auto-join channels**: one per line. A channel with a key is written `#channel key`.

Everything else can be left as it is. The [settings reference](reference.md#network-options) describes each option.

## Join and leave channels

- Type `/join #channel` in the message field and send it.
- To find channels, type `/list`, or choose Channel list from the More actions menu.
- To leave, type `/part`, or close the buffer.

To join a channel every time you connect, add it to the network's Auto-join channels.

## Talk to someone privately

Type `/query nick`, or `/msg nick message`. Each private conversation gets its own buffer.

## Move between buffers

The buffer list holds every server, channel and private conversation you have open. Each one says how many messages are unread and whether you were mentioned.

## Log in to your account

Most networks let you register your nickname, so nobody else can use it. Once you have an account, let Heidrun log you in as you connect, in one of two ways.

SASL logs you in before anything else, where the network offers it, as most do:

1. Edit the network.
2. Under SASL authentication, turn on SASL login.
3. Leave the Mechanism as PLAIN unless the network recommends another.
4. Enter your account name as the Username and your Password.

Or, without SASL, edit the network and enter your password under Identity, in **NickServ password**. Heidrun sends it to NickServ as you connect, and joins channels once NickServ says you're identified. If NickServ asks you to identify on a network with no login set, Heidrun offers to, and **Log in with it each time I connect** keeps the password for next time.

To register a new account, use `/register` on networks that support it, or `/ns REGISTER password email` on networks with NickServ. Each network's website says which.

## Use a bouncer

A bouncer, such as ZNC or soju, stays connected for you and replays what you missed. Heidrun recognises ZNC and soju by itself once connected: **Server type**, in the network's Connection settings, starts at IRC server. To pick one of the bouncer's networks or name this device, set Server type to ZNC or soju instead. Either way Heidrun skips auto-join and asks the bouncer for the messages you missed. With ZNC, Playback chooses whether that's only what you missed (the default), everything ZNC kept, or left to ZNC. The guides [Using ZNC](znc.md) and [Using soju](soju.md) go through setting one up, and [Using Ergo](ergo.md) covers Ergo servers, which can keep you connected without a bouncer. The [settings reference](reference.md#bouncers) lists every bouncer option.

## Stay connected

Android may stop Heidrun in the background to save battery. If you lose your connection while the screen is off, see [Troubleshooting](troubleshooting.md#heidrun-disconnects-in-the-background).

## Next

- [IRC basics](irc-basics.md), if you're new to IRC
- [Using Heidrun with a screen reader](screen-readers.md)
- [Sounds, vibration and alerts](alerts.md)
- [Commands](commands.md)
