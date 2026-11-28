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

    private static final int DRIVER_PHOTO_SIZE = 320;
    private static final int CAR_PHOTO_SIZE = 640;

    private FirebaseFirestore firestore;
    private String uid;

    private ImageView driverPhotoView;
    private ImageView carPhotoView;
    private TextView carHint;
    private EditText nameInput;
    private EditText vehicleInput;
    private EditText plateInput;

    private String driverPhoto64;
    private String carPhoto64;
    private boolean pickingCar = false;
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

        firestore = FirebaseFirestore.getInstance();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            finish();
            return;
        }
        uid = user.getUid();
        avatarPx = NovaRideUI.dp(this, 110);

        ScrollView scroll = NovaRideUI.scrollRoot(this, false);
        LinearLayout root = NovaRideUI.root(this, false);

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

        back.setOnClickListener(v -> finish());
        changePhoto.setOnClickListener(v -> choosePhoto(false));
        changeCar.setOnClickListener(v -> choosePhoto(true));
        save.setOnClickListener(v -> saveProfile(save));

        loadProfile();
    }

    private TextView label(String text) {
        TextView t = NovaRideUI.sectionText(this, text);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return t;
    }

    private void loadProfile() {
        firestore.collection("users").document(uid).get()
                .addOnSuccessListener(doc -> {
                    String name = doc.getString("name");
                    String vehicle = doc.getString("vehicle");
                    String plate = doc.getString("plate");
                    if (name != null) nameInput.setText(name);
                    vehicleInput.setText(vehicle != null ? vehicle : RideUtils.VEHICLE);
                    plateInput.setText(plate != null ? plate : RideUtils.PLATE);

                    driverPhoto64 = doc.getString("driverPhoto");
                    driverPhotoView.setImageBitmap(RideUtils.avatarFor(this, avatarPx, name, driverPhoto64));

                    carPhoto64 = doc.getString("carPhoto");
                    Bitmap car = PhotoUtils.fromBase64(carPhoto64);
                    if (car != null) showCarPhoto(car);
                });
    }

    private void choosePhoto(boolean car) {
        pickingCar = car;
        new AlertDialog.Builder(this)
                .setTitle(car ? "Car photo" : "Profile photo")
                .setItems(new String[]{"Take Photo", "Choose from Gallery"}, (d, which) -> {
                    if (which == 0) takePhoto.launch(null);
                    else pickImage.launch("image/*");
                })
                .show();
    }

    private void onPhotoPicked(Bitmap bmp) {
        if (pickingCar) {
            carPhoto64 = PhotoUtils.toBase64(bmp, CAR_PHOTO_SIZE, 70);
            showCarPhoto(PhotoUtils.scaleDown(bmp, CAR_PHOTO_SIZE));
        } else {
            driverPhoto64 = PhotoUtils.toBase64(bmp, DRIVER_PHOTO_SIZE, 75);
            driverPhotoView.setImageBitmap(PhotoUtils.circle(bmp, avatarPx));
        }
    }

    private void showCarPhoto(Bitmap car) {
        carPhotoView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        carPhotoView.setImageBitmap(car);
        carHint.setText("Car photo added");
    }

    private void saveProfile(Button save) {
        String name = nameInput.getText().toString().trim();
        String vehicle = vehicleInput.getText().toString().trim();
        String plate = plateInput.getText().toString().trim().toUpperCase();

        if (name.isEmpty()) {
            Toast.makeText(this, "Please enter your name", Toast.LENGTH_SHORT).show();
            return;
        }

        Map<String, Object> profile = new HashMap<>();
        profile.put("name", name);
        profile.put("vehicle", vehicle.isEmpty() ? RideUtils.VEHICLE : vehicle);
        profile.put("plate", plate.isEmpty() ? RideUtils.PLATE : plate);
        profile.put("role", UserRoles.DRIVER);
        if (driverPhoto64 != null) profile.put("driverPhoto", driverPhoto64);
        if (carPhoto64 != null) profile.put("carPhoto", carPhoto64);

        save.setEnabled(false);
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