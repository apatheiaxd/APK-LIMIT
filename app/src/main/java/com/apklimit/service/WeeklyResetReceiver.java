package com.apklimit.service;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.apklimit.core.AppLimitStore;

public class WeeklyResetReceiver extends BroadcastReceiver {
    private static final String ACTION_RESET = "com.apklimit.WEEKLY_RESET";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        boolean clockChanged = Intent.ACTION_TIME_CHANGED.equals(action)
            || Intent.ACTION_TIMEZONE_CHANGED.equals(action)
            || Intent.ACTION_DATE_CHANGED.equals(action);
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)) {
            AppLimitStore.markWaitingCyclesLeftAfterReboot(context);
        }

        if (clockChanged) {
            AppLimitStore.recalculateNextReset(context);
        }
        boolean reset = AppLimitStore.ensureWeeklyReset(context);
        if (reset) {
            Intent completed = new Intent("com.apklimit.WEEKLY_RESET_COMPLETED");
            completed.setPackage(context.getPackageName());
            context.sendBroadcast(completed);
        }
        scheduleNext(context);
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            AppMonitorService.resumeIfEnabled(context);
        }
    }

    public static void scheduleNext(Context context) {
        AlarmManager alarm = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarm == null) return;
        Intent i = new Intent(context, WeeklyResetReceiver.class);
        i.setAction(ACTION_RESET);
        PendingIntent pi = PendingIntent.getBroadcast(context, 31, i,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        long trigger = AppLimitStore.getNextResetMs(context);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi);
        } else {
            alarm.set(AlarmManager.RTC_WAKEUP, trigger, pi);
        }
    }
}
