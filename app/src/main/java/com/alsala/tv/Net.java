package com.alsala.tv;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** طلبات HTTP خفيفة — بدون مكتبات ثقيلة. */
public final class Net {

    private static final String UA = "IPTV248/1.0 (Android TV)";

    private Net() {
    }

    public static HttpURLConnection open(String url, String method, int timeoutMs) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(timeoutMs);
        c.setReadTimeout(timeoutMs);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept", "*/*");
        return c;
    }

    public static String get(String url, int timeoutMs) throws IOException {
        HttpURLConnection c = open(url, "GET", timeoutMs);
        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        String body = read(in);
        c.disconnect();
        if (code >= 400 && (body == null || body.trim().isEmpty())) {
            throw new IOException("HTTP " + code);
        }
        return body == null ? "" : body;
    }

    public static JSONObject json(String url, int timeoutMs) throws IOException, JSONException {
        return new JSONObject(get(url, timeoutMs));
    }

    public static JSONArray jsonArray(String url, int timeoutMs) throws IOException, JSONException {
        String s = get(url, timeoutMs).trim();
        if (s.startsWith("[")) return new JSONArray(s);
        throw new IOException("unexpected payload");
    }

    private static String read(InputStream in) throws IOException {
        if (in == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            char[] buf = new char[4096];
            int n;
            while ((n = r.read(buf)) > 0) sb.append(buf, 0, n);
        }
        return sb.toString();
    }
}
