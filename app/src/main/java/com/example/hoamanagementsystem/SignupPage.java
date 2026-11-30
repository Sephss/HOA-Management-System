package com.example.hoamanagementsystem;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.hoamanagementsystem.Modules.EnterPinNewSignup;

public class SignupPage extends AppCompatActivity {
    private TextView loginLink;
    private EditText firstNameET, lastNameET, middleNameET, phoneNumberET, emailAddressET, passwordET;
    private Button nextBtn;
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_signup_page);

        loginLink = findViewById(R.id.loginLink);

        firstNameET = findViewById(R.id.firstNameET);
        lastNameET = findViewById(R.id.lastNameET);
        middleNameET = findViewById(R.id.middleNameET);
        phoneNumberET = findViewById(R.id.phoneNumberET);
        emailAddressET = findViewById(R.id.emailAddressET);
        passwordET = findViewById(R.id.passwordET);

        nextBtn = findViewById(R.id.nextBtn);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {

            Insets systemBars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars()
            );

            Insets ime = insets.getInsets(
                    WindowInsetsCompat.Type.ime()
            );

            int bottom = Math.max(
                    systemBars.bottom,
                    ime.bottom
            );

            v.setPadding(
                    systemBars.left,
                    systemBars.top,
                    systemBars.right,
                    bottom
            );

            return insets;
        });

        loginLink.setOnClickListener(f -> {
            finish();
        });

        nextBtn.setOnClickListener(s -> {
            homeOwnerRenterGetData();
        });
    }
    private void navigateTo(Class<?> destination) {
        Intent intent = new Intent(this, destination);
        startActivity(intent);
    }
    private void homeOwnerRenterGetData() {
        String firstname = firstNameET.getText().toString();
        String middlename = middleNameET.getText().toString();
        String lastname = lastNameET.getText().toString();
        String phonenumber = phoneNumberET.getText().toString();
        String email = emailAddressET.getText().toString();
        String password = passwordET.getText().toString();

        if(firstname.isEmpty()) {
            firstNameET.setError("Firstname is required");
            firstNameET.requestFocus();
            return;
        }

        if(lastname.isEmpty()) {
            lastNameET.setError("Lastname is required");
            lastNameET.requestFocus();
            return;
        }

        if(middlename.isEmpty()) {
            middleNameET.setError("Middlename is required");
            middleNameET.requestFocus();
            return;
        }


        if(phonenumber.isEmpty()) {
            phoneNumberET.setError("Phone number is required");
            phoneNumberET.requestFocus();
            return;
        }
        if (!phonenumber.matches("^09\\d{9}$")) {
            phoneNumberET.setError("Enter a valid Philippine mobile number (e.g., 09123456789)");
            phoneNumberET.requestFocus();
            return;
        }

        if (email.isEmpty()) {
            emailAddressET.setError("Email address is required");
            emailAddressET.requestFocus();
            return;
        }

        email = email.trim();

        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailAddressET.setError("Please enter a valid email address");
            emailAddressET.requestFocus();
            return;
        }

        if(password.isEmpty()) {
            passwordET.setError("Password is required");
            passwordET.requestFocus();
            return;

        }
        Intent intent = new Intent(SignupPage.this, EnterPinNewSignup.class);
        intent.putExtra("firstname", firstname);
        intent.putExtra("middlename", middlename);
        intent.putExtra("lastname", lastname);
        intent.putExtra("phonenumber", phonenumber);
        intent.putExtra("email", email);
        intent.putExtra("password", password);
        startActivity(intent);
    }
}