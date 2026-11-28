// ============================================================================
// DriverActivity.java  -  DRIVER CONSOLE (THE DRIVER'S MAIN SCREEN)
// ----------------------------------------------------------------------------
// This is the DRIVER side of the two-phone demo. It:
//  1) LISTENS for new ride requests (status "Pending Driver Acceptance") with
//     a Firestore snapshot listener -> shows a request card + beep.
//  2) ACCEPT -> updates the same ride document with status "Accepted by
//     Driver", driverUid, driverName, vehicle, plate, position, ETA.
//  3) SIMULATES driving: every 1 second (TICK_MS) the car moves one step
//     toward the pickup (25 steps) and later the destination (30 steps) using
//     RideUtils.interpolate, and writes driverLat/driverLng to Firestore.
//     The rider's MapActivity listens and animates the car on their phone.
//  4) Status changes: Driver Arrived -> Trip in Progress -> Arrived at
//     Destination -> Completed.
//  5) Watches for "Cancelled by Rider" and resets if the rider cancels.
// Shows a REAL Google Map (MapView) with the car, pickup, destination and a
// route line (Polyline).
// Q: "How does the driver get requests?" -> a LISTENER (not polling):
//    whereEqualTo("status","Pending Driver Acceptance").limit(1)
// Q: "Is the movement real GPS?" -> No, simulated; see driveTo().
// Q: "Limitation?" -> two drivers could accept the same ride at once; a
//    Firestore TRANSACTION would make acceptance atomic.
// ============================================================================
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

    // ===== RIDE STAGES (a simple state machine for the driver's screen) =====
    // NONE -> PENDING (request shown) -> TO_PICKUP (driving) -> AT_PICKUP ->
    // TRIP (driving to destination) -> AT_DESTINATION -> (Completed) -> NONE
    private static final int STAGE_NONE = 0;
    private static final int STAGE_PENDING = 1;
    private static final int STAGE_TO_PICKUP = 2;
    private static final int STAGE_AT_PICKUP = 3;
    private static final int STAGE_TRIP = 4;
    private static final int STAGE_AT_DESTINATION = 5;

    // ===== SIMULATION SETTINGS =====
    // One step every 1000 ms; 25 steps to the pickup, 30 steps for the trip.
    private static final long TICK_MS = 1000;
    private static final int STEPS_TO_PICKUP = 25;
    private static final int STEPS_TRIP = 30;

    // Key used to save/restore the MapView's state on rotation.
    private static final String MAP_VIEW_BUNDLE_KEY = "DriverMapViewBundleKey";

    private FirebaseFirestore firestore;
    private LinearLayout contentCard;
    private TextView liveText;
    private Button actionButton;

    // Google Maps objects: MapView (the view), GoogleMap (the map controller),
    // the car Marker and the route Polyline.
    private MapView mapView;
    private GoogleMap googleMap;
    private Marker carMarker;
    private Polyline routeLine;

    // Two live listeners:
    //  requestListener = new pending requests
    //  rideListener    = the accepted ride (to detect a cancellation)
    private ListenerRegistration requestListener;
    private ListenerRegistration rideListener;

    // liveMode = listen for new requests (normal case).
    private boolean liveMode = false;
    private int stage = STAGE_NONE;

    // Handler on the MAIN (UI) thread: runs the simulation step every second.
    // Runnable = the code that runs each tick.
    private final Handler simHandler = new Handler(Looper.getMainLooper());
    private Runnable simRunnable;

    // Current ride's Firestore document ID and its places/coordinates.
    // Defaults (Ontario Tech -> Oshawa Centre) are replaced by the ride's data.
    private String currentRideDocId = "";
    private String currentPickup = "Ontario Tech University";
    private String currentDestination = "Oshawa Centre";
    private LatLng pickup = new LatLng(43.9459, -78.8967);
    private LatLng destination = new LatLng(43.8916, -78.8792);

    // Driver's starting point = a few km from the pickup (RideUtils.driverStart).
    private LatLng driverPos = RideUtils.driverStart(pickup);

    // Driver details loaded from Firestore users/{uid} (see loadDriverProfile).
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

        // ===== GOOGLE MAP SETUP =====
        // MapView must receive the activity's lifecycle calls (onCreate, onStart,
        // onResume, onPause, onStop, onDestroy...) - see the lifecycle section below.
        Bundle mapViewBundle = savedInstanceState != null ? savedInstanceState.getBundle(MAP_VIEW_BUNDLE_KEY) : null;
        mapView = new MapView(this);
        mapView.onCreate(mapViewBundle);
        root.addView(mapView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, NovaRideUI.dp(this, 280)));

        // Lets the user drag/zoom the map inside a ScrollView: while touching the
        // map we tell the ScrollView not to intercept the gesture.
        // stop the ScrollView from stealing drag gestures on the map
        mapView.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN || event.getAction() == MotionEvent.ACTION_MOVE) {
                scroll.requestDisallowInterceptTouchEvent(true);
            } else if (event.getAction() == MotionEvent.ACTION_UP) {
                scroll.requestDisallowInterceptTouchEvent(false);
            }
            return false;
        });

        // getMapAsync: the map loads in the background; this callback runs when the
        // GoogleMap is ready to use.
        mapView.getMapAsync(map -> {
            googleMap = map;
            googleMap.getUiSettings().setZoomControlsEnabled(true);
            googleMap.getUiSettings().setCompassEnabled(true);
            drawMap();
        });

        // contentCard shows either "No active requests" or the request details.
        contentCard = NovaRideUI.card(this);
        root.addView(contentCard);

        // Bottom buttons: Refresh, Profile, Logout (equal widths using weight 1).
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

        // If a specific ride ID was passed, open that ride; otherwise enable live
        // listening (the listener starts in onStart).
        String passedDocId = getIntent().getStringExtra("RIDE_DOC_ID");
        if (passedDocId != null && !passedDocId.isEmpty()) {
            loadRideById(passedDocId);
        } else {
            liveMode = true; // listener is started in onStart()
        }

        // Refresh manually re-checks for pending rides (only when not busy).
        refresh.setOnClickListener(v -> {
            if (stage <= STAGE_PENDING) loadLatestPendingRequest();
        });

        // Profile -> DriverProfileActivity (edit name, car, photos).
        profile.setOnClickListener(v -> startActivity(new Intent(this, DriverProfileActivity.class)));
        logout.setOnClickListener(v -> logout());
    }

    // loads the name, car and plate from the driver's profile
    // ===== LOAD DRIVER PROFILE =====
    // Reads users/{uid} so the rider sees the driver's REAL name, car and plate.
    private void loadDriverProfile() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;

        // Temporary name from the email (before "@") until Firestore replies.
        String email = user.getEmail();
        if (email != null && email.contains("@")) driverName = capitalize(email.substring(0, email.indexOf('@')));
        updateDriverChip(email);

        // One-time read of the driver's own profile document.
        firestore.collection("users").document(user.getUid()).get()
                .addOnSuccessListener(doc -> {
                    String name = doc.getString("name");
                    String vehicle = doc.getString("vehicle");
                    String plate = doc.getString("plate");
                    if (name != null && !name.trim().isEmpty()) driverName = name.trim();
                    if (vehicle != null && !vehicle.isEmpty()) driverVehicle = vehicle;
                    if (plate != null && !plate.isEmpty()) driverPlate = plate;

                    // Update the chip at the top and the car marker's info window.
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

    // "john" -> "John".
    private String capitalize(String text) {
        if (text.isEmpty()) return text;
        return text.substring(0, 1).toUpperCase() + text.substring(1);
    }

    // ---------- map ----------

    // ===== DRAW THE MAP =====
    // clear() removes everything, then we add the car marker (custom car icon).
    private void drawMap() {
        if (googleMap == null) return;

        googleMap.clear();
        carMarker = googleMap.addMarker(new MarkerOptions()
                .position(driverPos)
                .title("You (" + driverName + ")")
                .snippet(driverVehicle)
                .anchor(0.5f, 0.5f)
                .icon(RideUtils.carIcon(this)));

        // No ride yet: just centre the camera on the car (zoom level 13).
        if (stage == STAGE_NONE) {
            googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(driverPos, 13));
            return;
        }

        // Pickup = red marker, destination = green marker.
        googleMap.addMarker(new MarkerOptions().position(pickup).title("Pickup").snippet(currentPickup)
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_RED)));
        googleMap.addMarker(new MarkerOptions().position(destination).title("Destination").snippet(currentDestination)
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN)));

        // Polyline = straight line driver -> pickup -> destination.
        // (Straight lines, not real roads - real roads would need the Directions API.)
        routeLine = googleMap.addPolyline(new PolylineOptions()
                .add(driverPos, pickup, destination)
                .width(8)
                .color(Color.rgb(25, 94, 191)));

        // Zoom the camera so all three points fit on screen with 120 px padding.
        // mapView.post waits until the view has a size before animating.
        LatLngBounds bounds = new LatLngBounds.Builder()
                .include(driverPos).include(pickup).include(destination).build();
        mapView.post(() -> googleMap.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 120)));
    }

    // Shorten the route line as the car moves (after pickup, only car -> destination).
    private void updateRouteLine() {
        if (routeLine == null) return;
        if (stage >= STAGE_TRIP) {
            routeLine.setPoints(java.util.Arrays.asList(driverPos, destination));
        } else {
            routeLine.setPoints(java.util.Arrays.asList(driverPos, pickup, destination));
        }
    }

    // ---------- loading requests ----------

    // ===== REAL-TIME LISTENER FOR NEW REQUESTS =====
    // QUERY + LISTENER: Firestore pushes any ride whose status is pending.
    // limit(1) = show one request at a time.
    private void startListeningForRequests() {
        // new requests from the rider's phone show up here automatically
        requestListener = firestore.collection("rideRequests")
                .whereEqualTo("status", "Pending Driver Acceptance")
                .limit(1)
                .addSnapshotListener((snapshots, e) -> {
                    // Ignore if there's an error or the driver is already busy with a ride.
                    if (e != null || snapshots == null || stage > STAGE_PENDING) return;

                    if (snapshots.isEmpty()) {
                        showNoRequests();
                    } else {
                        // Show the first pending ride (unless it's the one already shown).
                        DocumentSnapshot ride = snapshots.getDocuments().get(0);
                        if (!ride.getId().equals(currentRideDocId)) showRideRequest(ride);
                    }
                });
    }

    // Load one ride by its document ID (one-time get()).
    private void loadRideById(String docId) {
        firestore.collection("rideRequests").document(docId).get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) showRideRequest(doc);
                    else showNoRequests();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Failed to load ride: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    // Manual one-time check for a pending ride (Refresh button / after completing).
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

    // ===== SHOW A RIDE REQUEST CARD =====
    private void showRideRequest(DocumentSnapshot ride) {
        // Remember which document we're working with.
        currentRideDocId = ride.getId();
        stage = STAGE_PENDING;

        currentPickup = ride.getString("pickup");
        currentDestination = ride.getString("destination");
        if (currentPickup == null) currentPickup = "Ontario Tech University";
        if (currentDestination == null) currentDestination = "Oshawa Centre";

        // Read the coordinates the rider chose with Google Places.
        Double pLat = ride.getDouble("pickupLat");
        Double pLng = ride.getDouble("pickupLng");
        Double dLat = ride.getDouble("destinationLat");
        Double dLng = ride.getDouble("destinationLng");
        if (pLat != null && pLng != null) pickup = new LatLng(pLat, pLng);
        if (dLat != null && dLng != null) destination = new LatLng(dLat, dLng);

        // Place the simulated driver near the pickup and redraw the map.
        driverPos = RideUtils.driverStart(pickup);
        drawMap();

        // Haversine distances for the info text.
        double toPickupKm = RideUtils.distanceKm(driverPos, pickup);
        double tripKm = RideUtils.distanceKm(pickup, destination);

        contentCard.removeAllViews();
        contentCard.addView(NovaRideUI.chip(this, "NEW RIDE REQUEST"));

        TextView rider = NovaRideUI.title(this, "Rider needs pickup", 22);
        rider.setGravity(Gravity.LEFT);
        contentCard.addView(rider);

        // Pickup, destination and trip length/time.
        contentCard.addView(NovaRideUI.sectionText(this,
                "Pickup:\n" + currentPickup +
                        "\n\nDestination:\n" + currentDestination +
                        String.format(Locale.getDefault(), "\n\nTrip: %.1f km • about %d min",
                                tripKm, RideUtils.etaMinutes(tripKm))));

        // Live line that updates every tick while driving (distance + minutes).
        liveText = NovaRideUI.title(this, String.format(Locale.getDefault(),
                "%.1f km to pickup • %d min", toPickupKm, RideUtils.etaMinutes(toPickupKm)), 18);
        liveText.setGravity(Gravity.LEFT);
        liveText.setTextColor(NovaRideUI.TEAL_DARK);
        contentCard.addView(liveText);

        // Buttons: Accept (later becomes Start Trip), open full map, complete.
        actionButton = NovaRideUI.primaryButton(this, "Accept Ride Request");
        Button navigate = NovaRideUI.secondaryButton(this, "Open Full Map");
        Button complete = NovaRideUI.secondaryButton(this, "Mark Ride Completed");
        contentCard.addView(actionButton);
        contentCard.addView(navigate);
        contentCard.addView(complete);

        actionButton.setOnClickListener(v -> onActionPressed());
        navigate.setOnClickListener(v -> openMap());
        complete.setOnClickListener(v -> completeRide());

        // Beep to alert the driver that a new request arrived.
        new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90).startTone(ToneGenerator.TONE_PROP_BEEP, 220);
    }

    // Reset to "No active requests".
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

    // ===== MAIN ACTION BUTTON =====
    // Pending -> accept. At pickup -> start the trip.
    private void onActionPressed() {
        if (stage == STAGE_PENDING) {
            acceptRide();
        } else if (stage == STAGE_AT_PICKUP) {
            // Start Trip: update status in Firestore and drive to the destination.
            stage = STAGE_TRIP;
            actionButton.setText("Trip in progress...");
            actionButton.setEnabled(false);
            firestore.collection("rideRequests").document(currentRideDocId).update("status", "Trip in Progress");
            driveTo(destination, STEPS_TRIP);
        }
    }

    // ===== ACCEPT THE RIDE =====
    private void acceptRide() {
        if (currentRideDocId.isEmpty()) return;

        stage = STAGE_TO_PICKUP;
        actionButton.setText("Driving to pickup...");
        actionButton.setEnabled(false);

        // Distance from the driver's start to the pickup.
        double km = RideUtils.distanceKm(driverPos, pickup);

        // Fields written into the SAME ride document. The rider's WaitingActivity is
        // listening and opens the live map when the status changes.
        Map<String, Object> updates = new HashMap<>();
        updates.put("status", "Accepted by Driver");
        updates.put("driverName", driverName);

        // driverUid lets the rider's phone load this driver's photos from users/{uid}.
        updates.put("driverUid", FirebaseAuth.getInstance().getUid());
        updates.put("vehicle", driverVehicle);
        updates.put("plate", driverPlate);
        updates.put("driverLat", driverPos.latitude);
        updates.put("driverLng", driverPos.longitude);
        updates.put("distance", String.format(Locale.getDefault(), "%.1f km away", km));
        updates.put("eta", "Arriving in " + RideUtils.etaMinutes(km) + " min");

        // update() is async. On success: start watching for cancellation and start
        // driving to the pickup.
        firestore.collection("rideRequests").document(currentRideDocId)
                .update(updates)
                .addOnSuccessListener(unused -> {
                    Toast.makeText(this, "Ride accepted. Driving to pickup.", Toast.LENGTH_SHORT).show();
                    watchForCancel();
                    driveTo(pickup, STEPS_TO_PICKUP);
                })

                // On failure: go back to the pending state so the driver can try again.
                .addOnFailureListener(e -> {
                    stage = STAGE_PENDING;
                    actionButton.setText("Accept Ride Request");
                    actionButton.setEnabled(true);
                    Toast.makeText(this, "Accept failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    // ===== DRIVING SIMULATION =====
    // moves the car a little each second and sends the new position to Firestore
    private void driveTo(LatLng target, int steps) {
        // Make sure only one simulation runs at a time.
        stopSimulation();
        final LatLng start = driverPos;

        // Array of size 1 so the counter can be changed inside the inner class
        // (local variables used in inner classes must be effectively final).
        final int[] step = {0};

        simRunnable = new Runnable() {
            @Override
            public void run() {
                // Next step: fraction = step / steps (e.g. 5/25 = 20% of the way).
                step[0]++;
                driverPos = RideUtils.interpolate(start, target, (double) step[0] / steps);

                // Move the car marker on the DRIVER's own map.
                if (carMarker != null) carMarker.setPosition(driverPos);
                updateRouteLine();

                // Remaining distance + ETA, shown on the driver's screen.
                double km = RideUtils.distanceKm(driverPos, target);
                String where = stage == STAGE_TRIP ? "to destination" : "to pickup";
                if (liveText != null) {
                    liveText.setText(String.format(Locale.getDefault(), "%.1f km %s • %d min",
                            km, where, RideUtils.etaMinutes(km)));
                }

                // Position + ETA written to Firestore every tick. The RIDER's MapActivity
                // listener receives this and animates its car marker (~1 update/second).
                Map<String, Object> updates = new HashMap<>();
                updates.put("driverLat", driverPos.latitude);
                updates.put("driverLng", driverPos.longitude);
                updates.put("distance", String.format(Locale.getDefault(), "%.1f km away", km));
                updates.put("eta", "Arriving in " + RideUtils.etaMinutes(km) + " min");

                // Last step reached -> handle arrival (adds the new status), save, and stop
                // (no more postDelayed).
                if (step[0] >= steps) {
                    onArrived(updates);
                    firestore.collection("rideRequests").document(currentRideDocId).update(updates);
                    return;
                }

                // Not there yet: save and schedule the next tick in 1 second.
                firestore.collection("rideRequests").document(currentRideDocId).update(updates);
                simHandler.postDelayed(this, TICK_MS);
            }
        };

        // Start the first tick 1 second from now.
        simHandler.postDelayed(simRunnable, TICK_MS);
    }

    // ===== ARRIVAL =====  status depends on which leg just finished.
    private void onArrived(Map<String, Object> updates) {
        updates.put("distance", "0 km away");
        updates.put("eta", "Arrived");

        // Reached pickup -> "Driver Arrived", button becomes "Start Trip".
        if (stage == STAGE_TO_PICKUP) {
            stage = STAGE_AT_PICKUP;
            updates.put("status", "Driver Arrived");
            liveText.setText("Arrived at pickup");
            actionButton.setText("Start Trip");
            actionButton.setEnabled(true);

        // Reached destination -> "Arrived at Destination".
        } else if (stage == STAGE_TRIP) {
            stage = STAGE_AT_DESTINATION;
            updates.put("status", "Arrived at Destination");
            liveText.setText("Arrived at destination");
            actionButton.setText("Tap 'Mark Ride Completed'");
        }

        // Chime on the driver's phone too.
        SoundHelper.playArrivalSound(this);
    }

    // ===== WATCH FOR RIDER CANCELLATION =====
    // Listener on THIS ride's document; if the rider cancels, reset the console.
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

    // ===== COMPLETE THE RIDE =====
    // Stop simulation + listener, set status "Completed" (the rider's map then
    // opens TripCompleteActivity for the rating), then look for the next request.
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

    // Logout: stop everything, sign out, clear the back stack.
    private void logout() {
        stopSimulation();
        if (rideListener != null) rideListener.remove();
        FirebaseAuth.getInstance().signOut();

        Intent intent = new Intent(this, WelcomeActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    // Removes the pending tick so the car stops moving.
    private void stopSimulation() {
        if (simRunnable != null) simHandler.removeCallbacks(simRunnable);
    }

    // Opens the same MapActivity used by riders, in driver mode (IS_DRIVER).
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

    // ===== LIFECYCLE =====
    // MapView REQUIRES that we forward each lifecycle method to it.
    // ---------- lifecycle ----------

    @Override
    protected void onStart() {
        super.onStart();
        mapView.onStart();

        // Screen visible -> start listening for new requests.
        if (liveMode) startListeningForRequests();
    }

    @Override
    protected void onResume() {
        super.onResume();
        mapView.onResume();

        // Reload the profile every time we return (e.g. after editing it).
        loadDriverProfile(); // refreshes after editing the profile
    }

    @Override
    protected void onPause() {
        mapView.onPause();
        super.onPause();
    }

    @Override
    protected void onStop() {
        // Screen hidden -> stop the request listener (no leaks / wasted reads).
        if (requestListener != null) requestListener.remove();
        mapView.onStop();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        // Screen destroyed -> stop the simulation Handler and the ride listener.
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

    // Save the map's state (camera position etc.) when the activity is recreated.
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