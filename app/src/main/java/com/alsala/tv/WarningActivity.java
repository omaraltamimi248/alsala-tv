package com.alsala.tv;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;

/** الشاشة ٤: تحذير قبل الفحص — الوقت المتوقع والتنبيه بعدم الإغلاق. */
public class WarningActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_warning);

        Button start = findViewById(R.id.start);
        Button later = findViewById(R.id.later);

        start.setOnClickListener(v -> {
            // بلا "fresh": يكمل من آخر موضع محفوظ إن كان الفحص ناقصًا.
            startActivity(new Intent(this, VerifyActivity.class));
            finish();
        });

        later.setOnClickListener(v -> {
            Prefs.get(this).edit().putBoolean("setup_done", true).apply();
            startActivity(new Intent(this, ChannelListActivity.class));
            finish();
        });

        start.requestFocus();
        start.post(() -> start.requestFocus());
    }
}
