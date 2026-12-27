package com.alsala.tv;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

/**
 * شاشة البداية: الشعار + السلوغن، ثم تشغيل قناة مكة (رقم ١) مباشرة.
 * تظهر فقط عند التشغيل البارد — الرجوع من الخلفية يرجع لنفس الشاشة.
 */
public class SplashActivity extends Activity {

    private static final long HOLD_MS = 1900L;

    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String crash = AlsalaApp.takeCrashReport(this);
        if (crash != null) {
            new android.app.AlertDialog.Builder(this)
                    .setTitle("تفاصيل آخر خطأ")
                    .setMessage(crash)
                    .setCancelable(false)
                    .setPositiveButton("حسنًا", (d, w) -> startFlow())
                    .show();
            return;
        }
        startFlow();
    }

    private void startFlow() {
        // أول مرة أو بيانات ناقصة: المسار التعليمي كما هو.
        if (!Prefs.hasAccount(this) || !Prefs.get(this).getBoolean("setup_done", false)) {
            go(IntroActivity.class);
            return;
        }

        setContentView(R.layout.activity_splash);

        View logo = findViewById(R.id.logo);
        logo.setAlpha(0f);
        logo.setTranslationY(24f);
        logo.animate().alpha(1f).translationY(0f).setDuration(650).start();

        // تهيئة الجلسة قبل فتح المشغّل.
        if (Session.channels.isEmpty()) Session.channels = ChannelStore.load(this);
        if (Session.xtream == null) {
            Session.xtream = new Xtream(Prefs.host(this), Prefs.user(this), Prefs.pass(this));
        }
        Session.maxConnections = Prefs.maxConn(this);

        handler.postDelayed(() -> {
            if (Session.channels.isEmpty()) {
                go(ChannelListActivity.class);
                return;
            }
            Intent i = new Intent(this, PlayerActivity.class);
            i.putExtra("index", 0);
            startActivity(i);
            finish();
        }, HOLD_MS);
    }

    private void go(Class<?> target) {
        startActivity(new Intent(this, target));
        finish();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
