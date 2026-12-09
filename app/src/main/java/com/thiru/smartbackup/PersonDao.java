package com.thiru.smartbackup;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

@Dao
public interface PersonDao {

    // Insert new person, returns person ID
    @Insert
    long insertPerson(Person person);

    // Insert face embedding
    @Insert
    void insertEmbedding(FaceEmbedding embedding);

    // Get all persons
    @Query("SELECT * FROM persons ORDER BY createdAt DESC")
    List<Person> getAllPersons();

    // Get person by ID
    @Query("SELECT * FROM persons WHERE id = :personId")
    Person getPersonById(int personId);

    // Get all embeddings for a person
    @Query("SELECT * FROM face_embeddings WHERE personId = :personId")
    List<FaceEmbedding> getEmbeddingsForPerson(int personId);

    // Get all embeddings (for face matching)
    @Query("SELECT * FROM face_embeddings")
    List<FaceEmbedding> getAllEmbeddings();

    // Delete person (embeddings auto-delete due to CASCADE)
    @Delete
    void deletePerson(Person person);

    // Update person
    @Update
    void updatePerson(Person person);

    // Count embeddings for a person
    @Query("SELECT COUNT(*) FROM face_embeddings WHERE personId = :personId")
    int getEmbeddingCount(int personId);
}