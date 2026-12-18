package com.prasannar.lcdhome;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowManager;

/** The call screen. It also opens over the lock screen. */
public class CallActivity extends LcdActivity {
    @Override
    boolean isHome() {
        return false;
    }

    @Override
    protected void onCreate(Bundle state) {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 27) {
            try {
                android.app.Activity.class.getMethod("setShowWhenLocked", boolean.class).invoke(this, true);
                android.app.Activity.class.getMethod("setTurnScreenOn", boolean.class).invoke(this, true);
            } catch (Exception e) {
                Crash.note(this, e);
            }
        }
        super.onCreate(state);
        view.callMode = true;
        view.ui.go(Ui.CALL);
        act(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        view.ui.go(Ui.CALL);
        act(i);
        view.invalidate();
    }

    private void act(Intent i) {
        if (i == null || !CallCore.ANSWER.equals(i.getAction())) return;
        i.setAction(null);
        phone.callCmd(Sys.C_ANSWER);
    }

    @Override
    void changed() {
        super.changed();
        view.post(new Runnable() {
            @Override
            public void run() {
                Sys.Talk t;
                try {
                    if (CallCore.over()) {
                        if (!isFinishing()) finish();
                        return;
                    }
                    t = CallCore.talk();
                } catch (Throwable e) {
                    CallCore.fail(CallActivity.this, e);
                    return;
                }
                int awake = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
                if (t != null && (t.state == Sys.Talk.RINGING || t.state == Sys.Talk.DIALING)) getWindow().addFlags(awake);
                else getWindow().clearFlags(awake);
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        CallCore.showing = true;
        CallCore.update();
        changed();
    }

    @Override
    protected void onStop() {
        super.onStop();
        CallCore.showing = false;
        CallCore.update();
    }
}
