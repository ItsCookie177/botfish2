package com.fishbot.vision;

import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * Benchmark host untuk `BigBiteNative.scan`: berapa ns per frame untuk frame
 * tanpa blob (jalur cepat, `count == 0`) dan frame dengan blob di tengah
 * (jalur penuh: morfologi + BFS + sort hue) di ukuran fixture dan layar asli
 * 720x1600.
 */
public final class BigBiteBench {

    /** Frame RGBA_8888 di direct buffer, latar gelap + blob oranye opsional. */
    private static ByteBuffer frame(int w, int h, int pad) {
        int rowStride = w * 4 + pad;
        byte[] bytes = new byte[rowStride * h];
        // Blob kotak di tengah, ukuran 16% tinggi: lolos filter lebar
        // (0.11..0.21 x tinggi) dan aspek 0.85..1.18 di semua ukuran frame.
        int blobSize = (int) (h * 0.16);
        int bx0 = w / 2 - blobSize / 2;
        int by0 = h / 2 - blobSize / 2;
        for (int y = 0; y < h; y++) {
            int base = y * rowStride;
            for (int x = 0; x < w; x++) {
                int p = base + x * 4;
                boolean blob = x >= bx0 && x < bx0 + blobSize
                        && y >= by0 && y < by0 + blobSize;
                if (blob) {
                    bytes[p] = (byte) 255;
                    bytes[p + 1] = (byte) 130;
                    bytes[p + 2] = (byte) 70;
                } else {
                    bytes[p] = 30;
                    bytes[p + 1] = 40;
                    bytes[p + 2] = 30;
                }
                bytes[p + 3] = (byte) 255;
            }
        }
        ByteBuffer buffer = ByteBuffer.allocateDirect(bytes.length);
        buffer.put(bytes);
        buffer.rewind();
        return buffer;
    }

    private static void time(String label, ByteBuffer buffer, int w, int h, int iterations) {
        int rowStride = buffer.capacity() / h;
        double[] last = null;
        long start = System.nanoTime();
        for (int i = 0; i < iterations; i++) {
            last = BigBiteNative.scan(buffer, 4, rowStride, w, h);
        }
        long elapsed = System.nanoTime() - start;
        System.out.printf(
                "  %-8s %4dx%-4d %9.0f ns/call  hasil=%s%n",
                label, w, h, (double) elapsed / iterations, Arrays.toString(last));
    }

    public static void main(String[] args) {
        System.out.println("Big bite JNI langsung (tanpa salin buffer):");
        for (int[] size : new int[][] {{400, 180}, {720, 1600}}) {
            int w = size[0];
            int h = size[1];
            ByteBuffer padded = frame(w, h, 64);
            for (int i = 0; i < 200; i++) {
                BigBiteNative.scan(padded, 4, padded.capacity() / h, w, h);
            }
            time("blob", padded, w, h, 1000);
        }
    }
}
