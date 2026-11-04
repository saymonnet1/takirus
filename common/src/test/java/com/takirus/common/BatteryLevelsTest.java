package com.takirus.common;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Every ten percent on the way down, one message per step. */
public class BatteryLevelsTest {

    @Test
    public void exactStepsAreReported() {
        assertEquals(90, BatteryLevels.nextReportedPercent(90, 100));
        assertEquals(80, BatteryLevels.nextReportedPercent(80, 90));
        assertEquals(10, BatteryLevels.nextReportedPercent(9, 20));
    }

    @Test
    public void coarseReadingsStillReportTheCrossedStep() {
        assertEquals(90, BatteryLevels.nextReportedPercent(89, 100));
        assertEquals(80, BatteryLevels.nextReportedPercent(79, 90));
    }

    @Test
    public void nothingIsSentWithinTheSameStep() {
        assertEquals(-1, BatteryLevels.nextReportedPercent(95, 100));
        assertEquals(-1, BatteryLevels.nextReportedPercent(100, 100));
        assertEquals(-1, BatteryLevels.nextReportedPercent(85, 90));
    }

    @Test
    public void chargingDoesNotProduceMessages() {
        assertEquals(-1, BatteryLevels.nextReportedPercent(99, 50));
    }

    @Test
    public void stopsAtTenPercent() {
        assertEquals(-1, BatteryLevels.nextReportedPercent(5, 10));
        assertEquals(-1, BatteryLevels.nextReportedPercent(0, 10));
    }
}
