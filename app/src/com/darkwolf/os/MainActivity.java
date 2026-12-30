package com.darkwolf.os;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * DarkWolFos v3.0.0 — Minimalist Apple TV Cinema OS with GitHub OTA Updates.
 */
public class MainActivity extends Activity {

    private static final int COL_BG_TOP     = 0xFF0A0B0E;
    private static final int COL_BG_BOTTOM  = 0xFF020203;
    private static final int COL_SURFACE    = 0xFF14161B;
    private static final int COL_SURFACE_HI = 0xFF21252E;
    private static final int COL_PILL_BAR   = 0xFF15181E;
    private static final int COL_WHITE      = 0xFFF5F7FA;
    private static final int COL_MUTED      = 0xFF8A919E;
    private static final int COL_ACCENT     = 0xFF3B82F6;
    private static final int COL_SUCCESS    = 0xFF10B981;

    private static final int TAB_HOME     = 0;
    private static final int TAB_CINEMA   = 1;
    private static final int TAB_STORE    = 2;
    private static final int VIEW_SETTINGS = 3;
    private static final int VIEW_FILES    = 4;

    private int activeTab = TAB_HOME;
    private File currentDir = null;

    // Exact responsive geometry (zero side clipping on any TV!)
    private int screenW;
    private int sidePad;
    private int usableW;
    private int gridGap;
    private int col5Width;
    private int col5Height;

    // Cinema state
    private List<CinemaRepository.MediaItem> allReleases = new ArrayList<CinemaRepository.MediaItem>();
    private List<CinemaRepository.MediaItem> displayedCinema = new ArrayList<CinemaRepository.MediaItem>();
    private String activeCinemaFilter = "Mais Atuais";
    private String cinemaStatusMsg = "Carregando lancamentos...";
    private LinearLayout cinemaGridHolder;
    private int heroIndex = 0;

    private FrameLayout contentContainer;
    private TextView clockView;
    private TextView wifiQuickBtn;
    private final TextView[] navTabs = new TextView[3];

    private ImageView heroBackdropIv;
    private ImageView heroPosterIv;
    private TextView heroMetaTv;
    private TextView heroTitleTv;
    private TextView heroSummaryTv;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            updateClockAndNet();
            // Auto-retry cinema catalog if boot started before Wi-Fi connected
            if (allReleases.isEmpty() && isNetworkConnected()) {
                refreshCinemaCatalog(false);
            }
            uiHandler.postDelayed(this, 4000);
        }
    };
    private final Runnable heroRotate = new Runnable() {
        @Override
        public void run() {
            if (activeTab == TAB_HOME && !allReleases.isEmpty()) {
                heroIndex = (heroIndex + 1) % Math.min(allReleases.size(), 12);
                bindHeroMovie(allReleases.get(heroIndex));
            }
            uiHandler.postDelayed(this, 12000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);

        computeResponsiveGeometry();
        requestStoragePerms();
        buildTvOsShell();
        selectTab(TAB_HOME);

        // Startup fixes: BR NTP/HTTP clock sync + Sao Paulo timezone + front LED polarity
        RootController.runStartupFixes(this, new Runnable() {
            @Override public void run() { updateClockAndNet(); }
        });

        refreshCinemaCatalog(false);
    }

    private void computeResponsiveGeometry() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        screenW = Math.max(dm.widthPixels, dm.heightPixels);
        // 5.5% overscan-safe margin on left & right so NO card or focus zoom ever clips!
        sidePad = Math.max(dp(56), (int) (screenW * 0.055f));
        usableW = screenW - sidePad * 2;
        gridGap = dp(16);
        col5Width = (usableW - gridGap * 4) / 5;
        col5Height = (col5Width * 9) / 16;
    }

    @Override
    protected void onResume() {
        super.onResume();
        computeResponsiveGeometry();
        updateClockAndNet();
        uiHandler.removeCallbacks(clockTick);
        uiHandler.post(clockTick);
        uiHandler.removeCallbacks(heroRotate);
        uiHandler.postDelayed(heroRotate, 12000);
        RootController.runStartupFixes(this, new Runnable() {
            @Override public void run() { updateClockAndNet(); }
        });
        if (activeTab == TAB_HOME) renderHomeTab();
        else if (activeTab == TAB_STORE) renderStoreTab();
    }

    @Override
    protected void onPause() {
        super.onPause();
        uiHandler.removeCallbacks(clockTick);
        uiHandler.removeCallbacks(heroRotate);
    }

    @Override
    public void onBackPressed() {
        if (activeTab == VIEW_FILES) {
            if (currentDir != null) {
                File p = currentDir.getParentFile();
                currentDir = (p != null && p.canRead() && !p.getAbsolutePath().equals("/")) ? p : null;
                renderFilesView();
            } else {
                showSettingsView();
            }
            return;
        }
        if (activeTab != TAB_HOME) {
            selectTab(TAB_HOME);
        }
    }

    private void refreshCinemaCatalog(boolean forceNetwork) {
        CinemaRepository.loadTopReleases(this, forceNetwork, new CinemaRepository.CatalogCallback() {
            @Override
            public void onLoaded(List<CinemaRepository.MediaItem> items) {
                if (items != null && !items.isEmpty()) {
                    allReleases = items;
                    if ("Mais Atuais".equals(activeCinemaFilter)) {
                        displayedCinema = new ArrayList<CinemaRepository.MediaItem>(items);
                    }
                    if (activeTab == TAB_HOME) {
                        bindHeroMovie(allReleases.get(heroIndex % allReleases.size()));
                    } else if (activeTab == TAB_CINEMA && cinemaGridHolder != null) {
                        populateCinemaGrid();
                    }
                }
            }

            @Override
            public void onError(String message) {
                cinemaStatusMsg = message;
                if (activeTab == TAB_CINEMA && cinemaGridHolder != null) {
                    populateCinemaGrid();
                }
            }
        });
    }

    private void requestStoragePerms() {
        if (Build.VERSION.SDK_INT >= 23) {
            if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                }, 101);
            }
        }
    }

    // =========================================================================
    // TOP BAR: [Wolf] DarkWolFos  |  Inicio • Cinema • Loja  |  [Wi-Fi] [↻] [⚙] [⏻] 01:55
    // =========================================================================
    private void buildTvOsShell() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{COL_BG_TOP, 0xFF040507, COL_BG_BOTTOM}
        ));
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setClipChildren(false);
        header.setClipToPadding(false);
        header.setPadding(sidePad, dp(22), sidePad, dp(12));

        // Left Brand
        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.HORIZONTAL);
        brand.setGravity(Gravity.CENTER_VERTICAL);

        ImageView wolf = new ImageView(this);
        wolf.setImageResource(R.drawable.wolf_mark);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(dp(26), dp(26));
        wlp.rightMargin = dp(9);
        brand.addView(wolf, wlp);

        TextView bMain = new TextView(this);
        bMain.setText("DarkWolF");
        bMain.setTextColor(COL_WHITE);
        bMain.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        bMain.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        brand.addView(bMain);

        TextView bOs = new TextView(this);
        bOs.setText("os");
        bOs.setTextColor(COL_MUTED);
        bOs.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        bOs.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        brand.addView(bOs);
        header.addView(brand);

        header.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        // Center Pill Bar — ONLY 3 clean tabs: Inicio | Cinema | Loja
        LinearLayout pillBar = new LinearLayout(this);
        pillBar.setOrientation(LinearLayout.HORIZONTAL);
        pillBar.setGravity(Gravity.CENTER_VERTICAL);
        pillBar.setPadding(dp(5), dp(4), dp(5), dp(4));
        pillBar.setBackground(makeRoundedDrawable(COL_PILL_BAR, 0x1EFFFFFF, 1, 999));

        String[] labels = {"Inicio", "Cinema", "Loja"};
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            final TextView tab = new TextView(this);
            tab.setText(labels[i]);
            tab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            tab.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            tab.setPadding(dp(22), dp(7), dp(22), dp(7));
            tab.setFocusable(true);
            tab.setClickable(true);
            tab.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { selectTab(idx); }
            });
            tab.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean hasFocus) {
                    styleNavTab(tab, idx == activeTab, hasFocus);
                }
            });
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) tlp.leftMargin = dp(4);
            pillBar.addView(tab, tlp);
            navTabs[i] = tab;
        }
        header.addView(pillBar);

        header.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        // Right Quick Controls: [Wi-Fi]  [↻ GitHub]  [⚙ Settings]  [⏻ Power]  01:55
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.HORIZONTAL);
        right.setGravity(Gravity.CENTER_VERTICAL);
        right.setClipChildren(false);
        right.setClipToPadding(false);

        wifiQuickBtn = makeHeaderIconChip("Wi-Fi", new View.OnClickListener() {
            @Override public void onClick(View v) {
                try { startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)); }
                catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            }
        });
        right.addView(wifiQuickBtn);

        TextView updateChip = makeHeaderIconChip("↻", new View.OnClickListener() {
            @Override public void onClick(View v) { checkAndPromptGithubUpdate(); }
        });
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        uLp.leftMargin = dp(8);
        right.addView(updateChip, uLp);

        TextView gearChip = makeHeaderIconChip("⚙", new View.OnClickListener() {
            @Override public void onClick(View v) { showSettingsView(); }
        });
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gLp.leftMargin = dp(8);
        right.addView(gearChip, gLp);

        TextView powerChip = makeHeaderIconChip("⏻", new View.OnClickListener() {
            @Override public void onClick(View v) { showPowerMenuDialog(); }
        });
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pLp.leftMargin = dp(8);
        right.addView(powerChip, pLp);

        clockView = new TextView(this);
        clockView.setTextColor(COL_WHITE);
        clockView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        clockView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        clockView.setPadding(dp(14), 0, 0, 0);
        right.addView(clockView);

        header.addView(right);
        root.addView(header);

        contentContainer = new FrameLayout(this);
        contentContainer.setClipChildren(false);
        contentContainer.setClipToPadding(false);
        root.addView(contentContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
    }

    private TextView makeHeaderIconChip(String label, View.OnClickListener click) {
        final TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(COL_WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(13), dp(6), dp(13), dp(6));
        tv.setFocusable(true);
        tv.setClickable(true);

        final GradientDrawable normal = makeRoundedDrawable(COL_PILL_BAR, 0x22FFFFFF, 1, 999);
        final GradientDrawable focused = makeRoundedDrawable(COL_WHITE, COL_WHITE, 1, 999);
        tv.setBackground(normal);
        tv.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                tv.setBackground(hasFocus ? focused : normal);
                tv.setTextColor(hasFocus ? 0xFF050608 : COL_WHITE);
                tv.animate().scaleX(hasFocus ? 1.07f : 1f).scaleY(hasFocus ? 1.07f : 1f).setDuration(100).start();
            }
        });
        tv.setOnClickListener(click);
        return tv;
    }

    private void styleNavTab(TextView tab, boolean selected, boolean focused) {
        if (focused) {
            tab.setBackground(makeRoundedDrawable(COL_WHITE, 0, 0, 999));
            tab.setTextColor(0xFF050608);
        } else if (selected) {
            tab.setBackground(makeRoundedDrawable(0xFF2B303B, 0, 0, 999));
            tab.setTextColor(COL_WHITE);
        } else {
            tab.setBackground(null);
            tab.setTextColor(COL_MUTED);
        }
    }

    private void refreshNavTabs() {
        for (int i = 0; i < navTabs.length; i++) {
            if (navTabs[i] != null) styleNavTab(navTabs[i], i == activeTab, navTabs[i].hasFocus());
        }
    }

    private boolean isNetworkConnected() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        NetworkInfo ni = cm.getActiveNetworkInfo();
        return ni != null && ni.isConnected();
    }

    private void updateClockAndNet() {
        clockView.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()));
        String net = "Sem Wi-Fi";
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm != null) {
            NetworkInfo ni = cm.getActiveNetworkInfo();
            if (ni != null && ni.isConnected()) {
                net = ni.getType() == ConnectivityManager.TYPE_ETHERNET ? "Cabo" : "Wi-Fi";
            }
        }
        if (wifiQuickBtn != null && !wifiQuickBtn.hasFocus()) {
            wifiQuickBtn.setText(net);
        }
    }

    private void selectTab(int tab) {
        activeTab = tab;
        refreshNavTabs();
        if (tab == TAB_HOME) renderHomeTab();
        else if (tab == TAB_CINEMA) renderCinemaTab();
        else if (tab == TAB_STORE) renderStoreTab();
    }

    private void showPowerMenuDialog() {
        String[] options = {
                "Desligar Tela / Standby (Recomendado — acorda rapido e nao reinicia)",
                "Reiniciar TV Box",
                "Desligamento Completo"
        };
        new AlertDialog.Builder(this)
                .setTitle("Energia — DarkWolFos")
                .setItems(options, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) RootController.powerAction(MainActivity.this, "sleep");
                        else if (which == 1) RootController.powerAction(MainActivity.this, "reboot");
                        else if (which == 2) RootController.powerAction(MainActivity.this, "shutdown");
                    }
                })
                .show();
    }

    // =========================================================================
    // TAB 0: HOME — Hero + Free Editable Favorites (REAL Logos!) + Clean 5-Col All Apps
    // =========================================================================
    private void renderHomeTab() {
        contentContainer.removeAllViews();

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipChildren(false);
        scroll.setClipToPadding(false);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        col.setPadding(0, dp(4), 0, dp(40));

        // 1. Hero Top Shelf wrapped in sidePad
        FrameLayout heroHolder = new FrameLayout(this);
        heroHolder.setPadding(sidePad, 0, sidePad, 0);
        heroHolder.setClipChildren(false);
        heroHolder.setClipToPadding(false);
        heroHolder.addView(buildHeroTopShelf());
        col.addView(heroHolder);

        // 2. Editable Favorites Row ("Favoritos — segure OK para remover ou mover")
        LinearLayout favHeader = new LinearLayout(this);
        favHeader.setOrientation(LinearLayout.HORIZONTAL);
        favHeader.setGravity(Gravity.CENTER_VERTICAL);
        favHeader.setPadding(sidePad, dp(18), sidePad, dp(8));

        TextView favTitle = new TextView(this);
        favTitle.setText("Favoritos");
        favTitle.setTextColor(COL_WHITE);
        favTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        favTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        favHeader.addView(favTitle);

        TextView favHint = new TextView(this);
        favHint.setText("   •   segure OK em qualquer app para editar ou remover");
        favHint.setTextColor(COL_MUTED);
        favHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        favHeader.addView(favHint);
        col.addView(favHeader);

        HorizontalScrollView favScroll = new HorizontalScrollView(this);
        favScroll.setHorizontalScrollBarEnabled(false);
        favScroll.setClipToPadding(false);
        favScroll.setClipChildren(false);
        favScroll.setPadding(sidePad, dp(6), sidePad, dp(10));

        LinearLayout favRow = new LinearLayout(this);
        favRow.setOrientation(LinearLayout.HORIZONTAL);
        favRow.setClipChildren(false);
        favRow.setClipToPadding(false);

        List<String> favPkgs = AppCatalog.getFavorites(this);
        View firstFocus = null;
        for (int i = 0; i < favPkgs.size(); i++) {
            String pkg = favPkgs.get(i);
            View card = buildStandardRealAppCard(pkg, true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(col5Width, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = gridGap;
            favRow.addView(card, lp);
            if (firstFocus == null) firstFocus = card.findViewWithTag("focus_target");
        }

        // "+ Adicionar Favorito" standardized card at end of Favorites row
        View addFavCard = buildAddFavoriteTile();
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(col5Width, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (!favPkgs.isEmpty()) addLp.leftMargin = gridGap;
        favRow.addView(addFavCard, addLp);
        if (firstFocus == null) firstFocus = addFavCard.findViewWithTag("focus_target");

        favScroll.addView(favRow);
        col.addView(favScroll);

        // 3. Clean All Apps Section (strictly 5 columns, exact pixel fit, zero clutter!)
        LinearLayout allHeader = new LinearLayout(this);
        allHeader.setOrientation(LinearLayout.VERTICAL);
        allHeader.setPadding(sidePad, dp(12), sidePad, dp(20));
        allHeader.setClipChildren(false);
        allHeader.setClipToPadding(false);

        TextView appsTitle = new TextView(this);
        appsTitle.setText("Todos os Aplicativos");
        appsTitle.setTextColor(COL_MUTED);
        appsTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        appsTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        appsTitle.setPadding(0, 0, 0, dp(10));
        allHeader.addView(appsTitle);

        List<ResolveInfo> cleanApps = AppCatalog.getCleanLaunchableApps(this, false);
        LinearLayout currentRow = null;
        for (int i = 0; i < cleanApps.size(); i++) {
            int colIdx = i % 5;
            if (colIdx == 0) {
                currentRow = new LinearLayout(this);
                currentRow.setOrientation(LinearLayout.HORIZONTAL);
                currentRow.setClipChildren(false);
                currentRow.setClipToPadding(false);
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rLp.bottomMargin = dp(18);
                allHeader.addView(currentRow, rLp);
            }
            String pkg = cleanApps.get(i).activityInfo.packageName;
            View tile = buildStandardRealAppCard(pkg, false);
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(col5Width, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (colIdx > 0) tLp.leftMargin = gridGap;
            currentRow.addView(tile, tLp);
        }

        col.addView(allHeader);
        scroll.addView(col);
        contentContainer.addView(scroll);

        if (!allReleases.isEmpty()) {
            bindHeroMovie(allReleases.get(heroIndex % allReleases.size()));
        }
        if (firstFocus != null) firstFocus.requestFocus();
    }

    /**
     * Standardized 16:9 app card using REAL official Android TV Banner (if app provides one)
     * or real official app icon over dominant-color backdrop. Zero fake/invented logos!
     */
    private View buildStandardRealAppCard(final String pkg, final boolean isFavoriteSlot) {
        final String appName = AppCatalog.getAppLabel(this, pkg);
        Drawable tvBanner = AppCatalog.loadOfficialTvBanner(this, pkg);
        Drawable appIcon = tvBanner == null ? AppCatalog.loadAppIcon(this, pkg) : null;

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setGravity(Gravity.CENTER_HORIZONTAL);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);

        FrameLayout card = new FrameLayout(this);
        card.setTag("focus_target");
        card.setFocusable(true);
        card.setClickable(true);
        card.setLayoutParams(new LinearLayout.LayoutParams(col5Width, col5Height));
        clipRounded(card, 15);

        if (tvBanner != null) {
            // 100% REAL OFFICIAL FULL-BLEED TV BANNER FROM THE APK!
            ImageView bannerIv = new ImageView(this);
            bannerIv.setImageDrawable(tvBanner);
            bannerIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(bannerIv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            int dom = extractAppCardColor(appIcon);
            GradientDrawable grad = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    new int[]{dom, darkenColor(dom, 0.45f)}
            );
            grad.setCornerRadius(dp(15));
            card.setBackground(grad);

            ImageView iconIv = new ImageView(this);
            if (appIcon != null) iconIv.setImageDrawable(appIcon);
            int iconSz = Math.min(dp(56), (int) (col5Height * 0.58f));
            card.addView(iconIv, new FrameLayout.LayoutParams(iconSz, iconSz, Gravity.CENTER));
        }

        final View ring = new View(this);
        ring.setBackground(makeRoundedDrawable(0x00000000, COL_WHITE, 3, 15));
        ring.setAlpha(0f);
        card.addView(ring, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        wrap.addView(card);

        final TextView label = new TextView(this);
        label.setText(appName);
        label.setTextColor(COL_MUTED);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setGravity(Gravity.CENTER);
        label.setPadding(dp(4), dp(6), dp(4), 0);
        wrap.addView(label);

        card.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                v.animate().scaleX(hasFocus ? 1.055f : 1f).scaleY(hasFocus ? 1.055f : 1f).setDuration(115).start();
                ring.animate().alpha(hasFocus ? 1f : 0f).setDuration(115).start();
                label.setTextColor(hasFocus ? COL_WHITE : COL_MUTED);
                if (Build.VERSION.SDK_INT >= 21) v.setElevation(hasFocus ? dp(12) : 0f);
            }
        });

        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { AppCatalog.launchPackage(MainActivity.this, pkg); }
        });

        card.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                showCustomizeAppDialog(appName, pkg, isFavoriteSlot);
                return true;
            }
        });

        card.setOnKeyListener(new View.OnKeyListener() {
            @Override
            public boolean onKey(View v, int keyCode, KeyEvent event) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_MENU) {
                    showCustomizeAppDialog(appName, pkg, isFavoriteSlot);
                    return true;
                }
                return false;
            }
        });

        return wrap;
    }

    private View buildAddFavoriteTile() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setGravity(Gravity.CENTER_HORIZONTAL);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);

        FrameLayout card = new FrameLayout(this);
        card.setTag("focus_target");
        card.setFocusable(true);
        card.setClickable(true);
        card.setLayoutParams(new LinearLayout.LayoutParams(col5Width, col5Height));
        card.setBackground(makeRoundedDrawable(COL_SURFACE, 0x26FFFFFF, 1, 15));

        TextView plus = new TextView(this);
        plus.setText("+");
        plus.setTextColor(COL_WHITE);
        plus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        plus.setGravity(Gravity.CENTER);
        card.addView(plus, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final View ring = new View(this);
        ring.setBackground(makeRoundedDrawable(0x00000000, COL_WHITE, 3, 15));
        ring.setAlpha(0f);
        card.addView(ring, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        wrap.addView(card);

        final TextView lbl = new TextView(this);
        lbl.setText("Adicionar Favorito");
        lbl.setTextColor(COL_MUTED);
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        lbl.setGravity(Gravity.CENTER);
        lbl.setPadding(0, dp(6), 0, 0);
        wrap.addView(lbl);

        card.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                v.animate().scaleX(hasFocus ? 1.055f : 1f).scaleY(hasFocus ? 1.055f : 1f).setDuration(115).start();
                ring.animate().alpha(hasFocus ? 1f : 0f).setDuration(115).start();
                lbl.setTextColor(hasFocus ? COL_WHITE : COL_MUTED);
            }
        });
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showAddFavoritePickerDialog(); }
        });
        return wrap;
    }

    private void showAddFavoritePickerDialog() {
        final PackageManager pm = getPackageManager();
        final List<ResolveInfo> all = AppCatalog.getCleanLaunchableApps(this, true);
        String[] names = new String[all.size()];
        for (int i = 0; i < all.size(); i++) {
            names[i] = all.get(i).loadLabel(pm).toString();
        }
        new AlertDialog.Builder(this)
                .setTitle("Escolha um aplicativo para adicionar aos Favoritos")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        String pkg = all.get(which).activityInfo.packageName;
                        AppCatalog.addFavorite(MainActivity.this, pkg);
                        renderHomeTab();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showCustomizeAppDialog(String label, final String pkg, final boolean isFavoriteSlot) {
        final List<String> opts = new ArrayList<String>();
        opts.add("Abrir " + label);
        if (isFavoriteSlot) {
            opts.add("Mover para a Esquerda");
            opts.add("Mover para a Direita");
            opts.add("Remover dos Favoritos");
        } else {
            opts.add("Fixar nos Favoritos (Topo)");
            opts.add("Ocultar da Tela Inicial");
        }
        opts.add("Desinstalar Aplicativo");

        new AlertDialog.Builder(this)
                .setTitle(label)
                .setItems(opts.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        String choice = opts.get(which);
                        if (choice.startsWith("Abrir")) {
                            AppCatalog.launchPackage(MainActivity.this, pkg);
                        } else if (choice.contains("Esquerda")) {
                            AppCatalog.moveFavorite(MainActivity.this, pkg, -1);
                            renderHomeTab();
                        } else if (choice.contains("Direita")) {
                            AppCatalog.moveFavorite(MainActivity.this, pkg, 1);
                            renderHomeTab();
                        } else if (choice.contains("Remover dos Favoritos")) {
                            AppCatalog.removeFavorite(MainActivity.this, pkg);
                            renderHomeTab();
                        } else if (choice.contains("Fixar nos Favoritos")) {
                            AppCatalog.addFavorite(MainActivity.this, pkg);
                            renderHomeTab();
                            Toast.makeText(MainActivity.this, "Adicionado aos Favoritos!", Toast.LENGTH_SHORT).show();
                        } else if (choice.contains("Ocultar")) {
                            AppCatalog.hidePackage(MainActivity.this, pkg);
                            AppCatalog.removeFavorite(MainActivity.this, pkg);
                            renderHomeTab();
                        } else if (choice.contains("Desinstalar")) {
                            startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg)));
                        }
                    }
                })
                .show();
    }

    private View buildHeroTopShelf() {
        FrameLayout hero = new FrameLayout(this);
        hero.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(224)));
        hero.setBackground(makeRoundedDrawable(0xFF101216, 0x1AFFFFFF, 1, 20));
        clipRounded(hero, 20);

        heroBackdropIv = new ImageView(this);
        heroBackdropIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        heroBackdropIv.setAlpha(0.25f);
        hero.addView(heroBackdropIv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        View scrim = new View(this);
        scrim.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xF5050608, 0xCC090B10, 0x33050608}
        ));
        hero.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(30), dp(18), dp(30), dp(18));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);

        heroMetaTv = new TextView(this);
        heroMetaTv.setText("EM DESTAQUE  •  DARKWOLF CINEMA");
        heroMetaTv.setTextColor(0xFFB4BCC9);
        heroMetaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        heroMetaTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        info.addView(heroMetaTv);

        heroTitleTv = new TextView(this);
        heroTitleTv.setText("DarkWolFos Cinema");
        heroTitleTv.setTextColor(COL_WHITE);
        heroTitleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        heroTitleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        heroTitleTv.setSingleLine(true);
        heroTitleTv.setEllipsize(TextUtils.TruncateAt.END);
        heroTitleTv.setPadding(0, dp(3), 0, dp(4));
        info.addView(heroTitleTv);

        heroSummaryTv = new TextView(this);
        heroSummaryTv.setText("Explore os lancamentos mais atuais, salve sua lista e abra direto nos seus aplicativos favoritos.");
        heroSummaryTv.setTextColor(0xFFA7B0BE);
        heroSummaryTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        heroSummaryTv.setMaxLines(2);
        heroSummaryTv.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(heroSummaryTv);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(0, dp(14), 0, 0);

        btnRow.addView(makeAppleButton("Assistir na UniTV", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!allReleases.isEmpty()) openTitleInUnitv(allReleases.get(heroIndex % allReleases.size()).title);
                else selectTab(TAB_STORE);
            }
        }));

        TextView exBtn = makeAppleButton("Ver Catalogo", false, new View.OnClickListener() {
            @Override public void onClick(View v) { selectTab(TAB_CINEMA); }
        });
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        b2.leftMargin = dp(10);
        btnRow.addView(exBtn, b2);

        TextView nxBtn = makeAppleButton("Proximo", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!allReleases.isEmpty()) {
                    heroIndex = (heroIndex + 1) % Math.min(allReleases.size(), 15);
                    bindHeroMovie(allReleases.get(heroIndex));
                } else {
                    refreshCinemaCatalog(true);
                }
            }
        });
        LinearLayout.LayoutParams b3 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        b3.leftMargin = dp(10);
        btnRow.addView(nxBtn, b3);

        info.addView(btnRow);
        row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout posterWrap = new FrameLayout(this);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(dp(124), dp(184));
        pLp.leftMargin = dp(24);
        posterWrap.setLayoutParams(pLp);
        posterWrap.setBackground(makeRoundedDrawable(0xFF1A1D24, 0x22FFFFFF, 1, 12));
        clipRounded(posterWrap, 12);

        heroPosterIv = new ImageView(this);
        heroPosterIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        posterWrap.addView(heroPosterIv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        row.addView(posterWrap);

        hero.addView(row, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return hero;
    }

    private void bindHeroMovie(CinemaRepository.MediaItem item) {
        if (heroTitleTv == null || item == null) return;
        String meta = "LANCAMENTO " + (item.year.isEmpty() ? "" : item.year + "  •  ")
                + item.genre.toUpperCase(Locale.US);
        if (!item.creator.isEmpty()) meta += "  •  " + item.creator;
        heroMetaTv.setText(meta);
        heroTitleTv.setText(item.title);
        heroSummaryTv.setText(item.summary.isEmpty() ? "Disponivel na vitrine DarkWolFos Cinema." : item.summary);
        CinemaRepository.loadPoster(item.posterUrl, new CinemaRepository.ImageCallback() {
            @Override
            public void onBitmap(Bitmap bmp) {
                if (heroPosterIv != null) heroPosterIv.setImageBitmap(bmp);
                if (heroBackdropIv != null) heroBackdropIv.setImageBitmap(bmp);
            }
        });
    }

    // =========================================================================
    // TAB 1: CINEMA — Offline-First, Persistent Filter Bar (zero focus jump!), Exact 5 Columns
    // =========================================================================
    private void renderCinemaTab() {
        contentContainer.removeAllViews();

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(sidePad, dp(6), sidePad, dp(36));
        col.setClipChildren(false);
        col.setClipToPadding(false);

        HorizontalScrollView fhsv = new HorizontalScrollView(this);
        fhsv.setHorizontalScrollBarEnabled(false);
        fhsv.setClipToPadding(false);
        fhsv.setPadding(0, dp(4), 0, dp(14));

        final LinearLayout filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView searchBtn = makeAppleButton("Pesquisar", true, new View.OnClickListener() {
            @Override public void onClick(View v) { showCinemaSearchDialog(); }
        });
        filterRow.addView(searchBtn);

        final String[] filters = {"Mais Atuais", "Acao", "Ficcao", "Terror & Suspense", "Comedia", "Drama", "Minha Lista"};
        for (final String f : filters) {
            final TextView pill = makeAppleButton(f, false, null);
            pill.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    applyCinemaFilterInPlace(f);
                    // Keep focus right on the clicked filter pill so UI never jumps back!
                    v.requestFocus();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = dp(10);
            filterRow.addView(pill, lp);
        }

        TextView reloadBtn = makeAppleButton("↻ Atualizar", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Toast.makeText(MainActivity.this, "Atualizando catalogo...", Toast.LENGTH_SHORT).show();
                refreshCinemaCatalog(true);
            }
        });
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rLp.leftMargin = dp(10);
        filterRow.addView(reloadBtn, rLp);

        fhsv.addView(filterRow);
        col.addView(fhsv);

        cinemaGridHolder = new LinearLayout(this);
        cinemaGridHolder.setOrientation(LinearLayout.VERTICAL);
        cinemaGridHolder.setClipChildren(false);
        cinemaGridHolder.setClipToPadding(false);
        col.addView(cinemaGridHolder);

        scroll.addView(col);
        contentContainer.addView(scroll);

        if (allReleases.isEmpty()) {
            refreshCinemaCatalog(true);
        } else if (displayedCinema.isEmpty() && "Mais Atuais".equals(activeCinemaFilter)) {
            displayedCinema = new ArrayList<CinemaRepository.MediaItem>(allReleases);
        }
        populateCinemaGrid();
        searchBtn.requestFocus();
    }

    private void applyCinemaFilterInPlace(String filter) {
        activeCinemaFilter = filter;
        if ("Minha Lista".equals(filter)) {
            displayedCinema = CinemaRepository.getWatchlist(this);
        } else if ("Mais Atuais".equals(filter)) {
            displayedCinema = new ArrayList<CinemaRepository.MediaItem>(allReleases);
        } else {
            List<CinemaRepository.MediaItem> filtered = new ArrayList<CinemaRepository.MediaItem>();
            for (CinemaRepository.MediaItem m : allReleases) {
                String g = m.genre.toLowerCase(Locale.US);
                boolean match = false;
                if ("Acao".equals(filter)) match = g.contains("ação") || g.contains("acao") || g.contains("aventura") || g.contains("action");
                else if ("Ficcao".equals(filter)) match = g.contains("ficção") || g.contains("ficcao") || g.contains("sci-fi") || g.contains("fantasia");
                else if ("Terror & Suspense".equals(filter)) match = g.contains("terror") || g.contains("suspense") || g.contains("thriller") || g.contains("horror");
                else if ("Comedia".equals(filter)) match = g.contains("comédia") || g.contains("comedia") || g.contains("comedy") || g.contains("anima");
                else if ("Drama".equals(filter)) match = g.contains("drama") || g.contains("romance") || g.contains("document");
                if (match) filtered.add(m);
            }
            displayedCinema = filtered;
        }
        populateCinemaGrid();
    }

    private void populateCinemaGrid() {
        if (cinemaGridHolder == null) return;
        cinemaGridHolder.removeAllViews();

        if (displayedCinema.isEmpty()) {
            TextView empty = new TextView(this);
            if ("Minha Lista".equals(activeCinemaFilter)) {
                empty.setText("Sua lista esta vazia. Clique em um filme e escolha 'Salvar na Minha Lista'.");
            } else if (allReleases.isEmpty()) {
                empty.setText(cinemaStatusMsg);
            } else {
                empty.setText("Nenhum filme encontrado neste filtro. Escolha outro filtro ou clique em Pesquisar.");
            }
            empty.setTextColor(COL_MUTED);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            empty.setPadding(dp(4), dp(22), 0, 0);
            cinemaGridHolder.addView(empty);
            return;
        }

        TextView countTv = new TextView(this);
        countTv.setText(activeCinemaFilter + "   •   " + displayedCinema.size() + " titulos (do mais atual para o mais antigo)");
        countTv.setTextColor(COL_MUTED);
        countTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        countTv.setPadding(dp(2), 0, 0, dp(12));
        cinemaGridHolder.addView(countTv);

        // Strictly 5 columns using exact col5Width so 0 pixels are clipped on right or left!
        int posterH = (col5Width * 3) / 2;
        LinearLayout row = null;
        for (int i = 0; i < displayedCinema.size(); i++) {
            int colIdx = i % 5;
            if (colIdx == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setClipChildren(false);
                row.setClipToPadding(false);
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rLp.bottomMargin = dp(20);
                cinemaGridHolder.addView(row, rLp);
            }
            View poster = buildPosterTile(displayedCinema.get(i), col5Width, posterH);
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(col5Width, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (colIdx > 0) pLp.leftMargin = gridGap;
            row.addView(poster, pLp);
        }
    }

    private View buildPosterTile(final CinemaRepository.MediaItem item, int wPx, int hPx) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);

        FrameLayout frame = new FrameLayout(this);
        frame.setFocusable(true);
        frame.setClickable(true);
        frame.setLayoutParams(new LinearLayout.LayoutParams(wPx, hPx));
        frame.setBackground(makeRoundedDrawable(COL_SURFACE, 0x18FFFFFF, 1, 14));
        clipRounded(frame, 14);

        final ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        frame.addView(iv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        CinemaRepository.loadPoster(item.posterUrl, new CinemaRepository.ImageCallback() {
            @Override public void onBitmap(Bitmap bmp) { iv.setImageBitmap(bmp); }
        });

        final View ring = new View(this);
        ring.setBackground(makeRoundedDrawable(0x00000000, COL_WHITE, 3, 14));
        ring.setAlpha(0f);
        frame.addView(ring, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        wrap.addView(frame);

        TextView t = new TextView(this);
        t.setText(item.title);
        t.setTextColor(COL_WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(dp(2), dp(7), dp(2), 0);
        wrap.addView(t);

        TextView sub = new TextView(this);
        sub.setText((item.year.isEmpty() ? "" : item.year + " • ") + item.genre);
        sub.setTextColor(COL_MUTED);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        sub.setPadding(dp(2), dp(1), dp(2), 0);
        wrap.addView(sub);

        frame.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                v.animate().scaleX(hasFocus ? 1.05f : 1f).scaleY(hasFocus ? 1.05f : 1f).setDuration(115).start();
                ring.animate().alpha(hasFocus ? 1f : 0f).setDuration(115).start();
                if (Build.VERSION.SDK_INT >= 21) v.setElevation(hasFocus ? dp(12) : 0f);
            }
        });
        frame.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showMovieDetailDialog(item); }
        });
        return wrap;
    }

    // =========================================================================
    // TAB 2: VISUAL APP STORE — 3-Column Logo Cards + 2-Click Silent Root Install!
    // =========================================================================
    private void renderStoreTab() {
        contentContainer.removeAllViews();

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(sidePad, dp(6), sidePad, dp(36));
        col.setClipChildren(false);
        col.setClipToPadding(false);

        TextView headerSub = new TextView(this);
        headerSub.setText("Selecione qualquer aplicativo abaixo — com 1 confirmacao ele ja baixa e instala automaticamente.");
        headerSub.setTextColor(COL_MUTED);
        headerSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        headerSub.setPadding(0, 0, 0, dp(14));
        col.addView(headerSub);

        // Live progress banner
        final LinearLayout progBox = new LinearLayout(this);
        progBox.setOrientation(LinearLayout.VERTICAL);
        progBox.setPadding(dp(18), dp(14), dp(18), dp(14));
        progBox.setBackground(makeRoundedDrawable(COL_SURFACE_HI, COL_ACCENT, 2, 14));
        progBox.setVisibility(View.GONE);

        final TextView progText = new TextView(this);
        progText.setTextColor(COL_WHITE);
        progText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        progBox.addView(progText);

        final ProgressBar progBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progBar.setMax(100);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8));
        pbLp.topMargin = dp(8);
        progBox.addView(progBar, pbLp);

        LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        boxLp.bottomMargin = dp(16);
        col.addView(progBox, boxLp);

        // 3-Column Visual App Store Grid (exact width fit!)
        int storeCols = 3;
        int cardW = (usableW - gridGap * (storeCols - 1)) / storeCols;
        List<AppCatalog.StoreItem> items = AppCatalog.getStoreCatalog();

        LinearLayout row = null;
        View firstCard = null;
        for (int i = 0; i < items.size(); i++) {
            int colIdx = i % storeCols;
            if (colIdx == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setClipChildren(false);
                row.setClipToPadding(false);
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rLp.bottomMargin = gridGap;
                col.addView(row, rLp);
            }
            View card = buildVisualStoreCard(items.get(i), cardW, progBox, progBar, progText);
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(cardW, dp(104));
            if (colIdx > 0) cLp.leftMargin = gridGap;
            row.addView(card, cLp);
            if (firstCard == null) firstCard = card;
        }

        scroll.addView(col);
        contentContainer.addView(scroll);
        if (firstCard != null) firstCard.requestFocus();
    }

    private View buildVisualStoreCard(final AppCatalog.StoreItem item, int cardW,
                                      final LinearLayout progBox, final ProgressBar progBar, final TextView progText) {
        final String installedPkg = item.installedPackages != null
                ? AppCatalog.findInstalledPackage(this, item.installedPackages, null) : null;

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setFocusable(true);
        card.setClickable(true);

        final GradientDrawable normal = makeRoundedDrawable(COL_SURFACE, 0x18FFFFFF, 1, 16);
        final GradientDrawable focused = makeRoundedDrawable(COL_SURFACE_HI, COL_WHITE, 3, 16);
        card.setBackground(normal);

        // App Logo (uses real installed icon if installed, otherwise crisp high-res Store logo!)
        ImageView logo = new ImageView(this);
        Drawable realIcon = installedPkg != null ? AppCatalog.loadAppIcon(this, installedPkg) : null;
        if (realIcon != null) logo.setImageDrawable(realIcon);
        else logo.setImageResource(item.iconRes);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(dp(64), dp(64));
        lLp.rightMargin = dp(14);
        card.addView(logo, lLp);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(this);
        title.setText(item.name);
        title.setTextColor(COL_WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(title);

        TextView badge = new TextView(this);
        badge.setText(installedPkg != null ? "✓ Instalado (Toque para abrir)" : item.tag);
        badge.setTextColor(installedPkg != null ? COL_SUCCESS : COL_ACCENT);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        badge.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        badge.setSingleLine(true);
        info.addView(badge);

        TextView desc = new TextView(this);
        desc.setText(item.description);
        desc.setTextColor(COL_MUTED);
        desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        desc.setMaxLines(2);
        desc.setEllipsize(TextUtils.TruncateAt.END);
        desc.setPadding(0, dp(2), 0, 0);
        info.addView(desc);

        card.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        card.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                v.setBackground(hasFocus ? focused : normal);
                v.animate().scaleX(hasFocus ? 1.035f : 1f).scaleY(hasFocus ? 1.035f : 1f).setDuration(110).start();
                if (Build.VERSION.SDK_INT >= 21) v.setElevation(hasFocus ? dp(10) : 0f);
            }
        });

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (installedPkg != null) {
                    AppCatalog.launchPackage(MainActivity.this, installedPkg);
                    return;
                }
                if ("CUSTOM_URL".equals(item.downloadUrl)) {
                    showDirectUrlDownloadDialog("UniTV_Custom.apk", "Digite o link direto do APK (ex: UniTV):");
                    return;
                }
                // Simple 2-click confirmation: "Quer instalar <App>?" -> Sim -> Direct silent install!
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Instalar " + item.name + "?")
                        .setMessage(item.description)
                        .setPositiveButton("Sim, Instalar", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                triggerStoreInstall(item, progBox, progBar, progText);
                            }
                        })
                        .setNegativeButton("Cancelar", null)
                        .show();
            }
        });

        return card;
    }

    private void triggerStoreInstall(final AppCatalog.StoreItem item, final LinearLayout progBox,
                                     final ProgressBar progBar, final TextView progText) {
        if (item.downloadUrl == null && item.playStorePkg != null) {
            AppCatalog.openInPlayStore(this, item.playStorePkg);
            return;
        }
        progBox.setVisibility(View.VISIBLE);
        progBar.setProgress(0);
        progText.setText("Baixando " + item.name + "...");
        DownloadAndInstall.downloadApk(this, item.downloadUrl, item.dynamicResolver, item.fileName,
                new DownloadAndInstall.ProgressCallback() {
                    @Override
                    public void onProgress(int percent, String status) {
                        progBar.setProgress(percent);
                        progText.setText("Baixando " + item.name + " — " + status);
                    }

                    @Override
                    public void onComplete(File apkFile) {
                        progBar.setProgress(100);
                        progText.setText("Instalando " + item.name + " automaticamente...");
                        DownloadAndInstall.installApkSilentOrUi(MainActivity.this, apkFile,
                                new DownloadAndInstall.InstallResultCallback() {
                                    @Override
                                    public void onInstalled(boolean success, String message) {
                                        progText.setText(item.name + ": " + message);
                                        Toast.makeText(MainActivity.this, item.name + " instalado!", Toast.LENGTH_LONG).show();
                                        if (activeTab == TAB_STORE) renderStoreTab();
                                    }
                                });
                    }

                    @Override
                    public void onError(String error) {
                        if (item.playStorePkg != null) {
                            progBox.setVisibility(View.GONE);
                            AppCatalog.openInPlayStore(MainActivity.this, item.playStorePkg);
                        } else {
                            progText.setText(error);
                            Toast.makeText(MainActivity.this, error, Toast.LENGTH_LONG).show();
                        }
                    }
                });
    }

    // =========================================================================
    // GEAR VIEW (⚙): CLEAN APPLE TV SETTINGS & GITHUB OTA UPDATER
    // =========================================================================
    private void showSettingsView() {
        activeTab = VIEW_SETTINGS;
        refreshNavTabs();
        contentContainer.removeAllViews();

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(sidePad, dp(8), sidePad, dp(36));

        // 3 Clean Summary Cards at Top (Version, Network/IP, Root Status)
        LinearLayout topCards = new LinearLayout(this);
        topCards.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tcLp.bottomMargin = dp(20);
        topCards.setLayoutParams(tcLp);

        int thirdW = (usableW - gridGap * 2) / 3;
        topCards.addView(buildSummaryStatCard("Sistema", "DarkWolFos v" + getAppVersionName(),
                "GitHub OTA: " + DownloadAndInstall.GITHUB_REPO), new LinearLayout.LayoutParams(thirdW, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams midLp = new LinearLayout.LayoutParams(thirdW, ViewGroup.LayoutParams.WRAP_CONTENT);
        midLp.leftMargin = gridGap;
        topCards.addView(buildSummaryStatCard("Rede Conectada", getLocalIpString(),
                "Toque em Wi-Fi no topo para trocar"), midLp);

        LinearLayout.LayoutParams endLp = new LinearLayout.LayoutParams(thirdW, ViewGroup.LayoutParams.WRAP_CONTENT);
        endLp.leftMargin = gridGap;
        topCards.addView(buildSummaryStatCard("Modo Superusuario",
                HardwareProbe.hasRoot() ? "Root Ativo" : "Root Desativado",
                "Android TV " + Build.VERSION.RELEASE), endLp);

        col.addView(topCards);

        // Clean Apple TV Settings Action Rows
        View firstRow = buildSettingsActionRow(
                "Procurar Atualizacao no GitHub",
                "Verifica e instala novas versoes direto de github.com/" + DownloadAndInstall.GITHUB_REPO,
                "Verificar", true, new View.OnClickListener() {
                    @Override public void onClick(View v) { checkAndPromptGithubUpdate(); }
                });
        col.addView(firstRow);

        col.addView(buildSettingsActionRow(
                "Aplicar Logo & Abertura DarkWolFos no Boot",
                "Baixa do GitHub e remove aquela tela inicial colorida da slimboxtv",
                "Aplicar", false, new View.OnClickListener() {
                    @Override public void onClick(View v) { runBootLogoReplaceFlow(); }
                }));

        col.addView(buildSettingsActionRow(
                "Limpar Tranqueiras da ROM (Deixar Sistema Leve)",
                "Remove aplicativos russos e inuteis pre-instalados (KinoTrend, FMPLAY, Yandex, TorrServe...)",
                "Limpar Agora", false, new View.OnClickListener() {
                    @Override public void onClick(View v) { runRomDebloatFlow(); }
                }));

        col.addView(buildSettingsActionRow(
                "Alternar Cor do LED Frontal (Azul / Vermelho)",
                "Corrige a luzinha invertida da frente da SuperTV Black X",
                "Alternar LED", false, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        String res = RootController.toggleFrontLedPolarity(MainActivity.this);
                        Toast.makeText(MainActivity.this, res, Toast.LENGTH_LONG).show();
                    }
                }));

        col.addView(buildSettingsActionRow(
                "Gerenciador de Arquivos & Pendrive USB",
                "Abrir e instalar qualquer arquivo .apk salvo no Pendrive ou MicroSD",
                "Abrir Arquivos", false, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        currentDir = null;
                        activeTab = VIEW_FILES;
                        renderFilesView();
                    }
                }));

        col.addView(buildSettingsActionRow(
                "Fixar DarkWolFos como Tela Inicial Padrao",
                "Garante que ligar a TV Box ou apertar Home sempre abra o DarkWolFos",
                "Fixar", false, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        Toast.makeText(MainActivity.this, RootController.forceDefaultLauncher(), Toast.LENGTH_LONG).show();
                    }
                }));

        col.addView(buildSettingsActionRow(
                "Restaurar Aplicativos Ocultos",
                "Mostra novamente aplicativos que voce ocultou da grade Todos os Aplicativos",
                "Restaurar", false, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        AppCatalog.clearHiddenPackages(MainActivity.this);
                        Toast.makeText(MainActivity.this, "Aplicativos ocultos restaurados!", Toast.LENGTH_SHORT).show();
                    }
                }));

        col.addView(buildSettingsActionRow(
                "Configuracoes Completas do Android TV",
                "Som, Imagem HDMI, Controles Bluetooth, Fuso Horario e slimBOXtv settings",
                "Abrir Android", false, new View.OnClickListener() {
                    @Override public void onClick(View v) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
                }));

        scroll.addView(col);
        contentContainer.addView(scroll);
        firstRow.requestFocus();
    }

    private View buildSummaryStatCard(String eyebrow, String value, String sub) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(16), dp(20), dp(16));
        box.setBackground(makeRoundedDrawable(COL_SURFACE, 0x16FFFFFF, 1, 16));

        TextView e = new TextView(this);
        e.setText(eyebrow);
        e.setTextColor(COL_MUTED);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        box.addView(e);

        TextView v = new TextView(this);
        v.setText(value);
        v.setTextColor(COL_WHITE);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        v.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        v.setPadding(0, dp(4), 0, dp(3));
        box.addView(v);

        TextView s = new TextView(this);
        s.setText(sub);
        s.setTextColor(COL_MUTED);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        s.setSingleLine(true);
        s.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(s);
        return box;
    }

    private View buildSettingsActionRow(String title, String subtitle, String actionLabel,
                                        boolean accent, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(22), dp(15), dp(22), dp(15));
        row.setFocusable(true);
        row.setClickable(true);

        final GradientDrawable normal = makeRoundedDrawable(COL_SURFACE, 0x14FFFFFF, 1, 14);
        final GradientDrawable focused = makeRoundedDrawable(COL_SURFACE_HI, COL_WHITE, 2, 14);
        row.setBackground(normal);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(COL_WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        info.addView(t);

        TextView s = new TextView(this);
        s.setText(subtitle);
        s.setTextColor(COL_MUTED);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        s.setPadding(0, dp(2), 0, 0);
        info.addView(s);

        row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView act = new TextView(this);
        act.setText(actionLabel);
        act.setTextColor(accent ? COL_ACCENT : COL_WHITE);
        act.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        act.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        act.setPadding(dp(16), 0, 0, 0);
        row.addView(act);

        row.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                v.setBackground(hasFocus ? focused : normal);
            }
        });
        row.setOnClickListener(click);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        row.setLayoutParams(lp);
        return row;
    }

    private void checkAndPromptGithubUpdate() {
        final String currentVer = getAppVersionName();
        Toast.makeText(this, "Consultando GitHub (" + DownloadAndInstall.GITHUB_REPO + ")...", Toast.LENGTH_SHORT).show();
        DownloadAndInstall.checkGithubUpdate(currentVer, new DownloadAndInstall.GithubCheckCallback() {
            @Override
            public void onReleaseFound(final String tagName, String notes, final String apkUrl, boolean isNewer) {
                String title = isNewer
                        ? "Nova Atualizacao Disponivel: " + tagName
                        : "Voce ja esta na versao mais recente (" + tagName + ")";
                String msg = (notes != null && !notes.isEmpty() ? notes + "\n\n" : "")
                        + "Versao atual: v" + currentVer + "\nDeseja baixar e instalar " + tagName + " direto do GitHub agora?";
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle(title)
                        .setMessage(msg)
                        .setPositiveButton(isNewer ? "Atualizar Agora" : "Reinstalar do GitHub", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                Toast.makeText(MainActivity.this, "Baixando " + tagName + " do GitHub...", Toast.LENGTH_LONG).show();
                                DownloadAndInstall.downloadApk(MainActivity.this, apkUrl, null, "DarkWolFos-github.apk",
                                        new DownloadAndInstall.ProgressCallback() {
                                            @Override public void onProgress(int p, String s) {}
                                            @Override public void onComplete(File f) {
                                                Toast.makeText(MainActivity.this, "Instalando e reiniciando DarkWolFos...", Toast.LENGTH_SHORT).show();
                                                DownloadAndInstall.installSelfUpdate(MainActivity.this, f);
                                            }
                                            @Override public void onError(String err) {
                                                Toast.makeText(MainActivity.this, err, Toast.LENGTH_LONG).show();
                                            }
                                        });
                            }
                        })
                        .setNegativeButton("Fechar", null)
                        .show();
            }

            @Override
            public void onError(String error) {
                Toast.makeText(MainActivity.this, error, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void runBootLogoReplaceFlow() {
        Toast.makeText(this, "Baixando Logo e Boot DarkWolFos do GitHub...", Toast.LENGTH_LONG).show();
        RootController.applyBootAndLogoFromGithub(this, new RootController.StatusCallback() {
            @Override public void onStatus(String message) {
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show();
            }

            @Override public void onDone(String summary) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Boot & Logo DarkWolFos")
                        .setMessage(summary)
                        .setPositiveButton("Reiniciar Agora", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                RootController.powerAction(MainActivity.this, "reboot");
                            }
                        })
                        .setNegativeButton("Depois", null)
                        .show();
            }
        });
    }

    private void runRomDebloatFlow() {
        Toast.makeText(this, "Limpando tranqueiras da ROM via Root...", Toast.LENGTH_SHORT).show();
        RootController.cleanRomBloatware(this, new RootController.StatusCallback() {
            @Override public void onStatus(String message) {}
            @Override public void onDone(String summary) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Limpeza do Sistema")
                        .setMessage(summary)
                        .setPositiveButton("OK", null)
                        .show();
            }
        });
    }

    // =========================================================================
    // FILE MANAGER VIEW (Accessible from ⚙ Settings)
    // =========================================================================
    private void renderFilesView() {
        contentContainer.removeAllViews();

        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(sidePad, dp(8), sidePad, dp(36));

        View first = null;
        if (currentDir == null) {
            for (final File rootDir : discoverStorageRoots()) {
                String label = rootDir.equals(Environment.getExternalStorageDirectory())
                        ? "Armazenamento Interno"
                        : "Pendrive USB / MicroSD (" + rootDir.getName() + ")";
                View row = buildSettingsActionRow(label, rootDir.getAbsolutePath(), "Abrir", false,
                        new View.OnClickListener() {
                            @Override public void onClick(View v) { currentDir = rootDir; renderFilesView(); }
                        });
                col.addView(row);
                if (first == null) first = row;
            }
        } else {
            View upRow = buildSettingsActionRow(".. (Voltar pasta)", currentDir.getAbsolutePath(), "Subir", false,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            File p = currentDir.getParentFile();
                            currentDir = (p != null && p.canRead() && !p.getAbsolutePath().equals("/")) ? p : null;
                            renderFilesView();
                        }
                    });
            col.addView(upRow);
            first = upRow;

            File[] children = currentDir.listFiles();
            if (children != null) {
                Arrays.sort(children, new Comparator<File>() {
                    @Override
                    public int compare(File a, File b) {
                        if (a.isDirectory() && !b.isDirectory()) return -1;
                        if (!a.isDirectory() && b.isDirectory()) return 1;
                        return a.getName().compareToIgnoreCase(b.getName());
                    }
                });
                for (final File f : children) {
                    if (f.getName().startsWith(".")) continue;
                    final boolean isApk = !f.isDirectory() && f.getName().toLowerCase(Locale.US).endsWith(".apk");
                    View r = buildSettingsActionRow(
                            f.getName(),
                            f.isDirectory() ? "Pasta" : formatFileSize(f.length()),
                            isApk ? "Instalar APK" : (f.isDirectory() ? "Abrir" : ""),
                            isApk,
                            new View.OnClickListener() {
                                @Override
                                public void onClick(View v) {
                                    if (f.isDirectory()) {
                                        currentDir = f;
                                        renderFilesView();
                                    } else if (isApk) {
                                        Toast.makeText(MainActivity.this, "Instalando " + f.getName() + "...", Toast.LENGTH_SHORT).show();
                                        DownloadAndInstall.installApkSilentOrUi(MainActivity.this, f,
                                                new DownloadAndInstall.InstallResultCallback() {
                                                    @Override public void onInstalled(boolean ok, String m) {
                                                        Toast.makeText(MainActivity.this, m, Toast.LENGTH_LONG).show();
                                                    }
                                                });
                                    }
                                }
                            });
                    col.addView(r);
                }
            }
        }

        scroll.addView(col);
        contentContainer.addView(scroll);
        if (first != null) first.requestFocus();
    }

    // =========================================================================
    // DIALOGS & UTILITIES
    // =========================================================================
    private void showCinemaSearchDialog() {
        final EditText input = new EditText(this);
        input.setHint("Digite o nome do filme ou serie...");
        input.setSingleLine(true);
        input.setPadding(dp(20), dp(14), dp(20), dp(14));

        new AlertDialog.Builder(this)
                .setTitle("Pesquisar Filmes & Series")
                .setView(input)
                .setPositiveButton("Buscar", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        final String q = input.getText().toString().trim();
                        if (q.isEmpty()) return;
                        Toast.makeText(MainActivity.this, "Buscando \"" + q + "\"...", Toast.LENGTH_SHORT).show();
                        CinemaRepository.searchOnline(q, new CinemaRepository.CatalogCallback() {
                            @Override
                            public void onLoaded(List<CinemaRepository.MediaItem> items) {
                                activeCinemaFilter = "Busca: " + q;
                                displayedCinema = items;
                                populateCinemaGrid();
                            }

                            @Override
                            public void onError(String message) {
                                Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                            }
                        });
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showMovieDetailDialog(final CinemaRepository.MediaItem item) {
        final boolean saved = CinemaRepository.isInWatchlist(this, item.id);
        StringBuilder msg = new StringBuilder();
        if (!item.year.isEmpty()) msg.append("Lancamento: ").append(item.releaseDate).append("\n");
        msg.append("Genero: ").append(item.genre);
        if (!item.creator.isEmpty()) msg.append("  •  ").append(item.creator);
        msg.append("\n\n").append(item.summary.isEmpty() ? "Sem sinopse." : item.summary);

        new AlertDialog.Builder(this)
                .setTitle(item.title)
                .setMessage(msg.toString())
                .setPositiveButton("Assistir na UniTV", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { openTitleInUnitv(item.title); }
                })
                .setNeutralButton(saved ? "Remover da Lista" : "Salvar na Lista", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        boolean now = CinemaRepository.toggleWatchlist(MainActivity.this, item);
                        Toast.makeText(MainActivity.this, now ? "Salvo na sua lista!" : "Removido da lista", Toast.LENGTH_SHORT).show();
                        if ("Minha Lista".equals(activeCinemaFilter)) applyCinemaFilterInPlace("Minha Lista");
                    }
                })
                .setNegativeButton("Fechar", null)
                .show();
    }

    private void openTitleInUnitv(String movieTitle) {
        ClipboardManager cb = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cb != null) cb.setPrimaryClip(ClipData.newPlainText("Filme", movieTitle));
        String pkg = AppCatalog.findInstalledPackage(this,
                new String[]{"com.unitv.tv", "com.unitv.app", "com.uvtv.app", "com.unitvnet.tv", "com.brasiltv.tv"},
                "unitv");
        if (pkg != null) {
            Toast.makeText(this, "Titulo \"" + movieTitle + "\" copiado! Abrindo UniTV...", Toast.LENGTH_LONG).show();
            AppCatalog.launchPackage(this, pkg);
        } else {
            Toast.makeText(this, "UniTV ainda nao instalada. Instale pela Loja (Link ou Pendrive)!", Toast.LENGTH_LONG).show();
            selectTab(TAB_STORE);
        }
    }

    private void showDirectUrlDownloadDialog(final String defaultFileName, String prompt) {
        final EditText input = new EditText(this);
        input.setHint("https://...");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setPadding(dp(20), dp(14), dp(20), dp(14));

        new AlertDialog.Builder(this)
                .setTitle("Instalar APK por Link")
                .setMessage(prompt)
                .setView(input)
                .setPositiveButton("Baixar e Instalar", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        String url = input.getText().toString().trim();
                        if (url.isEmpty()) return;
                        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://" + url;
                        Toast.makeText(MainActivity.this, "Baixando APK...", Toast.LENGTH_LONG).show();
                        DownloadAndInstall.downloadApk(MainActivity.this, url, null, defaultFileName,
                                new DownloadAndInstall.ProgressCallback() {
                                    @Override public void onProgress(int p, String s) {}
                                    @Override public void onComplete(File f) {
                                        DownloadAndInstall.installApkSilentOrUi(MainActivity.this, f,
                                                new DownloadAndInstall.InstallResultCallback() {
                                                    @Override public void onInstalled(boolean ok, String m) {
                                                        Toast.makeText(MainActivity.this, m, Toast.LENGTH_LONG).show();
                                                    }
                                                });
                                    }
                                    @Override public void onError(String e) {
                                        Toast.makeText(MainActivity.this, e, Toast.LENGTH_LONG).show();
                                    }
                                });
                    }
                })
                .setNegativeButton("Cancelar", null).show();
    }

    private List<File> discoverStorageRoots() {
        List<File> list = new ArrayList<File>();
        File internal = Environment.getExternalStorageDirectory();
        if (internal != null && internal.exists()) list.add(internal);
        for (String parent : new String[]{"/storage", "/mnt/media_rw"}) {
            File[] mounts = new File(parent).listFiles();
            if (mounts != null) {
                for (File m : mounts) {
                    String n = m.getName();
                    if (n.equals("emulated") || n.equals("self") || n.equals("enc_emulated")) continue;
                    if (m.isDirectory() && m.canRead()) list.add(m);
                }
            }
        }
        return list;
    }

    private String getAppVersionName() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            return pi.versionName;
        } catch (Exception e) {
            return "3.0.0";
        }
    }

    private String getLocalIpString() {
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                WifiInfo wi = wm.getConnectionInfo();
                int ip = wi != null ? wi.getIpAddress() : 0;
                if (ip != 0) {
                    return String.format(Locale.US, "Wi-Fi • %d.%d.%d.%d",
                            (ip & 0xff), (ip >> 8 & 0xff), (ip >> 16 & 0xff), (ip >> 24 & 0xff));
                }
            }
        } catch (Throwable ignored) {}
        return isNetworkConnected() ? "Conectado" : "Sem conexao";
    }

    private int extractAppCardColor(Drawable d) {
        if (d == null) return 0xFF1C2029;
        try {
            Bitmap b = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            d.setBounds(0, 0, 16, 16);
            d.draw(c);
            long rS = 0, gS = 0, bS = 0, cnt = 0;
            for (int y = 2; y < 14; y++) {
                for (int x = 2; x < 14; x++) {
                    int p = b.getPixel(x, y);
                    if (Color.alpha(p) < 180) continue;
                    int r = Color.red(p), g = Color.green(p), bl = Color.blue(p);
                    if (r > 235 && g > 235 && bl > 235) continue;
                    rS += r; gS += g; bS += bl; cnt++;
                }
            }
            b.recycle();
            if (cnt == 0) return 0xFF222630;
            return Color.rgb((int) ((rS / cnt) * 0.52f + 16), (int) ((gS / cnt) * 0.52f + 16), (int) ((bS / cnt) * 0.52f + 20));
        } catch (Throwable t) {
            return 0xFF1C2029;
        }
    }

    private int darkenColor(int col, float f) {
        return Color.rgb((int) (Color.red(col) * f), (int) (Color.green(col) * f), (int) (Color.blue(col) * f));
    }

    private TextView makeAppleButton(String text, final boolean primary, View.OnClickListener listener) {
        final TextView btn = new TextView(this);
        btn.setText(text);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        btn.setPadding(dp(18), dp(9), dp(18), dp(9));
        btn.setFocusable(true);
        btn.setClickable(true);

        final GradientDrawable normal = makeRoundedDrawable(primary ? 0xFFE8ECF2 : 0xFF22262F, 0, 0, 999);
        final GradientDrawable focused = makeRoundedDrawable(COL_WHITE, COL_WHITE, 2, 999);
        btn.setBackground(normal);
        btn.setTextColor(primary ? 0xFF050608 : COL_WHITE);

        btn.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                btn.setBackground(hasFocus ? focused : normal);
                btn.setTextColor((hasFocus || primary) ? 0xFF050608 : COL_WHITE);
                btn.animate().scaleX(hasFocus ? 1.05f : 1f).scaleY(hasFocus ? 1.05f : 1f).setDuration(105).start();
            }
        });
        if (listener != null) btn.setOnClickListener(listener);
        return btn;
    }

    private GradientDrawable makeRoundedDrawable(int fill, int stroke, int strokeDp, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        d.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) d.setStroke(dp(strokeDp), stroke);
        return d;
    }

    private void clipRounded(View v, final int radiusDp) {
        if (Build.VERSION.SDK_INT >= 21) {
            v.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(radiusDp));
                }
            });
            v.setClipToOutline(true);
        }
    }

    private String formatFileSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
