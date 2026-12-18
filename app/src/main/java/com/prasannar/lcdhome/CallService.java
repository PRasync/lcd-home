package com.prasannar.lcdhome;

import android.content.Intent;
import android.os.IBinder;
import android.telecom.Call;
import android.telecom.CallAudioState;
import android.telecom.InCallService;

/** Android connects to this when LCD Home is the phone app. */
public class CallService extends InCallService {
    @Override
    public IBinder onBind(Intent i) {
        // Null hands the call to the phone's own call screen.
        if (CallCore.paused(this)) return null;
        CallCore.service = this;
        return super.onBind(i);
    }

    @Override
    public boolean onUnbind(Intent i) {
        try {
            CallCore.clear();
            CallCore.cancelNote(this);
        } catch (Throwable t) {
            CallCore.fail(this, t);
        }
        CallCore.service = null;
        return super.onUnbind(i);
    }

    @Override
    public void onCallAdded(Call c) {
        try {
            CallCore.service = this;
            CallCore.add(c);
        } catch (Throwable t) {
            CallCore.fail(this, t);
        }
    }

    @Override
    public void onCallRemoved(Call c) {
        try {
            CallCore.remove(c);
        } catch (Throwable t) {
            CallCore.fail(this, t);
        }
    }

    @Override
    public void onCallAudioStateChanged(CallAudioState s) {
        CallCore.audio = s;
        CallCore.update();
    }

    @Override
    public void onBringToForeground(boolean keypad) {
        CallCore.show(this);
    }
}
