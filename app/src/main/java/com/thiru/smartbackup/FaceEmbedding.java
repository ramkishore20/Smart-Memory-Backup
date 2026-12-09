package com.thiru.smartbackup;

import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;
import androidx.room.Ignore;

@Entity(
        tableName = "face_embeddings",
        foreignKeys = @ForeignKey(
                entity = Person.class,
                parentColumns = "id",
                childColumns = "personId",
                onDelete = ForeignKey.CASCADE
        ),
        indices = {@Index("personId")}
)
public class FaceEmbedding {

    @PrimaryKey(autoGenerate = true)
    private int id;

    private int personId;        // Links to Person table
    private String embedding;    // 128 floats stored as comma-separated string
    private long capturedAt;     // Timestamp

    // ✅ REQUIRED: Default constructor for Room
    public FaceEmbedding() {
    }

    // ✅ Constructor for creating new embeddings (marked @Ignore so Room doesn't use it)
    @Ignore
    public FaceEmbedding(int personId, float[] embeddingArray) {
        this.personId = personId;
        this.embedding = floatArrayToString(embeddingArray);
        this.capturedAt = System.currentTimeMillis();
    }

    // Convert float[] to String for storage
    private String floatArrayToString(float[] array) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < array.length; i++) {
            sb.append(array[i]);
            if (i < array.length - 1) {
                sb.append(",");
            }
        }
        return sb.toString();
    }

    // Convert String back to float[]
    public float[] getEmbeddingArray() {
        if (embedding == null || embedding.isEmpty()) {
            return new float[0];
        }
        String[] parts = embedding.split(",");
        float[] array = new float[parts.length];
        for (int i = 0; i < parts.length; i++) {
            array[i] = Float.parseFloat(parts[i]);
        }
        return array;
    }

    // ✅ Getters and Setters (REQUIRED by Room)
    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getPersonId() {
        return personId;
    }

    public void setPersonId(int personId) {
        this.personId = personId;
    }

    public String getEmbedding() {
        return embedding;
    }

    public void setEmbedding(String embedding) {
        this.embedding = embedding;
    }

    public long getCapturedAt() {
        return capturedAt;
    }

    public void setCapturedAt(long capturedAt) {
        this.capturedAt = capturedAt;
    }
}