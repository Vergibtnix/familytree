package at.leschnik.familytree.dto;

import at.leschnik.familytree.entity.Person;
import lombok.Getter;
import lombok.AllArgsConstructor;

@Getter
@AllArgsConstructor
public class PlacedPerson {
    private final Person person;
    private final int x;
    private final int y;
    private final boolean fatherKnown;
    private final boolean motherKnown;
}
