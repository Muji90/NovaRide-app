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

    private RideDatabaseHelper databaseHelper;
    private EditText pickupInput, destinationInput;

    private FirebaseFirestore firestore;
    private FirebaseAuth auth;

    private double pickupLat = 43.9459;
    private double pickupLng = -78.8967;
    private double destinationLat = 43.8916;
    private double destinationLng = -78.8792;

    private static final int PICKUP_AUTOCOMPLETE_REQUEST = 1001;
    private static final int DESTINATION_AUTOCOMPLETE_REQUEST = 1002;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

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

        pickupInput.setOnClickListener(v -> openPlacesAutocomplete(PICKUP_AUTOCOMPLETE_REQUEST));
        destinationInput.setOnClickListener(v -> openPlacesAutocomplete(DESTINATION_AUTOCOMPLETE_REQUEST));

        confirmRide.setOnClickListener(v -> saveRideToSQLiteAndFirestore());
    }

    private void initializePlaces() {
        if (!Places.isInitialized()) {
            try {
                ApplicationInfo appInfo = getPackageManager().getApplicationInfo(
                        getPackageName(),
                        PackageManager.GET_META_DATA
                );

                String apiKey = appInfo.metaData.getString("com.google.android.geo.API_KEY");

                if (apiKey != null && !apiKey.isEmpty()) {
                    Places.initialize(getApplicationContext(), apiKey);
                } else {
                    Toast.makeText(this, "Google Places API key missing", Toast.LENGTH_LONG).show();
                }

            } catch (Exception e) {
                Toast.makeText(this, "Places initialization failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
    }

    private void openPlacesAutocomplete(int requestCode) {
        List<Place.Field> fields = Arrays.asList(
                Place.Field.ID,
                Place.Field.NAME,
                Place.Field.ADDRESS,
                Place.Field.LAT_LNG
        );

        Intent intent = new Autocomplete.IntentBuilder(
                AutocompleteActivityMode.OVERLAY,
                fields
        ).build(this);

        startActivityForResult(intent, requestCode);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (resultCode == RESULT_OK && data != null) {
            Place place = Autocomplete.getPlaceFromIntent(data);

            String selectedLocation = place.getName();

            if (place.getAddress() != null) {
                selectedLocation = place.getAddress();
            }

            LatLng selectedLatLng = place.getLatLng();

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

        } else if (resultCode == AutocompleteActivity.RESULT_ERROR && data != null) {
            Status status = Autocomplete.getStatusFromIntent(data);

            String errorMessage = status.getStatusMessage();

            if (errorMessage == null || errorMessage.trim().isEmpty()) {
                errorMessage = "Unknown Places API error. Check API key restrictions and enabled APIs.";
            }

            Toast.makeText(this, "Places error: " + errorMessage, Toast.LENGTH_LONG).show();

        } else if (resultCode == RESULT_CANCELED) {
            Toast.makeText(this, "Search cancelled", Toast.LENGTH_SHORT).show();
        }
    }

    private void saveRideToSQLiteAndFirestore() {
        String pickup = pickupInput.getText().toString().trim();
        String destination = destinationInput.getText().toString().trim();

        if (pickup.isEmpty() || destination.isEmpty()) {
            Toast.makeText(this, "Please enter pickup and destination", Toast.LENGTH_SHORT).show();
            return;
        }

        String time = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(new Date());

        long localId = databaseHelper.addRideAndReturnId(
                pickup,
                destination,
                "Pending Driver Acceptance",
                time
        );

        if (localId == -1) {
            Toast.makeText(this, "Ride could not be saved locally", Toast.LENGTH_SHORT).show();
            return;
        }

        String userId = "guest_user";
        String riderEmail = "guest";

        if (auth.getCurrentUser() != null) {
            userId = auth.getCurrentUser().getUid();

            if (auth.getCurrentUser().getEmail() != null) {
                riderEmail = auth.getCurrentUser().getEmail();
            }
        }

        Map<String, Object> ride = new HashMap<>();
        ride.put("localRideId", localId);
        ride.put("riderUid", userId);
        ride.put("riderEmail", riderEmail);
        ride.put("pickup", pickup);
        ride.put("destination", destination);
        ride.put("pickupLat", pickupLat);
        ride.put("pickupLng", pickupLng);
        ride.put("destinationLat", destinationLat);
        ride.put("destinationLng", destinationLng);
        ride.put("status", "Pending Driver Acceptance");
        ride.put("driverName", "");
        ride.put("eta", "");
        ride.put("distance", "");
        ride.put("vehicle", "");
        ride.put("plate", "");
        ride.put("time", time);
        ride.put("createdAtMillis", System.currentTimeMillis());

        firestore.collection("rideRequests")
                .add(ride)
                .addOnSuccessListener(documentReference -> {
                    new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
                            .startTone(ToneGenerator.TONE_PROP_ACK, 250);

                    Toast.makeText(this, "Ride request sent to driver", Toast.LENGTH_LONG).show();

                    Intent intent = new Intent(this, WaitingActivity.class);
                    intent.putExtra("RIDE_DOC_ID", documentReference.getId());
                    startActivity(intent);
                    finish();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Firestore save failed: " + e.getMessage(), Toast.LENGTH_LONG).show()
                );
    }
}