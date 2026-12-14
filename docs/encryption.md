# Encryption

IRC servers can read everything you send. Heidrun can encrypt a channel or query end to end, so only the people taking part can read it. The server still sees who is talking, when, and in which channel.

Encryption is set up for each channel or query separately. Open it, then choose Secure Chat from the More actions menu, which opens the Encryption screen. Once it's encrypted, a lock button appears at the start of the message field, which opens the same screen. Each encrypted message starts with [encrypted], [encrypted, forward secret], [Off-the-Record] or [weak encryption], so you can hear how it was sent; +AGE is [encrypted, forward secret] in a query and [encrypted] in a channel. Messages read aloud start with the same words.

Heidrun supports four kinds of encryption. +AGE and +AGM are Heidrun's own; FiSH works with the many older clients that support it, and Off-the-Record with irssi-otr, Pidgin and other OTR clients.

Only one encrypts a channel or query at a time. +AGE comes first when it's on, then Off-the-Record while one is running, then a saved +AGM or FiSH key. A saved key is kept while +AGE or Off-the-Record is in use, and used again once they're off.

A notice sent with `/notice` is encrypted with a +AGM or FiSH key, as a message is. +AGE and Off-the-Record carry only messages, so a notice to a channel or person with either on isn't sent, and Heidrun says so where you typed it.

## +AGE: automatic, for queries and channels

+AGE needs no shared key. Each person has an identity, and keys are exchanged automatically once both sides have +AGE turned on. In a query, keys keep changing as you talk, so a key stolen later can't decrypt earlier messages (forward secrecy). In a channel, +AGE shares one group key with each member by invite, signs each member's messages with their own identity, and changes the key when someone leaves; anyone who gets the group key can read the channel's messages until it next changes.

To use it:

1. Open Secure Chat in the query or channel and choose Turn on +AGE. The other person does the same.
2. The first time Heidrun sees the other person's identity, it remembers it (trust on first use).
3. To be sure you're talking to the right person, compare safety numbers. The Encryption screen shows yours under Your +AGE safety number, with Copy safety number, and theirs under This contact. Compare them by another route, such as a phone call, then choose Mark verified.

If someone's identity changes later, Heidrun doesn't accept it silently. It tells you, and waits for you to decide:

- `/age pending` lists the identities waiting for a decision.
- `/age trust nick` accepts the new identity. Do this only if you know why it changed, for example they reinstalled their app.
- `/age reject nick` refuses it and keeps the old one.

The same happens when an identity Heidrun remembers for one nick is announced by another nick. It may be that person with a new nick, or that person using someone else's nick, so Heidrun says whose identity it is and waits for you to decide. When you see someone change nick, in a channel you share or in your query with them, their identity goes to the new nick with them and nothing is asked, unless Heidrun remembers a different identity for the new nick.

In a private conversation, +AGE's keys are kept while Heidrun is running. When Heidrun restarts on either side, +AGE sets itself up again as soon as either of you writes. A message sent to you while your side had lost it can't be read: Heidrun says so, and you can ask them to send it again. The other side is told +AGE was set up again, as what they sent just before may not have reached you.

+AGE works between Heidrun and HexDroid. With HexDroid, or Heidrun before version 1.9.9, on the other side, +AGE doesn't set itself up again after a restart: turn it off and on again on both sides.

## +AGM: a shared key, for channels

+AGM uses one random key that everyone in the channel or query shares. Anyone with the key can read and send messages.

Each message is tied to its channel or query and to who sent it, so it can't be moved elsewhere or passed off as someone else's, and it carries the time it was sent: a live message stamped more than 10 minutes from your phone's time, earlier or later, is refused as a replay, unless it comes from history. This is +AGM version 2. Anyone with the key can still write as anyone, so share it only with people you trust.

1. Open Secure Chat and choose Generate key.
2. Choose Reveal key to share, and give the key to the others privately, not in the channel.
3. Each of them adds the key in their own client. In Heidrun, that's Paste a key from another user, on the Encryption screen.

New key makes a new key. The old key stops working at once, so everyone has to add the new one.

The same can be done with commands: `/agm-key gen`, `/agm-key set`, `/agm-key clear` and `/agm-key info`. See [Commands](commands.md#encryption).

+AGM also works with desktop clients. Plugins for HexChat, irssi and WeeChat are in the [aes-client-plugins](https://github.com/CatsAreCool710/Heidrun/tree/main/aes-client-plugins) folder, each with instructions.

## Off-the-Record (OTR), for queries with other clients

Off-the-Record (OTR versions 2 and 3) is the encryption irssi-otr, Pidgin, WeeChat's OTR script and many other clients use for queries. There's nothing to set up beforehand. On the Encryption screen choose OTR, then Start Off-the-Record, or type `/otr init`; the other person's client answers by itself, or asks them first. When someone starts one with you, Heidrun answers at once only if you've verified their fingerprint on that network, as answering tells them you use Off-the-Record and gives them your key. Anyone else gets no answer to begin with: a line in your private conversation with them says they asked, and **Accept Off-the-Record**, among that line's actions, starts it, as `/otr init` does. **Off-the-Record from someone new**, in Settings, Privacy, can answer everyone at once instead, or no one. Someone whose private messages you ignore gets no answer and no line. Each conversation gets fresh keys, so it stays private even if your key is taken later.

To be sure you're talking to the right person, either compare fingerprints, shown on the Encryption screen or with `/otr info`, over some other channel and then switch on "I've checked their fingerprint" (`/otr trust`); or ask a question only they can answer (`/otr authq Where did we meet? at the station`). They're asked to answer in their client, and if the answers match, they're marked as verified. When someone asks you, the question appears in the query and in Secure Chat, where you can answer, or answer with `/otr auth` and the answer. A right answer to their question verifies you to them, not them to you, as they chose the question: to verify them, ask one of your own. With a secret you both know and no question (`/otr auth` and the secret, on each side), matching secrets verify each of you.

Each network you add has an Off-the-Record key of its own, so your fingerprint on one network doesn't show you're the same person on another. A network you had before version 1.9.9 keeps the key all networks shared then, so nobody who verified it has to again. To give one its own, edit the network and choose **Make a new Off-the-Record key for this network**, under Identity. It asks first, as people who verified your key there will need to verify it again, and ends that network's Off-the-Record conversations. Off-the-Record keys stay on the phone and aren't in backups.

End it with End Off-the-Record or `/otr finish`. If the other person ends it, nothing you type is sent until you end it too, or start again, so a message meant to be private never goes out unencrypted. Off-the-Record lasts while Heidrun is running; reconnecting keeps it, and an Off-the-Record conversation restarts by itself if one side lost it. After Heidrun itself restarts, a message from someone you haven't verified that can't be read says so, and `/otr init` starts the conversation again. Messages a bouncer plays back from an earlier OTR conversation can't be read, and are skipped.

Heidrun uses [otr4j](https://github.com/jitsi/otr4j) for OTR, under the Apache License 2.0.

## +OK: FiSH, for older clients

+OK is the Blowfish encryption known as FiSH, which many older IRC clients support. It's much weaker than +AGM and +AGE. Use it only when the other side can't use +AGM or +AGE.

For FiSH, you and the other person type the same Passphrase. Use at least 12 characters, since short passphrases are easy to guess.

Heidrun sends FiSH in its CBC mode. Messages in the older ECB mode are refused, with a line in their place saying so, unless **Read FiSH messages in the older ECB mode** is on, in Settings, Privacy: ECB shows when parts of a message repeat, so turn it on only for someone whose client can't send CBC. With HexChat's FiSHLiM, which uses ECB unless told otherwise, set the key with `/setkey cbc:passphrase`, so it sends CBC too.

## When someone changes nick

A key, +AGE and Off-the-Record are each kept for a nick. When the person you're talking to in a query changes nick, their +OK key and +AGE go to the new nick with them, so what you type next is still encrypted; +AGE agrees its keys again first, and holds what you type until it has. An Off-the-Record conversation can't follow a nick. Heidrun says in the query that encryption isn't on with the new nick, and you start it again.

## Messages that weren't encrypted

In a channel or query with encryption on, a message someone sent without it is marked with an open padlock and [not encrypted], which screen readers say first. It may be from someone without the key, or a client that isn't set up for it. Anyone on the network could read it, and could have written it.

## Turning encryption off

On the Encryption screen, choose Clear to remove the key, Turn off +AGE, or End Off-the-Record. Messages there are then sent unencrypted, unless another kind is still set up.

## Scripts and encrypted buffers

Scripts are kept out of encrypted channels and queries to start with: they see none of the messages you send or receive in a channel or query with a key, +AGE or Off-the-Record, so none can copy them anywhere. Commands you type there still reach scripts. For a script such as translate to work there too, turn on **Scripts can read encrypted messages** in Settings, Extras, under Scripts; scripts then see them as you do. Heidrun installed before version 1.9.9 keeps it as it was, which is on unless you turned it off.

## Chat logs and encrypted buffers

Messages in encrypted channels and queries are kept out of the kept history and the chat logs to start with, so they won't be there when you scroll back after reopening Heidrun, though a server or bouncer that keeps history can still send them again. To keep them, turn on **Keep encrypted messages** in Settings, History and logs; they're then kept as readable text, like any other, and anyone who gets hold of your history or logs can read them.

## How it works

The protocols are documented for anyone who wants to check them or support them in another client:

- [+AGE handshake](https://github.com/CatsAreCool710/Heidrun/blob/main/dev-docs/age-handshake-spec.md)
- [+AGE wire format](https://github.com/CatsAreCool710/Heidrun/blob/main/dev-docs/age-wire-format.md)
- [+AGM wire format](https://github.com/CatsAreCool710/Heidrun/blob/main/dev-docs/agm-wire-format.md)
- Off-the-Record: the [OTR version 3 protocol](https://otr.cypherpunks.ca/Protocol-v3-4.1.1.html)
