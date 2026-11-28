package com.example.novaride;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

public class LoginActivity extends AppCompatActivity {

    private FirebaseAuth auth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        auth = FirebaseAuth.getInstance();

        ScrollView scroll = NovaRideUI.scrollRoot(this, true);
        LinearLayout root = NovaRideUI.root(this, true);
        root.setGravity(Gravity.CENTER);

        LinearLayout card = NovaRideUI.darkCard(this);
        card.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView logo = NovaRideUI.darkTitle(this, "NovaRide", 26);
        logo.setTextColor(NovaRideUI.TEAL);
        card.addView(logo);
        card.addView(NovaRideUI.subtitle(this, "Welcome Back"));

        EditText email = NovaRideUI.darkInput(this, "Email");
        EditText password = NovaRideUI.darkInput(this, "Password");
        password.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        Button login = NovaRideUI.primaryButton(this, "Login");
        Button google = NovaRideUI.secondaryButton(this, "Continue with Google");
        TextView signUp = NovaRideUI.subtitle(this, "Don’t have an account? Sign up");

        card.addView(email);
        card.addView(password);
        card.addView(login);
        card.addView(google);
        card.addView(signUp);

        root.addView(card);
        scroll.addView(root);
        setContentView(scroll);

        login.setOnClickListener(v -> {
            String emailText = email.getText().toString().trim();
            String passwordText = password.getText().toString();

            if (emailText.isEmpty() || passwordText.isEmpty()) {
                Toast.makeText(this, "Please enter email and password", Toast.LENGTH_SHORT).show();
                return;
            }

            login.setEnabled(false);

            auth.signInWithEmailAndPassword(emailText, passwordText)
                    .addOnCompleteListener(task -> {
                        if (task.isSuccessful() && auth.getCurrentUser() != null) {
                            openHomeForRole(auth.getCurrentUser().getUid(), emailText);
                        } else {
                            login.setEnabled(true);
                            String errorMessage = "Invalid email or password";

                            if (task.getException() != null && task.getException().getMessage() != null) {
                                errorMessage = task.getException().getMessage();
                            }

                            Toast.makeText(this, errorMessage, Toast.LENGTH_LONG).show();
                        }
                    });
        });

        google.setOnClickListener(v ->
                Toast.makeText(this, "Google login placeholder for prototype", Toast.LENGTH_SHORT).show());

        signUp.setOnClickListener(v ->
                startActivity(new Intent(this, SignUpActivity.class)));
    }

    // reads the role saved at sign up; older accounts without a role are treated as riders
    private void openHomeForRole(String uid, String emailText) {
        FirebaseFirestore.getInstance().collection("users").document(uid).get()
                .addOnCompleteListener(task -> {
                    String role = UserRoles.RIDER;
                    String name = null;

                    if (task.isSuccessful() && task.getResult() != null && task.getResult().exists()) {
                        String saved = task.getResult().getString("role");
                        if (saved != null) role = saved;
                        name = task.getResult().getString("name");
                    } else if (task.isSuccessful()) {
                        UserRoles.save(uid, null, emailText, UserRoles.RIDER);
                    }

                    String welcome = name != null ? "Welcome back, " + name : "Welcome Back to NovaRide!";
                    Toast.makeText(this, "Login successful", Toast.LENGTH_SHORT).show();
                    UserRoles.openHome(this, role, welcome);
                });
    }
}