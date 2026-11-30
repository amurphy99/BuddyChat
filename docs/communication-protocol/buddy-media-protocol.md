# Buddy Media Protocol (Android side, as implemented)

What the Buddy app sends and expects for its two optional buttons, **Backend ASR** and
**Video**. What the backend already supports is in [backend-buddy-media.md](backend-buddy-media.md);
the main chat protocol is in [client-protocol.md](client-protocol.md). Section 4 lists what
the backend still needs to add.

Both buttons are off when the app starts and when each chat starts. Neither can be turned on
until a chat is running. A failed switch or a lost connection shows a toast on the robot,
logs a `DPU_` line, and turns that feature off; the chat itself keeps going. A failed camera
grab or head move is only logged (and reported in the state), and Video keeps streaming.

---

## 1. Backend ASR (chat socket)

Code: `stt/BackendSTT.java`. Command ids are `audio-1`, `audio-2`, ...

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

---

## 2. Video (media socket)

Code: `network/media/MediaSocketManager.java` and `MediaFrames.java`. Command ids are
`video-1`, `video-2`, ...

### 2.1 Opening

1. On the chat socket, send `get_control_state`; read `session.primary_connection_id`.
2. Open `wss://<host>/ws/buddy-media/?token=<access>&source=buddyrobot&primary_connection_id=<id>`.
3. Send `media_start` and read `state.media_session_id` from its ack:

```json
{"type": "command", "data": {"id": "video-2", "name": "media_start", "data": {"protocol_version": 1}}}
```

### 2.2 Every tick (200 ms; slower when a camera grab takes longer)

1. One `telemetry` message (2.4).
2. One BMV1 image (2.5). The frame is skipped and counted in `frames_dropped` when the
   camera call fails or more than 512 KiB is still waiting to be sent on the socket.

### 2.3 Commands from the backend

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

The latest reading from each USB sensor source, sent every tick:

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
length of the JSON header, the UTF-8 JSON header, then the JPEG bytes.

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
   on the media socket and show the ack's `ok`/`message`.
2. **Telemetry view:** read the shape in 2.4. There is no `dropped_total`.
3. **State view:** `head.pose_age_ms`, `head.fault`, and `capabilities` are no longer sent;
   `measured_fps` and `last_error` are now filled in.
