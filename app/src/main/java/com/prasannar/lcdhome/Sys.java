package com.prasannar.lcdhome;

import java.util.List;

/** Everything the UI needs from the phone. The UI itself never touches Android. */
interface Sys extends Panel.Choices {
    // Access the person grants by hand.
    int A_HOME = 0, A_NOTES = 1, A_WRITE = 2, A_CAL = 3, A_USAGE = 4, A_DND = 5, A_PHONE = 6, A_WIFI = 7;
    // What to do with the current call.
    int C_ANSWER = 0, C_DECLINE = 1, C_END = 2, C_MUTE = 3, C_SPEAKER = 4, C_BLUETOOTH = 5, C_HOLD = 6, C_ADD = 7, C_SWAP = 8,
            C_MERGE = 9, C_SILENCE = 10, C_SHOW = 11;
    // Quick tiles.
    int T_WIFI = 0, T_DATA = 1, T_BT = 2, T_DND = 3, T_TORCH = 4, T_ROTATE = 5, T_PLANE = 6, T_HOTSPOT = 7,
            T_LOCATION = 8, T_SAVER = 9, T_RING = 10, T_VOLUME = 11;
    // Stock pages we can open.
    int P_SETTINGS = 0, P_BATTERY = 1, P_SECURITY = 2, P_APPINFO = 3, P_CLOCK = 4, P_CALENDAR = 5, P_WIFI = 6;

    final class App {
        String label, pkg, cls, key;
        Object user;
        /** One of the groups in Kinds. */
        int kind;
    }

    final class Note {
        String key, pkg, app, title, text;
        long when;
        boolean person, clearable;
        String[] actions = new String[0];
        /** For each action: true when it takes typed text. */
        boolean[] replies = new boolean[0];
        /** A login code in the text, or null. */
        String code;
        Object raw;
    }

    final class Event {
        String title;
        long begin, end;
        boolean allDay;
    }

    final class Day {
        long date;
        int code, hi, lo;
    }

    /** Minutes one app was in front. */
    final class Use {
        String pkg, label;
        int minutes;
    }

    /** Numbers for the insights page. Arrays run from oldest to newest, -1 means no data for that slot. */
    final class Stats {
        String[] marks;
        int[] screen, unlocks, rest, notes;
        /** Daily average of the stretch before, or -1. */
        int screenBefore = -1, unlocksBefore = -1;
        List<Use> apps;
        /** How many days the app minutes cover. */
        int appDays = 1;
    }

    final class Media {
        String title, artist;
        boolean playing;
        long pos, len;
    }

    final class Person {
        String name, number, kind;
        boolean star;
        /** The name typed on a keypad: "Amma" is 2662. */
        String keys;
    }

    final class Log {
        static final int IN = 0, OUT = 1, MISSED = 2, DECLINED = 3, BLOCKED = 4;
        /** Empty when the number is not saved. */
        String name, number;
        int kind, secs, times = 1;
        long when;
    }

    /** A contact photo as ink and no ink. */
    final class Face {
        int w, h;
        boolean[] ink;
    }

    final class Talk {
        static final int RINGING = 0, DIALING = 1, ACTIVE = 2, HOLD = 3, PICK_SIM = 4, ENDED = 5;
        int state;
        String name = "", number = "", kind = "", sim = "";
        long since;
        /** How long the call was, once it has ended. */
        long length;
        boolean saved, muted, speaker, bluetooth, bluetoothThere, canHold, canMerge;
        /** Name on the other line, or null. */
        String other;
        List<String> sims;
        Face face;
    }

    /** The call in front, or null. */
    Talk talk();

    void callCmd(int c);

    void declineWith(String sms);

    void tone(char key);

    void pickSim(int i);

    void dial(String number);

    List<Person> people();

    List<Log> log();

    /** False when Android has not let us read calls and contacts. */
    boolean callsReadable();

    /** True after a crash in the call code. The phone's own app handles calls until it is resumed. */
    boolean callsPaused();

    /** The list of calls was opened, so the missed call notice can go. */
    void seenCalls();

    void message(String number);

    void saveNumber(String number);

    void copy(String text);

    /** Closes a screen that was opened by another app or by a call. */
    void leave();

    long now();

    int battery();

    boolean charging();

    /** Name of the mobile network. */
    String network();

    /** Signal from 0 to 4, or -1 without a SIM or in plane mode. */
    int signal();

    boolean onWifi();

    /** Null when Android does not tell. */
    String wifiName();

    /** The SIMs that can call. Empty until LCD Home is the phone app. */
    List<String> sims();

    /** Next alarm in millis, or 0. */
    long alarm();

    List<App> apps();

    void launch(App a);

    /** The app's own icon as dots. Null while it loads, or when it makes no readable picture. */
    Face art(App a);

    /** What the app offers on a long press, like a new chat. At most three. */
    List<String> shortcuts(App a);

    void openShortcut(App a, int i);

    void appInfo(App a);

    void uninstall(App a);

    List<Note> notes();

    void openNote(Note n);

    void noteAction(Note n, int i);

    void reply(Note n, int i, String text);

    void copyCode(String code);

    void dismiss(Note n);

    void clearNotes();

    /** Null when nothing is playing. */
    Media media();

    /** -1 previous, 0 play or pause, 1 next. */
    void mediaCmd(int c);

    /** Turns the screen off. The first time, Android asks to let LCD Home do that. */
    void lockScreen();

    /** Asks for, or gives back, the right to turn the screen off. */
    void lockAdmin(boolean on);

    List<Event> events();

    List<Day> weather();

    int unlocks();

    /** Longest time today with the screen off, in minutes. */
    int restMinutes();

    int noteCount();

    /** 0 today, 1 week, 2 month. Null while it loads. */
    Stats stats(int range);

    void loadStats(int range);

    /** Reads the calendar again after a setting changed. */
    void reloadCalendar();

    String version();

    /** A soft click. Keys sound a little different from buttons. */
    void click(boolean key);

    /** True when the phone is set to show no animations. */
    boolean still();

    void saveSetup();

    void loadSetup();

    int screenMinutes();

    /** False in the tap-to-install build, which has no notification access. */
    boolean notesBuild();

    boolean has(int access);

    void ask(int access);

    /** 1 to 12. */
    int bright();

    void setBright(int v);

    int sound();

    void setSound(int v);

    boolean tileOn(int tile);

    String tileWord(int tile);

    void tapTile(int tile);

    void open(int page);

    /** Events of today and tomorrow, for the lock screen. */
    List<Event> lockEvents();

    /** Puts the LCD panel on the lock screen, or takes it off. */
    void lockApply(boolean on);

    /** A choice about the lock screen changed. */
    void lockChanged();

    /** The lock screen page opened, so its photo is needed. */
    void lockShown();

    /** Asks for the photo that goes behind the panel. */
    void pickPhoto();

    String pref(String key, String fallback);

    void setPref(String key, String value);
}
