# Push notifications through ZNC

A bouncer such as ZNC stays on IRC while your phone is away, but it can't wake Heydrun to tell you about a mention or a private message. The znc-push module can: it sends each one to a push service, which shows it as a notification on your phone, even when Heydrun isn't connected.

This needs work on two sides. The first part is done on the computer that runs ZNC, by whoever looks after it. The rest is done on your phone and in Heydrun.

Soju and Ergo don't need any of this: they push through Heydrun's own **Push notifications** setting (see [Settings reference](reference.md)).

## What you need

- ZNC 1.7 or later, and a way to run commands on the computer it runs on.
- A push app on your phone. This guide uses [ntfy](https://ntfy.sh), which is free and needs no account. znc-push also supports Pushover, Pushbullet, Telegram and others; their settings are in the module's own instructions.

## 1. Build and install znc-push (on the ZNC computer)

The module is at [github.com/amyreese/znc-push](https://github.com/amyreese/znc-push). On Debian or Ubuntu, install what it needs to build:

```
sudo apt install znc-dev ca-certificates libcurl4-openssl-dev
```

Then, in the module's folder:

```
make curl=yes
make install
```

`curl=yes` makes it check the push service's certificate, which the default build doesn't. If `make` isn't there, `znc-buildmod push.cpp` builds it instead; copy the `push.so` it makes into your ZNC profile's `modules` folder.

## 2. Load the module

From Heydrun, in the conversation for your ZNC network, either for every network on your ZNC account:

```
/msg *status loadmod --type=user push
```

or for this network only:

```
/msg *status loadmod push
```

Load it one way, not both.

## 3. Choose an ntfy topic

In the ntfy app, add a subscription and give it a topic name that's hard to guess, such as a long random word. Anyone who knows the name can read what's sent to it, so don't use your nick. If you run your own ntfy server, use its address in the next step and protect the topic with a login.

## 4. Point znc-push at the topic

Back in Heydrun, send these, with your topic name in place of `your-topic`:

```
/msg *push set service url
/msg *push set message_uri https://ntfy.sh/your-topic/publish?title={context}&message={nick}:%20{message}
/msg *push set message_uri_post no
```

For a protected topic on your own server, add its login:

```
/msg *push set username your-login
/msg *push set secret your-password
```

## 5. Only when Heydrun isn't connected

Otherwise you'd be told twice, once by Heydrun and once by ntfy. This sends a push only while no client is connected to ZNC:

```
/msg *push set client_count_less_than 1
```

Other conditions you may want:

- `/msg *push set highlight word another` adds words that count as a mention, besides your nick.
- `/msg *push set away_only yes` pushes only while you're marked away.
- `/msg *push set last_notification 300` waits at least this many seconds between pushes for the same conversation. 300 is the default.

## 6. Test it

```
/msg *push send test
```

A notification saying "test" should arrive from ntfy. If it doesn't, `/msg *push set debug on` makes the module report what it tried, in the `*push` conversation.

## Turning it off

`/msg *status unloadmod push`, or `unloadmod --type=user push` if you loaded it for your account.
