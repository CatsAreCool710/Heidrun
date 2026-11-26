# Encryption

IRC servers can read everything you send. Heydrun can encrypt a channel or private conversation end to end, so only the people taking part can read it. The server still sees who is talking, when, and in which channel.

Encryption is set up for each conversation separately. Open the conversation, then choose Secure Chat from the More actions menu. Once a conversation is encrypted, a lock button appears at the start of the message field, which opens the same screen. Each encrypted message starts with [encrypted], [encrypted, forward secret] or [weak encryption], so you can hear how it was sent. Messages read aloud start with the same words.

Heydrun supports three kinds of encryption. They are the same as HexDroid's, so they work between Heydrun and HexDroid users.

## +AGE: automatic, for private conversations

+AGE needs no shared key. Each person has an identity, and keys are exchanged automatically once both sides have +AGE turned on. Keys keep changing as you talk, so a key stolen later can't decrypt earlier messages (forward secrecy).

To use it:

1. Open Secure Chat in the conversation and choose Turn on +AGE. The other person does the same.
2. The first time Heydrun sees the other person's identity, it remembers it (trust on first use).
3. To be sure you're talking to the right person, compare safety numbers. Secure Chat shows yours under Your +AGE safety number, with Copy safety number, and theirs under This contact. Compare them by another route, such as a phone call, then choose Mark verified.

If someone's identity changes later, Heydrun doesn't accept it silently. It tells you, and waits for you to decide:

- `/age pending` lists the identities waiting for a decision.
- `/age trust nick` accepts the new identity. Do this only if you know why it changed, for example they reinstalled their app.
- `/age reject nick` refuses it and keeps the old one.

+AGE works only with Heydrun and HexDroid.

## +AGM: a shared key, for channels

+AGM uses one random key that everyone in the conversation shares. Anyone with the key can read and send messages.

1. Open Secure Chat and choose Generate key.
2. Choose Reveal key to share, and give the key to the others privately, not in the channel.
3. Each of them adds the key in their own client. In Heydrun or HexDroid, that's Paste a key from another user, in Secure Chat.

Regen makes a new key. The old key stops working at once, so everyone has to add the new one.

The same can be done with commands: `/agm-key gen`, `/agm-key set`, `/agm-key clear` and `/agm-key info`. See [Commands](commands.md#encryption).

+AGM also works with desktop clients. HexDroid's plugins for HexChat, irssi and WeeChat are in the [aes-client-plugins](https://github.com/CatsAreCool710/Heydrun/tree/main/aes-client-plugins) folder, each with instructions.

## +OK: FiSH, for older clients

+OK is the Blowfish encryption known as FiSH, which many older IRC clients support. It's much weaker than the other two. Use it only when the other side can't use +AGM or +AGE.

For FiSH, you and the other person type the same Passphrase. Use at least 12 characters, since short passphrases are easy to guess.

## Turning encryption off

In Secure Chat, choose Clear to remove the key, or Turn off +AGE. Messages in that conversation are then sent unencrypted.

## How it works

The protocols are documented for anyone who wants to check them or support them in another client:

- [+AGE handshake](age-handshake-spec.md)
- [+AGE wire format](age-wire-format.md)
- [+AGM wire format](agm-wire-format.md)
