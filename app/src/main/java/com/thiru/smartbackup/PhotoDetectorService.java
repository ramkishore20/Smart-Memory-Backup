package com.thiru.smartbackup;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.work.Data;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

public class PhotoDetectorService extends Service {

    private static final String TAG        = "SmartBackup";
    private static final String CHANNEL_ID = "SmartBackupChannel";
    private static final int    NOTIF_ID   = 1;

    // ✅ KEY defined here — no BackupWorker needed yet
    public static final String KEY_PHOTO_PATH = "photo_path";

    // =========================
    // CONTENT OBSERVER
    // =========================

    private ContentObserver photoObserver;
    private String lastProcessedPath = "";

    // =========================
    // ON CREATE
    // =========================

    @Override
    public void onCreate() {
        super.onCreate();

        Log.d(TAG, "PhotoDetectorService created");

        // Must start foreground immediately
        // Android 8+ requirement
        startForeground(NOTIF_ID,
                buildForegroundNotification());

        // Start watching gallery
        startWatchingGallery();
    }

    // =========================
    // ON START COMMAND
    // =========================

    @Override
    public int onStartCommand(
            Intent intent,
            int flags,
            int startId) {

        Log.d(TAG, "PhotoDetectorService running");

        // START_STICKY — restarts if killed by system
        return START_STICKY;
    }

    // =========================
    // START WATCHING GALLERY
    // =========================

    private void startWatchingGallery() {

        photoObserver = new ContentObserver(
                new Handler(Looper.getMainLooper())) {

            @Override
            public void onChange(
                    boolean selfChange,
                    @Nullable Uri uri) {

                super.onChange(selfChange, uri);

                Log.d(TAG, "📸 Gallery change detected");

                // Query what changed
                queryLatestPhoto();
            }
        };

        // Register on MediaStore
        getContentResolver().registerContentObserver(
                MediaStore.Images.Media
                        .EXTERNAL_CONTENT_URI,
                true,
                photoObserver);

        Log.d(TAG, "✅ Gallery watcher started");
    }

    // =========================
    // QUERY LATEST PHOTO
    // =========================

    private void queryLatestPhoto() {

        String[] projection = {
                MediaStore.Images.Media.DATA,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.BUCKET_DISPLAY_NAME
        };

        String sortOrder =
                MediaStore.Images.Media.DATE_ADDED
                        + " DESC";

        try (Cursor cursor =
                     getContentResolver().query(
                             MediaStore.Images.Media
                                     .EXTERNAL_CONTENT_URI,
                             projection,
                             null,
                             null,
                             sortOrder)) {

            if (cursor != null
                    && cursor.moveToFirst()) {

                int pathIndex = cursor.getColumnIndex(
                        MediaStore.Images.Media.DATA);

                int bucketIndex = cursor.getColumnIndex(
                        MediaStore.Images.Media
                                .BUCKET_DISPLAY_NAME);

                String photoPath =
                        cursor.getString(pathIndex);

                String bucketName =
                        cursor.getString(bucketIndex);

                Log.d(TAG, "Latest photo: " + photoPath);
                Log.d(TAG, "From bucket: " + bucketName);

                // ✅ Only process if:
                // 1. New photo — not already processed
                // 2. From Camera folder only
                if (photoPath != null
                        && !photoPath.equals(
                        lastProcessedPath)
                        && isCameraPhoto(bucketName)) {

                    lastProcessedPath = photoPath;

                    Log.d(TAG,
                            "✅ New camera photo: "
                                    + photoPath);

                    // Trigger backup pipeline
                    triggerBackup(photoPath);

                } else {
                    Log.d(TAG,
                            "⏭️ Skipped — not camera "
                                    + "or already processed");
                }
            }

        } catch (Exception e) {
            Log.e(TAG, "Query failed: "
                    + e.getMessage());
        }
    }

    // =========================
    // IS CAMERA PHOTO
    // Filters only camera photos
    // Ignores screenshots, downloads
    // =========================

    private boolean isCameraPhoto(String bucketName) {

        if (bucketName == null) return false;

        String lower = bucketName.toLowerCase();

        return lower.contains("camera")
                || lower.contains("dcim")
                || lower.equals("camera");
    }

    // =========================
    // TRIGGER BACKUP
    // ✅ Uses KEY_PHOTO_PATH defined here
    // BackupWorker will use same key in Phase 7
    // =========================

    private void triggerBackup(String photoPath) {

        Log.d(TAG, "🚀 Triggering backup: "
                + photoPath);

        try {
            // Pass photo path to BackupWorker
            Data inputData = new Data.Builder()
                    .putString(
                            KEY_PHOTO_PATH,
                            photoPath)
                    .build();

            OneTimeWorkRequest backupRequest =
                    new OneTimeWorkRequest.Builder(
                            BackupWorker.class)
                            .setInputData(inputData)
                            .build();

            WorkManager.getInstance(this)
                    .enqueue(backupRequest);

            Log.d(TAG,
                    "✅ BackupWorker enqueued "
                            + "for: " + photoPath);

        } catch (Exception e) {
            Log.e(TAG, "Failed to enqueue worker: "
                    + e.getMessage());
        }
    }

    // =========================
    // BUILD FOREGROUND NOTIFICATION
    // =========================

    private Notification buildForegroundNotification() {

        // Create notification channel
        NotificationChannel channel =
                new NotificationChannel(
                        CHANNEL_ID,
                        "SmartBackup Service",
                        NotificationManager
                                .IMPORTANCE_LOW);

        channel.setDescription(
                "Watching for new photos to backup");

        NotificationManager manager =
                getSystemService(
                        NotificationManager.class);

        if (manager != null) {
            manager.createNotificationChannel(channel);
        }

        return new NotificationCompat
                .Builder(this, CHANNEL_ID)
                .setContentTitle(
                        "SmartBackup Active 🔄")
                .setContentText(
                        "Watching for new photos...")
                .setSmallIcon(
                        android.R.drawable
                                .ic_menu_camera)
                .setPriority(
                        NotificationCompat
                                .PRIORITY_LOW)
                .setOngoing(true)
                .build();
    }

    // =========================
    // ON DESTROY
    // Unregister observer cleanly
    // =========================

    @Override
    public void onDestroy() {
        super.onDestroy();

        if (photoObserver != null) {
            getContentResolver()
                    .unregisterContentObserver(
                            photoObserver);
            Log.d(TAG,
                    "✅ PhotoObserver unregistered");
        }
    }

    // =========================
    // ON BIND
    // Not a bound service
    // =========================

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}