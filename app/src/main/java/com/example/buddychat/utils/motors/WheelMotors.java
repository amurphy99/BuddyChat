/* Move Buddy one short, slow step, straight or turning, behind a lock and safety checks.
--------------------------------------------------------------------------------
`com.example.buddychat.utils.motors.WheelMotors`

The backend's move_wheels command asks for one step
(`docs/communication-protocol/buddy-media-protocol.md`): STEP_DISTANCE_M forward
or backward at STEP_SPEED_MPS, or TURN_ANGLE_DEG to the left or right at
TURN_SPEED_DEG_PER_SEC, with the SDK's lowest acceleration, after which the
wheels are disabled again. A step runs only while the wheels are unlocked, which
the person beside Buddy does on its screen. WheelSafety checks the body sensors
before the step and on every reading during it.

A running step is stopped with the SDK's emergency stop by whichever thread
notices the reason: a blocking or silent sensor, a touch on Buddy, stop_wheels,
Video turning off, the chat ending, or the app closing. The calls that start a
step go through the motor thread HeadMotors owns.

NOTE: Steps ran on the robot on 2026-12-14 with WheelSafety's sensor checks
      off, and each went the way it is named. A step keeps its speed positive,
      as the robot refused a negative head speed on 2026-12-07: Backward sends
      a negative distance, as goStraightNoPrecision takes one (guide 2.4,
      p. 37), and a turn's angle is positive for left (counter-clockwise seen
      from above) and negative for right.

*/
package com.example.buddychat.utils.motors;

import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.Nullable;

import java.util.Locale;

// Buddy SDK
import com.bfr.buddy.usb.shared.BodySensorData;
import com.bfr.buddy.usb.shared.IUsbCommadRsp;
import com.bfr.buddysdk.BuddySDK;
import com.bfr.buddysdk.services.ModuleUSB;

// From this project
import com.example.buddychat.chat.StatusController;
import com.example.buddychat.utils.UiUtils;


// ================================================================================
// Wheel Motors
// ================================================================================
// Run one guarded wheel step at a time, and stop it from any thread
public final class WheelMotors {
    private static final String TAG = "[DPU_WheelMotors]";
    private WheelMotors() {}  // Static-only class

    // One straight step (BuddySDK guide 2.4, p. 36: this moveBuddy form takes up to 0.56 m/s)
    private static final float STEP_SPEED_MPS  = 0.10f;  // Linear speed of a step
    private static final float STEP_DISTANCE_M = 0.10f;  // Distance one command moves Buddy

    // One turn in place (BuddySDK guide 2.4, p. 35: rotateBuddy takes 30 to 100 degrees per second)
    private static final float TURN_SPEED_DEG_PER_SEC = 30f;  // The slowest turn the SDK takes
    private static final float TURN_ANGLE_DEG         = 15f;  // Angle one command turns Buddy

    // Step timing (a step should take between one and two seconds)
    private static final long COOLDOWN_MS       = 1_000L;  // Wait after a step ends before the next may start
    private static final long MOVE_TIMEOUT_MS   = 4_000L;  // Stop a step the SDK has not reported finished by then
    private static final long SENSOR_MAX_AGE_MS =   500L;  // Oldest body reading a step may rely on (they arrive 6 to 13 times a second)
    private static final long WATCH_INTERVAL_MS =   100L;  // How often a running step's deadline and sensor feed are checked

    // Steps the backend can request over the media socket (a turn is in place)
    public enum Direction { FORWARD, BACKWARD, TURN_LEFT, TURN_RIGHT }

    // Lock and step state (read from several threads; a step starts and ends under the class lock)
    private static volatile boolean          unlocked;                        // Set on Buddy's screen; cleared by every shutdown
    private static volatile boolean          moving;                          // A step is being enabled or is running
    private static volatile boolean          stopping;                        // A stop is braking the current step, and will end it
    private static volatile Direction        direction = Direction.FORWARD;   // Direction of the current or last step
    private static volatile long             deadlineMs;                      // When the current step counts as overdue (elapsedRealtime clock)
    @Nullable private static volatile String lastStop;                        // Why the last step was cut short (null when it finished)
    private static int                       moveId;                          // Tells the current step's SDK callbacks from an earlier step's
    private static long                      readyAtMs;                       // Earliest start of the next step (elapsedRealtime clock)

    // Newest body reading and when it arrived (written on the USB callback thread)
    @Nullable private static volatile BodySensorData latestBody;
    private static volatile long                     latestBodyMs;  // elapsedRealtime clock

    // Screen to notify when the lock changes (set on the main thread)
    @Nullable private static volatile Runnable listener;

    // Check on the running step, posted to the motor thread while one runs
    private static final Runnable WATCH = WheelMotors::watch;


    // --------------------------------------------------------------------------------
    // Lock
    // --------------------------------------------------------------------------------
    // Report the lock, a running step, and why the last step was cut short
    public static boolean          isUnlocked() { return unlocked; }
    public static boolean          isMoving  () { return moving;   }
    @Nullable public static String lastStop  () { return lastStop; }

    // Register the screen to notify when the lock changes (null unregisters it)
    public static void setListener(@Nullable Runnable value) { listener = value; }

    // Unlock the wheels from Buddy's screen (only during a chat, as each chat starts locked)
    public static void unlock() {
        if (!StatusController.isActive()) { UiUtils.showToast("Start the chat before unlocking the wheels"); return; }
        setUnlocked(true, "the Wheels button");
    }

    // Lock the wheels, stopping a running step (runs in every shutdown, locked or not)
    public static void lock(String reason) {
        stop(reason);
        if (unlocked) setUnlocked(false, reason);
    }

    // Record the lock's new state and tell the screen
    private static void setUnlocked(boolean value, String reason) {
        unlocked = value;
        Log.i(TAG, String.format("%s Wheels %s: %s", TAG, value ? "unlocked" : "locked", reason));
        final Runnable current = listener;  // Read once (the screen can unregister from the main thread)
        if (current != null) current.run();
    }


    // --------------------------------------------------------------------------------
    // Step
    // --------------------------------------------------------------------------------
    // Start one step; null when it started, otherwise why it was refused
    @Nullable public static synchronized String step(Direction wanted) {
        // 1) Refuse while locked, busy, cooling down, or blocked
        final long   now     = SystemClock.elapsedRealtime();
        final String refusal = refusal(wanted, now);
        if (refusal != null) { Log.w(TAG, String.format("%s %s step refused: %s", TAG, wanted, refusal)); return refusal; }

        // 2) Claim the wheels for this step (the direction is set before `moving`, which the sensor thread reads first)
        final int id = ++moveId;
        direction  = wanted;
        lastStop   = null;
        stopping   = false;
        deadlineMs = now + MOVE_TIMEOUT_MS;
        moving     = true;
        final boolean turn = (wanted == Direction.TURN_LEFT) || (wanted == Direction.TURN_RIGHT);
        if (turn) { Log.i(TAG, String.format(Locale.ROOT, "%s %s step starting (%.0f degrees at %.0f degrees/s)", TAG, wanted, TURN_ANGLE_DEG,  TURN_SPEED_DEG_PER_SEC)); }
        else      { Log.i(TAG, String.format(Locale.ROOT, "%s %s step starting (%.2f m at %.2f m/s)",             TAG, wanted, STEP_DISTANCE_M, STEP_SPEED_MPS        )); }

        // 3) Enable the wheels and move, and watch the step until it ends
        HeadMotors.motor.post(() -> enableThenMove(id, wanted));
        HeadMotors.motor.postDelayed(WATCH, WATCH_INTERVAL_MS);
        return null;
    }

    // Why a step may not start now (null when it may)
    @Nullable private static String refusal(Direction wanted, long now) {
        // The wheels move only when unlocked, one step at a time, with a pause between steps
        if (!unlocked      ) { return "Wheels are locked (unlock them on Buddy's screen)"; }
        if (moving         ) { return "Wheels are busy";                                   }
        if (now < readyAtMs) { return "Wait a moment between wheel moves";                 }

        // The sensors must be reporting now (an old reading cannot show what is in the way)
        final BodySensorData body = latestBody;
        if ((body == null) || (now - latestBodyMs > SENSOR_MAX_AGE_MS)) return "Body sensors are not reporting";
        return WheelSafety.blocked(wanted, body);
    }

    // Enable both wheels, then send the move from the motor thread, not from the SDK's answer
    private static void enableThenMove(int id, Direction wanted) {
        BuddySDK.USB.enableWheels(true, new IUsbCommadRsp.Stub() {
            @Override public void onSuccess(String result) { HeadMotors.motor.post(() -> startMove(id, wanted));             }
            @Override public void onFailed (String error ) { endMove(id, "The wheels could not be enabled (" + error + ")"); }
        });
    }

    // Send the move, unless the step was stopped while the wheels were being enabled
    private static synchronized void startMove(int id, Direction wanted) {
        /*
        The SDK answers "OK" when the move starts, "WHEEL_MOVE_FINISHED" when Buddy has
        covered the distance or the angle, and "NOK" when it refuses.
        */
        // The wheels must not start after a stop (its disable may have run before this step's enable)
        if ((id != moveId) || !moving) { disableWheels(); return; }

        // End the step when the SDK reports the move finished or refused
        final IUsbCommadRsp answer = new IUsbCommadRsp.Stub() {
            @Override public void onSuccess(String result) {
                if      (result.equals("WHEEL_MOVE_FINISHED")) { endMove(id, null                          ); }
                else if (result.equals("NOK"                )) { endMove(id, "Buddy refused the wheel move"); }
            }
            @Override public void onFailed(String error) { endMove(id, "The wheel move failed (" + error + ")"); }
        };

        // Straight (no angular speed) or in place, at the lowest acceleration the SDK names
        // NOTE: unverified; the speed stays positive and the distance's or angle's sign picks the way
        final ModuleUSB.BuddyAccelerations gentle = ModuleUSB.BuddyAccelerations.LOW;
        switch (wanted) {
            case FORWARD    : BuddySDK.USB.moveBuddy  (STEP_SPEED_MPS, 0f,  STEP_DISTANCE_M,    gentle, answer); break;
            case BACKWARD   : BuddySDK.USB.moveBuddy  (STEP_SPEED_MPS, 0f, -STEP_DISTANCE_M,    gentle, answer); break;
            case TURN_LEFT  : BuddySDK.USB.rotateBuddy(TURN_SPEED_DEG_PER_SEC,  TURN_ANGLE_DEG, gentle, answer); break;
            case TURN_RIGHT : BuddySDK.USB.rotateBuddy(TURN_SPEED_DEG_PER_SEC, -TURN_ANGLE_DEG, gentle, answer); break;
            default         : throw new IllegalStateException("Unhandled wheel step: " + wanted);
        }
    }

    // End the step when the SDK reports it finished or failed (failure is null after a finished step)
    private static synchronized void endMove(int id, @Nullable String failure) {
        // A stopped step's late callback must not end the step that followed it
        if ((id != moveId) || !moving) { return; }

        // A stop ends its own step (the SDK answers "Cancelled" before the stop's brake)
        if (stopping) { return; }

        release(failure);
        if (failure == null) { Log.i(TAG, String.format("%s %s step finished",   TAG, direction         )); }
        else                 { Log.w(TAG, String.format("%s %s step failed: %s", TAG, direction, failure)); }
    }


    // --------------------------------------------------------------------------------
    // Stop
    // --------------------------------------------------------------------------------
    // Stop a running step at once (from any thread; does nothing when no step is running)
    public static void stop(String reason) {
        /*
        On 2026-12-14 the SDK answered the move "Cancelled" before it sent the brake, so
        `stopping` keeps endMove from disabling the wheels first and from replacing `reason`.
        */
        if (!moving) return;

        // 1) Brake before waiting for the lock (the SDK stops with its highest deceleration; guide 2.4, p. 35)
        stopping = true;
        BuddySDK.USB.emergencyStopMotors(new IUsbCommadRsp.Stub() {
            @Override public void onSuccess(String result) { Log.i(TAG, String.format("%s Emergency stop sent: %s", TAG, result)); }
            @Override public void onFailed (String error ) { onStopFailed(error); }
        });

        // 2) End the step, unless another thread already did
        synchronized (WheelMotors.class) {
            if (!moving) return;
            release(reason);
            Log.w(TAG, String.format("%s %s step stopped: %s", TAG, direction, reason));
        }
    }

    // Tell the person beside Buddy that the SDK did not confirm the stop (Logcat is not visible to them)
    private static void onStopFailed(String error) {
        Log.e(TAG, String.format("%s Emergency stop failed: %s", TAG, error));
        UiUtils.showToast("Buddy did not confirm the wheel stop");
    }

    // Free the wheels for the next step and disable them (called under the class lock)
    private static void release(@Nullable String cutShortBy) {
        moving    = false;
        lastStop  = cutShortBy;
        readyAtMs = SystemClock.elapsedRealtime() + COOLDOWN_MS;
        disableWheels();
    }

    // Disable both wheels
    private static void disableWheels() {
        BuddySDK.USB.enableWheels(false, new IUsbCommadRsp.Stub() {
            @Override public void onSuccess(String result) { Log.d(TAG, String.format("%s Wheels disabled: %s",          TAG, result)); }
            @Override public void onFailed (String error ) { Log.w(TAG, String.format("%s Wheels were not disabled: %s", TAG, error )); }
        });
    }


    // --------------------------------------------------------------------------------
    // Sensor Input and Watch
    // --------------------------------------------------------------------------------
    // Keep the newest body reading, and stop a running step that it blocks (called for every reading)
    public static void onBodyReading(BodySensorData body) {
        latestBody   = body;
        latestBodyMs = SystemClock.elapsedRealtime();
        if (!moving) return;

        final String block = WheelSafety.blocked(direction, body);
        if (block != null) stop(block);
    }

    // A touch on Buddy during a step stops it and locks the wheels (the stop for the person beside Buddy)
    public static void onTouched() {
        if (moving) lock("Buddy was touched");
    }

    // Stop a running step that is overdue or has lost its sensor feed (runs on the motor thread)
    private static void watch() {
        if (!moving) { return; }
        final long now = SystemClock.elapsedRealtime();
        if      (now - latestBodyMs > SENSOR_MAX_AGE_MS) { stop("Body sensors stopped reporting");        }
        else if (now                > deadlineMs       ) { stop("The wheel move did not finish in time"); }
        else                                             { HeadMotors.motor.postDelayed(WATCH, WATCH_INTERVAL_MS); }
    }
}
