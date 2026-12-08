/* Count and measure one media session's camera frames for the state report.
--------------------------------------------------------------------------------
`com.example.buddychat.network.media.MediaStats`

MediaSocketManager makes one at each media_start and uses it only on its worker
thread. The frame rate, capture time, and frame size are averages over the last
WINDOW_MS, so each state report shows what the stream is doing now: a capture
time longer than the tick means the camera is the limit, and a growing send
queue (reported by the caller) means the network is.

It also counts the backend commands answered so far. Every state report and
every image carries that count, so the admin page can tell the first image
taken after a command from the ones taken before it.

*/
package com.example.buddychat.network.media;

import android.os.SystemClock;

import androidx.annotation.Nullable;

import org.json.JSONObject;

// From this project
import com.example.buddychat.utils.vision.CameraFrames;


// ================================================================================
// Media Stats
// ================================================================================
// Frame counters for the whole session, and measurements over the last window
final class MediaStats {
    // Window the frame rate, capture time, and frame size are averaged over
    private static final long WINDOW_MS = 1_000L;

    // Whole-session counters
    private long              frameSeq;         // Frames captured, as numbered in the image header
    private long              framesSent;       // Frames handed to the socket
    private long              framesDropped;    // Frames skipped (camera error or backed-up socket)
    private long              commandsHandled;  // Backend commands answered, heartbeats included
    @Nullable private Integer width;            // Null until the first frame
    @Nullable private Integer height;
    @Nullable private String  lastError;        // Most recent reason a frame was skipped

    // The window being measured
    private long windowStartMs = SystemClock.elapsedRealtime();
    private long windowFrames;                // Frames sent in it
    private long windowCaptureMs;             // Time spent grabbing and encoding them
    private long windowBytes;                 // Their JPEG bytes

    // The last full window's averages (null until one has ended, or when it sent no frame)
    @Nullable private Double measuredFps;
    @Nullable private Double captureMs;
    @Nullable private Double frameKb;


    // --------------------------------------------------------------------------------
    // Counting
    // --------------------------------------------------------------------------------
    // Number the next captured frame (a frame the socket then refuses keeps its number)
    long nextSeq() { return ++frameSeq; }

    // Count one frame handed to the socket, and how long it took to grab and encode
    void sent(CameraFrames.Frame frame, long tookMs) {
        framesSent++;
        width  = frame.width;
        height = frame.height;

        // This window's totals
        windowFrames    += 1;
        windowCaptureMs += tookMs;
        windowBytes     += frame.jpeg.length;
    }

    // Count one answered backend command, and report how many have been answered
    void commandHandled () { commandsHandled++;      }
    long commandsHandled() { return commandsHandled; }

    // Count one skipped frame; true when its reason is new, so the caller logs each reason once
    boolean dropped(String reason) {
        framesDropped++;
        if (reason.equals(lastError)) return false;
        lastError = reason;
        return true;
    }

    // Average the window once it is over, and start the next one (called every tick)
    void closeWindow(long nowMs) {
        final long spanMs = nowMs - windowStartMs;
        if (spanMs < WINDOW_MS) return;

        // A window that sent nothing has a rate of zero, and no capture time or size
        measuredFps = windowFrames * 1_000.0 / spanMs;
        captureMs   = (windowFrames > 0) ? ((double) windowCaptureMs / windowFrames) : null;
        frameKb     = (windowFrames > 0) ? (windowBytes / 1_024.0   / windowFrames) : null;

        // Next window
        windowStartMs   = nowMs;
        windowFrames    = 0L;
        windowCaptureMs = 0L;
        windowBytes     = 0L;
    }


    // --------------------------------------------------------------------------------
    // Reporting
    // --------------------------------------------------------------------------------
    // The `video` part of the state report (null where a value is not known yet)
    JSONObject report(double requestedFps, double effectiveFps, long queueBytes) {
        return MediaFrames.object(
            "requested_fps",  requestedFps,
            "effective_fps",  effectiveFps,
            "measured_fps",   measuredFps,
            "capture_ms",     captureMs,
            "frame_kb",       frameKb,
            "queue_bytes",    queueBytes,
            "width",          width,
            "height",         height,
            "frames_sent",    framesSent,
            "frames_dropped", framesDropped
        );
    }

    // Most recent reason a frame was skipped (null when none was)
    @Nullable String lastError() { return lastError; }
}
