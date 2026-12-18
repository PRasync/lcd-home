package com.prasannar.lcdhome;

import android.content.Context;
import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;

/** Keeps the last error in the app's own folder so it can be shown on screen. */
final class Crash {
    private Crash() {}

    static String text(Throwable t) {
        StringWriter w = new StringWriter();
        t.printStackTrace(new PrintWriter(w));
        return w.toString();
    }

    static void note(Context c, Throwable t) {
        android.util.Log.e("LcdHome", "caught", t);
        try {
            FileOutputStream f = new FileOutputStream(new File(c.getFilesDir(), "last-error.txt"));
            f.write(text(t).getBytes("UTF-8"));
            f.close();
        } catch (Exception ignored) {
            // Nothing more we can do.
        }
    }
}
