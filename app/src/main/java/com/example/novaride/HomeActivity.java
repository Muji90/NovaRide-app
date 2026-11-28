// ============================================================================
// HomeActivity.java  -  RIDER HOME SCREEN
// ----------------------------------------------------------------------------
// First screen for RIDERS after login (drivers go to DriverActivity instead;
// see UserRoles.openHome).
// Shows: greeting, "Where are you going?", a decorative map
// (GoogleLikeMapView), a sample nearby-drivers card, and buttons:
//   Request Ride -> RideRequestActivity
//   Activity     -> RideHistoryActivity (ride history)
//   Profile      -> MediaActivity (photo, sound, video)
// NOTE: The "nearby drivers" list here is static sample text for the
// dashboard look; the REAL driver is assigned later through Firestore.
// ============================================================================
package com.example.novaride;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

public class HomeActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView scroll = NovaRideUI.scrollRoot(this, false);
        LinearLayout root = NovaRideUI.root(this, false);

        // Read the greeting passed from UserRoles.openHome as an Intent extra.
        // If it's missing (e.g. opened another way), use a default message.
        String welcome = getIntent().getStringExtra("WELCOME_MESSAGE");
        if (welcome == null) welcome = "Welcome to NovaRide!";

        // Top row: a small avatar chip + the greeting text.
        LinearLayout top = NovaRideUI.row(this);
        TextView avatar = NovaRideUI.chip(this, "●");
        avatar.setTextColor(NovaRideUI.TEAL_DARK);
        TextView greeting = NovaRideUI.sectionText(this, welcome);
        greeting.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        top.addView(avatar);
        top.addView(greeting);
        root.addView(top);

        TextView title = NovaRideUI.title(this, "Where are you going?", 26);
        title.setGravity(Gravity.LEFT);
        root.addView(title);

        // Custom-drawn decorative map view (GoogleLikeMapView). false = not in
        // "tracking" mode. It's drawn with Canvas, not the real Google Maps SDK.
        GoogleLikeMapView map = new GoogleLikeMapView(this, false);
        root.addView(map, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, NovaRideUI.dp(this, 430)));

        // Card with sample nearby drivers + the main Request Ride button.
        LinearLayout card = NovaRideUI.card(this);
        card.addView(NovaRideUI.title(this, "Nearby NovaRide Drivers", 20));
        card.addView(NovaRideUI.sectionText(this,
                "Driver Alex • 1.8 km away • 4 min ETA\n" +
                        "Driver Sarah • 2.4 km away • 6 min ETA\n" +
                        "Driver Omar • 3.1 km away • 8 min ETA"));
        Button requestRide = NovaRideUI.primaryButton(this, "Request Ride");
        card.addView(requestRide);
        root.addView(card);

        // Bottom navigation row: two buttons that share the width equally
        // (layout weight 1 each, width 0).
        LinearLayout nav = NovaRideUI.row(this);
        Button history = NovaRideUI.secondaryButton(this, "Activity");
        Button profile = NovaRideUI.secondaryButton(this, "Profile");
        nav.addView(history, new LinearLayout.LayoutParams(0, NovaRideUI.dp(this, 54), 1));
        nav.addView(profile, new LinearLayout.LayoutParams(0, NovaRideUI.dp(this, 54), 1));
        root.addView(nav);

        scroll.addView(root);
        setContentView(scroll);

        // Navigation using explicit Intents. These do not finish() Home, so the
        // rider can press Back to come back here.
        requestRide.setOnClickListener(v -> startActivity(new Intent(this, RideRequestActivity.class)));
        history.setOnClickListener(v -> startActivity(new Intent(this, RideHistoryActivity.class)));
        profile.setOnClickListener(v -> startActivity(new Intent(this, MediaActivity.class)));
    }
}