/* Move Buddy slowly, by steps or while a key is held, behind a lock and checks.
--------------------------------------------------------------------------------
`com.example.buddychat.utils.motors.WheelMotors`

The backend's move_wheels command asks for one step
(`docs/communication-protocol/buddy-media-protocol.md`): STEP_DISTANCE_M forward
or backward at STEP_SPEED_MPS, or TURN_ANGLE_DEG to the left or right at
TURN_SPEED_DEG_PER_SEC, with the SDK's lowest acceleration, after which the
wheels are disabled again. Its drive_wheels command, repeated while a key is
held on the admin page, drives Buddy at the same speeds until it says the key is
up. A drive ends by itself DRIVE_TIMEOUT_MS after the last command, so a lost
connection cannot leave Buddy driving.

The wheels move only while they are unlocked, which the person beside Buddy does
on its screen. WheelSafety checks the body sensors before a move and on every
reading during it. A running move is stopped with the SDK's emergency stop by
whichever thread notices the reason: a blocking or silent sensor, a touch on
Buddy, stop_wheels, Video turning off, the chat ending, or the app closing. The
calls that start a move go through the motor thread HeadMotors owns.

NOTE: Steps ran on the robot on 2026-12-14 with WheelSafety's sensor checks
      off, and each went the way it is named. A step keeps its speed positive,
      as the robot refused a negative head speed on 2026-12-07: Backward sends
      a negative distance, as goStraightNoPrecision takes one (guide 2.4,
      p. 37), and a turn's angle is positive for left (counter-clockwise seen
      from above) and negative for right.

NOTE: No drive has run on the robot. Companion's own turns show setSpeed holds a
      speed, negative ones included, until a zero speed is sent (logcats of
      2025-09-02 and 2026-12-07). Which sign turns Buddy left is not known:
      rotateBuddy's positive angle does, but the guide gives rotateNoPrecision,
      which also goes out as setSpeed, the opposite sign (p. 37).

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
// Run one guarded step or drive at a time, and stop it from any thread
public final class WheelMotors {
    private static final String TAG = "[DPU_WheelMotors]";
    private WheelMotors() {}  // Static-only class

    // One straight step (BuddySDK guide 2.4, p. 36: this moveBuddy form takes up to 0.56 m/s)
    private static final float STEP_SPEED_MPS  = 0.10f;  // Linear speed of a step
    private static final float STEP_DISTANCE_M = 0.10f;  // Distance one command moves Buddy

    // One turn in place (BuddySDK guide 2.4, p. 35: rotateBuddy takes 30 to 100 degrees per second)
    private static final float TURN_SPEED_DEG_PER_SEC = 30f;  // The slowest turn the SDK takes
    private static final float TURN_ANGLE_DEG         = 15f;  // Angle one command turns Buddy

    // Driving while a key is held (BuddySDK guide 2.4, p. 37: setBuddySpeed takes up to 0.56 m/s and 1.4 rad/s)
    // NOTE: unverified; if the page's A key (left) turns Buddy right, make DRIVE_LEFT_RAD_PER_SEC negative
    private static final float DRIVE_FORWARD_MPS      = STEP_SPEED_MPS;                                  // Linear speed of a drive
    private static final float DRIVE_LEFT_RAD_PER_SEC = (float) Math.toRadians(TURN_SPEED_DEG_PER_SEC);  // Angular speed of a drive to the left

    // Move timing (a step should take between one and two seconds)
    private static final long COOLDOWN_MS       = 1_000L;  // Wait after a step, or a drive that was cut short, before the next move
    private static final long MOVE_TIMEOUT_MS   = 4_000L;  // Stop a step the SDK has not reported finished by then
    private static final long DRIVE_TIMEOUT_MS  =   500L;  // Stop a drive this long after the last command asking for it (the page repeats it every 200 ms)
    private static final long SENSOR_MAX_AGE_MS =   500L;  // Oldest body reading a move may rely on (they arrive 6 to 13 times a second)
    private static final long WATCH_INTERVAL_MS =   100L;  // How often a running move's deadline and sensor feed are checked

    // Steps the backend can request over the media socket (a turn is in place)
    public enum Direction { FORWARD, BACKWARD, TURN_LEFT, TURN_RIGHT }

    // Lock and move state (read from several threads; a move starts and ends under the class lock)
    private static volatile boolean          unlocked;                        // Set on Buddy's screen; cleared by every shutdown
    private static volatile boolean          moving;                          // A step or a drive is being enabled or is running
    private static volatile boolean          driving;                         // The current or last move is a drive, not a step
    private static volatile boolean          stopping;                        // A stop is braking the current move, and will end it
    private static volatile Direction        direction = Direction.FORWARD;   // Direction of the current or last move, which picks its sensor checks
    private static volatile long             deadlineMs;                      // When the current move counts as overdue (elapsedRealtime clock)
    @Nullable private static volatile String lastStop;                        // Why the last move was cut short (null when it finished)
    private static volatile int              moveId;                          // Tells the current move's SDK callbacks from an earlier move's
    private static long                      readyAtMs;                       // Earliest start of the next move (elapsedRealtime clock)

    // The current drive's wish (1, 0, or -1 each way) and the speed commands sent for it (written under the class lock)
    private static int          driveForward;  // 1 forward, -1 backward
    private static int          driveLeft;     // 1 left, -1 right
    private static boolean      driveReady;    // The wheels are enabled, so a speed can be sent
    private static volatile int speedId;       // Tells the newest speed command's SDK answer from a replaced one's

    // Newest body reading and when it arrived (written on the USB callback thread)
    @Nullable private static volatile BodySensorData latestBody;
    private static volatile long                     latestBodyMs;  // elapsedRealtime clock

    // Screen to notify when the lock changes (set on the main thread)
    @Nullable private static volatile Runnable listener;

    // Check on the running move, posted to the motor thread while one runs
    private static final Runnable WATCH = WheelMotors::watch;


    // --------------------------------------------------------------------------------
    // Lock
    // --------------------------------------------------------------------------------
    // Report the lock, a running move, and why the last move was cut short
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

    // Lock the wheels, stopping a running move (runs in every shutdown, locked or not)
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

        // 2) Claim the wheels for this step
        final int     id   = claim(wanted, false, now + MOVE_TIMEOUT_MS);
        final boolean turn = (wanted == Direction.TURN_LEFT) || (wanted == Direction.TURN_RIGHT);
        if (turn) { Log.i(TAG, String.format(Locale.ROOT, "%s %s step starting (%.0f degrees at %.0f degrees/s)", TAG, wanted, TURN_ANGLE_DEG,  TURN_SPEED_DEG_PER_SEC)); }
        else      { Log.i(TAG, String.format(Locale.ROOT, "%s %s step starting (%.2f m at %.2f m/s)",             TAG, wanted, STEP_DISTANCE_M, STEP_SPEED_MPS        )); }

        // 3) Enable the wheels, then move
        HeadMotors.motor.post(() -> enableThen(id, () -> startMove(id, wanted)));
        return null;
    }

    // Take the wheels for a new move, watch it until it ends, and return its id (called under the class lock)
    private static int claim(Direction wanted, boolean drive, long dueMs) {
        // The sensor thread reads `moving` first, so it is set last
        final int id = ++moveId;
        direction  = wanted;
        driving    = drive;
        lastStop   = null;
        stopping   = false;
        deadlineMs = dueMs;
        moving     = true;

        // Drop the last move's watch (a drive can follow another before its next check was due)
        HeadMotors.motor.removeCallbacks(WATCH);
        HeadMotors.motor.postDelayed(WATCH, WATCH_INTERVAL_MS);
        return id;
    }

    // Why a step or a drive may not start now (null when it may)
    @Nullable private static String refusal(Direction wanted, long now) {
        // The wheels move only when unlocked, one move at a time, with a pause after a step
        if (!unlocked      ) { return "Wheels are locked (unlock them on Buddy's screen)"; }
        if (moving         ) { return "Wheels are busy";                                   }
        if (now < readyAtMs) { return "Wait a moment between wheel moves";                 }

        // The sensors must be reporting now (an old reading cannot show what is in the way)
        final BodySensorData body = latestBody;
        if ((body == null) || (now - latestBodyMs > SENSOR_MAX_AGE_MS)) return "Body sensors are not reporting";
        return WheelSafety.blocked(wanted, body);
    }

    // Enable both wheels, then start the move from the motor thread, not from the SDK's answer
    private static void enableThen(int id, Runnable start) {
        BuddySDK.USB.enableWheels(true, new IUsbCommadRsp.Stub() {
            @Override public void onSuccess(String result) { HeadMotors.motor.post(start);                                   }
            @Override public void onFailed (String error ) { endMove(id, "The wheels could not be enabled (" + error + ")"); }
        });
    }

    // Whether a move was stopped while its wheels were being enabled (called under the class lock)
    private static boolean endedEarly(int id) {
        // The stop's disable may have run before this move's enable, so disable again, unless a newer move has the wheels
        if (!moving) { disableWheels(); return true; }
        return id != moveId;
    }

    // Send the move, unless the step was stopped while the wheels were being enabled
    private static synchronized void startMove(int id, Direction wanted) {
        /*
        The SDK answers "OK" when the move starts, "WHEEL_MOVE_FINISHED" when Buddy has
        covered the distance or the angle, and "NOK" when it refuses.
        */
        // The wheels must not start after a stop
        if (endedEarly(id)) return;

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

    // End the move when the SDK reports it finished or failed (failure is null after a finished step)
    private static synchronized void endMove(int id, @Nullable String failure) {
        // A stopped move's late callback must not end the move that followed it
        if ((id != moveId) || !moving) { return; }

        // A stop ends its own move (the SDK answers "Cancelled" before the stop's brake)
        if (stopping) { return; }

        release(failure);
        if (failure == null) { Log.i(TAG, String.format("%s %s finished",   TAG, moveName()         )); }
        else                 { Log.w(TAG, String.format("%s %s failed: %s", TAG, moveName(), failure)); }
    }

    // The current or last move's name in Logcat ("FORWARD step", "TURN_LEFT drive")
    private static String moveName() { return direction + (driving ? " drive" : " step"); }


    // --------------------------------------------------------------------------------
    // Drive
    // --------------------------------------------------------------------------------
    // Start, steer, or keep up a drive (1, 0, or -1 each way; both 0 ends it); null when Buddy drives as asked, otherwise why not
    @Nullable public static String drive(int forward, int left) {
        if ((forward == 0) && (left == 0)) { endDrive(); return null; }
        return driveOn(forward, left);
    }

    // Keep the running drive going, or start one
    @Nullable private static synchronized String driveOn(int forward, int left) {
        // A drive that turns swings the base, so it gets a turn's sensor checks
        final long      now = SystemClock.elapsedRealtime();
        final Direction wanted;
        if      (left    > 0) { wanted = Direction.TURN_LEFT;  }
        else if (left    < 0) { wanted = Direction.TURN_RIGHT; }
        else if (forward > 0) { wanted = Direction.FORWARD;    }
        else                  { wanted = Direction.BACKWARD;   }

        // 1) Already driving: push the deadline back, and send the new speeds when the keys changed
        //    (the next body reading checks a new direction, about 0.1 s later)
        if (moving && driving && unlocked) {
            deadlineMs = now + DRIVE_TIMEOUT_MS;
            if ((forward == driveForward) && (left == driveLeft)) return null;
            direction = wanted;
            setWish(forward, left);
            final int id = moveId;
            HeadMotors.motor.post(() -> sendSpeed(id));
            return null;
        }

        // 2) The page repeats itself until it hears that its drive was cut short, so answer with the reason
        if (!moving && driving && (lastStop != null) && (now < readyAtMs)) return "Stopped: " + lastStop;

        // 3) Refuse a new drive for the same reasons as a step
        final String refusal = refusal(wanted, now);
        if (refusal != null) { Log.w(TAG, String.format("%s %s drive refused: %s", TAG, wanted, refusal)); return refusal; }

        // 4) Claim the wheels, enable them, then send the speeds
        final int id = claim(wanted, true, now + DRIVE_TIMEOUT_MS);
        driveReady = false;
        setWish(forward, left);
        HeadMotors.motor.post(() -> enableThen(id, () -> startDrive(id)));
        return null;
    }

    // Record which way the held keys point (called under the class lock)
    private static void setWish(int forward, int left) {
        driveForward = forward;
        driveLeft    = left;
        Log.i(TAG, String.format(Locale.ROOT, "%s Driving: forward %d, left %d", TAG, forward, left));
    }

    // Send the first speed once the wheels are enabled, unless the drive ended meanwhile
    private static synchronized void startDrive(int id) {
        if (endedEarly(id)) return;
        driveReady = true;
        sendSpeed(id);
    }

    // Send the speeds the held keys ask for (runs on the motor thread)
    private static synchronized void sendSpeed(int id) {
        // Never after a stop, and not before the wheels are enabled (startDrive sends the newest wish then)
        if ((id != moveId) || !moving || stopping || !driveReady) return;

        // Only the newest speed command's answer can end the drive (the SDK may answer "Cancelled" to the one it replaces)
        final int sent = ++speedId;
        BuddySDK.USB.setBuddySpeed(driveForward * DRIVE_FORWARD_MPS, driveLeft * DRIVE_LEFT_RAD_PER_SEC, ModuleUSB.BuddyAccelerations.LOW, new IUsbCommadRsp.Stub() {
            @Override public void onSuccess(String result) { if (result.equals("NOK")) onSpeedFailed(id, sent, "Buddy refused the drive"); }
            @Override public void onFailed (String error ) { onSpeedFailed(id, sent, "The drive failed (" + error + ")");                  }
        });
    }

    // Stop the drive when Buddy refuses its newest speed (it may still be moving at the one before)
    private static void onSpeedFailed(int id, int sent, String failure) {
        HeadMotors.motor.post(() -> { if ((id == moveId) && (sent == speedId) && !stopping) stop(failure); });
    }

    // End the drive because the keys are up (the next one may start at once; does nothing when no drive is running)
    private static void endDrive() {
        if (!moving || !driving) return;

        // Brake before waiting for the lock, as a stop does
        stopping = true;
        brake();
        synchronized (WheelMotors.class) {
            if (!moving) return;
            release(null);
            readyAtMs = 0L;
            Log.i(TAG, String.format("%s %s finished", TAG, moveName()));
        }
    }


    // --------------------------------------------------------------------------------
    // Stop
    // --------------------------------------------------------------------------------
    // Stop a running move at once (from any thread; does nothing when none is running)
    public static void stop(String reason) {
        /*
        On 2026-12-14 the SDK answered the move "Cancelled" before it sent the brake, so
        `stopping` keeps endMove from disabling the wheels first and from replacing `reason`.
        */
        if (!moving) return;

        // 1) Brake before waiting for the lock (the SDK stops with its highest deceleration; guide 2.4, p. 35)
        stopping = true;
        brake();

        // 2) End the move, unless another thread already did
        synchronized (WheelMotors.class) {
            if (!moving) return;
            release(reason);
            Log.w(TAG, String.format("%s %s stopped: %s", TAG, moveName(), reason));
        }
    }

    // Send the SDK's emergency stop
    private static void brake() {
        BuddySDK.USB.emergencyStopMotors(new IUsbCommadRsp.Stub() {
            @Override public void onSuccess(String result) { Log.i(TAG, String.format("%s Emergency stop sent: %s", TAG, result)); }
            @Override public void onFailed (String error ) { onStopFailed(error); }
        });
    }

    // Tell the person beside Buddy that the SDK did not confirm the stop (Logcat is not visible to them)
    private static void onStopFailed(String error) {
        Log.e(TAG, String.format("%s Emergency stop failed: %s", TAG, error));
        UiUtils.showToast("Buddy did not confirm the wheel stop");
    }

    // Free the wheels for the next move and disable them (called under the class lock)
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
    // Keep the newest body reading, and stop a running move that it blocks (called for every reading)
    public static void onBodyReading(BodySensorData body) {
        latestBody   = body;
        latestBodyMs = SystemClock.elapsedRealtime();
        if (!moving) return;

        final String block = WheelSafety.blocked(direction, body);
        if (block != null) stop(block);
    }

    // A touch on Buddy during a move stops it and locks the wheels (the stop for the person beside Buddy)
    public static void onTouched() {
        if (moving) lock("Buddy was touched");
    }

    // Stop a running move that is overdue or has lost its sensor feed (runs on the motor thread)
    private static void watch() {
        if (!moving) { return; }
        final long now = SystemClock.elapsedRealtime();
        if      (now - latestBodyMs > SENSOR_MAX_AGE_MS) { stop("Body sensors stopped reporting"); }
        else if (now                > deadlineMs       ) { stop(driving ? "The drive command stopped arriving" : "The wheel move did not finish in time"); }
        else                                             { HeadMotors.motor.postDelayed(WATCH, WATCH_INTERVAL_MS); }
    }
}
