package com.example.safewalk_;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Patterns;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

public class ProfileActivity extends AppCompatActivity {

    private TextInputEditText etName, etPhone;
    private TextView tvEmail, tvTotalWalks, tvTotalDistance, tvInitials;
    private Button btnSave, btnLogout, btnChangePassword;

    private FirebaseAuth auth;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);

        auth = FirebaseAuth.getInstance();
        db   = FirebaseFirestore.getInstance();

        etName           = findViewById(R.id.etName);
        etPhone          = findViewById(R.id.etPhone);
        tvEmail          = findViewById(R.id.tvEmail);
        tvTotalWalks     = findViewById(R.id.tvTotalWalks);
        tvTotalDistance  = findViewById(R.id.tvTotalDistance);
        tvInitials       = findViewById(R.id.tvInitials);
        btnSave          = findViewById(R.id.btnSave);
        btnLogout        = findViewById(R.id.btnLogout);
        btnChangePassword = findViewById(R.id.btnChangePassword);

        FirebaseUser user = auth.getCurrentUser();
        if (user != null) {
            tvEmail.setText(user.getEmail());
            loadProfile(user.getUid());
            loadStats(user.getUid());
        }

        btnSave.setOnClickListener(v -> saveProfile());
        btnLogout.setOnClickListener(v -> confirmLogout());
        btnChangePassword.setOnClickListener(v -> sendPasswordReset());

    }

    private void loadProfile(String uid) {
        db.collection("users").document(uid).get()
                .addOnSuccessListener(doc -> {
                    if (!doc.exists()) return;
                    String name  = doc.getString("name");
                    String phone = doc.getString("phone");
                    if (name  != null) {
                        etName.setText(name);
                        // Show initials avatar
                        String initials = name.length() >= 2
                                ? name.substring(0, 2).toUpperCase()
                                : name.toUpperCase();
                        tvInitials.setText(initials);
                    }
                    if (phone != null) etPhone.setText(phone);
                });
    }

    private void loadStats(String uid) {
        db.collection("journeys")
                .whereEqualTo("userId", uid)
                .whereEqualTo("status", "completed")
                .get()
                .addOnSuccessListener(snap -> {
                    int count = snap.size();
                    float totalDist = 0;
                    for (var doc : snap.getDocuments()) {
                        Object dist = doc.get("distanceMeters");
                        if (dist instanceof Number) totalDist += ((Number) dist).floatValue();
                    }
                    tvTotalWalks.setText(String.valueOf(count));
                    tvTotalDistance.setText(String.format("%.1f km", totalDist / 1000));
                })
                .addOnFailureListener(e -> {
                    tvTotalWalks.setText("—");
                    tvTotalDistance.setText("—");
                });
    }

    private void saveProfile() {
        String uid = auth.getCurrentUser() != null ? auth.getCurrentUser().getUid() : null;
        if (uid == null) return;

        String name  = etName.getText()  != null ? etName.getText().toString().trim()  : "";
        String phone = etPhone.getText() != null ? etPhone.getText().toString().trim() : "";

        if (name.isEmpty()) {
            etName.setError("Name cannot be empty");
            etName.requestFocus();
            return;
        }

        btnSave.setEnabled(false);
        btnSave.setText("Saving…");

        Map<String, Object> updates = new HashMap<>();
        updates.put("name",  name);
        updates.put("phone", phone);

        db.collection("users").document(uid).update(updates)
                .addOnSuccessListener(unused -> {
                    btnSave.setEnabled(true);
                    btnSave.setText("Save Changes");
                    // Update initials
                    String initials = name.length() >= 2
                            ? name.substring(0, 2).toUpperCase()
                            : name.toUpperCase();
                    tvInitials.setText(initials);
                    Toast.makeText(this, "Profile updated!", Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e -> {
                    btnSave.setEnabled(true);
                    btnSave.setText("Save Changes");
                    // If document doesn't exist yet, set it
                    db.collection("users").document(uid).set(updates)
                            .addOnSuccessListener(u ->
                                    Toast.makeText(this, "Profile saved!", Toast.LENGTH_SHORT).show());
                });
    }

    private void sendPasswordReset() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            Toast.makeText(this,
                    "Please sign in again to reset your password.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        String email = user.getEmail();
        if (TextUtils.isEmpty(email) && tvEmail.getText() != null) {
            email = tvEmail.getText().toString().trim();
        }

        if (TextUtils.isEmpty(email) || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            Toast.makeText(this,
                    "No valid email address found for this account.",
                    Toast.LENGTH_LONG).show();
            return;
        }

        btnChangePassword.setEnabled(false);
        btnChangePassword.setText("Sending...");

        String finalEmail = email;
        auth.sendPasswordResetEmail(finalEmail)
                .addOnSuccessListener(unused -> {
                    btnChangePassword.setEnabled(true);
                    btnChangePassword.setText("Send Password Reset Email");
                        Toast.makeText(this,
                                "Password reset email sent to " + finalEmail,
                                Toast.LENGTH_LONG).show();
                })
                .addOnFailureListener(e -> {
                    btnChangePassword.setEnabled(true);
                    btnChangePassword.setText("Send Password Reset Email");
                        Toast.makeText(this,
                                "Password reset failed: " + e.getMessage(),
                                Toast.LENGTH_LONG).show();
                });
    }

    private void confirmLogout() {
        new AlertDialog.Builder(this)
                .setTitle("Sign Out")
                .setMessage("Are you sure you want to sign out?")
                .setPositiveButton("Sign Out", (d, w) -> {
                    auth.signOut();
                    Intent intent = new Intent(this, LoginActivity.class);
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    finish();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
