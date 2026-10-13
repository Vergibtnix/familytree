package at.leschnik.familytree.service;

import at.leschnik.familytree.dto.PersonForm;
import at.leschnik.familytree.entity.*;
import at.leschnik.familytree.repository.FamilyTreeRepository;
import at.leschnik.familytree.repository.PartnershipRepository;
import at.leschnik.familytree.repository.PersonRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import at.leschnik.familytree.dto.RelativeForm;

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

    // ---------- Schreiben ----------

    public Person create(UUID treeId, PersonForm form) {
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

    /** Legt eine neue Person als Vater, Mutter, Partner, Kind oder Geschwister der angegebenen Person an. */
    public Person addRelative(UUID treeId, UUID personId, RelativeForm form) {
        Person base = findInTree(treeId, personId);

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
            case PARTNER -> {
                Person saved = personRepository.save(relative);
                Partnership partnership = new Partnership();
                partnership.setPersonA(base);
                partnership.setPersonB(saved);
                partnership.setType(form.getPartnershipType() == null
                        ? PartnershipType.MARRIED : form.getPartnershipType());
                partnershipRepository.save(partnership);
            }
            case CHILD -> {
                List<Partnership> partnerships = partnershipRepository.findByPerson(base.getId());
                Person partner = partnerships.size() == 1 ? partnerships.get(0).otherThan(base.getId()) : null;
                if (base.getGender() == Gender.FEMALE) {
                    relative.setMother(base);
                    if (partner != null) relative.setFather(partner);
                } else {
                    relative.setFather(base);
                    if (partner != null) relative.setMother(partner);
                }
                personRepository.save(relative);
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

    public void addPartner(UUID personId, UUID partnerId, PartnershipType type) {
        if (personId.equals(partnerId)) {
            throw new IllegalArgumentException("Eine Person kann nicht ihr eigener Partner sein");
        }
        Person a = findById(personId);
        Person b = findById(partnerId);
        requireSameTree(a, b);
        if (partnershipRepository.existsBetween(personId, partnerId)) {
            return;
        }
        Partnership partnership = new Partnership();
        partnership.setPersonA(a);
        partnership.setPersonB(b);
        partnership.setType(type == null ? PartnershipType.MARRIED : type);
        partnershipRepository.save(partnership);
    }

    public void removePartnership(UUID partnershipId) {
        partnershipRepository.deleteById(partnershipId);
    }

    // ---------- Hilfsmethoden ----------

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
        syncChildren(person, form, editing);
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

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}