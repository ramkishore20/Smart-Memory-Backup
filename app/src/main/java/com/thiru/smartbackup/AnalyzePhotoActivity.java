package com.thiru.smartbackup;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Log;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.mlkit.vision.face.Face;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AnalyzePhotoActivity extends AppCompatActivity {

    private static final String TAG = "AnalyzePhoto";
    private static final int REQUEST_PICK_IMAGE = 100;

    // UI Elements
    private Button btnSelectPhoto;
    private Button btnUploadAnalyzed;
    private ImageView ivAnalyzePhoto;
    private TextView tvAnalysisStatus;
    private TextView tvMatchResults;
    private TextView tvUploadAccounts;

    // ML Components
    private FaceDetectorHelper faceDetectorHelper;
    private FaceEmbedder faceEmbedder;
    private FaceMatcher faceMatcher;

    // Database
    private AppDatabase database;
    private ExecutorService executor;

    // Analysis Results
    private List<MatchResult> currentMatches;
    private Bitmap currentPhoto;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_analyze_photo);

        initViews();
        initComponents();
        initListeners();
    }

    private void initViews() {
        btnSelectPhoto = findViewById(R.id.btnSelectPhoto);
        btnUploadAnalyzed = findViewById(R.id.btnUploadAnalyzed);
        ivAnalyzePhoto = findViewById(R.id.ivAnalyzePhoto);
        tvAnalysisStatus = findViewById(R.id.tvAnalysisStatus);
        tvMatchResults = findViewById(R.id.tvMatchResults);
        tvUploadAccounts = findViewById(R.id.tvUploadAccounts);
    }

    private void initComponents() {
        faceDetectorHelper = new FaceDetectorHelper();
        faceEmbedder = new FaceEmbedder(this);
        database = AppDatabase.getInstance(this);
        faceMatcher = new FaceMatcher(database);
        executor = Executors.newSingleThreadExecutor();

        currentMatches = new ArrayList<>();
    }

    private void initListeners() {
        btnSelectPhoto.setOnClickListener(v -> selectPhoto());
        btnUploadAnalyzed.setOnClickListener(v -> uploadPhoto());
    }

    private void selectPhoto() {
        Intent intent = new Intent(Intent.ACTION_PICK);
        intent.setType("image/*");
        startActivityForResult(intent, REQUEST_PICK_IMAGE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == REQUEST_PICK_IMAGE && resultCode == RESULT_OK && data != null) {
            Uri imageUri = data.getData();

            if (imageUri != null) {
                try {
                    Bitmap photo = MediaStore.Images.Media.getBitmap(getContentResolver(), imageUri);
                    currentPhoto = photo;
                    ivAnalyzePhoto.setImageBitmap(photo);
                    analyzePhoto(photo);

                } catch (IOException e) {
                    Log.e(TAG, "Error loading photo", e);
                    Toast.makeText(this, "Error loading photo", Toast.LENGTH_SHORT).show();
                }
            }
        }
    }

    private void analyzePhoto(Bitmap photo) {
        tvAnalysisStatus.setText("⏳ Analyzing photo...");
        tvMatchResults.setText("Processing...");
        tvUploadAccounts.setText("Waiting for results...");
        btnUploadAnalyzed.setEnabled(false);

        Log.d(TAG, "Starting photo analysis...");

        // Detect faces
        faceDetectorHelper.detectFaces(photo, new FaceDetectorHelper.FaceDetectionCallback() {
            @Override
            public void onSuccess(List<Face> faces, List<Rect> faceBoxes) {
                Log.d(TAG, "Faces detected: " + faces.size());

                runOnUiThread(() -> {
                    if (faces.isEmpty()) {
                        tvAnalysisStatus.setText("❌ No faces detected in photo");
                        tvMatchResults.setText("No faces found");
                        tvUploadAccounts.setText("Cannot determine upload destination");
                        return;
                    }

                    tvAnalysisStatus.setText("✅ Detected " + faces.size() + " face(s)\n⏳ Matching...");

                    // Draw boxes on image
                    Bitmap markedPhoto = drawFaceBoxes(photo, faceBoxes);
                    ivAnalyzePhoto.setImageBitmap(markedPhoto);

                    // Extract embeddings and match
                    matchFaces(photo, faces);
                });
            }

            @Override
            public void onFailure(Exception e) {
                Log.e(TAG, "Face detection failed", e);
                runOnUiThread(() -> {
                    tvAnalysisStatus.setText("❌ Face detection failed");
                    tvMatchResults.setText("Error: " + e.getMessage());
                });
            }
        });
    }

    private void matchFaces(Bitmap photo, List<Face> faces) {
        executor.execute(() -> {
            List<Bitmap> faceBitmaps = faceDetectorHelper.extractFaceBitmaps(photo, faces);
            List<float[]> embeddings = new ArrayList<>();

            // Extract embeddings for all faces
            for (Bitmap faceBitmap : faceBitmaps) {
                float[] embedding = faceEmbedder.getEmbedding(faceBitmap);
                if (embedding != null) {
                    embeddings.add(embedding);
                }
            }

            Log.d(TAG, "Extracted " + embeddings.size() + " embeddings");

            // Match against database
            currentMatches = faceMatcher.findMatches(embeddings);

            runOnUiThread(() -> displayResults());
        });
    }

    private void displayResults() {
        if (currentMatches.isEmpty()) {
            tvAnalysisStatus.setText("❌ No matches found");
            tvMatchResults.setText("Could not match any faces");
            tvUploadAccounts.setText("Will upload to default account");
            btnUploadAnalyzed.setEnabled(true);
            return;
        }

        // Update status
        tvAnalysisStatus.setText("✅ Analysis complete!");

        // Show match results
        String matchSummary = faceMatcher.getMatchSummary(currentMatches);
        tvMatchResults.setText(matchSummary);

        // Show upload destinations
        List<String> uploadAccounts = faceMatcher.getUploadAccounts(currentMatches);

        if (uploadAccounts.isEmpty()) {
            tvUploadAccounts.setText("📧 Default account (no matches)\nWill upload to first available account");
        } else {
            StringBuilder accountsText = new StringBuilder("Will upload to:\n\n");
            for (String account : uploadAccounts) {
                accountsText.append("📧 ").append(account).append("\n");
            }
            tvUploadAccounts.setText(accountsText.toString());
        }

        btnUploadAnalyzed.setEnabled(true);

        Log.d(TAG, "Results displayed: " + currentMatches.size() + " matches");
    }

    private Bitmap drawFaceBoxes(Bitmap bitmap, List<Rect> boxes) {
        Bitmap mutableBitmap = bitmap.copy(Bitmap.Config.ARGB_8888, true);
        Canvas canvas = new Canvas(mutableBitmap);
        Paint paint = new Paint();
        paint.setColor(Color.GREEN);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(5f);

        for (Rect box : boxes) {
            canvas.drawRect(box, paint);
        }

        return mutableBitmap;
    }

    private void uploadPhoto() {
        // TODO: Implement in next step
        Toast.makeText(this, "Upload feature coming next!", Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (faceDetectorHelper != null) faceDetectorHelper.close();
        if (faceEmbedder != null) faceEmbedder.close();
        if (executor != null) executor.shutdown();
    }
}