package com.prasannar.lcdhome;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;

/** Puts the UI on the screen and passes touches to it. */
final class LcdView extends View {
    final Ui ui;
    final Brush brush;
    final Reader reader;
    /** Runs when the place to type in appears, moves or goes. */
    Runnable onField;
    private float[] field;
    private int page = -1;
    private float k = 1;
    private int insetTop, insetBottom;
    private VelocityTracker velocity;
    private long lastFrame;
    private String error;
    private int ground;
    private Canvas scratch;
    /** Runs when the background colour changes. */
    Runnable onGround;
    /** On the call screen, an error must still leave a way to answer and hang up. */
    boolean callMode;
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            invalidate();
        }
    };

    private final Runnable holdCheck = new Runnable() {
        @Override
        public void run() {
            if (ui.hold()) {
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                invalidate();
            }
        }
    };

    LcdView(Context c, Ui ui) {
        super(c);
        this.ui = ui;
        brush = new Brush(c);
        reader = new Reader(this);
        setHapticFeedbackEnabled(true);
    }

    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets in) {
        insetTop = in.getSystemWindowInsetTop();
        insetBottom = in.getSystemWindowInsetBottom();
        layoutUi();
        return in;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        layoutUi();
    }

    private void layoutUi() {
        if (getWidth() == 0) return;
        k = getWidth() / Ui.W;
        ui.H = getHeight() / k;
        ui.top = Math.max(44, insetTop / k + 8);
        ui.foot = Math.max(18, insetBottom / k + 6);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        brush.canvas = c;
        brush.k = k;
        if (error == null) {
            int depth = c.save();
            ui.speak = reader.on();
            try {
                ui.draw(brush);
            } catch (Throwable t) {
                failed(t);
            }
            c.restoreToCount(depth);
        }
        if (error != null) {
            drawError(c);
            return;
        }
        if (ui.ground() != ground) {
            ground = ui.ground();
            if (onGround != null) post(onGround);
        }
        if (onField != null && !java.util.Arrays.equals(field, ui.field)) {
            field = ui.field;
            post(onField);
        }
        if (ui.screen != page) {
            page = ui.screen;
            reader.pageChanged();
        }
        removeCallbacks(tick);
        long wait = ui.nextTick();
        if (wait >= 0) postDelayed(tick, wait);
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0.016f : Math.min(0.05f, (now - lastFrame) / 1e9f);
        if (ui.step(dt)) {
            lastFrame = now;
            postInvalidateOnAnimation();
        } else lastFrame = 0;
    }

    /** Nothing is drawn while another app is in front. */
    @Override
    protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(v);
        if (v == VISIBLE) invalidate();
        else removeCallbacks(tick);
    }

    private void failed(Throwable t) {
        error = Crash.text(t);
        if (callMode) CallCore.fail(getContext(), t);
        else Crash.note(getContext(), t);
    }

    /** Plain fallback so a bug never locks the person out of the phone. */
    private void drawError(Canvas c) {
        c.drawColor(Color.BLACK);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        p.setTextSize(13 * k);
        float y = 60 * k;
        c.drawText("LCD Home hit an error. Screenshot this.", 14 * k, y, p);
        c.drawText(callMode ? "TAP THE TOP HALF TO ANSWER" : "Tap the top half to retry.", 14 * k, y += 22 * k, p);
        c.drawText(callMode ? "TAP THE BOTTOM HALF TO HANG UP" : "Tap the bottom half to change home app.", 14 * k, y += 22 * k, p);
        p.setTextSize(9 * k);
        y += 14 * k;
        for (String line : error.split("\n")) {
            c.drawText(line.replace("\t", "  "), 14 * k, y += 13 * k, p);
            if (y > getHeight() * 0.9f) break;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (error != null) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                boolean retry = e.getY() < getHeight() / 2f;
                if (callMode) {
                    try {
                        CallCore.command(getContext(), retry ? Sys.C_ANSWER : Sys.C_END);
                    } catch (Throwable t) {
                        Crash.note(getContext(), t);
                    }
                    return true;
                }
                error = null;
                ui.go(Ui.HOME);
                if (!retry) getContext().startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
                invalidate();
            }
            return true;
        }
        float x = e.getX() / k, y = e.getY() / k;
        if (velocity == null) velocity = VelocityTracker.obtain();
        velocity.addMovement(e);
        try {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    ui.down(x, y);
                    postDelayed(holdCheck, ViewConfiguration.getLongPressTimeout());
                    break;
                case MotionEvent.ACTION_MOVE:
                    ui.move(x, y);
                    break;
                case MotionEvent.ACTION_UP:
                    removeCallbacks(holdCheck);
                    velocity.computeCurrentVelocity(1000);
                    ui.up(x, y, velocity.getYVelocity() / k);
                    if (ui.tapped) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    release();
                    break;
                case MotionEvent.ACTION_CANCEL:
                    removeCallbacks(holdCheck);
                    ui.cancel();
                    release();
                    break;
                default:
                    break;
            }
        } catch (Throwable t) {
            failed(t);
        }
        invalidate();
        return true;
    }

    /**
     * A reader can join after the page was drawn, for example a test tool that reads the screen once.
     * The page was then drawn without its words noted, so draw it once more, off screen, noting them.
     */
    void noteWords() {
        if (ui.speak || error != null || getWidth() == 0) return;
        if (scratch == null) scratch = new Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888));
        Canvas real = brush.canvas;
        brush.canvas = scratch;
        brush.k = k;
        ui.speak = true;
        try {
            ui.draw(brush);
        } catch (Throwable t) {
            // The next real frame shows the error.
        }
        brush.canvas = real;
        invalidate();
    }

    float unit() {
        return k;
    }

    @Override
    public android.view.accessibility.AccessibilityNodeProvider getAccessibilityNodeProvider() {
        return reader;
    }

    @Override
    protected boolean dispatchHoverEvent(MotionEvent e) {
        return reader.hover(e) || super.dispatchHoverEvent(e);
    }

    private void release() {
        if (velocity != null) velocity.recycle();
        velocity = null;
    }
}
