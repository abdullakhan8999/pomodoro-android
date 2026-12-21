package com.pomodoro.tomato;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Widget look, opened from the sliders icon on the widget, from the widget's long-press
 * "Settings" (Android 12+), or when the widget is first added on older Android.
 */
public class WidgetSettingsActivity extends Activity {

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        // Keep the widget whether the person taps Done or goes back.
        int id = getIntent() == null ? AppWidgetManager.INVALID_APPWIDGET_ID
                : getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        Intent result = new Intent();
        if (id != AppWidgetManager.INVALID_APPWIDGET_ID) result.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        setResult(RESULT_OK, result);
        Widgets.updateAll(this);

        boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        int bg = night ? 0xFF1E1513 : 0xFFFFFFFF;
        int ink = night ? 0xFFF5EBE7 : 0xFF2B1712;
        int mut = night ? 0xFFB7A199 : 0xFF7B5C54;
        int field = night ? 0xFF2C1F1B : 0xFFFBF3F0;
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);
        if (!night) getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(bg);
        scroll.setFillViewport(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = WidgetLook.dp(this, 20);
        col.setPadding(pad, pad, pad, WidgetLook.dp(this, 28));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView h = new TextView(this);
        h.setText("Widget look");
        h.setTextSize(26);
        h.setTextColor(ink);
        h.setTypeface(Typeface.DEFAULT_BOLD);
        titles.addView(h);
        TextView sub = new TextView(this);
        sub.setText(id != AppWidgetManager.INVALID_APPWIDGET_ID
                ? Widgets.typeName(this, id) + " widget"
                : "Default for all your Pomodoro widgets");
        sub.setTextSize(13);
        sub.setTextColor(mut);
        titles.addView(sub);
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        TextView done = new TextView(this);
        done.setText("Done");
        done.setTextSize(15);
        done.setTypeface(Typeface.DEFAULT_BOLD);
        done.setTextColor(Color.WHITE);
        done.setGravity(Gravity.CENTER);
        int dpad = WidgetLook.dp(this, 18);
        done.setPadding(dpad, 0, dpad, 0);
        GradientDrawable dg = new GradientDrawable();
        dg.setColor(MainActivity.COL[Engine.FOCUS]);
        dg.setCornerRadius(WidgetLook.dp(this, 22));
        done.setBackground(dg);
        done.setClickable(true);
        done.setFocusable(true);
        done.setOnClickListener(v -> finish());
        head.addView(done, new LinearLayout.LayoutParams(-2, WidgetLook.dp(this, 44)));
        col.addView(head);

        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.topMargin = WidgetLook.dp(this, 16);
        col.addView(WidgetLook.card(this, night, id != AppWidgetManager.INVALID_APPWIDGET_ID ? id : -1), clp);

        TextView open = new TextView(this);
        open.setText("Open Pomodoro");
        open.setTextSize(15);
        open.setTypeface(Typeface.DEFAULT_BOLD);
        open.setTextColor(ink);
        open.setGravity(Gravity.CENTER);
        GradientDrawable og = new GradientDrawable();
        og.setColor(field);
        og.setCornerRadius(WidgetLook.dp(this, 22));
        open.setBackground(og);
        open.setClickable(true);
        open.setFocusable(true);
        open.setOnClickListener(v -> {
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            finish();
        });
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(-1, WidgetLook.dp(this, 48));
        olp.topMargin = WidgetLook.dp(this, 20);
        col.addView(open, olp);

        if (getResources().getConfiguration().screenWidthDp >= 600) {
            LinearLayout center = new LinearLayout(this);
            center.setGravity(Gravity.CENTER_HORIZONTAL);
            center.addView(col, new LinearLayout.LayoutParams(Math.min(WidgetLook.dp(this, 560),
                    getResources().getDisplayMetrics().widthPixels), -2));
            scroll.addView(center);
        } else {
            scroll.addView(col);
        }
        setContentView(scroll);
    }
}
