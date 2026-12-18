package com.prasannar.lcdhome;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/** Turns Android's list of screen and app events into daily numbers. Plain Java, so it can be tested. */
final class Days {
    static final int RESUMED = 1, PAUSED = 2, SCREEN_ON = 15, SCREEN_OFF = 16, UNLOCKED = 18;

    static final class Ev {
        final int type;
        final long at;
        final String pkg;

        Ev(int type, long at, String pkg) {
            this.type = type;
            this.at = at;
            this.pkg = pkg;
        }
    }

    final int n;
    private final long[] edge;
    /** Milliseconds of screen time, unlock count and longest time off, for each day. */
    final long[] screen, rest;
    final int[] unlocks;
    final boolean[] known;
    /** Last day only, by hour. */
    final long[] hourScreen = new long[24];
    final int[] hourUnlocks = new int[24];
    final HashMap<String, Long> apps = new HashMap<String, Long>();

    /** edges has one more entry than there are days. The last one is now, or the end of the last day. */
    Days(long[] edges, List<Ev> events) {
        edge = edges;
        n = edges.length - 1;
        screen = new long[n];
        rest = new long[n];
        unlocks = new int[n];
        known = new boolean[n];
        long start = edges[0], end = edges[n];
        long on = -1, off = -1, front = -1;
        String app = null;
        for (int i = 0; i < events.size(); i++) {
            Ev e = events.get(i);
            if (e.at < start || e.at > end) continue;
            int d = day(e.at);
            known[d] = true;
            if (e.type == UNLOCKED) {
                unlocks[d]++;
                if (d == n - 1) hourUnlocks[hour(e.at)]++;
            } else if (e.type == SCREEN_ON) {
                if (off >= 0) rest(off, e.at);
                else if (on < 0) rest(Math.max(start, edge[d]), e.at);
                off = -1;
                if (on < 0) on = e.at;
            } else if (e.type == SCREEN_OFF) {
                // The very first event can be an off: the screen was on when the list began.
                if (on < 0 && off < 0 && e.at - edge[d] < 3 * 3600000L) on = edge[d];
                if (on >= 0) lit(on, e.at);
                on = -1;
                if (off < 0) off = e.at;
                if (app != null) used(app, front, e.at);
                app = null;
            } else if (e.type == RESUMED) {
                if (app != null) used(app, front, e.at);
                app = e.pkg;
                front = e.at;
            } else if (e.type == PAUSED && app != null && app.equals(e.pkg)) {
                used(app, front, e.at);
                app = null;
            }
        }
        if (on >= 0) lit(on, end);
        if (off >= 0) rest(off, end);
        if (app != null) used(app, front, end);
    }

    private int day(long t) {
        int d = 0;
        while (d < n - 1 && t >= edge[d + 1]) d++;
        return d;
    }

    private int hour(long t) {
        return (int) Math.max(0, Math.min(23, (t - edge[n - 1]) / 3600000L));
    }

    private void lit(long a, long b) {
        for (int d = 0; d < n; d++) screen[d] += Math.max(0, Math.min(b, edge[d + 1]) - Math.max(a, edge[d]));
        for (int h = 0; h < 24; h++) {
            long x = edge[n - 1] + h * 3600000L;
            hourScreen[h] += Math.max(0, Math.min(b, x + 3600000L) - Math.max(a, x));
        }
    }

    private void rest(long a, long b) {
        for (int d = 0; d < n; d++) rest[d] = Math.max(rest[d], Math.min(b, edge[d + 1]) - Math.max(a, edge[d]));
    }

    private void used(String p, long a, long b) {
        if (b <= a) return;
        Long v = apps.get(p);
        apps.put(p, (v == null ? 0 : v) + b - a);
    }

    /** Adds newer events to a list. The two may overlap by a few seconds, so the same event is not added twice. */
    static void merge(List<Ev> all, List<Ev> more) {
        if (more.isEmpty()) return;
        long first = Long.MAX_VALUE;
        for (Ev m : more) first = Math.min(first, m.at);
        int end = all.size(), from = end;
        while (from > 0 && all.get(from - 1).at >= first) from--;
        for (Ev m : more) {
            boolean had = false;
            for (int i = from; i < end && !had; i++) {
                Ev a = all.get(i);
                had = a.type == m.type && a.at == m.at && (a.pkg == null ? m.pkg == null : a.pkg.equals(m.pkg));
            }
            if (!had) all.add(m);
        }
        java.util.Collections.sort(all.subList(from, all.size()), new java.util.Comparator<Ev>() {
            @Override
            public int compare(Ev a, Ev b) {
                return a.at < b.at ? -1 : a.at > b.at ? 1 : 0;
            }
        });
    }

    static List<Ev> list() {
        return new ArrayList<Ev>();
    }
}
