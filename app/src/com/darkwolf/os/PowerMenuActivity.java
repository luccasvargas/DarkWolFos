package com.darkwolf.os;

import android.app.Activity;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Translucent System Power Dialog Activity triggered anywhere in Android TV (Home, UniTV, SmartTube, Netflix)
 * whenever the user presses the physical Power button on their remote control!
 */
public class PowerMenuActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);

        FrameLayout backdrop = new FrameLayout(this);
        backdrop.setBackgroundColor(0xDC040508);
        backdrop.setClickable(true);
        backdrop.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setClickable(true);
        panel.setPadding(dp(28), dp(24), dp(28), dp(24));
        panel.setBackground(makeRounded(0xFF131720, 0x36FFFFFF, 1, 22));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        ImageView pIc = new ImageView(this);
        pIc.setImageResource(R.drawable.ic_vec_power);
        pIc.setColorFilter(0xFFF5F7FA, PorterDuff.Mode.SRC_IN);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(dp(22), dp(22));
        icLp.rightMargin = dp(10);
        titleRow.addView(pIc, icLp);

        TextView title = new TextView(this);
        title.setText("Energia — DarkWolFos");
        title.setTextColor(0xFFF5F7FA);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleRow.addView(title);
        panel.addView(titleRow);

        TextView sub = new TextView(this);
        sub.setText("Escolha o que deseja fazer na sua TV Box:");
        sub.setTextColor(0xFF8A92A0);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        sub.setPadding(0, dp(5), 0, dp(16));
        panel.addView(sub);

        View btnSleep = makeOptionRow(
                "Desligar Tela / Modo Standby",
                "Apaga a TV na hora sem reiniciar (aperte Power no controle para religar)",
                "Desligar Tela", true, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        finish();
                        RootController.powerAction(getApplicationContext(), "sleep");
                    }
                });
        panel.addView(btnSleep);

        panel.addView(makeOptionRow(
                "Reiniciar TV Box",
                "Fecha os aplicativos e reinicia o sistema Android TV",
                "Reiniciar", false, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        finish();
                        RootController.powerAction(getApplicationContext(), "reboot");
                    }
                }));

        panel.addView(makeOptionRow(
                "Desligamento Completo",
                "Encerra completamente o sistema",
                "Desligar", false, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        finish();
                        RootController.powerAction(getApplicationContext(), "shutdown");
                    }
                }));

        panel.addView(makeOptionRow(
                "Cancelar",
                "Continuar assistindo",
                "Voltar", false, new View.OnClickListener() {
                    @Override public void onClick(View v) { finish(); }
                }));

        backdrop.addView(panel, new FrameLayout.LayoutParams(
                dp(560), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        setContentView(backdrop);
        btnSleep.requestFocus();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_F11
                || keyCode == KeyEvent.KEYCODE_POWER
                || keyCode == KeyEvent.KEYCODE_TV_POWER) {
            // Pressing Power a second time while menu is open puts TV straight into Standby!
            finish();
            RootController.powerAction(getApplicationContext(), "sleep");
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private View makeOptionRow(String title, String subtitle, String actionText,
                               final boolean primary, View.OnClickListener click) {
        final LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), dp(14), dp(20), dp(14));
        row.setFocusable(true);
        row.setFocusableInTouchMode(true);
        row.setClickable(true);

        final GradientDrawable normal = makeRounded(0xFF1A1F2B, 0x1EFFFFFF, 1, 14);
        final GradientDrawable focused = makeRounded(0xFFF5F7FA, 0xFFFFFFFF, 2, 14);
        row.setBackground(normal);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);

        final TextView tTv = new TextView(this);
        tTv.setText(title);
        tTv.setTextColor(0xFFF5F7FA);
        tTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        tTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        info.addView(tTv);

        final TextView sTv = new TextView(this);
        sTv.setText(subtitle);
        sTv.setTextColor(0xFF8A92A0);
        sTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        sTv.setPadding(0, dp(2), 0, 0);
        info.addView(sTv);

        row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView actTv = new TextView(this);
        actTv.setText(actionText);
        actTv.setTextColor(primary ? 0xFF3B82F6 : 0xFFD0D7E2);
        actTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        actTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        actTv.setPadding(dp(16), 0, 0, 0);
        row.addView(actTv);

        row.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                row.setBackground(hasFocus ? focused : normal);
                tTv.setTextColor(hasFocus ? 0xFF050608 : 0xFFF5F7FA);
                sTv.setTextColor(hasFocus ? 0xFF3A4150 : 0xFF8A92A0);
                actTv.setTextColor(hasFocus ? 0xFF050608 : (primary ? 0xFF3B82F6 : 0xFFD0D7E2));
            }
        });
        row.setOnClickListener(click);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        row.setLayoutParams(lp);
        return row;
    }

    private GradientDrawable makeRounded(int fill, int stroke, int strokeDp, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        d.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) d.setStroke(dp(strokeDp), stroke);
        return d;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
