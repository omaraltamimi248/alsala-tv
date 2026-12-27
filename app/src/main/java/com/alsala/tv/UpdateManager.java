package com.alsala.tv;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * تحديث التطبيق والرجوع لنسخة سابقة من داخل الإعدادات.
 * تُقرأ المعلومات من ملف version.json على المستودع، ثم يُنزَّل APK ويُفتح مُثبّت النظام.
 * بيانات التطبيق (القنوات وترتيبها) لا تُمس لأن اسم الحزمة والتوقيع لا يتغيران.
 */
public final class UpdateManager {

    public static final String VERSION_URL =
            "https://raw.githubusercontent.com/omaraltamimi248/alsala-tv/main/updates/version.json";

    public static final class Info {
        public int code;
        public String name;
        public String url;
        public String notes;

        boolean valid() {
            return url != null && url.startsWith("http") && name != null;
        }
    }

    private UpdateManager() {
    }

    /** رقم الإصدار المثبّت حاليًا. */
    public static int currentVersionCode(Context c) {
        try {
            PackageInfo p = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? (int) p.getLongVersionCode() : p.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    public static String currentVersionName(Context c) {
        try {
            PackageInfo p = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return p.versionName == null ? "?" : p.versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    /** يقرأ قسمًا من version.json: "latest" أو "rollback". */
    public static Info fetch(String key) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(VERSION_URL + "?t=" + System.currentTimeMillis()).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(10000);
        c.setRequestProperty("Cache-Control", "no-cache");
        try (InputStream in = c.getInputStream()) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            JSONObject root = new JSONObject(bo.toString("UTF-8"));
            JSONObject o = root.optJSONObject(key);
            if (o == null) return null;
            Info i = new Info();
            i.code = o.optInt("versionCode", 0);
            i.name = o.optString("versionName", "");
            i.url = o.optString("url", "");
            i.notes = o.optString("notes", "");
            return i.valid() ? i : null;
        } finally {
            c.disconnect();
        }
    }

    /** ينزّل ملف APK إلى مجلد الكاش ويُرجع الملف. */
    public static File download(Context c, Info info) throws Exception {
        File dir = new File(c.getCacheDir(), "updates");
        if (!dir.exists() && !dir.mkdirs()) throw new Exception("cache");
        File out = new File(dir, "alsala-" + info.code + ".apk");

        HttpURLConnection conn = (HttpURLConnection) new URL(info.url).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setInstanceFollowRedirects(true);
        try (InputStream in = conn.getInputStream();
             FileOutputStream fo = new FileOutputStream(out)) {
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) > 0) fo.write(b, 0, n);
        } finally {
            conn.disconnect();
        }
        return out;
    }

    /** يفتح مُثبّت النظام لهذا الملف. يرجع false إذا ما قدرنا نفتحه. */
    public static boolean install(Context c, File apk) {
        try {
            Uri uri = FileProvider.getUriForFile(c, c.getPackageName() + ".files", apk);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** هل يحتاج المستخدم السماح بالتثبيت من هذا التطبيق؟ */
    public static boolean needsInstallPermission(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            return !c.getPackageManager().canRequestPackageInstalls();
        }
        return false;
    }

    public static void openInstallPermission(Context c) {
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + c.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
        } catch (Exception e) {
            try {
                Intent i = new Intent(Settings.ACTION_SECURITY_SETTINGS);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(i);
            } catch (Exception ignored) {
            }
        }
    }
}
