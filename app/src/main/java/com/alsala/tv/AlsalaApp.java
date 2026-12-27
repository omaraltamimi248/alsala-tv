package com.alsala.tv;

import android.app.Application;
import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;

/** يلتقط أي انهيار ويكتب تفاصيله في ملف يُعرض عند الفتح التالي. */
public class AlsalaApp extends Application {

    private static final String CRASH_FILE = "last_crash.txt";

    @Override
    public void onCreate() {
        super.onCreate();
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, e) -> {
            try {
                StringWriter sw = new StringWriter();
                e.printStackTrace(new PrintWriter(sw));
                String text = "thread=" + thread.getName() + "\n" + sw;
                try (FileOutputStream fo = new FileOutputStream(new File(getFilesDir(), CRASH_FILE))) {
                    fo.write(text.getBytes("UTF-8"));
                }
            } catch (Throwable ignored) {
            }
            if (previous != null) previous.uncaughtException(thread, e);
        });
    }

    /** يرجع نص آخر انهيار (مرة واحدة) أو null. */
    public static String takeCrashReport(Context c) {
        File f = new File(c.getFilesDir(), CRASH_FILE);
        if (!f.exists()) return null;
        try (FileInputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            f.delete();
            String s = bo.toString("UTF-8");
            return s.length() > 1800 ? s.substring(0, 1800) : s;
        } catch (Exception e) {
            return null;
        }
    }
}
