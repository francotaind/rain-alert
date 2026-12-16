package com.sca.rainalert;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;

import java.text.DateFormat;
import java.util.Date;

/** Shared logic: scheduling, one rain check, and the notification. */
final class RainChecker {
    static final int JOB_ID = 1001;
    static final String CHANNEL_ID = "rain_alerts";

    /** Runs a check every 15 minutes (Android's minimum for periodic jobs). */
    static void schedule(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(c, RainCheckJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(15 * 60 * 1000L)
                .setPersisted(true)
                .build();
        js.schedule(job);
    }

    static void cancel(Context c) {
        c.getSystemService(JobScheduler.class).cancel(JOB_ID);
    }

    /** Blocking; call off the main thread. Returns a status line for the UI. */
    static String runCheck(Context c, boolean fromUser) {
        Prefs prefs = new Prefs(c);
        refreshLocation(c, prefs);
        if (!prefs.hasLocation()) {
            String s = "No location yet. Open the app and tap \"Use my location\".";
            prefs.setLastStatus(s);
            return s;
        }
        String time = DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date());
        try {
            WeatherClient.Result r = WeatherClient.check(prefs.lat(), prefs.lon(), prefs.threshold());
            if (r.rainWithinHour && !r.rainingNow) {
                if (!prefs.alerted()) {
                    notifyRain(c, r);
                    prefs.setAlerted(true);
                }
            } else if (!r.rainWithinHour && !r.rainingNow) {
                // Dry again: arm the alert for the next rain event.
                prefs.setAlerted(false);
            }
            String s = time + ": " + r.summary;
            prefs.setLastStatus(s);
            return s;
        } catch (Exception e) {
            String s = time + ": check failed (" + e.getMessage() + ")";
            prefs.setLastStatus(s);
            return s;
        }
    }

    /** Uses the phone's last known position when location permission is granted. */
    static void refreshLocation(Context c, Prefs prefs) {
        if (c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) return;
        LocationManager lm = c.getSystemService(LocationManager.class);
        Location best = null;
        try {
            for (String p : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
        } catch (SecurityException ignored) {
        }
        if (best != null) prefs.setLocation(best.getLatitude(), best.getLongitude());
    }

    static void createChannel(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Rain alerts",
                NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("Warns you when rain is expected within the next hour");
        c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }

    private static void notifyRain(Context c, WeatherClient.Result r) {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        createChannel(c);
        PendingIntent open = PendingIntent.getActivity(c, 0,
                new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, CHANNEL_ID)
                : new Notification.Builder(c).setPriority(Notification.PRIORITY_HIGH);
        Notification n = b
                .setSmallIcon(c.getApplicationInfo().icon)
                .setContentTitle("Rain within the hour")
                .setContentText(r.summary)
                .setStyle(new Notification.BigTextStyle().bigText(r.summary + " Grab an umbrella!"))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build();
        c.getSystemService(NotificationManager.class).notify(1, n);
    }

    private RainChecker() {}
}
