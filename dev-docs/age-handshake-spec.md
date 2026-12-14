# `+AGE`: a Signal-style secure messaging layer for IRC

`+AGE` gives Heidrun end-to-end encryption over ordinary IRC, using the Signal
building blocks (X3DH-style handshake, Double Ratchet, sender keys for groups, TOFU
identity) adapted to what IRC actually is: no PKI, no prekey server, a line-oriented
PRIVMSG transport, and both parties usually online at once. It slots into the existing
`E2eScheme` as the `+AGE` scheme. `+AGE` began in HexDroid, which is why its labels start
`hexdroid/+AGE/`; those strings are wire constants and stay as they are.

> **Read this first.** The protocol here is assembled from vetted primitives (Ed25519,
> X25519, HKDF-SHA256, AES-256-GCM); the curve math is never hand-rolled. This document
> specifies how the pieces fit, the wire formats, and the framing. Every verification
> failure **fails closed**: on any doubt, drop and never render, and never put plaintext
> on the wire for an `+AGE`-enabled target.

---

## 0. Threat model

Protects against outsiders (server and bouncer operators, channel lurkers, anyone not in
the conversation) reading or injecting traffic, and against insiders impersonating each
other (every message carries a per-sender signature, so a shared group key does not let
one member forge as another).

Does **not** protect: metadata (the server sees who is in a channel, plus message sizes
and timing); availability (an operator can kick, ban, `+m`, or netsplit with no key); and
**first contact** (identity is trust-on-first-use, so an active attacker present at the
very first key exchange can substitute keys unless fingerprints are compared out of band).
The UI states these limits plainly.

---

## 1. Cryptographic backend

All asymmetric and symmetric operations sit behind one interface, `AgePrimitives`, so the
protocol layer is library-independent and unit-testable. That interface is the trust
boundary; everything above it deals only in `ByteArray`.

The single backend is **BouncyCastle**, used through its low-level lightweight API
(`org.bouncycastle.crypto.*`): `Ed25519Signer` / `Ed25519PrivateKeyParameters` for
signing, and `X25519Agreement` / `X25519PrivateKeyParameters` for **native** X25519 key
agreement. It is deliberately used without registering a JCA provider, so it never
collides with Android's platform-repackaged `com.android.org.bouncycastle`. BC's X25519
rejects all-zero (low-order) shared secrets; that rejection is surfaced as an
`AgeException` so callers keep failing closed.

The symmetric half (SHA-256, HMAC-SHA256, HKDF-SHA256, AES-256-GCM, CSPRNG,
constant-time compare) lives in `JcaAgePrimitives` on top of the platform JCE, shared by
the backend. There is no second backend: the DH key is a real X25519 keypair, not an
Ed25519 keypair reused through a birational map.

Key representation everywhere above the interface:

- private key   = its 32-byte seed
- signing public = 32-byte Ed25519 encoded point (`signingPublicKey(seed)`)
- DH public      = 32-byte X25519 u-coordinate (`dhPublicKey(seed)`)

---

## 2. Identity keys

A long-term identity is **two independent keypairs**, never one shared key:

- **Ed25519** `(IK_sig_pub, IK_sig_sk)`, signing; authenticates who sent a message.
- **X25519** `(IK_dh_pub, IK_dh_sk)`, Diffie-Hellman; lets others seal to you and seeds
  the 1:1 handshake.

Two keys rather than one: reusing a single key for both signing and DH is a known footgun,
and the one-key alternative (an X25519 identity plus XEdDSA signatures) needs XEdDSA, which
the backend does not expose. Two keys are simpler to reason about and BouncyCastle gives
both directly.

Generation happens once, on first run: 32 CSPRNG bytes per seed. The bundle is persisted
and never regenerated unless the user explicitly resets identity, which invalidates every
pin peers hold (warn before doing it).

---

## 3. Key storage

X25519 and Ed25519 seeds are not hardware-backed in the Android Keystore, so identity
private keys live in software while in use, protected at rest the same way SASL passwords
and other secrets already are, through `SecretStore`:

1. `SecretStore` holds one AES-256-GCM key in `AndroidKeyStore` (alias
   `heidrun_secrets_aesgcm_v1`), shared by every secret it stores.
2. `AgeIdentityStore` serializes the identity
   (`u32(1) || field(sigSeed) || field(sigPub) || field(dhSeed) || field(dhPub)`) and
   `SecretStore` encrypts it under that key.
3. The ciphertext is kept in the `heidrun_secrets` preferences under `age:identity`; the
   TOFU pin table goes the same way under `age:pins`. Raw seeds never touch disk.

On load, the public keys are recomputed from the seeds, and the stored copy is repaired if
they differ.

Residual risk to document: while in use the seeds are in process memory. Zeroize buffers
after use where practical, and accept that a rooted device can read them.

---

## 4. IDENT, TOFU pinning, and safety numbers

IRC has no certificate authority, so identity is trust-on-first-use, pinned by key and
verified out of band.

### Self-signed IDENT

A client advertises itself with a signed bundle that binds the DH key to the signing key,
so a third party cannot mix and match keys in transit:

```
preimage = field("hexdroid/+AGE/ident/v1") || field(IK_sig_pub) || field(IK_dh_pub) || u64(created_at)
sig      = Ed25519_sign(IK_sig_sk, preimage)
```

`field` is the length-prefixed TLV form from the wire-format reference, not bare
concatenation.

Wire: `AGE IDENT 1 <b64(IK_sig_pub)> <b64(IK_dh_pub)> <created_at> <b64(sig)>`. The
receiver recomputes the preimage, verifies `sig` against `IK_sig_pub`, and only then pins
`{IK_sig_pub, IK_dh_pub}` for that peer. A malformed or unbinding line is dropped, not
pinned.

### Pinning rules

- Nick is not identity on IRC. Pin by key; treat the nick as a hint.
- First IDENT for a peer pins silently (TOFU).
- A different key later under a known nick, or a pinned key arriving under a different
  nick, is a **loud warning** and is never auto-accepted (this is the nick-takeover / MitM
  signal).

### Safety number

```
fp = SHA-256( field("hexdroid/+AGE/identity/v1") || field(IK_sig_pub) || field(IK_dh_pub) )
```

The full 32-byte `fp`, as lowercase hex, is the peer id. `AgeFingerprint.display` shows its
first 80 bits as 16 Crockford base32 characters in groups of four, such as
`K4XR-T9BS-MN2P-QW7V`. Two users compare that over a trusted channel (in person, by voice)
to upgrade TOFU to verified; the UI shows a verified / unverified badge.

---

## 5. The sealed box (`seal` / `open`)

A sealed box encrypts a payload **to** a recipient's X25519 key. Anyone can seal; only the
holder of `IK_dh_sk` can open. It is anonymous and confidential by the recipient's key
alone, which is why a sealed handshake or invite is safe to carry over an unencrypted
PRIVMSG.

```
seal(rpk, plaintext, aad):
  (epk, esk) = X25519 ephemeral
  shared     = X25519(esk, rpk)
  okm        = HKDF-SHA256(ikm=shared, salt=epk||rpk, info="hexdroid/+AGE/seal/v1", L=44)
  ct         = AES-256-GCM(key=okm[0:32], nonce=okm[32:44], plaintext, aad)
  blob       = epk(32) || ct           ; epk fresh per seal => (key,nonce) unique

open(IK_dh_sk, blob, aad):
  epk    = blob[0:32]
  shared = X25519(IK_dh_sk, epk)
  okm    = HKDF-SHA256(ikm=shared, salt=epk||IK_dh_pub, info="hexdroid/+AGE/seal/v1", L=44)
  plaintext = AES-256-GCM-open(okm[0:32], okm[32:44], blob[32:], aad)   ; throws => reject
```

A bare seal has no forward secrecy: later compromise of `IK_dh_sk` opens past seals. For
FS, carry the payload over the 1:1 ratchet instead. The seal is used for the handshake
messages (which then establish the ratchet) and for group-key invites.

---

## 6. 1:1 sessions: X3DH-lite handshake, then Double Ratchet

Signal fetches a prekey bundle from a server so it can encrypt a first message to an
offline contact. IRC has no such server, but on IRC both parties are usually online, so
`+AGE` runs an interactive two-message handshake instead of an asynchronous one. This is
the deliberate structural difference from Signal; everything after it is standard.

### Who initiates

Both sides advertise IDENT. The **initiator is the lower fingerprint** (lowercase hex);
the other is the responder. Deterministic election means no glare.

### Handshake (3-DH, X3DH-lite)

```
A -> B : HELLO = seal(IK_B_dh, field(body) || field(sig), aad = "hexdroid/+AGE/hello/v1")
         body  = field(IK_A_sig) || field(IK_A_dh) || field(EK_A) || field(IK_B_dh)
         sig   = Ed25519_sign(IK_A_sig_sk, "hexdroid/+AGE/hello-sign/v2" || body)
B -> A : ACK   = seal(IK_A_dh, field(body) || field(sig), aad = "hexdroid/+AGE/ack/v1")
         body  = field(EK_B) || field(IK_A_sig) || field(IK_A_dh) || field(EK_A) || field(IK_B_sig)
         sig   = Ed25519_sign(IK_B_sig_sk, "hexdroid/+AGE/ack-sign/v2" || body)
```

Wire: `AGE HELLO <b64(HELLO)>` and `AGE ACK <b64(ACK)>`. Both signatures cover the whole
transcript, which is why the signing labels are `v2`. A peer still on the older v1
handshake, which signed `IK_A_sig || IK_A_dh || EK_A` and `EK_B` alone, fails with a bad
signature and cannot complete a handshake.

`EK_A`, `EK_B` are fresh X25519 ephemerals. Each side computes the same shared secret from
three DHs:

```
SK = HKDF-SHA256(
       ikm  = DH(IK_A, EK_B) || DH(EK_A, IK_B) || DH(EK_A, EK_B),
       salt = 0^32,
       info = "hexdroid/+AGE/handshake/v1",
       L    = 32)
```

Mutual authentication comes from the identity keys appearing in the DHs and from the
signatures; ephemeral secrecy comes from `EK_A` / `EK_B`. Following X3DH, `DH(IK_A, IK_B)`
is intentionally omitted to preserve deniability (nothing binds the transcript to both
long-term keys alone). `openHello` checks that the HELLO's `IK_B_dh` is the responder's own
key and, when the initiator is already pinned, that `IK_A_sig` matches the pin. `openAck`
verifies the ACK against the responder's **pinned** signing key and checks that the echoed
`IK_A_sig`, `IK_A_dh`, `EK_A` and `IK_B_sig` match. A HELLO racing in with a different
identity cannot hijack the session.

`SK` seeds the Double Ratchet: the responder's DH ratchet public is `EK_B`, so the
initiator can send immediately. The responder can send first too: it runs the opening DH
ratchet against `EK_A` when it has no sending chain yet.

If no ACK arrives, the initiator re-sends the same HELLO (same `EK_A`). A responder that
already answered re-sends the same ACK and keeps its ratchet: a HELLO counts as the same one
when its `EK_A` is the one the responder's session was made from.

### When one side loses its session

Sessions are kept in memory, so a side whose app restarts has none while the other still
has one. Nothing on the wire changes for this; the rules for when a HELLO is sent and taken
do:

- **A live IDENT is answered while a session is up.** A side with a session that receives
  the peer's IDENT live sends its own IDENT back, at most once every 30 seconds per peer, so a
  peer that lost its session learns it is there. Two sides that both have one exchange one
  IDENT each and stop.
- **Either side may send a HELLO when it has no session.** The lower fingerprint still sends
  first when both start fresh. A side with no session that has the peer's live IDENT and has
  had no HELLO by its first retry sends its own HELLO, as the peer may hold a session it lost
  and won't start one.
- **An `AGE PM` that can't be read starts a new handshake.** A live `AGE PM` from a peer we
  have no session with, or one our session doesn't decrypt, means the two sessions no longer
  match: the receiver says so to the user and sends a new HELLO to the key pinned for the
  nick, unless one of its HELLOs is already out. Its session stays until the ACK comes, and
  what is typed meanwhile is held, then flushed through the new session.
- **A new HELLO makes the session again.** A responder that receives a HELLO whose `EK_A` it
  has not answered before, while it has a session, makes a new responder session from it,
  answers with a new ACK and drops any HELLO of its own; it tells the user that messages sent
  just before may not have arrived. A HELLO whose `EK_A` it answered for an earlier session
  is ignored.
- **Glare.** When both sides have a HELLO out at once, the HELLO from the lower fingerprint
  goes ahead: the lower side ignores the peer's HELLO, the higher side answers it and drops
  its own.
- **History is never a handshake.** HELLO and ACK lines played back from history
  (a bouncer's playback or CHATHISTORY) are ignored, as their ephemerals may be long gone; an
  IDENT from history is pinned but does not count as live; an `AGE PM` from history that can't
  be read is skipped without starting anything.
- **A late ACK is not a failure.** An ACK that verifies against the pinned key but echoes an
  `EK_A` other than the HELLO now out is for an earlier HELLO, and is ignored.

Messages the peer sent while this side had no session were encrypted under a session that is
gone, and cannot be read. The user is told a message couldn't be decrypted, and the peer is
told the session was made again.

A peer that does not follow these rules (HexDroid, and Heidrun before 1.9.9) still completes a
fresh handshake with one that does. If such a peer is the responder and keeps its session, it
answers a restarted initiator's new HELLO with its old ACK ephemeral, and the two sessions
don't match: messages each way fail to decrypt, and the side that follows these rules says so
each time, until both turn +AGE off and on again for the conversation.

### Double Ratchet

Standard Signal Double Ratchet: a DH ratchet (a fresh X25519 keypair each time the
sending direction turns over) wrapped around symmetric sending and receiving chains.

- Root KDF: `(rk', ck) = HKDF-SHA256(salt=rk, ikm=DH_out, info="hexdroid/+AGE/ratchet/rk/v1", L=64)`.
- Chain KDF advances a chain key and yields one message key per message.
  The wire-format reference gives the exact chain and message KDFs.
- A message is `AGE PM <b64(header_dh_pub)> <pn> <n> <b64(ct)>`. The header (ratchet public,
  previous-chain length `pn`, message number `n`) is cleartext; the plaintext is sealed
  with AES-256-GCM under the message key, with associated data
  `AD || header_bytes`, where `AD` is the per-conversation constant below.
- Skipped message keys are stored (bounded) so out-of-order and gap delivery still decrypt.

Two properties matter for IRC's lossy, reorder-prone delivery:

- **Per-conversation AD**: `AD = sort(IK_A_fp, IK_B_fp).join("|")` over the lowercase hex
  fingerprints, identical on both sides, binds every message to the pair.
- **Snapshot on failure**: decrypt stages all ratchet mutation on a snapshot and keeps it
  only if the AEAD tag verifies. A forged or corrupt message therefore cannot advance or
  break the ratchet (no permanent session-wedging DoS); it is simply dropped.

Forward secrecy and post-compromise recovery are the standard ratchet guarantees.

---

## 7. Group sessions: sender keys over a shared `K_G`

Channels (and scripted `#game` tables) use a **sender-keys** model: one 256-bit group key
`K_G` shared by the members, plus per-sender Ed25519 signatures so authentication survives
the shared key.

```
out:  inner  = str(id) || u32(epoch) || u32(seq) || str(sender_fp) || field(payload)
      sig    = Ed25519_sign(sender_sig_sk, "hexdroid/+AGE/msg-sign/v1" || inner)
      k_s    = HKDF-SHA256(K_G, salt="", info="hexdroid/+AGE/msg-key/v1" || lower(sender_fp) || be32(epoch), L=32)
      nonce  = sender_fp[0:8] || be32(seq)      ; unique per (sender, seq) => no GCM reuse
      aad    = "hexdroid/+AGE/msg/v1" || id || sender_fp || be32(seq)
      ct     = AES-256-GCM(k_s, nonce, field(inner) || field(sig), aad)
```

`msg-sign/v1` (signature), `msg-key/v1` (key) and `msg/v1` (AAD) are three distinct labels.

Wire: `AGE MSG <id> <sender_fp> <epoch> <seq> <b64(ct)>` for scripted moves, and
`AGE CHAT <id> <sender_fp> <epoch> <seq> <b64(ct)>` for manual chat. Same construction; the
verb only tells the reader whether the payload is a game move or chat text.

Receiver: decrypt with the sender's `k_s`, verify `sig` against the sender's pinned signing
key, enforce a monotonic `seq` per sender (a replay cache plus per-sender counters stop
replay and reorder). Any failure drops and never renders. Deriving `k_s` per sender and per
epoch means the group key is never used directly as an AEAD key. Heidrun keeps `epoch` at
0; a rekey separates key eras by changing `K_G` itself.

A shared key alone gives outsiders no read access; the per-sender signature is what stops
one member forging as another. For scripted card games this doubles as non-repudiable
commit-reveal for free.

---

## 8. Hostless keying for manual channel `+AGE`

A scripted game has a natural host who mints `K_G` and invites named players. Manual
`+AGE` (the padlock a user toggles on a channel) has no host, so it uses a hostless variant
of the same primitives.

**Owner election.** On enable, a client sends `AGE IDENT` to the target and remembers every
other client that announces there. The **owner** is deterministic: the lowest fingerprint
among all `+AGE` members who have announced, including ourselves. The owner, and only the
owner, mints `K_G` and seals an invite (section 10) to each other announced member;
non-owners wait for that invite. Later `+AGE` joiners are re-sealed the existing `K_G` as
they announce.

This election governs **chat channels only**. A scripted game's channel is hosted by
whichever player opens the table, and resolves a simultaneous open by fingerprint instead of
electing up front; see section 10.1 rule 3 for why, and for the authorisation rules that
keep the two regimes apart.

**Self-key on enable.** A channel almost never contains only `+AGE` clients, so the owner
mints `K_G` immediately on enable even with an empty roster, rather than waiting for a
second `+AGE` member. The channel is then usable at once. Non-`+AGE` members, and any
`+AGE` member not yet holding `K_G`, see only `AGE CHAT` ciphertext and ignore it, which is
the intended meaning of turning the padlock on in a mixed channel. If a lower-fingerprint
`+AGE` member later enables, they become owner, mint their own `K_G`, and invite everyone;
each side adopts the new key on the invite (a `key changed` reset onto the new epoch).

**Rekey on membership change.** Adding a member seals the current `K_G` to them. When a
member leaves a keyed chat channel (PART, QUIT or KICK), the owner mints a fresh `K_G'` and
seals it to each remaining member as a new invite; the removed member keeps only the old
key. The epoch stays at 0, and no `AGE REKEY` line is sent. At channel and poker-table
sizes this O(N) re-seal is trivial; the O(log N) tree schemes of MLS are not needed here.

---

## 9. Hold-and-flush: the IRC substitute for asynchronous prekeys

The 1:1 handshake needs the peer's key, which a non-`+AGE` peer never sends. Signal avoids
a first-message stall with server-stored prekeys; IRC cannot, but both clients are online,
so `+AGE` **holds** the outbound text until the ratchet is up:

- **Ratchet comes up** (peer's `AGE IDENT` arrived and HELLO/ACK completed): the held
  messages are flushed through the ratchet, so the peer decrypts them normally with full
  forward secrecy. This is the case that lets a message the user typed before the handshake
  finished still reach a `+AGE` peer, under a key they actually hold.
- **Ratchet not up yet**: the client re-drives the handshake. It re-announces `AGE IDENT`
  and re-sends the same HELLO if one is out, or sends one if it has the peer's live IDENT
  (section 6, "When one side loses its session"). It waits `AGE_PM_GRACE_MS` (3 seconds) before
  the first retry and doubles the wait each time, capped at `AGE_PM_RETRY_CAP_MS`
  (24 seconds), for at most `AGE_PM_MAX_RETRIES` (5) retries. Retries stop early once the
  ratchet is up, `+AGE` is turned off for the peer, or the handshake fails verification.

A 1:1 PM is never self-keyed on timeout, since the peer could not decrypt a key only we
hold. After the last retry the message stays pending. It is still sent the moment a
ratchet comes up later. Held messages are saved encrypted through `SecretStore`, so they
survive an app restart, and are dropped after 7 days.

The message is echoed locally at send time, marked pending, since it is our own text; only
the wire transmission is deferred. The pending mark clears once it goes out over the
ratchet. This never blocks typing a send, and never weakens fail-closed.

---

## 10. Sealed invites

The owner distributes `K_G` by sealing a signed payload to each member's DH key:

```
body    = u32(1) || str(id) || field(K_G) || str(params)
          || u32(count) || { str(nick) || str(fp) } * count
          || field(owner_sig_pub) || u64(issued_at) || u64(expires_at)
sig     = Ed25519_sign(owner_sig_sk, "hexdroid/+AGE/invite-sign/v1" || body)
signed  = field(body) || field(sig)
aad     = "hexdroid/+AGE/invite-aad/v1" || member_nick        ; raw UTF-8, not TLV
blob    = seal(member_dh_pub, signed, aad)
```

`id` is not in the AAD, since the recipient cannot know it before opening, but it is inside
the signed body. Wire, chunked over PRIVMSG (section 11):
`AGE INVITE <chunkId> <i>/<n> <b64(blob_chunk)>`. The recipient reassembles, opens, verifies
the signature against the `owner_sig_pub` the payload names, checks `expires_at`, that its
own fingerprint appears in `members`, and that `K_G` is 32 bytes. It then decides whether to
adopt `K_G` under section 10.1. Because `K_G` is fresh per session, forward secrecy holds
between sessions; for FS within a session, rely on rekey.

### 10.1 Accepting a key: authorisation

Opening an invite only proves it is internally consistent (validly signed by whatever key it
names). It does **not** prove the sender may set this channel's key. Without a separate
authorisation step, any peer holding our public IDENT could self-sign an invite naming
itself owner, seal it to us, and rotate us onto a key it controls. So:

- **Only for a channel we have announced our identity on.** Turning `+AGE` on in a channel, or
  joining or hosting a game there, announces it, and an owner invites those who announced. An
  invite naming any other channel comes from someone who learned our identity elsewhere; it is
  dropped, or its key would be kept and then used when `+AGE` is turned on there later.
- **First key for a channel is trust-on-first-use.** We hold no key, so there is nothing to
  steal; this is the same first-contact exposure as identity pinning.
- **Re-keying a channel we already hold a key for** is refused unless one of the following
  holds. On refusal the current key is kept and the invite is dropped silently.

| # | Rule | Applies to | Rationale |
|---|------|-----------|-----------|
| 1 | Invite is signed by the **current key's minter** | all channels | The host rotating its own key (membership change, epoch bump). |
| 2 | Invite is signed by the channel's **elected owner** (lowest fingerprint among announced members) | **chat channels only** | A lower-fingerprint member legitimately taking over a hostless channel (section 8). |
| 3 | Invite is signed by a **strictly lower fingerprint** than ours, **and** the key we currently hold is one **we minted** | **game channels only** | Simultaneous-open tie-break, below. |

**Why games need rule 3.** A scripted game's table is hosted by whoever opens it, not by the
lowest fingerprint (deciding it by fingerprint means the player who taps Open stands down
whenever they are not the lowest, while the elected owner never taps, so nobody mints and
the table deadlocks). Hosting by action reintroduces one race: two players tapping Open at
the same moment each mint a `K_G` and invite the other. Rule 3 resolves it with no extra
round-trip, since both sides compute the same verdict from data they already hold: the lower
fingerprint's key wins, the loser adopts it and stops hosting.

Rule 3 is deliberately narrow, so it cannot become a key-injection primitive:

- it applies only when the key we hold is one **we minted**: a key we merely adopted is
  never rotated by this path, so an attacker cannot chain rotations;
- it applies only to a **strictly lower** fingerprint than our own, so a higher fingerprint
  can never rotate us, and the relation is a strict total order, so the race cannot cycle;
- the fingerprint must already be **pinned in our roster for that channel**, matched by its
  signing key rather than by nick, so the invite must come from an identity we pinned from
  an `AGE IDENT` on that channel.

The residual, stated plainly: on a game channel a pinned member can mint a `K_G` and invite
us to a table we did not ask for. They learn nothing we do not then send to that table, and
the invite is signed by a pinned identity. Chat channels keep the strict rule 2, where key
injection would actually cost confidentiality; only games loosen.

---

## 11. Wire framing

All `+AGE` traffic is one verb space carried in PRIVMSG, the same lineage as CTCP and DCC;
non-`+AGE` clients ignore it. Binary blobs are base64 (RFC 4648, no wrap). PRIVMSG's line
limit means anything large (invites) is chunked `... <i>/<n> <b64>` and reassembled.

```
AGE IDENT 1 <b64(sigPub)> <b64(dhPub)> <createdAt> <b64(sig)>
AGE HELLO <b64(sealed)>
AGE ACK   <b64(sealed)>
AGE PM    <b64(headerDhPub)> <pn> <n> <b64(ciphertext)>
AGE INVITE <id> <i>/<n> <b64(blobChunk)>
AGE MSG   <id> <senderFp> <epoch> <seq> <b64(ciphertext)>
AGE CHAT  <id> <senderFp> <epoch> <seq> <b64(ciphertext)>
AGE DEAL  <recipientFp> <b64(sealed)>
AGE REKEY <id> <epoch>
AGE FRAG  <id> <i>/<n> <b64(lineChunk)>
```

`AGE DEAL` is a script's private message to one game member, sealed (not signed) to their
DH key with AAD `"hexdroid/script/deal/v1"`. `AGE REKEY` is defined but Heidrun neither
sends nor acts on it (section 8).

Tokens are single-space separated; `createdAt` is decimal seconds; `epoch`, `pn`, `n`, and
`seq` are decimal integers; `<i>/<n>` is a 1-based chunk index over the total. A receiver
rejects any line whose token count or separators do not match exactly. Every HKDF and AAD
carries a versioned domain-separation label (`"hexdroid/+AGE/*/vN"`, or
`"hexdroid/script/deal/v1"` for DEAL), so a future scheme or a new version coexists
cleanly.

`AGE INVITE` chunks the sealed invite blob. `AGE FRAG` is the general form: it wraps a
fragment of *any* over-long `AGE ...` line (the whole line is base64'd, then split into
`<=350`-char chunks, at most 64 fragments). The sender fragments only when the assembled
PRIVMSG would exceed a conservative 480-byte budget; short lines go out verbatim. The
receiver reassembles by `(sender, id)`, decodes back to the original line, and re-dispatches
it through the normal verb handling, so fragmentation is invisible to every rule above and
below. Fragments never nest. See the wire-format reference ("Fragmentation") for the exact
bounds and reset behaviour.

---

## 12. Fail-closed rules

- Every signature, tag, and pin check that fails drops the message and never renders it.
- Never transmit plaintext for an `+AGE`-enabled target. A defense-in-depth backstop in the
  send path refuses any payload that is not `AGE`-prefixed when `+AGE` is on for the target.
- A forged inbound message must not mutate ratchet or channel state (snapshot on failure).
- Constant-time comparison for tags and fingerprints.
- Enforce per-sender monotonic `seq` plus a replay cache; reject duplicates and old
  sequence numbers.
- Rekey on member removal; the removed member keeps only the old `K_G`.
- Surface a low-order / all-zero DH result as an `AgeException`, never a usable key.

---

## 13. Code map

```
crypto/AgeCore        ; AgePrimitives interface + JcaAgePrimitives (symmetric) +
                      ;   BouncyCastleAgePrimitives (Ed25519 + native X25519); AgeCodec (TLV);
                      ;   AgeFingerprint (identity fingerprint, safety number)
crypto/AgeIdentity    ; two-keypair identity; AgeIdentityStore (load/save via SecretStore);
                      ;   AgeStore (TOFU pin map: fingerprint -> pinned bundle, verified flag);
                      ;   AgeIdent (signed IDENT announce/verify)
crypto/AgeProtocol    ; AgeSeal (seal/open), AgeHandshake (X3DH-lite), AgeRatchet
                      ;   (double ratchet), AgeChannel (sender-keys group), AgeInvite, AgeWire
data/SecretStore      ; Keystore AES-GCM envelope for the identity, pins and PM outbox
script/cap/AgeScriptCapabilities ; encryptChat/decryptChat, group membership, AGE DEAL
script/cap/AgeScriptBridge       ; hostless owner election, sealed invites, HELLO/ACK/PM,
                                 ;   hold-and-flush, FRAG
IrcViewModelScripts   ; PM handshake retry timer (AGE_PM_* constants in IrcViewModel)
```

`+AGE` is registered in `E2eScheme`. `AgeChannel` is what the `.hex` `game.*` verbs and
`on GAME:` events sit on; manual channel and PM chat sit on `AgeScriptBridge` +
`AgeRatchet`.

---

## 14. Pitfalls checklist

- [ ] Two keys (sign + DH), never one without XEdDSA.
- [ ] Private seeds Keystore-wrapped at rest; zeroize in-memory buffers post-use.
- [ ] Pin by key, not nick; loud warning on key-change / nick-takeover mismatch.
- [ ] TOFU is not verified: drive users to compare fingerprints out of band; show the badge.
- [ ] Handshake signatures checked against the pinned key; reject identity mismatch.
- [ ] Bare seal has no FS; carry anything needing FS over the ratchet.
- [ ] Ratchet: snapshot on failure so a forged message cannot wedge the session.
- [ ] Per-sender monotonic `seq` plus replay cache; reject dup / old.
- [ ] Constant-time compare for tags and fingerprints; every failure fails closed.
- [ ] Domain-separate every HKDF and AAD with a versioned label.
- [ ] Rekey on member removal; the removed member keeps the old `K_G`.
- [ ] Hold-and-flush never blocks a send and never emits plaintext.
- [ ] Tell users what is not protected: metadata, membership, availability, first contact.
