# Plans

What to test next, what is broken, and what is planned. Tick an item when it is done, and
delete ticked items once nobody needs the reminder. Longer write-ups are in `update-plans/`,
which is git-ignored, so those links work only in a local checkout.

## Next test session

Needs the domain file pushed (Robot setup), a robot build with the 2026-12-07 changes, and
the backend and frontend deployed from the same day. With an older robot build the new
backend still shows the camera and takes head moves, but has no wheels, frame rate, or
video delay.

Everything below is done on the admin site's **Robot view** unless it says "on Buddy".

**Before starting**

- [ ] In Android Studio, open Settings, search for "cycle buffer", and raise the Logcat
  buffer to about 100000 KB. On 2026-11-30 the saved logs held only the last 3 to 6 minutes
- [ ] Start saving logcat before opening the app, and note the clock time of anything odd
- [ ] Open the app from the BuddyCore menu, not from Android Studio
- [ ] For the wheel tests, put Buddy on the floor in a clear area, never on a table, and
  keep someone beside it. A touch on Buddy's head stops it

**Sensors first, with the wheels locked**

- [ ] Distances: hold a hand about 20 cm, and then about 5 cm, in front of each sensor on
  the base (front middle, both front corners, and the back). In the Telemetry panel's
  distance map, note which reading changes each time, what it shows with nothing in front
  ("clear" is expected), and what it shows at 5 cm
- [ ] Ledge sensors: note the seven dots in the Telemetry panel while Buddy stands on the
  floor (seven green dots are expected)
- [ ] If any reading says "error" or "off", note which one. The wheels will refuse to move
  toward that sensor

**Wheels**

- [ ] With the wheels still locked, press Forward. The answer should be "Wheels are locked"
- [ ] On Buddy, tap **Wheels** so it says "Wheels: unlocked". Press Forward once: Buddy
  should move about 10 cm forward and stop. Press Backward once. Note the direction and
  distance each time
- [ ] Hold a hand about 20 cm in front of Buddy and press Forward. It should refuse and
  name the sensor
- [ ] Press Forward, and touch Buddy's head while it moves. It should stop, and its button
  should say "Wheels: locked"
- [ ] Unlock again, press Forward, then Stop right away. It should stop, and "Cut short by"
  should name the Stop button
- [ ] Press Forward, and turn Video off on Buddy while it moves. It should stop
- [ ] Whenever a step is refused or cut short, note the exact message

**Camera and latency**

- [ ] Frame rate: try 10, 15, and 20 for about a minute each. Note the numbers to the right
  of the image (Arriving, Delay, Capture, Queue)
- [ ] Latency bar: note the four tiles at 5 fps and again at 20 fps
- [ ] Video: when the page says "Camera off", note the time, what Buddy's button says, and
  whether it was just pressed

**Carried over**

- [ ] Backend ASR: turn it on, speak, check `user_utt` on the admin page, turn it off, and
  check that Buddy's own STT answers again
- [ ] Head: press each of the five buttons; note whether "up" looks up and "left" looks left,
  and whether the head stays put afterwards
- [ ] Video and Backend ASR on together for a few minutes
- [ ] Whenever a chat ends by itself, note the time and what was just said
- [ ] Afterwards: save the logcat, and the backend's Docker logs for the same times

## Robot setup

- [x] BuddyChat v2 shows in the BuddyCore app menu after a reboot (2026-11-30)
- [ ] Push the Companion domain file
  ([buddychat_v2.json](../buddy-docs/buddy-config/2026-12/buddychat_v2.json) goes to
  `/sdcard/Configs/Users/Default/Companion/Domain/`) and reboot, so its `WAKE_UP` priority
  applies when the app is opened from the menu (needed for Backend ASR)

## Backend ASR

- [x] Microphone permission prompt, and the backend accepting `set_input_mode` (2026-11-30)
- [x] Buddy's STT restarts after Backend ASR gives up (2026-11-30)
- [ ] Recording: every press on 2026-11-30 ended with "the microphone is in use". Buddy's
  speech service keeps the microphone open for the "OK Buddy" wake word (`Cerence is
  recording`), and Android 9 allows only one recording at a time. The guide's fix is the
  domain file's `WAKE_UP` priority (p. 30)
- [ ] Biomarker scores for Buddy chats depend on this: the backend scores only speech it
  recognized itself, so a chat on Buddy's own STT produces none

## Video, head, and telemetry

- [x] Media socket, camera frames, and the backend heartbeat: about 5 fps on the admin page
  (4.97 to 5.2), with no frames dropped (2026-11-30)
- [x] Telemetry shows on the admin page (2026-11-30)
- [x] Head: every button got "Head is busy" on 2026-11-30, because of the emergency-stop flag
  `MainActivity.onDestroy` sets. The flag now clears when the screen starts, and the ack says
  "Head motors are stopped" when that is the reason (fixed 2026-11-30, untested)
- [x] Video could open two media sockets when a late probe answer arrived during a newer
  press; `openSocket` now ignores it and logs "Ignored a second probe answer" (fixed
  2026-11-30, untested)
- [x] "Camera off" while images kept coming: when a second media socket replaced the first,
  the first one's close told the page the camera was off. The backend now stays quiet for a
  replaced socket (fixed 2026-12-07, tested in the backend only)
- [x] Video and Backend ASR log every state change with its reason, in `DPU_` lines starting
  "Video" or "Backend ASR" (2026-11-30)
- [x] Frame rate the backend can set, 1 to 20 (`set_video_config`), with capture time, frame
  size, and send queue in the state (written 2026-12-07, untested on the robot)
- [x] Sensor readings in logcat once a second while Video is on, in lines starting `Sensors`
  (written 2026-12-07, untested on the robot)
- [ ] The Video button said "off" while images were still arriving (cause unknown; the
  logging above should show it)
- [ ] A clearer on-screen sign that Video is streaming, such as a green dot, besides the
  button text
- [ ] Telemetry may be stale: two head readings copied on 2026-11-30 were identical,
  timestamps included, though the SDK sends new ones about every 100 ms. The logcat lines
  starting `Sensors` now show what the app held each second
- [ ] The head's ToF and temperature sensors never reported on 2026-11-30 (`tofError 1`,
  `temperatureErrors 1`, timestamps 0, every distance -1); the head IMU did
- [ ] The sign of the head angles, and whether the head holds after the motor is disabled

## Wheels

- [x] One guarded step per command, 10 cm at 0.10 m/s, behind a lock on Buddy's screen
  (`WheelMotors`, `WheelSafety`; written 2026-12-07, never run on the robot)
- [ ] Check the base's distance sensors and the seven ledge sensors (`tof1` to `tof7` in the
  `body` source) on the robot: the wheel checks read them, and none has been verified.
  Where each ledge sensor sits, and what raises its alarm, is not documented
- [ ] Whether the robot's BuddyOS accepts the low-acceleration form of `moveBuddy` (the
  guide says BuddyOS 1.4 or later)
- [ ] Whether a positive speed is forward, as the guide says
- [ ] What a distance sensor reads for something closer than it can measure (if it reads 0,
  the checks see a clear path)
- [ ] Turning, holding a button to drive, and a way to move when a sensor is broken (not
  built; decided 2026-12-07 to start with steps only and no override)

## Chat

- [ ] Chats ended by themselves several times on 2026-11-30. The one in the saved logs was
  `UserIntent`: its end-chat phrases match inside longer sentences ("that's it" ended a chat
  mid-sentence). Closing or recreating the screen also ends a chat (`MainActivity.onDestroy`
  calls `StatusController.stop`). Since 2026-12-07 the log names what ended each chat (the
  button, the phrase that matched, or the screen closing), and the screen's pause, resume,
  and stop
- [ ] When the backend closes the chat socket, the app does not end the chat on its side.
  The close and its code are logged since 2026-12-07
- [ ] Buddy's STT hears Buddy: it is not paused while Buddy speaks, and on 2026-11-30 it
  transcribed "do you see something" right after Buddy said it
- [ ] Stop logging the login password, the token response, and the chat URL with its token
  (`NetworkUtils`, `ChatSocketManager`, `ChatUICallbacks`). Not urgent while the logins are
  demo accounts (decided 2026-11-30)

## Later

Details: [audio-video-navigation-plan.md](update-plans/audio-video-navigation-plan.md).

- [ ] Echo cancellation for Backend ASR, and letting the user interrupt Buddy
- [ ] Recording alongside Buddy's STT; separate audio from each microphone
- [ ] Capture while the app is in the background
- [ ] Better video: direct Camera2 capture, H.264, or WebRTC
- [ ] Backend: vision processing, saving media, and saving the latency numbers (they are
  live only; decided 2026-12-07)
- [ ] Navigation and mapping research

## Maybe (left from the first media design)

Details: [media-implementation-plan.md](update-plans/media-implementation-plan.md).

- [ ] Head control refactor: gestures split out, the head shared safely with animations, and a
  head-only stop
- [ ] Absolute head poses, batched telemetry
- [ ] Command timeouts, duplicate ids, `command_result`
- [ ] Stop both features when the app goes to the background
- [ ] Automated tests for the media protocol
- [ ] Fix the `HeadMotors.java` pitch comment (it says −45°; the guide says −35°)
