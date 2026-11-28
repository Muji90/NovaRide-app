// ============================================================================
// RideDatabaseHelper.java  -  LOCAL SQLITE DATABASE (DATABASE REQUIREMENT)
// ----------------------------------------------------------------------------
// Stores a LOCAL copy of the rider's rides on the phone in
// "novaride_rides.db", table "rides".
// Why SQLite AND Firestore?
// - SQLite = local, works offline, quick ride history on this device.
// - Firestore = cloud, SHARED between rider and driver phones in real time.
// They are linked by "localRideId" (the SQLite id saved in the Firestore doc).
// Q: "What does onUpgrade do?" -> when DATABASE_VERSION goes up it adds the
// new columns with ALTER TABLE instead of deleting the user's data.
// ============================================================================
package com.example.novaride;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

// SQLiteOpenHelper handles creating/opening/upgrading the database for us.
public class RideDatabaseHelper extends SQLiteOpenHelper {
    private static final String DATABASE_NAME = "novaride_rides.db";

    // Version 3: v2 added driver/eta/distance columns, v3 added vehicle/plate.
    private static final int DATABASE_VERSION = 3;

    // Constructor: tells the helper the file name and the version number.
    public RideDatabaseHelper(Context context) { super(context, DATABASE_NAME, null, DATABASE_VERSION); }

    @Override

    // onCreate runs ONLY the first time the database file is created.
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE rides (" +

                // id auto-increments (1,2,3...) - this becomes the localRideId.
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "pickup TEXT NOT NULL, " +
                "destination TEXT NOT NULL, " +
                "status TEXT NOT NULL, " +
                "created_at TEXT NOT NULL, " +

                // DEFAULT values fill in placeholder text until a driver is assigned.
                "driver_name TEXT NOT NULL DEFAULT 'Not assigned', " +
                "eta TEXT NOT NULL DEFAULT 'Pending', " +
                "distance TEXT NOT NULL DEFAULT 'Pending', " +
                "vehicle TEXT NOT NULL DEFAULT 'Tesla Model 3 - White', " +
                "plate TEXT NOT NULL DEFAULT 'NR-2026')");
    }

    @Override

    // onUpgrade runs when an existing phone has an older version of the database.
    // We add only the missing columns, so old ride history is kept.
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            addColumn(db, "driver_name", "TEXT NOT NULL DEFAULT 'Not assigned'");
            addColumn(db, "eta", "TEXT NOT NULL DEFAULT 'Pending'");
            addColumn(db, "distance", "TEXT NOT NULL DEFAULT 'Pending'");
        }
        if (oldVersion < 3) {
            addColumn(db, "vehicle", "TEXT NOT NULL DEFAULT 'Tesla Model 3 - White'");
            addColumn(db, "plate", "TEXT NOT NULL DEFAULT 'NR-2026'");
        }
    }

    // Adds one column; try/catch ignores "duplicate column" errors.
    private void addColumn(SQLiteDatabase db, String name, String type) {
        try { db.execSQL("ALTER TABLE rides ADD COLUMN " + name + " " + type); } catch (Exception ignored) { }
    }

    // INSERT a new ride and return its new row id (-1 if it failed).
    // Called by RideRequestActivity before writing to Firestore.
    public long addRideAndReturnId(String pickup, String destination, String status, String createdAt) {
        SQLiteDatabase db = getWritableDatabase();

        // ContentValues = column-name -> value pairs for the insert (safe from
        // SQL injection because Android escapes the values).
        ContentValues values = new ContentValues();
        values.put("pickup", pickup);
        values.put("destination", destination);
        values.put("status", status);
        values.put("created_at", createdAt);
        values.put("driver_name", "Not assigned");
        values.put("eta", "Pending");
        values.put("distance", "Pending");
        values.put("vehicle", "Tesla Model 3 - White");
        values.put("plate", "NR-2026");

        // db.insert returns the auto-generated id (the localRideId).
        return db.insert("rides", null, values);
    }

    // Same as above but just returns true/false.
    public boolean addRide(String pickup, String destination, String status, String createdAt) {
        return addRideAndReturnId(pickup, destination, status, createdAt) != -1;
    }

    // Returns a Cursor (pointer over result rows) with all rides, newest first.
    public Cursor getAllRides() {
        return getReadableDatabase().rawQuery("SELECT id, pickup, destination, status, created_at, driver_name, eta, distance, vehicle, plate FROM rides ORDER BY id DESC", null);
    }

    // Only the most recent ride (LIMIT 1).
    public Cursor getLatestRide() {
        return getReadableDatabase().rawQuery("SELECT id, pickup, destination, status, created_at, driver_name, eta, distance, vehicle, plate FROM rides ORDER BY id DESC LIMIT 1", null);
    }

    // Most recent ride that is still open (older status names kept for
    // compatibility with earlier versions of the app).
    public Cursor getLatestOpenRide() {
        return getReadableDatabase().rawQuery("SELECT id, pickup, destination, status, created_at, driver_name, eta, distance, vehicle, plate FROM rides WHERE status = 'Waiting for Driver' OR status = 'Requested' OR status = 'Driver Found' ORDER BY id DESC LIMIT 1", null);
    }

    // Shortcut: update with the default vehicle/plate.
    public boolean updateRideStatus(int rideId, String status, String driverName, String eta, String distance) {
        return updateRideDetails(rideId, status, driverName, eta, distance, "Tesla Model 3 - White", "NR-2026");
    }

    // UPDATE an existing ride row. "id = ?" with a parameter array prevents SQL
    // injection. Returns true if at least one row changed.
    public boolean updateRideDetails(int rideId, String status, String driverName, String eta, String distance, String vehicle, String plate) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put("status", status);
        values.put("driver_name", driverName);
        values.put("eta", eta);
        values.put("distance", distance);
        values.put("vehicle", vehicle);
        values.put("plate", plate);
        int result = db.update("rides", values, "id = ?", new String[]{String.valueOf(rideId)});
        return result > 0;
    }
}
