package com.alsala.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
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

import java.util.List;

/** إدارة القنوات: إضافة، تعديل الاسم، تغيير المصدر، إخفاء، حذف. */
public class ManageActivity extends Activity {

    private RecyclerView list;
    private Adapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_manage);

        list = findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(this));
        adapter = new Adapter();
        list.setAdapter(adapter);

        Button add = findViewById(R.id.add);
        add.setOnClickListener(v -> startActivity(new Intent(this, AddActivity.class)));
        findViewById(R.id.verify_again).setOnClickListener(v -> startActivity(new Intent(this, VerifyActivity.class)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private void options(Channel ch) {
        String[] items = {
                getString(R.string.manage_edit),
                getString(R.string.manage_source),
                ch.selected ? getString(R.string.manage_hide) : getString(R.string.manage_show),
                getString(R.string.manage_delete)
        };
        new AlertDialog.Builder(this)
                .setTitle(ch.number + " — " + ch.name)
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0: editName(ch); break;
                        case 1: pickSource(ch); break;
                        case 2: ch.selected = !ch.selected; ch.hidden = !ch.selected;
                                ChannelStore.save(this, Session.channels); adapter.notifyDataSetChanged(); break;
                        default: delete(ch); break;
                    }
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
                                    int n = 1;
                                    for (Channel c : Session.channels) c.number = n++;
                                    ChannelStore.save(this, Session.channels);
                                    adapter.notifyDataSetChanged();
                                })
                                .setNegativeButton(R.string.cancel, null)
                                .show())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private final class Adapter extends RecyclerView.Adapter<Adapter.VH> {

        final class VH extends RecyclerView.ViewHolder {
            final TextView name;
            final TextView tag;

            VH(View v) {
                super(v);
                name = v.findViewById(R.id.name);
                tag = v.findViewById(R.id.tag);
            }
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new VH(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_stream, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            Channel ch = Session.channels.get(position);
            h.name.setText(ch.number + "   " + ch.name);
            String tag;
            if (ch.hidden) tag = "مخفي";
            else if (ch.available()) tag = "مباشر";
            else tag = "غير متوفر";
            h.tag.setText(tag);
            h.itemView.setAlpha(ch.hidden ? 0.5f : 1f);
            h.itemView.setOnLongClickListener(v -> {
                options(ch);
                return true;
            });
            h.itemView.setOnClickListener(v -> options(ch));
        }

        @Override
        public int getItemCount() {
            return Session.channels.size();
        }
    }
}
