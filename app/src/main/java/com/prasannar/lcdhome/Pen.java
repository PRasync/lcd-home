package com.prasannar.lcdhome;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Colours, drawing helpers and tap areas shared by every page. */
abstract class Pen {
    static final float W = 384, PAD = 16;
    /** Text sizes. */
    static final float BODY = 13, SMALL = 11.5f, TINY = 10.5f, LABEL = 11.4f;

    static final class Hit {
        float x, y, w, h;
        int act, hold;
        Object arg;

        boolean has(float px, float py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    Ink g;
    final ArrayList<Hit> hits = new ArrayList<Hit>();
    float H = 824, top = 44, foot = 18;

    /** ground, ink, dim ink, faint line, raised panel */
    int G, F, D, L, P;

    /** Ground and ink of each tint. */
    private static final int[][] INKS = {{0x10150e, 0xb9c79b}, {0x171006, 0xf0b865}, {0x0c1317, 0xa9c9d8}, {0x121212, 0xd2d0c8}};

    /** Pure black ground. An AMOLED screen switches those pixels off. */
    boolean black;

    /** Sets the five colours. Contrast runs from 1 to 7, and 4 is normal. */
    void colours(int tint, boolean light, int contrast) {
        int[] t = INKS[Math.min(INKS.length - 1, Math.max(0, tint))];
        int a = t[0], b = t[1], c = Math.max(1, Math.min(7, contrast)) - 4;
        if (light) {
            a = mix(t[1], 0xffffff, 0.06f + Math.max(0, c) * 0.1f) & 0xffffff;
            b = t[0];
        } else if (black) a = 0;
        G = 0xff000000 | a;
        F = c == 0 ? 0xff000000 | b : c > 0 ? mix(b, light ? 0 : 0xffffff, c * 0.12f) : mix(b, a, -c * 0.07f);
        D = mix(a, F & 0xffffff, 0.72f + c * 0.02f);
        L = mix(a, F & 0xffffff, 0.27f);
        P = mix(a, F & 0xffffff, 0.07f);
    }

    boolean clipped;
    float clipX, clipY, clipW, clipH;

    static int mix(int a, int b, float t) {
        int r = 0xff;
        for (int i = 16; i >= 0; i -= 8) {
            int x = a >> i & 255, y = b >> i & 255;
            r = r << 8 | Math.round(x + (y - x) * t);
        }
        return r;
    }

    // ------------------------------------------------------------ text

    private static final float[] CAP = {0.70f, 0.70f, 0.625f, 0.70f};

    /** With a screen reader on, every text and icon is noted with its place. */
    boolean speak;
    final ArrayList<Object[]> said = new ArrayList<Object[]>();

    private void say(String t, float x, float y, boolean icon) {
        if (speak && t.length() > 0) said.add(new Object[]{t, x, y, icon});
    }

    /** Text centred vertically in a line box of height h. */
    void tx(String t, float x, float y, float h, int font, float size, int c) {
        say(t, x + 2, y + h / 2, false);
        g.text(t, x, y + h / 2 + CAP[font] * size / 2, font, size, c);
    }

    void txR(String t, float right, float y, float h, int font, float size, int c) {
        tx(t, right - g.width(t, font, size), y, h, font, size, c);
    }

    void txC(String t, float mid, float y, float h, int font, float size, int c) {
        tx(t, mid - g.width(t, font, size) / 2, y, h, font, size, c);
    }

    static String caps(String t) {
        return t.toUpperCase(Locale.ROOT);
    }

    void lab(String t, float x, float y, int c) {
        tx(caps(t), x, y, 16, Ink.PIXEL, LABEL, c);
    }

    void labC(String t, float mid, float y, int c) {
        txC(caps(t), mid, y, 16, Ink.PIXEL, LABEL, c);
    }

    void labR(String t, float right, float y, int c) {
        txR(caps(t), right, y, 16, Ink.PIXEL, LABEL, c);
    }

    String fit(String t, float w, int font, float size) {
        if (t == null) return "";
        t = t.replace('\n', ' ');
        if (g.width(t, font, size) <= w) return t;
        int n = Math.min(t.length(), 120);
        while (n > 0 && g.width(t.substring(0, n).trim() + "..", font, size) > w) n--;
        if (n > 0 && Character.isHighSurrogate(t.charAt(n - 1))) n--;
        return t.substring(0, n).trim() + "..";
    }

    List<String> wrap(String t, float w, int max, float size) {
        List<String> out = new ArrayList<String>();
        if (t == null || t.trim().length() == 0) return out;
        String line = "";
        String[] words = t.trim().split("\\s+");
        for (int i = 0; i < words.length; i++) {
            String next = line.length() == 0 ? words[i] : line + " " + words[i];
            if (line.length() == 0 || g.width(next, Ink.MONO, size) <= w) {
                line = next;
            } else if (out.size() == max - 1) {
                out.add(fit(next + " " + (i + 1 < words.length ? words[i + 1] : ""), w, Ink.MONO, size));
                return out;
            } else {
                out.add(fit(line, w, Ink.MONO, size));
                line = words[i];
            }
        }
        out.add(fit(line, w, Ink.MONO, size));
        return out;
    }

    // ------------------------------------------------------------ shapes

    /** Frame with notched pixel corners, drawn just outside the box. */
    void box(float x, float y, float w, float h, int c) {
        g.fill(c, x, y - 1.5f, w, 1.5f);
        g.fill(c, x, y + h, w, 1.5f);
        g.fill(c, x - 1.5f, y, 1.5f, h);
        g.fill(c, x + w, y, 1.5f, h);
    }

    void full(float x, float y, float w, float h, int c) {
        g.fill(c, x, y, w, h);
        box(x, y, w, h, c);
    }

    void dots(float x, float y, float w) {
        for (float i = 0; i < w - 1; i += 5) g.fill(F, x + i, y, 1.5f, 1.5f);
    }

    void dotsDown(float x, float y, float h) {
        for (float i = 0; i < h - 1; i += 5) g.fill(F, x, y + i, 1.5f, 1.5f);
    }

    /** A filled circle built from square cells. */
    void disc(float cx, float cy, float r, int c) {
        float u = 3;
        int n = Math.round(r / u);
        for (int j = -n; j < n; j++) {
            double y = j + 0.5;
            int half = (int) Math.round(Math.sqrt(Math.max(0, n * n - y * y)));
            g.fill(c, cx - half * u, cy + j * u, 2 * half * u, u);
        }
    }

    void ring(float cx, float cy, float r, int c, int inside) {
        disc(cx, cy, r, c);
        disc(cx, cy, r - 3, inside);
    }

    /** Draws a pixel icon centred on a point. Cells are whole screen pixels, so it stays sharp. */
    void icon(String name, float cx, float cy, float size, int c) {
        String[] r = Icons.ALL.get(name);
        if (r == null) return;
        if (Icons.WORDS.containsKey(name)) say(Icons.WORDS.get(name), cx, cy, true);
        int w = 0;
        for (String row : r) w = Math.max(w, row.length());
        float k = g.unit();
        float u = Math.max(1, Math.round(size * k / 12)) / k;
        if (w < 9 && r.length < 9) u = Math.max(1, Math.round(size * k / Math.max(w, r.length))) / k;
        float ox = Math.round((cx - w * u / 2) * k) / k, oy = Math.round((cy - r.length * u / 2) * k) / k;
        for (int j = 0; j < r.length; j++) {
            String row = r[j];
            int i = 0;
            while (i < row.length()) {
                if (row.charAt(i) != '#') {
                    i++;
                    continue;
                }
                int a = i;
                while (i < row.length() && row.charAt(i) == '#') i++;
                g.fill(c, ox + a * u, oy + j * u, (i - a) * u, u);
            }
        }
    }

    /** Draws dots centred on a point, in whole screen pixels like the icons. */
    void face(Sys.Face f, float cx, float cy, float size, int c) {
        float k = g.unit(), u = Math.max(1, Math.round(size * k / f.w)) / k;
        float ox = Math.round((cx - f.w * u / 2) * k) / k, oy = Math.round((cy - f.h * u / 2) * k) / k;
        for (int j = 0; j < f.h; j++) {
            for (int i = 0; i < f.w; i++) {
                int a = i;
                while (i < f.w && f.ink[j * f.w + i]) i++;
                if (i > a) g.fill(c, ox + a * u, oy + j * u, (i - a) * u, u);
            }
        }
    }

    void bar(float x, float y, float w, float part, float h) {
        g.fill(L, x, y, w, h);
        if (part > 0) g.fill(F, x, y, Math.max(1, w * Math.min(1, part)), h);
    }

    // ------------------------------------------------------------ tap areas

    Hit hit(float x, float y, float w, float h, int act, Object arg) {
        Hit k = new Hit();
        if (clipped) {
            float x2 = Math.min(x + w, clipX + clipW), y2 = Math.min(y + h, clipY + clipH);
            x = Math.max(x, clipX);
            y = Math.max(y, clipY);
            w = x2 - x;
            h = y2 - y;
        }
        k.x = x;
        k.y = y;
        k.w = w;
        k.h = h;
        k.act = act;
        k.arg = arg;
        if (w > 0 && h > 0) hits.add(k);
        return k;
    }

    void clip(float x, float y, float w, float h) {
        g.clip(x, y, w, h);
        clipped = true;
        clipX = x;
        clipY = y;
        clipW = w;
        clipH = h;
    }

    void unclip() {
        g.unclip();
        clipped = false;
    }

    boolean seen(float y, float h) {
        return !clipped || y + h > clipY && y < clipY + clipH;
    }

    /** A framed button. */
    void key(float x, float y, float w, float h, String t, String ic, boolean fill, int line, float size, int act, Object arg) {
        g.fill(fill ? F : line == L ? P : G, x + 1.5f, y + 1.5f, w - 3, h - 3);
        box(x + 1.5f, y + 1.5f, w - 3, h - 3, line);
        int c = fill ? G : F;
        t = caps(t);
        if (t.length() == 0 && ic != null) icon(ic, x + w / 2, y + h / 2, 18, c);
        else if (ic != null) {
            float tw = g.width(t, Ink.PIXEL, size), at = x + (w - tw - 24) / 2;
            icon(ic, at + 8, y + h / 2, 16, c);
            tx(t, at + 24, y, h, Ink.PIXEL, size, c);
        } else txC(t, x + w / 2, y, h, Ink.PIXEL, size, c);
        hit(x, y, w, h, act, arg);
    }

    /** One choice out of a few, side by side. Each cell sends its index. */
    void choice(float x, float y, float w, String[] t, int on, int act) {
        box(x, y, w, 30, F);
        float u = w / t.length;
        for (int i = 0; i < t.length; i++) {
            if (i == on) g.fill(F, x + i * u + 1.5f, y + 1.5f, u - 3, 27);
            txC(caps(t[i]), x + (i + 0.5f) * u, y, 30, Ink.PIXEL, LABEL, i == on ? G : F);
            hit(x + i * u, y - 6, u, 42, act, i);
        }
    }
}
