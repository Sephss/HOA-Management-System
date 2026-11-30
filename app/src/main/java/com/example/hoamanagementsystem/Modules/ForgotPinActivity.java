package com.example.hoamanagementsystem.Modules;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.view.animation.CycleInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.hoamanagementsystem.FirebaseServices.FirebaseAuthManager;
import com.example.hoamanagementsystem.FirebaseServices.FirebaseDatabaseManager;
import com.example.hoamanagementsystem.FirebaseServices.callback.RegisterHomeownerRenterCallback;
import com.example.hoamanagementsystem.FirebaseServices.callback.UpdateUserCallback;
import com.example.hoamanagementsystem.Model.HomeOwnerRentersModel;
import com.example.hoamanagementsystem.R;
import com.example.hoamanagementsystem.Session.UserSession;
import com.google.firebase.auth.FirebaseUser;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ForgotPinActivity extends AppCompatActivity {

    private static final int PIN_LENGTH = 4;

    // All three phases happen inside this one activity
    private enum Phase { VERIFY, CREATE, CONFIRM }

    private Phase phase = Phase.VERIFY;

    // Phase 1 views
    private View layoutVerify;
    private EditText etEmail, etPassword;
    private TextView btnVerify, tvBack;

    // Phase 2 and 3 views
    private View layoutNewPin, layoutDots;
    private View[] dots;
    private TextView tvStep, tvError;

    // Shared views
    private TextView tvTitle, tvSubtitle;

    private final StringBuilder pin = new StringBuilder();
    private String firstPin = "";
    private boolean isBusy = false;

    // PBKDF2 hashing is slow on purpose, so it runs off the UI thread
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_forgot_pin);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            // Include the keyboard (ime) so the form is never hidden behind it
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        initViews();
        setupVerifyPhase();
        setupKeypad();
        showPhase(Phase.VERIFY);
    }

    private void initViews() {
        tvTitle = findViewById(R.id.tvTitle);
        tvSubtitle = findViewById(R.id.tvSubtitle);

        layoutVerify = findViewById(R.id.layoutVerify);
        etEmail = findViewById(R.id.etEmail);
        etPassword = findViewById(R.id.etPassword);
        btnVerify = findViewById(R.id.btnVerify);
        tvBack = findViewById(R.id.tvBack);

        layoutNewPin = findViewById(R.id.layoutNewPin);
        layoutDots = findViewById(R.id.layoutDots);
        tvStep = findViewById(R.id.tvStep);
        tvError = findViewById(R.id.tvError);

        dots = new View[]{
                findViewById(R.id.dot1),
                findViewById(R.id.dot2),
                findViewById(R.id.dot3),
                findViewById(R.id.dot4)
        };
    }

    // ---------------------------------------------------------------
    // Phase 1: re-authenticate the user
    // ---------------------------------------------------------------

    private void setupVerifyPhase() {
        tvBack.setOnClickListener(v -> finish());
        btnVerify.setOnClickListener(v -> verifyIdentity());
    }

    private void verifyIdentity() {
        if (isBusy) return;

        String email = etEmail.getText().toString().trim();
        String password = etPassword.getText().toString();

        if (email.isEmpty()) {
            etEmail.setError("Email is required");
            etEmail.requestFocus();
            return;
        }
        if (password.isEmpty()) {
            etPassword.setError("Password is required");
            etPassword.requestFocus();
            return;
        }

        FirebaseUser user = FirebaseAuthManager.getCurrentUser();
        if (user == null) {
            Toast.makeText(this, "Session expired. Please log in again.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        // The email must belong to the account that is currently signed in
        if (user.getEmail() == null || !email.equalsIgnoreCase(user.getEmail())) {
            etEmail.setError("This email does not match your account");
            etEmail.requestFocus();
            return;
        }

        setVerifying(true);

        FirebaseAuthManager.reauthenticateUser(email, password, new RegisterHomeownerRenterCallback() {
            @Override
            public void onSuccess(String success) {
                if (isFinishing() || isDestroyed()) return;
                setVerifying(false);
                etPassword.setText("");     // don't keep the password around
                hideKeyboard();
                showPhase(Phase.CREATE);
            }

            @Override
            public void onFailure(String failed) {
                if (isFinishing() || isDestroyed()) return;
                setVerifying(false);
                Toast.makeText(ForgotPinActivity.this, failed, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void setVerifying(boolean verifying) {
        isBusy = verifying;
        btnVerify.setEnabled(!verifying);
        btnVerify.setAlpha(verifying ? 0.6f : 1f);
        btnVerify.setText(verifying ? "VERIFYING..." : "VERIFY");
    }

    // ---------------------------------------------------------------
    // Phase 2 and 3: new PIN, then confirm it
    // ---------------------------------------------------------------

    private void setupKeypad() {
        int[] digitIds = {
                R.id.btn0, R.id.btn1, R.id.btn2, R.id.btn3, R.id.btn4,
                R.id.btn5, R.id.btn6, R.id.btn7, R.id.btn8, R.id.btn9
        };

        for (int id : digitIds) {
            TextView key = findViewById(id);
            key.setOnClickListener(v -> addDigit(((TextView) v).getText().toString()));
        }

        findViewById(R.id.btnDelete).setOnClickListener(v -> deleteDigit());
    }

    private void addDigit(String digit) {
        if (isBusy || pin.length() >= PIN_LENGTH) return;

        tvError.setVisibility(View.INVISIBLE);
        pin.append(digit);
        updateDots();
        popDot(pin.length() - 1);

        if (pin.length() == PIN_LENGTH) {
            // Small delay so the 4th dot is visible before moving on
            layoutDots.postDelayed(this::onPinEntered, 200);
        }
    }

    private void deleteDigit() {
        if (isBusy || pin.length() == 0) return;
        pin.deleteCharAt(pin.length() - 1);
        updateDots();
    }

    private void onPinEntered() {
        if (phase == Phase.CREATE) {
            firstPin = pin.toString();
            clearPin();
            showPhase(Phase.CONFIRM);
        } else if (phase == Phase.CONFIRM) {
            if (pin.toString().equals(firstPin)) {
                saveNewPin(firstPin);
            } else {
                showMismatch();
            }
        }
    }

    /** Hash the new PIN, then save only the hash to users/{uid}/fourDigitPin. */
    private void saveNewPin(String newPin) {
        String uid = FirebaseAuthManager.getCurrentUserUid();
        if (uid == null) {
            Toast.makeText(this, "Session expired. Please log in again.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        isBusy = true;
        tvSubtitle.setText("Saving your new PIN...");

        executor.execute(() -> {
            final String hashedPin;
            try {
                hashedPin = com.example.hoamanagementsystem.Modules.PinHasher.hash(newPin);
            } catch (Exception e) {
                runOnUiThread(() -> onSaveFailed("Something went wrong. Please try again."));
                return;
            }

            runOnUiThread(() ->
                    FirebaseDatabaseManager.updateFourDigitPin(uid, hashedPin, new UpdateUserCallback() {
                        @Override
                        public void onSuccess(String message) {
                            if (isFinishing() || isDestroyed()) return;

                            // Keep the in-memory session in sync with the new hash
                            HomeOwnerRentersModel current = UserSession.getInstance().getCurrentUser();
                            if (current != null) {
                                current.setFourDigitPin(hashedPin);
                            }

                            Toast.makeText(ForgotPinActivity.this,
                                    "PIN updated successfully.", Toast.LENGTH_SHORT).show();
                            finish(); // back to the Enter PIN screen
                        }

                        @Override
                        public void onFailure(String message) {
                            if (isFinishing() || isDestroyed()) return;
                            onSaveFailed(message);
                        }
                    }));
        });
    }

    private void onSaveFailed(String message) {
        isBusy = false;
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        firstPin = "";
        clearPin();
        showPhase(Phase.CREATE);
    }

    // ---------------------------------------------------------------
    // UI / animations
    // ---------------------------------------------------------------

    private void showPhase(Phase newPhase) {
        phase = newPhase;

        switch (newPhase) {
            case VERIFY:
                tvTitle.setText("Forgot your PIN?");
                tvSubtitle.setText("Confirm it's you by entering your account email and password.");
                layoutVerify.setVisibility(View.VISIBLE);
                layoutNewPin.setVisibility(View.GONE);
                break;

            case CREATE:
                tvTitle.setText("Create new PIN");
                tvSubtitle.setText("Choose a new 4-digit PIN.");
                tvStep.setText("Step 1 of 2");
                layoutVerify.setVisibility(View.GONE);
                layoutNewPin.setVisibility(View.VISIBLE);
                break;

            case CONFIRM:
                tvTitle.setText("Confirm new PIN");
                tvSubtitle.setText("Enter the same 4-digit PIN again.");
                tvStep.setText("Step 2 of 2");
                layoutVerify.setVisibility(View.GONE);
                layoutNewPin.setVisibility(View.VISIBLE);
                break;
        }
    }

    private void showMismatch() {
        tvError.setVisibility(View.VISIBLE);

        ObjectAnimator shake = ObjectAnimator.ofFloat(layoutDots, "translationX", 0f, 24f);
        shake.setInterpolator(new CycleInterpolator(4));
        shake.setDuration(400);
        shake.start();

        // After the shake, clear everything and go back to step 1
        layoutDots.postDelayed(() -> {
            firstPin = "";
            clearPin();
            showPhase(Phase.CREATE);
        }, 400);
    }

    private void updateDots() {
        for (int i = 0; i < dots.length; i++) {
            dots[i].setBackgroundResource(
                    i < pin.length() ? R.drawable.pin_dot_filled : R.drawable.pin_dot_empty);
        }
    }

    private void popDot(int index) {
        View dot = dots[index];
        dot.setScaleX(0.6f);
        dot.setScaleY(0.6f);
        dot.animate().scaleX(1f).scaleY(1f).setDuration(150).start();
    }

    private void clearPin() {
        pin.setLength(0);
        updateDots();
    }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
            focus.clearFocus();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}