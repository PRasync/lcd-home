package com.prasannar.lcdhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;

/** Draws for the UI on an Android canvas: the screen, the lock picture or a widget. */
final class Brush implements Ink {
    private static Typeface[] face;
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint flat = new Paint(), soft = new Paint(Paint.FILTER_BITMAP_FLAG);
    Canvas canvas;
    /** Screen pixels in one unit. */
    float k = 1;
    Bitmap photo;

    Brush(Context c) {
        load(c.getApplicationContext());
    }

    private static synchronized void load(Context c) {
        if (face != null) return;
        String[] f = {"mono.ttf", "monob.ttf", "pixel.ttf", "dots.ttf"};
        Typeface[] t = new Typeface[4];
        for (int i = 0; i < 4; i++) {
            try {
                t[i] = Typeface.createFromAsset(c.getAssets(), f[i]);
            } catch (RuntimeException e) {
                t[i] = Typeface.MONOSPACE;
            }
        }
        face = t;
    }

    static Typeface mono(Context c) {
        load(c.getApplicationContext());
        return face[MONO];
    }

    @Override
    public float unit() {
        return k;
    }

    /** The pixel font is drawn on an 8 by 8 grid. Whole pixels per cell keep it sharp. */
    private float px(int font, float size) {
        return font == PIXEL ? Math.max(2, Math.round(size * k / 8)) * 8 : size * k;
    }

    @Override
    public void fill(int argb, float x, float y, float w, float h) {
        int l = Math.round(x * k), t = Math.round(y * k);
        flat.setColor(argb);
        canvas.drawRect(l, t, Math.max(l + 1, Math.round((x + w) * k)), Math.max(t + 1, Math.round((y + h) * k)), flat);
    }

    @Override
    public void text(String s, float x, float baseline, int font, float size, int argb) {
        text.setTypeface(face[font]);
        text.setTextSize(px(font, size));
        text.setColor(argb);
        canvas.drawText(s, x * k, baseline * k, text);
    }

    @Override
    public float width(String s, int font, float size) {
        text.setTypeface(face[font]);
        text.setTextSize(px(font, size));
        return text.measureText(s) / k;
    }

    private final Paint thin = new Paint();
    private float[] rows = new float[0];
    private float rowsX, rowsY, rowsW, rowsH, rowsK;

    /** Hundreds of thin lines as one drawing step instead of hundreds. */
    @Override
    public void lines(int argb, float x, float y, float w, float h) {
        if (rowsX != x || rowsY != y || rowsW != w || rowsH != h || rowsK != k) {
            int n = (int) Math.ceil(h / 3);
            rows = new float[n * 4];
            for (int i = 0; i < n; i++) {
                rows[i * 4] = x * k;
                rows[i * 4 + 2] = (x + w) * k;
                rows[i * 4 + 1] = rows[i * 4 + 3] = Math.round((y + i * 3) * k) + Math.max(1, Math.round(k)) / 2f;
            }
            rowsX = x;
            rowsY = y;
            rowsW = w;
            rowsH = h;
            rowsK = k;
        }
        thin.setColor(argb);
        thin.setStrokeWidth(Math.max(1, Math.round(k)));
        canvas.drawLines(rows, thin);
    }

    @Override
    public void photo(float x, float y, float w, float h) {
        Bitmap b = photo;
        if (b == null) {
            fill(0xff303030, x, y, w, h);
            return;
        }
        // Keep the middle when the shapes differ.
        float s = Math.min(b.getWidth() / w, b.getHeight() / h);
        int cw = Math.round(w * s), ch = Math.round(h * s), cx = (b.getWidth() - cw) / 2, cy = (b.getHeight() - ch) / 2;
        canvas.drawBitmap(b, new Rect(cx, cy, cx + cw, cy + ch),
                new Rect(Math.round(x * k), Math.round(y * k), Math.round((x + w) * k), Math.round((y + h) * k)), soft);
    }

    @Override
    public void clip(float x, float y, float w, float h) {
        canvas.save();
        canvas.clipRect(x * k, y * k, (x + w) * k, (y + h) * k);
    }

    @Override
    public void unclip() {
        canvas.restore();
    }
}
