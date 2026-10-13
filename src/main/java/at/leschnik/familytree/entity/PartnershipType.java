package at.leschnik.familytree.entity;

public enum PartnershipType {
    MARRIED("Verheiratet"),
    PARTNER("Partnerschaft"),
    FORMER("Ehemalig");

    private final String label;

    PartnershipType(String label) { this.label = label; }

    public String getLabel() { return label; }
}