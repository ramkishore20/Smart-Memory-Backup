package com.thiru.smartbackup;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.util.Log;

import java.util.Arrays;

public class FaceEmbedder {

    private static final String TAG = "FaceEmbedder";
    private static final int EMBEDDING_SIZE = 128;
    private static final int GRID_SIZE = 8; // 8x8 grid for feature extraction

    public FaceEmbedder(Context context) {
        Log.d(TAG, "✅ FaceEmbedder initialized (feature-based approach)");
    }

    /**
     * Generate face embedding from face bitmap
     * Uses color histogram and spatial features instead of deep learning
     */
    public float[] getEmbedding(Bitmap faceBitmap) {
        if (faceBitmap == null) {
            Log.e(TAG, "❌ Input bitmap is null");
            return null;
        }

        try {
            Log.d(TAG, "Generating embedding for bitmap: " +
                    faceBitmap.getWidth() + "x" + faceBitmap.getHeight());

            // Resize to standard size
            Bitmap resized = Bitmap.createScaledBitmap(faceBitmap, 64, 64, true);

            float[] embedding = new float[EMBEDDING_SIZE];
            int index = 0;

            // 1. Extract color histogram features (48 values)
            float[] colorHistogram = extractColorHistogram(resized);
            for (int i = 0; i < 48 && index < EMBEDDING_SIZE; i++) {
                embedding[index++] = colorHistogram[i];
            }

            // 2. Extract spatial grid features (64 values)
            float[] gridFeatures = extractGridFeatures(resized);
            for (int i = 0; i < 64 && index < EMBEDDING_SIZE; i++) {
                embedding[index++] = gridFeatures[i];
            }

            // 3. Extract edge features (16 values)
            float[] edgeFeatures = extractEdgeFeatures(resized);
            for (int i = 0; i < 16 && index < EMBEDDING_SIZE; i++) {
                embedding[index++] = edgeFeatures[i];
            }

            // Normalize the embedding
            float[] normalized = normalizeEmbedding(embedding);

            Log.d(TAG, "✅ Embedding generated successfully");
            Log.d(TAG, "Embedding size: " + normalized.length);
            Log.d(TAG, "Sample values: [" +
                    String.format("%.3f", normalized[0]) + ", " +
                    String.format("%.3f", normalized[1]) + ", " +
                    String.format("%.3f", normalized[2]) + "...]");

            return normalized;

        } catch (Exception e) {
            Log.e(TAG, "❌ Error generating embedding", e);
            e.printStackTrace();
            return null;
        }
    }

    /**
     * Extract color histogram from image
     */
    private float[] extractColorHistogram(Bitmap bitmap) {
        int[] rHist = new int[16];
        int[] gHist = new int[16];
        int[] bHist = new int[16];

        int width = bitmap.getWidth();
        int height = bitmap.getHeight();

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int pixel = bitmap.getPixel(x, y);

                int r = Color.red(pixel) / 16;
                int g = Color.green(pixel) / 16;
                int b = Color.blue(pixel) / 16;

                rHist[r]++;
                gHist[g]++;
                bHist[b]++;
            }
        }

        // Normalize and combine
        float[] histogram = new float[48];
        int totalPixels = width * height;

        for (int i = 0; i < 16; i++) {
            histogram[i] = (float) rHist[i] / totalPixels;
            histogram[i + 16] = (float) gHist[i] / totalPixels;
            histogram[i + 32] = (float) bHist[i] / totalPixels;
        }

        return histogram;
    }

    /**
     * Extract spatial grid features
     */
    private float[] extractGridFeatures(Bitmap bitmap) {
        float[] features = new float[GRID_SIZE * GRID_SIZE];

        int cellWidth = bitmap.getWidth() / GRID_SIZE;
        int cellHeight = bitmap.getHeight() / GRID_SIZE;

        for (int gy = 0; gy < GRID_SIZE; gy++) {
            for (int gx = 0; gx < GRID_SIZE; gx++) {
                float avgIntensity = 0;
                int count = 0;

                for (int y = gy * cellHeight; y < (gy + 1) * cellHeight && y < bitmap.getHeight(); y++) {
                    for (int x = gx * cellWidth; x < (gx + 1) * cellWidth && x < bitmap.getWidth(); x++) {
                        int pixel = bitmap.getPixel(x, y);
                        int gray = (Color.red(pixel) + Color.green(pixel) + Color.blue(pixel)) / 3;
                        avgIntensity += gray;
                        count++;
                    }
                }

                features[gy * GRID_SIZE + gx] = avgIntensity / (count * 255f);
            }
        }

        return features;
    }

    /**
     * Extract simple edge features
     */
    private float[] extractEdgeFeatures(Bitmap bitmap) {
        float[] features = new float[16];
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();

        // Divide into 4x4 grid and calculate edge intensity
        int cellWidth = width / 4;
        int cellHeight = height / 4;

        for (int gy = 0; gy < 4; gy++) {
            for (int gx = 0; gx < 4; gx++) {
                float edgeSum = 0;
                int count = 0;

                for (int y = gy * cellHeight; y < (gy + 1) * cellHeight - 1 && y < height - 1; y++) {
                    for (int x = gx * cellWidth; x < (gx + 1) * cellWidth - 1 && x < width - 1; x++) {
                        int p1 = bitmap.getPixel(x, y);
                        int p2 = bitmap.getPixel(x + 1, y);
                        int p3 = bitmap.getPixel(x, y + 1);

                        int g1 = (Color.red(p1) + Color.green(p1) + Color.blue(p1)) / 3;
                        int g2 = (Color.red(p2) + Color.green(p2) + Color.blue(p2)) / 3;
                        int g3 = (Color.red(p3) + Color.green(p3) + Color.blue(p3)) / 3;

                        edgeSum += Math.abs(g2 - g1) + Math.abs(g3 - g1);
                        count++;
                    }
                }

                features[gy * 4 + gx] = edgeSum / (count * 255f);
            }
        }

        return features;
    }

    /**
     * L2 normalize the embedding
     */
    private float[] normalizeEmbedding(float[] embedding) {
        float sum = 0;
        for (float v : embedding) {
            sum += v * v;
        }
        float norm = (float) Math.sqrt(sum);

        if (norm == 0) {
            Log.w(TAG, "Warning: norm is zero");
            return embedding;
        }

        float[] normalized = new float[embedding.length];
        for (int i = 0; i < embedding.length; i++) {
            normalized[i] = embedding[i] / norm;
        }

        return normalized;
    }

    /**
     * Calculate cosine similarity between two embeddings
     */
    public static float calculateSimilarity(float[] embedding1, float[] embedding2) {
        if (embedding1 == null || embedding2 == null) {
            Log.e(TAG, "Cannot calculate similarity - null embedding");
            return 0f;
        }

        if (embedding1.length != embedding2.length) {
            Log.e(TAG, "Embedding size mismatch");
            return 0f;
        }

        float dotProduct = 0f;
        for (int i = 0; i < embedding1.length; i++) {
            dotProduct += embedding1[i] * embedding2[i];
        }

        // Since embeddings are normalized, dot product = cosine similarity
        return dotProduct;
    }

    public void close() {
        Log.d(TAG, "✅ FaceEmbedder closed");
    }
}