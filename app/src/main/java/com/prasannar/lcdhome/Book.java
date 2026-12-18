package com.prasannar.lcdhome;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.net.Uri;
import android.provider.CallLog;
import android.provider.ContactsContract;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Contacts, call history and contact photos. Call these from a background thread. */
final class Book {
    private static final String T9 = "22233344455566677778889999";

    /** Who a number belongs to. */
    static final class Who {
        String name, kind = "";
        Sys.Face face;
    }

    private Book() {}

    static String digits(String name) {
        StringBuilder b = new StringBuilder();
        for (char c : name.toLowerCase(Locale.ROOT).toCharArray()) {
            if (c >= 'a' && c <= 'z') b.append(T9.charAt(c - 'a'));
            else if (c >= '0' && c <= '9') b.append(c);
        }
        return b.toString();
    }

    private static String tail(String number) {
        String d = number.replaceAll("[^0-9]", "");
        return d.length() > 10 ? d.substring(d.length() - 10) : d;
    }

    private static String kind(Context c, int type, String label) {
        return ContactsContract.CommonDataKinds.Phone.getTypeLabel(c.getResources(), type, label == null ? "" : label).toString();
    }

    static List<Sys.Person> people(Context c) {
        ArrayList<Sys.Person> out = new ArrayList<Sys.Person>();
        Cursor q = c.getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, new String[]{
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY, ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.LABEL,
                ContactsContract.CommonDataKinds.Phone.STARRED}, null, null,
                ContactsContract.CommonDataKinds.Phone.SORT_KEY_PRIMARY);
        if (q == null) return out;
        HashSet<String> seen = new HashSet<String>();
        try {
            while (q.moveToNext()) {
                String name = q.getString(0), number = q.getString(1);
                if (name == null || number == null || number.trim().length() == 0) continue;
                if (!seen.add(name + "|" + tail(number))) continue;
                Sys.Person p = new Sys.Person();
                p.name = name.trim();
                p.number = number.trim();
                p.kind = kind(c, q.getInt(2), q.getString(3));
                p.star = q.getInt(4) == 1;
                p.keys = digits(p.name);
                out.add(p);
            }
        } finally {
            q.close();
        }
        return out;
    }

    private static long day(long t) {
        return (t + TimeZone.getDefault().getOffset(t)) / 86400000L;
    }

    static List<Sys.Log> log(Context c) {
        ArrayList<Sys.Log> out = new ArrayList<Sys.Log>();
        Uri u = CallLog.Calls.CONTENT_URI.buildUpon().appendQueryParameter(CallLog.Calls.LIMIT_PARAM_KEY, "300").build();
        Cursor q = c.getContentResolver().query(u, new String[]{CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER,
                CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION}, null, null, CallLog.Calls.DATE + " DESC");
        if (q == null) return out;
        try {
            while (q.moveToNext() && out.size() < 300) {
                Sys.Log l = new Sys.Log();
                l.name = q.getString(0) == null ? "" : q.getString(0).trim();
                l.number = q.getString(1) == null ? "" : q.getString(1).trim();
                if (l.number.startsWith("-")) l.number = ""; // Private and unknown callers
                switch (q.getInt(2)) {
                    case 1: case 7: l.kind = Sys.Log.IN; break;
                    case 2: l.kind = Sys.Log.OUT; break;
                    case 3: l.kind = Sys.Log.MISSED; break;
                    case 5: l.kind = Sys.Log.DECLINED; break;
                    case 6: l.kind = Sys.Log.BLOCKED; break;
                    default: continue;
                }
                l.when = q.getLong(3);
                l.secs = q.getInt(4);
                Sys.Log last = out.isEmpty() ? null : out.get(out.size() - 1);
                // Repeats in a row on the same day become one line.
                if (last != null && last.kind == l.kind && l.number.length() > 0 && tail(last.number).equals(tail(l.number))
                        && day(last.when) == day(l.when)) last.times++;
                else out.add(l);
            }
        } finally {
            q.close();
        }
        return out;
    }

    static Who who(Context c, String number) {
        Who w = new Who();
        if (number == null || number.length() == 0) return w;
        ContentResolver r = c.getContentResolver();
        Cursor q = r.query(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)), new String[]{
                ContactsContract.PhoneLookup._ID, ContactsContract.PhoneLookup.DISPLAY_NAME, ContactsContract.PhoneLookup.TYPE,
                ContactsContract.PhoneLookup.LABEL}, null, null, null);
        if (q == null) return w;
        try {
            if (!q.moveToFirst()) return w;
            w.name = q.getString(1);
            w.kind = kind(c, q.getInt(2), q.getString(3));
            Uri contact = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, q.getLong(0));
            InputStream in = ContactsContract.Contacts.openContactPhotoInputStream(r, contact, true);
            if (in != null) {
                try {
                    Bitmap b = BitmapFactory.decodeStream(in);
                    if (b != null) w.face = face(b);
                } finally {
                    in.close();
                }
            }
        } catch (Exception e) {
            Crash.note(c, e);
        } finally {
            q.close();
        }
        return w;
    }

    private static final int[][] B = {
            {0, 32, 8, 40, 2, 34, 10, 42}, {48, 16, 56, 24, 50, 18, 58, 26}, {12, 44, 4, 36, 14, 46, 6, 38},
            {60, 28, 52, 20, 62, 30, 54, 22}, {3, 35, 11, 43, 1, 33, 9, 41}, {51, 19, 59, 27, 49, 17, 57, 25},
            {15, 47, 7, 39, 13, 45, 5, 37}, {63, 31, 55, 23, 61, 29, 53, 21}};

    /** Turns a photo into LCD dots. */
    static Sys.Face face(Bitmap b) {
        int w = 88, h = 88;
        Bitmap small = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        int side = Math.min(b.getWidth(), b.getHeight());
        int x0 = (b.getWidth() - side) / 2, y0 = (b.getHeight() - side) / 2;
        // Halve step by step first, so fine detail averages out instead of sparkling.
        Bitmap s = Bitmap.createBitmap(b, x0, y0, side, side);
        while (s.getWidth() >= w * 2) s = Bitmap.createScaledBitmap(s, s.getWidth() / 2, s.getHeight() / 2, true);
        new Canvas(small).drawBitmap(s, null, new Rect(0, 0, w, h), new Paint(Paint.FILTER_BITMAP_FLAG));
        int[] px = new int[w * h];
        small.getPixels(px, 0, w, 0, 0, w, h);
        float[] v = new float[w * h];
        int[] count = new int[256];
        for (int i = 0; i < px.length; i++) {
            int p = px[i];
            v[i] = 0.30f * (p >> 16 & 255) + 0.59f * (p >> 8 & 255) + 0.11f * (p & 255);
            count[Math.min(255, (int) v[i])]++;
        }
        // Stretch contrast between the darkest and brightest few percent.
        int cut = px.length / 33, lo = 0, hi = 255;
        for (int n = 0; lo < 255 && (n += count[lo]) < cut; ) lo++;
        for (int n = 0; hi > 0 && (n += count[hi]) < cut; ) hi--;
        float span = Math.max(24, hi - lo);
        Sys.Face f = new Sys.Face();
        f.w = w;
        f.h = h;
        f.ink = new boolean[w * h];
        for (int i = 0; i < v.length; i++) f.ink[i] = (v[i] - lo) / span * 60 > B[i / w & 7][i % w & 7] + 0.5f;
        return f;
    }
}
