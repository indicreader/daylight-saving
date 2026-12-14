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

    private static void updateOne(Context context, AppWidgetManager mgr, int appWidgetId) {
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean use12h = sp.getBoolean("use12h", false);

        Calendar ist = Calendar.getInstance(TimeZone.getTimeZone("GMT+05:30"));
        int month = ist.get(Calendar.MONTH) + 1;
        boolean dstOn = (month >= 4 && month <= 9);

        String dstTz = dstOn ? "GMT+06:30" : "GMT+05:30";
        String badge = dstOn ? "DST ON (+60m)" : "DST OFF (IST)";
        String fmt = use12h ? "hh:mm a" : "HH:mm";

        RemoteViews rv = new RemoteViews(context.getPackageName(), R.layout.widget_dst);
        rv.setString(R.id.widget_clock, "setTimeZone", dstTz);
        rv.setCharSequence(R.id.widget_clock, "setFormat12Hour", fmt);
        rv.setCharSequence(R.id.widget_clock, "setFormat24Hour", fmt);
        rv.setCharSequence(R.id.widget_ist, "setFormat12Hour", fmt);
        rv.setCharSequence(R.id.widget_ist, "setFormat24Hour", fmt);
        rv.setTextViewText(R.id.widget_badge, badge);
        rv.setTextColor(R.id.widget_badge, dstOn ? 0xFFF59E0B : 0xFF38BDF8);

        Intent open = new Intent(context, MainActivity.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent pi = PendingIntent.getActivity(context, 0, open, flags);
        rv.setOnClickPendingIntent(R.id.widget_root, pi);

        mgr.updateAppWidget(appWidgetId, rv);
    }
}
