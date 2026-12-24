package com.fishbot.vision;

import java.util.Arrays;

/**
 * Benchmark host untuk jalur JNI tangan sendiri: berapa ns per panggilan
 * `analyze`, tanpa JSON, untuk frame IDLE dan MINIGAME (yang menjalankan
 * `readBar`) di ukuran fixture dan ukuran layar asli 720x1600.
 */
public final class Bench {

    private static final int MINIGAME = 4;

    /** Layout sama dengan FrameVisionPure.analyze (Calibration.Default, 63 nilai). */
    private static double[] defaultCal() {
        return new double[] {
            18, 115, 215, 137, 150, 159, 49, 123, 58, 240, 145, 112,
            60, 90,
            0.28625, 0.15972, 0.71375, 0.75694, 10, 254, 247, 229, 30,
            0.6, 0.31667, 0.6331, 0.81805, 0.25, 2, 15, 8, 10, 0.06, 0.4,
            0.315, 0.085, 0.425, 0.145, 0.575, 0.085, 0.685, 0.145,
            11, 108, 208, 45, 5,
            10, 102, 201, 82,
            107, 160, 210, 75,
            220, 195, 141, 55,
            85, 43, 52, 35,
        };
    }

    private static void fill(int[] px, int w, double l, double t, double r, double b, int color) {
        int x0 = (int) (l * (w - 1));
        int x1 = (int) (r * (w - 1));
        int h = px.length / w;
        int y0 = (int) (t * (h - 1));
        int y1 = (int) (b * (h - 1));
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                px[y * w + x] = color;
            }
        }
    }

    /** Tombol aksi menutupi semua state point, seperti di game asli. */
    private static int[] idleFrame(int w, int h) {
        int[] px = new int[w * h];
        Arrays.fill(px, 0xFF1E281E);
        fill(px, w, 0.85, 0.74, 0.99, 0.96, 0xFF1273D7);
        return px;
    }

    /** Tombol hijau + box terang dan ikan gelap di track minigame. */
    private static int[] minigameFrame(int w, int h) {
        int[] px = idleFrame(w, h);
        fill(px, w, 0.85, 0.74, 0.99, 0.96, 0xFF317B3A);
        fill(px, w, 0.6, 0.32, 0.63, 0.82, 0xFF284632);
        int barTop = (int) (0.31667 * (h - 1));
        int barBottom = (int) (0.81805 * (h - 1));
        int rows = barBottom - barTop + 1;
        fill(px, w, 0.6, (barTop + rows * 55 / 100.0) / (h - 1),
                (barBottom - rows * 10 / 100.0) / (h - 1), 0.63, 0xFF468C50);
        fill(px, w, 0.6, (barTop + rows * 65 / 100.0) / (h - 1),
                (barTop + rows * 80 / 100.0) / (h - 1), 0.63, 0xFF14231A);
        return px;
    }

    private static void time(
            String label, int[] px, int w, int h, int previousState, double[] cal, int iterations) {
        double[] last = null;
        long start = System.nanoTime();
        for (int i = 0; i < iterations; i++) {
            last = FrameVisionNative.analyze(px, w, h, new double[0], 2, previousState, cal);
        }
        long elapsed = System.nanoTime() - start;
        System.out.printf(
                "  %-9s %4dx%-4d prev=%-2d %9.0f ns/call  hasil=%s%n",
                label, w, h, previousState, (double) elapsed / iterations, Arrays.toString(last));
    }

    public static void main(String[] args) {
        double[] cal = defaultCal();
        System.out.println("JNI langsung (tanpa JSON):");
        for (int[] size : new int[][] {{400, 180}, {720, 1600}}) {
            int w = size[0];
            int h = size[1];
            int[] idle = idleFrame(w, h);
            int[] minigame = minigameFrame(w, h);
            for (int i = 0; i < 300; i++) {
                FrameVisionNative.analyze(idle, w, h, new double[0], 2, -1, cal);
                FrameVisionNative.analyze(minigame, w, h, new double[0], 2, -1, cal);
            }
            time("IDLE", idle, w, h, -1, cal, 2000);
            time("MINIGAME", minigame, w, h, -1, cal, 2000);
            // Frame keluar dari minigame: readBar tetap jalan karena state
            // terkonfirmasi sebelumnya masih MINIGAME.
            time("IDLE-prev", idle, w, h, MINIGAME, cal, 2000);
        }
        int[] barFrame = minigameFrame(400, 180);
        for (int i = 0; i < 300; i++) {
            BarDetectNative.readBarNative(
                    barFrame, 400, 180, 0.6, 0.31667, 0.6331, 0.81805,
                    0.25, 2, 15, 8, 10, 0.06, 0.4);
        }
        long barStart = System.nanoTime();
        double[] barOut = null;
        for (int i = 0; i < 2000; i++) {
            barOut = BarDetectNative.readBarNative(
                    barFrame, 400, 180, 0.6, 0.31667, 0.6331, 0.81805,
                    0.25, 2, 15, 8, 10, 0.06, 0.4);
        }
        long barElapsed = System.nanoTime() - barStart;
        System.out.printf(
                "  %-9s %4dx%-4d %9.0f ns/call  hasil=%s%n",
                "readBar", 400, 180, (double) barElapsed / 2000, Arrays.toString(barOut));
        System.out.println("Pembanding: Kotlin asli 229126 ns/call (400x180), JSON 1638764 ns/call.");
    }
}
