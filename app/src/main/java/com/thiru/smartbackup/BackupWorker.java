package com.thiru.smartbackup;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.google.android.gms.auth.GoogleAuthUtil;
import com.google.api.client.googleapis.extensions.android.gms.auth.GoogleAccountCredential;
import com.google.api.client.http.ByteArrayContent;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.services.drive.Drive;
import com.google.api.services.drive.model.File;
import com.google.api.services.drive.model.FileList;
import com.google.mlkit.vision.face.Face;

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class BackupWorker extends Worker {

    private static final String TAG        = "SmartBackup";
    private static final String CHANNEL_ID = "SmartBackupChannel";
    private static final String DRIVE_SCOPE =
            "https://www.googleapis.com/auth/drive.file";
    private static final String FOLDER_NAME = "SmartBackup";

    // ✅ Same key as PhotoDetectorService
    public static final String KEY_PHOTO_PATH =
            PhotoDetectorService.KEY_PHOTO_PATH;

    // =========================
    // CONSTRUCTOR
    // =========================

    public BackupWorker(
            @NonNull Context context,
            @NonNull WorkerParameters params) {
        super(context, params);
    }

    // =========================
    // DO WORK
    // Full pipeline runs here
    // =========================

    @NonNull
    @Override
    public Result doWork() {

        // Step 1 — Get photo path
        String photoPath = getInputData()
                .getString(KEY_PHOTO_PATH);

        if (photoPath == null) {
            Log.e(TAG, "❌ No photo path received");
            return Result.failure();
        }

        Log.d(TAG, "📸 BackupWorker started for: "
                + photoPath);

        try {

            // Step 2 — Load bitmap from path
            Bitmap bitmap = loadBitmap(photoPath);

            if (bitmap == null) {
                Log.e(TAG, "❌ Could not load bitmap");
                return Result.failure();
            }

            Log.d(TAG, "✅ Bitmap loaded: "
                    + bitmap.getWidth() + "x"
                    + bitmap.getHeight());

            // Step 3 — Detect faces
            List<float[]> faceEmbeddings =
                    detectAndEmbedFaces(bitmap);

            Log.d(TAG, "✅ Faces detected: "
                    + faceEmbeddings.size());

            // Step 4 — Match faces against database
            AppDatabase db = AppDatabase
                    .getInstance(getApplicationContext());

            FaceMatcher faceMatcher =
                    new FaceMatcher(db);

            List<MatchResult> matchResults =
                    faceMatcher.findMatches(faceEmbeddings);

            Log.d(TAG, "✅ Match results: "
                    + matchResults.size());

            // Step 5 — Get upload accounts
            List<String> uploadAccounts =
                    faceMatcher.getUploadAccounts(
                            matchResults);

            Log.d(TAG, "📧 Upload accounts: "
                    + uploadAccounts.toString());

            // Step 6 — Get default account if no match
            if (uploadAccounts.isEmpty()) {

                Log.d(TAG,
                        "No match found — "
                                + "using default account");

                String defaultAccount =
                        getDefaultAccount(db);

                if (defaultAccount != null) {
                    uploadAccounts.add(defaultAccount);
                    Log.d(TAG, "Default account: "
                            + defaultAccount);
                } else {
                    Log.e(TAG,
                            "❌ No accounts available");
                    showNotification(
                            "SmartBackup Failed",
                            "No Google accounts configured");
                    return Result.failure();
                }
            }

            // Step 7 — Convert bitmap to bytes
            byte[] imageBytes =
                    bitmapToBytes(bitmap);

            // Step 8 — Upload to each matched account
            int success = 0;
            int failed  = 0;
            List<String> successAccounts =
                    new ArrayList<>();

            for (String email : uploadAccounts) {

                try {
                    Drive drive =
                            buildDriveForAccount(
                                    email, db);

                    if (drive == null) {
                        Log.e(TAG,
                                "❌ Drive null for: "
                                        + email);
                        failed++;
                        continue;
                    }

                    uploadToDrive(
                            drive,
                            imageBytes,
                            photoPath,
                            email);

                    success++;
                    successAccounts.add(email);

                    Log.d(TAG,
                            "✅ Uploaded to: " + email);

                } catch (Exception e) {
                    failed++;
                    Log.e(TAG,
                            "❌ Upload failed for "
                                    + email + ": "
                                    + e.getMessage());
                }
            }

            // Step 9 — Show result notification
            if (success > 0) {

                String matchSummary =
                        faceMatcher.getMatchSummary(
                                matchResults);

                String notifText =
                        "Backed up to: "
                                + String.join(", ",
                                successAccounts)
                                + "\n" + matchSummary;

                showNotification(
                        "✅ SmartBackup Complete",
                        notifText);

                Log.d(TAG,
                        "✅ Phase 7 complete — "
                                + success
                                + " accounts uploaded");

                return Result.success();

            } else {

                showNotification(
                        "❌ SmartBackup Failed",
                        "Upload failed for all accounts");

                return Result.retry();
            }

        } catch (Exception e) {
            Log.e(TAG, "❌ BackupWorker crashed: "
                    + e.getMessage());
            e.printStackTrace();

            showNotification(
                    "❌ SmartBackup Error",
                    e.getMessage());

            return Result.failure();
        }
    }

    // =========================
    // LOAD BITMAP FROM PATH
    // =========================

    private Bitmap loadBitmap(String photoPath) {
        try {
            // Decode with sample size to avoid OOM
            BitmapFactory.Options options =
                    new BitmapFactory.Options();
            options.inSampleSize = 2;

            Bitmap bitmap = BitmapFactory
                    .decodeFile(photoPath, options);

            if (bitmap == null) {
                // Try FileInputStream as backup
                FileInputStream fis =
                        new FileInputStream(photoPath);
                bitmap = BitmapFactory
                        .decodeStream(fis);
                fis.close();
            }

            return bitmap;

        } catch (Exception e) {
            Log.e(TAG, "Bitmap load failed: "
                    + e.getMessage());
            return null;
        }
    }

    // =========================
    // DETECT FACES AND EMBED
    // Uses existing Phase 3 classes
    // =========================

    private List<float[]> detectAndEmbedFaces(
            Bitmap bitmap) {

        List<float[]> embeddings = new ArrayList<>();

        try {
            Context ctx = getApplicationContext();

            FaceDetectorHelper detector =
                    new FaceDetectorHelper();

            FaceEmbedder embedder =
                    new FaceEmbedder(ctx);

            // Synchronous detection using CountDownLatch
            java.util.concurrent.CountDownLatch latch =
                    new java.util.concurrent.CountDownLatch(1);

            detector.detectFaces(bitmap,
                    new FaceDetectorHelper
                            .FaceDetectionCallback() {

                        @Override
                        public void onSuccess(
                                List<Face> faces,
                                List<Rect> faceBoxes) {

                            Log.d(TAG, "Detected "
                                    + faces.size() + " faces");

                            // Extract face bitmaps
                            List<Bitmap> faceBitmaps =
                                    detector.extractFaceBitmaps(
                                            bitmap, faces);

                            // Get embedding per face
                            for (Bitmap faceBitmap
                                    : faceBitmaps) {

                                float[] embedding =
                                        embedder.getEmbedding(
                                                faceBitmap);

                                if (embedding != null) {
                                    embeddings.add(embedding);
                                }
                            }

                            embedder.close();
                            detector.close();
                            latch.countDown();
                        }

                        @Override
                        public void onFailure(Exception e) {
                            Log.e(TAG, "Face detection failed: "
                                    + e.getMessage());
                            embedder.close();
                            detector.close();
                            latch.countDown();
                        }
                    });

            // Wait max 30 seconds for detection
            latch.await(30,
                    java.util.concurrent.TimeUnit.SECONDS);

        } catch (Exception e) {
            Log.e(TAG, "Embed failed: "
                    + e.getMessage());
        }

        return embeddings;
    }

    // =========================
    // GET DEFAULT ACCOUNT
    // First registered person's account
    // =========================

    private String getDefaultAccount(AppDatabase db) {
        try {
            List<Person> persons =
                    db.personDao().getAllPersons();

            if (!persons.isEmpty()) {
                return persons.get(0)
                        .getLinkedAccount();
            }
        } catch (Exception e) {
            Log.e(TAG, "Default account error: "
                    + e.getMessage());
        }
        return null;
    }

    // =========================
    // BUILD DRIVE FOR ACCOUNT
    // Gets OAuth token and builds Drive
    // =========================

    private Drive buildDriveForAccount(
            String email,
            AppDatabase db) {

        try {
            // Find account on device
            android.accounts.AccountManager am =
                    android.accounts.AccountManager
                            .get(getApplicationContext());

            android.accounts.Account[] accounts =
                    am.getAccountsByType("com.google");

            android.accounts.Account targetAccount =
                    null;

            for (android.accounts.Account account
                    : accounts) {
                if (account.name.equals(email)) {
                    targetAccount = account;
                    break;
                }
            }

            if (targetAccount == null) {
                Log.e(TAG,
                        "Account not found on device: "
                                + email);
                return null;
            }

            // Get OAuth token
            String token = GoogleAuthUtil.getToken(
                    getApplicationContext(),
                    targetAccount,
                    "oauth2:" + DRIVE_SCOPE);

            if (token == null) {
                Log.e(TAG, "Token null for: " + email);
                return null;
            }

            // Build Drive service
            GoogleAccountCredential credential =
                    GoogleAccountCredential.usingOAuth2(
                            getApplicationContext(),
                            Collections.singleton(
                                    DRIVE_SCOPE));

            credential.setSelectedAccount(
                    targetAccount);

            Drive drive = new Drive.Builder(
                    new NetHttpTransport(),
                    GsonFactory.getDefaultInstance(),
                    credential)
                    .setApplicationName("SmartBackup")
                    .build();

            Log.d(TAG, "✅ Drive built for: " + email);
            return drive;

        } catch (Exception e) {
            Log.e(TAG, "Drive build failed for "
                    + email + ": " + e.getMessage());
            return null;
        }
    }

    // =========================
    // BITMAP TO BYTES
    // =========================

    private byte[] bitmapToBytes(Bitmap bitmap) {
        ByteArrayOutputStream stream =
                new ByteArrayOutputStream();
        bitmap.compress(
                Bitmap.CompressFormat.JPEG,
                90,
                stream);
        return stream.toByteArray();
    }

    // =========================
    // GET OR CREATE FOLDER
    // =========================

    private String getOrCreateFolder(
            Drive drive,
            String folderName) throws Exception {

        String query =
                "mimeType='application/vnd.google-apps.folder'"
                        + " and name='" + folderName + "'"
                        + " and trashed=false";

        FileList result = drive.files().list()
                .setQ(query)
                .setFields("files(id, name)")
                .execute();

        List<File> folders = result.getFiles();

        if (folders != null && !folders.isEmpty()) {
            return folders.get(0).getId();
        }

        File meta = new File();
        meta.setName(folderName);
        meta.setMimeType(
                "application/vnd.google-apps.folder");

        File folder = drive.files()
                .create(meta)
                .setFields("id")
                .execute();

        Log.d(TAG, "✅ Folder created: " + folderName);
        return folder.getId();
    }

    // =========================
    // UPLOAD TO DRIVE
    // =========================

    private void uploadToDrive(
            Drive drive,
            byte[] imageBytes,
            String originalPath,
            String email) throws Exception {

        // Get folder name from match
        // e.g. SmartBackup/Family
        String folderId =
                getOrCreateFolder(drive, FOLDER_NAME);

        // Use original filename
        String fileName = originalPath
                .substring(
                        originalPath.lastIndexOf("/")
                                + 1);

        File meta = new File();
        meta.setName(fileName);
        meta.setParents(
                Collections.singletonList(folderId));

        ByteArrayContent content =
                new ByteArrayContent(
                        "image/jpeg", imageBytes);

        File uploaded = drive.files()
                .create(meta, content)
                .setFields("id, name, size")
                .execute();

        Log.d(TAG, "✅ Uploaded to Drive ["
                + email + "]: "
                + uploaded.getName()
                + " | Size: "
                + uploaded.getSize()
                + " bytes");
    }

    // =========================
    // SHOW NOTIFICATION
    // =========================

    private void showNotification(
            String title,
            String message) {

        try {
            NotificationManager manager =
                    (NotificationManager)
                            getApplicationContext()
                                    .getSystemService(
                                            Context
                                                    .NOTIFICATION_SERVICE);

            if (manager == null) return;

            // Create channel
            NotificationChannel channel =
                    new NotificationChannel(
                            CHANNEL_ID,
                            "SmartBackup",
                            NotificationManager
                                    .IMPORTANCE_DEFAULT);

            manager.createNotificationChannel(channel);

            // Build notification
            NotificationCompat.Builder builder =
                    new NotificationCompat.Builder(
                            getApplicationContext(),
                            CHANNEL_ID)
                            .setContentTitle(title)
                            .setContentText(message)
                            .setStyle(
                                    new NotificationCompat
                                            .BigTextStyle()
                                            .bigText(message))
                            .setSmallIcon(
                                    android.R.drawable
                                            .ic_menu_upload)
                            .setPriority(
                                    NotificationCompat
                                            .PRIORITY_DEFAULT)
                            .setAutoCancel(true);

            // Use unique ID per notification
            int notifId = (int) System
                    .currentTimeMillis();

            manager.notify(notifId, builder.build());

            Log.d(TAG, "🔔 Notification shown: "
                    + title);

        } catch (Exception e) {
            Log.e(TAG, "Notification failed: "
                    + e.getMessage());
        }
    }
}