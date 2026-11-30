# Plans

What is being tested, what is broken, and what is planned. Tick an item when it is done, and
delete ticked items once nobody needs the reminder. Longer write-ups are in `update-plans/`,
which is git-ignored, so those links work only in a local checkout.

## Robot setup

- [ ] Check that BuddyChat v2 shows in the BuddyCore app menu
  ([config.json](../buddy-docs/buddy-config/2026-12/config.json) goes to
  `/sdcard/Configs/Applications/com.example.buddychat_v2/config.json`)
- [ ] Push the Companion domain file
  ([buddychat_v2.json](../buddy-docs/buddy-config/2026-12/buddychat_v2.json) goes to
  `/sdcard/Configs/Users/Default/Companion/Domain/`), reboot, and open the app from the menu
  so its `WAKE_UP` priority applies (needed for Backend ASR, below)

## Backend ASR

- [x] Microphone permission prompt, and the backend accepting `set_input_mode` (2026-11-30)
- [x] Buddy's STT restarts after Backend ASR gives up (2026-11-30)
- [ ] Recording: blocked on 2026-11-30. Buddy's speech service keeps the microphone open for
  the "OK Buddy" wake word (`Cerence is recording`), and Android 9 allows only one recording
  at a time. The guide's fix is the domain file's `WAKE_UP` priority (p. 30)
- [ ] Then: backend recognition and `user_utt`, switching back, and ending a chat while it is on

## Video and head

- [x] Media socket, camera frames, and the backend heartbeat, with no frames dropped (2026-11-30)
- [ ] Head moves: every `move_head` was refused on 2026-11-30. `MainActivity.onDestroy` calls
  `HeadMotors.stopAll()`, whose emergency flag is never cleared, so once the screen has been
  closed the head never moves again in that app process (and the ack says "Head is busy")
- [ ] Then: the sign of the head angles, and whether the head holds after the motor is disabled
- [ ] Camera speed: the admin page's `measured_fps` against the 5 fps target
- [ ] Both buttons on together

## Chat

- [ ] Buddy's STT hears Buddy: it is not paused while Buddy speaks, and on 2026-11-30 it
  transcribed "do you see something" right after Buddy said it
- [ ] End-chat phrases match inside longer sentences: "that's it" ended a chat mid-sentence on
  2026-11-30 (`UserIntent`)
- [ ] Stop logging the login password, the token response, and the chat URL with its token
  (`NetworkUtils`, `ChatSocketManager`, `ChatUICallbacks`); saved robot logs contain them

## Backend

- [ ] The changes in section 3 of
  [buddy-media-protocol.md](../communication-protocol/buddy-media-protocol.md). `move_head`
  commands arrived on 2026-11-30, so the head buttons may already exist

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
