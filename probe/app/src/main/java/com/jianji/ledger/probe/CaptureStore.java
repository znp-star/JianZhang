package com.jianji.ledger.probe;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 采集数据的本地存储：追加写 JSONL 到应用私有目录，导出到系统“下载”目录。不联网。 */
public final class CaptureStore {

    public static final String PKG_WECHAT = "com.tencent.mm";
    public static final String PKG_ALIPAY = "com.eg.android.AlipayGphone";
    private static final String LOG_FILE = "capture_log.jsonl";
    private static final long MAX_FILE_BYTES = 12L * 1024 * 1024;

    private static CaptureStore instance;

    private final Context ctx;
    private final File logFile;
    private final SharedPreferences prefs;

    private CaptureStore(Context context) {
        ctx = context.getApplicationContext();
        logFile = new File(ctx.getFilesDir(), LOG_FILE);
        prefs = ctx.getSharedPreferences("probe", Context.MODE_PRIVATE);
    }

    public static synchronized CaptureStore get(Context context) {
        if (instance == null) {
            instance = new CaptureStore(context);
        }
        return instance;
    }

    public static boolean isTargetPackage(String pkg) {
        return PKG_WECHAT.equals(pkg) || PKG_ALIPAY.equals(pkg);
    }

    // ---------- 场景 ----------

    public synchronized String getScenarioId() {
        return prefs.getString("scenario_id", ProbeScenarios.DEFAULT_ID);
    }

    public synchronized void setScenarioId(String id) {
        prefs.edit().putString("scenario_id", id).apply();
    }

    // ---------- 追加采集 ----------

    public synchronized void appendA11y(String pkg, String eventType, String className,
                                        List<String> texts, boolean truncated) {
        try {
            JSONObject o = new JSONObject();
            o.put("kind", "a11y");
            o.put("pkg", pkg);
            o.put("eventType", eventType);
            o.put("className", safe(className));
            o.put("textCount", texts.size());
            o.put("truncated", truncated);
            JSONArray arr = new JSONArray();
            for (String t : texts) {
                arr.put(t);
            }
            o.put("texts", arr);
            append(o);
        } catch (Exception ignored) {
        }
    }

    public synchronized void appendNotif(String pkg, String key, String title, String text,
                                         String bigText, String subText, String textLines,
                                         String ticker, String extrasSummary, long postTime,
                                         String channelId) {
        try {
            JSONObject o = new JSONObject();
            o.put("kind", "notif");
            o.put("pkg", pkg);
            o.put("key", safe(key));
            o.put("title", safe(title));
            o.put("text", safe(text));
            o.put("bigText", safe(bigText));
            o.put("subText", safe(subText));
            o.put("textLines", safe(textLines));
            o.put("ticker", safe(ticker));
            o.put("extras", safe(extrasSummary));
            o.put("postTime", postTime);
            o.put("channelId", safe(channelId));
            append(o);
        } catch (Exception ignored) {
        }
    }

    /** 诊断元数据：被过滤/文本为空的页面只记录包名、类名、文本条数、原因，不含任何页面文字。 */
    public synchronized void appendDiag(String pkg, String eventType, String className,
                                        int textCount, String reason, int windowsRoots,
                                        boolean activeRootOk, boolean sourceRootOk) {
        try {
            JSONObject o = new JSONObject();
            o.put("kind", "diag");
            o.put("pkg", pkg);
            o.put("eventType", eventType);
            o.put("className", safe(className));
            o.put("textCount", textCount);
            o.put("reason", safe(reason));
            o.put("windowsRoots", windowsRoots);
            o.put("activeRootOk", activeRootOk);
            o.put("sourceRootOk", sourceRootOk);
            append(o);
        } catch (Exception ignored) {
        }
    }

    private void append(JSONObject o) throws Exception {
        if (logFile.exists() && logFile.length() > MAX_FILE_BYTES) {
            return; // 防止无限增长；已有数据足够分析
        }
        long now = System.currentTimeMillis();
        String scenarioId = getScenarioId();
        o.put("ts", now);
        o.put("time", formatTime(now));
        o.put("scenarioId", scenarioId);
        o.put("scenario", ProbeScenarios.labelOf(scenarioId));
        byte[] line = (o.toString() + "\n").getBytes(StandardCharsets.UTF_8);
        try (FileOutputStream fos = new FileOutputStream(logFile, true)) {
            fos.write(line);
        }
        String kind = o.optString("kind");
        String key = "a11y".equals(kind) ? "count_a11y" : "notif".equals(kind) ? "count_notif" : "count_diag";
        prefs.edit().putLong(key, prefs.getLong(key, 0) + 1).apply();
    }

    // ---------- 计数与预览 ----------

    public synchronized long getA11yCount() {
        return prefs.getLong("count_a11y", 0);
    }

    public synchronized long getNotifCount() {
        return prefs.getLong("count_notif", 0);
    }

    public synchronized long getDiagCount() {
        return prefs.getLong("count_diag", 0);
    }

    public synchronized long getTotalCount() {
        return getA11yCount() + getNotifCount();
    }

    public synchronized String getPreview(int maxLines, int maxCharsPerLine) {
        if (!logFile.exists()) {
            return "（还没有采集到数据）";
        }
        List<String> last = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(new FileInputStream(logFile), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                last.add(line);
                if (last.size() > maxLines) {
                    last.remove(0);
                }
            }
        } catch (Exception e) {
            return "（读取预览失败：" + e.getMessage() + "）";
        }
        StringBuilder sb = new StringBuilder();
        for (String line : last) {
            if (line.length() > maxCharsPerLine) {
                line = line.substring(0, maxCharsPerLine) + "…";
            }
            sb.append(line).append('\n');
        }
        return sb.toString();
    }

    // ---------- 导出 / 清空 ----------

    public synchronized String exportToDownloads() throws Exception {
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String fileName = "jianzhang_probe_" + stamp + ".txt";

        StringBuilder sb = new StringBuilder();
        JSONObject meta = new JSONObject();
        meta.put("kind", "meta");
        meta.put("app", "jianzhang-probe");
        meta.put("version", "0.3.0");
        meta.put("exportedAt", formatTime(System.currentTimeMillis()));
        meta.put("a11yCount", getA11yCount());
        meta.put("notifCount", getNotifCount());
        meta.put("diagCount", getDiagCount());
        sb.append(meta.toString()).append('\n');

        if (logFile.exists()) {
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(new FileInputStream(logFile), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    sb.append(line).append('\n');
                }
            }
        }

        ContentValues values = new ContentValues();
        values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
        values.put(MediaStore.Downloads.MIME_TYPE, "text/plain");
        values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
        Uri uri = ctx.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null) {
            throw new Exception("无法在“下载”目录创建文件");
        }
        try (OutputStream os = ctx.getContentResolver().openOutputStream(uri)) {
            if (os == null) {
                throw new Exception("无法写入导出文件");
            }
            os.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        }
        prefs.edit()
                .putString("last_export_uri", uri.toString())
                .putString("last_export_name", fileName)
                .apply();
        return fileName;
    }

    public synchronized String getLastExportUri() {
        return prefs.getString("last_export_uri", null);
    }

    public synchronized String getLastExportName() {
        return prefs.getString("last_export_name", null);
    }

    public synchronized void clearAll() {
        //noinspection ResultOfMethodCallIgnored
        logFile.delete();
        prefs.edit()
                .remove("count_a11y")
                .remove("count_notif")
                .remove("count_diag")
                .remove("last_export_uri")
                .remove("last_export_name")
                .apply();
    }

    // ---------- 工具 ----------

    private static String formatTime(long ts) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date(ts));
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }
}
