package delta2.system.wmotiondetector.motiondetector.Common;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.YuvImage;

import java.io.ByteArrayOutputStream;

import delta2.system.common.Helper;
import delta2.system.wmotiondetector.motiondetector.Mediator.IGetRawPictureCallback;

public class RawPicture {

    public byte data[];
    public byte[] getData() { return data; }

    public byte[] getDataCopy() {
        if (data == null) return null;
        byte[] copy = new byte[data.length];
        System.arraycopy(data, 0, copy, 0, data.length);
        return copy;
    }

    public int w;
    public int h;
    public int angle;
    public int delta;
    public String msgId;

    private final IGetRawPictureCallback callback;

    public RawPicture(IGetRawPictureCallback c) { callback = c; }

    public void NotifyNewData() { callback.OnGetRawPicture(); }

    public void OnDestroy() { }

    public Bitmap getBitmap() { return toBitmap(data, w, h, angle); }

    public Bitmap getBitmapPreview(int newW, int newH) {
        return Bitmap.createScaledBitmap(getBitmapPreview100(), newW, newH, false);
    }

    /**
     * Encodes a frame the caller owns. Static, so the detector can hand a copy
     * to a worker thread and encode it without touching the fields of the
     * shared instance the camera thread is still updating.
     */
    public static Bitmap toBitmap(byte[] data, int w, int h, int angle) {
        try {
            YuvImage yuv = new YuvImage(data, ImageFormat.NV21, w, h, null);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            yuv.compressToJpeg(new Rect(0, 0, w, h), 100, out);
            byte[] bytes = out.toByteArray();
            Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);

            if (angle != 0) {
                Matrix matrix = new Matrix();
                matrix.postRotate(angle);
                return Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
            }
            return bitmap;
        } catch (Exception e) {
            Helper.Ex2Log(e);
            return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
        }
    }

    public byte[] getJpg() { return toJpg(data, w, h, angle); }

    public static byte[] toJpg(byte[] data, int w, int h, int angle) {
        try {
            ByteArrayOutputStream stream = new ByteArrayOutputStream();
            toBitmap(data, w, h, angle).compress(Bitmap.CompressFormat.JPEG, 90, stream);
            return stream.toByteArray();
        } catch (Exception e) {
            Helper.Ex2Log(e);
            return null;
        }
    }

    //region small preview via YUV subsampling
    public static class point { public int y, u, v; }

    private final static int previewHeight = 120;
    private final static int previewWidth = 160;
    private final static int previewSize = previewWidth * previewHeight;

    private static int prevHeight = -1;
    private static int prevWidth = -1;
    private static final point[] previewPoints = new point[previewSize];

    private void initPoints(int width, int height) {
        int frameSize = width * height;
        int[] scaleH = new int[previewHeight];
        int[] scaleW = new int[previewWidth];

        for (int i = 0; i < previewHeight; i++)
            scaleH[i] = (int) Math.floor(height * ((float) i / previewHeight));
        for (int i = 0; i < previewWidth; i++)
            scaleW[i] = (int) Math.floor(width * ((float) i / previewWidth));

        int pointCrr = 0;
        for (int hh = 0; hh < previewHeight; hh++)
            for (int ww = 0; ww < previewWidth; ww++) {
                previewPoints[pointCrr] = new point();
                previewPoints[pointCrr].y = scaleH[hh] * width + scaleW[ww];
                double k = previewPoints[pointCrr].y / (width * 2.0);
                int r = (int) Math.floor(k);
                double ost = k - r;
                if (ost > 0.5) ost -= 0.5;
                int c = (int) Math.floor(ost * width) * 2;
                previewPoints[pointCrr].u = frameSize + r * width + c;
                previewPoints[pointCrr].v = previewPoints[pointCrr].u + 1;
                pointCrr++;
            }
    }

    private static int convertYUVtoRGB(int y, int u, int v) {
        int r = y + (int) (1.402f * v);
        int g = y - (int) (0.344f * u + 0.714f * v);
        int b = y + (int) (1.772f * u);
        r = r > 255 ? 255 : r < 0 ? 0 : r;
        g = g > 255 ? 255 : g < 0 ? 0 : g;
        b = b > 255 ? 255 : b < 0 ? 0 : b;
        return 0xff000000 | (b << 16) | (g << 8) | r;
    }

    public Bitmap getBitmapPreview100() {
        if (data == null) return null;
        if (prevHeight != h || prevWidth != w) {
            prevWidth = w;
            prevHeight = h;
            initPoints(w, h);
        }

        int[] argb = new int[previewSize];
        for (int i = 0; i < previewSize; i++) {
            int y = data[previewPoints[i].y] & 0xff;
            int u = (data[previewPoints[i].u] & 0xff) - 128;
            int v = (data[previewPoints[i].v] & 0xff) - 128;
            argb[i] = convertYUVtoRGB(y, u, v);
        }
        Bitmap bitmap = Bitmap.createBitmap(argb, previewWidth, previewHeight, Bitmap.Config.ARGB_8888);
        if (angle != 0) {
            Matrix matrix = new Matrix();
            matrix.postRotate(angle);
            return Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
        }
        return bitmap;
    }
    //endregion
}
