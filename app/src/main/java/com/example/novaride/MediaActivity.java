// ============================================================================
// MediaActivity.java  -  RIDER PROFILE + MULTIMEDIA SCREEN
// ----------------------------------------------------------------------------
// Covers the CAMERA, AUDIO and VIDEO requirements on the rider side:
// - CAMERA: "Take Profile Photo" uses ActivityResultContracts.TakePicturePreview
//           and saves the picture LOCALLY as files/profile_photo.png.
// - AUDIO:  "Play Ride Arrival Alert" -> SoundHelper (MediaPlayer).
// - VIDEO:  VideoView + MediaController plays res/raw/novaride_intro.mp4.
// - LOGOUT: FirebaseAuth.signOut() and clear the back stack.
// Q: "Why no CAMERA permission?" -> TakePicturePreview asks the phone's own
// camera app to take the picture, so our app never touches the camera
// hardware directly.
// Q: "Where is the rider photo stored?" -> internal storage (getFilesDir()),
// private to the app. (Driver photos are Base64 in Firestore instead.)
// ============================================================================
package com.example.novaride;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.ScrollView;
import android.widget.Toast;
import android.widget.VideoView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.io.File;
import java.io.FileOutputStream;

public class MediaActivity extends AppCompatActivity {

    // Names of the raw video resource and the saved photo file.
    private static final String INTRO_VIDEO = "novaride_intro";
    private static final String PROFILE_PHOTO_FILE = "profile_photo.png";

    private ImageView avatar;
    private VideoView videoView;

    // ===== CAMERA LAUNCHER =====
    // registerForActivityResult is the modern replacement for
    // startActivityForResult/onActivityResult. It must be created as a field
    // (before the activity starts). TakePicturePreview returns a small Bitmap.
    // opens the camera app, so no CAMERA permission needed
    private final ActivityResultLauncher<Void> takePhoto =
            registerForActivityResult(new ActivityResultContracts.TakePicturePreview(), bitmap -> {
                // Photo taken -> show it, save it to a file, confirm with a Toast.
                if (bitmap != null) {
                    avatar.setImageBitmap(bitmap);
                    saveProfilePhoto(bitmap);
                    Toast.makeText(this, "Profile photo updated", Toast.LENGTH_SHORT).show();

                // User backed out of the camera without taking a picture.
                } else {
                    Toast.makeText(this, "No photo taken", Toast.LENGTH_SHORT).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Build the profile card with NovaRideUI.
        ScrollView scroll = NovaRideUI.scrollRoot(this, false);
        LinearLayout root = NovaRideUI.root(this, false);
        root.addView(NovaRideUI.title(this, "Profile", 28));

        LinearLayout profile = NovaRideUI.card(this);
        profile.setGravity(Gravity.CENTER_HORIZONTAL);

        // Avatar ImageView: camera icon until a photo exists.
        avatar = new ImageView(this);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avatar.setImageResource(android.R.drawable.ic_menu_camera);
        avatar.setBackgroundColor(NovaRideUI.LIGHT_BG);
        int size = NovaRideUI.dp(this, 110);
        profile.addView(avatar, new LinearLayout.LayoutParams(size, size));

        // If a photo was saved before, show it.
        loadProfilePhoto();

        // Show the logged-in user's email from Firebase Auth.
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        String email = (user != null && user.getEmail() != null) ? user.getEmail() : "Guest rider";
        profile.addView(NovaRideUI.title(this, "NovaRide Rider", 24));
        profile.addView(NovaRideUI.subtitle(this, email));

        Button photo = NovaRideUI.primaryButton(this, "Take Profile Photo");
        Button audio = NovaRideUI.secondaryButton(this, "Play Ride Arrival Alert");
        Button logout = NovaRideUI.secondaryButton(this, "Logout");
        profile.addView(photo);
        profile.addView(audio);
        profile.addView(logout);
        root.addView(profile);

        // ===== VIDEO CARD =====
        LinearLayout videoCard = NovaRideUI.card(this);
        videoCard.addView(NovaRideUI.title(this, "How NovaRide Works", 20));
        videoCard.addView(NovaRideUI.mutedText(this, "Watch a short guide to booking and riding safely."));

        // Look up res/raw/novaride_intro at runtime (0 if the file is missing).
        int videoResId = getResources().getIdentifier(INTRO_VIDEO, "raw", getPackageName());
        if (videoResId != 0) {
            // VideoView = built-in view that plays a video file.
            videoView = new VideoView(this);
            videoCard.addView(videoView, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, NovaRideUI.dp(this, 220)));

            // MediaController = the play/pause/seek bar shown on top of the video.
            MediaController controller = new MediaController(this);
            controller.setAnchorView(videoView);
            videoView.setMediaController(controller);

            // android.resource://package/id is the URI format for a file in res/raw.
            videoView.setVideoURI(Uri.parse("android.resource://" + getPackageName() + "/" + videoResId));
            videoView.setOnPreparedListener(mp -> videoView.seekTo(1)); // show first frame instead of black

            // Play button starts the video.
            Button play = NovaRideUI.secondaryButton(this, "Play Video");
            play.setOnClickListener(v -> videoView.start());
            videoCard.addView(play);

        // No video file -> show a message instead of crashing.
        } else {
            videoCard.addView(NovaRideUI.mutedText(this, "Video not found. Add novaride_intro.mp4 to res/raw."));
        }
        root.addView(videoCard);

        scroll.addView(root);
        setContentView(scroll);

        // Launch the camera; catch the error if no camera app exists (some emulators).
        photo.setOnClickListener(v -> {
            try {
                takePhoto.launch(null);
            } catch (ActivityNotFoundException e) {
                Toast.makeText(this, "No camera app available", Toast.LENGTH_LONG).show();
            }
        });

        // Play the arrival sound (MediaPlayer, or beep fallback).
        audio.setOnClickListener(v -> {
            SoundHelper.playArrivalSound(this);
            Toast.makeText(this, "Audio alert played", Toast.LENGTH_SHORT).show();
        });

        // ===== LOGOUT =====
        // signOut() ends the Firebase session; CLEAR_TASK removes every previous
        // screen so Back can't return into the app after logging out.
        logout.setOnClickListener(v -> {
            FirebaseAuth.getInstance().signOut();
            Intent intent = new Intent(this, WelcomeActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        });
    }

    // Save the Bitmap as a PNG in the app's PRIVATE internal storage.
    // try-with-resources closes the file stream automatically.
    private void saveProfilePhoto(Bitmap bitmap) {
        File file = new File(getFilesDir(), PROFILE_PHOTO_FILE);
        try (FileOutputStream out = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (Exception e) {
            Toast.makeText(this, "Could not save photo", Toast.LENGTH_SHORT).show();
        }
    }

    // Load the saved PNG (if it exists) back into the avatar.
    private void loadProfilePhoto() {
        File file = new File(getFilesDir(), PROFILE_PHOTO_FILE);
        if (file.exists()) {
            Bitmap saved = BitmapFactory.decodeFile(file.getAbsolutePath());
            if (saved != null) avatar.setImageBitmap(saved);
        }
    }

    // LIFECYCLE: pause the video when the user leaves the screen.
    @Override
    protected void onPause() {
        super.onPause();
        if (videoView != null && videoView.isPlaying()) videoView.pause();
    }
}