// ============================================================================
// MainActivity.java  -  APP ENTRY POINT
// ----------------------------------------------------------------------------
// This is the LAUNCHER activity declared in AndroidManifest.xml (the one with
// the MAIN / LAUNCHER intent-filter). Android starts this class first when the
// user taps the NovaRide icon.
// It does no work of its own: it immediately forwards to SplashActivity and
// closes itself.
// Q: "What runs first when the app opens?"  -> MainActivity -> SplashActivity
// -> LoginActivity.
// ============================================================================
package com.example.novaride;

import android.content.Intent;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;

// AppCompatActivity = base class for a screen, gives backwards-compatible
// features (action bar, themes) on older Android versions.
public class MainActivity extends AppCompatActivity {
    @Override

    // onCreate() is the FIRST lifecycle method called when the activity is created.
    protected void onCreate(Bundle savedInstanceState) {
        // Always call the parent's onCreate first so Android can set up the activity.
        super.onCreate(savedInstanceState);

        // Explicit Intent: we name the exact class we want to open (SplashActivity).
        startActivity(new Intent(MainActivity.this, SplashActivity.class));

        // finish() removes MainActivity from the back stack so pressing Back on the
        // splash/login screen does not return to this empty screen.
        finish();
    }
}
