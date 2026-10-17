package at.leschnik.familytree.service;

import at.leschnik.familytree.dto.PersonForm;
import at.leschnik.familytree.dto.RelationKind;
import at.leschnik.familytree.dto.RelativeForm;
import at.leschnik.familytree.entity.FamilyTree;
import at.leschnik.familytree.entity.Gender;
import at.leschnik.familytree.entity.Partnership;
import at.leschnik.familytree.entity.PartnershipType;
import at.leschnik.familytree.entity.Person;
import at.leschnik.familytree.exception.DuplicatePersonException;
import at.leschnik.familytree.repository.FamilyTreeRepository;
import at.leschnik.familytree.repository.PartnershipRepository;
import at.leschnik.familytree.repository.PersonRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional
public class PersonService {

    private final PersonRepository personRepository;
    private final PartnershipRepository partnershipRepository;
    private final FamilyTreeRepository familyTreeRepository;

    // ---------- Lesen ----------

    @Transactional(readOnly = true)
    public List<Person> findAll(UUID treeId, String query) {
        if (query == null || query.isBlank()) {
            return personRepository.findByFamilyTreeIdOrderByLastNameAscFirstNameAsc(treeId);
        }
        return personRepository.search(treeId, query.trim());
    }

    @Transactional(readOnly = true)
    public Person findById(UUID id) {
        return personRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Person nicht gefunden"));
    }

    @Transactional(readOnly = true)
    public Person findInTree(UUID treeId, UUID id) {
        Person person = findById(id);
        if (person.getFamilyTree() == null || !person.getFamilyTree().getId().equals(treeId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Person nicht in diesem Stammbaum");
        }
        return person;
    }

    @Transactional(readOnly = true)
    public PersonForm formFor(UUID treeId, UUID id) {
        Person person = findInTree(treeId, id);
        List<UUID> childIds = new ArrayList<>(childrenOf(id).stream().map(Person::getId).toList());
        return PersonForm.from(person, childIds);
    }

    @Transactional(readOnly = true)
    public List<Partnership> partnershipsOf(UUID personId) {
        return partnershipRepository.findByPerson(personId);
    }

    /** Gibt es im Stammbaum schon jemanden mit gleichem Namen (und gleichem oder fehlendem Geburtsdatum)? */
    @Transactional(readOnly = true)
    public Optional<Person> findDuplicate(UUID treeId, UUID excludeId,
                                          String firstName, String lastName, LocalDate birthDate) {
        String first = norm(firstName);
        String last = norm(lastName);
        if (first.isEmpty()) return Optional.empty();

        return personRepository.findByFamilyTreeIdOrderByLastNameAscFirstNameAsc(treeId).stream()
                .filter(p -> excludeId == null || !p.getId().equals(excludeId))
                .filter(p -> norm(p.getFirstName()).equals(first) && norm(p.getLastName()).equals(last))
                .filter(p -> birthDate == null || p.getBirthDate() == null || p.getBirthDate().equals(birthDate))
                .findFirst();
    }

    // ---------- Schreiben ----------

    public Person create(UUID treeId, PersonForm form) {
        if (!form.isForce()) {
            findDuplicate(treeId, null, form.getFirstName(), form.getLastName(), form.getBirthDate())
                    .ifPresent(d -> { throw new DuplicatePersonException(d); });
        }
        FamilyTree tree = familyTreeRepository.findById(treeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Stammbaum nicht gefunden"));
        Person person = new Person();
        person.setFamilyTree(tree);
        applyBasics(person, form);
        person = personRepository.save(person);
        applyRelations(person, form, false);
        return person;
    }

    public Person update(UUID treeId, UUID id, PersonForm form) {
        Person person = findInTree(treeId, id);
        applyBasics(person, form);
        person = personRepository.save(person);
        applyRelations(person, form, true);
        return person;
    }

    public void delete(UUID treeId, UUID id) {
        findInTree(treeId, id);
        for (Person child : childrenOf(id)) {
            clearSlot(child, id);
        }
        partnershipRepository.deleteAllOf(id);
        personRepository.deleteById(id);
    }

    /** Legt eine NEUE Person als Vater, Mutter, Stiefeltern, Partner, Kind oder Geschwister an. */
    public Person addRelative(UUID treeId, UUID personId, RelativeForm form) {
        Person base = findInTree(treeId, personId);

        if (!form.isForce()) {
            findDuplicate(treeId, null, form.getFirstName(), form.getLastName(), form.getBirthDate())
                    .ifPresent(d -> { throw new DuplicatePersonException(d); });
        }

        Person relative = new Person();
        relative.setFamilyTree(base.getFamilyTree());
        relative.setFirstName(form.getFirstName().trim());
        relative.setLastName(form.getLastName() == null ? "" : form.getLastName().trim());
        relative.setGender(form.getGender());
        relative.setBirthDate(form.getBirthDate());
        relative.setDeathDate(form.getDeathDate());
        relative.setBirthPlace(blankToNull(form.getBirthPlace()));

        switch (form.getRelation()) {
            case FATHER -> {
                if (base.getFather() != null) {
                    throw new IllegalArgumentException(base.getFullName() + " hat bereits einen Vater");
                }
                if (relative.getGender() == null) relative.setGender(Gender.MALE);
                base.setFather(personRepository.save(relative));
            }
            case MOTHER -> {
                if (base.getMother() != null) {
                    throw new IllegalArgumentException(base.getFullName() + " hat bereits eine Mutter");
                }
                if (relative.getGender() == null) relative.setGender(Gender.FEMALE);
                base.setMother(personRepository.save(relative));
            }
            case STEPMOTHER -> {
                Person father = base.getFather();
                if (father == null) {
                    throw new IllegalArgumentException("Trage zuerst einen Vater von "
                            + base.getFullName() + " ein, dann kannst du eine Stiefmutter hinzufügen");
                }
                if (relative.getGender() == null) relative.setGender(Gender.FEMALE);
                createPartnership(father, personRepository.save(relative), form.getPartnershipType());
            }
            case STEPFATHER -> {
                Person mother = base.getMother();
                if (mother == null) {
                    throw new IllegalArgumentException("Trage zuerst eine Mutter von "
                            + base.getFullName() + " ein, dann kannst du einen Stiefvater hinzufügen");
                }
                if (relative.getGender() == null) relative.setGender(Gender.MALE);
                createPartnership(mother, personRepository.save(relative), form.getPartnershipType());
            }
            case PARTNER -> createPartnership(base, personRepository.save(relative), form.getPartnershipType());
            case CHILD -> {
                Person saved = personRepository.save(relative);
                attachChild(base, saved);
            }
            case SIBLING -> {
                if (base.getFather() == null && base.getMother() == null) {
                    throw new IllegalArgumentException(
                            "Füge zuerst mindestens einen Elternteil hinzu, damit Geschwister verbunden werden können");
                }
                relative.setFather(base.getFather());
                relative.setMother(base.getMother());
                personRepository.save(relative);
            }
        }
        return relative;
    }

    /** Verbindet eine bereits VORHANDENE Person mit der Basisperson. */
    public Person linkRelative(UUID treeId, UUID personId, RelationKind relation,
                               UUID otherId, PartnershipType type) {
        Person base = findInTree(treeId, personId);
        Person other = findInTree(treeId, otherId);

        if (base.getId().equals(other.getId())) {
            throw new IllegalArgumentException("Eine Person kann nicht mit sich selbst verbunden werden");
        }

        switch (relation) {
            case FATHER -> setParent(base, other, false);
            case MOTHER -> setParent(base, other, true);
            case PARTNER -> createPartnership(base, other, type);
            case CHILD -> attachChild(base, other);
            case SIBLING -> attachSibling(base, other);
            case STEPMOTHER -> attachStep(base, other, true, type);
            case STEPFATHER -> attachStep(base, other, false, type);
        }
        return other;
    }

    public void addPartner(UUID personId, UUID partnerId, PartnershipType type) {
        if (personId.equals(partnerId)) {
            throw new IllegalArgumentException("Eine Person kann nicht ihr eigener Partner sein");
        }
        Person a = findById(personId);
        Person b = findById(partnerId);
        requireSameTree(a, b);
        createPartnership(a, b, type);
    }

    public void removePartnership(UUID partnershipId) {
        partnershipRepository.deleteById(partnershipId);
    }

    // ---------- Verbinden vorhandener Personen ----------

    private void setParent(Person child, Person parent, boolean motherSlot) {
        Person current = motherSlot ? child.getMother() : child.getFather();
        if (current != null && !current.getId().equals(parent.getId())) {
            throw new IllegalArgumentException(child.getFullName() + " hat bereits "
                    + current.getFullName() + " als " + (motherSlot ? "Mutter" : "Vater"));
        }
        if (motherSlot && parent.getGender() == Gender.MALE) {
            throw new IllegalArgumentException(parent.getFullName() + " ist als männlich eingetragen und kann nicht Mutter sein");
        }
        if (!motherSlot && parent.getGender() == Gender.FEMALE) {
            throw new IllegalArgumentException(parent.getFullName() + " ist als weiblich eingetragen und kann nicht Vater sein");
        }
        if (isSelfOrAncestor(child.getId(), parent)) {
            throw new IllegalArgumentException(
                    parent.getFullName() + " ist ein Nachkomme von " + child.getFullName()
                            + " und kann nicht Elternteil sein");
        }
        if (motherSlot) child.setMother(parent);
        else child.setFather(parent);
    }

    /** "child" wird Kind von "base". Ein einziger aktueller Partner wird als zweiter Elternteil ergänzt. */
    private void attachChild(Person base, Person child) {
        boolean motherSlot = base.getGender() == Gender.FEMALE;

        Person current = motherSlot ? child.getMother() : child.getFather();
        if (current != null && !current.getId().equals(base.getId())) {
            throw new IllegalArgumentException(child.getFullName() + " hat bereits "
                    + current.getFullName() + " als " + (motherSlot ? "Mutter" : "Vater"));
        }
        if (isSelfOrAncestor(child.getId(), base)) {
            throw new IllegalArgumentException(child.getFullName() + " ist ein Vorfahre von "
                    + base.getFullName() + " und kann nicht als Kind eingetragen werden");
        }

        if (motherSlot) child.setMother(base);
        else child.setFather(base);

        List<Partnership> active = partnershipRepository.findByPerson(base.getId()).stream()
                .filter(p -> p.getType() != PartnershipType.FORMER)
                .toList();
        if (active.size() == 1) {
            Person partner = active.get(0).otherThan(base.getId());
            Person otherSlot = motherSlot ? child.getFather() : child.getMother();
            if (otherSlot == null && !isSelfOrAncestor(child.getId(), partner)) {
                if (motherSlot) child.setFather(partner);
                else child.setMother(partner);
            }
        }
    }

    /** "sibling" bekommt dieselben Eltern wie "base". */
    private void attachSibling(Person base, Person sibling) {
        Person father = base.getFather();
        Person mother = base.getMother();
        if (father == null && mother == null) {
            throw new IllegalArgumentException(
                    "Füge zuerst mindestens einen Elternteil hinzu, damit Geschwister verbunden werden können");
        }
        if (father != null && sibling.getFather() != null && !sibling.getFather().getId().equals(father.getId())) {
            throw new IllegalArgumentException(sibling.getFullName() + " hat bereits einen anderen Vater");
        }
        if (mother != null && sibling.getMother() != null && !sibling.getMother().getId().equals(mother.getId())) {
            throw new IllegalArgumentException(sibling.getFullName() + " hat bereits eine andere Mutter");
        }
        if ((father != null && isSelfOrAncestor(sibling.getId(), father))
                || (mother != null && isSelfOrAncestor(sibling.getId(), mother))) {
            throw new IllegalArgumentException(sibling.getFullName()
                    + " ist ein Vorfahre und kann nicht als Geschwister eingetragen werden");
        }
        if (father != null) sibling.setFather(father);
        if (mother != null) sibling.setMother(mother);
    }

    /** Stiefmutter = Partnerin des Vaters, Stiefvater = Partner der Mutter. */
    private void attachStep(Person child, Person step, boolean stepMother, PartnershipType type) {
        Person parent = stepMother ? child.getFather() : child.getMother();
        if (parent == null) {
            throw new IllegalArgumentException(stepMother
                    ? "Trage zuerst einen Vater von " + child.getFullName() + " ein, bevor du eine Stiefmutter verbindest"
                    : "Trage zuerst eine Mutter von " + child.getFullName() + " ein, bevor du einen Stiefvater verbindest");
        }
        boolean isParent = (child.getFather() != null && child.getFather().getId().equals(step.getId()))
                || (child.getMother() != null && child.getMother().getId().equals(step.getId()));
        if (isParent) {
            throw new IllegalArgumentException(step.getFullName() + " ist bereits Elternteil von " + child.getFullName());
        }
        if (step.getId().equals(parent.getId())) {
            throw new IllegalArgumentException("Diese Person ist bereits der leibliche Elternteil");
        }
        createPartnership(parent, step, type);
    }

    // ---------- Hilfsmethoden ----------

    /** Legt eine Partnerschaft an oder ändert die Art, falls es sie schon gibt. */
    private void createPartnership(Person a, Person b, PartnershipType type) {
        PartnershipType t = type == null ? PartnershipType.MARRIED : type;
        List<Partnership> existing = partnershipRepository.findBetween(a.getId(), b.getId());
        if (!existing.isEmpty()) {
            existing.get(0).setType(t);
            return;
        }
        Partnership partnership = new Partnership();
        partnership.setPersonA(a);
        partnership.setPersonB(b);
        partnership.setType(t);
        partnershipRepository.save(partnership);
    }

    private void applyBasics(Person person, PersonForm form) {
        person.setFirstName(form.getFirstName().trim());
        person.setLastName(form.getLastName().trim());
        person.setGender(form.getGender());
        person.setBirthDate(form.getBirthDate());
        person.setDeathDate(form.getDeathDate());
        person.setBirthPlace(blankToNull(form.getBirthPlace()));
        person.setOccupation(blankToNull(form.getOccupation()));
        person.setNotes(blankToNull(form.getNotes()));

        person.setFather(resolveParent(person, form.getFatherId()));
        person.setMother(resolveParent(person, form.getMotherId()));
    }

    private void applyRelations(Person person, PersonForm form, boolean editing) {
        if (form.getPartnerId() != null) {
            addPartner(person.getId(), form.getPartnerId(), form.getPartnershipType());
        }
        if (form.getStepMotherId() != null) {
            linkStepParent(person, form.getStepMotherId(), true);
        }
        if (form.getStepFatherId() != null) {
            linkStepParent(person, form.getStepFatherId(), false);
        }
        syncChildren(person, form, editing);
    }

    private void linkStepParent(Person person, UUID stepId, boolean stepMother) {
        Person step = findById(stepId);
        requireSameTree(person, step);
        if (step.getId().equals(person.getId())) {
            throw new IllegalArgumentException("Eine Person kann nicht ihr eigener Stiefelternteil sein");
        }
        attachStep(person, step, stepMother, PartnershipType.MARRIED);
    }

    private void syncChildren(Person person, PersonForm form, boolean editing) {
        Set<UUID> desired = new LinkedHashSet<>(form.getChildIds() == null ? List.of() : form.getChildIds());
        desired.remove(person.getId());

        if (editing) {
            for (Person existing : childrenOf(person.getId())) {
                if (!desired.contains(existing.getId())) {
                    clearSlot(existing, person.getId());
                }
            }
        }

        boolean motherSlot = person.getGender() == Gender.FEMALE;
        Person partner = form.getPartnerId() == null ? null : findById(form.getPartnerId());

        for (UUID childId : desired) {
            Person child = findById(childId);
            requireSameTree(person, child);

            if (isSelfOrAncestor(child.getId(), person)
                    || (partner != null && isSelfOrAncestor(child.getId(), partner))) {
                throw new IllegalArgumentException(
                        child.getFullName() + " ist ein Vorfahre und kann nicht als Kind eingetragen werden");
            }

            Person current = motherSlot ? child.getMother() : child.getFather();
            if (current != null && !current.getId().equals(person.getId())) {
                throw new IllegalArgumentException(child.getFullName() + " hat bereits "
                        + current.getFullName() + " als " + (motherSlot ? "Mutter" : "Vater"));
            }

            if (motherSlot) {
                child.setMother(person);
                if (partner != null && child.getFather() == null) child.setFather(partner);
            } else {
                child.setFather(person);
                if (partner != null && child.getMother() == null) child.setMother(partner);
            }
        }
    }

    private Person resolveParent(Person child, UUID parentId) {
        if (parentId == null) return null;
        Person parent = findById(parentId);
        requireSameTree(child, parent);
        if (child.getId() != null && isSelfOrAncestor(child.getId(), parent)) {
            throw new IllegalArgumentException(
                    parent.getFullName() + " kann nicht Elternteil von " + child.getFullName() + " sein");
        }
        return parent;
    }

    /** true, wenn targetId die Person "start" selbst oder einer ihrer Vorfahren ist. */
    private boolean isSelfOrAncestor(UUID targetId, Person start) {
        Set<UUID> visited = new HashSet<>();
        List<Person> stack = new ArrayList<>(List.of(start));
        while (!stack.isEmpty()) {
            Person p = stack.remove(stack.size() - 1);
            if (!visited.add(p.getId())) continue;
            if (p.getId().equals(targetId)) return true;
            if (p.getFather() != null) stack.add(p.getFather());
            if (p.getMother() != null) stack.add(p.getMother());
        }
        return false;
    }

    private void clearSlot(Person child, UUID parentId) {
        if (child.getFather() != null && child.getFather().getId().equals(parentId)) child.setFather(null);
        if (child.getMother() != null && child.getMother().getId().equals(parentId)) child.setMother(null);
    }

    private void requireSameTree(Person a, Person b) {
        UUID ta = a.getFamilyTree() == null ? null : a.getFamilyTree().getId();
        UUID tb = b.getFamilyTree() == null ? null : b.getFamilyTree().getId();
        if (!Objects.equals(ta, tb)) {
            throw new IllegalArgumentException("Beide Personen müssen im selben Stammbaum sein");
        }
    }

    private List<Person> childrenOf(UUID id) {
        return personRepository.findByFatherIdOrMotherIdOrderByBirthDateAsc(id, id);
    }

    private static String norm(String s) {
        return s == null ? "" : s.trim().toLowerCase();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}