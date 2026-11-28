// ============================================================================
// SoundHelper.java  -  AUDIO (MULTIMEDIA REQUIREMENT)
// ----------------------------------------------------------------------------
// Plays the "arrival chime" when the driver arrives / the trip ends.
// - Main path: MediaPlayer plays res/raw/arrival_chime (an mp3 we add).
// - Fallback: if the file is missing, ToneGenerator plays a system beep so the
//   app never crashes.
// Used by MapActivity (rider side) and MediaActivity (test button).
// Q: "How do you play audio?" -> MediaPlayer.create + start, released on
// completion. Q: "What if the file is missing?" -> ToneGenerator fallback.
// ============================================================================
package com.example.novaride;

import android.content.Context;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.ToneGenerator;

// "final" class + private constructor = a utility class with only static
// methods; nobody can create or extend it.
public final class SoundHelper {

    // Name of the audio file in res/raw (without extension).
    private static final String ARRIVAL_SOUND = "arrival_chime";

    private SoundHelper() { }

    // Called from other screens: SoundHelper.playArrivalSound(this);
    public static void playArrivalSound(Context context) {
        // Look up the resource ID by name at runtime. getIdentifier returns 0 if
        // res/raw/arrival_chime does not exist (so the app still compiles without it).
        int resId = context.getResources().getIdentifier(ARRIVAL_SOUND, "raw", context.getPackageName());

        // use a beep if the mp3 isn't in res/raw
        if (resId == 0) {
            playFallbackTone();
            return;
        }

        // MediaPlayer.create loads and prepares the audio in one call.
        // It can return null if the file is corrupt -> use the fallback beep.
        MediaPlayer player = MediaPlayer.create(context, resId);
        if (player == null) {
            playFallbackTone();
            return;
        }

        // Release the MediaPlayer when the sound finishes to free memory/audio
        // hardware (MediaPlayer::release is a method reference = p -> p.release()).
        player.setOnCompletionListener(MediaPlayer::release);

        // Start playback.
        player.start();
    }

    // Fallback sound: a short system "acknowledge" beep at volume 90 for 300 ms
    // on the notification audio stream.
    public static void playFallbackTone() {
        new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90)
                .startTone(ToneGenerator.TONE_PROP_ACK, 300);
    }
}