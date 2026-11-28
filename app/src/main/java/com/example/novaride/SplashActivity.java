// ============================================================================
// SplashActivity.java  -  SPLASH / LOADING SCREEN
// ----------------------------------------------------------------------------
// Shows the NovaRide logo, slogan and a progress bar for 1.6 seconds, then
// opens LoginActivity automatically.
// NOTE: The UI is built in Java code (not XML) using our helper class
// NovaRideUI, so every screen shares the same colours, fonts and spacing.
// Q: "Why no XML layouts?" -> NovaRideUI builds views programmatically so
// styling is consistent and changed in one place.
// ============================================================================
package com.example.novaride;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

public class SplashActivity extends AppCompatActivity {
    @Override

    // onCreate: build the screen and schedule the jump to the login screen.
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // root = vertical LinearLayout created by NovaRideUI (false = light theme).
        LinearLayout root = NovaRideUI.root(this, false);

        // Centre everything vertically and horizontally.
        root.setGravity(Gravity.CENTER);

        // Add the app logo, title and slogan (all styled by NovaRideUI helpers).
        root.addView(NovaRideUI.logo(this));
        root.addView(NovaRideUI.title(this, "NovaRide", 36));
        root.addView(NovaRideUI.subtitle(this, "Smart rides. Faster arrivals."));

        // Horizontal progress bar (decorative - it is not tracking real loading).
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(false);
        bar.setProgress(70);

        // dp() converts density-independent pixels to real pixels so the bar is the
        // same physical size on every phone.
        root.addView(bar, new LinearLayout.LayoutParams(NovaRideUI.dp(this, 190), NovaRideUI.dp(this, 10)));
        TextView loading = NovaRideUI.mutedText(this, "Preparing your ride experience...");
        loading.setGravity(Gravity.CENTER);
        root.addView(loading);

        // setContentView attaches our programmatically-built layout to the screen.
        setContentView(root);

        // Handler.postDelayed runs the lambda after 1600 ms (1.6 s) on the main/UI
        // thread: open LoginActivity, then finish() so Back doesn't return here.
        new Handler().postDelayed(() -> { startActivity(new Intent(this, LoginActivity.class)); finish(); }, 1600);
    }
}
