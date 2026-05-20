package com.example.safewalk_;

import android.Manifest;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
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
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.PolylineOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ActiveWalkActivity extends AppCompatActivity implements OnMapReadyCallback {

    // â”€â”€ Intent Extras â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    public static final String EXTRA_DESTINATION      = "extra_destination";
    public static final String EXTRA_ARRIVAL_HOUR     = "extra_arrival_hour";
    public static final String EXTRA_ARRIVAL_MINUTE   = "extra_arrival_minute";
    public static final String EXTRA_CHECKIN_INTERVAL = "extra_checkin_interval";
    public static final String EXTRA_JOURNEY_ID       = "extra_journey_id";
    public static final String EXTRA_IS_RESUME        = "extra_is_resume";

    // â”€â”€ Safety Thresholds â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private static final float STOPPED_THRESHOLD_METERS   = 20f;
    private static final long  STOPPED_DURATION_MS        = 5 * 60 * 1000L;
    private static final long  CHECKIN_RESPONSE_WINDOW_MS = 2 * 60 * 1000L;
    private static final float DEVIATION_THRESHOLD_METERS = 300f;
    private static final float MAX_DISTANCE_ACCURACY_METERS = 35f;
    private static final float MIN_DISTANCE_CHANGE_METERS = 6f;
    private static final float MAX_WALKING_SPEED_METERS_PER_SECOND = 3.5f;
    private static final long  MIN_DISTANCE_UPDATE_INTERVAL_MS = 2_000L;
    private static final long  ACTIVE_PROGRESS_SAVE_INTERVAL_MS = 15_000L;

    // â”€â”€ Firebase / Location â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private GoogleMap gMap;
    private FusedLocationProviderClient fusedLocationClient;
    private LocationCallback locationCallback;
    private FirebaseFirestore db;
    private FirebaseAuth auth;

    // â”€â”€ UI â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private TextView tvDestination, tvTimer, tvDistance, tvETA, tvStatus;
    private Button   btnPanic, btnEndWalk, btnImSafe;

    // â”€â”€ Journey State â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private String  journeyId       = "";
    private String  destination     = "";
    private String  userName        = "";
    private String  checkinInterval = "";
    private int     arrivalHour     = -1;
    private int     arrivalMinute   = -1;
    private boolean isResume        = false;

    // â”€â”€ Tracking â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private final List<LatLng> breadcrumbs         = new ArrayList<>();
    private Location           lastLocation        = null;
    private Location           lastDistanceLocation = null;
    private LatLng             lastCheckedPosition = null;
    private long               lastMovementTime    = 0;
    private float              totalDistanceMeters = 0f;
    private long               startTime           = 0;
    private int                elapsedSeconds      = 0;
    private boolean            stoppedAlertSent    = false;
    private boolean            deviationAlertSent  = false;
    private boolean            trackingStarted     = false;
    private boolean            walkStartEventSaved = false;
    private long               lastProgressSaveTime = 0L;

    // â”€â”€ Handlers â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private final Handler timerHandler   = new Handler(Looper.getMainLooper());
    private final Handler checkinHandler = new Handler(Looper.getMainLooper());
    private final Handler stoppedHandler = new Handler(Looper.getMainLooper());
    private AlertDialog   activeCheckinDialog = null;

    // â”€â”€ Guardians â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private final List<String> guardianPhones = new ArrayList<>();
    private final List<String> guardianIds    = new ArrayList<>();

    // â”€â”€ Shake â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private android.hardware.SensorManager sensorManager;
    private ShakeDetector shakeDetector;
    private long lastShakeAlertTime = 0L;
    private boolean pendingShakeSmsAfterPermission = false;

    // â”€â”€ Permissions â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private static final int REQUEST_LOCATION_PERMISSION = 1001;
    private static final int REQUEST_SMS_PERMISSION = 1002;
    private static final long SHAKE_ALERT_COOLDOWN_MS = 15_000L;

    // â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_active_walk);

        // â”€â”€ Register notification channels (safe to call repeatedly) â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
        NotificationHelper.createChannels(this);

        db   = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        destination     = getIntent().getStringExtra(EXTRA_DESTINATION);
        checkinInterval = getIntent().getStringExtra(EXTRA_CHECKIN_INTERVAL);
        journeyId       = getIntent().getStringExtra(EXTRA_JOURNEY_ID);
        arrivalHour     = getIntent().getIntExtra(EXTRA_ARRIVAL_HOUR, -1);
        arrivalMinute   = getIntent().getIntExtra(EXTRA_ARRIVAL_MINUTE, -1);
        isResume        = getIntent().getBooleanExtra(EXTRA_IS_RESUME, false);

        if (journeyId == null) journeyId = "";
        if (destination == null) destination = "";

        bindViews();

        if (!destination.isEmpty()) tvDestination.setText("To: " + destination);
        updateETA();

        SupportMapFragment mapFragment =
                (SupportMapFragment) getSupportFragmentManager().findFragmentById(R.id.mapView);
        if (mapFragment != null) mapFragment.getMapAsync(this);

        setupShakeDetector();
        setupButtons();
        loadUserAndGuardians(); // also sends walk-started SMS for new walks

        if (!isResume) {
            String etaText = (arrivalHour >= 0)
                    ? String.format("%02d:%02d", arrivalHour, arrivalMinute)
                    : "--:--";
            NotificationHelper.notifyWalkStarted(this, destination, etaText);
        }

        if (isResume && !journeyId.isEmpty()) {
            loadJourneyStateFromFirestore();
        } else {
            startTime        = System.currentTimeMillis();
            lastMovementTime = startTime;
            beginTracking();
        }
    }

    // â”€â”€ Load saved state on resume â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private void loadJourneyStateFromFirestore() {
        tvStatus.setText("Status: Resuming...");
        db.collection("journeys").document(journeyId).get()
                .addOnSuccessListener(doc -> {
                    if (doc != null && doc.exists()) {
                        Long savedStart = doc.getLong("startTime");
                        startTime = (savedStart != null) ? savedStart : System.currentTimeMillis();

                        String savedDestination = doc.getString("destination");
                        if ((destination == null || destination.isEmpty())
                                && savedDestination != null && !savedDestination.isEmpty()) {
                            destination = savedDestination;
                            tvDestination.setText("To: " + destination);
                        }

                        String savedCheckinInterval = doc.getString("checkinInterval");
                        if ((checkinInterval == null || checkinInterval.isEmpty())
                                && savedCheckinInterval != null && !savedCheckinInterval.isEmpty()) {
                            checkinInterval = savedCheckinInterval;
                        }

                        Object dist = doc.get("distanceMeters");
                        if (dist instanceof Number) {
                            totalDistanceMeters = ((Number) dist).floatValue();
                            updateDistanceDisplay();
                        }

                        if (arrivalHour < 0) {
                            Long h = doc.getLong("arrivalHour");
                            Long m = doc.getLong("arrivalMinute");
                            if (h != null) arrivalHour   = h.intValue();
                            if (m != null) arrivalMinute = m.intValue();
                            updateETA();
                        }
                    } else {
                        startTime = System.currentTimeMillis();
                    }
                    lastMovementTime = System.currentTimeMillis();
                    beginTracking();
                })
                .addOnFailureListener(e -> {
                    Log.e("SafeWalk", "Resume load failed: " + e.getMessage());
                    startTime        = System.currentTimeMillis();
                    lastMovementTime = startTime;
                    beginTracking();
                });
    }

    // â”€â”€ Begin all tracking â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private void beginTracking() {
        if (trackingStarted) return;
        trackingStarted = true;

        elapsedSeconds = (int) ((System.currentTimeMillis() - startTime) / 1000);

        startLiveTimer();
        setupCheckinTimer();
        setupStoppedMovementDetector();
        tvStatus.setText("Status: Moving");
    }

    // â”€â”€ View Binding â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private void bindViews() {
        tvDestination = findViewById(R.id.tvDestination);
        tvTimer       = findViewById(R.id.tvTimer);
        tvDistance    = findViewById(R.id.tvDistance);
        tvETA         = findViewById(R.id.tvETA);
        tvStatus      = findViewById(R.id.tvStatus);
        btnPanic      = findViewById(R.id.btnPanic);
        btnEndWalk    = findViewById(R.id.btnEndWalk);
        btnImSafe     = findViewById(R.id.btnImSafe);
    }

    private void setupButtons() {
        btnPanic.setOnClickListener(v -> showPanicDialog());
        btnEndWalk.setOnClickListener(v -> endWalk());
        btnImSafe.setOnClickListener(v -> {
            stoppedAlertSent = false;
            lastMovementTime = System.currentTimeMillis();
            if (activeCheckinDialog != null && activeCheckinDialog.isShowing()) {
                activeCheckinDialog.dismiss();
            }
            Toast.makeText(this, "Confirmed. Stay safe!", Toast.LENGTH_SHORT).show();
            tvStatus.setText("Status: Safe");

            // â”€â”€ MY ACTIVITY: log "I'm Safe" check-in â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
            NotificationHelper.notifyCheckinSafe(this);
        });
    }

    // â”€â”€ Load user + guardians â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private void loadUserAndGuardians() {
        String uid = currentUid();
        if (uid == null) return;

        db.collection("users").document(uid).get()
                .addOnSuccessListener(doc -> {
                    String name = doc.getString("name");
                    userName = (name != null && !name.isEmpty()) ? name : "User";
                    publishLiveWalkAccess();
                });

        db.collection("users").document(uid).collection("guardians").get()
                .addOnSuccessListener(snap -> {
                    for (var doc : snap.getDocuments()) {
                        String phone = doc.getString("phone");
                        if (phone != null && !phone.isEmpty()) guardianPhones.add(phone);

                        String guardianUid = doc.getString("uid");
                        if (guardianUid != null && !guardianUid.isEmpty()) {
                            guardianIds.add(guardianUid);
                        }
                    }
                    publishLiveWalkAccess();
                    if (!isResume) {
                        notifyJourneyStarted();
                    }
                });
    }

    private void publishLiveWalkAccess() {
        if (journeyId.isEmpty() || guardianIds.isEmpty()) return;

        Map<String, Object> updates = new HashMap<>();
        updates.put("guardianIds", new ArrayList<>(guardianIds));
        updates.put("userName", userName);
        updates.put("liveLocationEnabled", true);
        updates.put("lastLiveUpdate", System.currentTimeMillis());

        db.collection("journeys").document(journeyId)
                .update(updates)
                .addOnFailureListener(e ->
                        Log.e("LIVE_LOCATION", "Failed to publish guardian access", e));

        db.collection("alerts").document(liveWalkAlertDocId())
                .set(buildLiveWalkData(null))
                .addOnFailureListener(e ->
                        Log.e("LIVE_LOCATION", "Failed to publish live walk alert", e));
    }

    private String liveWalkAlertDocId() {
        return !journeyId.isEmpty()
                ? journeyId + "_live"
                : currentUid() + "_live";
    }

    private Map<String, Object> buildLiveWalkData(Location location) {
        Map<String, Object> data = new HashMap<>();
        data.put("userId", currentUid());
        data.put("userName", userName);
        data.put("type", "LIVE_WALK");
        data.put("journeyId", journeyId);
        data.put("destination", destination);
        data.put("active", true);
        data.put("guardianIds", new ArrayList<>(guardianIds));
        data.put("timestamp", System.currentTimeMillis());

        if (location != null) {
            data.put("lat", location.getLatitude());
            data.put("lng", location.getLongitude());
            data.put("accuracy", location.getAccuracy());
        }
        return data;
    }

    private void notifyJourneyStarted() {
        if (!hasSmsPermission()) {
            Log.w("SMS", "SMS permission not granted â€” walk started notification skipped");
            return;
        }
        String arrivalTime = String.format("%02d:%02d", arrivalHour, arrivalMinute);
        SmsHelper.sendWalkStarted(this, guardianPhones, userName, destination, arrivalTime);
    }

    // â”€â”€ Walk Events (My Activity tab) â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private void saveWalkStartedEvent() {
        if (walkStartEventSaved) return;

        String uid = currentUid();
        if (uid == null) return;

        walkStartEventSaved = true;

        Map<String, Object> event = new HashMap<>();
        event.put("userId", uid);
        event.put("type", "WALK_STARTED");
        event.put("journeyId", journeyId);
        event.put("destination", destination);
        event.put("checkinInterval", checkinInterval);
        event.put("arrivalHour", arrivalHour);
        event.put("arrivalMinute", arrivalMinute);
        event.put("timestamp", System.currentTimeMillis());

        String docId = !journeyId.isEmpty()
                ? journeyId + "_started"
                : FirebaseFirestore.getInstance()
                        .collection("users")
                        .document(uid)
                        .collection("walkEvents")
                        .document()
                        .getId();

        FirebaseFirestore.getInstance()
                .collection("users")
                .document(uid)
                .collection("walkEvents")
                .document(docId)
                .set(event)
                .addOnSuccessListener(d -> {
                    Log.d("WALK_EVENT", "Walk started saved");
                    FirebaseFirestore.getInstance()
                            .collection("walkEvents")
                            .document(docId)
                            .set(event)
                            .addOnFailureListener(e ->
                                    Log.w("WALK_EVENT", "Top-level walk start backup failed", e));
                    // â”€â”€ MY ACTIVITY: post "Walk Started" notification â”€â”€â”€â”€â”€â”€â”€â”€â”€
                    String etaText = (arrivalHour >= 0)
                            ? String.format("%02d:%02d", arrivalHour, arrivalMinute)
                            : "--:--";
                    NotificationHelper.notifyWalkStarted(this, destination, etaText);
                })
                .addOnFailureListener(e -> {
                    walkStartEventSaved = false;
                    Log.e("WALK_EVENT", "Failed to save walk start", e);
                    Toast.makeText(this,
                            "Failed to save walk in My Activity: " + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                });
    }

    private void saveWalkEndedEvent() {
        String uid = currentUid();
        if (uid == null) return;

        Map<String, Object> event = new HashMap<>();
        event.put("userId", uid);
        event.put("type", "WALK_ENDED");
        event.put("destination", destination);
        event.put("distanceMeters", totalDistanceMeters);
        event.put("durationMinutes", elapsedSeconds / 60);
        event.put("timestamp", System.currentTimeMillis());

        String docId = !journeyId.isEmpty()
                ? journeyId + "_ended"
                : FirebaseFirestore.getInstance()
                        .collection("users")
                        .document(uid)
                        .collection("walkEvents")
                        .document()
                        .getId();

        FirebaseFirestore.getInstance()
                .collection("users")
                .document(uid)
                .collection("walkEvents")
                .document(docId)
                .set(event)
                .addOnSuccessListener(d -> {
                    Log.d("WALK_EVENT", "Walk ended saved");
                    FirebaseFirestore.getInstance()
                            .collection("walkEvents")
                            .document(docId)
                            .set(event)
                            .addOnFailureListener(e ->
                                    Log.w("WALK_EVENT", "Top-level walk end backup failed", e));
                    // â”€â”€ MY ACTIVITY: post "Walk Ended" notification â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
                    NotificationHelper.notifyWalkEnded(this, destination,
                            totalDistanceMeters, elapsedSeconds);
                })
                .addOnFailureListener(e -> {
                    Log.e("WALK_EVENT", "Failed to save walk end", e);
                    Toast.makeText(this,
                            "Failed to save walk in My Activity: " + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                });
    }

    // â”€â”€ SMS Permission Guard â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private boolean hasSmsPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS)
                == PackageManager.PERMISSION_GRANTED;
    }

    // â”€â”€ Map / Location â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    @Override
    public void onMapReady(@NonNull GoogleMap googleMap) {
        gMap = googleMap;
        startLocationUpdates();
    }

    private void startLocationUpdates() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION},
                    REQUEST_LOCATION_PERMISSION);
            return;
        }

        gMap.setMyLocationEnabled(true);

        LocationRequest request = new LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY, 5000)
                .setMinUpdateIntervalMillis(3000)
                .build();

        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult result) {
                Location location = result.getLastLocation();
                if (location == null) return;
                handleNewLocation(location);
            }
        };

        fusedLocationClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper());
    }

    private void handleNewLocation(Location location) {
        LatLng latLng = new LatLng(location.getLatitude(), location.getLongitude());
        boolean countedMovement = updateTrackedDistance(location);

        lastLocation = location;

        if (breadcrumbs.isEmpty() || countedMovement) {
            breadcrumbs.add(latLng);
        }
        updateMap(latLng);
        updateFirestoreLocation(location);

        if (isReliableForDistance(location)) {
            checkStoppedMovement(latLng);
            checkRouteDeviation(latLng);
        }

        if (countedMovement && hasSmsPermission() && breadcrumbs.size() % 10 == 0) {
            for (String phone : guardianPhones) {
                SmsHelper.sendLocationUpdateSms(this, phone, userName,
                        location.getLatitude(), location.getLongitude());
            }
        }
    }

    private boolean updateTrackedDistance(Location location) {
        if (!isReliableForDistance(location)) {
            return false;
        }

        if (lastDistanceLocation == null) {
            lastDistanceLocation = location;
            return false;
        }

        float distance = lastDistanceLocation.distanceTo(location);
        if (!isReasonableWalkingSegment(lastDistanceLocation, location, distance)) {
            return false;
        }

        totalDistanceMeters += distance;
        lastDistanceLocation = location;
        updateDistanceDisplay();
        saveActiveJourneyProgress(false);
        return true;
    }

    private boolean isReliableForDistance(Location location) {
        return location != null
                && (!location.hasAccuracy()
                || location.getAccuracy() <= MAX_DISTANCE_ACCURACY_METERS);
    }

    private boolean isReasonableWalkingSegment(Location previous, Location current, float distance) {
        float accuracyBuffer = 0f;
        if (previous.hasAccuracy()) accuracyBuffer += previous.getAccuracy();
        if (current.hasAccuracy()) accuracyBuffer += current.getAccuracy();

        float jitterThreshold = Math.max(MIN_DISTANCE_CHANGE_METERS, accuracyBuffer * 0.5f);
        if (distance < jitterThreshold) {
            return false;
        }

        long elapsedMs = current.getTime() - previous.getTime();
        if (elapsedMs > 0 && elapsedMs < MIN_DISTANCE_UPDATE_INTERVAL_MS) {
            return false;
        }

        if (elapsedMs > 0) {
            float calculatedSpeed = distance / (elapsedMs / 1000f);
            float reportedSpeed = current.hasSpeed() ? current.getSpeed() : calculatedSpeed;
            if (calculatedSpeed > MAX_WALKING_SPEED_METERS_PER_SECOND
                    && reportedSpeed > MAX_WALKING_SPEED_METERS_PER_SECOND) {
                return false;
            }
        }

        return true;
    }

    private void updateMap(LatLng latLng) {
        gMap.clear();
        gMap.addMarker(new MarkerOptions().position(latLng).title("You are here"));
        if (breadcrumbs.size() > 1) {
            gMap.addPolyline(new PolylineOptions()
                    .addAll(breadcrumbs)
                    .width(8f)
                    .color(android.graphics.Color.parseColor("#1A237E")));
        }
        gMap.animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, 16f));
    }

    private void updateDistanceDisplay() {
        if (totalDistanceMeters < 1000) {
            tvDistance.setText(String.format("%.0f m", totalDistanceMeters));
        } else {
            tvDistance.setText(String.format("%.2f km", totalDistanceMeters / 1000));
        }
    }

    private void updateFirestoreLocation(Location location) {
        String uid = currentUid();
        if (uid == null) return;
        Map<String, Object> data = new HashMap<>();
        data.put("lat",       location.getLatitude());
        data.put("lng",       location.getLongitude());
        data.put("accuracy",  location.getAccuracy());
        data.put("userId",    uid);
        data.put("userName",  userName);
        data.put("journeyId", journeyId);
        data.put("destination", destination);
        data.put("active", true);
        data.put("guardianIds", new ArrayList<>(guardianIds));
        data.put("timestamp", System.currentTimeMillis());
        db.collection("locations").document(uid).set(data);

        if (!guardianIds.isEmpty()) {
            db.collection("alerts").document(liveWalkAlertDocId())
                    .set(buildLiveWalkData(location))
                    .addOnFailureListener(e ->
                            Log.e("LIVE_LOCATION", "Failed to update live walk alert", e));
        }
    }

    // â”€â”€ Timer â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private void startLiveTimer() {
        timerHandler.post(new Runnable() {
            @Override
            public void run() {
                elapsedSeconds++;
                int min = elapsedSeconds / 60;
                int sec = elapsedSeconds % 60;
                tvTimer.setText(String.format("%02d:%02d", min, sec));
                saveActiveJourneyProgress(false);
                timerHandler.postDelayed(this, 1000);
            }
        });
    }

    private void saveActiveJourneyProgress(boolean force) {
        if (journeyId.isEmpty()) return;

        long now = System.currentTimeMillis();
        if (!force && now - lastProgressSaveTime < ACTIVE_PROGRESS_SAVE_INTERVAL_MS) {
            return;
        }
        lastProgressSaveTime = now;

        Map<String, Object> updates = new HashMap<>();
        updates.put("distanceMeters", totalDistanceMeters);
        updates.put("durationMinutes", Math.max(0, elapsedSeconds / 60));
        updates.put("lastActiveUpdate", now);
        if (destination != null && !destination.isEmpty()) {
            updates.put("destination", destination);
        }
        if (checkinInterval != null && !checkinInterval.isEmpty()) {
            updates.put("checkinInterval", checkinInterval);
        }
        if (arrivalHour >= 0) {
            updates.put("arrivalHour", arrivalHour);
            updates.put("arrivalMinute", arrivalMinute);
        }

        db.collection("journeys").document(journeyId)
                .update(updates)
                .addOnFailureListener(e ->
                        Log.w("SafeWalk", "Failed to save active walk progress", e));
    }

    private void updateETA() {
        if (arrivalHour < 0 || tvETA == null) return;
        long now = System.currentTimeMillis();
        java.util.Calendar eta = java.util.Calendar.getInstance();
        eta.set(java.util.Calendar.HOUR_OF_DAY, arrivalHour);
        eta.set(java.util.Calendar.MINUTE, arrivalMinute);
        eta.set(java.util.Calendar.SECOND, 0);
        if (eta.getTimeInMillis() < now) eta.add(java.util.Calendar.DAY_OF_MONTH, 1);
        long minsLeft = (eta.getTimeInMillis() - now) / 60000;
        if (minsLeft <= 0) {
            tvETA.setText("Arrived");
        } else if (minsLeft < 2) {
            tvETA.setText("< 2 min");
        } else {
            tvETA.setText(minsLeft + " min");
        }
    }

    // â”€â”€ Timed Check-In â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private void setupCheckinTimer() {
        int intervalMs = parseCheckinIntervalMinutes(checkinInterval) * 60 * 1000;
        if (intervalMs <= 0) intervalMs = 15 * 60 * 1000;

        final int finalIntervalMs = intervalMs;
        checkinHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                showCheckinDialog();
                checkinHandler.postDelayed(this, finalIntervalMs);
            }
        }, finalIntervalMs);
    }

    private void showCheckinDialog() {
        if (activeCheckinDialog != null && activeCheckinDialog.isShowing()) return;

        tvStatus.setText("Status: Check-in required");

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Safety Check-In");
        builder.setMessage("Are you still safe?\n\nTap [I'm Safe] to confirm, or [Send Alert] if you need help.");
        builder.setCancelable(false);
        builder.setPositiveButton("I'm Safe", (d, w) -> {
            tvStatus.setText("Status: Safe");
            stoppedAlertSent = false;
            lastMovementTime = System.currentTimeMillis();
            // â”€â”€ MY ACTIVITY: log timed check-in â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
            NotificationHelper.notifyCheckinSafe(this);
        });
        builder.setNegativeButton("Send Alert", (d, w) -> sendPanicAlert());
        activeCheckinDialog = builder.create();
        activeCheckinDialog.show();

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (activeCheckinDialog != null && activeCheckinDialog.isShowing()) {
                activeCheckinDialog.dismiss();
                Toast.makeText(this, "No check-in response. Sending alert!", Toast.LENGTH_LONG).show();
                sendPanicAlert();
            }
        }, CHECKIN_RESPONSE_WINDOW_MS);
    }

    private int parseCheckinIntervalMinutes(String interval) {
        if (interval == null) return 15;
        if (interval.contains("5 min"))  return 5;
        if (interval.contains("10 min")) return 10;
        if (interval.contains("30 min")) return 30;
        if (interval.contains("1 hour")) return 60;
        return 15;
    }

    // â”€â”€ Stopped Movement Detection â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private void setupStoppedMovementDetector() {
        stoppedHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!stoppedAlertSent &&
                        System.currentTimeMillis() - lastMovementTime > STOPPED_DURATION_MS) {
                    stoppedAlertSent = true;
                    onStoppedMovementDetected();
                }
                stoppedHandler.postDelayed(this, 30_000);
            }
        }, 30_000);
    }

    private void checkStoppedMovement(LatLng current) {
        if (lastCheckedPosition == null) {
            lastCheckedPosition = current;
            return;
        }
        float[] result = new float[1];
        Location.distanceBetween(
                lastCheckedPosition.latitude, lastCheckedPosition.longitude,
                current.latitude, current.longitude, result);

        if (result[0] > STOPPED_THRESHOLD_METERS) {
            lastMovementTime    = System.currentTimeMillis();
            lastCheckedPosition = current;
            stoppedAlertSent    = false;
            tvStatus.setText("Status: Moving");
        }
    }

    private void onStoppedMovementDetected() {
        runOnUiThread(() -> {
            tvStatus.setText("Status: Not moving");
            Toast.makeText(this, "You haven't moved in 5 minutes. Alerting guardians.", Toast.LENGTH_LONG).show();
        });

        if (hasSmsPermission() && lastLocation != null) {
            for (String phone : guardianPhones) {
                SmsHelper.sendStoppedMovementSms(this, phone, userName,
                        lastLocation.getLatitude(), lastLocation.getLongitude());
            }
        }

        saveAlert("STOPPED");

        // â”€â”€ MY ACTIVITY: stopped movement notification â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
        NotificationHelper.notifyStopped(this, userName);

        runOnUiThread(this::showStoppedMovementDialog);
    }

    private void showStoppedMovementDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Movement Alert Sent")
                .setMessage("Your guardians have been notified that you haven't moved recently.\n\nAre you okay?")
                .setPositiveButton("Yes, I'm fine", (d, w) -> {
                    stoppedAlertSent = false;
                    lastMovementTime = System.currentTimeMillis();
                    tvStatus.setText("Status: Safe");
                    // Log "I'm fine" response as a check-in
                    NotificationHelper.notifyCheckinSafe(this);
                })
                .setNegativeButton("I Need Help", (d, w) -> sendPanicAlert())
                .setCancelable(false)
                .show();
    }

    // â”€â”€ Route Deviation Detection â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private LatLng walkStartPosition = null;

    private void checkRouteDeviation(LatLng current) {
        if (breadcrumbs.size() == 1) {
            walkStartPosition = current;
            return;
        }
        if (walkStartPosition == null || deviationAlertSent) return;

        float[] toStart = new float[1];
        Location.distanceBetween(
                current.latitude, current.longitude,
                walkStartPosition.latitude, walkStartPosition.longitude, toStart);

        if (toStart[0] > DEVIATION_THRESHOLD_METERS && totalDistanceMeters < 100f) {
            deviationAlertSent = true;
            onRouteDeviationDetected();
        }
    }

    private void onRouteDeviationDetected() {
        runOnUiThread(() ->
                Toast.makeText(this,
                        "Possible route deviation detected. Guardians notified.",
                        Toast.LENGTH_LONG).show());

        if (hasSmsPermission() && lastLocation != null) {
            for (String phone : guardianPhones) {
                SmsHelper.sendDeviationSms(this, phone, userName,
                        lastLocation.getLatitude(), lastLocation.getLongitude());
            }
        }

        saveAlert("DEVIATION");

        // â”€â”€ MY ACTIVITY: deviation notification â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
        NotificationHelper.notifyDeviation(this, userName);
    }

    // â”€â”€ Panic â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private void showPanicDialog() {
        new AlertDialog.Builder(this)
                .setTitle("PANIC ALERT")
                .setMessage("Send emergency alert to ALL guardians immediately?")
                .setPositiveButton("YES, SEND NOW", (d, w) -> sendPanicAlert())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void sendPanicAlert() {
        tvStatus.setText("Status: ALERT SENT");

        saveAlert("PANIC");

        // â”€â”€ MY ACTIVITY: panic notification â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
        NotificationHelper.notifyPanic(this, userName);

        if (!journeyId.isEmpty()) {
            db.collection("journeys").document(journeyId)
                    .update("alertsTriggered", FieldValue.increment(1));
        }

        if (!hasSmsPermission()) {
            Log.w("PANIC", "SMS permission not granted â€” panic SMS skipped");
            Toast.makeText(this,
                    "Alert saved. SMS permission is needed to text guardians.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        sendPanicSmsToGuardians();

        Toast.makeText(this,
                "Alert sent to " + guardianPhones.size() + " guardian(s)!",
                Toast.LENGTH_LONG).show();
    }

    // â”€â”€ Save Alert (for Guardian Alerts tab) â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private void sendPanicSmsToGuardians() {
        double lat = lastLocation != null ? lastLocation.getLatitude()  : 0;
        double lng = lastLocation != null ? lastLocation.getLongitude() : 0;

        for (String phone : guardianPhones) {
            SmsHelper.sendPanicSms(this, phone, userName, lat, lng);
        }
    }

    private void saveAlert(String type) {
        String uid = currentUid();
        if (uid == null) return;

        Map<String, Object> alert = new HashMap<>();
        alert.put("userId",    uid);
        alert.put("userName",  userName);
        alert.put("type",      type);
        alert.put("journeyId", journeyId);
        alert.put("timestamp", System.currentTimeMillis());
        alert.put("guardianIds", new ArrayList<>(guardianIds));
        alert.put("acknowledgedBy", new ArrayList<String>());

        if (lastLocation != null) {
            alert.put("lat", lastLocation.getLatitude());
            alert.put("lng", lastLocation.getLongitude());
        }

        db.collection("alerts").add(alert)
                .addOnSuccessListener(d -> Log.d("ALERT", "Alert saved: " + type))
                .addOnFailureListener(e -> Log.e("ALERT", "Failed to save alert", e));
    }

    // â”€â”€ Shake Detector â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private void setupShakeDetector() {
        sensorManager = (android.hardware.SensorManager) getSystemService(SENSOR_SERVICE);
        if (sensorManager == null) {
            Log.w("SHAKE", "SensorManager unavailable; shake SOS disabled");
            return;
        }

        android.hardware.Sensor accelerometer =
                sensorManager.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER);
        if (accelerometer == null) {
            Log.w("SHAKE", "Accelerometer unavailable; shake SOS disabled");
            Toast.makeText(this,
                    "Shake SOS is not available on this device.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        shakeDetector = new ShakeDetector(() -> runOnUiThread(this::triggerShakeEmergencyAlert));
        boolean registered = sensorManager.registerListener(
                shakeDetector,
                accelerometer,
                android.hardware.SensorManager.SENSOR_DELAY_GAME);

        if (!registered) {
            Log.w("SHAKE", "Accelerometer listener registration failed");
            Toast.makeText(this,
                    "Shake SOS could not start on this device.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void triggerShakeEmergencyAlert() {
        long now = System.currentTimeMillis();
        if (now - lastShakeAlertTime < SHAKE_ALERT_COOLDOWN_MS) {
            Toast.makeText(this,
                    "Shake SOS already sent. Please wait a moment.",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        lastShakeAlertTime = now;
        Toast.makeText(this,
                "Shake detected. Sending emergency alert.",
                Toast.LENGTH_SHORT).show();

        if (!hasSmsPermission()) {
            pendingShakeSmsAfterPermission = true;
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.SEND_SMS},
                    REQUEST_SMS_PERMISSION);
        }

        sendPanicAlert();
    }
    // ── End Walk â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private void endWalk() {
        new AlertDialog.Builder(this)
                .setTitle("End Walk")
                .setMessage("Are you sure you want to end this walk?")
                .setPositiveButton("Yes, I've Arrived", (d, w) -> doEndWalk())
                .setNegativeButton("Not Yet", null)
                .show();
    }

    private void doEndWalk() {
        long endTime = System.currentTimeMillis();
        int durationMinutes = Math.max(1, (int) ((endTime - startTime) / 60000));

        if (!journeyId.isEmpty()) {
            Map<String, Object> updates = new HashMap<>();
            updates.put("status",          "completed");
            updates.put("liveLocationEnabled", false);
            updates.put("endTime",         endTime);
            updates.put("distanceMeters",  totalDistanceMeters);
            updates.put("durationMinutes", durationMinutes);
            updates.put("destination",     destination);
            updates.put("checkinInterval", checkinInterval);
            if (lastLocation != null) {
                updates.put("endLat", lastLocation.getLatitude());
                updates.put("endLng", lastLocation.getLongitude());
            }
            db.collection("journeys").document(journeyId).update(updates)
                    .addOnSuccessListener(v -> finishEndedWalk())
                    .addOnFailureListener(e -> {
                        Log.e("HISTORY", "Failed to save completed journey", e);
                        Toast.makeText(this,
                                "Failed to save walk history: " + e.getMessage(),
                                Toast.LENGTH_LONG).show();
                    });
        } else {
            finishEndedWalk();
        }
    }

    private void finishEndedWalk() {
        String uid = currentUid();
        if (uid != null) {
            Map<String, Object> liveUpdates = new HashMap<>();
            liveUpdates.put("active", false);
            liveUpdates.put("journeyId", journeyId);
            liveUpdates.put("timestamp", System.currentTimeMillis());
            db.collection("locations").document(uid).update(liveUpdates);
        }

        if (!journeyId.isEmpty()) {
            Map<String, Object> endedLiveWalk = new HashMap<>();
            endedLiveWalk.put("active", false);
            endedLiveWalk.put("timestamp", System.currentTimeMillis());
            db.collection("alerts").document(liveWalkAlertDocId()).update(endedLiveWalk);
        }

        NotificationHelper.notifyWalkEnded(this, destination,
                totalDistanceMeters, elapsedSeconds);

        stopAllHandlersAndLocation();
        Toast.makeText(this, "Walk ended. Great job staying safe!", Toast.LENGTH_LONG).show();
        finish();
    }

    private void stopAllHandlersAndLocation() {
        timerHandler.removeCallbacksAndMessages(null);
        checkinHandler.removeCallbacksAndMessages(null);
        stoppedHandler.removeCallbacksAndMessages(null);

        if (fusedLocationClient != null && locationCallback != null) {
            fusedLocationClient.removeLocationUpdates(locationCallback);
        }

        if (sensorManager != null && shakeDetector != null) {
            sensorManager.unregisterListener(shakeDetector);
        }
    }

    // â”€â”€ Permissions Result â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_LOCATION_PERMISSION) {
            if (grantResults.length > 0 &&
                    grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startLocationUpdates();
            } else {
                Toast.makeText(this,
                        "Location permission is required for SafeWalk.",
                        Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQUEST_SMS_PERMISSION) {
            boolean granted = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (granted && pendingShakeSmsAfterPermission) {
                pendingShakeSmsAfterPermission = false;
                sendPanicSmsToGuardians();
                Toast.makeText(this,
                        "Emergency SMS sent to " + guardianPhones.size() + " guardian(s).",
                        Toast.LENGTH_LONG).show();
            } else if (!granted) {
                pendingShakeSmsAfterPermission = false;
                Toast.makeText(this,
                        "Alert saved, but SMS permission is needed to text guardians.",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    // â”€â”€ Helpers â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€â”€
    private String currentUid() {
        return auth.getCurrentUser() != null ? auth.getCurrentUser().getUid() : null;
    }

    @Override
    protected void onPause() {
        saveActiveJourneyProgress(true);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        saveActiveJourneyProgress(true);
        stopAllHandlersAndLocation();
        super.onDestroy();
    }
}

