package com.bakibox.app;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class BakiBoxLoanAlarmReceiver extends BroadcastReceiver {
    static final String ACTION_REMINDER = "com.bakibox.app.ACTION_FINANCE_REMINDER";
    private static final String PREFS = "bakibox_finance_alarms";
    private static final String ITEMS = "scheduled_items";
    private static final String CHANNEL_ID = "bakibox-finance-reminders";
    private static final int ALARM_REQUEST = 762401;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION_REMINDER.equals(intent.getAction())) return;
        int id = intent.getIntExtra("reminderId", 0);
        String title = intent.getStringExtra("title");
        String body = intent.getStringExtra("body");
        if (id != 0) postNotification(context, id, title, body);
        removeFired(context, id);
        scheduleNext(context);
    }

    static synchronized boolean replaceSchedule(Context context, String scheduleId, JSONArray newItems) throws JSONException {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONArray old = readItems(prefs);
        JSONArray merged = new JSONArray();
        for (int i = 0; i < old.length(); i++) {
            JSONObject item = old.optJSONObject(i);
            if (item != null && !scheduleId.equals(item.optString("scheduleId"))) merged.put(item);
        }
        if (newItems != null) {
            for (int i = 0; i < newItems.length(); i++) {
                JSONObject input = newItems.optJSONObject(i);
                if (input == null) continue;
                JSONObject item = new JSONObject();
                item.put("scheduleId", scheduleId);
                item.put("id", input.optInt("id", 0));
                item.put("at", input.optLong("at", 0L));
                item.put("title", input.optString("title", "BakiBox reminder"));
                item.put("body", input.optString("body", "A scheduled reminder is ready."));
                if (item.optInt("id") != 0 && item.optLong("at") > 0) merged.put(item);
            }
        }
        prefs.edit().putString(ITEMS, merged.toString()).apply();
        cancelNext(context);
        scheduleNext(context);
        return canUseExactAlarms(context);
    }

    static synchronized void restoreAfterBoot(Context context) {
        scheduleNext(context);
    }

    static synchronized void clearAll(Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(ITEMS, "[]").apply();
        cancelNext(context);
    }

    private static JSONArray readItems(SharedPreferences prefs) {
        try { return new JSONArray(prefs.getString(ITEMS, "[]")); }
        catch (Exception ignored) { return new JSONArray(); }
    }

    private static boolean canUseExactAlarms(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true;
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        return manager != null && manager.canScheduleExactAlarms();
    }

    private static PendingIntent pendingAlarm(Context context, JSONObject item) {
        Intent alarm = new Intent(context, BakiBoxLoanAlarmReceiver.class).setAction(ACTION_REMINDER);
        alarm.putExtra("reminderId", item.optInt("id"));
        alarm.putExtra("title", item.optString("title", "BakiBox reminder"));
        alarm.putExtra("body", item.optString("body", "A scheduled reminder is ready."));
        return PendingIntent.getBroadcast(context, ALARM_REQUEST, alarm,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void cancelNext(Context context) {
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        Intent alarm = new Intent(context, BakiBoxLoanAlarmReceiver.class).setAction(ACTION_REMINDER);
        PendingIntent pending = PendingIntent.getBroadcast(context, ALARM_REQUEST, alarm,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (manager != null && pending != null) manager.cancel(pending);
        if (pending != null) pending.cancel();
    }

    private static synchronized void scheduleNext(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONArray items = readItems(prefs);
        JSONObject next = null;
        long now = System.currentTimeMillis();
        for (int i = 0; i < items.length(); i++) {
            JSONObject candidate = items.optJSONObject(i);
            if (candidate == null || candidate.optLong("at") <= 0) continue;
            if (candidate.optLong("at") < now - 60_000L) continue;
            if (next == null || candidate.optLong("at") < next.optLong("at")) next = candidate;
        }
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) return;
        if (next == null) { cancelNext(context); return; }
        PendingIntent pending = pendingAlarm(context, next);
        long when = Math.max(now + 1_000L, next.optLong("at"));
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (canUseExactAlarms(context)) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pending);
                else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pending);
            } else {
                manager.set(AlarmManager.RTC_WAKEUP, when, pending);
            }
        } catch (SecurityException exactPermissionRevoked) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pending);
            else manager.set(AlarmManager.RTC_WAKEUP, when, pending);
        }
    }

    private static synchronized void removeFired(Context context, int id) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONArray items = readItems(prefs), remaining = new JSONArray();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item != null && item.optInt("id") != id) remaining.put(item);
        }
        prefs.edit().putString(ITEMS, remaining.toString()).apply();
    }

    private static void postNotification(Context context, int id, String title, String body) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "Loan and savings reminders", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Scheduled BakiBox loan and savings reminders");
            manager.createNotificationChannel(channel);
        }
        Intent launch = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent content = PendingIntent.getActivity(context, id, launch,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder notification = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title == null || title.isEmpty() ? "BakiBox reminder" : title)
                .setContentText(body == null ? "A scheduled reminder is ready." : body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body == null ? "A scheduled reminder is ready." : body))
                .setContentIntent(content)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH);
        try { NotificationManagerCompat.from(context).notify(id, notification.build()); }
        catch (SecurityException ignored) { /* Notification permission can be revoked after scheduling. */ }
    }
}
