package com.takirus.common;

/**
 * Battery level steps: the user wants a message at every ten percent on the way
 * down (90, 80, 70, ...), even when the platform reports uneven numbers like 89.
 *
 * Kept here, away from Android types, so the stepping rule is unit tested.
 */
public final class BatteryLevels {

    private BatteryLevels() { }

    /**
     * @param level       current battery percentage
     * @param lastReported percentage of the last message that was sent
     * @return the percentage to report now, or -1 when nothing should be sent
     */
    public static int nextReportedPercent(int level, int lastReported) {
        if (level < 0 || level > 100) return -1;
        if (lastReported <= 10) return -1;

        // Step exactly one ten-percent mark down, so a coarse reading (89) still
        // produces the 90 that was crossed.
        if (level <= lastReported - 10) return lastReported - 10;
        return -1;
    }
}
