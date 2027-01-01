package com.alsala.tv;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** القائمة المعتمدة + مطابقة أسماء المزوّد. */
public final class Channels {

    private static final int SCORE_PINNED = 200;
    private static final int SCORE_EXACT = 100;
    private static final int SCORE_ALIAS = 95;
    private static final int SCORE_CONTAINS = 70;
    private static final int SCORE_FUZZY = 60;
    private static final int SIM_MIN = 80;

    private Channels() {
    }

    public static List<Channel> loadAssets(Context c) {
        List<Channel> out = new ArrayList<>();
        try (InputStream in = c.getAssets().open("channels.json")) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            JSONObject root = new JSONObject(bo.toString(StandardCharsets.UTF_8.name()));
            JSONArray arr = root.getJSONArray("channels");
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                List<String> aliases = new ArrayList<>();
                JSONArray al = o.optJSONArray("aliases");
                if (al != null) {
                    for (int j = 0; j < al.length(); j++) aliases.add(al.optString(j));
                }
                out.add(new Channel(
                        o.optInt("n", i + 1),
                        o.optString("name"),
                        aliases,
                        o.optLong("id", -1)));
                Channel last = out.get(out.size() - 1);
                last.group = o.optString("group", "الأساسيات");
                last.selected = o.optBoolean("selected", true);
            }
        } catch (Exception e) {
            out.clear();
        }
        return out;
    }

    /** أسماء/معرّفات نطلب من المزوّد الاحتفاظ بها فقط. */
    public static void want(List<Channel> channels, Set<Long> ids, Set<String> norms) {
        for (Channel ch : channels) {
            if (ch.pinnedId > 0) ids.add(ch.pinnedId);
            String n = norm(ch.name);
            if (!n.isEmpty()) norms.add(n);
            for (String a : ch.aliases) {
                String an = norm(a);
                if (!an.isEmpty()) norms.add(an);
            }
        }
    }

    /** فلتر سريع أثناء قراءة رد المزوّد. */
    public static boolean isCandidate(long id, String name, Set<Long> ids, Set<String> norms) {
        if (ids != null && ids.contains(id)) return true;
        // norms == null يعني «كل قنوات الفئة» (شاشة الإضافة).
        if (norms == null) return true;
        String sn = norm(name);
        if (sn.isEmpty() || norms == null) return false;
        for (String w : norms) {
            if (sn.equals(w)) return true;
            if (w.length() >= 4 && (sn.contains(w) || w.contains(sn))) return true;
        }
        // بحث مرن: تشابه تقريبي (يتحمل الجمع/الأخطاء الإملائية)
        for (String w : norms) {
            if (w.length() >= 4 && similarity(sn, w) >= SIM_MIN) return true;
        }
        return false;
    }

    /** يطابق كل قناة معتمدة مع مصدر عند المزوّد: المعرّف المثبّت أولًا ثم الاسم. */
    public static void match(List<Channel> channels, List<ProviderStream> streams) {
        for (Channel ch : channels) {
            ch.streamId = -1;
            ch.logo = "";

            if (ch.pinnedId > 0) {
                for (ProviderStream s : streams) {
                    if (s.id == ch.pinnedId) {
                        ch.streamId = s.id;
                        ch.logo = s.icon;
                        break;
                    }
                }
                if (ch.streamId > 0) continue;
            }

            String target = norm(ch.name);
            long bestId = -1;
            String bestLogo = "";
            int best = 0;
            int bestCount = 0;

            for (ProviderStream s : streams) {
                String sn = norm(s.name);
                if (sn.isEmpty()) continue;
                int score = score(sn, target, ch.aliases);
                if (score > best) {
                    best = score;
                    bestId = s.id;
                    bestLogo = s.icon;
                    bestCount = 1;
                } else if (score == best && score > 0) {
                    bestCount++;
                }
            }

            boolean accept = best >= SCORE_ALIAS || best >= SCORE_FUZZY;
            if (accept && bestId > 0) {
                ch.streamId = bestId;
                ch.logo = bestLogo == null ? "" : bestLogo;
            }
        }
        // 0 = «فُحصت وما لقيناها» (حتى لا نعيد التنزيل كل فتح)، -1 = لم تُفحص بعد.
        for (Channel ch : channels) {
            if (ch.streamId <= 0) ch.streamId = 0;
        }
    }

    private static int score(String streamNorm, String targetNorm, List<String> aliases) {
        if (streamNorm.equals(targetNorm)) return SCORE_EXACT;
        for (String a : aliases) {
            String an = norm(a);
            if (!an.isEmpty() && streamNorm.equals(an)) return SCORE_ALIAS;
        }
        // رقم القناة في النهاية لازم يتطابق (1 ≠ 10)
        if (!trailingDigits(streamNorm).equals(trailingDigits(targetNorm))) return 0;
        if (targetNorm.length() >= 4) {
            // «يبدأ بـ» فقط وبفارق قصير، وإلا يطابق «الصحراء» مسلسل «لؤلؤة امير الصحراء».
            if (streamNorm.startsWith(targetNorm) && streamNorm.length() - targetNorm.length() <= 4) {
                return SCORE_CONTAINS;
            }
            if (targetNorm.startsWith(streamNorm) && targetNorm.length() - streamNorm.length() <= 4) {
                return SCORE_CONTAINS;
            }
        }
        // بحث مرن: تشابه تقريبي مع الاسم أو أي اسم بديل
        int sim = similarity(streamNorm, targetNorm);
        for (String a : aliases) {
            String an = norm(a);
            if (!an.isEmpty()) sim = Math.max(sim, similarity(streamNorm, an));
        }
        if (sim >= SIM_MIN) return SCORE_FUZZY + Math.min(19, (sim - SIM_MIN) / 2);
        return 0;
    }

    private static String trailingDigits(String s) {
        int i = s.length();
        while (i > 0 && Character.isDigit(s.charAt(i - 1))) i--;
        return s.substring(i);
    }

    /** نسبة تشابه 0..100 (1 - مسافة التحرير / الطول الأطول). */
    private static int similarity(String a, String b) {
        int la = a.length(), lb = b.length();
        int max = Math.max(la, lb);
        if (max == 0) return 0;
        if (Math.abs(la - lb) * 100 > max * 25) return 0;
        int d = levenshtein(a, b);
        return (int) Math.round(100.0 * (max - d) / max);
    }

    private static int levenshtein(String a, String b) {
        int la = a.length(), lb = b.length();
        int[] prev = new int[lb + 1];
        int[] cur = new int[lb + 1];
        for (int j = 0; j <= lb; j++) prev[j] = j;
        for (int i = 1; i <= la; i++) {
            cur[0] = i;
            char ca = a.charAt(i - 1);
            for (int j = 1; j <= lb; j++) {
                int cost = ca == b.charAt(j - 1) ? 0 : 1;
                int v = prev[j] + 1;
                if (cur[j - 1] + 1 < v) v = cur[j - 1] + 1;
                if (prev[j - 1] + cost < v) v = prev[j - 1] + cost;
                cur[j] = v;
            }
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[lb];
    }

    /** مصادر بديلة بنفس اسم القناة (غير المستخدمة). */
    public static List<Long> alternatives(List<ProviderStream> streams, Channel ch, List<Long> used) {
        List<Long> out = new ArrayList<>();
        String target = norm(ch.name);
        for (ProviderStream s : streams) {
            String sn = norm(s.name);
            if (sn.isEmpty()) continue;
            if (score(sn, target, ch.aliases) < SCORE_FUZZY) continue;
            if (!used.contains(s.id) && !out.contains(s.id)) out.add(s.id);
        }
        return out;
    }

    /** تطبيع الاسم: إزالة التشكيل والهمزات و«قناة» و«ال» واللواحق وبادئات المزوّد. */
    public static String norm(String s) {
        if (s == null) return "";
        String t = Normalizer.normalize(s, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).trim();
        // بادئات المزوّد المحايدة: AR: / IS : / SPO / NW / MMN / US-S| / ┃AR┃
        t = t.replaceFirst("^[\\s┃|]*(ar|is|spo|nw|mmn|us-s)[\\s┃|]*[:.\\-–]?\\s*", "");
        t = t.replaceAll("[\\u064B-\\u0652\\u0670\\u0640]", "");
        t = t.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
                .replace('ى', 'ي').replace('ة', 'ه')
                .replace('ؤ', 'و').replace('ئ', 'ي');
        t = t.replaceAll("[_\\-.–—:/|┃()\\[\\]+,]+", " ");
        t = t.replaceAll("\\bbackup\\s*\\d*", " ");
        t = t.replaceAll("\\b(hd|fhd|uhd|sd|4k|hevc|1080p|720p|fullhd)\\b", " ");
        t = t.replaceAll("[^\\p{L}\\p{N}]+", "");
        if (t.startsWith("قناه")) t = t.substring(4);
        if (t.startsWith("ال") && t.length() > 5) t = t.substring(2);
        return t;
    }
}
