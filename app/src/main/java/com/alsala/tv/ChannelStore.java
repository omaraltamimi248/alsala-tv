package com.alsala.tv;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * قائمة القنوات المحفوظة على الجهاز. تُحفظ بعد الفحص مع معرّف المصدر والشعار،
 * حتى لا يُعاد التنزيل والمطابقة في كل تشغيل.
 */
public final class ChannelStore {

    private static final String FILE = "channels_user.json";

    private ChannelStore() {
    }

    private static File file(Context c) {
        return new File(c.getFilesDir(), FILE);
    }

    public static List<Channel> load(Context c) {
        File f = file(c);
        if (f.exists()) {
            try (InputStream in = new FileInputStream(f)) {
                List<Channel> list = parse(readAll(in));
                if (!list.isEmpty()) return migrate(list);
            } catch (Exception ignored) {
            }
        }
        return Channels.loadAssets(c);
    }

    /**
     * ترحيل القنوات المحفوظة عند المستخدم: إزالة قنوات سُحبت من القائمة،
     * وربط «المجد العامة» بمعرّفها الصحيح عند المزوّد، ثم إعادة ترقيم المتاح.
     */
    private static List<Channel> migrate(List<Channel> list) {
        list.removeIf(ch -> "الصحراء".equals(ch.name)
                || "المرقاب".equals(ch.name)
                || "الأماكن".equals(ch.name));

        for (Channel ch : list) {
            if ("قناة المجد العامة".equals(ch.name)) {
                if (ch.pinnedId != 759367) ch.streamId = -1;   // نعيد المطابقة
                ch.pinnedId = 759367;          // AR: ALMAJED GERNERAL
                boolean has = false;
                for (String a : ch.aliases) {
                    if (a.equalsIgnoreCase("Al majed general")) has = true;
                }
                if (!has) ch.aliases.add("Al majed general");
            }
        }

        int n = 1;
        for (Channel ch : list) {
            if (ch.selected) ch.number = n++;
        }
        return list;
    }

    public static void save(Context c, List<Channel> channels) {
        JSONArray arr = new JSONArray();
        for (Channel ch : channels) {
            JSONObject o = new JSONObject();
            try {
                o.put("n", ch.number);
                o.put("name", ch.name);
                o.put("group", ch.group);
                o.put("id", ch.pinnedId);
                o.put("sid", ch.streamId);
                o.put("logo", ch.logo == null ? "" : ch.logo);
                o.put("sel", ch.selected);
                o.put("hidden", ch.hidden);
                o.put("verified", ch.verified);
                JSONArray al = new JSONArray();
                for (String a : ch.aliases) al.put(a);
                o.put("aliases", al);
            } catch (Exception ignored) {
            }
            arr.put(o);
        }
        JSONObject root = new JSONObject();
        try {
            root.put("channels", arr);
        } catch (Exception ignored) {
        }
        try (FileOutputStream out = new FileOutputStream(file(c))) {
            out.write(root.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
        }
    }

    public static void clear(Context c) {
        File f = file(c);
        if (f.exists()) f.delete();
        File s = streamsFile(c);
        if (s.exists()) s.delete();
    }

    // ---------- كاش مصادر المزوّد (للبدائل) ----------

    private static final String STREAMS_FILE = "streams_cache.json";

    private static File streamsFile(Context c) {
        return new File(c.getFilesDir(), STREAMS_FILE);
    }

    public static void saveStreams(Context c, List<ProviderStream> streams) {
        JSONArray arr = new JSONArray();
        for (ProviderStream s : streams) {
            JSONObject o = new JSONObject();
            try {
                o.put("id", s.id);
                o.put("name", s.name);
                o.put("icon", s.icon);
                o.put("cat", s.categoryId);
            } catch (Exception ignored) {
            }
            arr.put(o);
        }
        try (FileOutputStream out = new FileOutputStream(streamsFile(c))) {
            out.write(arr.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
        }
    }

    public static List<ProviderStream> loadStreams(Context c) {
        List<ProviderStream> out = new ArrayList<>();
        File f = streamsFile(c);
        if (!f.exists()) return out;
        try (InputStream in = new FileInputStream(f)) {
            JSONArray arr = new JSONArray(readAll(in));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                out.add(new ProviderStream(o.optLong("id", -1), o.optString("name"),
                        o.optString("icon"), o.optString("cat")));
            }
        } catch (Exception ignored) {
            out.clear();
        }
        return out;
    }

    static List<Channel> parse(String json) throws Exception {
        List<Channel> out = new ArrayList<>();
        JSONObject root = new JSONObject(json);
        JSONArray arr = root.optJSONArray("channels");
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            List<String> aliases = new ArrayList<>();
            JSONArray al = o.optJSONArray("aliases");
            if (al != null) {
                for (int j = 0; j < al.length(); j++) aliases.add(al.optString(j));
            }
            Channel ch = new Channel(o.optInt("n", i + 1), o.optString("name"), aliases, o.optLong("id", -1));
            ch.group = o.optString("group", "الأساسيات");
            ch.streamId = o.optLong("sid", -1);
            ch.logo = o.optString("logo", "");
            ch.selected = o.optBoolean("sel", true);
            ch.hidden = o.optBoolean("hidden", false);
            ch.verified = o.optInt("verified", 0);
            out.add(ch);
        }
        return out;
    }

    static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        return bo.toString(StandardCharsets.UTF_8.name());
    }
}
