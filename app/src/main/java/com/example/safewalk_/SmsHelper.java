package com.example.safewalk_;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.telephony.SmsManager;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

public class SmsHelper {

    private static final String TAG = "SmsHelper";

    // ── Core send (handles long messages + dual-SIM + delivery receipts) ──────

    public static void sendSms(Context context, String phoneNumber, String message) {
        try {
            String formatted = formatPhNumber(phoneNumber);
            if (formatted.isEmpty()) {
                Log.e(TAG, "Invalid phone number: " + phoneNumber);
                return;
            }

            Log.d(TAG, "Sending SMS to: " + formatted);

            SmsManager smsManager = getSmsManager(context);

            ArrayList<String> parts = smsManager.divideMessage(message);

            if (parts.size() == 1) {
                PendingIntent sentIntent = buildSentIntent(context, formatted);
                smsManager.sendTextMessage(formatted, null, message, sentIntent, null);
            } else {
                Log.d(TAG, "Sending multipart SMS (" + parts.size() + " parts) to: " + formatted);
                ArrayList<PendingIntent> sentIntents = new ArrayList<>();
                for (int i = 0; i < parts.size(); i++) {
                    sentIntents.add(buildSentIntent(context, formatted + "_part" + i));
                }
                smsManager.sendMultipartTextMessage(formatted, null, parts, sentIntents, null);
            }

            Log.d(TAG, "SMS dispatched to: " + formatted);

        } catch (Exception e) {
            Log.e(TAG, "SMS send failed to " + phoneNumber, e);
        }
    }

    // ── SmsManager: handles dual-SIM ──────────────────────────────────────────

    private static SmsManager getSmsManager(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return context.getSystemService(SmsManager.class);
        }

        try {
            SubscriptionManager subManager =
                    (SubscriptionManager) context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            if (subManager != null) {
                int defaultSubId = SubscriptionManager.getDefaultSmsSubscriptionId();
                if (defaultSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                    Log.d(TAG, "Using subscription ID: " + defaultSubId);
                    return SmsManager.getSmsManagerForSubscriptionId(defaultSubId);
                }

                List<SubscriptionInfo> subs = subManager.getActiveSubscriptionInfoList();
                if (subs != null && !subs.isEmpty()) {
                    int subId = subs.get(0).getSubscriptionId();
                    Log.d(TAG, "Fallback to first SIM, subscription ID: " + subId);
                    return SmsManager.getSmsManagerForSubscriptionId(subId);
                }
            }
        } catch (SecurityException e) {
            Log.w(TAG, "Cannot read subscription info (permission denied), using default SmsManager", e);
        } catch (Exception e) {
            Log.w(TAG, "getSmsManager error, falling back to default", e);
        }

        return SmsManager.getDefault();
    }

    // ── Sent receipt for debugging ─────────────────────────────────────────────

    private static PendingIntent buildSentIntent(Context context, String tag) {
        Intent intent = new Intent("SMS_SENT_" + tag);
        PendingIntent pi = PendingIntent.getBroadcast(
                context, 0, intent,
                PendingIntent.FLAG_ONE_SHOT | PendingIntent.FLAG_IMMUTABLE);

        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent i) {
                switch (getResultCode()) {
                    case Activity.RESULT_OK:
                        Log.d(TAG, "SMS SENT OK → " + tag);
                        break;
                    case SmsManager.RESULT_ERROR_GENERIC_FAILURE:
                        Log.e(TAG, "SMS FAILED: generic failure → " + tag);
                        break;
                    case SmsManager.RESULT_ERROR_NO_SERVICE:
                        Log.e(TAG, "SMS FAILED: no service → " + tag);
                        break;
                    case SmsManager.RESULT_ERROR_NULL_PDU:
                        Log.e(TAG, "SMS FAILED: null PDU → " + tag);
                        break;
                    case SmsManager.RESULT_ERROR_RADIO_OFF:
                        Log.e(TAG, "SMS FAILED: radio off → " + tag);
                        break;
                    default:
                        Log.e(TAG, "SMS FAILED: code=" + getResultCode() + " → " + tag);
                }
                try { ctx.unregisterReceiver(this); } catch (Exception ignored) {}
            }
        };

        IntentFilter filter = new IntentFilter("SMS_SENT_" + tag);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            context.registerReceiver(receiver, filter);
        }

        return pi;
    }

    // ── Bulk helpers (NO MAP LINKS IN SMS) ────────────────────────────────────

    public static void sendSosToAll(Context context, List<String> phones,
                                    String walkerName, double lat, double lng) {

        String msg = "[SafeWalk] SOS ALERT!\n"
                + walkerName + " needs help!\n"
                + "Location is available in the app notification.";

        for (String phone : phones) sendSms(context, phone, msg);
    }

    public static void sendWalkStarted(Context context, List<String> phones,
                                       String walkerName, String destination, String arrivalTime) {

        String msg = "[SafeWalk] Walk Started\n"
                + walkerName + " started a walk.\n"
                + "Destination: " + destination + "\n"
                + "ETA: " + arrivalTime;

        for (String phone : phones) sendSms(context, phone, msg);
    }

    public static void sendSafeArrival(Context context, List<String> phones,
                                       String walkerName, String destination) {

        String msg = "[SafeWalk] Safe Arrival\n"
                + walkerName + " arrived safely at " + destination + ".";

        for (String phone : phones) sendSms(context, phone, msg);
    }

    public static void sendOverdueAlert(Context context, List<String> phones,
                                        String walkerName, String destination,
                                        double lat, double lng) {

        String msg = "[SafeWalk] OVERDUE ALERT!\n"
                + walkerName + " has not arrived at " + destination + ".\n"
                + "Location is available in the app notification.";

        for (String phone : phones) sendSms(context, phone, msg);
    }

    public static void sendLocationUpdateSms(Context context, String phone,
                                             String walkerName, double lat, double lng) {

        String msg = "[SafeWalk] Location Update\n"
                + walkerName + "'s updated location is available in the app notification.";

        sendSms(context, phone, msg);
    }

    public static void sendStoppedMovementSms(Context context, String phone,
                                              String walkerName, double lat, double lng) {

        String msg = "[SafeWalk] Movement Alert\n"
                + walkerName + " has stopped moving.\n"
                + "Location is available in the app notification.";

        sendSms(context, phone, msg);
    }

    public static void sendImOkaySms(Context context, String phone, String walkerName) {

        String msg = "[SafeWalk] " + walkerName + " confirmed they are safe.";

        sendSms(context, phone, msg);
    }

    public static void sendDeviationSms(Context context, String phone,
                                        String walkerName, double lat, double lng) {

        String msg = "[SafeWalk] Route Deviation\n"
                + walkerName + " may have gone off-route.\n"
                + "Location is available in the app notification.";

        sendSms(context, phone, msg);
    }

    public static void sendPanicSms(Context context, String phone,
                                    String walkerName, double lat, double lng) {

        String msg = "[SafeWalk] PANIC ALERT!\n"
                + walkerName + " needs immediate help!\n"
                + "Location is available in the app notification.";

        sendSms(context, phone, msg);
    }

    // ── Phone number formatter ────────────────────────────────────────────────

    private static String formatPhNumber(String number) {
        if (number == null || number.trim().isEmpty()) return "";

        number = number.trim().replaceAll("[\\s\\-()]", "");

        if (number.startsWith("+63") && number.length() == 13) {
            return "0" + number.substring(3);
        }

        if (number.startsWith("63") && number.length() == 12) {
            return "0" + number.substring(2);
        }

        if (number.startsWith("09") && number.length() == 11) {
            return number;
        }

        if (number.startsWith("9") && number.length() == 10) {
            return "0" + number;
        }

        Log.w(TAG, "Unrecognised number format, sending as-is: " + number);
        return number;
    }
}
