package com.alsala.tv;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** مصادر القناة البديلة عند المزوّد + تسمية واضحة بالجودة. */
public final class Alternatives {

    private Alternatives() {
    }

    public static List<ProviderStream> forChannel(List<ProviderStream> streams, Channel ch) {
        List<ProviderStream> out = new ArrayList<>();
        String target = Channels.norm(ch.name);
        for (ProviderStream s : streams) {
            String sn = Channels.norm(s.name);
            if (sn.isEmpty()) continue;
            boolean exact = sn.equals(target);
            boolean alias = false;
            for (String a : ch.aliases) {
                String an = Channels.norm(a);
                if (!an.isEmpty() && sn.equals(an)) {
                    alias = true;
                    break;
                }
            }
            if (exact || alias) out.add(s);
        }
        Collections.sort(out, (a, b) -> rank(b.name) - rank(a.name));
        return out;
    }

    public static String label(ProviderStream s) {
        return s.name + "   [" + quality(s.name) + "]";
    }

    public static String quality(String name) {
        String n = name == null ? "" : name.toUpperCase(Locale.ROOT);
        if (n.contains("8K")) return "8K";
        if (n.contains("4K") || n.contains("UHD")) return "4K";
        if (n.contains("FHD")) return "1080";
        if (n.contains("H.265") || n.contains("HEVC")) return "HEVC";
        if (n.contains(" HD")) return "720";
        if (n.contains("SD")) return "SD";
        return "عادي";
    }

    private static int rank(String name) {
        String q = quality(name);
        switch (q) {
            case "8K": return 6;
            case "4K": return 5;
            case "1080": return 4;
            case "HEVC": return 3;
            case "720": return 2;
            case "SD": return 1;
            default: return 0;
        }
    }
}
