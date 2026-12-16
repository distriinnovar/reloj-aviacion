package com.distriinnovar.relojaviacion;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.RemoteViews;

/**
 * Widget de pantalla de inicio. La hora la mueven los TextClock del layout.
 * El clima se baja al instalar el widget y después cada hora (updatePeriodMillis).
 */
public class ClockWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        render(context, manager, ids);
        final Context app = context.getApplicationContext();
        final PendingResult pending = goAsync();
        new Thread(() -> {
            try {
                Weather.tryLastKnown(app);
                Weather.refresh(app);
                render(app, manager, ids);
            } finally {
                pending.finish();
            }
        }).start();
    }

    static void render(Context context, AppWidgetManager manager, int[] ids) {
        SharedPreferences p = Weather.prefs(context);
        Intent open = new Intent(context, MainActivity.class);
        PendingIntent tap = PendingIntent.getActivity(context, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        for (int id : ids) {
            RemoteViews v = new RemoteViews(context.getPackageName(), R.layout.widget_clock);
            v.setOnClickPendingIntent(R.id.root, tap);
            if (!Weather.hasLocation(context)) {
                v.setTextViewText(R.id.wx_temp, "Clima");
                v.setTextViewText(R.id.wx_wind, "Abrí la app");
                v.setTextViewText(R.id.wx_place, "para la ubicación");
            } else if (!p.contains("temp")) {
                v.setTextViewText(R.id.wx_temp, "--°");
                v.setTextViewText(R.id.wx_wind, "Cargando clima");
                v.setTextViewText(R.id.wx_place, Weather.city(context));
            } else {
                v.setTextViewText(R.id.wx_temp, p.getString("temp", "") + " " + p.getString("cond", ""));
                v.setTextViewText(R.id.wx_wind, p.getString("wind", ""));
                v.setTextViewText(R.id.wx_place, Weather.city(context));
            }
            manager.updateAppWidget(id, v);
        }
    }

    /** Pide a todos los widgets que se actualicen (bajan el clima de nuevo). */
    static void updateAll(Context context) {
        AppWidgetManager m = AppWidgetManager.getInstance(context);
        int[] ids = m.getAppWidgetIds(new ComponentName(context, ClockWidget.class));
        if (ids == null || ids.length == 0) return;
        Intent i = new Intent(context, ClockWidget.class)
                .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
        context.sendBroadcast(i);
    }
}
