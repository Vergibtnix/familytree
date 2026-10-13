package at.leschnik.familytree.dto;

import at.leschnik.familytree.entity.Person;
import lombok.Getter;

@Getter
public class AncestorNode {

    /** null, wenn es ein Platzhalter ("+ Vater") ist. */
    private final Person person;
    /** Nur beim Platzhalter: die Person, zu der er gehört. */
    private final Person child;
    /** Nur beim Platzhalter: FATHER oder MOTHER. */
    private final String role;
    private final AncestorNode father;
    private final AncestorNode mother;

    private AncestorNode(Person person, Person child, String role, AncestorNode father, AncestorNode mother) {
        this.person = person;
        this.child = child;
        this.role = role;
        this.father = father;
        this.mother = mother;
    }

    public static AncestorNode of(Person person, AncestorNode father, AncestorNode mother) {
        return new AncestorNode(person, null, null, father, mother);
    }

    public static AncestorNode placeholder(Person child, String role) {
        return new AncestorNode(null, child, role, null, null);
    }

    public boolean isPlaceholder() {
        return person == null;
    }

    public boolean hasParents() {
        return father != null || mother != null;
    }
}