package com.example.hoamanagementsystem.Modules;

import android.animation.ObjectAnimator;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.animation.CycleInterpolator;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.hoamanagementsystem.Model.HomeOwnerRentersModel;
import com.example.hoamanagementsystem.R;
import com.example.hoamanagementsystem.Session.UserSession;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class EnterPinActivity extends AppCompatActivity {
    private HomeOwnerRentersModel currentUser;
    private static final int PIN_LENGTH = 4;
    private String theRole, theUid, theFullName, theEmail, theBlock, theLot, theStreet, theLavanyaPhaseType, theImage;

    // The digits the user has typed so far
    private final StringBuilder pin = new StringBuilder();

    // PBKDF2 is slow on purpose, so verify on a background thread
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private View[] dots;
    private View layoutDots;
    private TextView tvError, tvForgotPin;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_enter_pin);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        initViews();
        setupKeypad();
    }

    private void initViews() {
        dots = new View[]{
                findViewById(R.id.dot1),
                findViewById(R.id.dot2),
                findViewById(R.id.dot3),
                findViewById(R.id.dot4)
        };
        layoutDots = findViewById(R.id.layoutDots);
        tvError = findViewById(R.id.tvError);
        tvForgotPin = findViewById(R.id.tvForgotPin);

        currentUser = UserSession.getInstance().getCurrentUser();

        Intent datas = getIntent();
        theRole = datas.getStringExtra("role");
        theUid = datas.getStringExtra("uid");
        theFullName = datas.getStringExtra("name");
        theEmail = datas.getStringExtra("email");
        theBlock = datas.getStringExtra("block");
        theLot = datas.getStringExtra("lot");
        theStreet = datas.getStringExtra("street");
        theLavanyaPhaseType = datas.getStringExtra("lavanyaPhaseType");
        theImage = datas.getStringExtra("image");

        tvForgotPin.setOnClickListener(d -> {
            Intent intent = new Intent(EnterPinActivity.this, ForgotPinActivity.class);
            startActivity(intent);
        });
    }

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

    // ---------------------------------------------------------------
    // Input handling
    // ---------------------------------------------------------------

    private void addDigit(String digit) {
        if (pin.length() >= PIN_LENGTH) return; // also blocks input while verifying

        tvError.setVisibility(View.INVISIBLE);
        pin.append(digit);
        updateDots();
        popDot(pin.length() - 1);

        if (pin.length() == PIN_LENGTH) {
            onPinComplete(pin.toString());
        }
    }

    private void deleteDigit() {
        if (pin.length() == 0) return;
        pin.deleteCharAt(pin.length() - 1);
        updateDots();
    }

    /**
     * Called automatically once all 4 digits are entered.
     * Compares the typed PIN with the hashed PIN stored in currentUser.
     */
    private void onPinComplete(String enteredPin) {
        // Session lost (e.g. app was killed): send the user back to login
        if (currentUser == null || currentUser.getFourDigitPin() == null) {
            Toast.makeText(this, "Session expired. Please log in again.", Toast.LENGTH_SHORT).show();
            // TODO: startActivity(new Intent(this, LoginActivity.class)); finish();
            return;
        }

        final String storedHash = currentUser.getFourDigitPin();

        executor.execute(() -> {
            boolean matched = com.example.hoamanagementsystem.Modules.PinHasher.verify(enteredPin, storedHash);

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;

                if (matched) {
                    goToHome();
                } else {
                    showWrongPin();
                }
            });
        });
    }

    private void goToHome() {
        // TODO: rename HomeActivity if your home page class is called something else
        Intent intent = new Intent(this, HomePage.class);
        intent.putExtra("role", theRole);
        intent.putExtra("uid", theUid);
        intent.putExtra("name", theFullName);
        intent.putExtra("email", theEmail);
        intent.putExtra("block", theBlock);
        intent.putExtra("lot", theLot);
        intent.putExtra("street", theStreet);
        intent.putExtra("lavanyaPhaseType", theLavanyaPhaseType);
        intent.putExtra("image", theImage);
        startActivity(intent);
        finish();
    }

    // ---------------------------------------------------------------
    // Animations / UI
    // ---------------------------------------------------------------

    private void updateDots() {
        for (int i = 0; i < dots.length; i++) {
            dots[i].setBackgroundResource(
                    i < pin.length() ? R.drawable.pin_dot_filled : R.drawable.pin_dot_empty);
        }
    }

    /** Small "pop" when a dot gets filled. */
    private void popDot(int index) {
        View dot = dots[index];
        dot.setScaleX(0.6f);
        dot.setScaleY(0.6f);
        dot.animate().scaleX(1f).scaleY(1f).setDuration(150).start();
    }

    /** Wrong PIN: shakes the dots, shows the error, clears the input. */
    private void showWrongPin() {
        tvError.setVisibility(View.VISIBLE);

        ObjectAnimator shake = ObjectAnimator.ofFloat(layoutDots, "translationX", 0f, 24f);
        shake.setInterpolator(new CycleInterpolator(4));
        shake.setDuration(400);
        shake.start();

        layoutDots.postDelayed(this::clearPin, 400);
    }

    /** Clears all entered digits. */
    private void clearPin() {
        pin.setLength(0);
        updateDots();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}