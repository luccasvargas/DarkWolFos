package com.darkwolf.os;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Handles HTTPS APK downloads, GitHub OTA updates (luccasvargas/DarkWolFos),
 * and silent Root package installation (`su pm install -r`).
 */
public class DownloadAndInstall {

    public static final String GITHUB_REPO = "luccasvargas/DarkWolFos";
    public static final String GITHUB_LATEST_API = "https://api.github.com/repos/" + GITHUB_REPO + "/releases/latest";
    public static final String GITHUB_LATEST_DL = "https://github.com/" + GITHUB_REPO + "/releases/latest/download/";

    public interface ProgressCallback {
        void onProgress(int percent, String status);
        void onComplete(File apkFile);
        void onError(String error);
    }

    public interface InstallResultCallback {
        void onInstalled(boolean success, String message);
    }

    public interface GithubCheckCallback {
        void onReleaseFound(String tagName, String notes, String apkDownloadUrl, boolean isNewer);
        void onError(String error);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String UA = "Mozilla/5.0 (Linux; Android 9; DarkWolFos/3.0)";

    public static void checkGithubUpdate(final String currentVersion, final GithubCheckCallback cb) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                String tag = "";
                String body = "";
                String dl = GITHUB_LATEST_DL + "DarkWolFos.apk";
                try {
                    String json = httpGetText(GITHUB_LATEST_API);
                    JSONObject obj = new JSONObject(json);
                    tag = obj.optString("tag_name", "");
                    body = obj.optString("body", "");
                    JSONArray assets = obj.optJSONArray("assets");
                    if (assets != null) {
                        for (int i = 0; i < assets.length(); i++) {
                            JSONObject a = assets.getJSONObject(i);
                            if (a.optString("name", "").endsWith(".apk")) {
                                dl = a.optString("browser_download_url", dl);
                                break;
                            }
                        }
                    }
                } catch (Exception apiErr) {
                    // Immune to GitHub REST API 60/hr unauthenticated IP rate-limit: resolve 302 redirect on github.com!
                    try {
                        HttpURLConnection c = (HttpURLConnection) new URL("https://github.com/" + GITHUB_REPO + "/releases/latest").openConnection();
                        c.setInstanceFollowRedirects(false);
                        c.setConnectTimeout(10000);
                        c.setReadTimeout(10000);
                        c.setRequestProperty("User-Agent", UA);
                        String loc = c.getHeaderField("Location");
                        c.disconnect();
                        if (loc != null && loc.contains("/tag/")) {
                            tag = loc.substring(loc.lastIndexOf("/tag/") + 5).trim();
                            int q = tag.indexOf('?');
                            if (q > 0) tag = tag.substring(0, q);
                            dl = "https://github.com/" + GITHUB_REPO + "/releases/download/" + tag + "/DarkWolFos.apk";
                            body = "Atualizacao verificada direto via GitHub Releases.";
                        }
                    } catch (Exception ignored) {}
                }

                if (tag == null || tag.isEmpty()) {
                    MAIN.post(new Runnable() {
                        @Override public void run() {
                            cb.onError("Nao foi possivel verificar releases em github.com/" + GITHUB_REPO);
                        }
                    });
                    return;
                }

                final String finalTag = tag;
                final String finalBody = body;
                final String finalDl = dl;
                String cleanTag = tag.startsWith("v") || tag.startsWith("V") ? tag.substring(1) : tag;
                final boolean newer = !cleanTag.isEmpty() && !cleanTag.equals(currentVersion);
                MAIN.post(new Runnable() {
                    @Override public void run() { cb.onReleaseFound(finalTag, finalBody, finalDl, newer); }
                });
            }
        }).start();
    }

    public static void downloadApk(final Context ctx, final String fallbackUrl,
                                   final String resolver, final String fileName,
                                   final ProgressCallback cb) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    postProgress(cb, 2, "Preparando download...");
                    String finalUrl = resolveUrl(fallbackUrl, resolver);
                    if (finalUrl == null || !finalUrl.startsWith("http")) {
                        postError(cb, "Link invalido.");
                        return;
                    }

                    File outDir = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                    if (outDir == null) outDir = ctx.getCacheDir();
                    if (!outDir.exists()) outDir.mkdirs();
                    File outFile = new File(outDir, fileName);

                    postProgress(cb, 5, "Conectando...");
                    HttpURLConnection conn = openFollowingRedirects(finalUrl, 6);
                    int code = conn.getResponseCode();
                    if (code < 200 || code >= 300) {
                        conn.disconnect();
                        postError(cb, "Servidor respondeu HTTP " + code);
                        return;
                    }

                    long total = conn.getContentLength();
                    InputStream in = new BufferedInputStream(conn.getInputStream());
                    FileOutputStream fos = new FileOutputStream(outFile);
                    byte[] buf = new byte[32768];
                    long downloaded = 0;
                    int read;
                    int lastPct = -1;
                    while ((read = in.read(buf)) != -1) {
                        fos.write(buf, 0, read);
                        downloaded += read;
                        if (total > 0) {
                            int pct = (int) ((downloaded * 100L) / total);
                            if (pct != lastPct) {
                                lastPct = pct;
                                postProgress(cb, pct, formatMb(downloaded) + " / " + formatMb(total));
                            }
                        } else if (downloaded % (256 * 1024) < 32768) {
                            postProgress(cb, 50, formatMb(downloaded) + "...");
                        }
                    }
                    fos.flush();
                    fos.close();
                    in.close();
                    conn.disconnect();

                    if (outFile.length() < 10000) {
                        postError(cb, "Arquivo incompleto (" + outFile.length() + " bytes).");
                        return;
                    }
                    postComplete(cb, outFile);
                } catch (Exception e) {
                    postError(cb, "Erro no download: " + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
                }
            }
        }).start();
    }

    private static String resolveUrl(String fallbackUrl, String resolver) {
        if (resolver == null) return fallbackUrl;
        try {
            if ("smarttube_gh".equals(resolver)) {
                String json = httpGetText("https://api.github.com/repos/yuliskov/SmartTube/releases/latest");
                JSONArray assets = new JSONObject(json).getJSONArray("assets");
                String univ = null;
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.getJSONObject(i);
                    String n = a.optString("name", "");
                    String dl = a.optString("browser_download_url", "");
                    if (n.contains("armeabi-v7a") && n.endsWith(".apk")) return dl;
                    if (n.contains("universal") && n.endsWith(".apk")) univ = dl;
                }
                if (univ != null) return univ;
            } else if ("cloudstream_gh".equals(resolver)) {
                String json = httpGetText("https://api.github.com/repos/recloudstream/cloudstream/releases/latest");
                JSONArray assets = new JSONObject(json).getJSONArray("assets");
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.getJSONObject(i);
                    String dl = a.optString("browser_download_url", "");
                    if (dl.endsWith(".apk")) return dl;
                }
            } else if ("aurora_fdroid".equals(resolver)) {
                String json = httpGetText("https://f-droid.org/api/v1/packages/com.aurora.store");
                int ver = new JSONObject(json).optInt("suggestedVersionCode", 0);
                if (ver > 0) return "https://f-droid.org/repo/com.aurora.store_" + ver + ".apk";
            } else if ("vlc_fdroid".equals(resolver)) {
                String json = httpGetText("https://f-droid.org/api/v1/packages/org.videolan.vlc");
                int ver = new JSONObject(json).optInt("suggestedVersionCode", 0);
                if (ver > 0) return "https://f-droid.org/repo/org.videolan.vlc_" + ver + ".apk";
            }
        } catch (Exception ignored) {}
        return fallbackUrl;
    }

    /**
     * Installs any third-party APK silently via Root (`pm install -r`), falling back to system UI if no Root.
     */
    public static void installApkSilentOrUi(final Context ctx, final File apkFile, final InstallResultCallback cb) {
        if (!HardwareProbe.hasRoot()) {
            installApk(ctx, apkFile);
            if (cb != null) cb.onInstalled(true, "Instalador aberto");
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                String res = RootController.runRootScript("pm install -r \"" + apkFile.getAbsolutePath() + "\"");
                final boolean ok = res != null && res.contains("Success");
                if (!ok) {
                    MAIN.post(new Runnable() {
                        @Override public void run() { installApk(ctx, apkFile); }
                    });
                }
                if (cb != null) {
                    final String msg = ok ? "Instalado automaticamente com sucesso!" : "Abrindo instalador padrao (" + res + ")";
                    MAIN.post(new Runnable() {
                        @Override public void run() { cb.onInstalled(ok, msg); }
                    });
                }
            }
        }).start();
    }

    public static void installApk(Context ctx, File apkFile) {
        Intent intent = new Intent(Intent.ACTION_VIEW);
        Uri uri;
        if (Build.VERSION.SDK_INT >= 24) {
            uri = ApkFileProvider.getUriForFile(ctx, apkFile);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } else {
            uri = Uri.fromFile(apkFile);
        }
        intent.setDataAndType(uri, "application/vnd.android.package-archive");
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(intent);
    }

    public static void installSelfUpdate(final Context ctx, final File apkFile) {
        if (!HardwareProbe.hasRoot()) {
            installApk(ctx, apkFile);
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String path = apkFile.getAbsolutePath().replace("\"", "\\\"");
                    Process su = Runtime.getRuntime().exec("su");
                    DataOutputStream os = new DataOutputStream(su.getOutputStream());
                    os.writeBytes("pm install -r \"" + path + "\" && am start -n com.darkwolf.os/.MainActivity\n");
                    os.writeBytes("exit\n");
                    os.flush();
                    int code = su.waitFor();
                    if (code != 0) {
                        MAIN.post(new Runnable() { @Override public void run() { installApk(ctx, apkFile); } });
                    }
                } catch (Exception e) {
                    MAIN.post(new Runnable() { @Override public void run() { installApk(ctx, apkFile); } });
                }
            }
        }).start();
    }

    private static String httpGetText(String urlStr) throws Exception {
        HttpURLConnection conn = openFollowingRedirects(urlStr, 4);
        BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        br.close();
        conn.disconnect();
        return sb.toString();
    }

    public static HttpURLConnection openFollowingRedirects(String urlStr, int maxRedirects) throws Exception {
        String current = urlStr;
        for (int i = 0; i <= maxRedirects; i++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("User-Agent", UA);
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null) throw new Exception("Redirect sem destino");
                if (loc.startsWith("/")) {
                    URL base = new URL(current);
                    loc = base.getProtocol() + "://" + base.getHost() + loc;
                }
                current = loc;
            } else {
                return conn;
            }
        }
        throw new Exception("Muitos redirecionamentos");
    }

    private static String formatMb(long bytes) {
        return String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    private static void postProgress(final ProgressCallback cb, final int pct, final String msg) {
        MAIN.post(new Runnable() { @Override public void run() { cb.onProgress(pct, msg); } });
    }

    private static void postComplete(final ProgressCallback cb, final File f) {
        MAIN.post(new Runnable() { @Override public void run() { cb.onComplete(f); } });
    }

    private static void postError(final ProgressCallback cb, final String err) {
        MAIN.post(new Runnable() { @Override public void run() { cb.onError(err); } });
    }
}
