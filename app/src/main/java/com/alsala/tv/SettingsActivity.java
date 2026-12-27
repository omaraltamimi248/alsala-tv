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

        findViewById(R.id.row_channels).setOnClickListener(v ->
                startActivity(new android.content.Intent(this, ManageActivity.class)));

        findViewById(R.id.row_update).setOnClickListener(v -> checkVersion(false));
        findViewById(R.id.row_rollback).setOnClickListener(v -> checkVersion(true));
    }

    // ---------- التحديث والرجوع ----------

    private void checkVersion(boolean rollback) {
        final TextView note = findViewById(R.id.update_note);
        note.setText("جارٍ التحقق…");

        new Thread(() -> {
            UpdateManager.Info info = null;
            String error = null;
            try {
                info = UpdateManager.fetch(rollback ? "rollback" : "latest");
            } catch (Exception e) {
                error = "تعذّر الاتصال بالخادم";
            }
            final UpdateManager.Info got = info;
            final String err = error;

            runOnUiThread(() -> {
                note.setText("يتحقق من وجود إصدار أحدث");
                if (err != null) {
                    message("تحديث التطبيق", err);
                    return;
                }
                if (got == null) {
                    message(rollback ? "العودة للنسخة السابقة" : "تحديث التطبيق",
                            rollback ? "ما فيه نسخة سابقة متاحة حاليًا."
                                     : "ما فيه إصدار متاح على الخادم.");
                    return;
                }
                if (rollback) askRollback(got);
                else askUpdate(got);
            });
        }).start();
    }

    private void askUpdate(UpdateManager.Info info) {
        int current = UpdateManager.currentVersionCode(this);
        if (info.code <= current) {
            message("تحديث التطبيق",
                    "أنت على أحدث إصدار (" + UpdateManager.currentVersionName(this) + ").");
            return;
        }
        new Dialog(this) {{
            setContentView(R.layout.dialog_reset);
            ((TextView) findViewById(R.id.title)).setText("تحديث إلى " + info.name);
            ((TextView) findViewById(R.id.body)).setText(
                    (info.notes.isEmpty() ? "إصدار جديد من التطبيق." : info.notes)
                            + "\n\nالقنوات وترتيبها تبقى كما هي.");
            Button cancel = findViewById(R.id.cancel);
            Button confirm = findViewById(R.id.confirm);
            cancel.setText("إلغاء");
            confirm.setText("تحديث");
            cancel.setOnClickListener(v -> dismiss());
            confirm.setOnClickListener(v -> {
                dismiss();
                downloadAndInstall(info);
            });
        }}.show();
    }

    private void askRollback(UpdateManager.Info info) {
        int current = UpdateManager.currentVersionCode(this);
        if (info.code <= current) {
            message("العودة للنسخة السابقة",
                    "النسخة المتاحة تحمل رقم بناء أقل، وأندرويد يمنع التراجع التلقائي.\n"
                            + "تحتاج نسخة رجوع برقم بناء أعلى — تجهّز عند الحاجة.");
            return;
        }
        new Dialog(this) {{
            setContentView(R.layout.dialog_reset);
            ((TextView) findViewById(R.id.title)).setText("العودة إلى " + info.name);
            ((TextView) findViewById(R.id.body)).setText(
                    "سيتم تثبيت نسخة أقدم من التطبيق.\n\nالقنوات وترتيبها وبيانات الاشتراك تبقى كما هي.");
            Button cancel = findViewById(R.id.cancel);
            Button confirm = findViewById(R.id.confirm);
            cancel.setText("إلغاء");
            confirm.setText("رجوع");
            cancel.setOnClickListener(v -> dismiss());
            confirm.setOnClickListener(v -> {
                dismiss();
                downloadAndInstall(info);
            });
        }}.show();
    }

    private java.io.File pendingInstall;

    private void downloadAndInstall(UpdateManager.Info info) {
        final Dialog progress = new Dialog(this);
        progress.setContentView(R.layout.dialog_progress);
        progress.setCancelable(false);
        progress.show();

        new Thread(() -> {
            String error = null;
            java.io.File apk = null;
            try {
                apk = UpdateManager.download(this, info);
            } catch (Exception e) {
                error = "تعذّر تنزيل التحديث";
            }
            final java.io.File file = apk;
            final String err = error;
            runOnUiThread(() -> {
                if (progress.isShowing()) progress.dismiss();
                if (err != null || file == null) {
                    message("تحديث التطبيق", err == null ? "تعذّر التنزيل" : err);
                    return;
                }
                if (UpdateManager.needsInstallPermission(this)) {
                    // نُكمل التثبيت تلقائيًا أول ما يرجع من صفحة السماح.
                    pendingInstall = file;
                    message("السماح بالتثبيت",
                            "نزّلنا التحديث. اسمح للتطبيق بتثبيت التحديثات — وبعدها يكمل التثبيت تلقائيًا.");
                    UpdateManager.openInstallPermission(this);
                    return;
                }
                if (!UpdateManager.install(this, file)) {
                    message("تحديث التطبيق", "تعذّر فتح مُثبّت النظام.");
                }
            });
        }).start();
    }

    private void message(String title, String body) {
        new android.app.AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(body)
                .setPositiveButton("حسنًا", null)
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateInfo();

        // رجع من صفحة السماح: نفتح المُثبّت تلقائيًا ونخلي النظام هو اللي يقرر.
        if (pendingInstall != null) {
            java.io.File f = pendingInstall;
            pendingInstall = null;
            if (!UpdateManager.install(this, f)) {
                message("تحديث التطبيق", "تعذّر فتح مُثبّت النظام. جرّب تحديث التطبيق مرة ثانية.");
            }
        }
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
        sb.append("   ·   الإصدار ").append(UpdateManager.currentVersionName(this));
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
