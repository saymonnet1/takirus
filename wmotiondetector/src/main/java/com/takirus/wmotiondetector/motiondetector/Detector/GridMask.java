package com.takirus.wmotiondetector.motiondetector.Detector;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/**
 * Areas of the frame that are ignored by motion detection.
 *
 * The user thinks in a 10x10 grid, so that is the storage format: rectangles of
 * cells, each cell 0..9 in both directions, included by its corners. The detector
 * itself works on a 40x40 map, which divides evenly by ten.
 */
public final class GridMask {

    public static final int GRID = 10;

    private static final String PREFS = "exclude.mask";
    private static final String KEY = "RECTS";

    private static SharedPreferences prefs;
    private static final List<Rect> RECTS = new ArrayList<>();

    private GridMask() { }

    /** One excluded rectangle, corners inclusive and normalised (x1<=x2, y1<=y2). */
    public static final class Rect {
        public int x1, y1, x2, y2;

        public Rect(int x1, int y1, int x2, int y2) {
            this.x1 = Math.min(x1, x2);
            this.y1 = Math.min(y1, y2);
            this.x2 = Math.max(x1, x2);
            this.y2 = Math.max(y1, y2);
        }

        public String text() {
            return x1 + "," + y1 + " " + x2 + "," + y2;
        }
    }

    public static synchronized void init(Context context) {
        if (prefs != null) return;
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        load();
    }

    private static void load() {
        RECTS.clear();
        String raw = prefs.getString(KEY, "");
        if (raw == null || raw.isEmpty()) return;

        // "x1,y1,x2,y2;x1,y1,x2,y2"
        for (String part : raw.split(";")) {
            String[] n = part.split(",");
            if (n.length != 4) continue;
            try {
                RECTS.add(new Rect(Integer.parseInt(n[0]), Integer.parseInt(n[1]),
                        Integer.parseInt(n[2]), Integer.parseInt(n[3])));
            } catch (Exception ignored) { }
        }
    }

    private static void save() {
        // Without init (plain JVM tests) the mask simply lives in memory.
        if (prefs == null) return;

        StringBuilder sb = new StringBuilder();
        for (Rect rect : RECTS) {
            if (sb.length() > 0) sb.append(';');
            sb.append(rect.x1).append(',').append(rect.y1).append(',')
                    .append(rect.x2).append(',').append(rect.y2);
        }
        prefs.edit().putString(KEY, sb.toString()).apply();
    }

    public static synchronized List<Rect> getRects() {
        return new ArrayList<>(RECTS);
    }

    /** Adds a rectangle, clipped to the grid; returns its 1-based number. */
    public static synchronized int add(int x1, int y1, int x2, int y2) {
        Rect rect = new Rect(clamp(x1), clamp(y1), clamp(x2), clamp(y2));
        RECTS.add(rect);
        save();
        return RECTS.size();
    }

    /** Removes by 1-based number; false when the number does not exist. */
    public static synchronized boolean remove(int number) {
        if (number < 1 || number > RECTS.size()) return false;
        RECTS.remove(number - 1);
        save();
        return true;
    }

    public static synchronized void clear() {
        RECTS.clear();
        save();
    }

    /** True when the grid cell is covered by any excluded rectangle. */
    public static synchronized boolean isExcluded(int cellX, int cellY) {
        for (Rect rect : RECTS) {
            if (cellX >= rect.x1 && cellX <= rect.x2
                    && cellY >= rect.y1 && cellY <= rect.y2) {
                return true;
            }
        }
        return false;
    }

    /**
     * Same check for the 40x40 detector map: each grid cell covers 4x4 points.
     *
     * The grid the user sees is drawn on the JPEG, which is rotated by the camera
     * angle, while detection runs on the raw frame. The point is therefore rotated
     * back into the picture's coordinates before the cell is chosen.
     */
    public static boolean isExcludedPoint(int pointX, int pointY, int mapSize, int angle) {
        double rx = (pointX + 0.5) / mapSize;
        double ry = (pointY + 0.5) / mapSize;

        double dx, dy;
        if (angle == 90) {
            dx = 1.0 - ry;
            dy = rx;
        } else if (angle == 180) {
            dx = 1.0 - rx;
            dy = 1.0 - ry;
        } else if (angle == 270) {
            dx = ry;
            dy = 1.0 - rx;
        } else {
            dx = rx;
            dy = ry;
        }

        return isExcluded(clamp((int) (dx * GRID)), clamp((int) (dy * GRID)));
    }

    public static int clamp(int value) {
        if (value < 0) return 0;
        if (value > GRID - 1) return GRID - 1;
        return value;
    }
}
