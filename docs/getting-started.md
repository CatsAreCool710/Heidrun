# Getting started

## First run

The first time you open Heydrun, it asks for your language and a nickname, and shows the [terms of use](terms.md): **Agree and continue** agrees to them. Anyone who set Heydrun up before they were added is asked once, the first time they send something. Your nickname is used on all the built-in networks. Heydrun takes up to 16 characters here. IRC itself has no single limit: the original standard allowed 9, and each network now sets its own and tells Heydrun when you connect. On a network with a lower limit, the server cuts your nickname short or asks for another, and Heydrun follows.

Under Keeping conversations, it also offers **Keep history**, to keep conversations on the phone to scroll back through, **Keep text logs**, and **Keep encrypted messages**. All three are off to start with. You can change them later in Settings, History and logs.

Next, the Permissions screen offers these. Nothing is asked until you choose it:

- **Notifications**: choose Allow, and Android asks whether Heydrun may show notifications. Allow it if you want to hear about mentions and private messages while Heydrun is in the background.
- **Stay connected**: choose Allow, and Android asks whether Heydrun may always run in the background. Allow it, so Android doesn't close Heydrun with the screen off. **Tips for your phone** opens [dontkillmyapp.com](https://dontkillmyapp.com/)'s page for your phone's maker, which covers the extra settings some makers add.
- **Devices on your network**, on Android 17 and later: choose Allow if you connect to a server or bouncer on your home network, or send files and chats directly to people on the same network. Servers on the internet don't need it.
- **Now playing (optional)**: only `/np`, which sends the music or podcast that's playing, needs it. Allow opens Android's notification access for Heydrun, which it uses only to see what's playing when you type `/np`. If Android says the setting is restricted, open Heydrun's app info, choose More options, then Allow restricted settings.

Choose Continue when you're done. You can change them later in Android's settings.

Last, **Getting help** lists where to ask: **Join the support channel**, #heydrun on irc.stormux.org, where Jeremiah and others can help; the user guide; **Report an issue** on GitHub; email, [jticket@terrible.fail](mailto:jticket@terrible.fail); and Mastodon, [@jticket@kuupiaq.social](https://kuupiaq.social/@jticket). About has them all again, under **Need help?**

## Connect to a network

1. Open the Networks screen. Heydrun comes with a few networks already set up, with Stormux at the top.
2. Choose a network, then choose Connect.
3. When you're connected, Heydrun opens the network's server buffer, where the server's messages appear.

You can be connected to several networks at once.

Stormux joins #heydrun for you when it connects. That's Heydrun's support channel, so you can ask questions there.

## Add a network

On the Networks screen, choose Add network. The fields you need are:

- **Network name**: what Heydrun calls the network.
- **Host**: the server's address, for example irc.libera.chat.
- **Port**: usually 6697 for TLS.
- **Use TLS**: leave this on unless the network has no TLS.
- **Nickname** and **Alternate nick**: the alternate is used if your nickname is taken.
- **Auto-join channels**: one per line. A channel with a key is written `#channel key`.

Everything else can be left as it is. The [settings reference](reference.md#network-options) describes each option.

## Join and leave channels

- Type `/join #channel` in the message field and send it.
- To find channels, type `/list`, or choose Channel list from the More actions menu.
- To leave, type `/part`, or close the buffer.

To join a channel every time you connect, add it to the network's Auto-join channels.

## Talk to someone privately

Type `/query nick`, or `/msg nick message`. Each query gets its own buffer.

## Move between buffers

The buffer list holds every server, channel and query you have open. Each one says how many messages are unread and whether you were mentioned.

## Log in to your account

Most networks let you register your nickname, so nobody else can use it. Once you have an account, let Heydrun log you in as you connect:

1. Edit the network.
2. Under SASL authentication, turn on Enable SASL.
3. Leave the Mechanism as PLAIN unless the network recommends another.
4. Enter your account name as the Username and your Password.

To register a new account, use `/register` on networks that support it, or `/ns REGISTER password email` on networks with NickServ. Each network's website says which.

## Use a bouncer

A bouncer, such as ZNC or soju, stays connected for you and replays what you missed. Heydrun recognises ZNC and soju by itself once connected: **Server type**, in the network's Connection settings, starts at IRC server. To pick one of the bouncer's networks or name this device, set Server type to ZNC or soju instead. Either way Heydrun skips auto-join and asks the bouncer for the messages you missed. With ZNC, Playback chooses whether that's only what you missed (the default), everything ZNC kept, or left to ZNC. The guides [Using ZNC](znc.md) and [Using soju](soju.md) go through setting one up, and [Using Ergo](ergo.md) covers Ergo servers, which can keep you connected without a bouncer. The [settings reference](reference.md#bouncers) lists every bouncer option.

## Stay connected

Android may stop Heydrun in the background to save battery. If you lose your connection while the screen is off, see [Troubleshooting](troubleshooting.md#heydrun-disconnects-in-the-background).

## Next

- [IRC basics](irc-basics.md), if you're new to IRC
- [Using Heydrun with a screen reader](screen-readers.md)
- [Commands](commands.md)
