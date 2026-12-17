/* Keep track of where Buddy is by adding up how far its wheels moved it.
--------------------------------------------------------------------------------
`com.example.buddychat.utils.sensors.WheelOdometry`

Each wheel reading (about ten a second) says how far Buddy moved since the one
before it. Added up, they give Buddy's position and heading since the app
started. Every reading has to be added, so this runs on the sensor callback;
telemetry sends only five a second.

NOTE: The position drifts: each reading's small error stays in the sum. Wheels
      that slip, or someone picking Buddy up, also throw it off, and nothing here
      can tell.

NOTE: The SDK does not say what `displacement` holds. The 2026-12-14 logs fit
      meters forward and radians to the left: straight moves came out within about
      5% of what was asked, and the few turns about 17% short.

*/
package com.example.buddychat.utils.sensors;

// Buddy SDK
import com.bfr.buddy.usb.shared.MotorMotionData;


// ================================================================================
// Wheel Odometry
// ================================================================================
// Hold Buddy's newest position, and move it on with each wheel reading
public final class WheelOdometry {
    private WheelOdometry() {}  // Static-only class

    // Newest position (replaced only by the sensor callback, read by the media worker)
    private static volatile Pose current = new Pose(0, 0, 0);

    // Move the position on by one wheel reading
    static void onMotionReading(MotorMotionData d) { current = current.moved(d.displacement[0], d.displacement[1]); }

    // Where Buddy is now
    public static Pose pose() { return current; }


    // --------------------------------------------------------------------------------
    // Pose
    // --------------------------------------------------------------------------------
    // Position and heading, measured from where Buddy stood and faced when the app started
    public static final class Pose {
        public final double xM;          // Meters ahead of the start
        public final double yM;          // Meters to the left of the start
        public final double headingRad;  // Turned to the left since the start (a full turn counts on past 2π)

        // Describe one position
        Pose(double xM, double yM, double headingRad) { this.xM = xM; this.yM = yM; this.headingRad = headingRad; }

        // The position after rolling `meters` ahead while turning `radians` to the left
        Pose moved(double meters, double radians) {
            final double midwayRad = headingRad + (radians / 2);  // Buddy turns while it rolls
            return new Pose(xM + (meters * Math.cos(midwayRad)), yM + (meters * Math.sin(midwayRad)), headingRad + radians);
        }
    }
}
