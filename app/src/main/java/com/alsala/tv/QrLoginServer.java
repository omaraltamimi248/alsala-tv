package com.alsala.tv;

import android.content.Context;
import android.graphics.Bitmap;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.util.Enumeration;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/**
 * استقبال بيانات الاشتراك من الجوال: سيرفر صغير على الشبكة المحلية + صفحة إدخال.
 * ما يتصل بالإنترنت ولا يرسل شي خارج الجهاز.
 */
public class QrLoginServer {

    public interface Listener {
        void onCredentials(String host, String user, String pass);
    }

    private final Context context;
    private final Listener listener;
    private ServerSocket server;
    private volatile boolean running;
    private Thread thread;

    public QrLoginServer(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    /** يشغّل السيرفر ويرجّع الرابط اللي يوضع في الباركود، أو null إذا تعذّر. */
    public String start() {
        try {
            server = new ServerSocket(0);
        } catch (IOException e) {
            return null;
        }
        String ip = localIp();
        if (ip == null) {
            stop();
            return null;
        }
        running = true;
        thread = new Thread(this::acceptLoop, "qr-login");
        thread.setDaemon(true);
        thread.start();
        return "http://" + ip + ":" + server.getLocalPort() + "/";
    }

    public void stop() {
        running = false;
        try {
            if (server != null) server.close();
        } catch (IOException ignored) {
        }
        server = null;
    }

    private void acceptLoop() {
        while (running && server != null && !server.isClosed()) {
            try (Socket s = server.accept()) {
                s.setSoTimeout(5000);
                handle(s);
            } catch (Exception ignored) {
                if (!running) break;
            }
        }
    }

    private void handle(Socket s) throws IOException {
        InputStream in = s.getInputStream();
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));

        String request = r.readLine();
        if (request == null) return;
        String[] parts = request.split(" ");
        String method = parts.length > 0 ? parts[0] : "GET";
        String path = parts.length > 1 ? parts[1] : "/";

        int length = 0;
        String line;
        while ((line = r.readLine()) != null && !line.isEmpty()) {
            if (line.toLowerCase().startsWith("content-length:")) {
                try {
                    length = Integer.parseInt(line.substring(15).trim());
                } catch (NumberFormatException ignored) {
                }
            }
        }

        String body = "";
        if (length > 0 && length < 8192) {
            char[] buf = new char[length];
            int read = 0;
            while (read < length) {
                int n = r.read(buf, read, length - read);
                if (n < 0) break;
                read += n;
            }
            body = new String(buf, 0, read);
        }

        OutputStream out = s.getOutputStream();
        if ("POST".equals(method) && path.startsWith("/save")) {
            Map<String, String> f = parseForm(body);
            String h = f.getOrDefault("host", "").trim();
            String u = f.getOrDefault("user", "").trim();
            String p = f.getOrDefault("pass", "");
            boolean ok = !h.isEmpty() && !u.isEmpty() && !p.isEmpty();
            if (ok) listener.onCredentials(h, u, p);
            respond(out, ok ? okJson() : errJson());
        } else {
            respond(out, formHtml());
        }
    }

    private void respond(OutputStream out, String html) throws IOException {
        byte[] bytes = html.getBytes("UTF-8");
        String head = "HTTP/1.1 200 OK\r\n"
                + "Content-Type: text/html; charset=utf-8\r\n"
                + "Cache-Control: no-store\r\n"
                + "Content-Length: " + bytes.length + "\r\n"
                + "Connection: close\r\n\r\n";
        out.write(head.getBytes("UTF-8"));
        out.write(bytes);
        out.flush();
    }

    private String formHtml() {
        return readAsset("qr_form.html");
    }

    private String okJson() {
        return "<!doctype html><html><body style=\"background:#0B0C0E;color:#F2EFE8;font-family:sans-serif;text-align:center;padding-top:80px\"><h2>تم الإرسال ✓</h2></body></html>";
    }

    private String errJson() {
        return "<!doctype html><html><body style=\"background:#0B0C0E;color:#E0574F;font-family:sans-serif;text-align:center;padding-top:80px\"><h2>بيانات ناقصة</h2></body></html>";
    }

    private String readAsset(String name) {
        try (InputStream is = context.getAssets().open(name)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toString("UTF-8");
        } catch (Exception e) {
            return "<h1>الصالة</h1>";
        }
    }

    private static Map<String, String> parseForm(String body) {
        Map<String, String> map = new HashMap<>();
        for (String pair : body.split("&")) {
            int i = pair.indexOf('=');
            if (i <= 0) continue;
            try {
                String k = URLDecoder.decode(pair.substring(0, i), "UTF-8");
                String v = URLDecoder.decode(pair.substring(i + 1), "UTF-8");
                map.put(k, v);
            } catch (Exception ignored) {
            }
        }
        return map;
    }

    /** عنوان الجهاز على الشبكة المحلية. */
    private static String localIp() {
        try {
            Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            while (nis.hasMoreElements()) {
                NetworkInterface ni = nis.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress a = addrs.nextElement();
                    if (a instanceof Inet4Address && a.isSiteLocalAddress()) {
                        return a.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    /** يولّد صورة باركود للنص. */
    public static Bitmap qr(String text, int size) {
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.MARGIN, 1);
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            BitMatrix m = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints);
            int[] pixels = new int[size * size];
            for (int y = 0; y < size; y++) {
                int off = y * size;
                for (int x = 0; x < size; x++) {
                    pixels[off + x] = m.get(x, y) ? 0xFF0B0C0E : 0xFFF2EFE8;
                }
            }
            Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            bmp.setPixels(pixels, 0, size, 0, 0, size, size);
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }
}
