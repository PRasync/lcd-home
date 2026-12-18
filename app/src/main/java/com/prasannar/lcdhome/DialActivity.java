package com.prasannar.lcdhome;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

/** The keypad, opened when another app wants to dial a number. */
public class DialActivity extends LcdActivity {
    @Override
    boolean isHome() {
        return false;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        open(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        open(i);
    }

    private void open(Intent i) {
        Uri u = i == null ? null : i.getData();
        // This only fills the keypad in. Nothing is called until the person taps Call.
        view.ui.startKeypad(u != null && "tel".equals(u.getScheme()) ? u.getSchemeSpecificPart() : "");
        view.invalidate();
    }
}
