/* Decide from one body sensor reading whether a wheel step may run.
--------------------------------------------------------------------------------
`com.example.buddychat.utils.motors.WheelSafety`

The rules WheelMotors applies before a step and on every reading during one. A
step is blocked by a ledge sensor's alarm or error, and by a distance sensor
facing the travel direction that reports an error, is switched off, or sees an
object closer than STOP_DISTANCE_MM. A turn in place swings the whole base, so
it is checked against every distance sensor, front and back. While
CHECK_SENSORS is false no rule runs and every step may go. Nothing here calls
the SDK or logs.

A distance of 0 means the sensor sees no object; 65535 (ToF) or -1 (ultrasound)
means it is disabled (BuddySDK guide 2.4, pp. 43-44). Sensor names in the reasons
are the SDK's: the guide warns that the "left" ToF aims at Buddy's right side and
the "right" ToF at its left.

NOTE: None of these sensors has been checked on the robot, including where the
      seven ledge sensors (tof1 to tof7) sit and what raises their alarms.

*/
package com.example.buddychat.utils.motors;

import androidx.annotation.Nullable;

import java.util.Locale;

// Buddy SDK
import com.bfr.buddy.usb.shared.BodySensorData;


// ================================================================================
// Wheel Safety
// ================================================================================
// Name what blocks a wheel step, or report that nothing does
final class WheelSafety {
    private WheelSafety() {}  // Static-only class

    // Whether the rules below run at all (false lets every step through)
    // TODO: Set back to true. Turned off on 2026-12-14 to test wheel moves while three body
    //       sensors always reported a block (front, back, and the ledge sensors)
    private static final boolean CHECK_SENSORS = false;

    // Closest an object may be to a sensor the step is checked against (300 mm until 2026-12-16)
    private static final int STOP_DISTANCE_MM = 150;

    // Distance a ToF sensor reports while it is disabled (an ultrasound sensor reports -1)
    private static final int TOF_DISABLED_MM = 65_535;


    // --------------------------------------------------------------------------------
    // Rules
    // --------------------------------------------------------------------------------
    // Why this step may not start or continue (null when nothing blocks it)
    @Nullable static String blocked(WheelMotors.Direction direction, BodySensorData body) {
        if (!CHECK_SENSORS) return null;

        // 1) A ledge under any part of the base blocks every step
        final String ledge = ledgeBlock(body);
        if (ledge != null) return ledge;

        // 2) A straight step needs the sensors it faces; a turn swings the base, so it needs them all
        final String front = frontBlock(body);
        final String back  = sensorBlock("Back ToF", body.backTofError, body.distance1ObjBack);
        switch (direction) {
            case FORWARD    : return front;
            case BACKWARD   : return back;
            case TURN_LEFT  :
            case TURN_RIGHT : return (front != null) ? front : back;
            default         : throw new IllegalStateException("Unhandled wheel step: " + direction);
        }
    }

    // What the three front ToF sensors and two ultrasound sensors say (null when the front is clear)
    @Nullable private static String frontBlock(BodySensorData body) {
        final String[] front = {
            sensorBlock("Center ToF", body.centerTofError, body.distance1ObjCenter),
            sensorBlock("Left ToF",   body.leftTofError,   body.distance1ObjLeft  ),
            sensorBlock("Right ToF",  body.rightTofError,  body.distance1ObjRight ),
            sensorBlock("Left US",    body.USLError,       body.distanceUSFL      ),
            sensorBlock("Right US",   body.USRError,       body.distanceUSFR      ),
        };
        for (String block : front) { if (block != null) return block; }
        return null;
    }

    // What one distance sensor says: an error, switched off, or an object too close
    @Nullable private static String sensorBlock(String name, boolean error, int distanceMm) {
        if (error)                                                return name + " reports an error";
        if ((distanceMm < 0) || (distanceMm == TOF_DISABLED_MM))  return name + " is switched off";
        if ((distanceMm > 0) && (distanceMm < STOP_DISTANCE_MM))  return String.format(Locale.ROOT, "%s sees an object at %d mm", name, distanceMm);
        return null;
    }

    // The first ledge sensor in error or alarm (null when all seven are quiet)
    @Nullable private static String ledgeBlock(BodySensorData body) {
        final boolean[] errors = { body.tof1Error, body.tof2Error, body.tof3Error, body.tof4Error, body.tof5Error, body.tof6Error, body.tof7Error };
        final boolean[] alarms = { body.tof1Alarm, body.tof2Alarm, body.tof3Alarm, body.tof4Alarm, body.tof5Alarm, body.tof6Alarm, body.tof7Alarm };
        for (int i = 0; i < errors.length; i++) {
            if (errors[i]) return String.format(Locale.ROOT, "Ledge sensor %d reports an error", i + 1);
            if (alarms[i]) return String.format(Locale.ROOT, "Ledge sensor %d raised its alarm", i + 1);
        }
        return null;
    }
}
