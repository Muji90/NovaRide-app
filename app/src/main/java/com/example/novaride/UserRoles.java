// ============================================================================
// UserRoles.java  -  RIDER / DRIVER ROLE HELPER
// ----------------------------------------------------------------------------
// Two jobs:
// 1) save()     -> writes the user's profile + role into Firestore
//                  users/{uid}  (called at sign-up and as a fallback at login)
// 2) openHome() -> sends the user to the right first screen based on role:
//                  driver -> DriverActivity (Driver Console)
//                  rider  -> HomeActivity
// Q: "How does the app know if someone is a rider or driver?"
// -> The role is a field in Firestore users/{uid}. Firebase Auth only stores
//    email/password; the ROLE lives in Firestore.
// IMPORTANT: the role only chooses the screen (navigation). Security is
// enforced by Firestore rules, not by this class ("role != authorization").
// ============================================================================
package com.example.novaride;

import android.app.Activity;
import android.content.Intent;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.Map;

public final class UserRoles {

    // Constant strings so we never mistype "rider"/"driver" anywhere in the app.
    public static final String RIDER = "rider";
    public static final String DRIVER = "driver";

    // Private constructor: utility class, never instantiated.
    private UserRoles() { }

    // saves the account's role in the Firestore "users" collection
    public static void save(String uid, String name, String email, String role) {
        // Build a key/value Map - Firestore stores documents as maps of fields.
        Map<String, Object> user = new HashMap<>();

        // Only write the name if we have one (login fallback may not know the name).
        if (name != null) user.put("name", name);
        user.put("email", email);
        user.put("role", role);

        // Timestamp in milliseconds since 1970 (used to know when account was made).
        user.put("createdAtMillis", System.currentTimeMillis());

        // Path: users/{uid}. The document ID is the Firebase Auth UID, so each user
        // has exactly ONE profile document that we can find directly.
        // set(..., SetOptions.merge()) = create the doc if missing, otherwise only
        // update these fields and KEEP other existing fields (e.g. driver photos).
        FirebaseFirestore.getInstance()
                .collection("users")
                .document(uid)
                .set(user, SetOptions.merge());
    }

    // drivers go to the Driver Console, riders go to Home
    // Called by LoginActivity / SignUpActivity after the role is known.
    public static void openHome(Activity activity, String role, String welcome) {
        Intent intent;

        // DRIVER.equals(role) is null-safe (works even if role is null -> rider).
        if (DRIVER.equals(role)) {
            intent = new Intent(activity, DriverActivity.class);
        } else {
            intent = new Intent(activity, HomeActivity.class);

            // Riders get a greeting message passed as an Intent "extra".
            intent.putExtra("WELCOME_MESSAGE", welcome);
        }

        // NEW_TASK | CLEAR_TASK wipes the back stack: after logging in, pressing Back
        // cannot return to the Login/Sign-up screens.
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        activity.startActivity(intent);
        activity.finish();
    }
}