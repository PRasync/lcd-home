package com.prasannar.lcdhome;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.WallpaperManager;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Point;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import android.widget.RemoteViews;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;

/**
 * Puts the panel on the lock screen: as the lock picture, and as a widget for LockStar.
 * Call it away from the main thread. The panel itself is drawn by Panel.
 */
final class LockArt {
    /** WallpaperManager.FLAG_LOCK, added in Android 7. */
    private static final int LOCK = 2;
    private static final int IMMUTABLE = 0x04000000;

    private LockArt() {}

    static boolean on(Context c) {
        return "1".equals(Data.prefs(c).getString("ui.lock.on", "0"));
    }

    private static Panel panel(Context c) {
        final SharedPreferences p = Data.prefs(c);
        return new Panel(new Panel.Choices() {
            @Override
            public String pref(String key, String fallback) {
                return p.getString("ui." + key, fallback);
            }
        }, System.currentTimeMillis(), Data.calendarAllowed(c) ? Data.events(c, 2) : null, Data.weather(c));
    }

    private static Point screen(Context c) {
        Point p = new Point();
        ((WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealSize(p);
        return p.x <= p.y ? p : new Point(p.y, p.x);
    }

    /** Draws again whatever is in use, and plans the next time. Widgets that still say the same are left alone unless all is set. */
    static synchronized void refresh(Context from, boolean all) {
        Context c = from.getApplicationContext();
        try {
            int[] ids = AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, PanelWidget.class));
            if (!on(c) && ids.length == 0) {
                plan(c, 0);
                return;
            }
            Panel p = panel(c);
            if (ids.length > 0 && (all || !p.sign().equals(Data.prefs(c).getString("widgetSign", "")))) {
                widgets(c, p, ids);
                Data.prefs(c).edit().putString("widgetSign", p.sign()).apply();
            }
            if (on(c)) {
                if (replaced(c)) Data.prefs(c).edit().putString("ui.lock.on", "0").apply();
                else if (!sign(c, p).equals(Data.prefs(c).getString("lockSign", ""))) hang(c, p);
            }
            plan(c, p.next());
        } catch (Exception e) {
            Crash.note(c, e);
            plan(c, System.currentTimeMillis() + 3600000L);
        }
    }

    // ------------------------------------------------------------ the lock picture

    /** Puts the picture up for the first time. Returns false when the phone refuses. */
    static synchronized boolean put(Context from) {
        Context c = from.getApplicationContext();
        try {
            Panel p = panel(c);
            hang(c, p);
            Data.prefs(c).edit().putString("ui.lock.on", "1").apply();
            plan(c, p.next());
            return true;
        } catch (Exception e) {
            Crash.note(c, e);
            return false;
        }
    }

    /** Takes the picture off. The lock screen then shows the home picture. */
    static synchronized boolean takeOff(Context from) {
        Context c = from.getApplicationContext();
        try {
            boolean ours = !replaced(c);
            Data.prefs(c).edit().putString("ui.lock.on", "0").remove("lockSign").remove("lockId").apply();
            if (ours) WallpaperManager.class.getMethod("clear", int.class).invoke(WallpaperManager.getInstance(c), LOCK);
            refresh(c, false);
            return true;
        } catch (Exception e) {
            Crash.note(c, e);
            return false;
        }
    }

    private static String sign(Context c, Panel p) {
        Point s = screen(c);
        return p.sign() + "|" + s.x + "x" + s.y + "|" + Data.prefs(c).getString("ui.lock.photo", "");
    }

    private static int id(Context c) throws Exception {
        return (Integer) WallpaperManager.class.getMethod("getWallpaperId", int.class).invoke(WallpaperManager.getInstance(c), LOCK);
    }

    /** True when another lock picture was chosen after ours. Then ours must stay away. */
    private static boolean replaced(Context c) throws Exception {
        int ours = Data.prefs(c).getInt("lockId", -1);
        return ours > 0 && id(c) != ours;
    }

    private static void hang(Context c, Panel p) throws Exception {
        Point s = screen(c);
        Bitmap b = Bitmap.createBitmap(s.x, s.y, Bitmap.Config.ARGB_8888);
        Brush g = new Brush(c);
        g.canvas = new Canvas(b);
        g.k = s.x / Pen.W;
        if (p.back == Panel.PHOTO) g.photo = photo(c, 1);
        p.picture(g, s.y / g.k);
        WallpaperManager m = WallpaperManager.getInstance(c);
        if (!m.isWallpaperSupported()) throw new IllegalStateException("no wallpaper on this phone");
        int set = (Integer) WallpaperManager.class.getMethod("setBitmap", Bitmap.class, Rect.class, boolean.class, int.class)
                .invoke(m, b, null, true, LOCK);
        b.recycle();
        if (set == 0) throw new IllegalStateException("the phone refused the lock picture");
        // A different number later means that another picture was chosen.
        Data.prefs(c).edit().putString("lockSign", sign(c, p)).putInt("lockId", id(c)).apply();
    }

    // ------------------------------------------------------------ the photo behind it

    private static File file(Context c) {
        return new File(c.getFilesDir(), "lock-photo.jpg");
    }

    /** The saved photo, at one over this many of its size. Null when there is none. */
    static Bitmap photo(Context c, int part) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = part;
        return file(c).exists() ? BitmapFactory.decodeFile(file(c).getPath(), o) : null;
    }

    /** Keeps a copy of the chosen photo, no bigger than needed, inside this app. */
    static void keepPhoto(Context from, Uri uri) throws Exception {
        Context c = from.getApplicationContext();
        Point s = screen(c);
        Bitmap b = decode(c, uri, s.x, s.y);
        if (b == null) throw new IllegalArgumentException("not a photo");
        FileOutputStream f = new FileOutputStream(file(c));
        try {
            b.compress(Bitmap.CompressFormat.JPEG, 92, f);
        } finally {
            f.close();
        }
        Data.prefs(c).edit().putString("ui.lock.photo", String.valueOf(System.currentTimeMillis())).putString("ui.lock.back", String.valueOf(Panel.PHOTO)).apply();
    }

    /** Never loads the full size. A 200 MP photo would not fit in memory. */
    private static Bitmap decode(Context c, Uri uri, final int w, final int h) throws Exception {
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            // ImageDecoder also turns the photo the right way up.
            final Class<?> decoder = Class.forName("android.graphics.ImageDecoder"), source = Class.forName("android.graphics.ImageDecoder$Source"),
                    heard = Class.forName("android.graphics.ImageDecoder$OnHeaderDecodedListener");
            Object from = decoder.getMethod("createSource", android.content.ContentResolver.class, Uri.class).invoke(null, c.getContentResolver(), uri);
            Object listener = Proxy.newProxyInstance(heard.getClassLoader(), new Class<?>[]{heard}, new InvocationHandler() {
                @Override
                public Object invoke(Object me, Method m, Object[] a) throws Throwable {
                    if (!m.getName().equals("onHeaderDecoded")) {
                        return m.getName().equals("hashCode") ? (Object) System.identityHashCode(me) : m.getName().equals("equals") ? (Object) (me == a[0]) : "photo";
                    }
                    Object size = Class.forName("android.graphics.ImageDecoder$ImageInfo").getMethod("getSize").invoke(a[1]);
                    int iw = ((android.util.Size) size).getWidth(), ih = ((android.util.Size) size).getHeight();
                    float k = Math.min(1, Math.max((float) w / iw, (float) h / ih));
                    decoder.getMethod("setTargetSize", int.class, int.class).invoke(a[0], Math.max(1, Math.round(iw * k)), Math.max(1, Math.round(ih * k)));
                    decoder.getMethod("setAllocator", int.class).invoke(a[0], 1); // ALLOCATOR_SOFTWARE
                    return null;
                }
            });
            return (Bitmap) decoder.getMethod("decodeBitmap", source, heard).invoke(null, from, listener);
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        read(c, uri, o);
        o.inSampleSize = 1;
        while (o.outWidth / (o.inSampleSize * 2) >= w && o.outHeight / (o.inSampleSize * 2) >= h) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        return read(c, uri, o);
    }

    private static Bitmap read(Context c, Uri uri, BitmapFactory.Options o) throws Exception {
        InputStream in = c.getContentResolver().openInputStream(uri);
        try {
            return BitmapFactory.decodeStream(in, null, o);
        } finally {
            if (in != null) in.close();
        }
    }

    // ------------------------------------------------------------ the widget

    private static void widgets(Context c, Panel p, int[] ids) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        DisplayMetrics d = c.getResources().getDisplayMetrics();
        float k = screen(c).x / Pen.W;
        for (int id : ids) {
            Bundle o = m.getAppWidgetOptions(id);
            float w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) * d.density / k;
            float h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) * d.density / k;
            if (w < 40) w = 316;
            if (h < 20) h = 180;
            w = Math.max(150, Math.min(Pen.W, w));
            h = p.fitInto(w, h);
            Bitmap b = Bitmap.createBitmap(Math.round(w * k), Math.round(h * k), Bitmap.Config.ARGB_8888);
            Brush g = new Brush(c);
            g.canvas = new Canvas(b);
            g.k = k;
            p.draw(g, 0, 0, w);
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.panel);
            v.setImageViewBitmap(R.id.panel, b);
            v.setContentDescription(R.id.panel, p.words());
            v.setOnClickPendingIntent(R.id.panel, PendingIntent.getActivity(c, 1, new Intent(c, HomeActivity.class), PendingIntent.FLAG_UPDATE_CURRENT | IMMUTABLE));
            m.updateAppWidget(id, v);
        }
    }

    // ------------------------------------------------------------ the next time

    /** Zero cancels. */
    private static void plan(Context c, long at) {
        AlarmManager a = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent p = PendingIntent.getBroadcast(c, 0, new Intent(c, LockReceiver.class), PendingIntent.FLAG_UPDATE_CURRENT | IMMUTABLE);
        if (at == 0) a.cancel(p);
        // Never wakes the phone. It waits until something else has, or until the screen goes on.
        else a.set(AlarmManager.RTC, at, p);
    }
}
