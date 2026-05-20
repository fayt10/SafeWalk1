package com.example.safewalk_;

import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import java.util.*;

public class WalkHistoryActivity extends AppCompatActivity {

    private FirebaseFirestore db;
    private FirebaseAuth auth;

    private TextView tvTotalWalks, tvTotalDistance, tvTotalTime,
            tvNightWalks, tvAvgDuration, tvPanicCount,
            tvDangerTimeInsight, tvDangerRouteInsight, tvSafeRouteInsight;
    private RecyclerView rvWalkHistory;
    private ListenerRegistration journeyListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_walk_history);

        db   = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();

        tvTotalWalks   = findViewById(R.id.tvTotalWalks);
        tvTotalDistance = findViewById(R.id.tvTotalDistance);
        tvTotalTime    = findViewById(R.id.tvTotalTime);
        tvNightWalks   = findViewById(R.id.tvNightWalks);
        tvAvgDuration  = findViewById(R.id.tvAvgDuration);
        tvPanicCount   = findViewById(R.id.tvPanicCount);
        tvDangerTimeInsight  = findViewById(R.id.tvDangerTimeInsight);
        tvDangerRouteInsight = findViewById(R.id.tvDangerRouteInsight);
        tvSafeRouteInsight   = findViewById(R.id.tvSafeRouteInsight);
        rvWalkHistory      = findViewById(R.id.rvWalkHistory);

        rvWalkHistory.setLayoutManager(new LinearLayoutManager(this));

        loadJourneyData();
    }

    private void loadJourneyData() {
        String uid = auth.getCurrentUser() != null ? auth.getCurrentUser().getUid() : null;
        if (uid == null) return;

        if (journeyListener != null) {
            journeyListener.remove();
            journeyListener = null;
        }

        journeyListener = db.collection("journeys")
                .whereEqualTo("userId", uid)
                .addSnapshotListener((snap, e) -> {
                    if (e != null) {
                        Toast.makeText(this,
                                "Failed to load walk history: " + e.getMessage(),
                                Toast.LENGTH_LONG).show();
                        android.util.Log.e("HISTORY", "Failed to load journeys", e);
                        return;
                    }
                    if (snap == null) return;

                    List<Map<String, Object>> journeys = new ArrayList<>();
                    android.util.Log.d("HISTORY", "Docs found: " + snap.size());
                    float totalDist = 0;
                    long totalMins = 0;
                    int nightCount = 0;
                    int panicCount = 0;

                    for (var doc : snap.getDocuments()) {
                        Map<String, Object> data = doc.getData();
                        if (data == null) continue;
                        data.put("journeyId", doc.getId());
                        journeys.add(data);

                        // Aggregate stats
                        Object dist = data.get("distanceMeters");
                        if (dist instanceof Number) totalDist += ((Number) dist).floatValue();

                        Object dur = data.get("durationMinutes");
                        if (dur instanceof Number) totalMins += ((Number) dur).longValue();

                        Object alerts = data.get("alertsTriggered");
                        if (alerts instanceof Number) panicCount += ((Number) alerts).intValue();

                        // Check night walk
                        Object startTs = data.get("startTime");
                        if (startTs instanceof Number) {
                            Calendar cal = Calendar.getInstance();
                            cal.setTimeInMillis(((Number) startTs).longValue());
                            int hour = cal.get(Calendar.HOUR_OF_DAY);
                            if (hour >= 21 || hour < 5) nightCount++;
                        }
                    }

                    int total = journeys.size();
                    long avgMins = total > 0 ? totalMins / total : 0;
                    Collections.sort(journeys, (a, b) ->
                            Long.compare(longValue(b.get("startTime")), longValue(a.get("startTime"))));

                    // Update stats UI
                    tvTotalWalks.setText(String.valueOf(total));
                    tvTotalDistance.setText(String.format("%.1f km", totalDist / 1000));
                    tvTotalTime.setText(totalMins + " min");
                    tvNightWalks.setText(String.valueOf(nightCount));
                    tvAvgDuration.setText(avgMins + " min");
                    tvPanicCount.setText(String.valueOf(panicCount));
                    updateRiskInsights(journeys);

                    // Set adapter
                    rvWalkHistory.setAdapter(new JourneyHistoryAdapter(journeys));
                });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (journeyListener != null) {
            journeyListener.remove();
            journeyListener = null;
        }
    }

    private void updateRiskInsights(List<Map<String, Object>> journeys) {
        if (journeys.isEmpty()) {
            tvDangerTimeInsight.setText("Start walking to build risk patterns over time.");
            tvDangerRouteInsight.setText("No route alerts found yet.");
            tvSafeRouteInsight.setText("No completed safe routes yet.");
            return;
        }

        int[] alertsByTimeBlock = new int[12];
        Map<String, RouteStats> routeStats = new HashMap<>();

        for (Map<String, Object> journey : journeys) {
            int alerts = intValue(journey.get("alertsTriggered"));
            long startTime = longValue(journey.get("startTime"));
            String destination = stringValue(journey.get("destination"), "Unknown destination");
            String status = stringValue(journey.get("status"), "");

            RouteStats stats = routeStats.containsKey(destination)
                    ? routeStats.get(destination)
                    : new RouteStats();
            stats.walks++;
            stats.alerts += alerts;
            if ("completed".equals(status) && alerts == 0) {
                stats.safeWalks++;
            }
            routeStats.put(destination, stats);

            if (alerts > 0 && startTime > 0) {
                Calendar cal = Calendar.getInstance();
                cal.setTimeInMillis(startTime);
                int block = cal.get(Calendar.HOUR_OF_DAY) / 2;
                alertsByTimeBlock[block] += alerts;
            }
        }

        tvDangerTimeInsight.setText(buildDangerTimeInsight(alertsByTimeBlock));
        tvDangerRouteInsight.setText(buildDangerRouteInsight(routeStats));
        tvSafeRouteInsight.setText(buildSafeRouteInsight(routeStats));
    }

    private String buildDangerTimeInsight(int[] alertsByTimeBlock) {
        int bestBlock = -1;
        int bestAlerts = 0;
        for (int i = 0; i < alertsByTimeBlock.length; i++) {
            if (alertsByTimeBlock[i] > bestAlerts) {
                bestAlerts = alertsByTimeBlock[i];
                bestBlock = i;
            }
        }

        if (bestAlerts == 0) {
            return "No alert-heavy time of day found yet.";
        }

        int startHour = bestBlock * 2;
        int endHour = startHour + 2;
        return "Most alerts occur between "
                + formatHour(startHour) + " - " + formatHour(endHour)
                + ".";
    }

    private String buildDangerRouteInsight(Map<String, RouteStats> routeStats) {
        String riskiestRoute = null;
        RouteStats riskiestStats = null;

        for (Map.Entry<String, RouteStats> entry : routeStats.entrySet()) {
            RouteStats stats = entry.getValue();
            if (stats.alerts <= 0) continue;

            if (riskiestStats == null
                    || stats.alerts > riskiestStats.alerts
                    || (stats.alerts == riskiestStats.alerts && stats.walks > riskiestStats.walks)) {
                riskiestRoute = entry.getKey();
                riskiestStats = stats;
            }
        }

        if (riskiestStats == null) {
            return "No dangerous route found yet.";
        }

        return "Your route to " + riskiestRoute + " triggered "
                + riskiestStats.alerts + pluralize(" alert", riskiestStats.alerts)
                + ".";
    }

    private String buildSafeRouteInsight(Map<String, RouteStats> routeStats) {
        String safestRoute = null;
        RouteStats safestStats = null;

        for (Map.Entry<String, RouteStats> entry : routeStats.entrySet()) {
            RouteStats stats = entry.getValue();
            if (stats.alerts != 0 || stats.safeWalks == 0) continue;

            if (safestStats == null || stats.safeWalks > safestStats.safeWalks) {
                safestRoute = entry.getKey();
                safestStats = stats;
            }
        }

        if (safestStats == null) {
            return "No alert-free route found yet.";
        }

        return "Your route to " + safestRoute + " has 0 alerts across "
                + safestStats.safeWalks + pluralize(" completed walk", safestStats.safeWalks)
                + ".";
    }

    private int intValue(Object value) {
        return value instanceof Number ? ((Number) value).intValue() : 0;
    }

    private long longValue(Object value) {
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }

    private String stringValue(Object value, String fallback) {
        return value instanceof String && !((String) value).trim().isEmpty()
                ? ((String) value).trim()
                : fallback;
    }

    private String pluralize(String word, int count) {
        return count == 1 ? word : word + "s";
    }

    private String formatHour(int hour24) {
        int normalized = hour24 % 24;
        int hour12 = normalized % 12;
        if (hour12 == 0) hour12 = 12;
        return hour12 + (normalized < 12 ? " AM" : " PM");
    }

    private static class RouteStats {
        int walks = 0;
        int alerts = 0;
        int safeWalks = 0;
    }
}
