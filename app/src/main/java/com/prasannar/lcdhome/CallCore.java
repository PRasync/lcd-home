package com.prasannar.lcdhome;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.telecom.Call;
import android.telecom.CallAudioState;
import android.telecom.PhoneAccount;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import android.telecom.VideoProfile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/** Keeps track of the calls Android gives us. Runs on the main thread. */
final class CallCore {
    static final String ANSWER = "lcd.ANSWER", DECLINE = "lcd.DECLINE", END = "lcd.END";
    private static final int NOTE = 41;
    private static final String PAUSED = "callsPaused";

    static CallService service;
    static CallAudioState audio;
    /** True while the call screen is in front. */
    static boolean showing;

    private static final ArrayList<Call> calls = new ArrayList<Call>();
    private static final HashMap<String, Book.Who> known = new HashMap<String, Book.Who>();
    private static final HashMap<PhoneAccountHandle, String> sims = new HashMap<PhoneAccountHandle, String>();
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static PowerManager.WakeLock near;
    private static Sys.Talk ended;
    private static long endedAt;
    private static int noteKind;
    private static boolean noteStale;

    private CallCore() {}

    // ------------------------------------------------------------ safety

    static boolean paused(Context c) {
        return c.getSharedPreferences("lcd", Context.MODE_PRIVATE).getBoolean(PAUSED, false);
    }

    static void setPaused(Context c, boolean on) {
        c.getSharedPreferences("lcd", Context.MODE_PRIVATE).edit().putBoolean(PAUSED, on).commit();
    }

    /** After any error in call code, later calls go to the phone's own call screen until the person resumes ours. */
    static void fail(Context c, Throwable t) {
        Crash.note(c, t);
        setPaused(c, true);
    }

    // ------------------------------------------------------------ list of calls

    private static final Call.Callback WATCH = new Call.Callback() {
        @Override
        public void onStateChanged(Call call, int state) {
            if (state == Call.STATE_DISCONNECTED) end(call);
            update();
        }

        @Override
        public void onDetailsChanged(Call call, Call.Details d) { update(); }

        @Override
        public void onConferenceableCallsChanged(Call call, List<Call> l) { update(); }

        @Override
        public void onParentChanged(Call call, Call parent) { update(); }

        @Override
        public void onChildrenChanged(Call call, List<Call> l) { update(); }
    };

    static void add(Call c) {
        if (calls.contains(c)) return;
        ended = null;
        calls.add(c);
        c.registerCallback(WATCH);
        update();
        show(service);
    }

    /** Keeps "Call ended" on screen for a moment when the last call is over. */
    private static void end(Call c) {
        if (ended != null || !calls.contains(c)) return;
        for (Call k : calls) if (k != c && rank(k) != 9) return;
        Sys.Talk last = describe(c, null);
        last.state = Sys.Talk.ENDED;
        last.length = last.since > 0 ? Math.max(0, System.currentTimeMillis() - last.since) : 0;
        ended = last;
        endedAt = SystemClock.elapsedRealtime();
        main.postDelayed(new Runnable() {
            @Override
            public void run() {
                Bus.fire();
            }
        }, 1700);
    }

    static void remove(Call c) {
        end(c);
        c.unregisterCallback(WATCH);
        calls.remove(c);
        update();
    }

    static void clear() {
        for (Call c : calls) c.unregisterCallback(WATCH);
        calls.clear();
        known.clear();
        audio = null;
        update();
    }

    private static int rank(Call c) {
        switch (c.getState()) {
            case Call.STATE_RINGING: return 0;
            case 8: return 1; // STATE_SELECT_PHONE_ACCOUNT
            case Call.STATE_NEW: case Call.STATE_DIALING: case Call.STATE_CONNECTING: return 2;
            case Call.STATE_ACTIVE: return 3;
            case Call.STATE_HOLDING: return 4;
            case Call.STATE_DISCONNECTING: return 5;
            case Call.STATE_DISCONNECTED: return 9;
            default: return 6;
        }
    }

    /** The call in front, or the next one behind it. */
    private static Call pick(Call not) {
        Call best = null;
        for (Call c : calls) {
            if (c == not || c.getParent() != null || rank(c) == 9) continue;
            if (best == null || rank(c) < rank(best)) best = c;
        }
        return best;
    }

    static boolean any() {
        return pick(null) != null;
    }

    static boolean over() {
        return !any() && (ended == null || SystemClock.elapsedRealtime() - endedAt > 1500);
    }

    static Sys.Talk talk() {
        Call c = pick(null);
        if (c != null) return describe(c, pick(c));
        return over() ? null : ended;
    }

    private static String number(Call c) {
        Uri h = c.getDetails() == null ? null : c.getDetails().getHandle();
        String n = h == null ? null : h.getSchemeSpecificPart();
        return n == null ? "" : n;
    }

    private static boolean group(Call c) {
        return c.getDetails() != null && c.getDetails().hasProperty(Call.Details.PROPERTY_CONFERENCE);
    }

    private static String name(Call c) {
        if (group(c)) return "Group call";
        String n = number(c);
        Book.Who w = known.get(n);
        if (w != null && w.name != null) return w.name;
        String shown = c.getDetails() == null ? null : c.getDetails().getCallerDisplayName();
        if (shown != null && shown.trim().length() > 0) return shown.trim();
        return n.length() == 0 ? "Private number" : n;
    }

    private static Sys.Talk describe(Call c, Call other) {
        Sys.Talk t = new Sys.Talk();
        Call.Details d = c.getDetails();
        t.number = number(c);
        t.name = name(c);
        Book.Who w = known.get(t.number);
        if (w != null && w.name != null) {
            t.saved = true;
            t.kind = w.kind;
            t.face = w.face;
        }
        if (group(c)) {
            t.saved = true;
            t.kind = c.getChildren().size() + " people";
            t.number = "";
            t.face = null;
        }
        int r = rank(c);
        t.state = r == 0 ? Sys.Talk.RINGING : r == 1 ? Sys.Talk.PICK_SIM : r == 2 ? Sys.Talk.DIALING : r == 4 ? Sys.Talk.HOLD : Sys.Talk.ACTIVE;
        if (d != null) {
            t.since = d.getConnectTimeMillis();
            t.canHold = d.can(Call.Details.CAPABILITY_HOLD);
            t.canMerge = d.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) || !c.getConferenceableCalls().isEmpty();
            if (t.state != Sys.Talk.PICK_SIM) t.sim = sim(d.getAccountHandle());
        }
        if (t.state == Sys.Talk.PICK_SIM) {
            t.sims = new ArrayList<String>();
            for (PhoneAccountHandle h : choices(c)) t.sims.add(sim(h));
        }
        if (other != null) t.other = name(other);
        if (audio != null) {
            t.muted = audio.isMuted();
            t.speaker = audio.getRoute() == CallAudioState.ROUTE_SPEAKER;
            t.bluetooth = audio.getRoute() == CallAudioState.ROUTE_BLUETOOTH;
            t.bluetoothThere = (audio.getSupportedRouteMask() & CallAudioState.ROUTE_BLUETOOTH) != 0;
        }
        return t;
    }

    private static TelecomManager telecom() {
        return (TelecomManager) service.getSystemService(Context.TELECOM_SERVICE);
    }

    private static String sim(PhoneAccountHandle h) {
        if (h == null || service == null) return "";
        String s = sims.get(h);
        if (s != null) return s;
        s = "SIM";
        try {
            PhoneAccount a = telecom().getPhoneAccount(h);
            if (a != null && a.getLabel() != null && a.getLabel().length() > 0) s = a.getLabel().toString();
        } catch (SecurityException e) {
            // Keep the plain word.
        }
        sims.put(h, s);
        return s;
    }

    private static List<PhoneAccountHandle> choices(Call c) {
        try {
            ArrayList<PhoneAccountHandle> l = c.getDetails().getIntentExtras() == null ? null
                    : c.getDetails().getIntentExtras().<PhoneAccountHandle>getParcelableArrayList("selectPhoneAccountAccounts");
            if (l != null && !l.isEmpty()) return l;
            return telecom().getCallCapablePhoneAccounts();
        } catch (SecurityException e) {
            return new ArrayList<PhoneAccountHandle>();
        }
    }

    // ------------------------------------------------------------ buttons

    static void command(Context ctx, int what) {
        Call c = pick(null);
        if (what == Sys.C_SHOW) {
            show(ctx);
            return;
        }
        if (what == Sys.C_ADD) {
            ctx.startActivity(new Intent(ctx, DialActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        }
        if (c == null) return;
        Call o = pick(c);
        switch (what) {
            case Sys.C_ANSWER: if (c.getState() == Call.STATE_RINGING) c.answer(VideoProfile.STATE_AUDIO_ONLY); break;
            case Sys.C_DECLINE: if (c.getState() == Call.STATE_RINGING) c.reject(false, null); break;
            case Sys.C_END: if (c.getState() == Call.STATE_RINGING) c.reject(false, null); else c.disconnect(); break;
            case Sys.C_SILENCE: telecom().silenceRinger(); break;
            case Sys.C_HOLD: if (c.getState() == Call.STATE_HOLDING) c.unhold(); else c.hold(); break;
            case Sys.C_SWAP: if (o != null && o.getState() == Call.STATE_HOLDING) o.unhold(); break;
            case Sys.C_MERGE:
                if (c.getDetails().can(Call.Details.CAPABILITY_MERGE_CONFERENCE)) c.mergeConference();
                else if (!c.getConferenceableCalls().isEmpty()) c.conference(c.getConferenceableCalls().get(0));
                break;
            case Sys.C_MUTE: if (service != null && audio != null) service.setMuted(!audio.isMuted()); break;
            case Sys.C_SPEAKER: route(CallAudioState.ROUTE_SPEAKER); break;
            case Sys.C_BLUETOOTH: route(CallAudioState.ROUTE_BLUETOOTH); break;
            default: break;
        }
    }

    private static void route(int r) {
        if (service == null || audio == null) return;
        service.setAudioRoute(audio.getRoute() == r ? CallAudioState.ROUTE_WIRED_OR_EARPIECE : r);
    }

    static void declineWith(String sms) {
        Call c = pick(null);
        if (c != null && c.getState() == Call.STATE_RINGING) c.reject(true, sms);
    }

    static void tone(char key) {
        final Call c = pick(null);
        if (c == null) return;
        c.playDtmfTone(key);
        main.postDelayed(new Runnable() {
            @Override
            public void run() {
                c.stopDtmfTone();
            }
        }, 160);
    }

    static void pickSim(int i) {
        Call c = pick(null);
        if (c == null || c.getState() != 8) return;
        List<PhoneAccountHandle> l = choices(c);
        if (i < l.size()) c.phoneAccountSelected(l.get(i), false);
    }

    // ------------------------------------------------------------ screen, sensor, notification

    static void show(Context c) {
        if (c == null) return;
        c.startActivity(new Intent(c, CallActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION));
    }

    static void update() {
        Context c = service;
        if (c != null) {
            try {
                for (Call k : calls) lookUp(c, number(k));
                sensor(c);
                main.removeCallbacks(note);
                // Give the full screen a moment to open. The notification is the backup if it cannot.
                main.postDelayed(note, showing || !any() ? 0 : 900);
            } catch (Throwable t) {
                fail(c, t);
            }
        }
        Bus.fire();
    }

    private static void lookUp(final Context c, final String n) {
        if (n.length() == 0 || known.containsKey(n)) return;
        known.put(n, new Book.Who());
        new Thread("lcd-who") {
            @Override
            public void run() {
                Book.Who w;
                try {
                    w = Book.who(c, n);
                } catch (Exception e) {
                    Crash.note(c, e);
                    return;
                }
                final Book.Who found = w;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        known.put(n, found);
                        noteStale = true;
                        update();
                    }
                });
            }
        }.start();
    }

    /** Switches the screen off at the ear. */
    private static void sensor(Context c) {
        Call k = pick(null);
        boolean talking = k != null && (rank(k) == 2 || rank(k) == 3)
                && (audio == null || audio.getRoute() == CallAudioState.ROUTE_EARPIECE);
        if (near == null && talking) {
            PowerManager p = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            if (!p.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) return;
            near = p.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "lcdhome:call");
            near.setReferenceCounted(false);
        }
        if (near == null) return;
        if (talking && !near.isHeld()) near.acquire();
        else if (!talking && near.isHeld()) near.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY);
    }

    private static final Runnable note = new Runnable() {
        @Override
        public void run() {
            if (service == null) return;
            try {
                notice(service);
            } catch (Throwable t) {
                Crash.note(service, t);
            }
        }
    };

    static void cancelNote(Context c) {
        ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(NOTE);
        noteKind = 0;
    }

    private static Notification.Action button(Context c, String what, String label, int code) {
        PendingIntent p = what.equals(ANSWER)
                ? PendingIntent.getActivity(c, code, new Intent(c, CallActivity.class).setAction(what).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)
                : PendingIntent.getBroadcast(c, code, new Intent(c, CallReceiver.class).setAction(what),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_call), label, p).build();
    }

    private static void notice(Context c) throws Exception {
        Call k = pick(null);
        if (k == null) {
            cancelNote(c);
            return;
        }
        boolean ringing = k.getState() == Call.STATE_RINGING;
        int kind = ringing ? (showing ? 3 : 1) : 2;
        if (kind == noteKind && !noteStale) return;
        // A changed kind is a new notification. A changed name or timer only updates it.
        if (kind != noteKind) ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(NOTE);
        noteKind = kind;
        noteStale = false;
        // Quiet while our own screen is already in front.
        boolean loud = kind == 1;
        NotificationManager m = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        Notification.Builder b = Channels.builder(c, m, loud ? "ringing" : "ongoing", loud ? "Incoming calls" : "Ongoing call", loud ? 4 : 2);
        PendingIntent open = PendingIntent.getActivity(c, 1, new Intent(c, CallActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        b.setSmallIcon(R.drawable.ic_call).setContentTitle(name(k)).setContentText(ringing ? "Incoming call" : "On call")
                .setContentIntent(open).setOngoing(true).setCategory(Notification.CATEGORY_CALL)
                .setVisibility(Notification.VISIBILITY_PUBLIC).setColor(0xff5f6b50);
        if (ringing) {
            b.addAction(button(c, DECLINE, "Decline", 2)).addAction(button(c, ANSWER, "Answer", 3));
            if (loud) b.setFullScreenIntent(open, true);
        } else {
            b.addAction(button(c, END, "End call", 4));
            long t = k.getDetails().getConnectTimeMillis();
            if (t > 0) b.setWhen(t).setShowWhen(true).setUsesChronometer(true);
            else noteStale = true; // Draw again once it connects, so the timer starts.
        }
        b.setOnlyAlertOnce(true);
        m.notify(NOTE, b.build());
    }
}
