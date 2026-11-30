package com.example.hoamanagementsystem.FirebaseServices;

import android.os.Handler;
import android.os.Looper;

import com.example.hoamanagementsystem.Model.ErrorTicketEntry;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public class FirebaseTicketDuplicateManager {

    private static final long CHECK_TIMEOUT_MS = 10_000;
    private static final int CANDIDATES_PER_TOKEN = 25;
    private static final int MAX_STORED_TITLE = 120;

    public static final class DuplicateMatch {
        public final String ticketId;
        public final String userId;
        public final String title;
        public final boolean isOwn;
        public final boolean exact;

        DuplicateMatch(String ticketId, String userId, String title, boolean isOwn, boolean exact) {
            this.ticketId = ticketId;
            this.userId = userId;
            this.title = title;
            this.isOwn = isOwn;
            this.exact = exact;
        }
    }

    public interface DuplicateCallback {
        void onResult(DuplicateMatch match); // null when there is no duplicate
        void onError(String message);
    }

    public interface SaveCallback {
        void onSuccess();
        void onFailure(Exception e);
    }

    private static DatabaseReference index() {
        return FirebaseDatabase.getInstance().getReference("ticketIndex");
    }

    // ---------------------------------------------------------------- CHECK

    public static void checkDuplicate(String uid, String category, String title,
                                      String description, DuplicateCallback callback) {
        com.example.hoamanagementsystem.FirebaseServices.TicketTextUtil.Profile profile = com.example.hoamanagementsystem.FirebaseServices.TicketTextUtil.profile(category, title, description);

        if (profile.all.size() < com.example.hoamanagementsystem.FirebaseServices.TicketTextUtil.MIN_TOKENS) {
            callback.onError("Please add more detail (which screen, what happened) so we can check for similar tickets.");
            return;
        }
        new Checker(uid, com.example.hoamanagementsystem.FirebaseServices.TicketTextUtil.categoryKey(category), profile, callback).start();
    }

    private static class Checker {
        private final String uid;
        private final String cat;
        private final com.example.hoamanagementsystem.FirebaseServices.TicketTextUtil.Profile profile;
        private final DuplicateCallback callback;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Map<String, DataSnapshot> candidates = new LinkedHashMap<>();
        private final Runnable timeout;

        private int pending;
        private boolean finished = false;
        private DataSnapshot exact = null;

        Checker(String uid, String cat, com.example.hoamanagementsystem.FirebaseServices.TicketTextUtil.Profile profile, DuplicateCallback callback) {
            this.uid = uid;
            this.cat = cat;
            this.profile = profile;
            this.callback = callback;
            this.pending = 1 + profile.queryTokens.size();
            this.timeout = () -> fail("The check took too long. Please check your connection and try again.");
        }

        void start() {
            handler.postDelayed(timeout, CHECK_TIMEOUT_MS);

            // 1) exact duplicate: one direct lookup
            index().child("exact").child(profile.exactHash).get().addOnCompleteListener(task -> {
                if (!task.isSuccessful() || task.getResult() == null) {
                    fail("Unable to check for similar tickets. Please try again.");
                    return;
                }
                exact = task.getResult();
                partDone();
            });

            // 2) similar duplicates: newest entries for each distinctive keyword
            for (String token : profile.queryTokens) {
                index().child("tokens").child(cat).child(token)
                        .limitToLast(CANDIDATES_PER_TOKEN)
                        .get()
                        .addOnCompleteListener(task -> {
                            if (!task.isSuccessful() || task.getResult() == null) {
                                fail("Unable to check for similar tickets. Please try again.");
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
            finished = true;
            handler.removeCallbacks(timeout);
            callback.onResult(evaluate());
        }

        private void fail(String message) {
            if (finished) return;
            finished = true;
            handler.removeCallbacks(timeout);
            callback.onError(message);
        }

        private DuplicateMatch evaluate() {
            if (exact != null && exact.exists()) return toMatch(exact, true);

            DataSnapshot best = null;
            double bestScore = 0;
            for (DataSnapshot candidate : candidates.values()) {
                Set<String> all = com.example.hoamanagementsystem.FirebaseServices.TicketTextUtil.split(candidate.child("sig").getValue(String.class));
                Set<String> tt = com.example.hoamanagementsystem.FirebaseServices.TicketTextUtil.split(candidate.child("tt").getValue(String.class));
                if (!com.example.hoamanagementsystem.FirebaseServices.TicketTextUtil.isSimilar(profile, all, tt)) continue;

                double score = com.example.hoamanagementsystem.FirebaseServices.TicketTextUtil.jaccard(profile.all, all);
                if (best == null || score > bestScore) {
                    best = candidate;
                    bestScore = score;
                }
            }
            return best == null ? null : toMatch(best, false);
        }

        private DuplicateMatch toMatch(DataSnapshot snap, boolean isExact) {
            String ownerId = snap.child("userId").getValue(String.class);
            return new DuplicateMatch(
                    snap.child("ticketId").getValue(String.class),
                    ownerId,
                    snap.child("title").getValue(String.class),
                    uid != null && uid.equals(ownerId),
                    isExact);
        }
    }

    // ----------------------------------------------------------------- SAVE

    /**
     * Saves the ticket and its index entries in ONE atomic write.
     * If an identical ticket was submitted by someone else a moment ago,
     * the rules reject the whole write and nothing is saved.
     */
    public static void saveTicketWithIndex(String uid, String ticketId, String category,
                                           String title, String description,
                                           ErrorTicketEntry entry, SaveCallback callback) {
        com.example.hoamanagementsystem.FirebaseServices.TicketTextUtil.Profile profile = com.example.hoamanagementsystem.FirebaseServices.TicketTextUtil.profile(category, title, description);
        String cat = com.example.hoamanagementsystem.FirebaseServices.TicketTextUtil.categoryKey(category);

        Map<String, Object> indexEntry = new HashMap<>();
        indexEntry.put("userId", uid);
        indexEntry.put("ticketId", ticketId);
        indexEntry.put("title", title.length() > MAX_STORED_TITLE ? title.substring(0, MAX_STORED_TITLE) : title);
        indexEntry.put("tt", profile.titleJoined);
        indexEntry.put("sig", profile.signature);
        indexEntry.put("ts", System.currentTimeMillis());

        Map<String, Object> updates = new HashMap<>();
        updates.put("errorTicketing/" + uid + "/" + ticketId, entry);
        updates.put("ticketIndex/exact/" + profile.exactHash, indexEntry);
        for (String token : profile.indexTokens) {
            updates.put("ticketIndex/tokens/" + cat + "/" + token + "/" + ticketId, indexEntry);
        }

        FirebaseDatabase.getInstance().getReference().updateChildren(updates)
                .addOnSuccessListener(unused -> callback.onSuccess())
                .addOnFailureListener(callback::onFailure);
    }
}