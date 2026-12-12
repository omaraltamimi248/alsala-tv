package com.alsala.tv;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** الإعدادات: بيانات الاشتراك، إعادة الفحص، إعادة الإضافة، ومعلومات الاشتراك. */
public class SettingsActivity extends Activity {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Dialog dialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        TextView account = findViewById(R.id.account);
        account.setText(Prefs.user(this) + " — " + Prefs.host(this));

        findViewById(R.id.row_account).setOnClickListener(v -> {
            Intent i = new Intent(this, ConnectActivity.class);
            i.putExtra("edit", true);
            startActivity(i);
        });

        findViewById(R.id.row_verify).setOnClickListener(v -> {
            Intent i = new Intent(this, VerifyActivity.class);
            i.putExtra("fresh", true);
            startActivity(i);
            finish();
        });

        findViewById(R.id.row_reset).setOnClickListener(v -> showResetDialog());
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateInfo();
    }

    private void updateInfo() {
        TextView info = findViewById(R.id.info);
        StringBuilder sb = new StringBuilder();

        String exp = Prefs.expDate(this);
        if (!exp.isEmpty()) {
            try {
                long ms = Long.parseLong(exp) * 1000L;
                String d = new SimpleDateFormat("yyyy/MM/dd", Locale.US).format(new Date(ms));
                sb.append("ينتهي الاشتراك: ").append(d);
            } catch (Exception ignored) {
                sb.append("ينتهي الاشتراك: ").append(exp);
            }
        } else {
            sb.append("تاريخ الانتهاء غير معروف");
        }

        sb.append("   ·   الاتصالات: ").append(Prefs.maxConn(this));
        info.setText(sb.toString());
    }

    private void showResetDialog() {
        final Dialog d = new Dialog(this);
        d.setContentView(R.layout.dialog_reset);
        d.setCancelable(true);
        dialog = d;

        final Button confirm = d.findViewById(R.id.confirm);
        confirm.setEnabled(false);
        confirm.setAlpha(0.5f);
        d.findViewById(R.id.cancel).setOnClickListener(v -> d.dismiss());

        confirm.setOnClickListener(v -> {
            Prefs.get(this).edit()
                    .putBoolean("setup_done", false)
                    .putInt("verify_pos", 0)
                    .apply();
            ChannelStore.clear(this);
            Session.channels.clear();
            Session.streams.clear();
            d.dismiss();
            Intent i = new Intent(this, SelectActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            finish();
        });

        d.show();
        d.findViewById(R.id.cancel).requestFocus();

        // عدّ تنازلي ٣ ثوانٍ قبل تفعيل التأكيد.
        for (int s = 3; s >= 1; s--) {
            final int left = s;
            handler.postDelayed(() -> {
                if (!d.isShowing()) return;
                confirm.setText("تأكيد (" + left + ")");
                if (left == 1) {
                    handler.postDelayed(() -> {
                        if (!d.isShowing()) return;
                        confirm.setText("تأكيد");
                        confirm.setEnabled(true);
                        confirm.setAlpha(1f);
                        confirm.requestFocus();
                    }, 1000);
                }
            }, (3 - s) * 1000L);
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (dialog != null && dialog.isShowing()) dialog.dismiss();
        super.onDestroy();
    }
}
