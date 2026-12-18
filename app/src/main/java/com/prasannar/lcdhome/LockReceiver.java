package com.prasannar.lcdhome;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Draws the lock panel again a few times a day, while the phone is awake anyway. */
public class LockReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        work(c, goAsync(), true);
    }

    static void work(final Context c, final PendingResult r, final boolean weather) {
        new Thread("lcd-lock") {
            @Override
            public void run() {
                try {
                    if (weather) Data.fetchWeather(c);
                    LockArt.refresh(c, true);
                } catch (Throwable t) {
                    Crash.note(c, t);
                } finally {
                    if (r != null) r.finish();
                }
            }
        }.start();
    }
}
