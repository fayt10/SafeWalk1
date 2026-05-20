package com.example.safewalk_;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.messaging.FirebaseMessaging;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import android.os.Build;
import android.provider.Settings;
import android.net.Uri;

public class MainActivity extends AppCompatActivity {

    private TextView     tvGreeting, tvStatus, tvSubStatus, tvActiveWalkBanner;
    private TextView     tvNotifBadge;
    private CardView     btnStartWalk, btnPanic, btnGuardians, btnHistory, btnGuardianLive;
    private MapView      mapPreview;
    private View         mapTapOverlay;
    private ImageButton  btnNotifications;
    private GoogleMap    gMap;

    private static final int    REQUEST_SMS_PERMISSION = 101;
    private static final String MAP_VIEW_BUNDLE_KEY    = "MapViewBundleKey";

    // Permissions (you can keep or later remove SEND_SMS if truly unused)
    private static final String[] REQUIRED_PERMISSIONS = {
            Manifest.permission.SEND_SMS,
            Manifest.permission.READ_PHONE_STATE
    };

    private FusedLocationProviderClient fusedClient;
    private String             userName        = "there";
    private final List<String> guardianPhones  = new ArrayList<>();
    private final List<String> guardianIds     = new ArrayList<>();
    private String             activeJourneyId = null;
    private ListenerRegistration guardiansListener;
    private ListenerRegistration badgeListener;

    // ─────────────────────────────────────────────────────────────────────────

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        bindViews();
        setupBottomNav();
        setupMap(savedInstanceState);
        setupButtons();
        loadUserData();
        saveFcmToken();

        requestOverlayPermission();

        fusedClient = LocationServices.getFusedLocationProviderClient(this);
        requestPermissionsIfNeeded();

        FirebaseMessaging.getInstance().getToken()
                .addOnCompleteListener(task -> {
                    if (!task.isSuccessful()) { Log.e("FCM", "Token fetch failed"); return; }
                    Log.d("FCM_TOKEN", task.getResult());
                });
    }

    // ── Permissions ───────────────────────────────────────────────────────────

    private void requestPermissionsIfNeeded() {
        List<String> missing = new ArrayList<>();
        for (String perm : REQUIRED_PERMISSIONS) {
            if (ContextCompat.checkSelfPermission(this, perm) != PackageManager.PERMISSION_GRANTED) {
                missing.add(perm);
            }
        }
        if (!missing.isEmpty()) {
            ActivityCompat.requestPermissions(this,
                    missing.toArray(new String[0]),
                    REQUEST_SMS_PERMISSION);
        }
    }

    private boolean hasSmsPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS)
                == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_SMS_PERMISSION) {
            boolean smsGranted = false;
            for (int i = 0; i < permissions.length; i++) {
                if (Manifest.permission.SEND_SMS.equals(permissions[i])
                        && grantResults[i] == PackageManager.PERMISSION_GRANTED) {
                    smsGranted = true;
                }
            }
            if (smsGranted) {
                Toast.makeText(this, "SMS permission granted.", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this,
                        "SMS permission denied — SMS alerts will not be sent.",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    // ── View Binding ──────────────────────────────────────────────────────────

    private void bindViews() {
        tvGreeting         = findViewById(R.id.tvGreeting);
        tvStatus           = findViewById(R.id.tvStatus);
        tvSubStatus        = findViewById(R.id.tvSubStatus);
        tvActiveWalkBanner = findViewById(R.id.tvActiveWalkBanner);
        tvNotifBadge       = findViewById(R.id.tvNotifBadge);
        btnStartWalk       = findViewById(R.id.btnStartWalk);
        btnPanic           = findViewById(R.id.btnPanic);
        btnGuardians       = findViewById(R.id.btnGuardians);
        btnHistory         = findViewById(R.id.btnHistory);
        btnGuardianLive    = findViewById(R.id.btnGuardianLive);
        btnNotifications   = findViewById(R.id.btnNotifications);
        mapPreview         = findViewById(R.id.mapPreview);
        mapTapOverlay      = findViewById(R.id.mapTapOverlay);
    }

    // ── Bottom Navigation ─────────────────────────────────────────────────────

    private void setupBottomNav() {
        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);
        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_home)    return true;
            if (id == R.id.nav_profile) {
                startActivity(new Intent(this, ProfileActivity.class)); return true;
            }
            if (id == R.id.nav_history) {
                startActivity(new Intent(this, WalkHistoryActivity.class)); return true;
            }
            return false;
        });
    }

    // ── Buttons ───────────────────────────────────────────────────────────────

    private void setupButtons() {
        btnStartWalk.setOnClickListener(v ->
                startActivity(new Intent(this, StartWalk.class)));
        btnPanic.setOnClickListener(v -> showQuickPanicDialog());
        btnGuardians.setOnClickListener(v ->
                startActivity(new Intent(this, ManageGuardiansActivity.class)));
        btnHistory.setOnClickListener(v ->
                startActivity(new Intent(this, WalkHistoryActivity.class)));
        btnGuardianLive.setOnClickListener(v ->
                startActivity(new Intent(this, GuardianAlertActivity.class)));
        mapTapOverlay.setOnClickListener(v ->
                startActivity(new Intent(this, UserMapActivity.class)));
        btnNotifications.setOnClickListener(v ->
                startActivity(new Intent(this, NotificationsActivity.class)));
        tvActiveWalkBanner.setOnClickListener(v -> {
            Intent intent = new Intent(this, ActiveWalkActivity.class);
            if (activeJourneyId != null) {
                intent.putExtra(ActiveWalkActivity.EXTRA_JOURNEY_ID, activeJourneyId);
                intent.putExtra(ActiveWalkActivity.EXTRA_IS_RESUME, true);
            }
            startActivity(intent);
        });
    }

    // ── Map ───────────────────────────────────────────────────────────────────

    private void setupMap(Bundle savedInstanceState) {
        Bundle mapViewBundle = null;
        if (savedInstanceState != null) mapViewBundle = savedInstanceState.getBundle(MAP_VIEW_BUNDLE_KEY);
        mapPreview.onCreate(mapViewBundle);
        mapPreview.getMapAsync(googleMap -> {
            gMap = googleMap;
            gMap.getUiSettings().setAllGesturesEnabled(false);
            gMap.getUiSettings().setMapToolbarEnabled(false);
        });
    }

    // ── FCM Token ─────────────────────────────────────────────────────────────

    private void saveFcmToken() {
        String uid = currentUid();
        if (uid == null) return;
        FirebaseMessaging.getInstance().getToken()
                .addOnSuccessListener(token ->
                        FirebaseFirestore.getInstance()
                                .collection("users").document(uid)
                                .update("fcmToken", token));
    }

    // ── Notification Badge ────────────────────────────────────────────────────

    private void listenForUnreadBadge() {
        String uid = currentUid();
        if (uid == null) return;

        if (badgeListener != null) {
            badgeListener.remove();
            badgeListener = null;
        }

        badgeListener = FirebaseFirestore.getInstance()
                .collection("alerts")
                .whereArrayContains("guardianIds", uid)
                .addSnapshotListener((snap, e) -> {
                    if (snap == null) return;

                    long unread = snap.getDocuments().stream()
                            .filter(doc -> {
                                Object ackBy = doc.get("acknowledgedBy");
                                if (!(ackBy instanceof List)) return true;
                                return !((List<?>) ackBy).contains(uid);
                            })
                            .count();

                    runOnUiThread(() -> {
                        if (unread > 0) {
                            tvNotifBadge.setVisibility(View.VISIBLE);
                            tvNotifBadge.setText(unread > 9 ? "9+" : String.valueOf(unread));
                        } else {
                            tvNotifBadge.setVisibility(View.GONE);
                        }
                    });
                });
    }

    // ── User Data ─────────────────────────────────────────────────────────────

    private void loadUserData() {
        String uid = currentUid();
        if (uid == null) { updateGreeting("there"); return; }

        FirebaseFirestore.getInstance().collection("users").document(uid).get()
                .addOnSuccessListener(doc -> {
                    String name = doc.getString("name");
                    userName = (name != null && !name.isEmpty()) ? name : "there";
                    updateGreeting(userName);
                });

        guardiansListener = FirebaseFirestore.getInstance()
                .collection("users").document(uid).collection("guardians")
                .addSnapshotListener((snap, error) -> {
                    if (error != null || snap == null) return;
                    guardianPhones.clear();
                    guardianIds.clear();
                    for (var doc : snap.getDocuments()) {
                        String phone = doc.getString("phone");
                        if (phone != null && !phone.isEmpty()) guardianPhones.add(phone);
                        // Use document ID as guardian UID reference
                        guardianIds.add(doc.getId());
                    }
                    if (tvStatus != null)
                        tvStatus.setText(guardianIds.size() + " guardian(s) connected");
                });

        FirebaseFirestore.getInstance()
                .collection("locations").document(uid).get()
                .addOnSuccessListener(doc -> {
                    if (doc == null || !doc.exists() || gMap == null) return;
                    Double lat = doc.getDouble("lat");
                    Double lng = doc.getDouble("lng");
                    if (lat != null && lng != null) {
                        LatLng pos = new LatLng(lat, lng);
                        gMap.addMarker(new MarkerOptions().position(pos).title("Last location"));
                        gMap.moveCamera(com.google.android.gms.maps.CameraUpdateFactory.newLatLngZoom(pos, 14f));
                    }
                });
    }

    // ── Active Walk Banner ────────────────────────────────────────────────────

    private void checkForActiveWalk() {
        String uid = currentUid();
        if (uid == null || tvActiveWalkBanner == null) return;

        FirebaseFirestore.getInstance().collection("journeys")
                .whereEqualTo("userId", uid)
                .whereEqualTo("status", "active")
                .limit(1)
                .get()
                .addOnSuccessListener(snap -> {
                    if (!snap.isEmpty()) {
                        activeJourneyId = snap.getDocuments().get(0).getId();
                        Map<String, Object> data = snap.getDocuments().get(0).getData();
                        String dest = (data != null && data.get("destination") != null)
                                ? (String) data.get("destination") : "destination";
                        tvActiveWalkBanner.setText("Walk in progress → " + dest);
                        tvActiveWalkBanner.setVisibility(View.VISIBLE);
                        tvSubStatus.setText("You have an active walk");
                    } else {
                        activeJourneyId = null;
                        tvActiveWalkBanner.setVisibility(View.GONE);
                        tvSubStatus.setText("No active walk");
                    }
                });
    }

    // ── Greeting ──────────────────────────────────────────────────────────────

    private void updateGreeting(String name) {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String g;
        if      (hour >= 5  && hour < 12) g = "Good morning";
        else if (hour >= 12 && hour < 17) g = "Good afternoon";
        else if (hour >= 17 && hour < 21) g = "Good evening";
        else                              g = "Stay safe tonight";
        tvGreeting.setText(g + ", " + name + " \uD83D\uDC4B");
    }

    // ── Quick Panic SOS ───────────────────────────────────────────────────────

    private void showQuickPanicDialog() {
        String uid = currentUid();
        if (uid == null) {
            Toast.makeText(this, "Please sign in first", Toast.LENGTH_SHORT).show();
            return;
        }

        FirebaseFirestore.getInstance()
                .collection("users").document(uid).collection("guardians")
                .get()
                .addOnSuccessListener(snap -> {
                    guardianPhones.clear();
                    guardianIds.clear();
                    for (var doc : snap.getDocuments()) {
                        String phone = doc.getString("phone");
                        if (phone != null && !phone.isEmpty()) guardianPhones.add(phone);
                        guardianIds.add(doc.getId());
                    }
                    String countMsg = guardianIds.isEmpty()
                            ? "\u26A0\uFE0F No guardians configured!"
                            : "This will alert " + guardianIds.size() + " guardian(s).";
                    new AlertDialog.Builder(this)
                            .setTitle("\uD83D\uDEA8 Quick SOS")
                            .setMessage("Send emergency alert to all guardians?\n\n" + countMsg)
                            .setPositiveButton("YES, SEND SOS", (d, w) -> sendQuickSos(new ArrayList<>(guardianIds)))
                            .setNegativeButton("Cancel", null)
                            .show();
                })
                .addOnFailureListener(e ->
                        new AlertDialog.Builder(this)
                                .setTitle("\uD83D\uDEA8 Quick SOS")
                                .setMessage("Send emergency alert?\n\n(Cached: " + guardianIds.size() + " guardian(s))")
                                .setPositiveButton("YES, SEND SOS", (d, w) -> sendQuickSos(new ArrayList<>(guardianIds)))
                                .setNegativeButton("Cancel", null)
                                .show()
                );
    }

    private void sendQuickSos(List<String> targetGuardianIds) {

        if (!hasSmsPermission()) {
            Toast.makeText(this, "SMS permission not granted — cannot send SOS.", Toast.LENGTH_LONG).show();
            requestPermissionsIfNeeded();
            return;
        }

        if (targetGuardianIds.isEmpty()) {
            Toast.makeText(this, "No guardians configured. Add guardians first.", Toast.LENGTH_LONG).show();
            return;
        }

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        fusedClient.getLastLocation().addOnSuccessListener(location -> {
            double lat = location != null ? location.getLatitude()  : 0;
            double lng = location != null ? location.getLongitude() : 0;

            // 🔥 1. SEND SMS WITHOUT GOOGLE MAP LINK
            String smsMessage = "🚨 SOS! " + userName + " needs help.\n"
                    + "Please check the SafeWalk app for their location.";

            for (String phone : guardianPhones) {
                SmsHelper.sendSms(this, phone, smsMessage);
            }

            // 🔥 2. WRITE FIRESTORE ALERT (Notifications screen uses this)
            Map<String, Object> alert = new HashMap<>();
            alert.put("userId", currentUid());
            alert.put("userName", userName);
            alert.put("type", "QUICK_PANIC");
            alert.put("lat", lat);
            alert.put("lng", lng);
            alert.put("timestamp", System.currentTimeMillis());
            alert.put("guardianIds", targetGuardianIds);
            alert.put("acknowledgedBy", new ArrayList<String>());

            FirebaseFirestore.getInstance().collection("alerts").add(alert);

            Toast.makeText(this,
                    "🚨 SOS sent to " + targetGuardianIds.size() + " guardian(s)!",
                    Toast.LENGTH_LONG).show();
        });
    }


    // ── Lifecycle ─────────────────────────────────────────────────────────────

    @Override
    protected void onResume() {
        super.onResume();
        mapPreview.onResume();
        updateGreeting(userName);
        checkForActiveWalk();
        listenForUnreadBadge();
    }

    @Override protected void onStart()    { super.onStart();    mapPreview.onStart(); }
    @Override protected void onPause()    { mapPreview.onPause();   super.onPause(); }
    @Override protected void onStop()     { mapPreview.onStop();    super.onStop(); }
    @Override public    void onLowMemory(){ super.onLowMemory(); mapPreview.onLowMemory(); }

    @Override
    protected void onDestroy() {
        if (guardiansListener != null) { guardiansListener.remove(); guardiansListener = null; }
        if (badgeListener     != null) { badgeListener.remove();     badgeListener     = null; }
        mapPreview.onDestroy();
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        Bundle b = outState.getBundle(MAP_VIEW_BUNDLE_KEY);
        if (b == null) { b = new Bundle(); outState.putBundle(MAP_VIEW_BUNDLE_KEY, b); }
        mapPreview.onSaveInstanceState(b);
    }

    public void requestOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!Settings.canDrawOverlays(this)) {
                Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
                intent.setData(Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            }
        }
    }

    // ── Utility ───────────────────────────────────────────────────────────────

    private String currentUid() {
        return FirebaseAuth.getInstance().getCurrentUser() != null
                ? FirebaseAuth.getInstance().getCurrentUser().getUid() : null;
    }
}
