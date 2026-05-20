package com.example.safewalk_;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ManageGuardiansActivity extends AppCompatActivity {

    private FirebaseFirestore db;
    private FirebaseAuth auth;

    private RecyclerView rvGuardians;
    private Button btnAddGuardian;
    private TextView tvEmpty;

    private final List<Map<String, Object>> guardianList = new ArrayList<>();
    private GuardianAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_manage_guardians);

        db = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();

        rvGuardians    = findViewById(R.id.rvGuardians);
        btnAddGuardian = findViewById(R.id.btnAddGuardian);
        tvEmpty        = findViewById(R.id.tvEmpty);

        rvGuardians.setLayoutManager(new LinearLayoutManager(this));
        adapter = new GuardianAdapter(guardianList, this::deleteGuardian);
        rvGuardians.setAdapter(adapter);

        btnAddGuardian.setOnClickListener(v -> showAddGuardianDialog());

        loadGuardians();

    }

    private void loadGuardians() {
        String uid = getCurrentUid();
        if (uid == null) return;

        db.collection("users").document(uid).collection("guardians")
                .addSnapshotListener((snap, e) -> {
                    if (e != null || snap == null) return;
                    guardianList.clear();
                    for (var doc : snap.getDocuments()) {
                        Map<String, Object> data = doc.getData();
                        if (data != null) {
                            data.put("docId", doc.getId());
                            guardianList.add(data);
                        }
                    }
                    adapter.notifyDataSetChanged();
                    tvEmpty.setVisibility(guardianList.isEmpty() ? View.VISIBLE : View.GONE);
                });
    }

    private void showAddGuardianDialog() {
        View dialogView = LayoutInflater.from(this)
                .inflate(R.layout.dialog_add_guardian, null);

        TextInputEditText etName  = dialogView.findViewById(R.id.etGuardianName);
        TextInputEditText etPhone = dialogView.findViewById(R.id.etGuardianPhone);
        // etGuardianEmail is optional — only used if your dialog XML has it
        TextInputEditText etEmail = dialogView.findViewById(R.id.etGuardianEmail);

        // Use setNeutralButton-style manual button to prevent auto-dismiss on validation fail
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Add Guardian")
                .setView(dialogView)
                .setPositiveButton("Add", null)   // set null here, override below
                .setNegativeButton("Cancel", null)
                .create();

        dialog.setOnShowListener(dlg -> {
            Button btnAdd = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            btnAdd.setOnClickListener(v -> {
                String name  = etName.getText()  != null ? etName.getText().toString().trim()  : "";
                String phone = etPhone.getText() != null ? etPhone.getText().toString().trim() : "";
                String email = (etEmail != null && etEmail.getText() != null)
                        ? etEmail.getText().toString().trim() : "";

                // Validate — keep dialog open on error
                if (TextUtils.isEmpty(name)) {
                    etName.setError("Name is required");
                    etName.requestFocus();
                    return;
                }
                if (TextUtils.isEmpty(phone)) {
                    etPhone.setError("Phone number is required");
                    etPhone.requestFocus();
                    return;
                }

                // Disable button to prevent double-taps while saving
                btnAdd.setEnabled(false);
                btnAdd.setText("Adding…");

                addGuardian(name, phone, email, dialog);
            });
        });

        dialog.show();
    }

    /**
     * Saves the guardian to Firestore.
     * If an email is provided and matches a registered user, their UID is linked.
     * If no email or no match, the guardian is saved without a UID (still works for SMS alerts).
     */
    private void addGuardian(String name, String phone, String email,
                             AlertDialog dialog) {
        String uid = getCurrentUid();
        if (uid == null) {
            Toast.makeText(this, "Not signed in", Toast.LENGTH_SHORT).show();
            dialog.dismiss();
            return;
        }

        // Helper that does the actual Firestore write
        Runnable saveGuardian = () -> {
            Map<String, Object> guardian = new HashMap<>();
            guardian.put("name",  name);
            guardian.put("phone", phone);
            if (!TextUtils.isEmpty(email)) guardian.put("email", email);

            db.collection("users").document(uid)
                    .collection("guardians")
                    .add(guardian)
                    .addOnSuccessListener(ref -> {
                        Toast.makeText(this, name + " added as guardian",
                                Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                    })
                    .addOnFailureListener(e -> {
                        Toast.makeText(this, "Failed to add: " + e.getMessage(),
                                Toast.LENGTH_LONG).show();
                        // Re-enable button so user can retry
                        Button btnAdd = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                        if (btnAdd != null) {
                            btnAdd.setEnabled(true);
                            btnAdd.setText("Add");
                        }
                    });
        };

        // If email provided, try to link their SafeWalk UID
        if (!TextUtils.isEmpty(email)) {
            db.collection("users")
                    .whereEqualTo("email", email)
                    .limit(1)
                    .get()
                    .addOnSuccessListener(snap -> {
                        // Link UID if found — but save either way
                        if (!snap.isEmpty()) {
                            String guardianUid = snap.getDocuments().get(0).getId();
                            // We'll add it inline before saveGuardian runs
                            Map<String, Object> guardian = new HashMap<>();
                            guardian.put("name",  name);
                            guardian.put("phone", phone);
                            guardian.put("email", email);
                            guardian.put("uid",   guardianUid);   // linked!

                            db.collection("users").document(uid)
                                    .collection("guardians")
                                    .add(guardian)
                                    .addOnSuccessListener(ref -> {
                                        Toast.makeText(this,
                                                name + " added (SafeWalk user linked)",
                                                Toast.LENGTH_SHORT).show();
                                        dialog.dismiss();
                                    })
                                    .addOnFailureListener(e -> {
                                        Toast.makeText(this, "Failed: " + e.getMessage(),
                                                Toast.LENGTH_LONG).show();
                                        Button btnAdd = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                                        if (btnAdd != null) {
                                            btnAdd.setEnabled(true);
                                            btnAdd.setText("Add");
                                        }
                                    });
                        } else {
                            // No matching user found — save without UID
                            saveGuardian.run();
                        }
                    })
                    .addOnFailureListener(e -> {
                        // Firestore query failed — still save without UID
                        Toast.makeText(this, "Could not look up email, saving anyway",
                                Toast.LENGTH_SHORT).show();
                        saveGuardian.run();
                    });
        } else {
            // No email provided — save directly
            saveGuardian.run();
        }
    }

    private void deleteGuardian(String docId, String name) {
        new AlertDialog.Builder(this)
                .setTitle("Remove Guardian")
                .setMessage("Remove " + name + " as a guardian?")
                .setPositiveButton("Remove", (d, w) -> {
                    String uid = getCurrentUid();
                    if (uid == null) return;
                    db.collection("users").document(uid)
                            .collection("guardians").document(docId).delete()
                            .addOnSuccessListener(unused ->
                                    Toast.makeText(this, name + " removed",
                                            Toast.LENGTH_SHORT).show())
                            .addOnFailureListener(e ->
                                    Toast.makeText(this, "Failed to remove: " + e.getMessage(),
                                            Toast.LENGTH_SHORT).show());
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private String getCurrentUid() {
        return auth.getCurrentUser() != null ? auth.getCurrentUser().getUid() : null;
    }

    // ── Inner Adapter ─────────────────────────────────────────────────────────

    interface OnDeleteListener {
        void onDelete(String docId, String name);
    }

    static class GuardianAdapter extends RecyclerView.Adapter<GuardianAdapter.VH> {

        private final List<Map<String, Object>> data;
        private final OnDeleteListener listener;

        GuardianAdapter(List<Map<String, Object>> data, OnDeleteListener listener) {
            this.data     = data;
            this.listener = listener;
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_guardian, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            Map<String, Object> g = data.get(position);
            String name  = g.containsKey("name")  ? (String) g.get("name")  : "Unknown";
            String phone = g.containsKey("phone") ? (String) g.get("phone") : "—";
            String docId = g.containsKey("docId") ? (String) g.get("docId") : "";

            holder.tvName.setText(name);
            holder.tvPhone.setText(phone);
            holder.btnDelete.setOnClickListener(v -> listener.onDelete(docId, name));
        }

        @Override
        public int getItemCount() { return data.size(); }

        static class VH extends RecyclerView.ViewHolder {
            TextView tvName, tvPhone;
            Button   btnDelete;

            VH(View v) {
                super(v);
                tvName    = v.findViewById(R.id.tvGuardianName);
                tvPhone   = v.findViewById(R.id.tvGuardianPhone);
                btnDelete = v.findViewById(R.id.btnDeleteGuardian);
            }
        }
    }
}