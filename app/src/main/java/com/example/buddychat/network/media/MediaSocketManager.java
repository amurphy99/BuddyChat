/* Stream camera frames and sensor readings to the backend, and take its robot commands.
--------------------------------------------------------------------------------
`com.example.buddychat.network.media.MediaSocketManager`

Optional, switched by the Video button during a chat
(`docs/communication-protocol/buddy-media-protocol.md`).
A get_control_state probe on the chat socket returns the chat connection's id;
the media socket opens with it, and media_start returns the session id that
every image and telemetry message carries. Each tick then sends one JPEG, and
the latest sensor readings go out five times a second. The backend sends
get_media_state every second and each one is answered with the current state;
after 3 seconds without any backend command the stream stops itself. The backend
can also turn the head a step or while a key is held, stop it, change the frame
rate, ask for one wheel step, and drive the wheels while a key is held. Camera,
head, and wheel failures are logged, and the stream keeps going.

Every field lives on one worker thread: button presses, socket callbacks, and
the stream loop are all posted to it. The exceptions are the two stops and the
two drives (stop_wheels, stop_head, drive_wheels, drive_head), which act on the
socket's own thread before their turn on the worker. That keeps them in the
order they were sent, so a drive that arrived before a stop cannot start after
it.

*/
package com.example.buddychat.network.media;

import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;
import java.util.Map;

import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okio.ByteString;
import org.json.JSONException;
import org.json.JSONObject;

// From this project
import com.example.buddychat.chat.StatusController;
import com.example.buddychat.network.BackendURLs;
import com.example.buddychat.network.NetworkUtils;
import com.example.buddychat.network.api.TokenManager;
import com.example.buddychat.network.ws.ChatSocketManager;
import com.example.buddychat.utils.UiUtils;
import com.example.buddychat.utils.motors.HeadMotors;
import com.example.buddychat.utils.motors.WheelMotors;
import com.example.buddychat.utils.sensors.SensorListener;
import com.example.buddychat.utils.sensors.WheelOdometry;
import com.example.buddychat.utils.vision.CameraFrames;


// ================================================================================
// Media Socket Manager
// ================================================================================
// Own the media socket and the stream loop that feeds it
public final class MediaSocketManager {
    private static final String TAG = "[DPU_MediaSocketManager]";
    private MediaSocketManager() {}  // Static-only class

    // Prefix of this class's command ids (MessageHandler routes the chat-socket probe's ack here)
    public static final String ID_PREFIX = "video-";

    // Frame rates (one frame per tick; set_video_config changes the tick)
    private static final double DEFAULT_FPS =  5.0;  // Rate at every start
    private static final double MIN_FPS     =  1.0;  // Slowest rate the backend may ask for
    private static final double MAX_FPS     = 20.0;  // Fastest rate the backend may ask for

    // Stream timing and limits
    private static final long TELEMETRY_MS         =         200L;  // One telemetry message this often, whatever the frame rate
    private static final long SENSOR_LOG_MS        =       1_000L;  // One Logcat line per sensor source this often
    private static final long HEARTBEAT_TIMEOUT_MS =       3_000L;  // Stop after this long without a backend command
    private static final long MAX_QUEUE_BYTES      = 512 * 1_024L;  // Skip a frame while this much is still unsent

    // Where the switch is (shown on the button)
    public enum State { OFF, STARTING, ON }

    // Worker thread that owns every field below
    private static final HandlerThread thread = new HandlerThread("MediaStream");
    private static final Handler       worker;
    static { thread.start(); worker = new Handler(thread.getLooper()); }

    // The stream loop, posted to the worker once per tick
    private static final Runnable TICK = MediaSocketManager::tick;

    // Switch state (volatile because the screen reads it)
    private static volatile State state = State.OFF;

    // Connection (socket and session are set only while STARTING or ON)
    @Nullable private static WebSocket socket;
    @Nullable private static String    sessionId;      // From the media_start ack
    private static int                 commandCount;   // Makes each command id unique
    private static long                lastCommandMs;  // Last backend command, on the elapsedRealtime clock

    // Stream loop (set at each media_start; the times are on the elapsedRealtime clock)
    private static double requestedFps;     // Rate the backend last asked for
    private static long   tickMs;           // Time between frames at that rate
    private static long   nextTelemetryMs;  // Earliest next telemetry message
    private static long   nextSensorLogMs;  // Earliest next copy of the sensor readings in Logcat

    // Counters for the state report (replaced at each media_start)
    private static MediaStats stats = new MediaStats();

    // Screen to notify when the state changes (set on the main thread, read here)
    @Nullable private static volatile Runnable listener;


    // --------------------------------------------------------------------------------
    // Button and Chat End
    // --------------------------------------------------------------------------------
    // Start the stream (the chat socket's probe answer arrives in onAck)
    public static void start() { worker.post(MediaSocketManager::startNow); }

    // Stop the stream and close the media socket (runs in every shutdown, from any thread)
    public static void stop(String reason) { worker.post(() -> stopNow(reason, false, null)); }

    // Report the switch's state, and register the screen to notify (null unregisters it)
    public static State state()                              { return state;    }
    public static void  setListener(@Nullable Runnable value) { listener = value; }

    // Ask the chat socket for the chat connection's id
    private static void startNow() {
        if (state != State.OFF) return;
        if (!StatusController.isActive()) { UiUtils.showToast("Start the chat before turning on Video"); return; }
        setState(State.STARTING);
        Log.i(TAG, String.format("%s Video starting", TAG));
        if (!ChatSocketManager.sendCommand(ID_PREFIX + (++commandCount), "get_control_state", null)) { stopNow("the chat socket is closed", true, null); }
    }

    // Read the chat connection's id from the probe's command_ack (MessageHandler drops a malformed one)
    public static void onAck(JSONObject data) throws JSONException {
        final String connectionId = data.getJSONObject("session").getString("primary_connection_id");
        worker.post(() -> openSocket(connectionId));
    }

    // Open the media socket for this chat connection (its onOpen sends media_start)
    private static void openSocket(String connectionId) {
        if (state != State.STARTING) return;  // Turned off while waiting for the probe

        // One media socket at a time (an earlier press's probe answer can arrive late)
        if (socket != null) { Log.w(TAG, String.format("%s Ignored a second probe answer (the media socket is already open)", TAG)); return; }

        // Connect to the media endpoint
        final Request request = new Request.Builder()
            .url(BackendURLs.getMediaWebSocketURL(TokenManager.getAccessToken(), connectionId))
            .build();
        socket = NetworkUtils.CLIENT.newWebSocket(request, new Listener());
    }


    // --------------------------------------------------------------------------------
    // Backend Messages
    // --------------------------------------------------------------------------------
    // Ask the backend for a media session (a failed send is reported by onClosing or onFailure)
    private static void sendMediaStart() {
        socket.send(MediaFrames.command(ID_PREFIX + (++commandCount), "media_start", MediaFrames.object("protocol_version", 1)));
    }

    // Handle one text frame (a malformed or unknown frame is logged and dropped); socketRefusal is what driveNow said of a drive
    private static void onText(String text, @Nullable String socketRefusal) {
        try {
            final JSONObject obj  = new JSONObject(text);
            final String     type = obj.getString("type");
            switch (type) {
                case "command_ack" : onMediaStartAck(obj.getJSONObject("data")               ); break;
                case "command"     : onCommand      (obj.getJSONObject("data"), socketRefusal); break;
                default            : Log.d(TAG, String.format("%s Ignoring media message type: %s", TAG, type));
            }
        }
        catch (JSONException e) { Log.w(TAG, String.format("%s Dropped a malformed media frame: %s", TAG, e.getMessage())); }
    }

    // Start streaming once the backend accepts media_start (Buddy sends no other media command)
    private static void onMediaStartAck(JSONObject data) throws JSONException {
        if (!data.getBoolean("ok")) { stopNow("media_start was rejected (" + data.get("message") + ")", true, null); return; }
        sessionId       = data.getJSONObject("state").getString("media_session_id");
        stats           = new MediaStats();
        nextTelemetryMs = 0L;
        nextSensorLogMs = 0L;
        lastCommandMs   = SystemClock.elapsedRealtime();
        setFrameRate(DEFAULT_FPS);
        setState(State.ON);
        Log.i(TAG, String.format("%s Video on (media session %s)", TAG, sessionId));
        worker.post(TICK);
    }


    // --------------------------------------------------------------------------------
    // Backend Commands
    // --------------------------------------------------------------------------------
    // Answer one backend command; every command also counts as the heartbeat
    private static void onCommand(JSONObject data, @Nullable String socketRefusal) throws JSONException {
        final String id   = data.getString("id"  );
        final String name = data.getString("name");
        lastCommandMs = SystemClock.elapsedRealtime();

        // get_media_state is the heartbeat; the stops and drives already ran in Listener.onMessage
        final String error;
        switch (name) {
            case "get_media_state"  : error = null;                                       break;
            case "stop_wheels"      : error = null;                                       break;
            case "stop_head"        : error = null;                                       break;
            case "drive_wheels"     : error = socketRefusal;                              break;
            case "drive_head"       : error = socketRefusal;                              break;
            case "move_head"        : error = moveHead      (data.getJSONObject("data")); break;
            case "move_wheels"      : error = moveWheels    (data.getJSONObject("data")); break;
            case "set_video_config" : error = setVideoConfig(data.getJSONObject("data")); break;
            default                 : error = refuse("Unknown command: " + name);
        }

        // Note each accepted command but the two that repeat (WheelMotors logs a drive itself), then answer with the state it left
        // (the count goes up first, so only images grabbed from here on carry this command's number)
        final boolean repeats = name.equals("get_media_state") || name.equals("drive_wheels") || name.equals("drive_head");
        if ((error == null) && !repeats) Log.i(TAG, String.format("%s Command accepted: %s %s", TAG, name, data.opt("data")));
        stats.commandHandled();
        socket.send(MediaFrames.ack(id, name, error, stateReport()));
    }

    // Start a head look from a move_head body; null when it started, otherwise why it did not
    @Nullable private static String moveHead(JSONObject body) throws JSONException {
        final String          direction = body.getString("direction");
        final HeadMotors.Look look;
        try                                { look = HeadMotors.Look.valueOf(direction.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException e) { return refuse("Unknown direction: " + direction);               }

        // Start the look, or say why not (busy, stopped since the app screen closed, or at a limit)
        final String refusal = HeadMotors.look(look);
        return (refusal == null) ? null : refuse(refusal);
    }

    // Start one wheel step from a move_wheels body; null when it started, otherwise why it did not
    @Nullable private static String moveWheels(JSONObject body) throws JSONException {
        final String                direction = body.getString("direction");
        final WheelMotors.Direction step;
        try                                { step = WheelMotors.Direction.valueOf(direction.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException e) { return refuse("Unknown direction: " + direction);                     }
        return WheelMotors.step(step);
    }

    // Reads one drive body and acts on it; null when Buddy moves as asked, otherwise why it does not
    private interface DriveBody { @Nullable String act(JSONObject body) throws JSONException; }

    // Act on one drive_wheels or drive_head frame (on the socket's thread); null when Buddy moves as asked, otherwise why it does not
    @Nullable private static String driveNow(String name, String text, DriveBody drive) {
        // A socket that is closing can still deliver frames, and nobody can watch Buddy with Video off
        if (state != State.ON) return refuse("Video is off");
        try                     { return drive.act(new JSONObject(text).getJSONObject("data").getJSONObject("data")); }
        catch (JSONException e) { return refuse("Malformed " + name + ": " + e.getMessage());                       }
    }

    // Start, keep up, or end a drive from a drive_wheels body; null when Buddy drives as asked, otherwise why it does not
    @Nullable private static String driveWheels(JSONObject body) throws JSONException {
        final int forward = body.getInt("forward");
        final int left    = body.getInt("left"   );
        if ((Math.abs(forward) > 1) || (Math.abs(left) > 1)) return refuse("Unknown drive: forward " + forward + ", left " + left);
        return WheelMotors.drive(forward, left);
    }

    // Start, keep up, or end a head drive from a drive_head body; null when the head turns as asked, otherwise why it does not
    @Nullable private static String driveHead(JSONObject body) throws JSONException {
        final int pitch = body.getInt("pitch");
        final int yaw   = body.getInt("yaw"  );
        if ((Math.abs(pitch) > 1) || (Math.abs(yaw) > 1)) return refuse("Unknown head drive: pitch " + pitch + ", yaw " + yaw);
        return HeadMotors.drive(pitch, yaw);
    }

    // Change the frame rate from a set_video_config body; null when it changed, otherwise why it did not
    @Nullable private static String setVideoConfig(JSONObject body) throws JSONException {
        // Written so that a rate that is not a number is refused too
        final double fps = body.getDouble("fps");
        if (!((fps >= MIN_FPS) && (fps <= MAX_FPS))) return refuse("Unsupported fps: " + fps);

        setFrameRate(fps);
        Log.i(TAG, String.format(Locale.ROOT, "%s Frame rate set to %.1f fps (one frame every %d ms)", TAG, fps, tickMs));
        return null;
    }

    // Set the rate the backend asked for, and the tick that gives it
    private static void setFrameRate(double fps) {
        requestedFps = fps;
        tickMs       = Math.round(1_000.0 / fps);
    }

    // Log a command this class refuses itself, and return the reason (HeadMotors and WheelMotors log their own refusals)
    private static String refuse(String reason) {
        Log.w(TAG, String.format("%s Command refused: %s", TAG, reason));
        return reason;
    }


    // ================================================================================
    // Stream Loop
    // ================================================================================
    // One tick: check the heartbeat, send the sensor readings when due, then send one camera frame
    private static void tick() {
        final long startMs = SystemClock.elapsedRealtime();

        // 1) Stop when the backend has gone quiet
        if (startMs - lastCommandMs > HEARTBEAT_TIMEOUT_MS) { stopNow("no heartbeat from the backend", true, null); return; }

        // 2) Latest reading from every sensor, at its own pace
        if (startMs >= nextTelemetryMs) sendTelemetry(startMs);

        // 3) One camera frame, skipped while the socket is still sending older data
        if (socket.queueSize() > MAX_QUEUE_BYTES) { dropFrame("the network is behind"); }
        else                                      { sendFrame();                         }

        // 4) Averages for the state report, once per window
        stats.closeWindow(startMs);

        // 5) Next tick, keeping the cadence when the capture was quick
        worker.postDelayed(TICK, Math.max(0L, tickMs - (SystemClock.elapsedRealtime() - startMs)));
    }

    // Send the newest sensor readings (a failed send is reported by onClosing or onFailure)
    private static void sendTelemetry(long nowMs) {
        final Map<String, SensorListener.Reading> readings = SensorListener.latestReadings();
        socket.send(MediaFrames.telemetry(sessionId, readings));
        nextTelemetryMs = nowMs + TELEMETRY_MS;

        // Copy them to Logcat about once a second, so a saved log shows what each sensor read and when
        if (nowMs < nextSensorLogMs) return;
        nextSensorLogMs = nowMs + SENSOR_LOG_MS;
        for (Map.Entry<String, SensorListener.Reading> reading : readings.entrySet()) {
            Log.d(TAG, String.format("%s Sensors %s", TAG, MediaFrames.sample(reading.getKey(), reading.getValue())));
        }
    }

    // Capture and send one frame (an SDK camera failure only drops this frame)
    private static void sendFrame() {
        // 1) Note where Buddy is and where its head points (both may change during the capture)
        final WheelOdometry.Pose pose         = WheelOdometry.pose();
        final float              headPitchDeg = HeadMotors.pitchDeg();
        final float              headYawDeg   = HeadMotors.yawDeg();

        // 2) Grab and encode, noting when (Buddy's wall clock) and for how long
        final long               capturedMs = System.currentTimeMillis();
        final long               startMs    = SystemClock.elapsedRealtime();
        final CameraFrames.Frame frame;
        try                             { frame = CameraFrames.capture(); }
        catch (IllegalStateException e) { dropFrame(String.valueOf(e.getMessage())); return; }
        final long tookMs = SystemClock.elapsedRealtime() - startMs;

        // 3) Send it, and count it for the state report
        final ByteString image = MediaFrames.image(sessionId, stats.nextSeq(), capturedMs, stats.commandsHandled(), pose, headPitchDeg, headYawDeg, frame);
        if (!socket.send(image)) { dropFrame("the media socket is closing"); return; }
        stats.sent(frame, tookMs);
    }

    // Count a skipped frame, logging its reason once until a different reason comes up
    private static void dropFrame(String reason) {
        if (stats.dropped(reason)) Log.w(TAG, String.format("%s Frame dropped: %s", TAG, reason));
    }

    // Current media state, sent with every command answer (null where a value is unknown)
    private static JSONObject stateReport() {
        return MediaFrames.object(
            "media_session_id", sessionId,
            "robot_time_ms",    System.currentTimeMillis(),
            "commands_handled", stats.commandsHandled(),
            "video",            stats.report(requestedFps, 1_000.0 / tickMs, socket.queueSize()),
            "head", MediaFrames.object(
                "available", !HeadMotors.emergencyStopped,
                "busy",      HeadMotors.running,
                "pitch_deg", HeadMotors.pitchDeg(),
                "yaw_deg",   HeadMotors.yawDeg()
            ),
            "wheels", MediaFrames.object(
                "unlocked",  WheelMotors.isUnlocked(),
                "moving",    WheelMotors.isMoving(),
                "last_stop", WheelMotors.lastStop()
            ),
            "last_error", stats.lastError()
        );
    }


    // --------------------------------------------------------------------------------
    // Socket Callbacks and Stop
    // --------------------------------------------------------------------------------
    // Hand each OkHttp callback to the worker, ignoring a socket that has since been closed
    private static final class Listener extends WebSocketListener {
        @Override public void onOpen(@NonNull WebSocket ws, @NonNull Response response) { worker.post(() -> { if (ws == socket) sendMediaStart(); }); }

        // Stop or drive the wheels or the head at once (the worker may be inside a camera capture), then queue the frame as usual
        @Override public void onMessage(@NonNull WebSocket ws, @NonNull String text) {
            if (text.contains("\"stop_wheels\"")) WheelMotors.stop("the Robot view's Stop button");
            if (text.contains("\"stop_head\""  )) HeadMotors .stop("the Robot view's Stop button");
            final String socketRefusal;
            if      (text.contains("\"drive_wheels\"")) socketRefusal = driveNow("drive_wheels", text, MediaSocketManager::driveWheels);
            else if (text.contains("\"drive_head\""  )) socketRefusal = driveNow("drive_head",   text, MediaSocketManager::driveHead  );
            else                                        socketRefusal = null;
            worker.post(() -> { if (ws == socket) onText(text, socketRefusal); });
        }

        // The backend closes the media socket when the chat ends or is replaced (code 4004)
        @Override public void onClosing(@NonNull WebSocket ws, int code, @NonNull String reason) {
            worker.post(() -> { if (ws == socket) stopNow(String.format(Locale.ROOT, "the media socket closed (%d %s)", code, reason), true, null); });
        }

        // A dropped connection or a refused handshake
        @Override public void onFailure(@NonNull WebSocket ws, @NonNull Throwable t, @Nullable Response response) {
            worker.post(() -> { if (ws == socket) stopNow("the media socket failed", true, t); });
        }
    }

    // Stop the loop and close the socket, and log why (a failure also shows a toast)
    private static void stopNow(String reason, boolean failed, @Nullable Throwable cause) {
        if (state == State.OFF) return;

        // 1) Stop a wheel move (nobody can watch it now), the loop, and the socket (its later callbacks are ignored)
        WheelMotors.stop("Video turned off");
        worker.removeCallbacks(TICK);
        if (socket != null) { socket.close(1000, "video off"); socket = null; }  // Normal WebSocket closure
        sessionId = null;
        setState(State.OFF);

        // 2) Log why; a failure also gets a toast (Logcat is not visible during a session)
        if (!failed) { Log.i(TAG, String.format("%s Video off: %s", TAG, reason)); return; }
        Log.w(TAG, String.format("%s Video stopped: %s", TAG, reason), cause);
        UiUtils.showToast("Video stopped: " + reason);
    }

    // Record the new state and tell the screen
    private static void setState(State next) {
        state = next;
        final Runnable current = listener;  // Read once (the screen can unregister from the main thread)
        if (current != null) current.run();
    }
}
