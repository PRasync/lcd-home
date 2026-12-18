package com.prasannar.lcdhome;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.os.Bundle;

/** The same panel as a widget. LockStar can put it anywhere on the lock screen. */
public class PanelWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        LockReceiver.work(c, goAsync(), true);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) {
        LockReceiver.work(c, goAsync(), false);
    }
}
