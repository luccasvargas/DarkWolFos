package com.darkwolf.os;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Automatic English -> Brazilian Portuguese (pt-BR) Synopsis Translator for DarkWolFos v4.0:
 *  - Detects whether a movie/series synopsis is already in Portuguese or still in English;
 *  - Translates transparently via Google GTX endpoint with zero API key overhead;
 *  - Caches translations in RAM (LruCache) + persistent SharedPreferences so any title
 *    opened once (or prefetched in background) renders in Portuguese in 0ms.
 */
public class SynopsisTranslator {

    public interface Callback {
        void onTranslated(String ptText);
    }

    private static final String PREFS_NAME = "darkwolf_pt_synopsis_v4";
    private static final String KEY_MAP_JSON = "pt_map_v4";
    private static final int MAX_DISK_ENTRIES = 450;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService TRANS_POOL = Executors.newFixedThreadPool(2);
    private static final LruCache<String, String> MEM_CACHE = new LruCache<String, String>(600);
    private static final Map<String, String> DISK_MIRROR = Collections.synchronizedMap(new LinkedHashMap<String, String>());
    private static final Set<String> IN_FLIGHT = Collections.synchronizedSet(new HashSet<String>());
    private static volatile boolean diskLoaded = false;

    public static String getInstantPortugueseOrNull(Context ctx, CinemaRepository.MediaItem item) {
        if (item == null) return "";
        String raw = item.summary != null ? item.summary.trim() : "";
        if (raw.isEmpty()) return "";

        String low = raw.toLowerCase(Locale.US);
        if (low.equals("plot unknown.") || low.equals("plot unknown")
                || low.equals("no overview found.") || low.equals("n/a") || low.equals("tba")) {
            return "Sinopse oficial ainda nao divulgada pelo estudio.";
        }

        if (isAlreadyPortuguese(raw)) {
            return raw;
        }

        ensureDiskLoaded(ctx);
        String key = makeKey(item);
        String cached = MEM_CACHE.get(key);
        if (cached != null && !cached.isEmpty()) {
            return cached;
        }
        return null;
    }

    public static void translateAsync(final Context ctx, final CinemaRepository.MediaItem item, final Callback cb) {
        if (item == null) {
            if (cb != null) cb.onTranslated("");
            return;
        }
        final String instant = getInstantPortugueseOrNull(ctx, item);
        if (instant != null) {
            if (cb != null) cb.onTranslated(instant);
            return;
        }

        final Context appCtx = ctx != null ? ctx.getApplicationContext() : null;
        final String raw = item.summary != null ? item.summary.trim() : "";
        final String key = makeKey(item);

        TRANS_POOL.submit(new Runnable() {
            @Override
            public void run() {
                String again = MEM_CACHE.get(key);
                if (again != null && !again.isEmpty()) {
                    postResult(cb, again);
                    return;
                }

                String translated = fetchGooglePtBr(raw);
                if (translated != null && !translated.isEmpty()) {
                    storeTranslation(appCtx, key, translated);
                    postResult(cb, translated);
                } else {
                    postResult(cb, raw);
                }
            }
        });
    }

    public static void prefetchVisibleItems(final Context ctx, final List<CinemaRepository.MediaItem> items, final int maxToPrefetch) {
        if (ctx == null || items == null || items.isEmpty()) return;
        final Context appCtx = ctx.getApplicationContext();
        int queued = 0;
        for (int i = 0; i < items.size() && queued < maxToPrefetch; i++) {
            final CinemaRepository.MediaItem m = items.get(i);
            if (m == null || m.summary == null || m.summary.trim().isEmpty()) continue;
            if (getInstantPortugueseOrNull(appCtx, m) != null) continue;
            final String key = makeKey(m);
            if (!IN_FLIGHT.add(key)) continue;
            queued++;
            TRANS_POOL.submit(new Runnable() {
                @Override
                public void run() {
                    try {
                        if (MEM_CACHE.get(key) != null) return;
                        String pt = fetchGooglePtBr(m.summary.trim());
                        if (pt != null && !pt.isEmpty()) {
                            storeTranslation(appCtx, key, pt);
                        }
                    } finally {
                        IN_FLIGHT.remove(key);
                    }
                }
            });
        }
    }

    public static boolean isAlreadyPortuguese(String text) {
        if (text == null || text.isEmpty()) return true;
        String padded = " " + text.toLowerCase(Locale.US) + " ";

        int enHits = 0;
        String[] enWords = {
                " the ", " and ", " with ", " his ", " her ", " from ", " their ",
                " who ", " when ", " into ", " after ", " while ", " has ", " have ",
                " that ", " this ", " they ", " world ", " young ", " life ", " between "
        };
        for (String w : enWords) {
            if (padded.contains(w)) enHits++;
        }

        int ptAccents = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = Character.toLowerCase(text.charAt(i));
            if (c == 'ã' || c == 'õ' || c == 'ç' || c == 'ê' || c == 'ô'
                    || c == 'á' || c == 'é' || c == 'í' || c == 'ó' || c == 'ú') {
                ptAccents++;
            }
        }
        if (ptAccents >= 2 && enHits == 0) return true;

        int ptHits = 0;
        String[] ptWords = {
                " uma ", " para ", " com ", " não ", " nao ", " sua ", " seu ",
                " sobre ", " quando ", " após ", " apos ", " história ", " historia ",
                " mundo ", " contra ", " entre ", " mas ", " dos ", " das ", " nos ",
                " nas ", " pelos ", " pelas ", " onde ", " enquanto ", " depois "
        };
        for (String w : ptWords) {
            if (padded.contains(w)) ptHits++;
        }

        if (ptAccents >= 3 && ptHits >= enHits) return true;
        return ptHits >= 2 && ptHits > enHits;
    }

    private static String makeKey(CinemaRepository.MediaItem item) {
        if (item.id != null && !item.id.isEmpty()) {
            return (item.isSeries ? "S_" : "M_") + item.id + "_" + item.summary.length();
        }
        return "T_" + item.title.hashCode() + "_" + item.summary.hashCode();
    }

    private static void postResult(final Callback cb, final String txt) {
        if (cb == null) return;
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                cb.onTranslated(txt);
            }
        });
    }

    private static String fetchGooglePtBr(String text) {
        if (text == null || text.isEmpty()) return null;
        String trimmed = text.length() > 1400 ? text.substring(0, 1400) : text;
        HttpURLConnection conn = null;
        try {
            String u = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=pt-BR&dt=t&q="
                    + URLEncoder.encode(trimmed, "UTF-8");
            conn = (HttpURLConnection) new URL(u).openConnection();
            conn.setConnectTimeout(4500);
            conn.setReadTimeout(5500);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 9; DarkWolFos/4.0)");
            if (conn.getResponseCode() != 200) return null;

            BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
            br.close();

            JSONArray root = new JSONArray(sb.toString());
            JSONArray chunks = root.optJSONArray(0);
            if (chunks == null || chunks.length() == 0) return null;

            StringBuilder out = new StringBuilder();
            for (int i = 0; i < chunks.length(); i++) {
                JSONArray seg = chunks.optJSONArray(i);
                if (seg != null) {
                    String piece = seg.optString(0, "");
                    if (!piece.isEmpty()) out.append(piece);
                }
            }
            String res = out.toString().replaceAll("\\s+", " ").trim();
            return res.isEmpty() ? null : res;
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (conn != null) {
                try { conn.disconnect(); } catch (Throwable ignored) {}
            }
        }
    }

    private static void ensureDiskLoaded(Context ctx) {
        if (diskLoaded || ctx == null) return;
        synchronized (DISK_MIRROR) {
            if (diskLoaded) return;
            try {
                SharedPreferences sp = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                String raw = sp.getString(KEY_MAP_JSON, "");
                if (raw != null && !raw.isEmpty()) {
                    JSONObject obj = new JSONObject(raw);
                    Iterator<String> keys = obj.keys();
                    while (keys.hasNext()) {
                        String k = keys.next();
                        String v = obj.optString(k, "");
                        if (!v.isEmpty()) {
                            DISK_MIRROR.put(k, v);
                            MEM_CACHE.put(k, v);
                        }
                    }
                }
            } catch (Throwable ignored) {}
            diskLoaded = true;
        }
    }

    private static void storeTranslation(Context ctx, String key, String pt) {
        if (key == null || pt == null || pt.isEmpty()) return;
        MEM_CACHE.put(key, pt);
        if (ctx == null) return;
        synchronized (DISK_MIRROR) {
            DISK_MIRROR.remove(key);
            DISK_MIRROR.put(key, pt);
            while (DISK_MIRROR.size() > MAX_DISK_ENTRIES) {
                Iterator<String> it = DISK_MIRROR.keySet().iterator();
                if (it.hasNext()) {
                    it.next();
                    it.remove();
                } else {
                    break;
                }
            }
            try {
                JSONObject obj = new JSONObject();
                for (Map.Entry<String, String> e : DISK_MIRROR.entrySet()) {
                    obj.put(e.getKey(), e.getValue());
                }
                ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit().putString(KEY_MAP_JSON, obj.toString()).apply();
            } catch (Throwable ignored) {}
        }
    }
}
