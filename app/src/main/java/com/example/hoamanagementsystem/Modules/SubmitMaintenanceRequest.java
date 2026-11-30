package com.example.hoamanagementsystem.Modules;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.hoamanagementsystem.FirebaseServices.FirebaseMaintenanceDuplicateManager;
import com.example.hoamanagementsystem.FirebaseServices.FirebaseTicketMaintenanceManager;
import com.example.hoamanagementsystem.FirebaseServices.callback.SubmitMaintenanceCallback;
import com.example.hoamanagementsystem.FirebaseServices.callback.TicketMaintenanceCallback;
import com.example.hoamanagementsystem.Model.HomeOwnerRentersModel;
import com.example.hoamanagementsystem.Model.MaintenanceModel;
import com.example.hoamanagementsystem.R;
import com.example.hoamanagementsystem.Session.UserSession;
import com.example.hoamanagementsystem.cloudinary.addImage;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class SubmitMaintenanceRequest extends AppCompatActivity {
    private Spinner maintenanceTypeSpinner;
    private LinearLayout routineBtn, moderateBtn, urgentBtn, selectImage;
    private EditText maintenanceTitleET, maintenanceDescriptionET, maintenanceLocationET;
    private ImageView imageDisplay;
    private HomeOwnerRentersModel currentUser;
    private Button submitRequestBtn;
    private ImageView backBtn;

    private TextView routineTV, moderateTV, urgentTV;

    private String theUrgencyLevel = "none";

    private Uri imageUri;
    private static final int PICK_IMAGE_REQUEST= 1;
    public void onBackPressed() {
        super.onBackPressed();
        finish();
    }
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_submit_maintenance_request);

        maintenanceTypeSpinner = findViewById(R.id.maintenanceTypeSpinner);
        routineBtn = findViewById(R.id.routineBtn);
        moderateBtn = findViewById(R.id.moderateBtn);
        urgentBtn = findViewById(R.id.urgentBtn);
        backBtn = findViewById(R.id.backBtn);
        maintenanceTitleET = findViewById(R.id.maintenanceTitleET);
        maintenanceDescriptionET = findViewById(R.id.maintenanceDescriptionET);
        maintenanceLocationET = findViewById(R.id.maintenanceLocationET);
        selectImage = findViewById(R.id.selectImage);
        imageDisplay = findViewById(R.id.imageDisplay);
        submitRequestBtn = findViewById(R.id.submitReportBtn);

        routineTV = findViewById(R.id.routineTV);
        moderateTV = findViewById(R.id.moderateTV);
        urgentTV = findViewById(R.id.urgentTV);

        currentUser = UserSession.getInstance().getCurrentUser();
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

        setupSpinner();

        submitRequestBtn.setOnClickListener(s -> {
            submitMaintenanceRequest();
        });
        selectImage.setOnClickListener(f -> {
            choosePhotoFromGallery();
        });

        imageDisplay.setOnClickListener(g -> {
            choosePhotoFromGallery();
        });
        backBtn.setOnClickListener(s -> {
            finish();
        });

        routineBtn.setOnClickListener(d -> {
            theUrgencyLevel = "routine";
            routineBtn.setBackgroundResource(R.drawable.rounded_background);
            moderateBtn.setBackgroundResource(R.drawable.document_request_bg);
            urgentBtn.setBackgroundResource(R.drawable.document_request_bg);

            routineTV.setTextColor(ContextCompat.getColor(this, R.color.white));
            moderateTV.setTextColor(ContextCompat.getColor(this, R.color.darkergrey));
            urgentTV.setTextColor(ContextCompat.getColor(this, R.color.darkergrey));
        });

        moderateBtn.setOnClickListener(d -> {
            theUrgencyLevel = "moderate";
            moderateBtn.setBackgroundResource(R.drawable.rounded_background);
            routineBtn.setBackgroundResource(R.drawable.document_request_bg);
            urgentBtn.setBackgroundResource(R.drawable.document_request_bg);

            moderateTV.setTextColor(ContextCompat.getColor(this, R.color.white));
            routineTV.setTextColor(ContextCompat.getColor(this, R.color.darkergrey));
            urgentTV.setTextColor(ContextCompat.getColor(this, R.color.darkergrey));
        });

        urgentBtn.setOnClickListener(d -> {
            theUrgencyLevel = "urgent";
            urgentBtn.setBackgroundResource(R.drawable.rounded_background);
            routineBtn.setBackgroundResource(R.drawable.document_request_bg);
            moderateBtn.setBackgroundResource(R.drawable.document_request_bg);

            urgentTV.setTextColor(ContextCompat.getColor(this, R.color.white));
            routineTV.setTextColor(ContextCompat.getColor(this, R.color.darkergrey));
            moderateTV.setTextColor(ContextCompat.getColor(this, R.color.darkergrey));
        });

    }
    private void setupSpinner() {

        List<String> maintenanceTypes = Arrays.asList(
                "Select Maintenance Type",
                "Road Repair",
                "Streetlight Repair",
                "Drainage Maintenance",
                "Water Supply Issue",
                "Sewer/Plumbing Issue",
                "Electrical Issue",
                "Landscaping/Gardening",
                "Tree Trimming",
                "Garbage Collection Area",
                "Common Area Cleaning",
                "Fence/Wall Repair",
                "Gate Barrier Repair",
                "Security Equipment Maintenance",
                "Playground Maintenance",
                "Clubhouse Maintenance",
                "Swimming Pool Maintenance",
                "Park Maintenance",
                "Signage Repair",
                "Pest Control",
                "Others"
        );

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, R.layout.spinner_item,
                maintenanceTypes
        );

        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        maintenanceTypeSpinner.setAdapter(adapter);
    }
    private void submitMaintenanceRequest() {
        String maintenanceType = maintenanceTypeSpinner.getSelectedItem().toString();
        String maintenanceTitle = maintenanceTitleET.getText().toString();
        String maintenanceDescription = maintenanceDescriptionET.getText().toString();
        String maintenanceLocation = maintenanceLocationET.getText().toString();

        if(maintenanceType.equals("Select Maintenance Type")) {
            Toast.makeText(this, "Select maintenance type", Toast.LENGTH_SHORT).show();
            return;
        }
        if(theUrgencyLevel.equals("none")) {
            Toast.makeText(this, "Select urgency level", Toast.LENGTH_SHORT).show();
            return;
        }
        if(maintenanceTitle.isEmpty()) {
            maintenanceTitleET.setError("Title is required");
            return;
        }
        if(maintenanceDescription.isEmpty()) {
            maintenanceDescriptionET.setError("Description is required");
            return;
        }
        if(maintenanceLocation.isEmpty()) {
            maintenanceLocationET.setError("Location is required");
            return;
        }
        if(imageUri == null) {
            Toast.makeText(this, "Please upload proof of evidence", Toast.LENGTH_SHORT).show();
            return;
        }

        setLoadingState();

        // Check for duplicates BEFORE uploading the image or generating a ticket number
        FirebaseMaintenanceDuplicateManager.checkDuplicate(
                currentUser.getUid(), maintenanceType, maintenanceTitle,
                maintenanceDescription, maintenanceLocation,
                new FirebaseMaintenanceDuplicateManager.DuplicateCallback() {
                    @Override
                    public void onResult(FirebaseMaintenanceDuplicateManager.DuplicateMatch match) {
                        if (isFinishing() || isDestroyed()) return;
                        if (match != null) {
                            setNormalState();
                            showDuplicateDialog(match);
                        } else {
                            uploadAndSave(maintenanceType, maintenanceTitle,
                                    maintenanceDescription, maintenanceLocation);
                        }
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) return;
                        setNormalState();
                        Toast.makeText(SubmitMaintenanceRequest.this, message, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void uploadAndSave(String maintenanceType, String maintenanceTitle,
                               String maintenanceDescription, String maintenanceLocation) {
        SimpleDateFormat dateFormat = new SimpleDateFormat(
                "MMMM dd, yyyy",
                Locale.ENGLISH
        );

        dateFormat.setTimeZone(TimeZone.getTimeZone("Asia/Manila"));

        String currentDate = dateFormat.format(new Date());

        SimpleDateFormat timeFormat = new SimpleDateFormat(
                "hh:mm a",
                Locale.ENGLISH
        );

        timeFormat.setTimeZone(TimeZone.getTimeZone("Asia/Manila"));

        String currentTime = timeFormat.format(new Date());
        long timestamp = System.currentTimeMillis();
        String theTimeStamp = String.valueOf(timestamp);

        addImage.uploadImage(this, imageUri, new addImage.UploadCallback() {
            @Override
            public void onSuccess(String imageUrl) {
                FirebaseTicketMaintenanceManager.generateTicketNumber(new TicketMaintenanceCallback() {
                    @Override
                    public void onSuccess(String ticketNumber) {
                        MaintenanceModel data = new MaintenanceModel(maintenanceType, maintenanceTitle, theUrgencyLevel, maintenanceDescription, maintenanceLocation, imageUrl, currentUser.getFirstName() + " " + currentUser.getLastName(), currentUser.getUid(), "pending", "", ticketNumber, currentDate, currentTime, "", "", "", theTimeStamp);

                        FirebaseMaintenanceDuplicateManager.saveWithIndex(data, new SubmitMaintenanceCallback() {
                            @Override
                            public void onSuccess(String Success) {
                                setNormalState();
                                navigateTo(MaintenanceRequestSuccess.class);
                                finish();
                            }

                            @Override
                            public void onFailure(String error) {
                                setNormalState();
                                Toast.makeText(SubmitMaintenanceRequest.this, error, Toast.LENGTH_LONG).show();
                            }
                        });
                    }

                    @Override
                    public void onFailure(String error) {
                        setNormalState();
                        Toast.makeText(SubmitMaintenanceRequest.this, error, Toast.LENGTH_SHORT).show();
                    }
                });
            }

            @Override
            public void onFailure(Exception e) {
                setNormalState();
                Toast.makeText(SubmitMaintenanceRequest.this, e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showDuplicateDialog(FirebaseMaintenanceDuplicateManager.DuplicateMatch match) {
        String existingTitle = TextUtils.isEmpty(match.title) ? "(untitled)" : match.title;

        StringBuilder message = new StringBuilder();
        message.append(match.isOwn
                ? "You already have a similar request that is still open:"
                : "A similar request has already been reported and is still open:");
        message.append("\n\n");

        if (!TextUtils.isEmpty(match.ticketNumber)) {
            message.append("Ticket: ").append(match.ticketNumber).append("\n");
        }
        message.append("Title: ").append(existingTitle).append("\n");
        if (!TextUtils.isEmpty(match.status)) {
            message.append("Status: ").append(prettyStatus(match.status)).append("\n");
        }

        message.append("\nOur team already has it, so there's no need to send it again.")
                .append("\n\nIf yours is a different problem, tap Edit Request and make the title, ")
                .append("description, and exact location more specific.");

        new AlertDialog.Builder(this)
                .setTitle(match.isOwn ? "You Already Submitted This" : "Already Reported")
                .setMessage(message.toString())
                .setCancelable(false)
                .setPositiveButton("Edit Request", (d, w) -> d.dismiss())
                .show();
    }

    private String prettyStatus(String status) {
        String s = status.trim();
        if (s.isEmpty()) return s;
        return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1).toLowerCase(Locale.ROOT);
    }

    // method for choosing photo from your gallery
    public void choosePhotoFromGallery() {
        Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        intent.setType("image/*");
        startActivityForResult(intent, PICK_IMAGE_REQUEST);
    }
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == PICK_IMAGE_REQUEST && resultCode == RESULT_OK && data != null && data.getData() != null) {
            imageUri = data.getData();
            imageDisplay.setVisibility(View.VISIBLE);
            selectImage.setVisibility(View.GONE);
            imageDisplay.setImageURI(imageUri);  // Load the image into the ImageView
        }
    }
    private void setLoadingState() {
        submitRequestBtn.setEnabled(false);
        submitRequestBtn.setAlpha(0.5f);
        submitRequestBtn.setText("SUBMITTING...");
    }

    private void setNormalState() {
        submitRequestBtn.setEnabled(true);
        submitRequestBtn.setAlpha(1f);
        submitRequestBtn.setText("SUBMIT REQUEST");
    }
    private void navigateTo(Class<?> destination) {
        Intent intent = new Intent(this, destination);
        startActivity(intent);
    }
}