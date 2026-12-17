/* Check that wheel movements add up to the right position.
--------------------------------------------------------------------------------
`com.example.buddychat.utils.sensors.WheelOdometryTest`

Runs on the JVM: a position is plain arithmetic, and needs neither the SDK nor
the robot. Movements are split into small readings, as the wheels report them.

*/
package com.example.buddychat.utils.sensors;

import org.junit.Assert;
import org.junit.Test;


// ================================================================================
// Wheel Odometry Test
// ================================================================================
// Straight moves, turns in place, and curves
public class WheelOdometryTest {
    // Largest difference that still counts as equal (a millimeter, or a thousandth of a radian)
    private static final double TOLERANCE = 0.001;

    // Where every drive starts
    private static final WheelOdometry.Pose START = new WheelOdometry.Pose(0, 0, 0);


    // --------------------------------------------------------------------------------
    // Drives
    // --------------------------------------------------------------------------------
    // Rolling forward and then back ends at the start
    @Test public void forwardAndBackEndsAtTheStart() {
        final WheelOdometry.Pose ahead = drive(START, 1.5, 0);
        assertPose(1.5, 0, 0, ahead);
        assertPose(0,   0, 0, drive(ahead, -1.5, 0));
    }

    // After a left turn, forward is to the left of the start
    @Test public void forwardAfterALeftTurnGoesLeft() {
        final WheelOdometry.Pose turned = drive(START, 0, Math.PI / 2);
        assertPose(0, 0, Math.PI / 2, turned);
        assertPose(0, 2, Math.PI / 2, drive(turned, 2, 0));
    }

    // Four sides and four right turns come back to the start, having turned all the way around
    @Test public void squareComesBackToTheStart() {
        WheelOdometry.Pose pose = START;
        for (int side = 0; side < 4; side++) { pose = drive(drive(pose, 1, 0), 0, -Math.PI / 2); }
        assertPose(0, 0, -2 * Math.PI, pose);
    }

    // A quarter circle of 1 m radius to the left ends 1 m ahead and 1 m to the left
    @Test public void curveFollowsItsCircle() {
        assertPose(1, 1, Math.PI / 2, drive(START, Math.PI / 2, Math.PI / 2));
    }


    // --------------------------------------------------------------------------------
    // Helpers
    // --------------------------------------------------------------------------------
    // Split one movement into 20 readings (two seconds of them)
    private static WheelOdometry.Pose drive(WheelOdometry.Pose from, double meters, double radians) {
        WheelOdometry.Pose pose = from;
        for (int i = 0; i < 20; i++) { pose = pose.moved(meters / 20, radians / 20); }
        return pose;
    }

    // Compare a position with the expected one
    private static void assertPose(double xM, double yM, double headingRad, WheelOdometry.Pose pose) {
        Assert.assertEquals(xM,         pose.xM,         TOLERANCE);
        Assert.assertEquals(yM,         pose.yM,         TOLERANCE);
        Assert.assertEquals(headingRad, pose.headingRad, TOLERANCE);
    }
}
