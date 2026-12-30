package com.darkwolf.os;

import android.os.Build;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Deep hardware & Wi-Fi chip detector for Amlogic S905D / S905X (p231 / p212) boxes.
 * Reads SDIO IDs, loaded kernel modules, and system properties without needing to open the case.
 */
public class HardwareProbe {

    private static final Map<String, String> SDIO_KNOWN = new HashMap<String, String>();
    static {
        SDIO_KNOWN.put("02d0:a9a6", "Broadcom/Ampak AP6212 (BCM43430)");
        SDIO_KNOWN.put("02d0:a9bf", "Broadcom/Ampak AP6255 (BCM43455 Dual-Band)");
        SDIO_KNOWN.put("02d0:4330", "Broadcom/Ampak AP6330 (BCM4330)");
        SDIO_KNOWN.put("02d0:4335", "Broadcom/Ampak AP6335 (BCM4335)");
        SDIO_KNOWN.put("02d0:4354", "Broadcom/Ampak AP6354 (BCM4354)");
        SDIO_KNOWN.put("02d0:4356", "Broadcom/Ampak AP6356S (BCM4356)");
        SDIO_KNOWN.put("02d0:a94d", "Broadcom/Ampak AP6234");
        SDIO_KNOWN.put("02d0:a9a4", "Broadcom/Ampak AP6236 (BCM43436)");
        SDIO_KNOWN.put("0271:050a", "Qualcomm Atheros QCA9377 (Dual-Band + BT)");
        SDIO_KNOWN.put("0271:0701", "Qualcomm Atheros QCA9377 / QCA6174");
        SDIO_KNOWN.put("024c:b723", "Realtek RTL8723BS (Wi-Fi + BT)");
        SDIO_KNOWN.put("024c:d723", "Realtek RTL8723DS (Wi-Fi + BT)");
        SDIO_KNOWN.put("024c:b822", "Realtek RTL8822BS (Dual-Band + BT)");
        SDIO_KNOWN.put("024c:c822", "Realtek RTL8822CS (Dual-Band + BT)");
        SDIO_KNOWN.put("024c:f179", "Realtek RTL8189FTV");
        SDIO_KNOWN.put("024c:8179", "Realtek RTL8189ES");
        SDIO_KNOWN.put("024c:b821", "Realtek RTL8821CS");
        SDIO_KNOWN.put("1ae0:0011", "Ssv6051 / SV6051P");
        SDIO_KNOWN.put("3030:3030", "SV6051P / SouthSilicon Valley");
    }

    public static String getProp(String key) {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"getprop", key});
            BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line = br.readLine();
            br.close();
            p.destroy();
            return line != null ? line.trim() : "";
        } catch (Exception e) {
            return "";
        }
    }

    private static String readSmallFile(File f) {
        if (!f.exists() || !f.canRead()) return "";
        StringBuilder sb = new StringBuilder();
        try {
            BufferedReader br = new BufferedReader(new FileReader(f));
            String line;
            int count = 0;
            while ((line = br.readLine()) != null && count < 40) {
                sb.append(line).append("\n");
                count++;
            }
            br.close();
        } catch (Exception ignored) {}
        return sb.toString().trim();
    }

    public static boolean hasRoot() {
        String[] paths = {"/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su"};
        for (String p : paths) {
            if (new File(p).exists()) return true;
        }
        return false;
    }

    public static String detectWifiSummary() {
        StringBuilder found = new StringBuilder();

        // 1. Scan SDIO devices (standard for Amlogic S905X/S905D Wi-Fi/BT combos)
        File sdioDir = new File("/sys/bus/sdio/devices");
        File[] sdioList = sdioDir.listFiles();
        if (sdioList != null) {
            for (File dev : sdioList) {
                String vendor = readSmallFile(new File(dev, "vendor")).replace("0x", "").toLowerCase(Locale.US);
                String device = readSmallFile(new File(dev, "device")).replace("0x", "").toLowerCase(Locale.US);
                if (!vendor.isEmpty() && !device.isEmpty()) {
                    String key = vendor + ":" + device;
                    String known = SDIO_KNOWN.get(key);
                    String entry = known != null ? known + " [" + key + "]" : "SDIO " + key;
                    if (found.indexOf(entry) < 0) {
                        if (found.length() > 0) found.append(" | ");
                        found.append(entry);
                    }
                }
            }
        }

        // 2. Check Amlogic wifi_dt_dev / proc modules / props
        String[] wifiProps = {
            "ro.wifibt.module", "persist.sys.wifi.module", "wlan.driver.status",
            "wifi.interface", "ro.vendor.wifi.module"
        };
        for (String k : wifiProps) {
            String v = getProp(k);
            if (!v.isEmpty() && !v.equals("ok") && !v.equals("wlan0")) {
                if (found.length() > 0) found.append(" | ");
                found.append(k).append("=").append(v);
            }
        }

        // 3. Scan /proc/modules for known wireless drivers (dhd, 8723bs, 8822bs, qca, bcmdhd, etc.)
        String mods = readSmallFile(new File("/proc/modules"));
        if (!mods.isEmpty()) {
            String[] lines = mods.split("\n");
            for (String line : lines) {
                String modName = line.split(" ")[0].toLowerCase(Locale.US);
                if (modName.contains("dhd") || modName.contains("rtl") || modName.contains("8723")
                        || modName.contains("8822") || modName.contains("8189") || modName.contains("8188")
                        || modName.contains("qca") || modName.contains("wlan") || modName.contains("wifi")
                        || modName.contains("ssv") || modName.contains("esp") || modName.contains("bt")) {
                    if (found.length() > 0) found.append(" | ");
                    found.append("mod:").append(modName);
                }
            }
        }

        // 4. Check /sys/class/net/wlan0/device/uevent
        String uevent = readSmallFile(new File("/sys/class/net/wlan0/device/uevent"));
        if (!uevent.isEmpty()) {
            for (String line : uevent.split("\n")) {
                if (line.startsWith("DRIVER=") || line.startsWith("SDIO_ID=") || line.startsWith("MODALIAS=")) {
                    if (found.length() > 0) found.append(" | ");
                    found.append(line.trim());
                }
            }
        }

        return found.length() > 0 ? found.toString() : "Nao exposto pelo kernel (use a foto interna da placa)";
    }

    public static String buildFullReport() {
        StringBuilder sb = new StringBuilder();
        sb.append("Placa (Board): ").append(Build.BOARD).append("  |  Device: ").append(Build.DEVICE).append("\n");
        sb.append("Modelo: ").append(Build.BRAND).append(" ").append(Build.MODEL).append(" (").append(Build.MANUFACTURER).append(")\n");
        sb.append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        sb.append("Build: ").append(Build.FINGERPRINT).append("\n");
        sb.append("Hardware: ").append(Build.HARDWARE).append("  |  Bootloader: ").append(Build.BOOTLOADER).append("\n");
        sb.append("Acesso Root (su): ").append(hasRoot() ? "SIM (Pronto para Boot Dark Wolf)" : "NAO (Ative na slimBOXtv Android 9)").append("\n\n");
        sb.append("CHIP WI-FI / BLUETOOTH DETECTADO:\n");
        sb.append(detectWifiSummary());
        return sb.toString();
    }
}
