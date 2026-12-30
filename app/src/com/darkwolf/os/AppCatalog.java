package com.darkwolf.os;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.net.Uri;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * DarkWolFos v3.0 Catalog:
 * - Free user-editable Favorites bar (add/remove/reorder any number of apps, using REAL official banners/icons!)
 * - Clean All Apps grid filtering out ROM clutter
 * - Rich visual App Store with 14 curated apps + crisp logos + 2-click Root installation
 */
public class AppCatalog {

    private static final String PREFS = "darkwolf_dock_prefs";
    private static final String KEY_FAVS_LIST = "favorites_list_v3";
    private static final String KEY_HIDDEN = "hidden_pkgs";

    public static class StoreItem {
        public final String id;
        public final String name;
        public final String tag;
        public final String description;
        public final int iconRes;
        public final String downloadUrl;
        public final String playStorePkg;
        public final String dynamicResolver;
        public final String fileName;
        public final String[] installedPackages;

        public StoreItem(String id, String name, String tag, String description, int iconRes,
                         String downloadUrl, String playStorePkg, String dynamicResolver,
                         String fileName, String[] installedPackages) {
            this.id = id;
            this.name = name;
            this.tag = tag;
            this.description = description;
            this.iconRes = iconRes;
            this.downloadUrl = downloadUrl;
            this.playStorePkg = playStorePkg;
            this.dynamicResolver = dynamicResolver;
            this.fileName = fileName;
            this.installedPackages = installedPackages;
        }
    }

    public static List<StoreItem> getStoreCatalog() {
        List<StoreItem> list = new ArrayList<StoreItem>();

        list.add(new StoreItem(
                "smarttube", "SmartTube", "YouTube sem Anuncios",
                "YouTube para TV 100% livre de propagandas, SponsorBlock e 4K.",
                R.drawable.st_smarttube,
                "https://github.com/yuliskov/SmartTube/releases/download/33.07s/SmartTube_stable_33.07_armeabi-v7a.apk",
                null, "smarttube_gh", "SmartTube.apk",
                new String[]{"com.teamsmart.videomanager.tv", "com.liskovsoft.smarttubetv.beta", "org.smarttube.stable"}
        ));

        list.add(new StoreItem(
                "stremio", "Stremio TV", "Filmes, Series & Addons",
                "Central famosa de filmes e series em HD/4K via addons (Torrentio).",
                R.drawable.st_stremio,
                "https://dl.strem.io/android/v1.10.4-androidTV/com.stremio.one-1.10.4-31048580-armeabi-v7a.apk",
                null, null, "StremioTV.apk",
                new String[]{"com.stremio.one"}
        ));

        list.add(new StoreItem(
                "cloudstream", "CloudStream 3", "Streaming Alternativo",
                "App open-source poderoso de filmes, series e animes sem anuncios.",
                R.drawable.st_cloudstream,
                "https://github.com/recloudstream/cloudstream/releases/download/v4.9.1/4.9.1.apk",
                null, "cloudstream_gh", "CloudStream.apk",
                new String[]{"com.lagradost.cloudstream3"}
        ));

        list.add(new StoreItem(
                "netflix", "Netflix (TV Box)", "Streaming Oficial",
                "Versao oficial assinada pela Netflix compativel com TV Box Amlogic.",
                R.drawable.st_netflix,
                "https://pool.apk.aptoide.com/appupdater/com-netflix-mediaclient-35594-71690417-83dd84133ac2c812c611557c8993a298.apk",
                null, null, "Netflix_TVBox.apk",
                new String[]{"com.netflix.mediaclient", "com.netflix.ninja"}
        ));

        list.add(new StoreItem(
                "max", "Max (HBO)", "Play Store TV",
                "Filmes da Warner, HBO, DC e Champions League (abre direto na Play Store).",
                R.drawable.st_max,
                null, "com.wbd.stream", null, "Max.apk",
                new String[]{"com.wbd.stream", "com.hbo.hbonow"}
        ));

        list.add(new StoreItem(
                "prime", "Prime Video", "Play Store TV",
                "App oficial Amazon Prime Video para Android TV.",
                R.drawable.st_prime,
                null, "com.amazon.amazonvideo.livingroom", null, "PrimeVideo.apk",
                new String[]{"com.amazon.amazonvideo.livingroom", "com.amazon.avod.thirdpartyclient"}
        ));

        list.add(new StoreItem(
                "appletv", "Apple TV+", "Play Store TV",
                "Series e filmes originais Apple TV+ oficiais para TV.",
                R.drawable.st_appletv,
                null, "com.apple.atve.androidtv.appletv", null, "AppleTV.apk",
                new String[]{"com.apple.atve.androidtv.appletv"}
        ));

        list.add(new StoreItem(
                "disney", "Disney+", "Play Store TV",
                "Disney, Marvel, Star Wars, Pixar e ESPN para Android TV.",
                R.drawable.st_disney,
                null, "com.disney.disneyplus", null, "DisneyPlus.apk",
                new String[]{"com.disney.disneyplus"}
        ));

        list.add(new StoreItem(
                "kodi", "Kodi 21 Omega", "Central Media & IPTV",
                "Media center completo compativel com listas IPTV, addons e cinema.",
                R.drawable.st_kodi,
                "https://mirrors.kodi.tv/releases/android/arm/kodi-21.2-Omega-armeabi-v7a.apk",
                "org.xbmc.kodi", null, "Kodi21.apk",
                new String[]{"org.xbmc.kodi"}
        ));

        list.add(new StoreItem(
                "downloader", "Downloader (AFTVnews)", "Baixar por Codigo",
                "Famoso baixador de APKs alternativos (UniTV, IPTV) usando codigos curtos.",
                R.drawable.st_downloader,
                null, "com.esaba.downloader", null, "Downloader.apk",
                new String[]{"com.esaba.downloader"}
        ));

        list.add(new StoreItem(
                "sfttv", "Send Files to TV", "Enviar do Celular",
                "Envie qualquer APK (como UniTV) do seu celular para a TV pelo Wi-Fi.",
                R.drawable.st_sfttv,
                null, "com.yablio.sendfilestotv", null, "SFTTV.apk",
                new String[]{"com.yablio.sendfilestotv"}
        ));

        list.add(new StoreItem(
                "vlc", "VLC Player TV", "Reprodutor Universal",
                "Roda qualquer formato de video MKV/MP4 com legenda via USB ou Rede.",
                R.drawable.st_vlc,
                "https://f-droid.org/repo/org.videolan.vlc_13060504.apk",
                null, "vlc_fdroid", "VLC.apk",
                new String[]{"org.videolan.vlc"}
        ));

        list.add(new StoreItem(
                "aurora", "Aurora Store", "Play Store sem Conta",
                "Baixe qualquer aplicativo da Google Play sem logar conta Google.",
                R.drawable.st_aurora,
                "https://f-droid.org/repo/com.aurora.store_76.apk",
                null, "aurora_fdroid", "AuroraStore.apk",
                new String[]{"com.aurora.store"}
        ));

        list.add(new StoreItem(
                "custom_url", "Instalar por Link (UniTV)", "Instalador Direto",
                "Digite qualquer link direto .apk (como UniTV) para baixar e instalar via Root.",
                R.drawable.st_apkurl,
                "CUSTOM_URL", null, null, "Custom.apk",
                null
        ));

        return list;
    }

    public static void openInPlayStore(Context ctx, String targetPkg) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + targetPkg));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Exception e) {
            Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + targetPkg));
            web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(web);
        }
    }

    // --- Free Dynamic Favorites List (User adds/removes/reorders freely!) ---
    public static List<String> getFavorites(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        PackageManager pm = ctx.getPackageManager();
        if (!sp.contains(KEY_FAVS_LIST)) {
            List<String> defaults = new ArrayList<String>();
            String[][] seeds = {
                    {"com.teamsmart.videomanager.tv", "com.liskovsoft.smarttubetv.beta", "org.smarttube.stable"},
                    {"com.unitv.tv", "com.unitv.app", "com.uvtv.app", "com.unitvnet.tv"},
                    {"com.netflix.mediaclient", "com.netflix.ninja"},
                    {"com.stremio.one", "com.lagradost.cloudstream3"},
                    {"com.wbd.stream", "com.amazon.amazonvideo.livingroom", "com.apple.atve.androidtv.appletv"},
                    {"com.android.vending", "cm.aptoidetv.pt"}
            };
            for (String[] group : seeds) {
                String f = findInstalledPackage(ctx, group, null);
                if (f != null && !defaults.contains(f)) defaults.add(f);
            }
            saveFavorites(ctx, defaults);
            return defaults;
        }

        List<String> res = new ArrayList<String>();
        try {
            JSONArray arr = new JSONArray(sp.getString(KEY_FAVS_LIST, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                String pkg = arr.optString(i, "");
                if (!pkg.isEmpty() && isPackageLaunchable(pm, pkg) && !res.contains(pkg)) {
                    res.add(pkg);
                }
            }
        } catch (Exception ignored) {}
        return res;
    }

    public static void saveFavorites(Context ctx, List<String> pkgs) {
        JSONArray arr = new JSONArray();
        for (String p : pkgs) arr.put(p);
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_FAVS_LIST, arr.toString()).apply();
    }

    public static void addFavorite(Context ctx, String pkg) {
        List<String> favs = getFavorites(ctx);
        if (!favs.contains(pkg)) {
            favs.add(pkg);
            saveFavorites(ctx, favs);
        }
    }

    public static void removeFavorite(Context ctx, String pkg) {
        List<String> favs = getFavorites(ctx);
        if (favs.remove(pkg)) {
            saveFavorites(ctx, favs);
        }
    }

    public static void moveFavorite(Context ctx, String pkg, int delta) {
        List<String> favs = getFavorites(ctx);
        int idx = favs.indexOf(pkg);
        int next = idx + delta;
        if (idx >= 0 && next >= 0 && next < favs.size()) {
            Collections.swap(favs, idx, next);
            saveFavorites(ctx, favs);
        }
    }

    public static Drawable loadOfficialTvBanner(Context ctx, String pkg) {
        PackageManager pm = ctx.getPackageManager();
        try {
            Drawable b = pm.getApplicationBanner(pkg);
            if (b != null) return b;
        } catch (Throwable ignored) {}
        try {
            Intent lb = new Intent(Intent.ACTION_MAIN);
            lb.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
            lb.setPackage(pkg);
            List<ResolveInfo> list = pm.queryIntentActivities(lb, 0);
            if (list != null && !list.isEmpty() && list.get(0).activityInfo != null) {
                Drawable b = list.get(0).activityInfo.loadBanner(pm);
                if (b != null) return b;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public static Drawable loadAppIcon(Context ctx, String pkg) {
        try { return ctx.getPackageManager().getApplicationIcon(pkg); }
        catch (Throwable t) { return null; }
    }

    public static String getAppLabel(Context ctx, String pkg) {
        try {
            PackageManager pm = ctx.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            CharSequence cs = pm.getApplicationLabel(ai);
            return cs != null ? cs.toString() : pkg;
        } catch (Exception e) {
            return pkg;
        }
    }

    // --- ROM Junk Filter ---
    private static final String[] SYSTEM_CLUTTER_LABELS = {
            "aerial views", "airreceiver", "alpha backup", "amplificador de som",
            "android tv remote", "configurações", "configuracoes", "settings",
            "kinotrend", "fmplay", "leankeyboard", "limpeza de memória", "limpeza de memoria",
            "media center", "menu de energia", "torrserve", "galeria"
    };

    private static final String[] SYSTEM_CLUTTER_PKGS = {
            "com.android.tv.settings", "com.android.settings", "com.neyrisch.leankeyboard",
            "ru.kinotrend", "com.fmplay", "ru.yourok.torrserve", "com.softmedia.receiver",
            "com.unnologic.aerialviews", "ru.yandex", "com.google.android.tv.remote.service"
    };

    public static void hidePackage(Context ctx, String pkg) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Set<String> set = new HashSet<String>(sp.getStringSet(KEY_HIDDEN, new HashSet<String>()));
        set.add(pkg);
        sp.edit().putStringSet(KEY_HIDDEN, set).apply();
    }

    public static void clearHiddenPackages(Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().remove(KEY_HIDDEN).putBoolean("show_all_clutter", true).apply();
    }

    public static List<ResolveInfo> getCleanLaunchableApps(Context ctx, boolean includeHiddenForPicker) {
        PackageManager pm = ctx.getPackageManager();
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Set<String> userHidden = sp.getStringSet(KEY_HIDDEN, new HashSet<String>());
        boolean showClutter = sp.getBoolean("show_all_clutter", false);

        List<ResolveInfo> all = getAllRawLaunchableApps(ctx);
        if (includeHiddenForPicker) return all;

        List<ResolveInfo> clean = new ArrayList<ResolveInfo>();
        for (ResolveInfo ri : all) {
            String pkg = ri.activityInfo.packageName;
            if (userHidden.contains(pkg)) continue;
            if (!showClutter) {
                String lbl = ri.loadLabel(pm).toString().toLowerCase(Locale.US);
                String pkgLow = pkg.toLowerCase(Locale.US);
                boolean junk = false;
                for (String s : SYSTEM_CLUTTER_LABELS) if (lbl.contains(s)) { junk = true; break; }
                if (!junk) for (String p : SYSTEM_CLUTTER_PKGS) if (pkgLow.contains(p)) { junk = true; break; }
                if (junk) continue;
            }
            clean.add(ri);
        }
        return clean;
    }

    public static List<ResolveInfo> getAllRawLaunchableApps(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        List<ResolveInfo> result = new ArrayList<ResolveInfo>();
        HashSet<String> seen = new HashSet<String>();
        seen.add(ctx.getPackageName());

        Intent leanback = new Intent(Intent.ACTION_MAIN);
        leanback.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        List<ResolveInfo> tvApps = pm.queryIntentActivities(leanback, 0);
        if (tvApps != null) {
            for (ResolveInfo ri : tvApps) {
                if (ri.activityInfo != null && seen.add(ri.activityInfo.packageName)) result.add(ri);
            }
        }

        Intent std = new Intent(Intent.ACTION_MAIN);
        std.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> normalApps = pm.queryIntentActivities(std, 0);
        if (normalApps != null) {
            for (ResolveInfo ri : normalApps) {
                if (ri.activityInfo != null && seen.add(ri.activityInfo.packageName)) result.add(ri);
            }
        }

        Collections.sort(result, new Comparator<ResolveInfo>() {
            @Override
            public int compare(ResolveInfo a, ResolveInfo b) {
                return a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString());
            }
        });
        return result;
    }

    public static String findInstalledPackage(Context ctx, String[] candidates, String nameHint) {
        PackageManager pm = ctx.getPackageManager();
        if (candidates != null) {
            for (String pkg : candidates) {
                if (isPackageLaunchable(pm, pkg)) return pkg;
            }
        }
        if (nameHint != null && !nameHint.isEmpty()) {
            String target = nameHint.toLowerCase(Locale.US);
            for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
                if (ai.packageName.equals(ctx.getPackageName())) continue;
                CharSequence lbl = pm.getApplicationLabel(ai);
                if (lbl != null && lbl.toString().toLowerCase(Locale.US).contains(target)) {
                    if (isPackageLaunchable(pm, ai.packageName)) return ai.packageName;
                }
            }
        }
        return null;
    }

    public static boolean isPackageLaunchable(PackageManager pm, String pkg) {
        try { if (pm.getLeanbackLaunchIntentForPackage(pkg) != null) return true; } catch (Throwable ignored) {}
        try { return pm.getLaunchIntentForPackage(pkg) != null; } catch (Throwable ignored) { return false; }
    }

    public static boolean launchPackage(Context ctx, String pkg) {
        PackageManager pm = ctx.getPackageManager();
        Intent intent = null;
        try { intent = pm.getLeanbackLaunchIntentForPackage(pkg); } catch (Throwable ignored) {}
        if (intent == null) intent = pm.getLaunchIntentForPackage(pkg);
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(intent);
            return true;
        }
        return false;
    }
}
