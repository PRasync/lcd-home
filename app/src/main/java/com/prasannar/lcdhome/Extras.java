package com.prasannar.lcdhome;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.UserHandle;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** An app's icon as dots, and what the app offers on a long press. Both are newer than the SDK used here, hence the lookups by name. */
final class Extras {
    private static final int SIZE = 96;

    private Extras() {}

    // ------------------------------------------------------------ icons

    static Sys.Face art(LauncherApps apps, Sys.App x) {
        for (LauncherActivityInfo i : apps.getActivityList(x.pkg, (UserHandle) x.user)) {
            if (!i.getComponentName().getClassName().equals(x.cls)) continue;
            Drawable d = i.getIcon(0);
            if (d == null) return null;
            Sys.Face f = layers(d);
            if (f != null) return f;
            return Dots.from(pixels(d, 0), SIZE, false);
        }
        return null;
    }

    /** Newer icons come in layers, others give null. The single-colour one is made for this, the front one is next best. */
    private static Sys.Face layers(Drawable d) {
        try {
            Class<?> layered = Class.forName("android.graphics.drawable.AdaptiveIconDrawable");
            if (!layered.isInstance(d)) return null;
            if (Build.VERSION.SDK_INT >= 33) {
                Drawable one = (Drawable) layered.getMethod("getMonochrome").invoke(d);
                Sys.Face f = one == null ? null : Dots.from(pixels(one, SIZE / 4), SIZE, true);
                if (f != null) return f;
            }
            Drawable front = (Drawable) layered.getMethod("getForeground").invoke(d);
            if (front == null) return null;
            int[] px = pixels(front, SIZE / 4);
            int solid = 0;
            for (int p : px) if (p >>> 24 > 127) solid++;
            // A front layer that fills the icon is a picture. Then the whole icon says more.
            return solid > px.length * 6 / 10 ? null : Dots.from(px, SIZE, true);
        } catch (Exception e) {
            return null;
        }
    }

    /** Layers are drawn larger than the icon, with a quarter hidden on each side. */
    private static int[] pixels(Drawable d, int hidden) {
        Bitmap b = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        d.setBounds(-hidden, -hidden, SIZE + hidden, SIZE + hidden);
        d.draw(new Canvas(b));
        int[] px = new int[SIZE * SIZE];
        b.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE);
        b.recycle();
        return px;
    }

    // ------------------------------------------------------------ shortcuts

    /** ShortcutInfo objects, the app's own order first. Only the home app may ask. */
    static List<Object> shortcuts(LauncherApps apps, Sys.App x) {
        if (Build.VERSION.SDK_INT < 25) return Collections.emptyList();
        try {
            if (!(Boolean) LauncherApps.class.getMethod("hasShortcutHostPermission").invoke(apps)) return Collections.emptyList();
            Class<?> query = Class.forName("android.content.pm.LauncherApps$ShortcutQuery");
            Object q = query.getConstructor().newInstance();
            query.getMethod("setPackage", String.class).invoke(q, x.pkg);
            query.getMethod("setActivity", ComponentName.class).invoke(q, new ComponentName(x.pkg, x.cls));
            query.getMethod("setQueryFlags", int.class).invoke(q, 1 | 8); // dynamic and from the manifest
            List<?> all = (List<?>) LauncherApps.class.getMethod("getShortcuts", query, UserHandle.class).invoke(apps, q, x.user);
            ArrayList<Object> out = new ArrayList<Object>();
            if (all != null) for (Object s : all) if (out.size() < 3 && (Boolean) s.getClass().getMethod("isEnabled").invoke(s)) out.add(s);
            return out;
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    static String label(Object shortcut) {
        try {
            CharSequence s = (CharSequence) shortcut.getClass().getMethod("getShortLabel").invoke(shortcut);
            return s == null ? "" : s.toString().trim();
        } catch (Exception e) {
            return "";
        }
    }

    static void open(LauncherApps apps, Object shortcut) throws Exception {
        Method m = LauncherApps.class.getMethod("startShortcut", shortcut.getClass(), android.graphics.Rect.class, android.os.Bundle.class);
        m.invoke(apps, shortcut, null, null);
    }

    // ------------------------------------------------------------ signal

    /** 0 to 4, or -1 when there is nothing to measure. */
    static int signal(Context c) {
        try {
            android.telephony.TelephonyManager t = (android.telephony.TelephonyManager) c.getSystemService(Context.TELEPHONY_SERVICE);
            if (t.getSimState() != android.telephony.TelephonyManager.SIM_STATE_READY || Build.VERSION.SDK_INT < 28) return -1;
            Object s = android.telephony.TelephonyManager.class.getMethod("getSignalStrength").invoke(t);
            return s == null ? 0 : Math.max(0, Math.min(4, ((android.telephony.SignalStrength) s).getLevel()));
        } catch (Exception e) {
            return -1;
        }
    }

    /** The name of the connected Wi-Fi. Android hides it without the location permission. */
    static String wifi(Context c) {
        try {
            String n = ((android.net.wifi.WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE)).getConnectionInfo().getSSID();
            if (n == null || n.contains("unknown ssid") || n.equals("0x")) return null;
            n = n.startsWith("\"") && n.endsWith("\"") && n.length() > 2 ? n.substring(1, n.length() - 1) : n;
            return n.trim().length() == 0 ? null : n.trim();
        } catch (Exception e) {
            return null;
        }
    }
}
