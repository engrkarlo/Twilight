package com.siberanka.twilight.integration.mob;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RiptideLaunchTest {
    private static double length(double[] v) {
        return Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
    }

    @Test void strengthMatchesJavaRiptideLevels() {
        assertEquals(1.5, RiptideLaunch.strength(1), 1.0E-9);
        assertEquals(2.25, RiptideLaunch.strength(2), 1.0E-9);
        assertEquals(3.0, RiptideLaunch.strength(3), 1.0E-9);
    }

    @Test void noRiptideNoLaunch() {
        assertEquals(0.0, RiptideLaunch.strength(0));
        assertEquals(0.0, RiptideLaunch.strength(-2));
        assertEquals(0.0, length(RiptideLaunch.velocity(30f, 10f, 0)), 1.0E-9);
    }

    @Test void launchFollowsTheLookDirectionLikeJava() {
        double[] south = RiptideLaunch.velocity(0f, 0f, 1);       // yaw 0 faces +Z
        assertEquals(0.0, south[0], 1.0E-6);
        assertEquals(0.0, south[1], 1.0E-6);
        assertEquals(1.5, south[2], 1.0E-6);
        double[] west = RiptideLaunch.velocity(90f, 0f, 1);       // yaw 90 faces -X
        assertEquals(-1.5, west[0], 1.0E-6);
        assertEquals(0.0, west[2], 1.0E-6);
        double[] up = RiptideLaunch.velocity(0f, -90f, 3);        // negative pitch looks up
        assertEquals(3.0, up[1], 1.0E-6);
        double[] down = RiptideLaunch.velocity(0f, 90f, 2);
        assertEquals(-2.25, down[1], 1.0E-6);
    }

    @Test void speedDoesNotDependOnTheAngle() {
        for (float yaw = -180f; yaw <= 180f; yaw += 37f) {
            for (float pitch = -90f; pitch <= 90f; pitch += 29f) {
                assertEquals(2.25, length(RiptideLaunch.velocity(yaw, pitch, 2)), 1.0E-6);
            }
        }
    }
}
