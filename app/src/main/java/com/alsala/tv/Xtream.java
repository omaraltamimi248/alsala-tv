package com.alsala.tv;

import android.util.JsonReader;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** عميل Xtream Codes — الحد الأدنى المطلوب فقط. */
public final class Xtream {

    public final String base;
    public final String user;
    public final String pass;

    public Xtream(String host, String user, String pass) {
        String h = cleanHost(host);
        while (h.endsWith("/")) h = h.substring(0, h.length() - 1);
        if (!h.startsWith("http://") && !h.startsWith("https://")) h = "http://" + h;
        this.base = h;
        this.user = user == null ? "" : user.trim();
        this.pass = pass == null ? "" : pass;
    }

    /**
     * تنظيف عنوان السيرفر: تحويل الأرقام العربية والفارسة إلى إنجليزية،
     * وتصحيح النقطتين إذا جايا من كيبورد عربي (؛ ： …)، وحذف المسافات.
     */
    public static String cleanHost(String host) {
        if (host == null) return "";
        StringBuilder sb = new StringBuilder();
        for (char c : host.trim().toCharArray()) {
            if (c >= '٠' && c <= '٩') c = (char) ('0' + (c - '٠'));
            else if (c >= '۰' && c <= '۹') c = (char) ('0' + (c - '۰'));
            else if (c == '؛' || c == '：' || c == '﹕' || c == '∶') c = ':';
            if (c == ' ' || c == '\u00a0' || c == '\u200e' || c == '\u200f') continue;
            sb.append(c);
        }
        return sb.toString();
    }

    private String enc(String s) {
        // نستخدم النسخة القديمة (String) لأن نسخة Charset تحتاج أندرويد 13+
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    private String api(String extra) {
        return base + "/player_api.php?username=" + enc(user) + "&password=" + enc(pass) + extra;
    }

    public JSONObject login() throws IOException, JSONException {
        return Net.json(api(""), 10000);
    }

    /**
     * يقرأ قائمة البث تدريجيًا ويحتفظ بالمرشّحين فقط: بعض المزوّدين يرجّعون
     * عشرات الآلاف من القنوات (١٢ ميجا+) وبناؤها كاملة يعلّق التطبيق.
     */
    public List<ProviderStream> liveStreams(Set<Long> wantedIds, Set<String> wantedNorms)
            throws IOException {
        return liveStreams(wantedIds, wantedNorms, null);
    }

    /**
     * يقرأ قائمة البث تدريجيًا ويحتفظ بالمرشّحين فقط: بعض المزوّدين يرجّعون
     * عشرات الآلاف من القنوات (١٢ ميجا+) وبناؤها كاملة يعلّق التطبيق.
     */
    public List<ProviderStream> liveStreams(Set<Long> wantedIds, Set<String> wantedNorms, String categoryId)
            throws IOException {
        HttpURLConnection c = Net.open(api("&action=get_live_streams"), "GET", 40000);
        List<ProviderStream> out = new ArrayList<>();
        try (InputStream in = c.getInputStream();
             JsonReader r = new JsonReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            r.beginArray();
            while (r.hasNext()) {
                long id = -1;
                String name = "";
                String icon = "";
                String cat = "";
                r.beginObject();
                while (r.hasNext()) {
                    String key = r.nextName();
                    switch (key) {
                        case "stream_id":
                            id = readLong(r);
                            break;
                        case "name":
                            name = readString(r);
                            break;
                        case "stream_icon":
                            icon = readString(r);
                            break;
                        case "category_id":
                            cat = readString(r);
                            break;
                        default:
                            r.skipValue();
                            break;
                    }
                }
                r.endObject();
                if (id > 0
                        && (categoryId == null || categoryId.equals(cat))
                        && Channels.isCandidate(id, name, wantedIds, wantedNorms)) {
                    out.add(new ProviderStream(id, name, icon, cat));
                }
            }
            r.endArray();
        } finally {
            c.disconnect();
        }
        return out;
    }

    private static long readLong(JsonReader r) throws IOException {
        switch (r.peek()) {
            case NUMBER:
                return r.nextLong();
            case STRING:
                try {
                    return Long.parseLong(r.nextString().trim());
                } catch (NumberFormatException e) {
                    return -1;
                }
            default:
                r.skipValue();
                return -1;
        }
    }

    private static String readString(JsonReader r) throws IOException {
        switch (r.peek()) {
            case STRING:
                return r.nextString();
            case NUMBER:
                return String.valueOf(r.nextLong());
            case NULL:
                r.nextNull();
                return "";
            default:
                r.skipValue();
                return "";
        }
    }

    public JSONArray categories() throws IOException, JSONException {
        return Net.jsonArray(api("&action=get_live_categories"), 10000);
    }

    public String streamUrl(long streamId, String ext) {
        return base + "/live/" + enc(user) + "/" + enc(pass) + "/" + streamId + "." + ext;
    }
}
