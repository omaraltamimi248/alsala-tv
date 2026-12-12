package com.alsala.tv;

/** عنصر بث من المزوّد (بعد الفلترة وقت القراءة). */
public final class ProviderStream {

    public final long id;
    public final String name;
    public final String icon;
    public final String categoryId;

    public ProviderStream(long id, String name, String icon, String categoryId) {
        this.id = id;
        this.name = name == null ? "" : name;
        this.icon = icon == null ? "" : icon;
        this.categoryId = categoryId == null ? "" : categoryId;
    }
}
