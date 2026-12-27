package com.alsala.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** إضافة قناة من قنوات المزوّد: بحث كتابة أو اختيار فئة. */
public class AddActivity extends Activity {

    private EditText search;
    private TextView status;
    private RecyclerView list;
    private Adapter adapter;

    private final List<ProviderStream> results = new ArrayList<>();
    private final List<String> catIds = new ArrayList<>();
    private final List<String> catNames = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add);

        search = findViewById(R.id.search);
        status = findViewById(R.id.status);
        list = findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(this));
        adapter = new Adapter();
        list.setAdapter(adapter);

        Button go = findViewById(R.id.go);
        Button cats = findViewById(R.id.cats);

        go.setOnClickListener(v -> doSearch());
        cats.setOnClickListener(v -> showCategories());
        search.setOnEditorActionListener((v, actionId, e) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                doSearch();
                return true;
            }
            return false;
        });

        loadCategories();
        search.postDelayed(() -> {
            search.requestFocus();
            android.view.inputmethod.InputMethodManager im =
                    (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (im != null) im.showSoftInput(search, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        }, 400);
    }

    private void loadCategories() {
        if (Session.xtream == null) return;
        status.setText(R.string.add_loading);
        new Thread(() -> {
            try {
                JSONArray arr = Session.xtream.categories();
                final List<String> ids = new ArrayList<>();
                final List<String> names = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    ids.add(o.optString("category_id"));
                    names.add(o.optString("category_name"));
                }
                runOnUiThread(() -> {
                    catIds.clear();
                    catNames.clear();
                    catIds.addAll(ids);
                    catNames.addAll(names);
                    status.setText("");
                });
            } catch (Exception e) {
                runOnUiThread(() -> status.setText(R.string.err_connect));
            }
        }).start();
    }

    private void showCategories() {
        if (catNames.isEmpty()) {
            status.setText(R.string.add_loading);
            return;
        }
        String[] items = catNames.toArray(new String[0]);
        new AlertDialog.Builder(this)
                .setTitle("الفئات")
                .setItems(items, (d, which) -> loadCategory(catIds.get(which), catNames.get(which)))
                .show();
    }

    private void loadCategory(String id, String name) {
        status.setText(name + " — " + getString(R.string.add_loading));
        new Thread(() -> {
            try {
                List<ProviderStream> out = Session.xtream.liveStreams(new HashSet<>(), null, id);
                Collections.sort(out, (a, b) -> a.name.compareToIgnoreCase(b.name));
                show(out, name + " (" + out.size() + ")");
            } catch (Exception e) {
                runOnUiThread(() -> status.setText(R.string.err_connect));
            }
        }).start();
    }

    private void doSearch() {
        String q = search.getText().toString().trim();
        if (q.length() < 2) {
            status.setText(R.string.add_search);
            return;
        }
        status.setText(R.string.add_loading);
        String norm = Channels.norm(q);
        new Thread(() -> {
            try {
                Set<String> norms = new HashSet<>();
                norms.add(norm);
                List<ProviderStream> out = Session.xtream.liveStreams(new HashSet<>(), norms, null);
                Collections.sort(out, (a, b) -> a.name.compareToIgnoreCase(b.name));
                show(out, "نتائج البحث (" + out.size() + ")");
            } catch (Exception e) {
                runOnUiThread(() -> status.setText(R.string.err_connect));
            }
        }).start();
    }

    private void show(List<ProviderStream> out, String label) {
        runOnUiThread(() -> {
            results.clear();
            results.addAll(out);
            adapter.notifyDataSetChanged();
            status.setText(out.isEmpty() ? getString(R.string.add_none) : label + " — اختر القناة لإضافتها");
            list.requestFocus();
        });
    }

    private void add(ProviderStream s) {
        for (Channel c : Session.channels) {
            if (c.pinnedId == s.id) {
                Toast.makeText(this, "القناة مضافة من قبل", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        int max = 0;
        for (Channel c : Session.channels) max = Math.max(max, c.number);
        Channel ch = new Channel(max + 1, s.name, new ArrayList<>(), s.id);
        ch.selected = true;
        ch.streamId = s.id;
        ch.logo = s.icon;
        ch.verified = 1;
        Session.channels.add(ch);
        ChannelStore.save(this, Session.channels);
        Toast.makeText(this, R.string.add_done, Toast.LENGTH_SHORT).show();
        finish();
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
            ProviderStream s = results.get(position);
            h.name.setText(s.name);
            h.tag.setText("[" + Alternatives.quality(s.name) + "]");
            h.itemView.setOnClickListener(v -> add(s));
        }

        @Override
        public int getItemCount() {
            return results.size();
        }
    }
}
