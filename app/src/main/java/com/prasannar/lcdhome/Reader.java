package com.prasannar.lcdhome;

import android.graphics.Rect;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;

/** Tells a screen reader what is on the page. The page is one drawing, so each tap area is described as a button. */
final class Reader extends AccessibilityNodeProvider {
    private final LcdView view;
    private final AccessibilityManager manager;
    private int focus = -1, under = -1;

    Reader(LcdView view) {
        this.view = view;
        manager = (AccessibilityManager) view.getContext().getSystemService(android.content.Context.ACCESSIBILITY_SERVICE);
    }

    boolean on() {
        return manager != null && manager.isEnabled();
    }

    private Pen.Hit hit(int id) {
        return id >= 0 && id < view.ui.hits.size() ? view.ui.hits.get(id) : null;
    }

    @Override
    public AccessibilityNodeInfo createAccessibilityNodeInfo(int id) {
        view.noteWords();
        if (id == View.NO_ID) {
            AccessibilityNodeInfo n = AccessibilityNodeInfo.obtain(view);
            view.onInitializeAccessibilityNodeInfo(n);
            for (int i = 0; i < view.ui.hits.size(); i++) if (view.ui.spoken(view.ui.hits.get(i)).length() > 0) n.addChild(view, i);
            if (view.ui.maxScroll > 0) {
                n.setScrollable(true);
                if (view.ui.scroll < view.ui.maxScroll) n.addAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
                if (view.ui.scroll > 0) n.addAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
            }
            return n;
        }
        Pen.Hit h = hit(id);
        if (h == null) return null;
        AccessibilityNodeInfo n = AccessibilityNodeInfo.obtain(view, id);
        n.setPackageName(view.getContext().getPackageName());
        n.setClassName("android.widget.Button");
        n.setParent(view);
        n.setContentDescription(view.ui.spoken(h));
        float k = view.unit();
        Rect r = new Rect(Math.round(h.x * k), Math.round(h.y * k), Math.round((h.x + h.w) * k), Math.round((h.y + h.h) * k));
        n.setBoundsInParent(r);
        int[] at = new int[2];
        view.getLocationOnScreen(at);
        r.offset(at[0], at[1]);
        n.setBoundsInScreen(r);
        n.setEnabled(true);
        n.setVisibleToUser(true);
        n.setClickable(true);
        n.setFocusable(true);
        n.addAction(AccessibilityNodeInfo.ACTION_CLICK);
        if (h.hold != 0) {
            n.setLongClickable(true);
            n.addAction(AccessibilityNodeInfo.ACTION_LONG_CLICK);
        }
        n.setAccessibilityFocused(focus == id);
        n.addAction(focus == id ? AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS : AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS);
        return n;
    }

    @Override
    public boolean performAction(int id, int action, Bundle extra) {
        if (id == View.NO_ID) {
            boolean down = action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD;
            if (!down && action != AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) return view.performAccessibilityAction(action, extra);
            view.ui.scroll = view.ui.clamp(view.ui.scroll + (down ? 1 : -1) * view.ui.H * 0.6f);
            view.invalidate();
            send(View.NO_ID, AccessibilityEvent.TYPE_VIEW_SCROLLED);
            return true;
        }
        Pen.Hit h = hit(id);
        if (h == null) return false;
        switch (action) {
            case AccessibilityNodeInfo.ACTION_CLICK:
                view.ui.perform(h.act, h.arg);
                view.invalidate();
                send(id, AccessibilityEvent.TYPE_VIEW_CLICKED);
                return true;
            case AccessibilityNodeInfo.ACTION_LONG_CLICK:
                if (h.hold == 0) return false;
                view.ui.perform(h.hold, h.arg);
                view.invalidate();
                send(id, AccessibilityEvent.TYPE_VIEW_LONG_CLICKED);
                return true;
            case AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS:
                focus = id;
                send(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED);
                return true;
            case AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS:
                if (focus == id) focus = -1;
                send(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED);
                return true;
            default: return false;
        }
    }

    /** A finger moves over the page while the reader speaks. */
    boolean hover(MotionEvent e) {
        if (!on() || !manager.isTouchExplorationEnabled()) return false;
        int id = -1;
        if (e.getAction() != MotionEvent.ACTION_HOVER_EXIT) {
            float x = e.getX() / view.unit(), y = e.getY() / view.unit();
            for (int i = view.ui.hits.size() - 1; i >= 0 && id < 0; i--) if (view.ui.hits.get(i).has(x, y)) id = i;
        }
        if (id == under) return true;
        int old = under;
        under = id;
        if (id >= 0) send(id, AccessibilityEvent.TYPE_VIEW_HOVER_ENTER);
        if (old >= 0) send(old, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT);
        return true;
    }

    /** Another page is on screen. */
    void pageChanged() {
        focus = under = -1;
        send(View.NO_ID, AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
    }

    private void send(int id, int type) {
        if (!on() || view.getParent() == null) return;
        AccessibilityEvent e = AccessibilityEvent.obtain(type);
        e.setPackageName(view.getContext().getPackageName());
        e.setClassName("android.widget.Button");
        Pen.Hit h = hit(id);
        if (h != null) e.setContentDescription(view.ui.spoken(h));
        if (id == View.NO_ID) e.setSource(view);
        else e.setSource(view, id);
        view.getParent().requestSendAccessibilityEvent(view, e);
    }
}
