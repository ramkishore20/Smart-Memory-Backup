package com.thiru.smartbackup;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.util.Log;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;

import java.util.ArrayList;
import java.util.List;

public class FaceDetectorHelper {

    private static final String TAG = "FaceDetectorHelper";
    private final FaceDetector detector;

    public FaceDetectorHelper() {
        // ✅ OPTIMIZED: More lenient settings for better detection
        FaceDetectorOptions options = new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE) // Faster
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE) // Faster
                .setMinFaceSize(0.10f) // ✅ Reduced from 0.15 to 0.10 (detect smaller faces)
                .enableTracking()
                .build();

        detector = FaceDetection.getClient(options);
        Log.d(TAG, "✅ FaceDetector initialized with optimized settings");
    }

    // Main method: Detect faces in bitmap
    public void detectFaces(Bitmap bitmap, FaceDetectionCallback callback) {

        // ✅ Resize large images for better detection
        Bitmap processedBitmap = bitmap;
        if (bitmap.getWidth() > 1920 || bitmap.getHeight() > 1920) {
            float scale = 1920f / Math.max(bitmap.getWidth(), bitmap.getHeight());
            int newWidth = (int) (bitmap.getWidth() * scale);
            int newHeight = (int) (bitmap.getHeight() * scale);
            processedBitmap = Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true);
            Log.d(TAG, "Resized image from " + bitmap.getWidth() + "x" + bitmap.getHeight()
                    + " to " + newWidth + "x" + newHeight);
        }

        InputImage image = InputImage.fromBitmap(processedBitmap, 0);

        detector.process(image)
                .addOnSuccessListener(faces -> {
                    Log.d(TAG, "✅ Detected " + faces.size() + " faces");

                    List<Rect> faceBoxes = new ArrayList<>();
                    for (Face face : faces) {
                        Rect box = face.getBoundingBox();
                        Log.d(TAG, "Face bounds: " + box.toString() +
                                ", tracking ID: " + face.getTrackingId());
                        faceBoxes.add(box);
                    }

                    callback.onSuccess(faces, faceBoxes);
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "❌ Face detection failed", e);
                    callback.onFailure(e);
                });
    }

    // Extract individual face bitmaps from detected faces
    public List<Bitmap> extractFaceBitmaps(Bitmap originalBitmap, List<Face> faces) {
        List<Bitmap> faceBitmaps = new ArrayList<>();

        for (Face face : faces) {
            Rect box = face.getBoundingBox();

            // ✅ Increased padding from 10% to 20% for better face extraction
            int padding = (int) (box.width() * 0.2);
            int left = Math.max(0, box.left - padding);
            int top = Math.max(0, box.top - padding);
            int right = Math.min(originalBitmap.getWidth(), box.right + padding);
            int bottom = Math.min(originalBitmap.getHeight(), box.bottom + padding);

            try {
                Bitmap faceBitmap = Bitmap.createBitmap(
                        originalBitmap,
                        left, top,
                        right - left,
                        bottom - top
                );

                Log.d(TAG, "Extracted face bitmap: " + faceBitmap.getWidth()
                        + "x" + faceBitmap.getHeight());

                faceBitmaps.add(faceBitmap);
            } catch (Exception e) {
                Log.e(TAG, "❌ Error extracting face bitmap", e);
            }
        }

        return faceBitmaps;
    }

    // Callback interface for async results
    public interface FaceDetectionCallback {
        void onSuccess(List<Face> faces, List<Rect> faceBoxes);
        void onFailure(Exception e);
    }

    // Clean up resources
    public void close() {
        detector.close();
        Log.d(TAG, "✅ FaceDetector closed");
    }
}