package com.prasannar.lcdhome;

/** Settings > Lock screen: a small phone that shows the result, with the choices beside it. */
abstract class LockPage extends SettingsPages {
    private static final float S = 0.4f;

    LockPage(Sys s) {
        super(s);
    }

    /** Draws on another surface, smaller and moved. */
    private static final class Zoom implements Ink {
        final Ink g;
        final float x, y, s;

        Zoom(Ink g, float x, float y, float s) {
            this.g = g;
            this.x = x;
            this.y = y;
            this.s = s;
        }

        @Override
        public float unit() {
            return g.unit() * s;
        }

        @Override
        public void fill(int c, float a, float b, float w, float h) {
            g.fill(c, x + a * s, y + b * s, w * s, h * s);
        }

        @Override
        public void text(String t, float a, float b, int font, float size, int c) {
            g.text(t, x + a * s, y + b * s, font, size * s, c);
        }

        @Override
        public float width(String t, int font, float size) {
            return g.width(t, font, size * s) / s;
        }

        @Override
        public void lines(int c, float a, float b, float w, float h) {
            // At this size the lines would hide the panel. A light veil looks the same.
            g.fill((c >>> 25) << 24, x + a * s, y + b * s, w * s, h * s);
        }

        @Override
        public void photo(float a, float b, float w, float h) {
            g.photo(x + a * s, y + b * s, w * s, h * s);
        }

        @Override
        public void clip(float a, float b, float w, float h) {
            g.clip(x + a * s, y + b * s, w * s, h * s);
        }

        @Override
        public void unclip() {
            g.unclip();
        }
    }

    boolean lockOn() {
        return num("lock.on", 0) == 1;
    }

    void lockPage() {
        float y = begin("Lock screen"), w = W * S, h = 824 * S;
        Panel p = new Panel(s, s.now(), s.has(Sys.A_CAL) ? s.lockEvents() : null, s.weather());
        if (seen(y, h)) {
            Zoom z = new Zoom(g, PAD + 2, y + 2, S);
            p.picture(z, 824);
            // The phone's own clock and fingerprint mark, to show where they land.
            int white = p.back == Panel.PHOTO ? 0xb0ffffff : 0x8cffffff;
            String t = hm(s.now());
            z.text(t, W / 2 - z.width(t, Ink.MONO, 74) / 2, 168, Ink.MONO, 74, white);
            for (int i = 0; i < 4; i++) z.fill(white, W / 2 - 16 + i * 10, 634 + (i % 3 == 0 ? 6 : 0), 4, i % 3 == 0 ? 24 : 36);
            box(PAD + 2, y + 2, w, h, F);
        }
        float x = PAD + w + 18, r = y;
        r = pick(x, r, "Panel sits", new String[]{"Upper", "Middle", "Lower"}, "lock.place", p.place, 0);
        r = pick(x, r, "Behind it", new String[]{"Plain", "Moon", s.pref("lock.photo", "").length() > 0 && p.back == Panel.PHOTO ? "My photo, change" : "My photo"}, "lock.back", p.back, 0);
        pick(x, r, "Panel look", new String[]{"Lit", "Dark"}, "lock.lit", p.lit ? 0 : 1, 1);
        y += h + 18;

        r = group(y, "On the panel", 3 * 38);
        r = flip(r, "Weather", p.weather ? "Shown" : "Hidden", p.weather, LOCK_SET, new String[]{"lock.wx", p.weather ? "0" : "1"});
        boolean cal = s.has(Sys.A_CAL);
        r = flip(r, "Events", !cal ? "Allow" : p.plans ? "Shown" : "Hidden", cal && p.plans, cal ? LOCK_SET : ASK,
                cal ? new String[]{"lock.cal", p.plans ? "0" : "1"} : (Object) Sys.A_CAL);
        r = flip(r, "Event names", p.names ? "Shown" : "Hidden", p.names, LOCK_SET, new String[]{"lock.names", p.names ? "0" : "1"});
        y = r + 16;

        boolean on = lockOn();
        key(PAD, y, W - 2 * PAD, 44, on ? "Take it off" : "Put it on my lock screen", null, !on, F, LABEL, LOCK_ON, on ? 0 : 1);
        y += 56;
        y = say(y, on ? "On. It updates while the phone is awake, and never wakes it. Pick another lock picture in phone settings and it stops."
                : "This replaces your lock picture. Android will not give the old one back, so save it first.");
        y = say(y + 8, "To keep your own lock picture, use the LCD Home widget instead: Good Lock, LockStar, App Widgets.");
        finish(y);
    }

    private float say(float y, String t) {
        for (String l : wrap(t, W - 2 * PAD - 8, 4, SMALL)) {
            tx(l, PAD + 2, y, 18, Ink.MONO, SMALL, D);
            y += 18;
        }
        return y;
    }

    /** A short list with a mark at the chosen line. With flip set, the first line saves 1 and the second 0. */
    private float pick(float x, float y, String name, String[] t, String key, int on, int flip) {
        lab(name, x, y, D);
        y += 18;
        for (int i = 0; i < t.length; i++) {
            float w = W - PAD - x;
            if (i == on) full(x + 1.5f, y + 3, w - 3, 26, F);
            tx(t[i], x + 10, y, 32, Ink.MONO, BODY, i == on ? G : F);
            boolean photo = key.equals("lock.back") && i == Panel.PHOTO;
            if (photo && (i == on || s.pref("lock.photo", "").length() == 0)) hit(x, y, w, 32, LOCK_PHOTO, 0);
            else hit(x, y, w, 32, LOCK_SET, new String[]{key, String.valueOf(flip == 1 ? 1 - i : i)});
            y += 32;
        }
        return y + 10;
    }
}
