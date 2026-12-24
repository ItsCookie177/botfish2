package com.fishbot.vision;

/** Stub host untuk benchmark: cermin dari `BarDetectNative.kt` di app. */
public final class BarDetectNative {
    static {
        System.loadLibrary("framevisionjni");
    }

    private BarDetectNative() {}

    public static native double[] readBarNative(
            int[] argb,
            int width,
            int height,
            double barLeft,
            double barTop,
            double barRight,
            double barBottom,
            double columnInset,
            double boxLumaMargin,
            double boxGreenMargin,
            double fishLumaMargin,
            double fishGreenMargin,
            double minBoxSpanRatio,
            double minBoxConfidence);
}
