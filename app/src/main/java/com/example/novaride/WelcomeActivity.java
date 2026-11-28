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
        ScrollView scroll = NovaRideUI.scrollRoot(this, true);
        LinearLayout root = NovaRideUI.root(this, true);
        root.setGravity(Gravity.CENTER);

        LinearLayout card = NovaRideUI.darkCard(this);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.addView(NovaRideUI.logo(this));
        TextView title = NovaRideUI.darkTitle(this, "NovaRide", 32);
        title.setTextColor(NovaRideUI.TEAL);
        card.addView(title);
        TextView sub = NovaRideUI.subtitle(this, "Smart rides. Faster arrivals.");
        card.addView(sub);
        Button login = NovaRideUI.primaryButton(this, "Login");
        Button signup = NovaRideUI.secondaryButton(this, "Create Account");
        card.addView(login);
        card.addView(signup);
        root.addView(card);
        scroll.addView(root);
        setContentView(scroll);
        login.setOnClickListener(v -> startActivity(new Intent(this, LoginActivity.class)));
        signup.setOnClickListener(v -> startActivity(new Intent(this, SignUpActivity.class)));
    }
}
