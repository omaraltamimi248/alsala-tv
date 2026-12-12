package com.alsala.tv;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * الشاشة ٣: المشغّل.
 * فوق/تحت = قناة، OK = قائمة جانبية سريعة، BACK = خروج (أو إغلاق القائمة).
 */
public class PlayerActivity extends Activity {

    private static final long OVERLAY_MS = 5000L;
    private static final int NET_RETRIES = 12;
    private static final int PANEL_ROWS = 7;

    private ExoPlayer player;
    private PlayerView playerView;

    private LinearLayout overlay;
    private LinearLayout panel;
    private LinearLayout panelRows;
    private LinearLayout errorBox;
    private TextView ovNum;
    private TextView ovName;
    private TextView note;
    private TextView errTitle;
    private TextView errSub;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Deque<String> queue = new ArrayDeque<>();
    private int index;
    private int netRetries;
    private int busyRetries;
    private String currentUrl;

    private boolean panelOpen;
    private int panelIndex;

    private final Runnable retryCurrent = () -> {
        if (player != null && currentUrl != null) {
            player.setMediaItem(item(currentUrl));
            player.prepare();
            player.play();
        }
    };

    private final Runnable hideOverlay = () -> {
        if (overlay != null) overlay.setVisibility(View.GONE);
    };

    private final Runnable hideNote = () -> {
        if (note != null) note.setVisibility(View.GONE);
    };

    private final Runnable retryNetwork = () -> {
        if (player != null && currentUrl != null) {
            player.setMediaItem(item(currentUrl));
            player.prepare();
            player.play();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        setContentView(R.layout.activity_player);

        playerView = findViewById(R.id.player);
        overlay = findViewById(R.id.overlay);
        panel = findViewById(R.id.panel);
        panelRows = findViewById(R.id.panel_rows);
        errorBox = findViewById(R.id.error_box);
        ovNum = findViewById(R.id.ov_num);
        ovName = findViewById(R.id.ov_name);
        note = findViewById(R.id.note);
        errTitle = findViewById(R.id.err_title);
        errSub = findViewById(R.id.err_sub);

        // مخزن أكبر = صورة أثبت عند ضعف الشبكة (بدل التقطيع).
        DefaultLoadControl load = new DefaultLoadControl.Builder()
                .setBufferDurationsMs(8000, 45000, 3000, 4000)
                .build();
        player = new ExoPlayer.Builder(this).setLoadControl(load).build();
        playerView.setPlayer(player);
        player.addListener(new Player.Listener() {
            @Override
            public void onPlayerError(PlaybackException error) {
                handleError(error);
            }

            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_READY) {
                    netRetries = 0;
                    busyRetries = 0;
                    hideError();
                    handler.removeCallbacks(hideOverlay);
                    handler.postDelayed(hideOverlay, OVERLAY_MS);
                } else if (state == Player.STATE_ENDED) {
                    nextSource();
                }
            }
        });

        index = Math.max(0, getIntent().getIntExtra("index", 0));

        if (!Prefs.get(this).getBoolean("buffer_note_shown", false)) {
            note.setVisibility(View.VISIBLE);
            handler.postDelayed(hideNote, 7000);
            Prefs.get(this).edit().putBoolean("buffer_note_shown", true).apply();
        }

        play(index);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (panelOpen) {
            switch (keyCode) {
                case KeyEvent.KEYCODE_DPAD_UP:
                    panelMove(-1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    panelMove(1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                    int chosen = panelIndex;
                    closePanel();
                    if (chosen >= Session.channels.size()) {
                        startActivity(new Intent(this, ChannelListActivity.class));
                    } else {
                        play(chosen);
                    }
                    return true;
                case KeyEvent.KEYCODE_BACK:
                    closePanel();
                    return true;
                default:
                    return super.onKeyDown(keyCode, event);
            }
        }

        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:
                zap(-1);
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                zap(1);
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                openPanel();
                return true;
            case KeyEvent.KEYCODE_BACK:
                // لو المشغّل هو بداية المهمة (تشغيل بارد) نرجع لقائمة القنوات
                // بدل ما يطلع من التطبيق مباشرة.
                if (isTaskRoot()) {
                    startActivity(new Intent(this, ChannelListActivity.class));
                }
                finish();
                return true;
            default:
                return super.onKeyDown(keyCode, event);
        }
    }

    private MediaItem item(String url) {
        MediaItem.Builder b = new MediaItem.Builder().setUri(url);
        if (url.endsWith(".m3u8")) b.setMimeType(MimeTypes.APPLICATION_M3U8);
        return b.build();
    }

    private void play(int i) {
        if (Session.channels.isEmpty()) {
            showDown(getString(R.string.channel_down), getString(R.string.try_next));
            return;
        }
        index = Math.max(0, Math.min(i, Session.channels.size() - 1));
        Channel ch = Session.channels.get(index);
        netRetries = 0;
        busyRetries = 0;
        queue.clear();
        handler.removeCallbacks(retryNetwork);
        hideError();
        showOverlay();

        if (!ch.available() || Session.xtream == null) {
            showDown(getString(R.string.channel_down), getString(R.string.not_available));
            return;
        }

        List<Long> used = new ArrayList<>();
        used.add(ch.streamId);
        for (long id : Channels.alternatives(Session.streams, ch, used)) {
            used.add(id);
        }

        queue.add(Session.xtream.streamUrl(ch.streamId, "m3u8"));
        queue.add(Session.xtream.streamUrl(ch.streamId, "ts"));
        for (long id : used.subList(1, used.size())) {
            queue.add(Session.xtream.streamUrl(id, "m3u8"));
            queue.add(Session.xtream.streamUrl(id, "ts"));
        }
        nextSource();
    }

    private void nextSource() {
        String url = queue.poll();
        if (url == null) {
            showDown(getString(R.string.channel_down), getString(R.string.try_next));
            return;
        }
        currentUrl = url;
        player.setMediaItem(item(url));
        player.prepare();
        player.play();
    }

    private void handleError(PlaybackException error) {
        // 503/429 = المزوّد مشغول (اشتراك باتصال واحد) — ننتظر ونعيد نفس المصدر.
        if (isBusy(error) && busyRetries < 2) {
            busyRetries++;
            hideError();
            showOverlay();
            handler.removeCallbacks(retryCurrent);
            handler.postDelayed(retryCurrent, 2500);
            return;
        }
        if (isNetwork(error) && netRetries < NET_RETRIES) {
            netRetries++;
            errTitle.setText(R.string.check_internet);
            errSub.setText(R.string.retrying);
            errorBox.setVisibility(View.VISIBLE);
            handler.removeCallbacks(retryNetwork);
            handler.postDelayed(retryNetwork, 5000);
            return;
        }
        nextSource();
    }

    private boolean isNetwork(PlaybackException error) {
        int code = error.errorCode;
        return code == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                || code == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
                || code == PlaybackException.ERROR_CODE_IO_UNSPECIFIED;
    }

    private boolean isBusy(PlaybackException error) {
        Throwable cause = error.getCause();
        while (cause != null) {
            if (cause instanceof HttpDataSource.InvalidResponseCodeException) {
                int code = ((HttpDataSource.InvalidResponseCodeException) cause).responseCode;
                return code == 503 || code == 429 || code == 509;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private void zap(int direction) {
        if (Session.channels.isEmpty()) return;
        int i = index + direction;
        while (i >= 0 && i < Session.channels.size() && !Session.channels.get(i).available()) {
            i += direction;
        }
        if (i < 0 || i >= Session.channels.size()) {
            showOverlay();
            return;
        }
        play(i);
    }

    // ---------- الشريط السفلي ----------

    private void showOverlay() {
        Channel ch = Session.channels.isEmpty() ? null : Session.channels.get(index);
        if (ch == null) return;
        ovNum.setText(String.valueOf(ch.number));
        ovName.setText(ch.name);
        overlay.setVisibility(View.VISIBLE);
        handler.removeCallbacks(hideOverlay);
        handler.postDelayed(hideOverlay, OVERLAY_MS);
    }

    // ---------- القائمة الجانبية ----------

    private void openPanel() {
        if (Session.channels.isEmpty()) return;
        panelOpen = true;
        panelIndex = index;
        panel.setVisibility(View.VISIBLE);
        overlay.setVisibility(View.GONE);
        renderPanel();
        handler.removeCallbacks(hideOverlay);
    }

    private void closePanel() {
        panelOpen = false;
        panel.setVisibility(View.GONE);
    }

    private void panelMove(int step) {
        int total = Session.channels.size();
        int i = panelIndex + step;
        // لفّة: فوق من أول قناة يوصل لسطر «كل القنوات»، وتحته يرجع لأول قناة.
        if (i < 0) {
            panelIndex = total;
            renderPanel();
            return;
        }
        if (i > total) i = 0;
        while (i >= 0 && i < total && !Session.channels.get(i).available()) {
            i += step;
        }
        if (i < 0) i = total;
        if (i > total) i = 0;
        panelIndex = i;
        renderPanel();
    }

    private void renderPanel() {
        panelRows.removeAllViews();
        int total = Session.channels.size();
        int half = PANEL_ROWS / 2;
        int start = Math.max(0, Math.min(panelIndex, total - 1) - half);
        int end = Math.min(total, start + PANEL_ROWS);
        start = Math.max(0, end - PANEL_ROWS);

        for (int i = start; i < end; i++) {
            Channel ch = Session.channels.get(i);
            boolean sel = i == panelIndex;
            TextView row = new TextView(this);
            row.setText(ch.number + "   " + ch.name);
            row.setTextSize(sel ? 26 : 22);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            row.setTextColor(sel ? 0xFF101418 : (ch.available() ? 0xFFF2F4F7 : 0xFF5A6A7A));
            row.setBackgroundColor(sel ? 0xFFE0B457 : 0x00000000);
            row.setPadding(24, 14, 24, 14);
            panelRows.addView(row);
        }

        // سطر ثابت يفتح قائمة القنوات كاملة.
        TextView all = new TextView(this);
        boolean selAll = panelIndex >= total;
        all.setText("كل القنوات  ›");
        all.setTextSize(selAll ? 26 : 22);
        all.setGravity(Gravity.CENTER_VERTICAL);
        all.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        all.setTextColor(selAll ? 0xFF101418 : 0xFFC9A227);
        all.setBackgroundColor(selAll ? 0xFFE0B457 : 0x00000000);
        all.setPadding(24, 12, 24, 12);
        panelRows.addView(all);
    }

    // ---------- الحالات ----------

    private void hideError() {
        errorBox.setVisibility(View.GONE);
    }

    private void showDown(String title, String sub) {
        overlay.setVisibility(View.GONE);
        errTitle.setText(title);
        errSub.setText(sub);
        errorBox.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (player != null) player.pause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (player != null) {
            player.release();
            player = null;
        }
        super.onDestroy();
    }
}
