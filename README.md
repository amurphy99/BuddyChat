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

### 🎛 Optional Buttons (off by default, usable once a chat is running)
* **Backend ASR** (bottom right) -> **`BackendSTT`**: Stops Buddy's own STT and streams the microphone to the backend on the chat socket instead. Pressing it again switches back. The first press asks for Android's microphone permission.
* **Video** (bottom left) -> **`MediaSocketManager`**: Opens a second socket (`/ws/buddy-media/`) and sends camera JPEGs (**`CameraFrames`**) plus the latest reading from every sensor (**`SensorListener`**) about 5 times per second. The backend can turn the head with five look commands (`HeadMotors.look`).
* The wire format for both is in `docs/communication-protocol/buddy-media-protocol.md`. A lost connection or failed switch shows a toast and turns that feature off; the chat keeps running. A failed camera grab or head move is only logged, and Video keeps streaming.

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






