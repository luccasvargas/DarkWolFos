package com.darkwolf.os;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.InputStreamReader;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * DarkWolFos v3.8 System Overlay Engine:
 *  1. Lightweight Opaque Movie Loading Curtain (`FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCHABLE`):
 *     Completely hides UniTV's internal startup/keyboard/manual search behind a clean Apple TV
 *     backdrop with the movie's cached poster and static step progress bar (zero 60fps spinner so
 *     `uiautomator dump` stays fast & idle!), fading out only when VodDetailsActivity is ready.
 *  2. Global Remote Control Power Menu (`TYPE_APPLICATION_OVERLAY` + Root IR `/dev/input/event1` watcher):
 *     Intercepts the physical Power key (NEC IR 0xad524fb0 -> key 69 F11) across ANY running app
 *     and displays the DarkWolFos Power Menu (Standby / Blackout / Reboot / Shutdown).
 */
public class DarkWolfOverlayManager {

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final AtomicBoolean WATCHER_STARTED = new AtomicBoolean(false);

    // Movie Loading Curtain state
    private static View curtainView = null;
    private static TextView curtainStatusTv = null;
    private static View curtainProgressFill = null;
    private static int curtainBarMaxW = 1;
    private static Runnable curtainWatchdog = null;

    // Global Power Overlay state
    private static View powerOverlayView = null;
    private static volatile long lastPowerTriggerMs = 0L;
    private static volatile long lastInteractiveFalseMs = 0L;

    // =========================================================================================
    // 1. MOVIE LOADING CURTAIN (Hides UniTV manual search completely!)
    // =========================================================================================

    public static void showMovieCurtain(final Context appCtx, final CinemaRepository.MediaItem item) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                removeCurtainImmediate(appCtx);
                try {
                    WindowManager wm = (WindowManager) appCtx.getSystemService(Context.WINDOW_SERVICE);
                    if (wm == null) return;

                    FrameLayout root = new FrameLayout(appCtx);
                    root.setBackground(new GradientDrawable(
                            GradientDrawable.Orientation.TOP_BOTTOM,
                            new int[]{0xFF090B10, 0xFF050608, 0xFF020203}
                    ));
                    if (Build.VERSION.SDK_INT >= 19) {
                        root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
                    }

                    // Center card: cached Poster (0 network weight!) + Title + Static Progress Step Bar
                    LinearLayout center = new LinearLayout(appCtx);
                    center.setOrientation(LinearLayout.HORIZONTAL);
                    center.setGravity(Gravity.CENTER_VERTICAL);
                    center.setPadding(dp(appCtx, 36), dp(appCtx, 30), dp(appCtx, 40), dp(appCtx, 30));
                    center.setBackground(makeRounded(appCtx, 0xFF12151D, 0x26FFFFFF, 1, 24));

                    Bitmap cachedPoster = item != null ? CinemaRepository.getCachedPosterMemoryOnly(item.posterUrl) : null;
                    if (cachedPoster != null) {
                        FrameLayout pBox = new FrameLayout(appCtx);
                        pBox.setBackground(makeRounded(appCtx, 0xFF1A1E28, 0x28FFFFFF, 1, 14));
                        clipRound(appCtx, pBox, 14);
                        ImageView pIv = new ImageView(appCtx);
                        pIv.setImageBitmap(cachedPoster);
                        pIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                        pBox.addView(pIv, new FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(dp(appCtx, 132), dp(appCtx, 198));
                        pLp.rightMargin = dp(appCtx, 28);
                        center.addView(pBox, pLp);
                    } else {
                        FrameLayout logoBox = new FrameLayout(appCtx);
                        logoBox.setBackground(makeRounded(appCtx, 0xFF191D27, 0x24FFFFFF, 1, 20));
                        ImageView wIv = new ImageView(appCtx);
                        wIv.setImageResource(R.drawable.wolf_mark);
                        logoBox.addView(wIv, new FrameLayout.LayoutParams(dp(appCtx, 52), dp(appCtx, 52), Gravity.CENTER));
                        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(dp(appCtx, 96), dp(appCtx, 96));
                        lLp.rightMargin = dp(appCtx, 26);
                        center.addView(logoBox, lLp);
                    }

                    LinearLayout info = new LinearLayout(appCtx);
                    info.setOrientation(LinearLayout.VERTICAL);

                    LinearLayout brandRow = new LinearLayout(appCtx);
                    brandRow.setOrientation(LinearLayout.HORIZONTAL);
                    brandRow.setGravity(Gravity.CENTER_VERTICAL);

                    ImageView smallWolf = new ImageView(appCtx);
                    smallWolf.setImageResource(R.drawable.wolf_mark);
                    LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(dp(appCtx, 16), dp(appCtx, 16));
                    swLp.rightMargin = dp(appCtx, 7);
                    brandRow.addView(smallWolf, swLp);

                    TextView eyebrow = new TextView(appCtx);
                    eyebrow.setText("DARKWOLF CINEMA");
                    eyebrow.setTextColor(0xFF8A92A0);
                    eyebrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                    eyebrow.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                    brandRow.addView(eyebrow);
                    info.addView(brandRow);

                    TextView titleTv = new TextView(appCtx);
                    titleTv.setText(item != null ? item.title : "Carregando...");
                    titleTv.setTextColor(0xFFF5F7FA);
                    titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
                    titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                    titleTv.setMaxLines(2);
                    titleTv.setEllipsize(TextUtils.TruncateAt.END);
                    titleTv.setPadding(0, dp(appCtx, 6), 0, dp(appCtx, 4));
                    info.addView(titleTv);

                    if (item != null) {
                        StringBuilder sub = new StringBuilder();
                        if (!item.year.isEmpty()) sub.append(item.year).append("  •  ");
                        sub.append(item.genreDisplay);
                        if (!item.imdbText.isEmpty()) sub.append("  •  IMDb ★ ").append(item.imdbText);
                        TextView metaTv = new TextView(appCtx);
                        metaTv.setText(sub.toString());
                        metaTv.setTextColor(0xFF9AA3B2);
                        metaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                        info.addView(metaTv);
                    }

                    curtainStatusTv = new TextView(appCtx);
                    curtainStatusTv.setText("Preparando sua sessao...");
                    curtainStatusTv.setTextColor(0xFFD8E0EC);
                    curtainStatusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
                    curtainStatusTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                    curtainStatusTv.setPadding(0, dp(appCtx, 18), 0, dp(appCtx, 8));
                    info.addView(curtainStatusTv);

                    // Static step progress track (0 continuous animations -> uiautomator stays 100% idle!)
                    curtainBarMaxW = dp(appCtx, 360);
                    FrameLayout track = new FrameLayout(appCtx);
                    track.setBackground(makeRounded(appCtx, 0xFF232836, 0, 0, 999));
                    track.setLayoutParams(new LinearLayout.LayoutParams(curtainBarMaxW, dp(appCtx, 6)));

                    curtainProgressFill = new View(appCtx);
                    curtainProgressFill.setBackground(makeRounded(appCtx, 0xFF3B82F6, 0, 0, 999));
                    track.addView(curtainProgressFill, new FrameLayout.LayoutParams(
                            (int) (curtainBarMaxW * 0.18f), ViewGroup.LayoutParams.MATCH_PARENT));
                    info.addView(track);

                    TextView hintTv = new TextView(appCtx);
                    hintTv.setText("Aguarde alguns instantes sem mexer no controle");
                    hintTv.setTextColor(0xFF68707E);
                    hintTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                    hintTv.setPadding(0, dp(appCtx, 10), 0, 0);
                    info.addView(hintTv);

                    center.addView(info, new LinearLayout.LayoutParams(dp(appCtx, 380), ViewGroup.LayoutParams.WRAP_CONTENT));

                    root.addView(center, new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

                    int overlayType = Build.VERSION.SDK_INT >= 26
                            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                            : WindowManager.LayoutParams.TYPE_PHONE;

                    WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                            WindowManager.LayoutParams.MATCH_PARENT,
                            WindowManager.LayoutParams.MATCH_PARENT,
                            overlayType,
                            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                    | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                                    | WindowManager.LayoutParams.FLAG_FULLSCREEN,
                            PixelFormat.OPAQUE
                    );
                    lp.gravity = Gravity.TOP | Gravity.LEFT;

                    wm.addView(root, lp);
                    curtainView = root;

                    // Safety watchdog: never leave curtain stuck beyond 50s
                    curtainWatchdog = new Runnable() {
                        @Override public void run() { hideMovieCurtain(appCtx); }
                    };
                    MAIN.postDelayed(curtainWatchdog, 50000);
                } catch (Throwable ignored) {}
            }
        });
    }

    public static void updateMovieCurtain(final int percent, final String statusText) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                if (curtainView == null) return;
                if (curtainStatusTv != null && statusText != null) {
                    curtainStatusTv.setText(statusText);
                }
                if (curtainProgressFill != null) {
                    int clamped = Math.max(8, Math.min(100, percent));
                    ViewGroup.LayoutParams lp = curtainProgressFill.getLayoutParams();
                    lp.width = (curtainBarMaxW * clamped) / 100;
                    curtainProgressFill.setLayoutParams(lp);
                }
            }
        });
    }

    public static void hideMovieCurtain(final Context appCtx) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                if (curtainWatchdog != null) {
                    MAIN.removeCallbacks(curtainWatchdog);
                    curtainWatchdog = null;
                }
                final View target = curtainView;
                if (target == null) return;
                curtainView = null;
                curtainStatusTv = null;
                curtainProgressFill = null;

                target.animate().alpha(0f).setDuration(240).withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            WindowManager wm = (WindowManager) appCtx.getSystemService(Context.WINDOW_SERVICE);
                            if (wm != null) wm.removeViewImmediate(target);
                        } catch (Throwable ignored) {}
                    }
                }).start();
            }
        });
    }

    private static void removeCurtainImmediate(Context appCtx) {
        if (curtainWatchdog != null) {
            MAIN.removeCallbacks(curtainWatchdog);
            curtainWatchdog = null;
        }
        if (curtainView != null) {
            try {
                WindowManager wm = (WindowManager) appCtx.getSystemService(Context.WINDOW_SERVICE);
                if (wm != null) wm.removeViewImmediate(curtainView);
            } catch (Throwable ignored) {}
            curtainView = null;
            curtainStatusTv = null;
            curtainProgressFill = null;
        }
    }

    // =========================================================================================
    // 2. GLOBAL REMOTE CONTROL POWER KEY INTERCEPTOR & SYSTEM OVERLAY POWER MENU
    // =========================================================================================

    public static void startGlobalPowerKeyWatcher(final Context appCtx) {
        if (!WATCHER_STARTED.compareAndSet(false, true)) return;

        // Track screen off timestamps so waking from Standby with Power button doesn't pop the menu right on wake
        new Thread(new Runnable() {
            @Override
            public void run() {
                PowerManager pm = (PowerManager) appCtx.getSystemService(Context.POWER_SERVICE);
                while (true) {
                    try {
                        if (pm != null && !pm.isInteractive()) {
                            lastInteractiveFalseMs = System.currentTimeMillis();
                        }
                        Thread.sleep(400);
                    } catch (Throwable ignored) {}
                }
            }
        }).start();

        // Blocking kernel input reader on /dev/input/event1 (aml_keypad IR receiver -> 0001 0045 00000001 = KEY_F11 DOWN)
        new Thread(new Runnable() {
            @Override
            public void run() {
                while (true) {
                    try {
                        Process p = Runtime.getRuntime().exec("su");
                        DataOutputStream os = new DataOutputStream(p.getOutputStream());
                        os.writeBytes("appops set com.darkwolf.os SYSTEM_ALERT_WINDOW allow 2>/dev/null\n"
                                + "getevent /dev/input/event1\n");
                        os.flush();

                        BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
                        String line;
                        while ((line = br.readLine()) != null) {
                            String low = line.trim().toLowerCase(Locale.US);
                            // EV_KEY (0001), key 69 F11 (0045) or key 116 POWER (0074) or key 142 SLEEP (008e), value DOWN (00000001)
                            if (low.endsWith("0001 0045 00000001")
                                    || low.endsWith("0001 0074 00000001")
                                    || low.endsWith("0001 008e 00000001")) {
                                onPhysicalPowerKeyPressed(appCtx);
                            }
                        }
                        p.waitFor();
                    } catch (Throwable ignored) {}
                    try { Thread.sleep(3000); } catch (InterruptedException ignored) {}
                }
            }
        }).start();
    }

    public static void onPhysicalPowerKeyPressed(final Context appCtx) {
        long now = System.currentTimeMillis();
        if (now - lastPowerTriggerMs < 550) return; // debounce IR repeat
        lastPowerTriggerMs = now;

        PowerManager pm = (PowerManager) appCtx.getSystemService(Context.POWER_SERVICE);
        if (pm != null && !pm.isInteractive()) {
            // Device was sleeping -> WAKE flag wakes screen; restore blue LED and don't show power dialog on wake!
            lastInteractiveFalseMs = now;
            RootController.runStartupFixes(appCtx, null);
            return;
        }
        if (now - lastInteractiveFalseMs < 1100) {
            RootController.runStartupFixes(appCtx, null);
            return;
        }

        MAIN.post(new Runnable() {
            @Override
            public void run() {
                if (powerOverlayView != null) {
                    dismissGlobalPowerOverlay(appCtx);
                } else {
                    showGlobalPowerOverlay(appCtx);
                }
            }
        });
    }

    public static void showGlobalPowerOverlay(final Context appCtx) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                dismissGlobalPowerOverlay(appCtx);
                try {
                    final WindowManager wm = (WindowManager) appCtx.getSystemService(Context.WINDOW_SERVICE);
                    if (wm == null) return;

                    FrameLayout backdrop = new FrameLayout(appCtx) {
                        @Override
                        public boolean dispatchKeyEvent(KeyEvent event) {
                            if (event.getAction() == KeyEvent.ACTION_DOWN
                                    && (event.getKeyCode() == KeyEvent.KEYCODE_BACK
                                    || event.getKeyCode() == KeyEvent.KEYCODE_ESCAPE)) {
                                dismissGlobalPowerOverlay(appCtx);
                                return true;
                            }
                            return super.dispatchKeyEvent(event);
                        }
                    };
                    backdrop.setBackgroundColor(0xDC040508);
                    backdrop.setClickable(true);

                    LinearLayout panel = new LinearLayout(appCtx);
                    panel.setOrientation(LinearLayout.VERTICAL);
                    panel.setPadding(dp(appCtx, 28), dp(appCtx, 24), dp(appCtx, 28), dp(appCtx, 24));
                    panel.setBackground(makeRounded(appCtx, 0xFF131720, 0x33FFFFFF, 1, 22));

                    LinearLayout titleRow = new LinearLayout(appCtx);
                    titleRow.setOrientation(LinearLayout.HORIZONTAL);
                    titleRow.setGravity(Gravity.CENTER_VERTICAL);

                    ImageView pIc = new ImageView(appCtx);
                    pIc.setImageResource(R.drawable.ic_vec_power);
                    pIc.setColorFilter(0xFFF5F7FA, PorterDuff.Mode.SRC_IN);
                    LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(dp(appCtx, 22), dp(appCtx, 22));
                    icLp.rightMargin = dp(appCtx, 10);
                    titleRow.addView(pIc, icLp);

                    TextView title = new TextView(appCtx);
                    title.setText("Energia — DarkWolFos");
                    title.setTextColor(0xFFF5F7FA);
                    title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
                    title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                    titleRow.addView(title);
                    panel.addView(titleRow);

                    TextView sub = new TextView(appCtx);
                    sub.setText("Escolha o que deseja fazer na sua TV Box:");
                    sub.setTextColor(0xFF8A92A0);
                    sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                    sub.setPadding(0, dp(appCtx, 5), 0, dp(appCtx, 16));
                    panel.addView(sub);

                    View btnSleep = makePowerOptionRow(appCtx,
                            "Desligar Tela / Modo Standby",
                            "Apaga a TV imediatamente sem reiniciar (aperte Power no controle para religar)",
                            "Desligar Tela", true, new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    dismissGlobalPowerOverlay(appCtx);
                                    lastInteractiveFalseMs = System.currentTimeMillis();
                                    RootController.powerAction(appCtx, "sleep");
                                }
                            });
                    panel.addView(btnSleep);

                    panel.addView(makePowerOptionRow(appCtx,
                            "Reiniciar TV Box",
                            "Fecha todos os aplicativos e reinicia o sistema Android TV",
                            "Reiniciar", false, new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    dismissGlobalPowerOverlay(appCtx);
                                    RootController.powerAction(appCtx, "reboot");
                                }
                            }));

                    panel.addView(makePowerOptionRow(appCtx,
                            "Desligamento Completo",
                            "Encerra o sistema operacional completamente",
                            "Desligar", false, new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    dismissGlobalPowerOverlay(appCtx);
                                    RootController.powerAction(appCtx, "shutdown");
                                }
                            }));

                    panel.addView(makePowerOptionRow(appCtx,
                            "Cancelar",
                            "Continuar assistindo",
                            "Voltar", false, new View.OnClickListener() {
                                @Override public void onClick(View v) {
                                    dismissGlobalPowerOverlay(appCtx);
                                }
                            }));

                    backdrop.addView(panel, new FrameLayout.LayoutParams(
                            dp(appCtx, 560), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

                    int overlayType = Build.VERSION.SDK_INT >= 26
                            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                            : WindowManager.LayoutParams.TYPE_SYSTEM_ALERT;

                    WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                            WindowManager.LayoutParams.MATCH_PARENT,
                            WindowManager.LayoutParams.MATCH_PARENT,
                            overlayType,
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                                    | WindowManager.LayoutParams.FLAG_FULLSCREEN,
                            PixelFormat.TRANSLUCENT
                    );
                    lp.gravity = Gravity.CENTER;

                    wm.addView(backdrop, lp);
                    powerOverlayView = backdrop;
                    btnSleep.requestFocus();
                } catch (Throwable ignored) {}
            }
        });
    }

    public static void dismissGlobalPowerOverlay(Context appCtx) {
        if (powerOverlayView != null) {
            try {
                WindowManager wm = (WindowManager) appCtx.getSystemService(Context.WINDOW_SERVICE);
                if (wm != null) wm.removeViewImmediate(powerOverlayView);
            } catch (Throwable ignored) {}
            powerOverlayView = null;
        }
    }

    private static View makePowerOptionRow(final Context ctx, String title, String subtitle,
                                           String actionText, final boolean primary, View.OnClickListener click) {
        final LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(ctx, 20), dp(ctx, 14), dp(ctx, 20), dp(ctx, 14));
        row.setFocusable(true);
        row.setFocusableInTouchMode(true);
        row.setClickable(true);

        final GradientDrawable normal = makeRounded(ctx, 0xFF1A1F2B, 0x1EFFFFFF, 1, 14);
        final GradientDrawable focused = makeRounded(ctx, 0xFFF5F7FA, 0xFFFFFFFF, 2, 14);
        row.setBackground(normal);

        LinearLayout info = new LinearLayout(ctx);
        info.setOrientation(LinearLayout.VERTICAL);

        final TextView tTv = new TextView(ctx);
        tTv.setText(title);
        tTv.setTextColor(0xFFF5F7FA);
        tTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        tTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        info.addView(tTv);

        final TextView sTv = new TextView(ctx);
        sTv.setText(subtitle);
        sTv.setTextColor(0xFF8A92A0);
        sTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        sTv.setPadding(0, dp(ctx, 2), 0, 0);
        info.addView(sTv);

        row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView actTv = new TextView(ctx);
        actTv.setText(actionText);
        actTv.setTextColor(primary ? 0xFF3B82F6 : 0xFFD0D7E2);
        actTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        actTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        actTv.setPadding(dp(ctx, 16), 0, 0, 0);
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
        lp.bottomMargin = dp(ctx, 10);
        row.setLayoutParams(lp);
        return row;
    }

    private static GradientDrawable makeRounded(Context ctx, int fill, int stroke, int strokeDp, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        d.setCornerRadius(dp(ctx, radiusDp));
        if (strokeDp > 0) d.setStroke(dp(ctx, strokeDp), stroke);
        return d;
    }

    private static void clipRound(final Context ctx, View v, final int radiusDp) {
        if (Build.VERSION.SDK_INT >= 21) {
            v.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(ctx, radiusDp));
                }
            });
            v.setClipToOutline(true);
        }
    }

    private static int dp(Context ctx, int v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }
}
