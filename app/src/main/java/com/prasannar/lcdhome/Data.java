package com.prasannar.lcdhome;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.provider.CalendarContract;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONObject;

/** Reads the calendar and the weather. Call it away from the main thread. */
final class Data {
    /** Chennai. Change these two numbers for another city. */
    private static final String LAT = "13.08", LON = "80.27";

    private Data() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("lcd", Context.MODE_PRIVATE);
    }

    static Calendar midnight() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c;
    }

    static boolean calendarAllowed(Context c) {
        return c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED;
    }

    /** What is still to come from today on, for this many days. Null when the calendar does not answer. */
    static List<Sys.Event> events(Context x, int span) {
        boolean whole = !"0".equals(prefs(x).getString("ui.cal.allday", "1"));
        Calendar c = midnight();
        long from = c.getTimeInMillis(), now = System.currentTimeMillis();
        Calendar last = midnight();
        last.add(Calendar.DAY_OF_YEAR, span);
        long to = last.getTimeInMillis() - 1;
        // All-day events are stored at UTC midnight, so compare dates instead of moments.
        Calendar u = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        u.clear();
        u.set(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        long day = u.getTimeInMillis();
        ArrayList<Sys.Event> out = new ArrayList<Sys.Event>();
        Cursor q = CalendarContract.Instances.query(x.getContentResolver(), new String[]{
                CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY}, from, to);
        if (q == null) return null;
        try {
            while (q.moveToNext()) {
                Sys.Event e = new Sys.Event();
                e.title = q.getString(0) == null ? "No title" : q.getString(0);
                e.begin = q.getLong(1);
                e.end = q.getLong(2);
                e.allDay = q.getInt(3) == 1;
                if (e.allDay) {
                    if (!whole || e.end <= day || e.begin >= day + span * 86400000L) continue;
                    // Move it to local midnight, so it lands on the right day.
                    Calendar at = midnight();
                    at.add(Calendar.DAY_OF_YEAR, (int) Math.max(0, (e.begin - day) / 86400000L));
                    e.begin = at.getTimeInMillis();
                } else if (e.end < now) continue;
                boolean twice = false;
                for (Sys.Event o : out) if (o.title.equals(e.title) && o.begin == e.begin) twice = true;
                if (!twice) out.add(e);
            }
        } finally {
            q.close();
        }
        Collections.sort(out, new Comparator<Sys.Event>() {
            @Override
            public int compare(Sys.Event p, Sys.Event r) {
                boolean same = Nav.sameDay(p.begin, r.begin);
                if (same && p.allDay != r.allDay) return p.allDay ? 1 : -1;
                return p.begin < r.begin ? -1 : p.begin > r.begin ? 1 : 0;
            }
        });
        return out;
    }

    /** The saved forecast, from today on. Empty when there is none. */
    static List<Sys.Day> weather(Context x) {
        return parse(prefs(x).getString("weather", ""));
    }

    /** Gets a new forecast when the saved one is over three hours old. True when it changed. */
    static boolean fetchWeather(Context x) {
        SharedPreferences prefs = prefs(x);
        long age = System.currentTimeMillis() - prefs.getLong("weatherAt", 0);
        boolean have = !weather(x).isEmpty();
        if (age >= 0 && age < 3 * 3600000L && have) return false;
        // With battery saver on, an older forecast is good enough.
        if (have && ((android.os.PowerManager) x.getSystemService(Context.POWER_SERVICE)).isPowerSaveMode()) return false;
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL("https://api.open-meteo.com/v1/forecast?latitude=" + LAT + "&longitude=" + LON
                    + "&daily=weather_code,temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=6").openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            InputStream in = c.getInputStream();
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            for (int n; (n = in.read(buf)) > 0; ) b.write(buf, 0, n);
            String s = b.toString("UTF-8");
            if (parse(s).isEmpty()) return false;
            prefs.edit().putString("weather", s).putLong("weatherAt", System.currentTimeMillis()).apply();
            return true;
        } catch (Exception e) {
            android.util.Log.w("LcdHome", "weather not reachable", e);
            return false;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static List<Sys.Day> parse(String s) {
        ArrayList<Sys.Day> out = new ArrayList<Sys.Day>();
        if (s == null || s.length() == 0) return out;
        try {
            JSONObject d = new JSONObject(s).getJSONObject("daily");
            JSONArray time = d.getJSONArray("time"), code = d.getJSONArray("weather_code"),
                    hi = d.getJSONArray("temperature_2m_max"), lo = d.getJSONArray("temperature_2m_min");
            long today = midnight().getTimeInMillis();
            for (int i = 0; i < time.length(); i++) {
                String[] p = time.getString(i).split("-");
                Calendar c = midnight();
                c.set(Integer.parseInt(p[0]), Integer.parseInt(p[1]) - 1, Integer.parseInt(p[2]));
                if (c.getTimeInMillis() < today) continue;
                Sys.Day v = new Sys.Day();
                v.date = c.getTimeInMillis();
                v.code = code.getInt(i);
                v.hi = (int) Math.round(hi.getDouble(i));
                v.lo = (int) Math.round(lo.getDouble(i));
                out.add(v);
            }
        } catch (Exception e) {
            out.clear();
        }
        return out;
    }
}
