package com.thiru.smartbackup;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "persons")
public class Person {

    @PrimaryKey(autoGenerate = true)
    private int id;

    private String name;              // e.g., "Sister"
    private String linkedAccount;     // e.g., "family@gmail.com"
    private long createdAt;           // Timestamp

    // Constructor
    public Person(String name, String linkedAccount) {
        this.name = name;
        this.linkedAccount = linkedAccount;
        this.createdAt = System.currentTimeMillis();
    }

    // Getters and Setters
    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getLinkedAccount() {
        return linkedAccount;
    }

    public void setLinkedAccount(String linkedAccount) {
        this.linkedAccount = linkedAccount;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }
}