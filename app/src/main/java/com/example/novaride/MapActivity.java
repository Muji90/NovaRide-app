// ============================================================================
// MapActivity.java  -  RIDER LIVE TRIP TRACKING (GOOGLE MAP + SENSOR + SOS)
// ----------------------------------------------------------------------------
// Opened by WaitingActivity when the driver accepts. It:
//  1) Shows a REAL Google Map (MapView) with the car marker, pickup (red),
//     destination (green) and a route line (Polyline).
//  2) LISTENS to rideRequests/{rideDocId}. Every time the driver's phone
//     writes driverLat/driverLng (once per second), applyRideUpdate() runs
//     and animateCarTo() SLIDES the car there with a 950 ms ValueAnimator,
//     so the car looks like it moves smoothly instead of jumping.
//  3) Updates the status/ETA text and plays the chime on Driver Arrived and
//     Arrived at Destination.
//  4) Loads the driver's real name, photo, car photo and plate from
//     users/{driverUid}.
//  5) On "Completed" opens TripCompleteActivity (rating screen).
//  6) SENSOR: ShakeDetector (accelerometer) -> SOS dialog (Call 911 opens the
//     dialer, Share Trip, I'm OK) and saves sosTriggered in Firestore.
// Q: "Why is the animation 950 ms?" -> just under the 1 s update interval,
//    so each slide finishes right before the next position arrives.
// Q: "Does SOS call emergency services?" -> No, it only opens the dialer
//    with 911 and records a flag; it's a prototype safety feature.
// ============================================================================
package com.example.novaride;

import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import android.widget.ImageView;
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
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.Arrays;
import java.util.Locale;

public class MapActivity extends AppCompatActivity {

    // Key for saving the MapView state.
    private static final String MAP_VIEW_BUNDLE_KEY = "MapViewBundleKey";

    // SQLite (fallback data), Firestore, and the live listener handle.
    private RideDatabaseHelper databaseHelper;
    private FirebaseFirestore firestore;
    private ListenerRegistration rideListener;
    private String rideDocId = "";

    // Google Maps objects + the animator that slides the car.
    private MapView mapView;
    private GoogleMap googleMap;
    private Marker carMarker;
    private Polyline routeLine;
    private ValueAnimator carAnimator;

    // The three map points.
    private LatLng pickupPoint;
    private LatLng destinationPoint;
    private LatLng driverPoint;

    // Views that change with every update.
    private TextView statusChip;
    private TextView etaView;
    private TextView distanceView;
    private Button cancel;

    // Last status seen (used to play the chime only once per change).
    private String lastStatus = "";
    private String driverName = RideUtils.DRIVER_NAME;
    private String vehicleText = RideUtils.VEHICLE;
    private String plateText = RideUtils.PLATE;

    // Driver UID from the ride doc -> used to load their photos.
    private String driverUid;
    private boolean driverProfileLoaded = false;

    private ImageView avatarView;
    private TextView nameView;
    private TextView vehicleView;
    private LinearLayout carCard;
    private ImageView carPhotoView;
    private TextView carPlateView;
    private int avatarSize;

    // isDriverView = true when the DRIVER opens this map ("Open Full Map").
    // openedTripComplete = guard so the rating screen opens only once.
    private boolean isDriverView = false;
    private boolean openedTripComplete = false;

    // used only when there is no Firestore ride (offline demo)
    private final Handler driverHandler = new Handler(Looper.getMainLooper());
    private Runnable driverMovementRunnable;

    // shake to SOS
    private SensorManager sensorManager;
    private ShakeDetector shakeDetector;
    private boolean sosDialogShowing = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        databaseHelper = new RideDatabaseHelper(this);
        firestore = FirebaseFirestore.getInstance();

        // ===== SENSOR SETUP =====
        // Get the SensorManager system service and create the ShakeDetector.
        // this::showSosDialog is a method reference = "call showSosDialog() on shake".
        // (start/stop happen in onResume/onPause.)
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        shakeDetector = new ShakeDetector(this::showSosDialog);

        // Read the Intent extras sent by WaitingActivity (or DriverActivity).
        rideDocId = value("RIDE_DOC_ID");
        if (rideDocId == null) rideDocId = "";
        isDriverView = getIntent().getBooleanExtra("IS_DRIVER", false);

        String pickup = value("PICKUP");
        String destination = value("DESTINATION");
        String driver = value("DRIVER");
        String vehicle = value("VEHICLE");
        String plate = value("PLATE");

        // Fallback: if nothing was passed, read the latest ride from SQLite.
        // Cursor column numbers match the SELECT in RideDatabaseHelper.
        if (pickup == null || destination == null) {
            Cursor c = databaseHelper.getLatestRide();
            if (c.moveToFirst()) {
                pickup = c.getString(1);
                destination = c.getString(2);
                driver = c.getString(5);
                vehicle = c.getString(8);
                plate = c.getString(9);
            }

            // Always close a Cursor to free the database resources.
            c.close();
        }

        // Default values so the screen never shows null.
        if (pickup == null) pickup = "Ontario Tech University";
        if (destination == null) destination = "Oshawa Centre";
        if (driver == null || driver.isEmpty() || driver.equals("Not assigned")) driver = RideUtils.DRIVER_NAME;
        driverName = driver;
        if (vehicle == null || vehicle.isEmpty()) vehicle = RideUtils.VEHICLE;
        if (plate == null || plate.isEmpty()) plate = RideUtils.PLATE;
        vehicleText = vehicle;
        plateText = plate;

        // Coordinates from the Intent (from Google Places at request time).
        pickupPoint = new LatLng(
                getIntent().getDoubleExtra("PICKUP_LAT", 43.9459),
                getIntent().getDoubleExtra("PICKUP_LNG", -78.8967));
        destinationPoint = new LatLng(
                getIntent().getDoubleExtra("DESTINATION_LAT", 43.8916),
                getIntent().getDoubleExtra("DESTINATION_LNG", -78.8792));

        // Initial car position near the pickup (updated by Firestore later).
        driverPoint = RideUtils.driverStart(pickupPoint);

        // Distances with the Haversine formula (RideUtils).
        double toPickupKm = RideUtils.distanceKm(driverPoint, pickupPoint);
        double tripKm = RideUtils.distanceKm(pickupPoint, destinationPoint);

        ScrollView scroll = NovaRideUI.scrollRoot(this, false);
        LinearLayout root = NovaRideUI.root(this, false);

        LinearLayout header = NovaRideUI.row(this);
        TextView back = NovaRideUI.chip(this, "←");
        TextView title = NovaRideUI.title(this, "Live Trip Tracking", 22);
        title.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(back);
        header.addView(title);
        root.addView(header);

        // ===== GOOGLE MAP SETUP =====  (MapView needs the lifecycle forwarded)
        Bundle mapViewBundle = savedInstanceState != null ? savedInstanceState.getBundle(MAP_VIEW_BUNDLE_KEY) : null;
        mapView = new MapView(this);
        mapView.onCreate(mapViewBundle);
        root.addView(mapView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, NovaRideUI.dp(this, 360)));

        // Lambdas need final variables. getMapAsync -> setupMap when the map is ready.
        final String finalPickup = pickup;
        final String finalDestination = destination;
        mapView.getMapAsync(map -> {
            googleMap = map;
            setupMap(finalPickup, finalDestination);
        });

        // ===== DRIVER CARD =====  photo + name + rating + vehicle + plate.
        LinearLayout driverCard = NovaRideUI.card(this);

        // driver photo + name + car
        LinearLayout driverRow = NovaRideUI.row(this);
        driverRow.setGravity(Gravity.CENTER_VERTICAL);

        // Default avatar until the real photo loads.
        avatarSize = NovaRideUI.dp(this, 60);
        avatarView = new ImageView(this);
        avatarView.setImageBitmap(RideUtils.driverAvatar(this, avatarSize, driverName));
        LinearLayout.LayoutParams avatarParams = new LinearLayout.LayoutParams(avatarSize, avatarSize);
        avatarParams.setMargins(0, 0, NovaRideUI.dp(this, 14), 0);
        driverRow.addView(avatarView, avatarParams);

        LinearLayout nameCol = new LinearLayout(this);
        nameCol.setOrientation(LinearLayout.VERTICAL);
        nameView = NovaRideUI.title(this, driver + "  •  " + RideUtils.RATING, 20);
        nameView.setGravity(Gravity.LEFT);
        nameCol.addView(nameView);
        vehicleView = NovaRideUI.mutedText(this, vehicle + "\nPlate: " + plate);
        nameCol.addView(vehicleView);
        driverRow.addView(nameCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        driverCard.addView(driverRow);

        // Hidden (GONE) until the driver's car photo arrives from Firestore.
        // car photo, shown once the driver's profile has loaded
        carCard = new LinearLayout(this);
        carCard.setOrientation(LinearLayout.VERTICAL);
        carCard.setVisibility(View.GONE);
        TextView lookFor = NovaRideUI.sectionText(this, "Look for this car");
        lookFor.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        carCard.addView(lookFor);

        carPhotoView = new ImageView(this);
        GradientDrawable carBg = new GradientDrawable();
        carBg.setCornerRadius(NovaRideUI.dp(this, 14));
        carBg.setColor(NovaRideUI.LIGHT_BG);
        carPhotoView.setBackground(carBg);
        carPhotoView.setClipToOutline(true);
        carPhotoView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        carCard.addView(carPhotoView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, NovaRideUI.dp(this, 170)));

        carPlateView = NovaRideUI.chip(this, plate);
        carCard.addView(carPlateView);
        driverCard.addView(carCard);

        // Status chip + big ETA text + distance text (updated live).
        statusChip = NovaRideUI.chip(this, "Driver is on the way");
        driverCard.addView(statusChip);

        etaView = NovaRideUI.title(this, "Arriving in " + RideUtils.etaMinutes(toPickupKm) + " min", 24);
        etaView.setTextColor(NovaRideUI.TEAL_DARK);
        etaView.setGravity(Gravity.LEFT);
        driverCard.addView(etaView);

        distanceView = NovaRideUI.sectionText(this,
                String.format(Locale.getDefault(), "Driver is %.1f km away", toPickupKm));
        driverCard.addView(distanceView);

        driverCard.addView(NovaRideUI.mutedText(this,
                "Pickup: " + pickup + "\nDestination: " + destination +
                        String.format(Locale.getDefault(), "\nTrip: %.1f km • about %d min",
                                tripKm, RideUtils.etaMinutes(tripKm))));

        // Reminder that shake-to-SOS is available.
        driverCard.addView(NovaRideUI.chip(this, "Safety: shake your phone for SOS"));

        LinearLayout actions = NovaRideUI.row(this);
        Button call = NovaRideUI.secondaryButton(this, "Call");
        Button msg = NovaRideUI.secondaryButton(this, "Message");
        actions.addView(call, new LinearLayout.LayoutParams(0, NovaRideUI.dp(this, 52), 1));
        actions.addView(msg, new LinearLayout.LayoutParams(0, NovaRideUI.dp(this, 52), 1));
        driverCard.addView(actions);

        cancel = NovaRideUI.secondaryButton(this, "Cancel Ride");
        driverCard.addView(cancel);

        root.addView(driverCard);
        scroll.addView(root);
        setContentView(scroll);

        back.setOnClickListener(v -> finish());

        // ACTION_DIAL opens the phone dialer with the number filled in
        // (it does NOT place the call, so no CALL_PHONE permission is needed).
        call.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:5551234567")));
            } catch (Exception e) {
                Toast.makeText(this, "No dialer available", Toast.LENGTH_SHORT).show();
            }
        });

        // Demo only: shows a Toast instead of sending a real message.
        msg.setOnClickListener(v ->
                Toast.makeText(this, "Message sent to driver: I am at the pickup point.", Toast.LENGTH_LONG).show());

        cancel.setOnClickListener(v -> cancelRide());
    }

    // ===== DRAW MARKERS + ROUTE =====
    private void setupMap(String pickup, String destination) {
        googleMap.clear();

        // Car marker with our custom car icon; anchor(0.5,0.5) centres the icon.
        carMarker = googleMap.addMarker(new MarkerOptions()
                .position(driverPoint)
                .title(driverName)
                .snippet(vehicleText)
                .anchor(0.5f, 0.5f)
                .icon(RideUtils.carIcon(this)));

        googleMap.addMarker(new MarkerOptions().position(pickupPoint).title("Pickup").snippet(pickup)
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_RED)));
        googleMap.addMarker(new MarkerOptions().position(destinationPoint).title("Destination").snippet(destination)
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN)));

        // Straight route line driver -> pickup -> destination.
        routeLine = googleMap.addPolyline(new PolylineOptions()
                .add(driverPoint, pickupPoint, destinationPoint)
                .width(8)
                .color(Color.rgb(25, 94, 191)));

        // Fit all points on screen (150 px padding).
        LatLngBounds bounds = new LatLngBounds.Builder()
                .include(driverPoint).include(pickupPoint).include(destinationPoint).build();
        mapView.post(() -> googleMap.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 150)));

        googleMap.getUiSettings().setZoomControlsEnabled(true);
        googleMap.getUiSettings().setCompassEnabled(true);

        // Real ride -> listen to Firestore. No ride ID -> local demo movement.
        if (rideDocId.isEmpty()) startLocalDemoMovement();
        else listenToRide();
    }

    // ---------- live updates from the driver's phone ----------

    // ===== REAL-TIME LISTENER ON THE RIDE DOCUMENT =====
    // Runs every time the driver's phone updates rideRequests/{rideDocId}.
    private void listenToRide() {
        rideListener = firestore.collection("rideRequests").document(rideDocId)
                .addSnapshotListener((doc, e) -> {
                    if (e != null || doc == null || !doc.exists()) return;
                    applyRideUpdate(doc);
                });
    }

    // ===== APPLY ONE UPDATE FROM FIRESTORE =====
    private void applyRideUpdate(DocumentSnapshot doc) {
        // First time we see a driverUid -> load that driver's profile once.
        String uid = doc.getString("driverUid");
        if (!driverProfileLoaded && uid != null) {
            driverProfileLoaded = true;
            driverUid = uid;
            loadDriverProfile(uid);
        }

        // New driver position -> animate the car there smoothly.
        Double lat = doc.getDouble("driverLat");
        Double lng = doc.getDouble("driverLng");
        if (lat != null && lng != null) animateCarTo(new LatLng(lat, lng));

        String status = doc.getString("status");
        String eta = doc.getString("eta");
        String distance = doc.getString("distance");
        if (status == null) status = "";

        // Did the status just change? (so sounds play only once)
        boolean changed = !status.equals(lastStatus);
        lastStatus = status;

        // Update the UI based on the current status.
        switch (status) {
            case "Accepted by Driver":
                statusChip.setText("Driver is on the way");
                if (eta != null) etaView.setText(eta);
                if (distance != null) distanceView.setText("Driver is " + distance);
                break;
            case "Driver Arrived":
                statusChip.setText("Driver has arrived");
                etaView.setText("Your driver is here");
                distanceView.setText("Meet " + driverName + " at the pickup point");

                // Chime when the driver arrives (only on the change).
                if (changed) SoundHelper.playArrivalSound(this);
                break;
            case "Trip in Progress":
                statusChip.setText("On the way to destination");
                if (eta != null) etaView.setText(eta.replace("Arriving", "Arriving at destination"));
                if (distance != null) distanceView.setText(distance.replace("away", "to destination"));
                break;
            case "Arrived at Destination":
                statusChip.setText("Arrived at destination");
                etaView.setText("You have arrived");
                distanceView.setText("Thanks for riding with NovaRide");
                if (changed) SoundHelper.playArrivalSound(this);
                break;

            // Completed: rider goes to the rating screen; driver just sees "finished".
            case "Completed":
                statusChip.setText("Ride completed");
                etaView.setText("Ride completed");
                cancel.setEnabled(false);
                if (isDriverView) {
                    distanceView.setText("Trip finished");
                } else {
                    openTripComplete(doc);
                }
                break;

            // Rider cancelled: disable the cancel button.
            case "Cancelled by Rider":
                statusChip.setText("Ride cancelled");
                etaView.setText("Ride cancelled");
                cancel.setEnabled(false);
                break;
            default:
                statusChip.setText(status.isEmpty() ? "Waiting for driver" : status);
        }
    }

    // ===== LOAD DRIVER PROFILE =====  one-time read of users/{driverUid}.
    // gets the driver's photo, car photo, car and plate from their profile
    private void loadDriverProfile(String uid) {
        firestore.collection("users").document(uid).get()
                .addOnSuccessListener(user -> {
                    String name = user.getString("name");
                    String vehicle = user.getString("vehicle");
                    String plate = user.getString("plate");
                    if (name != null && !name.isEmpty()) driverName = name;
                    if (vehicle != null && !vehicle.isEmpty()) vehicleText = vehicle;
                    if (plate != null && !plate.isEmpty()) plateText = plate;

                    // Show the driver's real name, car, plate and photo (Base64 -> Bitmap).
                    nameView.setText(driverName + "  •  " + RideUtils.RATING);
                    vehicleView.setText(vehicleText + "\nPlate: " + plateText);
                    avatarView.setImageBitmap(RideUtils.avatarFor(this, avatarSize, driverName, user.getString("driverPhoto")));

                    // Update the info window on the car marker too.
                    if (carMarker != null) {
                        carMarker.setTitle(driverName);
                        carMarker.setSnippet(vehicleText);
                    }

                    // If the driver uploaded a car photo, show the "Look for this car" card.
                    Bitmap car = PhotoUtils.fromBase64(user.getString("carPhoto"));
                    if (car != null) {
                        carPhotoView.setImageBitmap(car);
                        carPlateView.setText(vehicleText + "  •  " + plateText);
                        carCard.setVisibility(View.VISIBLE);
                    }
                });
    }

    // Opens TripCompleteActivity with the ride details; finish() closes the map.
    // rider only: show the trip finished + rate your driver screen
    private void openTripComplete(DocumentSnapshot doc) {
        if (openedTripComplete) return;
        openedTripComplete = true;

        double tripKm = RideUtils.distanceKm(pickupPoint, destinationPoint);

        Intent i = new Intent(this, TripCompleteActivity.class);
        i.putExtra("RIDE_DOC_ID", rideDocId);
        i.putExtra("DRIVER", doc.getString("driverName"));
        i.putExtra("DRIVER_UID", driverUid);
        i.putExtra("PICKUP", doc.getString("pickup"));
        i.putExtra("DESTINATION", doc.getString("destination"));
        i.putExtra("TRIP", String.format(Locale.getDefault(), "Distance: %.1f km • about %d min",
                tripKm, RideUtils.etaMinutes(tripKm)));
        startActivity(i);
        finish();
    }

    // ===== SMOOTH CAR ANIMATION =====
    // slides the car smoothly from where it is to the new position
    private void animateCarTo(LatLng target) {
        if (carMarker == null) return;

        // Start from where the marker is right now; cancel any running animation.
        final LatLng start = carMarker.getPosition();
        if (carAnimator != null) carAnimator.cancel();

        // ValueAnimator counts 0.0 -> 1.0 over 950 ms at a constant (linear) speed.
        // On every frame we move the marker to interpolate(start, target, fraction).
        carAnimator = ValueAnimator.ofFloat(0f, 1f);
        carAnimator.setDuration(950);
        carAnimator.setInterpolator(new LinearInterpolator());
        carAnimator.addUpdateListener(a -> {
            driverPoint = RideUtils.interpolate(start, target, a.getAnimatedFraction());
            carMarker.setPosition(driverPoint);
            updateRouteLine();
        });
        carAnimator.start();
    }

    // Shorten the line as the car moves (after pickup: car -> destination only).
    private void updateRouteLine() {
        if (routeLine == null) return;
        if (lastStatus.equals("Trip in Progress") || lastStatus.equals("Arrived at Destination")) {
            routeLine.setPoints(Arrays.asList(driverPoint, destinationPoint));
        } else {
            routeLine.setPoints(Arrays.asList(driverPoint, pickupPoint, destinationPoint));
        }
    }

    // ===== OFFLINE DEMO =====
    // Only used if there's no Firestore ride: moves the car locally in 20 steps.
    // ---------- fallback when opened without a Firestore ride ----------

    private void startLocalDemoMovement() {
        final LatLng start = driverPoint;
        final int steps = 20;
        final int[] step = {0};

        driverMovementRunnable = new Runnable() {
            @Override
            public void run() {
                step[0]++;
                animateCarTo(RideUtils.interpolate(start, pickupPoint, (double) step[0] / steps));

                double km = RideUtils.distanceKm(RideUtils.interpolate(start, pickupPoint, (double) step[0] / steps), pickupPoint);
                etaView.setText("Arriving in " + RideUtils.etaMinutes(km) + " min");
                distanceView.setText(String.format(Locale.getDefault(), "Driver is %.1f km away", km));

                if (step[0] >= steps) {
                    statusChip.setText("Driver has arrived");
                    etaView.setText("Your driver is here");
                    SoundHelper.playArrivalSound(MapActivity.this);
                    return;
                }
                driverHandler.postDelayed(this, 1000);
            }
        };
        driverHandler.postDelayed(driverMovementRunnable, 1000);
    }

    // ---------- actions ----------

    // ===== CANCEL =====
    // Updates the ride's status; the driver's listener sees it and resets.
    private void cancelRide() {
        if (rideDocId.isEmpty()) {
            Toast.makeText(this, "Ride cancelled", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        firestore.collection("rideRequests").document(rideDocId)
                .update("status", "Cancelled by Rider", "eta", "Cancelled", "distance", "N/A")
                .addOnSuccessListener(unused -> {
                    Toast.makeText(this, "Ride cancelled successfully", Toast.LENGTH_LONG).show();
                    finish();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Cancel failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    // ===== SOS DIALOG (shake detected) =====
    private void showSosDialog() {
        // Don't open a second dialog if one is already showing.
        if (sosDialogShowing || isFinishing()) return;
        sosDialogShowing = true;

        // Alert beep + save the SOS flag in Firestore.
        SoundHelper.playFallbackTone();
        recordSosInFirestore();

        // Three choices: Call 911 (opens the dialer only), Share Trip, I'm OK.
        new AlertDialog.Builder(this)
                .setTitle("Emergency SOS")
                .setMessage("Shake detected. Do you need help during this ride?")
                .setPositiveButton("Call 911", (d, w) ->
                        startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:911")))) // only opens dialer
                .setNeutralButton("Share Trip", (d, w) -> shareTrip())
                .setNegativeButton("I'm OK", null)
                .setOnDismissListener(d -> sosDialogShowing = false)
                .show();
    }

    // Saves sosTriggered = true and the time on the ride document.
    private void recordSosInFirestore() {
        if (rideDocId.isEmpty()) return;

        firestore.collection("rideRequests").document(rideDocId)
                .update("sosTriggered", true, "sosTimeMillis", System.currentTimeMillis());
    }

    // ===== SHARE TRIP =====
    // Builds a text message with the trip details and a Google Maps link to the
    // car's current position, then opens Android's share chooser (ACTION_SEND)
    // so the rider can send it with any app (SMS, WhatsApp, email...).
    private void shareTrip() {
        String text = "I'm on a NovaRide trip.\nPickup: " + value("PICKUP")
                + "\nDestination: " + value("DESTINATION")
                + "\nDriver: " + driverName + " (" + plateText + ")"
                + "\nLocation: https://maps.google.com/?q="
                + driverPoint.latitude + "," + driverPoint.longitude;

        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(share, "Share trip with"));
    }

    // Shortcut for reading a String Intent extra.
    private String value(String key) {
        return getIntent().getStringExtra(key);
    }

    // ===== LIFECYCLE =====
    // ---------- lifecycle ----------

    @Override
    protected void onStart() {
        super.onStart();
        if (mapView != null) mapView.onStart();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mapView != null) mapView.onResume();

        // Screen visible -> START listening to the accelerometer.
        if (shakeDetector != null) shakeDetector.start(sensorManager);
    }

    @Override
    protected void onPause() {
        // Screen hidden -> STOP the accelerometer (saves battery).
        if (shakeDetector != null) shakeDetector.stop(sensorManager);
        if (mapView != null) mapView.onPause();
        super.onPause();
    }

    @Override
    protected void onStop() {
        if (mapView != null) mapView.onStop();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        // Clean up: stop the Handler, remove the Firestore listener, cancel the
        // animator, destroy the map. Prevents leaks and crashes after closing.
        if (driverMovementRunnable != null) driverHandler.removeCallbacks(driverMovementRunnable);
        if (rideListener != null) rideListener.remove();
        if (carAnimator != null) carAnimator.cancel();
        if (mapView != null) mapView.onDestroy();
        super.onDestroy();
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (mapView != null) mapView.onLowMemory();
    }

    // Save the map's state when the activity is recreated (e.g. rotation).
    @Override
    protected void onSaveInstanceState(Bundle outState) {
        Bundle mapViewBundle = outState.getBundle(MAP_VIEW_BUNDLE_KEY);
        if (mapViewBundle == null) {
            mapViewBundle = new Bundle();
            outState.putBundle(MAP_VIEW_BUNDLE_KEY, mapViewBundle);
        }
        if (mapView != null) mapView.onSaveInstanceState(mapViewBundle);
        super.onSaveInstanceState(outState);
    }
}