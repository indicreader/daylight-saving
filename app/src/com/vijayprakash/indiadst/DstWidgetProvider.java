package com.vijayprakash.indiadst;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.widget.RemoteViews;
import java.util.Calendar;
import java.util.TimeZone;

public class DstWidgetProvider extends AppWidgetProvider {
    public static final String PREFS = "india_dst_prefs";

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int id : appWidgetIds) {
            updateOne(context, appWidgetManager, id);
        }
    }

    public static void updateAll(Context context) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(context);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(context, DstWidgetProvider.class));
        for (int id : ids) {
            updateOne(context, mgr, id);
        }
    }

    private static final double UJJAIN_LON = 75.7849;
    private static final double IST_LON = 82.5;

    private static void updateOne(Context context, AppWidgetManager mgr, int appWidgetId) {
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean use12h = sp.getBoolean("use12h", false);
        String stateName = sp.getString("stateName", "Rajasthan");
        double latDeg = sp.getFloat("lat", 26.9124f);
        double lonDeg = sp.getFloat("lon", 75.7873f);

        // Standalone Ujjain Madhya Rekha + Vedic Dinamana + Modern EoT calculation
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata"));
        int dayOfYear = cal.get(Calendar.DAY_OF_YEAR);
        double b = (2.0 * Math.PI / 365.0) * (dayOfYear - 81);
        double eotMin = 9.87 * Math.sin(2.0 * b) - 7.53 * Math.cos(b) - 1.5 * Math.sin(b);
        double ujjainDeltaMin = (lonDeg - UJJAIN_LON) * 4.0;
        double ujjainVsIstMin = (UJJAIN_LON - IST_LON) * 4.0;
        int solarMin = (int) Math.round(ujjainVsIstMin + ujjainDeltaMin + eotMin);

        double decl = (23.44 * Math.PI / 180.0) * Math.sin(b);
        double lat = latDeg * Math.PI / 180.0;
        double cosHa = Math.max(-1.0, Math.min(1.0, (-0.01454 - Math.sin(lat) * Math.sin(decl)) / (Math.cos(lat) * Math.cos(decl))));
        double dayHours = (2.0 * Math.acos(cosHa) * 180.0 / Math.PI) / 15.0;
        double dinamanaGhati = dayHours * 2.5;
        boolean summerOn = dinamanaGhati > 30.0;
        int offsetMin = solarMin + (summerOn ? 60 : 0);

        int totalUtcMin = 330 + offsetMin;
        String sign = totalUtcMin >= 0 ? "+" : "-";
        int absMin = Math.abs(totalUtcMin);
        String dstTz = String.format("GMT%s%02d:%02d", sign, absMin / 60, absMin % 60);
        String offSign = offsetMin >= 0 ? "+" : "";
        String badge = stateName + " (" + offSign + offsetMin + "m)";
        String fmt = use12h ? "hh:mm a" : "HH:mm";

        RemoteViews rv = new RemoteViews(context.getPackageName(), R.layout.widget_dst);
        rv.setString(R.id.widget_clock, "setTimeZone", dstTz);
        rv.setCharSequence(R.id.widget_clock, "setFormat12Hour", fmt);
        rv.setCharSequence(R.id.widget_clock, "setFormat24Hour", fmt);
        rv.setCharSequence(R.id.widget_ist, "setFormat12Hour", fmt);
        rv.setCharSequence(R.id.widget_ist, "setFormat24Hour", fmt);
        rv.setTextViewText(R.id.widget_badge, badge);
        rv.setTextColor(R.id.widget_badge, summerOn ? 0xFFF59E0B : 0xFF38BDF8);

        Intent open = new Intent(context, MainActivity.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent pi = PendingIntent.getActivity(context, 0, open, flags);
        rv.setOnClickPendingIntent(R.id.widget_root, pi);

        mgr.updateAppWidget(appWidgetId, rv);
    }
}
