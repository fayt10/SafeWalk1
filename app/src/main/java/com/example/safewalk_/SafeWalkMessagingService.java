package com.example.safewalk_;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

public class SafeWalkMessagingService extends FirebaseMessagingService {

    private static final String TAG        = "FCM";
    private static final String CHANNEL_ID = "SAFEWALK_ALERTS";

    @Override
    public void onNewToken(String token) {
        super.onNewToken(token);
        Log.d(TAG, "New FCM token: " + token);
        TokenRepository.saveToken(this, token);
    }

    @Override
    public void onMessageReceived(RemoteMessage remoteMessage) {
        super.onMessageReceived(remoteMessage);

        Map<String, String> data = remoteMessage.getData();

        if (!data.isEmpty()) {
            handleDataPayload(data);
            return;
        }

        if (remoteMessage.getNotification() != null) {
            String title = remoteMessage.getNotification().getTitle();
            String body  = remoteMessage.getNotification().getBody();
            showBasicNotification(title != null ? title : "SafeWalk Alert", body != null ? body : "");
        }
    }

    private void handleDataPayload(Map<String, String> data) {
        String type        = data.getOrDefault("type",        "ALERT");
        String walkerName  = data.getOrDefault("walkerName",  "Your contact");
        String latStr      = data.getOrDefault("lat",         "");
        String lngStr      = data.getOrDefault("lng",         "");
        String destination = data.getOrDefault("destination", "");

        double lat = parseDouble(latStr);
        double lng = parseDouble(lngStr);

        String title = data.getOrDefault("title", buildTitle(type, walkerName));
        String body  = data.getOrDefault("body",  buildBody(type, walkerName, destination, lat, lng));

        showRichNotification(title, body, type, walkerName, lat, lng, destination);
    }

    private void showRichNotification(String title, String body,
                                      String type, String walkerName,
                                      double lat, double lng, String destination) {

        NotificationManager manager =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        ensureChannel(manager);

        Intent tapIntent = new Intent(this, SosAlertActivity.class);
        tapIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        tapIntent.putExtra(SosAlertActivity.EXTRA_TYPE,        type);
        tapIntent.putExtra(SosAlertActivity.EXTRA_WALKER_NAME, walkerName);
        tapIntent.putExtra(SosAlertActivity.EXTRA_LAT,         lat);
        tapIntent.putExtra(SosAlertActivity.EXTRA_LNG,         lng);
        tapIntent.putExtra(SosAlertActivity.EXTRA_DESTINATION, destination);

        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT
                | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                ? PendingIntent.FLAG_IMMUTABLE : 0);

        PendingIntent pendingIntent =
                PendingIntent.getActivity(this, notifId(type), tapIntent, piFlags);

        boolean isCritical = "SOS".equals(type) || "PANIC".equals(type);

        int priority = isCritical
                ? NotificationCompat.PRIORITY_MAX
                : NotificationCompat.PRIORITY_HIGH;

        NotificationCompat.Builder builder =
                new NotificationCompat.Builder(this, CHANNEL_ID)
                        .setContentTitle(title)
                        .setContentText(body)
                        .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                        .setSmallIcon(R.mipmap.ic_launcher)
                        .setPriority(priority)
                        .setDefaults(NotificationCompat.DEFAULT_ALL)
                        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                        .setAutoCancel(true)
                        .setContentIntent(pendingIntent);

        if (isCritical) {
            builder.setVibrate(new long[]{0, 500, 200, 500, 200, 500});

            Intent fullScreenIntent = new Intent(this, SosAlertActivity.class);
            PendingIntent fullScreenPendingIntent =
                    PendingIntent.getActivity(this, 0, fullScreenIntent, PendingIntent.FLAG_IMMUTABLE);

            builder.setFullScreenIntent(fullScreenPendingIntent, true);
        }

        manager.notify(notifId(type), builder.build());
    }

    private void showBasicNotification(String title, String body) {
        NotificationManager manager =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        ensureChannel(manager);

        NotificationCompat.Builder builder =
                new NotificationCompat.Builder(this, CHANNEL_ID)
                        .setContentTitle(title)
                        .setContentText(body)
                        .setSmallIcon(R.mipmap.ic_launcher)
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setDefaults(NotificationCompat.DEFAULT_ALL)
                        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                        .setAutoCancel(true);

        manager.notify(0, builder.build());
    }

    private void ensureChannel(NotificationManager manager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID,
                        "SafeWalk Alerts",
                        NotificationManager.IMPORTANCE_HIGH
                );

                channel.setDescription("Real-time safety alerts from SafeWalk");
                channel.enableVibration(true);
                channel.enableLights(true);
                channel.setLockscreenVisibility(NotificationCompat.VISIBILITY_PUBLIC);

                manager.createNotificationChannel(channel);
            }
        }
    }

    private String buildTitle(String type, String walkerName) {
        switch (type) {
            case "SOS":       return "🆘 SOS — " + walkerName + " needs help!";
            case "PANIC":     return "🚨 PANIC — " + walkerName + " needs help NOW!";
            case "OVERDUE":   return "⏰ Overdue — " + walkerName;
            case "DEVIATION": return "⚠️ Route Deviation — " + walkerName;
            case "STOPPED":   return "⚠️ Stopped Moving — " + walkerName;
            case "ARRIVED":   return "✅ Safe Arrival — " + walkerName;
            default:          return "SafeWalk Alert — " + walkerName;
        }
    }

    private String buildBody(String type, String walkerName,
                             String destination, double lat, double lng) {
        boolean hasLocation = lat != 0 || lng != 0;
        String mapsLink = hasLocation
                ? "https://maps.google.com/?q=" + lat + "," + lng
                : null;

        switch (type) {
            case "SOS":
            case "PANIC":
                return walkerName + " triggered an emergency alert."
                        + (mapsLink != null ? "\nTap to see location." : "");
            case "OVERDUE":
                return walkerName + " hasn't arrived at " + destination + "."
                        + (mapsLink != null ? "\nLast known location in map." : "");
            case "DEVIATION":
                return walkerName + " may have gone off-route."
                        + (mapsLink != null ? "\nTap to open map." : "");
            case "STOPPED":
                return walkerName + " has stopped moving."
                        + (mapsLink != null ? "\nTap to see location." : "");
            case "ARRIVED":
                return walkerName + " arrived safely at " + destination + ".";
            default:
                return "Alert from " + walkerName + "."
                        + (mapsLink != null ? "\nTap to open map." : "");
        }
    }

    private double parseDouble(String s) {
        try { return (s != null && !s.isEmpty()) ? Double.parseDouble(s) : 0; }
        catch (NumberFormatException e) { return 0; }
    }

    private int notifId(String type) {
        switch (type) {
            case "SOS":       return 100;
            case "PANIC":     return 101;
            case "OVERDUE":   return 102;
            case "DEVIATION": return 103;
            case "STOPPED":   return 104;
            case "ARRIVED":   return 105;
            default:          return 199;
        }
    }
}
