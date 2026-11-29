package com.example.hoamanagementsystem.FirebaseServices;

import android.os.Handler;
import android.os.Looper;

import com.example.hoamanagementsystem.FirebaseServices.callback.LocationCheckerCallback;
import com.example.hoamanagementsystem.Model.LocationCheckerModel;
import com.example.hoamanagementsystem.utls.LocationKeyUtil;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.concurrent.atomic.AtomicBoolean;

public class FirebaseLocationChckerManager {

    private static final long CHECK_TIMEOUT_MS = 10_000;

    public interface DuplicateCheckCallback {
        // existing is the matching record when isDuplicate is true (can be null if it couldn't be parsed)
        void onResult(boolean isDuplicate, LocationCheckerModel existing);
        void onError(String message);
    }

    private static DatabaseReference getDatabase() {
        return FirebaseDatabase.getInstance().getReference("locationCheck");
    }

    public static void saveUserLocation(LocationCheckerModel data, LocationCheckerCallback callback) {
        getDatabase().child(data.getUserID()).setValue(data).addOnSuccessListener(task -> {
            callback.onSuccess("");
        }).addOnFailureListener(g -> {
            callback.onFailure("");
        });
    }

    public static void checkDuplicateLocation(String block, String lot, String street,
                                              String phase, DuplicateCheckCallback callback) {
        String key = LocationKeyUtil.buildKey(block, lot, street, phase);
        if (key == null) {
            callback.onError("Please complete block, lot, street, and phase.");
            return;
        }

        AtomicBoolean finished = new AtomicBoolean(false);
        Handler handler = new Handler(Looper.getMainLooper());

        Runnable timeout = () -> {
            if (finished.compareAndSet(false, true)) {
                callback.onError("The check took too long. Please check your connection and try again.");
            }
        };
        handler.postDelayed(timeout, CHECK_TIMEOUT_MS);

        getDatabase()
                .orderByChild("locationKey")
                .equalTo(key)
                .limitToFirst(1)
                .get()
                .addOnCompleteListener(task -> {
                    if (!finished.compareAndSet(false, true)) return;
                    handler.removeCallbacks(timeout);

                    if (!task.isSuccessful() || task.getResult() == null) {
                        callback.onError("Unable to verify location. Please try again.");
                        return;
                    }

                    DataSnapshot result = task.getResult();
                    if (!result.exists()) {
                        callback.onResult(false, null);
                        return;
                    }

                    LocationCheckerModel existing = null;
                    for (DataSnapshot child : result.getChildren()) {
                        existing = child.getValue(LocationCheckerModel.class);
                        break;
                    }
                    callback.onResult(true, existing);
                });
    }
}