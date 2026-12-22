package com.prasannar.lcdhome;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * The LCD panel for the lock screen: the day, the weather and what comes next.
 * The lock picture, the widget and the preview in Settings all use this. Plain Java, no Android.
 */
final class Panel extends Pen {
    interface Choices {
        String pref(String key, String fallback);
    }

    static final int UPPER = 0, MIDDLE = 1, LOWER = 2;
    static final int PLAIN = 0, MOON = 1, PHOTO = 2;
    /** Where the phone's clock ends and where its fingerprint mark starts. */
    private static final float CLOCK_END = 236, FINGER = 600, WIDE = 316;

    final int place, back;
    final boolean lit, weather, plans, names;
    private final int tint, contrast;
    private final boolean lines;
    private final long now;
    private final List<Sys.Event> today = new ArrayList<Sys.Event>(), tomorrow = new ArrayList<Sys.Event>();
    private final boolean calendar;
    private final ArrayList<Sys.Day> days = new ArrayList<Sys.Day>();
    private int rows, strip;

    /** Events are for today and tomorrow, or null when the calendar is not allowed. */
    Panel(Choices c, long now, List<Sys.Event> events, List<Sys.Day> forecast) {
        this.now = now;
        place = num(c, "lock.place", LOWER);
        back = num(c, "lock.back", PLAIN);
        lit = num(c, "lock.lit", 1) == 1;
        weather = num(c, "lock.wx", 1) == 1;
        plans = num(c, "lock.cal", 1) == 1;
        names = num(c, "lock.names", 0) == 1;
        tint = num(c, "tint", 0);
        contrast = num(c, "contrast", 4);
        lines = num(c, "lines", 1) == 1;
        black = num(c, "black", 0) == 1;
        calendar = events != null;
        Calendar n = Nav.cal(now);
        n.add(Calendar.DAY_OF_YEAR, 1);
        if (events != null) for (Sys.Event e : events) {
            if (!e.allDay && e.end > 0 && e.end <= now) continue;
            if (e.begin <= now || Nav.sameDay(e.begin, now)) today.add(e);
            else if (Nav.sameDay(e.begin, n.getTimeInMillis())) tomorrow.add(e);
        }
        // A forecast read yesterday still starts with yesterday.
        for (Sys.Day d : forecast) if (d.date >= now || Nav.sameDay(d.date, now)) days.add(d);
    }

    private static int num(Choices c, String key, int fallback) {
        try {
            return Integer.parseInt(c.pref(key, String.valueOf(fallback)));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    // ------------------------------------------------------------ words

    private String date() {
        Calendar c = Nav.cal(now);
        return Nav.weekday(now) + " " + c.get(Calendar.DAY_OF_MONTH) + " " + Nav.MONTHS[c.get(Calendar.MONTH)];
    }

    private static String when(Sys.Event e, boolean isToday) {
        if (isToday) return e.allDay ? "All day" : Nav.hm(e.begin);
        return Nav.weekday(e.begin) + (e.allDay ? "" : " " + Nav.hm(e.begin));
    }

    /** Pairs of time and text. With names off there is one line that only counts. */
    private List<String[]> list() {
        ArrayList<String[]> out = new ArrayList<String[]>();
        if (!plans || !calendar) return out;
        if (names) {
            for (Sys.Event e : today) out.add(new String[]{when(e, true), e.title});
            if (out.isEmpty()) out.add(new String[]{"Today", tomorrow.isEmpty() ? "Nothing planned" : "Nothing else"});
            for (Sys.Event e : tomorrow) out.add(new String[]{when(e, false), e.title});
            return out;
        }
        String next = null;
        for (Sys.Event e : today) if (next == null && !e.allDay) next = e.begin <= now ? "now" : "next " + Nav.hm(e.begin);
        if (!today.isEmpty()) out.add(new String[]{next, today.size() + (today.size() == 1 ? " event today" : " events today")});
        else out.add(new String[]{tomorrow.isEmpty() ? null : when(tomorrow.get(0), false), tomorrow.isEmpty() ? "Nothing planned" : "Nothing else today"});
        return out;
    }

    /** Everything the panel says. Also read aloud by the screen reader. */
    String words() {
        StringBuilder b = new StringBuilder(date());
        if (weather && !days.isEmpty()) b.append(". ").append(Ui.skyWord(days.get(0).code)).append(", ").append(days.get(0).hi).append(" degrees");
        for (String[] l : list()) b.append(". ").append(l[0] == null ? "" : l[0] + " ").append(l[1]);
        return b.toString();
    }

    /** Changes only when the picture would look different. */
    String sign() {
        StringBuilder b = new StringBuilder(words());
        for (Sys.Day d : days) b.append('|').append(d.code).append(',').append(d.hi).append(',').append(d.lo);
        return b.append('|').append(place).append(back).append(lit).append(weather).append(tint).append(contrast).append(lines).append(black).toString();
    }

    /** When the panel should be drawn again: an event ends, a new day starts, or three hours pass. */
    long next() {
        long t = now + 3 * 3600000L;
        Calendar c = Nav.cal(now);
        c.add(Calendar.DAY_OF_YEAR, 1);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 1);
        c.set(Calendar.SECOND, 0);
        t = Math.min(t, c.getTimeInMillis());
        for (Sys.Event e : today) if (!e.allDay && e.end > now) t = Math.min(t, e.end + 60000);
        return Math.max(t, now + 10 * 60000L);
    }

    // ------------------------------------------------------------ drawing

    private float tall() {
        return 46 + (rows > 0 ? 10 + rows * 24 : 0) + (strip > 0 ? 50 : 0);
    }

    /** Works out what fits, and returns the height it takes. */
    float fitInto(float w, float max) {
        rows = Math.min(names ? 3 : 1, list().size());
        strip = weather ? Math.min((int) ((w - 16) / 66), Math.min(4, days.size() - 1)) : 0;
        while (tall() > max && rows > 1) rows--;
        if (tall() > max) strip = 0;
        if (tall() > max) rows = 0;
        return tall();
    }

    /** Draws the panel. Call fitInto first. */
    void draw(Ink ink, float x, float y, float w) {
        g = ink;
        colours(tint, lit, contrast);
        float h = tall();
        full(x + 1.5f, y + 1.5f, w - 3, h - 3, G);
        box(x + 4, y + 4, w - 8, h - 8, F);
        float in = x + 14, right = x + w - 14, at = y + 12;

        String d = date();
        float dw = g.width(d, Ink.BOLD, BODY) + 18;
        full(in + 1.5f, at + 1.5f, dw, 21, F);
        tx(d, in + 10.5f, at + 1.5f, 21, Ink.BOLD, BODY, G);
        if (weather && !days.isEmpty() && Nav.sameDay(days.get(0).date, now)) {
            Sys.Day t = days.get(0);
            float r = right;
            if (w > 230) {
                txR(t.lo + "°", r, at, 24, Ink.MONO, SMALL, D);
                r -= 30;
            }
            txR(t.hi + "°", r, at, 24, Ink.BOLD, 15, F);
            if (r - 64 > in + dw) icon(Ui.sky(t.code), r - 48, at + 12, 15, F);
        }
        at = y + 46;

        List<String[]> l = list();
        if (rows > 0) {
            dots(in, at - 2, right - in);
            at += 3;
            for (int i = 0; i < rows; i++) {
                String[] e = l.get(i);
                if (names) {
                    float col = tomorrow.isEmpty() ? 56 : 68;
                    tx(e[0], in, at, 24, Ink.MONO, TINY, D);
                    boolean more = i == rows - 1 && l.size() > rows;
                    String m = "+" + (l.size() - rows);
                    float mw = more ? g.width(m, Ink.MONO, TINY) + 8 : 0;
                    tx(fit(e[1], right - in - col - mw, Ink.MONO, BODY), in + col, at, 24, Ink.MONO, BODY, F);
                    if (more) txR(m, right, at, 24, Ink.MONO, TINY, D);
                } else {
                    float mw = e[0] == null || w < 230 ? 0 : g.width(e[0], Ink.MONO, SMALL) + 8;
                    tx(fit(e[1], right - in - mw, Ink.MONO, BODY), in, at, 24, Ink.MONO, BODY, F);
                    if (mw > 0) txR(e[0], right, at, 24, Ink.MONO, SMALL, D);
                }
                at += 24;
            }
            at += 7;
        }
        if (strip > 0) {
            dots(in, at - 2, right - in);
            float u = (right - in) / strip;
            for (int i = 0; i < strip; i++) {
                Sys.Day t = days.get(i + 1);
                float mid = in + (i + 0.5f) * u;
                txC(Nav.weekday(t.date), mid, at + 4, 16, Ink.MONO, TINY, D);
                icon(Ui.sky(t.code), mid - 13, at + 29, 13, F);
                tx(t.hi + "°", mid, at + 20, 18, Ink.MONO, SMALL, F);
            }
        }
        if (lines) g.lines(lit ? 0x10000000 : 0x26000000, x, y, w, h - 1);
    }

    /** The whole lock picture. The panel takes only a part of it. Returns the panel's top and bottom. */
    float[] picture(Ink ink, float high) {
        float h = fitInto(WIDE, 220), k = high / 824;
        float y = place == UPPER ? CLOCK_END * k : place == LOWER ? FINGER * k - h : (CLOCK_END + FINGER) / 2 * k - h / 2;
        g = ink;
        colours(tint, false, 4);
        if (back == PHOTO) g.photo(0, 0, W, high);
        else {
            g.fill(mix(G, 0, 0.35f), 0, 0, W, high);
            if (back == MOON) moon(high, place == LOWER ? y - 92 : y + h + 92);
        }
        draw(ink, (W - WIDE) / 2, y, WIDE);
        return new float[]{y, y + h};
    }

    /** The moon goes where the panel is not. */
    private void moon(float high, float centre) {
        float u = W / Wall.W;
        int shift = Math.round(centre / u) - Wall.MOON, c = mix(G, F, 0.62f);
        for (int j = 0; j * u < high; j++) {
            for (int i = 0; i < Wall.W; i++) {
                int a = i;
                while (i < Wall.W && Wall.inked(i, j - shift)) i++;
                if (i > a) g.fill(c, a * u, j * u, (i - a) * u, u);
            }
        }
    }
}
