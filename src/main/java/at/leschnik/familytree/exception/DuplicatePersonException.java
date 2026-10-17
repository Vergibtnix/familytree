package at.leschnik.familytree.exception;

import at.leschnik.familytree.entity.Person;

public class DuplicatePersonException extends IllegalArgumentException {

    private final Person existing;

    public DuplicatePersonException(Person existing) {
        super("Es gibt bereits „" + existing.getFullName()
                + (existing.getLifeSpan().isEmpty() ? "" : " (" + existing.getLifeSpan() + ")")
                + "“. Wähle „Vorhandene Person“ oder lege die Person mit „Trotzdem neu anlegen“ an.");
        this.existing = existing;
    }

    public Person getExisting() {
        return existing;
    }
}