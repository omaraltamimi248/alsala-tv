package com.alsala.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/** الشاشة ٢: قائمة القنوات + الإدارة (ضغط مطوّل على القناة). */
public class ChannelListActivity extends Activity {

    private RecyclerView list;
    private TextView status;
    private Button playAll;
    private ChannelAdapter adapter;

    private final List<Channel> visible = new ArrayList<>();

    private boolean moveMode;
    private int movePos = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_channel_list);

        list = findViewById(R.id.list);
        status = findViewById(R.id.status);
        playAll = findViewById(R.id.play_all);
        list.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ChannelAdapter();
        list.setAdapter(adapter);

        playAll.setOnClickListener(v -> openPlayer(0));

        findViewById(R.id.options).setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));

        // الإعدادات مخفية: ضغط مطوّل على اسم «مجلس».
        View brand = findViewById(R.id.brand);
        brand.setOnLongClickListener(v -> {
            startActivity(new Intent(this, SettingsActivity.class));
            return true;
        });
        brand.setOnClickListener(v ->
                Toast.makeText(this, "اضغط مطوّلًا على الاسم لفتح الإعدادات", Toast.LENGTH_SHORT).show());

        if (Session.xtream == null && Prefs.hasAccount(this)) {
            Session.xtream = new Xtream(Prefs.host(this), Prefs.user(this), Prefs.pass(this));
        }
        if (Session.channels.isEmpty()) {
            Session.channels = ChannelStore.load(this);
        }
        rebuildVisible();
        loadStreams();
    }

    @Override
    protected void onResume() {
        super.onResume();
        rebuildVisible();
        adapter.notifyDataSetChanged();
    }

    private void rebuildVisible() {
        visible.clear();
        for (Channel c : Session.channels) {
            if (c.selected) visible.add(c);
        }
    }

    private void loadStreams() {
        if (Session.xtream == null) {
            status.setText(R.string.err_channels);
            return;
        }
        if (Session.streams.isEmpty()) {
            Session.streams = ChannelStore.loadStreams(this);
        }
        // إن كانت القنوات محفوظة بمعرّفاتها من الفحص، نعرضها فورًا بلا شبكة.
        boolean allKnown = !visible.isEmpty();
        for (Channel c : visible) {
            if (c.streamId < 0) {
                allKnown = false;
                break;
            }
        }
        if (allKnown) {
            int live = 0;
            for (Channel c : visible) if (c.available()) live++;
            status.setText("المتوفر: " + live + " من " + visible.size());
            playAll.requestFocus();
            if (Session.streams.isEmpty()) refreshStreamsQuietly();
            return;
        }
        status.setText(R.string.loading_channels);
        new Thread(() -> {
            String error = null;
            try {
                java.util.Set<Long> ids = new java.util.HashSet<>();
                java.util.Set<String> norms = new java.util.HashSet<>();
                Channels.want(Session.channels, ids, norms);
                Session.streams = Session.xtream.liveStreams(ids, norms);
                Channels.match(Session.channels, Session.streams);
            } catch (Exception e) {
                error = getString(R.string.err_channels);
            }
            final String err = error;
            runOnUiThread(() -> {
                rebuildVisible();
                adapter.notifyDataSetChanged();
                if (err != null) {
                    status.setText(err);
                } else {
                    int available = 0;
                    for (Channel c : visible) if (c.available()) available++;
                    status.setText("المتوفر: " + available + " من " + visible.size());
                    ChannelStore.save(ChannelListActivity.this, Session.channels);
                    ChannelStore.saveStreams(ChannelListActivity.this, Session.streams);
                }
                playAll.requestFocus();
            });
        }).start();
    }

    /** جلب مصادر المزوّد في الخلفية لتغذية قائمة البدائل (بدون لمس القنوات المحفوظة). */
    private void refreshStreamsQuietly() {
        if (Session.xtream == null) return;
        new Thread(() -> {
            try {
                java.util.Set<Long> ids = new java.util.HashSet<>();
                java.util.Set<String> norms = new java.util.HashSet<>();
                Channels.want(Session.channels, ids, norms);
                java.util.List<ProviderStream> got = Session.xtream.liveStreams(ids, norms);
                if (!got.isEmpty()) {
                    Session.streams = got;
                    ChannelStore.saveStreams(this, got);
                }
            } catch (Exception ignored) {
            }
        }).start();
    }

    private void openPlayer(int pos) {
        if (pos < 0 || pos >= visible.size()) return;
        Channel ch = visible.get(pos);
        int realIndex = Session.channels.indexOf(ch);
        Intent i = new Intent(this, PlayerActivity.class);
        i.putExtra("index", Math.max(0, realIndex));
        startActivity(i);
    }

    // ---------- وضع التحريك ----------

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (moveMode) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                swap(movePos, movePos - 1);
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                swap(movePos, movePos + 1);
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
                finishMove();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                moveMode = false;
                status.setText("");
                adapter.notifyDataSetChanged();
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    private void startMove(int pos) {
        if (pos < 0 || pos >= visible.size()) return;
        moveMode = true;
        movePos = pos;
        status.setText("تحريك: " + visible.get(pos).name + "  —  فوق/تحت، OK للحفظ");
        list.requestFocus();
    }

    private void swap(int from, int to) {
        int size = visible.size();
        if (from < 0 || to < 0 || from >= size || to >= size) return;
        Channel a = visible.get(from);
        Channel b = visible.get(to);
        int ia = Session.channels.indexOf(a);
        int ib = Session.channels.indexOf(b);
        Session.channels.set(ia, b);
        Session.channels.set(ib, a);
        renumber();
        rebuildVisible();
        adapter.notifyDataSetChanged();
        movePos = to;
        list.scrollToPosition(to);
    }

    private void finishMove() {
        moveMode = false;
        ChannelStore.save(this, Session.channels);
        status.setText("");
        adapter.notifyDataSetChanged();
        Toast.makeText(this, "تم حفظ الترتيب", Toast.LENGTH_SHORT).show();
    }

    private void renumber() {
        int n = 1;
        for (Channel c : Session.channels) if (c.selected) c.number = n++;
    }

    // ---------- قائمة الخيارات ----------

    private void showOptions(int pos) {
        if (pos < 0 || pos >= visible.size()) return;
        Channel ch = visible.get(pos);
        String[] items = {
                getString(R.string.manage_edit),
                getString(R.string.manage_source),
                getString(R.string.manage_move),
                getString(R.string.manage_delete)
        };
        new AlertDialog.Builder(this)
                .setTitle(ch.name)
                .setItems(items, (d, which) -> {
                    if (which == 0) editName(ch);
                    else if (which == 1) pickSource(ch);
                    else if (which == 2) startMove(pos);
                    else delete(ch);
                })
                .show();
    }

    private void editName(Channel ch) {
        final EditText input = new EditText(this);
        input.setText(ch.name);
        input.setTextSize(22);
        new AlertDialog.Builder(this)
                .setTitle(R.string.manage_edit)
                .setView(input)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String v = input.getText().toString().trim();
                    if (!v.isEmpty()) {
                        ch.name = v;
                        ChannelStore.save(this, Session.channels);
                        adapter.notifyDataSetChanged();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void pickSource(Channel ch) {
        List<ProviderStream> alts = Alternatives.forChannel(Session.streams, ch);
        if (alts.isEmpty()) {
            Toast.makeText(this, R.string.verify_no_alt, Toast.LENGTH_SHORT).show();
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
                    ChannelStore.save(this, Session.channels);
                    adapter.notifyDataSetChanged();
                })
                .show();
    }

    private void delete(Channel ch) {
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.delete_confirm1, ch.name))
                .setPositiveButton(R.string.delete_yes, (d, w) ->
                        new AlertDialog.Builder(this)
                                .setMessage(R.string.delete_confirm2)
                                .setPositiveButton(R.string.delete_yes, (d2, w2) -> {
                                    Session.channels.remove(ch);
                                    renumber();
                                    ChannelStore.save(this, Session.channels);
                                    rebuildVisible();
                                    adapter.notifyDataSetChanged();
                                })
                                .setNegativeButton(R.string.cancel, null)
                                .show())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    // ---------- العرض ----------

    private final class ChannelAdapter extends RecyclerView.Adapter<ChannelAdapter.VH> {

        final class VH extends RecyclerView.ViewHolder {
            final TextView num;
            final TextView name;
            final TextView badge;

            VH(View v) {
                super(v);
                num = v.findViewById(R.id.num);
                name = v.findViewById(R.id.name);
                badge = v.findViewById(R.id.badge);
            }
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_channel, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            if (position >= visible.size()) return;
            Channel ch = visible.get(position);

            h.num.setText(String.valueOf(ch.number));
            h.name.setText(ch.name);
            boolean moving = moveMode && position == movePos;
            h.itemView.setAlpha(ch.available() ? 1f : 0.45f);
            h.badge.setText(moving ? "↑↓" : (ch.available() ? getString(R.string.live_badge) : getString(R.string.not_available)));

            h.itemView.setOnClickListener(v -> openPlayer(h.getAdapterPosition()));
            h.itemView.setOnLongClickListener(v -> {
                showOptions(h.getAdapterPosition());
                return true;
            });
            h.itemView.setOnFocusChangeListener((v, focused) -> paint(h, ch, focused));
            paint(h, ch, h.itemView.isFocused());
        }

        private void paint(VH h, Channel ch, boolean focused) {
            boolean live = ch.available();
            h.num.setBackgroundResource(focused ? R.drawable.num_bg_on : R.drawable.num_bg);
            h.num.setTextColor(focused ? 0xFF111316 : 0xFFF2EFE8);
            h.name.setTextColor(0xFFF2EFE8);
            h.badge.setTextColor(live ? 0xFF4CAF7D : 0xFFC9A227);
        }

        @Override
        public int getItemCount() {
            return visible.size();
        }
    }
}
