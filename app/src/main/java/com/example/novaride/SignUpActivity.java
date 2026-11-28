package com.example.novaride;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.Map;

public class SignUpActivity extends AppCompatActivity {

    private FirebaseAuth auth;

    // driver-only fields
    private LinearLayout driverSection;
    private EditText vehicleInput;
    private EditText plateInput;
    private ImageView driverPhotoView;
    private ImageView carPhotoView;
    private TextView carHint;
    private ImageView licencePhotoView;
    private TextView licenceHint;
    private String driverPhoto64;
    private String carPhoto64;
    private String licencePhoto64;

    private static final int PICK_PROFILE = 0;
    private static final int PICK_CAR = 1;
    private static final int PICK_LICENCE = 2;
    private int pickTarget = PICK_PROFILE;
    private int avatarPx;

    // camera app returns a small preview, no CAMERA permission needed
    private final ActivityResultLauncher<Void> takePhoto =
            registerForActivityResult(new ActivityResultContracts.TakePicturePreview(), bmp -> {
                if (bmp != null) onPhotoPicked(bmp);
            });

    // system photo picker, no storage permission needed
    private final ActivityResultLauncher<String> pickImage =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri == null) return;
                Bitmap bmp = PhotoUtils.loadFromUri(this, uri, 1024);
                if (bmp != null) onPhotoPicked(bmp);
                else Toast.makeText(this, "Could not open that image", Toast.LENGTH_SHORT).show();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        auth = FirebaseAuth.getInstance();
        avatarPx = NovaRideUI.dp(this, 96);

        ScrollView scroll = NovaRideUI.scrollRoot(this, false);
        LinearLayout root = NovaRideUI.root(this, false);
        root.setGravity(Gravity.CENTER_HORIZONTAL);

        LinearLayout card = NovaRideUI.card(this);
        card.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView title = NovaRideUI.title(this, "Create your NovaRide Account", 24);
        card.addView(title);
        card.addView(NovaRideUI.subtitle(this, "Register as a rider or driver for the prototype."));

        EditText name = NovaRideUI.input(this, "Full Name");
        EditText email = NovaRideUI.input(this, "Email");
        EditText password = NovaRideUI.input(this, "Password");
        EditText confirm = NovaRideUI.input(this, "Confirm Password");

        password.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        confirm.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        TextView roleLabel = NovaRideUI.sectionText(this, "I am a:");

        RadioGroup roleGroup = new RadioGroup(this);
        roleGroup.setOrientation(RadioGroup.HORIZONTAL);
        roleGroup.setGravity(Gravity.CENTER);
        RadioButton riderOption = roleOption("Rider");
        RadioButton driverOption = roleOption("Driver");
        roleGroup.addView(riderOption);
        roleGroup.addView(driverOption);
        riderOption.setChecked(true);

        buildDriverSection();

        Button register = NovaRideUI.primaryButton(this, "Register");
        Button login = NovaRideUI.secondaryButton(this, "Already have an account? Log In");

        card.addView(name);
        card.addView(email);
        card.addView(password);
        card.addView(confirm);
        card.addView(roleLabel);
        card.addView(roleGroup);
        card.addView(driverSection);
        card.addView(register);
        card.addView(login);

        root.addView(card);
        scroll.addView(root);
        setContentView(scroll);

        // only drivers see the vehicle questions
        roleGroup.setOnCheckedChangeListener((group, checkedId) ->
                driverSection.setVisibility(driverOption.isChecked() ? View.VISIBLE : View.GONE));

        register.setOnClickListener(v -> {
            String fullName = name.getText().toString().trim();
            String emailText = email.getText().toString().trim();
            String passwordText = password.getText().toString();
            String confirmText = confirm.getText().toString();
            boolean isDriver = driverOption.isChecked();
            String role = isDriver ? UserRoles.DRIVER : UserRoles.RIDER;
            String vehicle = vehicleInput.getText().toString().trim();
            String plate = plateInput.getText().toString().trim().toUpperCase();

            if (fullName.isEmpty() || emailText.isEmpty()) {
                Toast.makeText(this, "Please enter name and email", Toast.LENGTH_SHORT).show();
                return;
            }

            if (passwordText.isEmpty() || confirmText.isEmpty()) {
                Toast.makeText(this, "Please enter and confirm your password", Toast.LENGTH_SHORT).show();
                return;
            }

            if (!passwordText.equals(confirmText)) {
                Toast.makeText(this, "Passwords do not match", Toast.LENGTH_SHORT).show();
                return;
            }

            if (!validPassword(passwordText)) {
                showPasswordDialog();
                return;
            }

            if (isDriver && !validDriverDetails(vehicle, plate)) return;

            register.setEnabled(false);

            auth.createUserWithEmailAndPassword(emailText, passwordText)
                    .addOnCompleteListener(task -> {
                        if (task.isSuccessful() && auth.getCurrentUser() != null) {
                            String uid = auth.getCurrentUser().getUid();
                            UserRoles.save(uid, fullName, emailText, role);
                            if (isDriver) saveDriverDetails(uid, vehicle, plate);

                            String label = isDriver ? "Driver" : "Rider";
                            Toast.makeText(this, label + " account created", Toast.LENGTH_SHORT).show();

                            UserRoles.openHome(this, role, "Welcome, " + fullName);
                        } else {
                            register.setEnabled(true);
                            String errorMessage = "Account creation failed";

                            if (task.getException() != null && task.getException().getMessage() != null) {
                                errorMessage = task.getException().getMessage();
                            }

                            Toast.makeText(this, errorMessage, Toast.LENGTH_LONG).show();
                        }
                    });
        });

        login.setOnClickListener(v ->
                startActivity(new Intent(this, LoginActivity.class)));
    }

    private void buildDriverSection() {
        driverSection = new LinearLayout(this);
        driverSection.setOrientation(LinearLayout.VERTICAL);
        driverSection.setGravity(Gravity.CENTER_HORIZONTAL);
        driverSection.setVisibility(View.GONE);

        driverSection.addView(NovaRideUI.title(this, "Driver details", 20));
        driverSection.addView(NovaRideUI.mutedText(this, "Riders see this when you accept their ride."));

        // profile photo (optional)
        driverPhotoView = new ImageView(this);
        driverPhotoView.setImageBitmap(RideUtils.driverAvatar(this, avatarPx, "D"));
        driverSection.addView(driverPhotoView, new LinearLayout.LayoutParams(avatarPx, avatarPx));

        Button addProfilePhoto = NovaRideUI.secondaryButton(this, "Add Profile Photo (optional)");
        driverSection.addView(addProfilePhoto);

        vehicleInput = NovaRideUI.input(this, "Car make, model and colour (e.g. Toyota Camry • Grey)");
        plateInput = NovaRideUI.input(this, "Licence plate (e.g. ABCD 123)");
        plateInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        driverSection.addView(vehicleInput);
        driverSection.addView(plateInput);

        // car photo (required)
        carPhotoView = new ImageView(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(NovaRideUI.dp(this, 16));
        bg.setColor(NovaRideUI.LIGHT_BG);
        carPhotoView.setBackground(bg);
        carPhotoView.setClipToOutline(true);
        carPhotoView.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        carPhotoView.setImageResource(android.R.drawable.ic_menu_camera);
        driverSection.addView(carPhotoView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, NovaRideUI.dp(this, 170)));

        carHint = NovaRideUI.mutedText(this, "Car photo required");
        carHint.setGravity(Gravity.CENTER);
        driverSection.addView(carHint);

        Button addCarPhoto = NovaRideUI.secondaryButton(this, "Add Car Photo");
        driverSection.addView(addCarPhoto);

        // driver's licence (required, kept private)
        TextView licenceTitle = NovaRideUI.sectionText(this, "Driver's licence");
        licenceTitle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        driverSection.addView(licenceTitle);
        driverSection.addView(NovaRideUI.mutedText(this,
                "Only used to verify you. Riders never see your licence."));

        licencePhotoView = new ImageView(this);
        GradientDrawable licenceBg = new GradientDrawable();
        licenceBg.setCornerRadius(NovaRideUI.dp(this, 16));
        licenceBg.setColor(NovaRideUI.LIGHT_BG);
        licencePhotoView.setBackground(licenceBg);
        licencePhotoView.setClipToOutline(true);
        licencePhotoView.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        licencePhotoView.setImageResource(android.R.drawable.ic_menu_camera);
        driverSection.addView(licencePhotoView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, NovaRideUI.dp(this, 150)));

        licenceHint = NovaRideUI.mutedText(this, "Licence photo required");
        licenceHint.setGravity(Gravity.CENTER);
        driverSection.addView(licenceHint);

        Button addLicence = NovaRideUI.secondaryButton(this, "Add Licence Photo");
        driverSection.addView(addLicence);

        addProfilePhoto.setOnClickListener(v -> choosePhoto(PICK_PROFILE));
        addCarPhoto.setOnClickListener(v -> choosePhoto(PICK_CAR));
        addLicence.setOnClickListener(v -> choosePhoto(PICK_LICENCE));
    }

    private boolean validDriverDetails(String vehicle, String plate) {
        if (vehicle.isEmpty()) {
            Toast.makeText(this, "Please enter your car make, model and colour", Toast.LENGTH_SHORT).show();
            return false;
        }
        // plates are 2 to 8 letters/numbers, spaces and dashes allowed
        String plateChars = plate.replace(" ", "").replace("-", "");
        if (!plateChars.matches("[A-Z0-9]{2,8}")) {
            Toast.makeText(this, "Please enter a valid licence plate", Toast.LENGTH_SHORT).show();
            return false;
        }
        if (carPhoto64 == null) {
            Toast.makeText(this, "Please add a photo of your car", Toast.LENGTH_SHORT).show();
            return false;
        }
        if (licencePhoto64 == null) {
            Toast.makeText(this, "Please add a photo of your driver's licence", Toast.LENGTH_SHORT).show();
            return false;
        }
        return true;
    }

    private void saveDriverDetails(String uid, String vehicle, String plate) {
        Map<String, Object> details = new HashMap<>();
        details.put("vehicle", vehicle);
        details.put("plate", plate);
        details.put("carPhoto", carPhoto64);
        if (driverPhoto64 != null) details.put("driverPhoto", driverPhoto64);

        FirebaseFirestore firestore = FirebaseFirestore.getInstance();
        firestore.collection("users").document(uid).set(details, SetOptions.merge());

        // the licence goes in its own collection that only this driver can read (see Firestore rules)
        Map<String, Object> verification = new HashMap<>();
        verification.put("licencePhoto", licencePhoto64);
        verification.put("status", "Pending review");
        verification.put("submittedAtMillis", System.currentTimeMillis());
        firestore.collection("driverVerification").document(uid).set(verification);
    }

    private void choosePhoto(int target) {
        pickTarget = target;
        String[] titles = {"Profile photo", "Car photo", "Driver's licence photo"};
        new AlertDialog.Builder(this)
                .setTitle(titles[target])
                .setItems(new String[]{"Take Photo", "Choose from Gallery"}, (d, which) -> {
                    if (which == 0) takePhoto.launch(null);
                    else pickImage.launch("image/*");
                })
                .show();
    }

    private void onPhotoPicked(Bitmap bmp) {
        if (pickTarget == PICK_CAR) {
            carPhoto64 = PhotoUtils.toBase64(bmp, 640, 70);
            carPhotoView.setScaleType(ImageView.ScaleType.CENTER_CROP);
            carPhotoView.setImageBitmap(PhotoUtils.scaleDown(bmp, 640));
            carHint.setText("Car photo added");
        } else if (pickTarget == PICK_LICENCE) {
            // higher resolution so the licence text stays readable
            licencePhoto64 = PhotoUtils.toBase64(bmp, 1024, 75);
            licencePhotoView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            licencePhotoView.setImageBitmap(PhotoUtils.scaleDown(bmp, 1024));
            licenceHint.setText("Licence photo added • pending review");
        } else {
            driverPhoto64 = PhotoUtils.toBase64(bmp, 320, 75);
            driverPhotoView.setImageBitmap(PhotoUtils.circle(bmp, avatarPx));
        }
    }

    private RadioButton roleOption(String text) {
        RadioButton option = new RadioButton(this);
        option.setText(text);
        option.setTextColor(NovaRideUI.TEXT);
        option.setTextSize(16);
        option.setButtonTintList(ColorStateList.valueOf(NovaRideUI.TEAL));
        option.setPadding(NovaRideUI.dp(this, 6), 0, NovaRideUI.dp(this, 24), 0);
        return option;
    }

    private boolean validPassword(String password) {
        return password.length() >= 8
                && password.matches(".*[A-Z].*")
                && password.matches(".*[0-9].*");
    }

    private void showPasswordDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Invalid Password")
                .setMessage("Password requirements not met:\n\n• Minimum 8 characters\n• At least one uppercase letter\n• At least one number")
                .setPositiveButton("OK", null)
                .show();
    }
}