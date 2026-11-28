package com.example.novaride;

import android.content.Context;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.ToneGenerator;

public final class SoundHelper {

    private static final String ARRIVAL_SOUND = "arrival_chime";

    private SoundHelper() { }

    public static void playArrivalSound(Context context) {
        int resId = context.getResources().getIdentifier(ARRIVAL_SOUND, "raw", context.getPackageName());

        // use a beep if the mp3 isn't in res/raw
        if (resId == 0) {
            playFallbackTone();
            return;
        }

        MediaPlayer player = MediaPlayer.create(context, resId);
        if (player == null) {
            playFallbackTone();
            return;
        }

        player.setOnCompletionListener(MediaPlayer::release);
        player.start();
    }

    public static void playFallbackTone() {
        new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90)
                .startTone(ToneGenerator.TONE_PROP_ACK, 300);
    }
}