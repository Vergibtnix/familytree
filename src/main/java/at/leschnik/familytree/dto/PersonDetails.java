package at.leschnik.familytree.dto;

import at.leschnik.familytree.entity.Partnership;
import at.leschnik.familytree.entity.Person;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

@Getter
@AllArgsConstructor
public class PersonDetails {
    private final Person person;
    private final Person father;
    private final Person mother;
    private final List<Partnership> partnerships;
    private final List<Person> children;
    private final List<Person> siblings;
    private final List<Person> halfSiblings;
}