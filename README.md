# NovaRide

Ride-hailing Android app for SOFE 4640U. Riders request rides, drivers accept them in the driver console, and the ride is tracked on Google Maps.

## Features
- UI: custom screens built in code (`NovaRideUI.java`)
- Authentication: Firebase email/password (`LoginActivity`, `SignUpActivity`)
- Database: Firestore `rideRequests` collection + local SQLite (`RideDatabaseHelper`)
- Maps: Google Maps SDK + Places Autocomplete (`MapActivity`, `RideRequestActivity`)
- Audio: arrival sound with MediaPlayer (`SoundHelper`)
- Video: intro video on the profile screen (`MediaActivity`)
- Sensor: shake the phone during a ride for SOS (`ShakeDetector`, `MapActivity`)
- Camera: profile photo (`MediaActivity`)

## Setup
1. Open in Android Studio.
2. Add `app/google-services.json` from Firebase (Auth + Firestore enabled).
3. Add a Maps API key with Maps SDK and Places API enabled in `AndroidManifest.xml`.
4. Put `novaride_intro.mp4` and `arrival_chime.mp3` in `app/src/main/res/raw/`.
5. Run on a device or emulator (API 24+).

To test the shake on the emulator: open the map screen, then Extended controls > Virtual sensors and move the phone quickly.

Driver movement and nearby drivers are simulated (no live GPS).