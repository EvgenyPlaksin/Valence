# Valence — Architecture Specification

| | |
|---|---|
| **Status** | Draft v1.35 |
| **Scope** | System contracts, module boundaries, data design, concurrency model |
| **Out of scope** | Application code, UI design, push-notification vendor integration |
| **Audience** | Maintainers, security reviewers, contributors |

Valence is an open-source, zero-knowledge messaging platform. The client is an offline-first Android application (Kotlin, Jetpack Compose, Dagger Hilt, Room). The server is a stateless-by-design asynchronous relay (Kotlin, Ktor) that routes opaque ciphertext and has no capability to read message content. Session, message, and Sealed Sender cryptography is provided by libsignal. Attachment contents use the platform AES-256-GCM provider specified in section 1.1; Valence does not implement cryptographic primitives.

---

## 0. Principles and Non-Goals

1. **Zero knowledge by construction.** The server is never given key material that could decrypt content. Privacy does not depend on server-side policy or operator honesty.
2. **Do not invent cryptography.** Valence uses the Signal Protocol as implemented by libsignal for PQXDH, the Double Ratchet, and Sealed Sender. Attachment contents use only the platform AES-256-GCM provider specified in section 1.1. No Valence code implements cryptographic primitives, key agreement, ratcheting, or message encryption; hand-rolled cryptography is prohibited. libsignal is reached only through the interfaces of `:core:crypto` on the client and a dedicated `crypto-support` package on the server, which is limited to signature verification and sender-certificate issuance.
3. **Offline-first.** The local database is the single source of truth for the UI. The network is a synchronisation channel, never a rendering dependency.
4. **Strict boundaries.** Dependencies point inward. Features never reference each other's implementations. Infrastructure is replaceable behind interfaces.
5. **Honest threat model.** Section 1.7 states what the server can and cannot observe. Claims are limited to what the design guarantees.

---

## 1. System Design & Security Protocol

### 1.1 Primitive Selection

| Purpose | Mechanism | Provided by |
|---|---|---|
| Session establishment | PQXDH: X25519 key agreement hybridised with a Kyber KEM, authenticated by signed prekeys | libsignal |
| Message encryption | Double Ratchet combined with SPQR v1, with per-message keys, forward secrecy, and post-compromise security | libsignal |
| Identity and prekey signatures | Signatures under the identity key | libsignal |
| Sender anonymity | Sealed Sender: outer layer sealed to the recipient's identity key, sender certificate issued by the server | libsignal |
| Safety numbers | Numeric fingerprint of both identity keys | libsignal |
| Local at-rest | SQLCipher (AES-256) with a Keystore-wrapped passphrase | SQLCipher, Android Keystore |
| Key wrapping on device | Android Keystore AES-256-GCM key (StrongBox when available) | Android Keystore |
| Attachment content encryption | AES-256-GCM with a fresh 256-bit key, 12-byte IV, and 128-bit tag | Platform JCA/Conscrypt provider |
| Padding | Length bucketing to 256 B multiples inside the plaintext | Valence (not cryptography) |

Attachment ciphertext carries a SHA-256 digest in its encrypted `AttachmentRef`. The recipient verifies the digest before decryption and authenticates the complete file before publishing plaintext to a viewer or player. The attachment key and digest travel only inside the libsignal-protected message plaintext; the server stores and relays opaque ciphertext.

For the pinned libsignal 0.109.3, PQXDH combines X25519 with `KYBER_1024` and derives handshake keys with HKDF-SHA-256. Session encryption combines the Double Ratchet with SPQR v1; libsignal derives message keys with HKDF-SHA-256, encrypts message bodies with AES-256-CBC, and authenticates them with HMAC-SHA-256. Sealed Sender v2 uses AES-256-GCM-SIV with a 16-byte authentication tag. This release also rejects Kyber1024 public keys with unreduced coefficients during encapsulation, applying the FIPS 203 §7.2 modulus check because Round-3 Kyber shares ML-KEM public-key encoding. Valence does not select or modify these parameters or validation rules. Re-verify them against the pinned source on every libsignal upgrade.

PQXDH adds a Kyber key encapsulation to the classical X25519 handshake. Recorded traffic therefore stays confidential even if a large quantum computer later breaks X25519, because an attacker would have to break both mechanisms.

RSA is explicitly not used.

### 1.2 Identity and Key Inventory

Each device holds:

| Key | Type | Lifetime | Published to server |
|---|---|---|---|
| Identity key pair (IK) | libsignal identity key pair; signs prekeys | Permanent per install | Public part |
| Signed prekey (SPK) | EC prekey, signed by IK | Rotated every 7 days | Public part and signature |
| Kyber prekey (KPK) | Kyber KEM prekey, signed by IK. One last-resort prekey | Rotated with the SPK | Public part and signature |
| One-time prekeys (OPK) | EC prekeys | Single use, batch of 100, replenished at threshold 25 | Public parts |
| One-time Kyber prekeys | Kyber KEM prekeys, each signed by IK | Single use, batches up to 100, maximum 200 queued | Public parts and signatures |
| Delivery key (DK) | Random 128-bit value | Permanent until rotated | SHA-256 hash only; the key itself is shared with contacts |
| Session state | Ratchet, chain, and message keys, held inside libsignal session records | Per contact | Never |

Ephemeral and ratchet keys are created and rotated inside libsignal. Valence never handles them directly.

The **mailbox ID** is the only server-visible address. It is a random 128-bit value (`mbx_` plus base32), generated client-side, not derived from phone number, e-mail, or username. Contact discovery maps human identifiers to mailbox IDs out of band (QR code, invite link, or an optional hashed-contact directory that is disabled by default). The invite link or QR code also carries the contact's delivery key.

### 1.3 Registration and Login

```
Client                                                     Ktor Server
  | generate IK, SPK, KPK, OPK[100], Kyber OPK[0..100], DK      |
  | sign SPK, KPK, and every Kyber OPK with IK                  |
  |-- POST /v1/auth/challenge ---------------------------------->|
  |<-- 200 { challenge, expiresAt } -----------------------------|
  | sign the registration message with IK -> proof               |
  |-- POST /v1/register ---------------------------------------->|
  |   { challenge, mailboxId, identityKey, signedPreKey,         |
  |     kyberPreKey, oneTimePreKeys, oneTimeKyberPreKeys, ... }  |
  |                                                              | verify challenge MAC and expiry
  |                                                              | verify proof under IK
  |                                                              | verify prekey signatures under IK
  |<-- 201 { accessToken, expiresAt } ----------------------------|
```

The server stores public keys and the delivery key hash only. The access token authorises key management, sender-certificate issuance, and the receive socket. It is never attached to message sends (see 1.6).

**Challenge.** `POST /v1/auth/challenge` needs no credentials and no body. The server returns an opaque challenge of 56 bytes: a 16-byte random nonce, an 8-byte big-endian expiry in Unix milliseconds, and a 32-byte HMAC-SHA256 over `"valence/challenge/v1" || nonce || expiry` under a server challenge key. The challenge is Base64URL encoded and valid for 60 seconds. The server stores nothing about a challenge. It recognises one by recomputing the HMAC and trusts only the expiry inside the MAC-protected bytes. The challenge key is separate from the token signing key. During a key rotation the server accepts the previous key for 60 seconds. Clients treat the challenge as opaque.

**Signed messages.** A client proves possession of its identity key by signing a message with it. A message is a concatenation of fields, each preceded by its length as a 4-byte big-endian integer, so field boundaries are unambiguous. The first field is a purpose tag, so a signature made for one purpose never validates for another. The signature is libsignal's 64-byte identity-key signature.

| Purpose | Fields, in order |
|---|---|
| Registration | `valence/register/v1`, challenge (decoded bytes), mailbox ID (ASCII), identity key (serialised public key), delivery key hash (32 bytes) |
| Login | `valence/login/v1`, challenge (decoded bytes), mailbox ID (ASCII) |

The byte layout is defined once, in `protocol/`, and covered by golden vectors.

**Prekey signatures.** A prekey's `sig` is the identity key's signature over the exact serialised bytes of the corresponding `pub`, as transmitted, including the key type byte. This is the form libsignal signs and verifies for signed prekeys and Kyber prekeys. The server never re-serialises a key before verifying its signature.

**Registration checks.** The server checks in this order, cheapest first:

1. The body is well formed and its version is supported, otherwise `400`. A challenge that is not 56 bytes long counts as a malformed body.
2. The challenge MAC is valid and the challenge has not expired, otherwise `401`.
3. Ids, counts, and key sizes are valid, and every public key parses, otherwise `400`. Structural checks come before signature verification because a malformed key would otherwise surface as an invalid signature, and because they are cheaper.
4. `proof` verifies under the uploaded identity key over the message the server rebuilds from the received fields, otherwise `401`.
5. The signed EC and last-resort Kyber signatures, and every one-time Kyber signature, verify under the same identity key, otherwise `401`.
6. One transaction inserts the mailbox, the identity key, the delivery key hash, and both kinds of one-time prekeys. A mailbox ID that already exists returns `409`.

**Login.** A client that already has an account obtains an access token with the same challenge endpoint and `POST /v1/auth/token`. The server checks in this order:

1. The body is well formed and its version is supported, the challenge is 56 bytes, the mailbox ID has a valid format, and the signature is 64 bytes, otherwise `400`.
2. The challenge MAC is valid and the challenge has not expired, otherwise `401`.
3. The mailbox exists, and the signature verifies under the identity key stored for it over the login message the server rebuilds from the received fields, otherwise `401`.

The identity key always comes from the server's own record, never from the request. An unknown mailbox and an invalid signature return the same `401` without a body. Response time is not equalised between them, because an unknown mailbox skips the signature verification. Mailbox ids are random 128-bit values, so probing for existing ones is impractical. Success returns `200` with the access token body.

**Access tokens.** An access token is a JWT with the claims `sub` (the mailbox ID), `iat`, and `exp`, which follow the JWT convention of Unix seconds. Tokens are valid for one hour and signed with HMAC-SHA256 (`HS256`) under a server key that is separate from the challenge key. Only the server verifies tokens, so a symmetric key suffices. The server refuses to start if the two keys are identical. There are no refresh tokens: a client whose token expired logs in again. A token is presented as `Authorization: Bearer <token>`. The server accepts only `HS256`, so a token that claims `none` or any other algorithm is rejected. It compares the signature in constant time and checks `exp` against its own clock. A missing, invalid, or expired token returns `401` with no body. A login needs an identity-key signature without user interaction, so the Android Keystore key that wraps the identity key must not require user authentication per use.

**Android account lifecycle.** Before registration is sent, the client atomically persists the identity and prekey material, delivery key, mailbox ID, and `PENDING` registration state. If the response is lost, it first attempts signed login with the stored identity; success promotes the account to `REGISTERED`. A `409` followed by an unauthorized login is treated as a mailbox collision or incomplete registration and permits one retry with a fresh mailbox ID and challenge. The old private material remains local until the replacement registration is committed.

The client holds the one-hour JWT in memory only. On expiry or an authenticated `401`, it obtains a fresh challenge and signs a login request without user interaction. Concurrent refresh requests share one `Mutex`-guarded login; each failed request is retried at most once. Anonymous challenge, registration, message-send, and prekey-fetch requests use a separate HTTP client and request executor that reject `Authorization` headers. The authenticated client has cross-origin redirects disabled; neither client logs headers or bodies.

**Prekey maintenance.** The client checks `GET /v1/keys/status`, uploads EC and Kyber one-time prekeys when the corresponding remote count falls below 25, in batches of at most 100 and no more than 200 queued remotely, and keeps monotonic local IDs even when keys are consumed or rejected. A signed EC prekey and the last-resort Kyber prekey rotate together every seven days. The prior private records remain for 30 days. Ambiguous signed-key replacement retries reuse the same pending IDs; a `409` on one-time upload causes status reconciliation and fresh IDs for any remaining shortage. Delivery-key rotation persists a candidate key and hash before `PUT /v1/keys/delivery`, promotes it only on `204`, and is exposed by Settings with explicit confirmation. Until encrypted contact notices are implemented in v1.1, every contact must re-import the new invite after rotation.

**Properties.** A challenge is not single-use within its 60 seconds. Replaying a captured registration returns `409`, because the mailbox already exists. Replaying a captured login signature would require breaking TLS, which would expose tokens directly anyway. If strict single use is wanted later, a small shared cache of used nonces adds it.

### 1.4 Session Establishment (PQXDH)

Alice initiates to Bob.

1. Alice calls `GET /v1/prekeys/{bobMailboxId}`, presenting Bob's delivery key in the `X-Delivery-Key` header and no JWT. The server returns `IK_B`, `SPK_B` with its signature, one signed Kyber prekey, and atomically **consumes** one EC OPK and one Kyber OPK when available. The Kyber field contains the oldest one-time Kyber prekey, or the signed last-resort key when the one-time Kyber queue is empty.
2. Alice hands the bundle to libsignal's session builder. It verifies the signed EC prekey and the selected Kyber prekey under `IK_B`, performs the PQXDH key agreement, and initialises the Double Ratchet. Any verification failure aborts the send.
3. Alice's first message is a libsignal pre-key message. It carries what Bob needs to derive the same secret: Alice's identity key, her base key, the ids of the prekeys used, and the Kyber ciphertext. Like every message it is wrapped in Sealed Sender (1.6), so the server never sees these fields.
4. Bob's libsignal processes the pre-key message and establishes the session. Valence's prekey store deletes any consumed EC and Kyber one-time private keys in the same transaction that persists the message (4.3); the last-resort Kyber key is retained.
5. Identity keys are trusted on first use. A later change to a contact's identity key raises a blocking trust-change event (1.8).

Valence does not restate the key-agreement formulas. The authoritative references are Signal's PQXDH and Double Ratchet specifications and the pinned libsignal source.

### 1.5 Message Encryption (Double Ratchet)

Per message, libsignal advances the session ratchet, derives a message key, and produces the encrypted message from the padded plaintext.

For outbound messages, `SealedSender.seal` performs the session-message encryption as part of sealing. The client calls it once per message and does not separately call `SessionCipher.encrypt`, which would advance the ratchet twice.

- Key derivation and the choice of AEAD or MAC are internal to libsignal. The message authentication covers both parties' identity keys, so Valence defines no associated data of its own.
- The DH ratchet advances whenever a new ratchet public key is received, providing forward secrecy and post-compromise security.
- Skipped message keys, which tolerate out-of-order delivery, are cached inside the session record within libsignal's built-in bounds. Valence keeps no separate table for them.
- Plaintext is a length-padded structure (bucketed to 256 B multiples) containing message type, sender timestamp, body, and attachment metadata. The sender timestamp therefore lives only inside the ciphertext.
- Delivery receipts are control payloads in the same encrypted Double Ratchet and Sealed Sender path. They acknowledge only committed inbound messages, carry up to 100 message IDs, and never acknowledge controls.
- A message key is never reused or persisted outside libsignal's session record.

### 1.6 Blind-Router Contract

The server is restricted to the following operations on message traffic:

| Server may | Server must never |
|---|---|
| Authenticate the receive connection, resolve the `to` mailbox, verify the delivery key on a send, enqueue the opaque `envelope`, deliver, delete on confirm | Parse, decrypt, log, or index `envelope` contents |
| Stamp `serverSeq` and `serverTs` on enqueue | Learn or store the sender of a message |
| Enforce TTL (default 30 days) and per-mailbox quotas | Retain delivered messages after confirm |
| Rate-limit by recipient mailbox and IP address | Hold any private key or session secret |
| Accept anonymous blob uploads, issue 256-bit capabilities, and return opaque ciphertext by capability | Associate a blob capability with a mailbox or message, require account credentials for blob access, or inspect attachment content |
| Issue short-lived sender certificates to authenticated mailboxes | Record which mailbox sent to which |

**Sealed Sender.** Every message is sealed, starting with the first. The envelope has two layers:

- **Inner layer:** a libsignal session message (a pre-key message or an ordinary message) encrypted for the recipient's session.
- **Outer layer:** sealed to the recipient's identity key. It contains the sender certificate and the inner message. Only the recipient can open it, and opening it reveals the sender's mailbox ID and identity key to the recipient and to nobody else.

**Sender certificates.** A mailbox obtains a certificate with `GET /v1/sender-certificate` (JWT-authenticated). The certificate binds the mailbox ID and the identity key, expires after 24 hours, and is signed by a server certificate key chained to a trust root whose public key is pinned in the client. Recipients validate it at the delivery's authenticated `serverTs`, not at local receipt time, so an offline recipient can accept a message that was valid when enqueued within the 30-day inbox TTL. A missing, expired-at-`serverTs`, or invalidly signed certificate is rejected; a changed identity is surfaced only after the certificate signature is verified.

**Certificate format and keys.** A sender certificate is libsignal's `SenderCertificate`. Its sender identifier is the UUID form of the mailbox ID, its device id is the fixed value 1 in v1, its identity key is the key stored for the mailbox, and its expiry is 24 hours after issue in Unix milliseconds. The chain has three levels: a trust root key pair, a server certificate, and the sender certificates. The trust root private key is kept offline and never reaches the server. It signs one server certificate, which carries a key id and the server's certificate signing public key. The server holds only the serialised server certificate and the signing private key, configured as `VALENCE_SERVER_CERTIFICATE` and `VALENCE_CERTIFICATE_KEY`, and it signs every sender certificate with that key. The server refuses to start if the signing key does not match the key inside the server certificate. The client pins the trust root public key. A new server signing key needs only a new server certificate signed offline by the trust root, with no app update. Replacing the trust root requires an app update. `GET /v1/sender-certificate` answers `200` with `{ v, certificate, expiresAt }`, and `401` when the token is missing, invalid, or expired or when its mailbox no longer exists.


**Anonymous sends.** Sending over the authenticated socket would identify the sender through its JWT, so sends never use it. A send is `POST /v1/messages/{to}` with the recipient's delivery key in `X-Delivery-Key`, over a connection carrying no account credential. The server compares the SHA-256 of the presented key with the stored hash in constant time. The recipient generates the delivery key, registers its hash, and gives the key to contacts in the invite link or QR code. On rotation, the client persists the candidate key and hash, then calls JWT-authenticated `PUT /v1/keys/delivery`. Only after the server returns `204` does it promote the new key locally and enqueue a dedicated encrypted control notice for each non-blocked contact. The notice carries the new 16-byte key and a monotonically increasing generation; the server sees only the opaque Sealed Sender envelope. The endpoint accepts protocol versions N and N-1, replaces the hash immediately with no grace window, and returns an empty `204`, including on a retry of the same update. It accepts only the canonical unpadded Base64URL encoding of a 32-byte SHA-256 hash. The raw delivery key is never sent to or stored by the server. A leaked delivery key lets third parties enqueue messages up to the quotas, but never read anything, and rotation invalidates it. Prekey fetches use the same mechanism.

**Capability blob relay.** `POST /v1/blobs` accepts opaque ciphertext without a JWT, delivery key, or mailbox identifier and returns a random 256-bit `blobId`. `GET /v1/blobs/{blobId}` authorizes retrieval by possession of that capability alone. This avoids account-based correlation, but it does not make retrieval unlinkable to the server: the same `blobId` appears on upload and download, and request IP addresses and timing are observable by the server and potentially a passive network observer. Access logs must redact `/v1/blobs/*`; the server does not associate blob IDs with mailbox or message records.

**Encrypted sender profiles and requests.** Non-control plaintext may carry a `senderProfile` with a sanitized display name and the sender's active 16-byte delivery key plus its positive generation. These values remain inside the Double Ratchet ciphertext and Sealed Sender envelope. A recipient who decrypts a first message from an unknown, non-blocked mailbox stages its verified identity, advanced wrapped session, consumed one-time prekeys, and decoded request in SQLCipher, but creates no conversation, visible message, unread count, or delivery receipt. Control messages from unknown senders are rejected and never staged. A profile without a valid return key, or a legacy message without a profile, remains on the invite-import path. Accepting a profiled request requires a consistent return key; accept transfers the staged session and message(s) into the contact timeline and queues receipts atomically. Decline removes request content but retains the pending session; Block removes both request and pending session and suppresses future delivery.

**Contact blocking.** Blocking is a local receive/display policy and a send cutoff. The client silently settles messages from a blocked contact after decryption, preserving the advanced session and consumed one-time prekeys without storing plaintext, changing conversation state, or surfacing identity-change alerts. The relay cannot identify a blocked sender, but blocking deletes queued control notices and rotating the recipient's delivery key makes the blocked contact's old key return `401`. Unblocking does not restore withheld notices; the contact must receive a later invite out of band or a subsequent rotation notice.

Rotation notices are accepted only after Sealed Sender certificate validation and Double Ratchet decryption succeed, and only for a known, non-blocked contact whose identity is not `CHANGED`. The client compares the control generation with `contact.accepted_delivery_key_generation`: newer generations update the key and resume delivery-key-paused outbox rows atomically; an equal generation with the same key is an idempotent no-op, an older generation is stale, and an equal generation with a different key is rejected. No control payload is stored as a chat message or creates a conversation.

### 1.7 Threat Model: What the Server Can Observe

"Never stores unencrypted metadata" is only achievable for **content-bearing** metadata. Valence guarantees the following and documents the residue.

| Data | Server visibility |
|---|---|
| Message body, attachments, filenames, MIME types | None |
| Sender profile, request preview, accept/decline/block action | None; all are encrypted or local-only |
| Sender timestamp, read/typing state, per-message delivery receipt | None (inside ciphertext; receipts and delivery-key rotation controls are encrypted plaintext payloads) |
| Sender identity | None, from the first message onward (Sealed Sender) |
| Who requested a prekey bundle | Not tied to an identity (delivery-key authorised); IP address visible at request time |
| Blob ciphertext and `blobId` | Opaque ciphertext and a capability are visible; the same ID links upload and retrieval, with IP address and timing available for correlation |
| Recipient mailbox ID | Visible, required for routing; pseudonymous and random |
| Sender-certificate requests | Visible as authenticated requests by a mailbox; reveal that it is active, not whom it contacts |
| Approximate message size | Visible; mitigated by padding buckets. Blob ciphertext size is visible to the relay |
| Server arrival time and IP address | Visible; IP is not persisted, arrival time is retained only until confirm |
| Public key bundles and delivery key hash | Visible by design |

Out of scope for v1: traffic-analysis resistance against a global passive adversary (including timing correlation between an anonymous send and the matching delivery), and protection against a compromised client OS. Contributors must not claim otherwise in documentation.

Delivery receipts disclose no per-message delivery state to the relay because their message IDs and receipt content remain inside Sealed Sender and the Double Ratchet. The relay can observe ordinary routing metadata such as recipient mailbox, arrival time, and approximate envelope size, but cannot identify which message was delivered or which peer generated the receipt. Receipts are not generated or sent for blocked contacts, so blocking does not leak their presence or delivery activity to that peer.

### 1.8 Key Verification

Users verify a contact by comparing a **safety number** produced by libsignal's numeric fingerprint generator, rendered as 60 digits or a QR code. The generator defines the canonical ordering of the two identities and the hash iteration, so both sides compute the same value. Valence uses 5,200 iterations, which libsignal documents as providing more than 112 bits of security; this value must remain constant across clients. A changed identity key raises a blocking trust-change event in the conversation layer rather than silently re-keying. The server never computes or sees safety numbers. Each device derives them from the two identity keys, and the comparison between the users is what detects a server that hands out a different identity key.

An out-of-band invite is `valence://invite/v1?m=<mailboxId>&d=<unpadded16BBase64UrlDeliveryKey>[&g=<positiveGeneration>][&n=<urlEncodedDisplayName>]`. The mailbox ID is canonical, the decoded delivery key is exactly 16 bytes, and the optional generation is a canonical positive integer. Its absence is accepted for older invites and initializes the accepted generation to zero. The optional display name is stripped of control characters and limited to 64 code points. An imported invite creates a `PENDING_TOFU` contact without fetching a bundle or creating a conversation. On first session setup, libsignal validates the bundle signatures before the identity key is stored as `TOFU`; an invalid signature never changes trust state. A later verified identity-key mismatch stores the candidate separately as `pending_identity_key`, transitions to `CHANGED`, and emits a typed blocking event. Session setup is blocked until explicit confirmation. The user can compute a safety number against the pending identity before deciding; plain acceptance promotes it to `TOFU`, while explicit safety-number verification promotes it to `VERIFIED`. The safety-number hash is SHA-256 of libsignal's scannable fingerprint bytes and is retained only for `VERIFIED` contacts. Trust states are `0 = PENDING_TOFU`, `1 = TOFU`, `2 = VERIFIED`, and `3 = CHANGED`.

The in-app scanner accepts only the text encoding `VALENCE-SN:v1:<unpaddedBase64(scannableFingerprintBytes)>`. It parses the prefix and Base64 locally, but never compares raw QR bytes itself. It calls libsignal `ScannableFingerprint.compareTo(byte[])`, which performs version validation and constant-time comparison in the asymmetric local/remote byte order. `Mismatch` and `InvalidFormat` perform no database writes. Only `Match` is committed under the shared per-contact lock, with an expected identity-key guard. `TOFU` and `VERIFIED` contacts update only the expected identity row; `CHANGED` contacts additionally promote the pending identity, delete the stale session, store `VERIFIED`, and resume identity-paused outbox rows in the same transaction.

---

## 2. Repository and Android Multi-Module Architecture

### 2.1 Directory Structure

```
valence/
├── AGENTS.md
├── docs/
│   └── ARCHITECTURE.md
├── protocol/                             Standalone Gradle build: shared wire contracts
├── android/                              Android Gradle build
│   ├── app/                              Composition root, root navigation, adaptive icon
│   ├── build-logic/                      Convention plugins (Gradle)
│   │   └── convention/
│   ├── core/
│   │   ├── model/                        Pure Kotlin domain types and repository interfaces
│   │   ├── common/                       Result types, dispatchers, clock, id generators
│   │   ├── crypto/                       Key management, session cipher, Sealed Sender (libsignal lives only here)
│   │   ├── database/                     Room, DAOs, SQLCipher, migrations
│   │   ├── network/                      OkHttp HTTP/WebSocket transport, mapping from protocol DTOs
│   │   ├── data/                         Repository implementations
│   │   └── ui-theme/                     Material 3 theme, design tokens, shared composables
│   └── features/
│       ├── auth/
│       │   ├── api/                      Public contract: navigation entry, AuthState, AuthSessionObserver
│       │   └── impl/                     Screens, ViewModels, use cases, Hilt module
│       ├── chat-list/
│       │   ├── api/
│       │   └── impl/
│       ├── contacts/
│       │   ├── api/
│       │   └── impl/
│       ├── settings/
│           ├── api/
│           └── impl/
│       └── conversation/
│           ├── api/
│           └── impl/
└── server/                               Standalone Gradle build: Ktor backend
```

**Builds and the protocol module.** The repository is a monorepo of three independent Gradle builds: `protocol/`, `android/`, and `server/`. Each has its own wrapper and is built from its own directory. `android/` and `server/` both include `protocol/` with `includeBuild("../protocol")`, so a change there is visible to both sides immediately and exists exactly once.

`protocol/` is a pure Kotlin/JVM library using `kotlinx.serialization`. It contains:

- one class per wire frame and per HTTP request or response body (no shared generic DTOs)
- protocol version constants
- golden JSON fixtures, published as test fixtures and used by contract tests on both sides

It contains no cryptography, no Android code, and no Ktor code. Wire DTOs are defined only here. `:core:network` maps them to domain types at its boundary.

### 2.2 Core Module Responsibilities

| Module | Responsibility | Exposes | Hides |
|---|---|---|---|
| `:core:model` | Domain entities (`Message`, `Contact`, `Conversation`, `MessageStatus`), value classes (`MailboxId`, `MessageId`), preferences and repository interfaces | Immutable data types, repository interfaces | Nothing; has zero Android dependencies |
| `:core:common` | `DispatcherProvider`, `Clock`, `IdGenerator`, `AppResult<T>`, error taxonomy | Interfaces | Implementations |
| `:core:crypto` | Key generation, Keystore wrapping, session establishment, message encryption, Sealed Sender, attachment encryption, safety numbers | `KeyStore`, `SessionCipher`, `SealedSender`, `AttachmentCipher`, `PreKeyProvider`, `SafetyNumberGenerator`, and the `SignalStateStore` port | libsignal and all of its types, raw key bytes, ratchet internals |
| `:core:database` | Room schema, DAOs, SQLCipher integration, migrations, type converters, singleton user preferences | `ValenceDatabase`, local-store facades, storage DTOs | Room entities and `@Dao` interfaces are `internal` and mapped at the boundary |
| `:core:network` | HTTP client, WebSocket transport, reconnection, authenticated and anonymous request executors, mapping between `protocol` DTOs and domain types | HTTP API interfaces used by `:core:data` | OkHttp client types, retry policy, TLS pinning, `protocol` DTOs |
| `:core:data` | Repository implementations binding crypto, database, and network; the adapter implementing `SignalStateStore` over the DAOs | `MessageRepository`, `ContactRepository`, `SessionRepository`, `PreferencesRepository`, `OwnInviteRepository` | Orchestration, inbound pipeline, outbox |
| `:core:ui-theme` | Theme, typography, spacing tokens, reusable stateless composables | `ValenceTheme`, shared components | Nothing business-related |

Repository interfaces are declared in `:core:model`'s contract package (`core.model.repository`) so that features and `:core:data` depend on the same abstraction without depending on each other.

libsignal types never cross the `:core:crypto` boundary. Inputs and outputs are `:core:model` types and byte arrays. libsignal needs persistent stores for identity, prekeys, and sessions. `:core:crypto` declares them as the `SignalStateStore` port, and `:core:data` implements the port over the DAOs, so `:core:crypto` never depends on `:core:database`.

### 2.3 Dependency Rules

```
app ──────────► features:*:impl ──► features:*:api
 │                    │                    │
 │                    ▼                    ▼
 └──────────────► core:data ───► core:crypto / database / network ──► protocol
                      │
                      ▼
               core:model ◄── core:common
```

Enforced rules:

Every module has a defined set of modules it may depend on, and any other dependency fails the build. A module without a rule also fails, so a new module must be added to the rules deliberately.

| Module | May depend on |
|---|---|
| `:app` | Any module (composition root) |
| `:features:X:impl` | `:features:*:api`, `:core:model`, `:core:common`, `:core:ui-theme` |
| `:features:X:api` | `:core:model`, `:core:common` |
| `:core:data` | `:core:model`, `:core:common`, `:core:crypto`, `:core:database`, `:core:network` |
| `:core:crypto`, `:core:database`, `:core:network` | `:core:model`, `:core:common` |
| `:core:common` | `:core:model` |
| `:core:model`, `:core:ui-theme` | No other module |

Additional rules:

1. Only `:app` may depend on a `features:*:impl` module. Features reach each other only through `api` modules.
2. Features consume repository interfaces from `:core:model` only. They never depend on `:core:data`, `:core:database`, `:core:network`, `:core:crypto`, or `protocol`.
3. `:core:model`, `:core:common`, and `features:*:api` modules use no libraries other than Kotlin and kotlinx.
4. `:app` is the only module that sees every `impl`. It wires them through Hilt.
5. `:api` modules contain only interfaces, navigation route definitions, and immutable value types. This rule is enforced by review.
6. libsignal is a dependency of `:core:crypto` only. On the client, only `:core:network` depends on `protocol`.
7. Classes in `..domain..` packages of `impl` modules import only the Kotlin standard library, kotlinx.coroutines, `:core:model` and `:core:common` types, `features:*:api` types, types of their own `domain` package tree, and `javax.inject.Inject`.

The table and rules 1 to 4 and 6 are verified at module level by the Gradle task `checkModuleGraph`, which reads the dependency model of the build and therefore also sees dependencies added by convention plugins. Rule 7 and the other source-level rules in section 5 are verified by Konsist tests. Both run in CI.

### 2.4 Feature Decoupling

Features communicate through three mechanisms only.

**a) Navigation contracts and state observers.** Each feature's `api` module exports a destination and a navigator interface, and any state other features need to observe. `AuthState` and `AuthSessionObserver` both live in `auth:api`. Other features' `impl` modules depend on that `api` module, never on its `impl`.

```kotlin
interface ConversationNavigator {
    fun routeFor(conversationId: ConversationId): NavRoute
}

interface AuthSessionObserver {
    val state: StateFlow<AuthState>
}
```

**b) Shared domain interfaces** in `:core:model` (repositories). A feature receives them through constructor injection and never knows the concrete class.

**c) Event bus via Flow.** Cross-feature notifications that are not state (for example, "identity key changed") are published on a typed `SharedFlow` owned by `:core:data` and exposed through a domain interface.

`:app` owns the root Compose `NavHost`, observes `AuthSessionObserver`, and selects onboarding or chat list as the authenticated root. It adapts feature API navigation contracts to routes for conversations, contact import, and Settings, and owns back-stack behavior and container transitions. Feature implementations do not navigate directly to other implementations.

Hilt binding strategy:

```kotlin
@Module
@InstallIn(SingletonComponent::class)
interface ConversationFeatureModule {
    @Binds fun bindNavigator(impl: ConversationNavigatorImpl): ConversationNavigator
}
```

`chat-list` navigates to a conversation by injecting `ConversationNavigator`, which it sees through `conversation:api`. Removing or replacing the `conversation:impl` module requires no change in `chat-list`.

### 2.5 Presentation Layer Within a Feature

Each `impl` module follows the same internal layering: `ui` (Compose screens, stateless), `presentation` (ViewModel with a single immutable `UiState` and a sealed `UiEvent`/`UiAction` pair), `domain` (use cases, one public `operator fun invoke` each). Unidirectional data flow is mandatory.

The `domain` package is pure Kotlin apart from `@Inject` on use-case constructors (rule 7). It never imports Android, Room, Ktor, or Hilt types.

### 2.6 Server Structure

The server is one Gradle module organised in four layers. Each layer is a package under `com.lnight.valence.server`.

| Package | Contents | May import |
|---|---|---|
| `routes` | Ktor routing and WebSocket handlers. They map `protocol` DTOs to domain types and call the domain. No business rules. | Ktor, `protocol`, `domain` |
| `domain` | Business rules and the ports they need: mailbox lookup, delivery key verification, TTL, sequencing, rate limits. Framework-free. | Kotlin, kotlinx.coroutines, `java.time`, `java.nio.ByteBuffer`, `java.security.MessageDigest`, `java.util.concurrent.ConcurrentHashMap`, `protocol`'s `SignedMessages`, its own package |
| `store` | Persistence adapters that implement domain ports | `domain`, database libraries |
| `crypto` | The only package that may use libsignal, for signature verification and sender certificates. It also implements challenge MACs and access token signing. | `domain`, libsignal, pure helpers of `protocol` |

`Application.kt` is the composition root and wires the layers together. `routes` never imports `store`, and `store` never imports Ktor or `routes`. The `domain` package never imports `protocol` DTOs, which mirrors the client rule that only the network layer sees them. The one exception is `SignedMessages`, a pure function that defines the signed byte layouts, so that layout exists once and is covered by golden vectors.

A Gradle task verifies that the server's production dependencies stay within an allowlist: Kotlin, kotlinx, Ktor, Logback, `protocol`, and libsignal. Adding any further library is therefore a deliberate edit to the allowlist. Konsist tests verify the package rules above.

Every libsignal capability sits behind a domain port and a single adapter in the `crypto` layer. `PublicKeyVerifier` is the first example. A libsignal API change therefore touches one package, and the adapters are tested against key pairs generated by the real library.

The blind-router rule of 1.6 and the observability rule of section 5 are backed by a tripwire test: no log statement may mention envelopes, mailbox ids, delivery keys, identity keys, tokens, or proofs. The test is a text heuristic that catches single-line log statements, so code review remains necessary.

---

## 3. Data Models & State Contracts

### 3.1 Wire Contract (`protocol/`, JSON, `kotlinx.serialization`)

Valence uses two transports. The authenticated WebSocket is used only to **receive**. Anonymous HTTPS is used to **send** and to fetch prekey bundles, so that no account credential accompanies them (see 1.6). All bodies use `v` to govern breaking changes. Binary fields are Base64URL without padding. Unknown fields are ignored.

**Client → Server (anonymous HTTPS): send**

`POST /v1/messages/{to}` with header `X-Delivery-Key: <base64url delivery key>`

```json
{
  "v": 2,
  "envelope": "u8F2...3sA",
  "ttlSeconds": 2592000
}
```

Response `201`:

```json
{
  "v": 2,
  "serverTs": 1760000000123
}
```

An unknown mailbox and an invalid delivery key both return `401`, so mailbox existence cannot be probed. Oversized bodies return `413` and rate limiting returns `429` with `Retry-After`.

**Send rules.** The server checks in this order:

1. The body is read with a hard limit of 96 KiB (98,304 bytes), which leaves room for the Base64URL expansion of a 64 KiB envelope. A larger body returns `413` before any parsing, whether or not its length was declared.
2. Malformed JSON, an unsupported version, or an envelope that is not valid Base64URL returns `400`.
3. A missing or malformed delivery key, a wrong delivery key, and an unknown mailbox return the same `401` without a body.
4. An empty envelope or a `ttlSeconds` below 1 returns `400`, and an envelope over 64 KiB (65,536 bytes) returns `413`.
5. A mailbox that already holds 1,000 unexpired messages returns `429` with `Retry-After: 300`. Expired messages do not count toward the limit. A sender treats this like any other retryable failure.
6. Otherwise the server stamps `serverTs`, assigns the next `serverSeq`, stores the envelope as received, and answers `201`.


**Server → Client (WebSocket): `message.deliver`**

```json
{
  "type": "message.deliver",
  "v": 2,
  "serverSeq": 884213,
  "serverTs": 1760000000123,
  "envelope": "u8F2...3sA"
}
```

**Client → Server (WebSocket): `delivery.confirm`** (client has durably stored; server may delete)

```json
{
  "type": "delivery.confirm",
  "v": 2,
  "upToServerSeq": 884213
}
```

**Client → Server (WebSocket): `sync.resume`**

```json
{
  "type": "sync.resume",
  "v": 2,
  "afterServerSeq": 884200
}
```

**Server → Client (WebSocket): `sync.caught_up`**

```json
{
  "type": "sync.caught_up",
  "v": 2
}
```

The server emits this marker once when the initial ordered replay after `sync.resume` first drains empty. It is a replay barrier, not a delivery frame, and does not repeat for later polling wake-ups or live deliveries. Clients supporting protocol versions 1 and 2 accept it; it does not change `ProtocolVersion.CURRENT`.

**Server → Client (WebSocket): `error`**

```json
{
  "type": "error",
  "v": 2,
  "code": "RATE_LIMITED",
  "retryAfterMs": 2000
}
```

**Socket rules.** The WebSocket endpoint is `/v1/socket`. The client presents its access token as `Authorization: Bearer <token>` on the upgrade request, and a missing, invalid, or expired token returns `401` without an upgrade. The server sends nothing until the client has sent `sync.resume`. Each of these is answered with an `error` frame with code `INVALID_FRAME`, and the connection stays open: a second `sync.resume`, text that is not valid JSON, a frame with an unknown `type` or an unsupported version, a binary frame, and a `delivery.confirm` before `sync.resume`. A client frame larger than 4 KiB closes the connection with code 1009. When a newer connection for the same mailbox opens, the server closes the older one with code 4000. The server pings every 20 seconds and closes a connection that has not answered for 40 seconds. Messages whose TTL has passed are never delivered.

**Prekey bundle** (`GET /v1/prekeys/{mailboxId}`, header `X-Delivery-Key`)

```json
{
  "v": 2,
  "identityKey": "Zp0t...Lk",
  "signedPreKey": { "id": 12, "pub": "b7Xc...9d", "sig": "Qm4v...8w" },
  "kyberPreKey": { "id": 3, "pub": "k9Lp...2f", "sig": "Tn7a...5c" },
  "oneTimePreKey": { "id": 48, "pub": "mC9e...Qw" }
}
```

`oneTimePreKey` is absent when the mailbox's EC one-time prekeys are exhausted. `kyberPreKey` is the oldest signed one-time Kyber prekey when one is available; otherwise it is the signed last-resort Kyber prekey. The field remains singular because PQXDH uses one KEM prekey per bundle.

**Bundle fetch rules.** The request carries the recipient's delivery key in `X-Delivery-Key` (Base64URL) and no token. The server hashes the presented key with SHA-256 and compares the result in constant time with the stored hash. A missing or malformed header, a wrong delivery key, an unknown mailbox, and a malformed mailbox ID all return the same `401` without a body, and the server does the same hashing work whether or not the mailbox exists. Only after the check passes does one transaction read the mailbox, consume the oldest stored EC one-time prekey and then the oldest stored Kyber one-time prekey, and return the bundle. If no Kyber one-time prekey remains, the bundle uses the signed last-resort Kyber prekey. A failed check never consumes either kind of one-time prekey. Signed EC and last-resort Kyber prekeys are never consumed by bundle fetches.

**Delivery-key rotation.** `PUT /v1/keys/delivery` requires a valid access token and a body containing `v` and `deliveryKeyHash`; it accepts `v = 2` and `v = 1`, returns an empty `204` on success, and returns `401` for an unknown mailbox or invalid token. Malformed JSON, an unsupported version, a padded/noncanonical hash, or a hash that does not decode to exactly 32 bytes returns an empty `400`. Repeating the same hash is idempotent. The stored hash is replaced immediately; there is no grace window. The hash update, send append, and bundle drain serialize on the mailbox row. Send append and bundle drain recheck the expected hash under that lock before rate limiting or changing inbox/prekey state. An operation that obtains the lock before rotation may finish before the update; an operation that obtains it after the update with the old hash returns an empty `401` and does not append, consume prekeys, or charge the recipient mailbox rate-limit bucket.

**Sender certificate** (`GET /v1/sender-certificate`, JWT-authenticated)

```json
{
  "v": 2,
  "certificate": "c3Vw...Zg",
  "expiresAt": 1760086400000
}
```

**Auth challenge** (`POST /v1/auth/challenge`, no body, no credentials)

```json
{
  "v": 2,
  "challenge": "o_GcDVLnuEFk0PeqPBnihQAAAZnILapg3AvbRDgfBh0n2qmKIY6mkg43XfkU50P4TNzR_MK7vDU",
  "expiresAt": 1760000060000
}
```

**Registration** (`POST /v1/register`, no credentials)

```json
{
  "v": 2,
  "challenge": "o_Gc...vDU",
  "mailboxId": "mbx_g4r2k7x5qmwv6bnzdcs3n4pe5a",
  "identityKey": "BUBB...Xl8",
  "signedPreKey": { "id": 1, "pub": "b7Xc...9d", "sig": "Qm4v...8w" },
  "kyberPreKey": { "id": 1, "pub": "k9Lp...2f", "sig": "Tn7a...5c" },
  "oneTimePreKeys": [ { "id": 1, "pub": "mC9e...Qw" }, { "id": 2, "pub": "Hq4s...Zt" } ],
  "oneTimeKyberPreKeys": [ { "id": 101, "pub": "p8Qw...sA", "sig": "Vb7c...hJ" } ],
  "deliveryKeyHash": "okzXGtAP2XnoXQ2TBid7-UcFdh-qf7-T807d9PDTPQs",
  "proof": "Rk2p...Jw"
}
```

`oneTimeKyberPreKeys` is optional and defaults to an empty list for existing clients. Each entry is signed by the identity key over its exact serialized `pub` bytes.

Response `201`, and the same body is the response of the login endpoint:

```json
{
  "v": 2,
  "accessToken": "eyJh...ifQ.c2ln...bm90",
  "expiresAt": 1760003601000
}
```

**Login** (`POST /v1/auth/token`, no credentials)

```json
{
  "v": 2,
  "mailboxId": "mbx_g4r2k7x5qmwv6bnzdcs3n4pe5a",
  "challenge": "o_Gc...vDU",
  "signature": "Vb8d...Ke"
}
```

**Key status** (`GET /v1/keys/status`, JWT-authenticated)

```json
{
  "v": 2,
  "oneTimeRemaining": 17,
  "oneTimeKyberRemaining": 4
}
```

**Replace signed prekeys** (`PUT /v1/keys/signed`, JWT-authenticated, response `204`)

```json
{
  "v": 2,
  "signedPreKey": { "id": 2, "pub": "b7Xc...9d", "sig": "Qm4v...8w" },
  "kyberPreKey": { "id": 2, "pub": "k9Lp...2f", "sig": "Tn7a...5c" }
}
```

**Upload one-time prekeys** (`POST /v1/keys/one-time`, JWT-authenticated, response is the key status body)

```json
{
  "v": 2,
  "oneTimePreKeys": [ { "id": 101, "pub": "mC9e...Qw" }, { "id": 102, "pub": "Hq4s...Zt" } ]
}
```

**Upload one-time Kyber prekeys** (`POST /v1/keys/kyber-one-time`, JWT-authenticated, response is the key status body)

```json
{
  "v": 2,
  "oneTimeKyberPreKeys": [
    { "id": 101, "pub": "p8Qw...sA", "sig": "Vb7c...hJ" },
    { "id": 102, "pub": "t3Yx...qB", "sig": "Zc8d...jK" }
  ]
}
```

The endpoints that manage a mailbox's own keys live under `/v1/keys/`. `GET /v1/prekeys/{mailboxId}` fetches another mailbox's bundle with a delivery key and keeps its own prefix.

**Field semantics.**

- `v` is the integer protocol version of a body. The current version is 2. The server accepts N and N-1.
- `serverTs` and `expiresAt` are Unix epoch milliseconds in UTC. `serverTs` is the server's clock at the moment it accepts a message, never the sender's clock.
- `envelope` is the Base64URL encoding of the sealed envelope (1.6). The server treats it as opaque bytes.
- `ttlSeconds` is optional and states how long the server may keep an uncollected message. If it is absent, the server applies its default of 30 days. The server clamps larger values to 30 days and rejects values below 1 with `400`.
- `serverSeq` is a 64-bit integer assigned by the server when it enqueues a message. It is strictly increasing per mailbox, starts at 1, and is never reused. Gaps are possible, for example after the TTL deleted messages.
- `upToServerSeq` in `delivery.confirm` is inclusive and cumulative. The client states that it has durably stored every message with `serverSeq` less than or equal to N, and the server may delete all of them. Repeating a confirmation, or sending a lower value than before, has no effect.
- `afterServerSeq` in `sync.resume` is exclusive. The client sends the highest `serverSeq` it has confirmed, or 0 on the first connection, and the server replays every stored message with a greater `serverSeq` in ascending order.
- `code` in `error` is machine-readable. v1 defines `RATE_LIMITED` and `INVALID_FRAME`. A client treats any code it does not know as unknown. `retryAfterMs` is the wait before retrying, in milliseconds. The HTTP equivalent is the `Retry-After` header, which counts in seconds.

**Keys and prekey ids.**

- `identityKey` and every `pub` are public keys. `sig` is the identity key's signature over the exact serialized `pub` bytes, including the key type byte. Signed EC and all Kyber prekeys, including one-time Kyber prekeys, carry a signature. EC one-time prekeys carry no signature.
- A prekey `id` is assigned by the client that owns the key, at the moment it generates the key. Ids come from a counter that is persisted per key kind and never reused. An id is a positive 32-bit integer (1 to 2,147,483,647).
- EC signed-prekey and EC one-time-prekey IDs use separate namespaces. All Kyber IDs share one namespace, including the signed last-resort key and one-time Kyber keys; those IDs must not collide. An ID may be reused across the EC and Kyber namespaces.
- The server treats an id as an opaque label. It stores the id with the key and returns it unchanged. An upload that repeats an id of the same kind in the same mailbox is rejected.
- `challenge` is an opaque Base64URL string. `deliveryKeyHash` is the Base64URL SHA-256 of the delivery key. A mailbox ID is `mbx_` followed by 26 lowercase base32 characters (`a` to `z` and `2` to `7`) that encode exactly 128 bits, so the last character is one of `a`, `e`, `i`, `m`, `q`, `u`, `y`, or `4`. The same 128 bits have a UUID form, the 16 bytes written as a UUID, which is the sender identifier inside sender certificates. Registration carries 1 to 100 EC one-time prekeys and 0 to 100 signed one-time Kyber prekeys; IDs are unique within their namespace.
- `accessToken` is a JWT. Its `expiresAt` in the body is in milliseconds, while the `iat` and `exp` claims inside the JWT are in seconds.
- Key management rules. The server verifies every signed EC and Kyber key's `sig` under the mailbox's stored identity key and answers `400` for an invalid signature. `PUT /v1/keys/signed` replaces the signed EC and last-resort Kyber prekeys together and atomically. `POST /v1/keys/one-time` accepts 1 to 100 unsigned EC keys; `POST /v1/keys/kyber-one-time` accepts 1 to 100 signed Kyber keys. Each kind has a maximum of 200 stored one-time keys. An ID that already exists in its namespace returns `409`; this includes a Kyber upload colliding with the current last-resort Kyber ID and a last-resort replacement colliding with a stored one-time Kyber ID. The authenticated key endpoints answer `401` when the token is missing, invalid, or expired, or when its mailbox no longer exists. `PUT /v1/keys/signed` answers `409` if either new ID equals the ID currently stored for its kind or the Kyber ID exists among one-time Kyber keys, and `204` on success. Both one-time upload endpoints answer `409` for stored-ID collisions and `400` for an empty batch, more than 100 keys, repeated IDs within the batch, or an upload that would exceed the stored limit. The Kyber endpoint also answers `400` for invalid signatures. Successful uploads answer `200` with the key status body. Structural checks run before signature verification. A client keeps the private keys of rotated signed and last-resort Kyber prekeys for at least 30 days after rotation, because a bundle fetched before the rotation can still be used for a message that arrives within the 30-day TTL.
- The sender names the prekeys it used by id in its first message, and the recipient uses those ids to find the matching private keys. Because ids are never reused, a bundle fetched earlier can never point to a different key than the one the sender saw.

**Decrypted plaintext structure** (never visible to the server):

```json
{
  "v": 2,
  "kind": "text",
  "messageId": "01J9ZQ3M5X7K2R8T4W6Y0B1C2D",
  "sentAt": 1760000000000,
  "conversationId": "c_8f2a...",
  "body": "Hello",
  "replyTo": null,
  "attachments": [],
  "padding": "AAAA..."
}
```

`AttachmentRef` carries `blobId`, the client-held attachment `key`, `contentType`, and `sizeBytes`, with optional sanitized `fileName`, `digest`, `durationMs`, and `waveform`. When present, `digest` is the canonical unpadded Base64URL SHA-256 digest of the complete ciphertext and decodes to 32 bytes. `sizeBytes` is in `0..26,214,400`; `durationMs` is in `0..86,400,000`; and `waveform` has at most 100 integer samples, each in `0..100`. These optional fields default to absent so legacy v1/v2 payloads decode. Audio duration and waveform remain inside the encrypted message plaintext. Attachment references and waveforms contribute to the existing 256-byte plaintext length buckets.

The recipient verifies the ciphertext digest before decryption, then verifies the complete AES-GCM authentication tag before publishing the file. The file key, reference, filename, and content type are protected by the message's Double Ratchet and Sealed Sender layers; the server sees only the opaque blob and its capability.

`senderProfile` is optional on non-control payloads and does not change `v = 2`. When present, `displayName` is at most 64 Unicode code points and excludes control characters. `deliveryKey` is canonical unpadded Base64URL for exactly 16 bytes; `deliveryKeyGeneration` is positive and is present if and only if `deliveryKey` is present. The profile is prohibited on controls. New clients include the sanitized local profile on outbound messages when available; older clients and senders without profiles continue to use invite import. Unknown fields remain ignorable. The encoded profile contributes to the same 256-byte UTF-8 length buckets as the rest of the payload.

Control payloads use the same 256-byte UTF-8 length buckets and remain inside Sealed Sender and the Double Ratchet. For `kind = "control"`, `v` must be at least 2; `conversationId`, `body`, `replyTo`, and attachments must be absent or empty, and `control` is required. `delivery_key_rotation` contains a canonical unpadded Base64URL 16-byte delivery key and a positive `generation`. `delivery_receipt` contains 1–100 distinct, non-blank message IDs, each at most 128 characters. Non-control payloads require a non-blank `conversationId` and must not contain `control`. Invalid control payloads are rejected after the ratchet advances, settled durably, and never rendered as chat bubbles. For a newly committed inbound message, the recipient queues a receipt in the same Room transaction, coalesces eligible message IDs for 250 ms, and emits batches of at most 100 distinct IDs. Receipt controls, blocked messages, duplicates, and quarantined-but-uncommitted messages never generate receipts; a quarantined message becomes eligible only after successful replay and commit. A receipt is applied atomically to matching outbound messages in that sender contact's conversation, moving only `SENT` to `DELIVERED`; `READ`, `PENDING`, and `FAILED` are unchanged. Receipt processing settles its inbound disposition without a visible message, unread-count update, or reply receipt.

```json
{
  "v": 2,
  "kind": "control",
  "messageId": "control-01",
  "sentAt": 1760000000000,
  "control": {
    "type": "delivery_key_rotation",
    "deliveryKey": "AAECAwQFBgcICQoLDA0ODw",
    "generation": 2
  },
  "padding": "AAAA..."
}
```

The sender's mailbox ID is not repeated inside the plaintext. The authoritative sender is the verified sender certificate of the sealed envelope, which must match the session's identity key.

`messageId` is a UUIDv7/ULID, giving idempotency and rough time ordering. Receivers deduplicate on `messageId`.

### 3.2 Server Persistence (opaque relay store)

```sql
CREATE TABLE mailbox (
    mailbox_id         TEXT PRIMARY KEY,
    identity_key       BYTEA       NOT NULL,
    signed_prekey_id   INTEGER     NOT NULL,
    signed_prekey      BYTEA       NOT NULL,
    signed_prekey_sig  BYTEA       NOT NULL,
    kyber_prekey_id    INTEGER     NOT NULL,
    kyber_prekey       BYTEA       NOT NULL,
    kyber_prekey_sig   BYTEA       NOT NULL,
    delivery_key_hash  BYTEA       NOT NULL,
    next_server_seq    BIGINT      NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE mailbox_socket_state (
    mailbox_id                 TEXT PRIMARY KEY REFERENCES mailbox(mailbox_id) ON DELETE CASCADE,
    active_socket_generation   BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE one_time_prekey (
    prekey_sequence BIGINT GENERATED ALWAYS AS IDENTITY,
    mailbox_id      TEXT    NOT NULL REFERENCES mailbox(mailbox_id) ON DELETE CASCADE,
    prekey_id       INTEGER NOT NULL,
    public_key      BYTEA   NOT NULL,
    PRIMARY KEY (mailbox_id, prekey_id),
    UNIQUE (mailbox_id, prekey_sequence)
);

CREATE INDEX idx_one_time_prekey_fifo ON one_time_prekey (mailbox_id, prekey_sequence ASC);

CREATE TABLE one_time_kyber_prekey (
    prekey_sequence BIGINT GENERATED ALWAYS AS IDENTITY,
    mailbox_id      TEXT    NOT NULL REFERENCES mailbox(mailbox_id) ON DELETE CASCADE,
    prekey_id       INTEGER NOT NULL CHECK (prekey_id > 0),
    public_key      BYTEA   NOT NULL,
    signature       BYTEA   NOT NULL,
    PRIMARY KEY (mailbox_id, prekey_id),
    UNIQUE (mailbox_id, prekey_sequence)
);

CREATE INDEX idx_one_time_kyber_prekey_fifo ON one_time_kyber_prekey (mailbox_id, prekey_sequence ASC);

CREATE TABLE inbox_message (
    mailbox_id TEXT        NOT NULL REFERENCES mailbox(mailbox_id) ON DELETE CASCADE,
    server_seq BIGINT      NOT NULL CHECK (server_seq > 0),
    server_ts  TIMESTAMPTZ NOT NULL,
    envelope   BYTEA       NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (mailbox_id, server_seq)
);

CREATE INDEX idx_inbox_expiry ON inbox_message (expires_at);
```

`envelope` is stored as received. There is no sender column, no plaintext index, and no message-level analytics table. The sender-certificate signing key is held in the server's secret store and never in this database. `next_server_seq` provides a durable, monotonic per-mailbox sequence counter. Each one-time prekey table uses `prekey_sequence` to preserve FIFO drain ordering across uploads independently of client-assigned IDs. Kyber IDs are also checked against the mailbox's last-resort Kyber ID while the mailbox row is locked. `mailbox_socket_state` holds the authoritative generation for the single active socket per mailbox. The migration backfills this row for existing mailboxes; registration creates it in the same transaction as a new mailbox.

Delivery-key rotation updates the existing `mailbox.delivery_key_hash` column; it requires no schema migration. The `UPDATE` takes the mailbox row lock. Bundle fetches and message appends take that same lock before validating the expected hash and before touching one-time prekeys or inbox rows. Bundle fetch then drains EC followed by Kyber keys. Key uploads and signed-key replacements also lock the mailbox before accessing key tables, keeping a consistent mailbox-first lock order.

### 3.3 Android Local Schema (Room over SQLCipher)

Entities are `internal` to `:core:database` and mapped to `:core:model` types at the DAO boundary.

**Cryptographic material**

```sql
CREATE TABLE identity_key (
    id                INTEGER PRIMARY KEY CHECK (id = 1),
    public_key        BLOB    NOT NULL,
    wrapped_private   BLOB    NOT NULL,
    wrap_iv           BLOB    NOT NULL,
    keystore_alias    TEXT    NOT NULL,
    created_at        INTEGER NOT NULL
);

CREATE TABLE signed_prekey (
    prekey_id         INTEGER PRIMARY KEY,
    public_key        BLOB    NOT NULL,
    wrapped_private   BLOB    NOT NULL,
    wrap_iv           BLOB    NOT NULL,
    signature         BLOB    NOT NULL,
    created_at        INTEGER NOT NULL,
    retired_at        INTEGER
);

CREATE TABLE kyber_prekey (
    prekey_id         INTEGER PRIMARY KEY,
    public_key        BLOB    NOT NULL,
    wrapped_private   BLOB    NOT NULL,
    wrap_iv           BLOB    NOT NULL,
    signature         BLOB    NOT NULL,
    role              INTEGER NOT NULL CHECK (role IN (0, 1)),
    uploaded          INTEGER NOT NULL DEFAULT 0,
    created_at        INTEGER NOT NULL,
    retired_at        INTEGER
);

CREATE TABLE one_time_prekey (
    prekey_id         INTEGER PRIMARY KEY,
    public_key        BLOB    NOT NULL,
    wrapped_private   BLOB    NOT NULL,
    wrap_iv           BLOB    NOT NULL,
    uploaded          INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE signal_session (
    contact_id        TEXT    PRIMARY KEY REFERENCES contact(contact_id) ON DELETE CASCADE,
    record_blob       BLOB    NOT NULL,
    record_iv         BLOB    NOT NULL,
    record_version    INTEGER NOT NULL,
    updated_at        INTEGER NOT NULL,
    session_revision  INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE delivery_key (
    id                INTEGER PRIMARY KEY CHECK (id = 1),
    key_bytes         BLOB    NOT NULL,
    created_at        INTEGER NOT NULL
);

CREATE TABLE sender_certificate (
    id                INTEGER PRIMARY KEY CHECK (id = 1),
    certificate       BLOB    NOT NULL,
    expires_at        INTEGER NOT NULL
);
```

The session record is libsignal's serialised session state, including its skipped message keys. It is encrypted as a single blob and written in the same transaction as the message it advanced (see 4.3). This guarantees that the ratchet never advances without the corresponding message being persisted, and vice versa. The delivery key and the contacts' delivery keys are bearer credentials that authorise sends, not decryption keys, so file-level SQLCipher protection is sufficient for them.

`kyber_prekey.role` is `0 = LAST_RESORT` or `1 = ONE_TIME`. Both roles share the table's primary-key namespace. At most one non-retired last-resort key is allowed; its replacement retires the prior key in the same transaction. Retired signed EC and last-resort Kyber private keys remain available for 30 days after rotation, then are purged; only one-time EC and Kyber keys are deleted when consumed.

**Contacts and conversations**

```sql
CREATE TABLE contact (
    contact_id         TEXT PRIMARY KEY,
    mailbox_id         TEXT    NOT NULL UNIQUE,
    display_name       TEXT    NOT NULL,
    identity_key       BLOB,
    pending_identity_key BLOB,
    delivery_key       BLOB,
    delivery_key_revision INTEGER NOT NULL DEFAULT 0,
    accepted_delivery_key_generation INTEGER NOT NULL DEFAULT 0,
    trust_state        INTEGER NOT NULL DEFAULT 0,
    safety_number_hash BLOB,
    blocked            INTEGER NOT NULL DEFAULT 0,
    favorite           INTEGER NOT NULL DEFAULT 0,
    created_at         INTEGER NOT NULL
);

CREATE TABLE conversation (
    conversation_id    TEXT PRIMARY KEY,
    contact_id         TEXT    NOT NULL REFERENCES contact(contact_id) ON DELETE CASCADE,
    last_message_id    TEXT,
    last_message_at    INTEGER,
    unread_count       INTEGER NOT NULL DEFAULT 0,
    pinned             INTEGER NOT NULL DEFAULT 0,
    muted_until        INTEGER
);

CREATE UNIQUE INDEX index_conversation_contact_id ON conversation (contact_id);
CREATE INDEX idx_conversation_recent ON conversation (pinned DESC, last_message_at DESC);
```

**Message ledger**

```sql
CREATE TABLE message (
    message_id         TEXT PRIMARY KEY,
    conversation_id    TEXT    NOT NULL REFERENCES conversation(conversation_id) ON DELETE CASCADE,
    direction          INTEGER NOT NULL,
    status             INTEGER NOT NULL,
    kind               INTEGER NOT NULL,
    body               TEXT,
    reply_to_id        TEXT,
    sent_at            INTEGER NOT NULL,
    server_seq         INTEGER,
    server_ts          INTEGER,
    received_at        INTEGER,
    created_at         INTEGER NOT NULL
);

CREATE INDEX idx_message_timeline ON message (conversation_id, sent_at DESC, message_id DESC);
CREATE UNIQUE INDEX idx_message_server_seq ON message (server_seq);

CREATE TABLE outbox (
    message_id         TEXT PRIMARY KEY REFERENCES message(message_id) ON DELETE CASCADE,
    envelope_blob      BLOB,
    attempt_count      INTEGER NOT NULL DEFAULT 0,
    next_attempt_at    INTEGER NOT NULL,
    state              INTEGER NOT NULL DEFAULT 0 CHECK (state IN (0, 1, 2)),
    expires_at         INTEGER NOT NULL,
    last_error         INTEGER
);

CREATE INDEX idx_outbox_due ON outbox (state, next_attempt_at);

CREATE TABLE notification_outbox (
    message_id TEXT PRIMARY KEY REFERENCES message(message_id) ON DELETE CASCADE,
    queued_at  INTEGER NOT NULL
);

CREATE INDEX idx_notification_outbox_queued_at ON notification_outbox (queued_at);

CREATE TABLE control_outbox (
    control_id         TEXT PRIMARY KEY,
    contact_id         TEXT NOT NULL REFERENCES contact(contact_id) ON DELETE CASCADE,
    control_kind       TEXT NOT NULL,
    generation         INTEGER NOT NULL,
    payload_blob       BLOB,
    envelope_blob      BLOB,
    state              INTEGER NOT NULL DEFAULT 0 CHECK (state IN (0, 1, 2)),
    attempt_count      INTEGER NOT NULL DEFAULT 0,
    next_attempt_at    INTEGER NOT NULL,
    expires_at         INTEGER NOT NULL,
    last_error         INTEGER
);

CREATE INDEX idx_control_outbox_due ON control_outbox (state, next_attempt_at);
CREATE INDEX index_control_outbox_contact_id ON control_outbox (contact_id);
CREATE UNIQUE INDEX index_control_outbox_contact_id_control_kind_generation
    ON control_outbox (contact_id, control_kind, generation);

CREATE TABLE sync_cursor (
    id                 INTEGER PRIMARY KEY CHECK (id = 1),
    last_confirmed_seq INTEGER NOT NULL
);

CREATE TABLE inbound_disposition (
    server_seq   INTEGER PRIMARY KEY,
    disposition  INTEGER NOT NULL,
    created_at   INTEGER NOT NULL
);

CREATE TABLE quarantined_inbound (
    server_seq        INTEGER PRIMARY KEY,
    sender_mailbox_id TEXT    NOT NULL,
    server_ts         INTEGER NOT NULL,
    envelope          BLOB    NOT NULL,
    reason            INTEGER NOT NULL,
    expires_at        INTEGER NOT NULL
);

CREATE UNIQUE INDEX index_quarantined_inbound_sender_mailbox_id_server_seq
    ON quarantined_inbound (sender_mailbox_id, server_seq);
CREATE INDEX index_quarantined_inbound_expires_at ON quarantined_inbound (expires_at);

CREATE TABLE message_request (
    request_id              TEXT PRIMARY KEY,
    sender_mailbox_id       TEXT    NOT NULL,
    server_seq              INTEGER,
    server_ts               INTEGER,
    envelope                BLOB    NOT NULL,
    plaintext_payload       BLOB    NOT NULL,
    message_id              TEXT    NOT NULL,
    kind                    INTEGER NOT NULL,
    sent_at                 INTEGER NOT NULL,
    reply_to_id             TEXT,
    body                    TEXT,
    display_name            TEXT,
    delivery_key            BLOB,
    delivery_key_generation INTEGER,
    received_at             INTEGER NOT NULL,
    expires_at              INTEGER NOT NULL
);

CREATE INDEX index_message_request_sender_mailbox_id_received_at
    ON message_request (sender_mailbox_id, received_at);
CREATE INDEX index_message_request_expires_at ON message_request (expires_at);

CREATE TABLE pending_sender_session (
    sender_mailbox_id       TEXT PRIMARY KEY,
    verified_identity_key   BLOB    NOT NULL,
    record_blob             BLOB    NOT NULL,
    record_iv               BLOB    NOT NULL,
    record_version          INTEGER NOT NULL,
    session_revision        INTEGER NOT NULL DEFAULT 0,
    updated_at              INTEGER NOT NULL,
    expires_at              INTEGER NOT NULL
);

CREATE INDEX index_pending_sender_session_expires_at ON pending_sender_session (expires_at);

CREATE TABLE registration_id (
    id              INTEGER PRIMARY KEY CHECK (id = 1),
    registration_id INTEGER NOT NULL
);

CREATE TABLE account_state (
    id                              INTEGER PRIMARY KEY CHECK (id = 1),
    mailbox_id                      TEXT,
    registration_state              TEXT NOT NULL,
    next_signed_prekey_id           INTEGER NOT NULL,
    next_one_time_prekey_id         INTEGER NOT NULL,
    next_kyber_prekey_id             INTEGER NOT NULL,
    next_delivery_key_generation     INTEGER NOT NULL DEFAULT 1,
    pending_delivery_key            BLOB,
    pending_delivery_key_hash       BLOB,
    pending_delivery_key_created_at INTEGER,
    pending_delivery_key_generation INTEGER
);
```

Schema version 3 adds this singleton account row. Migration `2 → 3` starts accounts as `UNREGISTERED` and seeds each 64-bit next-ID counter from `max(existing id) + 1`, with a minimum of 1. EC signed, EC one-time, and the shared Kyber key namespace are monotonic and are never reset after deletion; exhaustion at the positive 32-bit wire-ID limit is explicit rather than wrapping. The nullable pending delivery-key fields allow rotation to recover after a process interruption.

Schema version 4 makes `contact.identity_key` nullable and adds `pending_identity_key`. Migration `3 → 4` preserves existing contacts and their session, conversation, message, and outbox rows; existing contacts with an identity key and legacy trust state `0` become `TOFU`. New invite imports keep the identity key absent until a signature-verified first session. A pending changed identity is never substituted for the pinned identity before explicit confirmation.

Schema version 5 adds `contact.delivery_key_revision`, incremented atomically whenever a contact's delivery key changes, including invite re-import. Migration `4 → 5` also adds the unique index on `conversation.contact_id` and rebuilds `outbox` with the expanded state constraint. It preserves all existing rows and initializes the revision to 0. `outbox.state` is `0 = READY`, `1 = PAUSED_DELIVERY_KEY`, or `2 = PAUSED_IDENTITY_CHANGED`.

Schema version 6 adds `signal_session.session_revision`, separate from `record_version`, and the durable `inbound_disposition` and bounded `quarantined_inbound` tables. Migration `5 → 6` initializes session revisions to 0 and marks already-stored inbound messages as settled dispositions. A sequence disposition is durable even when it is beyond a gap, but `sync_cursor.last_confirmed_seq` advances only across a contiguous sequence of settled frames. Quarantine is limited to 65,536 bytes per envelope, 200 rows total, 100 rows per sender, and 30 days. Invalid-certificate frames are never quarantined. Quarantined envelopes are replayed after identity confirmation or import of the matching sender invite.

Schema version 7 adds `user_preferences`; migration `6 → 7` initializes the singleton with system theme, dynamic color, and App Lock disabled. Schema version 8 adds `contact.blocked` with default `0`; migration `7 → 8` preserves existing contacts as unblocked. Deleting a conversation cascades its messages and outbox while preserving its contact, trust state, and Signal session. Deleting the contact instead cascades the contact's session and conversation history. Blocking atomically marks queued outbound messages failed and removes their outbox rows, so unblocking never revives old sends.
Schema version 9 adds `contact.favorite` with default `0`; migration `8 → 9` preserves existing contacts as non-favorites. Favorites are independent of conversation pinning, and a favorite remains available even when no conversation row exists.
Schema version 10 adds delivery-key generation state and a dedicated `control_outbox`. The rotation generation is distinct from `delivery_key_revision`, which remains a local compare-and-set counter. `control_outbox` is keyed by `control_id`, references `contact` with `ON DELETE CASCADE`, and is independent of conversations and visible messages. Its `(contact_id, control_kind, generation)` unique index makes fan-out idempotent. `payload_blob` is cleared in the same transaction that stores `envelope_blob` and the advanced Signal session; retries then send the exact envelope bytes. `state` is `0 = READY`, `1 = PAUSED_DELIVERY_KEY`, or `2 = PAUSED_IDENTITY_CHANGED`; rows expire after 30 days. Control inbound dispositions are appended after existing stored values without renumbering them. Deleting a conversation does not affect control delivery; deleting a contact removes its control rows. Delivery-receipt rows use a per-contact generation and are batched before sealing without adding a Room migration.
Schema version 11 makes `contact.delivery_key` nullable for legacy and request-imported contacts, and adds bounded `message_request` plus `pending_sender_session` storage. Migration `10 → 11` preserves existing contacts, sessions, conversations, messages, and outboxes while rebuilding the contact table, then creates request/session expiry indexes. The request row retains the complete decoded payload, original envelope, verified mailbox, sanitized preview metadata, and optional return-key profile. Pending sessions use the existing wrapped Signal record format and are mailbox-keyed until acceptance. Request content expires after 30 days; decline keeps the pending session for future decryption, while block deletes it.

Schema version 12 adds `notification_content_mode` to `user_preferences`, defaulting to `hidden`, and a durable `notification_outbox` keyed by message ID. Migration `11 → 12` preserves all existing state and creates an empty notification queue. The inbound commit inserts a queue row atomically with a newly stored, non-control, non-system message from a non-blocked accepted contact. Controls, duplicates, blocked messages, and staged Message Requests do not create rows. The app drains and coalesces pending rows per conversation, then removes them after posting or suppressing the notification; reading or foregrounding the conversation removes pending rows and cancels its stable local notification.

Schema version 13 adds `instant_background_delivery` to `user_preferences`, defaulting to `0`; migration `12 → 13` preserves existing preferences and leaves the optional persistent socket disabled.

Local notifications are generated on the device from Room data. `HIDDEN_CONTENT` is the default and displays only generic copy. The explicit `FULL_CONTENT` setting may show the contact display name and message text while unlocked; both modes use a generic Android public notification version for lock-screen presentation. A notification is suppressed for a conversation whose `muted_until` is greater than the current clock time, the currently visible foreground conversation, or when Android notification delivery is unavailable. Suppression never changes message persistence or unread counts. Opening a conversation marks its inbound messages read and clears its pending notifications locally. Background delivery uses a bounded WorkManager pull and an optional Android `remoteMessaging` foreground service. It adds no push-vendor SDK or server push contract.

Opening a conversation and receiving an inbound message while it is visible clears `conversation.unread_count`, changes local inbound message statuses to `READ`, and clears its pending notification outbox rows in one Room transaction. This is local state and does not depend on network availability.

`direction`: `0 = INBOUND`, `1 = OUTBOUND`.
`status`: `0 = PENDING`, `1 = SENT` (server accepted), `2 = DELIVERED`, `3 = READ`, `4 = FAILED`.
`kind`: `0 = TEXT`, `1 = ATTACHMENT`, `2 = SYSTEM`.
When an identity change is explicitly confirmed, queued envelopes are cleared and returned to `READY` so they can be sealed under the newly confirmed session. A delivery-key `401` pauses rows only if the stored revision still matches the revision used for the request; a concurrent key update leaves them `READY` for retry with the new key.

`server_seq` is the sequence number of the **recipient's** inbox, so it is meaningful only for `INBOUND` rows in the owner's own inbox. Outbound rows keep `server_seq` null and record only `server_ts`; the DAO/mapper boundary rejects outbound messages with a non-null `server_seq`. SQLite permits multiple nulls in the unique index. `outbox.envelope_blob` is null until the message has been encrypted (see 4.4). `expires_at` is set to the message's enqueue time plus 30 days. `last_error` is a bounded numeric code and never stores response bodies, keys, or tokens.

Message bodies are protected by SQLCipher at the file level. No per-field encryption is layered on top, because that would defeat `LIKE`/FTS and duplicate the file-level guarantee.

### 3.4 Domain State Contracts

```kotlin
enum class MessageStatus { Pending, Sent, Delivered, Read, Failed }

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data class Connecting(val attempt: Int) : ConnectionState
    data object Connected : ConnectionState
    data class Backoff(val retryAtMillis: Long) : ConnectionState
}

sealed interface InboundResult {
    data class Stored(val messageId: MessageId) : InboundResult
    data class Duplicate(val messageId: MessageId) : InboundResult
    data class DecryptionFailed(val serverSeq: Long, val reason: DecryptFailure) : InboundResult
    data class IdentityChanged(val contactId: ContactId) : InboundResult
}

enum class InboundDisposition {
    Stored, Duplicate, Rejected, Quarantined, Blocked,
    DeliveryKeyRotation, StaleDeliveryKeyRotation, DuplicateDeliveryKeyRotation, DeliveryReceipt
}
```

---

## 4. High-Concurrency Pipeline

### 4.1 Ktor Backend: Connection Pool

**Subscriptions.** Each node holds a `ConcurrentHashMap<MailboxId, Subscription>`. PostgreSQL stores the authoritative active socket generation for each mailbox. A new connection advances that generation; a newer connection supersedes the older one, which the server closes with code 4000. A subscription is a conflated wake-up signal plus a superseded marker. It carries no messages.

**Per-connection coroutines.** Each connection runs a reader and a pump inside one scope tied to the session:

1. **Reader** consumes control frames from `incoming` (`delivery.confirm`, `sync.resume`), validates frame size and schema, and answers an invalid frame with an `error` frame. A client frame over 4 KiB closes the connection with code 1009.
2. **Pump** waits for the subscription's wake-up signal, reads the next batch of up to 100 unexpired messages after its cursor from the inbox, and writes `message.deliver` frames in order. After `sync.resume`, it emits one `sync.caught_up` marker as soon as the initial replay first reads empty. Later polling wake-ups and live deliveries do not emit another marker. Delivery is driven by the store and not by pushed copies of messages, so order, the absence of duplicates, and the absence of gaps follow from the cursor.

Backpressure is natural. A slow client suspends only its own pump, while its messages wait in the persisted inbox, bounded by the per-mailbox quota. A sender's request never waits for a connection.

**Delivery path.**

```
POST /v1/messages/{to} ─► verify delivery key ─► validate ─► InboxStore.append(to, envelope) ─► assign serverSeq ─► 201 to sender
                                                                       │
                                                                       └─► Subscriptions.notify(to)
                                                                                ├─ local subscription ─► wake-up signal (conflated)
                                                                                └─ Redis Pub/Sub hint ─► remote node ─► local wake-up
```

The append to durable storage **precedes** any live delivery. Redis Pub/Sub is a latency optimisation, not a correctness dependency: a missed or failed notification is recovered by the PostgreSQL polling path. Redis notifications never contain envelopes.

**Backpressure and limits.**

| Concern | Policy |
|---|---|
| Slow consumer | A slow client suspends only its own pump, and its messages stay in the inbox. A connection that stops answering pings is closed after 40 s |
| Body size | Hard cap 64 KiB for envelopes, enforced before deserialisation |
| Rate limiting | In-memory token buckets (see below). A limited HTTP request answers `429` with `Retry-After` in whole seconds, and a limited WebSocket frame answers an `error` frame with `RATE_LIMITED` and `retryAfterMs` |
| Idle detection | Ping every 20 s, close after 2 missed pongs |
| Per-node capacity | Sized by file descriptors and heap; target 50k–100k idle sockets per node on Netty with `-Xss` tuned down |
| Graceful shutdown | When the application starts to stop, `/ready` immediately returns 503 while `/health` remains 200. New WebSocket upgrades are refused with code 1001 before advancing the mailbox generation. Existing sockets remain open for `VALENCE_SHUTDOWN_DRAIN_MS` (default 0, maximum 60,000), then close with code 1001. The engine then stops accepting connections and finishes in-flight requests within its grace period. Clients reconnect and resume from their cursor |

**Rate limits.** The limiter is a token bucket per key, held in memory behind a port so that a shared store can replace it. A bucket holds `burst` tokens and refills at `refill` tokens per second. The defaults are configurable in code:

| Scope | Key | Burst | Refill per second |
|---|---|---|---|
| Challenge | client address | 30 | 5 |
| Registration | client address | 10 | 0.033 |
| Login | client address | 20 | 1 |
| Bundle fetch | client address | 30 | 5 |
| Bundle fetch | recipient mailbox | 10 | 0.1 |
| Send | client address | 120 | 20 |
| Send | recipient mailbox | 60 | 20 |
| Every other request | client address | 60 | 10 |
| WebSocket control frames | connection | 20 | 10 |

The health endpoint is never limited. A recipient mailbox bucket is charged only after the delivery key check has passed, so an attacker without the key cannot exhaust a victim's bucket. Per-mailbox limits for authenticated HTTP endpoints are covered by the per-address limit for now. The client address is the connection's remote address. Behind a reverse proxy the server uses the last `X-Forwarded-For` entry only when `VALENCE_TRUST_PROXY_HEADERS=true`, which assumes exactly one trusted proxy hop. Idle buckets that would be full again are discarded.

**Expiry purge.** Expired messages are never delivered. A background job attempts deletion every 5 minutes. It first acquires a PostgreSQL transaction-level advisory lock with `pg_try_advisory_xact_lock`; instances that do not acquire the lock skip that run.

**Cross-node notifications.** Each server subscribes to one environment-prefixed Redis Pub/Sub channel. A notification contains only the mailbox identifier and, for socket replacement, a generation hint. Pub/Sub callbacks do minimal parsing, then signal the mailbox's conflated wake channel or enqueue a generation check; database work runs on coroutine workers. The receiving server checks PostgreSQL before acting on a generation hint; Redis is never authoritative for socket ownership. The publisher uses a bounded background queue and never delays a successful message response. Queue overflow, publish failure, and subscriber disconnection are safe because PostgreSQL remains the source of truth.

**Polling fallback.** After `sync.resume`, an idle socket pump periodically runs one indexed query that returns both whether an unexpired inbox message exists after the cursor and the mailbox's current socket generation. It fetches message bodies only when one exists. Polling is jittered and runs only while the pump is idle. The initial interval is 30 seconds and is tuned against the load-test criteria in section 5. A generation mismatch closes the stale socket. A stale socket does not confirm or delete unconfirmed messages; the replacement socket replays from the cursor supplied in its own `sync.resume`.

**Horizontal scale.** Multiple server nodes share PostgreSQL and Redis and sit behind a load balancer. All nodes subscribe to the same channel initially; channel sharding is deferred until measurements justify it. If no node holds the recipient, the message remains in the inbox and is delivered on the next resume. When Redis is unavailable, the server still starts and serves from PostgreSQL; connected sockets rely on the polling fallback until Redis recovers. Push notification (FCM) carries **no content**: a data-only wake-up that tells the client to open the socket.

**Resume protocol.** On connect the client sends `sync.resume { afterServerSeq }`. Until then the server pushes nothing. The server then replays the inbox in ordered batches of up to 100 and keeps delivering new messages through the same pump, so a message that arrives during replay is read in order by the next read. A second `sync.resume` on the same connection is an invalid frame. A `delivery.confirm` is clamped to the highest sequence number the server has sent on the connection, so a client cannot delete messages it has not been sent.

**Socket generation and confirmation fence.** Connect advances `mailbox_socket_state.active_socket_generation` with an `UPDATE ... SET active_socket_generation = active_socket_generation + 1 ... RETURNING` and commits before publishing a supersession hint. Confirmation locks that same per-mailbox socket-state row using `SELECT ... FOR UPDATE`, compares the generation to the one held by the session, and deletes inbox rows only when they match, all in one transaction. A stale generation is rejected without deleting any messages. The inbox append path does not use or change the socket generation. The socket-state row is separate from the `mailbox` row because inbox appends already lock the latter for sequence assignment and quota enforcement.

**Persistence concurrency and transactions.** `MailboxStore` and `InboxStore` are `suspend` interfaces. Database operations execute on a dedicated bounded dispatcher (`Dispatchers.IO.limitedParallelism(n)`) sized 1:1 to match the HikariCP connection pool size (`VALENCE_DB_MAX_CONNECTIONS`, default 10). This prevents thread starvation and ensures Ktor coroutines suspend cleanly under burst load.

- **Atomic send and sequencing.** Enqueueing a message (`POST /v1/messages/{to}`) executes within a single read-committed transaction:
  1. The mailbox row is locked using `SELECT next_server_seq FROM mailbox WHERE mailbox_id = ? FOR UPDATE`.
  2. Active (unexpired) messages for the mailbox are counted. If the count reaches 1,000, the transaction returns quota exceeded (`429`) without advancing the counter.
  3. If within quota, `next_server_seq` is incremented by 1, and the envelope is inserted into `inbox_message` with `server_seq = next_server_seq` and `server_ts`. Both updates commit atomically.
- **Atomic one-time prekey drain.** Fetching a prekey bundle selects and deletes the lowest `prekey_sequence` for the target mailbox in a single transaction:
  `DELETE FROM one_time_prekey WHERE (mailbox_id, prekey_sequence) = (SELECT mailbox_id, prekey_sequence FROM one_time_prekey WHERE mailbox_id = ? ORDER BY prekey_sequence ASC LIMIT 1 FOR UPDATE SKIP LOCKED) RETURNING prekey_id, public_key;`
  This guarantees that concurrent bundle fetches never dispatch or exhaust the same prekey twice.
- **Atomic key replacement.** `PUT /v1/keys/signed` replaces the signed and Kyber prekeys together within a single transaction against the `mailbox` row.
- **Concurrent connect and confirm.** Connect generation updates and confirm fencing serialize on the same socket-state row. If confirmation locks first, its deletion commits before the newer generation; if connect commits first, the old confirmation is rejected. The interleaving is covered by PostgreSQL integration tests.

### 4.2 Android Client: Pipeline Overview

```
Authenticated OkHttp WebSocket (JWT; 20 s ping)
        │  sync.resume(last_confirmed_seq)
        ▼
Frame decoder ──► ignore ServerFrame.Unknown; reject malformed/binary frames
        │
        ▼
Pre-decrypt settled-sequence check
        │
        ▼
SealedSessionCipher.decrypt(K = 1, certificate time = serverTs)
        │
        ├── rejected/duplicate ──► durable disposition
        ├── unknown control ─────► rejected disposition
        ├── profiled unknown message ─► staged message request
        ├── legacy unknown message ─► bounded quarantine
        ├── verified identity change ─► pending key + pause + quarantine + event
        ▼
Lazy on-demand key unwrap → message decode → Room transaction
        │                         session_revision CAS; reload and retry on conflict
        ▼
Contiguous sync_cursor watermark → delivery.confirm (250 ms batch)
        │
        ▼
Room Flow<List<Message>> ─► ViewModel (stateIn) ─► Compose
```

### 4.3 Stage Details

**Ingestion.** The authenticated socket upgrades with the current bearer token. A `401` causes one single-flight token refresh and one retry. On each successful connection the client sends exactly one `sync.resume` using `sync_cursor.last_confirmed_seq`. A 20-second OkHttp ping detects dead peers and the server closes after 40 seconds without a pong. The client ignores `ServerFrame.Unknown`, validates raw integer versions for `message.deliver` and `error`, and reconnects on malformed text or binary frames without advancing the cursor. Backoff uses full jitter, caps at 60 seconds, and resets after 30 seconds of stability.

**Sequential unsealing.** In libsignal 0.109.3, `SealedSessionCipher.decrypt` verifies the sender certificate, opens the outer envelope, and decrypts the inner session message in one operation. It does not expose the sender mailbox before decryption, so inbound processing remains K = 1. The certificate validator receives the authenticated `serverTs`, not local receipt time; a certificate that was valid when the server accepted the message remains valid when an offline recipient receives it later.

Before decrypting, the pipeline skips any sequence with a durable settled disposition. The operation snapshot loads wrapped session/prekey rows from Room and unwraps a particular session or prekey only when libsignal requests its ID. It tracks mutated sessions and exact consumed EC/Kyber one-time prekey IDs. A consumed Kyber key with `role = 0` (last-resort) is never deleted.

**Concurrency and ordered persistence.** Since the sender is not known before `decrypt`, inbound processing cannot take the per-contact lock before snapshot loading. Instead, the snapshot includes `session_revision`; the commit takes the shared per-contact lock and compares that revision in the final Room transaction. A mismatch discards the entire snapshot, reloads current wrapped state, and retries. Outbound sealing and session setup use the same lock. No stale snapshot can overwrite a newer ratchet state.

**Atomic persistence and failure disposition.** A successful valid decrypt is committed in one Room transaction: CAS-write the wrapped advanced `signal_session`, delete consumed one-time EC/Kyber prekeys, transition `PENDING_TOFU` to `TOFU` after the first validated identity, lazily create/update the conversation, idempotently insert by `message_id` and unique inbound `server_seq`, store a durable sequence disposition, and advance `sync_cursor` only over a contiguous settled prefix. A duplicate `message_id` or invalid decoded plaintext after a valid decrypt still commits the advanced ratchet and consumed-key deletions; the rejected/duplicate message body is not inserted. Any failed transaction rolls back all state.

For a blocked contact, the processor takes the shared per-contact lock and rechecks `contact.blocked` in the commit transaction. It skips plaintext decoding and message/conversation updates while committing the advanced session, consumed EC/Kyber one-time prekey deletions, and a settled `BLOCKED` disposition. A blocked sender's verified identity change is also settled without writing pending identity state, quarantine, or emitting an identity-change alert. This lets the sync cursor and `delivery.confirm` advance while retaining valid ratchet state for a later unblock.

Decoded controls follow the same authenticated and ordered commit path but never create a `message` or `conversation` row. For a rotation notice, the commit rechecks blocking and `CHANGED` trust state under the per-contact lock, pins a first-use identity when appropriate, compares the monotonic generation, updates the delivery key and local revision, resumes both message and control rows paused for a stale delivery key, persists the advanced session and disposition, then triggers the outbound drain after releasing the lock. Stale generations and same-generation key conflicts cannot overwrite newer state. A `delivery_receipt` is applied in the same transaction as the advanced session and inbound disposition; matching outbound messages move from `SENT` to `DELIVERED`, while `READ`, `PENDING`, and `FAILED` remain unchanged. It neither creates a visible message nor changes unread count or generates another receipt.

For each newly committed inbound message from a non-blocked contact, the same Room transaction inserts a pending `delivery_receipt` control. Pending receipt payloads are debounced for 250 ms and combined into controls of at most 100 distinct message IDs before Sealed Sender sealing. Duplicate, blocked, invalid, quarantined, and control frames do not create receipts. A successfully replayed quarantined message becomes eligible only at the transaction that inserts it into the visible timeline. The sealed receipt is retried using its persisted envelope, and receiving it updates the sender's conversation reactively through the message flow.

After successful Sealed Sender validation and decryption, an unknown control payload is settled as rejected without creating a request or chat row. An unknown non-control message with a valid `senderProfile` atomically persists its advanced wrapped session, consumed EC/Kyber one-time prekeys, original envelope, complete decoded plaintext, sanitized preview, and `MESSAGE_REQUEST` disposition. The sync cursor and `delivery.confirm` may advance only after that transaction commits. No visible conversation/message, unread increment, or receipt is created while the message is pending. The pending session is capped and expires with the request; acceptance atomically transfers it into the contact's normal `signal_session`, commits all staged messages to the timeline, and queues delivery receipts. Decline deletes request rows but keeps the advanced pending session. Block removes requests and pending session, and creates or updates the local blocked contact.

Unknown messages without a profile, and unprofiled messages from older clients, use bounded opaque-envelope quarantine, at most 64 KiB per envelope, 200 rows total, 100 per sender, with 30-day expiry. Invalid-certificate envelopes are never quarantined. A profile without a valid return key can be previewed but cannot be accepted until the sender provides an invite. `IdentityChanged` is emitted and the contact is marked `CHANGED` only after libsignal has verified the sender certificate signature; that transition also stores `pending_identity_key` and pauses the contact's outbox. Quarantined messages are replayed after identity confirmation or the matching invite is imported.

The server's `delivery.confirm(upToServerSeq)` is cumulative, so a later successful frame may not confirm past an unresolved lower sequence. Durable dispositions beyond a gap are retained; only a contiguous watermark is sent. Invalid-certificate or malformed plaintext frames receive a durable rejected disposition so they do not replay forever, while retryable local failures and CAS conflicts do not advance the watermark. Confirmation is sent only after the Room commit.

Session establishment uses the same operation-scoped snapshot rule. It commits the wrapped session, the first signature-verified identity key and `TOFU` state, and the lazily created conversation in one transaction. If a session already exists, bundle fetching is skipped so a contact's one-time prekeys are not needlessly consumed. Changed identity confirmation atomically promotes the expected pending identity, deletes the stale session, clears the candidate, and stores either `TOFU` with no safety hash or `VERIFIED` with the SHA-256 hash of the scannable safety fingerprint. In the same transaction, an unexpired `PAUSED_IDENTITY_CHANGED` rotation control is replaced with a fresh control carrying the current local delivery key only when such a control exists and the contact is not blocked; no notice is created for a contact with no paused rotation control.

**Confirmation batching.** `ConfirmationBatcher` coalesces sequence numbers and emits one `delivery.confirm(upToServerSeq)` per window using `debounce`/`conflate`, reducing outbound chatter during bursts from N frames to roughly one per quarter second.

**UI projection.** Room exposes `Flow<List<MessageEntity>>` through paged queries (Paging 3 with a keyset on `(sent_at, message_id)`). The ViewModel maps to `UiState` on `Dispatchers.Default`, then `stateIn(viewModelScope, WhileSubscribed(5_000), initial)`. Compose collects with `collectAsStateWithLifecycle`. The main thread performs no I/O, no cryptography, and no mapping of large lists.

### 4.4 Outbound Path

1. `SendMessageUseCase` enqueues by `ContactId`; both enqueue and the drain coordinator reject a blocked contact. Blocking serializes with the per-contact lock, marks queued messages `FAILED`, and deletes their outbox rows and pending controls atomically. For an allowed contact, one transaction creates the conversation if needed (the unique `conversation.contact_id` index prevents duplicates), inserts the `message` row (`PENDING`), and inserts the `outbox` row with null `envelope_blob`, `state = READY`, and `expires_at` set to 30 days after enqueue. The UI updates immediately from the database.
2. Foreground triggers and the WorkManager drain worker invoke the same singleton outbox coordinator. It serializes operations per contact with the same lock used by session establishment. On `DispatcherProvider.default` it checks trust state, ensures a session if absent, encodes the padded plaintext, and calls `SealedSender.seal` once with an operation-scoped snapshot and a valid sender certificate. It never separately calls `SessionCipher.encrypt`.
3. A cached sender certificate is used immediately while still valid. If fewer than 6 hours remain, refresh runs in the background without delaying the send; a missing or expired certificate must be refreshed before sealing. On `DispatcherProvider.io`, one Room transaction conditionally writes the wrapped advanced session and `envelope_blob` only when the outbox envelope is still null and the row is `READY`. A missing or already-sealed row rolls back the transaction. Thus a crash cannot lose a ratchet step without its envelope.
4. The coordinator sends the stored envelope with anonymous `POST /v1/messages/{to}`, carrying only `X-Delivery-Key` and `ttlSeconds = 2592000`; the encoded envelope is limited to 65,536 bytes. On `201`, the message moves to `SENT`, records `serverTs`, and the outbox row is deleted atomically.
5. On `429`, a transient server or I/O failure, or a malformed `201`, retries use exponential backoff with full jitter: 1 second base, 15 minute cap, and a 1 second minimum. A valid `Retry-After` is honored as a lower bound. Attempts, next time, and a bounded numeric error are persisted; retries send the exact stored envelope bytes and never re-encrypt. `400`, `413`, or expiry marks the message `FAILED` and deletes its outbox row.
6. A `401` remains opaque. The coordinator atomically pauses queued message and control rows as `PAUSED_DELIVERY_KEY` only when `contact.delivery_key_revision` still matches the revision used for the request. If an invite re-import or inbound update already changed the revision, rows remain `READY` and retry using the current key. An identity-changed contact is blocked before any network fetch or send and its queued rows become `PAUSED_IDENTITY_CHANGED`; explicit identity confirmation resumes them for sealing under the new session.
7. After `PUT /v1/keys/delivery` returns `204`, the client promotes the persisted candidate key and enqueues one idempotent rotation control for each non-blocked contact. `CHANGED` contacts are queued paused; `PENDING_TOFU` contacts establish a control-only PQXDH session that pins the verified identity but does not create a conversation. The control payload is cleared only in the transaction that advances the session and stores the sealed envelope. WorkManager retries the exact envelope for up to 30 days; delivery-key-paused items retain that envelope when resumed. Blocking removes queued controls, and unblocking never revives or requeues them. Invite links include the current accepted generation as `&g=` when available.
8. A newly committed inbound message atomically queues a delivery receipt for its sender contact. Eligible receipt IDs are coalesced for 250 ms, chunked at 100, sealed as control payloads, and sent through the same anonymous delivery path. The message status is promoted to `DELIVERED` only when its sender receives the encrypted receipt; this does not change `READ`, `PENDING`, or `FAILED`. Blocking suppresses receipt creation and transmission.

### 4.5 Connection Lifecycle and Resilience

| Concern | Strategy |
|---|---|
| Reconnection | Exponential backoff with full jitter, capped at 60 s, reset on a stable connection of 30 s |
| Resume | `sync.resume` with `last_confirmed_seq` from `sync_cursor`; server replays the gap |
| Duplicates | Idempotent insert on `message_id`; unique index on `server_seq` (inbound rows only); replayed envelopes are rejected by the ratchet |
| Sender certificate | Refreshed when fewer than 6 hours remain; a send uses the cached certificate and does not block on a refresh while it is still valid |
| Process death | All durable state is in Room; the pipeline is reconstructible from the cursor and outbox. A 15-minute WorkManager worker requires `NetworkType.CONNECTED`, carries no keys or message bodies in WorkData, and invokes the same singleton socket lease, outbound drain, and notification drain as foreground triggers. Network recovery schedules a unique expedited pull |
| Local notifications | Room-backed notification outbox is drained on-device; notifications are suppressed for active conversations, active mutes, or disabled OS notifications |
| Socket leases | One application-scoped controller owns the only `/v1/socket` connection. Foreground UI, the optional service, and a bounded worker pull acquire leases; a foreground or service lease promotes an in-progress worker connection instead of opening a competing socket |
| Optional persistent delivery | `instant_background_delivery` defaults off. When enabled for a signed-in account, a `remoteMessaging` foreground service holds a quiet low-importance status notification and the shared socket lease. It is not blocked by notification permission denial |
| Background sync barrier | A worker waits up to 25 s for `sync.caught_up`, flushes pending `delivery.confirm` frames, then awaits outbound and notification drains before releasing its lease with a normal WebSocket close. Timeout or failure leaves unsettled messages replayable |
| Network availability | The process network callback pauses reconnection while offline and schedules one unique expedited pull when connectivity returns; WorkManager constraints remain the fallback when the process is absent |
| Structured concurrency | The pipeline lives in an application-scoped `CoroutineScope(SupervisorJob() + dispatchers.default)` provided by Hilt; child failures are isolated and reported to a `CoroutineExceptionHandler` |
| Cancellation | Cryptographic and Room operations are cancellation-safe because they are single transactions |

### 4.6 Dispatcher Policy

| Dispatcher | Used for |
|---|---|
| `Main.immediate` | Compose state collection only |
| `Default.limitedParallelism(K)` | Unsealing, decryption, encryption, mapping |
| `IO` | Socket reads/writes, file and attachment I/O |
| Room's own executor | Queries and transactions, via suspend DAOs |

All dispatchers are injected through `DispatcherProvider` to keep the pipeline deterministic under `StandardTestDispatcher` in tests.

---

## 5. Cross-Cutting Concerns

**Testing strategy.**

- `:core:crypto` integration tests run two in-memory parties through the full flow: registration bundle, session establishment, sealed round trip, out-of-order delivery, replay rejection, and identity change. Cryptographic correctness itself is libsignal's responsibility and is covered by its own test suite. Valence's tests verify that it is wired correctly.
- `:core:data` tests use store fakes to verify operation-scoped state loading, explicit unknown-contact and identity-change failures, atomic session/envelope commits, one-call sealing, exact-envelope retries, delivery-key revision races, and expiry handling. `:core:network` MockWebServer tests verify anonymous send status mapping, TTL and size limits, raw-version validation, and absence of `Authorization`. Room migrations and transactions are covered by migration-helper and database tests, including `4 → 5`, lazy conversation uniqueness, and outbox state transitions.
- Delivery-receipt tests verify atomic enqueue with inbound commit, 250 ms batching and the 100-ID limit, loop prevention for controls, blocked-contact exclusion, quarantine replay eligibility, atomic `SENT` to `DELIVERED` promotion, non-regression of other statuses, and a two-party message/receipt round trip.
- Local-notification tests verify Room `11 → 12` migration, atomic outbox insertion and control/duplicate/blocked/request exclusion, mute timestamp expiry, full-content versus hidden rendering, generic lock-screen content, per-conversation coalescing, foreground/read cancellation, permission-denial resilience, and navigation through the App Lock gate. Light and dark Roborazzi snapshots cover the Security & Privacy notification setting.
- Background-sync tests verify the `12 → 13` preference migration, v1/v2 `sync.caught_up` decoding, one socket shared across concurrent leases, foreground promotion of a worker connection, confirmation flush before the post-catch-up drains and graceful release, and timeout retry behavior. The optional service and 15-minute/network-recovery workers carry no message or credential data in WorkData.
- Message-request tests verify sender-profile validation and legacy fallback, unknown-control rejection, atomic request/session/prekey/cursor staging, nullable delivery-key migration, acceptance with atomic timeline and receipt creation, decline retention of pending session state, and block cleanup. Compose tests and Roborazzi light/dark snapshots cover request list/detail privacy copy and actions.
- Contacts directory tests cover blocked-contact exclusion, favorite state without conversations, alphabetic and `#` grouping, diacritic-normalized search, and fast-scroll index behavior. Room `8 → 9` migration tests preserve favorite defaults, while message deletion tests verify outbox cascade, conversation summary recalculation, unread decrement for inbound rows, and preservation of Signal sessions and sync cursor.
- Server tests run fast in-memory unit tests with `testApplication` and store fakes via `:server:test`. A dedicated `:server:integrationTest` task runs PostgreSQL 17 and Redis 8.12 integration tests using Testcontainers, including two-instance delivery, stale-confirm fencing, Redis-unavailable polling, reconnect catch-up, and purge-lock contention.
- Contract tests on both `android/` and `server/` read the golden JSON fixtures from `protocol/` and fail if either side cannot parse or reproduce them.

**Architecture enforcement.** Two mechanisms run in CI:

- The Gradle task `checkModuleGraph` verifies the module-level rules of section 2.3 against the actual dependency model of the build.
- Konsist tests verify source-level rules: imports in `..domain..` packages follow rule 7, libsignal is imported only inside `:core:crypto`, no feature imports another feature's `impl` packages, `api` packages import no `impl` packages, ViewModels do not import data-layer packages, use cases reside in `domain` packages and expose a single public `operator fun invoke`, mappers are injected classes, and field injection is limited to Android entry points.

**Observability.** The server emits only aggregate counters (connections, enqueue rate, queue depth, error codes). No identifiers or payload fields are logged. The counters are HTTP responses by scope (`challenge`, `register`, `login`, `bundle`, `send`, `keys`, `certificate`, `socket`, `health`, `metrics`, `other`) and status code; `PUT /v1/keys/delivery` is counted under `keys`. Other counters cover socket connections opened, messages handed to sockets, invalid frames, messages purged, Redis publish failures and queue overflows, plus the gauges queue depth, active connections, and Redis subscriber connectivity. PostgreSQL-backed instances also expose the label-free Hikari gauges `valence_hikari_connections_active`, `valence_hikari_connections_idle`, `valence_hikari_connections_total`, `valence_hikari_connections_max`, and `valence_hikari_threads_awaiting_connection`, plus the counters `valence_hikari_connection_acquire_attempts_total`, `valence_hikari_connection_acquire_nanos_total` (nanoseconds), and `valence_hikari_connection_timeouts_total`. The scopes are a fixed list; `/ready` is counted under `health`, so cardinality is bounded and no path, mailbox ID, key, or token ever appears. `GET /metrics` exposes them in the Prometheus text format. It exists only when `VALENCE_METRICS_TOKEN` is set, and it requires that token as a bearer token. Client logging is compiled out in release builds for all `:core:crypto` and `:core:data` packages.

**Versioning and migration.** Wire bodies carry `v`. The server supports N and N-1. The network boundary validates the raw JSON `v` as an integer in `1..2` before DTO decoding; it does not rely on serialization coercion/defaults. Room schema version 2 adds singleton `registration_id`; version 3 adds `account_state` and monotonic counters; version 7 adds the singleton `user_preferences` table. Its defaults are no nickname, dynamic color enabled, Electric Indigo accent, system theme, app lock disabled, and immediate lock timeout. Migration `6 → 7` initializes the singleton row, schemas are exported, and every migration is covered by `MigrationTestHelper`. Session records carry `record_version` for forward-compatible deserialisation.

**Local key protection.** The 32-byte SQLCipher passphrase is generated randomly, wrapped by Android Keystore AES-256-GCM, and stored with its IV in `noBackupFilesDir`. The async database opener takes ownership of a fresh mutable passphrase array, opens SQLCipher eagerly on `DispatcherProvider.io`, and zeroes that array after terminal close or any open failure. `:app` disables backup; the wrapped passphrase file is not included in device or cloud backup.

**Trust-root pinning.** Release builds require the Gradle property `valenceTrustRootPublicKey`, containing the Base64-encoded serialized Signal EC public key. Release tasks reject a missing or malformed value; there is no release placeholder. Debug builds may omit it during development, in which case certificate validation fails explicitly at runtime. Tests provide ceremony-generated trust roots through the `TrustRootProvider` interface.

**HTTP transport.** The Android client uses OkHttp 5.5.1 under the project's AGPL-3.0-compatible dependency policy; MockWebServer 5.5.1 is test-only. Release builds require an HTTPS `valenceApiBaseUrl`; cleartext is disabled by the main manifest. Debug builds may use the emulator's local host through a debug-only network security configuration. Optional SPKI pins are configured in the app and consumed inside `:core:network`. The anonymous and authenticated executors are structurally separate so a JWT cannot reach send or prekey-fetch requests.

**Supply chain.** Dependencies are pinned through version catalogs. The server and Android builds enforce Gradle dependency verification using reviewed SHA-256 checksums. Android verification metadata is stored in `android/gradle/verification-metadata.xml`; Gradle applies strict verification to resolved artifacts during local builds and CI, failing when an artifact is unverified or its checksum differs. Update the metadata only by regenerating it for the intended dependency set and reviewing the resulting checksums against trusted sources. libsignal is the highest-risk dependency: both the Android and server builds pin it to the exact version 0.109.3, its official archives are inspected, desktop native libraries are excluded from the APK, and upgrades happen only through a reviewed pull request that includes a reading of its changelog. The Android archive contains Android ABI `libsignal_jni.so` libraries and `libsignal_jni_testing.so`; the JVM archive contains desktop native libraries that must not be packaged in the APK. `libsignal-android` requires core library desugaring; the app enables it with `com.android.tools:desugar_jdk_libs:2.1.5`. libsignal is published for Signal's own use and its use outside Signal is not supported upstream. Valence contains that risk by confining it behind the `:core:crypto` interfaces.

**libsignal distribution.** libsignal is taken only from Signal's own Maven repository, `https://build-artifacts.signal.org/libraries/maven/`, because Maven Central ends at version 0.86.5 (November 2025). The build restricts that repository to the `org.signal` group, and third-party republications of libsignal are never used. The official `libsignal-client` and `libsignal-server` artifacts bundle native libraries for x86_64 Debian-flavoured Linux, Windows x86_64, and macOS (x86_64 and arm64). The server therefore runs on x86_64 glibc Linux, not on Alpine and not on ARM64, unless libsignal is built from source. The server pins `org.signal:libsignal-server` 0.109.3.

**Deployment.** The server runs on x86_64 Linux with glibc, as libsignal requires, in a container built from `server/Dockerfile` with the repository root as the build context. Configuration is by environment variables: `PORT`, `VALENCE_DATABASE_URL`, `VALENCE_DATABASE_USER`, `VALENCE_DATABASE_PASSWORD`, `VALENCE_DB_MAX_CONNECTIONS` (default 10), `VALENCE_DB_AUTO_MIGRATE` (default true), `VALENCE_SHUTDOWN_DRAIN_MS` (default 0, maximum 60,000), optional `VALENCE_REDIS_URL` and `VALENCE_REDIS_CHANNEL_PREFIX`, `VALENCE_CHALLENGE_KEY`, `VALENCE_TOKEN_KEY`, `VALENCE_SERVER_CERTIFICATE`, `VALENCE_CERTIFICATE_KEY`, and optionally `VALENCE_TRUST_PROXY_HEADERS` and `VALENCE_METRICS_TOKEN`. Redis 8 is used under its AGPLv3 licensing option for Pub/Sub signalling only. Redis is optional at startup; `/ready` validates PostgreSQL and returns 503 during shutdown drain, and Redis disconnection is reported as degraded notification service while polling preserves delivery. Redis is reachable only over a private network, uses ACL-limited credentials, enables TLS when crossing a trust boundary, and exposes no public port. When Redis is configured, `VALENCE_REDIS_CHANNEL_PREFIX` is required and isolates channels by environment. At startup, the server validates database connectivity and runs Flyway migrations automatically unless `VALENCE_DB_AUTO_MIGRATE=false`. During rollout, apply additive migrations first and do not rely on generation fencing or enable multi-instance traffic until every node runs the fencing-capable version. The total PostgreSQL connection budget is the per-instance Hikari maximum multiplied by the number of server instances, plus operational headroom. The health endpoint (`/health`) reports process liveness; the readiness endpoint (`/ready`) validates database connectivity outside shutdown. The key ceremony has three commands, `generateTrustRoot`, `generateServerKey`, and `signServerCertificate`, so that the trust root private key is only ever used on an offline machine. A fourth command, `generateCertificateKeys`, prints every key at once for development and must not be used for production. A continuous integration job builds the image and checks that the container starts, loads libsignal, and answers its health, readiness, challenge, and authentication endpoints. `docs/OPERATIONS.md` is the runbook.

**Licensing.** libsignal is licensed under AGPL-3.0. Valence must therefore be distributed under AGPL-3.0 or a licence that is compatible with it for the combined work. The server component that links libsignal falls under AGPL's network-use clause, which is satisfied by publishing its source. `com.android.tools:desugar_jdk_libs:2.1.5` is licensed under GPL-2.0 with the Classpath Exception. SQLCipher Android Community Edition is BSD-3-Clause and requires its attribution notice in user-accessible app licensing/about materials; track the app notice before release. See section 6.

---

## 6. Open Decisions

| Decision | Options | Status and recommendation |
|---|---|---|
| Crypto library | libsignal vs. Tink with a custom ratchet vs. Olm/vodozemac | **Decided: libsignal.** See Appendix A. |
| Project licence | AGPL-3.0 vs. other | **Decided: AGPL-3.0.** libsignal is AGPL-3.0, so the combined work must be distributed under a compatible licence. |
| Unseal API split | Pinned libsignal exposes unsealing separately from session decryption, or it does not | **Verified for 0.109.3:** public `SealedSessionCipher.decrypt` combines certificate validation, outer unsealing, and session decryption. The inbound pipeline uses K = 1 until a public split API is available. |
| Kyber prekeys | Last-resort only vs. one-time plus last-resort | **Decided: one-time plus last-resort before public release.** Bundles contain one signed Kyber key: the oldest available one-time key, falling back to last-resort. One-time Kyber keys are identity-signed; each prekey kind has its defined ID namespace (3.1). |
| Certificate trust root | Where the pinned trust root comes from and how it rotates | **Decided.** The trust root key pair is generated offline. The public key is shipped in the app through the `valenceTrustRootPublicKey` Gradle property; release tasks fail if it is missing or malformed, and debug/test builds may supply an override. The private key never reaches the server. The server holds a server certificate signed by the trust root and the matching signing key (see 1.6). Rotating the server key needs no app update, and rotating the trust root needs an app update. |
| Delivery key rotation | How a leaked key is replaced and redistributed | **Decided and implemented for v1.1.1:** JWT-authenticated `PUT /v1/keys/delivery` immediately replaces the stored hash, with no grace window. After `204`, encrypted generation-numbered notices are queued for non-blocked contacts, retried for 30 days, and processed without visible chat rows. Blocked contacts are cut off and do not receive notices. |
| Multi-device | Per-device sessions (Signal model) vs. single device | Single device in v1 (a fixed device id); schema keyed by `contact_id` extends to `(contact_id, device_id)` |
| Group messaging | Pairwise fan-out vs. sender keys | Out of scope for v1; libsignal provides sender keys for a later version |
| Inbox store | PostgreSQL vs. Redis Streams | **Decided: PostgreSQL 17.** PostgreSQL with HikariCP and Flyway serves as the durable store for mailboxes, keys, inboxes, and socket generations; Redis 8 Pub/Sub is only a cross-node notification optimization. |
| Attachments | Encrypted blob store with client-held keys | **Decided for v1.1.5.** AES-256-GCM attachment ciphertext is relayed by capability without account credentials; the key and metadata are carried in the encrypted message. Blob IDs correlate upload and retrieval at the server, so this is not traffic-analysis-resistant. See 1.1, 1.6, 1.7, and 3.1. |
| Registration abuse control | How to limit mass registration | Per-IP rate limits first. Proof-of-work can be added later because the challenge format can carry a puzzle. |
| One-time prekey drain | A holder of a delivery key can exhaust a mailbox's one-time prekeys by fetching bundles repeatedly | Mitigated by a per-recipient limit on bundle fetches, 10 burst and one every 10 seconds (see 4.1), but not eliminated. The bundle degrades gracefully to the signed and Kyber prekeys when the one-time prekeys run out. |
| Unknown frame types | Ignore vs. close the connection when a frame `type` is not recognised | The server answers an unknown or invalid client frame with an `error` frame (`INVALID_FRAME`). Fallback decoding of unknown server frames is implemented in `protocol/`; runtime WebSocket consumer wiring remains pending the `:core:network` transport. |
| Plaintext structure location | `protocol/` vs. a client-only module | **Decided and implemented:** the contract and golden fixtures live in `protocol/`; the `:core:model` codec port is implemented by `:core:network`, preserving rule 6 of section 2.3. |
| Background push wake-ups | FCM, UnifiedPush, persistent foreground socket, or separate build flavor | **Decided for v1.1.4b.** Use a 15-minute WorkManager sync plus a network-recovery pull, with an opt-in `remoteMessaging` foreground service for a persistent socket. No push vendor SDK or Google Play Services is used. |

---

## Appendix A: Decision Record, Crypto Library

**Requirement.** Strong, audited end-to-end encryption with the least change to the existing structure and no Valence-written cryptographic code (principle 2).

**Chosen: libsignal** (Signal's Rust core with Java/Android bindings).

- It is the reference implementation of the protocol Valence was already modelled on, and it provides PQXDH, the Double Ratchet, Sealed Sender, sender certificates, safety numbers, and Kyber prekeys.
- The existing structure absorbs it with little change. `:core:crypto` already hides the library behind interfaces, the schema already stores identity keys, prekeys, and a serialised per-contact session blob, and the signed-prekey registration flow stays as designed.
- The adjustments it requires are all removals of custom design: no custom key-derivation constants, no custom AEAD parameters, no custom ratchet header, and no skipped-key table.

**Costs and risks.**

- AGPL-3.0 licensing (section 5).
- Upstream states that use outside Signal is unsupported, so the API can change between releases. Mitigated by exact pinning and confinement to `:core:crypto`.
- Sealed Sender needs a server-issued certificate chain, which adds one authenticated endpoint and a trust root to manage.

**Rejected.**

- Tink or libsodium with a hand-built ratchet: violates principle 2, and the ratchet and handshake are the parts that are hardest to get right.
- Olm/vodozemac (Apache-2.0): audited and actively used, but it implements Matrix's protocol (a triple Diffie-Hellman handshake without signed-prekey bundles and without Sealed Sender), so the registration flow and sender-anonymity design would change substantially. No standalone Kotlin binding was confirmed. It is the fallback if AGPL-3.0 turns out to be unacceptable, at the cost of redesigning sections 1.2 to 1.6.

---

## Appendix B: Changes from v1.0

- Cryptography delegated to libsignal: removed the custom X3DH formulas, HKDF constants, AES-GCM nonce scheme, and message header. Added Kyber prekeys (PQXDH).
- Sealed Sender redefined as a two-layer envelope with server-issued sender certificates, applied from the first message. The inbound pipeline gained an unseal stage before sharding.
- Sends moved from the authenticated WebSocket to anonymous HTTPS authorised by a delivery key, because a JWT on the send path would identify the sender. `message.send` and `message.ack` are replaced by `POST /v1/messages/{to}`.
- Added `GET /v1/sender-certificate` and delivery-key-authorised prekey fetch.
- Safety numbers use libsignal's fingerprint generator, which fixes the missing canonical ordering of the two identities.
- Repository layout corrected to the monorepo (`protocol/`, `android/`, `server/`, `docs/`). `protocol/` is a standalone build included by both sides. Wire DTOs are defined only there.
- Rule 1 of the dependency rules now allows `impl → other:api`. `AuthState` and `AuthSessionObserver` both live in `auth:api`.
- Domain packages may import `javax.inject.Inject` and nothing else from injection frameworks. Source-level rules are enforced with Konsist alongside the Gradle graph check.
- Schema: `ratchet_session` and `skipped_message_key` replaced by `signal_session`. Added `kyber_prekey`, `delivery_key`, `sender_certificate`, and `contact.delivery_key`. `server_seq` is now set only on inbound rows (the previous design could collide the sender's and the recipient's sequences in one unique index). `outbox.envelope_blob` is nullable until encrypted. The sender mailbox ID is no longer repeated inside the plaintext.
- Fixed the cross-reference from the schema to the atomic-persistence description (4.3, previously cited as 4.4).

## Appendix C: Changes from v1.1

- Dependency rules restated as a per-module allowlist enforced by `checkModuleGraph`: any dependency not listed fails, and a module without a rule fails.
- Rules 1 and 5 merged: only `:app` may depend on an `impl` module.
- Features may not depend on `:core:data`, so they see repository interfaces only and never implementations.
- Core layering made explicit: `crypto`, `database`, and `network` depend only on `model` and `common`, and never on each other or on `data`.
- `:core:model`, `:core:common`, and feature `api` modules are restricted to Kotlin and kotlinx libraries.
- Domain packages may additionally import feature `api` types and their own `domain` package tree.
- Konsist rules added for use cases (domain package, single `operator fun invoke`), injected mappers, and field injection limited to Android entry points.
- Project licence decided: AGPL-3.0.

## Appendix D: Changes from v1.2

- Section 3.1 gains field semantics: timestamp units, the optional `ttlSeconds` with a 30-day default and cap, inclusive `upToServerSeq`, exclusive `afterServerSeq`, and the handling of error codes.
- Prekey ids are specified: client-assigned, persisted per-kind counters, never reused, positive 32-bit integers, separate namespaces per kind, opaque to the server.
- Four open decisions added: registration challenge, prekey management API, unknown frame types, and the location of the plaintext structure.

## Appendix E: Changes from v1.3

- Added section 2.6, the server structure: `routes`, `domain`, `store`, and `crypto` layers with import rules, a dependency allowlist, and a logging tripwire that backs the blind-router contract.

## Appendix F: Changes from v1.4

- Registration is now a challenge-response flow. A stateless challenge endpoint (`POST /v1/auth/challenge`) issues a 56-byte MAC-protected challenge that lives 60 seconds, and `POST /v1/register` carries a proof signed over a length-prefixed message with a purpose tag.
- Refresh tokens are removed. A client logs in again by signing a fresh challenge (`POST /v1/auth/token`). Access tokens are one-hour JWTs.
- Key management endpoints added under `/v1/keys/`: status, replace signed prekeys, and upload one-time prekeys. Rotated private prekeys are kept for 30 days.
- Open decisions: the registration challenge and prekey management API are resolved, and registration abuse control is added.

## Appendix G: Changes from v1.5

- A prekey `sig` is specified as a signature over the exact serialised `pub` bytes, including the key type byte.
- The libsignal distribution policy is recorded: Signal's own Maven repository restricted to the `org.signal` group, no third-party republications, the supported native platforms, and the resulting server platform constraint.
- The server pins `org.signal:libsignal-server` 0.106.0 and confines it to adapters in the `crypto` layer.

## Appendix H: Changes from v1.6

- The registration checks run structural validation (ids, counts, key sizes, key parsing) before signature verification, and a challenge of the wrong length is a malformed body.
- Access tokens are signed with HMAC-SHA256 under a key separate from the challenge key, and the server refuses to start if the two keys are identical.
- The server domain layer may import `SignedMessages` from `protocol/` and `java.nio.ByteBuffer`. Protocol DTOs remain forbidden there.
- Registration requires 1 to 100 one-time prekeys with unique positive ids. The mailbox ID alphabet is specified.
- libsignal joins the server's dependency allowlist.

## Appendix I: Changes from v1.7

- The login checks are specified in order: structure, then challenge, then mailbox and signature. The identity key is taken from the stored mailbox, an unknown mailbox and an invalid signature are indistinguishable by response, and the unequalised response time is documented.

## Appendix J: Changes from v1.8

- Access token verification is specified: bearer presentation, `HS256` only, constant-time signature comparison, expiry check, and `401` without a body for any failure.
- The key management endpoints get their status codes: `401` for authentication failures, `409` for ids that already exist, `400` for malformed batches and for uploads beyond the stored limit, `204` for a signed prekey replacement, and `200` with the key status body for a one-time prekey upload.

## Appendix K: Changes from v1.9

- The bundle fetch rules are specified: delivery key authorisation without a token, indistinguishable `401` responses with equal hashing work, atomic consumption of the oldest one-time prekey only after the check passes, and signed and Kyber prekeys never consumed.
- Open decision added: one-time prekey drain by holders of a delivery key.

## Appendix L: Changes from v1.10

- The send rules are specified in order: a 96 KiB body limit enforced before parsing, `400` for malformed bodies, the shared `401` for delivery key failures, `400` or `413` for envelope and TTL violations, and `429` with `Retry-After` when a mailbox holds 1,000 unexpired messages.

## Appendix M: Changes from v1.11

- The receive socket is specified: path, bearer presentation, the rule that nothing is pushed before `sync.resume`, invalid frames answered with `INVALID_FRAME`, the 4 KiB client frame limit, close codes 1009 and 4000, and ping and idle timeouts.
- Section 4.1 replaces the per-connection outbound channel, its capacity, and the 5 second overflow rule with a pull design: a conflated wake-up signal per connection and a pump that reads batches from the inbox after its cursor. Order, duplicates, and gaps follow from the cursor, and the sender never waits for a connection.
- `delivery.confirm` is clamped to the highest sequence number sent on the connection.
- The error code `INVALID_FRAME` is added.

## Appendix N: Changes from v1.12

- The sender certificate is specified: libsignal's format, the UUID form of the mailbox ID as sender identifier, device id 1, a 24 hour expiry, the three level chain from an offline trust root through a server certificate, the two configuration variables, the startup consistency check, and the rotation rules. The trust root decision is closed.
- The mailbox ID is canonical: its last character encodes two zero padding bits, so every mailbox ID maps to exactly one UUID and back.
- The server `crypto` layer may use pure helpers of `protocol`.
- The safety number section states that the server never computes or sees safety numbers.

## Appendix O: Changes from v1.13

- Rate limiting is specified: token buckets per client address, per recipient mailbox, and per WebSocket connection, with the numbers, the `429` and `RATE_LIMITED` responses, the rule that mailbox buckets are charged only after delivery key authorisation, and the proxy header rule.
- Expired messages are purged by a background job every 5 minutes.
- The server domain layer may use `ConcurrentHashMap`.
- The one-time prekey drain is mitigated by a per-recipient fetch limit.

## Appendix P: Changes from v1.14

- Graceful shutdown is specified as closing every socket with code 1001 when the application starts to stop, and refusing new sockets with the same code.
- The observability counters and gauges are enumerated, with a fixed scope list so that no identifiers can appear, and the token protected `GET /metrics` endpoint is specified.
- The deployment requirements, the configuration variables, and the three production key ceremony commands are recorded, with a development only shortcut, and a continuous integration job that builds and smoke tests the container image.

## Appendix Q: Changes from v1.15

- PostgreSQL 17 is selected as the durable store for mailboxes, public keys, and inbox messages, with HikariCP and Flyway. Redis remains reserved for cross-node fan-out signalling.
- The schema adds a durable per-mailbox server sequence and an insertion sequence for deterministic FIFO one-time prekey consumption.
- Mailbox and inbox persistence interfaces are suspend functions. Database work runs on a bounded dispatcher sized to the HikariCP connection pool.
- Message enqueueing, one-time prekey consumption, and signed/Kyber prekey replacement are specified as atomic database transactions, including quota enforcement without advancing the message sequence on rejection.
- PostgreSQL startup configuration, automatic migrations, database readiness, and PostgreSQL 17 integration testing are specified.

## Appendix R: Changes from v1.16

- Cross-node delivery uses one environment-prefixed Redis 8 Pub/Sub channel as a notification optimization; PostgreSQL remains authoritative and idle sockets poll for recovery.
- Per-mailbox socket generations are stored separately from the mailbox row. Connect advances the generation; confirms lock and check the same state row before deleting messages.
- Supersession notices are hints verified against PostgreSQL. Stale sockets do not confirm unacknowledged messages, which remain available for replay by the replacement connection.
- Expiry purging is coordinated with a non-blocking PostgreSQL transaction-level advisory lock.
- Redis startup and connectivity are optional for message correctness; deployment security, connection budgeting, mixed-version rollout, and Redis 8 AGPLv3 use are recorded.

## Appendix S: Baseline Multi-Instance Load Harness

- Added an opt-in load/soak environment with two Ktor instances, HAProxy, PostgreSQL 17, Redis 8, and containerized k6.
- The harness exercises soak, graceful shutdown, Redis outage recovery, socket-generation fencing, quota behavior, expiry-purge coordination, and WebSocket memory calibration without changing application modules.

## Appendix T: Server Drain and Hikari Observability

- Added bounded shutdown draining and readiness behavior, with active/idle/total/max Hikari gauges, waiting-thread gauges, acquisition counters, and timeout counters.
- Metrics remain aggregate and label-bounded; no mailbox identifiers, credentials, or message content are exposed.

## Appendix U: Kyber One-Time Prekeys and Wire Version 2

- Added signed one-time Kyber prekeys, one-time consumption with last-resort fallback, and protocol version 2 DTOs and golden fixtures.
- Kyber IDs share a namespace with the last-resort key; consumed one-time keys are removed only in the same transaction that stores the inbound message and updated session.

## Appendix V: Delivery-Key Rotation

- Added authenticated `PUT /v1/keys/delivery` with idempotent replacement of the stored delivery-key hash.
- Bundle fetch and anonymous send validate the key under the same mailbox lock as their state changes, so an old key cannot consume prekeys or enqueue messages after rotation commits.
- Contact notification remains an encrypted client-message responsibility.

## Appendix W: Android Slices 1–4b

- Added the Android multi-module foundation and architecture enforcement, then introduced libsignal-backed crypto ports and Android Keystore wrapping behind `:core:crypto`.
- Added SQLCipher persistence, Room-backed operation-scoped Signal state snapshots, atomic message/session/outbox commits, passphrase ownership and zeroization, and release trust-root configuration.
- Desktop libsignal native resources are excluded from the APK; protocol and server builds remain independent of Android implementations.

## Appendix X: Android Slice 5 Auth, Networking, and Key Lifecycle

- Added OkHttp-based authenticated and anonymous API pipelines, release HTTPS validation, optional certificate pinning, raw wire-version validation, and golden-fixture/HTTP credential-separation tests.
- Added core-model authentication contracts, auth feature state/use cases, one-hour in-memory JWT refresh, registration recovery, sender-certificate validation, prekey replenishment and rotation, and delivery-key rotation persistence.
- Room schema version 3 persists mailbox/registration state, pending delivery-key candidates, and monotonic per-namespace prekey ID counters; migration `2 → 3` seeds the counters from existing records.
- `:core:data` implements repository orchestration without depending on `:features:auth:api`; `:core:network` alone maps protocol DTOs, and features cannot import network or data infrastructure.

## Appendix Y: Android Slice 6 Contacts, PQXDH Sessions, and Key Verification

- Added canonical `valence://invite/v1` contact invites, lazy contact/conversation creation, anonymous delivery-key-authenticated prekey fetches, and typed stale-key/rate-limit outcomes.
- Prekey responses map to libsignal bundles with `registrationId = 0` and `deviceId = 1`, matching the v1 response contract; libsignal uses the recipient's local registration ID when processing the incoming prekey message.
- Added Room schema version 4 with nullable pinned and pending identity keys, explicit TOFU/verified/changed states, and a `3 → 4` migration that preserves sessions and conversation/message/outbox data.
- Bundle signatures are validated before trust changes. Changed identities block session setup until the user confirms; safety numbers can be computed against the pending identity, and confirmation atomically removes the stale session.
- Safety verification uses libsignal's 5,200-iteration numeric fingerprint and stores SHA-256 of the scannable fingerprint only for verified contacts.

## Appendix Z: Android Slice 7 Outbound Messaging

- Added contact-scoped enqueueing with atomic lazy conversation creation and an outbox row that remains unsealed until dispatch.
- Added schema version 5: delivery-key revisions, a unique conversation-per-contact index, and the `PAUSED_IDENTITY_CHANGED` outbox state, with migration `4 → 5`.
- The shared foreground/WorkManager drain coordinator serializes by contact with session setup, calls `SealedSender.seal` once, and commits the advanced session and envelope atomically.
- Anonymous sends enforce the 64 KiB envelope limit, use a 30-day TTL and no JWT, and validate response versions. Retries reuse persisted ciphertext with bounded jittered backoff; delivery-key 401 handling is revision-guarded and changed identities pause queued sends.
- WorkManager schedules connected-only retries without placing credentials or message content in WorkData. Encrypted delivery-key rotation notices remain outside this slice.

## Appendix AA: Android Slice 8 Inbound Delivery

- Added the authenticated `/v1/socket` transport with one JWT refresh retry, raw-version validation, `sync.resume`, unknown-server-frame ignoring, full-jitter reconnect backoff, and application-scoped connection state.
- Slice 8 uses sequential `K = 1` inbound processing because libsignal 0.108.7 exposes certificate validation, outer Sealed Sender opening, and inner ratchet decryption through one `SealedSessionCipher.decrypt` call. Certificate validation uses `serverTs`, so offline delivery remains valid for inbox messages accepted within the certificate and 30-day TTL windows.
- Added operation snapshots for lazy key unwrapping, shared per-contact locks, and `session_revision` CAS conflict retry. Room commits advanced sessions, consumed EC/one-time-Kyber deletions, trust transitions, messages, conversations, dispositions, and the contiguous sync cursor in one transaction.
- Added schema version 6 with `session_revision`, durable sequence dispositions, and bounded quarantine. Quarantine stores at most 200 envelopes, 100 per sender, 64 KiB per envelope, and 30 days; invalid certificates are never quarantined. Replays occur after identity confirmation or matching invite import.
- Contiguous confirmation never crosses an unresolved server sequence. Duplicate `messageId`, duplicate ratchet messages, post-decrypt plaintext rejection, and verified identity changes preserve durable session/key effects or quarantine state without advancing a lower-gap watermark.

## Appendix BB: Android Slice 9c UI Integration and Navigation

- Added `:features:settings:api` and `:features:settings:impl`; Settings reads and updates typed preferences through `PreferencesRepository` and obtains the current invite through `OwnInviteRepository`.
- Room schema version 7 stores one `user_preferences` row with nickname, dynamic-color preference, accent key, theme mode, app-lock state, and lock timeout. Migration `6 → 7` inserts defaults and the version 7 schema is exported.
- `:app` provides the root `NavHost`, observes `AuthSessionObserver` to select onboarding or chat list, and connects feature API navigation contracts for conversation, contact import, and Settings routes. The root owns route transitions and back-stack behavior.
- `ValenceTheme` observes preferences so theme mode, dynamic color, and manual accent changes apply across the app. Settings also supports a device-credential/biometric app lock, invite QR/link sharing, and an about/license sheet.
- Delivery-key rotation is available in Settings through the existing authenticated repository path. The current implementation has no encrypted contact rotation notice, so confirmed rotation immediately invalidates old invites and each contact must re-import the new invite until v1.1 adds those notices.
- Added adaptive launcher icons with a monochrome themed-icon layer. Settings appearance states and navigation motion are covered by visual snapshots and opt-in Roborazzi video recordings.

## Appendix CC: Android App Lock and Device Authentication

- App Lock is an operating-system UI access gate only. It overlays the retained navigation host and does not require user authentication for Keystore-backed cryptographic operations; Keystore keys remain usable by background work.
- Initial UI rendering waits for both persisted user preferences and authentication state. Preference-load failures remain on a neutral retry screen rather than defaulting to an unlocked state. An enabled lock starts locked after process initialization.
- The process lifecycle records foreground departure with an elapsed-realtime clock. On return, zero minutes locks immediately, while nonzero timeouts lock at or beyond their configured elapsed boundary. A system authentication prompt's own lifecycle transition is excluded until its terminal callback.
- Enabling App Lock preserves the current foreground session while protecting subsequent background returns. Disabling App Lock immediately clears the gate. `FLAG_SECURE` is applied while enabled to prevent Recents/task-switcher previews from exposing app content.
- API 30 and newer use the combined strong-biometric/device-credential prompt; API 26–29 use the compatible device-credential prompt path. If device authentication is removed or unavailable, the gate stays locked and offers Android security settings as recovery; it never silently disables App Lock or bypasses authentication.

## Appendix CD: Android Chat Actions, Blocking, and UI Polish

- Added Room schema version 8 with `contact.blocked`, local blocked-contact management, blocked-send rejection, and inbound silent settlement that preserves ratchet and consumed-prekey state without retaining message content or identity-change alerts. Local blocking does not prevent the relay from accepting messages; a delivery-key rotation is required for a server-side cutoff until encrypted rotation notices are introduced in v1.1.
- Added chat pin/mute/block/delete actions, conversation overflow actions, optional contact removal on deletion, Settings unblock recovery, and local unread clearing when a conversation is viewed.
- Updated the App Lock timeout selector, Invite QR logo tile and saturated finder eyes, Light-mode system-bar icon contrast, ReplyBar motion, and Chat List empty-pinned and connection-tooltip presentation.
- Added the Room `7 → 8` migration and regression coverage for blocking/outbox cleanup, contact-preserving conversation deletion, and unread/message read-state updates.

## Appendix CE: Android v1.0 Release Readiness, R8 Shrinking, and Supply-Chain Verification

- Enabled release code shrinking and resource shrinking for `:app`, with focused keep rules for libsignal JNI, SQLCipher, Room, serialization, CameraX, and ZXing.
- Added reviewed SHA-256 Gradle dependency verification metadata for Android and enforced strict dependency verification in CI.
- Expanded the user-accessible Settings license sheet with explicit component notices and the required SQLCipher and libyuv attribution text.

## Appendix CF: Android Contacts, Two-Tab Navigation, and Message Actions

- Added `:features:contacts:api` and `:features:contacts:impl`, with the app-owned root navigation shell exposing Chats and Contacts and the shared Add Contact FAB, unread-count badge, scrim, and bottom-bar visibility rules.
- Added Room schema version 9 with `contact.favorite`, independent from conversation pinning. The directory observes non-blocked contacts reactively and joins optional conversation mute state without requiring a conversation row.
- Added local message deletion for the conversation timeline. Deletion cascades pending or failed outbox rows, recalculates the last message and timestamp, decrements unread only for unread inbound messages, and leaves Signal sessions and sync state untouched.

## Appendix CG: Android In-App Safety-Number QR Scanning

- Added CameraX 1.7.0 and ZXing 3.5.4 scanning inside `SafetyNumberSheet`, with Show Code and Scan Code modes, permission fallback, torch control, mismatch and invalid-format outcomes, haptic confirmation, and motion feedback.
- Added a libsignal-backed safety QR verifier that accepts only `VALENCE-SN:v1:<unpaddedBase64>` and uses `ScannableFingerprint.compareTo(byte[])` for bidirectional match validation.
- Added shared per-contact lock verification for `TOFU`, `VERIFIED`, and `CHANGED` contacts. Match commits the verified trust state and SHA-256 hash atomically; mismatch and invalid payloads perform no database writes.

## Appendix CH: Android Encrypted Delivery-Key Rotation Notices

- Added generation-numbered `delivery_key_rotation` controls to the existing padded plaintext contract. The client fans out notices only after the server confirms the immediate delivery-key replacement; the server continues to handle only opaque envelopes.
- Added Room schema version 10 with accepted and pending delivery-key generations and a dedicated `control_outbox` independent of visible messages and conversations. Sealing atomically stores the exact envelope and advances the session while clearing the local plaintext payload.
- Added control-only PQXDH setup for pending-TOFU contacts, durable 30-day retries, blocked-contact cutoff and queue deletion, and atomic recipient application with generation ordering and paused-outbox resumption.
- Identity confirmation replaces a paused rotation control with a fresh current-key notice atomically, only when an unexpired paused rotation control exists and the contact is not blocked.
- Invite links carry an optional accepted generation.

## Appendix CI: Android Encrypted Peer-to-Peer Delivery Receipts

- Added automatic receipt controls for newly committed inbound messages, batched after a 250 ms debounce and capped at 100 distinct message IDs per payload.
- Receipt creation excludes controls, blocked contacts, duplicates, and uncommitted quarantine entries; successful quarantined-message replay queues a receipt atomically with visible-message persistence.
- Receipt controls travel inside the existing Double Ratchet and Sealed Sender envelope. Their receiver atomically promotes matching outbound `SENT` messages to `DELIVERED`, without regressing other statuses, creating chat rows, changing unread counts, or replying with another receipt.
- The conversation timeline observes Room message flows and renders `DELIVERED` using the primary double-check status indicator. The relay learns neither the acknowledged message IDs nor which peer generated the receipt.

## Appendix CJ: Android Message Requests

- Added Room schema version 11 with nullable contact delivery keys, bounded encrypted request staging, and mailbox-keyed wrapped pending sessions. The `10 → 11` migration preserves existing contact and conversation state.
- Unknown profiled messages stage their verified identity, ratchet session, consumed one-time prekeys, envelope, and decoded preview atomically. Unknown controls are rejected; unprofiled messages retain the invite-import quarantine flow.
- Added Message Requests list/detail UI with localized privacy guidance and Accept, Decline, and Block actions. Accept transfers the pending session and messages into the visible conversation and enqueues receipts in one transaction; Decline retains pending ratchet state; Block removes it.
- Outbound non-control payloads include the local sanitized display name and current delivery-key generation when available. Sender profile contents remain protected by end-to-end encryption and are never visible to the relay.

## Appendix CK: Android Local Tray Notifications and Privacy

- Added Room schema version 12 with a hidden-by-default notification content preference and a durable outbox inserted atomically only for newly committed, eligible inbound messages.
- Added local notification coalescing, mute-expiry checks using `muted_until > now`, active-conversation suppression, read/foreground cancellation, and Android notification-permission handling without affecting Room messages or unread counts.
- Added user-selectable hidden or full notification content. Both modes use a generic Android public version, and notification intents contain only a contact ID and pass through the existing App Lock gate.
- Deferred all push-vendor integration and background wake-ups to the separate v1.1.4b design.

## Appendix CL: libsignal 0.109.3 Upgrade

- Updated the Android and server libsignal pins to 0.109.3; the license remains AGPL-3.0.
- Re-verified the pinned `SealedSessionCipher.decrypt` behavior, so certificate validation, outer unsealing, and session decryption remain one operation and inbound processing remains K = 1.
- Recorded libsignal's Kyber1024 public-key modulus validation. The release notes also add the typed `AuthDevicesService.changeDevicePassword()` API, which Valence does not use.

## Appendix CM: Android Background Sync and Optional Remote Messaging

- Added the `sync.caught_up` replay-barrier frame without changing the protocol version, and Room schema version 13 with an opt-in persistent-delivery preference defaulting off.
- Consolidated foreground, worker, and optional `remoteMessaging` service socket ownership under one lease controller. The bounded worker waits for replay catch-up, flushes durable confirmations, drains outbound work and local notifications, and closes gracefully.
- Added a 15-minute connected-network WorkManager sync, expedited network-recovery pulls, and offline reconnection pause. No push-vendor SDK or Google Play Services dependency is introduced.
- Added the Security & Privacy toggle and localized service status/channel copy.

## Appendix CN: Encrypted Attachments, Voice Memos, and Privacy-Preserving Metadata Stripping

- Specified AES-256-GCM attachment encryption with a fresh 256-bit key, 12-byte IV, 128-bit tag, SHA-256 ciphertext digest verification, and whole-file authentication before plaintext publication.
- Defined optional attachment digest, audio duration, and normalized waveform fields in `AttachmentRef`, preserving decoding of legacy v1/v2 payloads.
- Specified metadata stripping before encryption, including image re-encoding with orientation preserved and sanitized filenames and audio containers.
- Defined unauthenticated blob capability access and its actual privacy boundary: the server does not receive account credentials or mailbox associations, but identical upload/download blob IDs, IP addresses, and timing remain correlatable.

## Appendix CO: Temporary Sessions After Contact Deletion

- Deleting an unblocked contact with a pinned, non-changed identity and an established Signal session atomically transfers the existing wrapped session into the mailbox-keyed pending-session store with the existing 30-day retention.
- The contact, conversation, messages, and contact-owned state are still deleted. No request is created until a later profiled message is successfully decrypted and validated; accepting that request transfers the pending session through the existing flow.
- Blocked contacts, contacts with changed identity, and contacts without an established session do not retain session state. Expired pending sessions are pruned before inbound snapshots load them.
