package com.alsala.tv;

/** جلسة التطبيق في الذاكرة. */
public final class Session {

    public static Xtream xtream;
    public static java.util.List<Channel> channels = new java.util.ArrayList<>();
    public static java.util.List<ProviderStream> streams = new java.util.ArrayList<>();
    /** عدد الاتصالات المسموح بها في الاشتراك — يُقرأ مرة عند الدخول ولا يُعرض. */
    public static int maxConnections = 1;

    private Session() {
    }
}
