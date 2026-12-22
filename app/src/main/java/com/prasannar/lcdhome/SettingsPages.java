package com.prasannar.lcdhome;

import java.util.ArrayList;
import java.util.List;

/** Settings and everything below it, and the insights page. */
abstract class SettingsPages extends PhonePages {
    static final String[] TINTS = {"Olive", "Amber", "Ice", "Paper"};
    static final String[] THEMES = {"Dark", "Light", "Follow sun"};
    private static final float ROW = 38;

    SettingsPages(Sys s) {
        super(s);
    }

    private float y0;

    /** Starts a page that scrolls under its title. */
    float begin(String name) {
        float y = title(name);
        y0 = y;
        clip(0, y - 2, W, H - y + 2);
        return y - scroll;
    }

    void finish(float at) {
        maxScroll = at + scroll + foot + 10 - H;
        unclip();
    }

    /** A framed group of the given height. Returns where its first row starts. */
    float group(float y, String t, float h) {
        box(PAD + 1.5f, y + 1.5f, W - 2 * PAD - 3, h + 30, F);
        lab(t, PAD + 13, y + 9, D);
        return y + 28;
    }

    private static float after(float y) {
        return y + 16;
    }

    private float row(float y, String t, String v, int act, Object arg) {
        if (seen(y, ROW)) {
            tx(t, PAD + 13, y, ROW, Ink.MONO, BODY, F);
            icon("tri", W - PAD - 15, y + ROW / 2, 5, D);
            if (v != null) txR(fit(v, 190, Ink.MONO, SMALL), W - PAD - 25, y, ROW, Ink.MONO, SMALL, D);
            hit(PAD, y, W - 2 * PAD, ROW, act, arg);
        }
        return y + ROW;
    }

    /** A row with a small word button: filled means on. */
    float flip(float y, String t, String v, boolean fill, int act, Object arg) {
        if (seen(y, ROW)) {
            tx(t, PAD + 13, y, ROW, Ink.MONO, BODY, F);
            v = caps(v);
            float w = g.width(v, Ink.PIXEL, LABEL) + 14, x = W - PAD - 13 - w;
            g.fill(fill ? F : G, x, y + 10, w, 18);
            box(x, y + 10, w, 18, F);
            txC(v, x + w / 2, y + 10, 18, Ink.PIXEL, LABEL, fill ? G : F);
            hit(PAD, y, W - 2 * PAD, ROW, act, arg);
        }
        return y + ROW;
    }

    // ------------------------------------------------------------ settings

    void settings() {
        float y = begin("Settings"), in = PAD + 13, w = W - 2 * PAD - 26;

        float r = group(y, "Screen", 3 * ROW + 124);
        tx("Colours", in, r, 22, Ink.MONO, BODY, F);
        choice(in, r + 24, w, THEMES, Math.min(2, num("theme", 0)), THEME);
        tx("Tint", in, r + 64, 22, Ink.MONO, BODY, F);
        choice(in, r + 88, w, TINTS, Math.min(3, num("tint", 0)), TINT);
        r += 124;
        int c = num("contrast", 4);
        tx("Contrast", in, r, ROW, Ink.MONO, BODY, F);
        for (int i = 1; i <= 7; i++) {
            float x = W - PAD - 13 - (8 - i) * 23;
            g.fill(i <= c ? F : G, x + 1, r + 12, 18, 14);
            box(x + 1, r + 12, 18, 14, F);
            hit(x - 1, r, 23, ROW, CONTRAST, i);
        }
        r = row(r + ROW, "Look and feel", null, GO, FEEL);
        r = row(r, "Lock screen", num("lock.on", 0) == 1 ? "On" : "Off", GO, LOCK);
        y = after(r);

        r = group(y, "Home", 5 * ROW);
        r = row(r, "Apps", pinned().size() + " on Home", GO, APPSET);
        r = row(r, "Widgets", (on("w.cal") ? 1 : 0) + (on("w.wx") ? 1 : 0) + " in the box", GO, WIDGETS);
        r = row(r, "Grid", num("grid.cols", 4) + " across", GO, GRID);
        int lock = lockedApps().size();
        r = row(r, "App lock", lock == 0 ? "None" : lock + (lock == 1 ? " app" : " apps"), GO, LOCKED);
        r = row(r, "Insights", s.has(Sys.A_USAGE) ? span(s.screenMinutes()) + " today" : null, GO, INSIGHTS);
        y = after(r);

        r = group(y, "Phone", 4 * ROW);
        int left = toAllow();
        r = row(r, "Permissions", left == 0 ? "All done" : left + " to allow", GO, PERMS);
        r = row(r, "Phone settings", null, OPEN, Sys.P_SETTINGS);
        r = row(r, "Change home app", null, ASK, Sys.A_HOME);
        r = row(r, "Save and restore", null, SETUP_SHEET, 0);
        y = after(r);
        txC("LCD Home " + s.version(), W / 2, y, 20, Ink.MONO, TINY, D);
        finish(y + 20);
    }

    void feel() {
        float y = begin("Look and feel");
        float r = group(y, "Screen", 6 * ROW);
        String[][] t = {{"LCD lines", "lines"}, {"Status line on top", "strip"}, {"Fade between pages", "fade"}, {"Key clicks", "clicks"}};
        for (String[] f : t) r = flip(r, f[0], on(f[1]) ? "On" : "Off", on(f[1]), FLIP, f[1]);
        boolean dark = num("black", 0) == 1;
        r = flip(r, "Pure black, saves battery", dark ? "On" : "Off", dark, SET, new String[]{"black", dark ? "0" : "1"});
        boolean tap2 = num("dtlock", 0) == 1;
        r = flip(r, "Double tap home to lock", tap2 ? "On" : "Off", tap2, SET, new String[]{"dtlock", tap2 ? "0" : "1"});
        y = after(r);
        r = group(y, "Keyboard height", 40);
        choose(r + 2, "kb", 1, "Small", "Mid", "Tall");
        y = r + 40;
        for (String l : wrap("Clicks follow your ring mode. They are silent on buzz and mute. After a double tap lock, Android asks for your PIN, not your fingerprint.", W - 2 * PAD - 12, 5, SMALL)) {
            tx(l, PAD + 6, y + 14, 18, Ink.MONO, SMALL, D);
            y += 18;
        }
        finish(y + 14);
    }

    /** A choice across a group. Each cell saves its place in the row, plus the number the row starts at. */
    private void choose(float y, String key, int fallback, String... t) {
        float u = (W - 2 * PAD - 26) / t.length;
        int from = key.equals("grid.cols") ? 3 : 0, on = num(key, fallback) - from;
        choice(PAD + 13, y, W - 2 * PAD - 26, t, on, NOTHING);
        for (int i = 0; i < t.length; i++) hit(PAD + 13 + i * u, y - 6, u, 42, SET, new String[]{key, String.valueOf(i + from)});
    }

    /** How many apps across, and how large. The grid below is the real one. */
    void gridPage() {
        float y = begin("Grid");
        float r = group(y, "Apps across", 40);
        choose(r + 2, "grid.cols", 4, "3", "4", "5");
        y = after(r + 40);
        r = group(y, "Size", 40);
        choose(r + 2, "grid.size", 1, "Small", "Mid", "Large");
        y = after(r + 40);
        finish(sample(y + 4) + 10);
    }

    /** Draws the home grid as a sample and returns where it ends. */
    abstract float sample(float y);

    /** The groups that are locked from the start, and every app that is locked now. */
    void lockList() {
        float y = begin("App lock");
        float r = group(y, "Locked from the start", 4 * ROW);
        String[] t = {"Games", "Social media", "Video and music", "Shopping and food"};
        for (int i = 0; i < 4; i++) r = flip(r, t[i], on(GROUPS[i]) ? "On" : "Off", on(GROUPS[i]), FLIP, GROUPS[i]);
        y = after(r);
        List<Sys.App> a = lockedApps();
        lab(a.isEmpty() ? "No locked apps" : "Locked now", PAD + 1, y, D);
        y += 22;
        for (Sys.App p : a) {
            if (seen(y, 40)) {
                glyph(p, PAD + 12, y + 20, 17, F);
                tx(fit(label(p), 250, Ink.MONO, 14), PAD + 38, y, 40, Ink.MONO, 14, F);
                icon("x", W - PAD - 12, y + 20, 12, D);
            }
            hit(0, y, W, 40, UNLOCK, p);
            y += 40;
        }
        for (String l : wrap("A locked app asks you to type a code first. Hold any app to turn its lock on or off. Apps opened from a notification are not stopped.", W - 2 * PAD, 4, SMALL)) {
            tx(l, PAD + 2, y + 6, 18, Ink.MONO, SMALL, D);
            y += 18;
        }
        finish(y + 10);
    }

    void setupSheet() {
        openSheet("Save and restore", "Pages, icons, names and colours", new String[]{"Save my setup to a file", "Load a setup file"}, new String[]{"folder", "book"}, SETUP, 0, 1);
    }

    // ------------------------------------------------------------ permissions

    private static final int[] ORDER = {Sys.A_HOME, Sys.A_PHONE, Sys.A_NOTES, Sys.A_USAGE, Sys.A_CAL, Sys.A_WRITE, Sys.A_DND, Sys.A_WIFI};
    private static final String[][] WHY = {{"Home app", "Open when you press Home"}, {"Notifications", "Show them here, and what is playing"},
            {"Change settings", "Brightness and rotation"}, {"Calendar", "Show your events on Home"}, {"Usage access", "Count unlocks and screen time"},
            {"Do not disturb", "The Quiet and Mute tiles"}, {"Phone app", "Calls, recents and contacts"},
            {"Wi-Fi name", "Optional. Android asks for location"}};

    private int toAllow() {
        int n = 0;
        for (int i : ORDER) if (!s.has(i) && i != Sys.A_WIFI && (i != Sys.A_NOTES || s.notesBuild())) n++;
        return n;
    }

    void perms() {
        float y = begin("Permissions");
        int n = 0;
        for (int i : ORDER) if (i != Sys.A_NOTES || s.notesBuild()) n++;
        box(PAD + 1.5f, y + 1.5f, W - 2 * PAD - 3, n * 50 + 58, F);
        y += 2;
        for (int i : ORDER) {
            if (i == Sys.A_NOTES && !s.notesBuild()) continue;
            boolean paused = i == Sys.A_PHONE && s.callsPaused(), has = s.has(i) && !paused;
            tx(WHY[i][0], PAD + 13, y + 7, 20, Ink.BOLD, BODY, F);
            tx(paused ? "Paused after a crash. The old app has calls" : WHY[i][1], PAD + 13, y + 25, 18, Ink.MONO, SMALL, D);
            if (has) labR("Done", W - PAD - 20, y + 17, D);
            else {
                float w = paused ? 66 : 58;
                box(W - PAD - 13 - w, y + 11, w, 28, F);
                labC(paused ? "Resume" : "Allow", W - PAD - 13 - w / 2, y + 17, F);
            }
            boolean ask = i == Sys.A_PHONE && !s.has(i);
            hit(PAD, y, W - 2 * PAD, 50, ask ? GO : ASK, ask ? RECENT : i);
            y += 50;
            dots(PAD + 13, y, W - 2 * PAD - 26);
        }
        tx("A switch is greyed out?", PAD + 13, y + 8, 20, Ink.MONO, BODY, F);
        tx("App info, three dots, Allow restricted settings", PAD + 13, y + 27, 18, Ink.MONO, 10.8f, D);
        icon("tri", W - PAD - 15, y + 18, 5, D);
        hit(PAD, y, W - 2 * PAD, 54, OPEN, Sys.P_APPINFO);
        finish(y + 60);
    }

    // ------------------------------------------------------------ widgets

    /** What the three cells above the box can show. */
    static final String[] STAT = {"Unlocks", "Battery", "Screen time", "Longest break", "Notifications", "Next alarm", "Nothing"};
    static final String[] SLOTS = {"w.left", "w.mid", "w.right"};
    private static final String[] SLOT_NAME = {"Left", "Middle", "Right"};

    void widgets() {
        float y = begin("Widgets");
        float r = group(y, "Top row", 3 * ROW);
        for (int i = 0; i < 3; i++) r = row(r, SLOT_NAME[i], STAT[num(SLOTS[i], i)], SLOT, i);
        y = after(r);
        r = group(y, "In the box", 3 * ROW + 74);
        r = flip(r, "Calendar", on("w.cal") ? "Shown" : "Hidden", on("w.cal"), FLIP, "w.cal");
        r = flip(r, "Weather", on("w.wx") ? "Shown" : "Hidden", on("w.wx"), FLIP, "w.wx");
        r = flip(r, "Calendar on top", on("w.first") ? "Yes" : "No", on("w.first"), FLIP, "w.first");
        tx("Weather size", PAD + 13, r + 4, 24, Ink.MONO, BODY, F);
        choose(r + 32, "w.wxsize", 0, "5 rows", "Small");
        r += 74;
        y = after(r);
        r = group(y, "Calendar", ROW + 38);
        choice(PAD + 13, r + 2, W - 2 * PAD - 26, new String[]{"Today only", "Next 7 days"}, num("cal.range", 0), CAL_RANGE);
        r = flip(r + 38, "All-day events", on("cal.allday") ? "Shown" : "Hidden", on("cal.allday"), FLIP, "cal.allday");
        finish(after(r));
    }

    void slotSheet(int slot) {
        ArrayList<String> t = new ArrayList<String>();
        ArrayList<Object> a = new ArrayList<Object>();
        for (int i = 0; i < STAT.length; i++) {
            if (i == 4 && !s.notesBuild()) continue;
            t.add(STAT[i]);
            a.add(new int[]{slot, i});
        }
        openSheet(SLOT_NAME[slot], null, t.toArray(new String[0]), null, SLOT_SET, a.toArray());
    }

    // ------------------------------------------------------------ app lists

    void appSettings() {
        float y = begin("Apps");
        box(PAD + 1.5f, y + 1.5f, W - 2 * PAD - 3, 3 * ROW + 5, F);
        y = row(y + 4, "On Home", pinned().size() + " of " + MAX_PINS, GO, PINS);
        y = row(y, "Hidden", many(listed("hidden").size()), GO, HIDDEN);
        y = row(y, "Renamed", many(listed("names").size()), GO, RENAMED);
        y += 14;
        for (String l : wrap("Hold any app to add it to Home, rename it, change its icon, hide it or lock it.", W - 2 * PAD - 12, 3, SMALL)) {
            tx(l, PAD + 6, y, 18, Ink.MONO, SMALL, D);
            y += 18;
        }
        finish(y);
    }

    private static String many(int n) {
        return n == 0 ? "None" : String.valueOf(n);
    }

    void pins() {
        float y = begin("On Home");
        List<Sys.App> a = pinned();
        for (int i = 0; i < a.size(); i++) {
            Sys.App p = a.get(i);
            if (i == moveFrom) g.fill(P, 0, y, W, 40);
            if (seen(y, 40)) {
                tx(String.valueOf(i + 1), PAD + 2, y, 40, Ink.PIXEL, LABEL, D);
                glyph(p, PAD + 38, y + 20, 17, F);
                tx(fit(label(p), 210, Ink.MONO, 14), PAD + 66, y, 40, Ink.MONO, 14, F);
                icon("grip", W - PAD - 12, y + 20, 12, D);
            }
            hit(0, y, W - 60, 40, MENU, p).hold = MENU;
            hit(W - 60, y, 60, 40, MOVE, i);
            y += 40;
        }
        if (a.isEmpty()) tx("Hold an app in Apps to add it", PAD + 2, y, 40, Ink.MONO, BODY, D);
        else tx("Drag the lines to change the order.", PAD + 2, y + 8, 18, Ink.MONO, SMALL, D);
        finish(y + 34);
    }

    /** Hidden and renamed apps. Tapping one undoes it, or opens its name. */
    void appList(String title, String list, String empty, String hint) {
        float y = begin(title);
        List<Sys.App> a = listed(list);
        for (Sys.App p : a) {
            if (seen(y, 40)) {
                glyph(p, PAD + 12, y + 20, 17, F);
                tx(fit(list.equals("names") ? label(p) + ", was " + p.label : label(p), 250, Ink.MONO, 14), PAD + 38, y, 40, Ink.MONO, 14, F);
                icon(list.equals("names") ? "pen" : "x", W - PAD - 12, y + 20, 12, D);
            }
            hit(0, y, W, 40, UNLIST, new Object[]{list, p});
            y += 40;
        }
        for (String l : wrap(a.isEmpty() ? empty : hint, W - 2 * PAD, 3, SMALL)) {
            tx(l, PAD + 2, y + 8, 18, Ink.MONO, SMALL, D);
            y += 18;
        }
        finish(y + 10);
    }

    void rename() {
        float y = title("Rename");
        if (menuApp == null) return;
        glyph(menuApp, PAD + 14, y + 22, 22, F);
        tx(fit(menuApp.label, 280, Ink.MONO, BODY), PAD + 38, y, 44, Ink.MONO, BODY, D);
        search(y + 48, "New name");
        keyboard(bottom("Original name", NAME_RESET, 0, "Save", NAME_SAVE, 0) - 10, true);
    }

    void icons() {
        float y = begin("Choose an icon");
        if (menuApp == null) return;
        String now = look(menuApp);
        float u = (W - 2 * PAD) / 6;
        for (int i = 0; i <= Icons.PICK.length + 1; i++) {
            float cx = PAD + (i % 6 + 0.5f) * u, cy = y + (i / 6 + 0.5f) * u;
            String n = i == 0 ? "own" : i == 1 ? "letters" : Icons.PICK[i - 2];
            boolean on = n.equals(now);
            if (seen(cy - u / 2, u)) {
                if (on) full(cx - 22, cy - 22, 44, 44, F);
                Sys.Face f = i == 0 ? s.art(menuApp) : null;
                if (f != null) face(f, cx, cy, 25, on ? G : F);
                else if (i < 2) txC(i == 0 ? ".." : letters(label(menuApp)), cx, cy - 12, 24, Ink.PIXEL, 17, on ? G : F);
                else icon(n, cx, cy, 23, on ? G : F);
            }
            hit(cx - u / 2, cy - u / 2, u, u, ICON_SET, n);
        }
        finish(y + ((Icons.PICK.length + 1) / 6 + 1) * u);
    }

    // ------------------------------------------------------------ insights

    private static int avg(int[] v) {
        long sum = 0;
        int n = 0;
        for (int x : v) {
            if (x < 0) continue;
            sum += x;
            n++;
        }
        return n == 0 ? -1 : (int) Math.round((double) sum / n);
    }

    private static int total(int[] v) {
        int sum = 0;
        for (int x : v) sum += Math.max(0, x);
        return sum;
    }

    private float chart(float y, String name, String big, String small, int[] v, String[] marks) {
        lab(name, PAD + 1, y + 10, D);
        float w = small == null ? 0 : g.width(small, Ink.MONO, SMALL) + 6;
        if (small != null) txR(small, W - PAD, y + 5, 24, Ink.MONO, SMALL, D);
        txR(big, W - PAD - w, y, 30, Ink.BOLD, 20, F);
        y += 36;
        int max = 1;
        for (int x : v) max = Math.max(max, x);
        float u = (W - 2 * PAD) / v.length, gap = v.length > 12 ? 2 : 7;
        for (int i = 0; i < v.length; i++) {
            float h = v[i] <= 0 ? 0 : Math.max(2, 40f * v[i] / max);
            if (h > 0) g.fill(F, PAD + i * u + gap / 2, y + 40 - h, u - gap, h);
            if (marks[i].length() > 0) txC(marks[i], PAD + (i + 0.5f) * u, y + 45, 16, Ink.MONO, TINY, D);
        }
        g.fill(F, PAD, y + 40, W - 2 * PAD, 1.5f);
        return y + 66;
    }

    private float change(float y, int now, int before, boolean minutes, String what) {
        if (before < 0 || now < 0) return y;
        int d = now - before;
        String t = Math.abs(d) * 20 <= before ? "About the same as " + what
                : (minutes ? span(Math.abs(d)) : String.valueOf(Math.abs(d))) + (d > 0 ? " more" : " less") + " than " + what;
        if (!t.startsWith("About")) icon(d > 0 ? "up" : "down", PAD + 5, y + 8, 8, F);
        tx(t, PAD + (t.startsWith("About") ? 1 : 16), y, 18, Ink.MONO, SMALL, F);
        return y + 24;
    }

    private float part(float y, String name, int minutes, int max) {
        if (seen(y, 22)) {
            tx(fit(name, 104, Ink.MONO, SMALL), PAD + 1, y, 22, Ink.MONO, SMALL, F);
            bar(PAD + 112, y + 8, 168, (float) minutes / Math.max(1, max), 6);
            txR(span(minutes), W - PAD, y, 22, Ink.MONO, SMALL, F);
        }
        return y + 22;
    }

    void insights() {
        float y = begin("Insights");
        int range = num("range", 1);
        choice(PAD + 1.5f, y + 1.5f, W - 2 * PAD - 3, new String[]{"Today", "Week", "Month"}, range, RANGE);
        y += 50;
        if (!s.has(Sys.A_USAGE)) {
            tx("Usage access counts your unlocks and screen time.", PAD + 1, y, 20, Ink.MONO, SMALL, D);
            key(PAD, y + 30, 120, 42, "Allow", null, true, F, LABEL, ASK, Sys.A_USAGE);
            finish(y + 80);
            return;
        }
        Sys.Stats d = s.stats(range);
        if (d == null) {
            tx("Counting..", PAD + 1, y, 20, Ink.MONO, BODY, D);
            finish(y + 30);
            return;
        }
        boolean day = range == 0;
        String each = day ? null : "a day", before = day ? "yesterday" : range == 1 ? "the week before" : "the month before";
        int days = Math.max(1, d.appDays);

        int scr = day ? total(d.screen) : avg(d.screen);
        y = chart(y, "Screen time", span(Math.max(0, scr)), each, d.screen, d.marks);
        y = change(y, scr, d.screenBefore, true, before) + 10;

        ArrayList<String> home = new ArrayList<String>();
        for (Sys.App a : pinned()) home.add(a.pkg);
        int mine = 0, other = 0;
        for (Sys.Use u : d.apps) if (home.contains(u.pkg)) mine += u.minutes; else other += u.minutes;
        lab("Where it went", PAD + 1, y, D);
        y += 20;
        y = part(y, "Apps on Home", mine / days, Math.max(mine, other) / days);
        y = part(y, "Other apps", other / days, Math.max(mine, other) / days) + 12;
        if (!d.apps.isEmpty()) {
            lab("Top apps", PAD + 1, y, D);
            y += 20;
            for (int i = 0; i < Math.min(6, d.apps.size()); i++) y = part(y, d.apps.get(i).label, d.apps.get(i).minutes / days, d.apps.get(0).minutes / days);
            y += 14;
        }

        int un = day ? total(d.unlocks) : avg(d.unlocks);
        y = chart(y, "Unlocks", String.valueOf(Math.max(0, un)), each, d.unlocks, d.marks);
        y = change(y, un, d.unlocksBefore, false, before) + 10;
        if (d.rest != null) y = chart(y, "Longest break", span(Math.max(0, avg(d.rest))), each, d.rest, d.marks) + 6;
        else {
            lab("Longest break", PAD + 1, y + 7, D);
            txR(span(s.restMinutes()), W - PAD, y, 30, Ink.BOLD, 20, F);
            y += 42;
        }
        if (d.notes != null && s.notesBuild()) y = chart(y, "Notifications", String.valueOf(Math.max(0, avg(d.notes))), each, d.notes, d.marks);
        finish(y);
    }
}
