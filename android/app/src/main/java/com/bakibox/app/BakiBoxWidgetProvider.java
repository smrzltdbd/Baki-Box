package com.bakibox.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.RemoteViews;

public class BakiBoxWidgetProvider extends AppWidgetProvider {
    private static final String PREFS = "bakibox_widget_state";

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        SharedPreferences state = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String activeProfile = readText(state, "activeProfile", "bakiDei");
        for (int widgetId : appWidgetIds) {
            RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.bakibox_widget);
            views.setTextViewText(R.id.widget_baki_nei_balance, readText(state, "baki_nei", "৳0"));
            views.setTextViewText(R.id.widget_baki_nei_status, readText(state, "bakiNeiStatus", "No outstanding baki"));
            views.setTextViewText(R.id.widget_baki_dei_balance, readText(state, "baki_dei", "৳0"));
            views.setTextViewText(R.id.widget_baki_dei_status, readText(state, "bakiDeiStatus", "Incoming Baki · payments to repay"));
            views.setTextViewText(R.id.widget_savings_balance, readText(state, "savings", "৳0"));
            views.setTextViewText(R.id.widget_savings_status, readText(state, "savingsStatus", "Savings plan not set"));
            views.setTextViewText(R.id.widget_latest, readText(state, "latestTransaction", "Latest transaction · —"));
            views.setTextViewText(R.id.widget_updated, readText(state, "updatedSummary", "Updated just now"));

            boolean neiActive = "bakiNei".equals(activeProfile);
            boolean savingsActive = "savings".equals(activeProfile);
            boolean deiActive = !neiActive && !savingsActive;
            views.setViewVisibility(R.id.widget_baki_nei_active, neiActive ? View.VISIBLE : View.GONE);
            views.setViewVisibility(R.id.widget_baki_dei_active, deiActive ? View.VISIBLE : View.GONE);
            views.setViewVisibility(R.id.widget_savings_active, savingsActive ? View.VISIBLE : View.GONE);
            String activeBadge = readText(state, "activeBadge", "ACTIVE");
            views.setTextViewText(R.id.widget_baki_nei_active, activeBadge);
            views.setTextViewText(R.id.widget_baki_dei_active, activeBadge);
            views.setTextViewText(R.id.widget_savings_active, activeBadge);

            Intent launch = new Intent(context, MainActivity.class);
            PendingIntent pending = PendingIntent.getActivity(context, 0, launch,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            views.setOnClickPendingIntent(R.id.widget_root, pending);
            manager.updateAppWidget(widgetId, views);
        }
    }

    private static String readText(SharedPreferences state, String key, String fallback) {
        try {
            String value = state.getString(key, null);
            return value == null || value.isEmpty() ? fallback : value;
        } catch (ClassCastException ignored) {
            return fallback;
        }
    }

    public static void refresh(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        ComponentName provider = new ComponentName(context, BakiBoxWidgetProvider.class);
        int[] ids = manager.getAppWidgetIds(provider);
        if (ids.length > 0) new BakiBoxWidgetProvider().onUpdate(context, manager, ids);
    }
}
