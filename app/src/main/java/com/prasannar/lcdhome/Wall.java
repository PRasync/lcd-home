package com.prasannar.lcdhome;

/** A moon over hills, dithered to two colours. */
final class Wall {
    static final int W = 90, H = 193;
    /** The row the middle of the moon is on. */
    static final int MOON = 96;
    private static final int[][] B = {
            {0, 32, 8, 40, 2, 34, 10, 42}, {48, 16, 56, 24, 50, 18, 58, 26}, {12, 44, 4, 36, 14, 46, 6, 38},
            {60, 28, 52, 20, 62, 30, 54, 22}, {3, 35, 11, 43, 1, 33, 9, 41}, {51, 19, 59, 27, 49, 17, 57, 25},
            {15, 47, 7, 39, 13, 45, 5, 37}, {63, 31, 55, 23, 61, 29, 53, 21}};

    private Wall() {}

    static boolean inked(int x, int y) {
        double s = 0.02 + 0.30 * Math.pow(Math.max(0, (y - 60) / 80.0), 2);
        double d = Math.hypot(x - 60, y - MOON);
        if (d < 17) s = 0.96 - 0.5 * Math.max(0, ((x - 60) * 0.6 + (y - MOON) * 0.8) / 17);
        else s += 0.22 * Math.exp(-(d - 17) / 9);
        double[] base = {134, 148, 164};
        double[] tone = {0.42, 0.24, 0.05};
        for (int i = 0; i < 3; i++) {
            double top = base[i] - 9 * Math.sin(x / (15.0 - i * 2) + i * 2.1) - 4 * Math.sin(x / 5.3 + i * 4.0);
            if (y >= top) s = Math.max(0, tone[i] * (1 - (y - top) / 46) + (y - top < 1.2 ? 0.35 : 0));
        }
        return s * 64 > B[y & 7][x & 7] + 0.5;
    }
}
