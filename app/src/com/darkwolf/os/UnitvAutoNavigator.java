package com.darkwolf.os;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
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
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Root-assisted UI Automator bridge for UniTV:
 * Without modifying a single byte of the proprietary UniTV APK, launches UniTV,
 * automatically navigates to its internal Search screen, types/pastes the requested
 * Movie or Series title (trying both PT-BR and Original titles), and taps the matching card
 * so the user lands directly on the requested Movie/Series page!
 */
public class UnitvAutoNavigator {

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Pattern BOUNDS_PAT = Pattern.compile("\\[(\\d+),(\\d+)\\]\\[(\\d+),(\\d+)\\]");

    public static final String[] UNITV_PACKAGES = {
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

    private static class UiNode {
        String text = "";
        String resId = "";
        String cls = "";
        String desc = "";
        boolean clickable;
        boolean focusable;
        int x1, y1, x2, y2;

        int cx() { return (x1 + x2) / 2; }
        int cy() { return (y1 + y2) / 2; }
        int width() { return x2 - x1; }
        int height() { return y2 - y1; }
    }

    public static String findInstalledUnitvPackage(Context ctx) {
        return AppCatalog.findInstalledPackage(ctx, UNITV_PACKAGES, "unitv");
    }

    public static boolean launchAndOpenTitle(final Context ctx, final CinemaRepository.MediaItem item) {
        if (item == null) return false;
        final String pkg = findInstalledUnitvPackage(ctx);
        if (pkg == null) return false;

        setClipboardMain(ctx, item.title);

        if (!HardwareProbe.hasRoot()) {
            Toast.makeText(ctx, "Abrindo UniTV (ative o Root para busca automatica do filme)...", Toast.LENGTH_LONG).show();
            AppCatalog.launchPackage(ctx, pkg);
            return true;
        }

        final String searchAct = discoverSearchActivity(ctx, pkg);
        Toast.makeText(ctx, "Abrindo \"" + item.title + "\" direto na UniTV (aguarde 3s sem mexer no controle)...", Toast.LENGTH_LONG).show();
        AppCatalog.launchPackage(ctx, pkg);

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    // 1. Resolve PT-BR + Original title candidates in parallel while UniTV boots!
                    List<String> candidates = resolveTitleCandidates(item);

                    // 2. Wait until UniTV is in foreground and past Splash / Welcome / Ad screens
                    String focusWin = waitForUnitvReady(pkg);
                    Thread.sleep(750);

                    // 3. Inspect current UniTV screen & dismiss any startup promo/notice popup
                    List<UiNode> nodes = dumpScreenNodes();
                    UiNode closePopup = findPopupDismissNode(nodes);
                    if (closePopup != null) {
                        execRoot("input tap " + closePopup.cx() + " " + closePopup.cy());
                        Thread.sleep(650);
                        nodes = dumpScreenNodes();
                    }

                    // 4. Navigate to UniTV's Search Screen if not already there
                    if (!isSearchScreen(nodes, focusWin)) {
                        UiNode searchBtn = findSearchTriggerNode(nodes);
                        if (searchBtn != null) {
                            execRoot("input tap " + searchBtn.cx() + " " + searchBtn.cy());
                            Thread.sleep(950);
                            nodes = dumpScreenNodes();
                        }

                        if (!isSearchScreen(nodes, getFocusedWindow()) && searchAct != null) {
                            String firstQ = candidates.get(0).replace("\"", "");
                            execRoot("am start --activity-single-top -n " + pkg + "/" + searchAct
                                    + " --es query \"" + firstQ + "\" --es keyword \"" + firstQ + "\"");
                            Thread.sleep(1000);
                            nodes = dumpScreenNodes();
                        }

                        // Fallback: switch to Filmes/Series tab in UniTV, then tap Search icon or KEYCODE_SEARCH
                        if (!isSearchScreen(nodes, getFocusedWindow())) {
                            UiNode mediaTab = findCategoryTabNode(nodes, item.isSeries);
                            if (mediaTab != null) {
                                execRoot("input tap " + mediaTab.cx() + " " + mediaTab.cy());
                                Thread.sleep(850);
                                nodes = dumpScreenNodes();
                            }
                            UiNode searchBtn2 = findSearchTriggerNode(nodes);
                            if (searchBtn2 != null) {
                                execRoot("input tap " + searchBtn2.cx() + " " + searchBtn2.cy());
                            } else {
                                execRoot("input keyevent 84");
                            }
                            Thread.sleep(950);
                            nodes = dumpScreenNodes();
                        }
                    }

                    // 5. Try each title candidate (PT-BR first, then Original) and tap the exact movie poster!
                    for (int attempt = 0; attempt < candidates.size(); attempt++) {
                        final String queryTitle = candidates.get(attempt);
                        if (attempt > 0) {
                            clearPreviousSearchInput(nodes);
                            Thread.sleep(450);
                            nodes = dumpScreenNodes();
                        }

                        boolean typed = enterSearchQueryOnScreen(ctx, nodes, queryTitle);
                        if (!typed) break;

                        Thread.sleep(1650);
                        List<UiNode> resultNodes = dumpScreenNodes();
                        UiNode match = findMatchingMovieResultNode(resultNodes, candidates);
                        if (match != null) {
                            execRoot("input tap " + match.cx() + " " + match.cy());
                            return;
                        }
                    }
                } catch (Exception ignored) {}
            }
        }).start();

        return true;
    }

    private static List<String> resolveTitleCandidates(CinemaRepository.MediaItem item) {
        Set<String> set = new LinkedHashSet<String>();
        String cleanOrig = cleanSearchableTitle(item.title);

        // Try fast PT-BR title lookup (1.8s timeout) so English catalog titles match Brazilian UniTV entries!
        try {
            if (item.isSeries && item.id.startsWith("tt")) {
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
                            if (!br.isEmpty()) {
                                set.add(br);
                                break;
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {}

        if (!cleanOrig.isEmpty()) set.add(cleanOrig);
        if (set.isEmpty()) set.add(item.title);
        return new ArrayList<String>(set);
    }

    private static String cleanSearchableTitle(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        // Strip parenthetical year suffixes like "(2025)" or "[Dublado]"
        s = s.replaceAll("\\s*\\(\\d{4}\\)\\s*", " ").replaceAll("\\s*\\[[^\\]]*\\]\\s*", " ").trim();
        int colon = s.indexOf(':');
        if (colon >= 5 && s.length() > 22) {
            s = s.substring(0, colon).trim();
        }
        return s;
    }

    private static String discoverSearchActivity(Context ctx, String pkg) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(pkg, PackageManager.GET_ACTIVITIES);
            if (pi.activities != null) {
                for (ActivityInfo ai : pi.activities) {
                    if (ai.name != null && ai.name.toLowerCase(Locale.US).contains("search")) {
                        return ai.name;
                    }
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static String waitForUnitvReady(String pkg) throws InterruptedException {
        String last = "";
        for (int i = 0; i < 16; i++) {
            Thread.sleep(600);
            last = getFocusedWindow();
            if (last.contains(pkg)) {
                String low = last.toLowerCase(Locale.US);
                if (!low.contains("splash") && !low.contains("welcome")
                        && !low.contains("launch") && !low.contains("advert")) {
                    return last;
                }
            }
        }
        return last;
    }

    private static String getFocusedWindow() {
        return execRoot("dumpsys window windows 2>/dev/null | grep -E 'mCurrentFocus|mFocusedApp'");
    }

    private static boolean isSearchScreen(List<UiNode> nodes, String focusWin) {
        if (focusWin != null && focusWin.toLowerCase(Locale.US).contains("search")) {
            return true;
        }
        int singleLetterKeys = 0;
        for (UiNode n : nodes) {
            if (n.cls.contains("EditText")) return true;
            if (n.text.length() == 1 && Character.isLetter(n.text.charAt(0))) singleLetterKeys++;
        }
        return singleLetterKeys >= 18;
    }

    private static UiNode findPopupDismissNode(List<UiNode> nodes) {
        for (UiNode n : nodes) {
            String id = n.resId.toLowerCase(Locale.US);
            String t = normalizeAscii(n.text + " " + n.desc);
            if (id.contains("iv_close") || id.contains("btn_close") || id.contains("dialog_close")
                    || id.endsWith(":id/close") || t.equals("fechar") || t.equals("pular")
                    || t.equals("ignorar") || t.equals("depois")) {
                if (n.width() > 10 && n.height() > 10) return n;
            }
        }
        return null;
    }

    private static UiNode findSearchTriggerNode(List<UiNode> nodes) {
        for (UiNode n : nodes) {
            String id = n.resId.toLowerCase(Locale.US);
            String t = normalizeAscii(n.text);
            String d = normalizeAscii(n.desc);
            if (id.contains("search") || id.contains("sousuo") || id.contains("query") || id.contains("find")
                    || t.equals("pesquisar") || t.equals("pesquisa") || t.equals("buscar") || t.equals("busca") || t.equals("search")
                    || d.contains("pesquis") || d.contains("busca") || d.contains("search")) {
                if (n.width() > 12 && n.height() > 12 && !n.cls.contains("EditText")) {
                    return n;
                }
            }
        }
        return null;
    }

    private static UiNode findCategoryTabNode(List<UiNode> nodes, boolean wantSeries) {
        for (UiNode n : nodes) {
            String t = normalizeAscii(n.text);
            if (wantSeries && (t.equals("series") || t.equals("serie"))) return n;
            if (!wantSeries && (t.equals("filmes") || t.equals("filme") || t.equals("vod"))) return n;
        }
        return null;
    }

    private static void clearPreviousSearchInput(List<UiNode> nodes) {
        for (UiNode n : nodes) {
            String id = n.resId.toLowerCase(Locale.US);
            String t = normalizeAscii(n.text + " " + n.desc);
            if (id.contains("clear") || id.contains("clean") || id.contains("empty")
                    || t.equals("limpar") || t.equals("esvaziar") || t.equals("clear")) {
                execRoot("input tap " + n.cx() + " " + n.cy());
                return;
            }
        }
    }

    private static boolean enterSearchQueryOnScreen(final Context ctx, List<UiNode> nodes, final String title) throws InterruptedException {
        // Case A: Custom TV A-Z On-Screen Keyboard Grid inside UniTV!
        Map<Character, UiNode> keyGrid = new HashMap<Character, UiNode>();
        UiNode spaceNode = null;
        boolean mentionsInitials = false;

        for (UiNode n : nodes) {
            String rawT = n.text.trim();
            String lowT = normalizeAscii(rawT);
            if (lowT.contains("iniciais") || lowT.contains("primeira letra") || lowT.contains("initial")) {
                mentionsInitials = true;
            }
            if (rawT.length() == 1) {
                char ch = Character.toUpperCase(rawT.charAt(0));
                if ((ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9')) {
                    if (!keyGrid.containsKey(ch)) keyGrid.put(ch, n);
                }
            } else if (lowT.equals("espaco") || lowT.equals("space")) {
                spaceNode = n;
            }
        }

        if (keyGrid.size() >= 18) {
            String toType = buildGridTypingSequence(title, mentionsInitials && spaceNode == null, spaceNode != null);
            StringBuilder cmd = new StringBuilder();
            int count = 0;
            for (int i = 0; i < toType.length() && count < 14; i++) {
                char ch = toType.charAt(i);
                UiNode key = (ch == ' ') ? spaceNode : keyGrid.get(ch);
                if (key != null) {
                    cmd.append("input tap ").append(key.cx()).append(" ").append(key.cy()).append("\n");
                    cmd.append("sleep 0.08\n");
                    count++;
                }
            }
            if (count > 0) {
                execRoot(cmd.toString());
                return true;
            }
        }

        // Case B: Standard Android EditText on UniTV Search Screen
        UiNode editNode = null;
        UiNode submitBtn = null;
        for (UiNode n : nodes) {
            if (n.cls.contains("EditText")) {
                editNode = n;
            } else {
                String t = normalizeAscii(n.text);
                String id = n.resId.toLowerCase(Locale.US);
                if (t.equals("buscar") || t.equals("pesquisar") || t.equals("ir")
                        || id.contains("btn_search") || id.contains("tv_search_btn")) {
                    submitBtn = n;
                }
            }
        }

        if (editNode != null) {
            setClipboardMain(ctx, title);
            Thread.sleep(150);
            String asciiFallback = normalizeAscii(title).replace(" ", "%s").replaceAll("[^a-zA-Z0-9%]", "");
            execRoot("input tap " + editNode.cx() + " " + editNode.cy() + "\n"
                    + "sleep 0.2\n"
                    + "input keyevent 279\n" // KEYCODE_PASTE (supports full UTF-8 accents & spaces!)
                    + "sleep 0.25\n"
                    + "input keyevent 66\n"
                    + "input keyevent 84\n");

            Thread.sleep(500);
            List<UiNode> check = dumpScreenNodes();
            boolean stillEmpty = false;
            for (UiNode n : check) {
                if (n.cls.contains("EditText")) {
                    String cur = normalizeAscii(n.text);
                    if (cur.isEmpty() || cur.contains("digite") || cur.contains("pesquis") || cur.contains("busca") || cur.contains("search")) {
                        stillEmpty = true;
                    }
                    break;
                }
            }
            if (stillEmpty && !asciiFallback.isEmpty()) {
                execRoot("input tap " + editNode.cx() + " " + editNode.cy() + "\n"
                        + "sleep 0.15\n"
                        + "input text \"" + asciiFallback + "\"\n"
                        + "input keyevent 66\n");
            }
            if (submitBtn != null) {
                execRoot("input tap " + submitBtn.cx() + " " + submitBtn.cy());
            }
            return true;
        }

        return false;
    }

    private static String buildGridTypingSequence(String title, boolean initialsMode, boolean hasSpaceKey) {
        String norm = normalizeAscii(title).toUpperCase(Locale.US).replaceAll("[^A-Z0-9 ]", " ").trim();
        String[] words = norm.split("\\s+");
        if (initialsMode && words.length >= 2) {
            StringBuilder sb = new StringBuilder();
            for (String w : words) {
                if (!w.isEmpty()) sb.append(w.charAt(0));
            }
            return sb.toString();
        }
        if (hasSpaceKey) {
            return norm;
        }
        // Without space key and not initials mode: type the longest distinctive word or concatenated letters
        String bestWord = "";
        for (String w : words) {
            if (w.length() > bestWord.length()) bestWord = w;
        }
        return bestWord.length() >= 4 ? bestWord : norm.replace(" ", "");
    }

    private static UiNode findMatchingMovieResultNode(List<UiNode> nodes, List<String> candidates) {
        List<String> normTargets = new ArrayList<String>();
        for (String c : candidates) {
            String n = normalizeAscii(c);
            if (!n.isEmpty()) normTargets.add(n);
        }

        UiNode bestExact = null;
        UiNode bestPartial = null;

        for (UiNode n : nodes) {
            if (n.cls.contains("EditText")) continue;
            if (n.text.length() <= 1 && n.desc.isEmpty()) continue; // skip single keyboard keys
            if (n.y1 < 95 && n.x1 < 500) continue; // skip top search input bar itself

            String label = normalizeAscii(!n.text.isEmpty() ? n.text : n.desc);
            if (label.length() < 2) continue;
            if (label.contains("pesquis") || label.contains("resultado") || label.equals("limpar") || label.equals("apagar")) {
                continue;
            }

            for (String target : normTargets) {
                if (label.equals(target)) {
                    bestExact = n;
                    break;
                }
                if (bestPartial == null && (label.contains(target) || (target.length() >= 6 && target.contains(label) && label.length() >= 5))) {
                    bestPartial = n;
                }
            }
            if (bestExact != null) break;
        }

        UiNode chosen = bestExact != null ? bestExact : bestPartial;
        if (chosen != null) {
            // If label is right below a poster image inside a card, tapping slightly above label (or on label itself) hits the card!
            return chosen;
        }
        return null;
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

    private static List<UiNode> dumpScreenNodes() {
        List<UiNode> list = new ArrayList<UiNode>();
        try {
            String xml = execRoot("uiautomator dump /data/local/tmp/dw_ui.xml >/dev/null 2>&1 && cat /data/local/tmp/dw_ui.xml");
            int idx = xml.indexOf("<?xml");
            if (idx < 0) idx = xml.indexOf("<hierarchy");
            if (idx < 0) return list;
            xml = xml.substring(idx);

            XmlPullParser parser = Xml.newPullParser();
            parser.setInput(new StringReader(xml));
            int ev = parser.getEventType();
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG && "node".equals(parser.getName())) {
                    UiNode n = new UiNode();
                    n.text = safeAttr(parser, "text");
                    n.resId = safeAttr(parser, "resource-id");
                    n.cls = safeAttr(parser, "class");
                    n.desc = safeAttr(parser, "content-desc");
                    n.clickable = "true".equals(safeAttr(parser, "clickable"));
                    n.focusable = "true".equals(safeAttr(parser, "focusable"));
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
        return list;
    }

    private static String safeAttr(XmlPullParser p, String name) {
        String v = p.getAttributeValue(null, name);
        return v != null ? v : "";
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
        conn.setConnectTimeout(1800);
        conn.setReadTimeout(1800);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (DarkWolFos/3.2)");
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
