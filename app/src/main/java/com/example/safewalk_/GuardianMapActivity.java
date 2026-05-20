package com.example.safewalk_;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

public class GuardianMapActivity extends AppCompatActivity implements OnMapReadyCallback {

    public static final String EXTRA_WALKER_UID  = "extra_walker_uid";
    public static final String EXTRA_WALKER_NAME = "extra_walker_name";
    public static final String EXTRA_LIVE_ALERT_ID = "extra_live_alert_id";

    private GoogleMap gMap;
    private FirebaseFirestore db;
    private ListenerRegistration locationListener;

    private TextView tvWalkerName, tvLastUpdated, tvCoords;
    private String walkerUid  = "";
    private String walkerName = "Walker";
    private String liveAlertId = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_guardian_map);

        db = FirebaseFirestore.getInstance();

        walkerUid  = getIntent().getStringExtra(EXTRA_WALKER_UID);
        liveAlertId = getIntent().getStringExtra(EXTRA_LIVE_ALERT_ID);
        walkerName = getIntent().getStringExtra(EXTRA_WALKER_NAME) != null
                ? getIntent().getStringExtra(EXTRA_WALKER_NAME) : "Walker";
        if (liveAlertId == null) liveAlertId = "";

        if (walkerUid == null || walkerUid.isEmpty()) {
            FirebaseAuth auth = FirebaseAuth.getInstance();
            if (auth.getCurrentUser() != null) {
                walkerUid  = auth.getCurrentUser().getUid();
                walkerName = "Your location";
            } else {
                Toast.makeText(this, "No walker to track.", Toast.LENGTH_SHORT).show();
                finish();

            }
        }

        tvWalkerName  = findViewById(R.id.tvWalkerName);
        tvLastUpdated = findViewById(R.id.tvLastUpdated);
        tvCoords      = findViewById(R.id.tvCoords);

        tvWalkerName.setText(walkerName + "'s live location");

        SupportMapFragment mapFragment = (SupportMapFragment)
                getSupportFragmentManager().findFragmentById(R.id.guardianMap);
        if (mapFragment != null) mapFragment.getMapAsync(this);

    }

    @Override
    public void onMapReady(@NonNull GoogleMap googleMap) {
        gMap = googleMap;
        gMap.getUiSettings().setZoomControlsEnabled(true);
        gMap.getUiSettings().setMyLocationButtonEnabled(false);

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            gMap.setMyLocationEnabled(true);
        }

        startTrackingWalker();
    }

    private void startTrackingWalker() {
        locationListener = (!liveAlertId.isEmpty()
                ? db.collection("alerts").document(liveAlertId)
                : db.collection("locations").document(walkerUid))
                .addSnapshotListener((snapshot, e) -> {
                    if (e != null) {
                        if (!liveAlertId.isEmpty()) {
                            liveAlertId = "";
                            if (locationListener != null) locationListener.remove();
                            startTrackingWalker();
                            return;
                        }
                        Toast.makeText(this,
                                "Unable to load live location: " + e.getMessage(),
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    if (snapshot == null || !snapshot.exists()) {
                        tvLastUpdated.setText("Waiting for live location...");
                        return;
                    }
                    updateMapWithLocation(snapshot);
                });
    }

    private void updateMapWithLocation(DocumentSnapshot snapshot) {
        Double lat       = snapshot.getDouble("lat");
        Double lng       = snapshot.getDouble("lng");
        Long   timestamp = snapshot.getLong("timestamp");
        String liveName  = snapshot.getString("userName");
        Boolean active   = snapshot.getBoolean("active");

        if (lat == null || lng == null) return;
        if (liveName != null && !liveName.isEmpty()) {
            walkerName = liveName;
            tvWalkerName.setText(walkerName + "'s live location");
        }

        LatLng position = new LatLng(lat, lng);
        gMap.clear();
        gMap.addMarker(new MarkerOptions()
                .position(position)
                .title(walkerName)
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_BLUE)));
        gMap.animateCamera(CameraUpdateFactory.newLatLngZoom(position, 16f));

        tvCoords.setText(String.format("%.5f, %.5f", lat, lng));
        if (timestamp != null) {
            java.text.SimpleDateFormat sdf =
                    new java.text.SimpleDateFormat("hh:mm:ss a", java.util.Locale.getDefault());
            String prefix = Boolean.FALSE.equals(active) ? "Walk ended. Last updated: " : "Updated: ";
            tvLastUpdated.setText(prefix + sdf.format(new java.util.Date(timestamp)));
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (locationListener != null) locationListener.remove();
    }
}
