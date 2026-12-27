package com.alsala.tv;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

/** تخزين محلي فقط — مشفّر إن أمكن، وإلا مخفي داخل التطبيق. */
public final class Prefs {

    private static final String ENC_FILE = "alsala_secure";
    private static final String PLAIN_FILE = "alsala_plain";
    private static SharedPreferences cache;

    private Prefs() {
    }

    public static synchronized SharedPreferences get(Context c) {
        if (cache != null) return cache;
        try {
            MasterKey key = new MasterKey.Builder(c.getApplicationContext())
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build();
            cache = EncryptedSharedPreferences.create(
                    c.getApplicationContext(),
                    ENC_FILE,
                    key,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
            cache.edit().putBoolean("alive", true).apply();
        } catch (Throwable t) {
            cache = c.getApplicationContext().getSharedPreferences(PLAIN_FILE, Context.MODE_PRIVATE);
        }
        return cache;
    }

    public static String host(Context c) {
        return get(c).getString("host", "");
    }

    public static String user(Context c) {
        return get(c).getString("user", "");
    }

    public static String pass(Context c) {
        return get(c).getString("pass", "");
    }

    public static boolean hasAccount(Context c) {
        return !host(c).isEmpty() && !user(c).isEmpty();
    }

    public static void save(Context c, String host, String user, String pass) {
        get(c).edit()
                .putString("host", host)
                .putString("user", user)
                .putString("pass", pass)
                .commit();
    }

    /** معلومات الاشتراك بعد الدخول: تاريخ الانتهاء وعدد الاتصالات. */
    public static void saveMeta(Context c, String expDate, int maxConn) {
        get(c).edit()
                .putString("exp_date", expDate == null ? "" : expDate)
                .putInt("max_conn", maxConn)
                .apply();
    }

    public static String expDate(Context c) {
        return get(c).getString("exp_date", "");
    }

    public static int maxConn(Context c) {
        return get(c).getInt("max_conn", 1);
    }
}
