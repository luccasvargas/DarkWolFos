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
import android.graphics.PorterDuff;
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
 * DarkWolFos v3.1.0 — Apple TV Cinema OS with Canvas Vector Icons, Strictly 5-Slot Favorites,
 * Top-Sheet Combinable IMDb/Streaming Filter Engine, Anti-Anime Guard & GitHub OTA.
 */
public class MainActivity extends Activity {

    private static final int COL_BG_TOP      = 0xFF0A0B0E;
    private static final int COL_BG_BOTTOM   = 0xFF020203;
    private static final int COL_SURFACE     = 0xFF14171E;
    private static final int COL_SURFACE_HI  = 0xFF202531;
    private static final int COL_DRAWER_BG   = 0xFF131720;
    private static final int COL_PILL_BAR    = 0xFF15181F;
    private static final int COL_WHITE       = 0xFFF5F7FA;
    private static final int COL_MUTED       = 0xFF8A92A0;
    private static final int COL_ACCENT      = 0xFF3B82F6;
    private static final int COL_ACCENT_DARK = 0xFF1E3A6E;
    private static final int COL_IMDB_GOLD   = 0xFFF5C518;
    private static final int COL_GOLD_BRIGHT = 0xFFFFDF73;
    private static final int COL_GOLD_CORE   = 0xFFF5B700;
    private static final int COL_GOLD_INK    = 0xFF0C0900;
    private static final int COL_SUCCESS     = 0xFF10B981;
    private static final int COL_HEART_RED   = 0xFFEF4444;

    private static final int TAB_CINEMA    = 0;
    private static final int TAB_APPS      = 1;
    private static final int TAB_STORE     = 2;
    private static final int VIEW_SETTINGS = 3;
    private static final int VIEW_FILES    = 4;

    private int activeTab = TAB_CINEMA;
    private File currentDir = null;

    // Exact responsive geometry (zero side clipping on any TV!)
    private int screenW;
    private int sidePad;
    private int usableW;
    private int gridGap;
    private int col5Width;
    private int col5Height;

    // Cinema v4.0 state
    private List<CinemaRepository.MediaItem> fullCatalog = new ArrayList<CinemaRepository.MediaItem>();
    private List<CinemaRepository.MediaItem> heroPool = new ArrayList<CinemaRepository.MediaItem>();
    private List<CinemaRepository.MediaItem> displayedCinema = new ArrayList<CinemaRepository.MediaItem>();
    private final CinemaRepository.FilterQuery cinemaQuery = new CinemaRepository.FilterQuery();
    private boolean isSearchMode = false;
    private String activeSearchTerm = "";
    private boolean isFilterDrawerOpen = false;
    private String cinemaStatusMsg = "Carregando catalogo de filmes e series...";

    private FrameLayout cinemaHeroHolder;
    private CinemaRepository.MediaItem activeHeroItem = null;
    private boolean userForcedPoolHero = false;
    private LinearLayout cinemaGridHolder;
    private LinearLayout cinemaRowsContainer;
    private int renderedCinemaCount = 0;
    private LinearLayout filterDrawerContainer;
    private View cinemaFilterToggleBtn;
    private TextView cinemaFilterToggleLabel;
    private View cinemaLatestBtn;
    private View topNoAnimeBtn;
    private TextView topNoAnimeLabel;
    private TextView heroWatchBtnTv;
    private VectorIcons.IconDrawable suggestionsSparkleIc;
    private final TextView[] cinemaCatTabs = new TextView[5];
    private int heroIndex = 0;
    private boolean deepSuggestionsExpandedOnce = false;
    private int suggestionsRenderSeq = 0;

    // Unified full-page ScrollView so the top menu scrolls away cleanly when browsing down!
    private ScrollView mainPageScroll;
    private FrameLayout rootOverlayHost;
    private FrameLayout activeModalLayer;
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
            if (fullCatalog.isEmpty() && isNetworkConnected()) {
                refreshCinemaCatalog(false, false);
            }
            uiHandler.postDelayed(this, 4000);
        }
    };
    private final Runnable heroRotate = new Runnable() {
        @Override
        public void run() {
            if (activeTab == TAB_CINEMA && !heroPool.isEmpty() && activeModalLayer == null
                    && CinemaRepository.getRecentlyWatched(MainActivity.this).isEmpty()
                    && CinemaRepository.getFavorites(MainActivity.this).isEmpty()) {
                heroIndex = (heroIndex + 1) % Math.min(heroPool.size(), 15);
                bindHeroMovie(heroPool.get(heroIndex), "EM DESTAQUE  •  DARKWOLF CINEMA");
            }
            uiHandler.postDelayed(this, 14000);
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
        if (getIntent() != null && getIntent().hasExtra("open_cinema_mode")) {
            cinemaQuery.categoryMode = getIntent().getIntExtra("open_cinema_mode", CinemaRepository.MODE_MOVIES);
            getIntent().removeExtra("open_cinema_mode");
        }
        selectTab(TAB_CINEMA);

        RootController.runStartupFixes(this, new Runnable() {
            @Override public void run() { updateClockAndNet(); }
        });

        refreshCinemaCatalog(false, false);
        handleExternalUnitvIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleExternalUnitvIntent(intent);
    }

    private void handleExternalUnitvIntent(Intent intent) {
        if (intent != null && intent.hasExtra("open_cinema_mode")) {
            cinemaQuery.categoryMode = intent.getIntExtra("open_cinema_mode", CinemaRepository.MODE_MOVIES);
            intent.removeExtra("open_cinema_mode");
            selectTab(TAB_CINEMA);
        }
        if (intent == null || !intent.hasExtra("open_unitv_title")) return;
        String title = intent.getStringExtra("open_unitv_title");
        if (title == null || title.isEmpty()) return;
        String id = intent.hasExtra("open_unitv_id") ? intent.getStringExtra("open_unitv_id") : "";
        String creator = intent.hasExtra("open_unitv_creator") ? intent.getStringExtra("open_unitv_creator") : "";
        boolean isSeries = intent.getBooleanExtra("open_unitv_series", false);
        String rel = intent.hasExtra("open_unitv_rel") ? intent.getStringExtra("open_unitv_rel") : "";
        double imdb = 0.0;
        try {
            if (intent.hasExtra("open_unitv_imdb")) imdb = Double.parseDouble(intent.getStringExtra("open_unitv_imdb"));
        } catch (Exception ignored) {}
        intent.removeExtra("open_unitv_title");
        CinemaRepository.MediaItem item = new CinemaRepository.MediaItem(
                id, title, creator, new ArrayList<String>(), new ArrayList<String>(),
                imdb, rel, "", "", "", isSeries, false, false, 0L);
        openItemInUnitv(item);
    }

    private void computeResponsiveGeometry() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        screenW = Math.max(dm.widthPixels, dm.heightPixels);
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
        if (activeTab == TAB_APPS) renderAppsTab();
        else if (activeTab == TAB_STORE) renderStoreTab();
        else if (activeTab == TAB_CINEMA) {
            userForcedPoolHero = false;
            refreshCinemaHeroSpotlight();
            if (cinemaQuery.categoryMode == CinemaRepository.MODE_FAVORITES
                    || cinemaQuery.categoryMode == CinemaRepository.MODE_SUGGESTIONS) {
                recomputeAndPopulateCinema();
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        uiHandler.removeCallbacks(clockTick);
        uiHandler.removeCallbacks(heroRotate);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_F11
                || keyCode == KeyEvent.KEYCODE_TV_POWER
                || keyCode == KeyEvent.KEYCODE_POWER) {
            Intent i = new Intent(this, PowerMenuActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(i);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onBackPressed() {
        if (activeModalLayer != null) {
            dismissModalOverlay();
            return;
        }
        if (activeTab == TAB_CINEMA && isFilterDrawerOpen) {
            closeFilterDrawer();
            return;
        }
        // If user scrolled down past the top header, Back button smoothly jumps straight back to the top!
        if (mainPageScroll != null && mainPageScroll.getScrollY() > dp(64)) {
            mainPageScroll.smoothScrollTo(0, 0);
            if (activeTab == TAB_CINEMA && cinemaCatTabs[cinemaQuery.categoryMode] != null) {
                cinemaCatTabs[cinemaQuery.categoryMode].requestFocus();
            } else if (activeTab >= 0 && activeTab < navTabs.length && navTabs[activeTab] != null) {
                navTabs[activeTab].requestFocus();
            }
            return;
        }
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
        if (activeTab != TAB_CINEMA) {
            selectTab(TAB_CINEMA);
        }
    }

    private void rebuildHeroPool() {
        heroPool.clear();
        for (CinemaRepository.MediaItem m : fullCatalog) {
            if (!m.isAnimatedOrAnime) {
                heroPool.add(m);
                if (heroPool.size() >= 18) break;
            }
        }
        if (heroPool.isEmpty() && !fullCatalog.isEmpty()) {
            heroPool.addAll(fullCatalog.subList(0, Math.min(12, fullCatalog.size())));
        }
    }

    private void refreshCinemaHeroSpotlight() {
        if (cinemaHeroHolder == null) return;
        boolean showHero = !isFilterDrawerOpen && !isSearchMode
                && (cinemaQuery.categoryMode == CinemaRepository.MODE_MOVIES
                || cinemaQuery.categoryMode == CinemaRepository.MODE_SERIES);
        cinemaHeroHolder.setVisibility(showHero ? View.VISIBLE : View.GONE);
        if (!showHero) return;

        if (!userForcedPoolHero) {
            List<CinemaRepository.MediaItem> recent = CinemaRepository.getRecentlyWatched(this);
            if (!recent.isEmpty()) {
                bindHeroMovie(recent.get(0), "CONTINUAR ASSISTINDO");
                return;
            }
            List<CinemaRepository.MediaItem> favs = CinemaRepository.getFavorites(this);
            if (!favs.isEmpty()) {
                bindHeroMovie(favs.get(0), "NA SUA LISTA");
                return;
            }
        }
        if (!heroPool.isEmpty()) {
            bindHeroMovie(heroPool.get(heroIndex % heroPool.size()), "EM DESTAQUE");
        }
    }

    private void refreshCinemaCatalog(boolean fullDeepLoad, boolean forceNetwork) {
        CinemaRepository.loadCatalog(this, fullDeepLoad, forceNetwork, new CinemaRepository.CatalogCallback() {
            @Override
            public void onLoaded(List<CinemaRepository.MediaItem> items) {
                if (items != null && !items.isEmpty()) {
                    fullCatalog = items;
                    rebuildHeroPool();
                    if (activeTab == TAB_CINEMA && cinemaGridHolder != null) {
                        refreshCinemaHeroSpotlight();
                        if (!isSearchMode) {
                            recomputeAndPopulateCinema();
                            if (isFilterDrawerOpen && filterDrawerContainer != null) {
                                View btn = filterDrawerContainer.findViewWithTag("drawer_apply_btn");
                                if (btn instanceof TextView) {
                                    ((TextView) btn).setText("Ver " + displayedCinema.size() + " Titulos Encontrados");
                                }
                            }
                        }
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
    // TOP BAR WITH PURE CANVAS VECTOR ICONS (ZERO UNICODE TOFU BOXES!)
    // =========================================================================
    private void buildTvOsShell() {
        rootOverlayHost = new FrameLayout(this);
        rootOverlayHost.setClipChildren(false);
        rootOverlayHost.setClipToPadding(false);
        rootOverlayHost.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{COL_BG_TOP, 0xFF040507, COL_BG_BOTTOM}
        ));
        rootOverlayHost.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Main unified ScrollView: Top Menu scrolls naturally out of the way when descending into movies!
        mainPageScroll = new ScrollView(this);
        mainPageScroll.setVerticalScrollBarEnabled(false);
        mainPageScroll.setFillViewport(true);
        mainPageScroll.setClipChildren(false);
        mainPageScroll.setClipToPadding(false);
        mainPageScroll.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setClipChildren(false);
        root.setClipToPadding(false);
        root.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setClipChildren(false);
        header.setClipToPadding(false);
        header.setPadding(sidePad, dp(20), sidePad, dp(10));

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

        // Center Pill Bar: Cinema (default) | Aplicativos | Loja
        LinearLayout pillBar = new LinearLayout(this);
        pillBar.setOrientation(LinearLayout.HORIZONTAL);
        pillBar.setGravity(Gravity.CENTER_VERTICAL);
        pillBar.setPadding(dp(5), dp(4), dp(5), dp(4));
        pillBar.setBackground(makeRoundedDrawable(COL_PILL_BAR, 0x1EFFFFFF, 1, 999));

        String[] labels = {"Cinema", "Aplicativos", "Loja"};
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

        // Right Quick Controls: [Wi-Fi]  [Refresh Vector]  [Gear Vector]  [Power Vector]  10:45
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.HORIZONTAL);
        right.setGravity(Gravity.CENTER_VERTICAL);
        right.setClipChildren(false);
        right.setClipToPadding(false);

        wifiQuickBtn = makeHeaderTextChip("Wi-Fi", new View.OnClickListener() {
            @Override public void onClick(View v) {
                try { startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)); }
                catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            }
        });
        right.addView(wifiQuickBtn);

        View updateChip = makeHeaderPngChip(R.drawable.ic_vec_refresh, new View.OnClickListener() {
            @Override public void onClick(View v) { checkAndPromptGithubUpdate(); }
        });
        LinearLayout.LayoutParams uLp = new LinearLayout.LayoutParams(dp(38), dp(34));
        uLp.leftMargin = dp(8);
        right.addView(updateChip, uLp);

        View gearChip = makeHeaderPngChip(R.drawable.ic_vec_gear, new View.OnClickListener() {
            @Override public void onClick(View v) { showSettingsView(); }
        });
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(dp(38), dp(34));
        gLp.leftMargin = dp(8);
        right.addView(gearChip, gLp);

        View powerChip = makeHeaderPngChip(R.drawable.ic_vec_power, new View.OnClickListener() {
            @Override public void onClick(View v) { showPowerMenuModal(); }
        });
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(dp(38), dp(34));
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
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        mainPageScroll.addView(root);
        rootOverlayHost.addView(mainPageScroll);
        setContentView(rootOverlayHost);
    }

    private TextView makeHeaderTextChip(String label, View.OnClickListener click) {
        final TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(COL_WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(14), dp(6), dp(14), dp(6));
        tv.setFocusable(true);
        tv.setClickable(true);

        final GradientDrawable normal = makeRoundedDrawable(COL_PILL_BAR, 0x24FFFFFF, 1, 999);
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

    private View makeHeaderPngChip(int drawableRes, View.OnClickListener click) {
        final FrameLayout box = new FrameLayout(this);
        box.setFocusable(true);
        box.setClickable(true);

        final GradientDrawable normal = makeRoundedDrawable(COL_PILL_BAR, 0x24FFFFFF, 1, 999);
        final GradientDrawable focused = makeRoundedDrawable(COL_WHITE, COL_WHITE, 1, 999);
        box.setBackground(normal);

        final ImageView iv = new ImageView(this);
        iv.setImageResource(drawableRes);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setColorFilter(COL_WHITE, PorterDuff.Mode.SRC_IN);
        box.addView(iv, new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));

        box.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                box.setBackground(hasFocus ? focused : normal);
                iv.setColorFilter(hasFocus ? 0xFF050608 : COL_WHITE, PorterDuff.Mode.SRC_IN);
                box.animate().scaleX(hasFocus ? 1.08f : 1f).scaleY(hasFocus ? 1.08f : 1f).setDuration(100).start();
            }
        });
        box.setOnClickListener(click);
        return box;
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
        dismissModalOverlay();
        isFilterDrawerOpen = false;
        activeTab = tab;
        refreshNavTabs();
        if (mainPageScroll != null) mainPageScroll.scrollTo(0, 0);
        if (tab == TAB_CINEMA) renderCinemaTab();
        else if (tab == TAB_APPS) renderAppsTab();
        else if (tab == TAB_STORE) renderStoreTab();
    }

    // =========================================================================
    // CLEAN APPLE TV POWER MODAL (Fixes Power button icon & reliable Standby / OLED Blackout)
    // =========================================================================
    private void showPowerMenuModal() {
        dismissModalOverlay();
        final View restoreFocus = getCurrentFocus();

        FrameLayout backdrop = new FrameLayout(this);
        backdrop.setBackgroundColor(0xD8040508);
        backdrop.setClickable(true);
        backdrop.setFocusable(false);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setClipChildren(false);
        panel.setClipToPadding(false);
        panel.setPadding(dp(28), dp(24), dp(28), dp(24));
        panel.setBackground(makeRoundedDrawable(COL_DRAWER_BG, 0x2EFFFFFF, 1, 22));

        TextView title = new TextView(this);
        title.setText("Energia — DarkWolFos");
        title.setTextColor(COL_WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        panel.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Escolha como deseja colocar sua SuperTV Black X em repouso:");
        sub.setTextColor(COL_MUTED);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        sub.setPadding(0, dp(4), 0, dp(16));
        panel.addView(sub);

        View btnStandby = buildSettingsActionRow(
                "Suspender Box (Standby HDMI)",
                "Coloca o sistema em repouso imediato sem reiniciar (aperte Power no controle para voltar)",
                "Suspender", true, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        dismissModalOverlay();
                        RootController.powerAction(MainActivity.this, "sleep");
                    }
                });
        panel.addView(btnStandby);

        panel.addView(buildSettingsActionRow(
                "Apagar Tela (Modo Descanso Preto Total)",
                "Escurece 100% da TV na hora sem desligar o Wi-Fi — aperte qualquer botao para voltar",
                "Apagar Tela", false, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        dismissModalOverlay();
                        showBlackoutScreensaver();
                    }
                }));

        panel.addView(buildSettingsActionRow(
                "Reiniciar TV Box",
                "Reinicia o Android TV completamente",
                "Reiniciar", false, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        dismissModalOverlay();
                        RootController.powerAction(MainActivity.this, "reboot");
                    }
                }));

        panel.addView(buildSettingsActionRow(
                "Cancelar",
                "Voltar para a tela anterior",
                "Fechar", false, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        dismissModalOverlay();
                        if (restoreFocus != null) restoreFocus.requestFocus();
                    }
                }));

        FrameLayout.LayoutParams pLp = new FrameLayout.LayoutParams(dp(580), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        backdrop.addView(panel, pLp);

        activeModalLayer = backdrop;
        rootOverlayHost.addView(backdrop);
        btnStandby.requestFocus();
    }

    private void showBlackoutScreensaver() {
        dismissModalOverlay();
        FrameLayout black = new FrameLayout(this);
        black.setBackgroundColor(0xFF000000);
        black.setFocusable(true);
        black.setFocusableInTouchMode(true);
        black.setClickable(true);
        black.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dismissModalOverlay(); }
        });
        black.setOnKeyListener(new View.OnKeyListener() {
            @Override
            public boolean onKey(View v, int keyCode, KeyEvent event) {
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    dismissModalOverlay();
                    return true;
                }
                return false;
            }
        });
        activeModalLayer = black;
        rootOverlayHost.addView(black, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        black.requestFocus();
    }

    private void dismissModalOverlay() {
        if (activeModalLayer != null) {
            rootOverlayHost.removeView(activeModalLayer);
            activeModalLayer = null;
        }
    }

    // =========================================================================
    // TAB 1: APLICATIVOS — Strictly Max 5 Favorites + 5-Col All Apps (Clean & Fast)
    // =========================================================================
    private void renderAppsTab() {
        contentContainer.removeAllViews();

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        col.setPadding(0, dp(4), 0, dp(40));

        // 1. Strictly Capped 5-Slot Favorites Row (NO HorizontalScrollView overflow!)
        LinearLayout favHeader = new LinearLayout(this);
        favHeader.setOrientation(LinearLayout.HORIZONTAL);
        favHeader.setGravity(Gravity.CENTER_VERTICAL);
        favHeader.setPadding(sidePad, dp(8), sidePad, dp(8));

        TextView favTitle = new TextView(this);
        favTitle.setText("Favoritos");
        favTitle.setTextColor(COL_WHITE);
        favTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        favTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        favHeader.addView(favTitle);

        List<String> favPkgs = AppCatalog.getFavorites(this);
        TextView favHint = new TextView(this);
        favHint.setText("   •   " + favPkgs.size() + "/5 fixados (segure OK em qualquer app para trocar, mover ou remover)");
        favHint.setTextColor(COL_MUTED);
        favHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        favHeader.addView(favHint);
        col.addView(favHeader);

        LinearLayout favRow = new LinearLayout(this);
        favRow.setOrientation(LinearLayout.HORIZONTAL);
        favRow.setClipChildren(false);
        favRow.setClipToPadding(false);
        favRow.setPadding(sidePad, dp(6), sidePad, dp(10));

        View firstFocus = null;
        int limit = Math.min(favPkgs.size(), AppCatalog.MAX_FAVORITES);
        for (int i = 0; i < limit; i++) {
            String pkg = favPkgs.get(i);
            View card = buildStandardRealAppCard(pkg, true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(col5Width, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = gridGap;
            favRow.addView(card, lp);
            if (firstFocus == null) firstFocus = card.findViewWithTag("focus_target");
        }

        // Only show "+ Adicionar" slot if fewer than 5 favorites are pinned, so total cards NEVER exceed 5!
        if (limit < AppCatalog.MAX_FAVORITES) {
            View addFavCard = buildAddFavoriteTile();
            LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(col5Width, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (limit > 0) addLp.leftMargin = gridGap;
            favRow.addView(addFavCard, addLp);
            if (firstFocus == null) firstFocus = addFavCard.findViewWithTag("focus_target");
        }

        col.addView(favRow);

        // 3. Clean All Apps Section (strictly 5 columns)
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
        contentContainer.addView(col);

        if (firstFocus != null) firstFocus.requestFocus();
    }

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
                .setTitle("Adicionar aos Favoritos (maximo 5)")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        String pkg = all.get(which).activityInfo.packageName;
                        tryPinOrPromptReplaceFavorite(pkg, all.get(which).loadLabel(pm).toString());
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void tryPinOrPromptReplaceFavorite(final String newPkg, String appLabel) {
        if (AppCatalog.addFavorite(this, newPkg)) {
            renderAppsTab();
            Toast.makeText(this, appLabel + " fixado nos Favoritos!", Toast.LENGTH_SHORT).show();
            return;
        }
        final List<String> currentFavs = AppCatalog.getFavorites(this);
        String[] slotNames = new String[currentFavs.size()];
        for (int i = 0; i < currentFavs.size(); i++) {
            slotNames[i] = "Substituir " + (i + 1) + ": " + AppCatalog.getAppLabel(this, currentFavs.get(i));
        }
        new AlertDialog.Builder(this)
                .setTitle("Seus 5 Favoritos estao ocupados — qual deseja trocar por " + appLabel + "?")
                .setItems(slotNames, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        AppCatalog.replaceFavoriteAt(MainActivity.this, which, newPkg);
                        renderAppsTab();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showCustomizeAppDialog(final String label, final String pkg, final boolean isFavoriteSlot) {
        final List<String> opts = new ArrayList<String>();
        opts.add("Abrir " + label);
        if (isFavoriteSlot) {
            opts.add("Mover para a Esquerda");
            opts.add("Mover para a Direita");
            opts.add("Remover dos Favoritos");
        } else {
            opts.add("Fixar nos Favoritos (Topo)");
            opts.add("Ocultar da Lista de Aplicativos");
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
                            renderAppsTab();
                        } else if (choice.contains("Direita")) {
                            AppCatalog.moveFavorite(MainActivity.this, pkg, 1);
                            renderAppsTab();
                        } else if (choice.contains("Remover dos Favoritos")) {
                            AppCatalog.removeFavorite(MainActivity.this, pkg);
                            renderAppsTab();
                        } else if (choice.contains("Fixar nos Favoritos")) {
                            tryPinOrPromptReplaceFavorite(pkg, label);
                        } else if (choice.contains("Ocultar")) {
                            AppCatalog.hidePackage(MainActivity.this, pkg);
                            AppCatalog.removeFavorite(MainActivity.this, pkg);
                            renderAppsTab();
                        } else if (choice.contains("Desinstalar")) {
                            startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg)));
                        }
                    }
                })
                .show();
    }

    private View buildHeroTopShelf() {
        // Compact Apple TV Cinema Top Shelf: highlights the exact series/movie user is watching right on startup!
        FrameLayout hero = new FrameLayout(this);
        hero.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(196)));
        hero.setClipChildren(false);
        hero.setClipToPadding(false);

        FrameLayout backdropClips = new FrameLayout(this);
        backdropClips.setBackground(makeRoundedDrawable(0xFF101216, 0x1AFFFFFF, 1, 20));
        clipRounded(backdropClips, 20);

        heroBackdropIv = new ImageView(this);
        heroBackdropIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        heroBackdropIv.setAlpha(0.25f);
        backdropClips.addView(heroBackdropIv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        View scrim = new View(this);
        scrim.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xF5050608, 0xCC090B10, 0x33050608}
        ));
        backdropClips.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        hero.addView(backdropClips, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        row.setPadding(dp(32), dp(18), dp(30), dp(18));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setClipChildren(false);
        info.setClipToPadding(false);

        heroMetaTv = new TextView(this);
        heroMetaTv.setText("EM DESTAQUE  •  DARKWOLF CINEMA");
        heroMetaTv.setTextColor(0xFFB4BCC9);
        heroMetaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        heroMetaTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        info.addView(heroMetaTv);

        heroTitleTv = new TextView(this);
        heroTitleTv.setText("DarkWolFos Cinema");
        heroTitleTv.setTextColor(COL_WHITE);
        heroTitleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 25);
        heroTitleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        heroTitleTv.setSingleLine(true);
        heroTitleTv.setEllipsize(TextUtils.TruncateAt.END);
        heroTitleTv.setPadding(0, dp(2), 0, dp(3));
        info.addView(heroTitleTv);

        heroSummaryTv = new TextView(this);
        heroSummaryTv.setText("Explore filmes e series por nota IMDb, streaming (Apple TV+, Netflix, Prime, Max) e abra na UniTV.");
        heroSummaryTv.setTextColor(0xFFA7B0BE);
        heroSummaryTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        heroSummaryTv.setMaxLines(2);
        heroSummaryTv.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(heroSummaryTv);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setClipChildren(false);
        btnRow.setClipToPadding(false);
        btnRow.setPadding(dp(2), dp(11), dp(4), dp(2));

        heroWatchBtnTv = makeAppleButton("Assistir na UniTV", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (activeHeroItem != null) {
                    openItemInUnitv(activeHeroItem);
                } else if (!heroPool.isEmpty()) {
                    openItemInUnitv(heroPool.get(heroIndex % heroPool.size()));
                }
            }
        });
        btnRow.addView(heroWatchBtnTv);

        TextView exBtn = makeAppleButton("Detalhes", false, new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (activeHeroItem != null) showRichMovieModal(activeHeroItem);
            }
        });
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        b2.leftMargin = dp(10);
        btnRow.addView(exBtn, b2);

        TextView nxBtn = makeAppleButton("Outro Destaque", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!heroPool.isEmpty()) {
                    userForcedPoolHero = true;
                    heroIndex = (heroIndex + 1) % Math.min(heroPool.size(), 18);
                    bindHeroMovie(heroPool.get(heroIndex), "EM DESTAQUE");
                } else {
                    refreshCinemaCatalog(false, true);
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
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(dp(110), dp(164));
        pLp.leftMargin = dp(22);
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

    private void bindHeroMovie(final CinemaRepository.MediaItem item, String sectionPrefix) {
        if (heroTitleTv == null || item == null) return;
        activeHeroItem = item;
        StringBuilder meta = new StringBuilder();
        if (sectionPrefix != null && !sectionPrefix.isEmpty()) {
            meta.append(sectionPrefix).append("  •  ");
        }
        String plat = item.getPrimaryPlatform();
        if (!plat.isEmpty() && !plat.equals(CinemaRepository.PLAT_CINEMA)) {
            meta.append(plat.toUpperCase(Locale.US)).append("  •  ");
        }
        if (!item.year.isEmpty()) meta.append(item.year).append("  •  ");
        meta.append(item.genreDisplay.toUpperCase(Locale.US));
        if (!item.imdbText.isEmpty()) meta.append("  •  IMDb ★ ").append(item.imdbText);

        heroMetaTv.setText(meta.toString());
        heroTitleTv.setText(item.title);
        if (heroWatchBtnTv != null) {
            boolean fast = UnitvAutoNavigator.hasFastResumeRoute(this, item);
            heroWatchBtnTv.setText(fast ? "Continuar na UniTV" : "Assistir na UniTV");
        }

        if (item.summary.isEmpty()) {
            heroSummaryTv.setText("Disponivel na vitrine DarkWolFos Cinema.");
        } else {
            String ptCached = SynopsisTranslator.getInstantPortugueseOrNull(this, item);
            if (ptCached != null) {
                heroSummaryTv.setText(ptCached);
            } else {
                heroSummaryTv.setText("Traduzindo sinopse...");
                SynopsisTranslator.translateAsync(this, item, new SynopsisTranslator.Callback() {
                    @Override
                    public void onTranslated(String ptText) {
                        if (heroSummaryTv != null && activeHeroItem != null && activeHeroItem.id.equals(item.id)) {
                            heroSummaryTv.setText(ptText);
                        }
                    }
                });
            }
        }
        CinemaRepository.loadPoster(item.posterUrl, new CinemaRepository.ImageCallback() {
            @Override
            public void onBitmap(Bitmap bmp) {
                if (heroPosterIv != null) heroPosterIv.setImageBitmap(bmp);
                if (heroBackdropIv != null) heroBackdropIv.setImageBitmap(bmp);
            }
        });
    }

    // =========================================================================
    // TAB 0 (DEFAULT): CINEMA v4.0 — Spotlight + Filmes | Series | Kids | Sugestoes | ♥ Favoritos
    // =========================================================================
    private void renderCinemaTab() {
        contentContainer.removeAllViews();

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(sidePad, dp(4), sidePad, dp(36));
        col.setClipChildren(false);
        col.setClipToPadding(false);

        // --- SPOTLIGHT TOP SHELF (Shows the series/movie user is currently watching right on startup!) ---
        cinemaHeroHolder = new FrameLayout(this);
        cinemaHeroHolder.setClipChildren(false);
        cinemaHeroHolder.setClipToPadding(false);
        cinemaHeroHolder.setPadding(0, 0, 0, dp(12));
        cinemaHeroHolder.addView(buildHeroTopShelf());
        col.addView(cinemaHeroHolder);

        // --- TOP CINEMA TOOLBAR (Fits 100% inside 848dp usableW without any clipping!) ---
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setClipChildren(false);
        toolbar.setClipToPadding(false);
        toolbar.setPadding(0, dp(2), 0, dp(10));

        // Left Segmented Group: Filmes | Series | Kids | Sugestoes | ♥ Favoritos
        LinearLayout catBar = new LinearLayout(this);
        catBar.setOrientation(LinearLayout.HORIZONTAL);
        catBar.setGravity(Gravity.CENTER_VERTICAL);
        catBar.setPadding(dp(4), dp(4), dp(4), dp(4));
        catBar.setBackground(makeRoundedDrawable(COL_PILL_BAR, 0x22FFFFFF, 1, 999));

        String[] catNames = {"Filmes", "Series", "Kids", "Sugestoes", "Favoritos"};
        for (int i = 0; i < catNames.length; i++) {
            final int mode = i;
            final TextView tab = new TextView(this);
            tab.setText(catNames[i]);
            tab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            tab.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            tab.setGravity(Gravity.CENTER_VERTICAL);
            if (i == CinemaRepository.MODE_SUGGESTIONS) {
                suggestionsSparkleIc = VectorIcons.create(VectorIcons.SPARKLE, dp(13), COL_GOLD_BRIGHT);
                suggestionsSparkleIc.setBounds(0, 0, dp(13), dp(13));
                tab.setCompoundDrawables(suggestionsSparkleIc, null, null, null);
                tab.setCompoundDrawablePadding(dp(5));
                tab.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            } else if (i == CinemaRepository.MODE_FAVORITES) {
                VectorIcons.IconDrawable heartIc = VectorIcons.create(VectorIcons.HEART_FILLED, dp(12), COL_HEART_RED);
                heartIc.setBounds(0, 0, dp(12), dp(12));
                tab.setCompoundDrawables(heartIc, null, null, null);
                tab.setCompoundDrawablePadding(dp(5));
            }
            tab.setPadding(dp(13), dp(7), dp(13), dp(7));
            tab.setFocusable(true);
            tab.setClickable(true);
            tab.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    isSearchMode = false;
                    cinemaQuery.categoryMode = mode;
                    if (mode == CinemaRepository.MODE_KIDS) {
                        cinemaQuery.excludeAnimationAndAnime = false;
                        triggerKidsDeepExpansion();
                    } else if (mode == CinemaRepository.MODE_SUGGESTIONS || mode == CinemaRepository.MODE_FAVORITES) {
                        if (isFilterDrawerOpen) {
                            isFilterDrawerOpen = false;
                            if (filterDrawerContainer != null) filterDrawerContainer.setVisibility(View.GONE);
                        }
                    }
                    refreshCinemaToolbarState();
                    refreshCinemaHeroSpotlight();
                    if (isFilterDrawerOpen) rebuildFilterDrawerContents(null);
                    recomputeAndPopulateCinema();
                    v.requestFocus();
                }
            });
            tab.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override
                public void onFocusChange(View v, boolean hasFocus) {
                    styleCinemaCategoryTab(tab, mode, cinemaQuery.categoryMode == mode, hasFocus);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = dp(2);
            catBar.addView(tab, lp);
            cinemaCatTabs[i] = tab;
        }
        toolbar.addView(catBar);

        toolbar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        // Right Action Group: [Sem Desenhos]  [Pesquisar]  [Mais Atuais]  [Filtros]
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setClipChildren(false);
        actions.setClipToPadding(false);

        topNoAnimeBtn = buildIconActionPill(R.drawable.ic_vec_noanime, "Sem Desenhos", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cinemaQuery.excludeAnimationAndAnime = !cinemaQuery.excludeAnimationAndAnime;
                refreshCinemaToolbarState();
                if (isFilterDrawerOpen) rebuildFilterDrawerContents(null);
                if (isSearchMode && !activeSearchTerm.isEmpty()) {
                    executeCinemaSearch(activeSearchTerm);
                } else {
                    recomputeAndPopulateCinema();
                }
                Toast.makeText(MainActivity.this,
                        cinemaQuery.excludeAnimationAndAnime
                                ? "Desenhos e animes ocultados!"
                                : "Desenhos e animes liberados na listagem.",
                        Toast.LENGTH_SHORT).show();
            }
        }, true);
        topNoAnimeLabel = (TextView) topNoAnimeBtn.findViewWithTag("pill_label");
        actions.addView(topNoAnimeBtn);

        View searchBtn = buildIconActionPill(R.drawable.ic_vec_search, "Pesquisar", new View.OnClickListener() {
            @Override public void onClick(View v) { showCinemaSearchDialog(); }
        }, false);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.leftMargin = dp(6);
        actions.addView(searchBtn, sLp);

        cinemaLatestBtn = buildIconActionPill(0, "Mais Atuais", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                isSearchMode = false;
                cinemaQuery.sortByImdb = false;
                refreshCinemaHeroSpotlight();
                recomputeAndPopulateCinema();
                Toast.makeText(MainActivity.this, "Ordenado pelos lancamentos mais atuais", Toast.LENGTH_SHORT).show();
            }
        }, false);
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lLp.leftMargin = dp(6);
        actions.addView(cinemaLatestBtn, lLp);

        cinemaFilterToggleBtn = buildIconActionPill(R.drawable.ic_vec_sliders, "Filtros", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (isFilterDrawerOpen) closeFilterDrawer();
                else openFilterDrawer();
            }
        }, true);
        cinemaFilterToggleLabel = (TextView) cinemaFilterToggleBtn.findViewWithTag("pill_label");
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fLp.leftMargin = dp(6);
        actions.addView(cinemaFilterToggleBtn, fLp);

        toolbar.addView(actions);
        col.addView(toolbar);

        // --- SLIDING TOP-SHEET CUSTOM FILTER WINDOW ---
        filterDrawerContainer = new LinearLayout(this);
        filterDrawerContainer.setOrientation(LinearLayout.VERTICAL);
        filterDrawerContainer.setClipChildren(false);
        filterDrawerContainer.setClipToPadding(false);
        filterDrawerContainer.setVisibility(View.GONE);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.bottomMargin = dp(16);
        col.addView(filterDrawerContainer, dLp);

        // --- POSTER GRID HOLDER ---
        cinemaGridHolder = new LinearLayout(this);
        cinemaGridHolder.setOrientation(LinearLayout.VERTICAL);
        cinemaGridHolder.setClipChildren(false);
        cinemaGridHolder.setClipToPadding(false);
        col.addView(cinemaGridHolder);
        contentContainer.addView(col);

        refreshCinemaToolbarState();
        refreshCinemaHeroSpotlight();
        if (fullCatalog.isEmpty()) {
            refreshCinemaCatalog(false, false);
        }
        recomputeAndPopulateCinema();
        if (cinemaHeroHolder.getVisibility() == View.VISIBLE
                && !CinemaRepository.getRecentlyWatched(this).isEmpty()
                && heroWatchBtnTv != null) {
            heroWatchBtnTv.requestFocus();
        } else {
            cinemaCatTabs[cinemaQuery.categoryMode].requestFocus();
        }
    }

    private View buildIconActionPill(int drawableRes, String text, View.OnClickListener click, final boolean dynamicActiveState) {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(dp(11), dp(7), dp(12), dp(7));
        box.setFocusable(true);
        box.setClickable(true);

        final ImageView iv = drawableRes != 0 ? new ImageView(this) : null;
        if (iv != null) {
            iv.setImageResource(drawableRes);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setColorFilter(COL_WHITE, PorterDuff.Mode.SRC_IN);
            iv.setTag("pill_icon");
            LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(dp(15), dp(15));
            iLp.rightMargin = dp(6);
            box.addView(iv, iLp);
            box.setTag(R.drawable.wolf_mark, iv);
        }

        final TextView tv = new TextView(this);
        tv.setTag("pill_label");
        tv.setText(text);
        tv.setTextColor(COL_WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        box.addView(tv);

        box.setBackground(makeRoundedDrawable(COL_SURFACE_HI, 0x24FFFFFF, 1, 999));
        box.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (dynamicActiveState) {
                    refreshCinemaToolbarState();
                } else {
                    box.setBackground(hasFocus
                            ? makeRoundedDrawable(COL_WHITE, COL_WHITE, 1, 999)
                            : makeRoundedDrawable(COL_SURFACE_HI, 0x24FFFFFF, 1, 999));
                    tv.setTextColor(hasFocus ? 0xFF050608 : COL_WHITE);
                    if (iv != null) iv.setColorFilter(hasFocus ? 0xFF050608 : COL_WHITE, PorterDuff.Mode.SRC_IN);
                }
                v.animate().scaleX(hasFocus ? 1.05f : 1f).scaleY(hasFocus ? 1.05f : 1f).setDuration(100).start();
            }
        });
        box.setOnClickListener(click);
        return box;
    }

    private void styleCinemaCategoryTab(TextView tab, int mode, boolean selected, boolean focused) {
        if (mode == CinemaRepository.MODE_SUGGESTIONS) {
            if (focused) {
                GradientDrawable goldFocus = new GradientDrawable(
                        GradientDrawable.Orientation.LEFT_RIGHT,
                        new int[]{0xFFFFF3B0, 0xFFFFD54F, 0xFFF5B700}
                );
                goldFocus.setCornerRadius(dp(999));
                goldFocus.setStroke(dp(1), 0xFFFFFBEB);
                tab.setBackground(goldFocus);
                tab.setTextColor(COL_GOLD_INK);
                if (suggestionsSparkleIc != null) suggestionsSparkleIc.setIconColor(COL_GOLD_INK);
            } else if (selected) {
                GradientDrawable goldActive = new GradientDrawable(
                        GradientDrawable.Orientation.TL_BR,
                        new int[]{0xFFFFE074, 0xFFF5B700, 0xFFD99700}
                );
                goldActive.setCornerRadius(dp(999));
                goldActive.setStroke(dp(1), 0xAAFFF3B0);
                tab.setBackground(goldActive);
                tab.setTextColor(COL_GOLD_INK);
                if (suggestionsSparkleIc != null) suggestionsSparkleIc.setIconColor(COL_GOLD_INK);
            } else {
                // Gleaming champagne gold signature even at rest so Sugestoes feels distinctly VIP!
                tab.setBackground(makeRoundedDrawable(0x20F5B700, 0x66FFD86B, 1, 999));
                tab.setTextColor(COL_GOLD_BRIGHT);
                if (suggestionsSparkleIc != null) suggestionsSparkleIc.setIconColor(COL_GOLD_BRIGHT);
            }
            return;
        }

        if (focused) {
            tab.setBackground(makeRoundedDrawable(COL_WHITE, 0, 0, 999));
            tab.setTextColor(0xFF050608);
        } else if (selected) {
            tab.setBackground(makeRoundedDrawable(COL_ACCENT, 0, 0, 999));
            tab.setTextColor(COL_WHITE);
        } else {
            tab.setBackground(null);
            tab.setTextColor(COL_MUTED);
        }
    }

    private void refreshCinemaToolbarState() {
        for (int i = 0; i < cinemaCatTabs.length; i++) {
            if (cinemaCatTabs[i] != null) {
                styleCinemaCategoryTab(cinemaCatTabs[i], i, cinemaQuery.categoryMode == i, cinemaCatTabs[i].hasFocus());
            }
        }

        if (topNoAnimeBtn != null && topNoAnimeLabel != null) {
            boolean showGuard = cinemaQuery.categoryMode != CinemaRepository.MODE_KIDS
                    && cinemaQuery.categoryMode != CinemaRepository.MODE_FAVORITES;
            topNoAnimeBtn.setVisibility(showGuard ? View.VISIBLE : View.GONE);
            boolean active = cinemaQuery.excludeAnimationAndAnime;
            boolean foc = topNoAnimeBtn.hasFocus();
            topNoAnimeLabel.setText(active ? "Sem Desenhos ✓" : "Com Desenhos");
            styleHighlightTogglePill(topNoAnimeBtn, topNoAnimeLabel, active, foc);
        }

        boolean showFilterAndLatest = cinemaQuery.categoryMode != CinemaRepository.MODE_FAVORITES
                && cinemaQuery.categoryMode != CinemaRepository.MODE_SUGGESTIONS;
        if (cinemaLatestBtn != null) {
            cinemaLatestBtn.setVisibility(showFilterAndLatest ? View.VISIBLE : View.GONE);
        }
        if (cinemaFilterToggleBtn != null && cinemaFilterToggleLabel != null) {
            cinemaFilterToggleBtn.setVisibility(showFilterAndLatest ? View.VISIBLE : View.GONE);
            int cnt = cinemaQuery.countActiveCustomFilters();
            cinemaFilterToggleLabel.setText(cnt > 0 ? "Filtros (" + cnt + ")" : "Filtros");
            boolean active = isFilterDrawerOpen || cnt > 0;
            styleHighlightTogglePill(cinemaFilterToggleBtn, cinemaFilterToggleLabel, active, cinemaFilterToggleBtn.hasFocus());
        }
    }

    private void styleHighlightTogglePill(View pill, TextView label, boolean active, boolean focused) {
        ImageView ic = (ImageView) pill.getTag(R.drawable.wolf_mark);
        if (focused) {
            pill.setBackground(makeRoundedDrawable(COL_WHITE, COL_WHITE, 1, 999));
            label.setTextColor(0xFF050608);
            if (ic != null) ic.setColorFilter(0xFF050608, PorterDuff.Mode.SRC_IN);
        } else if (active) {
            pill.setBackground(makeRoundedDrawable(COL_ACCENT_DARK, COL_ACCENT, 1, 999));
            label.setTextColor(COL_WHITE);
            if (ic != null) ic.setColorFilter(COL_WHITE, PorterDuff.Mode.SRC_IN);
        } else {
            pill.setBackground(makeRoundedDrawable(COL_SURFACE_HI, 0x24FFFFFF, 1, 999));
            label.setTextColor(COL_MUTED);
            if (ic != null) ic.setColorFilter(COL_MUTED, PorterDuff.Mode.SRC_IN);
        }
    }

    // =========================================================================
    // SLIDING TOP-SHEET CUSTOM FILTER DRAWER (Multi-Select Platforms x Styles x IMDb x Anti-Anime)
    // =========================================================================
    private void openFilterDrawer() {
        if (filterDrawerContainer == null) return;
        if (cinemaQuery.categoryMode == CinemaRepository.MODE_FAVORITES
                || cinemaQuery.categoryMode == CinemaRepository.MODE_SUGGESTIONS) {
            cinemaQuery.categoryMode = CinemaRepository.MODE_MOVIES;
        }
        // When opening custom filters, trigger deep multi-provider load so ALL streamings & IMDb matches are ready!
        if (!CinemaRepository.isFullProvidersLoaded()) {
            refreshCinemaCatalog(true, true);
        }
        if (cinemaQuery.categoryMode == CinemaRepository.MODE_KIDS) {
            triggerKidsDeepExpansion();
        }
        isSearchMode = false;
        isFilterDrawerOpen = true;
        refreshCinemaHeroSpotlight();
        filterDrawerContainer.setVisibility(View.VISIBLE);
        String firstFocusTag = (cinemaQuery.categoryMode == CinemaRepository.MODE_KIDS)
                ? "chip_kids_type_" + cinemaQuery.kidsTypeFilter
                : "chip_anti_anime";
        rebuildFilterDrawerContents(firstFocusTag);
        filterDrawerContainer.setAlpha(0f);
        filterDrawerContainer.setTranslationY(-dp(26));
        filterDrawerContainer.animate().alpha(1f).translationY(0f).setDuration(190).start();
        refreshCinemaToolbarState();
    }

    private void closeFilterDrawer() {
        isFilterDrawerOpen = false;
        if (filterDrawerContainer != null) {
            filterDrawerContainer.setVisibility(View.GONE);
        }
        refreshCinemaToolbarState();
        refreshCinemaHeroSpotlight();
        if (cinemaFilterToggleBtn != null) cinemaFilterToggleBtn.requestFocus();
    }

    private void rebuildFilterDrawerContents(String focusTag) {
        if (filterDrawerContainer == null) return;
        filterDrawerContainer.removeAllViews();

        final boolean isKidsMode = (cinemaQuery.categoryMode == CinemaRepository.MODE_KIDS);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClipChildren(false);
        card.setClipToPadding(false);
        card.setPadding(dp(22), dp(14), dp(22), dp(14));
        card.setBackground(makeRoundedDrawable(COL_DRAWER_BG, 0x30FFFFFF, 1, 20));

        // --- Row 0 (TOP OF FILTERS!): Anti-Animation Guard (Movies/Series) OR Kids Format Header + Sort Order ---
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setClipChildren(false);
        topRow.setClipToPadding(false);

        View defaultFirstChip = null;
        if (!isKidsMode) {
            View antiAnimeChip = makeDrawerFilterChip(
                    cinemaQuery.excludeAnimationAndAnime
                            ? "✓ Eliminar Desenhos e Animes Japoneses (Ativo)"
                            : "Eliminar Desenhos e Animes Japoneses (Desativado)",
                    cinemaQuery.excludeAnimationAndAnime,
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            cinemaQuery.excludeAnimationAndAnime = !cinemaQuery.excludeAnimationAndAnime;
                            refreshCinemaToolbarState();
                            recomputeAndPopulateCinema();
                            rebuildFilterDrawerContents("chip_anti_anime");
                        }
                    });
            antiAnimeChip.setTag("chip_anti_anime");
            topRow.addView(antiAnimeChip);
            defaultFirstChip = antiAnimeChip;
        } else {
            TextView kidsHeaderTitle = new TextView(this);
            kidsHeaderTitle.setText("FILTROS DO MENU KIDS  •  Filmes Infantis e Desenhos de Episodios");
            kidsHeaderTitle.setTextColor(COL_WHITE);
            kidsHeaderTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            kidsHeaderTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            topRow.addView(kidsHeaderTitle);
        }

        topRow.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        TextView sortLbl = new TextView(this);
        sortLbl.setText("Ordem:  ");
        sortLbl.setTextColor(COL_MUTED);
        sortLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        topRow.addView(sortLbl);

        View sortRecent = makeDrawerFilterChip("Mais Atuais", !cinemaQuery.sortByImdb, new View.OnClickListener() {
            @Override public void onClick(View v) {
                cinemaQuery.sortByImdb = false;
                recomputeAndPopulateCinema();
                rebuildFilterDrawerContents("chip_sort_recent");
            }
        });
        sortRecent.setTag("chip_sort_recent");
        topRow.addView(sortRecent);

        View sortImdb = makeDrawerFilterChip("Maior Nota IMDb", cinemaQuery.sortByImdb, new View.OnClickListener() {
            @Override public void onClick(View v) {
                cinemaQuery.sortByImdb = true;
                recomputeAndPopulateCinema();
                rebuildFilterDrawerContents("chip_sort_imdb");
            }
        });
        sortImdb.setTag("chip_sort_imdb");
        LinearLayout.LayoutParams siLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        siLp.leftMargin = dp(8);
        topRow.addView(sortImdb, siLp);
        card.addView(topRow);

        // --- Row 1: Streaming Platforms (Multi-Select!) ---
        card.addView(makeDrawerSectionTitle("ONDE ASSISTIR / STREAMING  (pode selecionar varios)"));
        LinearLayout platRow = new LinearLayout(this);
        platRow.setOrientation(LinearLayout.HORIZONTAL);
        platRow.setClipChildren(false);
        platRow.setClipToPadding(false);

        View allPlatsChip = makeDrawerFilterChip("Todos", cinemaQuery.selectedPlatforms.isEmpty(), new View.OnClickListener() {
            @Override public void onClick(View v) {
                cinemaQuery.selectedPlatforms.clear();
                refreshCinemaToolbarState();
                recomputeAndPopulateCinema();
                rebuildFilterDrawerContents("chip_plat_all");
            }
        });
        allPlatsChip.setTag("chip_plat_all");
        platRow.addView(allPlatsChip);

        for (final String plat : CinemaRepository.ALL_PLATFORMS) {
            final boolean sel = cinemaQuery.selectedPlatforms.contains(plat);
            final String tagId = "chip_plat_" + plat;
            View chip = makeDrawerFilterChip(sel ? "✓ " + plat : plat, sel, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (cinemaQuery.selectedPlatforms.contains(plat)) cinemaQuery.selectedPlatforms.remove(plat);
                    else cinemaQuery.selectedPlatforms.add(plat);
                    refreshCinemaToolbarState();
                    recomputeAndPopulateCinema();
                    rebuildFilterDrawerContents(tagId);
                }
            });
            chip.setTag(tagId);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = dp(8);
            platRow.addView(chip, lp);
        }
        card.addView(platRow);

        // --- Row 2: In KIDS mode -> Kids Format (Filmes vs Series/Desenhos de Episodios); otherwise -> Adult Styles ---
        if (isKidsMode) {
            card.addView(makeDrawerSectionTitle("FORMATO KIDS  (escolha filmes ou desenhos de episodios)"));
            LinearLayout kidsRow = new LinearLayout(this);
            kidsRow.setOrientation(LinearLayout.HORIZONTAL);
            kidsRow.setClipChildren(false);
            kidsRow.setClipToPadding(false);

            final String[] kidsLabels = {
                    "Todos (Filmes + Desenhos)",
                    "Filmes Infantis",
                    "Desenhos de Episodios (Series)"
            };
            for (int ki = 0; ki < kidsLabels.length; ki++) {
                final int kMode = ki;
                final boolean sel = (cinemaQuery.kidsTypeFilter == kMode);
                final String tagId = "chip_kids_type_" + kMode;
                View kChip = makeDrawerFilterChip(sel ? "✓ " + kidsLabels[ki] : kidsLabels[ki], sel, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        cinemaQuery.kidsTypeFilter = kMode;
                        refreshCinemaToolbarState();
                        recomputeAndPopulateCinema();
                        triggerKidsDeepExpansion();
                        rebuildFilterDrawerContents(tagId);
                    }
                });
                kChip.setTag(tagId);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (ki > 0) lp.leftMargin = dp(8);
                kidsRow.addView(kChip, lp);
                if (defaultFirstChip == null) defaultFirstChip = kChip;
            }
            card.addView(kidsRow);
        } else {
            LinearLayout genreHeader = new LinearLayout(this);
            genreHeader.setOrientation(LinearLayout.HORIZONTAL);
            genreHeader.setGravity(Gravity.CENTER_VERTICAL);
            genreHeader.setPadding(0, dp(10), 0, dp(5));

            TextView ghTv = new TextView(this);
            ghTv.setText("ESTILOS  (multi-selecao — ex: Suspense + Drama)");
            ghTv.setTextColor(COL_MUTED);
            ghTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            ghTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            genreHeader.addView(ghTv);

            genreHeader.addView(new View(this), new LinearLayout.LayoutParams(dp(16), 1));

            View matchModeChip = makeDrawerFilterChip(
                    cinemaQuery.requireAllGenres ? "Combinacao: Tem TODOS juntos" : "Combinacao: Qualquer marcado",
                    cinemaQuery.requireAllGenres,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            cinemaQuery.requireAllGenres = !cinemaQuery.requireAllGenres;
                            recomputeAndPopulateCinema();
                            rebuildFilterDrawerContents("chip_match_mode");
                        }
                    });
            matchModeChip.setTag("chip_match_mode");
            genreHeader.addView(matchModeChip);
            card.addView(genreHeader);

            LinearLayout gRow1 = new LinearLayout(this);
            gRow1.setOrientation(LinearLayout.HORIZONTAL);
            gRow1.setClipChildren(false);
            gRow1.setClipToPadding(false);

            LinearLayout gRow2 = new LinearLayout(this);
            gRow2.setOrientation(LinearLayout.HORIZONTAL);
            gRow2.setClipChildren(false);
            gRow2.setClipToPadding(false);
            gRow2.setPadding(0, dp(8), 0, 0);

            View allGenresChip = makeDrawerFilterChip("Todos Estilos", cinemaQuery.selectedGenres.isEmpty(), new View.OnClickListener() {
                @Override public void onClick(View v) {
                    cinemaQuery.selectedGenres.clear();
                    refreshCinemaToolbarState();
                    recomputeAndPopulateCinema();
                    rebuildFilterDrawerContents("chip_genre_all");
                }
            });
            allGenresChip.setTag("chip_genre_all");
            gRow1.addView(allGenresChip);

            for (int i = 0; i < CinemaRepository.ALL_GENRES_PT.length; i++) {
                final String g = CinemaRepository.ALL_GENRES_PT[i];
                final boolean sel = cinemaQuery.selectedGenres.contains(g);
                final String tagId = "chip_genre_" + g;
                View chip = makeDrawerFilterChip(sel ? "✓ " + g : g, sel, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (cinemaQuery.selectedGenres.contains(g)) cinemaQuery.selectedGenres.remove(g);
                        else cinemaQuery.selectedGenres.add(g);
                        refreshCinemaToolbarState();
                        recomputeAndPopulateCinema();
                        triggerDeepFilterExpansion();
                        rebuildFilterDrawerContents(tagId);
                    }
                });
                chip.setTag(tagId);
                LinearLayout targetRow = (i < 5) ? gRow1 : gRow2;
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (targetRow.getChildCount() > 0) lp.leftMargin = dp(8);
                targetRow.addView(chip, lp);
            }
            card.addView(gRow1);
            card.addView(gRow2);
        }

        // --- Row 3: Era / Year Range (Multi-Select pills, zero dropdown!) ---
        card.addView(makeDrawerSectionTitle("EPOCA / ANO  (pode marcar varias faixas)"));
        LinearLayout eraRow = new LinearLayout(this);
        eraRow.setOrientation(LinearLayout.HORIZONTAL);
        eraRow.setClipChildren(false);
        eraRow.setClipToPadding(false);

        View allErasChip = makeDrawerFilterChip("Qualquer Ano", cinemaQuery.selectedEras.isEmpty(), new View.OnClickListener() {
            @Override public void onClick(View v) {
                cinemaQuery.selectedEras.clear();
                refreshCinemaToolbarState();
                recomputeAndPopulateCinema();
                rebuildFilterDrawerContents("chip_era_all");
            }
        });
        allErasChip.setTag("chip_era_all");
        eraRow.addView(allErasChip);

        for (final String era : CinemaRepository.ALL_ERAS) {
            final boolean sel = cinemaQuery.selectedEras.contains(era);
            final String tagId = "chip_era_" + era;
            View chip = makeDrawerFilterChip(sel ? "✓ " + era : era, sel, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (cinemaQuery.selectedEras.contains(era)) cinemaQuery.selectedEras.remove(era);
                    else cinemaQuery.selectedEras.add(era);
                    refreshCinemaToolbarState();
                    recomputeAndPopulateCinema();
                    triggerDeepFilterExpansion();
                    rebuildFilterDrawerContents(tagId);
                }
            });
            chip.setTag(tagId);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = dp(8);
            eraRow.addView(chip, lp);
        }
        card.addView(eraRow);

        // --- Row 4: Minimum IMDb Score ---
        card.addView(makeDrawerSectionTitle("NOTA MINIMA IMDb"));
        LinearLayout imdbRow = new LinearLayout(this);
        imdbRow.setOrientation(LinearLayout.HORIZONTAL);
        imdbRow.setClipChildren(false);
        imdbRow.setClipToPadding(false);

        final double[] thresholds = {0.0, 5.0, 6.0, 7.0, 7.5, 8.0, 8.5};
        final String[] tLabels = {"Qualquer Nota", "IMDb ★ 5+", "IMDb ★ 6+", "IMDb ★ 7+", "IMDb ★ 7.5+", "IMDb ★ 8+", "IMDb ★ 8.5+"};
        for (int i = 0; i < thresholds.length; i++) {
            final double val = thresholds[i];
            final String tagId = "chip_imdb_" + i;
            boolean sel = Math.abs(cinemaQuery.minImdb - val) < 0.05;
            View chip = makeDrawerFilterChip(tLabels[i], sel, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    cinemaQuery.minImdb = val;
                    refreshCinemaToolbarState();
                    recomputeAndPopulateCinema();
                    triggerDeepFilterExpansion();
                    rebuildFilterDrawerContents(tagId);
                }
            });
            chip.setTag(tagId);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = dp(8);
            imdbRow.addView(chip, lp);
        }
        card.addView(imdbRow);

        // --- Drawer Footer: Live Result Count + Clear + Apply ---
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setClipChildren(false);
        footer.setClipToPadding(false);
        footer.setPadding(0, dp(12), 0, 0);

        List<CinemaRepository.MediaItem> liveMatches = CinemaRepository.filterCatalog(this, fullCatalog, cinemaQuery);
        TextView applyBtn = makeAppleButton("Ver " + liveMatches.size() + " Titulos Encontrados", true, new View.OnClickListener() {
            @Override public void onClick(View v) { closeFilterDrawer(); }
        });
        applyBtn.setTag("drawer_apply_btn");
        footer.addView(applyBtn);

        TextView clearBtn = makeAppleButton("Limpar Filtros", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cinemaQuery.resetCustomFilters();
                refreshCinemaToolbarState();
                recomputeAndPopulateCinema();
                rebuildFilterDrawerContents(isKidsMode ? "chip_kids_type_0" : "chip_anti_anime");
            }
        });
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.leftMargin = dp(12);
        footer.addView(clearBtn, cLp);

        card.addView(footer);
        filterDrawerContainer.addView(card);

        if (focusTag != null) {
            View target = card.findViewWithTag(focusTag);
            if (target != null) target.requestFocus();
            else if (defaultFirstChip != null) defaultFirstChip.requestFocus();
        }
    }

    private void triggerKidsDeepExpansion() {
        CinemaRepository.fetchDeepForKids(this, new CinemaRepository.CatalogCallback() {
            @Override
            public void onLoaded(List<CinemaRepository.MediaItem> items) {
                if (items != null && !items.isEmpty()) {
                    fullCatalog = items;
                    if (activeTab == TAB_CINEMA && cinemaQuery.categoryMode == CinemaRepository.MODE_KIDS && !isSearchMode) {
                        recomputeAndPopulateCinema();
                        if (isFilterDrawerOpen && filterDrawerContainer != null) {
                            View btn = filterDrawerContainer.findViewWithTag("drawer_apply_btn");
                            if (btn instanceof TextView) {
                                ((TextView) btn).setText("Ver " + displayedCinema.size() + " Titulos Encontrados");
                            }
                        }
                    }
                }
            }

            @Override public void onError(String message) {}
        });
    }

    private void triggerDeepFilterExpansion() {
        CinemaRepository.fetchDeepForFilter(this, cinemaQuery, new CinemaRepository.CatalogCallback() {
            @Override
            public void onLoaded(List<CinemaRepository.MediaItem> items) {
                if (items != null && !items.isEmpty()) {
                    fullCatalog = items;
                    recomputeAndPopulateCinema();
                    // Update the live result counter inside the open filter drawer WITHOUT stealing D-Pad focus!
                    if (isFilterDrawerOpen && filterDrawerContainer != null) {
                        View btn = filterDrawerContainer.findViewWithTag("drawer_apply_btn");
                        if (btn instanceof TextView) {
                            ((TextView) btn).setText("Ver " + displayedCinema.size() + " Titulos Encontrados");
                        }
                    }
                }
            }

            @Override public void onError(String message) {}
        });
    }

    private TextView makeDrawerSectionTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(COL_MUTED);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setPadding(0, dp(10), 0, dp(5));
        return tv;
    }

    private View makeDrawerFilterChip(String label, final boolean selected, View.OnClickListener click) {
        final TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTypeface(Typeface.create("sans-serif-medium", selected ? Typeface.BOLD : Typeface.NORMAL));
        tv.setPadding(dp(13), dp(6), dp(13), dp(6));
        tv.setFocusable(true);
        tv.setClickable(true);

        final GradientDrawable normal = selected
                ? makeRoundedDrawable(COL_ACCENT, COL_WHITE, 1, 999)
                : makeRoundedDrawable(0xFF1E232F, 0x22FFFFFF, 1, 999);
        final GradientDrawable focused = makeRoundedDrawable(COL_WHITE, COL_WHITE, 2, 999);

        tv.setBackground(normal);
        tv.setTextColor(selected ? COL_WHITE : 0xFFC5CCD8);

        tv.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                tv.setBackground(hasFocus ? focused : normal);
                tv.setTextColor(hasFocus ? 0xFF050608 : (selected ? COL_WHITE : 0xFFC5CCD8));
                tv.animate().scaleX(hasFocus ? 1.05f : 1f).scaleY(hasFocus ? 1.05f : 1f).setDuration(95).start();
            }
        });
        tv.setOnClickListener(click);
        return tv;
    }

    private void recomputeAndPopulateCinema() {
        displayedCinema = CinemaRepository.filterCatalog(this, fullCatalog, cinemaQuery);
        populateCinemaGrid();
    }

    private String buildActiveFilterSummaryLine() {
        if (isSearchMode) {
            return "Busca: \"" + activeSearchTerm + "\"   •   " + displayedCinema.size() + " resultados"
                    + (cinemaQuery.excludeAnimationAndAnime ? " (sem desenhos/animes)" : "");
        }
        StringBuilder sb = new StringBuilder();
        if (cinemaQuery.categoryMode == CinemaRepository.MODE_MOVIES) sb.append("Filmes");
        else if (cinemaQuery.categoryMode == CinemaRepository.MODE_SERIES) sb.append("Series");
        else if (cinemaQuery.categoryMode == CinemaRepository.MODE_KIDS) {
            if (cinemaQuery.kidsTypeFilter == CinemaRepository.KIDS_MOVIES) sb.append("Kids • Filmes Infantis");
            else if (cinemaQuery.kidsTypeFilter == CinemaRepository.KIDS_SERIES) sb.append("Kids • Desenhos de Episodios");
            else sb.append("Kids & Familia");
        }

        if (!cinemaQuery.selectedPlatforms.isEmpty()) {
            sb.append("  •  ").append(TextUtils.join(", ", cinemaQuery.selectedPlatforms));
        }
        if (cinemaQuery.categoryMode != CinemaRepository.MODE_KIDS && !cinemaQuery.selectedGenres.isEmpty()) {
            sb.append("  •  ").append(TextUtils.join(cinemaQuery.requireAllGenres ? " + " : ", ", cinemaQuery.selectedGenres));
        }
        if (!cinemaQuery.selectedEras.isEmpty()) {
            sb.append("  •  ").append(TextUtils.join(", ", cinemaQuery.selectedEras));
        }
        if (cinemaQuery.minImdb > 0.01) {
            sb.append("  •  IMDb ★ ").append(String.format(Locale.US, "%.1f+", cinemaQuery.minImdb));
        }
        if (cinemaQuery.categoryMode != CinemaRepository.MODE_KIDS && cinemaQuery.excludeAnimationAndAnime) {
            sb.append("  •  Sem Desenhos/Animes");
        }
        sb.append("   —   ").append(displayedCinema.size()).append(" titulos");
        return sb.toString();
    }

    private void populateCinemaGrid() {
        if (cinemaGridHolder == null) return;
        cinemaGridHolder.removeAllViews();

        // Special view for ♥ Favoritos & Vistos por Ultimo (UniTV)!
        if (!isSearchMode && cinemaQuery.categoryMode == CinemaRepository.MODE_FAVORITES) {
            renderCinemaFavoritesAndHistorySection();
            return;
        }

        // Special view for Intelligent Personalized Recommendations ("Sugestoes")!
        if (!isSearchMode && cinemaQuery.categoryMode == CinemaRepository.MODE_SUGGESTIONS) {
            renderCinemaSuggestionsSection();
            return;
        }

        // Quick inline format bar right at the top of Kids mode (Todos | Filmes | Desenhos de Episodios)!
        if (!isSearchMode && cinemaQuery.categoryMode == CinemaRepository.MODE_KIDS) {
            LinearLayout kidsQuickBar = new LinearLayout(this);
            kidsQuickBar.setOrientation(LinearLayout.HORIZONTAL);
            kidsQuickBar.setGravity(Gravity.CENTER_VERTICAL);
            kidsQuickBar.setClipChildren(false);
            kidsQuickBar.setClipToPadding(false);
            kidsQuickBar.setPadding(dp(2), 0, 0, dp(10));

            TextView kLbl = new TextView(this);
            kLbl.setText("Separar Kids:  ");
            kLbl.setTextColor(COL_MUTED);
            kLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            kidsQuickBar.addView(kLbl);

            String[] kNames = {"Todos", "Filmes Infantis", "Desenhos de Episodios (Series)"};
            for (int ki = 0; ki < kNames.length; ki++) {
                final int kMode = ki;
                boolean sel = (cinemaQuery.kidsTypeFilter == kMode);
                View kPill = makeDrawerFilterChip(sel ? "✓ " + kNames[ki] : kNames[ki], sel, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        cinemaQuery.kidsTypeFilter = kMode;
                        refreshCinemaToolbarState();
                        recomputeAndPopulateCinema();
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (ki > 0) lp.leftMargin = dp(8);
                kidsQuickBar.addView(kPill, lp);
            }
            cinemaGridHolder.addView(kidsQuickBar);
        }

        // Active filter summary + quick clear button when custom filters are active
        LinearLayout summaryBar = new LinearLayout(this);
        summaryBar.setOrientation(LinearLayout.HORIZONTAL);
        summaryBar.setGravity(Gravity.CENTER_VERTICAL);
        summaryBar.setPadding(dp(2), 0, 0, dp(12));

        TextView countTv = new TextView(this);
        countTv.setText(buildActiveFilterSummaryLine());
        countTv.setTextColor(COL_MUTED);
        countTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        summaryBar.addView(countTv);

        if (cinemaQuery.countActiveCustomFilters() > 0 || isSearchMode) {
            View resetChip = makeDrawerFilterChip("Limpar Filtros", false, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    isSearchMode = false;
                    cinemaQuery.resetCustomFilters();
                    refreshCinemaToolbarState();
                    refreshCinemaHeroSpotlight();
                    recomputeAndPopulateCinema();
                }
            });
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.leftMargin = dp(14);
            summaryBar.addView(resetChip, rLp);
        }
        cinemaGridHolder.addView(summaryBar);

        if (displayedCinema.isEmpty()) {
            TextView empty = new TextView(this);
            if (fullCatalog.isEmpty()) {
                empty.setText(cinemaStatusMsg);
            } else {
                empty.setText("Nenhum titulo bate com essa combinacao exata. Experimente reduzir a nota IMDb ou usar 'Qualquer marcado' nos estilos.");
            }
            empty.setTextColor(COL_MUTED);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            empty.setPadding(dp(4), dp(18), 0, 0);
            cinemaGridHolder.addView(empty);
            return;
        }

        cinemaRowsContainer = new LinearLayout(this);
        cinemaRowsContainer.setOrientation(LinearLayout.VERTICAL);
        cinemaRowsContainer.setClipChildren(false);
        cinemaRowsContainer.setClipToPadding(false);
        cinemaGridHolder.addView(cinemaRowsContainer);

        renderedCinemaCount = 0;
        boolean hasActiveFilter = cinemaQuery.countActiveCustomFilters() > 0 || isSearchMode;
        if (hasActiveFilter) {
            // Custom filter searches the ENTIRE deep library (hundreds of matches),
            // rendering first 25 instantly + premeditated +10/+10 scroll so 200+ filtered results stay 60fps!
            appendNextCinemaBatch(Math.min(displayedCinema.size(), 25));
        } else {
            // No filter -> fast 20 initial posters on screen + premeditated +10/+10 background prefetch!
            appendNextCinemaBatch(20);
        }
    }

    private void appendNextCinemaBatch(int batchCount) {
        if (cinemaRowsContainer == null || renderedCinemaCount >= displayedCinema.size()) return;

        int posterH = (col5Width * 3) / 2;
        int endIdx = Math.min(displayedCinema.size(), renderedCinemaCount + batchCount);
        LinearLayout row = null;

        for (int i = renderedCinemaCount; i < endIdx; i++) {
            int colIdx = i % 5;
            final int rowIdx = i / 5;
            if (colIdx == 0 || row == null) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setClipChildren(false);
                row.setClipToPadding(false);
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rLp.bottomMargin = dp(20);
                cinemaRowsContainer.addView(row, rLp);
            }
            View poster = buildPosterTile(displayedCinema.get(i), col5Width, posterH, rowIdx);
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(col5Width, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (colIdx > 0) pLp.leftMargin = gridGap;
            row.addView(poster, pLp);
        }

        renderedCinemaCount = endIdx;
        // Premeditated background image & PT-BR synopsis prefetch!
        CinemaRepository.prefetchPosters(displayedCinema, renderedCinemaCount, renderedCinemaCount + 10);
        SynopsisTranslator.prefetchVisibleItems(this, displayedCinema, Math.min(10, endIdx));
    }

    private void onPosterRowFocused(int focusedRowIdx) {
        // As soon as user passes the first row (focusedRowIdx >= 1) and gets within 3 rows of bottom, append +10 seamlessly!
        int totalRenderedRows = (renderedCinemaCount + 4) / 5;
        if (focusedRowIdx >= 1 && focusedRowIdx >= totalRenderedRows - 3 && renderedCinemaCount < displayedCinema.size()) {
            appendNextCinemaBatch(10);
            // If we don't have full deep catalog yet and user scrolled deep, expand catalog quietly in background
            if (renderedCinemaCount >= displayedCinema.size() - 15 && !CinemaRepository.isFullProvidersLoaded()) {
                refreshCinemaCatalog(true, true);
            }
        }
    }

    private void renderCinemaFavoritesAndHistorySection() {
        List<CinemaRepository.MediaItem> history = CinemaRepository.getRecentlyWatched(this);
        List<CinemaRepository.MediaItem> favs = CinemaRepository.getFavorites(this);
        String unitvPkg = findUnitvInstalledPkg();

        // 1. Vistos por Ultimo (Integrado com aberturas na UniTV)
        LinearLayout histHeader = new LinearLayout(this);
        histHeader.setOrientation(LinearLayout.HORIZONTAL);
        histHeader.setGravity(Gravity.CENTER_VERTICAL);
        histHeader.setPadding(dp(2), dp(2), 0, dp(10));

        TextView hTitle = new TextView(this);
        hTitle.setText("Vistos por Ultimo  •  " + (unitvPkg != null ? "Integrado com UniTV instalada" : "Historico de reproducao"));
        hTitle.setTextColor(COL_WHITE);
        hTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        hTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        histHeader.addView(hTitle);

        if (!history.isEmpty()) {
            View clearHist = makeDrawerFilterChip("Limpar Historico", false, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    CinemaRepository.clearRecentlyWatched(MainActivity.this);
                    populateCinemaGrid();
                }
            });
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cLp.leftMargin = dp(14);
            histHeader.addView(clearHist, cLp);
        }
        cinemaGridHolder.addView(histHeader);

        if (history.isEmpty()) {
            TextView hEmpty = new TextView(this);
            hEmpty.setText("Sempre que voce clicar em 'Assistir na UniTV' em um filme ou serie, ele fica salvo aqui para voce continuar de onde parou.");
            hEmpty.setTextColor(COL_MUTED);
            hEmpty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            hEmpty.setPadding(dp(2), 0, 0, dp(22));
            cinemaGridHolder.addView(hEmpty);
        } else {
            appendPosterFiveColGrid(cinemaGridHolder, history);
        }

        // 2. Meus Favoritos Salvos (♥)
        TextView fTitle = new TextView(this);
        fTitle.setText("Meus Favoritos Salvos (" + favs.size() + ")  •  segure OK em qualquer poster para favoritar");
        fTitle.setTextColor(COL_WHITE);
        fTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        fTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        fTitle.setPadding(dp(2), dp(10), 0, dp(10));
        cinemaGridHolder.addView(fTitle);

        if (favs.isEmpty()) {
            TextView fEmpty = new TextView(this);
            fEmpty.setText("Nenhum filme ou serie favoritado ainda. Abra qualquer titulo e clique em 'Favoritar' (ou segure OK no poster).");
            fEmpty.setTextColor(COL_MUTED);
            fEmpty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            fEmpty.setPadding(dp(2), 0, 0, dp(18));
            cinemaGridHolder.addView(fEmpty);
        } else {
            appendPosterFiveColGrid(cinemaGridHolder, favs);
        }
        SynopsisTranslator.prefetchVisibleItems(this, history, 6);
        SynopsisTranslator.prefetchVisibleItems(this, favs, 6);
    }

    // =========================================================================
    // GOLD VIP EDITORIAL RECOMMENDATIONS VIEW ("✦ Sugestoes") — Widescreen Bento Cinema!
    // =========================================================================
    private void renderCinemaSuggestionsSection() {
        if (cinemaGridHolder == null) return;
        final int seq = ++suggestionsRenderSeq;

        RecommendationEngine.ProfileAnalysis cached = RecommendationEngine.getLastCachedAnalysis();
        if (cached != null && !cached.shelves.isEmpty()) {
            populateSuggestionsUi(cached);
        } else {
            cinemaGridHolder.removeAllViews();
            TextView loadingTv = new TextView(this);
            loadingTv.setText("Montando sua curadoria Gold personalizada...");
            loadingTv.setTextColor(COL_GOLD_BRIGHT);
            loadingTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            loadingTv.setPadding(dp(4), dp(16), 0, 0);
            cinemaGridHolder.addView(loadingTv);
        }

        RecommendationEngine.buildRecommendationsAsync(this, fullCatalog, cinemaQuery.excludeAnimationAndAnime,
                new RecommendationEngine.AnalysisCallback() {
                    @Override
                    public void onReady(final RecommendationEngine.ProfileAnalysis analysis) {
                        if (seq != suggestionsRenderSeq
                                || activeTab != TAB_CINEMA
                                || cinemaQuery.categoryMode != CinemaRepository.MODE_SUGGESTIONS
                                || isSearchMode
                                || cinemaGridHolder == null) {
                            return;
                        }
                        populateSuggestionsUi(analysis);

                        if (!deepSuggestionsExpandedOnce) {
                            deepSuggestionsExpandedOnce = true;
                            CinemaRepository.fetchDeepForProfileGenres(MainActivity.this, analysis.topGenresForExpansion,
                                    new CinemaRepository.CatalogCallback() {
                                        @Override
                                        public void onLoaded(List<CinemaRepository.MediaItem> items) {
                                            if (items != null && !items.isEmpty()) {
                                                fullCatalog = items;
                                                if (activeTab == TAB_CINEMA
                                                        && cinemaQuery.categoryMode == CinemaRepository.MODE_SUGGESTIONS
                                                        && !isSearchMode
                                                        && mainPageScroll != null
                                                        && mainPageScroll.getScrollY() < dp(80)) {
                                                    renderCinemaSuggestionsSection();
                                                }
                                            }
                                        }

                                        @Override public void onError(String message) {}
                                    });
                        }
                    }
                });
    }

    private void populateSuggestionsUi(final RecommendationEngine.ProfileAnalysis analysis) {
        if (cinemaGridHolder == null) return;
        cinemaGridHolder.removeAllViews();

        // 1. Gold VIP Taste DNA Ribbon
        LinearLayout profileCard = new LinearLayout(this);
        profileCard.setOrientation(LinearLayout.HORIZONTAL);
        profileCard.setGravity(Gravity.CENTER_VERTICAL);
        profileCard.setClipChildren(false);
        profileCard.setClipToPadding(false);
        profileCard.setPadding(dp(18), dp(12), dp(18), dp(12));
        GradientDrawable dnaBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF1A1508, 0xFF13161F, 0xFF11141B}
        );
        dnaBg.setCornerRadius(dp(16));
        dnaBg.setStroke(dp(1), 0x52FFD86B);
        profileCard.setBackground(dnaBg);

        FrameLayout crestBox = new FrameLayout(this);
        crestBox.setBackground(makeRoundedDrawable(0x28F5B700, 0x55FFD86B, 1, 12));
        ImageView crestIv = new ImageView(this);
        crestIv.setImageDrawable(VectorIcons.create(VectorIcons.SPARKLE, dp(18), COL_GOLD_BRIGHT));
        crestBox.addView(crestIv, new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(dp(38), dp(38));
        cbLp.rightMargin = dp(14);
        profileCard.addView(crestBox, cbLp);

        LinearLayout pInfo = new LinearLayout(this);
        pInfo.setOrientation(LinearLayout.VERTICAL);

        TextView pHead = new TextView(this);
        pHead.setText("CURADORIA GOLD  •  " + analysis.headlinePt);
        pHead.setTextColor(COL_WHITE);
        pHead.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        pHead.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        pInfo.addView(pHead);

        if (!analysis.dnaSummaryPt.isEmpty()) {
            TextView pDna = new TextView(this);
            pDna.setText(analysis.dnaSummaryPt);
            pDna.setTextColor(COL_GOLD_BRIGHT);
            pDna.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            pDna.setSingleLine(true);
            pDna.setEllipsize(TextUtils.TruncateAt.END);
            pDna.setPadding(0, dp(2), 0, 0);
            pInfo.addView(pDna);
        }

        profileCard.addView(pInfo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        View recalcBtn = makeDrawerFilterChip("Recalcular", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                deepSuggestionsExpandedOnce = false;
                Toast.makeText(MainActivity.this, "Atualizando curadoria para seu perfil...", Toast.LENGTH_SHORT).show();
                renderCinemaSuggestionsSection();
            }
        });
        LinearLayout.LayoutParams rbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rbLp.leftMargin = dp(14);
        profileCard.addView(recalcBtn, rbLp);

        LinearLayout.LayoutParams pcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pcLp.bottomMargin = dp(16);
        cinemaGridHolder.addView(profileCard, pcLp);

        if (analysis.shelves.isEmpty()) {
            TextView loadingTv = new TextView(this);
            loadingTv.setText("Analisando tematicas, sinopses e notas IMDb para montar sua vitrine personalizada...");
            loadingTv.setTextColor(COL_GOLD_BRIGHT);
            loadingTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            loadingTv.setPadding(dp(4), dp(12), 0, 0);
            cinemaGridHolder.addView(loadingTv);
            return;
        }

        // Gather global top-3 showcase picks across shelves so the top feels like a luxury editorial Bento layout!
        List<RecommendationEngine.ScoredRecommendation> vipTop = new ArrayList<RecommendationEngine.ScoredRecommendation>();
        java.util.Set<String> featuredIds = new java.util.HashSet<String>();
        for (RecommendationEngine.RecommendationShelf s : analysis.shelves) {
            for (RecommendationEngine.ScoredRecommendation r : s.items) {
                if (vipTop.size() >= 3) break;
                String k = r.item.id + "_" + r.item.title;
                if (featuredIds.add(k)) {
                    vipTop.add(r);
                }
            }
            if (vipTop.size() >= 3) break;
        }

        List<CinemaRepository.MediaItem> toPrefetchPt = new ArrayList<CinemaRepository.MediaItem>();
        for (RecommendationEngine.ScoredRecommendation v : vipTop) toPrefetchPt.add(v.item);

        // 2. HERO SHOWCASE #1 — Full-Width Panoramic 16:9 Cinema Banner (848dp x 244dp)
        if (!vipTop.isEmpty()) {
            View top1Hero = buildGoldTop1Billboard(vipTop.get(0));
            LinearLayout.LayoutParams h1Lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(244));
            h1Lp.bottomMargin = dp(16);
            cinemaGridHolder.addView(top1Hero, h1Lp);
        }

        // 3. DUAL PANORAMIC BENTO ROW — Picks #2 and #3 Side-by-Side (2 Large 16:9 Cards, 416dp x 216dp each!)
        if (vipTop.size() >= 3) {
            int col2W = (usableW - gridGap) / 2;
            int col2H = dp(216);
            LinearLayout duoRow = new LinearLayout(this);
            duoRow.setOrientation(LinearLayout.HORIZONTAL);
            duoRow.setClipChildren(false);
            duoRow.setClipToPadding(false);

            View card2 = buildWideEditorialSuggestionCard(vipTop.get(1), col2W, col2H, true, "DESTAQUE #2");
            duoRow.addView(card2, new LinearLayout.LayoutParams(col2W, col2H));

            View card3 = buildWideEditorialSuggestionCard(vipTop.get(2), col2W, col2H, true, "DESTAQUE #3");
            LinearLayout.LayoutParams c3Lp = new LinearLayout.LayoutParams(col2W, col2H);
            c3Lp.leftMargin = gridGap;
            duoRow.addView(card3, c3Lp);

            LinearLayout.LayoutParams drLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            drLp.bottomMargin = dp(22);
            cinemaGridHolder.addView(duoRow, drLp);
        }

        // 4. THEMATIC CURATED SHELVES — 3-Column Panoramic Widescreen 16:9 Cards (Zero CD-case small posters!)
        int col3W = (usableW - gridGap * 2) / 3;
        int col3H = dp(164);

        for (RecommendationEngine.RecommendationShelf shelf : analysis.shelves) {
            List<RecommendationEngine.ScoredRecommendation> shelfFiltered = new ArrayList<RecommendationEngine.ScoredRecommendation>();
            for (RecommendationEngine.ScoredRecommendation r : shelf.items) {
                if (!featuredIds.contains(r.item.id + "_" + r.item.title)) {
                    shelfFiltered.add(r);
                }
            }
            if (shelfFiltered.isEmpty()) continue;

            LinearLayout headerRow = new LinearLayout(this);
            headerRow.setOrientation(LinearLayout.HORIZONTAL);
            headerRow.setGravity(Gravity.CENTER_VERTICAL);
            headerRow.setPadding(dp(2), dp(4), 0, dp(2));

            ImageView spIc = new ImageView(this);
            spIc.setImageDrawable(VectorIcons.create(VectorIcons.SPARKLE, dp(14), COL_GOLD_BRIGHT));
            LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(dp(14), dp(14));
            spLp.rightMargin = dp(7);
            headerRow.addView(spIc, spLp);

            TextView sTitle = new TextView(this);
            sTitle.setText(shelf.title);
            sTitle.setTextColor(COL_WHITE);
            sTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            sTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            headerRow.addView(sTitle);
            cinemaGridHolder.addView(headerRow);

            TextView sSub = new TextView(this);
            sSub.setText(shelf.subtitle);
            sSub.setTextColor(COL_MUTED);
            sSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            sSub.setPadding(dp(23), 0, 0, dp(10));
            cinemaGridHolder.addView(sSub);

            LinearLayout row = null;
            int lim = Math.min(shelfFiltered.size(), 9);
            for (int i = 0; i < lim; i++) {
                int colIdx = i % 3;
                if (colIdx == 0) {
                    row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setClipChildren(false);
                    row.setClipToPadding(false);
                    LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    rLp.bottomMargin = dp(16);
                    cinemaGridHolder.addView(row, rLp);
                }
                RecommendationEngine.ScoredRecommendation rec = shelfFiltered.get(i);
                if (toPrefetchPt.size() < 14) toPrefetchPt.add(rec.item);
                View wideCard = buildWideEditorialSuggestionCard(rec, col3W, col3H, false, null);
                LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(col3W, col3H);
                if (colIdx > 0) pLp.leftMargin = gridGap;
                row.addView(wideCard, pLp);
            }
        }

        SynopsisTranslator.prefetchVisibleItems(this, toPrefetchPt, 12);
    }

    private View buildGoldTop1Billboard(final RecommendationEngine.ScoredRecommendation rec) {
        final CinemaRepository.MediaItem item = rec.item;

        FrameLayout outer = new FrameLayout(this);
        outer.setClipChildren(false);
        outer.setClipToPadding(false);

        FrameLayout clipped = new FrameLayout(this);
        clipped.setBackground(makeRoundedDrawable(0xFF0E1016, 0x66FFD86B, 1, 22));
        clipRounded(clipped, 22);

        // Right-side 16:9 HD movie/series scene backdrop
        final ImageView sceneIv = new ImageView(this);
        sceneIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        sceneIv.setAlpha(0.92f);
        FrameLayout.LayoutParams scLp = new FrameLayout.LayoutParams(
                (int) (usableW * 0.64f), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.RIGHT);
        clipped.addView(sceneIv, scLp);

        // Optional crisp mini-poster fallback holder (only visible if backdrop fallback returns a vertical poster)
        final ImageView fallbackPosterIv = new ImageView(this);
        fallbackPosterIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        fallbackPosterIv.setVisibility(View.GONE);

        CinemaRepository.loadWideBackdrop(item, true, new CinemaRepository.ImageCallback() {
            @Override
            public void onBitmap(Bitmap bmp) {
                if (bmp == null) return;
                if (bmp.getWidth() >= bmp.getHeight()) {
                    sceneIv.setAlpha(0.94f);
                    sceneIv.setImageBitmap(bmp);
                } else {
                    sceneIv.setAlpha(0.28f);
                    sceneIv.setImageBitmap(bmp);
                    fallbackPosterIv.setImageBitmap(bmp);
                    fallbackPosterIv.setVisibility(View.VISIBLE);
                }
            }
        });

        // Smooth left-to-right obsidian cinema scrim
        View scrim = new View(this);
        scrim.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF0B0D12, 0xFA0B0D12, 0xCC0B0D12, 0x220B0D12}
        ));
        clipped.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        FrameLayout.LayoutParams fpLp = new FrameLayout.LayoutParams(dp(122), dp(184), Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        fpLp.rightMargin = dp(28);
        clipped.addView(fallbackPosterIv, fpLp);
        clipRounded(fallbackPosterIv, 12);

        outer.addView(clipped, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Left Editorial Content + Direct Action Buttons
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_VERTICAL);
        content.setClipChildren(false);
        content.setClipToPadding(false);
        content.setPadding(dp(28), dp(20), dp(28), dp(20));

        LinearLayout badgeRow = new LinearLayout(this);
        badgeRow.setOrientation(LinearLayout.HORIZONTAL);
        badgeRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView goldPill = new TextView(this);
        goldPill.setText("ESCOLHA Nº 1  •  " + rec.affinityPercent + "% COMPATIVEL");
        goldPill.setTextColor(COL_GOLD_INK);
        goldPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        goldPill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        goldPill.setPadding(dp(10), dp(4), dp(10), dp(4));
        GradientDrawable gpBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFFFFE57F, 0xFFF5B700}
        );
        gpBg.setCornerRadius(dp(999));
        goldPill.setBackground(gpBg);
        badgeRow.addView(goldPill);

        StringBuilder metaRight = new StringBuilder("   ");
        if (!item.imdbText.isEmpty()) metaRight.append("IMDb ★ ").append(item.imdbText).append("   •   ");
        metaRight.append(item.isSeries ? "SERIE" : "FILME");
        if (!item.year.isEmpty()) metaRight.append(" • ").append(item.year);
        String plat = item.getPrimaryPlatform();
        if (!plat.isEmpty() && !plat.equals(CinemaRepository.PLAT_CINEMA)) {
            metaRight.append(" • ").append(plat.toUpperCase(Locale.US));
        }

        TextView metaTv = new TextView(this);
        metaTv.setText(metaRight.toString());
        metaTv.setTextColor(COL_GOLD_BRIGHT);
        metaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        metaTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        badgeRow.addView(metaTv);
        content.addView(badgeRow);

        TextView titleTv = new TextView(this);
        titleTv.setText(item.title);
        titleTv.setTextColor(COL_WHITE);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleTv.setSingleLine(true);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        titleTv.setPadding(0, dp(5), 0, dp(2));
        content.addView(titleTv);

        TextView whyTv = new TextView(this);
        whyTv.setText(rec.fullWhyPt);
        whyTv.setTextColor(0xFFFDE68A);
        whyTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        whyTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        whyTv.setSingleLine(true);
        whyTv.setEllipsize(TextUtils.TruncateAt.END);
        content.addView(whyTv);

        final TextView synTv = new TextView(this);
        synTv.setTextColor(0xFFC4CCD8);
        synTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        synTv.setMaxLines(2);
        synTv.setEllipsize(TextUtils.TruncateAt.END);
        synTv.setPadding(0, dp(5), 0, dp(12));
        String ptCached = SynopsisTranslator.getInstantPortugueseOrNull(this, item);
        if (ptCached != null && !ptCached.isEmpty()) {
            synTv.setText(ptCached);
        } else if (!item.summary.isEmpty()) {
            synTv.setText("Traduzindo sinopse...");
            SynopsisTranslator.translateAsync(this, item, new SynopsisTranslator.Callback() {
                @Override public void onTranslated(String ptText) { synTv.setText(ptText); }
            });
        } else {
            synTv.setText("Selecionado especialmente para o seu perfil cinematografico.");
        }
        content.addView(synTv);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setClipChildren(false);
        btns.setClipToPadding(false);

        boolean fast = UnitvAutoNavigator.hasFastResumeRoute(this, item);
        btns.addView(makeGoldVipButton(fast ? "Continuar na UniTV" : "Assistir na UniTV", new View.OnClickListener() {
            @Override public void onClick(View v) { openItemInUnitv(item); }
        }));

        TextView detBtn = makeAppleButton("Ver Detalhes", false, new View.OnClickListener() {
            @Override public void onClick(View v) { showRichMovieModal(item); }
        });
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dLp.leftMargin = dp(10);
        btns.addView(detBtn, dLp);

        content.addView(btns);
        outer.addView(content, new FrameLayout.LayoutParams(
                (int) (usableW * 0.62f), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.LEFT));
        return outer;
    }

    private TextView makeGoldVipButton(String text, View.OnClickListener listener) {
        final TextView btn = new TextView(this);
        btn.setText(text);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        btn.setPadding(dp(20), dp(9), dp(20), dp(9));
        btn.setFocusable(true);
        btn.setClickable(true);

        final GradientDrawable normal = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFFFFE27A, 0xFFF5B700}
        );
        normal.setCornerRadius(dp(999));

        final GradientDrawable focused = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFFFFF8CC, 0xFFFFDF73}
        );
        focused.setCornerRadius(dp(999));
        focused.setStroke(dp(2), COL_WHITE);

        btn.setBackground(normal);
        btn.setTextColor(COL_GOLD_INK);
        btn.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                btn.setBackground(hasFocus ? focused : normal);
                btn.animate().scaleX(hasFocus ? 1.05f : 1f).scaleY(hasFocus ? 1.05f : 1f).setDuration(105).start();
            }
        });
        if (listener != null) btn.setOnClickListener(listener);
        return btn;
    }

    /**
     * Modern 16:9 Widescreen Editorial Card (used in 2-col Featured Duo & 3-col Panoramic Shelves):
     * Full-bleed movie scene photography, internal bottom obsidian gradient scrim, overlaid typography,
     * and gleaming gold focus ring!
     */
    private View buildWideEditorialSuggestionCard(final RecommendationEngine.ScoredRecommendation rec,
                                                  int wPx, int hPx, final boolean isLargeDuo, String rankPrefix) {
        final CinemaRepository.MediaItem item = rec.item;

        final FrameLayout card = new FrameLayout(this);
        card.setFocusable(true);
        card.setClickable(true);
        card.setBackground(makeRoundedDrawable(0xFF12151E, 0x26FFD86B, 1, isLargeDuo ? 18 : 15));
        clipRounded(card, isLargeDuo ? 18 : 15);

        final ImageView bgIv = new ImageView(this);
        bgIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        card.addView(bgIv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final ImageView portraitInsetIv = new ImageView(this);
        portraitInsetIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        portraitInsetIv.setVisibility(View.GONE);

        CinemaRepository.loadWideBackdrop(item, isLargeDuo, new CinemaRepository.ImageCallback() {
            @Override
            public void onBitmap(Bitmap bmp) {
                if (bmp == null) return;
                if (bmp.getWidth() >= bmp.getHeight()) {
                    bgIv.setAlpha(1.0f);
                    bgIv.setImageBitmap(bmp);
                } else {
                    // Graceful editorial fallback if title only has a vertical poster (never crops heads!)
                    bgIv.setAlpha(0.26f);
                    bgIv.setImageBitmap(bmp);
                    portraitInsetIv.setImageBitmap(bmp);
                    portraitInsetIv.setVisibility(View.VISIBLE);
                }
            }
        });

        // Bottom-heavy cinematic vignette inside the widescreen card
        View scrim = new View(this);
        scrim.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x26050608, 0x6606080C, 0xEB07090E, 0xFA06070B}
        ));
        card.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        int insetH = (int) (hPx * 0.74f);
        int insetW = (insetH * 2) / 3;
        FrameLayout.LayoutParams inLp = new FrameLayout.LayoutParams(insetW, insetH, Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        inLp.rightMargin = dp(12);
        card.addView(portraitInsetIv, inLp);
        clipRounded(portraitInsetIv, 8);

        // Top-Left Gold Match Pill
        TextView mBadge = new TextView(this);
        String badgeLbl = (rankPrefix != null ? rankPrefix + " • " : "") + rec.affinityPercent + "%";
        if (isLargeDuo) badgeLbl += " PRO SEU GOSTO";
        mBadge.setText(badgeLbl);
        mBadge.setTextColor(COL_GOLD_BRIGHT);
        mBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, isLargeDuo ? 10.5f : 10f);
        mBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        mBadge.setPadding(dp(9), dp(3), dp(9), dp(3));
        mBadge.setBackground(makeRoundedDrawable(0xE6191304, 0x88FFD86B, 1, 999));
        FrameLayout.LayoutParams mbLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT);
        mbLp.setMargins(dp(10), dp(10), 0, 0);
        card.addView(mBadge, mbLp);

        // Top-Right IMDb Score Badge
        if (!item.imdbText.isEmpty()) {
            TextView rBadge = new TextView(this);
            rBadge.setText("★ " + item.imdbText);
            rBadge.setTextColor(COL_IMDB_GOLD);
            rBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, isLargeDuo ? 10.5f : 10f);
            rBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            rBadge.setPadding(dp(8), dp(3), dp(8), dp(3));
            rBadge.setBackground(makeRoundedDrawable(0xE608090D, 0x55F5C518, 1, 999));
            FrameLayout.LayoutParams rbLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT);
            rbLp.setMargins(0, dp(10), dp(10), 0);
            card.addView(rBadge, rbLp);
        }

        // Bottom Internal Typography Block
        LinearLayout bottomInfo = new LinearLayout(this);
        bottomInfo.setOrientation(LinearLayout.VERTICAL);
        int padH = isLargeDuo ? dp(16) : dp(12);
        int padB = isLargeDuo ? dp(14) : dp(11);
        bottomInfo.setPadding(padH, dp(8), padH, padB);

        String themeTag = !rec.shortThemeTag.isEmpty() ? rec.shortThemeTag : item.genreDisplay;
        StringBuilder eyebrow = new StringBuilder();
        eyebrow.append(item.isSeries ? "SERIE" : "FILME");
        if (!item.year.isEmpty()) eyebrow.append(" • ").append(item.year);
        String plat = item.getPrimaryPlatform();
        if (!plat.isEmpty() && !plat.equals(CinemaRepository.PLAT_CINEMA)) {
            eyebrow.append(" • ").append(plat);
        }
        eyebrow.append("  •  ").append(themeTag);

        TextView ebTv = new TextView(this);
        ebTv.setText(eyebrow.toString());
        ebTv.setTextColor(COL_GOLD_BRIGHT);
        ebTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, isLargeDuo ? 10.5f : 9.8f);
        ebTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        ebTv.setSingleLine(true);
        ebTv.setEllipsize(TextUtils.TruncateAt.END);
        bottomInfo.addView(ebTv);

        final TextView titleTv = new TextView(this);
        titleTv.setText(item.title);
        titleTv.setTextColor(COL_WHITE);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, isLargeDuo ? 18f : 14f);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleTv.setSingleLine(true);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        titleTv.setPadding(0, dp(1), 0, isLargeDuo ? dp(2) : 0);
        bottomInfo.addView(titleTv);

        if (isLargeDuo && !rec.fullWhyPt.isEmpty()) {
            TextView whyLine = new TextView(this);
            whyLine.setText(rec.fullWhyPt);
            whyLine.setTextColor(0xFFD5DCE6);
            whyLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            whyLine.setSingleLine(true);
            whyLine.setEllipsize(TextUtils.TruncateAt.END);
            bottomInfo.addView(whyLine);
        }

        card.addView(bottomInfo, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        // Gleaming Gold Focus Ring
        final View goldRing = new View(this);
        goldRing.setBackground(makeRoundedDrawable(0x00000000, COL_GOLD_BRIGHT, 3, isLargeDuo ? 18 : 15));
        goldRing.setAlpha(0f);
        card.addView(goldRing, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        card.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                float sc = isLargeDuo ? 1.028f : 1.04f;
                v.animate().scaleX(hasFocus ? sc : 1f).scaleY(hasFocus ? sc : 1f).setDuration(115).start();
                goldRing.animate().alpha(hasFocus ? 1f : 0f).setDuration(115).start();
                titleTv.setTextColor(hasFocus ? COL_GOLD_BRIGHT : COL_WHITE);
                if (Build.VERSION.SDK_INT >= 21) v.setElevation(hasFocus ? dp(14) : 0f);
            }
        });
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showRichMovieModal(item); }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                boolean added = CinemaRepository.toggleFavorite(MainActivity.this, item);
                Toast.makeText(MainActivity.this, added ? "♥ Salvo nos Favoritos!" : "Removido dos Favoritos", Toast.LENGTH_SHORT).show();
                populateCinemaGrid();
                return true;
            }
        });

        return card;
    }

    private void appendPosterFiveColGrid(LinearLayout parent, List<CinemaRepository.MediaItem> list) {
        int posterH = (col5Width * 3) / 2;
        LinearLayout row = null;
        int maxRender = Math.min(list.size(), 60);
        for (int i = 0; i < maxRender; i++) {
            int colIdx = i % 5;
            if (colIdx == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setClipChildren(false);
                row.setClipToPadding(false);
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rLp.bottomMargin = dp(20);
                parent.addView(row, rLp);
            }
            View poster = buildPosterTile(list.get(i), col5Width, posterH, -1);
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(col5Width, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (colIdx > 0) pLp.leftMargin = gridGap;
            row.addView(poster, pLp);
        }
    }

    private View buildPosterTile(final CinemaRepository.MediaItem item, int wPx, int hPx, final int paginatedRowIdx) {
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

        // Top-Left Streaming Platform Badge (Apple TV+, Netflix, Prime Video, Max, Disney+)
        String plat = item.getPrimaryPlatform();
        if (!plat.isEmpty() && !plat.equals(CinemaRepository.PLAT_CINEMA)) {
            TextView pBadge = new TextView(this);
            pBadge.setText(plat);
            pBadge.setTextColor(COL_WHITE);
            pBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
            pBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            pBadge.setPadding(dp(7), dp(3), dp(7), dp(3));
            pBadge.setBackground(makeRoundedDrawable(0xD80A0C12, 0x33FFFFFF, 1, 999));
            FrameLayout.LayoutParams pbLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT);
            pbLp.setMargins(dp(7), dp(7), 0, 0);
            frame.addView(pBadge, pbLp);
        }

        // Top-Right Real IMDb Rating Badge (Gold ★ 8.2)
        if (!item.imdbText.isEmpty()) {
            TextView rBadge = new TextView(this);
            rBadge.setText("★ " + item.imdbText);
            rBadge.setTextColor(COL_IMDB_GOLD);
            rBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            rBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            rBadge.setPadding(dp(7), dp(3), dp(7), dp(3));
            rBadge.setBackground(makeRoundedDrawable(0xE008090D, 0x40F5C518, 1, 999));
            FrameLayout.LayoutParams rbLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT);
            rbLp.setMargins(0, dp(7), dp(7), 0);
            frame.addView(rBadge, rbLp);
        }

        // Bottom-Right Favorite Heart Indicator
        if (CinemaRepository.isFavorite(this, item.id)) {
            FrameLayout hDot = new FrameLayout(this);
            hDot.setBackground(makeRoundedDrawable(0xD810131A, 0, 0, 999));
            ImageView hIv = new ImageView(this);
            hIv.setImageDrawable(VectorIcons.create(VectorIcons.HEART_FILLED, dp(13), COL_HEART_RED));
            hDot.addView(hIv, new FrameLayout.LayoutParams(dp(13), dp(13), Gravity.CENTER));
            FrameLayout.LayoutParams hLp = new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.BOTTOM | Gravity.RIGHT);
            hLp.setMargins(0, 0, dp(7), dp(7));
            frame.addView(hDot, hLp);
        }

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
        sub.setText((item.year.isEmpty() ? "" : item.year + " • ") + item.genreDisplay);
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
                if (hasFocus && paginatedRowIdx >= 0) {
                    onPosterRowFocused(paginatedRowIdx);
                }
            }
        });
        frame.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showRichMovieModal(item); }
        });
        frame.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                boolean added = CinemaRepository.toggleFavorite(MainActivity.this, item);
                Toast.makeText(MainActivity.this, added ? "♥ Salvo nos Favoritos!" : "Removido dos Favoritos", Toast.LENGTH_SHORT).show();
                populateCinemaGrid();
                return true;
            }
        });
        return wrap;
    }

    // =========================================================================
    // RICH APPLE TV MOVIE / SERIES DETAIL MODAL
    // =========================================================================
    private void showRichMovieModal(final CinemaRepository.MediaItem item) {
        dismissModalOverlay();
        final View previousFocus = getCurrentFocus();

        FrameLayout backdrop = new FrameLayout(this);
        backdrop.setBackgroundColor(0xDE040508);
        backdrop.setClickable(true);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setClipChildren(false);
        card.setClipToPadding(false);
        card.setPadding(dp(28), dp(26), dp(30), dp(26));
        card.setBackground(makeRoundedDrawable(COL_DRAWER_BG, 0x2EFFFFFF, 1, 22));

        // Left High-Res Poster
        FrameLayout posterBox = new FrameLayout(this);
        posterBox.setBackground(makeRoundedDrawable(COL_SURFACE, 0x22FFFFFF, 1, 14));
        clipRounded(posterBox, 14);
        final ImageView pIv = new ImageView(this);
        pIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        posterBox.addView(pIv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        CinemaRepository.loadPoster(item.posterUrl, new CinemaRepository.ImageCallback() {
            @Override public void onBitmap(Bitmap bmp) { pIv.setImageBitmap(bmp); }
        });
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(dp(186), dp(278));
        pLp.rightMargin = dp(26);
        card.addView(posterBox, pLp);

        // Right Metadata & Actions
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setClipChildren(false);
        info.setClipToPadding(false);

        StringBuilder eyebrow = new StringBuilder();
        eyebrow.append(item.isSeries ? "SERIE" : "FILME");
        if (!item.platforms.isEmpty()) eyebrow.append("  •  ").append(TextUtils.join(" / ", item.platforms).toUpperCase(Locale.US));
        if (!item.year.isEmpty()) eyebrow.append("  •  ").append(item.year);

        TextView ebTv = new TextView(this);
        ebTv.setText(eyebrow.toString());
        ebTv.setTextColor(COL_ACCENT);
        ebTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        ebTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        info.addView(ebTv);

        TextView titleTv = new TextView(this);
        titleTv.setText(item.title);
        titleTv.setTextColor(COL_WHITE);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 25);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleTv.setMaxLines(2);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        titleTv.setPadding(0, dp(4), 0, dp(6));
        info.addView(titleTv);

        StringBuilder meta2 = new StringBuilder();
        if (!item.imdbText.isEmpty()) meta2.append("IMDb ★ ").append(item.imdbText).append("    •    ");
        meta2.append(item.genresPt.isEmpty() ? item.genreDisplay : TextUtils.join(", ", item.genresPt));
        if (!item.creator.isEmpty()) meta2.append("    •    ").append(item.creator);

        TextView m2Tv = new TextView(this);
        m2Tv.setText(meta2.toString());
        m2Tv.setTextColor(!item.imdbText.isEmpty() ? COL_IMDB_GOLD : COL_MUTED);
        m2Tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        m2Tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        info.addView(m2Tv);

        // Deep Recommendation Explanation Banner (Gold VIP signature when opened from Sugestoes!)
        RecommendationEngine.ScoredRecommendation recInfo = RecommendationEngine.getExplanationFor(item);
        if (recInfo != null && !recInfo.fullWhyPt.isEmpty()) {
            LinearLayout whyBox = new LinearLayout(this);
            whyBox.setOrientation(LinearLayout.HORIZONTAL);
            whyBox.setGravity(Gravity.CENTER_VERTICAL);
            whyBox.setPadding(dp(10), dp(5), dp(12), dp(5));
            whyBox.setBackground(makeRoundedDrawable(0x22F5B700, 0x55FFD86B, 1, 10));

            ImageView spIv = new ImageView(this);
            spIv.setImageDrawable(VectorIcons.create(VectorIcons.SPARKLE, dp(13), COL_GOLD_BRIGHT));
            LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(dp(13), dp(13));
            spLp.rightMargin = dp(7);
            whyBox.addView(spIv, spLp);

            TextView whyTv = new TextView(this);
            whyTv.setText(recInfo.affinityPercent + "% compativel  •  " + recInfo.fullWhyPt);
            whyTv.setTextColor(COL_GOLD_BRIGHT);
            whyTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            whyTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            whyBox.addView(whyTv);

            LinearLayout.LayoutParams wbLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            wbLp.topMargin = dp(8);
            info.addView(whyBox, wbLp);
        }

        final TextView descTv = new TextView(this);
        if (item.summary.isEmpty()) {
            descTv.setText("Clique no botao abaixo para abrir direto na UniTV.");
        } else {
            String ptInstant = SynopsisTranslator.getInstantPortugueseOrNull(this, item);
            if (ptInstant != null) {
                descTv.setText(ptInstant);
            } else {
                descTv.setText("Traduzindo sinopse para portugues...");
                SynopsisTranslator.translateAsync(this, item, new SynopsisTranslator.Callback() {
                    @Override
                    public void onTranslated(String ptText) {
                        descTv.setText(ptText);
                    }
                });
            }
        }
        descTv.setTextColor(0xFFC0C7D4);
        descTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        descTv.setMaxLines(5);
        descTv.setEllipsize(TextUtils.TruncateAt.END);
        descTv.setPadding(0, dp(10), 0, dp(18));
        info.addView(descTv);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setClipChildren(false);
        btns.setClipToPadding(false);

        boolean hasFastResume = UnitvAutoNavigator.hasFastResumeRoute(this, item);
        String watchLabel = hasFastResume ? "Continuar na UniTV" : "Assistir na UniTV";
        TextView watchBtn = makeAppleButton(watchLabel, true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissModalOverlay();
                openItemInUnitv(item);
            }
        });
        btns.addView(watchBtn);

        final boolean initialFav = CinemaRepository.isFavorite(this, item.id);
        final TextView favBtn = makeAppleButton(initialFav ? "♥ Nos Favoritos" : "♥ Favoritar", false, null);
        favBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean nowFav = CinemaRepository.toggleFavorite(MainActivity.this, item);
                favBtn.setText(nowFav ? "♥ Nos Favoritos" : "♥ Favoritar");
                Toast.makeText(MainActivity.this, nowFav ? "Salvo nos Favoritos!" : "Removido dos Favoritos", Toast.LENGTH_SHORT).show();
                if (activeTab == TAB_CINEMA) {
                    refreshCinemaHeroSpotlight();
                    populateCinemaGrid();
                }
            }
        });
        LinearLayout.LayoutParams fbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fbLp.leftMargin = dp(10);
        btns.addView(favBtn, fbLp);

        TextView closeBtn = makeAppleButton("Fechar", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissModalOverlay();
                if (previousFocus != null) previousFocus.requestFocus();
            }
        });
        LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cbLp.leftMargin = dp(10);
        btns.addView(closeBtn, cbLp);

        info.addView(btns);
        card.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout.LayoutParams modalLp = new FrameLayout.LayoutParams(
                Math.min(usableW, dp(820)), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        backdrop.addView(card, modalLp);

        activeModalLayer = backdrop;
        rootOverlayHost.addView(backdrop);
        watchBtn.requestFocus();
    }

    // =========================================================================
    // TAB 2: VISUAL APP STORE — 3-Column Logo Cards + 2-Click Silent Root Install!
    // =========================================================================
    private void renderStoreTab() {
        contentContainer.removeAllViews();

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

        contentContainer.addView(col);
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
        dismissModalOverlay();
        activeTab = VIEW_SETTINGS;
        refreshNavTabs();
        if (mainPageScroll != null) mainPageScroll.scrollTo(0, 0);
        contentContainer.removeAllViews();

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(sidePad, dp(8), sidePad, dp(36));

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

        contentContainer.addView(col);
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
        row.setPadding(dp(20), dp(14), dp(20), dp(14));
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
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        info.addView(t);

        TextView s = new TextView(this);
        s.setText(subtitle);
        s.setTextColor(COL_MUTED);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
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
    // FILE MANAGER VIEW
    // =========================================================================
    private void renderFilesView() {
        if (mainPageScroll != null) mainPageScroll.scrollTo(0, 0);
        contentContainer.removeAllViews();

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

        contentContainer.addView(col);
        if (first != null) first.requestFocus();
    }

    // =========================================================================
    // SEARCH, UNITV LAUNCH WITH WATCH HISTORY & UTILITIES
    // =========================================================================
    private void showCinemaSearchDialog() {
        final EditText input = new EditText(this);
        input.setHint("Digite o nome do filme, serie ou ator...");
        input.setSingleLine(true);
        input.setPadding(dp(20), dp(14), dp(20), dp(14));

        String guardNote = cinemaQuery.excludeAnimationAndAnime
                ? "Filtro 'Sem Desenhos / Animes' ativo na busca."
                : "Incluindo desenhos e animacoes na busca.";

        new AlertDialog.Builder(this)
                .setTitle("Pesquisar Filmes & Series")
                .setMessage(guardNote)
                .setView(input)
                .setPositiveButton("Buscar", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String q = input.getText().toString().trim();
                        if (!q.isEmpty()) executeCinemaSearch(q);
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void executeCinemaSearch(final String q) {
        activeSearchTerm = q;
        isSearchMode = true;
        refreshCinemaHeroSpotlight();
        Toast.makeText(this, "Buscando \"" + q + "\"...", Toast.LENGTH_SHORT).show();
        boolean blockAnime = cinemaQuery.categoryMode != CinemaRepository.MODE_KIDS && cinemaQuery.excludeAnimationAndAnime;
        CinemaRepository.searchOnline(this, q, blockAnime, new CinemaRepository.CatalogCallback() {
            @Override
            public void onLoaded(List<CinemaRepository.MediaItem> items) {
                displayedCinema = items;
                populateCinemaGrid();
            }

            @Override
            public void onError(String message) {
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private String findUnitvInstalledPkg() {
        return UnitvAutoNavigator.findInstalledUnitvPackage(this);
    }

    private void openItemInUnitv(CinemaRepository.MediaItem item) {
        if (item == null) return;
        // Record automatically in "Vistos por Ultimo na UniTV"
        CinemaRepository.recordWatchedInUnitv(this, item);

        if (!UnitvAutoNavigator.launchAndOpenTitle(this, item)) {
            Toast.makeText(this, "Salvo em Vistos por Ultimo! Instale o APK da UniTV pela Loja para abrir direto.", Toast.LENGTH_LONG).show();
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
            return "3.1.0";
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
                btn.animate().scaleX(hasFocus ? 1.045f : 1f).scaleY(hasFocus ? 1.045f : 1f).setDuration(105).start();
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
