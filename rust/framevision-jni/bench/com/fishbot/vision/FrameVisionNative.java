package com.fishbot.vision;

/** Stub host untuk benchmark: cermin dari `FrameVisionNative.kt` di app. */
public final class FrameVisionNative {
    static {
        System.loadLibrary("framevisionjni");
    }

    private FrameVisionNative() {}

    public static native double[] analyze(
            int[] argb,
            int width,
            int height,
            double[] buttonRoi,
            int lastNonOrange,
            int previousState,
            double[] cal);
}
