package com.sunmoon.widget;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * Low-precision astronomy (accuracy about one minute for sunrise/sunset),
 * no network needed.
 */
public final class Astro {

    /** Altitude of the sun's center at rise/set (refraction + radius). */
    public static final double SUN_H0 = -0.833;
    public static final double SYNODIC_MONTH = 29.530588853;

    private Astro() {}

    private static double norm360(double d) {
        d %= 360.0;
        return d < 0 ? d + 360.0 : d;
    }

    private static double sind(double d) { return Math.sin(Math.toRadians(d)); }
    private static double cosd(double d) { return Math.cos(Math.toRadians(d)); }

    public static double julian(long ms) {
        return ms / 86400000.0 + 2440587.5;
    }

    /** Obliquity of the ecliptic, degrees. */
    private static double obliquity(double jd) {
        return 23.439 - 0.0000004 * (jd - 2451545.0);
    }

    /** Sun: {ecliptic longitude deg}. */
    private static double sunLongitude(double jd) {
        double n = jd - 2451545.0;
        double L = norm360(280.460 + 0.9856474 * n);
        double g = norm360(357.528 + 0.9856003 * n);
        return norm360(L + 1.915 * sind(g) + 0.020 * sind(2 * g));
    }

    /** Moon (Astronomical Almanac low-precision): {lon deg, lat deg, horizontal parallax deg}. */
    private static double[] moonEcliptic(double jd) {
        double T = (jd - 2451545.0) / 36525.0;
        double lon = 218.32 + 481267.881 * T
                + 6.29 * sind(135.0 + 477198.87 * T)
                - 1.27 * sind(259.3 - 413335.36 * T)
                + 0.66 * sind(235.7 + 890534.22 * T)
                + 0.21 * sind(269.9 + 954397.74 * T)
                - 0.19 * sind(357.5 + 35999.05 * T)
                - 0.11 * sind(186.5 + 966404.03 * T);
        double lat = 5.13 * sind(93.3 + 483202.02 * T)
                + 0.28 * sind(228.2 + 960400.89 * T)
                - 0.28 * sind(318.3 + 6003.15 * T)
                - 0.17 * sind(217.6 - 407332.21 * T);
        double par = 0.9508
                + 0.0518 * cosd(135.0 + 477198.87 * T)
                + 0.0095 * cosd(259.3 - 413335.36 * T)
                + 0.0078 * cosd(235.7 + 890534.22 * T)
                + 0.0028 * cosd(269.9 + 954397.74 * T);
        return new double[]{norm360(lon), lat, par};
    }

    /** Ecliptic -> equatorial. Returns {ra deg, dec deg}. */
    private static double[] toEquatorial(double lon, double lat, double jd) {
        double e = obliquity(jd);
        double sinDec = sind(lat) * cosd(e) + cosd(lat) * sind(e) * sind(lon);
        double dec = Math.toDegrees(Math.asin(sinDec));
        double ra = Math.toDegrees(Math.atan2(sind(lon) * cosd(e) - Math.tan(Math.toRadians(lat)) * sind(e), cosd(lon)));
        return new double[]{norm360(ra), dec};
    }

    private static double gmst(double jd) {
        return norm360(280.46061837 + 360.98564736629 * (jd - 2451545.0));
    }

    private static double altitude(double raDeg, double decDeg, double jd, double lat, double lon) {
        double H = gmst(jd) + lon - raDeg;
        double s = sind(lat) * sind(decDeg) + cosd(lat) * cosd(decDeg) * cosd(H);
        return Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, s))));
    }

    /** Geometric altitude of the sun's center, degrees. */
    public static double sunAltitude(long ms, double lat, double lon) {
        double jd = julian(ms);
        double[] eq = toEquatorial(sunLongitude(jd), 0, jd);
        return altitude(eq[0], eq[1], jd, lat, lon);
    }

    /** Topocentric altitude of the moon's center, degrees (approx.). */
    public static double moonAltitude(long ms, double lat, double lon) {
        double jd = julian(ms);
        double[] m = moonEcliptic(jd);
        double[] eq = toEquatorial(m[0], m[1], jd);
        double alt = altitude(eq[0], eq[1], jd, lat, lon);
        return alt - m[2] * cosd(alt); // parallax
    }

    public static final class MoonPhase {
        /** Illuminated fraction 0..1. */
        public double fraction;
        public boolean waxing;
        /** Days since new moon (0..29.5). */
        public double ageDays;
        /** Hebrew name of the phase. */
        public String name;
    }

    public static MoonPhase moonPhase(long ms) {
        double jd = julian(ms);
        double[] m = moonEcliptic(jd);
        double sunLon = sunLongitude(jd);
        double elong = norm360(m[0] - sunLon);
        double cosPsi = cosd(m[1]) * cosd(elong);
        MoonPhase p = new MoonPhase();
        p.fraction = (1 - cosPsi) / 2.0;
        p.waxing = elong < 180;
        p.ageDays = elong / 360.0 * SYNODIC_MONTH;
        p.name = phaseName(elong);
        return p;
    }

    private static String phaseName(double elong) {
        if (elong < 10 || elong >= 350) return "מולד הירח";
        if (elong < 80) return "סהר מתמלא";
        if (elong < 100) return "רבע ראשון";
        if (elong < 170) return "ירח מתמלא";
        if (elong < 190) return "ירח מלא";
        if (elong < 260) return "ירח מתמעט";
        if (elong < 280) return "רבע אחרון";
        return "סהר מתמעט";
    }

    public static final class SunDay {
        public long dayStart, dayEnd;
        /** -1 when the event does not happen on this day. */
        public long sunrise = -1, sunset = -1;
        public boolean polarDay, polarNight;
        public double maxAlt = -90, minAlt = 90;
    }

    /** Local calendar day [00:00, next 00:00) that contains {@code ms}. */
    public static long[] localDay(long ms, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(ms);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        long start = c.getTimeInMillis();
        c.add(Calendar.DAY_OF_MONTH, 1);
        return new long[]{start, c.getTimeInMillis()};
    }

    /** Sunrise/sunset for the local day that contains {@code ms}. */
    public static SunDay sunDay(long ms, double lat, double lon, TimeZone tz) {
        long[] d = localDay(ms, tz);
        SunDay r = new SunDay();
        r.dayStart = d[0];
        r.dayEnd = d[1];
        final long step = 10 * 60 * 1000L;
        long prevT = r.dayStart;
        double prev = sunAltitude(prevT, lat, lon) - SUN_H0;
        r.maxAlt = r.minAlt = prev + SUN_H0;
        for (long t = r.dayStart + step; t <= r.dayEnd; t += step) {
            double cur = sunAltitude(t, lat, lon) - SUN_H0;
            r.maxAlt = Math.max(r.maxAlt, cur + SUN_H0);
            r.minAlt = Math.min(r.minAlt, cur + SUN_H0);
            if (prev < 0 && cur >= 0 && r.sunrise < 0) {
                r.sunrise = refine(prevT, t, lat, lon, true);
            } else if (prev >= 0 && cur < 0 && r.sunset < 0) {
                r.sunset = refine(prevT, t, lat, lon, false);
            }
            prev = cur;
            prevT = t;
        }
        if (r.sunrise < 0 && r.sunset < 0) {
            if (r.maxAlt > SUN_H0) r.polarDay = true; else r.polarNight = true;
        }
        return r;
    }

    private static long refine(long a, long b, double lat, double lon, boolean rising) {
        for (int i = 0; i < 25 && b - a > 1000; i++) {
            long m = (a + b) / 2;
            boolean above = sunAltitude(m, lat, lon) >= SUN_H0;
            if (above == rising) b = m; else a = m;
        }
        return (a + b) / 2;
    }
}
