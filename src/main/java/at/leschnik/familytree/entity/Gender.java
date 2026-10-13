package at.leschnik.familytree.entity;

public enum Gender {
    MALE("Männlich"),
    FEMALE("Weiblich"),
    OTHER("Divers");

    private final String label;

    Gender(String label) { this.label = label; }

    public String getLabel() { return label; }
}