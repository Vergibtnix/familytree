package at.leschnik.familytree.service;

import at.leschnik.familytree.dto.*;
import at.leschnik.familytree.entity.Partnership;
import at.leschnik.familytree.entity.Person;
import at.leschnik.familytree.repository.PartnershipRepository;
import at.leschnik.familytree.repository.PersonRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TreeService {

    private static final int MAX_DEPTH = 12;
    private static final int FOCUS_ANCESTOR_DEPTH = 3;
    private static final int PARTNER_ANCESTOR_DEPTH = 2;

    private final PersonRepository personRepository;
    private final PartnershipRepository partnershipRepository;

    public Optional<Person> defaultFocus(UUID treeId) {
        return personRepository.findByFamilyTreeIdOrderByLastNameAscFirstNameAsc(treeId).stream()
                .min(Comparator.comparing(Person::getBirthDate, Comparator.nullsLast(Comparator.naturalOrder())));
    }

    /** Ansicht um eine Person: Vorfahren oben, Person + Partner in der Mitte, Nachkommen unten. */
    public FamilyView buildView(Person focus) {
        Set<UUID> visible = new HashSet<>();
        List<FocusColumn> columns = new ArrayList<>();

        columns.add(new FocusColumn(focus, null,
                buildAncestors(focus, 0, FOCUS_ANCESTOR_DEPTH, visible, new HashSet<>())));

        Set<UUID> visited = new HashSet<>();
        visited.add(focus.getId());

        for (Partnership partnership : partnershipRepository.findByPerson(focus.getId())) {
            Person partner = partnership.otherThan(focus.getId());
            visited.add(partner.getId());
            columns.add(new FocusColumn(partner,
                    new PartnerLink(partner, partnership.getType()),
                    buildAncestors(partner, 0, PARTNER_ANCESTOR_DEPTH, visible, new HashSet<>())));
        }

        List<TreeNode> children = new ArrayList<>();
        for (Person child : childrenOf(focus.getId())) {
            if (!visited.contains(child.getId())) {
                children.add(buildNode(child, visited, 1));
            }
        }

        visible.addAll(visited);
        return new FamilyView(columns, children, visible);
    }

    private AncestorNode buildAncestors(Person person, int depth, int maxDepth,
                                        Set<UUID> visible, Set<UUID> path) {
        visible.add(person.getId());
        path.add(person.getId());

        AncestorNode father = null;
        AncestorNode mother = null;
        if (depth < maxDepth) {
            father = parentNode(person, person.getFather(), "FATHER", depth, maxDepth, visible, path);
            mother = parentNode(person, person.getMother(), "MOTHER", depth, maxDepth, visible, path);
        }

        path.remove(person.getId());
        return AncestorNode.of(person, father, mother);
    }

    private AncestorNode parentNode(Person child, Person parent, String role, int depth, int maxDepth,
                                    Set<UUID> visible, Set<UUID> path) {
        if (parent != null) {
            if (path.contains(parent.getId())) return null;
            return buildAncestors(parent, depth + 1, maxDepth, visible, path);
        }
        // Platzhalter nur direkt über der Fokusperson bzw. den Partnern
        return depth == 0 ? AncestorNode.placeholder(child, role) : null;
    }

    private TreeNode buildNode(Person person, Set<UUID> visited, int depth) {
        visited.add(person.getId());

        List<PartnerLink> partners = partnershipRepository.findByPerson(person.getId()).stream()
                .map(p -> new PartnerLink(p.otherThan(person.getId()), p.getType()))
                .toList();
        partners.forEach(l -> visited.add(l.getPerson().getId()));

        List<TreeNode> children = new ArrayList<>();
        if (depth < MAX_DEPTH) {
            for (Person child : childrenOf(person.getId())) {
                if (!visited.contains(child.getId())) {
                    children.add(buildNode(child, visited, depth + 1));
                }
            }
        }
        return new TreeNode(person, partners, children);
    }

    public PersonDetails getDetails(Person person) {
        UUID id = person.getId();
        Person father = person.getFather();
        Person mother = person.getMother();

        Map<UUID, Person> candidates = new LinkedHashMap<>();
        if (father != null) childrenOf(father.getId()).forEach(c -> candidates.put(c.getId(), c));
        if (mother != null) childrenOf(mother.getId()).forEach(c -> candidates.put(c.getId(), c));
        candidates.remove(id);

        List<Person> full = new ArrayList<>();
        List<Person> half = new ArrayList<>();
        for (Person c : candidates.values()) {
            boolean sameFather = Objects.equals(idOf(c.getFather()), idOf(father));
            boolean sameMother = Objects.equals(idOf(c.getMother()), idOf(mother));
            (sameFather && sameMother ? full : half).add(c);
        }

        List<Partnership> partnerships = partnershipRepository.findByPerson(id);
        return new PersonDetails(person, father, mother, partnerships, childrenOf(id), full, half);
    }

    private List<Person> childrenOf(UUID id) {
        return personRepository.findByFatherIdOrMotherIdOrderByBirthDateAsc(id, id);
    }

    private static UUID idOf(Person p) {
        return p == null ? null : p.getId();
    }
}