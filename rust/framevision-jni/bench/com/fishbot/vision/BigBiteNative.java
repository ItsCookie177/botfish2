package com.fishbot.vision;

/**
 * Stub host untuk benchmark: cermin dari `BigBiteNative.kt` di app.
 */
public final class BigBiteNative {
    static {
        System.loadLibrary("framevisionjni");
    }

    private BigBiteNative() {}

    public static native double[] scan(
            java.nio.ByteBuffer buffer,
            int pixelStride,
            int rowStride,
            int width,
            int height);
}
