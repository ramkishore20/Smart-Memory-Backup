package com.thiru.smartbackup;

import android.util.Log;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class FaceMatcher {

    private static final String TAG = "FaceMatcher";

    // Similarity threshold (70% match required)
    private static final float MATCH_THRESHOLD = 0.70f;

    // Very high confidence threshold (90%+)
    private static final float HIGH_CONFIDENCE_THRESHOLD = 0.90f;

    private AppDatabase database;

    public FaceMatcher(AppDatabase database) {
        this.database = database;
        Log.d(TAG, "✅ FaceMatcher initialized");
    }

    /**
     * Find best match for a single face embedding
     * @param faceEmbedding The embedding to match
     * @return MatchResult with best match (or null if no match)
     */
    public MatchResult findBestMatch(float[] faceEmbedding) {
        if (faceEmbedding == null) {
            Log.e(TAG, "Face embedding is null");
            return null;
        }

        Log.d(TAG, "Finding best match for face embedding...");

        // Get all registered people
        List<Person> allPersons = database.personDao().getAllPersons();

        if (allPersons.isEmpty()) {
            Log.w(TAG, "No registered people in database");
            return null;
        }

        Log.d(TAG, "Comparing against " + allPersons.size() + " registered people");

        Person bestMatchPerson = null;
        float bestSimilarity = 0f;

        // Compare with each person
        for (Person person : allPersons) {
            // Get all embeddings for this person
            List<FaceEmbedding> personEmbeddings =
                    database.personDao().getEmbeddingsForPerson(person.getId());

            Log.d(TAG, "Checking " + person.getName() + " (" + personEmbeddings.size() + " embeddings)");

            // Find highest similarity among all their face scans
            float maxSimilarity = 0f;

            for (FaceEmbedding storedEmbedding : personEmbeddings) {
                float[] storedArray = storedEmbedding.getEmbeddingArray();
                float similarity = FaceEmbedder.calculateSimilarity(faceEmbedding, storedArray);

                if (similarity > maxSimilarity) {
                    maxSimilarity = similarity;
                }
            }

            Log.d(TAG, person.getName() + " max similarity: " +
                    String.format("%.2f", maxSimilarity * 100) + "%");

            // Update best match if this is better
            if (maxSimilarity > bestSimilarity) {
                bestSimilarity = maxSimilarity;
                bestMatchPerson = person;
            }
        }

        // Check if best match exceeds threshold
        if (bestSimilarity >= MATCH_THRESHOLD) {
            Log.d(TAG, "✅ MATCH FOUND: " + bestMatchPerson.getName() +
                    " (" + String.format("%.2f", bestSimilarity * 100) + "%)");
            return new MatchResult(bestMatchPerson, bestSimilarity, true);
        } else {
            Log.d(TAG, "❌ NO MATCH: Best was " +
                    (bestMatchPerson != null ? bestMatchPerson.getName() : "none") +
                    " (" + String.format("%.2f", bestSimilarity * 100) + "%)");
            return new MatchResult(bestMatchPerson, bestSimilarity, false);
        }
    }

    /**
     * Find matches for multiple faces (group photo)
     * @param faceEmbeddings List of embeddings from detected faces
     * @return List of MatchResults (one per face)
     */
    public List<MatchResult> findMatches(List<float[]> faceEmbeddings) {
        List<MatchResult> results = new ArrayList<>();

        Log.d(TAG, "Finding matches for " + faceEmbeddings.size() + " faces");

        for (int i = 0; i < faceEmbeddings.size(); i++) {
            Log.d(TAG, "Processing face " + (i + 1) + "/" + faceEmbeddings.size());
            MatchResult result = findBestMatch(faceEmbeddings.get(i));

            if (result != null) {
                results.add(result);
            }
        }

        return results;
    }

    /**
     * Get list of unique Google accounts to upload to based on matches
     * @param matchResults List of match results
     * @return List of account emails to upload to
     */
    public List<String> getUploadAccounts(List<MatchResult> matchResults) {
        List<String> accounts = new ArrayList<>();

        if (matchResults == null || matchResults.isEmpty()) {
            Log.d(TAG, "No matches - will use default account");
            return accounts; // Empty = use default
        }

        // Collect unique accounts from matched people
        for (MatchResult result : matchResults) {
            if (result.isMatch()) {
                String account = result.getPerson().getLinkedAccount();
                if (!accounts.contains(account)) {
                    accounts.add(account);
                    Log.d(TAG, "Added upload account: " + account);
                }
            }
        }

        Log.d(TAG, "Total upload accounts: " + accounts.size());
        return accounts;
    }

    /**
     * Get summary of matches for display
     * @param matchResults List of match results
     * @return Human-readable summary
     */
    public String getMatchSummary(List<MatchResult> matchResults) {
        if (matchResults == null || matchResults.isEmpty()) {
            return "No faces detected";
        }

        int matchCount = 0;
        int unknownCount = 0;
        StringBuilder summary = new StringBuilder();

        for (MatchResult result : matchResults) {
            if (result.isMatch()) {
                matchCount++;
                summary.append("✅ ").append(result.getPerson().getName())
                        .append(" (").append(result.getConfidencePercent()).append("%)\n");
            } else {
                unknownCount++;
                summary.append("❓ Unknown person\n");
            }
        }

        summary.insert(0, "Found " + matchResults.size() + " face(s):\n" +
                matchCount + " matched, " + unknownCount + " unknown\n\n");

        return summary.toString();
    }
}
