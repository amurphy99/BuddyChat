# Buddy Media Protocol

The optional **Backend ASR** and **Video** buttons extend the main chat protocol in
[client-protocol.md](client-protocol.md). This file is the one description of that
extension: what the Buddy app sends and expects (from this repository's code), and what the
backend does with it (as the backend reported on 2026-11-02). Section 4 lists the backend
changes still needed.

Both buttons are off when the app starts and when each chat starts. Neither can be turned on
until a chat is running. A failed switch or a lost connection shows a toast on the robot,
logs a `DPU_` line, and turns that feature off; the chat itself keeps going. A failed camera
grab or head move is only logged (and reported in the state), and Video keeps streaming.

The backend does not check Buddy's messages field by field. It forwards them as sent, and it
does not answer a malformed message with an error.

---

## 1. Backend ASR (chat socket)

Code: `stt/BackendSTT.java`. Command ids are `audio-1`, `audio-2`, ... Every command needs
an `id`: a `set_input_mode` without one drops the chat connection.

**Turning on**

1. Send `get_control_state`; read `state.input_mode_revision` from the ack.
2. Stop Buddy's own STT.
3. Send `set_input_mode` with `{"mode": "backend", "expected_revision": <revision>}`.
4. On `ok: true`, record the microphone and send one `audio_data` frame every 100 ms:

```json
{"type": "audio_data", "data": "<base64 PCM>", "sampleRate": 16000, "channels": 1, "bitsPerSample": 16, "encoding": "pcm_s16le"}
```

**Turning off:** stop recording, send `set_input_mode` with `{"mode": "sdk", ...}` and the
latest revision, then restart Buddy's STT when it is accepted.

**Failures:** an `ok: false` ack, a closed chat socket, or a microphone that will not open
or read stops recording and restarts Buddy's STT. **Chat end** only stops recording, since
the next chat starts in `sdk` mode.

While Backend ASR is on, Buddy never sends `transcription`, and `user_utt` frames are only
logged. Audio keeps streaming while Buddy speaks (no echo suppression).

### 1.1 Backend side

The `get_control_state` ack carries two extra fields, and from then on every ack on the chat
socket includes `input_mode` and `input_mode_revision` in `state`:

```json
{
  "type": "command_ack",
  "data": {
    "id": "audio-1", "name": "get_control_state", "ok": true, "message": null,
    "state": {"listening": "active", "response_mode": "automatic", "recording_enabled": false, "input_mode": "sdk", "input_mode_revision": 0},
    "capabilities": ["buddy_input_mode_v1", "buddy_media_v1"],
    "session": {"chat_session_id": "123", "primary_connection_id": "<opaque hex string>"}
  }
}
```

- A chat always starts in `sdk` mode at revision `0`.
- `capabilities` and `session` appear only on `get_control_state` acks. Both ids are opaque
  strings.

| `set_input_mode` request | Ack |
|---|---|
| `expected_revision` ≠ current revision | `ok: false`, nothing changes; `state` has the current revision |
| `mode` equals the current mode | `ok: true`, revision unchanged |
| A different mode | `ok: true`, revision + 1 |
| Unexpected server failure | `ok: false`, `message: "Command failed: <Type>"`, mode unchanged |

- **In `backend` mode** the backend runs STT (while listening is `active`) and sends what it
  recognizes as `user_utt`. Replies still arrive as `llm_response`, and the backend detects
  the end-chat and pause intents. `ok: true` means it is accepting audio; a Google STT
  failure shows only in the backend's logs.
- **In `sdk` mode** backend STT stops, and a sentence it had not finished is discarded.
- The backend does not filter: a `transcription` sent in `backend` mode would add a second
  user turn, and `audio_data` sent in `sdk` mode would be recognized and recorded.
- There is no ack replay. Resending the same `set_input_mode` gets `ok: false` (revision
  mismatch), not the original ack.
- `set_listening`, `response_mode`, and `set_recording` keep their meanings, independent of
  the input mode. Admin pages cannot change the input mode.
- In `automatic` response mode Buddy may answer its own speech, so tests use `manual` mode
  from the admin page.

---

## 2. Video (media socket)

Code: `network/media/MediaSocketManager.java` and `MediaFrames.java`. Command ids are
`video-1`, `video-2`, ...

### 2.1 Opening

1. On the chat socket, send `get_control_state`; read `session.primary_connection_id`.
2. Open `wss://<host>/ws/buddy-media/?token=<access>&source=buddyrobot&primary_connection_id=<id>`.
   Never log this URL; it carries the token.
3. Send `media_start` and read `state.media_session_id` from its ack:

```json
{"type": "command", "data": {"id": "video-2", "name": "media_start", "data": {"protocol_version": 1}}}
```

```json
{"type": "command_ack", "data": {"id": "video-2", "name": "media_start", "ok": true, "message": null, "state": {"protocol_version": 1, "media_session_id": "<opaque hex string>", "chat_session_id": "123", "primary_connection_id": "<id>", "status": "ready"}}}
```

The backend never refuses `media_start` and ignores its body. Each one gets a new
`media_session_id`. The backend closes the media socket with only two codes:

| Code | Meaning |
|---|---|
| `4001` | Not authenticated |
| `4004` | `primary_connection_id` is not this user's open chat connection, or that chat ended or was replaced |

A second media socket for the same chat connection replaces the first. A malformed message
(for example, invalid JSON) closes only the media socket. There is no automatic reconnect.

### 2.2 Every tick (200 ms; slower when a camera grab takes longer)

1. One `telemetry` message (2.4).
2. One BMV1 image (2.5). The frame is skipped and counted in `frames_dropped` when the
   camera call fails or more than 512 KiB is still waiting to be sent on the socket.

### 2.3 Commands from the backend

The backend sends `get_media_state` right after the `media_start` ack and then once a
second (ids `hb-1`, `hb-2`, ...); its admin page shows the state from these acks. It sends
no other command yet (section 4).

Every command gets one `command_ack` carrying the current state. **Any** command from the
backend resets the 3-second heartbeat timer.

| `name` | `data` | Ack |
|---|---|---|
| `get_media_state` | `null` | `ok: true` |
| `move_head` | `{"direction": "up" \| "down" \| "left" \| "right" \| "center"}` | `ok: true` when the move started; `ok: false` with `"Head is busy"` or `"Unknown direction: <x>"` |
| anything else | | `ok: false`, `"Unknown command: <name>"` |

```json
{
  "type": "command_ack",
  "data": {
    "id": "hb-12", "name": "get_media_state", "ok": true, "message": null,
    "state": {
      "media_session_id": "<id>",
      "video": {"requested_fps": 5.0, "effective_fps": 5.0, "measured_fps": 4.6, "width": 640, "height": 480, "frames_sent": 230, "frames_dropped": 4},
      "head":  {"available": true, "busy": false, "pitch_deg": 0.0, "yaw_deg": 15.0},
      "last_error": null
    }
  }
}
```

- `measured_fps` is frames actually sent over the last second; it is `null` for the first second.
- `width` and `height` are `null` until the first frame.
- `last_error` is the most recent reason a frame was dropped (for example `CAMERA NOT STARTED`).
- `head.busy` is true while a look move is running. `pitch_deg` and `yaw_deg` are read from
  the SDK at the time of the ack.

**Look moves** go to fixed angles, at 10°/s, one at a time; the motor is disabled after each
move. `up`/`down` set pitch to +15°/−15°, `left`/`right` set yaw to −30°/+30°, and `center`
sets pitch to 0 and then yaw to 0. A move already in progress when Video stops is allowed to
finish.

### 2.4 Telemetry

The latest reading from each USB sensor source, sent every tick. The backend forwards it to
the admin page as sent.

```json
{
  "type": "telemetry",
  "data": {
    "media_session_id": "<id>",
    "samples": [
      {"source": "body",         "seq": 5123, "values": {"accX": 12, "batteryLevel": 87, "tof1Distance": 410, "...": "..."}},
      {"source": "head",         "seq": 5120, "values": {"...": "..."}},
      {"source": "motor_head",   "seq": 5119, "values": {"yesPosition": 0, "noPosition": 15, "yesMode": "DISABLE", "...": "..."}},
      {"source": "motor_motion", "seq": 5118, "values": {"leftWheelSpeed": 0, "last10LeftWheelSteps": [0, 0, 0], "...": "..."}},
      {"source": "vocal",        "seq": 5121, "values": {"SoundSourceLocalisation": -20, "AmbientSoundLevel": 31, "TriggerScore": 0}}
    ]
  }
}
```

- `values` holds **every** public field of the SDK class (`BodySensorData`, `HeadSensorData`,
  `MotorHeadData`, `MotorMotionData`, `VocalData` in BuddySDK USB 0.0.23), with the SDK's
  field names and units. Arrays stay arrays.
- `seq` is how many readings that source has sent since the app started, so the gap between
  two messages shows the sensor's rate. A source that has not reported yet is left out.
- The same reading can be sent twice if the sensor has not reported again in between
  (check `seq`).

### 2.5 Images (BMV1)

One binary WebSocket message per frame: the four ASCII bytes `BMV1`, a 4-byte big-endian
length of the JSON header, the UTF-8 JSON header, then the JPEG bytes. The backend forwards
it byte-for-byte to admin viewers without parsing it.

```json
{"media_session_id": "<id>", "seq": 57, "encoding": "jpeg", "width": 640, "height": 480, "rotation_deg": null, "mirrored": null}
```

The SDK frame (1024×768) is scaled to 640 wide, keeping its shape, at JPEG quality 70.
`seq` counts every frame captured, including ones the socket refused.

### 2.6 Stopping

The Video button, the chat ending, 3 seconds without a backend command, or the media socket
closing or failing all close the media socket with code 1000. `media_stop` is not sent.

---

## 3. Not yet checked on the robot

- Whether Buddy's STT lets go of the microphone after it is stopped (Backend ASR shows
  "the microphone is in use" if recording cannot start, but it may also record silence).
- Whether Buddy's STT restarts cleanly after being stopped.
- Whether the wide-angle camera is already running, as the guide says (frames would be
  dropped with `CAMERA NOT STARTED` otherwise), and how fast `getGrandAngleFrame()` is.
- The sign of the head angles. The guide says positive speed looks up (YES) or right (NO);
  the app assumes positive angles mean the same.
- Whether the head holds its position after the motor is disabled.

---

## 4. Backend changes needed

1. **`move_head`:** five admin buttons (up, down, left, right, center) that send
   `{"type": "command", "data": {"id": "<unique>", "name": "move_head", "data": {"direction": "left"}}}`
   on the media socket and show the ack's `ok`/`message`. Buddy does not implement the
   backend's planned `set_head_pose`, `stop_head`, or `set_video_config`; `move_head`
   replaces the head commands, and the frame rate is fixed.
2. **Telemetry view:** read the shape in 2.4. There is no `dropped_total`.
3. **State view:** read the state from the heartbeat acks; Buddy sends no `media_status`,
   `media_stop`, or `command_result`. `head.pose_age_ms`, `head.fault`, and `capabilities`
   are no longer sent; `measured_fps` and `last_error` are now filled in.
