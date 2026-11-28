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
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = NovaRideUI.root(this, false);
        root.setGravity(Gravity.CENTER);
        root.addView(NovaRideUI.logo(this));
        root.addView(NovaRideUI.title(this, "NovaRide", 36));
        root.addView(NovaRideUI.subtitle(this, "Smart rides. Faster arrivals."));
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(false);
        bar.setProgress(70);
        root.addView(bar, new LinearLayout.LayoutParams(NovaRideUI.dp(this, 190), NovaRideUI.dp(this, 10)));
        TextView loading = NovaRideUI.mutedText(this, "Preparing your ride experience...");
        loading.setGravity(Gravity.CENTER);
        root.addView(loading);
        setContentView(root);
        new Handler().postDelayed(() -> { startActivity(new Intent(this, LoginActivity.class)); finish(); }, 1600);
    }
}
