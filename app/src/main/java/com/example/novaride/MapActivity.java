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

    private static final String MAP_VIEW_BUNDLE_KEY = "MapViewBundleKey";

    private RideDatabaseHelper databaseHelper;
    private FirebaseFirestore firestore;
    private ListenerRegistration rideListener;
    private String rideDocId = "";

    private MapView mapView;
    private GoogleMap googleMap;
    private Marker carMarker;
    private Polyline routeLine;
    private ValueAnimator carAnimator;

    private LatLng pickupPoint;
    private LatLng destinationPoint;
    private LatLng driverPoint;

    private TextView statusChip;
    private TextView etaView;
    private TextView distanceView;
    private Button cancel;

    private String lastStatus = "";
    private String driverName = RideUtils.DRIVER_NAME;
    private String vehicleText = RideUtils.VEHICLE;
    private String plateText = RideUtils.PLATE;
    private String driverUid;
    private boolean driverProfileLoaded = false;

    private ImageView avatarView;
    private TextView nameView;
    private TextView vehicleView;
    private LinearLayout carCard;
    private ImageView carPhotoView;
    private TextView carPlateView;
    private int avatarSize;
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

        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        shakeDetector = new ShakeDetector(this::showSosDialog);

        rideDocId = value("RIDE_DOC_ID");
        if (rideDocId == null) rideDocId = "";
        isDriverView = getIntent().getBooleanExtra("IS_DRIVER", false);

        String pickup = value("PICKUP");
        String destination = value("DESTINATION");
        String driver = value("DRIVER");
        String vehicle = value("VEHICLE");
        String plate = value("PLATE");

        if (pickup == null || destination == null) {
            Cursor c = databaseHelper.getLatestRide();
            if (c.moveToFirst()) {
                pickup = c.getString(1);
                destination = c.getString(2);
                driver = c.getString(5);
                vehicle = c.getString(8);
                plate = c.getString(9);
            }
            c.close();
        }

        if (pickup == null) pickup = "Ontario Tech University";
        if (destination == null) destination = "Oshawa Centre";
        if (driver == null || driver.isEmpty() || driver.equals("Not assigned")) driver = RideUtils.DRIVER_NAME;
        driverName = driver;
        if (vehicle == null || vehicle.isEmpty()) vehicle = RideUtils.VEHICLE;
        if (plate == null || plate.isEmpty()) plate = RideUtils.PLATE;
        vehicleText = vehicle;
        plateText = plate;

        pickupPoint = new LatLng(
                getIntent().getDoubleExtra("PICKUP_LAT", 43.9459),
                getIntent().getDoubleExtra("PICKUP_LNG", -78.8967));
        destinationPoint = new LatLng(
                getIntent().getDoubleExtra("DESTINATION_LAT", 43.8916),
                getIntent().getDoubleExtra("DESTINATION_LNG", -78.8792));
        driverPoint = RideUtils.driverStart(pickupPoint);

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

        Bundle mapViewBundle = savedInstanceState != null ? savedInstanceState.getBundle(MAP_VIEW_BUNDLE_KEY) : null;
        mapView = new MapView(this);
        mapView.onCreate(mapViewBundle);
        root.addView(mapView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, NovaRideUI.dp(this, 360)));

        final String finalPickup = pickup;
        final String finalDestination = destination;
        mapView.getMapAsync(map -> {
            googleMap = map;
            setupMap(finalPickup, finalDestination);
        });

        LinearLayout driverCard = NovaRideUI.card(this);

        // driver photo + name + car
        LinearLayout driverRow = NovaRideUI.row(this);
        driverRow.setGravity(Gravity.CENTER_VERTICAL);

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

        call.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:5551234567")));
            } catch (Exception e) {
                Toast.makeText(this, "No dialer available", Toast.LENGTH_SHORT).show();
            }
        });

        msg.setOnClickListener(v ->
                Toast.makeText(this, "Message sent to driver: I am at the pickup point.", Toast.LENGTH_LONG).show());

        cancel.setOnClickListener(v -> cancelRide());
    }

    private void setupMap(String pickup, String destination) {
        googleMap.clear();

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

        routeLine = googleMap.addPolyline(new PolylineOptions()
                .add(driverPoint, pickupPoint, destinationPoint)
                .width(8)
                .color(Color.rgb(25, 94, 191)));

        LatLngBounds bounds = new LatLngBounds.Builder()
                .include(driverPoint).include(pickupPoint).include(destinationPoint).build();
        mapView.post(() -> googleMap.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 150)));

        googleMap.getUiSettings().setZoomControlsEnabled(true);
        googleMap.getUiSettings().setCompassEnabled(true);

        if (rideDocId.isEmpty()) startLocalDemoMovement();
        else listenToRide();
    }

    // ---------- live updates from the driver's phone ----------

    private void listenToRide() {
        rideListener = firestore.collection("rideRequests").document(rideDocId)
                .addSnapshotListener((doc, e) -> {
                    if (e != null || doc == null || !doc.exists()) return;
                    applyRideUpdate(doc);
                });
    }

    private void applyRideUpdate(DocumentSnapshot doc) {
        String uid = doc.getString("driverUid");
        if (!driverProfileLoaded && uid != null) {
            driverProfileLoaded = true;
            driverUid = uid;
            loadDriverProfile(uid);
        }

        Double lat = doc.getDouble("driverLat");
        Double lng = doc.getDouble("driverLng");
        if (lat != null && lng != null) animateCarTo(new LatLng(lat, lng));

        String status = doc.getString("status");
        String eta = doc.getString("eta");
        String distance = doc.getString("distance");
        if (status == null) status = "";

        boolean changed = !status.equals(lastStatus);
        lastStatus = status;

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
            case "Cancelled by Rider":
                statusChip.setText("Ride cancelled");
                etaView.setText("Ride cancelled");
                cancel.setEnabled(false);
                break;
            default:
                statusChip.setText(status.isEmpty() ? "Waiting for driver" : status);
        }
    }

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

                    nameView.setText(driverName + "  •  " + RideUtils.RATING);
                    vehicleView.setText(vehicleText + "\nPlate: " + plateText);
                    avatarView.setImageBitmap(RideUtils.avatarFor(this, avatarSize, driverName, user.getString("driverPhoto")));
                    if (carMarker != null) {
                        carMarker.setTitle(driverName);
                        carMarker.setSnippet(vehicleText);
                    }

                    Bitmap car = PhotoUtils.fromBase64(user.getString("carPhoto"));
                    if (car != null) {
                        carPhotoView.setImageBitmap(car);
                        carPlateView.setText(vehicleText + "  •  " + plateText);
                        carCard.setVisibility(View.VISIBLE);
                    }
                });
    }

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

    // slides the car smoothly from where it is to the new position
    private void animateCarTo(LatLng target) {
        if (carMarker == null) return;

        final LatLng start = carMarker.getPosition();
        if (carAnimator != null) carAnimator.cancel();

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

    private void updateRouteLine() {
        if (routeLine == null) return;
        if (lastStatus.equals("Trip in Progress") || lastStatus.equals("Arrived at Destination")) {
            routeLine.setPoints(Arrays.asList(driverPoint, destinationPoint));
        } else {
            routeLine.setPoints(Arrays.asList(driverPoint, pickupPoint, destinationPoint));
        }
    }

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

    private void showSosDialog() {
        if (sosDialogShowing || isFinishing()) return;
        sosDialogShowing = true;

        SoundHelper.playFallbackTone();
        recordSosInFirestore();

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

    private void recordSosInFirestore() {
        if (rideDocId.isEmpty()) return;

        firestore.collection("rideRequests").document(rideDocId)
                .update("sosTriggered", true, "sosTimeMillis", System.currentTimeMillis());
    }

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

    private String value(String key) {
        return getIntent().getStringExtra(key);
    }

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
        if (shakeDetector != null) shakeDetector.start(sensorManager);
    }

    @Override
    protected void onPause() {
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