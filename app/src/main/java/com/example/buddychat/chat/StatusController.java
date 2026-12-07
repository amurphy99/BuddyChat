package com.example.buddychat.chat;

import android.util.Log;

import java.util.concurrent.atomic.AtomicBoolean;

// Buddy SDK
import com.bfr.buddy.ui.shared.FacialExpression;
import com.bfr.buddy.ui.shared.LabialExpression;

// From this project
import com.example.buddychat.network.media.MediaSocketManager;
import com.example.buddychat.network.ws.ChatSocketManager;
import com.example.buddychat.stt.BackendSTT;
import com.example.buddychat.stt.BuddySTT;
import com.example.buddychat.tts.BuddyTTS;
import com.example.buddychat.utils.UiUtils;
import com.example.buddychat.utils.behavior.BehaviorTasks;
import com.example.buddychat.utils.behavior.Emotions;
import com.example.buddychat.utils.motors.WheelMotors;

// ================================================================================
// StatusController
// ================================================================================
/** StatusController <br>
 * Control the chat starting and ending. Includes processes like STT, TTS, the
 * WebSocket connection, and the beginning/ending behaviors (sleep/wake). */
public final class StatusController {
    private static final String TAG = "[DPU_StatusController]";
    private StatusController() {} // no instances

    // Thread-safe flag: true = Awake, Talking, WS Connected; false = Asleep, Idle, WS Disconnected
    private static final AtomicBoolean isChatActive = new AtomicBoolean(false);
    public static boolean isActive() { return isChatActive.get(); }

    // Flag for if the user clicks the stop button while we are still connecting the websocket
    private static final AtomicBoolean stopRequested = new AtomicBoolean(false);

    // --------------------------------------------------------------------------------
    // Public API (start & stop)
    // --------------------------------------------------------------------------------
    /** Called by MainActivity (Button Press) or `utils.sensors.TouchSensors`.
     * Start "stage 1" -- initializes TTS & STT + WebSocket connection. If WS is succeeds it triggers start "stage 2." */
    public static void start() {
        if (isChatActive.get()) { Log.w(TAG, String.format("%s Start called, but chat is already active. Ignoring.", TAG)); return; }
        stopRequested.set(false); // Reset flag
        Log.i(TAG, String.format("%s Starting Chat Sequence (Stage 1)...", TAG));

        // 1. Enable all of the "basic processes" ToDo: STT should be enabled, but it might be paused
        //BuddyTTS.start();  // LoadTTS is already done in MainActivity, so that is always ready (just calling it for fun)
        BuddySTT.start();  // Starting STT here ToDo: I still think I call this in other files, but going to try here again

        // 2. Connect to WebSocket (async)
        ChatSocketManager.connect(); // The SocketManager will call 'startSuccess()' if it works, or 'showError()' if it fails.
    }

    // Stop the chat cleanly, logging what asked for it (the button, a spoken phrase, or the screen closing)
    public static void stop(String reason) {
        stopRequested.set(true); // Raise flag immediately
        stopInternal(reason);
    }


    // --------------------------------------------------------------------------------
    // Callbacks (Called by ChatSocketManager)
    // --------------------------------------------------------------------------------
    /** Stage 2: WebSocket is connected. The robot is now "Online". Wake up the robot and say hello. */
    public static void startSuccess() {
        // GATEKEEPER CHECK: Immediately kill the socket we just opened
        if (stopRequested.get()) {
            Log.w(TAG, "Socket connected, but Stop was requested. Aborting WakeUp.");
            ChatSocketManager.endChat();
            return;
        }
        // Successfully start the websocket connection; handle the robots startup
        Log.i(TAG, String.format("%s WebSocket Connected. Entering Stage 2 (Wake Up).", TAG ));
        UiUtils.showToast("Chat Connected!");
        updateState(true);
        playBeginning(); // Play "Wake Up" behavior
    }

    /** Called if the connection fails (after retries). Log error & shutdown. */
    public static void showError(String errorMsg) {
        Log.e(TAG, String.format("%s Chat failed to start: %s", TAG, errorMsg));
        UiUtils.showToast("Connection Error: " + errorMsg);
        stopInternal("System Error");
    }


    // --------------------------------------------------------------------------------
    // Internal Logic
    // --------------------------------------------------------------------------------
    /** Force reset all state variables. Call ONLY from MainActivity.onCreate. */
    public static void forceReset() {
        isChatActive .set(false);
        stopRequested.set(false);
    }

    /** Internal logic for ending a chat. */
    private static void stopInternal(String reason) {
        Log.i(TAG, String.format("%s Stopping Chat. Reason: %s", TAG, reason));

        // 1. Check if we were actually awake
        boolean wasAwake = isChatActive.get();
        updateState(false); // Mark as offline immediately

        // 2. Turn off Backend ASR and Video, and lock the wheels (nothing happens when they are already off or locked)
        BackendSTT        .reset();
        MediaSocketManager.stop ("the chat ended");
        WheelMotors       .lock ("the chat ended");

        // 3. Kill the Network -- ToDo: Do I need to guard for if the chat wasn't active?
        ChatSocketManager.endChat(); // Sends "end_chat" JSON and closes socket

        // 4. If we were awake, be polite before dying. If we weren't awake (e.g., error during startup), just ensure the sleep pose is held.
        if (wasAwake) { UiUtils.showToast("Chat ended, Goodbye!"); playEnding(); }
        else          { Log.d(TAG, String.format("%s Robot was not active, skipping goodbye animation.", TAG)); }
    }


    // --------------------------------------------------------------------------------
    // Behavior Utilities (for start/end) (handles start & pause/stop of STT+TTS)
    // --------------------------------------------------------------------------------
    /** Play wakeup animation, say initial message, & start speech-to-text. */
    private static void playBeginning() {
        Log.i(TAG, String.format("%s --- >>> Playing beginning behavior <<< ---", TAG));
        BuddyTTS.start();

        // Wake Buddy up from the "SLEEP" BI
        BehaviorTasks.startWakeUpTask(() -> {
            Emotions.setMood(FacialExpression.SURPRISED, 3_000L);

            // Say Hello & start STT -- ToDo: Should I use "speak happy" here?
            //BuddyTTS.speak("Hello! How are you doing today?", LabialExpression.SPEAK_HAPPY, BuddySTT::start);
            BuddyTTS.speak("Hello! How are you doing today?", LabialExpression.SPEAK_HAPPY, ()->{});
        });
    }

    /** Say final message, disable TTS+STT, and start sleep animation. */
    private static void playEnding() {
        Log.i(TAG, String.format("%s --- >>> Playing ending behavior <<< --- ", TAG));

        // Say "goodbye" before doing the sleep animation
        BuddyTTS.speak("Okay, thank you for talking today!", () -> {
            Emotions.setMood(FacialExpression.TIRED);

            // Toggle STT+TTS off
            BuddyTTS.stop ();
            BuddySTT.pause();
            Log.i(TAG, String.format("%s Chat ended; STT & TTS paused.", TAG));

            // Start the sleep animation
            BehaviorTasks.startSleepTask();
        });
    }


    // ================================================================================
    // Chat Status Listeners (used in MainActivity for UI updates)
    // ================================================================================
    // Define interface for the UI to listen to
    public interface StateListener {
        void onStateChange(boolean isActive);
    }

    private static StateListener uiListener;

    // Allow MainActivity to register itself
    public static void setListener(StateListener listener) {
        uiListener = listener;
    }

    // Update the internal helpers to notify the listener
    private static void updateState(boolean active) {
        isChatActive.set(active);
        if (uiListener != null) { uiListener.onStateChange(active); }
    }


}
