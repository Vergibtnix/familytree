package at.leschnik.familytree.service;

import at.leschnik.familytree.dto.PersonPanel;
import at.leschnik.familytree.entity.Partnership;
import at.leschnik.familytree.entity.PartnershipType;
import at.leschnik.familytree.entity.Person;
import at.leschnik.familytree.repository.PartnershipRepository;
import at.leschnik.familytree.repository.PersonRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** Liefert die Daten für die linke Leiste (Details zu einer Person). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PanelService {

    private final PersonRepository personRepository;
    private final PartnershipRepository partnershipRepository;
    private final PersonService personService;

    public PersonPanel panel(UUID treeId, UUID personId) {
        Person person = personService.findInTree(treeId, personId);
        Person father = person.getFather();
        Person mother = person.getMother();

        Map<UUID, Person> candidates = new LinkedHashMap<>();
        if (father != null) childrenOf(father.getId()).forEach(c -> candidates.put(c.getId(), c));
        if (mother != null) childrenOf(mother.getId()).forEach(c -> candidates.put(c.getId(), c));
        candidates.remove(person.getId());

        List<Person> full = new ArrayList<>();
        List<Person> half = new ArrayList<>();
        for (Person c : candidates.values()) {
            boolean sameFather = Objects.equals(idOf(c.getFather()), idOf(father));
            boolean sameMother = Objects.equals(idOf(c.getMother()), idOf(mother));
            (sameFather && sameMother ? full : half).add(c);
        }

        return new PersonPanel(
                person, father, mother,
                stepParents(person),
                partnershipRepository.findByPerson(person.getId()),
                childrenOf(person.getId()),
                stepChildren(person),
                full, half);
    }

    public List<Person> stepParents(UUID treeId, UUID personId) {
        return stepParents(personService.findInTree(treeId, personId));
    }

    /** Stiefeltern = (aktuelle) Partner eines Elternteils, die nicht selbst Elternteil sind. */
    private List<Person> stepParents(Person person) {
        Map<UUID, Person> result = new LinkedHashMap<>();
        collectStepParents(person, person.getFather(), person.getMother(), result);
        collectStepParents(person, person.getMother(), person.getFather(), result);
        return new ArrayList<>(result.values());
    }

    private void collectStepParents(Person child, Person parent, Person otherParent, Map<UUID, Person> result) {
        if (parent == null) return;
        for (Partnership pt : partnershipRepository.findByPerson(parent.getId())) {
            if (pt.getType() == PartnershipType.FORMER) continue;
            Person candidate = pt.otherThan(parent.getId());
            if (candidate.getId().equals(child.getId())) continue;
            if (otherParent != null && candidate.getId().equals(otherParent.getId())) continue;
            result.put(candidate.getId(), candidate);
        }
    }

    /** Stiefkinder = Kinder des (aktuellen) Partners, die nicht von dieser Person sind. */
    private List<Person> stepChildren(Person person) {
        Map<UUID, Person> result = new LinkedHashMap<>();
        for (Partnership pt : partnershipRepository.findByPerson(person.getId())) {
            if (pt.getType() == PartnershipType.FORMER) continue;
            Person partner = pt.otherThan(person.getId());
            for (Person c : childrenOf(partner.getId())) {
                boolean mine = person.getId().equals(idOf(c.getFather()))
                        || person.getId().equals(idOf(c.getMother()));
                if (!mine) result.put(c.getId(), c);
            }
        }
        return new ArrayList<>(result.values());
    }

    private List<Person> childrenOf(UUID id) {
        return personRepository.findByFatherIdOrMotherIdOrderByBirthDateAsc(id, id);
    }

    private static UUID idOf(Person p) {
        return p == null ? null : p.getId();
    }
}