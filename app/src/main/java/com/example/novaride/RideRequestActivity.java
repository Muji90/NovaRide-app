// ============================================================================
// RideRequestActivity.java  -  RIDER REQUESTS A RIDE (PLACES + SQLITE + FIRESTORE)
// ----------------------------------------------------------------------------
// 1) Rider taps Pickup / Destination -> Google Places AUTOCOMPLETE overlay
//    opens -> returns a real address + latitude/longitude.
// 2) Rider taps "Request Ride" -> saveRideToSQLiteAndFirestore():
//      a) INSERT into local SQLite (gets localId)
//      b) .add() a new document to Firestore "rideRequests" with
//         status = "Pending Driver Acceptance"  (Firestore makes the doc ID)
//      c) on success open WaitingActivity with RIDE_DOC_ID = that new ID
// 3) The driver's console is listening for pending rides and sees it.
// Q: "What creates the Firestore ride document?" -> .add(ride) in
//    saveRideToSQLiteAndFirestore(); Firestore auto-generates the ID.
// Q: "How do you get coordinates?" -> Place.Field.LAT_LNG from Places.
// ============================================================================
package com.example.novaride;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.gms.common.api.Status;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.libraries.places.api.Places;
import com.google.android.libraries.places.api.model.Place;
import com.google.android.libraries.places.widget.Autocomplete;
import com.google.android.libraries.places.widget.AutocompleteActivity;
import com.google.android.libraries.places.widget.model.AutocompleteActivityMode;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class RideRequestActivity extends AppCompatActivity {

    // Local SQLite helper.
    private RideDatabaseHelper databaseHelper;
    private EditText pickupInput, destinationInput;

    // Firebase clients: Firestore database + Authentication.
    private FirebaseFirestore firestore;
    private FirebaseAuth auth;

    // Default coordinates (Oshawa area) used if Places doesn't return a LatLng.
    // They are replaced by the real coordinates the user selects.
    private double pickupLat = 43.9459;
    private double pickupLng = -78.8967;
    private double destinationLat = 43.8916;
    private double destinationLng = -78.8792;

    // Request codes tell onActivityResult WHICH field the result is for.
    private static final int PICKUP_AUTOCOMPLETE_REQUEST = 1001;
    private static final int DESTINATION_AUTOCOMPLETE_REQUEST = 1002;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Places must be initialised with the API key before it can be used.
        initializePlaces();

        databaseHelper = new RideDatabaseHelper(this);
        firestore = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();

        ScrollView scroll = NovaRideUI.scrollRoot(this, false);
        LinearLayout root = NovaRideUI.root(this, false);

        root.addView(NovaRideUI.title(this, "Request a Ride", 28));
        root.addView(NovaRideUI.subtitle(this, "Choose pickup and destination using Google Places Autocomplete."));

        LinearLayout card = NovaRideUI.card(this);

        pickupInput = NovaRideUI.input(this, "Pickup location");
        destinationInput = NovaRideUI.input(this, "Destination");

        pickupInput.setHint("Select Pickup Location");
        destinationInput.setHint("Select Destination");

        // The inputs are NOT typed into: setFocusable(false) stops the keyboard and
        // a click opens the Places search instead.
        pickupInput.setFocusable(false);
        pickupInput.setFocusableInTouchMode(false);
        pickupInput.setClickable(true);

        destinationInput.setFocusable(false);
        destinationInput.setFocusableInTouchMode(false);
        destinationInput.setClickable(true);

        Button confirmRide = NovaRideUI.primaryButton(this, "Request Ride");

        card.addView(NovaRideUI.chip(this, "Economy • Autonomous • Google Places enabled"));
        card.addView(pickupInput);
        card.addView(destinationInput);
        card.addView(confirmRide);

        root.addView(card);
        scroll.addView(root);
        setContentView(scroll);

        // Click a field -> open Places Autocomplete for that field.
        pickupInput.setOnClickListener(v -> openPlacesAutocomplete(PICKUP_AUTOCOMPLETE_REQUEST));
        destinationInput.setOnClickListener(v -> openPlacesAutocomplete(DESTINATION_AUTOCOMPLETE_REQUEST));

        // Request button -> save the ride (SQLite + Firestore).
        confirmRide.setOnClickListener(v -> saveRideToSQLiteAndFirestore());
    }

    // ===== INITIALISE GOOGLE PLACES =====
    private void initializePlaces() {
        if (!Places.isInitialized()) {
            try {
                // Read the API key from AndroidManifest.xml <meta-data
                // android:name="com.google.android.geo.API_KEY"> so the key is stored in only
                // one place (the same key is used by Google Maps).
                ApplicationInfo appInfo = getPackageManager().getApplicationInfo(
                        getPackageName(),
                        PackageManager.GET_META_DATA
                );

                String apiKey = appInfo.metaData.getString("com.google.android.geo.API_KEY");

                if (apiKey != null && !apiKey.isEmpty()) {
                    // Places.initialize must run once before any Places call.
                    Places.initialize(getApplicationContext(), apiKey);
                } else {
                    Toast.makeText(this, "Google Places API key missing", Toast.LENGTH_LONG).show();
                }

            } catch (Exception e) {
                Toast.makeText(this, "Places initialization failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
    }

    // ===== OPEN PLACES AUTOCOMPLETE =====
    // Fields we want back for the selected place: id, name, address, lat/lng.
    // (Requesting only needed fields keeps the API cost down.)
    private void openPlacesAutocomplete(int requestCode) {
        List<Place.Field> fields = Arrays.asList(
                Place.Field.ID,
                Place.Field.NAME,
                Place.Field.ADDRESS,
                Place.Field.LAT_LNG
        );

        // OVERLAY mode = search box appears on top of the current screen.
        Intent intent = new Autocomplete.IntentBuilder(
                AutocompleteActivityMode.OVERLAY,
                fields
        ).build(this);

        // Start the Places search screen; the result comes back in onActivityResult.
        startActivityForResult(intent, requestCode);
    }

    // ===== RESULT FROM PLACES =====
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        // User picked a place successfully.
        if (resultCode == RESULT_OK && data != null) {
            Place place = Autocomplete.getPlaceFromIntent(data);

            // Prefer the full address; fall back to the place name.
            String selectedLocation = place.getName();

            if (place.getAddress() != null) {
                selectedLocation = place.getAddress();
            }

            // The coordinates of the chosen place.
            LatLng selectedLatLng = place.getLatLng();

            // Which field was this for? Fill the text and save the coordinates.
            if (requestCode == PICKUP_AUTOCOMPLETE_REQUEST) {
                pickupInput.setText(selectedLocation);

                if (selectedLatLng != null) {
                    pickupLat = selectedLatLng.latitude;
                    pickupLng = selectedLatLng.longitude;
                }

            } else if (requestCode == DESTINATION_AUTOCOMPLETE_REQUEST) {
                destinationInput.setText(selectedLocation);

                if (selectedLatLng != null) {
                    destinationLat = selectedLatLng.latitude;
                    destinationLng = selectedLatLng.longitude;
                }
            }

        // Places returned an error (usually API key restrictions or API not enabled).
        } else if (resultCode == AutocompleteActivity.RESULT_ERROR && data != null) {
            Status status = Autocomplete.getStatusFromIntent(data);

            String errorMessage = status.getStatusMessage();

            if (errorMessage == null || errorMessage.trim().isEmpty()) {
                errorMessage = "Unknown Places API error. Check API key restrictions and enabled APIs.";
            }

            Toast.makeText(this, "Places error: " + errorMessage, Toast.LENGTH_LONG).show();

        // User closed the search without choosing.
        } else if (resultCode == RESULT_CANCELED) {
            Toast.makeText(this, "Search cancelled", Toast.LENGTH_SHORT).show();
        }
    }

    // ===== SAVE THE RIDE (SQLITE + FIRESTORE) =====
    private void saveRideToSQLiteAndFirestore() {
        String pickup = pickupInput.getText().toString().trim();
        String destination = destinationInput.getText().toString().trim();

        // Both fields are required.
        if (pickup.isEmpty() || destination.isEmpty()) {
            Toast.makeText(this, "Please enter pickup and destination", Toast.LENGTH_SHORT).show();
            return;
        }

        // Human-readable request time, e.g. "2026-11-28 16:30".
        String time = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(new Date());

        // STEP 1 - SQLite: insert locally and get the local row ID.
        long localId = databaseHelper.addRideAndReturnId(
                pickup,
                destination,
                "Pending Driver Acceptance",
                time
        );

        // -1 means the local insert failed -> stop.
        if (localId == -1) {
            Toast.makeText(this, "Ride could not be saved locally", Toast.LENGTH_SHORT).show();
            return;
        }

        // Rider identity from Firebase Auth (UID links the ride to this rider).
        String userId = "guest_user";
        String riderEmail = "guest";

        if (auth.getCurrentUser() != null) {
            userId = auth.getCurrentUser().getUid();

            if (auth.getCurrentUser().getEmail() != null) {
                riderEmail = auth.getCurrentUser().getEmail();
            }
        }

        // STEP 2 - Build the Firestore document as a Map of fields.
        // Driver fields start EMPTY; the driver's phone fills them when accepting.
        Map<String, Object> ride = new HashMap<>();

        // Link back to the local SQLite row.
        ride.put("localRideId", localId);
        ride.put("riderUid", userId);
        ride.put("riderEmail", riderEmail);
        ride.put("pickup", pickup);
        ride.put("destination", destination);

        // Coordinates from Google Places - used by both maps.
        ride.put("pickupLat", pickupLat);
        ride.put("pickupLng", pickupLng);
        ride.put("destinationLat", destinationLat);
        ride.put("destinationLng", destinationLng);

        // Starting status. The driver console listens for exactly this value.
        ride.put("status", "Pending Driver Acceptance");
        ride.put("driverName", "");
        ride.put("eta", "");
        ride.put("distance", "");
        ride.put("vehicle", "");
        ride.put("plate", "");
        ride.put("time", time);
        ride.put("createdAtMillis", System.currentTimeMillis());

        // STEP 3 - .add() creates a NEW document in "rideRequests" with an
        // AUTO-GENERATED ID. Asynchronous: the listener runs when Firestore confirms.
        firestore.collection("rideRequests")
                .add(ride)
                .addOnSuccessListener(documentReference -> {
                    // Short confirmation beep.
                    new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
                            .startTone(ToneGenerator.TONE_PROP_ACK, 250);

                    Toast.makeText(this, "Ride request sent to driver", Toast.LENGTH_LONG).show();

                    // Open the waiting screen and pass the new document ID so it can listen to
                    // THIS ride. finish() so Back doesn't return to the request form.
                    Intent intent = new Intent(this, WaitingActivity.class);
                    intent.putExtra("RIDE_DOC_ID", documentReference.getId());
                    startActivity(intent);
                    finish();
                })

                // Save failed (no internet, rules denied...) -> show the error.
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Firestore save failed: " + e.getMessage(), Toast.LENGTH_LONG).show()
                );
    }
}