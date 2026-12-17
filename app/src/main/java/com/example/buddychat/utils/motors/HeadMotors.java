/* Move Buddy's head: nods and shakes, look steps, holding a direction, and a stop.
--------------------------------------------------------------------------------
`com.example.buddychat.utils.motors.HeadMotors`

Two motors turn the head: YES tilts it (pitch, up is positive) and NO turns it
(yaw, right is positive). The chat's intents nod and shake it. Over the media
socket the backend turns it one 15° step or straightens it (look), keeps it
turning while an arrow key is held on the Robot view (drive), and stops
whatever head move is running (stop). One head move runs at a time, with its
motors enabled only while it runs; the head holds its angle afterwards. Every
SDK call goes through the motor thread here, which WheelMotors uses too.

NOTE: The head stop (buddyStopYesMove, buddyStopNoMove) and both motors moving
      at once (two keys held) have not run on the robot, and which way a
      positive yaw turns has not been checked.

*/
package com.example.buddychat.utils.motors;

import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.Nullable;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

// Buddy SDK
import com.bfr.buddy.usb.shared.IUsbCommadRsp;
import com.bfr.buddysdk.BuddySDK;

// =======================================================================
// Unified head motor control: YES (pitch) and NO (yaw)
// =======================================================================
// YES motor => angles: (-35, 45),  speed: up to 49.2, always positive (see issueMove)
//  NO motor => angles: (-90, 90),  speed: up to 140
public final class HeadMotors {
    private static final String TAG = "[DPU_HeadMotors]";
    private static final String RES  = "RESET";
    private static final String SEQ  = "SEQUENCE";
    private static final String LOOK = "LOOK";

    // -----------------------------------------------------------------------
    // Motion Parameters (angles are in degrees, speed in degrees/sec)
    // -----------------------------------------------------------------------
    private static final float SPEED       = 10f;  // Always positive; the target angle sets the direction
    private static final long  SETTLE_MS   =  5L;  // Short pause between steps
    private static final int   MAX_RETRIES =   2;

    // YES angles (pitch)
    private static final float YES_DOWN    = -15f;
    private static final float YES_UP      = + 5f;
    private static final float HOME        =   0f;  // HOME is 0 for both

    // NO angles (yaw)
    private static final float NO_LEFT     =  -10f;
    private static final float NO_RIGHT    =  +10f;

    // Look-command steps, kept within the guide's limits (BuddySDK guide 2.4, pp. 33-34)
    private static final float LOOK_STEP_DEG  =  15f;  // One press of a look button
    private static final float PITCH_UP_DEG   =  45f;  // Highest pitch (up is positive)
    private static final float PITCH_DOWN_DEG = -35f;  // Lowest pitch
    private static final float YAW_SIDE_DEG   =  90f;  // Furthest yaw each way (right is positive)

    // Holding a direction (BuddySDK guide 2.4, pp. 33-34: up to 49.2 degrees/sec pitch and 140 yaw)
    private static final float DRIVE_SPEED       =    30f;  // Both motors; positive, as the target angle sets the way
    private static final long  DRIVE_TIMEOUT_MS  =   500L;  // Stop a drive this long after the last command asking for it (the page repeats it every 200 ms)
    private static final long  DRIVE_RETRY_MS    = 1_000L;  // How long a drive cut short answers its repeats with the reason
    private static final long  WATCH_INTERVAL_MS =   100L;  // How often a running drive's deadline is checked

    // -----------------------------------------------------------------------
    // Motor Thread (serialize all commands; WheelMotors posts its commands here too)
    // -----------------------------------------------------------------------
    private static final HandlerThread motorThread = new HandlerThread("MotorBus");
    static final Handler               motor;
    static { motorThread.start(); motor = new Handler(motorThread.getLooper()); }

    // -----------------------------------------------------------------------
    // Running States
    // -----------------------------------------------------------------------
    public static volatile boolean emergencyStopped = false;
    public static volatile boolean running          = false;

    // Bumped whenever a move is stopped or a drive ends, so that move's late SDK answers do nothing
    private static final AtomicInteger epoch = new AtomicInteger();

    // A drive: an arrow key held on the Robot view (under the class lock)
    private static boolean          driving;          // A drive holds the head
    private static boolean          driveReady;       // Its motors are enabled, so it can send commands
    private static long             driveDeadlineMs;  // When it stops for want of a newer command (elapsedRealtime clock)
    @Nullable private static String driveCutShort;    // Why the last drive was cut short (its repeats are answered with it for a moment)
    private static long             driveRetryAtMs;   // When a new drive may start after one was cut short (elapsedRealtime clock)

    // Check on the running drive, posted to the motor thread while one runs
    private static final Runnable WATCH_DRIVE = HeadMotors::watchDrive;

    // Cooldown guard
    private static final    long COOLDOWN_MS   = 3_000L;  // 3s global lockout
    private static volatile long cooldownUntil =     0L;  // elapsedRealtime millis

    // Not really in use yet... can be used for tracking separate states for each motor...
    private enum Motor { YES, NO }

    // =======================================================================
    // Functional Adapters to SDK (avoids repeat code for YES and NO motors)
    // =======================================================================
    // Functions are equivalent for each, just mapped to different SDK calls
    private interface Enabler      { void   call(boolean enable,           IUsbCommadRsp cb); }
    private interface Commander    { void   call(float speed, float angle, IUsbCommadRsp cb); }
    private interface Stopper      { void   call(                          IUsbCommadRsp cb); }
    private interface StatusGetter { String call(); }
    private interface PosGetter    { float  call(); }

    private static final class Ops {
        final String       label;
        final String       moveFinished;
        final Enabler      enable;
        final Commander    command;
        final Stopper      stop;
        final StatusGetter status;
        final PosGetter    position;

        Ops(String label, String moveFinished, Enabler enable, Commander command, Stopper stop, StatusGetter status, PosGetter position) {
            this.label = label; this.moveFinished = moveFinished; this.enable = enable; this.command = command; this.stop = stop; this.status = status; this.position = position;
        }
    }

    private static final Ops YES_OPS = new Ops(
            "YES", "YES_MOVE_FINISHED",
            (enable, cb) -> BuddySDK.USB.enableYesMove(enable, cb),
            (speed, angle, cb) -> BuddySDK.USB.buddySayYes(speed, angle, cb),
            (cb) -> BuddySDK.USB.buddyStopYesMove(cb),
            () -> BuddySDK.Actuators.getYesStatus(),
            () -> BuddySDK.Actuators.getYesPosition()
    );

    private static final Ops NO_OPS = new Ops(
            "NO", "NO_MOVE_FINISHED",
            (enable, cb) -> BuddySDK.USB.enableNoMove(enable, cb),
            (speed, angle, cb) -> BuddySDK.USB.buddySayNo(speed, angle, cb),
            (cb) -> BuddySDK.USB.buddyStopNoMove(cb),
            () -> BuddySDK.Actuators.getNoStatus(),
            () -> BuddySDK.Actuators.getNoPosition()
    );

    // =======================================================================
    // Public: Status Helpers (check page 32 of the SDK guide for codes)
    // =======================================================================
    // "DISABLE => Motor is disabled
    // "STOP"   => Motor is enabled
    // "SET"    => Motor is moving
    // "NONE"   => Default (what does that mean? maybe if the board isn't responding?)
    public static void logHeadMotorStatus() {
        final String y = "YES status=" + YES_OPS.status.call() + ", pos=" + YES_OPS.position.call();
        final String n =  "NO status=" +  NO_OPS.status.call() + ", pos=" +  NO_OPS.position.call();
        Log.d(TAG, y + " | " + n);
    }

    public static void stopAll() {
        emergencyStopped = true;
        motor.post(() -> {
            YES_OPS.enable.call(false, new LogCb("YES disable"));
            NO_OPS .enable.call(false, new LogCb("NO disable"));
            running = false;
        });
    }

    // Allow head moves again after stopAll (MainActivity.onCreate calls this)
    public static void clearEmergencyStop() { emergencyStopped = false; }

    // =======================================================================
    // Public: YES (nod) / NO (shake) and resets
    // =======================================================================
    // Nod   sequence: DOWN => UP    => HOME  (was: { YES_DOWN, YES_UP, HOME })
    // Shake sequence: LEFT => RIGHT => HOME
    public static void nodYes () { runSequence(Motor.YES, YES_OPS, new float[]{ YES_DOWN,            HOME }); }
    public static void shakeNo() { runSequence(Motor.NO,   NO_OPS, new float[]{  NO_LEFT,  NO_RIGHT, HOME }); }

    // Reset the motors to 0 degrees
    public static void resetYes() { resetToHome(Motor.YES, YES_OPS); }
    public static void resetNo () { resetToHome(Motor.NO,   NO_OPS); }


    // --------------------------------------------------------------------------------
    // Look Commands
    // --------------------------------------------------------------------------------
    // Directions the backend can request over the media socket
    public enum Look { UP, DOWN, LEFT, RIGHT, CENTER }

    // Turn the head one step, or straighten it (pitch, then yaw); null once it starts, else why not
    @Nullable public static synchronized String look(Look direction) {
        /*
        A step goes from the nearest step position, so the head stays on a 15° grid
        even when an earlier move stopped a degree short.
        NOTE: Which way positive yaw turns has not been checked on the robot.
        */
        // 1) One head move at a time, and none once the app screen has closed
        if (running || emergencyStopped) return lookRefusal();

        // 2) The motor and the way it steps (center straightens both instead)
        final Ops ops;
        final int way;  // +1 for up or right, -1 for down or left
        switch (direction) {
            case UP     : ops = YES_OPS; way = +1; break;
            case DOWN   : ops = YES_OPS; way = -1; break;
            case LEFT   : ops =  NO_OPS; way = -1; break;
            case RIGHT  : ops =  NO_OPS; way = +1; break;
            case CENTER : return lookAt(YES_OPS, HOME, () -> lookAt(NO_OPS, HOME, null)) ? null : lookRefusal();
            default     : throw new IllegalStateException("Unhandled look direction: " + direction);
        }

        // 3) Never step past the motor's limit
        final float   target  = (Math.round(ops.position.call() / LOOK_STEP_DEG) + way) * LOOK_STEP_DEG;
        final boolean isPitch = (ops == YES_OPS);
        final float   lowest  = isPitch ? PITCH_DOWN_DEG : -YAW_SIDE_DEG;
        final float   highest = isPitch ? PITCH_UP_DEG   :  YAW_SIDE_DEG;
        if ((target < lowest) || (target > highest)) return String.format(Locale.ROOT, "Head is already as far %s as it goes", direction.name().toLowerCase(Locale.ROOT));

        // 4) Start the step
        return lookAt(ops, target, null) ? null : lookRefusal();
    }

    // Why a look cannot start while a move runs or after the emergency stop
    private static String lookRefusal() {
        return emergencyStopped ? "Head motors are stopped (the app screen closed)" : "Head is busy";
    }

    // Enable one motor and move it to an angle (onDone runs when that move ends)
    private static synchronized boolean lookAt(Ops ops, float angle, @Nullable Runnable onDone) {
        // 1) One head move at a time
        if (running || emergencyStopped) {
            Log.w(TAG, String.format("%s %s LOOK ignored (running=%s, eStop=%s)", TAG, ops.label, running, emergencyStopped));
            return false;
        }

        // 2) Nothing to move when the motor is already there
        if (Math.abs(ops.position.call() - angle) < 1f) {
            if (onDone != null) onDone.run();
            return true;
        }

        // 3) Enable the motor, then send the move from the motor thread (not from the SDK's answer), unless a stop came first
        running = true;
        final int e = epoch.get();
        motor.post(() -> { if (e == epoch.get()) ops.enable.call(true, new IUsbCommadRsp.Stub() {
            @Override public void onSuccess(String s) { motor.post(() -> issueMove(ops, LOOK, angle, 0, onDone, e)); }
            @Override public void onFailed (String s) { motor.post(() -> freeAfterFailedEnable(ops, LOOK, s, e));  }
        }); });
        return true;
    }

    // Current head angles in degrees, for the media state report
    public static float pitchDeg() { return YES_OPS.position.call(); }
    public static float yawDeg  () { return  NO_OPS.position.call(); }


    // ================================================================================
    // Drive (an arrow key held on the Robot view)
    // ================================================================================
    // One motor's part in a drive: which way it is asked to turn, and its newest command
    private static final class DriveAxis {
        final Ops   ops;
        final float lowest;   // Where it heads for the negative way (down or left)
        final float highest;  // Where it heads for the positive way (up or right)
        int         wish;     // 1, 0, or -1 (under the class lock)
        int         command;  // Counts its commands, so a replaced one's answer is ignored (under the class lock)

        DriveAxis(Ops ops, float lowest, float highest) { this.ops = ops; this.lowest = lowest; this.highest = highest; }
    }

    // The two motors a drive turns
    private static final DriveAxis PITCH = new DriveAxis(YES_OPS, PITCH_DOWN_DEG, PITCH_UP_DEG);
    private static final DriveAxis YAW   = new DriveAxis( NO_OPS, -YAW_SIDE_DEG,  YAW_SIDE_DEG);

    // Start, steer, or keep up a drive (1, 0, or -1 each way; both 0 ends it); null when the head turns as asked, else why not
    @Nullable public static synchronized String drive(int pitch, int yaw) {
        /*
        Each motor heads for its limit the way its key points, at DRIVE_SPEED, and stops
        where it is when its key comes up. The page repeats the command while a key is
        held, and WATCH_DRIVE ends the drive DRIVE_TIMEOUT_MS after the last one.
        */
        final long now = SystemClock.elapsedRealtime();

        // 1) Both 0: the keys are up
        if ((pitch == 0) && (yaw == 0)) {
            if (driving) endDrive(null);
            return null;
        }

        // 2) Already driving: push the deadline back, and turn each motor whose key changed
        if (driving) {
            driveDeadlineMs = now + DRIVE_TIMEOUT_MS;
            if ((pitch != PITCH.wish) || (yaw != YAW.wish)) logDrive(pitch, yaw);
            steer(PITCH, pitch);
            steer(YAW,   yaw  );
            return null;
        }

        // 3) Refuse while the head is busy or stopped, and answer a cut-short drive's repeats with its reason (the page then lets go of the keys)
        final String refusal;
        if      ((driveCutShort != null) && (now < driveRetryAtMs)) { refusal = "Stopped: " + driveCutShort; }
        else if (running || emergencyStopped)                       { refusal = lookRefusal();               }
        else                                                        { refusal = null;                        }
        if (refusal != null) { Log.w(TAG, String.format("%s Head drive refused: %s", TAG, refusal)); return refusal; }

        // 4) Claim the head, enable both motors, then turn them, and watch the drive until it ends
        running         = true;
        driving         = true;
        driveReady      = false;
        driveCutShort   = null;
        driveDeadlineMs = now + DRIVE_TIMEOUT_MS;
        PITCH.wish      = pitch;
        YAW  .wish      = yaw;
        logDrive(pitch, yaw);
        final int e = epoch.get();
        motor.post(() -> enableForDrive(YES_OPS, e, () -> enableForDrive(NO_OPS, e, () -> startDrive(e))));
        motor.removeCallbacks(WATCH_DRIVE);
        motor.postDelayed(WATCH_DRIVE, WATCH_INTERVAL_MS);
        return null;
    }

    // Note which way the held keys point
    private static void logDrive(int pitch, int yaw) {
        Log.i(TAG, String.format(Locale.ROOT, "%s Head drive: pitch %d, yaw %d", TAG, pitch, yaw));
    }

    // Point one motor the way its key now asks, when that changed (called under the class lock)
    private static void steer(DriveAxis axis, int wish) {
        if (wish == axis.wish) return;
        axis.wish = wish;
        final int e = epoch.get();
        motor.post(() -> sendAxis(axis, e));
    }

    // Enable one motor for a drive, then go on from the motor thread, unless the drive ended meanwhile
    private static void enableForDrive(Ops ops, int e, Runnable next) {
        if (e != epoch.get()) return;
        ops.enable.call(true, new IUsbCommadRsp.Stub() {
            @Override public void onSuccess(String s) { motor.post(next); }
            @Override public void onFailed (String s) { motor.post(() -> failDrive(e, "The " + ops.label + " motor could not be enabled (" + s + ")")); }
        });
    }

    // Send the first commands once both motors are enabled, unless the drive ended meanwhile
    private static synchronized void startDrive(int e) {
        if (e != epoch.get()) return;
        driveReady = true;
        if (PITCH.wish != 0) sendAxis(PITCH, e);
        if (YAW  .wish != 0) sendAxis(YAW,   e);
    }

    // Turn one motor toward its limit the way its key points, or stop it where it is (runs on the motor thread)
    private static synchronized void sendAxis(DriveAxis axis, int e) {
        if ((e != epoch.get()) || !driveReady) return;

        // A newer command replaces the last one, whose answer is then ignored (the SDK may answer it "Canceled")
        final int sent = ++axis.command;
        if (axis.wish == 0) { axis.ops.stop.call(new LogCb(axis.ops.label + " STOP in a drive")); return; }
        final float target = (axis.wish > 0) ? axis.highest : axis.lowest;
        axis.ops.command.call(DRIVE_SPEED, target, new IUsbCommadRsp.Stub() {
            @Override public void onSuccess(String result) { if (result.equals("NOK")) motor.post(() -> axisFailed(axis, sent, e, "Buddy refused the head move")); }
            @Override public void onFailed (String error ) { motor.post(() -> axisFailed(axis, sent, e, "The head move failed (" + error + ")"));             }
        });
    }

    // End the drive when Buddy refuses a motor's newest command
    private static synchronized void axisFailed(DriveAxis axis, int sent, int e, String failure) {
        if (sent == axis.command) failDrive(e, failure);
    }

    // End the drive for a failure, unless it already ended
    private static synchronized void failDrive(int e, String failure) {
        if (e == epoch.get()) endDrive(failure);
    }

    // End a drive whose commands stopped arriving, or once the app screen has closed (runs on the motor thread)
    private static synchronized void watchDrive() {
        if (!driving) return;
        if      (emergencyStopped)                                 { endDrive("the app screen closed");                   }
        else if (SystemClock.elapsedRealtime() > driveDeadlineMs) { endDrive("The head drive command stopped arriving"); }
        else                                                       { motor.postDelayed(WATCH_DRIVE, WATCH_INTERVAL_MS);   }
    }

    // End the drive, stopping both motors where they are (called under the class lock; cutShortBy is null when the keys came up)
    private static void endDrive(@Nullable String cutShortBy) {
        driving        = false;
        running        = false;
        driveCutShort  = cutShortBy;
        driveRetryAtMs = SystemClock.elapsedRealtime() + DRIVE_RETRY_MS;
        epoch.incrementAndGet();
        motor.removeCallbacks(WATCH_DRIVE);
        motor.post(() -> halt("drive"));
        if (cutShortBy == null) { Log.i(TAG, String.format("%s Head drive finished",    TAG            )); }
        else                    { Log.w(TAG, String.format("%s Head drive stopped: %s", TAG, cutShortBy)); }
    }


    // --------------------------------------------------------------------------------
    // Stop
    // --------------------------------------------------------------------------------
    // Stop whatever head move is running, from any thread, leaving the head where it is (does nothing when none runs)
    public static synchronized void stop(String reason) {
        if (!running) return;
        if (driving) { endDrive(reason); return; }

        // A look, a nod, or a reset: its late SDK answers see the new epoch and do nothing
        epoch.incrementAndGet();
        running = false;
        motor.post(() -> halt("a stop"));
        Log.w(TAG, String.format("%s Head move stopped: %s", TAG, reason));
    }

    // Stop both motors where they are, then disable them (runs on the motor thread)
    private static void halt(String after) {
        YES_OPS.stop  .call(       new LogCb("YES STOP after "    + after));
        NO_OPS .stop  .call(       new LogCb("NO STOP after "     + after));
        YES_OPS.enable.call(false, new LogCb("YES DISABLE after " + after));
        NO_OPS .enable.call(false, new LogCb("NO DISABLE after "  + after));
    }

    // A motor that would not enable frees the head, unless a stop already did
    private static synchronized void freeAfterFailedEnable(Ops ops, String forCommand, String err, int startEpoch) {
        enableFailed(ops, forCommand, err);
        if (startEpoch == epoch.get()) running = false;
    }

    // =======================================================================
    // Core Reset (shared)
    // =======================================================================
    // Enable the motors; onSuccess, set the position to 0; disable motor after finished
    private static synchronized void resetToHome(Motor m, Ops ops) {
        if (motorPreCheck(ops, true)) return;  // Run some checks before we proceed

        // Checks passed; enable, then send the move from the motor thread (not from the SDK's answer)
        running = true;
        final int e = epoch.get();
        motor.post(() -> { final String before = ops.status.call();
            ops.enable.call(true, new IUsbCommadRsp.Stub() {
                @Override public void onSuccess(String s) { enableSuccess(ops, RES, before); motor.post(() -> issueMove(ops, RES, HOME, 0, null, e)); }
                @Override public void onFailed (String s) { motor.post(() -> freeAfterFailedEnable(ops, RES, s, e));                                 }
            });
        });
    }

    // --------------------------------------------------------------------------------
    // Single Move
    // --------------------------------------------------------------------------------
    // Move one enabled motor to an angle, retrying a failed attempt, then disable the motor
    private static synchronized void issueMove(
        Ops                ops,         // Motor being moved (YES or NO)
        String             forCommand,  // RESET or LOOK, for logs
        float              angle,       // Target angle in degrees
        int                retries,     // Failed attempts so far for this move
        @Nullable Runnable onDone,      // Runs after the move ends and the motor is disabled
        int                startEpoch   // The epoch the move began in (a stop since then has ended it)
    ) {
        /*
        The SDK answers "OK" at the start, "NOK" on refusal, and ops.moveFinished on arrival.
        NOTE: This robot refuses a negative speed, which the guide allows (2.4, pp. 33-34).
        */
        if (startEpoch != epoch.get()) return;  // Stopped meanwhile (the stop freed the head)
        if (emergencyStopped) { running = false; return; }

        // On arrival disable the motor; retry a refused move (both from the motor thread)
        ops.command.call(SPEED, angle, new IUsbCommadRsp.Stub() {
            @Override public void onSuccess(String result) {
                if      (result.equals(ops.moveFinished)) { moveSuccess(ops, forCommand, angle, result); motor.post(() -> endMove(ops, forCommand, onDone, startEpoch)); }
                else if (result.equals("NOK"))            { onFailed(result); }
            }
            @Override public void onFailed(String err) {
                if (startEpoch != epoch.get()) return;  // A stop interrupted it (the SDK answers "Canceled")
                moveFailed(ops, forCommand, angle, retries, err);
                if ((retries < MAX_RETRIES) && !emergencyStopped) { motor.postDelayed(() -> issueMove(ops, forCommand, angle, retries + 1, onDone, startEpoch), SETTLE_MS); }
                else                                              { motor.post       (() -> endMove  (ops, forCommand, onDone, startEpoch));                                }
            }
        });
    }

    // Free the head for the next move, disable this motor, and continue with onDone (unless a stop came first)
    private static synchronized void endMove(Ops ops, String forCommand, @Nullable Runnable onDone, int startEpoch) {
        if (startEpoch != epoch.get()) return;
        running = false;
        ops.enable.call(false, new LogCb(ops.label + " DISABLE after " + forCommand));
        if (onDone != null) onDone.run();
    }

    // =======================================================================
    // Core Sequences (shared)
    // =======================================================================
    // Enable the motors; onSuccess callback, issue the sequence
    private static synchronized void runSequence(Motor m, Ops ops, float[] angles) {
        if (motorPreCheck(ops, false)) return; // Run some checks before we proceed
        running = true;
        final int e = epoch.get();

        // Checks passed; run the sequence
        motor.post(() -> { final String before = ops.status.call();
            ops.enable.call(true, new IUsbCommadRsp.Stub() {
                @Override public void onSuccess(String s) { enableSuccess(ops, SEQ, before); startStep(ops, angles, 0, 0, e); }
                @Override public void onFailed (String s) { motor.post(() -> freeAfterFailedEnable(ops, SEQ, s, e)); }
            });
        });
    }

    // -----------------------------------------------------------------------
    // Run a step of the move sequence
    // -----------------------------------------------------------------------
    /** Chain through angles[idx...]; retries on a single step if it fails. */
    private static synchronized void startStep(Ops ops, float[] angles, int idx, int retries, int startEpoch) {
        if (startEpoch != epoch.get()) return;  // Stopped meanwhile (the stop freed the head)
        if (emergencyStopped) { running = false; return; }

        // Check if we have finished the last step; disable motor and return if so
        if (idx >= angles.length) {
            running = false;
            Log.d(TAG, String.format("%s %s move %s complete.", TAG, ops.label, SEQ));
            ops.enable.call(false, new LogCb(ops.label + " disable after sequence")); return;
        }

        // Proceed with the move command
        float angle = angles[idx];
        ops.command.call(SPEED, angle, new IUsbCommadRsp.Stub() {

            // Check the status code (refer to above documentation) & start the next move
            @Override public void onSuccess(String success) {
                if (success.equals(ops.moveFinished)) {
                    moveSuccess(ops, SEQ, angle, success);
                    motor.postDelayed(() -> startStep(ops, angles, idx + 1, 0, startEpoch), SETTLE_MS);
                }
            }

            // On fail, retry until we hit the limit; then disable
            @Override public void onFailed(String err) {
                if (startEpoch != epoch.get()) return;  // A stop interrupted it
                moveFailed(ops, SEQ, angle, retries, err);
                if (retries < MAX_RETRIES && !emergencyStopped) { motor.postDelayed(() -> startStep(ops, angles, idx, retries + 1, startEpoch), SETTLE_MS); }
                else { running = false; ops.enable.call(false, new LogCb(ops.label + " disable after failure")); }
            }

        });
    }


    // =======================================================================
    // Misc. Helpers
    // =======================================================================
    // Logging helper for enable/disable
    private static final class LogCb extends IUsbCommadRsp.Stub {
        private final String what;
        LogCb(String what) { this.what = what; }
        @Override public void onSuccess(String s) { Log.d(TAG, String.format("%s %s OK:   %s", TAG, what, s)); }
        @Override public void onFailed (String s) { Log.w(TAG, String.format("%s %s FAIL: %s", TAG, what, s)); }
    }

    // Run some checks before we proceed with motor commands (already running/already HOME)
    private static boolean motorPreCheck(Ops ops, boolean startAngle) {
        // 1) Basic conditions (true => it failed the check)
        boolean condition = (running || emergencyStopped);

        // 2) Timeout check -- ToDo: maybe add logging for this...
        final long now = android.os.SystemClock.elapsedRealtime();
        condition = condition || (now < cooldownUntil);

        // 3) Don't reset to HOME if already there...
        final float pos = ops.position.call();
        if (startAngle) condition = condition || (Math.abs(pos - HOME) < 1e-3);

        // Only log if the check was failed; if it succeeded, set the cooldown timer
        if (condition) { Log.w(TAG, String.format("%s %s %s ignored (running=%s, eStop=%s, pos=%.1f)", TAG, ops.label, (startAngle ? "RESET" : "SEQUENCE"), running, emergencyStopped, pos)); }
        else           { cooldownUntil = now + COOLDOWN_MS;  }
        return condition;
    }

    // -----------------------------------------------------------------------
    // Helpers for onSuccess & onFailed
    // -----------------------------------------------------------------------
    // Logging for enable onSuccess or onFailed
    private static void enableSuccess(Ops ops, String forCommand, String before) {
        Log.d(TAG, String.format("%s %s ENABLE for %s ok (was=%s, now=%s)", TAG, ops.label, forCommand, before, ops.status.call()));
    }
    private static void enableFailed(Ops ops, String forCommand, String err) {
        Log.w(TAG, String.format("%s %s ENABLE for %s failed: %s", TAG, ops.label, forCommand, err));
    }

    // Logging for move command success
    private static void moveSuccess(Ops ops, String forCommand, float angle, String success) {
        Log.d(TAG, String.format("%s %s MOVE for %s ok (angle=%5.1f, resp=%s)", TAG, ops.label, forCommand, angle, success));
    }
    private static void moveFailed(Ops ops, String forCommand, float angle, int retries, String err) {
        Log.w(TAG, String.format("%s %s MOVE for %s failed [retry %s/%s] (angle=%.1f, err=%s)", TAG, ops.label, forCommand, retries, MAX_RETRIES, angle, err));
    }

}
