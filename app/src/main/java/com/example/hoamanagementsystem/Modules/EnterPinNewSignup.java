package com.example.hoamanagementsystem.Modules;

import android.animation.ObjectAnimator;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.animation.CycleInterpolator;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.hoamanagementsystem.R;
import com.example.hoamanagementsystem.SignupPageFinish;

public class EnterPinNewSignup extends AppCompatActivity {

    // Key used to read the PIN in the next activity:
    // String pin = getIntent().getStringExtra(EnterPinNewSignup.EXTRA_PIN);
    public static final String EXTRA_PIN = "extra_pin";
    private String firstname, middlename, lastname, phonenumber, email, password;

    private static final int PIN_LENGTH = 4;

    private enum Step { CREATE, CONFIRM }

    private Step currentStep = Step.CREATE;

    private final StringBuilder pin = new StringBuilder();
    private String firstPin = "";

    private View[] dots;
    private View layoutDots;
    private TextView tvTitle, tvSubtitle, tvStep, tvError;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_enter_pin_new_signup);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        initViews();
        setupKeypad();
        showStep(Step.CREATE);
    }

    private void initViews() {
        dots = new View[]{
                findViewById(R.id.dot1),
                findViewById(R.id.dot2),
                findViewById(R.id.dot3),
                findViewById(R.id.dot4)
        };
        layoutDots = findViewById(R.id.layoutDots);
        tvTitle = findViewById(R.id.tvTitle);
        tvSubtitle = findViewById(R.id.tvSubtitle);
        tvStep = findViewById(R.id.tvStep);
        tvError = findViewById(R.id.tvError);

        Intent intent = getIntent();

        firstname = intent.getStringExtra("firstname");
        middlename = intent.getStringExtra("middlename");
        lastname = intent.getStringExtra("lastname");
        phonenumber = intent.getStringExtra("phonenumber");
        email = intent.getStringExtra("email");
        password = intent.getStringExtra("password");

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
        if (pin.length() >= PIN_LENGTH) return;

        tvError.setVisibility(View.INVISIBLE);
        pin.append(digit);
        updateDots();
        popDot(pin.length() - 1);

        if (pin.length() == PIN_LENGTH) {
            // Small delay so the user can see the 4th dot fill before moving on
            layoutDots.postDelayed(this::onPinEntered, 200);
        }
    }

    private void deleteDigit() {
        if (pin.length() == 0) return;
        pin.deleteCharAt(pin.length() - 1);
        updateDots();
    }

    private void onPinEntered() {
        if (currentStep == Step.CREATE) {
            // Save the first entry and ask the user to re-enter it
            firstPin = pin.toString();
            clearPin();
            showStep(Step.CONFIRM);
        } else {
            // Compare the second entry with the first
            if (pin.toString().equals(firstPin)) {
                goToNextPage(firstPin);
            } else {
                showMismatch();
            }
        }
    }

    // ---------------------------------------------------------------
    // Navigation
    // ---------------------------------------------------------------

    /** The PINs matched. "confirmedPin" is the raw 4-digit PIN, e.g. "1234". */
    private void goToNextPage(String confirmedPin) {
        // TODO: replace NextActivity with your actual next page
        Intent intent = new Intent(EnterPinNewSignup.this, SignupPageFinish.class);
        intent.putExtra("enteredPin", confirmedPin);
        intent.putExtra("firstname", firstname);
        intent.putExtra("middlename", middlename);
        intent.putExtra("lastname", lastname);
        intent.putExtra("phonenumber", phonenumber);
        intent.putExtra("email", email);
        intent.putExtra("password", password);
        startActivity(intent);
    }

    // ---------------------------------------------------------------
    // UI / animations
    // ---------------------------------------------------------------

    private void showStep(Step step) {
        currentStep = step;
        if (step == Step.CREATE) {
            tvTitle.setText("Create your PIN");
            tvSubtitle.setText("Choose a 4-digit PIN. You'll use it every time you open the app.");
            tvStep.setText("Step 1 of 2");
        } else {
            tvTitle.setText("Confirm your PIN");
            tvSubtitle.setText("Enter the same 4-digit PIN again.");
            tvStep.setText("Step 2 of 2");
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
            showStep(Step.CREATE);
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
}