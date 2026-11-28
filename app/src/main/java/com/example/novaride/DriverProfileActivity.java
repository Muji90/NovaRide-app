// ============================================================================
// DriverProfileActivity.java  -  DRIVER PROFILE (EDIT NAME, CAR, PHOTOS)
// ----------------------------------------------------------------------------
// Opened from the Driver Console. The driver can change:
//   - profile photo  (camera OR gallery)  -> saved as Base64, 320 px
//   - car photo      (camera OR gallery)  -> saved as Base64, 640 px
//   - full name, vehicle (make/model/colour), licence plate
// Everything is saved to Firestore users/{uid} with set(..., merge).
// Riders see these details (name, photo, car, plate) after the driver
// accepts their ride.
// Q: "How do you pick a photo from the gallery without storage permission?"
// -> ActivityResultContracts.GetContent opens the system picker and returns
// a Uri; we decode it with PhotoUtils.loadFromUri.
// ============================================================================
package com.example.novaride;

import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.Map;

public class DriverProfileActivity extends AppCompatActivity {

    // Max size (longest side in px) for each photo before Base64 encoding.
    // Small sizes keep the Firestore document under its 1 MB limit.
    private static final int DRIVER_PHOTO_SIZE = 320;
    private static final int CAR_PHOTO_SIZE = 640;

    private FirebaseFirestore firestore;

    // The logged-in driver's UID = their users/{uid} document ID.
    private String uid;

    private ImageView driverPhotoView;
    private ImageView carPhotoView;
    private TextView carHint;
    private EditText nameInput;
    private EditText vehicleInput;
    private EditText plateInput;

    // The photos as Base64 strings, ready to save to Firestore.
    private String driverPhoto64;
    private String carPhoto64;

    // Which photo is being picked right now (true = car, false = profile).
    private boolean pickingCar = false;
    private int avatarPx;

    // ===== CAMERA LAUNCHER =====  (TakePicturePreview -> Bitmap)
    // camera app returns a small preview, no CAMERA permission needed
    private final ActivityResultLauncher<Void> takePhoto =
            registerForActivityResult(new ActivityResultContracts.TakePicturePreview(), bmp -> {
                if (bmp != null) onPhotoPicked(bmp);
            });

    // ===== GALLERY LAUNCHER =====  (GetContent("image/*") -> Uri)
    // system photo picker, no storage permission needed
    private final ActivityResultLauncher<String> pickImage =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri == null) return;

                // Safely decode the chosen image at max 1024 px (avoids OutOfMemory).
                Bitmap bmp = PhotoUtils.loadFromUri(this, uri, 1024);
                if (bmp != null) onPhotoPicked(bmp);
                else Toast.makeText(this, "Could not open that image", Toast.LENGTH_SHORT).show();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        firestore = FirebaseFirestore.getInstance();

        // Must be logged in; otherwise close the screen.
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            finish();
            return;
        }
        uid = user.getUid();
        avatarPx = NovaRideUI.dp(this, 110);

        ScrollView scroll = NovaRideUI.scrollRoot(this, false);
        LinearLayout root = NovaRideUI.root(this, false);

        // Header row: back arrow + title.
        LinearLayout header = NovaRideUI.row(this);
        TextView back = NovaRideUI.chip(this, "←");
        TextView title = NovaRideUI.title(this, "Driver Profile", 26);
        title.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(back);
        header.addView(title);
        root.addView(header);

        // driver photo + details
        LinearLayout card = NovaRideUI.card(this);
        card.setGravity(Gravity.CENTER_HORIZONTAL);

        // Default avatar until the saved photo loads.
        driverPhotoView = new ImageView(this);
        driverPhotoView.setImageBitmap(RideUtils.driverAvatar(this, avatarPx, user.getEmail()));
        card.addView(driverPhotoView, new LinearLayout.LayoutParams(avatarPx, avatarPx));

        Button changePhoto = NovaRideUI.secondaryButton(this, "Change Profile Photo");
        card.addView(changePhoto);

        card.addView(label("Full Name"));
        nameInput = NovaRideUI.input(this, "Full Name");
        card.addView(nameInput);

        card.addView(label("Email"));
        card.addView(NovaRideUI.mutedText(this, user.getEmail() != null ? user.getEmail() : "-"));
        root.addView(card);

        // car details + photo
        LinearLayout carCard = NovaRideUI.card(this);
        carCard.addView(NovaRideUI.title(this, "Your Vehicle", 20));
        carCard.addView(NovaRideUI.mutedText(this, "Riders see this after you accept their ride."));

        // Rounded grey box for the car photo (GradientDrawable = shape in code).
        carPhotoView = new ImageView(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(NovaRideUI.dp(this, 16));
        bg.setColor(NovaRideUI.LIGHT_BG);
        carPhotoView.setBackground(bg);
        carPhotoView.setClipToOutline(true);
        carPhotoView.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        carPhotoView.setImageResource(android.R.drawable.ic_menu_camera);
        carCard.addView(carPhotoView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, NovaRideUI.dp(this, 190)));

        carHint = NovaRideUI.mutedText(this, "No car photo yet");
        carHint.setGravity(Gravity.CENTER);
        carCard.addView(carHint);

        Button changeCar = NovaRideUI.secondaryButton(this, "Add Car Photo");
        carCard.addView(changeCar);

        carCard.addView(label("Make, Model and Colour"));
        vehicleInput = NovaRideUI.input(this, "e.g. Toyota Camry • Grey");
        carCard.addView(vehicleInput);

        carCard.addView(label("Licence Plate"));
        plateInput = NovaRideUI.input(this, "e.g. ABCD 123");
        carCard.addView(plateInput);
        root.addView(carCard);

        Button save = NovaRideUI.primaryButton(this, "Save Profile");
        root.addView(save);

        scroll.addView(root);
        setContentView(scroll);

        // Button actions: back, change profile photo, change car photo, save.
        back.setOnClickListener(v -> finish());
        changePhoto.setOnClickListener(v -> choosePhoto(false));
        changeCar.setOnClickListener(v -> choosePhoto(true));
        save.setOnClickListener(v -> saveProfile(save));

        // Fill the form with what is already saved in Firestore.
        loadProfile();
    }

    // Small helper to create a bold label above each input.
    private TextView label(String text) {
        TextView t = NovaRideUI.sectionText(this, text);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return t;
    }

    // ===== LOAD EXISTING PROFILE =====
    // One-time read of users/{uid}.
    private void loadProfile() {
        firestore.collection("users").document(uid).get()
                .addOnSuccessListener(doc -> {
                    String name = doc.getString("name");
                    String vehicle = doc.getString("vehicle");
                    String plate = doc.getString("plate");

                    // Put saved values in the inputs (defaults if nothing is saved yet).
                    if (name != null) nameInput.setText(name);
                    vehicleInput.setText(vehicle != null ? vehicle : RideUtils.VEHICLE);
                    plateInput.setText(plate != null ? plate : RideUtils.PLATE);

                    // Decode the saved Base64 photos and show them.
                    driverPhoto64 = doc.getString("driverPhoto");
                    driverPhotoView.setImageBitmap(RideUtils.avatarFor(this, avatarPx, name, driverPhoto64));

                    carPhoto64 = doc.getString("carPhoto");
                    Bitmap car = PhotoUtils.fromBase64(carPhoto64);
                    if (car != null) showCarPhoto(car);
                });
    }

    // Dialog: "Take Photo" or "Choose from Gallery" for the selected photo type.
    private void choosePhoto(boolean car) {
        pickingCar = car;
        new AlertDialog.Builder(this)
                .setTitle(car ? "Car photo" : "Profile photo")
                .setItems(new String[]{"Take Photo", "Choose from Gallery"}, (d, which) -> {
                    // which == 0 -> camera, which == 1 -> gallery (only image files).
                    if (which == 0) takePhoto.launch(null);
                    else pickImage.launch("image/*");
                })
                .show();
    }

    // Called by both launchers with the chosen Bitmap.
    // Converts to Base64 (JPEG quality 70 for car, 75 for profile) and previews it.
    // NOTE: nothing is uploaded yet - it's saved when "Save Profile" is tapped.
    private void onPhotoPicked(Bitmap bmp) {
        if (pickingCar) {
            carPhoto64 = PhotoUtils.toBase64(bmp, CAR_PHOTO_SIZE, 70);
            showCarPhoto(PhotoUtils.scaleDown(bmp, CAR_PHOTO_SIZE));
        } else {
            driverPhoto64 = PhotoUtils.toBase64(bmp, DRIVER_PHOTO_SIZE, 75);
            driverPhotoView.setImageBitmap(PhotoUtils.circle(bmp, avatarPx));
        }
    }

    // Show the car photo filling its box.
    private void showCarPhoto(Bitmap car) {
        carPhotoView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        carPhotoView.setImageBitmap(car);
        carHint.setText("Car photo added");
    }

    // ===== SAVE PROFILE TO FIRESTORE =====
    private void saveProfile(Button save) {
        String name = nameInput.getText().toString().trim();
        String vehicle = vehicleInput.getText().toString().trim();

        // Plates are stored in upper case.
        String plate = plateInput.getText().toString().trim().toUpperCase();

        // Name is required.
        if (name.isEmpty()) {
            Toast.makeText(this, "Please enter your name", Toast.LENGTH_SHORT).show();
            return;
        }

        // Fields to write. Empty vehicle/plate fall back to default values.
        Map<String, Object> profile = new HashMap<>();
        profile.put("name", name);
        profile.put("vehicle", vehicle.isEmpty() ? RideUtils.VEHICLE : vehicle);
        profile.put("plate", plate.isEmpty() ? RideUtils.PLATE : plate);
        profile.put("role", UserRoles.DRIVER);

        // Only include photos if the driver actually has one.
        if (driverPhoto64 != null) profile.put("driverPhoto", driverPhoto64);
        if (carPhoto64 != null) profile.put("carPhoto", carPhoto64);

        save.setEnabled(false);

        // set(..., SetOptions.merge()) on users/{uid}: updates these fields and
        // keeps any other fields (email, createdAtMillis...). Success -> close screen.
        firestore.collection("users").document(uid)
                .set(profile, SetOptions.merge())
                .addOnSuccessListener(unused -> {
                    Toast.makeText(this, "Profile saved", Toast.LENGTH_SHORT).show();
                    finish();
                })
                .addOnFailureListener(e -> {
                    save.setEnabled(true);
                    Toast.makeText(this, "Save failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }
}