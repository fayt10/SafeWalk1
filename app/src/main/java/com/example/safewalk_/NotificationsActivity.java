package com.example.safewalk_;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.tabs.TabLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * NotificationsActivity
 *
 * A unified notification centre with two tabs:
 *
 *  Tab 0 – "Guardian Alerts"
 *      Real-time Firestore listener for alerts where the current user
 *      is listed in the guardianIds array (same query as GuardianAlertActivity).
 *      Supports: PANIC, QUICK_PANIC, STOPPED, DEVIATION alert types.
 *      Actions: View on Map (opens GuardianMapActivity).
 *
 *  Tab 1 – "My Activity"
 *      Listens to the current user's own walk events (walkEvents collection,
 *      filtered by userId == currentUid). Shows walk-started and safe-arrival
 *      entries matching what NotificationHelper dispatches via FCM.
 *
 * Layout requirements  (activity_notifications.xml):
 *   - TabLayout          id: tabLayout
 *   - RecyclerView       id: rvNotifications
 *   - TextView           id: tvEmpty
 *   - Button             id: btnMarkAllRead
 *   - Button             id: btnClearAll
 *
 * Item layout  (item_notification.xml):
 *   - TextView   id: tvNotifType
 *   - TextView   id: tvNotifName
 *   - TextView   id: tvNotifMessage
 *   - TextView   id: tvNotifTime
 *   - TextView   id: tvNotifLocation   (GONE for activity tab)
 *   - Button     id: btnViewMap        (GONE for activity tab)
 *   - View       id: unreadDot
 */
public class NotificationsActivity extends AppCompatActivity {

    // ── Constants ─────────────────────────────────────────────────────────────

    private static final int TAB_ALERTS   = 0;
    private static final int TAB_ACTIVITY = 1;

    // ── Fields ────────────────────────────────────────────────────────────────

    private FirebaseFirestore    db;
    private FirebaseAuth         auth;

    private ListenerRegistration alertListener;
    private ListenerRegistration activityListener;

    private TabLayout    tabLayout;
    private RecyclerView rvNotifications;
    private TextView     tvEmpty;
    private Button       btnMarkAllRead, btnClearAll;

    private final List<NotifItem> alertItems    = new ArrayList<>();
    private final List<NotifItem> activityItems = new ArrayList<>();

    private NotifAdapter adapter;
    private int currentTab = TAB_ALERTS;

    // ── Lifecycle ─────────────────────────────────────────────────────────────

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_notifications);

        db   = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();

        tabLayout        = findViewById(R.id.tabLayout);
        rvNotifications  = findViewById(R.id.rvNotifications);
        tvEmpty          = findViewById(R.id.tvEmpty);
        btnMarkAllRead   = findViewById(R.id.btnMarkAllRead);
        btnClearAll      = findViewById(R.id.btnClearAll);

        // Tabs
        tabLayout.addTab(tabLayout.newTab().setText("Guardian Alerts"));
        tabLayout.addTab(tabLayout.newTab().setText("My Activity"));
        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override public void onTabSelected(TabLayout.Tab tab) {
                currentTab = tab.getPosition();
                refreshList();
            }
            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });

        // RecyclerView
        rvNotifications.setLayoutManager(new LinearLayoutManager(this));
        adapter = new NotifAdapter(new ArrayList<>(), this::onViewMap);
        rvNotifications.setAdapter(adapter);

        // Header buttons
        btnMarkAllRead.setOnClickListener(v -> markAllRead());
        btnClearAll.setOnClickListener(v -> clearCurrent());

        // Start listeners
        listenForAlerts();
        listenForActivity();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (alertListener    != null) alertListener.remove();
        if (activityListener != null) activityListener.remove();
    }

    // ── Firestore: Guardian Alerts ────────────────────────────────────────────

    /**
     * Fetches alerts where guardianIds array contains currentUid.
     * Requires a composite Firestore index: guardianIds (ARRAY_CONTAINS) + timestamp (DESC).
     */
    private void listenForAlerts() {
        String uid = currentUid();
        if (uid == null) return;

        alertListener = db.collection("alerts")
                .whereArrayContains("guardianIds", uid)
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(50)
                .addSnapshotListener((snapshots, e) -> {
                    if (e != null || snapshots == null) return;

                    alertItems.clear();
                    for (var doc : snapshots.getDocuments()) {
                        Map<String, Object> data = doc.getData();
                        if (data == null) continue;

                        // Mark unread if NOT already acknowledged by this user
                        boolean ackd = false;
                        Object ackBy = data.get("acknowledgedBy");
                        if (ackBy instanceof List) {
                            ackd = ((List<?>) ackBy).contains(uid);
                        }

                        alertItems.add(new NotifItem(
                                doc.getId(),
                                NotifItem.SOURCE_ALERT,
                                data,
                                !ackd   // unread = not yet acknowledged
                        ));
                    }

                    if (currentTab == TAB_ALERTS) refreshList();
                });
    }

    // ── Firestore: My Activity ────────────────────────────────────────────────

    private void listenForActivity() {
        String uid = currentUid();
        if (uid == null) return;

        activityListener = db.collection("journeys")
                .whereEqualTo("userId", uid)
                .addSnapshotListener((snapshots, e) -> {
                    if (e != null) {
                        Log.e("NotificationsActivity", "Failed to load My Activity", e);
                        Toast.makeText(this,
                                "Failed to load My Activity: " + e.getMessage(),
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    if (snapshots == null) return;

                    activityItems.clear();
                    for (var doc : snapshots.getDocuments()) {
                        Map<String, Object> journey = doc.getData();
                        if (journey == null) continue;

                        Map<String, Object> started = activityFromJourney(journey, "WALK_STARTED");
                        if (started != null) {
                            activityItems.add(new NotifItem(
                                    doc.getId() + "_started",
                                    NotifItem.SOURCE_ACTIVITY,
                                    started,
                                    false));
                        }

                        String status = journey.containsKey("status")
                                ? (String) journey.get("status") : "";
                        if ("completed".equals(status) && journey.get("endTime") instanceof Number) {
                            Map<String, Object> ended = activityFromJourney(journey, "WALK_ENDED");
                            if (ended != null) {
                                activityItems.add(new NotifItem(
                                        doc.getId() + "_ended",
                                        NotifItem.SOURCE_ACTIVITY,
                                        ended,
                                        false));
                            }
                        }
                    }

                    Collections.sort(activityItems, (a, b) ->
                            Long.compare(timestampOf(b.data), timestampOf(a.data)));
                    if (activityItems.size() > 30) {
                        activityItems.subList(30, activityItems.size()).clear();
                    }

                    if (currentTab == TAB_ACTIVITY) refreshList();
                });
    }

    private Map<String, Object> activityFromJourney(Map<String, Object> journey, String type) {
        Object timestamp = "WALK_ENDED".equals(type)
                ? journey.get("endTime")
                : journey.get("startTime");
        if (!(timestamp instanceof Number)) return null;

        Map<String, Object> activity = new HashMap<>();
        activity.put("type", type);
        activity.put("timestamp", ((Number) timestamp).longValue());
        activity.put("destination", journey.containsKey("destination")
                ? journey.get("destination") : "destination");

        if (journey.get("distanceMeters") instanceof Number) {
            activity.put("distanceMeters", journey.get("distanceMeters"));
        }
        if (journey.get("durationMinutes") instanceof Number) {
            activity.put("durationMinutes", journey.get("durationMinutes"));
        }
        return activity;
    }

    private long timestampOf(Map<String, Object> data) {
        Object timestamp = data.get("timestamp");
        return timestamp instanceof Number ? ((Number) timestamp).longValue() : 0L;
    }

    // ── List management ───────────────────────────────────────────────────────

    private void refreshList() {
        List<NotifItem> source = currentTab == TAB_ALERTS ? alertItems : activityItems;
        adapter.setItems(new ArrayList<>(source));

        boolean empty = source.isEmpty();
        tvEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        rvNotifications.setVisibility(empty ? View.GONE : View.VISIBLE);

        // Update badge on Alerts tab
        long unread = alertItems.stream().filter(n -> n.unread).count();
        TabLayout.Tab alertTab = tabLayout.getTabAt(TAB_ALERTS);
        if (alertTab != null) {
            alertTab.setText(unread > 0 ? "Guardian Alerts (" + unread + ")" : "Guardian Alerts");
        }
    }

    private void markAllRead() {
        List<NotifItem> source = currentTab == TAB_ALERTS ? alertItems : activityItems;
        for (NotifItem item : source) {
            if (item.unread && item.source == NotifItem.SOURCE_ALERT) {
                // Write to Firestore so the walker also sees "acknowledged"
                db.collection("alerts").document(item.docId)
                        .update("acknowledgedBy", FieldValue.arrayUnion(currentUid()));
            }
            item.unread = false;
        }
        refreshList();
    }

    private void clearCurrent() {
        if (currentTab == TAB_ALERTS)   alertItems.clear();
        else                             activityItems.clear();
        refreshList();
    }

    // ── Alert actions ─────────────────────────────────────────────────────────

    private void onViewMap(NotifItem item) {
        String walkerUid  = (String) item.data.get("userId");
        String walkerName = item.data.containsKey("userName")
                ? (String) item.data.get("userName") : "Walker";
        if (walkerUid == null) return;

        Intent intent = new Intent(this, GuardianMapActivity.class);
        intent.putExtra(GuardianMapActivity.EXTRA_WALKER_UID,  walkerUid);
        intent.putExtra(GuardianMapActivity.EXTRA_WALKER_NAME, walkerName);
        intent.putExtra(GuardianMapActivity.EXTRA_LIVE_ALERT_ID, item.docId);
        startActivity(intent);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private String currentUid() {
        return auth.getCurrentUser() != null ? auth.getCurrentUser().getUid() : null;
    }

    // =========================================================================
    // Data model
    // =========================================================================

    static class NotifItem {
        static final int SOURCE_ALERT    = 0;
        static final int SOURCE_ACTIVITY = 1;

        final String              docId;
        final int                 source;
        final Map<String, Object> data;
        boolean                   unread;

        NotifItem(String docId, int source, Map<String, Object> data, boolean unread) {
            this.docId  = docId;
            this.source = source;
            this.data   = data;
            this.unread = unread;
        }
    }

    // =========================================================================
    // Adapter
    // =========================================================================

    interface OnViewMapListener     { void onViewMap(NotifItem item); }

    static class NotifAdapter extends RecyclerView.Adapter<NotifAdapter.VH> {

        private List<NotifItem>          data;
        private final OnViewMapListener     mapListener;
        private final SimpleDateFormat      sdf =
                new SimpleDateFormat("MMM dd, yyyy  hh:mm a", Locale.getDefault());

        NotifAdapter(List<NotifItem> data,
                     OnViewMapListener mapListener) {
            this.data        = data;
            this.mapListener = mapListener;
        }

        void setItems(List<NotifItem> items) {
            this.data = items;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_notification, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            NotifItem item = data.get(position);
            Map<String, Object> d = item.data;

            // Unread indicator
            h.unreadDot.setVisibility(item.unread ? View.VISIBLE : View.INVISIBLE);

            // Timestamp
            Object ts = d.get("timestamp");
            if (ts instanceof Number) {
                h.tvTime.setText(sdf.format(new Date(((Number) ts).longValue())));
            } else {
                h.tvTime.setText("");
            }

            if (item.source == NotifItem.SOURCE_ALERT) {
                bindAlert(h, item, d);
            } else {
                bindActivity(h, item, d);
            }
        }

        // ── Bind: Guardian Alert row ──────────────────────────────────────────

        private void bindAlert(VH h, NotifItem item, Map<String, Object> d) {
            String type = d.containsKey("type") ? (String) d.get("type") : "ALERT";
            h.tvType.setText(alertLabel(type));
            h.tvType.setTextColor(alertColor(type));

            String walkerName = d.containsKey("userName")
                    ? (String) d.get("userName") : "Your walker";
            h.tvName.setText(walkerName);

            h.tvMessage.setText(alertMessage(type, walkerName));

            // Location
            Object lat = d.get("lat"), lng = d.get("lng");
            if (lat instanceof Number && lng instanceof Number) {
                h.tvLocation.setVisibility(View.VISIBLE);
                h.tvLocation.setText(String.format(Locale.getDefault(),
                        "%.5f, %.5f",
                        ((Number) lat).doubleValue(),
                        ((Number) lng).doubleValue()));
            } else {
                h.tvLocation.setVisibility(View.GONE);
            }


            // View Map button
            h.rowActions.setVisibility(View.VISIBLE);
            h.btnMap.setVisibility(View.VISIBLE);
            h.btnMap.setOnClickListener(v -> mapListener.onViewMap(item));

            // Row tap also opens map
            h.itemView.setOnClickListener(v -> mapListener.onViewMap(item));
        }

        // ── Bind: My Activity row ─────────────────────────────────────────────

        private void bindActivity(VH h, NotifItem item, Map<String, Object> d) {
            String type = d.containsKey("type") ? (String) d.get("type") : "";

            if ("WALK_ENDED".equals(type)) {
                h.tvType.setText("✅ Arrived safely");
                h.tvType.setTextColor(android.graphics.Color.parseColor("#2E7D32"));

                float dist = d.containsKey("distanceMeters")
                        ? ((Number) d.get("distanceMeters")).floatValue() : 0f;
                int mins = d.containsKey("durationMinutes")
                        ? ((Number) d.get("durationMinutes")).intValue() : 0;
                String dest = d.containsKey("destination") ? (String) d.get("destination") : "destination";
                h.tvMessage.setText(String.format(Locale.getDefault(),
                        "Arrived at %s — %.1f km in %d min", dest, dist / 1000f, mins));

            } else {
                h.tvType.setText("🚶 Walk started");
                h.tvType.setTextColor(android.graphics.Color.parseColor("#1565C0"));

                String dest = d.containsKey("destination") ? (String) d.get("destination") : "destination";
                h.tvMessage.setText("Walking to " + dest + ". Your guardians were notified.");
            }

            h.tvName.setText("Your walk");
            h.tvLocation.setVisibility(View.GONE);
            h.rowActions.setVisibility(View.GONE);
            h.btnMap.setVisibility(View.GONE);
            h.itemView.setOnClickListener(null);
        }

        @Override
        public int getItemCount() { return data.size(); }

        // ── Label / colour helpers ────────────────────────────────────────────

        private String alertLabel(String type) {
            switch (type) {
                case "PANIC":       return "🚨 PANIC";
                case "QUICK_PANIC": return "🚨 SOS";
                case "STOPPED":     return "⚠ Not Moving";
                case "DEVIATION":   return "⚠ Off Route";
                default:            return "ℹ " + type;
            }
        }

        private String alertMessage(String type, String name) {
            switch (type) {
                case "PANIC":
                case "QUICK_PANIC": return name + " triggered an emergency alert. Check their location now.";
                case "STOPPED":     return name + " has not moved for several minutes.";
                case "DEVIATION":   return name + " has deviated from their planned route.";
                default:            return name + " sent an alert.";
            }
        }

        private int alertColor(String type) {
            switch (type) {
                case "PANIC":
                case "QUICK_PANIC": return android.graphics.Color.parseColor("#B71C1C");
                case "STOPPED":     return android.graphics.Color.parseColor("#E65100");
                case "DEVIATION":   return android.graphics.Color.parseColor("#F57F17");
                default:            return android.graphics.Color.parseColor("#1565C0");
            }
        }

        // ── ViewHolder ────────────────────────────────────────────────────────

        static class VH extends RecyclerView.ViewHolder {
            View     unreadDot, rowActions;
            TextView tvType, tvName, tvMessage, tvTime, tvLocation;
            Button   btnMap;

            VH(View v) {
                super(v);
                unreadDot  = v.findViewById(R.id.unreadDot);
                rowActions = v.findViewById(R.id.rowActions);
                tvType     = v.findViewById(R.id.tvNotifType);
                tvName     = v.findViewById(R.id.tvNotifName);
                tvMessage  = v.findViewById(R.id.tvNotifMessage);
                tvTime     = v.findViewById(R.id.tvNotifTime);
                tvLocation = v.findViewById(R.id.tvNotifLocation);
                btnMap     = v.findViewById(R.id.btnViewMap);
            }
        }
    }
}
