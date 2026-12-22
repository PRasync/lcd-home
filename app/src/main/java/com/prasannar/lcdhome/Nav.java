package com.prasannar.lcdhome;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

/** Which page is open, touch handling, and the person's saved choices. */
abstract class Nav extends Pen {
    static final int HOME = 0, APPS = 1, SHADE = 2, QUICK = 3, SETTINGS = 4, GATE = 5, RECENT = 6, KEYPAD = 7, PEOPLE = 8, CALL = 9,
            INSIGHTS = 10, WIDGETS = 11, PERMS = 12, APPSET = 13, PINS = 14, HIDDEN = 15, RENAMED = 16, LOCKED = 17, RENAME = 18, ICONS = 19, LOCK = 20, REPLY = 21, FEEL = 22, GRID = 23;

    // What a tap does.
    static final int GO = 1, LAUNCH = 2, MENU = 3, BACK = 4, SHEET_OFF = 5, RAIL = 6, SEARCH = 7, TYPE = 8, DEL = 9, FIRST = 10,
            NOTE = 11, NOTE_ACT = 12, NOTE_X = 13, CLEAR = 14, TILE = 15, BRIGHT = 16, SOUND = 17, MEDIA = 18, ASK = 19, OPEN = 20,
            TINT = 21, THEME = 22, LINES = 23, DIGIT = 25, NOTHING = 26, SEARCH_OFF = 27, SHEET_PICK = 28, APP_DO = 29,
            DIAL = 30, KEY = 31, KEY_DEL = 32, KEY_CLEAR = 33, DIAL_TYPED = 34, CMD = 35, SMS_NO = 36, PAD_KEY = 37, PICK = 38,
            EXPAND = 39, MESSAGE = 40, COPY = 41, SAVE_NUMBER = 42, SMS_SHEET = 43, MORE_SHEET = 44, CONTRAST = 45, RANGE = 46,
            SLOT = 47, SLOT_SET = 48, FLIP = 49, MOVE = 50, ICON_SET = 51, NAME_SAVE = 52, NAME_RESET = 53, NUMBERS = 54, UNLIST = 55,
            SEARCH_PEOPLE = 56, CAL_RANGE = 57, KEY_PLUS = 58, DND_NOTE = 59, LOCK_SET = 60, LOCK_ON = 61, LOCK_PHOTO = 62, NOTE_CODE = 63, SEND = 64, SIM = 65, SETUP_SHEET = 66, SETUP = 67, SET = 68, UNLOCK = 69;

    /** A list of choices that slides up from the bottom. */
    static final class Sheet {
        String title, sub;
        String[] items, icons;
        int act;
        Object[] args;
    }

    final Sys s;
    int screen = HOME;
    /** True when the screen belongs to a call or to another app, not to Home. */
    boolean guest;
    private final ArrayList<float[]> trail = new ArrayList<float[]>();

    Sheet sheet;
    Sys.App menuApp;
    boolean searching, numbers;
    String query = "";
    /** The row that is open in recent calls or contacts. */
    String open = "";
    boolean pad;
    long callShownAt;
    final LinkedHashMap<Character, Float> railAt = new LinkedHashMap<Character, Float>();

    Hit pressed;
    boolean moved, dragging;
    float downX, downY, lastY, scroll, maxScroll, speed;
    /** A call or contact row being swiped, or an answer button being dragged. */
    Hit swipe;
    String swipeId = "";
    float swipeX, swipeY;
    int moveFrom = -1;
    /** Set when the last touch pressed something, so only real taps buzz. */
    boolean tapped;

    /** When and where the last tap on an empty part of home was. */
    private long emptyAt = -1000;
    private float emptyX, emptyY;
    /** Runs from 1 to 0 after a page change. */
    float fade;
    Sys.Note replyTo;
    int replyAction;
    String replyText = "";
    /** Where the phone's own keyboard types into: x, y, width, height. Null on every other page. */
    float[] field;
    /** True when a real text box is laid over that place. */
    boolean realField;

    Nav(Sys s) {
        this.s = s;
    }

    abstract void perform(int act, Object arg);

    // ------------------------------------------------------------ moving between pages

    private static boolean sameLevel(int a, int b) {
        boolean p = a >= RECENT && a <= PEOPLE, q = b >= RECENT && b <= PEOPLE;
        return p && q || (a == SHADE || a == QUICK) && (b == SHADE || b == QUICK);
    }

    /** The page and the way back to it. Android can rebuild the screen, for example after a new wallpaper. */
    float[] keep() {
        float[] k = new float[2 + trail.size() * 2];
        k[0] = screen;
        k[1] = scroll;
        for (int i = 0; i < trail.size(); i++) {
            k[2 + i * 2] = trail.get(i)[0];
            k[3 + i * 2] = trail.get(i)[1];
        }
        return k;
    }

    /** Opens the kept page again. A call, the app lock code and a text being typed start fresh. */
    void restore(float[] k) {
        if (k == null || k.length < 2 || k.length % 2 == 1 || !comesBack((int) k[0])) return;
        trail.clear();
        for (int i = 2; i < k.length; i += 2) if (comesBack((int) k[i])) trail.add(new float[]{k[i], k[i + 1]});
        show((int) k[0], Math.max(0, k[1]));
        fade = 0;
    }

    private static boolean comesBack(int p) {
        return p >= HOME && p <= GRID && p != GATE && p != CALL && p != REPLY && p != RENAME;
    }

    void go(int to) {
        if (guest && to == HOME) {
            s.leave();
            return;
        }
        if (to == HOME) trail.clear();
        else if (to != screen && !sameLevel(screen, to) && !(guest && screen == HOME)) trail.add(new float[]{screen, scroll});
        show(to, 0);
    }

    private void show(int to, float at) {
        // A call shows at once.
        if (to == CALL) fade = 0;
        else if (to != screen && screen != CALL && on("fade") && !s.still()) fade = 1;
        screen = to;
        scroll = at;
        maxScroll = Math.max(maxScroll, at);
        speed = 0;
        sheet = null;
        pad = false;
        open = "";
        callShownAt = to == CALL ? s.now() : 0;
        if (to == RECENT) s.seenCalls();
        if (to == INSIGHTS) s.loadStats(num("range", 1));
        if (to == LOCK) s.lockShown();
        pressed = null;
        searching = false;
        query = "";
    }

    void back() {
        if (sheet != null) sheet = null;
        else if (screen == CALL && pad) pad = false;
        else if (screen == CALL) {
            Sys.Talk t = s.talk();
            if (t == null || t.state != Sys.Talk.RINGING) s.leave();
        } else if (searching) stopSearch();
        else if (trail.isEmpty()) go(HOME);
        else {
            float[] p = trail.remove(trail.size() - 1);
            if (p[0] == HOME || p[0] == GATE) go(HOME);
            else show((int) p[0], p[1]);
        }
    }

    void stopSearch() {
        searching = false;
        query = "";
        scroll = 0;
    }

    // ------------------------------------------------------------ touch

    private static boolean slides(int act) {
        return act == BRIGHT || act == SOUND || act == RAIL || act == MOVE;
    }

    private Hit find(float x, float y) {
        for (int i = hits.size() - 1; i >= 0; i--) if (hits.get(i).has(x, y)) return hits.get(i);
        return null;
    }

    /** Centre of the first area with this action, for the tests. A null argument matches any. */
    float[] spot(int act, Object arg) {
        for (Hit k : hits) if (k.act == act && (arg == null || arg.equals(k.arg))) return new float[]{k.x + k.w / 2, k.y + k.h / 2};
        return null;
    }

    void down(float x, float y) {
        speed = 0;
        moved = dragging = tapped = false;
        swipe = null;
        swipeId = "";
        swipeX = swipeY = 0;
        moveFrom = -1;
        downX = x;
        downY = lastY = y;
        pressed = find(x, y);
        if (pressed != null && slides(pressed.act)) {
            dragging = true;
            perform(pressed.act, pressed.arg);
        }
    }

    void move(float x, float y) {
        if (dragging) {
            Hit h = null;
            boolean tall = pressed.act == RAIL || pressed.act == MOVE;
            for (Hit c : hits) {
                if (c.act != pressed.act) continue;
                if (tall ? y >= c.y && y < c.y + c.h : x >= c.x && x < c.x + c.w) h = c;
            }
            if (h != null && !h.arg.equals(pressed.arg)) {
                pressed = h;
                perform(h.act, h.arg);
            }
            return;
        }
        if (!moved && Math.hypot(x - downX, y - downY) > 10) {
            moved = true;
            boolean side = Math.abs(x - downX) > Math.abs(y - downY) * 1.4f;
            if (pressed != null && pressed.arg != null && (pressed.act == EXPAND && side
                    || pressed.act == CMD && (pressed.arg.equals(Sys.C_ANSWER) || pressed.arg.equals(Sys.C_DECLINE)))) {
                swipe = pressed;
                swipeId = pressed.act == EXPAND ? ((String[]) pressed.arg)[0] : "call" + pressed.arg;
            }
            pressed = null;
            lastY = y;
        }
        if (swipe != null) {
            swipeX = x - downX;
            swipeY = y - downY;
        } else if (moved && scrolls()) {
            scroll = clamp(scroll - (y - lastY));
            lastY = y;
        }
    }

    /** vy is in units per second, down is positive. */
    void up(float x, float y, float vy) {
        Hit h = pressed, w = swipe;
        pressed = null;
        swipe = null;
        swipeId = "";
        moveFrom = -1;
        if (dragging) {
            dragging = false;
            return;
        }
        if (!moved) {
            if (h != null && h.act != NOTHING) {
                tapped = true;
                // In a call the keys already play their tone.
                if (on("clicks") && screen != CALL) s.click(h.act == KEY || h.act == TYPE || h.act == DIGIT || h.act == DEL || h.act == KEY_DEL);
                perform(h.act, h.arg);
            } else if (screen == HOME && sheet == null && num("dtlock", 0) == 1) {
                long t = System.nanoTime() / 1000000L;
                if (t - emptyAt < 350 && Math.hypot(x - emptyX, y - emptyY) < 40) {
                    emptyAt = -1000;
                    s.lockScreen();
                } else {
                    emptyAt = t;
                    emptyX = x;
                    emptyY = y;
                }
            }
            return;
        }
        if (w != null) {
            if (w.act == CMD) {
                if (Math.hypot(swipeX, swipeY) > 45) perform(CMD, w.arg);
            } else if (Math.abs(swipeX) > 110 && ((String[]) w.arg)[1].length() > 0) {
                perform(swipeX > 0 ? DIAL : MESSAGE, ((String[]) w.arg)[1]);
            }
            swipeX = swipeY = 0;
            return;
        }
        float dy = y - downY;
        boolean vertical = Math.abs(dy) > Math.abs(x - downX);
        if (sheet != null || !vertical) return;
        if (screen == HOME && dy > 50) go(s.notesBuild() ? SHADE : QUICK);
        else if (screen == QUICK && Math.abs(dy) > 50) go(dy < 0 || !s.notesBuild() ? HOME : SHADE);
        else if (screen == SHADE && maxScroll <= 0 && dy < -50) go(HOME);
        else if (screen == SHADE && downY < 150 && dy > 50) go(QUICK);
        else if (scrolls()) speed = -vy;
    }

    void cancel() {
        pressed = swipe = null;
        swipeId = "";
        swipeX = swipeY = 0;
        moveFrom = -1;
        dragging = moved = tapped = false;
    }

    /** True when the press turned into a long press. */
    boolean hold() {
        if (moved || dragging || pressed == null || pressed.hold == 0) return false;
        Hit h = pressed;
        pressed = null;
        moved = true;
        downY = lastY;
        perform(h.hold, h.arg);
        return true;
    }

    /** Runs the fling. Returns true while another frame is needed. */
    boolean step(float seconds) {
        fade = Math.max(0, fade - seconds / 0.14f);
        if (Math.abs(speed) < 20) {
            speed = 0;
            return fade > 0;
        }
        float before = scroll;
        scroll = clamp(scroll + speed * seconds);
        speed *= (float) Math.exp(-3.2 * seconds);
        if (scroll == before) speed = 0;
        return speed != 0 || fade > 0;
    }

    private boolean scrolls() {
        return sheet == null && screen != HOME && screen != QUICK && screen != GATE && screen != KEYPAD && screen != CALL;
    }

    float clamp(float v) {
        return Math.max(0, Math.min(Math.max(0, maxScroll), v));
    }

    /** Jumps to a letter, or to the nearest one before it that has something. */
    void jump(char c) {
        Float at = railAt.get(c);
        for (char k = c; at == null && k >= 'A' && k <= 'Z'; k--) at = railAt.get(k);
        scroll = at == null ? 0 : clamp(at);
    }

    // ------------------------------------------------------------ saved choices

    int num(String key, int fallback) {
        try {
            return Integer.parseInt(s.pref(key, String.valueOf(fallback)));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    boolean on(String key) {
        return !"0".equals(s.pref(key, "1"));
    }

    ArrayList<String> set(String key) {
        ArrayList<String> out = new ArrayList<String>();
        for (String k : s.pref(key, "").split("\n")) if (k.length() > 0) out.add(k);
        return out;
    }

    void save(String key, List<String> v) {
        StringBuilder b = new StringBuilder();
        for (String k : v) b.append(k).append('\n');
        s.setPref(key, b.toString());
    }

    /** One value for one app, kept as "app TAB value" lines. Null when there is none. */
    String extra(String list, String app) {
        for (String l : set(list)) if (l.startsWith(app + "\t")) return l.substring(app.length() + 1);
        return null;
    }

    void setExtra(String list, String app, String value) {
        ArrayList<String> v = set(list);
        for (int i = v.size() - 1; i >= 0; i--) if (v.get(i).startsWith(app + "\t")) v.remove(i);
        if (value != null) v.add(app + "\t" + value.replace('\n', ' ').replace('\t', ' '));
        save(list, v);
    }

    // ------------------------------------------------------------ apps

    static final int MAX_PINS = 20;
    private static final String[] FIRST_PINS = {"messages", "phone", "whatsapp", "signal", "brave", "camera", "notes",
            "email", "discord", "hushkey", "gmail", "chrome", "gallery", "maps", "clock"};

    private List<Sys.App> cachedFrom, cached;
    private String cachedFor;

    String label(Sys.App a) {
        String n = extra("names", a.key);
        return n == null ? a.label : n;
    }

    /** Every app that is not hidden, under its own or its new name, in order. */
    List<Sys.App> shown() {
        List<Sys.App> all = s.apps();
        String now = s.pref("names", "") + "|" + s.pref("hidden", "");
        if (all == cachedFrom && now.equals(cachedFor)) return cached;
        ArrayList<String> hidden = set("hidden");
        final java.util.HashMap<String, String> names = new java.util.HashMap<String, String>();
        ArrayList<Sys.App> out = new ArrayList<Sys.App>();
        for (Sys.App a : all) {
            if (hidden.contains(a.key)) continue;
            out.add(a);
            names.put(a.key, label(a));
        }
        Collections.sort(out, new Comparator<Sys.App>() {
            @Override
            public int compare(Sys.App p, Sys.App q) {
                return names.get(p.key).compareToIgnoreCase(names.get(q.key));
            }
        });
        cachedFrom = all;
        cachedFor = now;
        cached = out;
        return out;
    }

    // App lock. Some groups are locked from the start, and a long press turns the lock off for one app.

    static final String[] GROUPS = {"al.game", "al.social", "al.video", "al.shop"};

    private boolean fromStart(Sys.App a) {
        return a.kind > 0 && on(GROUPS[a.kind - 1]);
    }

    boolean locked(Sys.App a) {
        return set("locked").contains(a.key) || fromStart(a) && !set("unlocked").contains(a.key);
    }

    void setLocked(Sys.App a, boolean lock) {
        ArrayList<String> yes = set("locked"), no = set("unlocked");
        yes.remove(a.key);
        no.remove(a.key);
        if (lock && !fromStart(a)) yes.add(a.key);
        if (!lock && fromStart(a)) no.add(a.key);
        save("locked", yes);
        save("unlocked", no);
    }

    List<Sys.App> lockedApps() {
        ArrayList<Sys.App> out = new ArrayList<Sys.App>();
        for (Sys.App a : shown()) if (locked(a)) out.add(a);
        return out;
    }

    Sys.App app(String key) {
        for (Sys.App a : s.apps()) if (a.key.equals(key)) return a;
        return null;
    }

    List<Sys.App> listed(String list) {
        ArrayList<Sys.App> out = new ArrayList<Sys.App>();
        for (String k : set(list)) {
            int tab = k.indexOf('\t');
            Sys.App a = app(tab < 0 ? k : k.substring(0, tab));
            if (a != null) out.add(a);
        }
        return out;
    }

    List<Sys.App> pinned() {
        List<Sys.App> all = s.apps();
        if (all.isEmpty()) return new ArrayList<Sys.App>();
        if (s.pref("pins", null) == null) {
            ArrayList<String> keys = new ArrayList<String>();
            for (String want : FIRST_PINS) {
                for (Sys.App a : all) {
                    if (keys.size() < 10 && a.label.toLowerCase(Locale.ROOT).startsWith(want) && !keys.contains(a.key)) {
                        keys.add(a.key);
                        break;
                    }
                }
            }
            save("pins", keys);
        }
        return listed("pins");
    }

    List<Sys.App> found() {
        String q = query.toLowerCase(Locale.ROOT);
        List<Sys.App> a = new ArrayList<Sys.App>(), b = new ArrayList<Sys.App>();
        for (Sys.App x : shown()) {
            String l = label(x).toLowerCase(Locale.ROOT);
            if (l.startsWith(q)) a.add(x);
            else if (l.replace(" ", "").contains(q)) b.add(x);
        }
        a.addAll(b);
        return a;
    }

    static char initial(String label) {
        char c = label.length() == 0 ? '#' : Character.toUpperCase(label.charAt(0));
        return c >= 'A' && c <= 'Z' ? c : '#';
    }

    private static final String[][] GLYPHS = {{"dialer", "phone"}, {"incallui", "phone"}, {"messaging", "msg"}, {"whatsapp", "chat"},
            {"telegram", "chat"}, {"securesms", "shield"}, {"discord", "game"}, {"clash", "game"}, {"camera", "camera"}, {"email", "mail"},
            {".gm", "mail"}, {"calendar", "cal"}, {"gallery", "photo"}, {"photos", "photo"}, {"calculator", "calc"}, {"clock", "clock"},
            {"myfiles", "folder"}, {"documentsui", "folder"}, {"maps", "pin"}, {"music", "music"}, {"spotify", "music"}, {"contacts", "user"},
            {"android.settings", "gear"}, {"notes", "note"}, {"browser", "compass"}, {"brave", "compass"}, {"chrome", "compass"},
            {"firefox", "compass"}, {"assistant", "bot"}, {"openai", "bot"}, {"hushkey", "key"}, {"password", "key"}, {"vault", "key"},
            {"amazon.mshop", "cart"}, {"flipkart", "cart"}, {"phonepe", "card"}, {"paisa", "card"}, {"dreamplug", "card"}, {"dbs", "card"},
            {"youtube", "film"}, {"netflix", "film"}, {"amazonvideo", "film"}};

    static String glyphFor(String pkg) {
        pkg = pkg.toLowerCase(Locale.ROOT);
        for (String[] m : GLYPHS) if (m[0].equals(".gm") ? pkg.endsWith(".gm") : pkg.contains(m[0])) return m[1];
        return null;
    }

    /** Name of one of our icons, "letters", or "own" for the app's own icon as dots. */
    String look(Sys.App a) {
        String own = extra("icons", a.key);
        if (own != null) return own;
        String g = glyphFor(a.pkg);
        if (g == null) g = glyphFor(a.label);
        return g != null ? g : "own";
    }

    void glyph(Sys.App a, float cx, float cy, float size, int c) {
        String n = look(a);
        Sys.Face f = n.equals("own") ? s.art(a) : null;
        if (Icons.ALL.containsKey(n)) icon(n, cx, cy, size, c);
        else if (f != null) face(f, cx, cy, size, c);
        else txC(letters(label(a)), cx, cy - size / 2, size, Ink.PIXEL, size * 0.72f, c);
    }

    static String letters(String label) {
        String[] w = label.trim().split("\\s+");
        String r = w.length > 1 && w[0].length() > 0 && w[1].length() > 0 && Character.isLetterOrDigit(w[1].charAt(0))
                ? w[0].substring(0, 1) + w[1].substring(0, 1)
                : label.substring(0, Math.min(2, label.length()));
        return caps(r);
    }

    // ------------------------------------------------------------ dates

    static final String[] DAYS = {"Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"};
    static final String[] MONTHS = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};

    static Calendar cal(long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        return c;
    }

    static String hm(long t) {
        Calendar c = cal(t);
        return String.format(Locale.ROOT, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    static String span(int minutes) {
        return minutes < 60 ? minutes + "m" : minutes / 60 + "h " + minutes % 60 + "m";
    }

    static boolean sameDay(long a, long b) {
        Calendar p = cal(a), q = cal(b);
        return p.get(Calendar.YEAR) == q.get(Calendar.YEAR) && p.get(Calendar.DAY_OF_YEAR) == q.get(Calendar.DAY_OF_YEAR);
    }

    static String weekday(long t) {
        return DAYS[cal(t).get(Calendar.DAY_OF_WEEK) - 1];
    }

    String dayName(long t) {
        if (sameDay(t, s.now())) return "Today";
        Calendar y = cal(s.now());
        y.add(Calendar.DAY_OF_YEAR, -1);
        if (sameDay(t, y.getTimeInMillis())) return "Yesterday";
        Calendar b = cal(t);
        return weekday(t) + " " + b.get(Calendar.DAY_OF_MONTH) + " " + MONTHS[b.get(Calendar.MONTH)];
    }

    // ------------------------------------------------------------ parts that pages share

    /** Back arrow and page name. Returns where the page starts. */
    float title(String t) {
        float y = top - 8;
        icon("back", PAD + 6, y + 16, 13, F);
        tx(t, PAD + 24, y, 32, Ink.BOLD, 17, F);
        hit(0, y - 8, PAD + 40 + g.width(t, Ink.BOLD, 17), 48, BACK, 0);
        return y + 42;
    }

    /** A thin line with a word at each end. Returns its top. */
    float bottom(String l, int la, Object lo, String r, int ra, Object ro) {
        float y = H - foot - 42;
        g.fill(F, PAD, y, W - 2 * PAD, 1.5f);
        if (l != null) {
            tx(caps(l), PAD + 2, y + 2, 40, Ink.PIXEL, LABEL, F);
            hit(0, y, 120, H - y, la, lo);
        }
        if (r != null) {
            txR(caps(r), W - PAD - 2, y + 2, 40, Ink.PIXEL, LABEL, F);
            hit(W - 120, y, 120, H - y, ra, ro);
        }
        return y;
    }

    void openSheet(String title, String sub, String[] items, String[] icons, int act, Object... args) {
        sheet = new Sheet();
        sheet.title = title;
        sheet.sub = sub;
        sheet.items = items;
        sheet.icons = icons;
        sheet.act = act;
        sheet.args = args;
    }

    void drawSheet() {
        Sheet q = sheet;
        hits.clear();
        hit(0, 0, W, H, SHEET_OFF, 0);
        g.fill(G & 0xffffff | 0xb8000000, 0, 0, W, H);
        float head = q.sub == null ? 44 : 60, h = head + q.items.length * 42 + 8, y = H - foot - h - 4;
        g.fill(G, PAD - 5, y - 3, W - 2 * PAD + 10, h + 6);
        box(PAD + 2, y + 2, W - 2 * PAD - 4, h - 4, F);
        hit(PAD, y, W - 2 * PAD, h, NOTHING, 0);
        tx(fit(q.title, W - 2 * PAD - 32, Ink.BOLD, 15), PAD + 16, y + 8, 34, Ink.BOLD, 15, F);
        if (q.sub != null) tx(q.sub, PAD + 16, y + 35, 18, Ink.MONO, SMALL, D);
        for (int i = 0; i < q.items.length; i++) {
            float ry = y + head + i * 42;
            dots(PAD + 16, ry, W - 2 * PAD - 32);
            if (q.icons != null) icon(q.icons[i], PAD + 24, ry + 22, 15, F);
            tx(q.items[i], PAD + (q.icons == null ? 16 : 44), ry + 1, 42, Ink.MONO, BODY, F);
            hit(PAD, ry, W - 2 * PAD, 42, SHEET_PICK, i);
        }
    }

    void rail(float y, float h) {
        float u = h / 27;
        for (int i = 0; i < 27; i++) {
            char c = i == 26 ? '#' : (char) ('A' + i);
            txC(String.valueOf(c), W - 15, y + i * u, u, Ink.PIXEL, LABEL, railAt.containsKey(c) ? F : L);
            hit(W - 34, y + i * u, 34, u, RAIL, c);
        }
    }

    void search(float y, String what) {
        box(PAD + 2, y + 2, W - 2 * PAD - 4, 38, F);
        icon(screen == RENAME ? "pen" : "search", PAD + 18, y + 21, 14, F);
        String t = query.length() > 0 ? query : what;
        tx(t, PAD + 34, y, 42, Ink.MONO, BODY, query.length() > 0 ? F : D);
        if (searching || screen == RENAME) g.fill(F, PAD + 35 + (query.length() > 0 ? g.width(query, Ink.MONO, BODY) : 0), y + 13, 1.5f, 16);
        hit(PAD, y, W - 2 * PAD, 42, searching || screen == RENAME ? NOTHING : SEARCH, 0);
    }

    /** Letters or digits, with a space bar when asked. Returns its top. */
    float keyboard(float bottom, boolean space) {
        String[] rows = numbers ? new String[]{"1234567890", "-&.,'()+!", "@#:/?_*"} : new String[]{"qwertyuiop", "asdfghjkl", "zxcvbnm"};
        // Small, mid or tall keys.
        int tall = Math.max(0, Math.min(2, num("kb", 1)));
        float u = (W - 2 * PAD + 4) / 10, v = 44 + tall * 8, y = bottom - (space ? 4 : 3) * v, t = 13 + tall * 1.5f;
        for (int r = 0; r < 3; r++) {
            float x = PAD - 2 + (r == 1 ? u / 2 : r == 2 ? u * 1.5f : 0);
            for (int i = 0; i < rows[r].length(); i++)
                key(x + i * u, y + r * v, u, v - 2, rows[r].substring(i, i + 1), null, false, L, t, TYPE, rows[r].substring(i, i + 1));
        }
        key(PAD - 2, y + 2 * v, u * 1.5f, v - 2, numbers ? "abc" : "123", null, false, L, LABEL, NUMBERS, 0);
        key(PAD - 2 + 8.5f * u, y + 2 * v, u * 1.5f, v - 2, "", "del", false, L, t, DEL, 0);
        if (space) key(PAD - 2 + u * 2, y + 3 * v, u * 6, v - 2, "Space", null, false, L, LABEL, TYPE, " ");
        return y;
    }
}
