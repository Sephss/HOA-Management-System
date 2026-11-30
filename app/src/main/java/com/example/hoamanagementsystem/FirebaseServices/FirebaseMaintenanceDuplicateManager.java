package com.example.hoamanagementsystem.FirebaseServices;

import android.os.Handler;
import android.os.Looper;

import com.example.hoamanagementsystem.FirebaseServices.callback.SubmitMaintenanceCallback;
import com.example.hoamanagementsystem.Model.MaintenanceModel;
import com.example.hoamanagementsystem.utls.MaintenanceTextUtil;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class FirebaseMaintenanceDuplicateManager {

    private static final long CHECK_TIMEOUT_MS = 10_000;
    private static final int CANDIDATES_PER_TOKEN = 25;
    private static final int VERIFY_TOP = 3;

    // Requests in these statuses no longer block new reports (keep in sync with your admin side)
    private static final Set<String> CLOSED_STATUSES = new HashSet<>(Arrays.asList(
            "resolved", "rejected", "cancelled", "completed", "declined"));

    public static final class DuplicateMatch {
        public final String maintenanceId;
        public final String ticketNumber;
        public final String title;
        public final String status;
        public final boolean isOwn;
        public final boolean exact;

        DuplicateMatch(String maintenanceId, String ticketNumber, String title,
                       String status, boolean isOwn, boolean exact) {
            this.maintenanceId = maintenanceId;
            this.ticketNumber = ticketNumber;
            this.title = title;
            this.status = status;
            this.isOwn = isOwn;
            this.exact = exact;
        }
    }

    public interface DuplicateCallback {
        void onResult(DuplicateMatch match); // null when there is no duplicate
        void onError(String message);
    }

    private static DatabaseReference root() {
        return FirebaseDatabase.getInstance().getReference();
    }

    private static DatabaseReference index() {
        return root().child("maintenanceIndex");
    }

    // ---------------------------------------------------------------- CHECK

    public static void checkDuplicate(String uid, String type, String title, String description,
                                      String location, DuplicateCallback callback) {
        MaintenanceTextUtil.Profile profile =
                MaintenanceTextUtil.profile(type, title, description, location);

        if (profile.location.isEmpty()) {
            callback.onError("Please enter a more specific location (block, lot, street, or landmark).");
            return;
        }
        if (profile.issue.size() < MaintenanceTextUtil.MIN_ISSUE_TOKENS) {
            callback.onError("Please describe the problem in more detail so we can check for similar requests.");
            return;
        }
        new Checker(uid, profile, callback).start();
    }

    private static class Scored {
        final String id;
        final double score;
        final boolean exact;

        Scored(String id, double score, boolean exact) {
            this.id = id;
            this.score = score;
            this.exact = exact;
        }
    }

    private static class Checker {
        private final String uid;
        private final MaintenanceTextUtil.Profile profile;
        private final DuplicateCallback callback;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Map<String, DataSnapshot> candidates = new LinkedHashMap<>();
        private final Runnable timeout;

        private int pending;
        private boolean finished = false;
        private DataSnapshot exact = null;

        Checker(String uid, MaintenanceTextUtil.Profile profile, DuplicateCallback callback) {
            this.uid = uid;
            this.profile = profile;
            this.callback = callback;
            this.pending = 1 + profile.queryTokens.size();
            this.timeout = () -> finish(null, "The check took too long. Please check your connection and try again.");
        }

        void start() {
            handler.postDelayed(timeout, CHECK_TIMEOUT_MS);

            // 1) exact duplicate: one direct lookup
            index().child("exact").child(profile.exactHash).get().addOnCompleteListener(task -> {
                if (!task.isSuccessful() || task.getResult() == null) {
                    finish(null, "Unable to check for similar requests. Please try again.");
                    return;
                }
                exact = task.getResult();
                partDone();
            });

            // 2) similar duplicates: newest entries per keyword, inside the same type
            for (String token : profile.queryTokens) {
                index().child("tokens").child(profile.typeKey).child(token)
                        .limitToLast(CANDIDATES_PER_TOKEN)
                        .get()
                        .addOnCompleteListener(task -> {
                            if (!task.isSuccessful() || task.getResult() == null) {
                                finish(null, "Unable to check for similar requests. Please try again.");
                                return;
                            }
                            for (DataSnapshot child : task.getResult().getChildren()) {
                                if (child.getKey() != null) candidates.putIfAbsent(child.getKey(), child);
                            }
                            partDone();
                        });
            }
        }

        private void partDone() {
            if (finished) return;
            if (--pending > 0) return;
            evaluate();
        }

        private void evaluate() {
            List<Scored> scored = new ArrayList<>();
            Set<String> seen = new HashSet<>();

            if (exact != null && exact.exists()) {
                String id = exact.child("maintenanceID").getValue(String.class);
                if (id != null) {
                    scored.add(new Scored(id, 2.0, true));
                    seen.add(id);
                }
            }

            for (DataSnapshot c : candidates.values()) {
                String id = c.getKey();
                if (id == null || seen.contains(id)) continue;

                Set<String> iss = MaintenanceTextUtil.split(c.child("iss").getValue(String.class));
                Set<String> tt = MaintenanceTextUtil.split(c.child("tt").getValue(String.class));
                Set<String> loc = MaintenanceTextUtil.split(c.child("loc").getValue(String.class));
                Map<String, String> keyed = MaintenanceTextUtil.parseKeyed(c.child("key").getValue(String.class));

                if (!MaintenanceTextUtil.isSimilar(profile, iss, tt, loc, keyed)) continue;

                double score = MaintenanceTextUtil.jaccard(profile.issue, iss)
                        + MaintenanceTextUtil.jaccard(profile.location, loc);
                scored.add(new Scored(id, score, false));
            }

            if (scored.isEmpty()) {
                finish(null, null);
                return;
            }

            Collections.sort(scored, (a, b) -> Double.compare(b.score, a.score));
            verify(scored.subList(0, Math.min(VERIFY_TOP, scored.size())));
        }

        // Re-read the real request: ignore ones that were resolved, rejected, or deleted
        private void verify(List<Scored> top) {
            final DataSnapshot[] results = new DataSnapshot[top.size()];
            final int[] remaining = {top.size()};

            for (int i = 0; i < top.size(); i++) {
                final int index = i;
                root().child("Maintenance").child(top.get(i).id).get()
                        .addOnCompleteListener(task -> {
                            if (finished) return;
                            if (!task.isSuccessful() || task.getResult() == null) {
                                finish(null, "Unable to check for similar requests. Please try again.");
                                return;
                            }
                            results[index] = task.getResult();
                            if (--remaining[0] == 0) pick(top, results);
                        });
            }
        }

        private void pick(List<Scored> top, DataSnapshot[] results) {
            for (int i = 0; i < top.size(); i++) {
                DataSnapshot snap = results[i];
                if (snap == null || !snap.exists()) continue;

                String status = snap.child("maintenanceStatus").getValue(String.class);
                if (status != null && CLOSED_STATUSES.contains(status.trim().toLowerCase(Locale.ROOT))) continue;

                String ownerId = snap.child("submitterID").getValue(String.class);
                finish(new DuplicateMatch(
                        top.get(i).id,
                        snap.child("maintenanceTicket").getValue(String.class),
                        snap.child("maintenanceTitle").getValue(String.class),
                        status,
                        uid != null && uid.equals(ownerId),
                        top.get(i).exact), null);
                return;
            }
            finish(null, null);
        }

        private void finish(DuplicateMatch match, String error) {
            if (finished) return;
            finished = true;
            handler.removeCallbacks(timeout);
            if (error != null) callback.onError(error);
            else callback.onResult(match);
        }
    }

    // ----------------------------------------------------------------- SAVE

    /**
     * Saves the request and its index entries in ONE atomic write.
     * If an identical open request was submitted by someone else a moment ago,
     * the rules reject the whole write and nothing is saved.
     */
    public static void saveWithIndex(MaintenanceModel data, SubmitMaintenanceCallback callback) {
        String id = root().child("Maintenance").push().getKey();
        if (id == null) {
            callback.onFailure("Failed to create request. Please try again.");
            return;
        }
        data.setMaintenanceID(id);

        MaintenanceTextUtil.Profile profile = MaintenanceTextUtil.profile(
                data.getMaintenanceType(), data.getMaintenanceTitle(),
                data.getFullDescription(), data.getExactLocation());

        Map<String, Object> indexEntry = new HashMap<>();
        indexEntry.put("submitterID", data.getSubmitterID());
        indexEntry.put("maintenanceID", id);
        indexEntry.put("iss", profile.issueJoined);
        indexEntry.put("tt", profile.titleJoined);
        indexEntry.put("loc", profile.locationJoined);
        indexEntry.put("key", profile.keyedJoined);
        indexEntry.put("ts", System.currentTimeMillis());

        Map<String, Object> updates = new HashMap<>();
        updates.put("Maintenance/" + id, data);
        updates.put("maintenanceIndex/exact/" + profile.exactHash, indexEntry);
        for (String token : profile.indexTokens) {
            updates.put("maintenanceIndex/tokens/" + profile.typeKey + "/" + token + "/" + id, indexEntry);
        }

        root().updateChildren(updates)
                .addOnSuccessListener(unused -> callback.onSuccess("Maintenance request submitted"))
                .addOnFailureListener(e -> {
                    String msg = e.getMessage() != null && e.getMessage().toLowerCase(Locale.ROOT).contains("permission")
                            ? "This may have just been reported by someone else. Please try again."
                            : "Failed to submit request: " + e.getMessage();
                    callback.onFailure(msg);
                });
    }
}