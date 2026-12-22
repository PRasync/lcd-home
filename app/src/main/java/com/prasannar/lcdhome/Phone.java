package com.prasannar.lcdhome;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityOptions;
import android.app.AlarmManager;
import android.app.AppOpsManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.app.admin.DevicePolicyManager;
import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.ContentObserver;
import android.graphics.Bitmap;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.PowerManager;
import android.os.Process;
import android.os.UserHandle;
import android.os.UserManager;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.provider.Settings;
import android.view.KeyEvent;
import android.service.notification.StatusBarNotification;
import android.telecom.PhoneAccount;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import android.telephony.TelephonyManager;
import android.widget.Toast;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Answers the UI's questions with real Android data. Slow work runs on its own thread. */
final class Phone implements Sys {
    private final Activity a;
    private final boolean home;
    private final SharedPreferences prefs;
    private final AudioManager audio;
    private final NotificationManager notes;
    private final ConnectivityManager net;
    private final LauncherApps launcher;
    private final HandlerThread thread = new HandlerThread("lcd-data");
    private Handler work;
    private Runnable changed;

    private volatile List<App> apps = Collections.emptyList();
    private volatile List<Event> events = Collections.emptyList(), lockEvents = Collections.emptyList();
    private volatile List<Day> days = Collections.emptyList();
    private static volatile List<Person> people = Collections.emptyList();
    private static volatile List<Log> log = Collections.emptyList();
    private volatile int unlocks = 0, minutes = 0, rest = 0, battery = 100;
    private final Stats[] stats = new Stats[3];
    private volatile boolean charging, torch;
    private final boolean[] access = new boolean[8];
    private volatile int signal = -1;
    private volatile boolean wifi;
    private volatile String wifiName, carrier = "";
    private volatile List<PhoneAccountHandle> sims = Collections.emptyList();
    private volatile List<String> simNames = Collections.emptyList();
    private final java.util.Map<String, Object> art = new java.util.concurrent.ConcurrentHashMap<String, Object>();
    private List<Object> shortcuts = Collections.emptyList();
    private volatile boolean listening;

    // What has to be read again. Android tells us when one of these changes, so coming home costs almost nothing.
    private static final int CALENDAR = 0, CALLS = 1, CONTACTS = 2;
    private final boolean[] dirty = {true, true, true};
    private final Watch[] watch = new Watch[3];
    /** An event ends or a day begins at this time. */
    private long eventsUntil;
    private boolean lockDue = true;
    private long lockAt;

    private final class Watch extends ContentObserver {
        final int what;

        Watch(int what) {
            super(null);
            this.what = what;
        }

        @Override
        public void onChange(boolean self) {
            dirty[what] = true;
            if (!listening) return;
            work.removeCallbacks(catchUp);
            work.postDelayed(catchUp, 800);
        }
    }

    private void watch(int what, Uri uri, String permission) {
        if (watch[what] != null || a.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) return;
        try {
            Watch w = new Watch(what);
            a.getContentResolver().registerContentObserver(uri, true, w);
            watch[what] = w;
        } catch (SecurityException e) {
            Crash.note(a, e);
        }
    }

    /** True once after a change, or every time when Android would not let us watch. */
    private boolean due(int what) {
        boolean d = dirty[what] || watch[what] == null;
        dirty[what] = false;
        return d;
    }
    private String torchId;
    private MediaController player;
    /** Behind the panel in the lock screen preview. */
    volatile Bitmap photo;

    Phone(Activity a, boolean home) {
        this.a = a;
        this.home = home;
        prefs = a.getSharedPreferences("lcd", Context.MODE_PRIVATE);
        audio = (AudioManager) a.getSystemService(Context.AUDIO_SERVICE);
        notes = (NotificationManager) a.getSystemService(Context.NOTIFICATION_SERVICE);
        net = (ConnectivityManager) a.getSystemService(Context.CONNECTIVITY_SERVICE);
        launcher = (LauncherApps) a.getSystemService(Context.LAUNCHER_APPS_SERVICE);
    }

    private final BroadcastReceiver ticks = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_BATTERY_CHANGED.equals(i.getAction())) readBattery(i);
            else readLink();
            if (home && Intent.ACTION_TIME_TICK.equals(i.getAction())) hearMusic();
            changed.run();
        }
    };

    private final LauncherApps.Callback packages = new LauncherApps.Callback() {
        @Override
        public void onPackageRemoved(String p, UserHandle u) { loadApps(); }

        @Override
        public void onPackageAdded(String p, UserHandle u) { loadApps(); }

        @Override
        public void onPackageChanged(String p, UserHandle u) { loadApps(); }

        @Override
        public void onPackagesAvailable(String[] p, UserHandle u, boolean r) { loadApps(); }

        @Override
        public void onPackagesUnavailable(String[] p, UserHandle u, boolean r) { loadApps(); }
    };

    private final CameraManager.TorchCallback torchWatch = new CameraManager.TorchCallback() {
        @Override
        public void onTorchModeChanged(String id, boolean on) {
            if (!id.equals(torchId)) return;
            torch = on;
            changed.run();
        }
    };

    private final MediaController.Callback playerWatch = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState s) { changed.run(); }

        @Override
        public void onMetadataChanged(MediaMetadata m) { changed.run(); }

        @Override
        public void onSessionDestroyed() {
            findPlayer();
            changed.run();
        }
    };

    // ------------------------------------------------------------ life

    void start(Runnable onChange) {
        changed = onChange;
        thread.start();
        work = new Handler(thread.getLooper());
        Bus.add(onChange);
        if (!home) return;
        try {
            launcher.registerCallback(packages);
        } catch (Exception e) {
            Crash.note(a, e);
        }
        days = Data.weather(a);
        loadApps();
    }

    /** Listens to the phone only while this screen is in front. Nothing runs behind other apps. */
    void show() {
        if (listening) return;
        listening = true;
        if (home) NoteService.want(true);
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(AudioManager.RINGER_MODE_CHANGED_ACTION);
        f.addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED);
        Intent now = listen(f);
        if (now != null && Intent.ACTION_BATTERY_CHANGED.equals(now.getAction())) readBattery(now);
        if (!home) return;
        try {
            CameraManager cam = (CameraManager) a.getSystemService(Context.CAMERA_SERVICE);
            for (String id : cam.getCameraIdList()) {
                Boolean flash = cam.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (flash != null && flash) {
                    torchId = id;
                    break;
                }
            }
            cam.registerTorchCallback(torchWatch, new Handler());
        } catch (Exception e) {
            Crash.note(a, e);
        }
    }

    void hide() {
        if (!listening) return;
        listening = false;
        if (home) NoteService.want(false);
        try {
            a.unregisterReceiver(ticks);
            if (home) ((CameraManager) a.getSystemService(Context.CAMERA_SERVICE)).unregisterTorchCallback(torchWatch);
            if (player != null) player.unregisterCallback(playerWatch);
        } catch (Exception e) {
            Crash.note(a, e);
        }
        player = null;
    }

    /** Android 13 and later want to know that other apps may not send to this receiver. */
    private Intent listen(IntentFilter f) {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            try {
                return (Intent) Context.class.getMethod("registerReceiver", BroadcastReceiver.class, IntentFilter.class, int.class)
                        .invoke(a, ticks, f, 4); // RECEIVER_NOT_EXPORTED
            } catch (Exception e) {
                Crash.note(a, e);
            }
        }
        return a.registerReceiver(ticks, f);
    }

    void resume() {
        readAccess();
        readLink();
        readSims();
        watch(CALENDAR, CalendarContract.CONTENT_URI, Manifest.permission.READ_CALENDAR);
        watch(CALLS, CallLog.Calls.CONTENT_URI, Manifest.permission.READ_CALL_LOG);
        watch(CONTACTS, ContactsContract.Contacts.CONTENT_URI, Manifest.permission.READ_CONTACTS);
        if (home) {
            findPlayer();
            hearMusic();
        }
        work.removeCallbacks(catchUp);
        work.post(catchUp);
    }

    /** Reads only what changed since the last time. */
    private final Runnable catchUp = new Runnable() {
        @Override
        public void run() {
            try {
                if (access[A_PHONE] && callsReadable()) {
                    if (due(CALLS)) log = Book.log(a);
                    if (due(CONTACTS) || people.isEmpty()) people = Book.people(a);
                }
                if (home) {
                    NoteService.catchUp();
                    long now = System.currentTimeMillis();
                    if (access[A_CAL] && (due(CALENDAR) || now >= eventsUntil)) {
                        readEvents();
                        lockDue = true;
                    }
                    if (access[A_USAGE]) readUsage();
                    days = Data.weather(a);
                }
            } catch (Exception e) {
                Crash.note(a, e);
            }
            changed.run();
            if (!home) return;
            if (Data.fetchWeather(a)) {
                days = Data.weather(a);
                lockDue = true;
                changed.run();
            }
            if (lockDue || !Nav.sameDay(lockAt, System.currentTimeMillis())) {
                lockDue = false;
                lockAt = System.currentTimeMillis();
                LockArt.refresh(a, false);
                changed.run();
            }
        }
    };

    void stop() {
        hide();
        try {
            if (home) launcher.unregisterCallback(packages);
            for (Watch w : watch) if (w != null) a.getContentResolver().unregisterContentObserver(w);
        } catch (Exception e) {
            Crash.note(a, e);
        }
        Bus.remove(changed);
        thread.quitSafely();
    }

    private void say(String t) {
        Toast.makeText(a, t, Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------ data

    /** What the app says about itself: game, video and so on. Newer than the SDK used here. */
    private static int category(ApplicationInfo i) {
        if ((i.flags & ApplicationInfo.FLAG_IS_GAME) != 0) return 0;
        try {
            return ApplicationInfo.class.getField("category").getInt(i);
        } catch (Exception e) {
            return -1;
        }
    }

    private void loadApps() {
        work.post(new Runnable() {
            @Override
            public void run() {
                try {
                    ArrayList<App> out = new ArrayList<App>();
                    UserManager um = (UserManager) a.getSystemService(Context.USER_SERVICE);
                    for (UserHandle u : um.getUserProfiles()) {
                        long serial = um.getSerialNumberForUser(u);
                        for (LauncherActivityInfo i : launcher.getActivityList(null, u)) {
                            if (i.getComponentName().getPackageName().equals(a.getPackageName())) continue;
                            App x = new App();
                            x.label = String.valueOf(i.getLabel()).trim();
                            x.pkg = i.getComponentName().getPackageName();
                            x.cls = i.getComponentName().getClassName();
                            x.user = u;
                            x.key = x.pkg + "/" + x.cls + (u.equals(Process.myUserHandle()) ? "" : "#" + serial);
                            if (x.label.length() == 0) x.label = x.pkg;
                            x.kind = Kinds.of(x.pkg, category(i.getApplicationInfo()));
                            out.add(x);
                        }
                    }
                    final Collator order = Collator.getInstance();
                    Collections.sort(out, new Comparator<App>() {
                        @Override
                        public int compare(App p, App q) {
                            return order.compare(p.label, q.label);
                        }
                    });
                    apps = out;
                    art.clear();
                } catch (Exception e) {
                    Crash.note(a, e);
                }
                changed.run();
            }
        });
    }

    private void readBattery(Intent i) {
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        if (level >= 0 && scale > 0) battery = level * 100 / scale;
        charging = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
    }

    private void readLink() {
        carrier = carrier();
        signal = Extras.signal(a);
        wifi = onLink(ConnectivityManager.TYPE_WIFI);
        wifiName = wifi && access[A_WIFI] ? Extras.wifi(a) : null;
    }

    private void readSims() {
        if (!access[A_PHONE] || a.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return;
        try {
            List<PhoneAccountHandle> all = telecom().getCallCapablePhoneAccounts();
            ArrayList<String> names = new ArrayList<String>();
            for (PhoneAccountHandle h : all) {
                PhoneAccount p = telecom().getPhoneAccount(h);
                String n = p == null || p.getLabel() == null ? "" : p.getLabel().toString().trim();
                names.add(n.length() == 0 ? "SIM " + (names.size() + 1) : n);
            }
            sims = all;
            simNames = names;
        } catch (SecurityException e) {
            Crash.note(a, e);
        }
    }

    private void readEvents() {
        List<Event> e = Data.events(a, "1".equals(pref("cal.range", "0")) ? 7 : 1), l = Data.events(a, 2);
        if (e != null) events = e;
        if (l != null) lockEvents = l;
        Calendar next = Data.midnight();
        next.add(Calendar.DAY_OF_YEAR, 1);
        eventsUntil = next.getTimeInMillis();
        for (Event v : events) if (!v.allDay && v.end > System.currentTimeMillis()) eventsUntil = Math.min(eventsUntil, v.end);
    }

    private void readUsage() {
        Days d = History.todaySoFar(a);
        unlocks = d.unlocks[0];
        minutes = (int) (d.screen[0] / 60000);
        rest = (int) (d.rest[0] / 60000);
    }

    @Override
    public int restMinutes() {
        return rest;
    }

    @Override
    public int noteCount() {
        return History.notesToday(a) + NoteService.pending();
    }

    @Override
    public Stats stats(int range) {
        return range >= 0 && range < 3 ? stats[range] : null;
    }

    @Override
    public void loadStats(final int range) {
        if (range < 0 || range > 2 || !access[A_USAGE]) return;
        work.post(new Runnable() {
            @Override
            public void run() {
                try {
                    stats[range] = History.stats(a, range, NoteService.PRESENT);
                } catch (Exception e) {
                    Crash.note(a, e);
                }
                changed.run();
            }
        });
    }

    @Override
    public void reloadCalendar() {
        if (access[A_CAL]) work.post(new Runnable() {
            @Override
            public void run() {
                try {
                    readEvents();
                } catch (Exception e) {
                    Crash.note(a, e);
                }
                changed.run();
            }
        });
    }

    @Override
    public String version() {
        try {
            return a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    private void findPlayer() {
        try {
            if (player != null) player.unregisterCallback(playerWatch);
            player = null;
            if (!access[A_NOTES]) return;
            MediaSessionManager m = (MediaSessionManager) a.getSystemService(Context.MEDIA_SESSION_SERVICE);
            List<MediaController> all = m.getActiveSessions(new ComponentName(a, NoteService.class));
            for (MediaController c : all) {
                if (c.getMetadata() == null) continue;
                if (player == null) player = c;
                PlaybackState s = c.getPlaybackState();
                if (s != null && s.getState() == PlaybackState.STATE_PLAYING) {
                    player = c;
                    break;
                }
            }
            if (player != null) player.registerCallback(playerWatch);
        } catch (Exception e) {
            player = null;
        }
    }

    // ------------------------------------------------------------ access

    private void readAccess() {
        try {
            ResolveInfo h = a.getPackageManager().resolveActivity(
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
            access[A_HOME] = h != null && a.getPackageName().equals(h.activityInfo.packageName);
            access[A_NOTES] = notesAllowed();
            access[A_WRITE] = Settings.System.canWrite(a);
            access[A_CAL] = a.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED;
            access[A_USAGE] = ((AppOpsManager) a.getSystemService(Context.APP_OPS_SERVICE)).checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), a.getPackageName()) == AppOpsManager.MODE_ALLOWED;
            access[A_DND] = notes.isNotificationPolicyAccessGranted();
            access[A_PHONE] = a.getPackageName().equals(telecom().getDefaultDialerPackage());
            access[A_WIFI] = a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        } catch (Exception e) {
            Crash.note(a, e);
        }
    }

    @Override
    public boolean notesBuild() {
        return NoteService.PRESENT;
    }

    private boolean notesAllowed() {
        if (!NoteService.PRESENT) return false;
        ComponentName me = new ComponentName(a, NoteService.class);
        boolean ok;
        try {
            ok = (Boolean) NotificationManager.class.getMethod("isNotificationListenerAccessGranted", ComponentName.class).invoke(notes, me);
        } catch (Exception e) {
            String l = Settings.Secure.getString(a.getContentResolver(), "enabled_notification_listeners");
            ok = l != null && l.contains(a.getPackageName() + "/");
        }
        if (ok && NoteService.live == null) {
            try {
                NoteService.rebind(me);
            } catch (Exception e) {
                Crash.note(a, e);
            }
        }
        return ok;
    }

    @Override
    public boolean has(int i) {
        return access[i];
    }

    @Override
    public void ask(int i) {
        Uri me = Uri.parse("package:" + a.getPackageName());
        switch (i) {
            case A_HOME: askHome(); break;
            case A_NOTES: page("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS", null); break;
            case A_WRITE: page(Settings.ACTION_MANAGE_WRITE_SETTINGS, me); break;
            case A_CAL:
                if (access[A_CAL] || prefs.getBoolean("calendarRefused", false)) page(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, me);
                else a.requestPermissions(new String[]{Manifest.permission.READ_CALENDAR}, 1);
                break;
            case A_USAGE: page(Settings.ACTION_USAGE_ACCESS_SETTINGS, null); break;
            case A_WIFI:
                if (access[A_WIFI] || prefs.getBoolean("locationRefused", false)) page(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, me);
                else a.requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
                break;
            case A_PHONE: askPhone(); break;
            default: page(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS, null);
        }
    }

    // ------------------------------------------------------------ calls

    private static final String[] CALL_PERMISSIONS = {Manifest.permission.CALL_PHONE, Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_PHONE_STATE};

    private TelecomManager telecom() {
        return (TelecomManager) a.getSystemService(Context.TELECOM_SERVICE);
    }

    @Override
    public boolean callsReadable() {
        for (String p : CALL_PERMISSIONS) if (a.checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return false;
        return true;
    }

    @Override
    public boolean callsPaused() {
        return CallCore.paused(a);
    }

    private void askPhone() {
        if (CallCore.paused(a)) {
            CallCore.setPaused(a, false);
            say("LCD Home shows calls again");
            changed.run();
            return;
        }
        if (access[A_PHONE]) {
            if (callsReadable()) page("android.settings.MANAGE_DEFAULT_APPS_SETTINGS", null);
            else askCallPermissions();
            return;
        }
        homeAsked = android.os.SystemClock.elapsedRealtime();
        try {
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                Object roles = a.getSystemService("role");
                a.startActivityForResult((Intent) roles.getClass().getMethod("createRequestRoleIntent", String.class)
                        .invoke(roles, "android.app.role.DIALER"), 3);
            } else {
                a.startActivityForResult(new Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
                        .putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, a.getPackageName()), 3);
            }
        } catch (Exception e) {
            Crash.note(a, e);
            page("android.settings.MANAGE_DEFAULT_APPS_SETTINGS", null);
        }
    }

    private void askCallPermissions() {
        ArrayList<String> need = new ArrayList<String>();
        for (String p : CALL_PERMISSIONS) if (a.checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) need.add(p);
        String post = "android.permission.POST_NOTIFICATIONS";
        if (android.os.Build.VERSION.SDK_INT >= 33 && a.checkSelfPermission(post) != PackageManager.PERMISSION_GRANTED) need.add(post);
        if (!need.isEmpty()) a.requestPermissions(need.toArray(new String[0]), 4);
    }

    /** Back from Android's question about the phone app. */
    void phoneAnswer() {
        readAccess();
        if (access[A_PHONE]) askCallPermissions();
        else if (android.os.SystemClock.elapsedRealtime() - homeAsked < 700) {
            say("Android blocked this. Allow restricted settings here, then try again");
            open(P_APPINFO);
        }
    }

    @Override
    public Talk talk() {
        if (!home) return CallCore.talk(); // The call screen has its own way to survive an error.
        try {
            return CallCore.talk();
        } catch (RuntimeException e) {
            CallCore.fail(a, e);
            return null;
        }
    }

    @Override
    public void callCmd(int c) {
        CallCore.command(a, c);
    }

    @Override
    public void declineWith(String sms) {
        CallCore.declineWith(sms);
    }

    @Override
    public void tone(char key) {
        CallCore.tone(key);
    }

    @Override
    public void pickSim(int i) {
        CallCore.pickSim(i);
    }

    @Override
    public void dial(String number) {
        try {
            if (number.endsWith("#") && telecom().handleMmi(number)) return;
            Bundle how = null;
            int sim = 0;
            try {
                sim = Integer.parseInt(pref("sim", "0"));
            } catch (NumberFormatException e) {
                // Any SIM, then.
            }
            if (sims.size() > 1 && sim > 0 && sim <= sims.size()) {
                how = new Bundle();
                how.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, sims.get(sim - 1));
            }
            telecom().placeCall(Uri.fromParts("tel", number, null), how);
        } catch (SecurityException e) {
            askCallPermissions();
        } catch (Exception e) {
            Crash.note(a, e);
            say("The call could not start");
        }
    }

    @Override
    public List<Person> people() {
        return people;
    }

    @Override
    public List<Log> log() {
        return log;
    }

    private void send(Intent i) {
        try {
            a.startActivity(i);
        } catch (Exception e) {
            say("No app can open that");
        }
    }

    @Override
    public void seenCalls() {
        try {
            if (access[A_PHONE]) telecom().cancelMissedCallsNotification();
        } catch (SecurityException e) {
            Crash.note(a, e);
        }
    }

    @Override
    public void message(String number) {
        send(new Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)));
    }

    @Override
    public void saveNumber(String number) {
        dirty[CONTACTS] = true;
        send(new Intent(Intent.ACTION_INSERT_OR_EDIT).setType(ContactsContract.Contacts.CONTENT_ITEM_TYPE)
                .putExtra(ContactsContract.Intents.Insert.PHONE, number));
    }

    @Override
    public void copy(String t) {
        ((android.content.ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE))
                .setPrimaryClip(android.content.ClipData.newPlainText("number", t));
        say("Copied");
    }

    @Override
    public void leave() {
        a.finish();
    }

    private long homeAsked;

    /** Some phones close the home app question without showing it. Then open the settings page. */
    void homeAnswer() {
        readAccess();
        if (!access[A_HOME] && android.os.SystemClock.elapsedRealtime() - homeAsked < 700) page(Settings.ACTION_HOME_SETTINGS, null);
    }

    private void askHome() {
        homeAsked = android.os.SystemClock.elapsedRealtime();
        if (!access[A_HOME] && android.os.Build.VERSION.SDK_INT >= 29) {
            try {
                Object roles = a.getSystemService("role");
                a.startActivityForResult((Intent) roles.getClass().getMethod("createRequestRoleIntent", String.class)
                        .invoke(roles, "android.app.role.HOME"), 2);
                return;
            } catch (Exception e) {
                Crash.note(a, e);
            }
        }
        page(Settings.ACTION_HOME_SETTINGS, null);
    }

    void permissionAnswer(String[] names, int[] result) {
        readAccess();
        if (names.length > 0 && Manifest.permission.READ_CALENDAR.equals(names[0]) && result.length > 0 && result[0] != PackageManager.PERMISSION_GRANTED
                && !a.shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR))
            prefs.edit().putBoolean("calendarRefused", true).apply();
        if (names.length > 0 && Manifest.permission.ACCESS_FINE_LOCATION.equals(names[0]) && result.length > 0 && result[0] != PackageManager.PERMISSION_GRANTED
                && !a.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION))
            prefs.edit().putBoolean("locationRefused", true).apply();
        resume();
    }

    private boolean page(String action, Uri data) {
        try {
            Intent i = new Intent(action);
            if (data != null) i.setData(data);
            a.startActivity(i);
            return true;
        } catch (Exception e) {
            try {
                a.startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Exception ignored) {
                say("Could not open that page");
            }
            return false;
        }
    }

    @Override
    public void open(int p) {
        switch (p) {
            case P_BATTERY: page(Intent.ACTION_POWER_USAGE_SUMMARY, null); break;
            case P_SECURITY: page(Settings.ACTION_SECURITY_SETTINGS, null); break;
            case P_APPINFO: page(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName())); break;
            case P_CLOCK: page(AlarmClock.ACTION_SHOW_ALARMS, null); break;
            case P_CALENDAR:
                page(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/time/" + System.currentTimeMillis()));
                break;
            case P_WIFI: page(Settings.ACTION_WIFI_SETTINGS, null); break;
            default: page(Settings.ACTION_SETTINGS, null);
        }
    }

    // ------------------------------------------------------------ status

    @Override
    public long now() {
        return System.currentTimeMillis();
    }

    @Override
    public int battery() {
        return battery;
    }

    @Override
    public boolean charging() {
        return charging;
    }

    private NetworkInfo link() {
        try {
            return net.getActiveNetworkInfo();
        } catch (Exception e) {
            return null;
        }
    }

    private String carrier() {
        try {
            String s = ((TelephonyManager) a.getSystemService(Context.TELEPHONY_SERVICE)).getNetworkOperatorName();
            return s == null || s.length() == 0 ? "No SIM" : s.length() > 12 ? s.substring(0, 12) : s;
        } catch (Exception e) {
            return "Mobile";
        }
    }

    @Override
    public String network() {
        return carrier;
    }

    @Override
    public int signal() {
        return signal;
    }

    @Override
    public boolean onWifi() {
        return wifi;
    }

    @Override
    public String wifiName() {
        return wifiName;
    }

    @Override
    public List<String> sims() {
        return simNames;
    }

    @Override
    public long alarm() {
        try {
            AlarmManager.AlarmClockInfo i = ((AlarmManager) a.getSystemService(Context.ALARM_SERVICE)).getNextAlarmClock();
            long t = i == null ? 0 : i.getTriggerTime();
            return t - System.currentTimeMillis() < 86400000L ? t : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    @Override
    public List<Event> events() {
        return events;
    }

    @Override
    public List<Day> weather() {
        return days;
    }

    @Override
    public int unlocks() {
        return unlocks;
    }

    @Override
    public int screenMinutes() {
        return minutes;
    }

    // ------------------------------------------------------------ apps

    @Override
    public List<App> apps() {
        return apps;
    }

    @Override
    public void launch(App x) {
        try {
            launcher.startMainActivity(new ComponentName(x.pkg, x.cls), (UserHandle) x.user, null, null);
        } catch (Exception e) {
            say("Could not open " + x.label);
        }
    }

    /** Made the first time it is needed, away from the screen's thread. */
    @Override
    public Face art(final App x) {
        Object f = art.get(x.key);
        if (f instanceof Face) return (Face) f;
        if (f != null || !home) return null;
        art.put(x.key, "soon");
        work.post(new Runnable() {
            @Override
            public void run() {
                Face n = null;
                try {
                    n = Extras.art(launcher, x);
                } catch (Throwable t) {
                    Crash.note(a, t);
                }
                art.put(x.key, n == null ? "none" : n);
                changed.run();
            }
        });
        return null;
    }

    @Override
    public List<String> shortcuts(App x) {
        shortcuts = access[A_HOME] ? Extras.shortcuts(launcher, x) : Collections.<Object>emptyList();
        ArrayList<String> out = new ArrayList<String>();
        for (Object o : shortcuts) out.add(Extras.label(o));
        return out;
    }

    @Override
    public void openShortcut(App x, int i) {
        try {
            if (i < shortcuts.size()) Extras.open(launcher, shortcuts.get(i));
        } catch (Exception e) {
            say("That shortcut no longer works");
        }
    }

    @Override
    public void appInfo(App x) {
        try {
            launcher.startAppDetailsActivity(new ComponentName(x.pkg, x.cls), (UserHandle) x.user, null, null);
        } catch (Exception e) {
            say("Could not open app info");
        }
    }

    @Override
    public void uninstall(App x) {
        // Android shows its own confirm box.
        try {
            a.startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + x.pkg)).putExtra(Intent.EXTRA_USER, (UserHandle) x.user));
        } catch (Exception e) {
            say("Could not start the uninstall");
        }
    }

    // ------------------------------------------------------------ notifications

    @Override
    public List<Note> notes() {
        return NoteService.notes();
    }

    private void send(PendingIntent p, Intent with) throws Exception {
        Bundle b = null;
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            try {
                // Android 14 and later: the sender must allow the target app to open.
                ActivityOptions o = ActivityOptions.makeBasic();
                ActivityOptions.class.getMethod("setPendingIntentBackgroundActivityStartMode", int.class).invoke(o, 1);
                b = o.toBundle();
            } catch (Exception e) {
                Crash.note(a, e);
            }
        }
        p.send(a, 0, with, null, null, null, b);
    }

    @Override
    public void openNote(Note n) {
        Notification x = ((StatusBarNotification) n.raw).getNotification();
        if (x.contentIntent == null) return;
        try {
            send(x.contentIntent, null);
            if ((x.flags & Notification.FLAG_AUTO_CANCEL) != 0) dismiss(n);
        } catch (Exception e) {
            say("This notification no longer opens");
        }
    }

    @Override
    public void noteAction(Note n, int i) {
        Notification x = ((StatusBarNotification) n.raw).getNotification();
        if (x.actions == null || i >= x.actions.length) return;
        Notification.Action k = x.actions[i];
        try {
            send(k.actionIntent, null);
        } catch (Exception e) {
            say("That button no longer works");
        }
    }

    /** Hands the text to the app that sent the notification. That app sends the message. */
    @Override
    public void reply(Note n, int i, String text) {
        Notification x = ((StatusBarNotification) n.raw).getNotification();
        if (x.actions == null || i >= x.actions.length) return;
        RemoteInput[] in = x.actions[i].getRemoteInputs();
        try {
            Intent with = new Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
            Bundle b = new Bundle();
            for (RemoteInput r : in) if (r.getAllowFreeFormInput()) b.putCharSequence(r.getResultKey(), text);
            RemoteInput.addResultsToIntent(in, with, b);
            send(x.actions[i].actionIntent, with);
            say("Sent to " + n.app);
        } catch (Exception e) {
            say("The reply did not go out");
        }
    }

    @Override
    public void copyCode(String code) {
        android.content.ClipData c = android.content.ClipData.newPlainText("code", code);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            try {
                // Keeps the code out of the preview that Android shows after copying.
                Object extra = Class.forName("android.os.PersistableBundle").getConstructor().newInstance();
                extra.getClass().getMethod("putBoolean", String.class, boolean.class).invoke(extra, "android.content.extra.IS_SENSITIVE", true);
                android.content.ClipDescription.class.getMethod("setExtras", extra.getClass()).invoke(c.getDescription(), extra);
            } catch (Exception e) {
                Crash.note(a, e);
            }
        }
        ((android.content.ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(c);
        say("Code copied");
    }

    @Override
    public void dismiss(Note n) {
        NoteService l = NoteService.live;
        if (l != null) l.cancelNotification(n.key);
    }

    @Override
    public void clearNotes() {
        NoteService l = NoteService.live;
        if (l != null) l.cancelAllNotifications();
    }

    // ------------------------------------------------------------ music

    @Override
    public Media media() {
        MediaController c = player;
        if (c == null) return heardMusic();
        MediaMetadata d = c.getMetadata();
        PlaybackState s = c.getPlaybackState();
        if (d == null || s == null) return null;
        Media m = new Media();
        m.title = d.getString(MediaMetadata.METADATA_KEY_TITLE);
        if (m.title == null || m.title.length() == 0) return null;
        m.artist = d.getString(MediaMetadata.METADATA_KEY_ARTIST);
        m.playing = s.getState() == PlaybackState.STATE_PLAYING;
        m.len = Math.max(0, d.getLong(MediaMetadata.METADATA_KEY_DURATION));
        long p = s.getPosition();
        if (m.playing) p += android.os.SystemClock.elapsedRealtime() - s.getLastPositionUpdateTime();
        m.pos = Math.max(0, m.len > 0 ? Math.min(m.len, p) : p);
        return m;
    }

    @Override
    public void mediaCmd(int c) {
        if (player == null) {
            pressKey(c < 0 ? KeyEvent.KEYCODE_MEDIA_PREVIOUS : c > 0 ? KeyEvent.KEYCODE_MEDIA_NEXT : KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
            if (c == 0) heard = !heard;
            if (heard) heardAt = android.os.SystemClock.elapsedRealtime();
            work.removeCallbacks(checkMusic);
            work.postDelayed(checkMusic, 800);
            return;
        }
        MediaController.TransportControls t = player.getTransportControls();
        PlaybackState s = player.getPlaybackState();
        if (c < 0) t.skipToPrevious();
        else if (c > 0) t.skipToNext();
        else if (s != null && s.getState() == PlaybackState.STATE_PLAYING) t.pause();
        else t.play();
    }

    // Without notification access there is no song name. Android still says whether music plays,
    // and a media key goes to the app that played last. Checked only while home is in front:
    // when it opens, once a minute, and just after a button press.
    private boolean heard;
    private long heardAt = -1;
    private static final long KEEP_MS = 30 * 60000L;

    private void hearMusic() {
        try {
            heard = audio.isMusicActive();
        } catch (Exception e) {
            heard = false;
        }
        if (heard) heardAt = android.os.SystemClock.elapsedRealtime();
    }

    private final Runnable checkMusic = new Runnable() {
        @Override
        public void run() {
            hearMusic();
            changed.run();
        }
    };

    /** Music that played in the last half hour keeps its buttons, so it can be started again. */
    private Media heardMusic() {
        if (heardAt < 0 || !heard && android.os.SystemClock.elapsedRealtime() - heardAt > KEEP_MS) return null;
        Media m = new Media();
        m.title = "Music";
        m.playing = heard;
        return m;
    }

    private void pressKey(int code) {
        try {
            audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
            audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
        } catch (Exception e) {
            Crash.note(a, e);
        }
    }

    // ------------------------------------------------------------ double tap to lock

    private ComponentName lockAdmin() {
        return new ComponentName(a, LockAdmin.class);
    }

    @Override
    public void lockScreen() {
        try {
            DevicePolicyManager d = (DevicePolicyManager) a.getSystemService(Context.DEVICE_POLICY_SERVICE);
            if (d.isAdminActive(lockAdmin())) d.lockNow();
            else askLockAdmin();
        } catch (Exception e) {
            Crash.note(a, e);
        }
    }

    @Override
    public void lockAdmin(boolean on) {
        try {
            DevicePolicyManager d = (DevicePolicyManager) a.getSystemService(Context.DEVICE_POLICY_SERVICE);
            boolean active = d.isAdminActive(lockAdmin());
            if (on && !active) askLockAdmin();
            else if (!on && active) d.removeActiveAdmin(lockAdmin());
        } catch (Exception e) {
            Crash.note(a, e);
        }
    }

    private void askLockAdmin() {
        a.startActivity(new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, lockAdmin())
                .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        "A double tap on an empty part of home turns the screen off. "
                                + "Android then asks for your PIN on the next unlock, not your fingerprint. "
                                + "Turn the double tap off in LCD Home before you uninstall it."));
    }

    // ------------------------------------------------------------ levels and tiles

    @Override
    public int bright() {
        int v = Settings.System.getInt(a.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
        return Math.max(1, Math.min(12, (int) Math.round(12 * Math.sqrt(Math.min(255, v) / 255.0))));
    }

    @Override
    public void setBright(int v) {
        try {
            Settings.System.putInt(a.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS,
                    Math.max(4, v * v * 255 / 144));
        } catch (Exception e) {
            ask(A_WRITE);
        }
    }

    @Override
    public int sound() {
        int max = Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        return Math.round(12f * audio.getStreamVolume(AudioManager.STREAM_MUSIC) / max);
    }

    @Override
    public void setSound(int v) {
        int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        int want = v <= 1 && sound() <= 1 ? 0 : Math.round(v * max / 12f);
        try {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, want, 0);
        } catch (SecurityException e) {
            ask(A_DND);
        }
    }

    private int global(String k) {
        try {
            return Settings.Global.getInt(a.getContentResolver(), k, 0);
        } catch (Exception e) {
            return 0;
        }
    }

    private boolean onLink(int type) {
        NetworkInfo i = link();
        return i != null && i.isConnected() && i.getType() == type;
    }

    @Override
    public boolean tileOn(int t) {
        try {
            switch (t) {
                case T_WIFI: return global(Settings.Global.WIFI_ON) != 0;
                case T_DATA: return onLink(ConnectivityManager.TYPE_MOBILE);
                case T_BT: return global(Settings.Global.BLUETOOTH_ON) != 0;
                case T_DND: return notes.getCurrentInterruptionFilter() > NotificationManager.INTERRUPTION_FILTER_ALL;
                case T_TORCH: return torch;
                case T_ROTATE: return Settings.System.getInt(a.getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, 0) != 0;
                case T_PLANE: return global(Settings.Global.AIRPLANE_MODE_ON) != 0;
                case T_LOCATION: return Settings.Secure.getInt(a.getContentResolver(), Settings.Secure.LOCATION_MODE, 0) != 0;
                case T_SAVER: return ((PowerManager) a.getSystemService(Context.POWER_SERVICE)).isPowerSaveMode();
                case T_RING: return audio.getRingerMode() == AudioManager.RINGER_MODE_NORMAL;
                default: return false;
            }
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public String tileWord(int t) {
        switch (t) {
            case T_WIFI: return onLink(ConnectivityManager.TYPE_WIFI) ? "Connected" : tileOn(t) ? "On" : "Off";
            case T_DATA: return carrier;
            case T_RING:
                int m = audio.getRingerMode();
                return m == AudioManager.RINGER_MODE_NORMAL ? "Ring" : m == AudioManager.RINGER_MODE_VIBRATE ? "Buzz" : "Mute";
            default: return tileOn(t) ? "On" : "Off";
        }
    }

    @Override
    public void tapTile(int t) {
        try {
            switch (t) {
                case T_WIFI: page("android.settings.panel.action.WIFI", null); break;
                case T_DATA: page("android.settings.panel.action.INTERNET_CONNECTIVITY", null); break;
                case T_BT: page(Settings.ACTION_BLUETOOTH_SETTINGS, null); break;
                case T_DND:
                    if (!access[A_DND]) ask(A_DND);
                    else if (!tileOn(t)) notes.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY);
                    else {
                        notes.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL);
                        // Android only lets us end a quiet time that we started. Otherwise show the phone's page.
                        new Handler().postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                if (tileOn(T_DND)) page("android.settings.ZEN_MODE_SETTINGS", null);
                            }
                        }, 600);
                    }
                    break;
                case T_TORCH:
                    if (torchId != null) ((CameraManager) a.getSystemService(Context.CAMERA_SERVICE)).setTorchMode(torchId, !torch);
                    break;
                case T_ROTATE:
                    if (!access[A_WRITE]) ask(A_WRITE);
                    else Settings.System.putInt(a.getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, tileOn(t) ? 0 : 1);
                    break;
                case T_PLANE: page(Settings.ACTION_AIRPLANE_MODE_SETTINGS, null); break;
                case T_HOTSPOT: page("android.settings.TETHER_SETTINGS", null); break;
                case T_LOCATION: page(Settings.ACTION_LOCATION_SOURCE_SETTINGS, null); break;
                case T_SAVER: page(Settings.ACTION_BATTERY_SAVER_SETTINGS, null); break;
                case T_VOLUME: page("android.settings.panel.action.VOLUME", null); break;
                case T_RING:
                    int m = audio.getRingerMode();
                    int next = m == AudioManager.RINGER_MODE_NORMAL ? AudioManager.RINGER_MODE_VIBRATE
                            : m == AudioManager.RINGER_MODE_VIBRATE && access[A_DND] ? AudioManager.RINGER_MODE_SILENT
                            : AudioManager.RINGER_MODE_NORMAL;
                    audio.setRingerMode(next);
                    break;
                default: break;
            }
        } catch (SecurityException e) {
            ask(A_DND);
        } catch (Exception e) {
            say("The phone refused that");
        }
        work.postDelayed(changed, 350);
    }

    // ------------------------------------------------------------ feel

    @Override
    public void click(boolean key) {
        // Follows the ring mode, so it stays silent on buzz and mute.
        if (audio.getRingerMode() == AudioManager.RINGER_MODE_NORMAL)
            audio.playSoundEffect(key ? AudioManager.FX_KEYPRESS_STANDARD : AudioManager.FX_KEY_CLICK, 0.12f);
    }

    @Override
    public boolean still() {
        return Settings.Global.getFloat(a.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1) == 0
                || ((PowerManager) a.getSystemService(Context.POWER_SERVICE)).isPowerSaveMode();
    }

    // ------------------------------------------------------------ the setup file

    @Override
    public void saveSetup() {
        try {
            a.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain")
                    .putExtra(Intent.EXTRA_TITLE, "LCD Home setup.txt"), 5);
        } catch (Exception e) {
            say("No files app answered");
        }
    }

    @Override
    public void loadSetup() {
        try {
            a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/*"), 6);
        } catch (Exception e) {
            say("No files app answered");
        }
    }

    void setupAnswer(final boolean save, Intent data) {
        final Uri uri = data == null ? null : data.getData();
        if (uri == null) return;
        work.post(new Runnable() {
            @Override
            public void run() {
                try {
                    tell(save ? write(uri) : read(uri));
                } catch (Exception e) {
                    Crash.note(a, e);
                    tell("That file did not work");
                }
                changed.run();
            }
        });
    }

    private String write(Uri uri) throws Exception {
        java.util.HashMap<String, String> m = new java.util.HashMap<String, String>();
        for (java.util.Map.Entry<String, ?> e : prefs.getAll().entrySet())
            if (e.getKey().startsWith("ui.") && e.getValue() instanceof String) m.put(e.getKey().substring(3), (String) e.getValue());
        java.io.OutputStream o = a.getContentResolver().openOutputStream(uri, "wt");
        try {
            o.write(Words.pack(m).getBytes("UTF-8"));
        } finally {
            o.close();
        }
        return "Setup saved";
    }

    private String read(Uri uri) throws Exception {
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        java.io.InputStream in = a.getContentResolver().openInputStream(uri);
        try {
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0 && b.size() < 300000; ) b.write(buf, 0, n);
        } finally {
            in.close();
        }
        java.util.Map<String, String> m = Words.unpack(b.toString("UTF-8"));
        if (m == null) return "That is not an LCD Home setup file";
        SharedPreferences.Editor e = prefs.edit();
        for (java.util.Map.Entry<String, String> x : m.entrySet()) e.putString("ui." + x.getKey(), x.getValue());
        e.apply();
        LockArt.refresh(a, false);
        return "Setup loaded";
    }

    // ------------------------------------------------------------ wallpaper and saved choices

    @Override
    public List<Event> lockEvents() {
        return lockEvents;
    }

    private void tell(final String t) {
        a.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                say(t);
            }
        });
    }

    @Override
    public void lockApply(final boolean on) {
        say(on ? "Setting the lock picture" : "Taking it off");
        work.post(new Runnable() {
            @Override
            public void run() {
                boolean ok = on ? LockArt.put(a) : LockArt.takeOff(a);
                tell(!ok ? "The phone refused that" : on ? "Done. Lock your phone to see it" : "Taken off");
                changed.run();
            }
        });
    }

    private final Runnable redrawLock = new Runnable() {
        @Override
        public void run() {
            LockArt.refresh(a, false);
            changed.run();
        }
    };

    /** Waits a moment, so trying a few choices sets the picture once. */
    @Override
    public void lockChanged() {
        work.removeCallbacks(redrawLock);
        work.postDelayed(redrawLock, 1200);
    }

    @Override
    public void lockShown() {
        if (photo == null) work.post(new Runnable() {
            @Override
            public void run() {
                readPhoto();
                changed.run();
            }
        });
    }

    @Override
    public void pickPhoto() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        if (android.os.Build.VERSION.SDK_INT >= 33) i = new Intent("android.provider.action.PICK_IMAGES").setType("image/*");
        try {
            a.startActivityForResult(i, 4);
        } catch (Exception e) {
            say("No photo app answered");
        }
    }

    /** Only the one photo that was picked can be read. */
    void photoAnswer(Intent data) {
        final Uri uri = data == null ? null : data.getData();
        if (uri == null) return;
        work.post(new Runnable() {
            @Override
            public void run() {
                try {
                    LockArt.keepPhoto(a, uri);
                    readPhoto();
                    LockArt.refresh(a, false);
                } catch (Exception e) {
                    Crash.note(a, e);
                    tell("That photo did not open");
                }
                changed.run();
            }
        });
    }

    /** A small copy of the photo for the preview in Settings. */
    private void readPhoto() {
        if (pref("lock.photo", "").length() > 0) photo = LockArt.photo(a, 4);
    }

    @Override
    public String pref(String k, String d) {
        return prefs.getString("ui." + k, d);
    }

    @Override
    public void setPref(String k, String v) {
        prefs.edit().putString("ui." + k, v).apply();
    }
}
