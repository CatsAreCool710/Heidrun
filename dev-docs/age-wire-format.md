# `+AGE` wire format

Version 1. Ed25519 + X25519 identity, sealed boxes, an encrypted group channel, and a 1:1
double ratchet for IRC.

This document is the authoritative reference for the `+AGE` scheme as Heidrun speaks it.
Any client that wants to interoperate with Heidrun's `+AGE` traffic needs to implement this
exactly. `+AGE` began in HexDroid; its domain-separation labels still start
`hexdroid/+AGE/`, and those strings are wire constants, so they stay as they are. It
is the asymmetric successor to [`+AGM`](agm-wire-format.md): where AGM is a pre-shared
symmetric key, AGE adds per-identity keys, key exchange, per-game forward secrecy, and
(for 1:1) a forward-secret/post-compromise-secure ratchet.
AGE is an addition alongside AGM, registered as a second scheme.

## Goal

End-to-end encryption for IRC game/group traffic and private messages, with:
Per-identity keypairs (no out-of-band key sharing as in AGM v1)
Authentication *between* members (a shared group key alone lets any member forge as any
other, so every message is individually signed)
Per-game forward secrecy (a fresh random group key per game) and, on 1:1, a double
ratchet for forward secrecy and post-compromise security
Trust-on-first-use identity pinning with out-of-band fingerprint verification

This is **not** intended to compete with Signal. It is a pragmatic asymmetric layer for
IRC that needs no PKI and no protocol changes, carried entirely inside PRIVMSG.

## Curve and cipher parameters

**Signing:** Ed25519 (sign/verify)
**Key agreement:** X25519 (Curve25519 Diffie-Hellman)
**Hash / KDF:** SHA-256, HKDF-SHA256 (RFC 5869)
**AEAD:** AES-256-GCM: 32-byte key, 12-byte nonce, 16-byte tag (as in AGM)

An identity is **two** keypairs, never one: an Ed25519 signing key and an X25519 DH key.
Reusing one key for both signing and DH is a known footgun, and the one-key alternative
(X25519 identity + XEdDSA) needs XEdDSA, which most libraries don't expose. Each private
key is its 32-byte seed; each public key is the 32-byte encoded point.

## Canonical encoding (TLV)

Everything that is **signed or sealed** is encoded with a deterministic length-prefixed
form, never JSON. Signature verification must be over a byte-exact canonical form, and
JSON ordering/whitespace/number formatting are not deterministic.

```
field   := u32_be(length) || bytes        # a byte string or UTF-8 string
u32     := 4 bytes, big-endian            # written raw, NOT length-prefixed
u64     := 8 bytes, big-endian            # written raw, NOT length-prefixed
```

Field order is fixed by each message definition below and MUST match between encode and
decode. A reader that runs past the buffer end MUST fail closed.

## Wire format

All `+AGE` traffic is one sub-protocol verb space carried in PRIVMSG, same lineage as
CTCP/DCC; non-`+AGE` clients ignore it. Binary blobs are base64'd (RFC 4648, **no wrap**;
padding optional on receive). Line shapes:

```
AGE IDENT 1 <b64(edPub)> <b64(dhPub)> <createdAt> <b64(sig)>
AGE HELLO <b64(sealed)>
AGE ACK <b64(sealed)>
AGE PM <b64(headerDhPub)> <pn> <n> <b64(ciphertext)>
AGE INVITE <id> <i>/<n> <b64(blobChunk)>
AGE MSG <gameId> <senderFp> <epoch> <seq> <b64(ciphertext)>
AGE CHAT <target> <senderFp> <epoch> <seq> <b64(ciphertext)>
AGE DEAL <recipientFp> <b64(sealed)>
AGE REKEY <gameId> <epoch>
AGE FRAG <id> <i>/<n> <b64(lineChunk)>
```

`AGE HELLO`, `AGE ACK` and `AGE PM` carry the 1:1 handshake and ratchet; see "1:1 handshake
and double ratchet" below. `AGE DEAL` is a script's private message to one game member:

```
sealed := seal(recipientDhPub, utf8(args joined by " "), aad = "hexdroid/script/deal/v1")
```

`<recipientFp>` is the recipient's full fingerprint in hex. It goes to the game channel, and
only the client whose fingerprint matches opens it. A DEAL is sealed but not signed.

`AGE FRAG` is a transport wrapper, not a scheme message: it carries a fragment of any of the
other lines above when that line is too long for a single PRIVMSG. It is reassembled and
unwrapped before any of the verb handling below runs, so from the protocol's point of view it
does not exist. It is specified in full under "Fragmentation" below.

`AGE CHAT` is the manual (typed) sibling of `AGE MSG`: identical framing and identical
sign-then-encrypt-under-K_G construction, but its payload is chat text rather than a
scripted game move, and `<target>` is a channel name or, for a 1:1, the peer's nick. It is
produced by the hostless manual-chat path (see the handshake spec, "Manual channel & PM
chat"). Non-`+AGE` clients and any peer without the channel's `K_G` see only ciphertext.

Tokens are single-space separated. `createdAt` is decimal seconds; `epoch` and `seq` are
decimal integers; `<i>/<n>` is the 1-based chunk index over total. A receiver MUST reject
any line whose token count or separators don't match exactly.

## Fragmentation (`AGE FRAG`)

A single IRC PRIVMSG is bounded to 512 bytes including `PRIVMSG <target> :` and the trailing
CRLF, and servers may add tags or truncate silently. An encrypted group move can exceed that
on its own: a scripted poker table broadcasts its full state, which base64s well past one
line. `AGE INVITE` solves this only for invite blobs (it chunks the sealed blob itself). Every
other verb needs a transport-independent way to survive the line limit, so `+AGE` adds a
generic fragmentation wrapper applied by the sender just before transmission.

The sender takes the complete, already-formed `AGE ...` line, base64s the whole line (RFC 4648,
no wrap), splits the base64 into chunks of at most `CHUNK` (350) characters, and emits:

```
AGE FRAG <id> <i>/<n> <b64(lineChunk)>
```

`<id>` correlates the pieces of one line; `<i>/<n>` is the 1-based index over the total, same
shape as `AGE INVITE`. The whole line is base64'd (rather than split raw) so a server that
trims trailing whitespace or collapses runs of spaces cannot corrupt a chunk boundary.

Fragmentation is decided purely by length. A sender fragments only when
`8 + len(target) + 2 + 2 + len(line)` (the `PRIVMSG ` prefix, the ` :` separator, and CRLF)
exceeds a conservative 480-byte budget; short lines, which is the common case for handshake
frames and small moves, go out verbatim with zero overhead. At most `FRAG_MAX` (64) fragments
are emitted for one line; a line that would need more is dropped at the sender rather than
partially transmitted.

Reassembly is keyed by `(senderNick, id)`:

- A receiver buffers chunks into an `n`-slot array. If a later chunk for a reused `id` arrives
  with a different `n`, the buffer is reset (a reused id must not merge two different lines).
- `i`, `n` MUST satisfy `1 <= i <= n <= FRAG_MAX`; anything else is dropped.
- At most 32 incomplete lines are held; beyond that they're dropped, so a flood of
  never-completing fragments cannot grow memory without bound.
- On the final chunk the base64 is decoded back to the original UTF-8 line, which is then
  re-dispatched through the normal verb handling exactly as if it had arrived unfragmented.
- A reassembled line that does not begin `AGE `, or that is itself an `AGE FRAG`, is rejected:
  fragments never nest and a fragment can never expand into another fragment.

Because `AGE FRAG` is unwrapped before verb handling, none of the crypto rules below (signing,
sealing, per-sender `seq`, epoch checks) are aware of it, and no verb needs a fragmented and an
unfragmented form. It is a pure link-layer accommodation for IRC's line limit.

## Identity, IDENT announcement, and TOFU

IRC has no PKI, so identity is **trust-on-first-use**, pinned **by key**, verified
out-of-band. A client serializes its identity (private, at rest) as:

```
identity := u32(version=1) || field(sigSeed) || field(sigPub) || field(dhSeed) || field(dhPub)
publicBundle := field(sigPub) || field(dhPub)
```

A client announces itself with `AGE IDENT`, carrying its Ed25519 public key, X25519
public key, a creation timestamp, and an Ed25519 signature that binds all three together
(so an active attacker can't swap the DH key under a victim's signing key in transit):

```
sig = Ed25519_sign( sigSeed, field("hexdroid/+AGE/ident/v1") || field(edPub) || field(dhPub) || u64(createdAt) )
```

The receiver recomputes that TLV preimage from the line's `edPub`/`dhPub`/`createdAt`,
verifies `sig` against `edPub`, and only then **pins** `{edPub, dhPub}` for that peer. A
line that is malformed or whose signature doesn't bind is dropped, not pinned.

Pinning rules (these are the MITM / nick-takeover signal):
- Nick is **not** identity on IRC. Pin by key; treat the nick as a hint.
- First IDENT for a peer → pin silently (TOFU).
- A *different* key later under a known nick, or a pinned key under a different nick →
  **loud warning**, never auto-accept.
- Heidrun moves a pin to the new nick when it sees the pinned nick change on the server
  (`NICK`), unless another key is pinned for the new nick. Nothing else moves a pin without
  the user.

## Safety numbers (fingerprints)

The protocol-level peer id is the full 32-byte fingerprint:

```
fp = SHA-256( field("hexdroid/+AGE/identity/v1") || field(sigPub) || field(dhPub) )
```

Note the fingerprint is taken over the **TLV encoding** of the label and the two keys
(each length-prefixed), not a bare concatenation. The 32-byte digest is used as the
peer id in pin maps, member lists, and nonce derivation; its lowercase hex form is the
map key.

For out-of-band verification the **first 80 bits** are base32-encoded with the Crockford
alphabet (no `0/1/I/O`) into 16 characters, grouped in quads:

```
K4XR-T9BS-MN2P-QW7V
```

This is deliberately longer than the 40-bit per-key `+AGM` safety number: an `+AGE`
identity guards everything downstream, so the second-preimage bar is set higher. Users
compare it over a trusted channel to upgrade TOFU → verified; show a verified/unverified
badge.

## Sealed box (`seal`/`open`)

A sealed box encrypts a payload **to** a recipient's X25519 key. Anyone can seal; only
the holder of the DH seed can open. It is anonymous and confidential by the recipient's
key alone — which is why a sealed invite is safe to send over an *unencrypted* PM.

```
seal(rpk, plaintext, aad):
  esk    = random seed ; epk = X25519_pub(esk)
  shared = X25519(esk, rpk)
  okm    = HKDF-SHA256(ikm=shared, salt=epk||rpk, info="hexdroid/+AGE/seal/v1", L=44)
  ct     = AES-256-GCM(key=okm[0:32], nonce=okm[32:44], plaintext, aad)
  blob   = epk(32) || ct                         # ct includes the 16-byte tag
```

`open` recovers `epk = blob[0:32]`, computes `shared = X25519(dhSeed, epk)`, re-derives
`okm` with `salt = epk||dhPub`, and AES-GCM-opens the rest. The nonce is **derived, not
random**: `epk` is fresh per seal, so `(key, nonce)` is unique and GCM is never reused. A
blob shorter than 48 bytes (32 epk + 16 tag) MUST be rejected. A bare seal has **no
forward secrecy** — a later compromise of the recipient's DH seed opens past seals; for
FS, carry the payload over the 1:1 ratchet instead.

## Invites (host invites a player to a game)

The invite is a signed payload, sealed to the invitee:

```
payload := u32(version=1) || str(gameId) || field(groupKey) || str(params)
           || u32(memberCount) || { str(nick) || str(fpHex) } * memberCount
           || field(hostSigPub) || u64(issuedAt) || u64(expiresAt)
sig     := Ed25519_sign(hostSigSeed, "hexdroid/+AGE/invite-sign/v1" || payload)
signed  := field(payload) || field(sig)
aad     := "hexdroid/+AGE/invite-aad/v1" || inviteeNick      # raw UTF-8, NOT TLV
blob    := seal(inviteeDhPub, signed, aad)
```

`gameId` is **not** in the AAD (the opener doesn't know it until after decryption) but it
is inside the signed body, so the host signature already protects it from substitution.
The blob is base64'd and chunked (at most 350 base64 chars per chunk) into `AGE INVITE <id>
…` lines, correlated by `<id>` and reassembled: at most 64 chunks, as for `AGE FRAG`, and at most 32 invites reassembling at once, beyond which they're dropped.

Invitee side: reassemble -> `open` -> verify the signature against the `hostSigPub` the
payload names -> check `expiresAt`, that the invitee's fingerprint appears in `members`, and
that `groupKey` is 32 bytes. That only proves the invite is self-consistent. Whether the key
is then adopted is an authorisation step: the first key for a channel is trust-on-first-use,
and a change of key must come from a sender the handshake spec (section 10.1) allows.
`groupKey` is a fresh random 256-bit key per game, that alone gives forward secrecy
*between* games.

## Channel messages (sign-then-encrypt)

Every `#game` line is signed with the sender's Ed25519, then `inner || sig` is encrypted
under a **per-sender message key `k_s`** derived from the group key `K_G`:

```
inner  := str(gameId) || u32(epoch) || u32(seq) || str(senderFp) || field(move)
sig    := Ed25519_sign(senderSigSeed, "hexdroid/+AGE/msg-sign/v1" || inner)
signed := field(inner) || field(sig)
k_s    := HKDF-SHA256(ikm=K_G, salt="", info="hexdroid/+AGE/msg-key/v1" || lower(senderFp) || u32_be(epoch), L=32)
nonce  := senderFp[0:8] || u32_be(seq)                 # 12 bytes; unique per (sender, seq)
aad    := "hexdroid/+AGE/msg/v1" || gameId || senderFp || u32_be(seq)    # raw concat
ct     := AES-256-GCM(k_s, nonce, signed, aad)
```

Wire: `AGE MSG <gameId> <senderFp> <epoch> <seq> <b64(ct)>`. The nonce is **not**
transmitted, the receiver reconstructs it from `senderFp` and `seq`, both on the wire.
`senderFp[0:8]` is the first 8 bytes (16 hex chars) of the sender's fingerprint. In `k_s`
and the AAD, `senderFp` is its hex text in UTF-8. The `k_s` salt is empty, which HKDF
treats the same as 32 zero bytes.

**Choosing `seq`.** A sender must never repeat a `seq` under the same `k_s`. A client that
loses its state (an app restart, or leaving and rejoining a table) can be sealed the same
`K_G` again, so it does not start from 0: each channel instance starts at the number of
half-seconds since 2026-01-01T00:00:00Z, and counts up from there. That stays above
anything an earlier instance sent unless it averaged two or more messages a second over its
life, and it keeps the receiver's replay guard (step 6 below) accepting the client's new
messages. Receivers need no change, and the value stays below 2^31, the range they compare
it in, until 2060.

**Why a per-sender key, not `K_G` directly.** The nonce carries only the first 8 bytes of
`senderFp`, so cross-sender nonce uniqueness rests on 64 bits. Under one shared key, two
members with a grindable 64-bit fingerprint-prefix collision (~2^64 targeted, ~2^32 by
birthday for two attacker-chosen identities) would reuse a `(key, nonce)` pair and break
GCM. Deriving `k_s` by binding the **full** `senderFp` (plus `epoch`) means distinct
identities always get distinct keys, so a prefix collision is harmless. The inner Ed25519
signature independently prevents impersonation; `k_s` closes the AEAD-layer confidentiality
gap so the group cipher meets its 128-bit target on its own. `senderFp` is lowercased in the
derivation so both sides agree regardless of wire-case. The wire framing is unchanged.

Receiver, in order, failing closed (drop, never render) at any step:
1. `gameId` matches and `epoch` matches the current epoch (else drop as stale/foreign).
2. `senderFp` is a known member → its pinned Ed25519 key.
3. Derive `k_s` from `K_G`, `senderFp`, `epoch`; AES-GCM-open with the reconstructed nonce and AAD.
4. Verify `sig` over `"msg-sign/v1" || inner` against the sender's pinned key.
5. Re-parse `inner` and cross-check `gameId/epoch/seq/senderFp` against the wire header,
   so a tampered cleartext header can't desync from the signed content.
6. Enforce **strictly increasing** `seq` per sender within an epoch (replay/reorder
   guard). The sign tag (`msg-sign/v1`), AAD tag (`msg/v1`), and key-derivation tag
   (`msg-key/v1`) are distinct labels.

## Membership and rekey

Adding a member mid-game re-seals the current `K_G` to the newcomer (a new invite).
**Removing** a member from a keyed chat channel makes the owner mint a fresh `K_G'` and
re-seal it to each *remaining* member as a new invite; the removed member keeps the old
key, so anything they must not read uses `K_G'`. Each side rebuilds the channel on the new
key, so receivers start a fresh per-sender `seq` guard, and senders keep counting above
the `seq` they last used. At poker-table sizes (≤ ~8) this O(N) re-seal is trivial;
MLS-style TreeKEM is unnecessary here.

Heidrun keeps `epoch` at 0: a new key is carried by the invite itself, not by an epoch
bump. `AGE REKEY <gameId> <epoch>` is defined, but Heidrun does not send it and ignores it
on receipt.

## 1:1 handshake and double ratchet (forward secrecy)

Private messages use a two-message X3DH-style handshake to seed a Double Ratchet. Both
handshake messages are sealed and signed:

```
A → B  HELLO = seal(B.dhPub, field(body) || field(sig), aad = "hexdroid/+AGE/hello/v1")
               body = field(A.sigPub) || field(A.dhPub) || field(EK_A_pub) || field(B.dhPub)
               sig  = sign(A.sigSeed, "hexdroid/+AGE/hello-sign/v2" || body)
B → A  ACK   = seal(A.dhPub, field(body) || field(sig), aad = "hexdroid/+AGE/ack/v1")
               body = field(EK_B_pub) || field(A.sigPub) || field(A.dhPub) || field(EK_A_pub) || field(B.sigPub)
               sig  = sign(B.sigSeed, "hexdroid/+AGE/ack-sign/v2" || body)
```

Wire: `AGE HELLO <b64(HELLO)>` and `AGE ACK <b64(ACK)>`. Both signatures cover the whole
transcript. B checks that the HELLO's `B.dhPub` is its own key and, if it already pinned A,
that `A.sigPub` matches the pin. A checks the ACK signature against B's pinned signing key
and that the echoed `A.sigPub`, `A.dhPub`, `EK_A_pub` and `B.sigPub` match. The signing
labels are `v2`; a peer that still signs with the older `hello-sign/v1` and `ack-sign/v1`
(which signed a shorter body) cannot complete a handshake. The initiator is the side with
the lower fingerprint (lowercase hex) when both start fresh; a side that lost its session
sends a HELLO whichever side it is (see the handshake spec, section 6, "When one side loses
its session"). These lines are the same either way.

Shared secret from three DHs (the same three on both sides, in this order):

```
dh1 = X25519(IK_A, EK_B)   dh2 = X25519(EK_A, IK_B)   dh3 = X25519(EK_A, EK_B)
SK  = HKDF-SHA256(ikm = dh1||dh2||dh3, salt = 0^32, info = "hexdroid/+AGE/handshake/v1", L=32)
```

The ratchet then runs the standard Double Ratchet:

```
root KDF :  (rk', ck) = HKDF-SHA256(ikm = DH_out, salt = rk, info="hexdroid/+AGE/ratchet/rk/v1", L=64)
chain KDF:  mk = HMAC-SHA256(ck, 0x01) ;  ck' = HMAC-SHA256(ck, 0x02)
message  :  okm = HKDF-SHA256(mk, salt=0^32, info="hexdroid/+AGE/ratchet/msg/v1", L=44)
            ct  = AES-256-GCM(okm[0:32], okm[32:44], plaintext, ad || header)
header   :  field(dhPub) || u32(pn) || u32(n)             # cleartext, authenticated as AAD
```

Out-of-order messages are handled by storing skipped message keys, capped at
`MAX_SKIP = 1000` to bound a memory-exhaustion DoS. **Decryption is transactional:** a
forged or corrupt message MUST NOT advance the ratchet, derive/verify on a snapshot and
commit the chain advance only after the AEAD tag verifies, otherwise restore prior state
and reject. (Skipping this is a real session-break/remote-DoS bug.)

Each ratchet message goes out as:

```
AGE PM <b64(dhPub)> <pn> <n> <b64(ct)>
ad := utf8( join("|", sort(lower(A.fpHex), lower(B.fpHex))) )
```

`dhPub`, `pn` and `n` are the header fields above. `ad` is the same on both sides and binds
every message to the pair. Either side may send first: the responder runs the opening DH
ratchet against `EK_A` when it has no sending chain yet.

## Failure handling

| Failure mode                                   | Receiver behaviour                              |
| ---------------------------------------------- | ----------------------------------------------- |
| IDENT signature doesn't verify                 | Reject; do not pin                              |
| Known nick presents a new/different key        | Loud warning; do not auto-accept (possible MITM)|
| Seal/open tag mismatch (wrong recipient)       | Reject (fail closed)                            |
| Channel MSG bad tag/AAD                         | Drop, never render                              |
| Channel MSG bad per-sender signature           | Drop, never render                              |
| Wire header ≠ signed inner header              | Drop (tampered header)                          |
| `seq` ≤ last seen for that sender in epoch     | Drop as replay/reorder                          |
| Stale or foreign `epoch`                        | Drop                                            |
| Unknown sender fingerprint (not a member)      | Drop                                            |
| Invite expired / invitee not listed            | Reject                                          |
| Invite changes the key, sender not authorised  | Reject; keep the current key                    |
| Ratchet AEAD open fails                         | Reject **and roll back** ratchet state          |
| Skipped-key store would exceed `MAX_SKIP`      | Reject (bounded to stop memory DoS)             |
| Malformed base64 / truncated TLV               | Reject                                          |

Senders MUST fail closed: if any signing, sealing, or encryption step fails, drop the
message rather than transmitting plaintext. Every verification uses constant-time
comparison.

## Threat model

`+AGE` protects:
- Confidentiality of group/PM content from outsiders (server/bouncer operators, channel
  lurkers, anyone not invited).
- Authentication *between* members: per-sender Ed25519 signatures stop a member forging
  as another under the shared key.
- Integrity (a tampered message is rejected, not silently mangled).
- Forward secrecy *between* games (fresh `K_G` per game) and, on 1:1, forward secrecy and
  post-compromise security from the ratchet.
- Replay/reorder (per-sender monotonic `seq` per epoch; ratchet message numbers).

It does **not** protect: metadata (the server sees who is in `#game`, message sizes and
timing); availability (an op can kick/ban/`+m`/netsplit with no key); and **first
contact** TOFU pins whatever key you first see, so an active attacker present at first
contact can substitute keys unless fingerprints are compared out of band. Say this in the
UI. A bare seal has no forward secrecy (route over the ratchet if that matters).

This spec covers the *protocol*: framing, canonical encoding, KDF/AAD domain separation,
and message flow. The curve primitives come from a vetted library; the protocol itself
still warrants an independent cryptographic review before it is relied on.

## Reference implementation

**Heidrun** (`app/src/main/java/fail/terrible/dev/heidrun/crypto/`)

- **`AgeCore.kt`** primitives (`AgePrimitives`, `JcaAgePrimitives`,
  `BouncyCastleAgePrimitives`), the canonical TLV writer/reader and base64 (`AgeCodec`),
  and the identity fingerprint (`AgeFingerprint`).
- **`AgeIdentity.kt`** identity types (`AgeIdentity`, `AgePublicIdentity`), at-rest storage
  through `SecretStore` (`AgeIdentityStore`), the TOFU pin store (`AgeStore`), and the
  signed IDENT announce/verify (`AgeIdent`).
- **`AgeProtocol.kt`** sealed box (`AgeSeal`), game invites (`AgeInvite`), the channel
  sign-then-encrypt group layer (`AgeChannel`), the 1:1 X3DH-style handshake (`AgeHandshake`)
  and double ratchet (`AgeRatchet`), and the verb framing + chunking (`AgeWire`).
- **`script/cap/AgeScriptBridge.kt`** the `HELLO`/`ACK`/`PM` exchange, invite and `FRAG`
  reassembly, and owner election. **`script/cap/AgeScriptCapabilities.kt`** `AGE DEAL`.

Shared with `+AGM`: `crypto/AesGcm.kt`, `crypto/Crockford32.kt`.
