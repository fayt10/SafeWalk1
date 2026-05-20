package com.example.safewalk_;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;

import androidx.core.app.NotificationCompat;

/**
 * NotificationHelper
 *
 * Posts "My Activity" notifications to the user's notification drawer
 * so every key walk event is visible at a glance.
 *
 * Channel: MY_ACTIVITY_CHANNEL  (silent, non-intrusive)
 * Channel: ALERT_CHANNEL        (high-importance for panic / stopped / deviation)
 */
public class NotificationHelper {

    // ── Channel IDs ───────────────────────────────────────────────────────────
    public static final String CHANNEL_ACTIVITY = "MY_ACTIVITY_CHANNEL";
    public static final String CHANNEL_ALERTS   = "ALERT_CHANNEL";

    // ── Notification IDs ──────────────────────────────────────────────────────
    public static final int NOTIF_WALK_STARTED  = 1001;
    public static final int NOTIF_WALK_ENDED    = 1002;
    public static final int NOTIF_CHECKIN_OK    = 1003;
    public static final int NOTIF_PANIC         = 2001;
    public static final int NOTIF_STOPPED       = 2002;
    public static final int NOTIF_DEVIATION     = 2003;

    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Call once (e.g. in onCreate) to register both notification channels.
     * Safe to call multiple times — Android ignores duplicate registrations.
     */
    public static void createChannels(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;

        NotificationManager nm =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        // My Activity channel — low importance, no sound
        NotificationChannel activityCh = new NotificationChannel(
                CHANNEL_ACTIVITY,
                "My Activity",
                NotificationManager.IMPORTANCE_LOW);
        activityCh.setDescription("Records walk events in your activity history.");
        activityCh.setShowBadge(true);
        nm.createNotificationChannel(activityCh);

        // Alerts channel — high importance, default sound
        NotificationChannel alertCh = new NotificationChannel(
                CHANNEL_ALERTS,
                "Safety Alerts",
                NotificationManager.IMPORTANCE_HIGH);
        alertCh.setDescription("Panic, stopped movement, and deviation alerts.");
        alertCh.setShowBadge(true);
        nm.createNotificationChannel(alertCh);
    }

    // ── Walk Started ──────────────────────────────────────────────────────────
    /**
     * Shows: "Walk Started — Heading to <destination>"
     */
    public static void notifyWalkStarted(Context ctx, String destination, String eta) {
        post(ctx,
                CHANNEL_ACTIVITY,
                NOTIF_WALK_STARTED,
                "🚶 Walk Started",
                "Heading to " + destination + " · ETA " + eta);
    }

    // ── Walk Ended ────────────────────────────────────────────────────────────
    /**
     * Shows: "Walk Ended — Arrived at <destination> · <distance> · <duration>"
     */
    public static void notifyWalkEnded(Context ctx, String destination,
                                       float distanceMeters, int elapsedSeconds) {
        String dist = distanceMeters < 1000
                ? String.format("%.0f m", distanceMeters)
                : String.format("%.2f km", distanceMeters / 1000f);

        int mins = elapsedSeconds / 60;
        String duration = mins < 60
                ? mins + " min"
                : String.format("%dh %02dm", mins / 60, mins % 60);

        post(ctx,
                CHANNEL_ACTIVITY,
                NOTIF_WALK_ENDED,
                "✅ Walk Ended",
                "Arrived at " + destination + " · " + dist + " · " + duration);
    }

    // ── Check-In Confirmed ────────────────────────────────────────────────────
    /**
     * Shows a brief "I'm Safe" confirmation notification.
     * Uses a rolling notification ID so every check-in is recorded separately.
     */
    public static void notifyCheckinSafe(Context ctx) {
        // Use current time as unique ID so history builds up
        int id = NOTIF_CHECKIN_OK + (int) (System.currentTimeMillis() / 1000 % 10000);
        post(ctx,
                CHANNEL_ACTIVITY,
                id,
                "✓ Check-In Confirmed",
                "You confirmed you're safe.");
    }

    // ── Panic Alert ───────────────────────────────────────────────────────────
    public static void notifyPanic(Context ctx, String userName) {
        postHighPriority(ctx,
                CHANNEL_ALERTS,
                NOTIF_PANIC,
                "🚨 Panic Alert Sent",
                "Emergency alert dispatched to all guardians for " + userName + ".");
    }

    // ── Stopped Movement ──────────────────────────────────────────────────────
    public static void notifyStopped(Context ctx, String userName) {
        postHighPriority(ctx,
                CHANNEL_ALERTS,
                NOTIF_STOPPED,
                "⚠ No Movement Detected",
                userName + " hasn't moved in 5 minutes. Guardians notified.");
    }

    // ── Route Deviation ───────────────────────────────────────────────────────
    public static void notifyDeviation(Context ctx, String userName) {
        postHighPriority(ctx,
                CHANNEL_ALERTS,
                NOTIF_DEVIATION,
                "📍 Route Deviation Detected",
                "Possible route deviation for " + userName + ". Guardians notified.");
    }

    // ── Internal helpers ──────────────────────────────────────────────────────

    private static void post(Context ctx, String channelId, int id,
                             String title, String body) {
        NotificationManager nm =
                (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        Notification n = new NotificationCompat.Builder(ctx, channelId)
                .setSmallIcon(R.drawable.ic_launcher_foreground) // replace with your own icon
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setWhen(System.currentTimeMillis())
                .setShowWhen(true)
                .build();

        nm.notify(id, n);
    }

    private static void postHighPriority(Context ctx, String channelId, int id,
                                         String title, String body) {
        NotificationManager nm =
                (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        Notification n = new NotificationCompat.Builder(ctx, channelId)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setWhen(System.currentTimeMillis())
                .setShowWhen(true)
                .build();

        nm.notify(id, n);
    }
}