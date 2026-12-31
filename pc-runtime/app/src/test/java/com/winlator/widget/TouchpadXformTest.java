package com.winlator.widget;

import com.winlator.math.XForm;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class TouchpadXformTest {
    @Test
    public void fullscreenScale_maps20by9ScreenAccuratelyTo720pGame() {
        float[] scale = TouchpadView.computeFullscreenScale(2712, 1220, 1280, 720);
        float[] xform = XForm.getInstance();
        XForm.makeScale(xform, scale[0], scale[1]);

        float[] topLeft = XForm.transformPoint(xform, 0f, 0f);
        assertEquals(0f, topLeft[0], 0.5f);
        assertEquals(0f, topLeft[1], 0.5f);

        float[] center = XForm.transformPoint(xform, 1356f, 610f);
        assertEquals(640f, center[0], 0.5f);
        assertEquals(360f, center[1], 0.5f);

        float[] bottomRight = XForm.transformPoint(xform, 2712f, 1220f);
        assertEquals(1280f, bottomRight[0], 0.5f);
        assertEquals(720f, bottomRight[1], 0.5f);
    }

    @Test
    public void fullscreenScale_handlesZeroDimensionsSafely() {
        float[] scale = TouchpadView.computeFullscreenScale(0, 0, 1280, 720);
        assertEquals(1.0f, scale[0], 0.001f);
        assertEquals(1.0f, scale[1], 0.001f);
    }
}
