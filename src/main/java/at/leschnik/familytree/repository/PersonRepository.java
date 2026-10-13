package at.leschnik.familytree.repository;

import at.leschnik.familytree.entity.Person;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface PersonRepository extends JpaRepository<Person, UUID> {

    List<Person> findByFamilyTreeIdOrderByLastNameAscFirstNameAsc(UUID treeId);

    List<Person> findByFatherIdOrMotherIdOrderByBirthDateAsc(UUID fatherId, UUID motherId);

    long countByFamilyTreeId(UUID treeId);

    @Query("""
            select p from Person p
            where p.familyTree.id = :treeId
              and (lower(p.firstName) like lower(concat('%', :q, '%'))
                or lower(p.lastName)  like lower(concat('%', :q, '%')))
            order by p.lastName, p.firstName
            """)
    List<Person> search(@Param("treeId") UUID treeId, @Param("q") String q);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Person p set p.father = null, p.mother = null where p.familyTree.id = :treeId")
    void clearParentsInTree(@Param("treeId") UUID treeId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Person p where p.familyTree.id = :treeId")
    void deleteAllInTree(@Param("treeId") UUID treeId);
}