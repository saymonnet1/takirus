package com.takirus.wmotiondetector.motiondetector.Detector;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Locale;

/**
 * Draws the 10x10 grid, its numbers and the excluded areas onto a captured frame.
 *
 * The picture is the answer to "what did I actually exclude": the red translucent
 * cells are skipped by the detector, everything else is watched.
 */
public final class MaskOverlay {

    private MaskOverlay() { }

    public static byte[] draw(byte[] jpg, List<GridMask.Rect> rects) {
        if (jpg == null || jpg.length == 0) return jpg;

        Bitmap decoded = BitmapFactory.decodeByteArray(jpg, 0, jpg.length);
        if (decoded == null) return jpg;

        Bitmap bitmap = decoded.copy(Bitmap.Config.ARGB_8888, true);
        if (bitmap == null) return jpg;

        Canvas canvas = new Canvas(bitmap);
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        float cellW = width / (float) GridMask.GRID;
        float cellH = height / (float) GridMask.GRID;

        Paint fill = new Paint();
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(0x66FF0000);

        for (GridMask.Rect rect : rects) {
            canvas.drawRect(rect.x1 * cellW, rect.y1 * cellH,
                    (rect.x2 + 1) * cellW, (rect.y2 + 1) * cellH, fill);
        }

        Paint line = new Paint();
        line.setStyle(Paint.Style.STROKE);
        line.setColor(0x99FFFFFF);
        line.setStrokeWidth(Math.max(1f, width / 500f));

        for (int i = 0; i <= GridMask.GRID; i++) {
            float x = i * cellW;
            float y = i * cellH;
            canvas.drawLine(x, 0, x, height, line);
            canvas.drawLine(0, y, width, y, line);
        }

        Paint text = new Paint();
        text.setAntiAlias(true);
        text.setColor(Color.WHITE);
        text.setTextSize(Math.max(12f, width / 34f));
        text.setShadowLayer(Math.max(2f, width / 260f), 1f, 1f, Color.BLACK);

        // Column numbers along the top, row numbers along the left edge.
        for (int i = 0; i < GridMask.GRID; i++) {
            String label = String.valueOf(i);
            float textSize = text.measureText(label);
            canvas.drawText(label, i * cellW + (cellW - textSize) / 2f, text.getTextSize(), text);
            canvas.drawText(label, Math.max(2f, cellW / 12f),
                    i * cellH + cellH / 2f + text.getTextSize() / 3f, text);
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out);
        return out.toByteArray();
    }

    /** "0,0-3,5 · 5,9-9,9" or "нет исключённых областей". */
    public static String summary(List<GridMask.Rect> rects) {
        if (rects.isEmpty()) return "нет исключённых областей";

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < rects.size(); i++) {
            if (i > 0) sb.append(" · ");
            GridMask.Rect rect = rects.get(i);
            sb.append(String.format(Locale.US, "%d,%d-%d,%d",
                    rect.x1, rect.y1, rect.x2, rect.y2));
        }
        return sb.toString();
    }
}
