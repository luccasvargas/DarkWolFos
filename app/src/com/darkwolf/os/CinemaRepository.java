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
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * DarkWolFos Cinema Engine v3.1:
 * - Parallel multi-provider catalog (Apple TV+, Netflix, Prime Video, Max, Disney+, Cinema Top)
 * - Real IMDb Ratings (0.0 - 10.0)
 * - Movies vs Series vs Kids separation
 * - Strict Anti-Animation & Anti-Japanese-Anime detector ("Sem Desenhos / Animes")
 * - Multi-select combinable filter engine (Platforms x Genres x Min IMDb x Exclude Animation)
 * - Persistent Favorites & "Vistos por Ultimo na UniTV" watch history
 */
public class CinemaRepository {

    public static final String PLAT_APPLE   = "Apple TV+";
    public static final String PLAT_NETFLIX = "Netflix";
    public static final String PLAT_PRIME   = "Prime Video";
    public static final String PLAT_MAX     = "Max";
    public static final String PLAT_DISNEY  = "Disney+";
    public static final String PLAT_CINEMA  = "Cinema";

    public static final String[] ALL_PLATFORMS = {
            PLAT_APPLE, PLAT_NETFLIX, PLAT_PRIME, PLAT_MAX, PLAT_DISNEY
    };

    public static final String[] ALL_GENRES_PT = {
            "Suspense", "Drama", "Ficcao Cientifica", "Acao", "Terror",
            "Comedia", "Policial", "Aventura", "Romance", "Fantasia", "Documentario"
    };

    public static final String ERA_2025_2026 = "2025-2026";
    public static final String ERA_2020_2024 = "2020-2024";
    public static final String ERA_2015_2019 = "2015-2019";
    public static final String ERA_2010_2014 = "2010-2014";
    public static final String ERA_2000_2009 = "2000-2009";
    public static final String ERA_90S       = "Anos 90";

    public static final String[] ALL_ERAS = {
            ERA_2025_2026, ERA_2020_2024, ERA_2015_2019, ERA_2010_2014, ERA_2000_2009, ERA_90S
    };

    public static final int MODE_MOVIES      = 0;
    public static final int MODE_SERIES      = 1;
    public static final int MODE_KIDS        = 2;
    public static final int MODE_SUGGESTIONS = 3;
    public static final int MODE_FAVORITES   = 4;

    public static final int KIDS_ALL    = 0;
    public static final int KIDS_MOVIES = 1;
    public static final int KIDS_SERIES = 2;

    public static class FilterQuery {
        public int categoryMode = MODE_MOVIES;
        public int kidsTypeFilter = KIDS_ALL; // 0 = Todos Kids, 1 = Filmes Infantis, 2 = Desenhos de Episodios
        public boolean excludeAnimationAndAnime = true;
        public boolean sortByImdb = false; // false = Mais Atuais, true = Maior Nota IMDb
        public boolean requireAllGenres = false; // false = qualquer estilo marcado, true = todos marcados juntos
        public double minImdb = 0.0;
        public final Set<String> selectedPlatforms = new HashSet<String>();
        public final Set<String> selectedGenres = new HashSet<String>();
        public final Set<String> selectedEras = new HashSet<String>();

        public int countActiveCustomFilters() {
            int c = 0;
            if (categoryMode == MODE_KIDS && kidsTypeFilter != KIDS_ALL) c++;
            if (!selectedPlatforms.isEmpty()) c += selectedPlatforms.size();
            if (categoryMode != MODE_KIDS && !selectedGenres.isEmpty()) c += selectedGenres.size();
            if (!selectedEras.isEmpty()) c += selectedEras.size();
            if (minImdb > 0.0) c++;
            if (sortByImdb) c++;
            return c;
        }

        public void resetCustomFilters() {
            selectedPlatforms.clear();
            selectedGenres.clear();
            selectedEras.clear();
            kidsTypeFilter = KIDS_ALL;
            minImdb = 0.0;
            sortByImdb = false;
            requireAllGenres = false;
            if (categoryMode != MODE_KIDS) {
                excludeAnimationAndAnime = true;
            }
        }
    }

    public static class MediaItem {
        public final String id;
        public final String title;
        public final String creator;
        public final List<String> genresPt;
        public final String genreDisplay;
        public final List<String> platforms;
        public final double imdbRating;
        public final String imdbText;
        public final String releaseDate;
        public final String year;
        public final int yearInt;
        public final String country;
        public final String summary;
        public final String posterUrl;
        public final String backdropUrl;
        public final boolean isSeries;
        public final boolean isAnimatedOrAnime;
        public final boolean isKidsContent;
        public long lastWatchedAt;

        public MediaItem(String id, String title, String creator, List<String> genresPt,
                         List<String> platforms, double imdbRating, String releaseDate,
                         String country, String summary, String posterUrl,
                         boolean isSeries, boolean isAnimatedOrAnime, boolean isKidsContent,
                         long lastWatchedAt) {
            this(id, title, creator, genresPt, platforms, imdbRating, releaseDate,
                    country, summary, posterUrl, "", isSeries, isAnimatedOrAnime, isKidsContent, lastWatchedAt);
        }

        public MediaItem(String id, String title, String creator, List<String> genresPt,
                         List<String> platforms, double imdbRating, String releaseDate,
                         String country, String summary, String posterUrl, String backdropUrl,
                         boolean isSeries, boolean isAnimatedOrAnime, boolean isKidsContent,
                         long lastWatchedAt) {
            this.id = id != null ? id : "";
            this.title = title != null ? title : "";
            this.creator = creator != null ? creator : "";
            this.genresPt = genresPt != null ? genresPt : new ArrayList<String>();
            this.platforms = platforms != null ? platforms : new ArrayList<String>();
            this.imdbRating = imdbRating;
            this.imdbText = imdbRating > 0.05 ? String.format(Locale.US, "%.1f", imdbRating) : "";
            this.releaseDate = releaseDate != null ? releaseDate : "";
            this.year = extractFourDigitYear(this.releaseDate);
            this.yearInt = parseYearSafe(this.year);
            this.country = country != null ? country : "";
            this.summary = summary != null ? summary : "";
            this.posterUrl = posterUrl != null ? posterUrl : "";
            this.backdropUrl = backdropUrl != null ? backdropUrl : "";
            this.isSeries = isSeries;
            this.isAnimatedOrAnime = isAnimatedOrAnime;
            this.isKidsContent = isKidsContent;
            this.lastWatchedAt = lastWatchedAt;

            if (this.genresPt.isEmpty()) {
                this.genreDisplay = isSeries ? "Serie" : "Filme";
            } else if (this.genresPt.size() == 1) {
                this.genreDisplay = this.genresPt.get(0);
            } else {
                this.genreDisplay = this.genresPt.get(0) + " • " + this.genresPt.get(1);
            }
        }

        public String getPrimaryPlatform() {
            return platforms.isEmpty() ? "" : platforms.get(0);
        }

        public String getWideBackdropUrl(boolean highRes) {
            String sz = highRes ? "medium" : "small";
            if (!backdropUrl.isEmpty()) {
                if (!highRes && backdropUrl.contains("/background/medium/")) {
                    return backdropUrl.replace("/background/medium/", "/background/small/");
                }
                return backdropUrl;
            }
            if (id.startsWith("tt")) {
                return "https://images.metahub.space/background/" + sz + "/" + id + "/img";
            }
            return "";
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
    private static final String KEY_FAVS = "favorites_cinema_v31";
    private static final String KEY_HISTORY = "unitv_history_v31";
    private static final String KEY_CACHE = "catalog_multi_cache_v31";

    private static final String STREAM_ADDON = "https://7a82163c306e-stremio-netflix-catalog-addon.baby-beamup.club/catalog/";
    private static final String CINEMETA = "https://v3-cinemeta.strem.io";

    private static List<MediaItem> cachedCatalog = null;
    private static volatile boolean isFetching = false;
    private static volatile boolean fullProvidersLoaded = false;
    private static final Set<String> fetchedDeepUrls = Collections.synchronizedSet(new HashSet<String>());

    // Controlled 3-thread image decode pool so Mali-450 / Cortex-A53 NEVER lags with 100+ threads!
    private static final ExecutorService POSTER_POOL = Executors.newFixedThreadPool(3);

    private static final LruCache<String, Bitmap> IMG_CACHE = new LruCache<String, Bitmap>(28 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount() / 1024;
        }
    };

    private static class SourceSpec {
        final String url;
        final String platform;
        final boolean isSeries;
        final boolean isItunesBr;

        SourceSpec(String url, String platform, boolean isSeries, boolean isItunesBr) {
            this.url = url;
            this.platform = platform;
            this.isSeries = isSeries;
            this.isItunesBr = isItunesBr;
        }
    }

    public static List<MediaItem> getCachedCatalogSnapshot(Context ctx) {
        if (cachedCatalog == null || cachedCatalog.isEmpty()) {
            String raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_CACHE, "[]");
            List<MediaItem> disk = readJsonList(raw);
            if (!disk.isEmpty()) cachedCatalog = disk;
        }
        return cachedCatalog != null ? new ArrayList<MediaItem>(cachedCatalog) : new ArrayList<MediaItem>();
    }

    public static boolean isFullProvidersLoaded() {
        return fullProvidersLoaded;
    }

    /**
     * Fast, lightweight startup loader (fetches only core top releases first so UI opens at 60fps
     * without parsing 1,200 items on cold start). When user opens Custom Filters, fullDeepLoad=true
     * pulls every streaming catalog so filtered queries find 100% of matching titles!
     */
    public static void loadCatalog(final Context ctx, final boolean fullDeepLoad, final boolean forceNetwork, final CatalogCallback cb) {
        List<MediaItem> initial = getCachedCatalogSnapshot(ctx);
        if (!initial.isEmpty()) {
            if (initial.size() > 220) fullProvidersLoaded = true;
            final List<MediaItem> snap = new ArrayList<MediaItem>(initial);
            MAIN.post(new Runnable() {
                @Override public void run() { cb.onLoaded(snap); }
            });
            if (!forceNetwork && (!fullDeepLoad || fullProvidersLoaded)) {
                return;
            }
        }

        if (isFetching) return;
        isFetching = true;

        new Thread(new Runnable() {
            @Override
            public void run() {
                ExecutorService pool = Executors.newFixedThreadPool(fullDeepLoad ? 5 : 3);
                try {
                    SourceSpec[] specs = fullDeepLoad
                            ? new SourceSpec[]{
                                    new SourceSpec(STREAM_ADDON + "movie/atp.json", PLAT_APPLE, false, false),
                                    new SourceSpec(STREAM_ADDON + "series/atp.json", PLAT_APPLE, true, false),
                                    new SourceSpec(STREAM_ADDON + "movie/nfx.json", PLAT_NETFLIX, false, false),
                                    new SourceSpec(STREAM_ADDON + "series/nfx.json", PLAT_NETFLIX, true, false),
                                    new SourceSpec(STREAM_ADDON + "movie/amp.json", PLAT_PRIME, false, false),
                                    new SourceSpec(STREAM_ADDON + "series/amp.json", PLAT_PRIME, true, false),
                                    new SourceSpec(STREAM_ADDON + "movie/hbm.json", PLAT_MAX, false, false),
                                    new SourceSpec(STREAM_ADDON + "series/hbm.json", PLAT_MAX, true, false),
                                    new SourceSpec(STREAM_ADDON + "movie/dnp.json", PLAT_DISNEY, false, false),
                                    new SourceSpec(STREAM_ADDON + "series/dnp.json", PLAT_DISNEY, true, false),
                                    new SourceSpec(CINEMETA + "/catalog/movie/top.json", PLAT_CINEMA, false, false),
                                    new SourceSpec(CINEMETA + "/catalog/series/top.json", PLAT_CINEMA, true, false),
                                    new SourceSpec(CINEMETA + "/catalog/movie/year/genre=2025.json", PLAT_CINEMA, false, false),
                                    new SourceSpec(CINEMETA + "/catalog/movie/year/genre=2026.json", PLAT_CINEMA, false, false),
                                    new SourceSpec(CINEMETA + "/catalog/series/year/genre=2025.json", PLAT_CINEMA, true, false),
                                    new SourceSpec(CINEMETA + "/catalog/series/year/genre=2026.json", PLAT_CINEMA, true, false),
                                    new SourceSpec("https://itunes.apple.com/br/rss/topmovies/limit=45/json", PLAT_CINEMA, false, true)
                            }
                            : new SourceSpec[]{
                                    new SourceSpec(CINEMETA + "/catalog/movie/top.json", PLAT_CINEMA, false, false),
                                    new SourceSpec(CINEMETA + "/catalog/series/top.json", PLAT_CINEMA, true, false),
                                    new SourceSpec(STREAM_ADDON + "movie/nfx.json", PLAT_NETFLIX, false, false),
                                    new SourceSpec(STREAM_ADDON + "series/atp.json", PLAT_APPLE, true, false),
                                    new SourceSpec(STREAM_ADDON + "movie/dnp.json", PLAT_DISNEY, false, false)
                            };

                    List<Future<List<MediaItem>>> futures = new ArrayList<Future<List<MediaItem>>>();
                    for (final SourceSpec spec : specs) {
                        futures.add(pool.submit(new Callable<List<MediaItem>>() {
                            @Override
                            public List<MediaItem> call() {
                                try {
                                    String raw = httpGet(spec.url);
                                    if (spec.isItunesBr) return parseItunesBrFeed(raw);
                                    return parseStremioMetas(raw, spec.platform, spec.isSeries);
                                } catch (Exception e) {
                                    return Collections.emptyList();
                                }
                            }
                        }));
                    }

                    pool.shutdown();
                    pool.awaitTermination(22, TimeUnit.SECONDS);

                    Map<String, MediaItem> merged = new LinkedHashMap<String, MediaItem>();
                    for (Future<List<MediaItem>> f : futures) {
                        if (!f.isDone()) continue;
                        List<MediaItem> chunk;
                        try { chunk = f.get(100, TimeUnit.MILLISECONDS); }
                        catch (Exception e) { continue; }
                        for (MediaItem item : chunk) {
                            String key = (item.isSeries ? "S:" : "M:") + (item.id.startsWith("tt") ? item.id : item.title.toLowerCase(Locale.US));
                            MediaItem prev = merged.get(key);
                            if (prev == null) {
                                merged.put(key, item);
                            } else {
                                mergeInto(prev, item);
                            }
                        }
                    }

                    final List<MediaItem> finalItems = new ArrayList<MediaItem>(merged.values());
                    sortByMostRecentReleasedFirst(finalItems);

                    if (!finalItems.isEmpty()) {
                        cachedCatalog = finalItems;
                        if (fullDeepLoad) fullProvidersLoaded = true;
                        List<MediaItem> toDisk = finalItems.size() > 450 ? finalItems.subList(0, 450) : finalItems;
                        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                                .edit().putString(KEY_CACHE, writeJsonList(toDisk)).apply();
                    }

                    isFetching = false;
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!finalItems.isEmpty()) {
                                cb.onLoaded(finalItems);
                            } else if (cachedCatalog != null && !cachedCatalog.isEmpty()) {
                                cb.onLoaded(new ArrayList<MediaItem>(cachedCatalog));
                            } else {
                                cb.onError("Sem conexao com o catalogo. Verifique o Wi-Fi no topo da tela.");
                            }
                        }
                    });
                } catch (final Exception ex) {
                    pool.shutdownNow();
                    isFetching = false;
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            if (cachedCatalog != null && !cachedCatalog.isEmpty()) {
                                cb.onLoaded(new ArrayList<MediaItem>(cachedCatalog));
                            } else {
                                cb.onError("Conecte ao Wi-Fi para carregar os filmes e series (" + ex.getClass().getSimpleName() + ")");
                            }
                        }
                    });
                }
            }
        }).start();
    }

    private static void mergeInto(MediaItem target, MediaItem extra) {
        for (String p : extra.platforms) {
            if (!p.equals(PLAT_CINEMA) && !target.platforms.contains(p)) {
                target.platforms.remove(PLAT_CINEMA);
                target.platforms.add(p);
            } else if (target.platforms.isEmpty() && !target.platforms.contains(p)) {
                target.platforms.add(p);
            }
        }
        for (String g : extra.genresPt) {
            if (!target.genresPt.contains(g)) target.genresPt.add(g);
        }
    }

    private static String mapPtGenreToCinemeta(String pt) {
        if ("Ficcao Cientifica".equals(pt)) return "Sci-Fi";
        if ("Suspense".equals(pt)) return "Thriller";
        if ("Terror".equals(pt)) return "Horror";
        if ("Acao".equals(pt)) return "Action";
        if ("Comedia".equals(pt)) return "Comedy";
        if ("Policial".equals(pt)) return "Crime";
        if ("Aventura".equals(pt)) return "Adventure";
        if ("Fantasia".equals(pt)) return "Fantasy";
        if ("Documentario".equals(pt)) return "Documentary";
        if ("Drama".equals(pt)) return "Drama";
        if ("Romance".equals(pt)) return "Romance";
        return null;
    }

    private static int[] yearsForEra(String era) {
        if (ERA_2025_2026.equals(era)) return new int[]{2026, 2025};
        if (ERA_2020_2024.equals(era)) return new int[]{2024, 2023, 2022, 2021, 2020};
        if (ERA_2015_2019.equals(era)) return new int[]{2019, 2018, 2017, 2016, 2015};
        if (ERA_2010_2014.equals(era)) return new int[]{2014, 2013, 2012, 2011, 2010};
        if (ERA_2000_2009.equals(era)) return new int[]{2009, 2007, 2005, 2003, 2000};
        if (ERA_90S.equals(era))       return new int[]{1999, 1997, 1995, 1993, 1990};
        return new int[0];
    }

    private static boolean matchesEra(int yearInt, Set<String> eras) {
        if (eras.isEmpty()) return true;
        if (yearInt <= 0) return false;
        for (String era : eras) {
            if (ERA_2025_2026.equals(era) && yearInt >= 2025 && yearInt <= 2027) return true;
            if (ERA_2020_2024.equals(era) && yearInt >= 2020 && yearInt <= 2024) return true;
            if (ERA_2015_2019.equals(era) && yearInt >= 2015 && yearInt <= 2019) return true;
            if (ERA_2010_2014.equals(era) && yearInt >= 2010 && yearInt <= 2014) return true;
            if (ERA_2000_2009.equals(era) && yearInt >= 2000 && yearInt <= 2009) return true;
            if (ERA_90S.equals(era)       && yearInt <= 1999) return true;
        }
        return false;
    }

    /**
     * Deep on-demand library expansion when the user picks specific Genres, Eras/Years or High IMDb:
     * Fetches dedicated Cinemeta genre pages (skip=0, 50, 100 + imdbRating) and year catalogs in parallel
     * so filtered results return 150-250+ real titles instead of only the ~20 that happened to be in the top general feed!
     */
    public static void fetchDeepForFilter(final Context ctx, final FilterQuery q, final CatalogCallback cb) {
        if (q == null || q.categoryMode == MODE_FAVORITES || q.categoryMode == MODE_SUGGESTIONS) return;
        if (q.categoryMode == MODE_KIDS) {
            fetchDeepForKids(ctx, cb);
            return;
        }
        final boolean isSeries = (q.categoryMode == MODE_SERIES);
        final String mediaType = isSeries ? "series" : "movie";

        final List<SourceSpec> pending = new ArrayList<SourceSpec>();
        for (String gPt : q.selectedGenres) {
            String cg = mapPtGenreToCinemeta(gPt);
            if (cg == null) continue;
            String[] urls = {
                    CINEMETA + "/catalog/" + mediaType + "/top/genre=" + cg + ".json",
                    CINEMETA + "/catalog/" + mediaType + "/top/genre=" + cg + "&skip=50.json",
                    CINEMETA + "/catalog/" + mediaType + "/top/genre=" + cg + "&skip=100.json",
                    CINEMETA + "/catalog/" + mediaType + "/imdbRating/genre=" + cg + ".json"
            };
            for (String u : urls) {
                if (fetchedDeepUrls.add(u)) pending.add(new SourceSpec(u, PLAT_CINEMA, isSeries, false));
            }
        }

        for (String era : q.selectedEras) {
            for (int yr : yearsForEra(era)) {
                String u = CINEMETA + "/catalog/" + mediaType + "/year/genre=" + yr + ".json";
                if (fetchedDeepUrls.add(u)) pending.add(new SourceSpec(u, PLAT_CINEMA, isSeries, false));
            }
        }

        if (q.minImdb >= 7.0 && q.selectedGenres.isEmpty()) {
            String u1 = CINEMETA + "/catalog/" + mediaType + "/imdbRating.json";
            String u2 = CINEMETA + "/catalog/" + mediaType + "/imdbRating&skip=50.json";
            if (fetchedDeepUrls.add(u1)) pending.add(new SourceSpec(u1, PLAT_CINEMA, isSeries, false));
            if (fetchedDeepUrls.add(u2)) pending.add(new SourceSpec(u2, PLAT_CINEMA, isSeries, false));
        }

        if (pending.isEmpty()) return;

        new Thread(new Runnable() {
            @Override
            public void run() {
                ExecutorService pool = Executors.newFixedThreadPool(5);
                try {
                    List<Future<List<MediaItem>>> futures = new ArrayList<Future<List<MediaItem>>>();
                    for (final SourceSpec spec : pending) {
                        futures.add(pool.submit(new Callable<List<MediaItem>>() {
                            @Override
                            public List<MediaItem> call() {
                                try {
                                    return parseStremioMetas(httpGet(spec.url), spec.platform, spec.isSeries);
                                } catch (Exception e) {
                                    fetchedDeepUrls.remove(spec.url);
                                    return Collections.emptyList();
                                }
                            }
                        }));
                    }
                    pool.shutdown();
                    pool.awaitTermination(14, TimeUnit.SECONDS);

                    Map<String, MediaItem> merged = new LinkedHashMap<String, MediaItem>();
                    for (MediaItem existing : getCachedCatalogSnapshot(ctx)) {
                        String key = (existing.isSeries ? "S:" : "M:") + (existing.id.startsWith("tt") ? existing.id : existing.title.toLowerCase(Locale.US));
                        merged.put(key, existing);
                    }

                    int added = 0;
                    for (Future<List<MediaItem>> f : futures) {
                        if (!f.isDone()) continue;
                        List<MediaItem> chunk;
                        try { chunk = f.get(100, TimeUnit.MILLISECONDS); }
                        catch (Exception e) { continue; }
                        for (MediaItem item : chunk) {
                            String key = (item.isSeries ? "S:" : "M:") + (item.id.startsWith("tt") ? item.id : item.title.toLowerCase(Locale.US));
                            MediaItem prev = merged.get(key);
                            if (prev == null) {
                                merged.put(key, item);
                                added++;
                            } else {
                                mergeInto(prev, item);
                            }
                        }
                    }

                    if (added > 0) {
                        final List<MediaItem> updated = new ArrayList<MediaItem>(merged.values());
                        sortByMostRecentReleasedFirst(updated);
                        cachedCatalog = updated;
                        MAIN.post(new Runnable() {
                            @Override public void run() { cb.onLoaded(updated); }
                        });
                    }
                } catch (Exception ignored) {
                    pool.shutdownNow();
                }
            }
        }).start();
    }

    /**
     * Expands Kids library with both Kids Movies (Animation + Family) AND Episodic Kids Cartoons/Series
     * so switching between 'Filmes Infantis' and 'Desenhos de Episodios' in Kids has rich catalogs for both!
     */
    public static void fetchDeepForKids(final Context ctx, final CatalogCallback cb) {
        final List<SourceSpec> pending = new ArrayList<SourceSpec>();
        SourceSpec[] kidsSources = new SourceSpec[]{
                new SourceSpec(CINEMETA + "/catalog/movie/top/genre=Animation.json", PLAT_CINEMA, false, false),
                new SourceSpec(CINEMETA + "/catalog/movie/top/genre=Family.json", PLAT_CINEMA, false, false),
                new SourceSpec(CINEMETA + "/catalog/series/top/genre=Animation.json", PLAT_CINEMA, true, false),
                new SourceSpec(CINEMETA + "/catalog/series/top/genre=Family.json", PLAT_CINEMA, true, false),
                new SourceSpec(CINEMETA + "/catalog/series/top/genre=Kids.json", PLAT_CINEMA, true, false),
                new SourceSpec(STREAM_ADDON + "movie/dnp.json", PLAT_DISNEY, false, false),
                new SourceSpec(STREAM_ADDON + "series/dnp.json", PLAT_DISNEY, true, false)
        };
        for (SourceSpec s : kidsSources) {
            if (fetchedDeepUrls.add(s.url)) pending.add(s);
        }
        if (pending.isEmpty()) return;
        runParallelExpansionSpecs(ctx, pending, cb);
    }

    /**
     * Expands deep acclaimed Movies + Series across the user's top profile genres so the
     * Sugestoes engine can evaluate 400-700+ high-affinity works!
     */
    public static void fetchDeepForProfileGenres(final Context ctx, final List<String> genresPt, final CatalogCallback cb) {
        final List<SourceSpec> pending = new ArrayList<SourceSpec>();
        SourceSpec[] baseSpecs = new SourceSpec[]{
                new SourceSpec(CINEMETA + "/catalog/series/imdbRating.json", PLAT_CINEMA, true, false),
                new SourceSpec(CINEMETA + "/catalog/movie/imdbRating.json", PLAT_CINEMA, false, false),
                new SourceSpec(STREAM_ADDON + "series/atp.json", PLAT_APPLE, true, false),
                new SourceSpec(STREAM_ADDON + "series/nfx.json", PLAT_NETFLIX, true, false),
                new SourceSpec(STREAM_ADDON + "series/hbm.json", PLAT_MAX, true, false),
                new SourceSpec(STREAM_ADDON + "series/amp.json", PLAT_PRIME, true, false)
        };
        for (SourceSpec s : baseSpecs) {
            if (fetchedDeepUrls.add(s.url)) pending.add(s);
        }
        if (genresPt != null) {
            int count = 0;
            for (String gPt : genresPt) {
                if (count >= 3) break;
                String cg = mapPtGenreToCinemeta(gPt);
                if (cg == null) continue;
                count++;
                String[] urlsSeries = {
                        CINEMETA + "/catalog/series/top/genre=" + cg + ".json",
                        CINEMETA + "/catalog/series/imdbRating/genre=" + cg + ".json"
                };
                for (String u : urlsSeries) {
                    if (fetchedDeepUrls.add(u)) pending.add(new SourceSpec(u, PLAT_CINEMA, true, false));
                }
                String[] urlsMovies = {
                        CINEMETA + "/catalog/movie/top/genre=" + cg + ".json",
                        CINEMETA + "/catalog/movie/imdbRating/genre=" + cg + ".json"
                };
                for (String u : urlsMovies) {
                    if (fetchedDeepUrls.add(u)) pending.add(new SourceSpec(u, PLAT_CINEMA, false, false));
                }
            }
        }
        if (pending.isEmpty()) return;
        runParallelExpansionSpecs(ctx, pending, cb);
    }

    private static void runParallelExpansionSpecs(final Context ctx, final List<SourceSpec> pending, final CatalogCallback cb) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                ExecutorService pool = Executors.newFixedThreadPool(5);
                try {
                    List<Future<List<MediaItem>>> futures = new ArrayList<Future<List<MediaItem>>>();
                    for (final SourceSpec spec : pending) {
                        futures.add(pool.submit(new Callable<List<MediaItem>>() {
                            @Override
                            public List<MediaItem> call() {
                                try {
                                    return parseStremioMetas(httpGet(spec.url), spec.platform, spec.isSeries);
                                } catch (Exception e) {
                                    fetchedDeepUrls.remove(spec.url);
                                    return Collections.emptyList();
                                }
                            }
                        }));
                    }
                    pool.shutdown();
                    pool.awaitTermination(15, TimeUnit.SECONDS);

                    Map<String, MediaItem> merged = new LinkedHashMap<String, MediaItem>();
                    for (MediaItem existing : getCachedCatalogSnapshot(ctx)) {
                        String key = (existing.isSeries ? "S:" : "M:") + (existing.id.startsWith("tt") ? existing.id : existing.title.toLowerCase(Locale.US));
                        merged.put(key, existing);
                    }

                    int added = 0;
                    for (Future<List<MediaItem>> f : futures) {
                        if (!f.isDone()) continue;
                        List<MediaItem> chunk;
                        try { chunk = f.get(100, TimeUnit.MILLISECONDS); }
                        catch (Exception e) { continue; }
                        for (MediaItem item : chunk) {
                            String key = (item.isSeries ? "S:" : "M:") + (item.id.startsWith("tt") ? item.id : item.title.toLowerCase(Locale.US));
                            MediaItem prev = merged.get(key);
                            if (prev == null) {
                                merged.put(key, item);
                                added++;
                            } else {
                                mergeInto(prev, item);
                            }
                        }
                    }

                    if (added > 0) {
                        final List<MediaItem> updated = new ArrayList<MediaItem>(merged.values());
                        sortByMostRecentReleasedFirst(updated);
                        cachedCatalog = updated;
                        if (cb != null) {
                            MAIN.post(new Runnable() {
                                @Override public void run() { cb.onLoaded(updated); }
                            });
                        }
                    }
                } catch (Exception ignored) {
                    pool.shutdownNow();
                }
            }
        }).start();
    }

    /**
     * Multi-select filter engine combining Category (Filmes / Series / Kids / Favoritos),
     * Anti-Animation/Anime guard, Streaming Platforms, Multiple Styles/Genres, and IMDb rating.
     */
    public static List<MediaItem> filterCatalog(Context ctx, List<MediaItem> source, final FilterQuery q) {
        if (q.categoryMode == MODE_FAVORITES) {
            return getFavorites(ctx);
        }

        List<MediaItem> out = new ArrayList<MediaItem>();
        if (source == null) return out;

        final Map<String, Integer> matchScores = new LinkedHashMap<String, Integer>();

        for (MediaItem m : source) {
            // 1. Category partition: Filmes vs Series vs Kids
            if (q.categoryMode == MODE_KIDS) {
                if (!m.isKidsContent) continue;
                if (q.kidsTypeFilter == KIDS_MOVIES && m.isSeries) continue;
                if (q.kidsTypeFilter == KIDS_SERIES && !m.isSeries) continue;
            } else if (q.categoryMode == MODE_MOVIES) {
                if (m.isSeries) continue;
                if (q.excludeAnimationAndAnime && m.isAnimatedOrAnime) continue;
            } else if (q.categoryMode == MODE_SERIES) {
                if (!m.isSeries) continue;
                if (q.excludeAnimationAndAnime && m.isAnimatedOrAnime) continue;
            }

            // 2. Minimum IMDb Rating & Era/Year filter
            if (q.minImdb > 0.01 && m.imdbRating < q.minImdb) {
                continue;
            }
            if (!matchesEra(m.yearInt, q.selectedEras)) {
                continue;
            }

            // 3. Streaming Platform multi-select (OR across chosen streamings: e.g. Apple TV+ or Netflix)
            if (!q.selectedPlatforms.isEmpty()) {
                boolean platHit = false;
                for (String p : m.platforms) {
                    if (q.selectedPlatforms.contains(p)) {
                        platHit = true;
                        break;
                    }
                }
                if (!platHit) continue;
            }

            // 4. Genre / Style multi-select (e.g. Suspense + Drama) — skipped in Kids mode where format selector replaces adult styles
            int genreHits = 0;
            if (q.categoryMode != MODE_KIDS && !q.selectedGenres.isEmpty()) {
                for (String wanted : q.selectedGenres) {
                    if (m.genresPt.contains(wanted)) genreHits++;
                }
                if (q.requireAllGenres) {
                    if (genreHits < q.selectedGenres.size()) continue;
                } else {
                    if (genreHits == 0) continue;
                }
            }

            out.add(m);
            matchScores.put(m.id + "_" + m.title, genreHits);
        }

        final String todayIso = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());

        Collections.sort(out, new Comparator<MediaItem>() {
            @Override
            public int compare(MediaItem a, MediaItem b) {
                // If multiple genres selected, items matching MORE of the selected genres come first!
                if (q.selectedGenres.size() > 1 && !q.requireAllGenres) {
                    int sa = matchScores.containsKey(a.id + "_" + a.title) ? matchScores.get(a.id + "_" + a.title) : 0;
                    int sb = matchScores.containsKey(b.id + "_" + b.title) ? matchScores.get(b.id + "_" + b.title) : 0;
                    if (sa != sb) return sb - sa;
                }
                if (q.sortByImdb || q.minImdb >= 7.5) {
                    int cmp = Double.compare(b.imdbRating, a.imdbRating);
                    if (cmp != 0) return cmp;
                }
                return compareReleasedPreferNotFuture(a, b, todayIso);
            }
        });

        return out;
    }

    private static void sortByMostRecentReleasedFirst(List<MediaItem> list) {
        final String todayIso = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        Collections.sort(list, new Comparator<MediaItem>() {
            @Override
            public int compare(MediaItem a, MediaItem b) {
                return compareReleasedPreferNotFuture(a, b, todayIso);
            }
        });
    }

    private static int compareReleasedPreferNotFuture(MediaItem a, MediaItem b, String todayIso) {
        // Avoid putting unreleased far-future titles (no IMDb yet) ahead of actual current releases
        boolean aFuture = !a.releaseDate.isEmpty() && a.releaseDate.compareTo(todayIso) > 0 && a.imdbRating <= 0.0;
        boolean bFuture = !b.releaseDate.isEmpty() && b.releaseDate.compareTo(todayIso) > 0 && b.imdbRating <= 0.0;
        if (aFuture != bFuture) return aFuture ? 1 : -1;

        if (a.yearInt != b.yearInt) return b.yearInt - a.yearInt;
        int d = b.releaseDate.compareTo(a.releaseDate);
        if (d != 0) return d;
        return Double.compare(b.imdbRating, a.imdbRating);
    }

    // --- Rigorous Anti-Animation & Anti-Japanese-Anime Classifier ---
    private static boolean detectAnimatedOrAnime(List<String> rawGenres, String country, String title, String summary, String extraType) {
        String gJoin = rawGenres.toString().toLowerCase(Locale.US);
        if (gJoin.contains("animation") || gJoin.contains("anima") || gJoin.contains("anime")
                || gJoin.contains("cartoon") || gJoin.contains("kids") || gJoin.contains("children")
                || gJoin.contains("infantil")) {
            return true;
        }
        if (extraType != null && extraType.toLowerCase(Locale.US).contains("animation")) {
            return true;
        }

        String text = ((title != null ? title : "") + " " + (summary != null ? summary : "")).toLowerCase(Locale.US);
        String cLow = country != null ? country.toLowerCase(Locale.US) : "";

        String[] animeMarkers = {
                "anime", "manga", "shonen", "shounen", "isekai", "gundam", "evangelion",
                "naruto", "dragon ball", "one piece", "jujutsu kaisen", "demon slayer",
                "kimetsu", "attack on titan", "shingeki", "bleach", "my hero academia",
                "chainsaw man", "solo leveling", "pokemon", "digimon", "crunchyroll",
                "studio ghibli", "toei animation", "mappa", "ufotable", "sailor moon",
                "blue lock", "haikyu", "hunter x hunter", "fullmetal alchemist", "spy x family",
                "frieren", "dandadan", "kaiju no. 8", "sakamoto days"
        };
        for (String kw : animeMarkers) {
            if (text.contains(kw)) return true;
        }

        if (cLow.contains("japan") && (text.contains("animated") || text.contains("shinigami")
                || text.contains("ninja") || text.contains("high school student") && gJoin.contains("sci-fi") && gJoin.contains("fantasy"))) {
            return true;
        }
        return false;
    }

    private static boolean detectKidsContent(List<String> rawGenres, boolean isAnim, String title, String summary) {
        String gJoin = rawGenres.toString().toLowerCase(Locale.US);
        String text = ((title != null ? title : "") + " " + (summary != null ? summary : "")).toLowerCase(Locale.US);

        String[] adultAnimBlacklist = {
                "rick and morty", "south park", "family guy", "american dad", "invincible",
                "hazbin hotel", "helluva boss", "arcane", "attack on titan", "shingeki",
                "chainsaw man", "jujutsu kaisen", "demon slayer", "kimetsu", "berserk",
                "cyberpunk", "castlevania", "bojack", "big mouth", "vox machina",
                "blue eye samurai", "love, death", "harley quinn", "archer", "primal",
                "vinland saga", "death note", "tokyo ghoul", "parasyte", "goblin slayer",
                "serial killer", "gore", "cartel"
        };
        for (String bad : adultAnimBlacklist) {
            if (text.contains(bad)) return false;
        }

        boolean violentAdult = gJoin.contains("horror") || gJoin.contains("terror")
                || gJoin.contains("crime") || gJoin.contains("thriller");
        if (violentAdult && !gJoin.contains("family") && !gJoin.contains("kids") && !gJoin.contains("children")) {
            return false;
        }
        return isAnim || gJoin.contains("family") || gJoin.contains("família")
                || gJoin.contains("familia") || gJoin.contains("kids") || gJoin.contains("children")
                || gJoin.contains("infantil");
    }

    private static List<String> translateGenresToPt(List<String> rawGenres) {
        List<String> out = new ArrayList<String>();
        for (String raw : rawGenres) {
            String g = raw.toLowerCase(Locale.US).trim();
            String mapped = null;
            if (g.contains("thriller") || g.contains("mystery") || g.contains("suspense")) mapped = "Suspense";
            else if (g.contains("sci-fi") || g.contains("science") || g.contains("ficção") || g.contains("ficcao")) mapped = "Ficcao Cientifica";
            else if (g.contains("drama")) mapped = "Drama";
            else if (g.contains("action") || g.contains("ação") || g.contains("acao")) mapped = "Acao";
            else if (g.contains("horror") || g.contains("terror")) mapped = "Terror";
            else if (g.contains("comedy") || g.contains("comédia") || g.contains("comedia")) mapped = "Comedia";
            else if (g.contains("crime") || g.contains("policial")) mapped = "Policial";
            else if (g.contains("adventure") || g.contains("aventura")) mapped = "Aventura";
            else if (g.contains("romance")) mapped = "Romance";
            else if (g.contains("fantasy") || g.contains("fantasia")) mapped = "Fantasia";
            else if (g.contains("document")) mapped = "Documentario";
            else if (g.contains("animation") || g.contains("anima") || g.contains("anime")) mapped = "Animacao";
            else if (g.contains("family") || g.contains("família") || g.contains("familia") || g.contains("kids") || g.contains("infantil")) mapped = "Familia";

            if (mapped != null && !out.contains(mapped)) out.add(mapped);
        }
        return out;
    }

    private static List<MediaItem> parseStremioMetas(String json, String platform, boolean isSeries) throws Exception {
        List<MediaItem> list = new ArrayList<MediaItem>();
        JSONObject root = new JSONObject(json);
        JSONArray metas = root.optJSONArray("metas");
        if (metas == null) return list;

        for (int i = 0; i < metas.length(); i++) {
            JSONObject m = metas.getJSONObject(i);
            MediaItem parsed = parseSingleStremioMeta(m, platform, isSeries);
            if (parsed != null) list.add(parsed);
        }
        return list;
    }

    private static MediaItem parseSingleStremioMeta(JSONObject m, String platform, boolean isSeries) {
        if (m == null) return null;
        String title = m.optString("name", "").trim();
        String poster = m.optString("poster", "").trim();
        if (title.isEmpty() || poster.isEmpty()) return null;

        String id = m.optString("imdb_id", m.optString("id", "st_" + title.hashCode()));
        double imdb = parseDoubleSafe(m.optString("imdbRating", ""));
        String rel = m.optString("released", "");
        if (rel.length() >= 10) rel = rel.substring(0, 10);
        if (rel.isEmpty()) {
            String y = extractFourDigitYear(m.optString("year", m.optString("releaseInfo", "")));
            if (!y.isEmpty()) rel = y + "-01-01";
        }

        String country = m.optString("country", "");
        String summary = m.optString("description", "");
        String backdrop = m.optString("background", "").trim();
        if (backdrop.isEmpty() && id.startsWith("tt")) {
            backdrop = "https://images.metahub.space/background/medium/" + id + "/img";
        }

        String creator = "";
        JSONArray dirs = m.optJSONArray("director");
        if (dirs != null && dirs.length() > 0) creator = dirs.optString(0, "");
        if (creator.isEmpty()) {
            JSONArray cast = m.optJSONArray("cast");
            if (cast != null && cast.length() > 0) creator = cast.optString(0, "");
        }

        List<String> rawGenres = new ArrayList<String>();
        JSONArray gs = m.optJSONArray("genres");
        if (gs == null) gs = m.optJSONArray("genre");
        if (gs != null) {
            for (int g = 0; g < gs.length(); g++) {
                String val = gs.optString(g, "");
                if (!val.isEmpty()) rawGenres.add(val);
            }
        }

        boolean isAnim = detectAnimatedOrAnime(rawGenres, country, title, summary, null);
        boolean isKids = detectKidsContent(rawGenres, isAnim, title, summary);
        List<String> genresPt = translateGenresToPt(rawGenres);

        List<String> plats = new ArrayList<String>();
        if (platform != null && !platform.isEmpty()) plats.add(platform);

        return new MediaItem(id, title, creator, genresPt, plats, imdb, rel, country, summary, poster, backdrop, isSeries, isAnim, isKids, 0L);
    }

    private static List<MediaItem> parseItunesBrFeed(String json) throws Exception {
        List<MediaItem> items = new ArrayList<MediaItem>();
        JSONObject feed = new JSONObject(json).optJSONObject("feed");
        JSONArray entries = feed != null ? feed.optJSONArray("entry") : null;
        if (entries == null) return items;

        for (int i = 0; i < entries.length(); i++) {
            JSONObject e = entries.getJSONObject(i);
            String title = optLabel(e, "im:name");
            if (title.isEmpty()) continue;
            String artist = optLabel(e, "im:artist");
            String summary = optLabel(e, "summary");
            String rel = optLabel(e, "im:releaseDate");
            if (rel.length() >= 10) rel = rel.substring(0, 10);

            List<String> rawGenres = new ArrayList<String>();
            JSONObject cat = e.optJSONObject("category");
            if (cat != null && cat.optJSONObject("attributes") != null) {
                rawGenres.add(cat.optJSONObject("attributes").optString("label", "Filme"));
            }

            String id = "itbr_" + title.hashCode();
            JSONObject idObj = e.optJSONObject("id");
            if (idObj != null && idObj.optJSONObject("attributes") != null) {
                id = "itbr_" + idObj.optJSONObject("attributes").optString("im:id", id);
            }

            String poster = "";
            JSONArray imgs = e.optJSONArray("im:image");
            if (imgs != null && imgs.length() > 0) {
                poster = imgs.getJSONObject(imgs.length() - 1).optString("label", "")
                        .replace("115x170bb", "400x600bb")
                        .replace("113x170bb", "400x600bb")
                        .replace("170x170bb", "400x600bb");
            }

            boolean isAnim = detectAnimatedOrAnime(rawGenres, "", title, summary, null);
            boolean isKids = detectKidsContent(rawGenres, isAnim, title, summary);
            List<String> genresPt = translateGenresToPt(rawGenres);
            List<String> plats = new ArrayList<String>();
            plats.add(PLAT_CINEMA);

            items.add(new MediaItem(id, title, artist, genresPt, plats, 0.0, rel, "", summary, poster, false, isAnim, isKids, 0L));
        }
        return items;
    }

    // --- Online Search (Respecting Anti-Anime / Anti-Animation Filter!) ---
    public static void searchOnline(final Context ctx, final String query, final boolean excludeAnimAndAnime, final CatalogCallback cb) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<MediaItem> results = new ArrayList<MediaItem>();
                Set<String> seen = new HashSet<String>();
                String qLow = query.toLowerCase(Locale.US).trim();

                // 1. Search rich in-memory catalog first (already has IMDb, Streaming & Genres!)
                List<MediaItem> local = getCachedCatalogSnapshot(ctx);
                for (MediaItem m : local) {
                    if (excludeAnimAndAnime && m.isAnimatedOrAnime) continue;
                    if (m.title.toLowerCase(Locale.US).contains(qLow)
                            || m.creator.toLowerCase(Locale.US).contains(qLow)
                            || m.genreDisplay.toLowerCase(Locale.US).contains(qLow)) {
                        if (seen.add((m.isSeries ? "S:" : "M:") + m.title.toLowerCase(Locale.US))) {
                            results.add(m);
                        }
                    }
                }

                // 2. Cinemeta Movie Search + parallel /meta enrichment for real IMDb & country/genres
                try {
                    String enc = URLEncoder.encode(query, "UTF-8");
                    String sJson = httpGet(CINEMETA + "/catalog/movie/top/search=" + enc + ".json");
                    JSONArray metas = new JSONObject(sJson).optJSONArray("metas");
                    if (metas != null) {
                        int lim = Math.min(metas.length(), 8);
                        for (int i = 0; i < lim; i++) {
                            String tt = metas.getJSONObject(i).optString("id", "");
                            if (!tt.startsWith("tt")) continue;
                            try {
                                String mJson = httpGet(CINEMETA + "/meta/movie/" + tt + ".json");
                                MediaItem full = parseSingleStremioMeta(new JSONObject(mJson).optJSONObject("meta"), PLAT_CINEMA, false);
                                if (full != null) {
                                    if (excludeAnimAndAnime && full.isAnimatedOrAnime) continue;
                                    if (seen.add("M:" + full.title.toLowerCase(Locale.US))) results.add(full);
                                }
                            } catch (Exception ignored) {}
                        }
                    }
                } catch (Exception ignored) {}

                // 3. TVMaze Series Search (includes real rating, webChannel platform, language=Japanese & type=Animation!)
                try {
                    String enc = URLEncoder.encode(query, "UTF-8");
                    String json = httpGet("https://api.tvmaze.com/search/shows?q=" + enc);
                    JSONArray arr = new JSONArray(json);
                    for (int i = 0; i < Math.min(arr.length(), 14); i++) {
                        JSONObject show = arr.getJSONObject(i).optJSONObject("show");
                        if (show == null) continue;
                        String title = show.optString("name", "").trim();
                        if (title.isEmpty()) continue;

                        String showType = show.optString("type", "");
                        String lang = show.optString("language", "");
                        List<String> rawG = new ArrayList<String>();
                        JSONArray gs = show.optJSONArray("genres");
                        if (gs != null) for (int g = 0; g < gs.length(); g++) rawG.add(gs.optString(g, ""));

                        String summary = show.optString("summary", "").replaceAll("<[^>]+>", "").trim();
                        boolean isAnim = detectAnimatedOrAnime(rawG, "Japanese".equalsIgnoreCase(lang) ? "Japan" : "", title, summary, showType);
                        if ("Japanese".equalsIgnoreCase(lang) && "Animation".equalsIgnoreCase(showType)) isAnim = true;
                        if (excludeAnimAndAnime && isAnim) continue;

                        if (!seen.add("S:" + title.toLowerCase(Locale.US))) continue;

                        double rating = 0.0;
                        JSONObject rObj = show.optJSONObject("rating");
                        if (rObj != null && !rObj.isNull("average")) rating = rObj.optDouble("average", 0.0);

                        List<String> plats = new ArrayList<String>();
                        JSONObject wc = show.optJSONObject("webChannel");
                        if (wc != null) {
                            String wn = wc.optString("name", "");
                            String mappedP = mapWebChannelName(wn);
                            if (!mappedP.isEmpty()) plats.add(mappedP);
                        }

                        String poster = "";
                        JSONObject img = show.optJSONObject("image");
                        if (img != null) poster = img.optString("original", img.optString("medium", ""));
                        if (poster.isEmpty()) continue;

                        String rel = show.optString("premiered", "");
                        boolean isKids = detectKidsContent(rawG, isAnim, title, summary);
                        results.add(new MediaItem(
                                "tv_" + show.optInt("id", i), title, "Serie",
                                translateGenresToPt(rawG), plats, rating, rel, lang, summary, poster,
                                true, isAnim, isKids, 0L));
                    }
                } catch (Exception ignored) {}

                MAIN.post(new Runnable() {
                    @Override public void run() { cb.onLoaded(results); }
                });
            }
        }).start();
    }

    private static String mapWebChannelName(String raw) {
        if (raw == null) return "";
        String l = raw.toLowerCase(Locale.US);
        if (l.contains("apple")) return PLAT_APPLE;
        if (l.contains("netflix")) return PLAT_NETFLIX;
        if (l.contains("prime") || l.contains("amazon")) return PLAT_PRIME;
        if (l.contains("hbo") || l.equals("max")) return PLAT_MAX;
        if (l.contains("disney")) return PLAT_DISNEY;
        return "";
    }

    // --- Favorites & "Vistos por Ultimo na UniTV" Persistence ---
    public static List<MediaItem> getFavorites(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        // Migrate old v3.0 watchlist if v3.1 is empty
        String raw = sp.getString(KEY_FAVS, "");
        if (raw.isEmpty()) raw = sp.getString("watchlist_json", "[]");
        return readJsonList(raw);
    }

    public static boolean isFavorite(Context ctx, String id) {
        for (MediaItem m : getFavorites(ctx)) if (m.id.equals(id)) return true;
        return false;
    }

    public static boolean toggleFavorite(Context ctx, MediaItem item) {
        List<MediaItem> list = getFavorites(ctx);
        boolean removed = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(item.id)) {
                list.remove(i);
                removed = true;
                break;
            }
        }
        if (!removed) list.add(0, item);
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_FAVS, writeJsonList(list)).apply();
        return !removed;
    }

    public static void recordWatchedInUnitv(Context ctx, MediaItem item) {
        if (item == null) return;
        List<MediaItem> hist = getRecentlyWatched(ctx);
        for (int i = hist.size() - 1; i >= 0; i--) {
            if (hist.get(i).id.equals(item.id) || hist.get(i).title.equalsIgnoreCase(item.title)) {
                hist.remove(i);
            }
        }
        item.lastWatchedAt = System.currentTimeMillis();
        hist.add(0, item);
        if (hist.size() > 25) hist = hist.subList(0, 25);
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_HISTORY, writeJsonList(hist)).apply();
    }

    public static List<MediaItem> getRecentlyWatched(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return readJsonList(sp.getString(KEY_HISTORY, "[]"));
    }

    public static void clearRecentlyWatched(Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_HISTORY).apply();
    }

    // --- Bounded-Pool Downsampled Poster Loader + Premeditated Background Prefetcher ---
    public static Bitmap getCachedPosterMemoryOnly(String urlStr) {
        if (urlStr == null || urlStr.isEmpty()) return null;
        Bitmap hit = IMG_CACHE.get(urlStr);
        return (hit != null && !hit.isRecycled()) ? hit : null;
    }

    public static void loadPoster(final String urlStr, final ImageCallback cb) {
        if (urlStr == null || urlStr.isEmpty()) return;
        Bitmap hit = IMG_CACHE.get(urlStr);
        if (hit != null && !hit.isRecycled()) {
            if (cb != null) cb.onBitmap(hit);
            return;
        }
        POSTER_POOL.submit(new Runnable() {
            @Override
            public void run() {
                Bitmap cachedNow = IMG_CACHE.get(urlStr);
                if (cachedNow != null && !cachedNow.isRecycled()) {
                    if (cb != null) {
                        final Bitmap b = cachedNow;
                        MAIN.post(new Runnable() { @Override public void run() { cb.onBitmap(b); } });
                    }
                    return;
                }
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(urlStr).openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(10000);
                    c.setRequestProperty("User-Agent", "Mozilla/5.0");
                    InputStream in = c.getInputStream();
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inPreferredConfig = Bitmap.Config.RGB_565;
                    opts.inSampleSize = 2; // 4x less RAM and 4x faster decode on Amlogic S905D!
                    final Bitmap bmp = BitmapFactory.decodeStream(in, null, opts);
                    in.close();
                    c.disconnect();
                    if (bmp != null) {
                        IMG_CACHE.put(urlStr, bmp);
                        if (cb != null) {
                            MAIN.post(new Runnable() { @Override public void run() { cb.onBitmap(bmp); } });
                        }
                    }
                } catch (Throwable ignored) {}
            }
        });
    }

    public static void prefetchPosters(List<MediaItem> list, int startInclusive, int endExclusive) {
        if (list == null || list.isEmpty()) return;
        int from = Math.max(0, startInclusive);
        int to = Math.min(list.size(), endExclusive);
        for (int i = from; i < to; i++) {
            String u = list.get(i).posterUrl;
            if (u != null && !u.isEmpty() && IMG_CACHE.get(u) == null) {
                loadPoster(u, null);
            }
        }
    }

    /**
     * Loads a true 16:9 widescreen movie/series scene backdrop (HD for Featured Top cards,
     * fast 19 KB 480x270 for 3-col cards) with automatic fallback to posterUrl if unavailable.
     */
    public static void loadWideBackdrop(final MediaItem item, final boolean highRes, final ImageCallback cb) {
        if (item == null) return;
        final String wideUrl = item.getWideBackdropUrl(highRes);
        if (wideUrl.isEmpty()) {
            loadPoster(item.posterUrl, cb);
            return;
        }
        Bitmap hit = IMG_CACHE.get(wideUrl);
        if (hit != null && !hit.isRecycled()) {
            if (cb != null) cb.onBitmap(hit);
            return;
        }
        POSTER_POOL.submit(new Runnable() {
            @Override
            public void run() {
                Bitmap cachedNow = IMG_CACHE.get(wideUrl);
                if (cachedNow != null && !cachedNow.isRecycled()) {
                    if (cb != null) {
                        final Bitmap b = cachedNow;
                        MAIN.post(new Runnable() { @Override public void run() { cb.onBitmap(b); } });
                    }
                    return;
                }
                Bitmap decoded = null;
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(wideUrl).openConnection();
                    c.setConnectTimeout(7000);
                    c.setReadTimeout(9000);
                    c.setRequestProperty("User-Agent", "Mozilla/5.0");
                    if (c.getResponseCode() == 200) {
                        InputStream in = c.getInputStream();
                        BitmapFactory.Options opts = new BitmapFactory.Options();
                        opts.inPreferredConfig = Bitmap.Config.RGB_565;
                        opts.inSampleSize = highRes ? 2 : 1; // 960x540 for Featured, 480x270 for 3-col!
                        decoded = BitmapFactory.decodeStream(in, null, opts);
                        in.close();
                    }
                    c.disconnect();
                } catch (Throwable ignored) {}

                if (decoded != null) {
                    final Bitmap finalBmp = decoded;
                    IMG_CACHE.put(wideUrl, finalBmp);
                    if (cb != null) {
                        MAIN.post(new Runnable() { @Override public void run() { cb.onBitmap(finalBmp); } });
                    }
                } else {
                    // Seamless fallback to poster if this title lacks a 16:9 scene on Metahub
                    loadPoster(item.posterUrl, cb);
                }
            }
        });
    }

    // --- JSON Serialization ---
    private static List<MediaItem> readJsonList(String raw) {
        List<MediaItem> list = new ArrayList<MediaItem>();
        if (raw == null || raw.isEmpty()) return list;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                List<String> gs = new ArrayList<String>();
                JSONArray ga = o.optJSONArray("genresPt");
                if (ga != null) {
                    for (int j = 0; j < ga.length(); j++) gs.add(ga.optString(j));
                } else {
                    String legacyGenre = o.optString("genre", "");
                    if (!legacyGenre.isEmpty()) gs.add(legacyGenre);
                }

                List<String> ps = new ArrayList<String>();
                JSONArray pa = o.optJSONArray("platforms");
                if (pa != null) {
                    for (int j = 0; j < pa.length(); j++) ps.add(pa.optString(j));
                }

                list.add(new MediaItem(
                        o.optString("id"), o.optString("title"), o.optString("creator"),
                        gs, ps, o.optDouble("imdbRating", 0.0),
                        o.optString("releaseDate"), o.optString("country"),
                        o.optString("summary"), o.optString("posterUrl"),
                        o.optString("backdropUrl", ""),
                        o.optBoolean("isSeries", false),
                        o.optBoolean("isAnimatedOrAnime", false),
                        o.optBoolean("isKidsContent", false),
                        o.optLong("lastWatchedAt", 0L)
                ));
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
                JSONArray ga = new JSONArray();
                for (String g : m.genresPt) ga.put(g);
                o.put("genresPt", ga);
                JSONArray pa = new JSONArray();
                for (String p : m.platforms) pa.put(p);
                o.put("platforms", pa);
                o.put("imdbRating", m.imdbRating);
                o.put("releaseDate", m.releaseDate);
                o.put("country", m.country);
                o.put("summary", m.summary);
                o.put("posterUrl", m.posterUrl);
                if (!m.backdropUrl.isEmpty()) o.put("backdropUrl", m.backdropUrl);
                o.put("isSeries", m.isSeries);
                o.put("isAnimatedOrAnime", m.isAnimatedOrAnime);
                o.put("isKidsContent", m.isKidsContent);
                o.put("lastWatchedAt", m.lastWatchedAt);
                arr.put(o);
            }
        } catch (Exception ignored) {}
        return arr.toString();
    }

    private static String extractFourDigitYear(String s) {
        if (s == null) return "";
        for (int i = 0; i <= s.length() - 4; i++) {
            char c0 = s.charAt(i), c1 = s.charAt(i + 1), c2 = s.charAt(i + 2), c3 = s.charAt(i + 3);
            if ((c0 == '1' || c0 == '2') && Character.isDigit(c1) && Character.isDigit(c2) && Character.isDigit(c3)) {
                return s.substring(i, i + 4);
            }
        }
        return "";
    }

    private static int parseYearSafe(String y) {
        if (y == null || y.isEmpty()) return 0;
        try {
            int val = Integer.parseInt(y);
            int maxAllowed = Calendar.getInstance().get(Calendar.YEAR) + 1;
            return val > maxAllowed ? maxAllowed : val;
        } catch (Exception e) {
            return 0;
        }
    }

    private static double parseDoubleSafe(String s) {
        if (s == null || s.isEmpty()) return 0.0;
        try { return Double.parseDouble(s.replace(',', '.').trim()); }
        catch (Exception e) { return 0.0; }
    }

    private static String optLabel(JSONObject parent, String key) {
        JSONObject obj = parent.optJSONObject(key);
        return obj != null ? obj.optString("label", "") : "";
    }

    private static String httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(9000);
        conn.setReadTimeout(12000);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 9; DarkWolFos/3.1)");
        BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        br.close();
        conn.disconnect();
        return sb.toString();
    }
}
