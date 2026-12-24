# Cast (Chromecast) and Android TV Remote v2

Status: 2026-11-07. **Cast v2 adapter built** (`core/.../adapter/cast/`): volume, mute, play, pause, stop, current app and now-playing, over
TLS 8009 with a trust-on-first-use key pin, backed by a pinned device certificate (device authentication, ADR 0019); devices are found through the mDNS census. Not built: Android TV Remote v2 (remote keys for Google TV),
anything that launches apps or casts media. Not yet tried on a real device (HARDWARE_TEST C1.x).

**Android TV Remote v2 is built too** (`core/.../adapter/androidtv/`, HARDWARE_TEST A1.x): field numbers, framing (varint length), the pairing secret (SHA-256 over the client and TV RSA modulus and exponent plus the last two bytes of the 6-character code; the first digest byte must equal the first code byte), the feature bits and the key codes come from louis49/androidtv-remote (MIT) and tronikos/androidtvremote2 (Apache-2.0), read on 2026-11-07. The client certificate is RSA 2048, self-signed, SHA-256. Both protocols are tier **LS** (local, with a one-time trust step).
Findings come from web search of community sources, not from vendor documentation; Google doesn't publish the protocols.

## Cast v2 (Chromecast, Google TV Streamer, Cast-enabled TVs and speakers)

| Piece | Detail |
|---|---|
| Discovery | mDNS `_googlecast._tcp` (already seen by the census) |
| Transport | TLS on TCP **8009**; messages are a 4-byte big-endian length then a protobuf `CastMessage` |
| Channels | JSON over named namespaces: connection, heartbeat (PING/PONG), receiver (volume, launch/stop apps, status), media |
| Authentication | Optional for senders. The device can prove itself on the `deviceauth` namespace with a signature and a certificate chain to a Google device CA. Official SDKs check it; community senders usually skip it. Patchbay uses it to pin the device certificate (below), not to check Google's chain |
| Local control | Volume, mute, app launch, media play/pause/seek/stop. No cloud needed once the device is on the LAN |

Two things real devices do (compared with pychromecast on 2026-12-24): a media status carries only what changed, so what it leaves out is kept while the media session is the same; and
`CLOSE` from an app means that app ended, while `CLOSE` from the device itself ends the connection.

### Does the certificate rotate? (the question ADR 0005 left open)

- The **TLS leaf certificate on 8009** is per-device and self-issued; I found no report that it rotates in normal operation.
  I can't prove that from public sources, so the first hardware test of a Cast device will show it.
- The **device-auth chain** is a different thing, and it *does* expire: in March 2025 an intermediate CA in the Chromecast chain
  reached its end date (community analysis, fix shipped by firmware update). A sender that **validates** the chain breaks whenever Google's
  CA ages out; a sender that doesn't, doesn't.

### Recommendation (amends ADR 0005, proposed)

- Pin the **SPKI of the TLS leaf** on 8009 with the normal TOFU flow (fingerprint shown at pairing, loud alert on change).
- **Do not validate** the device-auth chain and don't build a Google CA trust store. It would add a dependency on Google's PKI and
  break on CA expiry, while adding nothing the pin doesn't already give us for a LAN device we paired ourselves.
- A leaf-key change shows as TrustChanged and needs a re-pair, as for LG TVs. If hardware tests show Cast leaves rotate often,
  revisit with the user before weakening anything. *Superseded in part by ADR 0019, next section.*

### Device authentication: telling a renewed TLS key from an impostor (ADR 0019)

The 2026-11-18 review (F-H1) found that a Cast receiver's TLS certificate is short-lived by design: the device-auth exchange exists
precisely so a sender can bind a fresh TLS certificate to the device's long-lived device certificate. If the TLS key is renewed, a pure
leaf pin raises a false "Security alert". Whether and how often real devices renew it is still to be seen on hardware (C1.9).

What Patchbay does now:

1. **At pairing**, right after the TLS handshake and before CONNECT, it sends a challenge on `urn:x-cast:com.google.cast.tp.deviceauth`
   (binary payload, field 7): `AuthChallenge { signature_algorithm = RSASSA_PKCS1v15, sender_nonce = 16 random bytes, hash_algorithm = SHA256 }`.
2. The device answers `AuthResponse { signature, client_auth_certificate, intermediate_certificate*, signature_algorithm, sender_nonce, hash_algorithm, crl }`.
   It signs `sender_nonce || DER of the TLS certificate it presented on this connection` (the certificate alone when it leaves the nonce out).
3. Patchbay checks the signature with the device certificate's key against the TLS certificate *it* saw, checks the echoed nonce, requires an
   RSA key of at least 2048 bits, and pins the SHA-256 of the device certificate's public key next to the TLS pin (stored with the pairing,
   encrypted at rest like every pairing). A device that doesn't authenticate still pairs exactly as before, with the TLS pin only.
4. **Later**, if the TLS key differs from the pin, Patchbay opens a second connection and repeats the challenge. The new TLS key is accepted
   only if the reply verifies *and* comes from the pinned device certificate. Anything else, including no answer, is the usual loud,
   sticky TrustChanged. The accepted key is remembered for the rest of the run; diagnostics count these renewals.
5. Supported schemes: PKCS#1 v1.5 with SHA-1 or SHA-256, PSS with SHA-256 (MGF1-SHA-256, 32-byte salt). Others are refused.

Still deliberately **not** done: the chain to Google's device CA, the CRL and the intermediates are ignored. The pins are the trust anchor,
so Google's CA expiry (March 2025) can't break us. The pairing-time fingerprint the user compares is still the TLS key's.

Why this is not a weakening of invariant 5: a new key is accepted only with proof from a key pinned at pairing, on the connection that presented
it. An impostor would need the device certificate's private key, which never leaves the device. A replayed device certificate or signature fails
because the signature covers our nonce and the impostor's own TLS certificate.

## Android TV Remote Protocol v2 (Google TV, Android TV, Chromecast with Google TV)

| Piece | Detail |
|---|---|
| Ports | TLS **6467** for pairing, TLS **6466** for the remote session |
| Pairing | We generate a client certificate and key once. The TV shows a code; the user types it in Patchbay; a hash derived from both certificates and the code proves it. After that the TV accepts only certificates it paired with |
| Session | Protobuf messages: key presses (the remote's buttons), volume, power, app links, and status |
| Trust | Mutual: the TV pins our certificate, and we pin the TV's leaf (TOFU, as above) |
| Storage | Our client private key is a secret: encrypted at rest (invariant 4), never logged |

The protocol is reverse-engineered (the community `androidtv-remote` project descends from a library by louis49). Treat every message from the TV as untrusted.

## Scope when built

- Capabilities: Power (via remote key), Volume/Mute, Media transport, InputSource (as app/HDMI shortcuts), nothing that installs software.
- No casting of the user's own media, no screen mirroring, no microphone. Out of scope without an ADR.

## What I need from you before building

- Which devices: model of the Google TV / Chromecast, and the Cast speakers if any.
- Hardware test of the LG TV and Bambu first: they exercise the same TOFU code, so Cast needs no new trust design.

## Sources

- node-castv2 (protocol overview, device-auth namespace): https://github.com/thibauts/node-castv2
- Chromium `components/cast_channel` (cast_auth_util, `cast_channel.proto`) and Open Screen `cast/common/channel/proto`: the
  device-auth message layout and what is signed. Field numbers are cross-checked against both; the simulator encodes them independently.
- r/Chromecast thread on the March 2025 device-auth certificate expiry (community analysis).
- `androidtv-remote` (npm) and the louis49 original it ports, for the v2 ports and pairing flow.
