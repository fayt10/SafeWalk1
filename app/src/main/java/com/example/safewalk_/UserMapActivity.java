package com.example.safewalk_;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Looper;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.CircleOptions;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

public class UserMapActivity extends AppCompatActivity implements OnMapReadyCallback {

    private static final int REQUEST_LOCATION_PERMISSION = 200;
    private static final long UPDATE_INTERVAL_MS  = 5000L;  // every 5 seconds
    private static final long FASTEST_INTERVAL_MS = 2000L;

    private GoogleMap                 gMap;
    private FusedLocationProviderClient fusedClient;
    private LocationCallback          locationCallback;
    private Marker                    userMarker;
    private boolean                   firstFix = true;

    private FirebaseFirestore db;
    private String            uid;

    // ─────────────────────────────────────────────────────────────────────────
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_user_map);

        db  = FirebaseFirestore.getInstance();
        uid = FirebaseAuth.getInstance().getCurrentUser() != null
                ? FirebaseAuth.getInstance().getCurrentUser().getUid() : null;

        fusedClient = LocationServices.getFusedLocationProviderClient(this);

        // Attach the map fragment
        SupportMapFragment mapFragment = (SupportMapFragment)
                getSupportFragmentManager().findFragmentById(R.id.map);
        if (mapFragment != null) mapFragment.getMapAsync(this);

    }

    // ── Map Ready ─────────────────────────────────────────────────────────────

    @Override
    public void onMapReady(@NonNull GoogleMap googleMap) {
        gMap = googleMap;
        gMap.setMapType(GoogleMap.MAP_TYPE_NORMAL);
        gMap.getUiSettings().setZoomControlsEnabled(true);
        gMap.getUiSettings().setCompassEnabled(true);
        gMap.getUiSettings().setMyLocationButtonEnabled(false); // we use custom marker

        checkPermissionAndStartUpdates();
    }

    // ── Permissions ───────────────────────────────────────────────────────────

    private void checkPermissionAndStartUpdates() {
        if (ContextCompat.checkSelfPermission(this,
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            startLocationUpdates();
        } else {
            ActivityCompat.requestPermissions(this,
                    new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    },
                    REQUEST_LOCATION_PERMISSION);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_LOCATION_PERMISSION
                && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startLocationUpdates();
        } else {
            Toast.makeText(this,
                    "Location permission is required to show your position.",
                    Toast.LENGTH_LONG).show();
        }
    }

    // ── Location Updates ──────────────────────────────────────────────────────

    private void startLocationUpdates() {
        LocationRequest request = new LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY, UPDATE_INTERVAL_MS)
                .setMinUpdateIntervalMillis(FASTEST_INTERVAL_MS)
                .build();

        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult result) {
                if (result.getLastLocation() == null) return;

                double lat = result.getLastLocation().getLatitude();
                double lng = result.getLastLocation().getLongitude();
                float  acc = result.getLastLocation().getAccuracy();

                updateMapMarker(lat, lng, acc);
                saveLocationToFirestore(lat, lng);
            }
        };

        if (ActivityCompat.checkSelfPermission(this,
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            fusedClient.requestLocationUpdates(request, locationCallback,
                    Looper.getMainLooper());
        }
    }

    private void updateMapMarker(double lat, double lng, float accuracyMeters) {
        LatLng pos = new LatLng(lat, lng);

        if (userMarker == null) {
            // First fix — create marker and accuracy circle
            userMarker = gMap.addMarker(new MarkerOptions()
                    .position(pos)
                    .title("You are here")
                    .icon(BitmapDescriptorFactory
                            .defaultMarker(BitmapDescriptorFactory.HUE_AZURE)));

            // Accuracy radius circle
            gMap.addCircle(new CircleOptions()
                    .center(pos)
                    .radius(accuracyMeters)
                    .strokeColor(Color.parseColor("#4285F4"))
                    .fillColor(Color.parseColor("#334285F4"))
                    .strokeWidth(2f));
        } else {
            userMarker.setPosition(pos);
        }

        // Zoom to user on first fix only — don't re-center on every update
        if (firstFix) {
            gMap.animateCamera(CameraUpdateFactory.newLatLngZoom(pos, 17f));
            firstFix = false;
        }
    }

    // ── Save to Firestore (for guardians to see) ──────────────────────────────

    private void saveLocationToFirestore(double lat, double lng) {
        if (uid == null) return;

        Map<String, Object> locationData = new HashMap<>();
        locationData.put("lat",       lat);
        locationData.put("lng",       lng);
        locationData.put("timestamp", System.currentTimeMillis());
        locationData.put("uid",       uid);

        // Overwrites the single "live" document for this user
        db.collection("locations").document(uid)
                .set(locationData)
                .addOnFailureListener(e ->
                        android.util.Log.e("SafeWalk",
                                "Location save failed: " + e.getMessage()));
    }

    // ── Lifecycle ─────────────────────────────────────────────────────────────

    @Override
    protected void onPause() {
        super.onPause();
        // Stop updates when screen is off to save battery
        if (fusedClient != null && locationCallback != null) {
            fusedClient.removeLocationUpdates(locationCallback);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (gMap != null) checkPermissionAndStartUpdates();
    }
}