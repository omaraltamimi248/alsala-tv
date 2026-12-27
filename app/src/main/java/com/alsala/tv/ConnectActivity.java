package com.alsala.tv;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import org.json.JSONObject;

/** الشاشة ١: الربط بالاشتراك. */
public class ConnectActivity extends Activity {

    private EditText host;
    private EditText user;
    private EditText pass;
    private Button connect;
    private TextView status;
    private QrLoginServer qrServer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_connect);

        host = findViewById(R.id.host);
        user = findViewById(R.id.user);
        pass = findViewById(R.id.pass);
        connect = findViewById(R.id.connect);
        status = findViewById(R.id.status);

        host.setText(Prefs.host(this));
        user.setText(Prefs.user(this));
        pass.setText(Prefs.pass(this));

        connect.setOnClickListener(v -> doConnect());

        // إظهار/إخفاء كلمة المرور
        ImageButton eye = findViewById(R.id.pass_toggle);
        eye.setOnClickListener(v -> {
            boolean showing = pass.getTransformationMethod() == null;
            pass.setTransformationMethod(showing
                    ? android.text.method.PasswordTransformationMethod.getInstance()
                    : null);
            eye.setImageResource(showing ? R.drawable.ic_eye : R.drawable.ic_eye_off);
            pass.setSelection(pass.getText().length());
        });

        // على الريموت: زر OK في الكيبورد ينقل للحقل التالي بدل ما يعلق بالسطر.
        host.setOnEditorActionListener((v, actionId, event) -> {
            user.requestFocus();
            return true;
        });
        user.setOnEditorActionListener((v, actionId, event) -> {
            pass.requestFocus();
            return true;
        });
        pass.setOnEditorActionListener((v, actionId, event) -> {
            doConnect();
            return true;
        });

        // البيانات محفوظة: تُعرض معبّأة، والتوجيه يتولاه IntroActivity.
        if (Prefs.hasAccount(this)) {
            Session.xtream = new Xtream(Prefs.host(this), Prefs.user(this), Prefs.pass(this));
        }

        if (host.getText().length() == 0) host.requestFocus();
        else connect.requestFocus();

        startQrEntry();
    }

    /** باركود يدخل منه المستخدم بياناته من الجوال بدل الريموت. */
    private void startQrEntry() {
        ImageView image = findViewById(R.id.qr);
        View card = findViewById(R.id.qr_card);
        qrServer = new QrLoginServer(this, (h, u, p) -> runOnUiThread(() -> {
            try {
                host.setText(h);
                user.setText(u);
                pass.setText(p);
                status.setTextColor(0xFF8FA0B3);
                status.setText("وصلت البيانات من الجوال — جارٍ الربط…");
                doConnect();
            } catch (Throwable ignored) {
            }
        }));

        new Thread(() -> {
            String url = qrServer.start();
            android.graphics.Bitmap bmp = url == null ? null : QrLoginServer.qr(url, 480);
            runOnUiThread(() -> {
                if (bmp == null) {
                    card.setVisibility(View.GONE);
                    return;
                }
                image.setImageBitmap(bmp);
                card.setVisibility(View.VISIBLE);
            });
        }).start();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (qrServer != null) qrServer.stop();
    }

    private void doConnect() {
        final String h = Xtream.cleanHost(host.getText().toString());
        final String u = user.getText().toString().trim();
        final String p = pass.getText().toString();

        if (h.isEmpty() || u.isEmpty() || p.isEmpty()) {
            status.setText(R.string.err_empty);
            return;
        }

        connect.setEnabled(false);
        status.setTextColor(0xFF8FA0B3);
        status.setText(R.string.connecting);

        final Xtream x = new Xtream(h, u, p);
        new Thread(() -> {
            String error = null;
            boolean ok = false;
            JSONObject info = null;
            try {
                JSONObject root = x.login();
                info = root.optJSONObject("user_info");
                if (info == null) {
                    error = getString(R.string.err_connect);
                } else {
                    String st = info.optString("status", "");
                    int auth = info.optInt("auth", 0);
                    if ("Expired".equalsIgnoreCase(st)) {
                        error = getString(R.string.err_expired);
                    } else if (auth == 0 || (!st.isEmpty() && !"Active".equalsIgnoreCase(st)
                            && !"Trial".equalsIgnoreCase(st))) {
                        error = getString(R.string.err_credentials);
                    } else {
                        ok = true;
                        int mc = info.optInt("max_connections", 1);
                        Session.maxConnections = mc > 0 ? mc : 1;
                        String exp = info.optString("exp_date", "");
                        if ("null".equalsIgnoreCase(exp)) exp = "";
                        Prefs.save(this, h, u, p);
                        Prefs.saveMeta(this, exp, Session.maxConnections);
                        Session.xtream = x;
                    }
                }
            } catch (Exception e) {
                error = getString(R.string.err_connect);
            }

            final boolean success = ok;
            final String message = error;
            runOnUiThread(() -> {
                connect.setEnabled(true);
                if (success) {
                    if (getIntent().getBooleanExtra("edit", false)) {
                        // تعديل بيانات الاشتراك من الإعدادات: نرجع للخلف.
                        finish();
                    } else {
                        startActivity(new Intent(ConnectActivity.this, SelectActivity.class));
                        finish();
                    }
                } else {
                    status.setTextColor(0xFFE0574F);
                    status.setText(message);
                }
            });
        }).start();
    }
}
