package com.prasannar.lcdhome;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;

/** Shared by the home, dial and call screens. One view draws everything. */
abstract class LcdActivity extends Activity {
    Phone phone;
    LcdView view;
    private final Runnable redraw = new Runnable() {
        @Override
        public void run() {
            changed();
        }
    };

    /** The home screen loads apps, weather and the torch. The others do not need them. */
    abstract boolean isHome();

    void changed() {
        view.brush.photo = phone.photo;
        view.postInvalidate();
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        phone = new Phone(this, isHome());
        final Ui ui = new Ui(phone);
        ui.guest = !isHome();
        view = new LcdView(this, ui);
        FrameLayout box = new FrameLayout(this);
        box.addView(view, new FrameLayout.LayoutParams(-1, -1));
        setContentView(box);
        view.onField = new Runnable() {
            @Override
            public void run() {
                placeField();
            }
        };
        view.onGround = new Runnable() {
            @Override
            public void run() {
                fullScreen();
            }
        };
        phone.start(redraw);
        // After start: opening a page can ask the phone for data.
        if (state != null) ui.restore(state.getFloatArray("page"));
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putFloatArray("page", view.ui.keep());
    }

    private EditText field;

    /** Lays a real text box over the drawn one, so the phone's own keyboard can type there. */
    private void placeField() {
        final Ui ui = view.ui;
        float[] f = ui.field;
        InputMethodManager keys = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (f == null) {
            if (field == null || field.getVisibility() == View.GONE) return;
            keys.hideSoftInputFromWindow(field.getWindowToken(), 0);
            field.setVisibility(View.GONE);
            ui.realField = false;
            fullScreen();
            return;
        }
        if (field == null) {
            field = new EditText(this);
            field.setBackground(null);
            field.setPadding(0, 0, 0, 0);
            field.setGravity(Gravity.TOP | Gravity.START);
            field.setHint("Your answer");
            field.setTypeface(Brush.mono(this));
            field.setImeOptions(EditorInfo.IME_ACTION_SEND | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
            field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT);
            // One message, but shown on several lines.
            field.setHorizontallyScrolling(false);
            field.setMaxLines(4);
            field.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

                @Override
                public void onTextChanged(CharSequence s, int a, int b, int c) {}

                @Override
                public void afterTextChanged(Editable s) {
                    ui.replyText = s.toString();
                    view.invalidate();
                }
            });
            field.setOnEditorActionListener(new TextView.OnEditorActionListener() {
                @Override
                public boolean onEditorAction(TextView v, int action, KeyEvent e) {
                    if (action != EditorInfo.IME_ACTION_SEND) return false;
                    ui.perform(Ui.SEND, 0);
                    view.invalidate();
                    return true;
                }
            });
            ((FrameLayout) view.getParent()).addView(field);
        }
        float k = view.unit();
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(Math.round(f[2] * k), Math.round(f[3] * k));
        p.leftMargin = Math.round(f[0] * k);
        p.topMargin = Math.round(f[1] * k);
        field.setLayoutParams(p);
        field.setTextSize(TypedValue.COMPLEX_UNIT_PX, 14 * k);
        field.setTextColor(ui.F);
        field.setHintTextColor(ui.D);
        if (field.getVisibility() == View.VISIBLE && ui.realField) return;
        field.setText("");
        field.setVisibility(View.VISIBLE);
        ui.realField = true;
        view.invalidate();
        field.requestFocus();
        keys.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT);
    }

    private void fullScreen() {
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(0);
        w.setNavigationBarColor(0);
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(view.ui.ground()));
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                // Draw beside the camera hole: LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                WindowManager.LayoutParams p = w.getAttributes();
                WindowManager.LayoutParams.class.getField("layoutInDisplayCutoutMode").setInt(p, 1);
                w.setAttributes(p);
            } catch (Exception e) {
                Crash.note(this, e);
            }
        }
        int f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
        if (Build.VERSION.SDK_INT >= 26 && view.ui.light()) f |= 0x10; // dark navigation icons
        view.setSystemUiVisibility(f);
    }

    @Override
    protected void onStart() {
        super.onStart();
        phone.show();
    }

    @Override
    protected void onStop() {
        phone.hide();
        super.onStop();
    }

    /** Gives memory back when the screen is hidden. */
    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level < TRIM_MEMORY_UI_HIDDEN) return;
        phone.photo = null;
        view.brush.photo = null;
    }

    @Override
    protected void onResume() {
        super.onResume();
        fullScreen();
        phone.resume();
        view.invalidate();
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        if (code == 2) phone.homeAnswer();
        if (code == 3) phone.phoneAnswer();
        if (code == 4 && result == RESULT_OK) phone.photoAnswer(data);
        if ((code == 5 || code == 6) && result == RESULT_OK) phone.setupAnswer(code == 5, data);
        view.invalidate();
    }

    @Override
    public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) fullScreen();
    }

    @Override
    public void onBackPressed() {
        view.ui.back();
        view.invalidate();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] result) {
        phone.permissionAnswer(names, result);
        view.invalidate();
    }

    @Override
    protected void onDestroy() {
        phone.stop();
        super.onDestroy();
    }
}
