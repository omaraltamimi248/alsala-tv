package com.alsala.tv;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * الشاشة ٣: اختيار القنوات — أقسام قابلة للطي وكلها محددة مسبقًا.
 * الصح على القسم يحدد/يلغي كل قنواته، والضغط على العنوان يطوي القسم أو يفتحه.
 */
public class SelectActivity extends Activity {

    private static final class Row {
        final String group;
        final List<Channel> groupChannels;
        final Channel channel;

        Row(String group, List<Channel> channels) {
            this.group = group;
            this.groupChannels = channels;
            this.channel = null;
        }

        Row(Channel channel) {
            this.group = null;
            this.groupChannels = null;
            this.channel = channel;
        }

        boolean isHeader() {
            return channel == null;
        }
    }

    private final List<Row> rows = new ArrayList<>();
    private final Map<String, Boolean> expanded = new HashMap<>();
    private Adapter adapter;
    private TextView count;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_select);

        RecyclerView list = findViewById(R.id.list);
        count = findViewById(R.id.count);
        Button next = findViewById(R.id.next);

        if (Session.channels.isEmpty()) {
            Session.channels = ChannelStore.load(this);
        }

        // الأساسيات مفتوحة، والبقية مطوية — وكلها محددة.
        for (Channel c : Session.channels) {
            if (!expanded.containsKey(c.group)) {
                expanded.put(c.group, "الأساسيات".equals(c.group));
            }
        }
        buildRows();

        list.setLayoutManager(new LinearLayoutManager(this));
        adapter = new Adapter();
        list.setAdapter(adapter);
        updateCount();

        next.setOnClickListener(v -> {
            if (Session.streams.isEmpty() && Session.xtream != null) {
                count.setText("جارٍ التحقق…");
                next.setEnabled(false);
                new Thread(() -> {
                    try {
                        Set<Long> ids = new HashSet<>();
                        Set<String> norms = new HashSet<>();
                        Channels.want(Session.channels, ids, norms);
                        List<ProviderStream> got = Session.xtream.liveStreams(ids, norms);
                        Session.streams = got;
                        Channels.match(Session.channels, got);
                    } catch (Exception ignored) {
                    }
                    runOnUiThread(() -> {
                        ChannelStore.save(this, Session.channels);
                        startActivity(new Intent(this, WarningActivity.class));
                        next.setEnabled(true);
                    });
                }).start();
                return;
            }
            ChannelStore.save(this, Session.channels);
            startActivity(new Intent(this, WarningActivity.class));
        });

        list.requestFocus();
        loadAvailability();
    }

    private void buildRows() {
        rows.clear();
        String current = null;
        List<Channel> bucket = new ArrayList<>();

        for (Channel c : Session.channels) {
            if (c.hidden) continue;
            if (!c.group.equals(current)) {
                if (current != null) addGroup(current, bucket);
                current = c.group;
                bucket = new ArrayList<>();
            }
            bucket.add(c);
        }
        if (current != null) addGroup(current, bucket);
    }

    private void addGroup(String group, List<Channel> channels) {
        rows.add(new Row(group, channels));
        if (Boolean.TRUE.equals(expanded.get(group))) {
            for (Channel c : channels) rows.add(new Row(c));
        }
    }

    private void toggleGroup(String group, List<Channel> channels) {
        boolean all = true;
        for (Channel c : channels) if (!c.selected) all = false;
        for (Channel c : channels) c.selected = !all;
        updateCount();
        adapter.notifyDataSetChanged();
    }

    private void toggleExpand(String group) {
        expanded.put(group, !Boolean.TRUE.equals(expanded.get(group)));
        buildRows();
        adapter.notifyDataSetChanged();
    }

    private void loadAvailability() {
        if (Session.xtream == null || !Session.streams.isEmpty()) {
            adapter.notifyDataSetChanged();
            return;
        }
        new Thread(() -> {
            try {
                Set<Long> ids = new HashSet<>();
                Set<String> norms = new HashSet<>();
                Channels.want(Session.channels, ids, norms);
                List<ProviderStream> got = Session.xtream.liveStreams(ids, norms);
                Session.streams = got;
                Channels.match(Session.channels, got);
                ChannelStore.saveStreams(this, got);
            } catch (Exception ignored) {
            }
            runOnUiThread(() -> {
                if (adapter != null) adapter.notifyDataSetChanged();
            });
        }).start();
    }

    private void updateCount() {
        int n = 0;
        for (Channel c : Session.channels) if (c.selected) n++;
        count.setText("المحدد: " + n + " من " + Session.channels.size());
    }

    private void toggle(Channel c) {
        c.selected = !c.selected;
        updateCount();
        adapter.notifyDataSetChanged();
    }

    private final class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

        final class VH extends RecyclerView.ViewHolder {
            final View check;
            final ImageView mark;
            final TextView num;
            final TextView name;
            final TextView badge;

            VH(View v) {
                super(v);
                check = v.findViewById(R.id.check);
                mark = v.findViewById(R.id.mark);
                num = v.findViewById(R.id.num);
                name = v.findViewById(R.id.name);
                badge = v.findViewById(R.id.badge);
            }
        }

        final class HVH extends RecyclerView.ViewHolder {
            final View checkBox;
            final View box;
            final ImageView checkMark;
            final ImageView dash;
            final View head;
            final TextView title;
            final TextView countText;
            final TextView chev;

            HVH(View v) {
                super(v);
                checkBox = v.findViewById(R.id.group_check);
                box = v.findViewById(R.id.group_box);
                checkMark = v.findViewById(R.id.group_mark);
                dash = v.findViewById(R.id.group_dash);
                head = v.findViewById(R.id.group_head);
                title = v.findViewById(R.id.group_title);
                countText = v.findViewById(R.id.group_count);
                chev = v.findViewById(R.id.group_chev);
            }
        }

        @Override
        public int getItemViewType(int position) {
            return rows.get(position).isHeader() ? 0 : 1;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LayoutInflater inf = LayoutInflater.from(parent.getContext());
            if (viewType == 0) {
                return new HVH(inf.inflate(R.layout.item_group, parent, false));
            }
            return new VH(inf.inflate(R.layout.item_select, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            Row row = rows.get(position);

            if (row.isHeader()) {
                final HVH h = (HVH) holder;
                final List<Channel> chs = row.groupChannels;
                int sel = 0;
                for (Channel c : chs) if (c.selected) sel++;
                boolean all = sel == chs.size();
                boolean none = sel == 0;

                h.title.setText(row.group);
                h.countText.setText(sel + "/" + chs.size());
                h.box.setBackgroundResource(none ? R.drawable.check_off : R.drawable.check_on);
                h.checkMark.setVisibility(all ? View.VISIBLE : View.INVISIBLE);
                h.dash.setVisibility(!all && !none ? View.VISIBLE : View.INVISIBLE);
                h.chev.setText(Boolean.TRUE.equals(expanded.get(row.group)) ? "▾" : "▸");

                h.checkBox.setOnClickListener(v -> toggleGroup(row.group, chs));
                h.head.setOnClickListener(v -> toggleExpand(row.group));
                return;
            }

            final VH h = (VH) holder;
            final Channel ch = row.channel;
            h.check.setBackgroundResource(ch.selected ? R.drawable.check_on : R.drawable.check_off);
            h.mark.setVisibility(ch.selected ? View.VISIBLE : View.INVISIBLE);
            h.num.setText(String.valueOf(ch.number));
            h.name.setText(ch.name);
            h.name.setTextColor(ch.selected ? 0xFFF2EFE8 : 0xFF7A828C);

            if (Session.streams.isEmpty()) {
                h.badge.setText("");
            } else {
                h.badge.setText(ch.available() ? getString(R.string.live_badge) : getString(R.string.not_available));
                h.badge.setTextColor(ch.available() ? 0xFF4CAF7D : 0xFFC9A227);
            }

            h.itemView.setOnClickListener(v -> toggle(ch));
            h.itemView.setOnFocusChangeListener((v, focused) ->
                    h.name.setTextColor(ch.selected ? 0xFFF2EFE8 : 0xFF7A828C));
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }
    }
}
