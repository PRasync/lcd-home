package com.prasannar.lcdhome;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Screen time, unlocks and breaks. Android forgets these after a week or so,
 * so each day's totals are kept on the phone to fill the month view. Call from a background thread.
 */
final class History {
    private static final long DAY = 86400000L;

    private History() {}

    private static SharedPreferences store(Context c) {
        return c.getSharedPreferences("days", Context.MODE_PRIVATE);
    }

    private static Calendar midnight(int daysAgo) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        c.add(Calendar.DAY_OF_YEAR, -daysAgo);
        return c;
    }

    private static String name(int daysAgo) {
        Calendar c = midnight(daysAgo);
        return String.format(Locale.ROOT, "%04d%02d%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    static String today() {
        return name(0);
    }

    static void addNotes(Context c, String day, int n) {
        SharedPreferences p = store(c);
        p.edit().putInt("n." + day, p.getInt("n." + day, 0) + n).apply();
    }

    private static List<Days.Ev> cache;
    private static long cacheDay, cacheTo;

    /** Today up to now. Asks Android only for what is new since the last time, not for the whole day again. */
    static synchronized Days todaySoFar(Context c) {
        long from = midnight(0).getTimeInMillis(), now = System.currentTimeMillis();
        if (cache == null || cacheDay != from || now < cacheTo) cache = events(c, from, now);
        else if (now - cacheTo > 3000) Days.merge(cache, events(c, Math.max(from, cacheTo - 10000), now));
        else now = cacheTo;
        cacheDay = from;
        cacheTo = now;
        return new Days(new long[]{from, now}, cache);
    }

    static int notesToday(Context c) {
        return store(c).getInt("n." + name(0), 0);
    }

    /** The last days up to now. */
    static Days read(Context c, int days) {
        long now = System.currentTimeMillis();
        long[] edge = new long[days + 1];
        for (int i = 0; i < days; i++) edge[i] = midnight(days - 1 - i).getTimeInMillis();
        edge[days] = now;
        return new Days(edge, events(c, edge[0], now));
    }

    private static List<Days.Ev> events(Context c, long from, long now) {
        UsageStatsManager m = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
        UsageEvents q = m.queryEvents(from, now);
        List<Days.Ev> l = Days.list();
        UsageEvents.Event e = new UsageEvents.Event();
        while (q != null && q.hasNextEvent()) {
            q.getNextEvent(e);
            int t = e.getEventType();
            if (t == Days.RESUMED || t == Days.PAUSED || t == Days.SCREEN_ON || t == Days.SCREEN_OFF || t == Days.UNLOCKED)
                l.add(new Days.Ev(t, e.getTimeStamp(), e.getPackageName()));
        }
        return l;
    }

    private static int minutes(long ms) {
        return (int) (ms / 60000);
    }

    /** Totals for one day: screen, unlocks, break. Null when unknown. */
    private static int[] day(SharedPreferences p, String name) {
        String v = p.getString("d." + name, null);
        if (v == null) return null;
        String[] s = v.split(",");
        try {
            return new int[]{Integer.parseInt(s[0]), Integer.parseInt(s[1]), Integer.parseInt(s[2])};
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static void remember(Context c, Days d) {
        SharedPreferences p = store(c);
        SharedPreferences.Editor e = p.edit();
        int first = 0;
        while (first < d.n && !d.known[first]) first++;
        for (int i = first; i < d.n; i++) {
            if (!d.known[i]) continue;
            String k = name(d.n - 1 - i);
            int[] was = day(p, k);
            int[] v = {minutes(d.screen[i]), d.unlocks[i], minutes(d.rest[i])};
            // The oldest day may already be half forgotten.
            if (i == first && d.n > 1 && was == null) continue;
            if (was != null && i < d.n - 1 && was[0] > v[0]) continue;
            e.putString("d." + k, v[0] + "," + v[1] + "," + v[2]);
        }
        String old = name(100);
        for (String k : p.getAll().keySet()) if (k.length() == 10 && k.substring(2).compareTo(old) < 0) e.remove(k);
        e.commit();
    }

    static Sys.Stats stats(Context c, int range, boolean notes) {
        Sys.Stats s = new Sys.Stats();
        if (range == 0) {
            Days d = todaySoFar(c);
            int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
            s.marks = new String[24];
            s.screen = new int[24];
            s.unlocks = new int[24];
            for (int i = 0; i < 24; i++) {
                s.marks[i] = i % 6 == 0 ? String.valueOf(i) : "";
                s.screen[i] = i > hour ? -1 : minutes(d.hourScreen[i] + 30000);
                s.unlocks[i] = i > hour ? -1 : d.hourUnlocks[i];
            }
            s.apps = use(c, d.apps);
            s.appDays = 1;
            return s;
        }
        remember(c, read(c, 10));
        SharedPreferences p = store(c);
        int n = range == 1 ? 7 : 30;
        s.marks = new String[n];
        s.screen = new int[n];
        s.unlocks = new int[n];
        s.rest = new int[n];
        s.notes = notes ? new int[n] : null;
        int known = 0;
        for (int i = 0; i < n; i++) {
            int ago = n - 1 - i;
            Calendar k = midnight(ago);
            int date = k.get(Calendar.DAY_OF_MONTH);
            s.marks[i] = range == 1 ? Nav.DAYS[k.get(Calendar.DAY_OF_WEEK) - 1].substring(0, 1) : ago % 7 == 0 ? String.valueOf(date) : "";
            int[] v = day(p, name(ago));
            if (v != null) known++;
            s.screen[i] = v == null ? -1 : v[0];
            s.unlocks[i] = v == null ? -1 : v[1];
            s.rest[i] = v == null ? -1 : v[2];
            if (notes) s.notes[i] = p.getInt("n." + name(ago), -1);
        }
        int before = 0, a = 0, b = 0;
        for (int ago = n; ago < 2 * n; ago++) {
            int[] v = day(p, name(ago));
            if (v == null) continue;
            before++;
            a += v[0];
            b += v[1];
        }
        // Compare only when enough of both stretches is known.
        if (before * 2 > n && known * 2 > n) {
            s.screenBefore = a / before;
            s.unlocksBefore = b / before;
        }
        if (range == 1) {
            s.apps = use(c, read(c, 7).apps);
            s.appDays = Math.max(1, known);
        } else {
            long now = System.currentTimeMillis(), from = midnight(29).getTimeInMillis(), oldest = now;
            HashMap<String, Long> m = new HashMap<String, Long>();
            List<UsageStats> l = ((UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE))
                    .queryUsageStats(UsageStatsManager.INTERVAL_WEEKLY, from, now);
            if (l != null) {
                for (UsageStats u : l) {
                    if (u.getTotalTimeInForeground() <= 0) continue;
                    oldest = Math.min(oldest, u.getFirstTimeStamp());
                    Long was = m.get(u.getPackageName());
                    m.put(u.getPackageName(), (was == null ? 0 : was) + u.getTotalTimeInForeground());
                }
            }
            s.apps = use(c, m);
            s.appDays = (int) Math.max(1, Math.round((now - oldest) / (double) DAY));
        }
        return s;
    }

    private static List<Sys.Use> use(Context c, HashMap<String, Long> m) {
        ArrayList<Sys.Use> out = new ArrayList<Sys.Use>();
        PackageManager pm = c.getPackageManager();
        for (Map.Entry<String, Long> e : m.entrySet()) {
            if (minutes(e.getValue()) < 1 || "com.android.systemui".equals(e.getKey())) continue;
            Sys.Use u = new Sys.Use();
            u.pkg = e.getKey();
            u.minutes = minutes(e.getValue());
            try {
                u.label = pm.getApplicationLabel(pm.getApplicationInfo(u.pkg, 0)).toString();
            } catch (PackageManager.NameNotFoundException x) {
                u.label = "Removed app";
            }
            out.add(u);
        }
        Collections.sort(out, new Comparator<Sys.Use>() {
            @Override
            public int compare(Sys.Use a, Sys.Use b) {
                return b.minutes - a.minutes;
            }
        });
        return out;
    }
}
