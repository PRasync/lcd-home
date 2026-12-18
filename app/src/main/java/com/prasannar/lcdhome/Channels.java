package com.prasannar.lcdhome;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.media.AudioAttributes;
import android.net.Uri;
import java.lang.reflect.Constructor;

/** Notification channels came with Android 8, newer than the library this app is compiled against. */
final class Channels {
    private Channels() {}

    static Notification.Builder builder(Context c, NotificationManager m, String id, String name, int importance) throws Exception {
        Class<?> k = Class.forName("android.app.NotificationChannel");
        Object ch = k.getConstructor(String.class, CharSequence.class, int.class).newInstance(id, name, importance);
        // Android itself plays the ringtone.
        k.getMethod("setSound", Uri.class, AudioAttributes.class).invoke(ch, null, null);
        NotificationManager.class.getMethod("createNotificationChannel", k).invoke(m, ch);
        Constructor<Notification.Builder> b = Notification.Builder.class.getConstructor(Context.class, String.class);
        return b.newInstance(c, id);
    }
}
