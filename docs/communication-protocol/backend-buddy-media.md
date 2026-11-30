# Buddy Media Experiment — Backend Contract (as implemented)

This document lists exactly what the chat backend supports for the Buddy media
experiment as of 2026-11-02. Where it differs from the Android proof-of-concept
contract (dated 2026-10-31), **this document wins**. The primary chat protocol
(`CLIENT_PROTOCOL.md`) is unchanged except where noted here.

The backend trusts Buddy to follow this contract. It does not check Buddy's
messages field by field; it forwards them as sent. Malformed messages are not
answered with errors.

---

## 1. Status at a glance

| Feature | Status |
|---|---|
| `get_control_state` probe with `capabilities` + `session` | **Ready** |
| `set_input_mode` (`sdk` / `backend`) with revisions | **Ready** |
| Backend STT for Buddy audio in `backend` mode, with `user_utt` | **Ready** |
| Media socket `/ws/buddy-media/` | **Ready** |
| `media_start` / `media_stop` handshake | **Ready** |
| Backend heartbeat (`get_media_state` every 1 s) | **Ready** |
| JPEG (`BMV1`) images, `media_status`, `telemetry` shown to admins | **Ready** |
| `set_head_pose`, `stop_head`, `set_video_config` from the backend | **Not yet** (Stage 2) |
| `command_result` handling | **Not yet** (ignored) |
| `protocol_error` from the backend | **Will not do** |
| Close codes 4002, 4009, 1009 on the media socket | **Will not do** |
| Ack replay for duplicate command IDs | **Will not do** |
| Validation of `media_start` settings, images, telemetry, state | **Will not do** |

---

## 2. Primary chat socket (`/ws/chat/?token=...&source=buddyrobot`)

### 2.1 Capability probe

Send `get_control_state` when a local toggle is first pressed. **This is required
before opening the media socket.** The ack is the only source of
`primary_connection_id`.

```json
{
  "type": "command_ack",
  "data": {
    "id": "probe-1",
    "name": "get_control_state",
    "ok": true,
    "message": null,
    "state": {
      "listening": "active",
      "response_mode": "automatic",
      "recording_enabled": false,
      "input_mode": "sdk",
      "input_mode_revision": 0
    },
    "capabilities": ["buddy_input_mode_v1", "buddy_media_v1"],
    "session": {"chat_session_id": "123", "primary_connection_id": "<opaque hex string>"}
  }
}
```

- Buddy's starting `input_mode` is always `sdk`, revision `0`.
- After the probe, **every** command ack on this socket includes `input_mode` and
  `input_mode_revision` in `state`. Acks sent before the probe have only the
  original three fields.
- `capabilities` and `session` appear only on `get_control_state` acks.
- `chat_session_id` and `primary_connection_id` are opaque strings. Treat them as
  identifiers, not credentials.

### 2.2 `set_input_mode`

```json
{"type": "command", "data": {"id": "input-1", "name": "set_input_mode", "data": {"mode": "backend", "expected_revision": 0}}}
```

| Request | Ack |
|---|---|
| `expected_revision` ≠ current revision | `ok: false`, nothing changes; `state` has the current revision |
| `mode` equals the current mode | `ok: true`, revision unchanged |
| A different mode | `ok: true`, revision + 1 |
| Unexpected server failure | `ok: false`, `message: "Command failed: <Type>"`, mode unchanged |

**Required:**
- Always send an `id`. A `set_input_mode` without one drops the chat connection.
- `data` must contain both `mode` and `expected_revision`.

**Behavior after the switch:**
- **To `backend`:** backend STT starts (when listening is `active`). Recognized
  speech arrives as `user_utt`. Treat it as display text and never send it back as
  `transcription`. Assistant replies still arrive as `llm_response`, spoken once by
  Buddy's TTS. End-chat and pause intents are detected by the backend.
- **To `sdk`:** backend STT stops. Any sentence it had not finished is discarded,
  never answered. `user_utt` stops.
- **`ok: true` for `backend`** means the backend is accepting audio. A Google STT
  failure shows up only in backend logs, not in the ack.
- `set_listening`, `response_mode`, and `set_recording` keep their normal meanings
  and are independent of input mode.
- Admin pages cannot send `set_input_mode`. Only Buddy changes its own mode.

### 2.3 What Buddy must do (the backend does not filter)

- In `backend` mode, **do not send `transcription`**. It would create a second user
  turn.
- In `sdk` mode, **do not send `audio_data`**. It would be recognized and recorded.
- `audio_data` uses the existing format: base64 PCM, 16 kHz, mono, s16le, about
  100 ms per chunk.
- Send audio and commands through the same serialized sender.

### 2.4 Duplicates and timeouts

- There is **no ack replay**. Resending the same `set_input_mode` gets
  `ok: false` (revision mismatch), not the original ack.
- After a timeout, reconcile with `get_control_state`, then send a new
  `set_input_mode` with a new ID and the current revision.

### 2.5 Known risk

Audio keeps streaming while Buddy speaks, and there is no echo suppression. In
`automatic` response mode, Buddy may recognize and answer its own speech. Initial
tests will use `manual` mode from the admin page.

---

## 3. Media socket

```text
wss://<host>/ws/buddy-media/?token=<access>&source=buddyrobot&primary_connection_id=<id from probe>
```

Never log this URL (it carries the token).

### 3.1 Close codes

| Code | Meaning |
|---|---|
| `4001` | Not authenticated |
| `4004` | `primary_connection_id` is not this user's open chat connection, or that chat connection ended or was replaced |

No other refusal codes are used. If a second media socket opens for the same chat
connection, **the newer one replaces the older** (it is not refused). A malformed
message (for example, invalid JSON) closes only the media socket; the chat
continues. Treat any media socket failure as an experiment failure. There is no
automatic reconnect in v1.

### 3.2 Handshake

Robot → backend:

```json
{"type": "command", "data": {"id": "media-start-1", "name": "media_start", "data": {"protocol_version": 1, "client_run_id": "run-789", "video": {"encoding": "jpeg", "max_width": 640, "max_height": 480, "fps": 1}, "telemetry_hz": 5}}}
```

Ack:

```json
{
  "type": "command_ack",
  "data": {
    "id": "media-start-1",
    "name": "media_start",
    "ok": true,
    "message": null,
    "state": {
      "protocol_version": 1,
      "media_session_id": "<opaque hex string>",
      "chat_session_id": "123",
      "primary_connection_id": "<id>",
      "status": "ready"
    }
  }
}
```

- `media_start` is never refused, and its body settings are not used by the
  backend.
- Each `media_start` assigns a new `media_session_id`.
- `media_stop` gets the same ack shape with `"status": "stopped"`.
- Any other command name gets `ok: false`, `message: "Unknown command: <name>"`.
- Always include an `id` on commands.

### 3.3 Heartbeat (backend → robot)

Immediately after the `media_start` ack, and then every **1 second** until
`media_stop` or disconnect, the backend sends:

```json
{"type": "command", "data": {"id": "hb-1", "name": "get_media_state", "data": null}}
```

- IDs are `hb-1`, `hb-2`, …, and never repeat on one connection.
- **Answer each one** with a `command_ack` carrying the full media `state` (and
  `capabilities` when they have changed). These answers are how the admin page gets
  fresh robot state.
- Keep the existing safety rule: stop head work and turn media off after 3 s without
  a backend command.

### 3.4 Robot → backend messages

| Message | Backend behavior |
|---|---|
| Binary `BMV1` image | Forwarded byte-for-byte to admin viewers. Not parsed or validated |
| `media_status` (`{state, capabilities}`) | Kept as the newest state and forwarded. If `capabilities` is omitted, the last capabilities are kept |
| `command_ack` (heartbeat answers) | Same as `media_status`: `state` (and `capabilities` if present) kept and forwarded |
| `telemetry` | Forwarded as sent |
| `command_result`, `protocol_error`, anything else | Logged and ignored |

The admin page reads these fields, so keep them as specified in the original
contract:
- **Image header:** `seq`, `width`, `height`, `rotation_deg` (number or null),
  `mirrored` (bool or null).
- **State:** `video.requested_fps`, `video.effective_fps`, `video.measured_fps`,
  `video.width`, `video.height`, `video.frames_sent`, `video.frames_dropped`,
  `head.available`, `head.busy`, `head.pitch_deg`, `head.yaw_deg`,
  `head.pose_age_ms`, `head.fault`, `last_error`. Use null for unavailable, never 0.
- **Capabilities:** `sensors.<source>.available`.
- **Telemetry:** `dropped_total`, and each sample's `source`, `seq`, `values`.
  Everything else is shown as raw JSON.

### 3.5 The backend never sends

- `protocol_error` (on either socket)
- `set_head_pose`, `stop_head`, `set_video_config` (Stage 2, not yet)
- Any command other than `get_media_state`

Remote head control will therefore stay idle. Keep the local Video toggle's
existing behavior.

---

## 4. Lifecycle summary

1. Chat starts: SDK mode, no media.
2. A toggle is pressed: send `get_control_state` and read `capabilities`, `session`,
   and `input_mode_revision`.
3. **Audio on:** stop SDK capture, send `set_input_mode backend` with the current
   revision, then stream `audio_data` after `ok: true`.
4. **Audio off:** stop capture, send `set_input_mode sdk` with the current
   revision, then restart SDK recognition after `ok: true`.
5. **Video on:** open the media socket, send `media_start`, answer heartbeats, then
   send images, `media_status`, and `telemetry`.
6. **Video off:** stop capture locally, send `media_stop` (optional), and close the
   socket.
7. **Chat ends or the primary connection is replaced:** the media socket is closed
   with `4004`, and the next chat starts in SDK mode with a new probe.
