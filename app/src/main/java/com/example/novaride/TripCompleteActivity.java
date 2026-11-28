package com.example.novaride;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

public class TripCompleteActivity extends AppCompatActivity {

    private static final int STAR_ON = Color.rgb(255, 180, 0);
    private static final int STAR_OFF = Color.rgb(205, 212, 220);
    private static final String[] RATING_LABELS =
            {"Tap a star to rate", "Poor", "Fair", "Good", "Great", "Excellent!"};

    private final TextView[] stars = new TextView[5];
    private TextView ratingLabel;
    private int rating = 0;
    private String rideDocId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        rideDocId = getIntent().getStringExtra("RIDE_DOC_ID");
        String driver = getIntent().getStringExtra("DRIVER");
        String pickup = getIntent().getStringExtra("PICKUP");
        String destination = getIntent().getStringExtra("DESTINATION");
        String trip = getIntent().getStringExtra("TRIP");
        if (driver == null || driver.isEmpty()) driver = RideUtils.DRIVER_NAME;

        ScrollView scroll = NovaRideUI.scrollRoot(this, false);
        LinearLayout root = NovaRideUI.root(this, false);
        root.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView check = NovaRideUI.title(this, "✓", 44);
        check.setTextColor(NovaRideUI.TEAL);
        root.addView(check);
        root.addView(NovaRideUI.title(this, "Trip finished", 28));
        root.addView(NovaRideUI.subtitle(this, "Thanks for riding with NovaRide"));

        // trip summary
        LinearLayout summary = NovaRideUI.card(this);
        summary.addView(NovaRideUI.sectionText(this,
                "From: " + (pickup != null ? pickup : "-") +
                        "\nTo: " + (destination != null ? destination : "-") +
                        (trip != null ? "\n" + trip : "")));
        root.addView(summary);

        // rating card
        LinearLayout rateCard = NovaRideUI.card(this);
        rateCard.setGravity(Gravity.CENTER_HORIZONTAL);

        int avatarSize = NovaRideUI.dp(this, 72);
        ImageView avatar = new ImageView(this);
        avatar.setImageBitmap(RideUtils.driverAvatar(this, avatarSize, driver));
        rateCard.addView(avatar, new LinearLayout.LayoutParams(avatarSize, avatarSize));

        // swap in the driver's real photo if they added one
        String driverUid = getIntent().getStringExtra("DRIVER_UID");
        final String driverName = driver;
        if (driverUid != null) {
            FirebaseFirestore.getInstance().collection("users").document(driverUid).get()
                    .addOnSuccessListener(user -> avatar.setImageBitmap(
                            RideUtils.avatarFor(this, avatarSize, driverName, user.getString("driverPhoto"))));
        }

        rateCard.addView(NovaRideUI.title(this, "Rate your driver", 22));
        rateCard.addView(NovaRideUI.mutedText(this, "How was your ride with " + driver + "?"));

        LinearLayout starRow = new LinearLayout(this);
        starRow.setOrientation(LinearLayout.HORIZONTAL);
        starRow.setGravity(Gravity.CENTER);
        for (int i = 0; i < 5; i++) {
            final int value = i + 1;
            TextView star = new TextView(this);
            star.setText("★");
            star.setTextSize(42);
            star.setTextColor(STAR_OFF);
            star.setPadding(NovaRideUI.dp(this, 6), 0, NovaRideUI.dp(this, 6), 0);
            star.setOnClickListener(v -> setRating(value));
            stars[i] = star;
            starRow.addView(star);
        }
        rateCard.addView(starRow);

        ratingLabel = NovaRideUI.sectionText(this, RATING_LABELS[0]);
        ratingLabel.setGravity(Gravity.CENTER);
        rateCard.addView(ratingLabel);

        EditText comment = NovaRideUI.input(this, "Add a comment (optional)");
        comment.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        comment.setMinLines(3);
        comment.setGravity(Gravity.TOP | Gravity.START);
        rateCard.addView(comment);

        Button submit = NovaRideUI.primaryButton(this, "Submit Rating");
        Button skip = NovaRideUI.secondaryButton(this, "Skip");
        rateCard.addView(submit);
        rateCard.addView(skip);

        root.addView(rateCard);
        scroll.addView(root);
        setContentView(scroll);

        submit.setOnClickListener(v -> submitRating(comment.getText().toString().trim(), submit));
        skip.setOnClickListener(v -> goHome());
    }

    private void setRating(int value) {
        rating = value;
        for (int i = 0; i < 5; i++) {
            stars[i].setTextColor(i < value ? STAR_ON : STAR_OFF);
        }
        ratingLabel.setText(RATING_LABELS[value]);
    }

    private void submitRating(String comment, Button submit) {
        if (rating == 0) {
            Toast.makeText(this, "Please choose 1 to 5 stars", Toast.LENGTH_SHORT).show();
            return;
        }
        if (rideDocId == null || rideDocId.isEmpty()) {
            goHome();
            return;
        }

        submit.setEnabled(false);

        Map<String, Object> updates = new HashMap<>();
        updates.put("rating", rating);
        updates.put("ratingComment", comment);
        updates.put("ratedAtMillis", System.currentTimeMillis());

        FirebaseFirestore.getInstance().collection("rideRequests").document(rideDocId)
                .update(updates)
                .addOnSuccessListener(unused -> {
                    Toast.makeText(this, "Thanks! You rated " + rating + " star" + (rating > 1 ? "s" : ""),
                            Toast.LENGTH_SHORT).show();
                    goHome();
                })
                .addOnFailureListener(e -> {
                    submit.setEnabled(true);
                    Toast.makeText(this, "Could not save rating: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void goHome() {
        Intent intent = new Intent(this, HomeActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}