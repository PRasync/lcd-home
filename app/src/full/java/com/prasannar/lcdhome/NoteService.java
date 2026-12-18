package com.prasannar.lcdhome;

import android.app.Notification;
import android.app.RemoteInput;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

/** Reads the phone's notifications. Nothing is stored or sent anywhere. */
public class NoteService extends NotificationListenerService {
    /** True in the build that can read notifications. */
    static final boolean PRESENT = true;
    static volatile NoteService live;
    private static volatile List<Sys.Note> cache = Collections.emptyList();

    static List<Sys.Note> notes() {
        return cache;
    }

    /** After an update Android can forget to reconnect the service. Android 7 and later. */
    static void rebind(ComponentName me) throws Exception {
        NotificationListenerService.class.getMethod("requestRebind", ComponentName.class).invoke(null, me);
    }

    // Android calls this service for every notification, day and night. While the pages are hidden it only notes
    // that something changed. The texts are read when someone looks.

    private static volatile boolean wanted, stale = true;
    private static int pending;
    private static String pendingDay = "";
    private final HashSet<String> keys = new HashSet<String>();
    private final Handler handler = new Handler();
    private final Runnable later = new Runnable() {
        @Override
        public void run() {
            refresh();
        }
    };

    /** The pages came into view, or went away. */
    static void want(boolean on) {
        wanted = on;
    }

    /** Reads the list if it changed while nobody looked. Call from a worker thread. */
    static void catchUp() {
        NoteService l = live;
        if (l == null) return;
        l.flush();
        if (stale) l.refresh();
    }

    /** New notifications that are not saved yet. */
    static synchronized int pending() {
        return pendingDay.equals(History.today()) ? pending : 0;
    }

    private void flush() {
        synchronized (NoteService.class) {
            if (pending > 0) History.addNotes(this, pendingDay, pending);
            pending = 0;
        }
    }

    private void count() {
        String day = History.today();
        boolean save;
        synchronized (NoteService.class) {
            if (!day.equals(pendingDay)) {
                if (pending > 0) History.addNotes(this, pendingDay, pending);
                pending = 0;
                pendingDay = day;
            }
            save = ++pending >= 25;
        }
        if (save) flush();
    }

    private void changed() {
        stale = true;
        if (!wanted) return;
        // Several often come at once. One look is enough for all.
        handler.removeCallbacks(later);
        handler.postDelayed(later, 120);
    }

    @Override
    public void onListenerConnected() {
        live = this;
        try {
            StatusBarNotification[] all = getActiveNotifications();
            if (all != null) for (StatusBarNotification n : all) keys.add(n.getKey());
        } catch (Throwable t) {
            Crash.note(this, t);
        }
        changed();
    }

    @Override
    public void onDestroy() {
        flush();
        handler.removeCallbacks(later);
        if (live == this) live = null;
        cache = Collections.emptyList();
        stale = true;
        super.onDestroy();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification n) {
        // Count each one once, not every update to it.
        if (keys.add(n.getKey()) && n.isClearable() && (n.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) == 0
                && !Notification.CATEGORY_TRANSPORT.equals(n.getNotification().category)) count();
        changed();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification n) {
        keys.remove(n.getKey());
        changed();
    }

    private synchronized void refresh() {
        stale = false;
        ArrayList<Sys.Note> out = new ArrayList<Sys.Note>();
        try {
            StatusBarNotification[] all = getActiveNotifications();
            if (all != null) {
                for (StatusBarNotification n : all) {
                    Sys.Note v = read(this, n);
                    if (v != null) out.add(v);
                }
            }
        } catch (Throwable t) {
            Crash.note(this, t);
        }
        Collections.sort(out, new Comparator<Sys.Note>() {
            @Override
            public int compare(Sys.Note a, Sys.Note b) {
                return a.when == b.when ? 0 : a.when > b.when ? -1 : 1;
            }
        });
        cache = out;
        Bus.fire();
    }

    private static Sys.Note read(Context c, StatusBarNotification n) {
        Notification x = n.getNotification();
        if ((x.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return null;
        if (Notification.CATEGORY_TRANSPORT.equals(x.category)) return null;
        Bundle e = x.extras;
        Sys.Note v = new Sys.Note();
        v.title = str(e.getCharSequence(Notification.EXTRA_TITLE));
        v.text = str(e.getCharSequence(Notification.EXTRA_BIG_TEXT));
        if (v.text.length() == 0) v.text = str(e.getCharSequence(Notification.EXTRA_TEXT));
        if (v.title.length() == 0 && v.text.length() == 0) return null;
        v.key = n.getKey();
        v.pkg = n.getPackageName();
        v.app = label(c, v.pkg);
        if (v.title.length() == 0) v.title = v.app;
        v.when = n.getPostTime();
        v.clearable = n.isClearable();
        v.person = Notification.CATEGORY_MESSAGE.equals(x.category) || Notification.CATEGORY_CALL.equals(x.category)
                || "missed_call".equals(x.category);
        ArrayList<String> a = new ArrayList<String>();
        if (x.actions != null) {
            v.replies = new boolean[x.actions.length];
            for (Notification.Action k : x.actions) {
                if (k.getRemoteInputs() != null) for (RemoteInput r : k.getRemoteInputs()) if (r.getAllowFreeFormInput()) v.replies[a.size()] = true;
                a.add(str(k.title));
            }
        }
        v.actions = a.toArray(new String[0]);
        v.code = Words.code(v.title + "\n" + v.text);
        v.raw = n;
        return v;
    }

    private static String label(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            ApplicationInfo i = pm.getApplicationInfo(pkg, 0);
            return pm.getApplicationLabel(i).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private static String str(CharSequence s) {
        return s == null ? "" : s.toString().trim();
    }
}
