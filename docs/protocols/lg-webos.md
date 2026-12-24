# LG webOS (SSAP)

Adapter: `core/src/jvmShared/.../adapter/webos/WebOsAdapter.kt` · Codec: `core/src/commonMain/.../adapter/webos/Ssap.kt`
WebSocket: `core/src/jvmShared/.../net/ws/WebSocketClient.kt` · Simulator: `simulators/.../WebOsSimulator.kt`
Contract tests: `simulators/src/jvmTest/.../WebOsContractTest.kt`

## Sources

- `aiowebostv` 1.0.0 (Apache-2.0), the library Home Assistant uses: registration payload, endpoints,
  hello → system info → register sequence. Read for reference; no code was copied.

## Transport and trust

- **Discovery:** SSDP M-SEARCH with `ST: urn:lge-com:service:webos-second-screen:1`. The TV answers by unicast. The search is sent three times (Wi-Fi multicast is lossy); a TV can also be added by address.
- **Connection:** `wss://<tv>:3001` only. The TV's self-signed key is **pinned on first use** (ADR 0005).
  aiowebostv tries cleartext `ws://:3000` first; **we never do**, so the client key never crosses the LAN
  unencrypted.

## Pairing (two user steps)

1. Patchbay shows the TV's key fingerprint. You tap **Trust**. Nothing is sent before this.
2. `hello` → `register` (`pairingType: PROMPT`, with a minimal permission list). The TV shows a prompt; you
   accept it with the remote.
3. The TV answers `registered` with a `client-key`. The key and the pin are stored encrypted (ADR 0003).
   On later connections some sets answer `registered` without repeating the key; that is a yes.

Later sessions: pinned TLS, then `hello`, then `register` with the stored key. If the TV presents a different
key, the result is `TrustChanged` and the stored key is **not** sent (contract test
`changedTvKeyIsTrustChangedNotSilentlyAccepted`).

## Supported now

| Function | SSAP |
|---|---|
| Power state | `com.webos.service.tvpower/power/getPowerState` (`Active`, `Screen Off` = on) |
| Power off | `system/turnOff` (a set may hang up instead of answering; that counts as done) |
| Power on | Wake-on-LAN magic packet to `255.255.255.255:9` and the TV's IP. The MAC comes from `com.webos.service.connectionmanager/getinfo` (wired first), learned once per session |
| Volume | `audio/getVolume`, `audio/setVolume {volume}` |
| Mute | `audio/setMute {mute}` |
| Inputs | `tv/getExternalInputList`, `tv/switchInput {inputId}` |
| Media keys | `media.controls/play`, `pause`, `stop` |

Polling every 5 s over one reused connection. Exponential back-off, capped at 60 s, when the TV is
unreachable. A TV in standby usually drops the socket.

## Not yet

- Persisting the MAC across restarts, so power-on works before the first connection of a session.
- Toasts, app launching, and push subscriptions instead of polling.
- Real-device verification: firmware differences in volume and power-state shapes are handled per
  aiowebostv, but untested on hardware.
