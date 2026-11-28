package com.example.novaride;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

public class RideDatabaseHelper extends SQLiteOpenHelper {
    private static final String DATABASE_NAME = "novaride_rides.db";
    private static final int DATABASE_VERSION = 3;

    public RideDatabaseHelper(Context context) { super(context, DATABASE_NAME, null, DATABASE_VERSION); }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE rides (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "pickup TEXT NOT NULL, " +
                "destination TEXT NOT NULL, " +
                "status TEXT NOT NULL, " +
                "created_at TEXT NOT NULL, " +
                "driver_name TEXT NOT NULL DEFAULT 'Not assigned', " +
                "eta TEXT NOT NULL DEFAULT 'Pending', " +
                "distance TEXT NOT NULL DEFAULT 'Pending', " +
                "vehicle TEXT NOT NULL DEFAULT 'Tesla Model 3 - White', " +
                "plate TEXT NOT NULL DEFAULT 'NR-2026')");
    }

    @Override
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

    private void addColumn(SQLiteDatabase db, String name, String type) {
        try { db.execSQL("ALTER TABLE rides ADD COLUMN " + name + " " + type); } catch (Exception ignored) { }
    }

    public long addRideAndReturnId(String pickup, String destination, String status, String createdAt) {
        SQLiteDatabase db = getWritableDatabase();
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
        return db.insert("rides", null, values);
    }

    public boolean addRide(String pickup, String destination, String status, String createdAt) {
        return addRideAndReturnId(pickup, destination, status, createdAt) != -1;
    }

    public Cursor getAllRides() {
        return getReadableDatabase().rawQuery("SELECT id, pickup, destination, status, created_at, driver_name, eta, distance, vehicle, plate FROM rides ORDER BY id DESC", null);
    }

    public Cursor getLatestRide() {
        return getReadableDatabase().rawQuery("SELECT id, pickup, destination, status, created_at, driver_name, eta, distance, vehicle, plate FROM rides ORDER BY id DESC LIMIT 1", null);
    }

    public Cursor getLatestOpenRide() {
        return getReadableDatabase().rawQuery("SELECT id, pickup, destination, status, created_at, driver_name, eta, distance, vehicle, plate FROM rides WHERE status = 'Waiting for Driver' OR status = 'Requested' OR status = 'Driver Found' ORDER BY id DESC LIMIT 1", null);
    }

    public boolean updateRideStatus(int rideId, String status, String driverName, String eta, String distance) {
        return updateRideDetails(rideId, status, driverName, eta, distance, "Tesla Model 3 - White", "NR-2026");
    }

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
