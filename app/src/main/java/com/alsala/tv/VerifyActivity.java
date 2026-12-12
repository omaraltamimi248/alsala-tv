package com.alsala.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.TextView;

import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

import java.util.ArrayList;
import java.util.List;

/**
 * فحص القنوات المختارة: صح / بديل / خطأ. يحفظ التقدم، ويوقف البث قبل الانتقال
 * لأن الاشتراك غالبًا باتصال واحد.
 */
public class VerifyActivity extends Activity {

    private ExoPlayer player;
    private TextView counter;
    private TextView now;
    private TextView state;

    private final List<Channel> list = new ArrayList<>();
    private int pos;
    private boolean triedTs;
    private boolean finishing;

    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_verify);

        PlayerView playerView = findViewById(R.id.player);
        counter = findViewById(R.id.counter);
        now = findViewById(R.id.now);
        state = findViewById(R.id.state);

        if (Session.channels.isEmpty()) Session.channels = ChannelStore.load(this);
        if (Session.streams.isEmpty()) Session.streams = ChannelStore.loadStreams(this);
        if (Session.xtream == null && Prefs.hasAccount(this)) {
            Session.xtream = new Xtream(Prefs.host(this), Prefs.user(this), Prefs.pass(this));
        }
        for (Channel c : Session.channels) {
            if (c.selected && !c.hidden) list.add(c);
        }

        boolean fresh = getIntent().getBooleanExtra("fresh", false);
        pos = fresh ? 0 : Prefs.get(this).getInt("verify_pos", 0);
        if (fresh) Prefs.get(this).edit().putInt("verify_pos", 0).apply();
        if (pos >= list.size()) pos = 0;

        player = new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);
        player.setPlayWhenReady(true);
        player.addListener(new Player.Listener() {
            @Override
            public void onPlayerError(PlaybackException error) {
                onError();
            }

            @Override
            public void onPlaybackStateChanged(int s) {
                if (s == Player.STATE_READY) {
                    state.setText(getString(R.string.live_badge) + " — تأكد أن المحتوى صحيح");
                }
            }
        });

        findViewById(R.id.ok).setOnClickListener(v -> markOk());
        findViewById(R.id.bad).setOnClickListener(v -> markBad());
        findViewById(R.id.skip).setOnClickListener(v -> finishUp());
        findViewById(R.id.alt).setOnClickListener(v -> showAlternatives());
        findViewById(R.id.ok).requestFocus();

        if (list.isEmpty()) {
            finishUp();
            return;
        }
        playCurrent();
    }

    private void playCurrent() {
        if (pos >= list.size()) {
            finishUp();
            return;
        }
        Channel ch = list.get(pos);
        counter.setText((pos + 1) + " " + getString(R.string.verify_of) + " " + list.size());
        now.setText(ch.name);
        state.setText(R.string.loading_stream);
        Prefs.get(this).edit().putInt("verify_pos", pos).apply();

        if (!ch.available() || Session.xtream == null) {
            state.setText(getString(R.string.not_available) + " — اضغط «بديل» أو «خطأ»");
            return;
        }
        triedTs = false;
        playUrl(Session.xtream.streamUrl(ch.streamId, "m3u8"));
    }

    private void playUrl(String url) {
        MediaItem.Builder b = new MediaItem.Builder().setUri(url);
        if (url.endsWith(".m3u8")) b.setMimeType(MimeTypes.APPLICATION_M3U8);
        player.setMediaItem(b.build());
        player.prepare();
        player.play();
    }

    /** إيقاف كامل قبل التالي: الاشتراك باتصال واحد في أكثر الأحيان. */
    private void releaseForNext() {
        if (player == null) return;
        player.stop();
        player.clearMediaItems();
        if (Session.maxConnections <= 1) {
            try {
                Thread.sleep(350);
            } catch (InterruptedException ignored) {
            }
        }
    }

    private void onError() {
        if (finishing) return;
        Channel ch = list.get(pos);
        if (!triedTs && ch.available()) {
            triedTs = true;
            playUrl(Session.xtream.streamUrl(ch.streamId, "ts"));
            return;
        }
        state.setText(R.string.channel_down + " — اضغط «بديل» أو «خطأ»");
    }

    private void markOk() {
        if (pos >= list.size()) return;
        list.get(pos).verified = 1;
        list.get(pos).selected = true;
        saveProgress();
        advance();
    }

    private void markBad() {
        if (pos >= list.size()) return;
        Channel ch = list.get(pos);
        List<ProviderStream> alts = Alternatives.forChannel(Session.streams, ch);
        if (alts.isEmpty()) {
            exclude(ch);
            return;
        }
        String[] names = new String[alts.size() + 1];
        for (int i = 0; i < alts.size(); i++) names[i] = Alternatives.label(alts.get(i));
        names[alts.size()] = "إخفاء القناة من القائمة";
        new AlertDialog.Builder(this)
                .setTitle("المحتوى غلط — اختر المصدر الصحيح")
                .setItems(names, (d, which) -> {
                    if (which == alts.size()) {
                        exclude(ch);
                    } else {
                        ch.pinnedId = alts.get(which).id;
                        ch.streamId = alts.get(which).id;
                        ch.logo = alts.get(which).icon;
                        ch.verified = 1;
                        ChannelStore.save(this, Session.channels);
                        releaseForNext();
                        playCurrent();
                    }
                })
                .show();
    }

    private void exclude(Channel ch) {
        ch.verified = -1;
        ch.selected = false;
        saveProgress();
        advance();
    }

    private void showAlternatives() {
        if (pos >= list.size()) return;
        Channel ch = list.get(pos);
        List<ProviderStream> alts = Alternatives.forChannel(Session.streams, ch);
        if (alts.isEmpty()) {
            state.setText(R.string.verify_no_alt);
            return;
        }
        String[] names = new String[alts.size()];
        for (int i = 0; i < alts.size(); i++) names[i] = Alternatives.label(alts.get(i));
        new AlertDialog.Builder(this)
                .setTitle(R.string.verify_pick_source)
                .setItems(names, (d, which) -> {
                    ch.pinnedId = alts.get(which).id;
                    ch.streamId = alts.get(which).id;
                    ch.logo = alts.get(which).icon;
                    ch.verified = 1;
                    ChannelStore.save(this, Session.channels);
                    releaseForNext();
                    playCurrent();
                })
                .show();
    }

    private void saveProgress() {
        ChannelStore.save(this, Session.channels);
        Prefs.get(this).edit().putInt("verify_pos", pos + 1).apply();
    }

    private void advance() {
        releaseForNext();
        pos++;
        playCurrent();
    }

    private void finishUp() {
        if (finishing) return;
        finishing = true;
        handler.removeCallbacksAndMessages(null);
        if (player != null) {
            player.stop();
            player.clearMediaItems();
        }
        int n = 1;
        for (Channel c : Session.channels) {
            if (c.selected) c.number = n++;
        }
        ChannelStore.save(this, Session.channels);
        Prefs.get(this).edit()
                .putBoolean("setup_done", true)
                .putInt("verify_pos", 0)
                .apply();
        startActivity(new Intent(this, ChannelListActivity.class));
        finish();
    }

    @Override
    public void onBackPressed() {
        // الخروج لا يضيّع التقدم: الموضع محفوظ ويتابع من مكانه لاحقًا.
        ChannelStore.save(this, Session.channels);
        super.onBackPressed();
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
