package com.prasannar.lcdhome;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Recent calls, keypad, contacts and the call screens. Buttons sit where the phone's own app has them,
 * so the positions below come from its screens and are scaled to this one.
 */
abstract class PhonePages extends Nav {
    /** Three columns that the keypad and the call buttons share. */
    private static final float[] COL = {84.5f, 192, 299.5f};
    String typedNumber = "";

    PhonePages(Sys s) {
        super(s);
    }

    /** Top of the tab bar. */
    private float tabsY() {
        return Math.min(H - 68.5f, H - foot - 52);
    }

    /** A height on the phone's own call screen, moved to this one. */
    private float v(float y) {
        return y * (tabsY() + 68.5f) / 823.5f;
    }

    // ------------------------------------------------------------ tabs

    private float tabs() {
        float y = tabsY();
        String[] ic = {"keypad", "clock", "user"}, t = {"Keypad", "Recents", "Contacts"};
        int[] to = {KEYPAD, RECENT, PEOPLE};
        float u = (W - 2 * PAD) / 3;
        full(PAD + 1.5f, y, W - 2 * PAD - 3, 50, P);
        box(PAD + 1.5f, y, W - 2 * PAD - 3, 50, L);
        for (int i = 0; i < 3; i++) {
            float cx = PAD + (i + 0.5f) * u;
            boolean on = screen == to[i];
            if (on) full(cx - u / 2 + 4.5f, y + 3, u - 9, 44, F);
            icon(ic[i], cx, y + 17, 16, on ? G : F);
            txC(t[i], cx, y + 29, 16, Ink.MONO, TINY, on ? G : F);
            hit(cx - u / 2, y - 4, u, 64, GO, to[i]);
        }
        return y;
    }

    private void corner(boolean plus) {
        float y = v(63);
        icon("search", 322, y, 16, F);
        hit(302, y - 22, 44, 44, SEARCH_PEOPLE, 0);
        if (plus) {
            icon("plus", 254, y, 15, F);
            hit(232, y - 22, 44, 44, SAVE_NUMBER, typedNumber);
        }
    }

    /** Shown in place of a list until Android allows it. Returns true when it was drawn. */
    private boolean askPhone(float y, float end) {
        boolean role = s.has(Sys.A_PHONE);
        if (role && s.callsReadable()) return false;
        float m = (y + end) / 2;
        icon("phone", W / 2, m - 80, 38, F);
        txC(role ? "Let LCD Home read calls and contacts" : "Make LCD Home your phone app", W / 2, m - 42, 20, Ink.MONO, BODY, F);
        txC(role ? "They stay on this phone" : "Built-in call recording and spam alerts stop", W / 2, m - 22, 20, Ink.MONO, SMALL, D);
        key(W / 2 - 66, m + 14, 132, 44, "Allow", null, true, F, LABEL, ASK, Sys.A_PHONE);
        if (!role) {
            txC("Blocked by Android? Open app info, then", W / 2, m + 80, 18, Ink.MONO, SMALL, D);
            txC("three dots, Allow restricted settings", W / 2, m + 97, 18, Ink.MONO, SMALL, D);
            hit(PAD, m + 72, W - 2 * PAD, 52, OPEN, Sys.P_APPINFO);
        }
        return true;
    }

    // ------------------------------------------------------------ keypad

    private static final String[][] KEYS = {{"1", ""}, {"2", "abc"}, {"3", "def"}, {"4", "ghi"}, {"5", "jkl"}, {"6", "mno"},
            {"7", "pqrs"}, {"8", "tuv"}, {"9", "wxyz"}, {"*", ""}, {"0", "+"}, {"#", ""}};

    /** Twelve plain keys. Holding 0 types a plus. */
    private void keys(float first, float pitch) {
        for (int i = 0; i < 12; i++) {
            float cx = COL[i % 3], cy = first + i / 3 * pitch;
            boolean two = KEYS[i][1].length() > 0;
            if (pressed != null && pressed.act == KEY && KEYS[i][0].equals(pressed.arg)) disc(cx, cy, Math.min(33, pitch / 2 - 2), L);
            txC(KEYS[i][0], cx, cy - 26, 40, Ink.DOTS, 34, F);
            if (two) txC(caps(KEYS[i][1]), cx, cy + 11, 16, Ink.PIXEL, LABEL, D);
            Hit k = hit(cx - 54, cy - pitch / 2, 108, pitch, KEY, KEYS[i][0]);
            if (i == 10 && screen != CALL) k.hold = KEY_PLUS;
        }
    }

    /** 9999900000 is easier to read as 99999 00000. */
    static String pretty(String n) {
        if (!n.matches("[6-9][0-9]{5,9}")) return n;
        return n.substring(0, 5) + " " + n.substring(5);
    }

    void keypad() {
        boolean typing = typedNumber.length() > 0;
        corner(typing);
        if (typing) {
            String t = pretty(typedNumber);
            float size = 42;
            while (size > 18 && g.width(t, Ink.DOTS, size) > 340) size -= 2;
            while (t.length() > 1 && g.width(t, Ink.DOTS, size) > 340) t = t.substring(1);
            txC(t, W / 2, v(286) - 28, 56, Ink.DOTS, size, F);
            float y = v(92);
            int n = 0, max = (int) ((v(286) - 32 - y) / 38);
            for (Sys.Person p : s.people()) {
                if (n >= max) break;
                if (!p.keys.startsWith(typedNumber) && !p.number.replaceAll("[^0-9+]", "").contains(typedNumber)) continue;
                tx(fit(p.name, 200, Ink.BOLD, BODY), PAD + 8, y, 38, Ink.BOLD, BODY, F);
                txR(p.number, W - PAD - 8, y, 38, Ink.MONO, SMALL, D);
                hit(PAD, y, W - 2 * PAD, 38, DIAL, p.number);
                y += 38;
                n++;
            }
        }
        keys(v(380), v(78.2f));
        float cy = v(697);
        disc(W / 2, cy, 30, F);
        icon("phone", W / 2, cy, 24, G);
        hit(W / 2 - 44, cy - 38, 88, 76, DIAL_TYPED, 0);
        List<String> sims = s.sims();
        if (sims.size() > 1) {
            int n = num("sim", 0);
            icon("data", COL[0], cy - 6, 17, n > 0 && n <= sims.size() ? F : D);
            txC(n > 0 && n <= sims.size() ? fit(sims.get(n - 1), 84, Ink.MONO, TINY) : "Any SIM", COL[0], cy + 10, 16, Ink.MONO, TINY, D);
            hit(COL[0] - 44, cy - 34, 88, 68, SIM, 0);
        }
        if (typing) {
            icon("del", COL[2], cy, 24, F);
            hit(COL[2] - 40, cy - 34, 80, 68, KEY_DEL, 0).hold = KEY_CLEAR;
        } else tabs();
    }

    void dialTyped() {
        if (typedNumber.length() > 0) {
            String n = typedNumber;
            typedNumber = "";
            s.dial(n);
            return;
        }
        // Empty keypad: bring back the last number dialled.
        for (Sys.Log l : s.log()) {
            if (l.kind == Sys.Log.OUT) {
                typedNumber = l.number.replaceAll("[^0-9+*#]", "");
                return;
            }
        }
    }

    void startKeypad(String number) {
        go(KEYPAD);
        typedNumber = number == null ? "" : number.replaceAll("[^0-9+*#,;]", "");
    }

    // ------------------------------------------------------------ recent calls

    private static final String[] LOG_WORD = {"Incoming", "Outgoing", "Missed", "Declined", "Blocked"};

    void recent() {
        float y = v(92), end = tabs() - 8;
        corner(false);
        tx("Recents", PAD + 8, v(63) - 16, 32, Ink.BOLD, 17, F);
        if (askPhone(y, end)) return;
        List<Sys.Log> all = s.log();
        if (all.isEmpty()) {
            txC("No calls yet", W / 2, (y + end) / 2 - 10, 20, Ink.MONO, BODY, D);
            return;
        }
        clip(0, y, W, end - y);
        float at = y - scroll;
        String day = "";
        for (int i = 0; i < all.size(); i++) {
            Sys.Log l = all.get(i);
            String d = dayName(l.when);
            if (!d.equals(day)) {
                lab(d, PAD + 8, at + (i == 0 ? 2 : 10), D);
                at += i == 0 ? 22 : 30;
                day = d;
            }
            String id = "log" + i;
            float h = open.equals(id) ? 92 : 46;
            if (seen(at, h)) logRow(l, id, at, h);
            at += h;
        }
        maxScroll = at + scroll - end;
        unclip();
    }

    /** Slides the row and shows what letting go will do. Returns the shift. */
    private float shift(String id, float y, float h) {
        if (!id.equals(swipeId)) return 0;
        boolean go = Math.abs(swipeX) > 110;
        g.fill(go ? F : P, 0, y, W, h);
        boolean call = swipeX > 0;
        icon(call ? "phone" : "msg", call ? 34 : W - 34, y + h / 2, 18, go ? G : F);
        g.fill(G, swipeX, y, W, h);
        return swipeX;
    }

    private void logRow(Sys.Log l, String id, float y, float h) {
        float dx = shift(id, y, h);
        boolean missed = l.kind == Sys.Log.MISSED;
        String name = l.name.length() > 0 ? l.name : l.number.length() > 0 ? pretty(l.number) : "Private number";
        if (missed) full(PAD + 10 + dx, y + 14, 18, 18, F);
        icon(missed || l.kind >= Sys.Log.DECLINED ? "miss" : l.kind == Sys.Log.OUT ? "out" : "in", PAD + 19 + dx, y + 23, 11, missed ? G : D);
        String more = l.times > 1 ? " (" + l.times + ")" : "", time = hm(l.when);
        float tw = g.width(time, Ink.MONO, SMALL), mw = g.width(more, Ink.MONO, SMALL);
        String n = fit(name, W - 2 * PAD - 62 - tw - mw, Ink.BOLD, 14);
        tx(n, PAD + 44 + dx, y, 46, Ink.BOLD, 14, F);
        if (more.length() > 0) tx(more, PAD + 44 + dx + g.width(n, Ink.BOLD, 14), y, 46, Ink.MONO, SMALL, D);
        txR(time, W - PAD - 8 + dx, y, 46, Ink.MONO, SMALL, D);
        if (l.number.length() == 0) return;
        hit(0, y, W, 46, EXPAND, new String[]{id, l.number});
        if (h > 46) {
            String d = LOG_WORD[l.kind];
            if (l.secs > 0 && l.kind <= Sys.Log.OUT) d += ", " + (l.secs < 60 ? l.secs + " sec" : (l.secs + 30) / 60 + " min");
            actions(l.name.length() > 0 ? pretty(l.number) : "Not saved", d, l.number, l.name.length() == 0, PAD + 44, W - PAD, y + 42);
        }
    }

    /** Number, detail and round buttons inside an open row. */
    private void actions(String a, String b, String number, boolean save, float x, float right, float y) {
        tx(a, x, y - 2, 20, Ink.MONO, SMALL, D);
        if (b != null) tx(b, x, y + 15, 20, Ink.MONO, SMALL, D);
        String[] ic = {"phone", "msg", save ? "plus" : "note"};
        int[] act = {DIAL, MESSAGE, save ? SAVE_NUMBER : COPY};
        for (int i = 0; i < 3; i++) {
            float cx = right - 22 - (2 - i) * 46;
            if (i == 0) disc(cx, y + 20, 18, F);
            else ring(cx, y + 20, 18, L, P);
            icon(ic[i], cx, y + 20, 14, i == 0 ? G : F);
            hit(cx - 23, y - 2, 46, 46, act[i], number);
        }
    }

    // ------------------------------------------------------------ contacts

    private static boolean same(Sys.Person a, Sys.Person b) {
        return a.name.equals(b.name);
    }

    private List<Sys.Person> foundPeople() {
        String q = query.toLowerCase(Locale.ROOT);
        List<Sys.Person> a = new ArrayList<Sys.Person>(), b = new ArrayList<Sys.Person>();
        for (Sys.Person p : s.people()) {
            String l = p.name.toLowerCase(Locale.ROOT);
            if (l.startsWith(q)) a.add(p);
            else if (l.replace(" ", "").contains(q) || q.length() > 2 && p.number.replaceAll("[^0-9]", "").contains(q)) b.add(p);
        }
        a.addAll(b);
        return a;
    }

    void firstPerson() {
        List<Sys.Person> p = foundPeople();
        if (!p.isEmpty()) open = "f0";
    }

    void people() {
        float y = v(92), end;
        if (searching) {
            end = keyboard(bottom("Close", SEARCH_OFF, 0, "Open", FIRST, 0) - 10, false) - 48;
            search(end, "Search contacts");
            end -= 6;
            y = top - 4;
        } else {
            end = tabs() - 8;
            corner(false);
            tx("Contacts", PAD + 8, v(63) - 16, 32, Ink.BOLD, 17, F);
        }
        if (askPhone(y, end)) return;
        float h = end - y;
        clip(0, y, searching ? W : W - 34, h);
        float at = y - scroll;
        if (searching) at = group(foundPeople(), "f", at);
        else {
            railAt.clear();
            List<Sys.Person> stars = new ArrayList<Sys.Person>();
            for (Sys.Person p : s.people()) if (p.star) stars.add(p);
            if (!stars.isEmpty()) {
                lab("Favourites", PAD + 8, at + 2, D);
                at = group(stars, "s", at + 22);
            }
            List<Sys.Person> part = new ArrayList<Sys.Person>();
            for (int i = 0; i < 27; i++) {
                char c = i == 26 ? '#' : (char) ('A' + i);
                part.clear();
                for (Sys.Person p : s.people()) if (initial(p.name) == c) part.add(p);
                if (part.isEmpty()) continue;
                railAt.put(c, at - y + scroll);
                if (seen(at, 30)) lab(String.valueOf(c), PAD + 8, at + 8, D);
                at = group(part, "" + c, at + 28);
            }
        }
        if (at == y - scroll) tx(searching ? "No one found" : "No contacts", PAD + 8, at, 40, Ink.MONO, BODY, D);
        maxScroll = at + scroll - end;
        unclip();
        if (!searching) rail(y, h);
    }

    /** One row per person, however many numbers they have. */
    private float group(List<Sys.Person> list, String tag, float at) {
        for (int i = 0; i < list.size(); ) {
            int n = i + 1;
            while (n < list.size() && same(list.get(n), list.get(i))) n++;
            Sys.Person p = list.get(i);
            String id = tag + i;
            boolean on = open.equals(id);
            float h = 44 + (on ? (n - i) * 48 : 0);
            if (seen(at, h)) {
                float dx = shift(id, at, 44);
                if (i == 0 && searching && query.length() > 0) g.fill(P, 0, at, W, 44);
                box(PAD + 10 + dx, at + 10, 24, 24, L);
                txC(String.valueOf(initial(p.name)), PAD + 22 + dx, at + 10, 24, Ink.PIXEL, LABEL, F);
                tx(fit(p.name, W - 130, Ink.BOLD, 14), PAD + 48 + dx, at, 44, Ink.BOLD, 14, F);
                hit(0, at, W, 44, EXPAND, new String[]{id, p.number});
                for (int j = i; on && j < n; j++) actions(pretty(list.get(j).number), list.get(j).kind, list.get(j).number, false, PAD + 48, searching ? W - PAD : W - 36, at + 42 + (j - i) * 48);
            }
            at += h;
            i = n;
        }
        return at;
    }

    // ------------------------------------------------------------ calls

    /** 04:12 or 1:04:12 */
    static String clock(long ms) {
        long t = Math.max(0, ms / 1000);
        return t < 3600 ? String.format(Locale.ROOT, "%02d:%02d", t / 60, t % 60)
                : String.format(Locale.ROOT, "%d:%02d:%02d", t / 3600, t / 60 % 60, t % 60);
    }

    /** Milliseconds until the picture must change by itself, or -1. */
    long nextTick() {
        if (screen != CALL && screen != HOME) return -1;
        Sys.Talk t = s.talk();
        if (t == null || t.since <= 0 || t.state == Sys.Talk.ENDED) return -1;
        return 1000 - Math.max(0, s.now() - t.since) % 1000 + 5;
    }

    /** Ignores taps that were already on their way when the call popped up. */
    boolean settled() {
        return s.now() - callShownAt > 700;
    }

    void command(int c) {
        if ((c == Sys.C_ANSWER || c == Sys.C_DECLINE) && !settled()) return;
        s.callCmd(c);
    }

    void smsSheet() {
        if (!settled()) return;
        String[] t = {"I am in a meeting. I will call later.", "I will call you back soon.", "On my way.", "Please send me a message."};
        openSheet("Decline with a message", null, t, null, SMS_NO, (Object[]) t);
    }

    void moreSheet() {
        Sys.Talk t = s.talk();
        if (t == null) return;
        ArrayList<String> a = new ArrayList<String>(), ic = new ArrayList<String>();
        ArrayList<Object> c = new ArrayList<Object>();
        if (t.other == null && (t.canHold || t.state == Sys.Talk.HOLD)) {
            a.add(t.state == Sys.Talk.HOLD ? "Resume call" : "Hold call");
            ic.add("pause");
            c.add(Sys.C_HOLD);
        }
        if (t.other != null) {
            a.add("Add call");
            ic.add("plus");
            c.add(Sys.C_ADD);
        }
        if (t.canMerge) {
            a.add("Merge calls");
            ic.add("people");
            c.add(Sys.C_MERGE);
        }
        if (a.isEmpty()) {
            a.add("Add call");
            ic.add("plus");
            c.add(Sys.C_ADD);
        }
        openSheet("More", null, a.toArray(new String[0]), ic.toArray(new String[0]), CMD, c.toArray());
    }

    private static final int[][] BAYER = {{0, 8, 2, 10}, {12, 4, 14, 6}, {3, 11, 1, 9}, {15, 7, 13, 5}};

    private void face(Sys.Talk t, float x, float y, float z) {
        Sys.Face f = t.face;
        if (f != null) {
            box(x, y, z, z, L);
            float u = z / f.w;
            int rows = Math.min(f.h, f.w);
            for (int j = 0; j < rows; j++) {
                int i = 0, r = j * f.w;
                while (i < f.w) {
                    if (!f.ink[r + i]) {
                        i++;
                        continue;
                    }
                    int a = i;
                    while (i < f.w && f.ink[r + i]) i++;
                    g.fill(F, x + a * u, y + j * u, (i - a) * u, u);
                }
            }
            return;
        }
        if (!t.saved) return;
        // No photo: initials in a soft ring of dots.
        float u = 6;
        int n = (int) (z / u);
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                double d = Math.hypot((i + 0.5) * u - z / 2, (j + 0.5) * u - z / 2) / (z / 2);
                double v = 0.55 * (1 - Math.abs(d - 0.78) / 0.24);
                if (v * 16 > BAYER[j & 3][i & 3] + 0.5) g.fill(L, x + i * u + 1, y + j * u + 1, u - 2, u - 2);
            }
        }
        String[] p = t.name.trim().split("\\s+");
        String m = p[0].substring(0, Math.min(1, p[0].length())) + (p.length > 1 && p[p.length - 1].length() > 0 ? p[p.length - 1].substring(0, 1) : "");
        txC(caps(m), x + z / 2, y, z, Ink.DOTS, z * 0.3f, F);
    }

    private float who(Sys.Talk t, float y) {
        String n = t.saved ? t.name : pretty(t.name);
        float z = 27;
        while (z > 17 && g.width(n, Ink.BOLD, z) > W - 2 * PAD) z -= 1;
        txC(fit(n, W - 2 * PAD, Ink.BOLD, z), W / 2, y, 36, Ink.BOLD, z, F);
        String d = t.saved ? (t.kind + " " + pretty(t.number)).trim() : "Not in your contacts";
        txC(fit(d, W - 2 * PAD, Ink.MONO, BODY), W / 2, y + 38, 20, Ink.MONO, BODY, D);
        return y + 60;
    }

    void call() {
        Sys.Talk t = s.talk();
        if (t == null) {
            txC("No call", W / 2, H / 2 - 12, 24, Ink.MONO, BODY, D);
            bottom("Close", GO, HOME, null, 0, null);
            return;
        }
        if (t.state == Sys.Talk.RINGING) ringing(t);
        else if (t.state == Sys.Talk.PICK_SIM) pickSim(t);
        else talking(t);
    }

    private void round(float cx, float cy, String ic, String label, boolean fill, int cmd) {
        String id = "call" + cmd;
        if (id.equals(swipeId)) {
            float d = (float) Math.hypot(swipeX, swipeY), k = d > 70 ? 70 / d : 1;
            ring(cx, cy, 33, L, G);
            cx += swipeX * k;
            cy += swipeY * k;
        }
        if (fill) disc(cx, cy, 33, F);
        else ring(cx, cy, 33, F, G);
        icon(ic, cx, cy, 25, fill ? G : F);
        if (label != null) txC(label, cx, cy + 40, 18, Ink.MONO, SMALL, D);
        hit(cx - 50, cy - 46, 100, 106, CMD, cmd);
    }

    private void ringing(Sys.Talk t) {
        labC("Incoming call" + (t.sim.length() > 0 ? "  " + t.sim : ""), W / 2, v(84), D);
        float y = who(t, v(108));
        if (t.other != null) txC(fit("On call with " + t.other, W - 2 * PAD, Ink.MONO, SMALL), W / 2, y + 2, 20, Ink.MONO, SMALL, F);
        float cy = v(640), z = Math.min(260, cy - 70 - y - 24);
        if (z > 90) face(t, W / 2 - z / 2, y + 24 + (cy - 70 - y - 24 - z) / 2, z);
        bottom("Silence", CMD, Sys.C_SILENCE, "Message", SMS_SHEET, 0);
        round(COL[0], cy, "phone", "Answer", true, Sys.C_ANSWER);
        round(COL[2], cy, "hang", "Decline", false, Sys.C_DECLINE);
    }

    private void pickSim(Sys.Talk t) {
        labC("Call from", W / 2, v(84), D);
        float y = who(t, v(108)) + 30;
        for (int i = 0; t.sims != null && i < t.sims.size(); i++)
            key(PAD + 40, y + i * 58, W - 2 * PAD - 80, 48, fit(t.sims.get(i), 200, Ink.PIXEL, 13), "data", i == 0, F, 13, PICK, i);
        round(W / 2, v(716), "hang", null, false, Sys.C_END);
    }

    private void toggle(int col, float cy, String t, String ic, boolean on, boolean can, int act, int arg) {
        float x = COL[col] - 29;
        full(x, cy - 29, 58, 58, on ? F : P);
        if (!on) box(x, cy - 29, 58, 58, L);
        icon(ic, COL[col], cy, 23, on ? G : can ? F : L);
        txC(t, COL[col], cy + 34, 18, Ink.MONO, SMALL, can ? F : L);
        if (can) hit(COL[col] - 48, cy - 34, 96, 88, act, arg);
    }

    private void talking(Sys.Talk t) {
        boolean ended = t.state == Sys.Talk.ENDED, live = t.state == Sys.Talk.ACTIVE || t.state == Sys.Talk.HOLD;
        String time = t.since > 0 ? clock(ended ? t.length : s.now() - t.since) : ended ? "Not connected" : "Calling";
        String word = ended ? "Call ended" : t.state == Sys.Talk.HOLD ? "On hold" : t.sim;
        if (t.since > 0) txC(time, W / 2, v(72), 34, Ink.DOTS, 34, t.state == Sys.Talk.ACTIVE ? F : D);
        else txC(time, W / 2, v(72), 34, Ink.MONO, 15, D);
        labC(word, W / 2, v(72) + 34, D);
        float y = who(t, v(72) + 54);
        if (t.other != null) {
            txC(fit("On hold: " + t.other, W - 2 * PAD, Ink.MONO, SMALL), W / 2, y, 18, Ink.MONO, SMALL, F);
            y += 18;
        }
        if (ended) return;
        float row1 = v(466), row2 = v(584), end = v(716);
        if (pad) {
            float first = Math.max(y + 50, v(345));
            keys(first, (v(634) - first) / 3);
            toggle(0, end, "Speaker", "speaker", t.speaker, true, CMD, Sys.C_SPEAKER);
            toggle(2, end, "Hide", "keypad", true, true, PAD_KEY, 0);
        } else {
            float z = Math.min(200, row1 - 44 - y);
            if (z > 80) face(t, W / 2 - z / 2, y + 6 + (row1 - 44 - y - z) / 2, z);
            if (t.other != null) toggle(0, row1, "Swap", "rotate", false, live, CMD, Sys.C_SWAP);
            else toggle(0, row1, "Add call", "plus", false, live, CMD, Sys.C_ADD);
            toggle(1, row1, "Mute", "mic", t.muted, true, CMD, Sys.C_MUTE);
            toggle(2, row1, "Bluetooth", "bt", t.bluetooth, t.bluetoothThere, CMD, Sys.C_BLUETOOTH);
            toggle(0, row2, "Speaker", "speaker", t.speaker, true, CMD, Sys.C_SPEAKER);
            toggle(1, row2, "Keypad", "keypad", false, true, PAD_KEY, 0);
            toggle(2, row2, "More", "more", t.state == Sys.Talk.HOLD, live, MORE_SHEET, 0);
        }
        round(W / 2, end, "hang", null, true, Sys.C_END);
    }
}
