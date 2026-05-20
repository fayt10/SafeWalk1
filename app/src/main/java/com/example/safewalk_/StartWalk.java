package com.example.safewalk_;

import android.content.Intent;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import java.util.Calendar;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class StartWalk extends AppCompatActivity {

    // ── Views ─────────────────────────────────────────────────────────────────
    private EditText etDestination;
    private TextView tvArrivalTime, tvEtaHint;
    private Button btnPickTime, btnBeginWalk;
    private LinearLayout btnHome, btnSchool, btnWork;
    private ImageView btnManageGuardians;
    private Spinner spinnerCheckin;

    // ── State ─────────────────────────────────────────────────────────────────
    private int selectedHour   = -1;
    private int selectedMinute = -1;
    private int guardianCount  = 0;

    private String homeAddress   = "Home";
    private String schoolAddress = "School / University";
    private String workAddress   = "Workplace / Office";

    // Holds the destination typed at the time beginWalk() fires
    private String pendingDestination = "";

    private static final int REQUEST_ADD_GUARDIAN = 1001;

    // ─────────────────────────────────────────────────────────────────────────
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_start_walk);

        initViews();
        setupCheckinSpinner();
        setupClickListeners();
        loadSavedLocations();
        loadGuardianCount();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadGuardianCount();
    }

    // ── Initialization ────────────────────────────────────────────────────────

    private void initViews() {
        etDestination      = findViewById(R.id.etDestination);
        tvArrivalTime      = findViewById(R.id.tvArrivalTime);
        tvEtaHint          = findViewById(R.id.tvEtaHint);
        btnPickTime        = findViewById(R.id.btnPickTime);
        btnBeginWalk       = findViewById(R.id.btnBeginWalk);
        btnHome            = findViewById(R.id.btnHome);
        btnSchool          = findViewById(R.id.btnSchool);
        btnWork            = findViewById(R.id.btnWork);
        btnManageGuardians = findViewById(R.id.btnManageGuardians);
        spinnerCheckin     = findViewById(R.id.spinnerCheckin);
    }

    private void setupCheckinSpinner() {
        String[] intervals = {"5 minutes", "10 minutes", "15 minutes", "30 minutes", "1 hour"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, intervals);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerCheckin.setAdapter(adapter);
        spinnerCheckin.setSelection(2); // default: 15 minutes
    }

    // ── Click Listeners ───────────────────────────────────────────────────────

    private void setupClickListeners() {
        btnHome.setOnClickListener(v   -> setDestination(homeAddress));
        btnSchool.setOnClickListener(v -> setDestination(schoolAddress));
        btnWork.setOnClickListener(v   -> setDestination(workAddress));

        btnPickTime.setOnClickListener(v   -> showTimePicker());
        tvArrivalTime.setOnClickListener(v -> showTimePicker());

       
        btnManageGuardians.setOnClickListener(v -> openManageGuardians());

        btnBeginWalk.setOnClickListener(v -> beginWalk());

        etDestination.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) suggestETA();
        });
    }

    // ── Saved Locations ───────────────────────────────────────────────────────

    private void loadSavedLocations() {
        String uid = currentUid();
        if (uid == null) return;

        FirebaseFirestore.getInstance().collection("users").document(uid).get()
                .addOnSuccessListener(doc -> {
                    if (doc == null || !doc.exists()) return;
                    String h = doc.getString("homeAddress");
                    String s = doc.getString("schoolAddress");
                    String w = doc.getString("workAddress");
                    if (h != null && !h.isEmpty()) homeAddress   = h;
                    if (s != null && !s.isEmpty()) schoolAddress = s;
                    if (w != null && !w.isEmpty()) workAddress   = w;
                });
    }

    // ── Guardian Count Badge ──────────────────────────────────────────────────

    private void loadGuardianCount() {
        String uid = currentUid();
        if (uid == null) return;

        FirebaseFirestore.getInstance()
                .collection("users").document(uid).collection("guardians")
                .get()
                .addOnSuccessListener(snap -> {
                    guardianCount = snap.size();
                    updateGuardianBadge(guardianCount);
                });
    }

    private void updateGuardianBadge(int count) {

    }

    // ── Actions ───────────────────────────────────────────────────────────────

    private void setDestination(String address) {
        etDestination.setText(address);
        etDestination.setSelection(address.length());
        suggestETA();
    }

    private void suggestETA() {
        if (tvEtaHint == null) return;
        String dest = etDestination.getText().toString().trim();
        if (dest.isEmpty()) {
            tvEtaHint.setText("");
            return;
        }
        if (selectedHour < 0) {
            Calendar suggested = Calendar.getInstance();
            suggested.add(Calendar.MINUTE, 30);
            selectedHour   = suggested.get(Calendar.HOUR_OF_DAY);
            selectedMinute = suggested.get(Calendar.MINUTE);
            tvArrivalTime.setText(formatTime(selectedHour, selectedMinute));
            tvEtaHint.setText("Suggested arrival time (adjust as needed)");
        }
    }

    private void showTimePicker() {
        Calendar calendar = Calendar.getInstance();
        int initHour   = (selectedHour   >= 0) ? selectedHour   : calendar.get(Calendar.HOUR_OF_DAY);
        int initMinute = (selectedMinute >= 0) ? selectedMinute : calendar.get(Calendar.MINUTE);

        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_12H)
                .setHour(initHour)
                .setMinute(initMinute)
                .setTitleText("Expected arrival time")
                .setInputMode(MaterialTimePicker.INPUT_MODE_CLOCK)
                .setPositiveButtonText("Set Time")
                .setNegativeButtonText("Cancel")
                .build();

        picker.addOnPositiveButtonClickListener(v -> {
            selectedHour   = picker.getHour();
            selectedMinute = picker.getMinute();
            tvArrivalTime.setText(formatTime(selectedHour, selectedMinute));
            if (tvEtaHint != null) tvEtaHint.setText("");
        });

        picker.show(getSupportFragmentManager(), "expected_arrival_time_picker");
    }

    private String formatTime(int hour, int minute) {
        String period   = (hour >= 12) ? "PM" : "AM";
        int displayHour = hour % 12;
        if (displayHour == 0) displayHour = 12;
        return String.format(Locale.getDefault(), "%d:%02d %s", displayHour, minute, period);
    }

    private void openAddGuardian() {
        startActivityForResult(new Intent(this, GuardianPickerActivity.class), REQUEST_ADD_GUARDIAN);
    }

    private void openManageGuardians() {
        startActivity(new Intent(this, ManageGuardiansActivity.class));
    }

    // ── Begin Walk ────────────────────────────────────────────────────────────

    private void beginWalk() {
        pendingDestination = etDestination.getText().toString().trim();

        if (pendingDestination.isEmpty()) {
            etDestination.setError("Please enter a destination");
            etDestination.requestFocus();
            return;
        }

        if (selectedHour < 0) {
            suggestETA();
            if (selectedHour < 0) {
                Toast.makeText(this, "Please set your expected arrival time", Toast.LENGTH_SHORT).show();
                return;
            }
        }

        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            Toast.makeText(this, "Please sign in first", Toast.LENGTH_SHORT).show();
            return;
        }

        String uid = currentUid();
        if (uid == null) return;

        // Disable button while checking Firestore
        btnBeginWalk.setEnabled(false);
        btnBeginWalk.setText("Checking…");

        // ── Check for an existing active journey before creating a new one ──
        FirebaseFirestore.getInstance().collection("journeys")
                .whereEqualTo("userId", uid)
                .whereEqualTo("status", "active")
                .limit(1)
                .get()
                .addOnSuccessListener(snap -> {
                    if (!snap.isEmpty()) {
                        // Found an active journey — ask user to resume or start fresh
                        var doc = snap.getDocuments().get(0);
                        String existingDest = doc.getString("destination");

                        btnBeginWalk.setEnabled(true);
                        btnBeginWalk.setText("Begin Walk");

                        new androidx.appcompat.app.AlertDialog.Builder(this)
                                .setTitle("Walk Already Active")
                                .setMessage("You have an ongoing walk to \""
                                        + existingDest
                                        + "\". Resume it, or start a new walk?")
                                .setPositiveButton("Resume", (d, w) -> resumeExistingWalk(doc))
                                .setNegativeButton("Start New", (d, w) -> {
                                    // Mark the old journey as interrupted, then create fresh
                                    FirebaseFirestore.getInstance()
                                            .collection("journeys")
                                            .document(doc.getId())
                                            .update("status", "interrupted");
                                    proceedToCreateJourney(pendingDestination);
                                })
                                .show();
                    } else {
                        // No active journey — proceed normally
                        proceedToCreateJourney(pendingDestination);
                    }
                })
                .addOnFailureListener(e -> {
                    btnBeginWalk.setEnabled(true);
                    btnBeginWalk.setText("Begin Walk");
                    Toast.makeText(this,
                            "Error checking journey: " + e.getMessage(),
                            Toast.LENGTH_SHORT).show();
                });
    }

    // ── Resume Existing Walk ──────────────────────────────────────────────────

    private void resumeExistingWalk(com.google.firebase.firestore.DocumentSnapshot doc) {
        String existingDest = doc.getString("destination") != null
                ? doc.getString("destination") : pendingDestination;
        Long   arrHour    = doc.getLong("arrivalHour");
        Long   arrMin     = doc.getLong("arrivalMinute");
        String interval   = doc.getString("checkinInterval");

        Intent intent = new Intent(this, ActiveWalkActivity.class);
        intent.putExtra(ActiveWalkActivity.EXTRA_DESTINATION,
                existingDest);
        intent.putExtra(ActiveWalkActivity.EXTRA_CHECKIN_INTERVAL,
                interval != null ? interval : "15 minutes");
        intent.putExtra(ActiveWalkActivity.EXTRA_ARRIVAL_HOUR,
                arrHour != null ? arrHour.intValue() : -1);
        intent.putExtra(ActiveWalkActivity.EXTRA_ARRIVAL_MINUTE,
                arrMin != null ? arrMin.intValue() : -1);
        intent.putExtra(ActiveWalkActivity.EXTRA_JOURNEY_ID,
                doc.getId());
        intent.putExtra(ActiveWalkActivity.EXTRA_IS_RESUME, true); // ← tells ActiveWalk to restore state
        startActivity(intent);
        finish();
    }

    // ── Proceed to Create Journey (with guardian check) ───────────────────────

    private void proceedToCreateJourney(String destination) {
        if (guardianCount == 0) {
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("No Guardians Added")
                    .setMessage("You haven't added any guardians. "
                            + "Nobody will be notified if you need help. Continue anyway?")
                    .setPositiveButton("Continue", (d, w) -> createJourneyAndStart(destination))
                    .setNegativeButton("Add Guardian", (d, w) -> openManageGuardians())
                    .show();
            return;
        }
        createJourneyAndStart(destination);
    }

    // ── Create Journey & Launch ActiveWalkActivity ────────────────────────────

    private void createJourneyAndStart(String destination) {
        String uid             = currentUid();
        String checkinInterval = spinnerCheckin.getSelectedItem().toString();

        btnBeginWalk.setEnabled(false);
        btnBeginWalk.setText("Starting…");

        Calendar arrivalCal = Calendar.getInstance();
        arrivalCal.set(Calendar.HOUR_OF_DAY, selectedHour);
        arrivalCal.set(Calendar.MINUTE,      selectedMinute);
        arrivalCal.set(Calendar.SECOND,      0);
        if (arrivalCal.getTimeInMillis() < System.currentTimeMillis()) {
            arrivalCal.add(Calendar.DAY_OF_MONTH, 1);
        }
        long arrivalTimestamp = arrivalCal.getTimeInMillis();

        Map<String, Object> journey = new HashMap<>();
        journey.put("userId",           uid);
        journey.put("destination",      destination);
        journey.put("checkinInterval",  checkinInterval);
        journey.put("arrivalHour",      selectedHour);
        journey.put("arrivalMinute",    selectedMinute);
        journey.put("arrivalTimestamp", arrivalTimestamp);
        journey.put("startTime",        System.currentTimeMillis());
        journey.put("status",           "active");
        journey.put("distanceMeters",   0);
        journey.put("durationMinutes",  0);
        journey.put("alertsTriggered",  0);

        FirebaseFirestore.getInstance().collection("journeys").add(journey)
                .addOnSuccessListener(ref -> {
                    Intent intent = new Intent(this, ActiveWalkActivity.class);
                    intent.putExtra(ActiveWalkActivity.EXTRA_DESTINATION,      destination);
                    intent.putExtra(ActiveWalkActivity.EXTRA_CHECKIN_INTERVAL, checkinInterval);
                    intent.putExtra(ActiveWalkActivity.EXTRA_ARRIVAL_HOUR,     selectedHour);
                    intent.putExtra(ActiveWalkActivity.EXTRA_ARRIVAL_MINUTE,   selectedMinute);
                    intent.putExtra(ActiveWalkActivity.EXTRA_JOURNEY_ID,       ref.getId());
                    startActivity(intent);
                    finish();
                })
                .addOnFailureListener(e -> {
                    btnBeginWalk.setEnabled(true);
                    btnBeginWalk.setText("Begin Walk");
                    Toast.makeText(this,
                            "Failed to start walk: " + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                });
    }

    // ── Activity Result ───────────────────────────────────────────────────────

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_ADD_GUARDIAN && resultCode == RESULT_OK && data != null) {
            guardianCount = data.getIntExtra("guardian_count", guardianCount);
            updateGuardianBadge(guardianCount);
        }
    }

    // ── Utility ───────────────────────────────────────────────────────────────

    private String currentUid() {
        return FirebaseAuth.getInstance().getCurrentUser() != null
                ? FirebaseAuth.getInstance().getCurrentUser().getUid()
                : null;
    }
}
