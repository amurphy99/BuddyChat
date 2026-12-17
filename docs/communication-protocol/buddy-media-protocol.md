# Buddy Media Protocol

The optional **Backend ASR** and **Video** buttons extend the main chat protocol in
[client-protocol.md](client-protocol.md). This file is the one description of that
extension: what the Buddy app sends and expects (from this repository's code), and what the
backend does with it. The backend's own account, with its admin page, is
`backend/chat_app/websocket/experimental/buddy/README.md` in the backend repository
(section 3).

Both buttons are off when the app starts and when each chat starts. Neither can be turned on
until a chat is running. A failed switch or a lost connection shows a toast on the robot,
logs a `DPU_` line, and turns that feature off; the chat itself keeps going. A failed camera
grab, head move, or wheel step is only logged (and reported in the state), and Video keeps
streaming. A third button, **Wheels**, unlocks the wheels for the backend's wheel steps and
drives (2.4); it starts locked in every chat.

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

Code: `network/media/MediaSocketManager.java`, `MediaFrames.java`, and `MediaStats.java`.
Command ids are `video-1`, `video-2`, ...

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

### 2.2 Every tick

One tick sends one frame. Video starts at 5 frames a second (a 200 ms tick), and
`set_video_config` changes the rate until Video turns off (2.3). A tick takes longer when
a camera grab does.

1. One `telemetry` message (2.5), when 200 ms have passed since the last one. Telemetry
   stays at five a second whatever the frame rate.
2. One BMV1 image (2.6). The frame is skipped and counted in `frames_dropped` when the
   camera call fails or more than 512 KiB is still waiting to be sent on the socket.

### 2.3 Commands from the backend

The backend sends `get_media_state` right after the `media_start` ack and then once a
second (ids `hb-1`, `hb-2`, ...); its admin page shows the state from these acks. It also
relays the admin page's commands (ids `cmd-1`, `cmd-2`, ...).

Every command gets one `command_ack` carrying the current state. **Any** command from the
backend resets the 3-second heartbeat timer.

| `name` | `data` | Ack |
|---|---|---|
| `get_media_state` | `null` | `ok: true` |
| `move_head` | `{"direction": "up" \| "down" \| "left" \| "right" \| "center"}` | `ok: true` when the move started; `ok: false` with `"Head is busy"`, `"Head motors are stopped (the app screen closed)"`, `"Head is already as far <direction> as it goes"`, or `"Unknown direction: <x>"` |
| `drive_head` | `{"pitch": 1 \| 0 \| -1, "yaw": 1 \| 0 \| -1}` | `ok: true` when the head turns that way, or when both are 0 (the drive ended); `ok: false` with `"Head is busy"`, `"Head motors are stopped (the app screen closed)"`, `"Stopped: <reason>"`, `"Video is off"`, or `"Unknown head drive: pitch <x>, yaw <y>"` |
| `stop_head` | `null` | `ok: true` (any head move is stopped as the frame arrives, before this ack) |
| `move_wheels` | `{"direction": "forward" \| "backward" \| "turn_left" \| "turn_right"}` | `ok: true` when the step started; `ok: false` with one of the refusals in 2.4, or `"Unknown direction: <x>"` |
| `drive_wheels` | `{"forward": 1 \| 0 \| -1, "left": 1 \| 0 \| -1}` | `ok: true` when Buddy drives that way, or when both are 0 (the drive ended); `ok: false` with one of the refusals in 2.4, `"Video is off"`, or `"Unknown drive: forward <x>, left <y>"` |
| `stop_wheels` | `null` | `ok: true` (the wheels are stopped as the frame arrives, before this ack) |
| `set_video_config` | `{"fps": 10}` | `ok: true`; `ok: false` with `"Unsupported fps: <x>"` outside 1 to 20 |
| anything else | | `ok: false`, `"Unknown command: <name>"` |

```json
{
  "type": "command_ack",
  "data": {
    "id": "hb-12", "name": "get_media_state", "ok": true, "message": null,
    "state": {
      "media_session_id": "<id>",
      "robot_time_ms": 1796655600500,
      "commands_handled": 212,
      "video":  {"requested_fps": 5.0, "effective_fps": 5.0, "measured_fps": 4.6, "capture_ms": 41.5, "frame_kb": 37.2, "queue_bytes": 0, "width": 640, "height": 480, "frames_sent": 230, "frames_dropped": 4},
      "head":   {"available": true, "busy": false, "pitch_deg": 0.0, "yaw_deg": 15.0},
      "wheels": {"unlocked": false, "moving": false, "last_stop": null},
      "last_error": null
    }
  }
}
```

- `robot_time_ms` is Buddy's clock (`System.currentTimeMillis`) when it built the ack. The
  backend compares it with its own clock to work out how old an image is.
- `commands_handled` counts the backend commands Buddy has answered in this media session,
  heartbeats and this command included. Every image carries the same count as of its
  capture (2.6), so the first image whose count has reached an ack's is the first one
  grabbed after that command. The admin page times its commands that way (its input
  latency).
- `requested_fps` is the rate last asked for, and `effective_fps` the rate of the tick that
  gives it (whole milliseconds, so 15 becomes 14.93).
- `measured_fps`, `capture_ms` (time to grab and encode one frame), and `frame_kb` (JPEG
  size) are averages over the last second; they are `null` for the first second, and the
  last two after a second with no frame sent. A `capture_ms` longer than the tick means the
  camera is the limit.
- `queue_bytes` is what the socket has not sent yet. A queue that keeps growing means the
  network is the limit.
- `width` and `height` are `null` until the first frame.
- `last_error` is the most recent reason a frame was dropped (for example `CAMERA NOT STARTED`).
- `head.busy` is true while a look move or a head drive is running. `pitch_deg` and `yaw_deg` are read from
  the SDK at the time of the ack.
- `wheels` is described in 2.4.

**Look moves** turn the head one 15° step, at 10°/s, one at a time; the motor is disabled
after each move. `up`/`down` step pitch and `left`/`right` step yaw, from the nearest
multiple of 15° (so the head stays on a 15° grid), and `center` sets pitch to 0 and then
yaw to 0. A step is refused when it would pass the guide's limits: pitch −35° to +45°
(up is positive), yaw −90° to +90° (right is positive; unchecked on the robot). So the
head reaches 3 steps up, 2 down, and 6 each way. A move already in progress when Video
stops is allowed to finish.

**Head drives.** `drive_head` keeps the head turning while the admin page holds an arrow
key: `pitch` is 1 for up and -1 for down, `yaw` is 1 for right and -1 for left, and both
together turn it diagonally. Each motor heads for its limit above at 30°/s, with a positive
speed and the limit as the target, and stops where it is when its key comes up.

- The page sends one when the held keys change and repeats it every 200 ms while any are
  held. The head stops by itself about half a second after the last one, so also when Video
  turns off.
- Both 0 means the keys are up: the head stops, and the next drive may start at once.
- A drive is refused while another head move runs, and after the app screen closed. For a
  second after a drive was cut short, another `drive_head` is answered with
  `"Stopped: <reason>"`, so the page learns why.

**Head stop.** `stop_head` stops whatever head move is running (a look, a drive, or a nod)
where the head is, and disables both motors (`buddyStopYesMove`, `buddyStopNoMove`).
`drive_head` and `stop_head` act as their frames arrive, in the order they were sent.
Neither the head stop nor both motors moving at once has run on the robot.

### 2.4 Wheel steps and drives

Code: `utils/motors/WheelMotors.java` and `WheelSafety.java`. Steps ran on the robot on
2026-12-14, with the sensor checks off (`CHECK_SENSORS` in `WheelSafety`). No drive has run
on it yet.

**Steps.** One `move_wheels` is one step, after which the wheels are disabled again:

| `direction` | Step |
|---|---|
| `forward`, `backward` | 10 cm in a straight line, at 0.10 m/s |
| `turn_left`, `turn_right` | 15° in place, at no more than 30°/s (the slowest turn the SDK takes) |

Every step uses the SDK's lowest acceleration (`BuddyAccelerations.LOW`). The speed sent to
the SDK is always positive: `backward` sends a negative distance, and a turn sends a positive
angle for left (counter-clockwise seen from above) and a negative one for right. Buddy does
every safety check itself; the backend only relays the command.

**Drives.** `drive_wheels` keeps Buddy moving while the admin page holds a key (W, A, S, or
D). `forward` is 1 for forward and -1 for backward, `left` is 1 for left and -1 for right,
and both together drive a curve. The speeds are the steps' own, 0.10 m/s and 30°/s, sent
with `setBuddySpeed`. Which sign of its turning speed is left is unverified.

- The page sends one when the held keys change and repeats it every 200 ms while any are
  held. Buddy stops by itself about half a second after the last one.
- Both 0 means the keys are up: Buddy stops, and the next drive may start at once.
- A drive is refused and stopped for the same reasons as a step. One that turns is checked
  against every distance sensor, as a turn is. Until 1 s after a drive was cut short, another
  `drive_wheels` is answered with `"Stopped: <reason>"`, so the page learns why.
- `drive_wheels` and `stop_wheels` act as their frames arrive, in the order they were sent.

**The lock.** The wheels start locked in every chat. Only the **Wheels** button on Buddy's
screen unlocks them, and only while a chat is running. The chat ending, the app screen
closing, the button, and a touch on Buddy during a step or a drive all lock them again.

**A step or a drive is refused** (`ok: false`, with the reason as `message`) when:

| Reason | `message` |
|---|---|
| The wheels are locked | `Wheels are locked (unlock them on Buddy's screen)` |
| A step is running, or a drive when a step is asked for | `Wheels are busy` |
| Less than 1 s since a step ended or a drive was cut short | `Wait a moment between wheel moves` |
| No body sensor reading in the last 500 ms | `Body sensors are not reporting` |
| A ledge sensor (`tof1` to `tof7`) is in alarm or error | `Ledge sensor <n> raised its alarm`, `Ledge sensor <n> reports an error` |
| A sensor the step is checked against is in error or switched off | `<sensor> reports an error`, `<sensor> is switched off` |
| That sensor sees an object nearer than 150 mm | `<sensor> sees an object at <mm> mm` |

Forward is checked against the three front ToF sensors and the two ultrasound sensors
(`Center ToF`, `Left ToF`, `Right ToF`, `Left US`, `Right US`); backward against `Back ToF`.
A turn swings the whole base, so it is checked against all six.
A distance of 0 means the sensor sees nothing; 65535 or a negative value means it is
switched off (BuddySDK guide 2.4, pp. 43-44).

**A running step or drive is stopped** with `USB.emergencyStopMotors` when a body reading fails the
same checks, when no reading arrives for 500 ms, when the SDK has not reported a step
`WHEEL_MOVE_FINISHED` after 4 s, when no `drive_wheels` has kept a drive up for 500 ms, on `stop_wheels`, on a touch on Buddy's head or body, when
Video turns off, when the chat ends, or when the app screen closes.

In the state, `wheels.unlocked` and `wheels.moving` say where the wheels are, and
`wheels.last_stop` is why the last step or drive was cut short (`null` when it finished).

### 2.5 Telemetry

The latest reading from each USB sensor source, sent five times a second. The backend
forwards it to the admin page as sent. About once a second the same readings are written to
Logcat, one `DPU_MediaSocketManager` line per source starting `Sensors`.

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

### 2.6 Images (BMV1)

One binary WebSocket message per frame: the four ASCII bytes `BMV1`, a 4-byte big-endian
length of the JSON header, the UTF-8 JSON header, then the JPEG bytes. The backend forwards
it byte-for-byte to admin viewers without parsing it.

```json
{"media_session_id": "<id>", "seq": 57, "captured_ms": 1796655600350, "commands_handled": 212, "encoding": "jpeg", "width": 640, "height": 480, "rotation_deg": null, "mirrored": null, "pose": {"x_m": 1.204, "y_m": -0.031, "heading_deg": 92.5}, "head": {"pitch_deg": -15.0, "yaw_deg": 0.0}}
```

The SDK frame (1024×768) is scaled to 640 wide, keeping its shape, at JPEG quality 70.
`seq` counts every frame captured, including ones the socket refused. `captured_ms` is
Buddy's clock (`System.currentTimeMillis`) just before the camera call.
`commands_handled` is the state's count (2.3) at that same moment. Commands and captures
take turns on one thread, so a command is never answered partway through a capture.

`pose` is where Buddy was just before the camera call, added up from its wheels since the app
started: meters ahead of where it stood then, meters to its left, and degrees turned to the
left (a full turn counts on past 360). It drifts, and slipping wheels or picking Buddy up
throw it off. `head` is where the head pointed at the same moment, from the same two values
as the state's `head`.

### 2.7 Stopping

The Video button, the chat ending, 3 seconds without a backend command, or the media socket
closing or failing all close the media socket with code 1000, and stop a wheel step or drive
that is running. `media_stop` is not sent.

---

## 3. Backend and admin page

The backend relays everything in section 2 and adds nothing Buddy has to answer. Its side is
described in the backend repository, in
`backend/chat_app/websocket/experimental/buddy/README.md`: the viewer socket the admin
page opens, the page's command list, and the link timing the backend measures from the
heartbeat and from `robot_time_ms`. The admin page is the **Robot view**
(`frontend/src/pages/admin/robot_view/`).

- `robot_time_ms`, `captured_ms`, `commands_handled`, `wheels`, and the `video` fields
  `capture_ms`, `frame_kb`, and `queue_bytes` were added on 2026-12-07. The backend and the
  page treat them as optional, so an older build of this app still streams and takes head
  moves.
- `pose` and `head` in the image header were added on 2026-12-16. The page treats `pose` as
  optional: without it, the area map shows no path.
- Buddy does not implement the backend's earlier ideas `set_head_pose` and `stop_head`, and
  sends no `media_status`, `media_stop`, or `command_result`.
