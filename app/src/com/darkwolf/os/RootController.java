package com.darkwolf.os;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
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
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Root operations for slimBOXtv Android 9 on SuperTV Black X (p231):
 * - Instant BR NTP & HTTP clock sync + Sao Paulo timezone
 * - Front LED GPIO toggle (fixes inverted Red/Blue LED on p231 running p212 ROM)
 * - Clean HDMI Sleep (fixes p231 reboot-on-shutdown bl301 quirk) & Reboot
 * - 1-click ROM Russian bloatware removal
 * - GitHub / PC / USB Boot Logo (darkwolf_logo.img) & Boot Animation (bootanimation.zip) flasher
 */
public class RootController {

    public interface StatusCallback {
        void onStatus(String message);
        void onDone(String summary);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final String PREFS = "darkwolf_hw_prefs";
    private static volatile boolean bootInitDone = false;

    public static String runRootScript(String script) {
        try {
            Process su = Runtime.getRuntime().exec("su");
            DataOutputStream os = new DataOutputStream(su.getOutputStream());
            os.writeBytes(script + "\nexit\n");
            os.flush();
            BufferedReader br = new BufferedReader(new InputStreamReader(su.getInputStream()));
            BufferedReader err = new BufferedReader(new InputStreamReader(su.getErrorStream()));
            StringBuilder out = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) out.append(line).append("\n");
            while ((line = err.readLine()) != null) out.append(line).append("\n");
            br.close();
            err.close();
            su.waitFor();
            return out.toString().trim();
        } catch (Exception e) {
            return "ERR: " + e.getMessage();
        }
    }

    /**
     * Runs quietly on startup:
     * 1) Sets Brazil NTP (a.st1.ntp.br) + America/Sao_Paulo timezone & syncs exact clock from HTTP Date header
     * 2) Maps physical remote Power button to Sleep (Standby) instead of reboot-looping PowerOff
     * 3) Applies user's front LED polarity preference
     */
    public static void runStartupFixes(final Context ctx, final Runnable onClockUpdated) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                if (HardwareProbe.hasRoot() && !bootInitDone) {
                    bootInitDone = true;
                    SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                    boolean invertLed = sp.getBoolean("led_blue_active", true);
                    StringBuilder sb = new StringBuilder();
                    sb.append("setprop persist.sys.timezone America/Sao_Paulo 2>/dev/null\n");
                    sb.append("settings put global ntp_server a.st1.ntp.br 2>/dev/null\n");
                    sb.append("settings put global auto_time 1 2>/dev/null\n");
                    sb.append("settings put global power_button_suppression 0 2>/dev/null\n");
                    sb.append("appops set com.darkwolf.os SYSTEM_ALERT_WINDOW allow 2>/dev/null\n");
                    // Configure custom IR remote (0xad524fb0 -> custom 0x4fb0, scancode 0x52 -> key 69 F11 WAKE)
                    // so pressing Power on the remote opens DarkWolFos Power Menu when awake and wakes from Standby!
                    sb.append("setprop persist.vendor.sys.custom_ir_power_key 0xad524fb0 2>/dev/null\n");
                    sb.append("setprop ubootenv.var.custom_ir_power_key 0xad524fb0 2>/dev/null\n");
                    sb.append("mount -o rw,remount /vendor 2>/dev/null\n");
                    sb.append("if [ ! -f /vendor/etc/remote.tab6 ] || ! grep -q '0x4fb0' /vendor/etc/remote.tab6 2>/dev/null; then\n");
                    sb.append("  printf 'custom_name = darkwolf-remote\\ncustom_code = 0x4fb0\\nrelease_delay = 80\\n\\nkey_begin\\n\\t0x52 69\\nkey_end\\n' > /vendor/etc/remote.tab6 2>/dev/null\n");
                    sb.append("  chmod 644 /vendor/etc/remote.tab6 2>/dev/null\n");
                    sb.append("fi\n");
                    sb.append("if [ -f /vendor/usr/keylayout/Vendor_0001_Product_0001.kl ] && ! grep -q 'F11.*WAKE' /vendor/usr/keylayout/Vendor_0001_Product_0001.kl 2>/dev/null; then\n");
                    sb.append("  sed -i 's/key 69[[:space:]]*F11$/key 69   F11   WAKE/' /vendor/usr/keylayout/Vendor_0001_Product_0001.kl 2>/dev/null\n");
                    sb.append("fi\n");
                    sb.append("/vendor/bin/remotecfg -t /vendor/etc/remote.tab6 2>/dev/null\n");
                    // Start unbuffered physical IR Power button daemon (getevent -c 2 flushes immediately on press!)
                    sb.append("cat << 'EOF_PWR' > /data/local/tmp/dw_power_daemon.sh\n");
                    sb.append("#!/system/bin/sh\n");
                    sb.append("while true; do\n");
                    sb.append("  ev=$(getevent -c 2 /dev/input/event1 2>/dev/null)\n");
                    sb.append("  case \"$ev\" in\n");
                    sb.append("    *\"0001 0045 00000001\"*|*\"0001 0074 00000001\"*)\n");
                    sb.append("      pinfo=$(dumpsys power 2>/dev/null | grep -E 'Display Power:|mLastWakeTime=')\n");
                    sb.append("      if echo \"$pinfo\" | grep -q 'Display Power: state=ON'; then\n");
                    sb.append("        if ! echo \"$pinfo\" | grep -qE 'mLastWakeTime=.*\\([0-9]{1,3} ms ago\\)'; then\n");
                    sb.append("          if ! dumpsys window windows 2>/dev/null | grep -q 'com.darkwolf.os.PowerMenuActivity'; then\n");
                    sb.append("            am start --activity-single-top -f 0x10800000 -n com.darkwolf.os/.PowerMenuActivity >/dev/null 2>&1\n");
                    sb.append("          fi\n");
                    sb.append("        fi\n");
                    sb.append("      fi\n");
                    sb.append("      ;;\n");
                    sb.append("  esac\n");
                    sb.append("done\n");
                    sb.append("EOF_PWR\n");
                    sb.append("chmod 755 /data/local/tmp/dw_power_daemon.sh\n");
                    sb.append("pkill -f dw_power_daemon.sh 2>/dev/null\n");
                    sb.append("nohup sh /data/local/tmp/dw_power_daemon.sh >/dev/null 2>&1 &\n");
                    if (invertLed) {
                        sb.append(buildLedPolarityCommand(true));
                    }
                    runRootScript(sb.toString());
                }

                // Instant HTTP time sync if clock is still unsynced (e.g. year < 2025 or right after AC power-on)
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL("https://itunes.apple.com").openConnection();
                    c.setRequestMethod("HEAD");
                    c.setConnectTimeout(6000);
                    c.setReadTimeout(6000);
                    long serverDate = c.getDate();
                    c.disconnect();
                    if (serverDate > 1700000000000L && Math.abs(System.currentTimeMillis() - serverDate) > 90000L) {
                        if (HardwareProbe.hasRoot()) {
                            long sec = serverDate / 1000L;
                            String fmt = new SimpleDateFormat("MMddHHmmyyyy.ss", Locale.US).format(new Date(serverDate));
                            runRootScript("date @" + sec + " 2>/dev/null || date " + fmt + " 2>/dev/null");
                        }
                        if (onClockUpdated != null) MAIN.post(onClockUpdated);
                    }
                } catch (Exception ignored) {}
            }
        }).start();
    }

    private static String buildLedPolarityCommand(boolean activeBlue) {
        // On p231 boards running p212 universal kernel, sys_led brightness 0 vs 1 swaps Red <-> Blue
        String val = activeBlue ? "0" : "255";
        String alt = activeBlue ? "255" : "0";
        return "for led in /sys/class/leds/*; do\n"
             + "  [ -d \"$led\" ] || continue\n"
             + "  name=$(basename \"$led\")\n"
             + "  echo none > \"$led/trigger\" 2>/dev/null\n"
             + "  case \"$name\" in\n"
             + "    *blue*|*net*) echo " + alt + " > \"$led/brightness\" 2>/dev/null ;;\n"
             + "    *red*|*sys*|*led*) echo " + val + " > \"$led/brightness\" 2>/dev/null ;;\n"
             + "  esac\n"
             + "done\n";
    }

    public static String toggleFrontLedPolarity(Context ctx) {
        if (!HardwareProbe.hasRoot()) return "Ative o Root nas configuracoes da slimBOXtv primeiro.";
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean next = !sp.getBoolean("led_blue_active", true);
        sp.edit().putBoolean("led_blue_active", next).apply();
        String debug = runRootScript(buildLedPolarityCommand(next) + "ls /sys/class/leds 2>/dev/null");
        return "Polaridade do LED frontal alternada (" + (next ? "Modo Azul/Invertido" : "Modo Padrao") + ").\nControladores: " + (debug.isEmpty() ? "GPIO fixo no bootloader" : debug);
    }

    public static void powerAction(final Context ctx, final String action) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                if ("sleep".equals(action)) {
                    // Clear stay_on_while_plugged_in so AC-powered TV Box accepts KEYCODE_SLEEP (223), and dim front LED
                    runRootScript(buildLedPolarityCommand(false)
                            + "settings put global stay_on_while_plugged_in 0 2>/dev/null\n"
                            + "input keyevent 223\n");
                } else if ("reboot".equals(action)) {
                    runRootScript("svc power reboot || reboot");
                } else if ("shutdown".equals(action)) {
                    runRootScript("setprop sys.powerctl shutdown || svc power shutdown || reboot -p");
                }
            }
        }).start();
    }

    public static String forceDefaultLauncher() {
        if (!HardwareProbe.hasRoot()) {
            return "Ative o Root em Configuracoes -> slimBOXtv settings -> Root.";
        }
        runRootScript("cmd package set-home-activity com.darkwolf.os/.MainActivity");
        return "DarkWolFos fixado como Tela Inicial padrao!";
    }

    public static void cleanRomBloatware(final Context ctx, final StatusCallback cb) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                if (!HardwareProbe.hasRoot()) {
                    postDone(cb, "Ative o Root nas configuracoes da slimBOXtv primeiro.");
                    return;
                }
                postStatus(cb, "Limpando aplicativos russos e tranqueiras da ROM...");
                PackageManager pm = ctx.getPackageManager();
                List<ApplicationInfo> apps = pm.getInstalledApplications(0);

                String[] bloatNames = {
                        "kinotrend", "fmplay", "torrserve", "airreceiver", "aerial views",
                        "alpha backup", "yandex", "amplificador de som", "miracast"
                };
                String[] bloatPkgs = {
                        "ru.kinotrend", "com.fmplay", "ru.yourok.torrserve", "com.softmedia.receiver",
                        "com.unnologic.aerialviews", "ru.yandex", "com.alphabackup"
                };

                StringBuilder cmd = new StringBuilder();
                int count = 0;
                for (ApplicationInfo ai : apps) {
                    String pkg = ai.packageName;
                    if (pkg.equals(ctx.getPackageName())
                            || pkg.startsWith("com.android.")
                            || pkg.startsWith("com.google.android.")
                            || pkg.equals("cm.aptoidetv.pt")
                            || pkg.contains("smarttube")
                            || pkg.contains("videomanager.tv")
                            || pkg.contains("leankeyboard")
                            || pkg.contains("netflix")
                            || pkg.contains("amazon")
                            || pkg.contains("unitv")
                            || pkg.contains("stremio")
                            || pkg.contains("cloudstream")
                            || pkg.contains("apple")
                            || pkg.contains("wbd.stream")) {
                        continue;
                    }
                    String lbl = pm.getApplicationLabel(ai) != null
                            ? pm.getApplicationLabel(ai).toString().toLowerCase(Locale.US) : "";
                    String pkgLow = pkg.toLowerCase(Locale.US);

                    boolean hit = false;
                    for (String p : bloatNames) if (lbl.contains(p)) { hit = true; break; }
                    if (!hit) for (String p : bloatPkgs) if (pkgLow.contains(p)) { hit = true; break; }

                    if (hit) {
                        cmd.append("pm uninstall --user 0 ").append(pkg)
                           .append(" >/dev/null 2>&1 || pm disable-user --user 0 ").append(pkg)
                           .append(" >/dev/null 2>&1\n");
                        count++;
                    }
                }

                if (count > 0) {
                    runRootScript(cmd.toString());
                    postDone(cb, count + " tranqueiras da ROM foram removidas! Sistema mais leve.");
                } else {
                    postDone(cb, "O sistema ja esta 100% limpo!");
                }
            }
        }).start();
    }

    /**
     * Pulls darkwolf_logo.img & bootanimation.zip directly from GitHub Release (or PC / USB fallback)
     * and flashes the real /dev/block/.../logo partition + bootanimation paths so slimboxtv splash is gone.
     */
    public static void applyBootAndLogoFromGithub(final Context ctx, final StatusCallback cb) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                if (!HardwareProbe.hasRoot()) {
                    postDone(cb, "Root nao ativo. Va em Configuracoes -> slimBOXtv settings -> Root.");
                    return;
                }
                try {
                    File workDir = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                    if (workDir == null) workDir = ctx.getCacheDir();
                    if (!workDir.exists()) workDir.mkdirs();

                    File localLogo = new File(workDir, "darkwolf_logo.img");
                    File localAnim = new File(workDir, "bootanimation.zip");

                    postStatus(cb, "Baixando darkwolf_logo.img do GitHub...");
                    downloadFollowingRedirects(DownloadAndInstall.GITHUB_LATEST_DL + "darkwolf_logo.img", localLogo);
                    postStatus(cb, "Baixando bootanimation.zip do GitHub...");
                    downloadFollowingRedirects(DownloadAndInstall.GITHUB_LATEST_DL + "bootanimation.zip", localAnim);

                    String logoPath = (localLogo.exists() && localLogo.length() > 100000)
                            ? localLogo.getAbsolutePath()
                            : runRootScript("find /mnt/media_rw /storage /sdcard -maxdepth 3 -name 'darkwolf_logo.img' 2>/dev/null | head -n 1");
                    String animPath = (localAnim.exists() && localAnim.length() > 100000)
                            ? localAnim.getAbsolutePath()
                            : runRootScript("find /mnt/media_rw /storage /sdcard -maxdepth 3 -name 'bootanimation.zip' 2>/dev/null | head -n 1");

                    if ((logoPath == null || logoPath.isEmpty()) && (animPath == null || animPath.isEmpty())) {
                        postDone(cb, "Nao consegui baixar os arquivos de boot do GitHub. Verifique o Wi-Fi.");
                        return;
                    }

                    StringBuilder script = new StringBuilder();
                    if (logoPath != null && !logoPath.isEmpty() && !logoPath.startsWith("ERR")) {
                        postStatus(cb, "Substituindo logo colorida inicial da slimboxtv...");
                        script.append("LOGO_DEV=\"\"\n");
                        script.append("for p in /dev/block/logo $(find /dev/block -name logo 2>/dev/null); do if [ -e \"$p\" ]; then LOGO_DEV=\"$p\"; break; fi; done\n");
                        script.append("if [ -n \"$LOGO_DEV\" ]; then\n");
                        script.append("  dd if=\"").append(logoPath).append("\" of=\"$LOGO_DEV\" bs=65536 conv=fsync 2>&1\n");
                        script.append("  echo \"LOGO_GRAVADO_EM:$LOGO_DEV\"\n");
                        script.append("fi\n");
                    }

                    if (animPath != null && !animPath.isEmpty() && !animPath.startsWith("ERR")) {
                        postStatus(cb, "Aplicando animacao DarkWolFos...");
                        script.append("mount -o rw,remount / 2>/dev/null\n");
                        script.append("mount -o rw,remount /system 2>/dev/null\n");
                        script.append("mount -o rw,remount /product 2>/dev/null\n");
                        script.append("mount -o rw,remount /vendor 2>/dev/null\n");
                        script.append("for d in /system/media /product/media /vendor/media /oem/media; do\n");
                        script.append("  if [ -d \"$d\" ] && [ -f \"$d/bootanimation.zip\" ]; then\n");
                        script.append("    cp \"").append(animPath).append("\" \"$d/bootanimation.zip\" && chmod 644 \"$d/bootanimation.zip\" && echo \"ANIM_EM:$d\"\n");
                        script.append("  fi\n");
                        script.append("done\n");
                    }
                    script.append("sync\n");

                    String out = runRootScript(script.toString());
                    postDone(cb, "Logo e abertura DarkWolFos aplicados direto do GitHub!\n\n" + out + "\n\nReinicie a box para ver a nova abertura!");
                } catch (Exception e) {
                    postDone(cb, "Erro: " + e.getMessage());
                }
            }
        }).start();
    }

    private static boolean downloadFollowingRedirects(String urlStr, File dst) {
        try {
            HttpURLConnection c = DownloadAndInstall.openFollowingRedirects(urlStr, 6);
            if (c.getResponseCode() != 200) {
                c.disconnect();
                return false;
            }
            InputStream in = new BufferedInputStream(c.getInputStream());
            FileOutputStream fos = new FileOutputStream(dst);
            byte[] buf = new byte[32768];
            int r;
            while ((r = in.read(buf)) != -1) fos.write(buf, 0, r);
            fos.flush();
            fos.close();
            in.close();
            c.disconnect();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static void postStatus(final StatusCallback cb, final String msg) {
        MAIN.post(new Runnable() { @Override public void run() { cb.onStatus(msg); } });
    }

    private static void postDone(final StatusCallback cb, final String msg) {
        MAIN.post(new Runnable() { @Override public void run() { cb.onDone(msg); } });
    }
}
