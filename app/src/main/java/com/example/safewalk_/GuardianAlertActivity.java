package com.example.safewalk_;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * GuardianAlertActivity — shows real-time alerts sent by walkers
 * who have nominated the current user as a guardian.
 *
 * Bug fix from v1: the Firestore query now correctly fetches alerts
 * WHERE guardianId == currentUid (i.e., alerts sent TO this guardian),
 * not alerts created BY the current user.
 *
 * New features:
 *  - Alert type colour-coding (PANIC = red, STOPPED = orange,
 *    DEVIATION = amber, QUICK_PANIC = deep red).
 *  - Tap an alert row → open GuardianMapActivity for that walker's
 *    live position.
 *  - Alert count badge + last-alert time in header.
 */
public class GuardianAlertActivity extends AppCompatActivity {

    private FirebaseFirestore     db;
    private FirebaseAuth          auth;
    private ListenerRegistration  alertListener;
    private ListenerRegistration  activeWalkListener;

    private TextView   tvAlertCount, tvLastAlertTime, tvEmpty;
    private RecyclerView rvAlerts;
    private Button     btnViewMap, btnClearAlerts;

    private final List<AlertItem>  alertList = new ArrayList<>();
    private final List<AlertItem>  activeWalkList = new ArrayList<>();
    private AlertAdapter           adapter;

    // ─────────────────────────────────────────────────────────────────────────
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_guardian_alert);

        db   = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();

        tvAlertCount    = findViewById(R.id.tvAlertCount);
        tvLastAlertTime = findViewById(R.id.tvLastAlertTime);
        tvEmpty         = findViewById(R.id.tvEmpty);
        rvAlerts        = findViewById(R.id.rvAlerts);
        btnViewMap      = findViewById(R.id.btnViewMap);
        btnClearAlerts  = findViewById(R.id.btnClearAlerts);

        rvAlerts.setLayoutManager(new LinearLayoutManager(this));
        adapter = new AlertAdapter(alertList, this::onAlertTapped);
        rvAlerts.setAdapter(adapter);

        btnViewMap.setOnClickListener(v -> {
            AlertItem liveWalk = firstLiveWalk();
            if (liveWalk != null) {
                onAlertTapped(liveWalk);
            } else if (!alertList.isEmpty()) {
                onAlertTapped(alertList.get(0));
            } else {
                android.widget.Toast.makeText(this,
                        "No active walker to show yet.",
                        android.widget.Toast.LENGTH_SHORT).show();
            }
        });

        btnClearAlerts.setOnClickListener(v -> {
            alertList.clear();
            refreshGuardianList();
        });

        listenForAlerts();

    }

    // ── Firestore listener ────────────────────────────────────────────────────

    /**
     * Listens for alerts where the current user IS the guardian (guardianId field),
     * not where they are the walker. Alerts are created by the walker's device and
     * include a guardianId array field.
     *
     * NOTE: Requires a Firestore index on (guardianId ARRAY_CONTAINS, timestamp DESC).
     */
    private void listenForAlerts() {
        String uid = currentUid();
        if (uid == null) return;

        // Query: alerts sent to THIS user as a guardian
        alertListener = db.collection("alerts")
                .whereArrayContains("guardianIds", uid)   // walker device writes guardian UIDs here
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(50)
                .addSnapshotListener((snapshots, e) -> {
                    if (e != null || snapshots == null) return;

                    alertList.clear();
                    for (var doc : snapshots.getDocuments()) {
                        Map<String, Object> data = doc.getData();
                        if (data == null) continue;
                        String type = data.containsKey("type") ? (String) data.get("type") : "";
                        Object active = data.get("active");
                        if ("LIVE_WALK".equals(type) && Boolean.FALSE.equals(active)) continue;
                        alertList.add(new AlertItem(doc.getId(), data));
                    }
                    refreshGuardianList();
                });
    }

    private void listenForActiveWalks() {
        String uid = currentUid();
        if (uid == null) return;

        activeWalkListener = db.collection("journeys")
                .whereArrayContains("guardianIds", uid)
                .addSnapshotListener((snapshots, e) -> {
                    if (e != null) {
                        android.widget.Toast.makeText(this,
                                "Unable to load live walks: " + e.getMessage(),
                                android.widget.Toast.LENGTH_LONG).show();
                        return;
                    }
                    if (snapshots == null) return;

                    activeWalkList.clear();
                    for (var doc : snapshots.getDocuments()) {
                        Map<String, Object> data = doc.getData();
                        if (data == null) continue;

                        String status = data.containsKey("status") ? (String) data.get("status") : "";
                        if (!"active".equals(status)) continue;

                        data.put("type", "LIVE_WALK");
                        data.put("journeyId", doc.getId());
                        activeWalkList.add(new AlertItem(doc.getId(), data));
                    }
                    refreshGuardianList();
                });
    }

    private AlertItem firstLiveWalk() {
        for (AlertItem item : alertList) {
            String type = item.data.containsKey("type") ? (String) item.data.get("type") : "";
            if ("LIVE_WALK".equals(type)) return item;
        }
        return null;
    }

    private void refreshGuardianList() {
        List<AlertItem> combined = new ArrayList<>();
        combined.addAll(alertList);
        adapter.setItems(combined);
        updateSummary(combined);

        if (tvEmpty != null) {
            tvEmpty.setVisibility(combined.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    private void updateSummary(List<AlertItem> combined) {
        int activeCount = 0;
        int alertCount = 0;
        for (AlertItem item : alertList) {
            String type = item.data.containsKey("type") ? (String) item.data.get("type") : "";
            if ("LIVE_WALK".equals(type)) activeCount++;
            else alertCount++;
        }
        tvAlertCount.setText(activeCount + " live " + (activeCount == 1 ? "walk" : "walks")
                + " · " + alertCount + (alertCount == 1 ? " alert" : " alerts"));
        if (!combined.isEmpty()) {
            Object ts = combined.get(0).data.get("timestamp");
            if (!(ts instanceof Number)) ts = combined.get(0).data.get("startTime");
            if (ts instanceof Number) {
                SimpleDateFormat sdf = new SimpleDateFormat("MMM dd, hh:mm a", Locale.getDefault());
                tvLastAlertTime.setText("Latest: " + sdf.format(new Date(((Number) ts).longValue())));
            }
        } else {
            tvLastAlertTime.setText("No active walks");
        }
    }

    // ── Alert interactions ────────────────────────────────────────────────────

    /** Tap alert row → open map to see the walker's live position. */
    private void onAlertTapped(AlertItem item) {
        String walkerUid  = (String) item.data.get("userId");
        String walkerName = item.data.containsKey("userName")
                ? (String) item.data.get("userName") : "Walker";
        if (walkerUid == null) return;

        Intent intent = new Intent(this, GuardianMapActivity.class);
        intent.putExtra(GuardianMapActivity.EXTRA_WALKER_UID,  walkerUid);
        intent.putExtra(GuardianMapActivity.EXTRA_WALKER_NAME, walkerName);
        String type = item.data.containsKey("type") ? (String) item.data.get("type") : "";
        String liveAlertId = "LIVE_WALK".equals(type) && !item.docId.endsWith("_live")
                ? item.docId + "_live"
                : item.docId;
        intent.putExtra(GuardianMapActivity.EXTRA_LIVE_ALERT_ID, liveAlertId);
        startActivity(intent);
    }

    // ── Lifecycle ─────────────────────────────────────────────────────────────

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (alertListener != null) alertListener.remove();
        if (activeWalkListener != null) activeWalkListener.remove();
    }

    private String currentUid() {
        return auth.getCurrentUser() != null ? auth.getCurrentUser().getUid() : null;
    }

    // ── Data model ────────────────────────────────────────────────────────────

    static class AlertItem {
        final String                docId;
        final Map<String, Object>   data;
        AlertItem(String docId, Map<String, Object> data) {
            this.docId = docId;
            this.data  = data;
        }
    }

    // ── Adapter ───────────────────────────────────────────────────────────────

    interface OnAlertTapListener      { void onTap(AlertItem item); }

    static class AlertAdapter extends RecyclerView.Adapter<AlertAdapter.VH> {

        private List<AlertItem>              data;
        private final OnAlertTapListener     tapListener;
        private final SimpleDateFormat       sdf =
                new SimpleDateFormat("MMM dd, yyyy  hh:mm a", Locale.getDefault());

        AlertAdapter(List<AlertItem> data,
                     OnAlertTapListener tapListener) {
            this.data        = data;
            this.tapListener = tapListener;
        }

        void setItems(List<AlertItem> items) {
            this.data = items;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_alert, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            AlertItem item  = data.get(position);
            Map<String, Object> alert = item.data;

            // Alert type label + colour
            String type = alert.containsKey("type") ? (String) alert.get("type") : "ALERT";
            h.tvType.setText(alertLabel(type));
            h.tvType.setTextColor(alertColor(type));

            // Walker name
            String walkerName = alert.containsKey("userName")
                    ? (String) alert.get("userName") : "Your walker";
            h.tvWalkerName.setText(walkerName);

            // Timestamp
            Object ts = alert.get("timestamp");
            if (!(ts instanceof Number)) ts = alert.get("startTime");
            if (ts instanceof Number) {
                h.tvTime.setText(sdf.format(new Date(((Number) ts).longValue())));
            }

            // Coordinates
            Object latObj = alert.get("lat");
            Object lngObj = alert.get("lng");
            Object destination = alert.get("destination");
            if ("LIVE_WALK".equals(type) && destination instanceof String) {
                h.tvLocation.setText("Walking to " + destination);
            } else if (latObj instanceof Number && lngObj instanceof Number) {
                h.tvLocation.setText(String.format("%.5f, %.5f",
                        ((Number) latObj).doubleValue(),
                        ((Number) lngObj).doubleValue()));
            } else {
                h.tvLocation.setText("Open live map for current location");
            }

            h.btnMap.setOnClickListener(v -> tapListener.onTap(item));

            // Row tap → open map
            h.itemView.setOnClickListener(v -> tapListener.onTap(item));
        }

        @Override
        public int getItemCount() { return data.size(); }

        private String alertLabel(String type) {
            if ("LIVE_WALK".equals(type)) return "LIVE WALK";
            switch (type) {
                case "PANIC":       return "🚨 PANIC";
                case "QUICK_PANIC": return "🚨 SOS";
                case "STOPPED":     return "⚠ Not Moving";
                case "DEVIATION":   return "⚠ Off Route";
                default:            return "ℹ " + type;
            }
        }

        private int alertColor(String type) {
            if ("LIVE_WALK".equals(type)) {
                return android.graphics.Color.parseColor("#1B5E20");
            }
            switch (type) {
                case "PANIC":
                case "QUICK_PANIC": return android.graphics.Color.parseColor("#B71C1C");
                case "STOPPED":     return android.graphics.Color.parseColor("#E65100");
                case "DEVIATION":   return android.graphics.Color.parseColor("#F57F17");
                default:            return android.graphics.Color.parseColor("#1565C0");
            }
        }

        static class VH extends RecyclerView.ViewHolder {
            TextView tvType, tvWalkerName, tvTime, tvLocation;
            Button   btnMap;
            VH(View v) {
                super(v);
                tvType       = v.findViewById(R.id.tvAlertType);
                tvWalkerName = v.findViewById(R.id.tvAlertWalkerName);
                tvTime       = v.findViewById(R.id.tvAlertTime);
                tvLocation   = v.findViewById(R.id.tvAlertLocation);
                btnMap       = v.findViewById(R.id.btnViewMap);
            }
        }
    }
}
