package com.example.safewalk_;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

public class SosAlertActivity extends AppCompatActivity {

    // Intent extras — match keys used in SafeWalkMessagingService
    public static final String EXTRA_TYPE        = "type";
    public static final String EXTRA_WALKER_NAME = "walkerName";
    public static final String EXTRA_LAT         = "lat";
    public static final String EXTRA_LNG         = "lng";
    public static final String EXTRA_DESTINATION = "destination";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 🔥 REQUIRED FOR FULL-SCREEN POPUP
        getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED |
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON |
                        WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON |
                        WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
        );

        setContentView(R.layout.activity_sos_alert);

        Intent intent      = getIntent();
        String type        = intent.getStringExtra(EXTRA_TYPE);
        String walkerName  = intent.getStringExtra(EXTRA_WALKER_NAME);
        double lat         = intent.getDoubleExtra(EXTRA_LAT, 0);
        double lng         = intent.getDoubleExtra(EXTRA_LNG, 0);
        String destination = intent.getStringExtra(EXTRA_DESTINATION);

        TextView tvTitle  = findViewById(R.id.tvAlertTitle);
        TextView tvDetail = findViewById(R.id.tvAlertDetail);
        Button   btnMap   = findViewById(R.id.btnOpenMap);
        Button   btnClose = findViewById(R.id.btnDismiss);

        tvTitle.setText(buildTitle(type, walkerName));
        tvDetail.setText(buildDetail(type, walkerName, destination));

        boolean hasLocation = (lat != 0 || lng != 0);
        if (hasLocation) {
            btnMap.setVisibility(View.VISIBLE);
            btnMap.setOnClickListener(v -> {
                Uri mapUri = Uri.parse("https://maps.google.com/?q=" + lat + "," + lng);
                startActivity(new Intent(Intent.ACTION_VIEW, mapUri));
            });
        } else {
            btnMap.setVisibility(View.GONE);
        }

        btnClose.setOnClickListener(v -> finish());
    }

    private String buildTitle(String type, String walkerName) {
        switch (type != null ? type : "") {
            case "SOS":       return "🆘 SOS Alert";
            case "PANIC":     return "🚨 Panic Alert";
            case "OVERDUE":   return "⏰ Overdue Alert";
            case "DEVIATION": return "⚠️ Route Deviation";
            case "STOPPED":   return "⚠️ Stopped Moving";
            case "ARRIVED":   return "✅ Safe Arrival";
            default:          return "SafeWalk Alert";
        }
    }

    private String buildDetail(String type, String walkerName, String destination) {
        switch (type != null ? type : "") {
            case "SOS":
            case "PANIC":
                return walkerName + " triggered an emergency. Tap the map to see their location.";
            case "OVERDUE":
                return walkerName + " has not arrived at " + destination + ".";
            case "DEVIATION":
                return walkerName + " may have strayed from their route.";
            case "STOPPED":
                return walkerName + " has stopped moving unexpectedly.";
            case "ARRIVED":
                return walkerName + " arrived safely at " + destination + ".";
            default:
                return "Alert from " + walkerName + ".";
        }
    }
}
