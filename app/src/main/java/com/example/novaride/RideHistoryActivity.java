// ============================================================================
// RideHistoryActivity.java  -  RIDER "ACTIVITY" (RIDE HISTORY) SCREEN
// ----------------------------------------------------------------------------
// Loads all of the logged-in rider's rides from Firestore (rideRequests where
// riderUid == my UID) and shows each as a card with pickup, destination,
// driver, ETA, vehicle, plate, time and status.
// - Rides that are still open get a "Cancel Ride" button.
// - Completed rides get a quick "Rate Ride 5 Stars" button.
// Q: "How is ride history loaded?" -> a Firestore QUERY with whereEqualTo
// on riderUid, using get() (one-time read, not a live listener).
// ============================================================================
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

    // The vertical layout that holds the cards (field so other methods can add to it).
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

        // Load rides when the screen opens.
        loadRideHistory();
    }

    // ===== LOAD HISTORY FROM FIRESTORE =====
    private void loadRideHistory() {
        String userId = "guest_user";

        // Use the logged-in user's UID (fallback "guest_user" if not logged in).
        if (auth.getCurrentUser() != null) {
            userId = auth.getCurrentUser().getUid();
        }

        // QUERY: every document in rideRequests whose riderUid equals my UID.
        // Security rules also require the user to be signed in.
        firestore.collection("rideRequests")
                .whereEqualTo("riderUid", userId)
                .get()

                // queryDocumentSnapshots = list of matching documents.
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    // No rides -> show a friendly empty-state card.
                    if (queryDocumentSnapshots.isEmpty()) {
                        LinearLayout card = NovaRideUI.card(this);
                        card.addView(NovaRideUI.sectionText(this, "No rides yet. Request a ride to see it here."));
                        root.addView(card);
                        return;
                    }

                    // Loop over every ride document and read its fields.
                    for (QueryDocumentSnapshot document : queryDocumentSnapshots) {
                        String pickup = document.getString("pickup");
                        String destination = document.getString("destination");
                        String status = document.getString("status");
                        String driver = document.getString("driverName");
                        String eta = document.getString("eta");
                        String time = document.getString("time");
                        String vehicle = document.getString("vehicle");
                        String plate = document.getString("plate");

                        // Replace missing (null/empty) values with readable defaults so the UI
                        // never
                        // shows "null".
                        if (pickup == null) pickup = "Unknown pickup";
                        if (destination == null) destination = "Unknown destination";
                        if (status == null) status = "Unknown";
                        if (driver == null || driver.isEmpty()) driver = "Not assigned yet";
                        if (eta == null || eta.isEmpty()) eta = "Pending";
                        if (time == null) time = "Unknown time";
                        if (vehicle == null || vehicle.isEmpty()) vehicle = "Pending";
                        if (plate == null || plate.isEmpty()) plate = "Pending";

                        LinearLayout card = NovaRideUI.card(this);

                        // Status chip at the top of the card (e.g. "Completed").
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

                        // Ride still active -> allow cancelling. getId() = Firestore document ID.
                        if (!status.equals("Completed") && !status.equals("Cancelled by Rider")) {
                            Button cancel = NovaRideUI.secondaryButton(this, "Cancel Ride");
                            String docId = document.getId();

                            cancel.setOnClickListener(v -> cancelRide(docId));
                            card.addView(cancel);
                        }

                        // Completed -> allow rating.
                        if (status.equals("Completed")) {
                            Button rate = NovaRideUI.primaryButton(this, "Rate Ride 5 Stars");
                            String docId = document.getId();

                            rate.setOnClickListener(v -> rateRide(docId));
                            card.addView(rate);
                        }

                        root.addView(card);
                    }
                })

                // Network/permission error -> show message.
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Failed to load ride history: " + e.getMessage(), Toast.LENGTH_LONG).show()
                );
    }

    // Cancel = update the status fields of that document.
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

    // Quick rating: writes rating = 5 to the ride document.
    // (The full star + comment rating is in TripCompleteActivity.)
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

    // Clear the screen and reload so the cards show the new status.
    private void refreshScreen() {
        root.removeAllViews();
        root.addView(NovaRideUI.title(this, "Activity", 28));
        root.addView(NovaRideUI.subtitle(this, "Recent NovaRide trips stored using Firebase Firestore."));
        loadRideHistory();
    }
}