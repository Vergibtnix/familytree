package at.leschnik.familytree.service;

import at.leschnik.familytree.dto.TreeSummary;
import at.leschnik.familytree.entity.FamilyTree;
import at.leschnik.familytree.repository.FamilyTreeRepository;
import at.leschnik.familytree.repository.PartnershipRepository;
import at.leschnik.familytree.repository.PersonRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class FamilyTreeService {

    private final FamilyTreeRepository familyTreeRepository;
    private final PersonRepository personRepository;
    private final PartnershipRepository partnershipRepository;

    @Transactional(readOnly = true)
    public List<TreeSummary> summaries() {
        return familyTreeRepository.findAllByOrderByNameAsc().stream()
                .map(t -> new TreeSummary(t, personRepository.countByFamilyTreeId(t.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public FamilyTree findById(UUID id) {
        return familyTreeRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Stammbaum nicht gefunden"));
    }

    public FamilyTree create(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Bitte einen Namen für den Stammbaum eingeben");
        }
        FamilyTree tree = new FamilyTree();
        tree.setName(name.trim());
        return familyTreeRepository.save(tree);
    }

    public void delete(UUID id) {
        findById(id);
        personRepository.clearParentsInTree(id);
        partnershipRepository.deleteAllInTree(id);
        personRepository.deleteAllInTree(id);
        familyTreeRepository.deleteById(id);
    }
}