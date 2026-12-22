package com.prasannar.lcdhome;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * The launcher itself: home, all apps, notifications, tiles and the focus lock. Plain Java, no Android.
 * Pen draws, Nav handles touch and choices, PhonePages, SettingsPages and LockPage hold the other screens.
 * Each draw() lays the page out again and records where taps land.
 */
final class Ui extends LockPage {
    private final Random random = new Random();
    private Sys.App gateApp;
    private String code = "", typed = "";
    private boolean wrong;

    Ui(Sys s) {
        super(s);
    }

    // ------------------------------------------------------------ what taps do

    @Override
    void perform(int act, Object arg) {
        int n = arg instanceof Integer ? (Integer) arg : 0;
        switch (act) {
            case GO: go(n); break;
            case BACK: back(); break;
            case LAUNCH: launch((Sys.App) arg); break;
            case MENU: appMenu((Sys.App) arg); break;
            case APP_DO: appDo(n); break;
            case SHEET_OFF: sheet = null; break;
            case SHEET_PICK:
                Sheet q = sheet;
                sheet = null;
                if (q != null) perform(q.act, q.args[n]);
                break;
            case RAIL: jump((Character) arg); break;
            case SEARCH: searching = true; scroll = 0; open = ""; break;
            case SEARCH_PEOPLE: if (screen != PEOPLE) go(PEOPLE); searching = true; scroll = 0; open = ""; break;
            case SEARCH_OFF: stopSearch(); break;
            case TYPE: type((String) arg); break;
            case DEL: if (query.length() > 0) query = query.substring(0, query.length() - 1); scroll = 0; open = ""; break;
            case NUMBERS: numbers = !numbers; break;
            case FIRST:
                if (screen == PEOPLE) firstPerson();
                else if (!found().isEmpty()) launch(found().get(0));
                break;
            case NOTE: s.openNote((Sys.Note) arg); break;
            case NOTE_ACT: noteAct((Sys.Note) ((Object[]) arg)[0], (Integer) ((Object[]) arg)[1]); break;
            case NOTE_CODE: s.copyCode((String) arg); break;
            case SEND:
                String r = replyText.trim();
                if (r.length() == 0 || replyTo == null) break;
                s.reply(replyTo, replyAction, r);
                back();
                break;
            case SIM: s.setPref("sim", String.valueOf((num("sim", 0) + 1) % (s.sims().size() + 1))); break;
            case SETUP_SHEET: setupSheet(); break;
            case SETUP: if (n == 0) s.saveSetup(); else s.loadSetup(); break;
            case NOTE_X: s.dismiss((Sys.Note) arg); break;
            case CLEAR: s.clearNotes(); scroll = 0; break;
            case TILE: s.tapTile(n); break;
            case BRIGHT: if (s.has(Sys.A_WRITE)) s.setBright(n); else s.ask(Sys.A_WRITE); break;
            case SOUND: s.setSound(n); break;
            case MEDIA: s.mediaCmd(n); break;
            case ASK: s.ask(n); break;
            case OPEN: s.open(n); break;
            case TINT: s.setPref("tint", String.valueOf(n)); s.lockChanged(); break;
            case THEME: s.setPref("theme", String.valueOf(n)); break;
            case CONTRAST: s.setPref("contrast", String.valueOf(n)); s.lockChanged(); break;
            case FLIP:
                s.setPref((String) arg, on((String) arg) ? "0" : "1");
                if (((String) arg).startsWith("cal.")) s.reloadCalendar();
                if (arg.equals("lines") || arg.equals("cal.allday")) s.lockChanged();
                break;
            case CAL_RANGE: s.setPref("cal.range", String.valueOf(n)); s.reloadCalendar(); break;
            case LOCK_SET: s.setPref(((String[]) arg)[0], ((String[]) arg)[1]); s.lockChanged(); break;
            case LOCK_ON: s.lockApply(n == 1); break;
            case LOCK_PHOTO: s.pickPhoto(); break;
            case SET:
                s.setPref(((String[]) arg)[0], ((String[]) arg)[1]);
                if (((String[]) arg)[0].equals("black")) s.lockChanged();
                if (((String[]) arg)[0].equals("dtlock")) s.lockAdmin(((String[]) arg)[1].equals("1"));
                break;
            case UNLOCK: setLocked((Sys.App) arg, false); break;
            case RANGE: s.setPref("range", String.valueOf(n)); scroll = 0; s.loadStats(n); break;
            case SLOT: slotSheet(n); break;
            case SLOT_SET: s.setPref(SLOTS[((int[]) arg)[0]], String.valueOf(((int[]) arg)[1])); break;
            case MOVE: movePin(n); break;
            case UNLIST: unlist((String) ((Object[]) arg)[0], (Sys.App) ((Object[]) arg)[1]); break;
            case ICON_SET: setExtra("icons", menuApp.key, (String) arg); back(); break;
            case NAME_SAVE:
                String t = query.trim();
                setExtra("names", menuApp.key, t.length() == 0 || t.equals(menuApp.label) ? null : t);
                back();
                break;
            case NAME_RESET: setExtra("names", menuApp.key, null); back(); break;
            case DIGIT: digit(n); break;
            case EXPAND: String id = ((String[]) arg)[0]; open = open.equals(id) ? "" : id; break;
            case DIAL: s.dial((String) arg); break;
            case MESSAGE: s.message((String) arg); break;
            case COPY: s.copy((String) arg); break;
            case SAVE_NUMBER: s.saveNumber((String) arg); break;
            case KEY: if (screen == CALL) s.tone(((String) arg).charAt(0)); else if (typedNumber.length() < 30) typedNumber += arg; break;
            case KEY_PLUS: typedNumber += "+"; break;
            case KEY_DEL: if (typedNumber.length() > 0) typedNumber = typedNumber.substring(0, typedNumber.length() - 1); break;
            case KEY_CLEAR: typedNumber = ""; break;
            case DIAL_TYPED: dialTyped(); break;
            case CMD: command(n); break;
            case SMS_SHEET: smsSheet(); break;
            case SMS_NO: s.declineWith((String) arg); break;
            case MORE_SHEET: moreSheet(); break;
            case PAD_KEY: pad = !pad; break;
            case PICK: s.pickSim(n); break;
            default: break;
        }
    }

    private void type(String c) {
        // Names start each word with a capital.
        if (screen == RENAME && (query.length() == 0 || query.endsWith(" "))) c = caps(c);
        if (query.length() < 24 && !(c.equals(" ") && query.length() == 0)) query += c;
        scroll = 0;
        open = "";
    }

    private void launch(Sys.App a) {
        if (locked(a)) {
            go(GATE);
            gateApp = a;
            newCode();
            wrong = false;
        } else {
            go(HOME);
            s.launch(a);
        }
    }

    private void newCode() {
        typed = "";
        code = String.format(Locale.ROOT, "%06d", random.nextInt(1000000));
    }

    private void digit(int n) {
        if (n == 10) typed = "";
        else if (n == 11) typed = typed.length() > 0 ? typed.substring(0, typed.length() - 1) : "";
        else if (typed.length() < 6) typed += n;
        wrong = false;
        if (typed.length() < 6) return;
        if (typed.equals(code)) {
            Sys.App a = gateApp;
            go(HOME);
            s.launch(a);
        } else {
            newCode();
            wrong = true;
        }
    }

    private void appMenu(Sys.App a) {
        menuApp = a;
        boolean pin = set("pins").contains(a.key), lock = locked(a);
        String first = pin ? "Remove from Home" : set("pins").size() >= MAX_PINS ? "Home is full" : "Add to Home";
        ArrayList<String> t = new ArrayList<String>(), ic = new ArrayList<String>();
        ArrayList<Object> does = new ArrayList<Object>();
        if (lock) {
            t.add("Turn off app lock");
            ic.add("lock");
            does.add(4);
        } else for (String k : s.shortcuts(a)) {
            // A locked app must not open through a side door, so only the others show these.
            t.add(fit(k, W - 2 * PAD - 70, Ink.MONO, BODY));
            ic.add("bolt");
            does.add(100 + does.size());
        }
        String[] own = {first, "Change icon", "Rename", "Hide", lock ? null : "Turn on app lock", "App info", "Uninstall"};
        for (int i = 0; i < own.length; i++) {
            if (own[i] == null) continue;
            t.add(own[i]);
            ic.add(new String[]{"home", "star", "pen", "moon", "lock", "gear", "x"}[i]);
            does.add(i);
        }
        openSheet(label(a), null, t.toArray(new String[0]), ic.toArray(new String[0]), APP_DO, does.toArray());
    }

    private void appDo(int i) {
        Sys.App a = menuApp;
        if (a == null) return;
        if (i >= 100) s.openShortcut(a, i - 100);
        else if (i == 1) go(ICONS);
        else if (i == 2) {
            go(RENAME);
            numbers = false;
            query = label(a);
        } else if (i == 5) s.appInfo(a);
        else if (i == 6) s.uninstall(a);
        else if (i == 4) setLocked(a, !locked(a));
        else {
            String key = i == 0 ? "pins" : "hidden";
            ArrayList<String> v = set(key);
            if (!v.remove(a.key) && (i != 0 || v.size() < MAX_PINS)) v.add(a.key);
            save(key, v);
            if (i == 3) {
                ArrayList<String> p = set("pins");
                if (p.remove(a.key)) save("pins", p);
            }
        }
    }

    private void noteAct(Sys.Note n, int i) {
        if (i >= n.replies.length || !n.replies[i]) {
            s.noteAction(n, i);
            return;
        }
        go(REPLY);
        replyTo = n;
        replyAction = i;
        replyText = "";
    }

    private void movePin(int to) {
        ArrayList<String> v = set("pins");
        if (moveFrom >= 0 && moveFrom != to && moveFrom < v.size() && to < v.size()) {
            v.add(to, v.remove(moveFrom));
            save("pins", v);
        }
        moveFrom = to;
    }

    private void unlist(String list, Sys.App a) {
        if (list.equals("names")) {
            menuApp = a;
            appDo(2);
            return;
        }
        ArrayList<String> v = set(list);
        v.remove(a.key);
        save(list, v);
    }

    // ------------------------------------------------------------ screen reader

    /** What a screen reader says for a tap area. Empty when it should be skipped. */
    String spoken(Hit h) {
        int n = h.arg instanceof Integer ? (Integer) h.arg : 0;
        switch (h.act) {
            case NOTHING: return "";
            case BACK: return "Back";
            case TILE: return (tileName(n).equals(TILE_NAME[n]) ? "" : TILE_NAME[n] + ", ") + tileName(n) + (n == Sys.T_RING || n == Sys.T_VOLUME ? "" : s.tileOn(n) ? ", on" : ", off");
            case BRIGHT: return "Brightness " + n + " of 12";
            case SOUND: return "Music volume " + n + " of 12";
            case CONTRAST: return "Contrast " + n + " of 7";
            case SHEET_OFF: return "Close menu";
            case RAIL: return "Jump to " + h.arg;
            case MENU: return label((Sys.App) h.arg);
            case LAUNCH: return label((Sys.App) h.arg) + (locked((Sys.App) h.arg) ? ", locked" : "");
            case UNLOCK: return "Turn off app lock for " + label((Sys.App) h.arg);
            case ICON_SET: return h.arg.equals("own") ? "The app's own icon" : h.arg.equals("letters") ? "Letters" : "Icon, " + h.arg;
            case MOVE: return "Move, place " + (n + 1);
            case DIAL: return "Call " + h.arg;
            case MESSAGE: return "Message " + h.arg;
            case COPY: return "Copy number";
            case SAVE_NUMBER: return "Save number";
            case SIM: return "Call with, " + under(h);
            case NOTE_X: return "Dismiss, " + ((Sys.Note) h.arg).title;
            case DEL: return "Delete";
            case SEARCH_PEOPLE: return "Search contacts";
            default:
                String t = under(h);
                // A row that has almost scrolled away has no text left to read.
                return t.length() > 0 ? t : h.h < 30 ? "" : h.act == DIAL_TYPED ? "Call" : "Button";
        }
    }

    /** The texts drawn inside a tap area, in reading order. An icon only speaks when there is no text beside it. */
    private String under(Hit h) {
        StringBuilder b = new StringBuilder(), icons = new StringBuilder();
        for (Object[] t : said) {
            if (!h.has((Float) t[1], (Float) t[2])) continue;
            StringBuilder to = (Boolean) t[3] ? icons : b;
            if (to.length() > 0) to.append(", ");
            to.append(t[0]);
        }
        return b.length() > 0 ? b.toString() : icons.toString();
    }

    // ------------------------------------------------------------ colours

    int ground() {
        palette();
        return G;
    }

    boolean light() {
        int t = num("theme", 0);
        if (t < 2) return t == 1;
        int h = cal(s.now()).get(Calendar.HOUR_OF_DAY);
        return h >= 6 && h < 18;
    }

    private void palette() {
        black = num("black", 0) == 1;
        colours(num("tint", 0), light(), num("contrast", 4));
    }

    // ------------------------------------------------------------ drawing

    void draw(Ink ink) {
        g = ink;
        hits.clear();
        said.clear();
        field = null;
        clipped = false;
        maxScroll = 0;
        palette();
        g.fill(G, 0, 0, W, H);
        switch (screen) {
            case APPS: apps(); break;
            case SHADE: shade(); break;
            case QUICK: quick(); break;
            case SETTINGS: settings(); break;
            case GATE: gate(); break;
            case RECENT: recent(); break;
            case KEYPAD: keypad(); break;
            case PEOPLE: people(); break;
            case CALL: call(); break;
            case INSIGHTS: insights(); break;
            case WIDGETS: widgets(); break;
            case PERMS: perms(); break;
            case LOCK: lockPage(); break;
            case REPLY: reply(); break;
            case FEEL: feel(); break;
            case APPSET: appSettings(); break;
            case PINS: pins(); break;
            case HIDDEN: appList("Hidden", "hidden", "No hidden apps. Hold an app and choose Hide.", "Tap an app to show it again."); break;
            case RENAMED: appList("Renamed", "names", "No renamed apps. Hold an app and choose Rename.", "Tap an app to change its name."); break;
            case LOCKED: lockList(); break;
            case GRID: gridPage(); break;
            case RENAME: rename(); break;
            case ICONS: icons(); break;
            default: home();
        }
        scroll = clamp(scroll);
        if (on("strip")) strip();
        if (fade > 0) g.fill(G & 0xffffff | (int) (fade * 220) << 24, 0, 0, W, H);
        if (sheet != null) {
            said.clear();
            drawSheet();
        }
        if (on("lines")) {
            g.lines(light() ? 0x10000000 : 0x26000000, 0, 0, W, H);
        }
        if (pressed != null && !dragging && pressed.act != KEY && pressed.act != NOTHING && pressed.act != SHEET_OFF)
            g.fill(F & 0xffffff | 0x26000000, pressed.x, pressed.y, pressed.w, pressed.h);
    }

    /** Signal, network and battery. The phone's status bar is hidden, so this takes its place beside the camera hole. */
    private void strip() {
        boolean home = screen == HOME, plane = s.tileOn(Sys.T_PLANE);
        float y = 8, x = W - PAD;
        lab(home ? plane ? "Plane mode" : s.network() : hm(s.now()), PAD + 1, y, D);
        boolean shown = false;
        for (int i = 0; i < 3; i++) if (num(SLOTS[i], i) == 1) shown = true;
        if (!home || !shown) {
            String b = s.battery() + "%" + (s.charging() ? "+" : "");
            labR(b, x, y, D);
            x -= g.width(b, Ink.PIXEL, LABEL) + 9;
        }
        if (plane) icon("plane", x - 6, y + 8, 12, D);
        else {
            int n = s.signal();
            for (int i = 0; i < 4; i++) g.fill(i < n ? F : L, x - 14 + i * 4, y + 10.5f - i * 2.2f, 2.6f, 3 + i * 2.2f);
            if (s.onWifi()) icon("wifi", x - 26, y + 8, 12, D);
        }
    }

    // ------------------------------------------------------------ home

    private void home() {
        Calendar now = cal(s.now());
        float y = top - 10;
        String date = weekday(s.now()) + " " + now.get(Calendar.DAY_OF_MONTH) + " " + MONTHS[now.get(Calendar.MONTH)];
        float w = g.width(date, Ink.BOLD, 14) + 22;
        full(PAD + 1.5f, y + 1.5f, w, 25, F);
        tx(date, PAD + 12.5f, y + 1.5f, 25, Ink.BOLD, 14, G);
        hit(PAD, y - 6, w, 40, OPEN, Sys.P_CALENDAR);
        txR(hm(s.now()), W - PAD, y, 28, Ink.DOTS, 27, F);
        hit(W - 110, y - 6, 110, 40, OPEN, Sys.P_CLOCK);
        y += 40;

        stats(y);
        y += 60;

        boolean c = on("w.cal"), x = on("w.wx");
        boolean small = num("w.wxsize", 0) == 1;
        float ch = 134, xh = small ? 58 : 160, h = (c ? ch : 0) + (x ? xh : 0) + (c && x ? 4 : 0);
        if (c || x) {
            box(PAD + 1.5f, y + 1.5f, W - 2 * PAD - 3, h, F);
            boolean first = on("w.first");
            float cy = y + (x && !first ? xh + 4 : 0), xy = y + (c && first ? ch + 4 : 0);
            if (c) agenda(cy);
            if (x && small) weatherRow(xy);
            else if (x) weather(xy);
            if (c && x) dots(PAD + 11, y + (first ? ch : xh) + 2, W - 2 * PAD - 22);
            y += h + 16;
        }
        grid(y, bottomBar() - 4, true);
    }

    private void stats(float y) {
        float u = (W - 2 * PAD) / 3;
        box(PAD + 1.5f, y + 1.5f, W - 2 * PAD - 3, 45, F);
        for (int i = 0; i < 3; i++) {
            int k = num(SLOTS[i], i);
            float mid = PAD + (i + 0.5f) * u;
            if (i > 0) dotsDown(PAD + i * u, y + 4, 41);
            if (k == 6) continue;
            boolean usage = k == 0 || k == 2 || k == 3, has = !usage || s.has(Sys.A_USAGE);
            String v;
            switch (k) {
                case 0: v = String.valueOf(s.unlocks()); break;
                case 1: v = s.battery() + "%" + (s.charging() ? "+" : ""); break;
                case 2: v = span(s.screenMinutes()); break;
                case 3: v = span(s.restMinutes()); break;
                case 4: v = String.valueOf(s.noteCount()); break;
                default: v = s.alarm() > 0 ? hm(s.alarm()) : "None";
            }
            String name = k == 3 ? "Break" : k == 4 ? "Alerts" : k == 5 ? "Alarm" : STAT[k];
            labC(name, mid, y + 6, D);
            txC(has ? v : "Allow", mid, y + 22, 20, Ink.BOLD, 14, F);
            if (k == 1) hit(PAD + i * u, y, u, 48, OPEN, Sys.P_BATTERY);
            else if (k == 5) hit(PAD + i * u, y, u, 48, OPEN, Sys.P_CLOCK);
            else hit(PAD + i * u, y, u, 48, GO, INSIGHTS);
        }
    }

    private void agenda(float y) {
        boolean week = num("cal.range", 0) == 1;
        lab(week ? "Next 7 days" : "Today", PAD + 12, y + 9, D);
        float x = PAD + 12;
        if (!s.has(Sys.A_CAL)) {
            tx("Show my calendar here", x, y + 28, 26, Ink.MONO, BODY, F);
            icon("plus", W - PAD - 20, y + 41, 13, F);
            hit(PAD, y, W - 2 * PAD, 60, ASK, Sys.A_CAL);
            return;
        }
        List<Sys.Event> e = s.events();
        if (e.isEmpty()) tx("Nothing planned", x, y + 28, 26, Ink.MONO, BODY, D);
        for (int i = 0; i < Math.min(4, e.size()); i++) {
            Sys.Event v = e.get(i);
            float ry = y + 27 + i * 26;
            boolean today = sameDay(v.begin, s.now()) || v.begin < s.now();
            String when = v.allDay ? today ? "All day" : weekday(v.begin) : today ? hm(v.begin) : weekday(v.begin) + " " + cal(v.begin).get(Calendar.HOUR_OF_DAY) + "h";
            if (i == 3 && e.size() > 4) {
                tx("+" + (e.size() - 3) + " more", x, ry, 26, Ink.MONO, SMALL, D);
                break;
            }
            tx(when, x, ry, 26, Ink.MONO, TINY, D);
            tx(fit(v.title, W - 2 * PAD - 80, Ink.MONO, BODY), x + 54, ry, 26, Ink.MONO, BODY, F);
        }
        hit(PAD, y, W - 2 * PAD, 134, OPEN, Sys.P_CALENDAR);
    }

    static String sky(int code) {
        if (code <= 1) return "sun";
        if (code <= 3) return "cloud";
        return code == 45 || code == 48 ? "fog" : "rain";
    }

    static String skyWord(int code) {
        if (code <= 1) return "Clear";
        if (code <= 3) return "Cloudy";
        if (code == 45 || code == 48) return "Fog";
        if (code <= 57) return "Drizzle";
        if (code >= 71 && code <= 77 || code == 85 || code == 86) return "Snow";
        return code >= 95 ? "Storm" : "Rain";
    }

    private void weather(float y) {
        lab("Weather", PAD + 12, y + 9, D);
        List<Sys.Day> d = s.weather();
        if (d.isEmpty()) tx("No forecast yet", PAD + 12, y + 28, 26, Ink.MONO, BODY, D);
        for (int i = 0; i < Math.min(5, d.size()); i++) {
            Sys.Day v = d.get(i);
            float ry = y + 27 + i * 26;
            tx(sameDay(v.date, s.now()) ? "Today" : weekday(v.date), PAD + 12, ry, 26, Ink.MONO, SMALL, D);
            tx(skyWord(v.code), PAD + 66, ry, 26, Ink.MONO, BODY, F);
            icon(sky(v.code), W - PAD - 92, ry + 13, 13, F);
            txR(v.hi + "°", W - PAD - 42, ry, 26, Ink.BOLD, BODY, F);
            txR(v.lo + "°", W - PAD - 10, ry, 26, Ink.MONO, SMALL, D);
        }
    }

    /** Five days in one row. */
    private void weatherRow(float y) {
        List<Sys.Day> d = s.weather();
        if (d.isEmpty()) tx("No forecast yet", PAD + 12, y + 16, 26, Ink.MONO, BODY, D);
        int n = Math.min(5, d.size());
        float u = (W - 2 * PAD - 12) / Math.max(1, n);
        for (int i = 0; i < n; i++) {
            Sys.Day v = d.get(i);
            float mid = PAD + 6 + (i + 0.5f) * u;
            boolean today = sameDay(v.date, s.now());
            txC(today ? "Today" : weekday(v.date), mid, y + 10, 16, Ink.MONO, TINY, D);
            icon(sky(v.code), mid - 14, y + 38, 14, F);
            tx(v.hi + "\u00b0", mid, y + 28, 20, today ? Ink.BOLD : Ink.MONO, BODY, F);
        }
    }

    /** The apps on Home. Returns where it ends. */
    private float grid(float y, float end, boolean live) {
        List<Sys.App> a = pinned();
        if (a.isEmpty()) {
            txC(s.apps().isEmpty() ? "Loading apps" : "Hold an app in Apps to add it", W / 2, y + 40, 20, Ink.MONO, BODY, D);
            return y + 70;
        }
        int cols = Math.max(3, Math.min(5, num("grid.cols", 4))), size = Math.max(0, Math.min(2, num("grid.size", 1))), rows = (a.size() + cols - 1) / cols;
        float big = new float[]{25, 32, 42}[size], font = new float[]{9.6f, TINY, 12}[size];
        float u = (W - 2 * PAD) / cols, cell = Math.min(big + 36, (end - y) / rows);
        big = Math.min(big, cell - 28);
        for (int i = 0; i < a.size(); i++) {
            Sys.App p = a.get(i);
            float cx = PAD + u * (i % cols + 0.5f), cy = y + cell * (i / cols);
            if (!seen(cy, cell)) continue;
            boolean lock = locked(p);
            glyph(p, cx, cy + 4 + big / 2, big, F);
            if (lock) icon("lock", cx + big / 2 + 9, cy + 8, 9, D);
            txC(fit(label(p), u - 4, Ink.MONO, font), cx, cy + 10 + big, 16, Ink.MONO, font, F);
            if (!live) continue;
            boolean ours = s.has(Sys.A_PHONE) && "phone".equals(glyphFor(p.pkg)) && !lock;
            hit(cx - u / 2, cy - 2, u, cell, ours ? GO : LAUNCH, ours ? KEYPAD : p);
            if (!ours) hits.get(hits.size() - 1).hold = MENU;
        }
        return y + rows * cell;
    }

    @Override
    float sample(float y) {
        return grid(y, 1e6f, false);
    }

    /** Settings and Apps, with music or the running call between them. */
    private float bottomBar() {
        float y = bottom("Settings", GO, SETTINGS, "Apps", GO, APPS);
        Sys.Talk t = s.talk();
        Sys.Media m = s.media();
        if (t != null && t.state != Sys.Talk.ENDED) {
            full(W / 2 - 48, y + 9, 96, 27, F);
            icon("phone", W / 2 - 32, y + 22, 13, G);
            tx(t.since > 0 ? clock(s.now() - t.since) : "Call", W / 2 - 16, y + 9, 27, Ink.PIXEL, LABEL, G);
            hit(W / 2 - 60, y, 120, 44, CMD, Sys.C_SHOW);
        } else if (m != null) media(m, W / 2, y + 22);
        return y;
    }

    private void media(Sys.Media m, float cx, float cy) {
        String[] ic = {"prev", m.playing ? "pause" : "play", "next"};
        for (int i = 0; i < 3; i++) {
            float x = cx + (i - 1) * 42;
            icon(ic[i], x, cy, 15, F);
            hit(x - 21, cy - 21, 42, 42, MEDIA, i - 1);
        }
    }

    // ------------------------------------------------------------ all apps

    private void apps() {
        float y = title("Apps"), end;
        List<Sys.App> list = searching ? found() : shown();
        if (searching) {
            end = keyboard(bottom("Close", SEARCH_OFF, 0, "Open", FIRST, 0) - 10, false) - 48;
            search(end, "Search apps");
        } else {
            end = H - foot - 46;
            search(end, "Search all " + shown().size() + " apps");
        }
        end -= 8;
        float h = end - y;
        clip(0, y, searching ? W : W - 34, h);
        float at = y - scroll;
        railAt.clear();
        // Anything that does not start with a letter goes last, under #.
        for (int round = 0; round < (searching ? 1 : 2); round++) {
            for (int i = 0; i < list.size(); i++) {
                Sys.App a = list.get(i);
                String name = label(a);
                char c = initial(name);
                if (!searching && (c == '#') != (round == 1)) continue;
                if (!railAt.containsKey(c)) railAt.put(c, at - y + scroll);
                if (seen(at, 40)) {
                    if (searching && i == 0 && query.length() > 0) g.fill(P, 0, at, W, 40);
                    String t = fit(name, W - 100, Ink.MONO, 15);
                    tx(t, PAD + 2, at, 40, Ink.MONO, 15, F);
                    if (locked(a)) icon("lock", PAD + 16 + g.width(t, Ink.MONO, 15), at + 20, 10, D);
                    hit(0, at, W, 40, LAUNCH, a).hold = MENU;
                }
                at += 40;
            }
        }
        if (list.isEmpty()) tx(s.apps().isEmpty() ? "Loading apps" : "No app found", PAD + 2, at, 40, Ink.MONO, BODY, D);
        maxScroll = at + scroll - end;
        unclip();
        if (!searching) rail(y, h);
    }

    // ------------------------------------------------------------ focus lock

    private void gate() {
        float y = top + 10;
        glyph(gateApp, W / 2, y + 18, 34, F);
        txC(fit(label(gateApp), W - 60, Ink.BOLD, 17), W / 2, y + 44, 26, Ink.BOLD, 17, F);
        float pitch = Math.min(60, (H - 420) / 4), k = H - foot - 58 - 4 * pitch, mid = (y + 80 + k) / 2;
        labC(wrong ? "Wrong. Try this one" : "Type this code", W / 2, mid - 62, D);
        full(W / 2 - 104, mid - 38, 208, 44, F);
        for (int i = 0; i < 6; i++) {
            float cx = W / 2 + (i - 2.5f) * 32;
            txC(code.substring(i, i + 1), cx, mid - 38, 44, Ink.DOTS, 34, G);
            if (i < typed.length()) txC(typed.substring(i, i + 1), cx, mid + 12, 28, Ink.PIXEL, 17, F);
            g.fill(i < typed.length() ? F : L, cx - 12, mid + 42, 24, 2);
        }
        float u = (W - 2 * PAD - 12) / 3;
        String[] t = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "Clear", "0", ""};
        for (int i = 0; i < 12; i++)
            key(PAD + i % 3 * (u + 6), k + i / 3 * pitch, u, pitch - 6, t[i], i == 11 ? "del" : null, false, L, i == 9 ? LABEL : 17, DIGIT,
                    i < 9 ? i + 1 : i == 9 ? 10 : i == 10 ? 0 : 11);
        bottom("Not now", GO, HOME, null, 0, null);
    }

    // ------------------------------------------------------------ notifications and tiles

    private static final String[] TILE_ICON = {"wifi", "data", "bt", "moon", "torch", "rotate", "plane", "hotspot", "pin", "saver", "bell", "speaker"};
    private static final String[] TILE_NAME = {"Wi-Fi", "Data", "Bluetooth", "Quiet", "Torch", "Rotate", "Plane", "Hotspot", "Location", "Saver", "Ring", "Volume"};
    /** These open a page of the phone, because Android does not let other apps switch them. */
    private static final boolean[] STOCK = {true, true, true, false, false, false, true, true, true, true, false, true};

    private String tileName(int i) {
        if (i == Sys.T_RING || i == Sys.T_DATA && s.tileOn(i)) return s.tileWord(i);
        return i == Sys.T_WIFI && s.onWifi() && s.wifiName() != null ? s.wifiName() : TILE_NAME[i];
    }

    private void slider(String ic, float y, int value, int act) {
        icon(ic, PAD + 9, y + 18, 15, F);
        float x = PAD + 28, u = (W - PAD - x) / 12;
        for (int i = 0; i < 12; i++) {
            g.fill(i < value ? F : L, x + i * u + 1.5f, y + 11, u - 3, 14);
            hit(x + i * u, y, u, 36, act, i + 1);
        }
    }

    private void shade() {
        float y = top - 8, u = (W - 2 * PAD - 3) / 6;
        box(PAD + 1.5f, y + 1.5f, W - 2 * PAD - 3, 42, F);
        for (int i = 0; i < 6; i++) {
            float x = PAD + 1.5f + i * u;
            boolean on = s.tileOn(i);
            if (on) g.fill(F, x + 2, y + 3.5f, u - 4, 38);
            else if (i > 0 && !s.tileOn(i - 1)) dotsDown(x, y + 5, 35);
            icon(TILE_ICON[i], x + u / 2, y + 22.5f, 19, on ? G : F);
            hit(x, y, u, 46, TILE, i);
        }
        slider("sun", y + 52, s.bright(), BRIGHT);
        y += 96;
        float end = bottom("Clear", CLEAR, 0, "All tiles", GO, QUICK) - 6, m = (y + end) / 2;
        if (!s.has(Sys.A_NOTES)) {
            icon("bell", W / 2, m - 70, 36, F);
            txC("Let LCD Home read notifications", W / 2, m - 34, 20, Ink.MONO, BODY, F);
            txC("They stay on this phone", W / 2, m - 14, 20, Ink.MONO, SMALL, D);
            key(W / 2 - 66, m + 18, 132, 44, "Allow", null, true, F, LABEL, ASK, Sys.A_NOTES);
            return;
        }
        List<Sys.Note> all = s.notes();
        if (all.isEmpty()) {
            txC("All clear", W / 2, m - 10, 20, Ink.MONO, BODY, D);
            return;
        }
        clip(0, y, W, end - y);
        float at = y - scroll;
        for (int p = 0; p < 2; p++) {
            boolean head = false;
            for (Sys.Note n : all) {
                if (n.person != (p == 0)) continue;
                if (!head) {
                    lab(p == 0 ? "People" : "Alerts", PAD + 1, at + 4, D);
                    at += 24;
                    head = true;
                } else dots(PAD + 1, at, W - 2 * PAD - 2);
                float h = noteH(n);
                if (seen(at, h)) note(n, at, h);
                at += h;
            }
            if (head) at += 12;
        }
        maxScroll = at + scroll - end;
        unclip();
    }

    private static final float NOTE_W = W - 2 * PAD - 34;

    private float noteH(Sys.Note n) {
        return 9 + 16 + 18 + wrap(n.text, NOTE_W, 3, 12).size() * 16 + (n.actions.length > 0 || n.code != null ? 40 : 0) + 8;
    }

    private void note(Sys.Note n, float y, float h) {
        float x = PAD + 32, right = W - PAD;
        hit(0, y, W, h, NOTE, n);
        String ic = glyphFor(n.pkg);
        icon(ic != null ? ic : n.person ? "msg" : "bell", PAD + 10, y + 20, 17, F);
        y += 8;
        float tr = n.clearable ? right - 22 : right;
        tx(fit(n.app, 170, Ink.MONO, TINY), x, y, 16, Ink.MONO, TINY, D);
        txR(hm(n.when), tr, y, 16, Ink.MONO, TINY, D);
        if (n.clearable) {
            icon("x", right - 6, y + 8, 9, F);
            hit(right - 26, y - 8, 26 + PAD, 40, NOTE_X, n);
        }
        y += 16;
        tx(fit(n.title, NOTE_W, Ink.BOLD, BODY), x, y, 18, Ink.BOLD, BODY, F);
        y += 18;
        for (String l : wrap(n.text, NOTE_W, 3, 12)) {
            tx(l, x, y, 16, Ink.MONO, 12, D);
            y += 16;
        }
        float bx = x;
        if (n.code != null) {
            String t = "Copy " + Words.spaced(n.code);
            float w = g.width(t, Ink.MONO, SMALL) + 20;
            full(bx + 1.5f, y + 9, w - 3, 25, F);
            txC(t, bx + w / 2, y + 9, 25, Ink.MONO, SMALL, G);
            hit(bx, y + 2, w, 40, NOTE_CODE, n.code);
            bx += w + 8;
        }
        for (int i = 0; i < n.actions.length && i < 3; i++) {
            String t = fit(n.actions[i], 130, Ink.MONO, SMALL);
            float w = g.width(t, Ink.MONO, SMALL) + 20;
            if (bx + w > right) break;
            box(bx + 1.5f, y + 9, w - 3, 25, L);
            txC(t, bx + w / 2, y + 9, 25, Ink.MONO, SMALL, F);
            hit(bx, y + 2, w, 40, NOTE_ACT, new Object[]{n, i});
            bx += w + 8;
        }
    }

    /** The message on top, the answer below it. The box sits high, so the keyboard never covers it. */
    private void reply() {
        float y = title("Reply");
        if (replyTo == null) return;
        Sys.Note n = replyTo;
        tx(fit(n.app + ", " + hm(n.when), W - 2 * PAD, Ink.MONO, TINY), PAD + 2, y, 18, Ink.MONO, TINY, D);
        tx(fit(n.title, W - 2 * PAD, Ink.BOLD, 14), PAD + 2, y + 18, 22, Ink.BOLD, 14, F);
        y += 42;
        for (String l : wrap(n.text, W - 2 * PAD - 4, 5, BODY)) {
            tx(l, PAD + 2, y, 18, Ink.MONO, BODY, D);
            y += 18;
        }
        y += 12;
        box(PAD + 2, y + 2, W - 2 * PAD - 4, 84, F);
        field = new float[]{PAD + 12, y + 6, W - 2 * PAD - 24, 76};
        if (!realField) tx(replyText.length() == 0 ? "Your answer" : fit(replyText, W - 2 * PAD - 28, Ink.MONO, 14), PAD + 14, y + 8, 26, Ink.MONO, 14, replyText.length() == 0 ? D : F);
        boolean ready = replyText.trim().length() > 0;
        key(W - PAD - 112, y + 98, 112, 42, "Send", null, ready, ready ? F : L, LABEL, ready ? SEND : NOTHING, 0);
    }

    private void quick() {
        float y = title("Quick tiles"), u = (W - 2 * PAD) / 4;
        for (int i = 0; i < 12; i++) {
            float cx = PAD + (i % 4 + 0.5f) * u, ty = y + i / 4 * 88;
            boolean on = s.tileOn(i);
            if (on) full(cx - 26, ty + 4, 52, 52, F);
            else box(cx - 26, ty + 4, 52, 52, L);
            icon(TILE_ICON[i], cx, ty + 30, 24, on ? G : F);
            if (STOCK[i]) icon("out", cx + 18, ty + 12, 8, on ? G : D);
            txC(fit(tileName(i), u - 4, Ink.MONO, TINY), cx, ty + 62, 16, Ink.MONO, TINY, F);
            hit(cx - u / 2, ty, u, 86, TILE, i);
        }
        y += 3 * 88 + 10;
        slider("sun", y, s.bright(), BRIGHT);
        slider("speaker", y + 42, s.sound(), SOUND);
        y += 100;
        Sys.Media m = s.media();
        if (m != null) {
            tx(fit(m.title, 180, Ink.MONO, BODY), PAD + 2, y, 42, Ink.MONO, BODY, F);
            media(m, W - PAD - 63, y + 21);
            if (m.len > 0) bar(PAD, y + 46, W - 2 * PAD, (float) m.pos / m.len, 4);
        }
        boolean full = s.notesBuild();
        bottom(full ? "Notifications" : null, GO, SHADE, "Settings", GO, SETTINGS);
    }
}
