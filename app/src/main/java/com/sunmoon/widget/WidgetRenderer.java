package com.sunmoon.widget;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Random;
import java.util.TimeZone;

/** Draws the whole widget into a bitmap. */
public final class WidgetRenderer {

    private WidgetRenderer() {}

    public static Bitmap render(int w, int h, Prefs loc, long now) {
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        TimeZone tz = loc.timeZone();

        Astro.SunDay day = Astro.sunDay(now, loc.lat, loc.lon, tz);
        double sunAlt = Astro.sunAltitude(now, loc.lat, loc.lon);
        boolean night = sunAlt < Astro.SUN_H0;

        float pad = h * 0.07f;
        float horizonY = h * 0.60f;
        float radius = Math.min(w, h) * 0.12f;

        // --- clip to rounded rectangle
        Path clip = new Path();
        clip.addRoundRect(new RectF(0, 0, w, h), radius, radius, Path.Direction.CW);
        c.clipPath(clip);

        // --- sky
        int[] sky = skyColors(sunAlt);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, 0, horizonY, sky[0], sky[1], Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, horizonY, p);
        p.setShader(null);

        // --- stars
        float starAlpha = clamp((float) ((-4 - sunAlt) / 8.0), 0, 1);
        if (starAlpha > 0) {
            Random rnd = new Random(42);
            p.setColor(Color.WHITE);
            for (int i = 0; i < 45; i++) {
                float sx = rnd.nextFloat() * w;
                float sy = rnd.nextFloat() * (horizonY - pad);
                float sr = (0.4f + rnd.nextFloat() * 0.9f) * h / 250f;
                p.setAlpha((int) (starAlpha * (90 + rnd.nextInt(165))));
                c.drawCircle(sx, sy, sr, p);
            }
            p.setAlpha(255);
        }

        // --- ground
        float dayness = clamp((float) ((sunAlt + 6) / 12.0), 0, 1);
        int gTop = lerpColor(0xFF0F1818, 0xFF2B4A3E, dayness);
        int gBot = lerpColor(0xFF070B0B, 0xFF15251E, dayness);
        p.setShader(new LinearGradient(0, horizonY, 0, h, gTop, gBot, Shader.TileMode.CLAMP));
        c.drawRect(0, horizonY, w, h, p);
        p.setShader(null);

        // --- sun path for today (x = time of day, y = altitude)
        final float x0 = pad, x1 = w - pad;
        final float topPad = h * 0.13f;
        final float sAbove = (horizonY - topPad) / (float) Math.max(day.maxAlt, 20);
        final float sBelow = (h - horizonY) * 0.85f / (float) Math.max(-day.minAlt, 20);
        long span = day.dayEnd - day.dayStart;

        Path curve = new Path();
        long step = 10 * 60 * 1000L;
        boolean first = true;
        for (long t = day.dayStart; t <= day.dayEnd; t += step) {
            float x = x0 + (x1 - x0) * (t - day.dayStart) / (float) span;
            float y = altToY(Astro.sunAltitude(t, loc.lat, loc.lon), horizonY, sAbove, sBelow);
            if (first) { curve.moveTo(x, y); first = false; } else curve.lineTo(x, y);
        }
        Paint cp = new Paint(Paint.ANTI_ALIAS_FLAG);
        cp.setStyle(Paint.Style.STROKE);
        cp.setStrokeWidth(Math.max(2f, h / 110f));
        cp.setColor(Color.WHITE);

        c.save();
        c.clipRect(0, 0, w, horizonY);
        cp.setAlpha(150);
        c.drawPath(curve, cp);
        c.restore();

        c.save();
        c.clipRect(0, horizonY, w, h);
        cp.setAlpha(55);
        cp.setPathEffect(new DashPathEffect(new float[]{h / 40f, h / 40f}, 0));
        c.drawPath(curve, cp);
        c.restore();

        // --- horizon line + rise/set ticks
        Paint hp = new Paint(Paint.ANTI_ALIAS_FLAG);
        hp.setColor(0xCCFFFFFF);
        hp.setStrokeWidth(Math.max(1.5f, h / 150f));
        c.drawLine(0, horizonY, w, horizonY, hp);
        hp.setColor(0xFFFFC266);
        float tick = h * 0.018f;
        if (day.sunrise > 0) c.drawCircle(x0 + (x1 - x0) * (day.sunrise - day.dayStart) / (float) span, horizonY, tick, hp);
        if (day.sunset > 0) c.drawCircle(x0 + (x1 - x0) * (day.sunset - day.dayStart) / (float) span, horizonY, tick, hp);

        // --- sun / moon at the current time
        float xNow = x0 + (x1 - x0) * (now - day.dayStart) / (float) span;
        if (!night) {
            float y = Math.max(altToY(sunAlt, horizonY, sAbove, sBelow), topPad * 0.8f);
            drawSun(c, xNow, y, h * 0.075f);
        } else {
            // the sun, faint, under the horizon
            Paint dp = new Paint(Paint.ANTI_ALIAS_FLAG);
            dp.setColor(0x55FFD54A);
            c.drawCircle(xNow, altToY(sunAlt, horizonY, sAbove, sBelow), h * 0.03f, dp);

            Astro.MoonPhase ph = Astro.moonPhase(now);
            double moonAlt = Astro.moonAltitude(now, loc.lat, loc.lon);
            float mr = h * 0.085f;
            float mx, my;
            boolean above = moonAlt > 0;
            if (above) {
                mx = clamp(xNow, mr * 1.3f, w - mr * 1.3f);
                my = Math.max(horizonY - (float) moonAlt * sAbove, topPad + mr * 0.2f);
                my = Math.min(my, horizonY - mr * 1.1f);
            } else {
                mx = pad + mr * 1.4f;
                my = topPad + mr * 0.2f;
            }
            drawMoon(c, mx, my, mr, ph.fraction, ph.waxing, loc.lat < 0, above ? 1f : 0.55f);

            Paint mt = textPaint(h * 0.06f, false);
            mt.setColor(0xE6FFFFFF);
            String label = ph.name + " " + Math.round(ph.fraction * 100) + "%";
            if (!above) label += " · מתחת לאופק";
            float ty = my + mt.getTextSize() * 0.35f;
            float labelW = mt.measureText(label);
            if (mx + mr * 1.5f + labelW < w - pad) {
                mt.setTextAlign(Paint.Align.LEFT);
                c.drawText(label, mx + mr * 1.5f, ty, mt);
            } else {
                mt.setTextAlign(Paint.Align.RIGHT);
                c.drawText(label, mx - mr * 1.5f, ty, mt);
            }
        }

        // --- texts in the ground area
        SimpleDateFormat fmt = new SimpleDateFormat("HH:mm", Locale.US);
        fmt.setTimeZone(tz);

        long nextEvent = -1;
        boolean nextIsSunrise = false;
        Astro.SunDay d = day;
        for (int i = 0; i < 3 && nextEvent < 0; i++) {
            if (d.sunrise > now) { nextEvent = d.sunrise; nextIsSunrise = true; }
            if (d.sunset > now && (nextEvent < 0 || d.sunset < nextEvent)) {
                nextEvent = d.sunset; nextIsSunrise = false;
            }
            d = Astro.sunDay(d.dayEnd + 60_000L, loc.lat, loc.lon, tz);
        }

        float rx = w - pad;
        float ground = h - horizonY;
        float line1 = horizonY + ground * 0.27f;
        float line2 = horizonY + ground * 0.66f;
        float line3 = horizonY + ground * 0.90f;

        Paint small = textPaint(h * 0.068f, false);
        small.setTextAlign(Paint.Align.RIGHT);
        Paint big = textPaint(h * 0.165f, true);
        big.setTextAlign(Paint.Align.RIGHT);

        if (nextEvent > 0) {
            c.drawText(nextIsSunrise ? "הזריחה הבאה" : "השקיעה הבאה", rx, line1, small);
            big.setColor(nextIsSunrise ? 0xFFFFD27A : 0xFFFFA266);
            c.drawText(fmt.format(new Date(nextEvent)), rx, line2, big);
            small.setColor(0xCCFFFFFF);
            c.drawText(countdown(nextEvent - now), rx, line3, small);
        } else {
            c.drawText(day.polarDay ? "השמש לא שוקעת" : "השמש לא זורחת", rx, line1, small);
            c.drawText("—", rx, line2, big);
        }

        Paint name = textPaint(h * 0.068f, true);
        name.setTextAlign(Paint.Align.LEFT);
        Paint info = textPaint(h * 0.064f, false);
        info.setTextAlign(Paint.Align.LEFT);
        info.setColor(0xDDFFFFFF);
        c.drawText(loc.isSet ? loc.name : "הקש להגדרת מיקום", pad, line1, name);
        c.drawText("זריחה " + (day.sunrise > 0 ? fmt.format(new Date(day.sunrise)) : "--:--"), pad, horizonY + ground * 0.56f, info);
        c.drawText("שקיעה " + (day.sunset > 0 ? fmt.format(new Date(day.sunset)) : "--:--"), pad, line3, info);

        return bmp;
    }

    private static String countdown(long ms) {
        long mins = Math.max(0, Math.round(ms / 60000.0));
        long hh = mins / 60, mm = mins % 60;
        if (hh == 0) return "בעוד " + mm + " דקות";
        return "בעוד " + hh + " ש׳ " + mm + " ד׳";
    }

    private static float altToY(double alt, float horizonY, float sAbove, float sBelow) {
        return alt >= 0 ? horizonY - (float) alt * sAbove : horizonY - (float) alt * sBelow;
    }

    private static Paint textPaint(float size, boolean bold) {
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setColor(Color.WHITE);
        t.setTextSize(size);
        t.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        t.setShadowLayer(size * 0.12f, 0, size * 0.05f, 0x99000000);
        return t;
    }

    private static void drawSun(Canvas c, float x, float y, float r) {
        Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
        g.setShader(new RadialGradient(x, y, r * 2.8f,
                new int[]{0x99FFE27A, 0x33FFD54A, 0x00FFD54A}, new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r * 2.8f, g);
        Paint s = new Paint(Paint.ANTI_ALIAS_FLAG);
        s.setShader(new RadialGradient(x - r * 0.3f, y - r * 0.3f, r * 1.3f,
                0xFFFFF4B8, 0xFFFFC628, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, s);
    }

    /**
     * Draws the moon with its current phase. In the northern hemisphere a
     * waxing moon is lit on the right side.
     */
    static void drawMoon(Canvas c, float cx, float cy, float r, double k, boolean waxing,
                         boolean southern, float alpha) {
        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        int ga = (int) (alpha * (40 + 80 * k));
        glow.setShader(new RadialGradient(cx, cy, r * 2.4f,
                new int[]{Color.argb(ga, 230, 235, 255), Color.argb(0, 230, 235, 255)}, null,
                Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r * 2.4f, glow);

        Paint dark = new Paint(Paint.ANTI_ALIAS_FLAG);
        dark.setColor(Color.argb((int) (alpha * 255), 0x2C, 0x33, 0x4D));
        c.drawCircle(cx, cy, r, dark);

        RectF circle = new RectF(cx - r, cy - r, cx + r, cy + r);
        float e = r * (float) Math.abs(1 - 2 * k);
        RectF ell = new RectF(cx - e, cy - r, cx + e, cy + r);
        Path lit = new Path();
        lit.arcTo(circle, -90, 180);           // right half, top -> bottom
        if (k < 0.5) lit.arcTo(ell, 90, -180); // crescent: back up along the right
        else lit.arcTo(ell, 90, 180);          // gibbous: back up along the left
        lit.close();

        boolean litRight = waxing != southern;
        c.save();
        if (!litRight) c.scale(-1, 1, cx, cy);
        Paint lp = new Paint(Paint.ANTI_ALIAS_FLAG);
        lp.setShader(new RadialGradient(cx + r * 0.2f, cy - r * 0.2f, r * 1.4f,
                Color.argb((int) (alpha * 255), 0xFF, 0xFC, 0xEE),
                Color.argb((int) (alpha * 255), 0xD8, 0xD6, 0xC8), Shader.TileMode.CLAMP));
        c.drawPath(lit, lp);
        c.restore();

        // a few craters for texture
        Paint cr = new Paint(Paint.ANTI_ALIAS_FLAG);
        cr.setColor(Color.argb((int) (alpha * 28), 0, 0, 0));
        c.save();
        c.clipPath(lit.isEmpty() ? new Path() : mirrored(lit, cx, cy, !litRight));
        c.drawCircle(cx - r * 0.3f, cy - r * 0.25f, r * 0.2f, cr);
        c.drawCircle(cx + r * 0.25f, cy + r * 0.3f, r * 0.14f, cr);
        c.drawCircle(cx + r * 0.35f, cy - r * 0.35f, r * 0.1f, cr);
        c.restore();
    }

    private static Path mirrored(Path src, float cx, float cy, boolean mirror) {
        if (!mirror) return src;
        Path out = new Path();
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setScale(-1, 1, cx, cy);
        src.transform(m, out);
        return out;
    }

    /** {top, bottom} sky colors by sun altitude. */
    private static int[] skyColors(double alt) {
        double[] a = {-14, -6, -1, 4, 12};
        int[] top = {0xFF050818, 0xFF141C45, 0xFF2D3E7A, 0xFF3F78C2, 0xFF2C7FD6};
        int[] bot = {0xFF121A3C, 0xFF3A2F62, 0xFFE07A55, 0xFFF6B873, 0xFFAEDCFF};
        if (alt <= a[0]) return new int[]{top[0], bot[0]};
        for (int i = 1; i < a.length; i++) {
            if (alt <= a[i]) {
                float t = (float) ((alt - a[i - 1]) / (a[i] - a[i - 1]));
                return new int[]{lerpColor(top[i - 1], top[i], t), lerpColor(bot[i - 1], bot[i], t)};
            }
        }
        return new int[]{top[a.length - 1], bot[a.length - 1]};
    }

    private static int lerpColor(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return Color.rgb((int) (ar + (br - ar) * t), (int) (ag + (bg - ag) * t), (int) (ab + (bb - ab) * t));
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
