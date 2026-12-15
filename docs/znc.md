# Using ZNC

[ZNC](https://wiki.znc.in/) is a bouncer: it stays connected to IRC for you, keeps what was said while you were away, and plays it back when you connect. This page is about what Heidrun does with ZNC. ZNC's own commands, modules and settings are on the [ZNC wiki](https://wiki.znc.in/).

## Setting up a ZNC network

1. On the Networks screen, choose Add network, or edit an existing one.
2. Under Connection, fill in ZNC's **Host** and **Port**.
3. Enter your ZNC password in **Server password (PASS)**, just after Port. This is the usual way to log in to ZNC, and works with every version.
4. Set **Server type** to **ZNC bouncer**.
5. Fill in the fields that appear:
   - **Username**: your ZNC user name.
   - **Network name (optional)**: which of your ZNC networks this profile connects to, such as `libera`.
   - **Client ID (optional)**: a short name for this device, such as `phone`. See [Client ID](#client-id).
6. Leave **Use TLS** on if your ZNC has it, else turn it off.

Enter only the password. Heidrun writes the login as ZNC expects it, `user@clientid/network`, such as `alice@phone/libera`, and sends it with the password. Typing the whole `user/network:password` yourself works too.

SASL PLAIN works only on a ZNC that accepts SASL from clients, such as ZNC 1.10 with its saslplainauth module loaded. There, you can turn on SASL login instead, with your ZNC password, and leave the SASL username blank to use the ZNC username.

**IRC server**, the default Server type, recognises ZNC by itself once connected, by the capabilities ZNC offers, and the network editor then says "Detected: ZNC", with a button to switch Server type to ZNC bouncer. That's enough for playback, push and importing networks. Choose ZNC bouncer when you want a network name or a client ID, since those go into the login and must be set before connecting.

Either way, Heidrun doesn't auto-join channels on ZNC, because ZNC keeps you in them.

## Your ZNC networks

When a ZNC profile without a network name is connected, its entry on the Networks screen has a **Bouncer networks** section. It lists the networks on your ZNC account, with each one's server and whether ZNC is connected to it. It's shown with Server type at ZNC bouncer, or at IRC server once ZNC is detected.

- **Refresh** asks ZNC for the list again. The list also fills in when you send `/znc ListNetworks` yourself.
- **Import** adds a network as its own profile here, with the same address and login and that network's name. **Import all** does every network not yet imported. Imported profiles start with Connect on app start off, so turn it on for the ones you use. A profile whose name another network already has gets a number after it, such as (2), and Heidrun says so.

- **Add network** adds a network to your ZNC account: a name of letters, digits, `-` and `_`, its server, port and whether it uses TLS, a server password if it needs one, and a nick. Heidrun asks `*status` to add the network, then ZNC's controlpanel module to add the server and nick, as controlpanel can reach a network this connection isn't on. If controlpanel isn't loaded, Heidrun asks before loading it for your ZNC user, showing the command; **Don't ask again**, or **Load ZNC's controlpanel module without asking** in Settings, Connection, skips asking. Choose Don't load and the network is added without its server and nick. Heidrun says so if ZNC won't load it.
- Each network's **Actions** has **Add a server**, for another server ZNC can use for it, and **Delete**, which makes ZNC disconnect from it and forget it, with its channels and buffers. **Also delete the imported profile** removes its profile here too.

The list refreshes a moment after each change. Passwords in these commands are shown as dots where they're echoed. For anything else, such as changing a network's ident or quit message, use `/cp` (controlpanel) or ZNC's web interface.

## Quitting

When you quit or disconnect in Heidrun, ZNC treats it as Heidrun detaching: ZNC stays on the network, so you stay online there and your quit message isn't sent. To leave the network itself, use `/znc disconnect`; the message shown then is ZNC's own quit message, set in the network's settings in ZNC.

## Playback

ZNC keeps a buffer of recent lines for each channel and private message. How Heidrun gets them is set by **Playback**, shown with Server type at ZNC bouncer. It uses ZNC's playback module, which has to be loaded on ZNC; its instructions are with the module.

- **Missed messages**, the default: once Heidrun has connected, it asks for every channel and private message at once, from the newest line it saw on that network. Heidrun remembers that place across restarts, so a reconnect doesn't repeat what you've read. Private messages are played too, which ZNC otherwise holds back. Joining a channel later doesn't ask again, except one you detached from: see [Detaching from a channel](#detaching-from-a-channel).
- **Everything ZNC kept**: the whole of each buffer, every time you connect.
- **Off**: Heidrun doesn't use the module, and ZNC plays its buffers its own way.

With Server type at IRC server, Heidrun uses Missed messages whenever the module is loaded.

**Clear ZNC's copy after playback** makes ZNC forget a buffer's lines once they've been played here. That's for all your clients, so leave it off if you also use ZNC from another device.

Played-back lines are shown with the times ZNC kept for them.

Closing a private message clears ZNC's copy of it too, so playback doesn't bring it back the next time you connect. That's for all your clients.

### Notices sent to you

ZNC keeps notices sent to you, such as a service's answers, only while none of your clients is connected, and in one list for the network rather than with each private message. It sends that list to the first client that connects and then forgets it.

- With **Missed messages** or **Everything ZNC kept**, the playback module holds that list back, and ZNC forgets it all the same, so those notices don't reach Heidrun. Choose **Off** if you want them.
- With **Off**, or without the module, ZNC sends them as Heidrun connects, with the times it kept. Heidrun takes a notice to you stamped more than two minutes earlier, by the server's clock, as one of these, and puts it in your conversation with its sender, or the server buffer if you have none open, rather than in a channel it names. One from before you closed that conversation isn't shown. One kept for less than two minutes is placed as if it had just arrived.
- A notice that came while another of your clients was connected went to that client only, and one already sent to a client that connected first isn't sent again.

With more than one client on the same ZNC, see [Multiple clients](https://wiki.znc.in/Multiple_clients) on the ZNC wiki for the modules that keep each client's buffers and replies apart: [route_replies](https://wiki.znc.in/Route_replies), [clientbuffer](https://wiki.znc.in/Clientbuffer) and [playback](https://wiki.znc.in/Playback).

### buffextras

ZNC's buffextras module keeps joins, parts, quits, kicks, nick changes, topics and modes in a channel's buffer, as lines from `*buffextras`. Heidrun shows them as those events, grouped, sounded and hidden like any other, rather than as messages. A ZNC set to another language words them differently, and those are shown as they come.

## Client ID

With a **Client ID**, such as `phone`, ZNC logs this device in as `alice@phone/libera`. ZNC itself doesn't keep separate buffers per device, but some modules use the name, such as clientbuffer, which keeps each device's place apart. Leave Client ID blank to share one place with your other clients.

clientbuffer isn't part of ZNC; the maintained version is [CyberShadow's](https://github.com/CyberShadow/znc-clientbuffer). Once it's loaded, a client without a Client ID it knows gets no backlog at all, Heidrun's playback included, so give every client one first: Heidrun in Client ID, and another client in its login name, such as `alice@irssi/libera`. Loading it with `/znc LoadMod clientbuffer autoadd` adds each Client ID the first time that client connects.

## Sharing ZNC with other clients

Heidrun sends its own commands to ZNC's modules, such as asking for playback or setting up push, with ZNC's `ZNC` command rather than as a message to `*playback` or `*push`, so they don't open a private conversation in your other clients. Commands you type, such as `/znc`, are sent as messages, as you typed them.

Without ZNC's route_replies module, ZNC sends the answer to a request such as WHO, NAMES or a channel's modes to every client, so another client may show a member list or WHO reply it didn't ask for. Heidrun keeps its member lists from joins, parts and the rest rather than asking for NAMES again, but it still asks for some of these when it joins. Loading route_replies (`/znc LoadMod route_replies`) sends each answer only to the client that asked; it needs nothing from Heidrun.

## Your messages from other clients

Heidrun asks ZNC for what you send from your other devices, so a channel or private message reads the same everywhere.

## Detaching from a channel

`/detach`, or **Detach from channel** in More actions, leaves a channel here while ZNC stays in it and keeps its history. With a screen reader, a channel in the buffer list has a Detach action too. `/join` brings it back, and with the playback module, what was said while you were away is played from the last line you saw there, as ZNC holds it back. Heidrun offers this once ZNC is detected or chosen as the Server type.

## Push notifications

While Heidrun isn't connected, ZNC can still tell your phone about mentions and private messages, with the znc-push module and a push app such as ntfy. **Set up push notifications**, in the network's Connection settings, loads the module if needed, for this network or for all networks on your ZNC account, and points it at your push app. These pushes aren't encrypted, so by default Heidrun asks only for who and where, not the message. **Show message text in ZNC push**, in Settings, Connection, under Push notifications, adds the text, but then it passes your push server, such as ntfy, readable by whoever runs it: turn it on only for a push server you trust or run yourself, and choose Set up push notifications again after changing it. soju's push is encrypted. See [Push notifications through ZNC](znc-push.md).

## Away

Heidrun's **Auto-away**, in Settings, Connection, leaves bouncer connections alone unless you turn on **Also on bouncer connections**, since ZNC usually has a module that marks you away itself.

## Commands

Heidrun has shortcuts that send a command to ZNC, with suggestions as you type:

- `/znc <command>` sends it to ZNC's `*status`, such as `/znc ListNetworks`.
- `/playback <command>` sends it to the playback module.
- `/controlpanel <command>`, or `/cp`, sends it to the controlpanel module.

What those commands do is ZNC's: see [Using commands](https://wiki.znc.in/Using_commands) on the ZNC wiki, and each module's page. Any other module can be reached the long way, such as `/msg *clientbuffer help`.
