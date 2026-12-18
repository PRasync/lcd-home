package com.prasannar.lcdhome;

/** Turns any app icon into LCD dots. Plain Java, so it can be tried out on a computer. */
final class Dots {
    /** Dots along one side. */
    static final int N = 16;

    private Dots() {}

    /**
     * The icon as a square of ARGB pixels. With shape set, only its outline counts, which suits the single-colour layer
     * that Android keeps for themed icons. Returns null when nothing readable is left.
     */
    static Sys.Face from(int[] px, int size, boolean shape) {
        int solid = 0;
        for (int p : px) if (p >>> 24 > 127) solid++;
        if (solid < px.length / 50) return null;
        boolean[] ink = new boolean[px.length];
        if (shape) {
            for (int i = 0; i < px.length; i++) ink[i] = px[i] >>> 24 > 127;
            return shrink(ink, size);
        }
        int cut = split(px);
        // The side that touches the edge of the icon is its background.
        int edgeLight = 0, edge = 0, light = 0;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int p = px[y * size + x];
                if (p >>> 24 <= 127) continue;
                boolean l = luma(p) > cut;
                if (l) light++;
                if (rim(px, size, x, y)) {
                    edge++;
                    if (l) edgeLight++;
                }
            }
        }
        boolean flat = light < solid / 40 || light > solid - solid / 40;
        boolean ground = edgeLight * 2 > edge;
        for (int i = 0; i < px.length; i++) ink[i] = px[i] >>> 24 > 127 && (flat || luma(px[i]) > cut != ground);
        return shrink(ink, size);
    }

    private static int luma(int p) {
        return ((p >> 16 & 255) * 77 + (p >> 8 & 255) * 150 + (p & 255) * 29) >> 8;
    }

    /** True near the outside of the picture, or next to a clear pixel. */
    private static boolean rim(int[] px, int size, int x, int y) {
        int d = Math.max(1, size / 24);
        return x < d || y < d || x >= size - d || y >= size - d || px[y * size + x - d] >>> 24 <= 127 || px[y * size + x + d] >>> 24 <= 127
                || px[(y - d) * size + x] >>> 24 <= 127 || px[(y + d) * size + x] >>> 24 <= 127;
    }

    /** The brightness that best separates the icon into two groups (Otsu's method). */
    private static int split(int[] px) {
        int[] h = new int[256];
        long n = 0, sum = 0;
        for (int p : px) {
            if (p >>> 24 <= 127) continue;
            h[luma(p)]++;
            n++;
            sum += luma(p);
        }
        long below = 0, part = 0;
        double best = -1;
        int from = 127, to = 127;
        for (int i = 0; i < 256; i++) {
            below += h[i];
            part += (long) i * h[i];
            if (below == 0 || below == n) continue;
            double a = (double) part / below, b = (double) (sum - part) / (n - below), v = (double) below * (n - below) * (a - b) * (a - b);
            if (v > best * 1.000001) {
                best = v;
                from = to = i;
            } else if (v >= best * 0.999999) to = i;
        }
        return (from + to) / 2;
    }

    /** Cuts the empty border off and keeps the shape of what is left. */
    private static Sys.Face shrink(boolean[] ink, int size) {
        int x0 = size, y0 = size, x1 = -1, y1 = -1;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (!ink[y * size + x]) continue;
                x0 = Math.min(x0, x);
                x1 = Math.max(x1, x);
                y0 = Math.min(y0, y);
                y1 = Math.max(y1, y);
            }
        }
        if (x1 < 0) return null;
        // A long word mark turns into noise at this size. Two letters read better.
        float wide = (float) (x1 - x0 + 1) / (y1 - y0 + 1);
        if (wide > 2.6f || wide < 1 / 2.6f) return null;
        float cell = Math.max(x1 - x0 + 1, y1 - y0 + 1) / (float) N;
        float ox = (x0 + x1 + 1) / 2f - cell * N / 2, oy = (y0 + y1 + 1) / 2f - cell * N / 2;
        Sys.Face f = new Sys.Face();
        f.w = f.h = N;
        f.ink = new boolean[N * N];
        int on = 0;
        for (int j = 0; j < N; j++) {
            for (int i = 0; i < N; i++) {
                int hit = 0, all = 0;
                for (int y = Math.round(oy + j * cell); y < Math.max(Math.round(oy + j * cell) + 1, Math.round(oy + (j + 1) * cell)); y++) {
                    for (int x = Math.round(ox + i * cell); x < Math.max(Math.round(ox + i * cell) + 1, Math.round(ox + (i + 1) * cell)); x++) {
                        all++;
                        if (x >= 0 && y >= 0 && x < size && y < size && ink[y * size + x]) hit++;
                    }
                }
                if (hit * 100 >= all * 42) {
                    f.ink[j * N + i] = true;
                    on++;
                }
            }
        }
        return on < 10 || on > N * N * 95 / 100 ? null : f;
    }
}
