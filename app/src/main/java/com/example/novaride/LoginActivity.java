// ============================================================================
// LoginActivity.java  -  LOGIN SCREEN (FIREBASE AUTHENTICATION)
// ----------------------------------------------------------------------------
// Flow:  email + password  ->  Firebase Auth signInWithEmailAndPassword
//        -> success gives us the user's UID
//        -> read Firestore users/{uid} to get the ROLE and NAME
//        -> UserRoles.openHome sends driver -> DriverActivity, rider -> Home
// Q: "Walk me through login." -> exactly the flow above.
// Q: "Is login synchronous?" -> No. Firebase calls are ASYNCHRONOUS: they
//    return a Task and we react in addOnCompleteListener when it finishes,
//    so the UI thread is never blocked.
// ============================================================================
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

    // FirebaseAuth = the Firebase Authentication client (handles sign-in).
    private FirebaseAuth auth;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // getInstance() returns the single shared FirebaseAuth object for the app.
        auth = FirebaseAuth.getInstance();

        // Build the dark-themed login UI in code using NovaRideUI helpers.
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

        // Hide the typed characters (shows dots) for the password field.
        password.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        Button login = NovaRideUI.primaryButton(this, "Login");

        // "Continue with Google" is only a placeholder button in this prototype.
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

        // ===== LOGIN BUTTON =====
        login.setOnClickListener(v -> {
            // trim() removes accidental spaces around the email.
            String emailText = email.getText().toString().trim();
            String passwordText = password.getText().toString();

            // Basic validation: don't call Firebase with empty fields.
            if (emailText.isEmpty() || passwordText.isEmpty()) {
                Toast.makeText(this, "Please enter email and password", Toast.LENGTH_SHORT).show();
                return;
            }

            // Disable the button so the user can't tap it twice while waiting.
            login.setEnabled(false);

            // Firebase Auth checks the email/password on Google's servers.
            // This is ASYNCHRONOUS - the result arrives later in the listener below.
            auth.signInWithEmailAndPassword(emailText, passwordText)
                    .addOnCompleteListener(task -> {
                        // Success AND we have a logged-in user -> look up their role.
                        if (task.isSuccessful() && auth.getCurrentUser() != null) {
                            openHomeForRole(auth.getCurrentUser().getUid(), emailText);

                        // Failure: re-enable the button and show Firebase's error message
                        // (e.g. wrong password, no user with this email, badly formatted email).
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

        // Placeholder: only shows a Toast (Google sign-in not implemented).
        google.setOnClickListener(v ->
                Toast.makeText(this, "Google login placeholder for prototype", Toast.LENGTH_SHORT).show());

        // "Sign up" text opens the SignUpActivity.
        signUp.setOnClickListener(v ->
                startActivity(new Intent(this, SignUpActivity.class)));
    }

    // ===== ROLE LOOKUP AFTER LOGIN =====
    // reads the role saved at sign up; older accounts without a role are treated as riders
    private void openHomeForRole(String uid, String emailText) {
        // Read ONE document: users/{uid}. get() fetches it once (not a live
        // listener, because we only need the role at login time).
        FirebaseFirestore.getInstance().collection("users").document(uid).get()
                .addOnCompleteListener(task -> {
                    // Default to RIDER in case the document or field is missing.
                    String role = UserRoles.RIDER;
                    String name = null;

                    // Document exists -> read the saved "role" and "name" fields.
                    if (task.isSuccessful() && task.getResult() != null && task.getResult().exists()) {
                        String saved = task.getResult().getString("role");
                        if (saved != null) role = saved;
                        name = task.getResult().getString("name");

                    // Old account with no users/{uid} document -> create one as a rider so the
                    // app keeps working.
                    } else if (task.isSuccessful()) {
                        UserRoles.save(uid, null, emailText, UserRoles.RIDER);
                    }

                    // Ternary operator: personal greeting if we know the name.
                    String welcome = name != null ? "Welcome back, " + name : "Welcome Back to NovaRide!";
                    Toast.makeText(this, "Login successful", Toast.LENGTH_SHORT).show();

                    // Open the correct home screen for this role (see UserRoles.openHome).
                    UserRoles.openHome(this, role, welcome);
                });
    }
}