package com.sunmoon.widget;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.TimeZone;

/** The location the user entered once. */
public final class Prefs {
    private static final String FILE = "location";

    public String name;
    public double lat;
    public double lon;
    public String tzId;
    public boolean isSet;

    public TimeZone timeZone() {
        return TimeZone.getTimeZone(tzId);
    }

    public static Prefs load(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        Prefs p = new Prefs();
        p.isSet = sp.contains("lat");
        p.name = sp.getString("name", "ירושלים");
        p.lat = Double.longBitsToDouble(sp.getLong("lat", Double.doubleToLongBits(31.7683)));
        p.lon = Double.longBitsToDouble(sp.getLong("lon", Double.doubleToLongBits(35.2137)));
        p.tzId = sp.getString("tz", p.isSet ? TimeZone.getDefault().getID() : "Asia/Jerusalem");
        return p;
    }

    public void save(Context ctx) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
                .putString("name", name)
                .putLong("lat", Double.doubleToLongBits(lat))
                .putLong("lon", Double.doubleToLongBits(lon))
                .putString("tz", tzId)
                .apply();
        isSet = true;
    }
}
