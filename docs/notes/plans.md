# Plans

What to test next, what is broken, and what is planned. Tick an item when it is done, and
delete ticked items once nobody needs the reminder. Longer write-ups are in `update-plans/`,
which is git-ignored, so those links work only in a local checkout.

## Next test session

Needs the domain file pushed (Robot setup) and a build with the 2026-11-30 fixes installed.

- [ ] Start saving logcat before opening the app, and note the clock time of anything odd
- [ ] Open the app from the BuddyCore menu, not from Android Studio
- [ ] Backend ASR: turn it on, speak, check `user_utt` on the admin page, turn it off, and
  check that Buddy's own STT answers again
- [ ] Head: press each of the five buttons; note whether "up" looks up and "left" looks left,
  and whether the head stays put afterwards
- [ ] Video: check that the robot's button matches the web page; when the page says "Camera
  off", note the time, what the robot's button says, and whether it was just pressed
- [ ] Telemetry: copy one source's values twice, a few seconds apart, with its `seq`
- [ ] Proximity: hold a hand about 20 cm in front of each sensor on the base (front middle,
  front left, front right, back, and each side) and note which `body` fields change
- [ ] Both buttons on together for a few minutes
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

## Video, head, and telemetry

- [x] Media socket, camera frames, and the backend heartbeat: about 5 fps on the admin page
  (4.97 to 5.2), with no frames dropped (2026-11-30)
- [x] Telemetry shows on the admin page (2026-11-30)
- [x] Head: every button got "Head is busy" on 2026-11-30, because of the emergency-stop flag
  `MainActivity.onDestroy` sets. The flag now clears when the screen starts, and the ack says
  "Head motors are stopped" when that is the reason (fixed 2026-11-30, untested)
- [x] Video could open two media sockets when a late probe answer arrived during a newer
  press; `openSocket` now ignores it and logs "Ignored a second probe answer" (fixed
  2026-11-30, untested). This may explain "Camera off" while images kept coming
- [x] Video and Backend ASR log every state change with its reason, in `DPU_` lines starting
  "Video" or "Backend ASR" (2026-11-30)
- [ ] The Video button said "off" while images were still arriving (cause unknown; the
  logging above should show it)
- [ ] A clearer on-screen sign that Video is streaming, such as a green dot, besides the
  button text
- [ ] Telemetry may be stale: two head readings copied on 2026-11-30 were identical,
  timestamps included, though the SDK sends new ones about every 100 ms
- [ ] The head's ToF and temperature sensors never reported on 2026-11-30 (`tofError 1`,
  `temperatureErrors 1`, timestamps 0, every distance -1); the head IMU did
- [ ] Before any wheel work: check the base's proximity sensors in the `body` source (front and
  back ToF, the two side ultrasound sensors), and find out which fields signal a ledge. The
  guide documents no ledge sensor, though Buddy has `CliffFront`/`CliffBack`/`CliffLift`
  behaviors
- [ ] The sign of the head angles, and whether the head holds after the motor is disabled

## Chat

- [ ] Chats ended by themselves several times on 2026-11-30. The one in the saved logs was
  `UserIntent`: its end-chat phrases match inside longer sentences ("that's it" ended a chat
  mid-sentence). Closing or recreating the screen also ends a chat (`MainActivity.onDestroy`
  calls `StatusController.stop()`)
- [ ] Buddy's STT hears Buddy: it is not paused while Buddy speaks, and on 2026-11-30 it
  transcribed "do you see something" right after Buddy said it
- [ ] Stop logging the login password, the token response, and the chat URL with its token
  (`NetworkUtils`, `ChatSocketManager`, `ChatUICallbacks`). Not urgent while the logins are
  demo accounts (decided 2026-11-30)

## Backend

- [ ] Confirm section 3 of
  [buddy-media-protocol.md](../communication-protocol/buddy-media-protocol.md) is done: the
  head buttons, the telemetry view, and the state view all worked on 2026-11-30
- [ ] Find out when the web page says "Camera off" (backend code and Docker logs)

## Later

Details: [audio-video-navigation-plan.md](update-plans/audio-video-navigation-plan.md).

- [ ] Echo cancellation for Backend ASR, and letting the user interrupt Buddy
- [ ] Recording alongside Buddy's STT; separate audio from each microphone
- [ ] Capture while the app is in the background
- [ ] Better video: direct Camera2 capture, H.264, or WebRTC
- [ ] Backend: vision processing, saving media, latency and timing measurements
- [ ] Wheel driving with local safety checks; navigation and mapping research

## Maybe (left from the first media design)

Details: [media-implementation-plan.md](update-plans/media-implementation-plan.md).

- [ ] Head control refactor: gestures split out, the head shared safely with animations, and a
  head-only stop
- [ ] Absolute head poses, a frame rate the backend can set, batched telemetry
- [ ] Command timeouts, duplicate ids, `command_result`
- [ ] Stop both features when the app goes to the background
- [ ] Automated tests for the media protocol
- [ ] Fix the `HeadMotors.java` pitch comment (it says −45°; the guide says −35°)
