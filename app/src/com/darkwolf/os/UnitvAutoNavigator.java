package com.darkwolf.os;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ponte Root DarkWolFos -> UniTV (pacote real: com.global.unitviptv, v4.23.x)
 *
 * Fluxo validado no aparelho (S905X / Android 9):
 *   WelcomeActivity -> HomeActivity (fecha o dialogo "Nova versao" em mBtnCancel)
 *   -> toca mIvSearch -> VodSearchActivity (etSearchInput + ibKeyClear + mBtKeySearch)
 *   -> digita o titulo (input text) -> toca "Buscar" -> le os cards (rlBroader /
 *      tvVideoName / tvVideoState / tvVideoScore) -> pontua e toca no card certo
 *   -> VodDetailsActivity (tela do filme/serie escolhido).
 */
public class UnitvAutoNavigator {

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Pattern BOUNDS_PAT = Pattern.compile("\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]");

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

    /** Activities reais do APK UniTV 4.23.x. */
    private static final String ACT_HOME    = "com.main.ui.activity.HomeActivity";
    private static final String ACT_SEARCH  = "com.vod.ui.activity.VodSearchActivity";
    private static final String ACT_DETAILS = "com.vod.ui.activity.VodDetailsActivity";

    private static final String DUMP_FILE = "/data/local/tmp/dw_unitv_ui.xml";
    private static final String TRACE_FILE = "/data/local/tmp/dw_unitv_trace.txt";
    private static final int MIN_ACCEPT_POINTS = 50;
    private static final int MAX_QUERIES = 4;

    private static void trace(String msg) {
        try {
            String safe = msg == null ? "" : msg.replace("'", " ").replace("\"", " ").replace("\n", " ");
            execRoot("echo \"$(date +%H:%M:%S) " + safe + "\" >> " + TRACE_FILE);
        } catch (Exception ignored) {}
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
            Toast.makeText(ctx, "Abrindo UniTV (ative o Root para busca automatica do filme)...", Toast.LENGTH_LONG).show();
            AppCatalog.launchPackage(ctx, pkg);
            return true;
        }

        toast(ctx, "Abrindo \"" + item.title + "\" na UniTV - aguarde ate 40s sem mexer no controle...", Toast.LENGTH_LONG);

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String openedName = openInUnitv(pkg, item);
                    if (openedName != null) {
                        toast(ctx, "Aberto na UniTV: " + openedName, Toast.LENGTH_LONG);
                    } else {
                        toast(ctx, "Nao achei \"" + title + "\" na UniTV. Confira na tela.", Toast.LENGTH_LONG);
                    }
                } catch (Exception e) {
                    toast(ctx, "Erro ao abrir na UniTV: " + e.getClass().getSimpleName(), Toast.LENGTH_LONG);
                }
            }
        }).start();

        return true;
    }

    // ---------------------------------------------------------------------------------------
    // Fluxo principal
    // ---------------------------------------------------------------------------------------

    private static String openInUnitv(String pkg, CinemaRepository.MediaItem item) throws Exception {
        trace("---- INICIO " + cleanSearchableTitle(item.title) + " series=" + item.isSeries + " ano=" + item.yearInt);
        // 1. Garante a UniTV em primeiro plano e numa tela de onde da pra buscar (Home ou Busca)
        if (!isInApp(pkg)) {
            trace("abre UniTV (monkey)");
            execRoot("monkey -p " + pkg + " -c android.intent.category.LEANBACK_LAUNCHER 1 >/dev/null 2>&1");
            waitForActivity(pkg, ACT_HOME, 16000);
        }
        for (int i = 0; i < 3 && isInApp(pkg) && !isAct(pkg, ACT_HOME) && !isAct(pkg, ACT_SEARCH); i++) {
            // caiu na tela do filme (VodDetailsActivity) ou no player: volta ate a Home/busca
            trace("tela " + topWindow() + " -> BACK");
            execRoot("input keyevent 4");
            sleep(800);
        }
        trace("foco=" + topWindow());

        List<UiNode> searchNodes = null;

        if (!isAct(pkg, ACT_SEARCH)) {
            // 2. Fecha popups (dialogo "Nova versao") e abre a tela de busca
            for (int attempt = 0; attempt < 4 && !isAct(pkg, ACT_SEARCH); attempt++) {
                List<UiNode> nodes = dump();
                trace("home try " + attempt + " dump=" + (nodes == null ? "null" : nodes.size()));
                if (nodes == null) { sleep(600); continue; }

                UiNode dismiss = findDismissNode(nodes);
                if (dismiss != null) {
                    trace("fecha popup: " + dismiss.shortId() + " / " + dismiss.text);
                    tap(dismiss);
                    sleep(900);
                    continue;
                }

                // ja esta na tela de busca (as vezes o app reabre nela)
                searchNodes = nodes;
                if (findNode(nodes, "etSearchInput") != null) break;

                UiNode searchBtn = findNode(nodes, "mIvSearch", "mLlSearch");
                if (searchBtn == null) searchBtn = findByText(nodes, "buscar", "pesquisar");
                if (searchBtn != null) {
                    trace("toca buscar (home) em " + searchBtn.cx() + "," + searchBtn.cy() + " id=" + searchBtn.shortId());
                    tap(searchBtn);
                } else {
                    trace("sem icone de busca -> KEYCODE_SEARCH");
                    execRoot("input keyevent 84"); // KEYCODE_SEARCH
                }

                if (waitForActivity(pkg, ACT_SEARCH, 4500)) {
                    trace("VodSearchActivity aberta");
                    searchNodes = null;
                    continue;
                }
            }
        }
        if (!isAct(pkg, ACT_SEARCH)) { trace("FALHA: nao abriu a busca"); return null; }

        // 3. Layout da tela de busca (campo, limpar, botao Buscar)
        if (searchNodes == null || findNode(searchNodes, "etSearchInput") == null) {
            for (int i = 0; i < 3; i++) {
                sleep(700);
                searchNodes = dump();
                if (searchNodes != null && findNode(searchNodes, "etSearchInput") != null) break;
            }
        }
        if (searchNodes == null) { trace("FALHA: dump da tela de busca nulo"); return null; }

        UiNode et = findNode(searchNodes, "etSearchInput");
        if (et == null) { trace("FALHA: etSearchInput nao encontrado no dump"); return null; }
        UiNode clearBtn = findNode(searchNodes, "ibKeyClear");
        UiNode buscarBtn = findNode(searchNodes, "mBtKeySearch");
        if (buscarBtn == null) buscarBtn = findByText(searchNodes, "buscar", "pesquisar");
        trace("layout: et=" + et.cx() + "," + et.cy() + " clear=" + (clearBtn != null) + " buscar=" + (buscarBtn != null ? buscarBtn.cx() + "," + buscarBtn.cy() : "null"));

        // 4. Candidatos de titulo (PT-BR primeiro, depois original / sem artigo / sem subtitulo)
        List<String> queries = resolveTitleCandidates(item);
        trace("candidatos: " + queries.toString());

        for (int qi = 0; qi < queries.size(); qi++) {
            String query = queries.get(qi);
            String ascii = toTypingAscii(query);
            if (ascii.isEmpty()) continue;

            // sempre limpa o campo antes de digitar (o botao de limpar nao atrapalha quando vazio)
            if (clearBtn != null) {
                tap(clearBtn);
                sleep(350);
            }

            // foca o campo e digita
            tap(et);
            sleep(300);
            execRoot("input text \"" + ascii.replace(" ", "%s") + "\"");
            sleep(700);

            // dispara a busca
            if (buscarBtn != null) tap(buscarBtn);
            else execRoot("input keyevent 66");

            // 5. Espera a grade de resultados e escolhe o card certo
            List<Card> cards = null;
            Card best = null;
            for (int w = 0; w < 4 && best == null; w++) {
                sleep(w == 0 ? 1600 : 900);
                List<UiNode> nodes = dump();
                if (nodes == null) { trace("q" + qi + " w" + w + " dump null"); continue; }
                cards = parseCards(nodes);
                if (cards.isEmpty()) { trace("q" + qi + " w" + w + " 0 cards"); continue; }
                scoreCards(cards, item, queries, qi == 0);
                best = pickBest(cards);
                trace("q" + qi + " w" + w + " cards=" + cards.size() + " best=" + (best == null ? "null" : best.name + " " + best.points));
            }
            if (best == null) {
                continue;
            }

            // 6. Toca no melhor card (e, se nao abrir a tela do titulo, tenta o segundo melhor)
            List<Card> ordered = new ArrayList<Card>(cards);
            Collections.sort(ordered, new Comparator<Card>() {
                @Override
                public int compare(Card a, Card b) { return b.points - a.points; }
            });
            int tries = 0;
            for (Card c : ordered) {
                if (c.points < MIN_ACCEPT_POINTS) continue;
                if (tries >= 2) break;
                tries++;
                boolean opened = false;
                for (int attempt = 0; attempt < 2 && !opened; attempt++) {
                    trace("toca card " + c.name + " pts=" + c.points + " state=" + c.state + " tentativa=" + attempt);
                    tapCard(c);
                    opened = waitForActivity(pkg, ACT_DETAILS, 6000);
                    if (opened) break;
                    // nao abriu: so tenta de novo se ainda estivermos na grade de resultados
                    // (nunca toca as cegas na tela de detalhes!)
                    if (!isAct(pkg, ACT_SEARCH)) {
                        opened = waitForActivity(pkg, ACT_DETAILS, 4000);
                        if (!opened) trace("tela inesperada apos tap: " + topWindow());
                        break;
                    }
                }
                if (opened) {
                    trace("OK VodDetailsActivity: " + c.name);
                    dismissGuidesIfAny();
                    return c.name;
                }
            }
        }
        return null;
    }

    // ---------------------------------------------------------------------------------------
    // Digitacao no campo de busca
    // ---------------------------------------------------------------------------------------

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

    // ---------------------------------------------------------------------------------------
    // Cards de resultado da UniTV
    // ---------------------------------------------------------------------------------------

    private static List<Card> parseCards(List<UiNode> nodes) {
        List<Card> cards = new ArrayList<Card>();
        Card cur = null;
        for (UiNode n : nodes) {
            String id = n.shortId();
            if ("rlBroader".equals(id)) {
                if (cur != null && !cur.name.isEmpty()) cards.add(cur);
                cur = new Card();
                cur.x1 = n.x1; cur.y1 = n.y1; cur.x2 = n.x2; cur.y2 = n.y2;
            } else if (cur != null) {
                if ("tvVideoName".equals(id) && cur.name.isEmpty()) {
                    cur.name = n.text.trim();
                } else if ("tvVideoState".equals(id) && cur.state.isEmpty()) {
                    cur.state = n.text.trim();
                } else if ("tvVideoScore".equals(id) && cur.score.isEmpty()) {
                    cur.score = n.text.trim();
                }
            }
        }
        if (cur != null && !cur.name.isEmpty()) cards.add(cur);
        return cards;
    }

    private static final Pattern STATE_SERIES = Pattern.compile("(?i)(temp\\.?\\s*\\d|temporada|\\bs\\d+\\s*-\\s*e\\d+|\\bseason\\s*\\d)");
    private static final Pattern STATE_YEAR = Pattern.compile("\\b(19|20)\\d{2}\\b");

    /**
     * Pontua cada card de resultado:
     *  - similaridade do nome contra TODOS os codigos/titulos candidatos (PT, original, variantes);
     *  - se o titulo do card estiver traduzido (ex: pedi "Inception" e a UniTV mostra "A Origem"),
     *    aceita o palpite do proprio app quando a nota IMDb bate com a do titulo pedido;
     *  - tipo (filme x serie pelo campo tvVideoState: "Temp.1" = serie), temporada 1 e ano.
     */
    private static void scoreCards(List<Card> cards, CinemaRepository.MediaItem item, List<String> candidates, boolean allowFallback) {
        List<String> targets = new ArrayList<String>();
        if (item.title != null && !item.title.isEmpty()) targets.add(item.title);
        if (candidates != null) targets.addAll(candidates);

        List<String> normTargets = new ArrayList<String>();
        for (String t : targets) {
            String n = normalizeTitle(t);
            if (!n.isEmpty() && !normTargets.contains(n)) normTargets.add(n);
        }

        for (int i = 0; i < cards.size(); i++) {
            Card c = cards.get(i);
            String name = normalizeTitle(c.name);
            if (name.isEmpty()) { c.points = -1; continue; }

            int nameBest = -1;
            for (String target : normTargets) {
                int p = nameSimilarity(name, target);
                if (p > nameBest) nameBest = p;
            }

            boolean nameMatched = nameBest > 0;
            int pts;
            if (nameMatched) {
                pts = nameBest;
            } else if (allowFallback) {
                pts = 40; // nome diferente (traduzido) -> depende da nota IMDb e da posicao
            } else {
                c.points = -1;
                continue;
            }

            boolean seriesState = STATE_SERIES.matcher(c.state).find();
            if (item.isSeries) {
                pts += seriesState ? 18 : -32;
                if (seriesState && extractSeason(c.state) == 1) pts += 8;
            } else {
                if (seriesState) pts -= 45;
                if (!c.state.isEmpty()) {
                    Matcher ym = STATE_YEAR.matcher(c.state);
                    if (ym.find()) {
                        int y = parseIntSafe(ym.group(0));
                        if (item.yearInt > 0 && y == item.yearInt) pts += 22;
                        else if (item.yearInt > 0 && Math.abs(y - item.yearInt) <= 1) pts += 8;
                        else pts -= 4;
                    }
                }
            }

            // Nota IMDb do card x nota do titulo pedido (desempata duplicados e traduz o nome)
            double cardScore = parseDoubleSafe(c.score);
            if (item.imdbRating > 0.05 && cardScore > 0.05) {
                double d = Math.abs(cardScore - item.imdbRating);
                if (nameMatched) {
                    if (d <= 0.2) pts += 12;
                    else if (d <= 0.5) pts += 6;
                    else if (d > 1.2) pts -= 18;
                    else if (d > 0.8) pts -= 8;
                } else {
                    if (d <= 0.15) pts += 30;
                    else if (d <= 0.35) pts += 22;
                    else if (d <= 0.6) pts += 10;
                    else pts -= 25;
                }
            }

            // A UniTV ordena por relevancia: o 1o resultado e o melhor palpite dela
            if (i == 0) pts += 12;
            else if (i == 1) pts += 4;

            c.points = pts;
        }
    }

    private static int nameSimilarity(String name, String target) {
        if (name.isEmpty() || target.isEmpty()) return -1;
        if (name.equals(target)) return 100;
        if (name.equals("o " + target) || name.equals("a " + target) || name.equals("os " + target) || name.equals("as " + target)) return 96;
        // nome parecido (sobra palavra) pontua baixo: "The Body Collector" nao pode ganhar de "The Body"
        if (name.startsWith(target + " ") || name.startsWith("o " + target + " ") || name.startsWith("a " + target + " ")) {
            int extra = countWords(name) - countWords(target);
            return Math.max(30, 52 - 6 * Math.max(0, extra));
        }
        if (name.contains(target) || target.contains(name)) return 45;
        return -1;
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
        execRoot("input tap " + cx + " " + cy);
    }

    // ---------------------------------------------------------------------------------------
    // Popups / guias
    // ---------------------------------------------------------------------------------------

    private static UiNode findDismissNode(List<UiNode> nodes) {
        for (UiNode n : nodes) {
            String id = n.shortId().toLowerCase(Locale.US);
            String t = normalizeAscii(n.text);
            if (id.equals("mbtncancel") || id.equals("btn_cancel") || id.equals("iv_close") || id.equals("ivclose")
                    || id.equals("btn_close") || id.equals("dialog_close") || id.endsWith("close")
                    || t.equals("cancelar") || t.equals("fechar") || t.equals("pular") || t.equals("ignorar")
                    || t.equals("depois") || t.equals("agora nao") || t.equals("depois nao")) {
                if (n.w() > 10 && n.h() > 10) return n;
            }
        }
        return null;
    }

    /** Fecha os cartoes de "novidades" que aparecem na primeira vez que abre a tela do filme. */
    private static void dismissGuidesIfAny() {
        try {
            for (int i = 0; i < 4; i++) {
                sleep(900);
                List<UiNode> nodes = dump();
                if (nodes == null) return; // trailer rodando -> uiautomator nao responde (nao ha guia)
                if (findNode(nodes, "mTextContent") == null) return;
                UiNode btn = findNode(nodes, "mButton");
                if (btn == null) return;
                String t = normalizeAscii(btn.text);
                if (t.equals("proximo") || t.equals("ok") || t.equals("entendi") || t.equals("concluir") || t.equals("iniciar")) {
                    tap(btn);
                } else {
                    return;
                }
            }
        } catch (Exception ignored) {}
    }

    // ---------------------------------------------------------------------------------------
    // Titulos: candidatos PT-BR (iTunes BR / TVmaze) + original + variantes
    // ---------------------------------------------------------------------------------------

    private static List<String> resolveTitleCandidates(CinemaRepository.MediaItem item) {
        LinkedHashSet<String> set = new LinkedHashSet<String>();
        String cleanOrig = cleanSearchableTitle(item.title);

        try {
            if (item.isSeries && item.id != null && item.id.startsWith("tt")) {
                String s1 = httpGetFast("https://api.tvmaze.com/lookup/shows?imdb=" + item.id);
                int sid = new JSONObject(s1).optInt("id", -1);
                if (sid > 0) {
                    String s2 = httpGetFast("https://api.tvmaze.com/shows/" + sid + "/akas");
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
            } else if (!item.isSeries) {
                String enc = URLEncoder.encode(cleanOrig, "UTF-8");
                String js = httpGetFast("https://itunes.apple.com/search?term=" + enc + "&country=BR&media=movie&limit=4");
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

        if (!cleanOrig.isEmpty()) set.add(cleanOrig);

        // variantes: sem artigo inicial / sem o subtitulo depois de ":"
        List<String> snapshot = new ArrayList<String>(set);
        for (String s : snapshot) {
            String noArticle = s.replaceFirst("(?i)^(o|a|os|as|the)\\s+", "").trim();
            if (!noArticle.isEmpty() && !noArticle.equalsIgnoreCase(s)) set.add(noArticle);
            String shortTitle = shortBeforeColon(s);
            if (shortTitle != null) set.add(shortTitle);
        }

        List<String> out = new ArrayList<String>(set);
        if (out.size() > MAX_QUERIES) out = new ArrayList<String>(out.subList(0, MAX_QUERIES));
        if (out.isEmpty() && item.title != null && !item.title.isEmpty()) out.add(item.title);
        return out;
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
    // Acesso a tela via root
    // ---------------------------------------------------------------------------------------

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
            if (isAct(pkg, simpleActivity)) return true;
            if (isAct(pkg, ACT_DETAILS) && !ACT_DETAILS.equals(simpleActivity)) return false;
            sleep(350);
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

    private static UiNode findByText(List<UiNode> nodes, String... normalizedTexts) {
        for (UiNode n : nodes) {
            String t = normalizeAscii(n.text);
            String d = normalizeAscii(n.desc);
            for (String want : normalizedTexts) {
                if (t.equals(want) || d.equals(want)) return n;
            }
        }
        return null;
    }

    /**
     * Um unico 'su': apaga o dump antigo, gera o novo e devolve o XML.
     * No Android 9 do S905X o uiautomator dump falha as vezes com
     * "null root node returned by UiTestAutomationBridge" (~40% das vezes),
     * entao tentamos varias vezes antes de desistir.
     */
    private static List<UiNode> dump() {
        for (int attempt = 0; attempt < 5; attempt++) {
            List<UiNode> parsed = dumpOnce();
            if (parsed != null) return parsed;
            sleep(250);
        }
        return null;
    }

    private static List<UiNode> dumpOnce() {
        String xml = execRoot("rm -f " + DUMP_FILE + " 2>/dev/null\n"
                + "uiautomator dump " + DUMP_FILE + " 2>/dev/null\n"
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

    private static String httpGetFast(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(1600);
        conn.setReadTimeout(1600);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (DarkWolFos/3.3)");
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
