package at.leschnik.familytree.repository;

import at.leschnik.familytree.entity.FamilyTree;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface FamilyTreeRepository extends JpaRepository<FamilyTree, UUID> {

    List<FamilyTree> findAllByOrderByNameAsc();
}