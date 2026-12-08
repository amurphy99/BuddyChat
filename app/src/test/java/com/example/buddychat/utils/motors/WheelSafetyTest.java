/* Check the wheel safety rules against body sensor readings.
--------------------------------------------------------------------------------
`com.example.buddychat.utils.motors.WheelSafetyTest`

Runs on the JVM: the rules read plain fields of the SDK's reading class, and
neither call the SDK nor log. A new reading has every distance at 0 (no object
seen) and every flag off, which is a clear path for every step.

*/
package com.example.buddychat.utils.motors;

import org.junit.Assert;
import org.junit.Test;

// Buddy SDK
import com.bfr.buddy.usb.shared.BodySensorData;


// ================================================================================
// Wheel Safety Test
// ================================================================================
// What blocks a straight step or a turn in place, and what does not
public class WheelSafetyTest {
    // --------------------------------------------------------------------------------
    // Clear Paths
    // --------------------------------------------------------------------------------
    // Sensors that see nothing allow both directions
    @Test public void clearReadingAllowsBothDirections() {
        final BodySensorData body = new BodySensorData();
        Assert.assertNull(WheelSafety.blocked(WheelMotors.Direction.FORWARD,  body));
        Assert.assertNull(WheelSafety.blocked(WheelMotors.Direction.BACKWARD, body));
    }

    // An object at the stop distance or beyond does not block
    @Test public void objectAtTheStopDistanceDoesNotBlock() {
        final BodySensorData body = new BodySensorData();
        body.distance1ObjCenter = 300;
        body.distance1ObjBack   = 900;
        Assert.assertNull(WheelSafety.blocked(WheelMotors.Direction.FORWARD,  body));
        Assert.assertNull(WheelSafety.blocked(WheelMotors.Direction.BACKWARD, body));
    }


    // --------------------------------------------------------------------------------
    // Objects in the Way
    // --------------------------------------------------------------------------------
    // A close object in front blocks forward only
    @Test public void closeObjectInFrontBlocksForwardOnly() {
        final BodySensorData body = new BodySensorData();
        body.distance1ObjCenter = 250;
        Assert.assertEquals("Center ToF sees an object at 250 mm", WheelSafety.blocked(WheelMotors.Direction.FORWARD, body));
        Assert.assertNull(WheelSafety.blocked(WheelMotors.Direction.BACKWARD, body));
    }

    // A close object behind blocks backward only
    @Test public void closeObjectBehindBlocksBackwardOnly() {
        final BodySensorData body = new BodySensorData();
        body.distance1ObjBack = 120;
        Assert.assertEquals("Back ToF sees an object at 120 mm", WheelSafety.blocked(WheelMotors.Direction.BACKWARD, body));
        Assert.assertNull(WheelSafety.blocked(WheelMotors.Direction.FORWARD, body));
    }

    // An ultrasound sensor at a front corner blocks forward too
    @Test public void closeObjectAtAFrontCornerBlocksForward() {
        final BodySensorData body = new BodySensorData();
        body.distanceUSFR = 80;
        Assert.assertEquals("Right US sees an object at 80 mm", WheelSafety.blocked(WheelMotors.Direction.FORWARD, body));
    }


    // --------------------------------------------------------------------------------
    // Sensors That Cannot Be Trusted
    // --------------------------------------------------------------------------------
    // A sensor in error blocks the direction it faces
    @Test public void sensorErrorBlocksItsDirection() {
        final BodySensorData body = new BodySensorData();
        body.leftTofError = true;
        body.backTofError = true;
        Assert.assertEquals("Left ToF reports an error", WheelSafety.blocked(WheelMotors.Direction.FORWARD,  body));
        Assert.assertEquals("Back ToF reports an error", WheelSafety.blocked(WheelMotors.Direction.BACKWARD, body));
    }

    // A disabled sensor (65535 from a ToF, -1 from an ultrasound sensor) blocks the direction it faces
    @Test public void disabledSensorBlocksItsDirection() {
        final BodySensorData tofOff = new BodySensorData();
        tofOff.distance1ObjRight = 65_535;
        Assert.assertEquals("Right ToF is switched off", WheelSafety.blocked(WheelMotors.Direction.FORWARD, tofOff));

        final BodySensorData usOff = new BodySensorData();
        usOff.distanceUSFL = -1;
        Assert.assertEquals("Left US is switched off", WheelSafety.blocked(WheelMotors.Direction.FORWARD, usOff));
    }


    // --------------------------------------------------------------------------------
    // Ledges
    // --------------------------------------------------------------------------------
    // A ledge sensor's alarm or error blocks both directions
    @Test public void ledgeSensorBlocksBothDirections() {
        final BodySensorData alarm = new BodySensorData();
        alarm.tof3Alarm = true;
        Assert.assertEquals("Ledge sensor 3 raised its alarm", WheelSafety.blocked(WheelMotors.Direction.FORWARD,  alarm));
        Assert.assertEquals("Ledge sensor 3 raised its alarm", WheelSafety.blocked(WheelMotors.Direction.BACKWARD, alarm));

        final BodySensorData error = new BodySensorData();
        error.tof5Error = true;
        Assert.assertEquals("Ledge sensor 5 reports an error", WheelSafety.blocked(WheelMotors.Direction.FORWARD,  error));
        Assert.assertEquals("Ledge sensor 5 reports an error", WheelSafety.blocked(WheelMotors.Direction.BACKWARD, error));
    }


    // --------------------------------------------------------------------------------
    // Turns in Place
    // --------------------------------------------------------------------------------
    // Sensors that see nothing allow a turn either way
    @Test public void clearReadingAllowsATurn() {
        final BodySensorData body = new BodySensorData();
        Assert.assertNull(WheelSafety.blocked(WheelMotors.Direction.TURN_LEFT,  body));
        Assert.assertNull(WheelSafety.blocked(WheelMotors.Direction.TURN_RIGHT, body));
    }

    // A close object in front or behind blocks a turn either way
    @Test public void closeObjectInFrontOrBehindBlocksATurn() {
        final BodySensorData front = new BodySensorData();
        front.distanceUSFL = 200;
        Assert.assertEquals("Left US sees an object at 200 mm", WheelSafety.blocked(WheelMotors.Direction.TURN_LEFT,  front));
        Assert.assertEquals("Left US sees an object at 200 mm", WheelSafety.blocked(WheelMotors.Direction.TURN_RIGHT, front));

        final BodySensorData behind = new BodySensorData();
        behind.distance1ObjBack = 120;
        Assert.assertEquals("Back ToF sees an object at 120 mm", WheelSafety.blocked(WheelMotors.Direction.TURN_LEFT,  behind));
        Assert.assertEquals("Back ToF sees an object at 120 mm", WheelSafety.blocked(WheelMotors.Direction.TURN_RIGHT, behind));
    }

    // A sensor that cannot be trusted, front or back, blocks a turn, and so does a ledge
    @Test public void untrustedSensorOrLedgeBlocksATurn() {
        final BodySensorData backError = new BodySensorData();
        backError.backTofError = true;
        Assert.assertEquals("Back ToF reports an error", WheelSafety.blocked(WheelMotors.Direction.TURN_LEFT, backError));

        final BodySensorData frontOff = new BodySensorData();
        frontOff.distance1ObjCenter = 65_535;
        Assert.assertEquals("Center ToF is switched off", WheelSafety.blocked(WheelMotors.Direction.TURN_RIGHT, frontOff));

        final BodySensorData ledge = new BodySensorData();
        ledge.tof2Alarm = true;
        Assert.assertEquals("Ledge sensor 2 raised its alarm", WheelSafety.blocked(WheelMotors.Direction.TURN_LEFT, ledge));
    }
}
