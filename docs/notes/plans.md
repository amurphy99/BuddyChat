# Plans

What to test next, what is broken, and what is planned. Tick an item when it is done, and
delete ticked items once nobody needs the reminder. Longer write-ups are in `update-plans/`,
which is git-ignored, so those links work only in a local checkout.

## Next test session

Run on 2026-12-14. The results so far come from the user's report and are recorded in the
sections below. The session's three logs (`buddy-session-01.txt` to `-03.txt`) are still to
be read, and this list gets rewritten once they are.

Needs a robot build with the 2026-12-07 changes, and the backend and frontend deployed from
the same day. With an older robot build the new backend still shows the camera and takes
head moves, but has no wheels, frame rate, or video delay.

Everything below is done on the admin site's **Robot view** unless it says "on Buddy".

**Before starting**

- [ ] Save the whole session's log. In the `platform-tools` terminal, right after
  `./adb connect <robot-ip>:5555` and before opening the app, start the command below and
  leave it running. Stop it with Ctrl+C at the end and send `buddy-session.txt`. It has no
  length limit; the four Android Studio logs saved on 2026-12-07 held 3 min 43 s,
  5 min 12 s, 3 min 15 s and 18 s

  ```bash
  ./adb logcat -v threadtime > buddy-session.txt
  ```

- [ ] Whenever Buddy is restarted the capture stops by itself. Reconnect, and start it
  again with `>>`, which adds to the file where `>` would replace it:

  ```bash
  ./adb connect <robot-ip>:5555
  ./adb logcat -v threadtime >> buddy-session.txt
  ```

- [ ] Use a second terminal window in `platform-tools` for any other `adb` command while
  the capture runs, and note the clock time of anything odd
- [ ] Open the app from the BuddyCore menu, not from Android Studio (the Android Studio
  start is its own check, under Carried over)
- [ ] For the wheel tests, put Buddy on the floor in a clear area, never on a table, and
  keep someone beside it. A touch on Buddy's head stops it

**Sensors first, with the wheels locked**

- [ ] Open the **Telemetry** tab, under Chat History on the right (the tabs open on
  "None", which shows nothing)
- [ ] Distances: hold a hand about 20 cm, and then about 5 cm, in front of each sensor on
  the base (front middle, both front corners, and the back). In the Telemetry tab's
  distance map, note which reading changes each time, what it shows with nothing in front
  ("clear" is expected), and what it shows at 5 cm
- [ ] Ledge sensors: note the seven dots in the Telemetry tab while Buddy stands on the
  floor (seven green dots are expected)
- [ ] If any reading says "error" or "off", note which one. The wheels will refuse to move
  toward that sensor
- [ ] Beside the camera picture, under **Around Buddy**: with a hand about 50 cm in front,
  **Front** should show its distance in cm (the closest of the five front sensors). Nearer
  than 30 cm, the row should turn into a red box that says "blocked: closer than 30 cm".
  Do the same behind Buddy for **Back**. Note what each shows with nothing there ("clear"
  is expected), and whether **Ledge** says "ok"

**Wheels**

- [ ] With the wheels still locked: the pill in the Robot Controls header should say
  **Wheels Locked**, the Wheels pad should be grayed out except for Stop, and the line
  under the pad should say "Locked. Tap Wheels on Buddy's screen."
- [ ] On Buddy, tap **Wheels** so it says "Wheels: unlocked". The pill should change to
  **Wheels Unlocked**. Press Forward once: Buddy should move about 10 cm forward and stop,
  and the line under the pad should say "Forward · started". Press Backward once. Note the
  direction and distance each time
- [ ] Hold a hand about 20 cm in front of Buddy and press Forward. It should refuse and
  name the sensor
- [ ] Press Forward, and touch Buddy's head while it moves. It should stop, its button
  should say "Wheels: locked", and the page's pill should say **Wheels Locked**
- [ ] Backward only after Forward has worked, and with the space in front of Buddy clear
  as well. Backward now sends a positive speed and a negative distance, which has never
  run: Buddy may refuse it, or ignore the sign and move forward, where only the back sensor
  is being checked. Keep a hand ready to touch Buddy's head. Note which way it moves, and
  if the app closes or the step times out, note the time
- [ ] Turns, only after Forward has worked, with at least 30 cm clear all around Buddy.
  Press Left on the Wheels pad once: Buddy should turn about 15° in place and stop. Press
  Right once.
  Note which way Buddy turns for each button, how far, and how long it takes. The signs are
  unverified, so a button may turn it the other way, or be refused
- [ ] Hold a hand about 20 cm behind Buddy and press a turn button. It should refuse and
  name the back sensor. Try the same in front
- [ ] Unlock again, press Forward, then Stop right away. It should stop, and the line under
  the Wheels pad should say "Stop · stopped"
- [ ] Press Forward, and turn Video off on Buddy while it moves. It should stop
- [ ] Whenever a step is refused or cut short, note the exact words in the line under the
  Wheels pad (a refusal has a red dot, and a step cut short says "cut short:" and why)

**Camera and latency**

- [ ] Frame rate: with **Camera FPS** in the Robot Controls header, try 10, 15, and 20 for
  about a minute each. Note **FPS** and **Delay** to the right of the picture, and Arriving,
  Capture, and Queue under **Video stream** in the Telemetry tab
- [ ] Latency bar: at 5 fps and again at 20 fps, note both numbers in each of the five
  tiles. The large one is the average of the recent readings, and "session" is the average
  of every reading since Video turned on (for the page's own tiles, since the page opened)
- [ ] Input latency, the first tile: it stays "—" until a head, wheel, or FPS button is
  pressed. Press a head button about ten times at 5 fps and again at 20 fps, and note the
  tile each time. It should come out near half of Command total, plus Video delay, plus
  half the time between frames (100 ms at 5 fps, 25 ms at 20), and so be lower at 20 fps.
  Also judge by eye whether the picture starts to move about that long after a press
- [ ] Video: when the page says "Camera off", note the time, what Buddy's button says, and
  whether it was just pressed
- [ ] Video: if no picture arrives, copy the red line under "Waiting for the first image",
  note whether the head buttons still answer, and photograph any message Buddy showed while
  starting. Leave Buddy running until the log is saved

**Backend ASR**
- [ ] *If it works*, then use the admin's option to save audio for a chat and listen to
  it once the chat is over. See if it sounds fine (might be some timing issues though...)

**Carried over**

- [ ] Head: press Up, Down, Left, Right, and Center on the Head pad, then Down straight
  after Up. Each should move once, and the line under the pad should never say "Head is
  busy" afterwards. Note whether Left turns to Buddy's left, whether the head stays put
  afterwards, and the two angles beside **Head**, to the left of the picture, after each
  move (the first is up and down, the second left and right; their signs are unchecked)
- [ ] Android Studio start: start the app with Android Studio's play button, start a chat,
  turn Video on, and press a head button. The head should move, the numbers in the
  Telemetry tab should keep changing, and Buddy's three buttons should show their new states
- [ ] Backend ASR, after the Robot setup checks: turn it on, speak, check `user_utt` on the
  admin page, turn it off, and check that Buddy's own STT answers again. If it fails, copy
  Buddy's message word for word: it now says whether another recording holds the microphone
- [ ] Video and Backend ASR on together for a few minutes
- [ ] Whenever a chat ends by itself, note the time and what was just said
- [ ] Afterwards: stop the log capture and send `buddy-session.txt`, with the backend's
  Docker logs for the same times

## Robot setup

- [x] BuddyChat v2 shows in the BuddyCore app menu after a reboot (2026-11-30)
- [x] The Companion domain file
  ([buddychat_v2.json](../buddy-docs/buddy-config/2026-12/buddychat_v2.json)) in
  `/sdcard/Configs/Users/Default/Companion/Domains/`, beside Blue Frog's `telebuddy.json`,
  followed by a restart (2026-12-14). The guide says `Domain/`, where our file sat from
  2026-12-07 with no effect. A `find` from `/sdcard` needs the trailing slash
  (`find /sdcard/ ...`), because `/sdcard` is a link
- [x] The domain file taking effect, so the app runs at `WAKE_UP`: after the move, Backend
  ASR recorded (2026-12-14). The `Add domain from sdcard` and `Add mission` lines in
  `buddy-session-03.txt` are still to be read

## Backend ASR

- [x] Microphone permission prompt, and the backend accepting `set_input_mode` (2026-11-30)
- [x] Buddy's STT restarts after Backend ASR gives up (2026-11-30)
- [x] Recording: every press on 2026-11-30 and 2026-12-07 ended with "the microphone is in
  use", because Buddy's speech service keeps the microphone for the "OK Buddy" wake word
  unless the app runs at `WAKE_UP`. With the domain file in `Domains/`, Backend ASR
  recorded (2026-12-14)
- [x] When recording is refused, Buddy's message and the log say how many other recordings
  Android reports and their audio source, and that Buddy keeps the microphone for
  "OK Buddy" unless the app runs at `WAKE_UP` (written 2026-12-07, untested on the robot)
- [x] A log line when each screen starts, `Screen <n> started with Companion task id …
  and permissions …`, shows how Buddy started the app (written 2026-12-07, untested)
- [x] Biomarker scores for Buddy chats: once Backend ASR was on, the listener page showed
  scores from the biomarker that needs audio (2026-12-14). A chat on Buddy's own STT gets
  none, since the backend scores only speech it recognized itself
- [ ] The voice commands in the domain file (`speechTriggers`, such as "open buddy chat" and
  "hey derrick"): not tried yet

## Video, head, and telemetry

- [x] Media socket, camera frames, and the backend heartbeat: about 5 fps on the admin page
  (4.97 to 5.2), with no frames dropped (2026-11-30)
- [x] Telemetry shows on the admin page (2026-11-30)
- [x] Head, emergency stop: every button was refused on 2026-11-30, and after each Android
  Studio start on 2026-12-07. BuddySDK restarts an app that Companion did not start, and the
  old screen's `onDestroy` runs after the new screen's `onCreate`, so the 2026-11-30 fix
  (clearing the flag in `onCreate`) could not work. Now only the newest screen's `onDestroy`
  shuts down what the screens share (fixed 2026-12-07; the head moved after an Android
  Studio start on 2026-12-14)
- [x] Head, down and left: the look code sent a negative speed, as the guide says (p. 33),
  and Buddy refused it (`[moveYes] speed should be strictly positive`). On 2026-12-07 that
  closed the app once and left the head on "busy" the other time; only "up" worked. The
  speed is now always positive and the target angle sets the direction, and each follow-up
  motor command goes out from the motor thread (fixed 2026-12-07; up and down worked on
  2026-12-14)
- [x] Video could open two media sockets when a late probe answer arrived during a newer
  press; `openSocket` now ignores it and logs "Ignored a second probe answer" (fixed
  2026-11-30, untested)
- [x] "Camera off" while images kept coming: when a second media socket replaced the first,
  the first one's close told the page the camera was off. The backend now stays quiet for a
  replaced socket (fixed 2026-12-07, tested in the backend only)
- [x] Video and Backend ASR log every state change with its reason, in `DPU_` lines starting
  "Video" or "Backend ASR" (2026-11-30)
- [x] Frame rate the backend can set, 1 to 20 (`set_video_config`), with capture time, frame
  size, and send queue in the state (written 2026-12-07, used on 2026-12-14)
- [ ] The frame rate tops out near 9 fps: set to 10, 15 or 20, it stayed at about 9.0 to 9.2
  (2026-12-14). Each frame is grabbed and encoded on one thread before the next, so a
  capture time near 110 ms would explain it. **Capture** under Video stream, in the
  Telemetry tab, shows that time
- [ ] Latency on 2026-12-14, from two screenshots of one session (recent / session average;
  the user's page, then the co-researcher's): Input latency 175/192 and 283/283 ms (likely
  one press), Video delay 182/177 and 182/168, Robot ↔ Server 137/101 and 128/90, Server ↔
  Page 40/42 and 36/35, Command total 61/80 and 74/86. Command total includes a trip to
  Buddy and back, yet it is lower than Robot ↔ Server, and why is not known. The heartbeat
  goes out once a second, a whole number of frame ticks, so it may land in a capture every
  time
- [ ] A latency summary in the backend log at the end of each chat: each number's average
  and its sample count (suggested 2026-12-14). Input latency, Video delay and Server ↔ Page
  are measured in the browser, so the page would have to send them
- [x] Sensor readings in logcat once a second while Video is on, in lines starting `Sensors`
  (written 2026-12-07, untested on the robot)
- [x] Input latency: Buddy counts the commands it has answered and stamps the count on every
  state and image (`commands_handled`), so the page can time a press to the first picture
  taken after Buddy acted on it (written 2026-12-07, untested on the robot). It times the
  first picture that could show the move, not the moment the motors visibly start
- [ ] The Video button said "off" while images were still arriving (2026-11-30). Very likely
  the Android Studio start: the old screen's `onDestroy` removed the listeners that update
  the button labels. The Android Studio start check in the next test session confirms it
- [ ] No picture after one restart on 2026-12-07 ("Waiting for the first image"). Buddy had
  shown a camera message while starting, and its vision service was reopening the camera 5
  times a second (91 times in the 18 s of log). The app only asks that service for its
  newest picture, so the fault is on Buddy's side, and the next restart worked. What the app
  got back from the service is not in the log. The page now shows Buddy's dropped-frame
  reason under the waiting message (written 2026-12-07, untested)
- [ ] A clearer on-screen sign that Video is streaming, such as a green dot, besides the
  button text
- [ ] Telemetry may be stale: two head readings copied on 2026-11-30 were identical,
  timestamps included, though the SDK sends new ones about every 100 ms. Very likely the
  Android Studio start again: the old screen's `onDestroy` turned the USB sensor callback
  off. The logcat lines starting `Sensors` now show what the app held each second
- [ ] The head's ToF and temperature sensors never reported on 2026-11-30 (`tofError 1`,
  `temperatureErrors 1`, timestamps 0, every distance -1); the head IMU did
- [ ] The sign of the head angles: "up" (+15°) looked up on 2026-12-07; left and right are
  unchecked. Also whether the head holds after the motor is disabled
- [x] The head buttons step 15° from the nearest step position, and refuse a step past the
  guide's limits ("Head is already as far up as it goes"): 3 steps up, 2 down, 6 each way.
  Until 2026-12-14 they went to fixed angles, so Up, Up, Down, Down ended 15° down
  (`HeadMotors.look`; written 2026-12-14, untested on the robot)
- [ ] The head's range is the guide's: pitch −35° to 45° (its tutorial says −45° to 45°),
  yaw −90° to 90°. None of it is checked on the robot; Buddy's own animations stay within
  −30° to 40° on both axes
- [ ] Whether both head motors can move at once. The app runs one head move at a time, so
  Up then Left works only one after the other. Buddy's own animations set both axes in one
  instruction (9 of the 137 in the saved logs, such as yes 10°, no 30°), so the hardware
  likely can; `buddySayYes` and `buddySayNo` together are untried
- [ ] Head map on the Robot view: a box of the head's range to scale, one dot per step, and
  where the head points ("1 right · 2 up"). Shown both beside the camera and left of the
  Head pad until one is chosen (written 2026-12-14, not deployed)
- [ ] A head move that Buddy never answers would leave the head on "busy" until the app
  closes. Not seen so far, so nothing times it out

## Wheels

- [x] One guarded step per command, 10 cm at 0.10 m/s, behind a lock on Buddy's screen
  (`WheelMotors`, `WheelSafety`; written 2026-12-07, ran on 2026-12-14 with the sensor
  checks off)
- [ ] The sensor checks are off: `CHECK_SENSORS = false` in `WheelSafety` (2026-12-14), so
  nothing stops a step at a ledge or an obstacle, and `WheelSafetyTest` fails. Turn them
  back on once the base sensors read correctly. The Around Buddy rows on the page still
  show what the checks would do
- [ ] The base sensors blocked every step on 2026-12-14 with nothing near, on a clear,
  glossy wooden floor, before and after a restart and after wiping them. One reading copied
  from the Telemetry tab shows why. Back: the Back ToF read 35 mm (`distance1ObjBack`),
  though it counted no object (`numObjDetBack` 0). Front: the Left US read 112 mm
  (`distanceUSFL`, amplitude 2130; its second echo, 468 mm, had 25092). Ledge: sensor 3 was
  in error (`tof3Error`, distance 0), with every alarm off and the others reading 29 to
  60 mm; errors came and went on every ledge sensor but 6. The Center, Right and Back ToF
  timestamps were near 4294935900 (about -31 s, read as signed) against a robot clock of
  1279399, and only the Left ToF's was current, so those three may not be updating. The
  logs' `Sensors` lines, once a second, show how each moved; at 12:49 Chicago time a hand
  covered the back sensor. Where each ledge sensor sits, and what raises its alarm, is
  still not documented
- [ ] Whether Buddy itself stops the wheels at a ledge. The guide names no such stop, and
  with our checks off, steps ran through ledge sensor errors (2026-12-14). No ledge alarm
  has been raised yet. A safe test: someone holds Buddy a few cm off the floor, the ledge
  dots in the Telemetry tab are noted (red is an alarm), and Forward is pressed. If the
  wheels turn, Buddy does not stop for alarms
- [x] The robot's BuddyOS accepts the low-acceleration form of `moveBuddy` (2026-12-14)
- [x] A positive speed with a positive distance is forward (2026-12-14)
- [x] A positive speed with a negative distance moves Buddy backward (2026-12-14). Buddy
  refused a negative head speed on 2026-12-07, so a step keeps its speed positive
- [ ] What a distance sensor reads for something closer than it can measure (if it reads 0,
  the checks see a clear path)
- [x] Turns in place, 15° per command at no more than 30°/s, behind the same lock, checked
  against every distance sensor, front and back (`WheelMotors`, `WheelSafety`; written
  2026-12-07, ran on 2026-12-14)
- [x] Which way Buddy turns: Left and Right turned as labelled, as reported on 2026-12-14. A
  turn sends a positive speed and a signed angle: positive for left (counter-clockwise seen
  from above), negative for right
- [ ] Whether 15° at the lowest acceleration finishes in good time. The one turn in the
  older logs, a full circle at 30°/s on 2025-09-25, took 13.1 s
- [ ] Whether a turn should need the back sensor. As built, anything within 30 cm of any
  distance sensor refuses a turn
- [ ] No sensor looks sideways, so a turn cannot see something right beside Buddy. Keep
  both sides clear when turning
- [ ] Holding a button to drive (not built; decided 2026-12-07 to start with steps only).
  The only override is the all-or-nothing `CHECK_SENSORS` switch above

## Chat

- [ ] Chats ended by themselves several times on 2026-11-30. The one in the saved logs was
  `UserIntent`: its end-chat phrases match inside longer sentences ("that's it" ended a chat
  mid-sentence). Closing or recreating the screen also ends a chat (`MainActivity.onDestroy`
  calls `StatusController.stop`). Since 2026-12-07 the log names what ended each chat (the
  button, the phrase that matched, or the screen closing), and the screen's pause, resume,
  and stop
- [ ] The opposite also happens: "I don't think so but we should stop the chat" did not end
  the chat on 2026-12-07, because `UserIntent` treats a "don't" up to 40 characters before
  "stop" as a refusal
- [ ] After the app closes by itself, Buddy still believes it is open: it shows its face and
  ignores touches until the menu is opened and the icon tapped again (seen 2026-12-07,
  after the head crash)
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
