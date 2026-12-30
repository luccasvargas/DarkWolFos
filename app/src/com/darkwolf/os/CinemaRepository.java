package com.darkwolf.os;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * DarkWolFos Cinema catalog engine (v3.0 Offline-First + Auto-Retry).
 * Persists last fetched catalog in SharedPreferences so movies appear instantly right after boot
 * even while Wi-Fi is still connecting, and automatically refreshes in background.
 */
public class CinemaRepository {

    public static class MediaItem {
        public final String id;
        public final String title;
        public final String creator;
        public final String genre;
        public final String releaseDate;
        public final String year;
        public final String summary;
        public final String posterUrl;
        public final boolean isSeries;

        public MediaItem(String id, String title, String creator, String genre,
                         String releaseDate, String summary, String posterUrl, boolean isSeries) {
            this.id = id != null ? id : "";
            this.title = title != null ? title : "";
            this.creator = creator != null ? creator : "";
            this.genre = genre != null ? genre : "Filme";
            this.releaseDate = releaseDate != null ? releaseDate : "";
            this.year = this.releaseDate.length() >= 4 ? this.releaseDate.substring(0, 4) : "";
            this.summary = summary != null ? summary : "";
            this.posterUrl = posterUrl != null ? posterUrl : "";
            this.isSeries = isSeries;
        }
    }

    public interface CatalogCallback {
        void onLoaded(List<MediaItem> items);
        void onError(String message);
    }

    public interface ImageCallback {
        void onBitmap(Bitmap bmp);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String PREFS = "darkwolf_cinema_prefs";
    private static final String KEY_FAVS = "watchlist_json";
    private static final String KEY_CACHE = "releases_offline_cache_v3";

    private static List<MediaItem> cachedMovies = null;
    private static volatile boolean isFetching = false;

    private static final LruCache<String, Bitmap> IMG_CACHE = new LruCache<String, Bitmap>(28 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount() / 1024;
        }
    };

    public static void loadTopReleases(final Context ctx, final boolean forceNetwork, final CatalogCallback cb) {
        // 1. Hydrate from disk cache if memory cache is empty
        if (cachedMovies == null || cachedMovies.isEmpty()) {
            List<MediaItem> disk = readJsonList(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_CACHE, "[]"));
            if (!disk.isEmpty()) {
                cachedMovies = disk;
            }
        }

        // Deliver cached items immediately so UI is NEVER stuck on "Carregando..."
        if (!forceNetwork && cachedMovies != null && !cachedMovies.isEmpty()) {
            final List<MediaItem> snap = new ArrayList<MediaItem>(cachedMovies);
            MAIN.post(new Runnable() {
                @Override public void run() { cb.onLoaded(snap); }
            });
            return;
        }

        if (cachedMovies != null && !cachedMovies.isEmpty()) {
            final List<MediaItem> snap = new ArrayList<MediaItem>(cachedMovies);
            MAIN.post(new Runnable() {
                @Override public void run() { cb.onLoaded(snap); }
            });
        }

        if (isFetching) return;
        isFetching = true;

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String json = httpGet("https://itunes.apple.com/br/rss/topmovies/limit=45/json");
                    JSONObject root = new JSONObject(json);
                    JSONObject feed = root.optJSONObject("feed");
                    JSONArray entries = feed != null ? feed.optJSONArray("entry") : null;
                    final List<MediaItem> items = new ArrayList<MediaItem>();
                    if (entries != null) {
                        for (int i = 0; i < entries.length(); i++) {
                            JSONObject e = entries.getJSONObject(i);
                            String title = optLabel(e, "im:name");
                            String artist = optLabel(e, "im:artist");
                            String summary = optLabel(e, "summary");
                            String rel = optLabel(e, "im:releaseDate");
                            if (rel.length() >= 10) rel = rel.substring(0, 10);

                            String genre = "Filme";
                            JSONObject cat = e.optJSONObject("category");
                            if (cat != null && cat.optJSONObject("attributes") != null) {
                                genre = cat.optJSONObject("attributes").optString("label", "Filme");
                            }

                            String id = "m_" + i + "_" + title.hashCode();
                            JSONObject idObj = e.optJSONObject("id");
                            if (idObj != null && idObj.optJSONObject("attributes") != null) {
                                id = idObj.optJSONObject("attributes").optString("im:id", id);
                            }

                            String poster = "";
                            JSONArray imgs = e.optJSONArray("im:image");
                            if (imgs != null && imgs.length() > 0) {
                                poster = imgs.getJSONObject(imgs.length() - 1).optString("label", "");
                                poster = poster.replace("115x170bb", "400x600bb")
                                               .replace("113x170bb", "400x600bb")
                                               .replace("170x170bb", "400x600bb");
                            }
                            if (!title.isEmpty()) {
                                items.add(new MediaItem(id, title, artist, genre, rel, summary, poster, false));
                            }
                        }
                    }

                    Collections.sort(items, new Comparator<MediaItem>() {
                        @Override
                        public int compare(MediaItem a, MediaItem b) {
                            return b.releaseDate.compareTo(a.releaseDate);
                        }
                    });

                    if (!items.isEmpty()) {
                        cachedMovies = items;
                        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                                .edit().putString(KEY_CACHE, writeJsonList(items)).apply();
                    }
                    isFetching = false;
                    MAIN.post(new Runnable() {
                        @Override public void run() { cb.onLoaded(new ArrayList<MediaItem>(items)); }
                    });
                } catch (final Exception ex) {
                    isFetching = false;
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            if (cachedMovies != null && !cachedMovies.isEmpty()) {
                                cb.onLoaded(new ArrayList<MediaItem>(cachedMovies));
                            } else {
                                cb.onError("Conecte ao Wi-Fi e clique em Atualizar Catalogo (" + ex.getClass().getSimpleName() + ")");
                            }
                        }
                    });
                }
            }
        }).start();
    }

    public static void searchOnline(final String query, final CatalogCallback cb) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<MediaItem> results = new ArrayList<MediaItem>();
                Set<String> seen = new HashSet<String>();
                String qLow = query.toLowerCase(Locale.US).trim();

                if (cachedMovies != null) {
                    for (MediaItem m : cachedMovies) {
                        if (m.title.toLowerCase(Locale.US).contains(qLow)
                                || m.creator.toLowerCase(Locale.US).contains(qLow)
                                || m.genre.toLowerCase(Locale.US).contains(qLow)) {
                            if (seen.add(m.title.toLowerCase(Locale.US))) results.add(m);
                        }
                    }
                }

                try {
                    String enc = URLEncoder.encode(query, "UTF-8");
                    String json = httpGet("https://itunes.apple.com/search?term=" + enc + "&media=movie&country=BR&limit=20");
                    JSONArray arr = new JSONObject(json).optJSONArray("results");
                    if (arr != null) {
                        for (int i = 0; i < arr.length(); i++) {
                            JSONObject o = arr.getJSONObject(i);
                            String title = o.optString("trackName", "");
                            if (title.isEmpty() || !seen.add(title.toLowerCase(Locale.US))) continue;
                            String rel = o.optString("releaseDate", "");
                            if (rel.length() >= 10) rel = rel.substring(0, 10);
                            String poster = o.optString("artworkUrl100", "").replace("100x100bb", "400x600bb");
                            results.add(new MediaItem(
                                    "it_" + o.optString("trackId", String.valueOf(i)),
                                    title, o.optString("artistName", ""),
                                    o.optString("primaryGenreName", "Filme"), rel,
                                    o.optString("longDescription", o.optString("shortDescription", "")),
                                    poster, false));
                        }
                    }
                } catch (Exception ignored) {}

                try {
                    String enc = URLEncoder.encode(query, "UTF-8");
                    String json = httpGet("https://api.tvmaze.com/search/shows?q=" + enc);
                    JSONArray arr = new JSONArray(json);
                    for (int i = 0; i < Math.min(arr.length(), 15); i++) {
                        JSONObject show = arr.getJSONObject(i).optJSONObject("show");
                        if (show == null) continue;
                        String title = show.optString("name", "");
                        if (title.isEmpty() || !seen.add(title.toLowerCase(Locale.US))) continue;
                        String rel = show.optString("premiered", "");
                        String genre = "Serie";
                        JSONArray gs = show.optJSONArray("genres");
                        if (gs != null && gs.length() > 0) genre = "Serie • " + gs.optString(0);
                        String summary = show.optString("summary", "").replaceAll("<[^>]+>", "").trim();
                        String poster = "";
                        JSONObject img = show.optJSONObject("image");
                        if (img != null) poster = img.optString("medium", img.optString("original", ""));
                        results.add(new MediaItem("tv_" + show.optInt("id", i), title, "Serie de TV", genre, rel, summary, poster, true));
                    }
                } catch (Exception ignored) {}

                Collections.sort(results, new Comparator<MediaItem>() {
                    @Override public int compare(MediaItem a, MediaItem b) {
                        return b.releaseDate.compareTo(a.releaseDate);
                    }
                });
                MAIN.post(new Runnable() {
                    @Override public void run() { cb.onLoaded(results); }
                });
            }
        }).start();
    }

    public static void loadPoster(final String urlStr, final ImageCallback cb) {
        if (urlStr == null || urlStr.isEmpty()) return;
        Bitmap hit = IMG_CACHE.get(urlStr);
        if (hit != null && !hit.isRecycled()) {
            cb.onBitmap(hit);
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(urlStr).openConnection();
                    c.setConnectTimeout(10000);
                    c.setReadTimeout(12000);
                    c.setRequestProperty("User-Agent", "Mozilla/5.0");
                    InputStream in = c.getInputStream();
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inPreferredConfig = Bitmap.Config.RGB_565;
                    final Bitmap bmp = BitmapFactory.decodeStream(in, null, opts);
                    in.close();
                    c.disconnect();
                    if (bmp != null) {
                        IMG_CACHE.put(urlStr, bmp);
                        MAIN.post(new Runnable() { @Override public void run() { cb.onBitmap(bmp); } });
                    }
                } catch (Throwable ignored) {}
            }
        }).start();
    }

    public static List<MediaItem> getWatchlist(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return readJsonList(sp.getString(KEY_FAVS, "[]"));
    }

    public static boolean isInWatchlist(Context ctx, String id) {
        for (MediaItem m : getWatchlist(ctx)) if (m.id.equals(id)) return true;
        return false;
    }

    public static boolean toggleWatchlist(Context ctx, MediaItem item) {
        List<MediaItem> list = getWatchlist(ctx);
        boolean removed = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(item.id)) { list.remove(i); removed = true; break; }
        }
        if (!removed) list.add(0, item);
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_FAVS, writeJsonList(list)).apply();
        return !removed;
    }

    private static List<MediaItem> readJsonList(String raw) {
        List<MediaItem> list = new ArrayList<MediaItem>();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                list.add(new MediaItem(
                        o.optString("id"), o.optString("title"), o.optString("creator"),
                        o.optString("genre"), o.optString("releaseDate"), o.optString("summary"),
                        o.optString("posterUrl"), o.optBoolean("isSeries", false)));
            }
        } catch (Exception ignored) {}
        return list;
    }

    private static String writeJsonList(List<MediaItem> list) {
        JSONArray arr = new JSONArray();
        try {
            for (MediaItem m : list) {
                JSONObject o = new JSONObject();
                o.put("id", m.id);
                o.put("title", m.title);
                o.put("creator", m.creator);
                o.put("genre", m.genre);
                o.put("releaseDate", m.releaseDate);
                o.put("summary", m.summary);
                o.put("posterUrl", m.posterUrl);
                o.put("isSeries", m.isSeries);
                arr.put(o);
            }
        } catch (Exception ignored) {}
        return arr.toString();
    }

    private static String optLabel(JSONObject parent, String key) {
        JSONObject obj = parent.optJSONObject(key);
        return obj != null ? obj.optString("label", "") : "";
    }

    private static String httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 9; DarkWolFos)");
        BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        br.close();
        conn.disconnect();
        return sb.toString();
    }
}
