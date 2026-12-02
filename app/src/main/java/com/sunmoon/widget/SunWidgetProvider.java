package com.sunmoon.widget;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.widget.RemoteViews;

public class SunWidgetProvider extends AppWidgetProvider {

    static final String ACTION_TICK = "com.sunmoon.widget.TICK";
    private static final long INTERVAL = 15 * 60 * 1000L;

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String a = intent.getAction();
        if (ACTION_TICK.equals(a)
                || Intent.ACTION_TIME_CHANGED.equals(a)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(a)
                || Intent.ACTION_BOOT_COMPLETED.equals(a)) {
            updateAll(context);
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) updateWidget(context, mgr, id);
        schedule(context);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager mgr, int id, Bundle opts) {
        updateWidget(context, mgr, id);
    }

    @Override
    public void onEnabled(Context context) {
        schedule(context);
    }

    @Override
    public void onDisabled(Context context) {
        AlarmManager am = context.getSystemService(AlarmManager.class);
        if (am != null) am.cancel(tickIntent(context));
    }

    public static void updateAll(Context context) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(context);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(context, SunWidgetProvider.class));
        for (int id : ids) updateWidget(context, mgr, id);
        if (ids.length > 0) schedule(context);
    }

    static void updateWidget(Context context, AppWidgetManager mgr, int id) {
        Bundle o = mgr.getAppWidgetOptions(id);
        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        boolean portrait = dm.heightPixels >= dm.widthPixels;
        int wDp = o.getInt(portrait ? AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH : AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 250);
        int hDp = o.getInt(portrait ? AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT : AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110);
        if (wDp <= 0) wDp = 250;
        if (hDp <= 0) hDp = 110;

        // render at screen density, but keep the bitmap small enough for RemoteViews
        float scale = dm.density;
        float maxPixels = 520_000f;
        if (wDp * hDp * scale * scale > maxPixels) {
            scale = (float) Math.sqrt(maxPixels / (wDp * hDp));
        }
        int w = Math.max(120, Math.round(wDp * scale));
        int h = Math.max(60, Math.round(hDp * scale));

        Bitmap bmp = WidgetRenderer.render(w, h, Prefs.load(context), System.currentTimeMillis());

        RemoteViews rv = new RemoteViews(context.getPackageName(), R.layout.widget);
        rv.setImageViewBitmap(R.id.widget_image, bmp);

        Intent open = new Intent(context, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(context, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.widget_image, pi);

        mgr.updateAppWidget(id, rv);
    }

    private static PendingIntent tickIntent(Context context) {
        Intent i = new Intent(context, SunWidgetProvider.class).setAction(ACTION_TICK);
        return PendingIntent.getBroadcast(context, 1, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Refresh every ~15 minutes without waking the device. */
    static void schedule(Context context) {
        AlarmManager am = context.getSystemService(AlarmManager.class);
        if (am == null) return;
        am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME,
                SystemClock.elapsedRealtime() + INTERVAL, INTERVAL, tickIntent(context));
    }
}
