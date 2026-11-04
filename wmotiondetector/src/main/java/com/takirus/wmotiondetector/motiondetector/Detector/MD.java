package com.takirus.wmotiondetector.motiondetector.Detector;

import com.takirus.common.Helper;
import com.takirus.wmotiondetector.motiondetector.Mediator.MediatorMD;

public class MD {

    private static final int _NO_USE = -1;
    private static final int _OUT_W = 40;
    private static final int _OUT_H = 40;
    private static final int _OUT_CNT = _OUT_H * _OUT_W;

    private static final int _AVG_WHITE = 0;
    private static final int _AVG_BLACK = 1;

    // Per-instance state. These used to be static, so a detector restart (or a
    // second instance) shared and corrupted the comparison history.
    private final long[] mNewHash;
    private final long[] mPrevHash;
    private final long[] mCounts;
    private final long[] mArr0;

    private int[] mapData2Hash;
    private int prevH = -1;
    private int prevW = -1;

    private int mDelta;
    private int mDeltaAll;
    private boolean mIsNoFirst;

    public MD() {
        mDelta = 0;
        mIsNoFirst = false;
        mNewHash = new long[_OUT_CNT];
        mPrevHash = new long[_OUT_CNT];
        mCounts = new long[_OUT_CNT];
        mArr0 = new long[_OUT_CNT];
    }

    public void onDestroy() {
        // The buffers are owned by this instance and may still be read by an
        // in-flight camera callback; just drop the history and let them be
        // collected together with the object.
        reset();
    }

    /** Treats the next frame as the first one, e.g. after detection was paused. */
    public void reset() {
        mIsNoFirst = false;
    }

    public int GetDelta() { return mDelta; }

    private int[] getMapHW(int mapQnt, int qntPoints, boolean isMultiple) {
        float[] ruler = new float[mapQnt];
        int[] map = new int[qntPoints];
        float step = (float) qntPoints / mapQnt;
        for (int i = 0; i < mapQnt; i++) ruler[i] = i * step;

        for (int i = 0; i < qntPoints; i++) {
            int mapPos = mapQnt - 1;
            for (int m = mapQnt - 1; m > -1; m--) {
                if (ruler[m] <= i) { mapPos = m; break; }
            }
            map[i] = isMultiple ? mapPos * mapQnt : mapPos;
        }
        return map;
    }

    private void initHashMeas(int w, int h) {
        int[] wConv = getMapHW(_OUT_W, w, false);
        int[] hConv = getMapHW(_OUT_H, h, true);
        int hw = h * w;
        mapData2Hash = new int[hw];
        int i = 0;
        for (int hh = 0; hh < h; hh++)
            for (int ww = 0; ww < w; ww++)
                mapData2Hash[i++] = hConv[hh] + wConv[ww];
    }

    public long[] getHash(byte[] yuv, int width, int height) {
        try {
            if (prevH != height || prevW != width) initHashMeas(width, height);
            prevH = height;
            prevW = width;

            System.arraycopy(mArr0, 0, mNewHash, 0, _OUT_CNT);
            System.arraycopy(mArr0, 0, mCounts, 0, _OUT_CNT);

            int qnt = width * height;
            for (int i = 0; i < qnt; i++) {
                int pos = mapData2Hash[i];
                mNewHash[pos] += (0xff & yuv[i]);
                mCounts[pos]++;
            }

            long sum = 0;
            for (int p = 0; p < _OUT_CNT; p++) {
                int y = mCounts[p] > 0 ? (int) (mNewHash[p] / mCounts[p]) : 0;
                sum += y;
                mNewHash[p] = y;
            }

            float avg = ((float) sum / _OUT_CNT);
            for (int p = 0; p < _OUT_CNT; p++)
                if (mNewHash[p] > avg - 3 && mNewHash[p] < avg + 3) mNewHash[p] = _NO_USE;
                else if (mNewHash[p] > avg) mNewHash[p] = _AVG_WHITE;
                else mNewHash[p] = _AVG_BLACK;
        } catch (Exception ex) {
            Helper.Ex2Log(ex);
        }
        return mNewHash;
    }

    public int chkImg(byte[] data, int w, int h, int angle) {
        long[] ch = getHash(data, w, h);
        int delta = 0;
        int deltaAll = 0;
        for (int i = 0; i < _OUT_CNT; i++) {
            boolean changed = mPrevHash[i] != ch[i] && ch[i] != _NO_USE
                    && mPrevHash[i] != _NO_USE && mIsNoFirst;
            if (!changed) continue;

            deltaAll++;

            // Excluded cells are skipped entirely, so a moving tree branch or a
            // flickering lamp in that part of the frame cannot trigger the detector.
            int px = i % _OUT_W;
            int py = i / _OUT_W;
            if (GridMask.isExcludedPoint(px, py, _OUT_W, angle)) continue;

            delta++;
        }

        System.arraycopy(ch, 0, mPrevHash, 0, _OUT_CNT);
        mIsNoFirst = true;
        mDelta = delta;
        mDeltaAll = deltaAll;
        MediatorMD.SetInfo("delta = " + delta);
        return delta;
    }

    /** Changes counted without the mask; used to prove the mask is applied. */
    public int GetDeltaAll() { return mDeltaAll; }
}
