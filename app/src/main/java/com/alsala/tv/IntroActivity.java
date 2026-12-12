package com.alsala.tv;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;

/** مدخل التطبيق: تعريف أول مرة، ثم ربط، ثم اختيار القنوات، ثم القائمة. */
public class IntroActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        boolean introDone = Prefs.get(this).getBoolean("intro_done", false);
        boolean hasAccount = Prefs.hasAccount(this);
        boolean setupDone = Prefs.get(this).getBoolean("setup_done", false);

        if (introDone) {
            if (!hasAccount) {
                go(ConnectActivity.class);
                return;
            }
            if (!setupDone) {
                go(SelectActivity.class);
                return;
            }
            go(ChannelListActivity.class);
            return;
        }

        setContentView(R.layout.activity_intro);
        Button next = findViewById(R.id.next);
        next.setOnClickListener(v -> {
            Prefs.get(this).edit().putBoolean("intro_done", true).apply();
            if (Prefs.hasAccount(this)) go(SelectActivity.class);
            else go(ConnectActivity.class);
        });
        next.requestFocus();
        next.post(() -> next.requestFocus());
    }

    private void go(Class<?> target) {
        startActivity(new Intent(this, target));
        finish();
    }
}
