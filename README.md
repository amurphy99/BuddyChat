# BuddyRobot Speech System Integration

Buddy robot "frontend" implementation with our chat app.

* Most of the relevant code is inside `app/src/main/java/com.example.buddychat/`
* Full app runs from `MainActivity.java`
* UI for buttons and text is loaded in from `app/src/main/res/layout/activity_main.xml`
  * Then inside of `MainActivity.java` you can attach listeners to the buttons and programmatically modify each element as needed.

```
======================================================================================
                                  SYSTEM ARCHITECTURE
======================================================================================

                                +---------------------------+
                                |      MainActivity         |
          +-------------------- |  (UI Shell & Lifecycle)   |
          |                     | - Toggle Button           |
          |                     | - Shows Connection State  | 
          |                     +-------------+-------------+
          |                                   |
          |                                   v
          |                   +-------------------------------+
          |                   |       StatusController        |
          |                   |         (The Brain)           | <--------------------+
          |                   |  - Manages Chat State         |                      |
          |                   |  - Coordinates Wake/Sleep     |                      |
          |                   +---------------+---------------+                      |
          |                                   |                                      |
          |             +---------------------+-----------------------+              |
          v             |                     |                       |              |
+---------+-----------+ |           +---------+---------+   +---------+----------+   |
|     TokenManager    | |           | ChatSocketManager |   |   BehaviorTasks    |   |
|   (Auth Service)    | |           |     (Network)     |   |  (Animation/Body)  |   |
| - Login on startup  | |           +---------+---------+   | - Sleep Loop       |   |
| - 14m Auto-Refresh  | |                     ^             | - Wake Up (Once)   |   |
+---------------------+ |                     |             +--------------------+   |
                        |                     v                                      |
                        |            [ Cloud / AI Backend ]                          |
                        |                                                            |
              +---------+----------+                      +----------------------+   |
              |      BuddySTT      |                      |       BuddyTTS       |   |
              |       (Ears)       |                      |       (Voice)        | --+
              | - Mic Handling     |                      | - Speaking Logic     |
              | - Stop Word Check  |                      +----------------------+
              | - Not paused while |
              |   Buddy talks      |
              +---------+----------+
                        | (Sends text directly)
                        v
              +---------+---------+
              | ChatSocketManager |
              +-------------------+
```


<hr>

# ToDo
* It could be interesting to resume STT after buddy starts talking, and make it so he will stop if he hears you
  * e.g. if you talk over him and he hears it, he will stop

* Add the no instances thing to more classes...
* Maybe move audio_triangulation into sensors ?

* There is some more about this in `ProfileManager` but I don't have a way to update the text on screen anymore...
  * There was an idea to do it in a way kind of similar to the UIUtils class, but I don't remember how...
  * Also more in `UiUtils`

### If i am able to access the logs during a live chat, there are a bunch of things I need to do
  * Figure out if the emotion should be set with the behaviors (also should it be before or after?)
  * Figure out why sometimes when it wakes up it also does a little movement with the wheels

### Things to watch for when testing
* Should we use speak happy ever (especially on wakeup)?
* On wakeup does it do the wheels spinning back and forth thing?
* IDK


### New stuff from testing 01/21:
* Need to cancel the login when stuff happens










<hr>

## 🏗 Architecture

Not exact -- some systems offload functionality to other helpers.

### 🧠 Core Logic
* **`StatusController`**: The central "Brain." Manages the state (Starting, Active, Stopping) and coordinates websocket & SDK services.
* **`MainActivity`**: The "Remote Control." Handles UI and initializes the Robot SDK, but delegates all logic to the Controller.

### 🌐 Network Layer
* **`TokenManager`**: Background class that handles authentication and automatically refreshes API tokens every 14 minutes.
* **`ChatSocketManager`**: Manages the WebSocket connection to the backend AI, including connection retries and JSON formatting.
* **`MessageHandler`**: Handles the reception of messages from the backend (e.g. chat responses, emotions to display, etc.).

### 🤖 Hardware Wrappers
* **`BuddySTT`**: Handles Speech-to-Text. Listens continuously from the start of a chat until the goodbye, including while Buddy speaks (the pause in `STTCallbacks` is commented out).
* **`BuddyTTS`**: Handles Text-to-Speech, with Buddy's mouth animation, and runs a callback when the speech ends. It does not pause STT.
* **`BehaviorTasks`**: Manages physical animations (like "Wake Up" and "Sleep").
* **`HeadMotors`**: Nods, shakes, and the five head looks the backend can ask for (a 15° step up, down, left, or right, and center); it also turns the head while the admin holds an arrow key on the Robot view, and stops any head move. It owns the motor thread that every motor command goes through.
* **`WheelMotors`**: Moves Buddy one short, slow step when the backend asks (10 cm forward or backward, or a 15° turn in place), or drives it slowly while the admin holds a key (W, A, S, or D on the Robot view), and stops either from any thread. A drive ends by itself half a second after the last command that asks for it. The wheels stay locked until someone unlocks them on Buddy's screen. **`WheelSafety`** holds the rules that refuse or stop a step or a drive: a ledge sensor's alarm, or a distance sensor that is in error, switched off, or sees something too close.
* **`WheelOdometry`**: Adds up how far the wheels moved Buddy into its position and heading since the app started. Each camera image on the media socket carries them, with the head's angles, and the Robot view draws the path.

### 🎛 Optional Buttons (off by default, usable once a chat is running)
* **Backend ASR** (bottom right) -> **`BackendSTT`**: Stops Buddy's own STT and streams the microphone to the backend on the chat socket instead. Pressing it again switches back. The first press asks for Android's microphone permission.
* **Video** (bottom left) -> **`MediaSocketManager`**: Opens a second socket (`/ws/buddy-media/`) and sends camera JPEGs (**`CameraFrames`**), 5 per second unless the backend asks for another rate (1 to 20), plus the latest reading from every sensor (**`SensorListener`**) 5 times per second. **`MediaStats`** counts and times the frames for the state Buddy reports, and counts the commands Buddy has answered; each image carries that count, so the admin page can time a command to the first picture taken after it. Over this socket the backend can turn the head with five look commands (`HeadMotors.look`) or while a key is held (`HeadMotors.drive`), stop it (`HeadMotors.stop`), ask for one wheel step (`WheelMotors.step`), drive while a key is held (`WheelMotors.drive`), and stop the wheels.
* **Wheels** (bottom center) -> **`WheelMotors`**: Unlocks the wheels for the backend's wheel steps and drives, or locks them again. They are locked at the start of every chat, and a touch on Buddy during a move stops it and locks them. Without Video on, no wheel command can arrive.
* The wire format for all of it is in `docs/communication-protocol/buddy-media-protocol.md`. A lost connection or failed switch shows a toast and turns that feature off; the chat keeps running. A failed camera grab, head move, or wheel step is only logged, and Video keeps streaming.

<hr>


```
======================================================================================
                             SYSTEM LIFECYCLE & DATA FLOW
======================================================================================

1. STARTUP SEQUENCE
   [User Click] -> StatusController.start()
        |
        +--> BuddySTT.start() (keeps listening until the chat ends, even while Buddy talks)
        +-- (Async) --> ChatSocketManager.connect()
                           |
                           +-- [Success] --> StatusController.startSuccess()
                                                  |
                                                  +--> BehaviorTasks.Wake()
                                                  +--> BuddyTTS.speak("Hello")

2. ACTIVE CHAT LOOP
   [User Speech]
        |
        v
   [BuddySTT] -> (Filter: Is Chat Active?)
        |
        +-- [Yes] --> ChatSocketManager.sendString(text) ----> [CLOUD]
        |
        +-- [No]  --> (Ignore)

3. SHUTDOWN SEQUENCE
   [Stop Click] OR [Token Error] OR [User says "Goodbye"]
        |
        v
   StatusController.stop()
        |
        +--> ChatSocketManager.endChat()
        +--> BuddyTTS.speak("Goodbye")
                |
                +-- [Done] --> BuddySTT.pause() + BehaviorTasks.Sleep()
```






