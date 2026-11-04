package com.takirus.wmotiondetector.motiondetector.Detector;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for the motion hash/delta core.
 *
 * MD works on the Y (luma) plane only, so a frame is just {@code width * height}
 * bytes вЂ” no NV21 chroma needed here. Keeping these tests on plain JVM is the
 * point: the detector algorithm must stay free of Android dependencies.
 */
public class MDTest {

    @Before
    public void resetMask() {
        GridMask.clear();
    }

    @After
    public void clearMask() {
        GridMask.clear();
    }

    private static final int W = 640;
    private static final int H = 480;
    private static final int CELLS = 40 * 40;

    private static byte[] flat(int luma) {
        byte[] frame = new byte[W * H];
        fill(frame, 0, 0, W, H, luma);
        return frame;
    }

    private static void fill(byte[] frame, int x0, int y0, int bw, int bh, int luma) {
        for (int y = y0; y < y0 + bh; y++)
            for (int x = x0; x < x0 + bw; x++)
                frame[y * W + x] = (byte) luma;
    }

    private static byte[] withBlock(int x0, int y0, int bw, int bh, int luma) {
        byte[] frame = flat(128);
        fill(frame, x0, y0, bw, bh, luma);
        return frame;
    }

    @Test
    public void firstFrameNeverReportsMotion() {
        MD md = new MD();
        assertEquals(0, md.chkImg(flat(128), W, H, 0));
    }

    @Test
    public void identicalFramesGiveZeroDelta() {
        MD md = new MD();
        byte[] frame = withBlock(60, 60, 180, 120, 255);

        md.chkImg(frame.clone(), W, H, 0);
        assertEquals(0, md.chkImg(frame.clone(), W, H, 0));
    }

    @Test
    public void noiseInsideTheGateIsIgnored() {
        MD md = new MD();
        Random random = new Random(42);

        byte[] a = new byte[W * H];
        byte[] b = new byte[W * H];
        for (int i = 0; i < a.length; i++) {
            a[i] = (byte) (128 + random.nextInt(5) - 2); // 126..130, inside +-3 gate
            b[i] = (byte) (128 + random.nextInt(5) - 2);
        }

        md.chkImg(a, W, H, 0);
        assertEquals("sensor noise must not be counted as motion", 0, md.chkImg(b, W, H, 0));
    }

    @Test
    public void singleBrightPixelIsBelowSensitivity() {
        MD md = new MD();
        md.chkImg(flat(128), W, H, 0);

        byte[] frame = flat(128);
        frame[240 * W + 320] = (byte) 255;

        // One pixel shifts its cell mean by <1 and the global mean not at all:
        // the +-3 gate intentionally hides it.
        assertEquals(0, md.chkImg(frame, W, H, 0));
    }

    @Test
    public void movingBrightBlockTriggersMotion() {
        MD md = new MD();
        md.chkImg(withBlock(60, 60, 180, 120, 255), W, H, 0);

        int delta = md.chkImg(withBlock(400, 300, 180, 120, 255), W, H, 0);

        assertTrue("a moving 180x120 block must exceed the default threshold of 8, got " + delta,
                delta > 8);
        assertTrue("delta cannot exceed the cell count, got " + delta, delta <= CELLS);
        assertEquals(md.GetDelta(), delta);
    }

    @Test
    public void uniformBrightnessChangeIsTreatedAsIllumination() {
        MD md = new MD();
        md.chkImg(flat(128), W, H, 0);

        // Every cell equals the frame mean in both frames, so everything stays
        // in the neutral bucket: lighting up the room alone is not "motion".
        assertEquals(0, md.chkImg(flat(200), W, H, 0));
    }

    @Test
    public void hashAlwaysHasCellGridSize() {
        MD md = new MD();
        assertEquals(CELLS, md.getHash(flat(128), W, H).length);
    }

    @Test
    public void resolutionChangeIsHandled() {
        MD md = new MD();

        byte[] small = new byte[320 * 240];
        byte[] large = new byte[W * H];
        md.chkImg(small, 320, 240, 0);
        md.chkImg(large, W, H, 0);

        assertEquals(0, md.chkImg(large.clone(), W, H, 0));
    }

    @Test
    public void instancesKeepSeparateHistory() {
        MD a = new MD();
        MD b = new MD();
        byte[] blockA = withBlock(60, 60, 180, 120, 255);
        byte[] blockB = withBlock(400, 300, 180, 120, 255);

        assertEquals(0, a.chkImg(blockA, W, H, 0));
        assertEquals(0, b.chkImg(blockB, W, H, 0));
        assertEquals(0, b.chkImg(blockB, W, H, 0)); // b sees no change

        // a must compare against its own history (blockA), not against the
        // frame b just processed, which is what static fields would do.
        assertTrue("detectors must not share hash history, got delta=" + a.GetDelta(),
                a.chkImg(blockB, W, H, 0) > 8);
    }

    @Test
    public void resetMakesTheNextFrameTheFirstOne() {
        MD md = new MD();
        md.chkImg(flat(128), W, H, 0);

        md.reset(); // detection was paused and resumed

        assertEquals(0, md.chkImg(withBlock(60, 60, 180, 120, 255), W, H, 0));
    }

    @Test
    public void motionInsideAnExcludedCellIsIgnored() {
        GridMask.add(6, 6, 9, 9); // right bottom area of the displayed frame

        MD md = new MD();
        // Both frames carry a bright block, so the hash has black and white cells;
        // only the block moves, and it moves inside the excluded area.
        md.chkImg(withBlock(400, 300, 180, 120, 255), W, H, 0);

        int delta = md.chkImg(withBlock(420, 320, 180, 120, 255), W, H, 0);
        assertEquals("the whole change happened inside the mask", 0, delta);
        assertTrue("the mask is what removed the change, all=" + md.GetDeltaAll(),
                md.GetDeltaAll() > 0);
    }

    @Test
    public void motionOutsideTheMaskStillTriggers() {
        GridMask.add(6, 6, 9, 9);

        MD md = new MD();
        md.chkImg(withBlock(400, 300, 180, 120, 255), W, H, 0);

        int delta = md.chkImg(withBlock(40, 40, 160, 120, 255), W, H, 0);
        assertTrue("changes outside the mask must count, delta=" + delta, delta > 0);
    }

    @Test
    public void rotatedFramesMapToTheDisplayedGrid() {
        GridMask.add(0, 0, 0, 0); // top left cell of the picture

        assertTrue(GridMask.isExcludedPoint(2, 2, 40, 0));

        // The raw bottom left corner becomes the top left cell after a 90 degree
        // rotation, so the same mask covers a different raw point.
        assertTrue(!GridMask.isExcludedPoint(2, 38, 40, 0));
        assertTrue(GridMask.isExcludedPoint(2, 38, 40, 90));
    }

}
