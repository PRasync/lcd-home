"""Stand-ins for Android's notification classes, and a test that hidden pages cost next to nothing."""
import os, sys
OUT = sys.argv[1]
F = {}
def f(n, body):
    p, c = n.rsplit('.', 1); F[n] = f"package {p};\n{body}\n"
f("android.os.Bundle", "import java.util.*; public class Bundle { public HashMap<String, CharSequence> m = new HashMap<>(); public CharSequence getCharSequence(String k) { return m.get(k); } }")
f("android.os.Handler", "import java.util.*; public class Handler { public static ArrayList<Runnable> q = new ArrayList<>(); public boolean postDelayed(Runnable r, long d) { q.add(r); return true; } public void removeCallbacks(Runnable r) { q.remove(r); } public static void run() { ArrayList<Runnable> l = new ArrayList<>(q); q.clear(); for (Runnable r : l) r.run(); } }")
f("android.util.Log", "public class Log { public static int e(String a, String b, Throwable t) { t.printStackTrace(); return 0; } }")
f("android.content.ComponentName", "public class ComponentName {}")
f("android.content.Context", "public class Context { public android.content.pm.PackageManager getPackageManager() { return new android.content.pm.PackageManager(); } public java.io.File getFilesDir() { return new java.io.File(\"/tmp\"); } }")
f("android.content.pm.ApplicationInfo", "public class ApplicationInfo { public String p; }")
f("android.content.pm.PackageManager", "public class PackageManager { public static class NameNotFoundException extends Exception {} public ApplicationInfo getApplicationInfo(String p, int f) throws NameNotFoundException { ApplicationInfo i = new ApplicationInfo(); i.p = p; return i; } public CharSequence getApplicationLabel(ApplicationInfo i) { return i.p; } }")
f("android.app.RemoteInput", "public class RemoteInput { public boolean getAllowFreeFormInput() { return true; } }")
f("android.app.Notification", "public class Notification { public static final int FLAG_GROUP_SUMMARY = 512; public static final String CATEGORY_TRANSPORT = \"transport\", CATEGORY_MESSAGE = \"msg\", CATEGORY_CALL = \"call\", EXTRA_TITLE = \"t\", EXTRA_BIG_TEXT = \"b\", EXTRA_TEXT = \"x\"; public int flags; public String category; public android.os.Bundle extras = new android.os.Bundle(); public Action[] actions; public static class Action { public CharSequence title; public RemoteInput[] in; public RemoteInput[] getRemoteInputs() { return in; } } }")
f("android.service.notification.StatusBarNotification", "import android.app.Notification; public class StatusBarNotification { public String k; public boolean c = true; public Notification n = new Notification(); public String getKey() { return k; } public boolean isClearable() { return c; } public Notification getNotification() { return n; } public String getPackageName() { return \"p\"; } public long getPostTime() { return 1; } }")
f("android.service.notification.NotificationListenerService", "import java.util.*; public class NotificationListenerService extends android.content.Context { public static int reads; public static ArrayList<StatusBarNotification> all = new ArrayList<>(); public StatusBarNotification[] getActiveNotifications() { reads++; return all.toArray(new StatusBarNotification[0]); } public void onListenerConnected() {} public void onDestroy() {} public void onNotificationPosted(StatusBarNotification n) {} public void onNotificationRemoved(StatusBarNotification n) {} }")
P = "com.prasannar.lcdhome."
f(P + "History", "class History { static int saved, writes; static String day = \"1\"; static String today() { return day; } static void addNotes(android.content.Context c, String d, int n) { saved += n; writes++; } }")
f(P + "NoteTest", """import android.os.Handler; import android.service.notification.*;
public class NoteTest { static int bad; static void ok(boolean b, String w) { System.out.println((b ? "ok    " : "FAIL  ") + w); if (!b) bad++; }
 static StatusBarNotification n(String k, String t) { StatusBarNotification s = new StatusBarNotification(); s.k = k; s.n.extras.m.put("t", t); s.n.extras.m.put("x", "Your OTP is 482913"); return s; }
 static void post(NoteService s, StatusBarNotification n) { NotificationListenerService.all.removeIf(o -> o.k.equals(n.k)); NotificationListenerService.all.add(n); s.onNotificationPosted(n); }
 public static void main(String[] a) { NoteService s = new NoteService(); NotificationListenerService.all.add(n("old", "Old")); s.onListenerConnected(); NotificationListenerService.reads = 0;
  for (int i = 0; i < 1000; i++) post(s, n("download", "Part " + i)); for (int i = 0; i < 9; i++) post(s, n("m" + i, "Mail " + i)); Handler.run();
  ok(NotificationListenerService.reads == 0 && History.writes == 0, "1,009 updates while hidden: the list is never read, nothing is written"); ok(NoteService.pending() == 10, "each notification counts once: " + NoteService.pending());
  NoteService.want(true); NoteService.catchUp(); ok(NotificationListenerService.reads == 1 && NoteService.notes().size() == 11, "opening the page reads the list once"); ok(History.saved == 10 && History.writes == 1 && NoteService.pending() == 0, "and saves the count once"); ok("482913".equals(NoteService.notes().get(0).code), "codes are found"); NoteService.catchUp(); ok(NotificationListenerService.reads == 1, "coming back with nothing new reads nothing");
  for (int i = 0; i < 20; i++) post(s, n("live" + i, "Live")); Handler.run(); ok(NotificationListenerService.reads == 2 && NoteService.notes().size() == 31, "20 at once while the page is open: one read"); s.onNotificationRemoved(NotificationListenerService.all.remove(0)); Handler.run(); ok(NoteService.notes().size() == 30, "a removed one goes away");
  NoteService.want(false); History.saved = History.writes = 0; for (int i = 0; i < 60; i++) post(s, n("night" + i, "N")); ok(History.writes == 3, "60 more overnight: 3 small writes, not 60"); History.day = "2"; post(s, n("morning", "M")); ok(NoteService.pending() == 1, "a new day starts from one"); s.onDestroy(); ok(History.saved == 81, "nothing is lost when Android stops the service: " + History.saved);
  System.out.println(bad == 0 ? "notification logic: all good" : "notification logic: " + bad + " FAILED"); System.exit(bad); } }""")
for n, t in F.items():
    p = os.path.join(OUT, n.replace('.', '/') + '.java'); os.makedirs(os.path.dirname(p), exist_ok=True); open(p, 'w').write(t)
