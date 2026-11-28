package com.example.novaride;

import android.app.Activity;
import android.content.Intent;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.Map;

public final class UserRoles {

    public static final String RIDER = "rider";
    public static final String DRIVER = "driver";

    private UserRoles() { }

    // saves the account's role in the Firestore "users" collection
    public static void save(String uid, String name, String email, String role) {
        Map<String, Object> user = new HashMap<>();
        if (name != null) user.put("name", name);
        user.put("email", email);
        user.put("role", role);
        user.put("createdAtMillis", System.currentTimeMillis());

        FirebaseFirestore.getInstance()
                .collection("users")
                .document(uid)
                .set(user, SetOptions.merge());
    }

    // drivers go to the Driver Console, riders go to Home
    public static void openHome(Activity activity, String role, String welcome) {
        Intent intent;
        if (DRIVER.equals(role)) {
            intent = new Intent(activity, DriverActivity.class);
        } else {
            intent = new Intent(activity, HomeActivity.class);
            intent.putExtra("WELCOME_MESSAGE", welcome);
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        activity.startActivity(intent);
        activity.finish();
    }
}