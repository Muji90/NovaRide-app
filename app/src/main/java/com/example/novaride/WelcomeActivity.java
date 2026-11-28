// ============================================================================
// WelcomeActivity.java  -  WELCOME SCREEN
// ----------------------------------------------------------------------------
// First screen a logged-out user sees after logout: logo + two buttons
// ("Login" and "Create Account"). Pure navigation, no Firebase work here.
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

public class WelcomeActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // ScrollView lets the content scroll on small screens. true = dark theme.
        ScrollView scroll = NovaRideUI.scrollRoot(this, true);
        LinearLayout root = NovaRideUI.root(this, true);
        root.setGravity(Gravity.CENTER);

        // darkCard = a rounded dark container from NovaRideUI.
        LinearLayout card = NovaRideUI.darkCard(this);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.addView(NovaRideUI.logo(this));
        TextView title = NovaRideUI.darkTitle(this, "NovaRide", 32);

        // Title in our brand teal colour (constant defined in NovaRideUI).
        title.setTextColor(NovaRideUI.TEAL);
        card.addView(title);
        TextView sub = NovaRideUI.subtitle(this, "Smart rides. Faster arrivals.");
        card.addView(sub);

        // Primary (filled) and secondary (outlined) buttons from NovaRideUI.
        Button login = NovaRideUI.primaryButton(this, "Login");
        Button signup = NovaRideUI.secondaryButton(this, "Create Account");
        card.addView(login);
        card.addView(signup);
        root.addView(card);

        // The ScrollView can only hold ONE child, so we add the whole root layout.
        scroll.addView(root);
        setContentView(scroll);

        // Click listeners using lambdas: each button opens its screen with an
        // explicit Intent. We do NOT finish() here, so Back returns to Welcome.
        login.setOnClickListener(v -> startActivity(new Intent(this, LoginActivity.class)));
        signup.setOnClickListener(v -> startActivity(new Intent(this, SignUpActivity.class)));
    }
}
