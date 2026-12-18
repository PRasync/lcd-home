package com.prasannar.lcdhome;

import android.content.ComponentName;
import java.util.Collections;
import java.util.List;

/** Stand-in for the tap-to-install build, which cannot read notifications at all. */
final class NoteService {
    static final boolean PRESENT = false;
    static final NoteService live = null;

    private NoteService() {}

    static List<Sys.Note> notes() {
        return Collections.emptyList();
    }

    static void rebind(ComponentName me) {}

    static void want(boolean on) {}

    static void catchUp() {}

    static int pending() {
        return 0;
    }

    void cancelNotification(String key) {}

    void cancelAllNotifications() {}
}
