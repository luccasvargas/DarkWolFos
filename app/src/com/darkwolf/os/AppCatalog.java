package com.darkwolf.os;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.widget.Toast;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * DarkWolFos v3.1 Catalog:
 * - Strictly capped 5-slot Favorites bar (MAX_FAVORITES = 5) so cards NEVER overflow or clip off-screen!
 * - Clean All Apps grid filtering out ROM clutter
 * - Rich visual App Store with 14 curated apps + crisp logos + 2-click Root installation
 */
public class AppCatalog {

    public static final int MAX_FAVORITES = 5;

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

    // --- Strictly Capped 5-Slot Favorites Bar (Never overflows off-screen!) ---
    public static List<String> getFavorites(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        PackageManager pm = ctx.getPackageManager();
        if (!sp.contains(KEY_FAVS_LIST)) {
            List<String> defaults = new ArrayList<String>();
            String[][] seeds = {
                    {"com.teamsmart.videomanager.tv", "com.liskovsoft.smarttubetv.beta", "org.smarttube.stable"},
                    {"com.unitv.tv", "com.unitv.app", "com.uvtv.app", "com.unitvnet.tv"},
                    {"com.netflix.mediaclient", "com.netflix.ninja"},
                    {"com.amazon.amazonvideo.livingroom", "com.wbd.stream", "com.apple.atve.androidtv.appletv"},
                    {"com.stremio.one", "com.lagradost.cloudstream3", "com.android.vending"}
            };
            for (String[] group : seeds) {
                if (defaults.size() >= MAX_FAVORITES) break;
                String f = findInstalledPackage(ctx, group, null);
                if (f != null && !defaults.contains(f)) defaults.add(f);
            }
            saveFavorites(ctx, defaults);
            return defaults;
        }

        List<String> res = new ArrayList<String>();
        try {
            JSONArray arr = new JSONArray(sp.getString(KEY_FAVS_LIST, "[]"));
            for (int i = 0; i < arr.length() && res.size() < MAX_FAVORITES; i++) {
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
        int limit = Math.min(pkgs.size(), MAX_FAVORITES);
        for (int i = 0; i < limit; i++) arr.put(pkgs.get(i));
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_FAVS_LIST, arr.toString()).apply();
    }

    public static boolean addFavorite(Context ctx, String pkg) {
        List<String> favs = getFavorites(ctx);
        if (favs.contains(pkg)) return true;
        if (favs.size() >= MAX_FAVORITES) return false;
        favs.add(pkg);
        saveFavorites(ctx, favs);
        return true;
    }

    public static void replaceFavoriteAt(Context ctx, int slotIndex, String newPkg) {
        List<String> favs = getFavorites(ctx);
        favs.remove(newPkg);
        if (slotIndex >= 0 && slotIndex < favs.size()) {
            favs.set(slotIndex, newPkg);
        } else if (favs.size() < MAX_FAVORITES) {
            favs.add(newPkg);
        }
        saveFavorites(ctx, favs);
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

    public static boolean isPackageLaunchable(PackageManager pm, String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        return pm.getLaunchIntentForPackage(pkg) != null || pm.getLeanbackLaunchIntentForPackage(pkg) != null;
    }

    public static String findInstalledPackage(Context ctx, String[] candidates, String fuzzyKeyword) {
        PackageManager pm = ctx.getPackageManager();
        if (candidates != null) {
            for (String pkg : candidates) {
                if (isPackageLaunchable(pm, pkg)) return pkg;
            }
        }
        if (fuzzyKeyword != null && !fuzzyKeyword.isEmpty()) {
            String kw = fuzzyKeyword.toLowerCase(Locale.US);
            List<ApplicationInfo> all = pm.getInstalledApplications(0);
            for (ApplicationInfo ai : all) {
                if (ai.packageName.equals(ctx.getPackageName())) continue;
                String lbl = pm.getApplicationLabel(ai) != null
                        ? pm.getApplicationLabel(ai).toString().toLowerCase(Locale.US) : "";
                if ((ai.packageName.toLowerCase(Locale.US).contains(kw) || lbl.contains(kw))
                        && isPackageLaunchable(pm, ai.packageName)) {
                    return ai.packageName;
                }
            }
        }
        return null;
    }

    public static boolean launchPackage(Context ctx, String pkg) {
        PackageManager pm = ctx.getPackageManager();
        Intent intent = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (intent == null) intent = pm.getLaunchIntentForPackage(pkg);
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(intent);
            return true;
        }
        Toast.makeText(ctx, "Nao foi possivel iniciar " + pkg, Toast.LENGTH_SHORT).show();
        return false;
    }

    public static void hidePackage(Context ctx, String pkg) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Set<String> cur = new HashSet<String>(sp.getStringSet(KEY_HIDDEN, new HashSet<String>()));
        cur.add(pkg);
        sp.edit().putStringSet(KEY_HIDDEN, cur).apply();
    }

    public static void clearHiddenPackages(Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_HIDDEN).apply();
    }

    public static List<ResolveInfo> getCleanLaunchableApps(Context ctx, boolean includeSettingsAndTools) {
        final PackageManager pm = ctx.getPackageManager();
        Set<String> hidden = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getStringSet(KEY_HIDDEN, new HashSet<String>());

        List<ResolveInfo> combined = new ArrayList<ResolveInfo>();
        Set<String> seen = new HashSet<String>();
        seen.add(ctx.getPackageName());

        String[] junkSubstringPkgs = {
                "kinotrend", "fmplay", "torrserve", "airreceiver", "aerialviews",
                "alphabackup", "leankeyboard", "inputmethod", "tvlauncher",
                "leanbacklauncher", "provision", "documentsui", "traceur",
                "bluetooth", "captiveportal", "webview", "packageinstaller"
        };
        String[] junkLabels = {
                "kinotrend", "fmplay", "torrserve", "airreceiver", "aerial views",
                "alpha backup", "leankeyboard", "amplificador de som", "limpeza de mem",
                "menu de energia", "android tv remote", "galeria", "calend"
        };

        Intent lb = new Intent(Intent.ACTION_MAIN);
        lb.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        List<ResolveInfo> lbList = pm.queryIntentActivities(lb, 0);
        if (lbList != null) {
            for (ResolveInfo ri : lbList) {
                String pkg = ri.activityInfo.packageName;
                if (seen.add(pkg) && !hidden.contains(pkg)) combined.add(ri);
            }
        }

        Intent main = new Intent(Intent.ACTION_MAIN);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> mList = pm.queryIntentActivities(main, 0);
        if (mList != null) {
            for (ResolveInfo ri : mList) {
                String pkg = ri.activityInfo.packageName;
                if (seen.add(pkg) && !hidden.contains(pkg)) combined.add(ri);
            }
        }

        List<ResolveInfo> clean = new ArrayList<ResolveInfo>();
        for (ResolveInfo ri : combined) {
            String pkg = ri.activityInfo.packageName.toLowerCase(Locale.US);
            String lbl = ri.loadLabel(pm) != null ? ri.loadLabel(pm).toString().toLowerCase(Locale.US) : "";

            if (!includeSettingsAndTools) {
                if (pkg.equals("com.android.tv.settings") || pkg.equals("com.android.settings")) continue;
                boolean junk = false;
                for (String j : junkSubstringPkgs) if (pkg.contains(j)) { junk = true; break; }
                if (!junk) for (String j : junkLabels) if (lbl.contains(j)) { junk = true; break; }
                if (junk) continue;
            }
            clean.add(ri);
        }

        Collections.sort(clean, new Comparator<ResolveInfo>() {
            @Override
            public int compare(ResolveInfo a, ResolveInfo b) {
                return a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString());
            }
        });
        return clean;
    }
}
