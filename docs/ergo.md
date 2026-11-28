# Using Ergo

[Ergo](https://ergo.chat/) is an IRC server with some of a bouncer's features built in: it can keep you connected while no app is (always-on), keep history on the server, and let several devices share one account. This page is about what Heydrun does with Ergo. Ergo's own settings and services are in [Ergo's manual](https://github.com/ergochat/ergo/blob/stable/docs/MANUAL.md).

## Setting up

Add the network as you would any other, and log in to your account with SASL; see [Getting started](getting-started.md#log-in-to-your-account). Leave **Server type** at **Detect automatically**. Ergo isn't a bouncer, so Heydrun treats it as an IRC server and auto-joins your channels as usual.

To create an account, use `/register`, or **Register account** in More actions, which can save the account and password as the network's SASL login.

## Always-on

With always-on, Ergo keeps you in your channels and keeps their history while Heydrun isn't connected. Whether you can use it depends on how the server is set up.

- Once connected, the network's Connection settings show **Stay connected on the server (always-on)**, to turn it on or off.
- `/persistence` says whether you asked for it and whether it's in effect. `/persistence on` or `off` changes it, and `/persistence default` follows the server's own setting.

## Device name

With Server type at Detect automatically, once Ergo has shown it offers always-on, the network's Connection settings show **Device name**. Give a short name for this phone, such as `phone`, and Ergo tracks what this device has missed apart from your other devices. Heydrun adds it to your login as `account@phone`. It does that only on a server that offers always-on and isn't a bouncer, which in practice means Ergo, and only with SASL PLAIN.

## History and read markers

- When you join, Heydrun fetches recent messages from Ergo, up to the **History fetch limit** in Settings, IRCv3 history. **Load older messages**, at the top of a buffer, fetches earlier ones.
- Where you've read up to is kept on the server, so a buffer you've read on another device stops counting as unread here, and its notification is removed.

## Push notifications

Ergo can tell your phone about mentions and private messages while Heydrun isn't connected, through a push app that works with UnifiedPush, such as ntfy. Turn on **Push notifications** in Settings, IRC, then connect. Ergo encrypts each push, so your push app's server can't read it.

Ergo pushes only while it keeps you connected, so push needs always-on. After giving Ergo this phone's push address, Heydrun checks, and if always-on is off it says to type `/persistence on`.

## Commands

`/persistence` is Heydrun's own command. Ergo's services, such as NickServ and ChanServ, are reached with `/ns` and `/cs` as on other networks; what they accept is in [Ergo's manual](https://github.com/ergochat/ergo/blob/stable/docs/MANUAL.md).
