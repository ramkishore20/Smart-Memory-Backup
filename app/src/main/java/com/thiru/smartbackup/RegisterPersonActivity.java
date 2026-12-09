package com.thiru.smartbackup;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Log;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.mlkit.vision.face.Face;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class RegisterPersonActivity extends AppCompatActivity {

    private static final String TAG = "RegisterPerson";
    private static final int REQUEST_PICK_IMAGE = 100;
    private static final int MIN_FACES_REQUIRED = 3;
    private static final int MAX_FACES = 5;

    // UI Elements
    private EditText etPersonName;
    private Spinner spinnerAccounts;
    private Button btnPickPhoto;
    private Button btnSavePerson;
    private Button btnCancel;
    private TextView tvCapturedCount;
    private TextView tvInstructions;
    private ImageView ivCameraPreview;
    private LinearLayout llThumbnails;

    // Data
    private ArrayList<String> accountEmails;
    private List<float[]> capturedEmbeddings;
    private List<Bitmap> capturedPhotos;

    // ML Components
    private FaceDetectorHelper faceDetectorHelper;
    private FaceEmbedder faceEmbedder;

    // Database
    private AppDatabase database;
    private ExecutorService executor;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register_person);

        initViews();
        initData();
        initListeners();
        requestStoragePermission();
    }

    private void initViews() {
        etPersonName = findViewById(R.id.etPersonName);
        spinnerAccounts = findViewById(R.id.spinnerAccounts);
        btnPickPhoto = findViewById(R.id.btnCapturePhoto);
        btnSavePerson = findViewById(R.id.btnSavePerson);
        btnCancel = findViewById(R.id.btnCancel);
        tvCapturedCount = findViewById(R.id.tvCapturedCount);
        tvInstructions = findViewById(R.id.tvScanInstructions);
        ivCameraPreview = findViewById(R.id.ivCameraPreview);
        llThumbnails = findViewById(R.id.llThumbnails);

        btnPickPhoto.setText("📷 SELECT PHOTO FROM GALLERY");
        tvInstructions.setText("Select 3-5 photos of the person from your gallery\n(Choose clear, front-facing photos with good lighting)");
    }

    private void initData() {
        accountEmails = getIntent().getStringArrayListExtra("accountEmails");

        if (accountEmails == null || accountEmails.isEmpty()) {
            Toast.makeText(this, "No Google accounts available", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                accountEmails
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerAccounts.setAdapter(adapter);

        capturedEmbeddings = new ArrayList<>();
        capturedPhotos = new ArrayList<>();

        faceDetectorHelper = new FaceDetectorHelper();
        faceEmbedder = new FaceEmbedder(this);

        database = AppDatabase.getInstance(this);
        executor = Executors.newSingleThreadExecutor();

        updateCapturedCount();
    }

    private void initListeners() {
        btnPickPhoto.setOnClickListener(v -> openGallery());
        btnSavePerson.setOnClickListener(v -> savePerson());
        btnCancel.setOnClickListener(v -> finish());
    }

    private void requestStoragePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                        this,
                        new String[]{Manifest.permission.READ_MEDIA_IMAGES},
                        REQUEST_PICK_IMAGE
                );
            }
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                        this,
                        new String[]{Manifest.permission.READ_EXTERNAL_STORAGE},
                        REQUEST_PICK_IMAGE
                );
            }
        }
    }

    private void openGallery() {
        if (capturedEmbeddings.size() >= MAX_FACES) {
            Toast.makeText(this, "Maximum " + MAX_FACES + " photos selected",
                    Toast.LENGTH_SHORT).show();
            return;
        }

        Intent intent = new Intent(Intent.ACTION_PICK);
        intent.setType("image/*");
        startActivityForResult(intent, REQUEST_PICK_IMAGE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        Log.d(TAG, "onActivityResult: requestCode=" + requestCode + ", resultCode=" + resultCode);

        if (requestCode == REQUEST_PICK_IMAGE && resultCode == RESULT_OK && data != null) {
            Uri imageUri = data.getData();

            if (imageUri != null) {
                try {
                    Bitmap photo = MediaStore.Images.Media.getBitmap(getContentResolver(), imageUri);

                    if (photo != null) {
                        Log.d(TAG, "Photo loaded from gallery");
                        Log.d(TAG, "Original size: " + photo.getWidth() + "x" + photo.getHeight());
                        processSelectedPhoto(photo);
                    } else {
                        Toast.makeText(this, "❌ Failed to load photo", Toast.LENGTH_SHORT).show();
                    }

                } catch (IOException e) {
                    Log.e(TAG, "Error loading photo from gallery", e);
                    Toast.makeText(this, "❌ Error loading photo: " + e.getMessage(),
                            Toast.LENGTH_SHORT).show();
                }
            }
        }
    }

    // ✅ PRE-PROCESS IMAGE FOR BETTER DETECTION
    private Bitmap preprocessImage(Bitmap original) {
        int width = original.getWidth();
        int height = original.getHeight();

        Log.d(TAG, "Preprocessing image: " + width + "x" + height);

        // Target size for best face detection (not too large, not too small)
        int targetSize = 1024;

        // If image is already in good range, return as-is
        if (width <= targetSize && height <= targetSize && width >= 300 && height >= 300) {
            Log.d(TAG, "Image size is optimal, no scaling needed");
            return original;
        }

        // Scale to target size
        float scale;
        if (Math.max(width, height) > targetSize) {
            // Too large - scale down
            scale = (float) targetSize / Math.max(width, height);
        } else {
            // Too small - scale up slightly
            scale = 800f / Math.max(width, height);
        }

        int newWidth = (int) (width * scale);
        int newHeight = (int) (height * scale);

        Bitmap scaled = Bitmap.createScaledBitmap(original, newWidth, newHeight, true);
        Log.d(TAG, "Scaled image to: " + newWidth + "x" + newHeight);

        return scaled;
    }

    private void processSelectedPhoto(Bitmap photo) {
        // ✅ Pre-process the image
        Bitmap processedPhoto = preprocessImage(photo);

        // Show the photo
        ivCameraPreview.setImageBitmap(processedPhoto);

        // Show processing state
        btnPickPhoto.setEnabled(false);
        btnPickPhoto.setText("⏳ Detecting face...");

        Log.d(TAG, "Starting face detection on processed image...");

        // Run face detection
        faceDetectorHelper.detectFaces(processedPhoto, new FaceDetectorHelper.FaceDetectionCallback() {
            @Override
            public void onSuccess(List<Face> faces, List<Rect> faceBoxes) {
                Log.d(TAG, "✅ Face detection completed");
                Log.d(TAG, "Faces found: " + faces.size());

                runOnUiThread(() -> {
                    // Reset button
                    btnPickPhoto.setEnabled(true);
                    btnPickPhoto.setText("📷 SELECT PHOTO FROM GALLERY");

                    // Check if no face found
                    if (faces.isEmpty()) {
                        showNoFaceDialog();
                        return;
                    }

                    // Check if multiple faces
                    if (faces.size() > 1) {
                        showMultipleFacesDialog(faces.size());
                        return;
                    }

                    // Perfect - exactly 1 face found
                    Log.d(TAG, "Perfect! 1 face detected");
                    extractAndSaveFace(processedPhoto, faces);
                });
            }

            @Override
            public void onFailure(Exception e) {
                Log.e(TAG, "❌ Face detection failed", e);

                runOnUiThread(() -> {
                    btnPickPhoto.setEnabled(true);
                    btnPickPhoto.setText("📷 SELECT PHOTO FROM GALLERY");

                    Toast.makeText(RegisterPersonActivity.this,
                            "❌ Detection Error\n\n" + e.getMessage() +
                                    "\n\nPlease try another photo.",
                            Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void extractAndSaveFace(Bitmap photo, List<Face> faces) {
        Log.d(TAG, "Extracting face bitmap...");

        List<Bitmap> faceBitmaps = faceDetectorHelper.extractFaceBitmaps(photo, faces);

        if (faceBitmaps.isEmpty()) {
            Log.e(TAG, "Failed to extract face bitmap");
            Toast.makeText(this, "❌ Failed to extract face from photo", Toast.LENGTH_SHORT).show();
            return;
        }

        Log.d(TAG, "Generating face embedding...");

        // Generate embedding in background
        executor.execute(() -> {
            float[] embedding = faceEmbedder.getEmbedding(faceBitmaps.get(0));

            runOnUiThread(() -> {
                if (embedding != null && embedding.length > 0) {
                    // ✅ Success!
                    capturedEmbeddings.add(embedding);
                    capturedPhotos.add(photo);

                    Log.d(TAG, "✅ Embedding saved! Total: " + capturedEmbeddings.size());
                    Log.d(TAG, "Embedding size: " + embedding.length);

                    addThumbnail(photo);
                    updateCapturedCount();

                    int count = capturedEmbeddings.size();
                    int remaining = MIN_FACES_REQUIRED - count;

                    if (remaining > 0) {
                        Toast.makeText(this,
                                "✅ Photo " + count + " saved!\n\n👍 Select " + remaining + " more photo(s)",
                                Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this,
                                "🎉 Perfect! You have " + count + " photos.\n\nYou can save now or add more!",
                                Toast.LENGTH_LONG).show();
                    }

                } else {
                    Log.e(TAG, "Embedding is null or empty");
                    Toast.makeText(this,
                            "❌ Failed to generate face fingerprint.\n\nTry a clearer photo.",
                            Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void showNoFaceDialog() {
        Toast.makeText(this,
                "❌ No Face Detected\n\n" +
                        "Tips for better detection:\n" +
                        "• Face should be clearly visible\n" +
                        "• Front-facing (not side profile)\n" +
                        "• Good lighting (not too dark)\n" +
                        "• No sunglasses or masks\n" +
                        "• Face not too small in image",
                Toast.LENGTH_LONG).show();
    }

    private void showMultipleFacesDialog(int count) {
        Toast.makeText(this,
                "⚠️ Multiple Faces Detected (" + count + ")\n\n" +
                        "Please select a photo with only ONE person.\n\n" +
                        "Crop the photo if needed before selecting.",
                Toast.LENGTH_LONG).show();
    }

    private void addThumbnail(Bitmap bitmap) {
        ImageView thumbnail = new ImageView(this);

        float density = getResources().getDisplayMetrics().density;
        int size = (int) (80 * density);
        int margin = (int) (8 * density);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
        params.setMargins(margin, margin, margin, margin);

        thumbnail.setLayoutParams(params);
        thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumbnail.setImageBitmap(bitmap);
        thumbnail.setPadding(4, 4, 4, 4);
        thumbnail.setBackgroundColor(0xFF4CAF50);

        llThumbnails.addView(thumbnail);

        Log.d(TAG, "Thumbnail added. Total: " + llThumbnails.getChildCount());
    }

    private void updateCapturedCount() {
        int count = capturedEmbeddings.size();
        String status = "Selected: " + count + " / " + MIN_FACES_REQUIRED;

        if (count >= MIN_FACES_REQUIRED) {
            status += " ✅ Ready!";
        } else {
            status += " ⏳ Need " + (MIN_FACES_REQUIRED - count) + " more";
        }

        tvCapturedCount.setText(status);

        boolean canSave = count >= MIN_FACES_REQUIRED;
        btnSavePerson.setEnabled(canSave);

        if (canSave) {
            btnSavePerson.setBackgroundTintList(
                    ContextCompat.getColorStateList(this, android.R.color.holo_blue_dark));
        } else {
            btnSavePerson.setBackgroundTintList(
                    ContextCompat.getColorStateList(this, android.R.color.darker_gray));
        }

        Log.d(TAG, "Count updated: " + count + "/" + MIN_FACES_REQUIRED + ", can save: " + canSave);
    }

    private void savePerson() {
        String name = etPersonName.getText().toString().trim();

        if (name.isEmpty()) {
            Toast.makeText(this, "⚠️ Please enter a name", Toast.LENGTH_SHORT).show();
            etPersonName.requestFocus();
            return;
        }

        if (capturedEmbeddings.size() < MIN_FACES_REQUIRED) {
            Toast.makeText(this,
                    "⚠️ Need at least " + MIN_FACES_REQUIRED + " photos.\n\nYou have: " + capturedEmbeddings.size(),
                    Toast.LENGTH_SHORT).show();
            return;
        }

        String selectedAccount = spinnerAccounts.getSelectedItem().toString();

        btnSavePerson.setEnabled(false);
        btnSavePerson.setText("💾 Saving...");
        btnPickPhoto.setEnabled(false);

        Log.d(TAG, "Saving person: " + name);
        Log.d(TAG, "Account: " + selectedAccount);
        Log.d(TAG, "Photos: " + capturedEmbeddings.size());

        executor.execute(() -> {
            try {
                Person person = new Person(name, selectedAccount);
                long personId = database.personDao().insertPerson(person);

                Log.d(TAG, "Person saved with ID: " + personId);

                for (int i = 0; i < capturedEmbeddings.size(); i++) {
                    FaceEmbedding faceEmbedding = new FaceEmbedding((int) personId, capturedEmbeddings.get(i));
                    database.personDao().insertEmbedding(faceEmbedding);
                    Log.d(TAG, "Embedding " + (i+1) + " saved");
                }

                Log.d(TAG, "✅ All data saved successfully!");

                runOnUiThread(() -> {
                    Toast.makeText(this,
                            "✅ Success!\n\n" + name + " registered with " +
                                    capturedEmbeddings.size() + " photos",
                            Toast.LENGTH_LONG).show();
                    finish();
                });

            } catch (Exception e) {
                Log.e(TAG, "❌ Error saving to database", e);

                runOnUiThread(() -> {
                    btnSavePerson.setEnabled(true);
                    btnSavePerson.setText("💾 SAVE PERSON");
                    btnPickPhoto.setEnabled(true);

                    Toast.makeText(this,
                            "❌ Save Failed\n\n" + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (faceDetectorHelper != null) faceDetectorHelper.close();
        if (faceEmbedder != null) faceEmbedder.close();
        if (executor != null) executor.shutdown();

        Log.d(TAG, "Activity destroyed");
    }
}