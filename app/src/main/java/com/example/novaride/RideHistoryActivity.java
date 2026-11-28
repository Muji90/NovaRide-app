package com.example.novaride;

import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

public class RideHistoryActivity extends AppCompatActivity {

    private FirebaseFirestore firestore;
    private FirebaseAuth auth;
    private LinearLayout root;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        firestore = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();

        ScrollView scroll = NovaRideUI.scrollRoot(this, false);
        root = NovaRideUI.root(this, false);

        root.addView(NovaRideUI.title(this, "Activity", 28));
        root.addView(NovaRideUI.subtitle(this, "Recent NovaRide trips stored using Firebase Firestore."));

        scroll.addView(root);
        setContentView(scroll);

        loadRideHistory();
    }

    private void loadRideHistory() {
        String userId = "guest_user";

        if (auth.getCurrentUser() != null) {
            userId = auth.getCurrentUser().getUid();
        }

        firestore.collection("rideRequests")
                .whereEqualTo("riderUid", userId)
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    if (queryDocumentSnapshots.isEmpty()) {
                        LinearLayout card = NovaRideUI.card(this);
                        card.addView(NovaRideUI.sectionText(this, "No rides yet. Request a ride to see it here."));
                        root.addView(card);
                        return;
                    }

                    for (QueryDocumentSnapshot document : queryDocumentSnapshots) {
                        String pickup = document.getString("pickup");
                        String destination = document.getString("destination");
                        String status = document.getString("status");
                        String driver = document.getString("driverName");
                        String eta = document.getString("eta");
                        String time = document.getString("time");
                        String vehicle = document.getString("vehicle");
                        String plate = document.getString("plate");

                        if (pickup == null) pickup = "Unknown pickup";
                        if (destination == null) destination = "Unknown destination";
                        if (status == null) status = "Unknown";
                        if (driver == null || driver.isEmpty()) driver = "Not assigned yet";
                        if (eta == null || eta.isEmpty()) eta = "Pending";
                        if (time == null) time = "Unknown time";
                        if (vehicle == null || vehicle.isEmpty()) vehicle = "Pending";
                        if (plate == null || plate.isEmpty()) plate = "Pending";

                        LinearLayout card = NovaRideUI.card(this);

                        card.addView(NovaRideUI.chip(this, status));
                        card.addView(NovaRideUI.sectionText(
                                this,
                                "🚘 " + pickup + " → " + destination +
                                        "\nDriver: " + driver +
                                        "\nETA: " + eta +
                                        "\nVehicle: " + vehicle +
                                        "\nPlate: " + plate +
                                        "\nTime: " + time
                        ));

                        if (!status.equals("Completed") && !status.equals("Cancelled by Rider")) {
                            Button cancel = NovaRideUI.secondaryButton(this, "Cancel Ride");
                            String docId = document.getId();

                            cancel.setOnClickListener(v -> cancelRide(docId));
                            card.addView(cancel);
                        }

                        if (status.equals("Completed")) {
                            Button rate = NovaRideUI.primaryButton(this, "Rate Ride 5 Stars");
                            String docId = document.getId();

                            rate.setOnClickListener(v -> rateRide(docId));
                            card.addView(rate);
                        }

                        root.addView(card);
                    }
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Failed to load ride history: " + e.getMessage(), Toast.LENGTH_LONG).show()
                );
    }

    private void cancelRide(String docId) {
        firestore.collection("rideRequests")
                .document(docId)
                .update(
                        "status", "Cancelled by Rider",
                        "eta", "Cancelled",
                        "distance", "N/A"
                )
                .addOnSuccessListener(unused -> {
                    Toast.makeText(this, "Ride cancelled", Toast.LENGTH_SHORT).show();
                    refreshScreen();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Cancel failed: " + e.getMessage(), Toast.LENGTH_LONG).show()
                );
    }

    private void rateRide(String docId) {
        firestore.collection("rideRequests")
                .document(docId)
                .update("rating", 5)
                .addOnSuccessListener(unused -> {
                    Toast.makeText(this, "Ride rated 5 stars", Toast.LENGTH_SHORT).show();
                    refreshScreen();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Rating failed: " + e.getMessage(), Toast.LENGTH_LONG).show()
                );
    }

    private void refreshScreen() {
        root.removeAllViews();
        root.addView(NovaRideUI.title(this, "Activity", 28));
        root.addView(NovaRideUI.subtitle(this, "Recent NovaRide trips stored using Firebase Firestore."));
        loadRideHistory();
    }
}