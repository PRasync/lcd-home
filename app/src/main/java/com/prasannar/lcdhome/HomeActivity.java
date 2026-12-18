package com.prasannar.lcdhome;

import android.content.Intent;

/** The home screen. */
public class HomeActivity extends LcdActivity {
    @Override
    boolean isHome() {
        return true;
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        view.ui.go(Ui.HOME);
        view.invalidate();
    }
}
