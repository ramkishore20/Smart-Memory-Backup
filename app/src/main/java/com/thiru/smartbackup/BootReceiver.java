package com.thiru.smartbackup;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

public class BootReceiver extends BroadcastReceiver {

    private static final String TAG = "SmartBackup";

    @Override
    public void onReceive(Context context,
                          Intent intent) {

        if (Intent.ACTION_BOOT_COMPLETED
                .equals(intent.getAction())) {

            Log.d(TAG,
                    "Boot completed — starting service");

            // Restart PhotoDetectorService
            // after phone reboot
            Intent serviceIntent = new Intent(
                    context,
                    PhotoDetectorService.class);

            context.startForegroundService(
                    serviceIntent);
        }
    }
}