package com.example.novaride;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

public class WaitingActivity extends AppCompatActivity {

    private FirebaseFirestore firestore;
    private ListenerRegistration rideListener;
    private String rideDocId;
    private TextView statusText;
    private boolean openedMap = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        firestore = FirebaseFirestore.getInstance();
        rideDocId = getIntent().getStringExtra("RIDE_DOC_ID");

        LinearLayout root = NovaRideUI.root(this, false);
        root.setGravity(Gravity.CENTER_HORIZONTAL);

        root.addView(NovaRideUI.title(this, "Finding your driver", 26));
        root.addView(NovaRideUI.subtitle(this, "Your request was sent to nearby drivers."));

        ProgressBar spinner = new ProgressBar(this);
        root.addView(spinner, new LinearLayout.LayoutParams(
                NovaRideUI.dp(this, 64), NovaRideUI.dp(this, 64)));

        LinearLayout card = NovaRideUI.card(this);
        statusText = NovaRideUI.sectionText(this, "Status: Pending Driver Acceptance");
        card.addView(statusText);

        Button cancel = NovaRideUI.secondaryButton(this, "Cancel Request");
        card.addView(cancel);
        root.addView(card);

        setContentView(root);

        cancel.setOnClickListener(v -> cancelRequest());
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (rideDocId == null || rideDocId.isEmpty()) return;

        // fires every time the ride document changes in Firestore
        rideListener = firestore.collection("rideRequests")
                .document(rideDocId)
                .addSnapshotListener((snapshot, e) -> {
                    if (e != null || snapshot == null || !snapshot.exists()) return;

                    String status = snapshot.getString("status");
                    if (status == null) return;

                    statusText.setText("Status: " + status);

                    boolean accepted = !status.equals("Pending Driver Acceptance")
                            && !status.equals("Cancelled by Rider");

                    if (accepted && !openedMap) {
                        openedMap = true;
                        SoundHelper.playArrivalSound(this);
                        openRiderMap(snapshot);
                    }
                });
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (rideListener != null) rideListener.remove();
    }

    private void openRiderMap(DocumentSnapshot ride) {
        Intent i = new Intent(this, MapActivity.class);

        i.putExtra("RIDE_DOC_ID", rideDocId);
        i.putExtra("PICKUP", ride.getString("pickup"));
        i.putExtra("DESTINATION", ride.getString("destination"));
        i.putExtra("DRIVER", ride.getString("driverName"));
        i.putExtra("VEHICLE", ride.getString("vehicle"));
        i.putExtra("PLATE", ride.getString("plate"));
        i.putExtra("STATUS", "Your driver is on the way");

        Double pLat = ride.getDouble("pickupLat");
        Double pLng = ride.getDouble("pickupLng");
        Double dLat = ride.getDouble("destinationLat");
        Double dLng = ride.getDouble("destinationLng");
        if (pLat != null) i.putExtra("PICKUP_LAT", pLat.doubleValue());
        if (pLng != null) i.putExtra("PICKUP_LNG", pLng.doubleValue());
        if (dLat != null) i.putExtra("DESTINATION_LAT", dLat.doubleValue());
        if (dLng != null) i.putExtra("DESTINATION_LNG", dLng.doubleValue());

        startActivity(i);
        finish();
    }

    private void cancelRequest() {
        if (rideDocId == null || rideDocId.isEmpty()) {
            finish();
            return;
        }

        firestore.collection("rideRequests")
                .document(rideDocId)
                .update("status", "Cancelled by Rider", "eta", "Cancelled", "distance", "N/A")
                .addOnSuccessListener(unused -> {
                    Toast.makeText(this, "Request cancelled", Toast.LENGTH_SHORT).show();
                    finish();
                })
                .addOnFailureListener(err ->
                        Toast.makeText(this, "Cancel failed: " + err.getMessage(), Toast.LENGTH_LONG).show());
    }
}