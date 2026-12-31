package com.darkwolf.os;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Xml;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ponte Root Turbo DarkWolFos -> UniTV 4.23.x (com.global.unitviptv) — v3.6.0:
 *
 * Melhorias sobre a v3.5.2 (~55s -> ~6-10s + zero falso-positivo):
 *  1. Salto Direto Root (`am start --activity-clear-top --activity-single-top VodSearchActivity`):
 *     Pula 100% da HomeActivity, do popup "Nova versao" (mBtnCancel), da lupa (mIvSearch) e dos
 *     2 dumps lentos da Home que desperdicavam ~30 segundos!
 *  2. Digitacao Instantanea em Lote Unico (`su` batch) com coordenadas calibradas e auto-atualizaveis
 *     de `ibKeyClear` (226,205), `etSearchInput` (299,94) e `mBtKeySearch` (479,205), paralelizada
 *     com a busca de traducao PT-BR (iTunes BR + TVMaze BR + Wikidata P345 pt-br).
 *  3. `uiautomator dump --compressed` + Parser Hibrido (`rlBroader` OU ancora geometrica `tvVideoName`),
 *     lendo os 10 cards em ~2.2s de primeira.
 *  4. Blindagem Anti-Filme-Errado:
 *     - Compara tokens proprios/raros entre Ingles e Portugues (ex: "Cliff Booth");
 *     - Penaliza sequencias diferentes ("Duna" != "Duna 2" / "Parte 2");
 *     - NUNCA chuta o 1o card se o nome nao bateu E a nota IMDb nao confirmou (para na grade
 *       ja filtrada para o usuario escolher com 1 clique em vez de abrir filme errado!).
 */
public class UnitvAutoNavigator {

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Pattern BOUNDS_PAT = Pattern.compile("\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]");
    private static final ExecutorService LOOKUP_POOL = Executors.newCachedThreadPool();

    public static final String[] UNITV_PACKAGES = {
            "com.global.unitviptv",
            "com.integration.unitviptv",
            "com.unitvandroidtv.unitv",
            "com.chinatech.unitv",
            "com.unitv.pro",
            "comi.fsuni.tv",
            "com.global.unitvmobile",
            "com.unitv.tv",
            "com.unitv.app",
            "com.uvtv.app",
            "com.unitvnet.tv",
            "com.brasiltv.tv"
    };

    private static final String ACT_HOME    = "com.main.ui.activity.HomeActivity";
    private static final String ACT_SEARCH  = "com.vod.ui.activity.VodSearchActivity";
    private static final String ACT_DETAILS = "com.vod.ui.activity.VodDetailsActivity";
    private static final String ACT_RECORD  = "com.mine.ui.activity.MyRecordActivity";

    private static final String PREFS_ROUTES = "darkwolf_unitv_routes_v4";
    private static final String DUMP_FILE = "/data/local/tmp/dw_unitv_ui.xml";
    private static final String TRACE_FILE = "/data/local/tmp/dw_unitv_trace.txt";
    private static final int MIN_ACCEPT_POINTS = 58;
    private static final int MAX_QUERIES = 3;

    // Auto-calibrated coordinates for VodSearchActivity (1920x1080 UI space on S905D/X)
    private static volatile int cachedEtX = 299, cachedEtY = 94;
    private static volatile int cachedClearX = 226, cachedClearY = 205;
    private static volatile int cachedSearchBtnX = 479, cachedSearchBtnY = 205;

    private static final Set<String> STOPWORDS = new HashSet<String>(Arrays.asList(
            "the", "and", "for", "with", "from", "into", "that", "this", "adventures", "adventure",
            "story", "tales", "movie", "film", "series", "new", "further",
            "uma", "uns", "umas", "dos", "das", "nos", "nas", "com", "por", "para", "como",
            "entre", "mais", "novas", "novos", "nova", "novo", "aventuras", "aventura", "filme"
    ));

    private static class TraceLog {
        final long t0 = System.currentTimeMillis();
        final StringBuilder sb = new StringBuilder();

        void add(String msg) {
            long dt = System.currentTimeMillis() - t0;
            String ts = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date());
            sb.append(ts).append(" (+").append(dt).append("ms) ").append(msg).append('\n');
        }

        void flush() {
            try {
                String safe = sb.toString().replace("'", " ").replace("\"", " ");
                execRoot("cat << 'EOF_DW' >> " + TRACE_FILE + "\n" + safe + "EOF_DW");
            } catch (Exception ignored) {}
        }
    }

    private static class UiNode {
        String text = "";
        String resId = "";
        String cls = "";
        String desc = "";
        int x1, y1, x2, y2;

        int cx() { return (x1 + x2) / 2; }
        int cy() { return (y1 + y2) / 2; }
        int w() { return x2 - x1; }
        int h() { return y2 - y1; }
        String shortId() {
            int i = resId.lastIndexOf('/');
            return i >= 0 ? resId.substring(i + 1) : resId;
        }
    }

    private static class Card {
        String name = "";
        String state = "";
        String score = "";
        int x1, y1, x2, y2;
        int points = -1;
    }

    private static class EnrichedPlan {
        List<String> queries = new ArrayList<String>();
        double effectiveImdb = 0.0;
        String director = "";
    }

    public static class LearnedRoute {
        public final String queryAscii;
        public final String cardName;
        public final int tapX;
        public final int tapY;

        LearnedRoute(String queryAscii, String cardName, int tapX, int tapY) {
            this.queryAscii = queryAscii != null ? queryAscii : "";
            this.cardName = cardName != null ? cardName : "";
            this.tapX = tapX;
            this.tapY = tapY;
        }
    }

    private static String primaryRouteKey(CinemaRepository.MediaItem item) {
        String base = (item.id != null && !item.id.isEmpty()) ? item.id : normalizeTitle(item.title);
        return (item.isSeries ? "S:" : "M:") + base;
    }

    private static String titleRouteKey(CinemaRepository.MediaItem item) {
        return (item.isSeries ? "ST:" : "MT:") + normalizeTitle(item.title);
    }

    public static LearnedRoute getLearnedRoute(Context ctx, CinemaRepository.MediaItem item) {
        if (ctx == null || item == null) return null;
        try {
            SharedPreferences sp = ctx.getSharedPreferences(PREFS_ROUTES, Context.MODE_PRIVATE);
            String raw = sp.getString(primaryRouteKey(item), "");
            if (raw == null || raw.isEmpty()) {
                raw = sp.getString(titleRouteKey(item), "");
            }
            if (raw == null || raw.isEmpty()) return null;
            JSONObject o = new JSONObject(raw);
            String cn = o.optString("cardName", "");
            String qa = o.optString("queryAscii", "");
            if (cn.isEmpty() && qa.isEmpty()) return null;
            return new LearnedRoute(qa, cn, o.optInt("tapX", 0), o.optInt("tapY", 0));
        } catch (Exception ignored) {
            return null;
        }
    }

    private static void saveLearnedRoute(Context ctx, CinemaRepository.MediaItem item, String queryAscii, Card c) {
        if (ctx == null || item == null || c == null || c.name.isEmpty()) return;
        try {
            int cx = (c.x1 + c.x2) / 2;
            int cy = c.y1 + (int) ((c.y2 - c.y1) * 0.38);
            JSONObject o = new JSONObject();
            o.put("queryAscii", queryAscii != null ? queryAscii : "");
            o.put("cardName", c.name);
            o.put("tapX", cx);
            o.put("tapY", cy);
            o.put("ts", System.currentTimeMillis());
            String s = o.toString();
            ctx.getSharedPreferences(PREFS_ROUTES, Context.MODE_PRIVATE)
                    .edit()
                    .putString(primaryRouteKey(item), s)
                    .putString(titleRouteKey(item), s)
                    .apply();
        } catch (Exception ignored) {}
    }

    public static boolean hasFastResumeRoute(Context ctx, CinemaRepository.MediaItem item) {
        if (ctx == null || item == null) return false;
        if (getLearnedRoute(ctx, item) != null) return true;
        List<CinemaRepository.MediaItem> hist = CinemaRepository.getRecentlyWatched(ctx);
        for (CinemaRepository.MediaItem h : hist) {
            if ((!item.id.isEmpty() && item.id.equals(h.id))
                    || item.title.equalsIgnoreCase(h.title)) {
                return true;
            }
        }
        return false;
    }

    private static int getWatchHistoryRecencyIndex(Context ctx, CinemaRepository.MediaItem item) {
        if (ctx == null || item == null) return -1;
        List<CinemaRepository.MediaItem> hist = CinemaRepository.getRecentlyWatched(ctx);
        for (int i = 0; i < hist.size(); i++) {
            CinemaRepository.MediaItem h = hist.get(i);
            if ((!item.id.isEmpty() && item.id.equals(h.id))
                    || item.title.equalsIgnoreCase(h.title)) {
                return i;
            }
        }
        return -1;
    }

    public static String findInstalledUnitvPackage(Context ctx) {
        return AppCatalog.findInstalledPackage(ctx, UNITV_PACKAGES, "unitv");
    }

    public static boolean launchAndOpenTitle(final Context ctx, final CinemaRepository.MediaItem item) {
        if (item == null) return false;
        final String pkg = findInstalledUnitvPackage(ctx);
        if (pkg == null) return false;

        final String title = cleanSearchableTitle(item.title);
        setClipboardMain(ctx, title);

        if (!HardwareProbe.hasRoot()) {
            Toast.makeText(ctx, "Abrindo UniTV (ative o Root para abrir o filme direto)...", Toast.LENGTH_LONG).show();
            AppCatalog.launchPackage(ctx, pkg);
            return true;
        }

        final Context appCtx = ctx.getApplicationContext();
        final LearnedRoute existingRoute = getLearnedRoute(appCtx, item);
        final int historyRank = getWatchHistoryRecencyIndex(appCtx, item);
        // Show opaque Apple TV movie loading curtain BEFORE UniTV launches so the manual search is 100% hidden!
        DarkWolfOverlayManager.showMovieCurtain(appCtx, item);

        new Thread(new Runnable() {
            @Override
            public void run() {
                TraceLog log = new TraceLog();
                try {
                    // Ensure overlay permission is granted via Root on first use
                    execRoot("appops set com.darkwolf.os SYSTEM_ALERT_WINDOW allow 2>/dev/null");
                    DarkWolfOverlayManager.showMovieCurtain(appCtx, item);
                    boolean isFastResume = (existingRoute != null || historyRank >= 0);
                    DarkWolfOverlayManager.updateMovieCurtain(24,
                            isFastResume ? "Retomando serie sem refazer busca..." : "Iniciando player...");

                    String resultMsg = openInUnitvTurbo(appCtx, pkg, item, existingRoute, historyRank, log);
                    DarkWolfOverlayManager.updateMovieCurtain(100, "Sessao pronta!");
                    sleep(260);
                    if (resultMsg != null && !resultMsg.startsWith("Aberto na UniTV:")) {
                        toast(appCtx, resultMsg, Toast.LENGTH_LONG);
                    }
                } catch (Exception e) {
                    log.add("EXCEPTION: " + e.getClass().getSimpleName() + ": " + e.getMessage());
                    toast(appCtx, "Erro ao abrir na UniTV: " + e.getClass().getSimpleName(), Toast.LENGTH_LONG);
                } finally {
                    DarkWolfOverlayManager.hideMovieCurtain(appCtx);
                    log.flush();
                }
            }
        }).start();

        return true;
    }

    // ---------------------------------------------------------------------------------------
    // Fluxo Principal Turbo (~6s - 11s)
    // ---------------------------------------------------------------------------------------

    private static String openInUnitvTurbo(final Context appCtx, final String pkg, final CinemaRepository.MediaItem item,
                                           final LearnedRoute learned, final int historyRank, final TraceLog log) throws Exception {
        final String cleanOrig = cleanSearchableTitle(item.title);
        log.add("==== TURBO v4 START '" + cleanOrig + "' id=" + item.id
                + " learned=" + (learned != null ? learned.cardName + "/" + learned.queryAscii : "none")
                + " histRank=" + historyRank + " series=" + item.isSeries + " yr=" + item.yearInt);

        // FAST PATH A (ZERO SEARCH!): If user already started this series/movie recently, jump straight to UniTV's
        // MyRecordActivity ("Assistidos") and tap the watched card directly without opening search or typing!
        if (learned != null || (historyRank >= 0 && historyRank < 12)) {
            Future<EnrichedPlan> bgNames = null;
            if (learned == null) {
                bgNames = LOOKUP_POOL.submit(new Callable<EnrichedPlan>() {
                    @Override public EnrichedPlan call() { return resolveAndEnrichItem(item); }
                });
            }
            String directHistoryHit = tryOpenDirectlyFromUnitvRecords(appCtx, pkg, item, learned, bgNames, log);
            if (directHistoryHit != null) {
                return directHistoryHit;
            }
        }

        // FAST PATH B (LEARNED EXPRESS ROUTE): Title was opened before (e.g. details viewed without playing video yet),
        // so we already know the exact winning query & card name -> 0 external API calls, 1 query, no slow post-dump!
        if (learned != null && !learned.queryAscii.isEmpty() && !learned.cardName.isEmpty()) {
            String expressHit = tryOpenViaLearnedSearchRoute(appCtx, pkg, item, learned, log);
            if (expressHit != null) {
                return expressHit;
            }
        }

        // 1. Dispara em paralelo a descoberta de titulos PT-BR <-> Original EN + IMDb via Diretor/Ano!
        Future<EnrichedPlan> planFuture = LOOKUP_POOL.submit(new Callable<EnrichedPlan>() {
            @Override
            public EnrichedPlan call() {
                return resolveAndEnrichItem(item);
            }
        });

        // 2. Garante que o processo da UniTV existe e salta DIRETO para VodSearchActivity!
        boolean reachedSearch = jumpDirectlyToSearch(pkg, log);
        if (!reachedSearch) {
            log.add("Direct jump fallback -> classic Home navigation");
            reachedSearch = openSearchViaHomeFallback(pkg, log);
        }
        if (!reachedSearch) {
            log.add("FAIL: could not open VodSearchActivity");
            return "Nao foi possivel abrir a busca da UniTV. Tente novamente.";
        }

        // Coleta plano enriquecido (PT-BR + Original EN + Nota IMDb descoberta)
        EnrichedPlan plan;
        try {
            plan = planFuture.get(2800, TimeUnit.MILLISECONDS);
        } catch (Exception e) {
            plan = new EnrichedPlan();
            plan.effectiveImdb = item.imdbRating;
            plan.director = item.creator;
            if (!cleanOrig.isEmpty()) plan.queries.add(cleanOrig);
        }
        if (plan.queries.isEmpty()) plan.queries.add(item.title);
        List<String> queries = plan.queries;
        log.add("Plano resolvido: queries=" + queries + " effectiveImdb=" + plan.effectiveImdb + " dir='" + plan.director + "'");
        DarkWolfOverlayManager.updateMovieCurtain(54, "Localizando titulo no catalogo...");

        // 3. Tenta os candidatos (normalmente acerta no 1o!)
        for (int qi = 0; qi < queries.size(); qi++) {
            if (!isAct(pkg, ACT_SEARCH)) {
                log.add("ABORT: usuario saiu da VodSearchActivity pelo controle");
                return "Busca interrompida.";
            }
            String query = queries.get(qi);
            String ascii = toTypingAscii(query);
            if (ascii.isEmpty()) continue;

            // Batch unico via Root: Limpar + Focar campo + Digitar + Clicar Buscar (~0.55s total!)
            log.add("Digitando q" + qi + "='" + ascii + "' nas coords (" + cachedEtX + "," + cachedEtY + ")");
            execRoot("input tap " + cachedClearX + " " + cachedClearY + "\n"
                    + "sleep 0.12\n"
                    + "input tap " + cachedEtX + " " + cachedEtY + "\n"
                    + "sleep 0.12\n"
                    + "input text \"" + ascii.replace(" ", "%s") + "\"\n"
                    + "sleep 0.18\n"
                    + "input tap " + cachedSearchBtnX + " " + cachedSearchBtnY);

            // Aguarda spinner de busca da UniTV estabilizar (~1.65s) para uiautomator dump acertar de 1a em ~2.1s!
            List<Card> cards = null;
            Card best = null;
            for (int w = 0; w < 3 && (cards == null || cards.isEmpty()); w++) {
                sleep(w == 0 ? 1650 : 800);
                List<UiNode> nodes = dumpFast(log);
                if (nodes == null) continue;
                updateCachedSearchCoords(nodes);

                // Verifica se o campo realmente recebeu o texto (caso o layout fosse diferente na 1a vez)
                UiNode et = findNode(nodes, "etSearchInput");
                if (w == 0 && et != null && !isRealQueryText(et.text)) {
                    log.add("Campo vazio apos fast-tap -> retentando com coords do XML");
                    execRoot("input tap " + cachedEtX + " " + cachedEtY + "\n"
                            + "sleep 0.12\n"
                            + "input text \"" + ascii.replace(" ", "%s") + "\"\n"
                            + "sleep 0.18\n"
                            + "input tap " + cachedSearchBtnX + " " + cachedSearchBtnY);
                    sleep(1150);
                    nodes = dumpFast(log);
                    if (nodes == null) continue;
                }

                cards = parseCardsHybrid(nodes);
                log.add("q" + qi + " w" + w + " cards=" + cards.size());
            }

            if (cards == null || cards.isEmpty()) {
                continue;
            }

            scoreCardsStrict(cards, item, queries, plan.effectiveImdb);
            best = pickBest(cards);
            for (int ci = 0; ci < Math.min(cards.size(), 6); ci++) {
                Card c = cards.get(ci);
                log.add("  card[" + ci + "] '" + c.name + "' score=" + c.score + " state=" + c.state + " -> pts=" + c.points);
            }

            if (best == null) {
                if (qi + 1 < queries.size()) continue;
                log.add("SAFE STOP: nenhum card atingiu " + MIN_ACCEPT_POINTS + " pts -> mantendo resultados na tela");
                return "Resultados abertos na UniTV — escolha a versao certa com OK!";
            }

            // 4. Toca no card vencedor e valida Ano/Diretor na VodDetailsActivity (rejeitando homonimo antigo como 1989 vs 2026!)
            List<Card> ordered = new ArrayList<Card>(cards);
            Collections.sort(ordered, new Comparator<Card>() {
                @Override
                public int compare(Card a, Card b) { return b.points - a.points; }
            });

            if (ordered.size() >= 2 && ordered.get(0).points < 72
                    && (ordered.get(0).points - ordered.get(1).points) <= 4
                    && !normalizeTitle(ordered.get(0).name).equals(normalizeTitle(ordered.get(1).name))) {
                if (qi + 1 < queries.size()) continue;
                log.add("SAFE STOP AMBIGUOUS: '" + ordered.get(0).name + "' (" + ordered.get(0).points
                        + ") vs '" + ordered.get(1).name + "' (" + ordered.get(1).points + ")");
                return "Encontrei titulos parecidos — deixei na tela pra voce clicar no certo!";
            }

            int tries = 0;
            DarkWolfOverlayManager.updateMovieCurtain(86, "Preparando exibicao...");
            for (Card c : ordered) {
                if (c.points < MIN_ACCEPT_POINTS || tries >= 2) break;
                tries++;
                boolean rejectedByYear = false;
                for (int attempt = 0; attempt < 2; attempt++) {
                    int cx = (c.x1 + c.x2) / 2;
                    int cy = c.y1 + (int) ((c.y2 - c.y1) * 0.38);
                    log.add("Tap card '" + c.name + "' pts=" + c.points + " at (" + cx + "," + cy + ") try=" + attempt);
                    tapCard(c);
                    if (waitForActivity(pkg, ACT_DETAILS, 3800)) {
                        if (!verifyDetailsYearAndDirector(item, plan, log)) {
                            log.add("REJECTED homonym on VodDetailsActivity -> BACK to search!");
                            execRoot("input keyevent 4");
                            waitForActivity(pkg, ACT_SEARCH, 2500);
                            sleep(350);
                            rejectedByYear = true;
                            break;
                        }
                        log.add("SUCCESS VodDetailsActivity: " + c.name);
                        saveLearnedRoute(appCtx, item, ascii, c);
                        dismissGuidesAsync();
                        return "Aberto na UniTV: " + c.name;
                    }
                    if (!isAct(pkg, ACT_SEARCH)) {
                        if (waitForActivity(pkg, ACT_DETAILS, 2500)) {
                            if (!verifyDetailsYearAndDirector(item, plan, log)) {
                                log.add("REJECTED homonym on VodDetailsActivity (late) -> BACK!");
                                execRoot("input keyevent 4");
                                waitForActivity(pkg, ACT_SEARCH, 2500);
                                sleep(350);
                                rejectedByYear = true;
                                break;
                            }
                            log.add("SUCCESS VodDetailsActivity (late): " + c.name);
                            saveLearnedRoute(appCtx, item, ascii, c);
                            dismissGuidesAsync();
                            return "Aberto na UniTV: " + c.name;
                        }
                        break;
                    }
                }
                if (rejectedByYear) continue;
            }
        }

        return "Deixei a busca aberta na UniTV — confira os resultados na tela.";
    }

    private static void ensureUnitvSessionAlive(String pkg, TraceLog log) throws InterruptedException {
        String pid = execRoot("pidof " + pkg);
        if (pid.isEmpty()) {
            log.add("Cold start UniTV (pid vazio) -> iniciando sessao");
            execRoot("monkey -p " + pkg + " -c android.intent.category.LEANBACK_LAUNCHER 1 >/dev/null 2>&1");
            waitForActivity(pkg, ACT_HOME, 13000);
            sleep(300);
        }
    }

    /**
     * FAST PATH A: Jumps straight to UniTV's MyRecordActivity ("Meus Registros / Assistidos")
     * and taps the watched series/movie directly without opening VodSearchActivity or typing!
     */
    private static String tryOpenDirectlyFromUnitvRecords(Context appCtx, String pkg, CinemaRepository.MediaItem item,
                                                          LearnedRoute learned, Future<EnrichedPlan> bgNames,
                                                          TraceLog log) throws InterruptedException {
        ensureUnitvSessionAlive(pkg, log);
        DarkWolfOverlayManager.updateMovieCurtain(46, "Acessando seus Assistidos na UniTV...");

        // If UniTV is ALREADY sitting on VodDetailsActivity for this exact title, return in 0.2s!
        if (isAct(pkg, ACT_DETAILS) && learned != null && !learned.cardName.isEmpty()) {
            List<UiNode> curDet = dumpOnce(true);
            UiNode curTitle = curDet != null ? findNode(curDet, "mTextTitle") : null;
            if (curTitle != null && normalizeTitle(curTitle.text).equals(normalizeTitle(learned.cardName))) {
                log.add("INSTANT HIT: already open on VodDetailsActivity for " + curTitle.text);
                return "Aberto na UniTV: " + curTitle.text;
            }
        }

        execRoot("am start --activity-clear-top --activity-single-top -n " + pkg + "/" + ACT_RECORD + " >/dev/null 2>&1");
        boolean ok = waitForActivity(pkg, ACT_RECORD, 2600);
        log.add("Direct am start MyRecordActivity -> " + ok);
        if (!ok) return null;

        List<String> candidateNames = new ArrayList<String>();
        if (learned != null && !learned.cardName.isEmpty()) candidateNames.add(learned.cardName);
        if (!item.title.isEmpty()) candidateNames.add(cleanSearchableTitle(item.title));
        if (bgNames != null) {
            try {
                EnrichedPlan ep = bgNames.get(1200, TimeUnit.MILLISECONDS);
                if (ep != null && ep.queries != null) candidateNames.addAll(ep.queries);
            } catch (Exception ignored) {}
        }

        List<Card> recordCards = null;
        for (int w = 0; w < 2; w++) {
            sleep(w == 0 ? 900 : 750);
            List<UiNode> nodes = dumpFast(log);
            if (nodes == null) continue;
            UiNode noRec = findNode(nodes, "mTextNoRecords");
            if (noRec != null && !noRec.text.isEmpty() && noRec.w() > 20) {
                log.add("MyRecordActivity empty (mTextNoRecords visible)");
                return null;
            }
            recordCards = parseCardsHybrid(nodes);
            log.add("MyRecordActivity w" + w + " cards=" + (recordCards != null ? recordCards.size() : 0));
            if (recordCards != null && !recordCards.isEmpty()) break;
        }

        if (recordCards == null || recordCards.isEmpty()) return null;

        Card matched = null;
        String normLearned = (learned != null && !learned.cardName.isEmpty()) ? normalizeTitle(learned.cardName) : "";
        if (!normLearned.isEmpty()) {
            for (Card c : recordCards) {
                if (normalizeTitle(c.name).equals(normLearned)) {
                    matched = c;
                    break;
                }
            }
        }
        if (matched == null) {
            int bestSim = 74;
            for (Card c : recordCards) {
                String cn = normalizeTitle(c.name);
                for (String target : candidateNames) {
                    int sim = nameSimilarity(cn, normalizeTitle(target));
                    if (sim > bestSim) {
                        bestSim = sim;
                        matched = c;
                    }
                }
            }
        }

        if (matched == null) {
            log.add("Title not found in visible MyRecordActivity cards -> falling back");
            return null;
        }

        DarkWolfOverlayManager.updateMovieCurtain(88, "Abrindo " + matched.name + "...");
        log.add("FAST RECORD HIT: tapping '" + matched.name + "' directly from Assistidos!");
        for (int attempt = 0; attempt < 2; attempt++) {
            tapCard(matched);
            if (waitForActivity(pkg, ACT_DETAILS, 3400)) {
                String qSave = (learned != null && !learned.queryAscii.isEmpty())
                        ? learned.queryAscii : toTypingAscii(matched.name);
                saveLearnedRoute(appCtx, item, qSave, matched);
                dismissGuidesAsync();
                log.add("FAST RECORD SUCCESS VodDetailsActivity: " + matched.name);
                return "Aberto na UniTV: " + matched.name;
            }
        }
        return null;
    }

    /**
     * FAST PATH B: Express Learned Search Route (0 external network lookups, single proven query,
     * direct tap on previously certified cardName, zero slow post-open dump!).
     */
    private static String tryOpenViaLearnedSearchRoute(Context appCtx, String pkg, CinemaRepository.MediaItem item,
                                                       LearnedRoute learned, TraceLog log) throws InterruptedException {
        if (!jumpDirectlyToSearch(pkg, log)) return null;
        DarkWolfOverlayManager.updateMovieCurtain(60, "Indo direto para " + learned.cardName + "...");
        String ascii = learned.queryAscii;
        log.add("EXPRESS ROUTE typing '" + ascii + "' -> expecting '" + learned.cardName + "'");
        execRoot("input tap " + cachedClearX + " " + cachedClearY + "\n"
                + "sleep 0.10\n"
                + "input tap " + cachedEtX + " " + cachedEtY + "\n"
                + "sleep 0.10\n"
                + "input text \"" + ascii.replace(" ", "%s") + "\"\n"
                + "sleep 0.15\n"
                + "input tap " + cachedSearchBtnX + " " + cachedSearchBtnY);

        String targetNorm = normalizeTitle(learned.cardName);
        for (int w = 0; w < 2; w++) {
            sleep(w == 0 ? 1450 : 750);
            List<UiNode> nodes = dumpFast(log);
            if (nodes == null) continue;
            updateCachedSearchCoords(nodes);
            List<Card> cards = parseCardsHybrid(nodes);
            if (cards == null || cards.isEmpty()) continue;

            Card hit = null;
            for (Card c : cards) {
                if (normalizeTitle(c.name).equals(targetNorm)) {
                    hit = c;
                    break;
                }
            }
            if (hit != null) {
                DarkWolfOverlayManager.updateMovieCurtain(90, "Abrindo " + hit.name + "...");
                tapCard(hit);
                if (waitForActivity(pkg, ACT_DETAILS, 3500)) {
                    saveLearnedRoute(appCtx, item, ascii, hit);
                    dismissGuidesAsync();
                    log.add("EXPRESS ROUTE SUCCESS: " + hit.name);
                    return "Aberto na UniTV: " + hit.name;
                }
            }
        }
        return null;
    }

    private static boolean jumpDirectlyToSearch(String pkg, TraceLog log) throws InterruptedException {
        ensureUnitvSessionAlive(pkg, log);

        // Salto direto via Root para VodSearchActivity (pula HomeActivity, popup mBtnCancel e mIvSearch!)
        if (!isAct(pkg, ACT_SEARCH)) {
            execRoot("am start --activity-clear-top --activity-single-top -n " + pkg + "/" + ACT_SEARCH + " >/dev/null 2>&1");
            boolean ok = waitForActivity(pkg, ACT_SEARCH, 2600);
            log.add("Direct am start VodSearchActivity -> " + ok);
            if (ok) {
                sleep(320); // pequeno respiro para o EditText montar na janela
                return true;
            }
        } else {
            log.add("Already on VodSearchActivity!");
            return true;
        }
        return false;
    }

    private static boolean openSearchViaHomeFallback(String pkg, TraceLog log) throws InterruptedException {
        if (!isInApp(pkg)) {
            execRoot("monkey -p " + pkg + " -c android.intent.category.LEANBACK_LAUNCHER 1 >/dev/null 2>&1");
            waitForActivity(pkg, ACT_HOME, 12000);
        }
        for (int i = 0; i < 2 && isInApp(pkg) && !isAct(pkg, ACT_HOME) && !isAct(pkg, ACT_SEARCH); i++) {
            execRoot("input keyevent 4");
            sleep(600);
        }
        for (int attempt = 0; attempt < 3 && !isAct(pkg, ACT_SEARCH); attempt++) {
            List<UiNode> nodes = dumpFast(log);
            if (nodes == null) { sleep(400); continue; }
            UiNode dismiss = findDismissNode(nodes);
            if (dismiss != null) {
                tap(dismiss);
                sleep(650);
                continue;
            }
            UiNode searchBtn = findNode(nodes, "mIvSearch", "mLlSearch");
            if (searchBtn != null) tap(searchBtn);
            else execRoot("input keyevent 84");
            if (waitForActivity(pkg, ACT_SEARCH, 3500)) return true;
        }
        return isAct(pkg, ACT_SEARCH);
    }

    private static void updateCachedSearchCoords(List<UiNode> nodes) {
        UiNode et = findNode(nodes, "etSearchInput");
        if (et != null && et.w() > 20) { cachedEtX = et.cx(); cachedEtY = et.cy(); }
        UiNode cl = findNode(nodes, "ibKeyClear");
        if (cl != null && cl.w() > 10) { cachedClearX = cl.cx(); cachedClearY = cl.cy(); }
        UiNode sb = findNode(nodes, "mBtKeySearch");
        if (sb != null && sb.w() > 20) { cachedSearchBtnX = sb.cx(); cachedSearchBtnY = sb.cy(); }
    }

    // ---------------------------------------------------------------------------------------
    // Parser Hibrido (Funciona com --compressed sem rlBroader E com dump completo!)
    // ---------------------------------------------------------------------------------------

    private static List<Card> parseCardsHybrid(List<UiNode> nodes) {
        // 1. Tenta via rlBroader / broader / mPosterLayout (VodSearchActivity & MyRecordActivity!)
        List<Card> byBroader = new ArrayList<Card>();
        Card cur = null;
        for (UiNode n : nodes) {
            String id = n.shortId();
            if ("rlBroader".equals(id) || "broader".equals(id) || "mPosterLayout".equals(id)) {
                if (cur != null && !cur.name.isEmpty()) byBroader.add(cur);
                cur = new Card();
                cur.x1 = n.x1; cur.y1 = n.y1; cur.x2 = n.x2; cur.y2 = n.y2;
            } else if (cur != null) {
                if (("tvVideoName".equals(id) || "mVideoNameText".equals(id)) && cur.name.isEmpty()) cur.name = n.text.trim();
                else if (("tvVideoState".equals(id) || "tvUpdateNum".equals(id)) && cur.state.isEmpty()) cur.state = n.text.trim();
                else if (("tvVideoScore".equals(id) || "tvdDtailsSroce".equals(id)) && cur.score.isEmpty()) cur.score = n.text.trim();
            }
        }
        if (cur != null && !cur.name.isEmpty()) byBroader.add(cur);
        if (!byBroader.isEmpty()) return byBroader;

        // 2. Modo Turbo --compressed: ancora geometrica por tvVideoName / mVideoNameText!
        List<UiNode> states = new ArrayList<UiNode>();
        List<UiNode> scores = new ArrayList<UiNode>();
        List<UiNode> names  = new ArrayList<UiNode>();
        for (UiNode n : nodes) {
            String id = n.shortId();
            if ("tvVideoState".equals(id) || "tvUpdateNum".equals(id)) states.add(n);
            else if ("tvVideoScore".equals(id) || "tvdDtailsSroce".equals(id)) scores.add(n);
            else if (("tvVideoName".equals(id) || "mVideoNameText".equals(id)) && !n.text.trim().isEmpty()) names.add(n);
        }

        List<Card> cards = new ArrayList<Card>();
        for (UiNode nm : names) {
            Card c = new Card();
            c.name = nm.text.trim();
            int cardW = Math.max(160, nm.w());
            int posterH = (int) (cardW * 1.40f);
            c.x1 = nm.x1;
            c.x2 = nm.x2;
            c.y2 = nm.y2;
            c.y1 = Math.max(115, nm.y1 - posterH);

            for (UiNode sc : scores) {
                if (Math.abs(sc.x1 - nm.x1) <= 45 && nm.y1 >= sc.y1 && (nm.y1 - sc.y1) <= 130) {
                    c.score = sc.text.trim();
                    break;
                }
            }
            for (UiNode st : states) {
                if (Math.abs(st.x1 - nm.x1) <= 45 && nm.y1 >= st.y1 && (nm.y1 - st.y1) <= 160) {
                    c.state = st.text.trim();
                    break;
                }
            }
            cards.add(c);
        }
        return cards;
    }

    // ---------------------------------------------------------------------------------------
    // Pontuacao Blindada Anti-Falso-Positivo
    // ---------------------------------------------------------------------------------------

    private static final Pattern STATE_SERIES = Pattern.compile("(?i)(temp\\.?\\s*\\d|temporada|\\bs\\d+\\s*-\\s*e\\d+|\\bseason\\s*\\d)");
    private static final Pattern STATE_YEAR = Pattern.compile("\\b(19|20)\\d{2}\\b");
    private static final Pattern SEQUEL_NUM = Pattern.compile("\\b([2-9]|ii|iii|iv|v|vi|parte\\s*[2-9]|part\\s*[2-9])\\b");

    private static void scoreCardsStrict(List<Card> cards, CinemaRepository.MediaItem item, List<String> candidates, double effectiveImdb) {
        List<String> normTargets = new ArrayList<String>();
        if (item.title != null && !item.title.isEmpty()) normTargets.add(normalizeTitle(item.title));
        if (candidates != null) {
            for (String t : candidates) {
                String n = normalizeTitle(t);
                if (!n.isEmpty() && !normTargets.contains(n)) normTargets.add(n);
            }
        }

        String primaryTarget = normTargets.isEmpty() ? "" : normTargets.get(0);
        String targetSequel = extractSequelToken(primaryTarget);

        for (int i = 0; i < cards.size(); i++) {
            Card c = cards.get(i);
            String name = normalizeTitle(c.name);
            if (name.isEmpty()) { c.points = -1; continue; }

            int nameBest = -1;
            for (String target : normTargets) {
                int p = nameSimilarity(name, target);
                if (p > nameBest) nameBest = p;
            }

            // Verifica overlap de 2+ nomes proprios / palavras raras (ex: "Cliff" + "Booth" entre EN e PT!)
            if (nameBest < 65) {
                for (String target : normTargets) {
                    int tokPts = rareTokenOverlapScore(name, target);
                    if (tokPts > nameBest) nameBest = tokPts;
                }
            }

            double cardScore = parseDoubleSafe(c.score);
            boolean hasBothScores = effectiveImdb > 0.1 && cardScore > 0.1;
            double scoreDiff = hasBothScores ? Math.abs(cardScore - effectiveImdb) : 99.0;

            boolean seriesState = STATE_SERIES.matcher(c.state).find();
            boolean typeMatches = (item.isSeries == seriesState) || (!item.isSeries && !seriesState);

            int pts;
            if (nameBest > 0) {
                pts = nameBest;
            } else {
                // Nome 100% diferente (traducao nao listada nas APIs):
                // SO aceita se a nota IMDb existir nos dois e bater muito perto (<= 0.30) E o tipo bater!
                // Jamais chuta o 1o card as cegas quando item.imdbRating == 0!
                if (hasBothScores && scoreDiff <= 0.30 && typeMatches && i <= 2) {
                    pts = (scoreDiff <= 0.15 ? 64 : 56) + (i == 0 ? 8 : 0);
                } else {
                    c.points = -1;
                    continue;
                }
            }

            // Penalidade forte de Sequencia Errada ("Duna" != "Duna 2")
            String cardSequel = extractSequelToken(name);
            if (!targetSequel.equals(cardSequel)) {
                if (targetSequel.isEmpty() && !cardSequel.isEmpty()) pts -= 40;
                else if (!targetSequel.isEmpty() && cardSequel.isEmpty()) pts -= 32;
                else pts -= 38;
            }

            // Filme vs Serie + Temporada 1 (prefere Temp.1 quando ha cards separados por temporada!) + Ano
            if (item.isSeries) {
                pts += seriesState ? 16 : -38;
                if (seriesState && extractSeason(c.state) == 1) pts += 20;
            } else {
                if (seriesState) pts -= 48;
                if (!c.state.isEmpty()) {
                    Matcher ym = STATE_YEAR.matcher(c.state);
                    if (ym.find()) {
                        int y = parseIntSafe(ym.group(0));
                        if (item.yearInt > 0 && y == item.yearInt) pts += 20;
                        else if (item.yearInt > 0 && Math.abs(y - item.yearInt) <= 1) pts += 8;
                        else if (item.yearInt > 0 && Math.abs(y - item.yearInt) >= 3) pts -= 22;
                    }
                }
            }

            // Confirmacao ou penalidade pela nota IMDb
            if (nameBest > 0 && hasBothScores) {
                if (scoreDiff <= 0.20) pts += 14;
                else if (scoreDiff <= 0.45) pts += 7;
                else if (scoreDiff > 1.30) pts -= 24;
                else if (scoreDiff > 0.85) pts -= 10;
            }

            if (i == 0) pts += 6;
            else if (i == 1) pts += 2;

            c.points = pts;
        }
    }

    private static int nameSimilarity(String name, String target) {
        if (name.isEmpty() || target.isEmpty()) return -1;
        if (name.equals(target)) return 100;
        if (name.equals("o " + target) || name.equals("a " + target) || name.equals("os " + target) || name.equals("as " + target)
                || target.equals("o " + name) || target.equals("a " + name)) {
            return 96;
        }
        int targetWords = countWords(target);
        if (name.startsWith(target + " ") || name.startsWith("o " + target + " ") || name.startsWith("a " + target + " ")) {
            // CRITICAL: A 1-word title like "Escorpiao" MUST NEVER match a 2-word title like "Escorpiao Vermelho" (1989)!
            if (targetWords == 1) return 36;
            int extra = countWords(name) - targetWords;
            return Math.max(32, 54 - 8 * Math.max(0, extra));
        }
        if (targetWords >= 2 && target.length() >= 8 && (name.contains(target) || (name.length() >= 8 && target.contains(name)))) {
            return 44;
        }
        return -1;
    }

    private static int rareTokenOverlapScore(String name, String target) {
        List<String> tA = extractSignificantTokens(name);
        List<String> tB = extractSignificantTokens(target);
        if (tA.isEmpty() || tB.isEmpty()) return -1;

        int shared = 0;
        for (String w : tB) {
            if (tA.contains(w)) shared++;
        }
        // Require at least 2 distinct significant words in common (e.g. "Cliff" + "Booth") — never 1 word!
        if (shared >= 2) {
            return 72 + Math.min(16, (shared - 2) * 6);
        }
        return -1;
    }

    private static List<String> extractSignificantTokens(String norm) {
        List<String> list = new ArrayList<String>();
        for (String w : norm.split("\\s+")) {
            if (w.length() >= 4 && !STOPWORDS.contains(w) && !list.contains(w)) {
                list.add(w);
            }
        }
        return list;
    }

    private static String extractSequelToken(String norm) {
        if (norm == null || norm.isEmpty()) return "";
        Matcher m = SEQUEL_NUM.matcher(norm);
        String last = "";
        while (m.find()) {
            last = m.group(1).replaceAll("(?i)parte\\s*|part\\s*", "").trim();
        }
        if ("ii".equals(last)) return "2";
        if ("iii".equals(last)) return "3";
        if ("iv".equals(last)) return "4";
        if ("v".equals(last)) return "5";
        if ("vi".equals(last)) return "6";
        return last;
    }

    private static int countWords(String s) {
        if (s == null || s.trim().isEmpty()) return 0;
        return s.trim().split("\\s+").length;
    }

    private static Card pickBest(List<Card> cards) {
        Card best = null;
        for (Card c : cards) {
            if (c.points < MIN_ACCEPT_POINTS) continue;
            if (best == null || c.points > best.points) best = c;
        }
        return best;
    }

    private static double parseDoubleSafe(String s) {
        if (s == null) return 0;
        try { return Double.parseDouble(s.trim().replace(",", ".")); }
        catch (Exception e) { return 0; }
    }

    private static int extractSeason(String state) {
        if (state == null) return 0;
        Matcher m = Pattern.compile("(?i)(?:temp\\.?|temporada|season)\\s*(\\d+)").matcher(state);
        if (m.find()) return parseIntSafe(m.group(1));
        m = Pattern.compile("(?i)\\bs(\\d+)\\s*-\\s*e\\d+").matcher(state);
        if (m.find()) return parseIntSafe(m.group(1));
        return 0;
    }

    private static void tapCard(Card c) {
        int cx = (c.x1 + c.x2) / 2;
        int cy = c.y1 + (int) ((c.y2 - c.y1) * 0.38);
        // Dismiss soft keyboard (LatinIME) if second EditText tap opened it over the poster grid!
        execRoot("if dumpsys input_method 2>/dev/null | grep -q 'mInputShown=true'; then input keyevent 4; sleep 0.25; fi\n"
                + "input tap " + cx + " " + cy);
    }

    // ---------------------------------------------------------------------------------------
    // Resolucao Paralela de Titulo Oficial no Brasil (Wikidata pt-br + iTunes BR + TVMaze BR)
    // ---------------------------------------------------------------------------------------

    /**
     * Post-open verification on VodDetailsActivity (`tvTime` year & `mTextDirector`):
     * If UniTV opened a 1989 homonym (or wrong director) when the user requested a 2026 release, rejects immediately and backs out!
     */
    private static boolean verifyDetailsYearAndDirector(CinemaRepository.MediaItem item, EnrichedPlan plan, TraceLog log) {
        if (item.yearInt <= 0 && (plan.director == null || plan.director.isEmpty())) return true;
        try {
            sleep(800);
            List<UiNode> det = dumpOnce(true);
            if (det == null) return true; // trailer video already playing -> trust strict card score
            UiNode tvTime = findNode(det, "tvTime");
            UiNode tvDir  = findNode(det, "mTextDirector");
            String timeTxt = tvTime != null ? tvTime.text : "";
            String dirTxt  = tvDir != null ? tvDir.text : "";
            log.add("Details check: tvTime='" + timeTxt + "' mTextDirector='" + dirTxt + "'");

            if (item.yearInt > 0 && !timeTxt.isEmpty()) {
                Matcher ym = STATE_YEAR.matcher(timeTxt);
                if (ym.find()) {
                    int openedYear = parseIntSafe(ym.group(0));
                    if (openedYear > 1900 && Math.abs(openedYear - item.yearInt) >= 3) {
                        log.add("YEAR MISMATCH: wanted " + item.yearInt + " but details says " + openedYear);
                        return false;
                    }
                }
            }

            if (!item.isSeries && plan.director != null && !plan.director.isEmpty()
                    && !dirTxt.isEmpty() && !"no data".equalsIgnoreCase(dirTxt.trim())) {
                String wantedDir = normalizeTitle(plan.director);
                String actualDir = normalizeTitle(dirTxt);
                if (wantedDir.length() >= 5 && actualDir.length() >= 5
                        && !actualDir.contains(wantedDir) && !wantedDir.contains(actualDir)
                        && longestCommonSubstr(wantedDir, actualDir) < 5) {
                    log.add("DIRECTOR MISMATCH: wanted '" + plan.director + "' but details says '" + dirTxt + "'");
                    return false;
                }
            }
        } catch (Exception ignored) {}
        return true;
    }

    private static int longestCommonSubstr(String a, String b) {
        if (a == null || b == null) return 0;
        int max = 0;
        for (int i = 0; i < a.length(); i++) {
            for (int j = 0; j < b.length(); j++) {
                int k = 0;
                while (i + k < a.length() && j + k < b.length() && a.charAt(i + k) == b.charAt(j + k)) {
                    k++;
                }
                if (k > max) max = k;
            }
        }
        return max;
    }

    private static EnrichedPlan resolveAndEnrichItem(final CinemaRepository.MediaItem item) {
        final EnrichedPlan plan = new EnrichedPlan();
        plan.effectiveImdb = item.imdbRating;
        plan.director = item.creator != null ? item.creator.trim() : "";

        final LinkedHashSet<String> set = new LinkedHashSet<String>();
        final String cleanOrig = cleanSearchableTitle(item.title);
        final String normOrig = normalizeTitle(cleanOrig);

        // Reverse PT-BR -> Original English + real IMDb lookup via Cinemeta Director + Exact Year + Title root similarity!
        if ((!item.isSeries) && (item.id == null || !item.id.startsWith("tt") || plan.effectiveImdb <= 0.05) && !plan.director.isEmpty()) {
            try {
                String encDir = URLEncoder.encode(plan.director, "UTF-8");
                String sJson = httpGetFast("https://v3-cinemeta.strem.io/catalog/movie/top/search=" + encDir + ".json", 1600);
                JSONArray metas = new JSONObject(sJson).optJSONArray("metas");
                if (metas != null) {
                    String normDir = normalizeTitle(plan.director);
                    String bestEnName = "";
                    double bestImdb = 0.0;
                    int bestRank = -1;

                    for (int i = 0; i < Math.min(metas.length(), 10); i++) {
                        JSONObject m = metas.getJSONObject(i);
                        String relInfo = m.optString("releaseInfo", m.optString("year", ""));
                        Matcher ym = STATE_YEAR.matcher(relInfo);
                        int yr = ym.find() ? parseIntSafe(ym.group(0)) : 0;
                        if (item.yearInt > 0 && yr > 0 && Math.abs(item.yearInt - yr) > 1) continue;

                        String candName = cleanSearchableTitle(m.optString("name", ""));
                        int rank = 0;
                        if (item.yearInt > 0 && yr == item.yearInt) rank += 60;
                        else rank += 12;

                        int lcs = longestCommonSubstr(normOrig.replace(" ", ""), normalizeTitle(candName).replace(" ", ""));
                        if (lcs >= 4) rank += 45 + lcs * 3;
                        if (rank <= bestRank) continue;

                        String tt = m.optString("id", "");
                        if (!tt.startsWith("tt")) continue;
                        String mJson = httpGetFast("https://v3-cinemeta.strem.io/meta/movie/" + tt + ".json", 1400);
                        JSONObject full = new JSONObject(mJson).optJSONObject("meta");
                        if (full == null) continue;
                        String dirs = normalizeTitle(String.valueOf(full.optJSONArray("director")));
                        if (dirs.contains(normDir)) {
                            bestRank = rank;
                            bestEnName = cleanSearchableTitle(full.optString("name", ""));
                            bestImdb = parseDoubleSafe(full.optString("imdbRating", ""));
                        }
                    }

                    if (!bestEnName.isEmpty()) {
                        if (bestImdb > 0.1 && plan.effectiveImdb <= 0.05) {
                            plan.effectiveImdb = bestImdb;
                        }
                        if (!cleanOrig.isEmpty()) set.add(cleanOrig);
                        set.add(bestEnName);
                    }
                }
            } catch (Exception ignored) {}
        }

        Future<String> wikidataPtBr = null;
        if (item.id != null && item.id.startsWith("tt")) {
            wikidataPtBr = LOOKUP_POOL.submit(new Callable<String>() {
                @Override
                public String call() {
                    try {
                        String sparql = "SELECT ?l WHERE { ?i wdt:P345 \"" + item.id + "\" . ?i rdfs:label ?l . FILTER(LANG(?l) = \"pt-br\") } LIMIT 1";
                        String u = "https://query.wikidata.org/sparql?format=json&query=" + URLEncoder.encode(sparql, "UTF-8");
                        String js = httpGetFast(u, 1400);
                        JSONArray b = new JSONObject(js).getJSONObject("results").optJSONArray("bindings");
                        if (b != null && b.length() > 0) {
                            return cleanSearchableTitle(b.getJSONObject(0).getJSONObject("l").optString("value", ""));
                        }
                    } catch (Exception ignored) {}
                    return "";
                }
            });
        }

        try {
            if (item.isSeries && item.id != null && item.id.startsWith("tt")) {
                String s1 = httpGetFast("https://api.tvmaze.com/lookup/shows?imdb=" + item.id, 1300);
                int sid = new JSONObject(s1).optInt("id", -1);
                if (sid > 0) {
                    String s2 = httpGetFast("https://api.tvmaze.com/shows/" + sid + "/akas", 1300);
                    JSONArray arr = new JSONArray(s2);
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.getJSONObject(i);
                        JSONObject c = o.optJSONObject("country");
                        if (c != null && "BR".equalsIgnoreCase(c.optString("code"))) {
                            String br = cleanSearchableTitle(o.optString("name", ""));
                            if (!br.isEmpty()) set.add(br);
                        }
                    }
                }
            } else if (!item.isSeries && item.id != null && item.id.startsWith("tt")) {
                String enc = URLEncoder.encode(cleanOrig, "UTF-8");
                String js = httpGetFast("https://itunes.apple.com/search?term=" + enc + "&country=BR&media=movie&limit=4", 1400);
                JSONArray res = new JSONObject(js).optJSONArray("results");
                if (res != null) {
                    for (int i = 0; i < res.length(); i++) {
                        JSONObject o = res.getJSONObject(i);
                        String rel = o.optString("releaseDate", "");
                        int yr = rel.length() >= 4 ? parseIntSafe(rel.substring(0, 4)) : 0;
                        if (item.yearInt == 0 || yr == 0 || Math.abs(item.yearInt - yr) <= 1) {
                            String br = cleanSearchableTitle(o.optString("trackName", ""));
                            if (!br.isEmpty()) { set.add(br); break; }
                        }
                    }
                }
            }
        } catch (Exception ignored) {}

        if (wikidataPtBr != null) {
            try {
                String wd = wikidataPtBr.get(900, TimeUnit.MILLISECONDS);
                if (wd != null && !wd.isEmpty()) set.add(wd);
            } catch (Exception ignored) {}
        }

        if (!cleanOrig.isEmpty()) set.add(cleanOrig);

        List<String> snapshot = new ArrayList<String>(set);
        for (String s : snapshot) {
            String shortTitle = shortBeforeColon(s);
            if (shortTitle != null) set.add(shortTitle);
        }

        List<String> out = new ArrayList<String>(set);
        if (out.size() > MAX_QUERIES) out = new ArrayList<String>(out.subList(0, MAX_QUERIES));
        if (out.isEmpty() && item.title != null && !item.title.isEmpty()) out.add(item.title);
        plan.queries = out;
        return plan;
    }

    private static boolean isRealQueryText(String s) {
        if (s == null) return false;
        String n = normalizeAscii(s);
        if (n.isEmpty()) return false;
        return !n.startsWith("pesquise") && !n.startsWith("digite") && !n.startsWith("search")
                && !n.equals("buscar") && !n.equals("pesquisar");
    }

    private static String toTypingAscii(String query) {
        String n = normalizeAscii(query);
        return n.replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
    }

    private static String shortBeforeColon(String s) {
        int i = s.indexOf(':');
        if (i < 5) return null;
        String head = s.substring(0, i).trim();
        return head.length() >= 4 && !head.equalsIgnoreCase(s) ? head : null;
    }

    private static String cleanSearchableTitle(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        s = s.replaceAll("\\s*\\(\\d{4}\\)\\s*", " ").replaceAll("\\s*\\[[^\\]]*\\]\\s*", " ").trim();
        return s;
    }

    private static String normalizeTitle(String s) {
        String n = normalizeAscii(s);
        n = n.replaceAll("[^a-z0-9]+", " ").replaceAll("\\s+", " ").trim();
        return n;
    }

    // ---------------------------------------------------------------------------------------
    // Popups / Guias Nao-Bloqueantes & UI Dump Rapido (--compressed)
    // ---------------------------------------------------------------------------------------

    private static UiNode findDismissNode(List<UiNode> nodes) {
        for (UiNode n : nodes) {
            String id = n.shortId().toLowerCase(Locale.US);
            String t = normalizeAscii(n.text);
            if (id.equals("mbtncancel") || id.equals("btn_cancel") || id.equals("iv_close") || id.equals("ivclose")
                    || id.equals("btn_close") || id.equals("dialog_close") || id.endsWith("close")
                    || t.equals("cancelar") || t.equals("fechar") || t.equals("pular") || t.equals("ignorar")
                    || t.equals("depois") || t.equals("agora nao")) {
                if (n.w() > 10 && n.h() > 10) return n;
            }
        }
        return null;
    }

    private static void dismissGuidesAsync() {
        LOOKUP_POOL.submit(new Runnable() {
            @Override
            public void run() {
                try {
                    sleep(800);
                    List<UiNode> nodes = dumpOnce(true);
                    if (nodes == null || findNode(nodes, "mTextContent") == null) return;
                    UiNode btn = findNode(nodes, "mButton");
                    if (btn != null) tap(btn);
                } catch (Exception ignored) {}
            }
        });
    }

    private static List<UiNode> dumpFast(TraceLog log) {
        // 1a e 2a tentativas com --compressed (muito mais rapido e estavel na S905X!), 3a sem --compressed
        for (int attempt = 0; attempt < 3; attempt++) {
            boolean compressed = (attempt < 2);
            List<UiNode> parsed = dumpOnce(compressed);
            if (parsed != null) return parsed;
            if (log != null) log.add("dump retry " + attempt + " (compressed=" + compressed + ")");
            sleep(180);
        }
        return null;
    }

    private static List<UiNode> dumpOnce(boolean compressed) {
        String flag = compressed ? "--compressed " : "";
        String xml = execRoot("rm -f " + DUMP_FILE + " 2>/dev/null\n"
                + "uiautomator dump " + flag + DUMP_FILE + " 2>/dev/null\n"
                + "cat " + DUMP_FILE + " 2>/dev/null");
        if (xml == null || xml.indexOf("<hierarchy") < 0) return null;

        List<UiNode> list = new ArrayList<UiNode>();
        try {
            int idx = xml.indexOf("<?xml");
            if (idx < 0) idx = xml.indexOf("<hierarchy");
            String doc = xml.substring(idx);
            XmlPullParser parser = Xml.newPullParser();
            parser.setInput(new StringReader(doc));
            int ev = parser.getEventType();
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG && "node".equals(parser.getName())) {
                    UiNode n = new UiNode();
                    n.text = safeAttr(parser, "text");
                    n.resId = safeAttr(parser, "resource-id");
                    n.cls = safeAttr(parser, "class");
                    n.desc = safeAttr(parser, "content-desc");
                    String b = safeAttr(parser, "bounds");
                    Matcher m = BOUNDS_PAT.matcher(b);
                    if (m.find()) {
                        n.x1 = parseIntSafe(m.group(1));
                        n.y1 = parseIntSafe(m.group(2));
                        n.x2 = parseIntSafe(m.group(3));
                        n.y2 = parseIntSafe(m.group(4));
                    }
                    list.add(n);
                }
                ev = parser.next();
            }
        } catch (Exception ignored) {}
        return list.isEmpty() ? null : list;
    }

    private static String topWindow() {
        return execRoot("dumpsys window windows 2>/dev/null | grep -E 'mCurrentFocus'");
    }

    private static boolean isInApp(String pkg) {
        return topWindow().contains(pkg);
    }

    private static boolean isAct(String pkg, String simpleActivity) {
        return topWindow().contains(pkg + "/" + simpleActivity);
    }

    private static boolean waitForActivity(String pkg, String simpleActivity, long timeoutMs) throws InterruptedException {
        long t0 = System.currentTimeMillis();
        while (System.currentTimeMillis() - t0 < timeoutMs) {
            String win = topWindow();
            if (win.contains(pkg + "/" + simpleActivity)) return true;
            if (win.contains(pkg + "/" + ACT_DETAILS) && !ACT_DETAILS.equals(simpleActivity)) return false;
            sleep(240);
        }
        return isAct(pkg, simpleActivity);
    }

    private static void tap(UiNode n) {
        execRoot("input tap " + n.cx() + " " + n.cy());
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignored) {}
    }

    private static void toast(final Context ctx, final String msg, final int len) {
        MAIN.post(new Runnable() {
            @Override public void run() { Toast.makeText(ctx, msg, len).show(); }
        });
    }

    private static UiNode findNode(List<UiNode> nodes, String... shortIds) {
        for (String want : shortIds) {
            for (UiNode n : nodes) {
                if (want.equalsIgnoreCase(n.shortId())) return n;
            }
        }
        return null;
    }

    private static String safeAttr(XmlPullParser p, String name) {
        String v = p.getAttributeValue(null, name);
        return v != null ? v : "";
    }

    private static void setClipboardMain(final Context ctx, final String text) {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                ClipboardManager cb = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cb != null) cb.setPrimaryClip(ClipData.newPlainText("Filme", text));
            }
        });
    }

    private static String normalizeAscii(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return n.toLowerCase(Locale.US).trim();
    }

    private static int parseIntSafe(String s) {
        try { return Integer.parseInt(s); }
        catch (Exception e) { return 0; }
    }

    private static String httpGetFast(String urlStr, int timeoutMs) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 9; DarkWolFos/3.7; +https://github.com/luccasvargas/DarkWolFos)");
        BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        br.close();
        conn.disconnect();
        return sb.toString();
    }

    private static String execRoot(String script) {
        StringBuilder out = new StringBuilder();
        try {
            Process p = Runtime.getRuntime().exec("su");
            DataOutputStream os = new DataOutputStream(p.getOutputStream());
            os.writeBytes(script + "\nexit\n");
            os.flush();
            BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            while ((line = br.readLine()) != null) {
                out.append(line).append('\n');
            }
            p.waitFor();
        } catch (Exception ignored) {}
        return out.toString().trim();
    }
}
