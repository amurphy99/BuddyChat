# Plans

What to test next, what is broken, and what is planned. Tick an item when it is done, and
delete ticked items once nobody needs the reminder. Longer write-ups are in `update-plans/`,
which is git-ignored, so those links work only in a local checkout.

## Next test session

The 2026-12-14 session's three logs (`buddy-logs/2026-12-14/`) are read, and what they show is
recorded in the sections below. Their clock reads 7 hours ahead of Chicago: 12:49 in Chicago
is 19:49 in the logs.

Needs a robot build with the head steps, the 2026-12-15 wheel-stop change, keyboard
driving, the 2026-12-16 head keys and head Stop, and Buddy's position in each image (pull,
then Android Studio's play button), and the backend and frontend with the head map, the area
map, the keyboard controls, and the vision layers deployed. The wheels' sensor checks are still off (`CHECK_SENSORS` in
`WheelSafety`), so nothing stops a step or a drive at a ledge or an obstacle.

Everything below is done on the admin site's **Robot view** unless it says "on Buddy".

**Before starting**

- [ ] Save the whole session's log. In the `platform-tools` terminal, right after
  `./adb connect <robot-ip>:5555` and before opening the app, start the command below and
  leave it running. Stop it with Ctrl+C at the end and send `buddy-session.txt`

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
- [ ] After an Android Studio install, open the app once more from the BuddyCore menu. Only
  a menu start runs our domain file's mission, which Backend ASR needs (see Robot setup)
- [ ] During a chat, say aloud what you are about to do ("covering Buddy's left front sensor
  now"). Buddy's speech recognition writes it into the log with the time, which is how the
  2026-12-14 hand tests could be matched to the sensor readings
- [ ] Run the vision program on the Mac for the whole session, with
  `.venv/bin/python src/main.py --record` in `robot-navigation-v1` (its README has the
  setup). It saves every picture and reading, and a red "Recording" mark shows in the
  camera's header. Tell whoever is in the room that the camera is being saved
- [ ] For the wheel tests, put Buddy on the floor in a clear area, never on a table, and
  keep someone beside it. A touch on Buddy's head stops it

**Head (the 15° steps, the held arrow keys, and Stop)**

- [ ] Press Center first (it is under the head map now; the middle of the Head pad is
  Stop). Buddy's wake-up animation at the start of each chat leaves the head about 10° up
  (2026-12-14); afterwards the map should say "Centered"
- [ ] Press Up four times. Each of the first three should tilt the head up one step, and the
  fourth should be refused with "Head is already as far up as it goes" under the Head pad;
  the map should say "3 up" and 45°. The limits are the guide's and unchecked, so stop if
  the head strains or makes a noise, and note where
- [ ] Press Down until it is refused: it should stop at "2 down" and 30°
- [ ] Press Center, then Up, Up, Down, Down. The head should end straight, and the map should
  say "Centered"
- [ ] Press Right once, and note which way the head turns, as Buddy sees it. If it turns to
  Buddy's left, the buttons and the map are mirrored. Left was never pressed on 2026-12-14
- [ ] Press Right until it is refused (6 steps, 90°), then Left the same way, watching for
  strain as above
- [ ] The arrow keys: click the Robot view once, then hold ↑ for about a second. The head
  should tilt up smoothly and stop when the key comes up, and the line under the Head pad
  should say "Look · up" while it is held. Then ↓, ←, and →. Held to the end of the range,
  the head should stop there (the guide's limits, unchecked: let go if it strains)
- [ ] Hold ↑ and ← together: the head should move up and to the left at once. Both motors
  have never moved together; if only one moves, or the line says Buddy refused, note what
  it says
- [ ] Stop: press Right (a step takes 1.5 s) and click the red Stop in the middle of the
  Head pad straight away. The head should stop partway, and the line should say "Stop ·
  stopped". Do the same with Center. The head stop has never run on the robot; note
  whether Buddy's screen or the line shows an error
- [ ] C should straighten the head, as the Center button does
- [ ] The head map shows both beside the camera and left of the Head pad: note which is
  easier to follow

**Sensors (wheels locked)**

- [ ] Photograph Buddy's base close up from the front, both sides, and the back, so each
  sensor window can be matched to the guide's photo (p. 43: Left US, Left ToF, Front ToF,
  Right ToF, and Right US across the front, and one ToF at the back). The guide does not say
  where the seven ledge sensors are
- [ ] Cover one front sensor window at a time with a hand, at about 5 cm and then 20 cm, for
  about 10 seconds each, saying aloud which window, counted from Buddy's own left. Note
  which readings in the Telemetry tab change. The Left US (`distanceUSFL`) held one value
  through each whole start-up on 2026-12-14 (112, 131, and 273 mm): note whether anything
  changes it
- [ ] While covering each window, note where the arc shows up on the area map beside the
  Wheels pad. Where each sensor sits and aims on the map is a guess, so an arc on the wrong
  side or at the wrong angle shows what to correct (`telemetryFields.ts` in the backend repo)
- [ ] Back: hold a hand 5 cm and then 20 cm behind Buddy, about 10 seconds each, then leave
  nothing within 1 m behind it. On 2026-12-14 the Back ToF (`distance1ObjBack`) read 2 to
  11 cm all session and never 0 (clear)
- [ ] How far the front sensors see: stand a large box on the floor straight in front of
  Buddy, 10 cm away, then move it back 10 cm at a time to 1.5 m, waiting about 5 seconds at
  each spot and saying the distance aloud. Stand beside the box, not behind it, and keep
  the rest of the front clear for 2 m. Do it again in front of Buddy's left corner and
  then its right corner. Note where each Front reading in the Telemetry tab goes to 0. On
  2026-12-14 nothing read farther than 76 cm; the guide gives 130 cm for the ToFs and
  80 cm for the ultrasound (US) sensors. This sets how far the area map can reach
- [ ] Ledge sensors: note the seven dots with Buddy standing on the floor, and whether sensor
  3 still reports an error

**Wheels (sensor checks off)**

- [ ] Where each ledge sensor sits: with the wheels locked, hold Buddy and tilt it gently
  a few centimeters onto each side in turn (front, back, its left, its right), saying aloud
  which side is lifted. Note which numbered dots under the area map turn red each time
- [ ] Ledge stop: someone holds Buddy a few cm off the floor, and the ledge dots should show
  alarms, as they did at 12:30 on 2026-12-14. Press Forward. If the wheels turn, Buddy itself
  does not stop at a ledge
- [ ] Press Forward, and touch Buddy's head while it moves. It should stop, its button should
  say "Wheels: locked", and the page's pill should say **Wheels Locked**. Not tried on
  2026-12-14: the head touches came between steps
- [ ] Press Forward, then Stop right away. It should stop, and the line under the Wheels pad
  should say "Stop · stopped". The two Stop presses on 2026-12-14 came while no step ran
- [ ] Press Forward, and turn Video off on Buddy while it moves. It should stop
- [ ] After each of those three stops, Buddy's screen should not say "Buddy did not confirm
  the wheel stop" (Buddy answered the one stop on 2026-12-14 with an error). Then, once the
  page can send moves again, press Back once: Buddy should move for over a second. The step
  right after that stop "finished" at once and probably did not move
- [ ] Whenever a step is refused or cut short, note the exact words in the line under the
  Wheels pad (a refusal has a red dot, and a step cut short says "cut short:" and why). A
  step cut short should name our reason, such as "Body sensors stopped reporting", not "The
  wheel move failed (Cancelled)" as on 2026-12-14

**Driving with W, A, S, and D (after the wheel stops above work)**

- [ ] Nothing but the driver and the person beside Buddy stops a drive at an obstacle. Use
  the open part of the room, away from any ledge or stairs, with someone ready to touch
  Buddy. Click the Robot view once first, so the page has the keys
- [ ] Tap **A** (left) for under half a second. Buddy should turn to its own left. If it
  turns right, the sign is wrong: make `DRIVE_LEFT_RAD_PER_SEC` negative in `WheelMotors`
- [ ] Tap **W**, then **S**: forward, then backward. Then hold W for about 3 seconds:
  Buddy should keep rolling slowly and smoothly, and stop when the key comes up. Note how
  far it rolls after that
- [ ] Let go of W and press it again at once: Buddy should set off again without a pause
- [ ] Hold W, add A, then let go of W: a curve, then a turn in place, with no stop
  between. Then drive with W and look around with the arrow keys at the same time
- [ ] The automatic stop: on the driver's Mac, run `sleep 10; networksetup
  -setairportpower en0 off` in a terminal, click back on the page, and hold W until the
  Wi-Fi goes off. Zoom drops too, so agree on it first, and have the person at the robot
  watch. Buddy should stop by itself within about a second, with the key still down, and
  the log should say "The drive command stopped arriving". Turn the Wi-Fi back on
  afterwards. That line during ordinary driving means the connection stalls for longer
  than the half second allowed
- [ ] Hold W, and have someone touch Buddy's head: it should stop, and the wheels should
  lock. Then again with the page's Stop button, keeping the key down: Buddy should stay
  stopped
- [ ] Buddy's screen should not say "Buddy did not confirm the wheel stop" when a key is
  let go: each release sends the same stop as the Stop button

**Camera and latency**

- [ ] Frame rate: at 5, 10, and 20 fps, note **Capture**, **Queue**, and **Arriving** under
  Video stream in the Telemetry tab, and **FPS** beside the picture. Capture shows whether
  grabbing a frame takes the 110 ms that would explain the 9 fps ceiling; the log has
  nothing per frame to check it with
- [ ] Before closing the Robot view at the end, screenshot the whole page, latency bar
  included: its numbers are not saved anywhere yet
- [ ] Video: if the page says "Camera off", or no picture arrives, note the time, what
  Buddy's Video button says, and the red line under "Waiting for the first image". Neither
  happened on 2026-12-14

**Vision layers, position, and the camera's numbers**

- [ ] While driving around, note which colors and names are wrong (say them aloud, for the
  log). Above all the floor: what is colored as floor and is not, and floor that is missed.
  None of the models has seen Buddy's real view, low down through a very wide lens
- [ ] Turn each switch in the camera's header off and on. In the Telemetry tab, "Vision
  program" should say "off" for that layer, and note the other rows' numbers with all on
- [ ] Forward by tape measure: put a strip of tape on the floor beside Buddy, and note
  "Driven" in the Telemetry tab. Press Forward ten times. Measure how far Buddy really went,
  and note "Driven" again. Straight moves read within about 5% on 2026-12-14
- [ ] Turns: mark where Buddy faces, and note "Turned left". Press Left twelve times. Note
  how far Buddy really turned (about 180° is expected), and "Turned left" again. Turns read
  about 17% short on 2026-12-14, from a few samples
- [ ] The path on the area map should follow Buddy's moves, with the line behind it. If it
  curves the other way in a turn, the sign of `displacement[1]` is wrong (`WheelOdometry`)
- [ ] The room map (scroll down on the Robot view): press Start over, then drive slowly once
  around the room with Surfaces and Objects on. Take a photo or make a sketch of the real
  room, and screenshot the map. It will be rough, since the camera's numbers are guesses, but
  walls should be roughly straight and the path should end where Buddy does
- [ ] The lens: print `docs/checkerboard.pdf` from `robot-navigation-v1` at 100% ("actual
  size"), check that its ruler line is 100 mm, and tape the page to something stiff and flat.
  With Video on and the head straight, hold it in front of Buddy in about 20 spots for a
  minute in all: near and far, tilted, and into every corner of the picture. Hold it still
  for two seconds at each spot
- [ ] The camera's height and tilt: lay the page flat on the floor in front of Buddy, its
  nearest edge 1 m from the front of the base, for 10 seconds with the head straight, then
  after two presses of Down. Measure from the floor to the middle of the lens
- [ ] How much room Buddy's chip has, with Video on and Buddy talking (second terminal):

  ```bash
  ./adb shell top -b -n 3 > buddy-top.txt
  ./adb shell dumpsys sensorservice > buddy-sensors.txt
  ```

  The second lists any motion sensor Android itself can see, which a better position would
  need (the body gyroscope we get swings the wrong way after turns)

**Backend ASR**

- [ ] *If it works*, then use the admin's option to save audio for a chat and listen to
  it once the chat is over. See if it sounds fine (might be some timing issues though...)
- [ ] Voice commands from our domain file, with the app closed: say "OK Buddy", then "open
  buddy chat". Then try "hey derrick" on its own. Note which ones open the app
- [ ] Right after an Android Studio start, before opening the app from the menu, turn Backend
  ASR on once. It is expected to fail with "the microphone is held by another recording",
  as Buddy restarts the app without our domain file's mission. Copy what it says

**Carried over**

- [ ] Whenever a chat ends by itself, note the time and what was just said
- [ ] Near the end, during a chat, press the menu button on Buddy's screen once, and note
  whether the app closes and the chat ends. That probably ended two chats on 2026-12-14.
  Then reopen the app from the menu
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
- [x] The domain file taking effect, so the app runs at `WAKE_UP` (2026-12-14). Opened from
  the menu after the move, the app started as our mission, `Open_the_app_BuddyChat_v2` at
  `CHATBOT`, "declared in file: buddychat_v2.json", and Companion then lowered it to a wait
  at `WAKE_UP`. Buddy's speech service let go of the microphone, and Backend ASR recorded.
  The `Add domain from sdcard` lines had left the log's buffer before the capture started
- [ ] An Android Studio start probably runs the app without our mission: Buddy restarts it as
  a default one ("declared in file: null", as every start did before the move). Not seen
  since the move; the Backend ASR check in Next test session settles it

## Backend ASR

- [x] Microphone permission prompt, and the backend accepting `set_input_mode` (2026-11-30)
- [x] Buddy's STT restarts after Backend ASR gives up (2026-11-30)
- [x] Recording: every press on 2026-11-30 and 2026-12-07 ended with "the microphone is in
  use", because Buddy's speech service keeps the microphone for the "OK Buddy" wake word
  unless the app runs at `WAKE_UP`. With the domain file in `Domains/`, Backend ASR
  recorded through a whole 6-minute chat with Video on (2026-12-14, 37 transcripts)
- [x] When recording is refused, Buddy's message and the log say how many other recordings
  Android reports and their audio source, and that Buddy keeps the microphone for
  "OK Buddy" unless the app runs at `WAKE_UP` (written 2026-12-07). Both tries on
  2026-12-14 before the domain file moved said "held by another recording (1 active, audio
  source 1)", and Buddy's STT came back each time
- [x] A log line when each screen starts, `Screen <n> started with Companion task id …
  and permissions …`, shows how Buddy started the app (written 2026-12-07). On 2026-12-14
  an Android Studio start showed task id `null` and then a second screen with an id, and the
  menu start after the domain file moved showed a single screen with an id
- [x] Biomarker scores for Buddy chats: once Backend ASR was on, the listener page showed
  scores from the biomarker that needs audio (2026-12-14). A chat on Buddy's own STT gets
  none, since the backend scores only speech it recognized itself
- [ ] The voice commands in the domain file (`speechTriggers`, such as "open buddy chat" and
  "hey derrick"): not tried yet (in Next test session)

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
  motor command goes out from the motor thread (fixed 2026-12-07; up, down, right, and
  center worked on 2026-12-14, and left was not pressed)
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
  (written 2026-12-07; on 2026-12-14 they showed what the page could not, below and under
  Wheels)
- [x] Input latency: Buddy counts the commands it has answered and stamps the count on every
  state and image (`commands_handled`), so the page can time a press to the first picture
  taken after Buddy acted on it (written 2026-12-07; it showed 175 to 283 ms on
  2026-12-14). It times the first picture that could show the move, not the moment the
  motors visibly start
- [ ] The Video button said "off" while images were still arriving (2026-11-30). Very likely
  the Android Studio start: the old screen's `onDestroy` removed the listeners that update
  the button labels. Not reported after the two Android Studio starts on 2026-12-14
- [ ] No picture after one restart on 2026-12-07 ("Waiting for the first image"). Buddy had
  shown a camera message while starting, and its vision service was reopening the camera 5
  times a second (91 times in the 18 s of log). The app only asks that service for its
  newest picture, so the fault is on Buddy's side, and the next restart worked. What the app
  got back from the service is not in the log. The page now shows Buddy's dropped-frame
  reason under the waiting message (written 2026-12-07, untested)
- [ ] A clearer on-screen sign that Video is streaming, such as a green dot, besides the
  button text
- [x] Telemetry may be stale: two head readings copied on 2026-11-30 were identical,
  timestamps included. Not on 2026-12-14: after both Android Studio starts the readings kept
  arriving about 10 times a second (6 to 13, by the `seq` count in the `Sensors` lines)
- [ ] The head's ToF and temperature sensors never reported on 2026-11-30 (`tofError 1`,
  `temperatureErrors 1`, timestamps 0, every distance -1), nor on 2026-12-14; the head IMU
  did
- [ ] The sign of the head angles: "up" (+15°) looked up on 2026-12-07; left and right are
  unchecked (only Right was pressed on 2026-12-14, and which way it turned was not noted)
- [x] The head holds its angle after the motor is disabled: -15° for 3 minutes and 30° for
  4 minutes on 2026-12-14. Each look ended within 1° of its target
- [ ] Buddy's wake-up animation at the start of a chat leaves the head about 10° up
  (2026-12-14). A step starts from the nearest step position, so from there the first Up
  goes to 30° and the first Down to 0°. Centering the head once the animation ends would
  avoid that (not built)
- [x] The head buttons step 15° from the nearest step position, and refuse a step past the
  guide's limits ("Head is already as far up as it goes"): 3 steps up, 2 down, 6 each way.
  Until 2026-12-14 they went to fixed angles, so Up, Up, Down, Down ended 15° down, as the
  2026-12-14 logs show (`HeadMotors.look`; written 2026-12-14, untested on the robot)
- [ ] The head's range is the guide's: pitch −35° to 45° (its tutorial says −45° to 45°),
  yaw −90° to 90°. None of it is checked on the robot; Buddy's own animations stay within
  −30° to 40° on both axes
- [ ] Whether both head motors can move at once. The app runs one head move at a time, so
  Up then Left works only one after the other. Buddy's own animations set both axes in one
  instruction (9 of the 137 in the saved logs, such as yes 10°, no 30°), so the hardware
  likely can; `buddySayYes` and `buddySayNo` together are untried. Holding two arrow keys
  tries it (2026-12-16; the check is in Next test session)
- [ ] Turning the head while an arrow key is held (`drive_head`, `HeadMotors.drive`, and
  the page's `useHeldKeys`), and a Stop for every head move (`stop_head`,
  `HeadMotors.stop`); written 2026-12-16, not yet run on the robot. Both motors turn at
  30°/s toward the guide's limits, and the head stops by itself half a second after the
  last command. The Head pad's middle is Stop, and Center moved under the head map. The
  checks are in Next test session
- [ ] Head map on the Robot view: a box of the head's range to scale, one dot per step, and
  where the head points ("1 right · 2 up"). Shown both beside the camera and left of the
  Head pad until one is chosen (written 2026-12-14, not deployed)
- [ ] A head move that Buddy never answers would leave the head on "busy" until the app
  closes. Not seen so far, so nothing times it out

## Sensors

Every sensor Buddy has, and what the 2026-12-14 logs showed for each. Placement and aim
come from the guide (p. 43) and are unchecked. The details are in the Wheels and Video,
head, and telemetry items.

A ToF ("time of flight") times a pulse of infrared light: a narrow beam, precise, up to
130 cm by the guide, but it misses anything outside its beam and may miss dark, shiny, soft,
or slanted surfaces. An ultrasound (US) sensor times a sound echo: a wide cone that catches
large objects anywhere in front of it, but it cannot say where in the cone, reaches 80 cm,
and can flicker between two echoes.

| Sensor | Type | Where, aimed | Worked on 2026-12-14? | Useful so far? |
|---|---|---|---|---|
| Left US | ultrasound | front left, out to the left | No: one value each start-up | No |
| Left ToF | ToF | front, across to Buddy's right | Yes on hands (23 mm); seldom saw more (max 54 cm) | Missed the couch |
| Center ToF | ToF | front middle, ahead | Yes: hands 28 mm, objects to 74 cm | Missed the couch |
| Right ToF | ToF | front, across to Buddy's left | Yes: hands 28 mm, objects to 76 cm | Tracked the couch to 29 cm, then lost it |
| Right US | ultrasound | front right, out to the right | Yes, except stuck at 109 mm all of log 2 | The most useful: followed the couch to 11 cm |
| Back ToF | ToF | back | No: 2 to 11 cm all day, never clear | No |
| Ledge 1 to 7 | ToF at the floor | under the base, places unknown | Partly: floor at 3 to 6 cm, alarms when moved; 3 in error 96%, 1, 2, 4, 5, 7 in error together 20 to 40% | Untested: the lift test |
| Head ToF | ToF | head, probably ahead | No: error, no readings (also 2026-11-30) | No |
| Head touch (left, top, right) | touch | head | Yes | Yes: stops and locks the wheels |
| Body touch (torso, shoulders) | touch | body | Yes | Yes: stops and locks the wheels |
| Proximity flags of the 6 touch sensors | near or not | same | On a few times, cause unclear | No distance, so not for a map |
| Body IMU | accelerometer, gyroscope | body | Yes: showed Buddy moved at 12:30. The gyroscope swings the other way after a turn | Could tell tilting or lifting, not heading |
| Head IMU | accelerometer, gyroscope | head | Yes | Head angle only |
| Wheel counters (`displacement`) | wheel rotation | wheels | Yes: straight moves within about 5%, turns about 17% short (few samples) | Yes: Buddy's position, in every image since 2026-12-16 |
| Wide-angle camera | camera | head | Yes | Yes: driving by video |
| Zoom camera | camera | head | "Not supported yet" (SDK) | No |
| Microphones | audio | head | Yes | Yes |
| Head temperature | temperature | head | No: error (also 2026-11-30) | No |
| IR receiver (`irState`) | infrared remote | body | Read 255 throughout | Not for surroundings |

## Wheels

- [ ] Area map on the Robot view: a round map 2 m across in 25 cm squares, with Buddy as a
  solid circle in the middle, each distance sensor's view as a faint wedge, what it reads
  as an arc (red inside the stop distance), and a red cross on a sensor in error or
  switched off. Under it, the seven ledge sensors as numbered dots, as in the Telemetry
  tab. Shown both beside the Wheels pad and in the camera panel's right column until one
  is chosen after the next test session; the camera copy is cut off on short windows
  (written 2026-12-16, not deployed). Buddy is drawn 35 cm across (the manufacturer's
  560 × 350 × 350 mm); where each sensor sits, aims, and how wide it sees are estimates
- [ ] Stop distance lowered from 30 to 15 cm on 2026-12-16 (`STOP_DISTANCE_MM` in
  `WheelSafety`, and `WHEEL_STOP_DISTANCE_MM` on the Robot view), not yet run on the robot.
  Inactive while `CHECK_SENSORS` is off. In the couch approach (below), only the Right US's
  last logged readings (about 112 mm) were under 15 cm
- [ ] Ledge sensor 3 is ignored by the Robot view's warnings (`LEDGE_SENSORS_IGNORED` in the
  backend repo's `telemetryFields.ts`, 2026-12-16): it never turns the Ledge row red, and
  its dot is dimmed but still shows its state. `WheelSafety` on the robot still counts it,
  which matters once `CHECK_SENSORS` is back on
- [x] One guarded step per command, 10 cm at 0.10 m/s, behind a lock on Buddy's screen
  (`WheelMotors`, `WheelSafety`; written 2026-12-07, ran on 2026-12-14 with the sensor
  checks off: 43 straight steps and 17 turns)
- [ ] The sensor checks are off: `CHECK_SENSORS = false` in `WheelSafety` (2026-12-14), so
  nothing stops a step at a ledge or an obstacle, and `WheelSafetyTest` fails. Turn them
  back on once the base sensors read correctly: as they read on 2026-12-14, the Left US,
  the Back ToF and ledge sensor 3 (below) would refuse every step. The Around Buddy rows on
  the page still show what the checks would do
- [ ] The base sensors blocked every step on 2026-12-14 with nothing near, on a clear,
  glossy wooden floor, before and after a restart and after wiping them. Every refusal named
  a ledge sensor, as that rule runs first. The logs' `Sensors` lines show the three faults
  in the next items
- [ ] Front: the Left US (`distanceUSFL`) held one value, echo strength included, through
  each whole start-up on 2026-12-14 (112 mm, then 131, then 273), so the Front row stayed
  "closer than 30 cm". The Right US changed normally and read 0 (nothing) about half the
  time, except in the second start-up, when it too held one value (109 mm)
- [ ] Back: the Back ToF (`distance1ObjBack`) read 19 to 110 mm all through 2026-12-14 and
  never 0, also after Buddy was moved, at about 12:30 Chicago, to a spot at least 3 feet
  from anything on every side. Its reading shifted when Buddy was moved or tipped, so it may
  be seeing the floor or Buddy's own shell. The hand held behind Buddy at 12:49 did not
  stand out
- [ ] Ledge: sensor 3 was in error in 96% of the readings on 2026-12-14, reading 0. Sensors 1,
  2, 4, 5, and 7 went into error together in 20 to 40% of the readings, and sensor 6 almost
  never; between errors they read steady distances of 30 to 60 mm. At 12:30 Chicago,
  probably while Buddy was being moved away from a desk (its vertical acceleration dipped),
  sensors 1, 2, 4, 5, and 7 read 255 mm and raised their alarms. Where each sits is not
  documented
- [x] The other body readings on 2026-12-14: the three front ToFs read 0 when clear and
  changed under a hand, often all three at once (the guide's photo puts them side by side,
  the side beams crossing; p. 43). `numObjDet*` stayed 0 even then, and the second to
  fourth objects stayed -1 (65535 on the Left ToF). The Center, Right, and Back ToF
  timestamps that looked stuck are 16-bit: they wrap every 65.5 s and do update
- [ ] Whether Buddy itself stops the wheels at a ledge. The guide names no such stop, and
  with our checks off, steps ran through ledge sensor errors (2026-12-14). The alarms at
  12:30 came while the checks were still on, so no step ran then. The lift test is in Next
  test session
- [x] The robot's BuddyOS accepts the low-acceleration form of `moveBuddy` (2026-12-14)
- [x] A positive speed with a positive distance is forward (2026-12-14)
- [x] A positive speed with a negative distance moves Buddy backward (2026-12-14). Buddy
  refused a negative head speed on 2026-12-07, so a step keeps its speed positive
- [ ] What a distance sensor reads for something closer than it can measure (if it reads 0,
  the checks see a clear path). On 2026-12-14 the Right US read 0, with no echo, for 20 s
  while a hand was "covering better" (12:49:50 to 12:50:08 Chicago); which window the hand
  covered is not known
- [ ] A couch was lost by the ToFs on the way in. On 2026-12-14 (12:44:03 to 12:44:19
  Chicago) six forward steps drove Buddy up to the back of a couch. The Right US followed
  it from 578 to about 112 mm. The Right ToF agreed with it to 287 mm, then read 0
  (nothing) for the rest of the way, and the Center and Left ToFs never saw it. A hand in
  front of a window read 23 to 30 mm on every ToF, so the ToFs can measure that close; the
  couch probably left their beams. With the 30 cm stop distance, only the Right ToF's 287
  mm or the Right US would have stopped Buddy; at 20 cm, only the Right US (194 mm). The
  Left US, which is stuck, could not have. The logs hold one reading a second, so readings
  between them are not known. Repeat with something large and low on each side of the
  front
- [ ] One backward step (12:45:20 Chicago) was cut short after 0.5 s by our own check that
  body readings arrive at least every 300 ms; they come 6 to 13 times a second. Buddy
  answered the move "Cancelled" before it sent the stop's brake, and our code ended the step
  on that answer: it disabled the wheels before the brake went out, and the page showed
  "The wheel move failed (Cancelled)". The brake then answered `NOK`, probably because the
  wheels were already disabled. The next backward step "finished" 10 ms after it was sent,
  so it probably did not move. Changed on 2026-12-15, not yet run on the robot: the limit is
  500 ms, and a stop ends its own step after the brake, keeping its own reason. The checks
  are in Next test session
- [x] Turns in place, 15° per command at no more than 30°/s, behind the same lock, checked
  against every distance sensor, front and back (`WheelMotors`, `WheelSafety`; written
  2026-12-07, ran on 2026-12-14)
- [x] Which way Buddy turns: Left and Right turned as labelled, as reported on 2026-12-14. A
  turn sends a positive speed and a signed angle: positive for left (counter-clockwise seen
  from above), negative for right
- [x] A 15° turn at the lowest acceleration takes 1.3 to 1.4 s, and a 10 cm step 1.3 to
  1.7 s (2026-12-14)
- [ ] Whether a turn should need the back sensor. As built, anything within 15 cm of any
  distance sensor refuses a turn
- [ ] No sensor looks sideways, so a turn cannot see something right beside Buddy. Keep
  both sides clear when turning
- [ ] Driving while W, A, S, or D is held on the Robot view (`drive_wheels`,
  `WheelMotors.drive`, and the page's `useHeldKeys`; written 2026-12-16, not yet run on
  the robot). It uses the steps' speeds, 0.10 m/s and 30°/s, and stops by itself half a
  second after the last command. Two keys together drive a curve. Buddy's own routines use
  the same SDK command, and the logs show it holding a speed until a zero is sent. The
  keys follow the "game style" layout chosen on 2026-12-16: W, A, S, and D drive the body,
  the arrow keys turn the head while held, and C straightens it. The checks are in Next
  test session
- [ ] The only sensor override is the all-or-nothing `CHECK_SENSORS` switch above

## Chat

- [ ] Chats ended by themselves several times on 2026-11-30. The one in the saved logs was
  `UserIntent`: its end-chat phrases match inside longer sentences ("that's it" ended a chat
  mid-sentence). Closing or recreating the screen also ends a chat (`MainActivity.onDestroy`
  calls `StatusController.stop`). Since 2026-12-07 the log names what ended each chat (the
  button, the phrase that matched, or the screen closing), and the screen's pause, resume,
  and stop
- [ ] On 2026-12-14 Companion closed the app twice (12:32:28 and 12:37:01 Chicago), ending
  both chats ("the app screen closed"). Each time Buddy's own launcher had come back on
  screen about 1.5 s before (BuddyCore logs "retour au mode silencieux"), and Companion then
  counted the app's task as finished. The person at the robot probably pressed the menu
  button that stays on Buddy's screen while an app is open, to restart the app. If so,
  opening the menu ends the chat. The check is in Next test session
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
- [ ] Backend: saving media, and saving the latency numbers (they are live only; decided
  2026-12-07)
- [ ] Navigation and mapping: started 2026-12-16 in `robot-navigation-v1`. It draws what the
  camera shows on the Robot view. Next is finding Buddy's place again after a restart, then
  named rooms, then driving to one

## Maybe (left from the first media design)

Details: [media-implementation-plan.md](update-plans/media-implementation-plan.md).

- [ ] Head control refactor: gestures split out, the head shared safely with animations, and a
  head-only stop
- [ ] Absolute head poses, batched telemetry
- [ ] Command timeouts, duplicate ids, `command_result`
- [ ] Stop both features when the app goes to the background
- [ ] Automated tests for the media protocol
