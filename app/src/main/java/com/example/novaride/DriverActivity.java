package com.example.novaride;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Color;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.Polyline;
import com.google.android.gms.maps.model.PolylineOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class DriverActivity extends AppCompatActivity {

    private static final int STAGE_NONE = 0;
    private static final int STAGE_PENDING = 1;
    private static final int STAGE_TO_PICKUP = 2;
    private static final int STAGE_AT_PICKUP = 3;
    private static final int STAGE_TRIP = 4;
    private static final int STAGE_AT_DESTINATION = 5;

    private static final long TICK_MS = 1000;
    private static final int STEPS_TO_PICKUP = 25;
    private static final int STEPS_TRIP = 30;
    private static final String MAP_VIEW_BUNDLE_KEY = "DriverMapViewBundleKey";

    private FirebaseFirestore firestore;
    private LinearLayout contentCard;
    private TextView liveText;
    private Button actionButton;

    private MapView mapView;
    private GoogleMap googleMap;
    private Marker carMarker;
    private Polyline routeLine;

    private ListenerRegistration requestListener;
    private ListenerRegistration rideListener;
    private boolean liveMode = false;
    private int stage = STAGE_NONE;

    private final Handler simHandler = new Handler(Looper.getMainLooper());
    private Runnable simRunnable;

    private String currentRideDocId = "";
    private String currentPickup = "Ontario Tech University";
    private String currentDestination = "Oshawa Centre";
    private LatLng pickup = new LatLng(43.9459, -78.8967);
    private LatLng destination = new LatLng(43.8916, -78.8792);
    private LatLng driverPos = RideUtils.driverStart(pickup);

    private String driverName = "Driver";
    private String driverVehicle = RideUtils.VEHICLE;
    private String driverPlate = RideUtils.PLATE;
    private TextView driverChip;

    @SuppressLint("ClickableViewAccessibility")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        firestore = FirebaseFirestore.getInstance();

        ScrollView scroll = NovaRideUI.scrollRoot(this, false);
        LinearLayout root = NovaRideUI.root(this, false);

        TextView title = NovaRideUI.title(this, "Driver Console", 28);
        title.setGravity(Gravity.LEFT);
        root.addView(title);

        driverChip = NovaRideUI.chip(this, "DRIVER");
        root.addView(driverChip);
        root.addView(NovaRideUI.subtitle(this, "Receive rider requests, accept trips, and navigate to pickup."));

        Bundle mapViewBundle = savedInstanceState != null ? savedInstanceState.getBundle(MAP_VIEW_BUNDLE_KEY) : null;
        mapView = new MapView(this);
        mapView.onCreate(mapViewBundle);
        root.addView(mapView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, NovaRideUI.dp(this, 280)));

        // stop the ScrollView from stealing drag gestures on the map
        mapView.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN || event.getAction() == MotionEvent.ACTION_MOVE) {
                scroll.requestDisallowInterceptTouchEvent(true);
            } else if (event.getAction() == MotionEvent.ACTION_UP) {
                scroll.requestDisallowInterceptTouchEvent(false);
            }
            return false;
        });

        mapView.getMapAsync(map -> {
            googleMap = map;
            googleMap.getUiSettings().setZoomControlsEnabled(true);
            googleMap.getUiSettings().setCompassEnabled(true);
            drawMap();
        });

        contentCard = NovaRideUI.card(this);
        root.addView(contentCard);

        LinearLayout nav = NovaRideUI.row(this);
        Button refresh = NovaRideUI.secondaryButton(this, "Refresh");
        Button profile = NovaRideUI.secondaryButton(this, "Profile");
        Button logout = NovaRideUI.secondaryButton(this, "Logout");
        nav.addView(refresh, new LinearLayout.LayoutParams(0, NovaRideUI.dp(this, 52), 1));
        nav.addView(profile, new LinearLayout.LayoutParams(0, NovaRideUI.dp(this, 52), 1));
        nav.addView(logout, new LinearLayout.LayoutParams(0, NovaRideUI.dp(this, 52), 1));
        root.addView(nav);

        scroll.addView(root);
        setContentView(scroll);

        String passedDocId = getIntent().getStringExtra("RIDE_DOC_ID");
        if (passedDocId != null && !passedDocId.isEmpty()) {
            loadRideById(passedDocId);
        } else {
            liveMode = true; // listener is started in onStart()
        }

        refresh.setOnClickListener(v -> {
            if (stage <= STAGE_PENDING) loadLatestPendingRequest();
        });
        profile.setOnClickListener(v -> startActivity(new Intent(this, DriverProfileActivity.class)));
        logout.setOnClickListener(v -> logout());
    }

    // loads the name, car and plate from the driver's profile
    private void loadDriverProfile() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;

        String email = user.getEmail();
        if (email != null && email.contains("@")) driverName = capitalize(email.substring(0, email.indexOf('@')));
        updateDriverChip(email);

        firestore.collection("users").document(user.getUid()).get()
                .addOnSuccessListener(doc -> {
                    String name = doc.getString("name");
                    String vehicle = doc.getString("vehicle");
                    String plate = doc.getString("plate");
                    if (name != null && !name.trim().isEmpty()) driverName = name.trim();
                    if (vehicle != null && !vehicle.isEmpty()) driverVehicle = vehicle;
                    if (plate != null && !plate.isEmpty()) driverPlate = plate;

                    updateDriverChip(email);
                    if (carMarker != null) {
                        carMarker.setTitle("You (" + driverName + ")");
                        carMarker.setSnippet(driverVehicle);
                    }
                });
    }

    private void updateDriverChip(String email) {
        driverChip.setText("DRIVER • " + driverName + (email != null ? " • " + email : ""));
    }

    private String capitalize(String text) {
        if (text.isEmpty()) return text;
        return text.substring(0, 1).toUpperCase() + text.substring(1);
    }

    // ---------- map ----------

    private void drawMap() {
        if (googleMap == null) return;

        googleMap.clear();
        carMarker = googleMap.addMarker(new MarkerOptions()
                .position(driverPos)
                .title("You (" + driverName + ")")
                .snippet(driverVehicle)
                .anchor(0.5f, 0.5f)
                .icon(RideUtils.carIcon(this)));

        if (stage == STAGE_NONE) {
            googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(driverPos, 13));
            return;
        }

        googleMap.addMarker(new MarkerOptions().position(pickup).title("Pickup").snippet(currentPickup)
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_RED)));
        googleMap.addMarker(new MarkerOptions().position(destination).title("Destination").snippet(currentDestination)
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN)));

        routeLine = googleMap.addPolyline(new PolylineOptions()
                .add(driverPos, pickup, destination)
                .width(8)
                .color(Color.rgb(25, 94, 191)));

        LatLngBounds bounds = new LatLngBounds.Builder()
                .include(driverPos).include(pickup).include(destination).build();
        mapView.post(() -> googleMap.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 120)));
    }

    private void updateRouteLine() {
        if (routeLine == null) return;
        if (stage >= STAGE_TRIP) {
            routeLine.setPoints(java.util.Arrays.asList(driverPos, destination));
        } else {
            routeLine.setPoints(java.util.Arrays.asList(driverPos, pickup, destination));
        }
    }

    // ---------- loading requests ----------

    private void startListeningForRequests() {
        // new requests from the rider's phone show up here automatically
        requestListener = firestore.collection("rideRequests")
                .whereEqualTo("status", "Pending Driver Acceptance")
                .limit(1)
                .addSnapshotListener((snapshots, e) -> {
                    if (e != null || snapshots == null || stage > STAGE_PENDING) return;

                    if (snapshots.isEmpty()) {
                        showNoRequests();
                    } else {
                        DocumentSnapshot ride = snapshots.getDocuments().get(0);
                        if (!ride.getId().equals(currentRideDocId)) showRideRequest(ride);
                    }
                });
    }

    private void loadRideById(String docId) {
        firestore.collection("rideRequests").document(docId).get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) showRideRequest(doc);
                    else showNoRequests();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Failed to load ride: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void loadLatestPendingRequest() {
        firestore.collection("rideRequests")
                .whereEqualTo("status", "Pending Driver Acceptance")
                .limit(1)
                .get()
                .addOnSuccessListener(snapshots -> {
                    if (!snapshots.isEmpty()) showRideRequest(snapshots.getDocuments().get(0));
                    else showNoRequests();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Firestore load failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void showRideRequest(DocumentSnapshot ride) {
        currentRideDocId = ride.getId();
        stage = STAGE_PENDING;

        currentPickup = ride.getString("pickup");
        currentDestination = ride.getString("destination");
        if (currentPickup == null) currentPickup = "Ontario Tech University";
        if (currentDestination == null) currentDestination = "Oshawa Centre";

        Double pLat = ride.getDouble("pickupLat");
        Double pLng = ride.getDouble("pickupLng");
        Double dLat = ride.getDouble("destinationLat");
        Double dLng = ride.getDouble("destinationLng");
        if (pLat != null && pLng != null) pickup = new LatLng(pLat, pLng);
        if (dLat != null && dLng != null) destination = new LatLng(dLat, dLng);

        driverPos = RideUtils.driverStart(pickup);
        drawMap();

        double toPickupKm = RideUtils.distanceKm(driverPos, pickup);
        double tripKm = RideUtils.distanceKm(pickup, destination);

        contentCard.removeAllViews();
        contentCard.addView(NovaRideUI.chip(this, "NEW RIDE REQUEST"));

        TextView rider = NovaRideUI.title(this, "Rider needs pickup", 22);
        rider.setGravity(Gravity.LEFT);
        contentCard.addView(rider);

        contentCard.addView(NovaRideUI.sectionText(this,
                "Pickup:\n" + currentPickup +
                        "\n\nDestination:\n" + currentDestination +
                        String.format(Locale.getDefault(), "\n\nTrip: %.1f km • about %d min",
                                tripKm, RideUtils.etaMinutes(tripKm))));

        liveText = NovaRideUI.title(this, String.format(Locale.getDefault(),
                "%.1f km to pickup • %d min", toPickupKm, RideUtils.etaMinutes(toPickupKm)), 18);
        liveText.setGravity(Gravity.LEFT);
        liveText.setTextColor(NovaRideUI.TEAL_DARK);
        contentCard.addView(liveText);

        actionButton = NovaRideUI.primaryButton(this, "Accept Ride Request");
        Button navigate = NovaRideUI.secondaryButton(this, "Open Full Map");
        Button complete = NovaRideUI.secondaryButton(this, "Mark Ride Completed");
        contentCard.addView(actionButton);
        contentCard.addView(navigate);
        contentCard.addView(complete);

        actionButton.setOnClickListener(v -> onActionPressed());
        navigate.setOnClickListener(v -> openMap());
        complete.setOnClickListener(v -> completeRide());

        new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90).startTone(ToneGenerator.TONE_PROP_BEEP, 220);
    }

    private void showNoRequests() {
        stopSimulation();
        stage = STAGE_NONE;
        currentRideDocId = "";
        drawMap();

        contentCard.removeAllViews();
        contentCard.addView(NovaRideUI.title(this, "No active requests", 22));
        contentCard.addView(NovaRideUI.sectionText(this,
                "When a rider requests a ride, it will appear here with pickup, destination, ETA, and navigation controls."));
    }

    // ---------- ride stages ----------

    private void onActionPressed() {
        if (stage == STAGE_PENDING) {
            acceptRide();
        } else if (stage == STAGE_AT_PICKUP) {
            stage = STAGE_TRIP;
            actionButton.setText("Trip in progress...");
            actionButton.setEnabled(false);
            firestore.collection("rideRequests").document(currentRideDocId).update("status", "Trip in Progress");
            driveTo(destination, STEPS_TRIP);
        }
    }

    private void acceptRide() {
        if (currentRideDocId.isEmpty()) return;

        stage = STAGE_TO_PICKUP;
        actionButton.setText("Driving to pickup...");
        actionButton.setEnabled(false);

        double km = RideUtils.distanceKm(driverPos, pickup);

        Map<String, Object> updates = new HashMap<>();
        updates.put("status", "Accepted by Driver");
        updates.put("driverName", driverName);
        updates.put("driverUid", FirebaseAuth.getInstance().getUid());
        updates.put("vehicle", driverVehicle);
        updates.put("plate", driverPlate);
        updates.put("driverLat", driverPos.latitude);
        updates.put("driverLng", driverPos.longitude);
        updates.put("distance", String.format(Locale.getDefault(), "%.1f km away", km));
        updates.put("eta", "Arriving in " + RideUtils.etaMinutes(km) + " min");

        firestore.collection("rideRequests").document(currentRideDocId)
                .update(updates)
                .addOnSuccessListener(unused -> {
                    Toast.makeText(this, "Ride accepted. Driving to pickup.", Toast.LENGTH_SHORT).show();
                    watchForCancel();
                    driveTo(pickup, STEPS_TO_PICKUP);
                })
                .addOnFailureListener(e -> {
                    stage = STAGE_PENDING;
                    actionButton.setText("Accept Ride Request");
                    actionButton.setEnabled(true);
                    Toast.makeText(this, "Accept failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    // moves the car a little each second and sends the new position to Firestore
    private void driveTo(LatLng target, int steps) {
        stopSimulation();
        final LatLng start = driverPos;
        final int[] step = {0};

        simRunnable = new Runnable() {
            @Override
            public void run() {
                step[0]++;
                driverPos = RideUtils.interpolate(start, target, (double) step[0] / steps);
                if (carMarker != null) carMarker.setPosition(driverPos);
                updateRouteLine();

                double km = RideUtils.distanceKm(driverPos, target);
                String where = stage == STAGE_TRIP ? "to destination" : "to pickup";
                if (liveText != null) {
                    liveText.setText(String.format(Locale.getDefault(), "%.1f km %s • %d min",
                            km, where, RideUtils.etaMinutes(km)));
                }

                Map<String, Object> updates = new HashMap<>();
                updates.put("driverLat", driverPos.latitude);
                updates.put("driverLng", driverPos.longitude);
                updates.put("distance", String.format(Locale.getDefault(), "%.1f km away", km));
                updates.put("eta", "Arriving in " + RideUtils.etaMinutes(km) + " min");

                if (step[0] >= steps) {
                    onArrived(updates);
                    firestore.collection("rideRequests").document(currentRideDocId).update(updates);
                    return;
                }

                firestore.collection("rideRequests").document(currentRideDocId).update(updates);
                simHandler.postDelayed(this, TICK_MS);
            }
        };
        simHandler.postDelayed(simRunnable, TICK_MS);
    }

    private void onArrived(Map<String, Object> updates) {
        updates.put("distance", "0 km away");
        updates.put("eta", "Arrived");

        if (stage == STAGE_TO_PICKUP) {
            stage = STAGE_AT_PICKUP;
            updates.put("status", "Driver Arrived");
            liveText.setText("Arrived at pickup");
            actionButton.setText("Start Trip");
            actionButton.setEnabled(true);
        } else if (stage == STAGE_TRIP) {
            stage = STAGE_AT_DESTINATION;
            updates.put("status", "Arrived at Destination");
            liveText.setText("Arrived at destination");
            actionButton.setText("Tap 'Mark Ride Completed'");
        }
        SoundHelper.playArrivalSound(this);
    }

    private void watchForCancel() {
        if (rideListener != null) rideListener.remove();
        rideListener = firestore.collection("rideRequests").document(currentRideDocId)
                .addSnapshotListener((doc, e) -> {
                    if (doc == null || !doc.exists()) return;
                    if ("Cancelled by Rider".equals(doc.getString("status"))) {
                        Toast.makeText(this, "Rider cancelled the ride", Toast.LENGTH_LONG).show();
                        rideListener.remove();
                        showNoRequests();
                    }
                });
    }

    private void completeRide() {
        if (currentRideDocId.isEmpty()) {
            Toast.makeText(this, "No ride selected", Toast.LENGTH_SHORT).show();
            return;
        }
        stopSimulation();
        if (rideListener != null) rideListener.remove();

        Map<String, Object> updates = new HashMap<>();
        updates.put("status", "Completed");
        updates.put("eta", "Arrived");
        updates.put("distance", "0 km");

        firestore.collection("rideRequests").document(currentRideDocId)
                .update(updates)
                .addOnSuccessListener(unused -> {
                    Toast.makeText(this, "Ride marked completed", Toast.LENGTH_SHORT).show();
                    stage = STAGE_NONE;
                    currentRideDocId = "";
                    loadLatestPendingRequest();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Update failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void logout() {
        stopSimulation();
        if (rideListener != null) rideListener.remove();
        FirebaseAuth.getInstance().signOut();

        Intent intent = new Intent(this, WelcomeActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void stopSimulation() {
        if (simRunnable != null) simHandler.removeCallbacks(simRunnable);
    }

    private void openMap() {
        Intent i = new Intent(this, MapActivity.class);
        i.putExtra("RIDE_DOC_ID", currentRideDocId);
        i.putExtra("PICKUP", currentPickup);
        i.putExtra("DESTINATION", currentDestination);
        i.putExtra("PICKUP_LAT", pickup.latitude);
        i.putExtra("PICKUP_LNG", pickup.longitude);
        i.putExtra("DESTINATION_LAT", destination.latitude);
        i.putExtra("DESTINATION_LNG", destination.longitude);
        i.putExtra("DRIVER", driverName);
        i.putExtra("VEHICLE", driverVehicle);
        i.putExtra("PLATE", driverPlate);
        i.putExtra("IS_DRIVER", true);
        startActivity(i);
    }

    // ---------- lifecycle ----------

    @Override
    protected void onStart() {
        super.onStart();
        mapView.onStart();
        if (liveMode) startListeningForRequests();
    }

    @Override
    protected void onResume() {
        super.onResume();
        mapView.onResume();
        loadDriverProfile(); // refreshes after editing the profile
    }

    @Override
    protected void onPause() {
        mapView.onPause();
        super.onPause();
    }

    @Override
    protected void onStop() {
        if (requestListener != null) requestListener.remove();
        mapView.onStop();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        stopSimulation();
        if (rideListener != null) rideListener.remove();
        mapView.onDestroy();
        super.onDestroy();
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        mapView.onLowMemory();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        Bundle mapViewBundle = outState.getBundle(MAP_VIEW_BUNDLE_KEY);
        if (mapViewBundle == null) {
            mapViewBundle = new Bundle();
            outState.putBundle(MAP_VIEW_BUNDLE_KEY, mapViewBundle);
        }
        mapView.onSaveInstanceState(mapViewBundle);
        super.onSaveInstanceState(outState);
    }
}