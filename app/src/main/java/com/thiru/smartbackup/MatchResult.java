package com.thiru.smartbackup;

public class MatchResult {

    private Person person;
    private float confidence; // 0.0 to 1.0
    private boolean isMatch;

    public MatchResult(Person person, float confidence, boolean isMatch) {
        this.person = person;
        this.confidence = confidence;
        this.isMatch = isMatch;
    }

    public Person getPerson() {
        return person;
    }

    public float getConfidence() {
        return confidence;
    }

    public boolean isMatch() {
        return isMatch;
    }

    public int getConfidencePercent() {
        return (int) (confidence * 100);
    }

    @Override
    public String toString() {
        return person.getName() + ": " + getConfidencePercent() + "%";
    }
}