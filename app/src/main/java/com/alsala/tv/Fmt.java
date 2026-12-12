package com.alsala.tv;

/** أرقام عربية-هندية للعرض. */
public final class Fmt {

    private static final char[] AR = {'٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩'};

    private Fmt() {
    }

    public static String ar(long n) {
        String s = String.valueOf(n);
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            sb.append(c >= '0' && c <= '9' ? AR[c - '0'] : c);
        }
        return sb.toString();
    }
}
