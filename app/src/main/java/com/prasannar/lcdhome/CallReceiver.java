package com.prasannar.lcdhome;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The Decline and End buttons on the call notification. */
public class CallReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        try {
            CallCore.command(c, CallCore.DECLINE.equals(i.getAction()) ? Sys.C_DECLINE : Sys.C_END);
        } catch (Throwable t) {
            CallCore.fail(c, t);
        }
    }
}
