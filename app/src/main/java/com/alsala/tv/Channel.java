package com.alsala.tv;

import java.util.ArrayList;
import java.util.List;

/** قناة معتمدة. الرقم يُحسب دائمًا على القنوات المختارة فقط. */
public final class Channel {

    public int number;
    public String name;
    public List<String> aliases;
    /** معرّف مثبّت عند المزوّد — يُستعمل أولًا قبل مطابقة الاسم. */
    public long pinnedId;

    /** القسم في شاشة الاختيار: الأساسيات / ثمانية / beIN ... */
    public String group = "الأساسيات";
    /** مختارة من المستخدم في شاشة الاختيار (المستبعدة لا تُحفظ ولا تُعرض). */
    public boolean selected = true;
    /** مخفية (احتياط قديم). */
    public boolean hidden;
    /** 0 غير مفحوصة، 1 صح، -1 خطأ. */
    public int verified;

    public long streamId = -1;
    public String logo = "";

    public Channel(int number, String name, List<String> aliases, long pinnedId) {
        this.number = number;
        this.name = name;
        this.aliases = aliases == null ? new ArrayList<>() : aliases;
        this.pinnedId = pinnedId;
    }

    public boolean available() {
        return streamId > 0;
    }

    @Override
    public String toString() {
        return number + " — " + name;
    }
}
