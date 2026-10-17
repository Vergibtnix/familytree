package at.leschnik.familytree.repository;

import at.leschnik.familytree.entity.Partnership;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface PartnershipRepository extends JpaRepository<Partnership, UUID> {

    @Query("select p from Partnership p where p.personA.id = :id or p.personB.id = :id")
    List<Partnership> findByPerson(@Param("id") UUID id);

    @Query("""
            select count(p) > 0 from Partnership p
            where (p.personA.id = :a and p.personB.id = :b)
               or (p.personA.id = :b and p.personB.id = :a)
            """)
    boolean existsBetween(@Param("a") UUID a, @Param("b") UUID b);

    @Modifying
    @Query("delete from Partnership p where p.personA.id = :id or p.personB.id = :id")
    void deleteAllOf(@Param("id") UUID id);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            delete from Partnership pa
            where pa.personA.id in (select p.id from Person p where p.familyTree.id = :treeId)
            """)
    void deleteAllInTree(@Param("treeId") UUID treeId);

    @Query("select p from Partnership p where p.personA.familyTree.id = :treeId")
    List<Partnership> findAllInTree(@Param("treeId") UUID treeId);

    @Query("""
            select p from Partnership p
            where (p.personA.id = :a and p.personB.id = :b)
               or (p.personA.id = :b and p.personB.id = :a)
            """)
    List<Partnership> findBetween(@Param("a") UUID a, @Param("b") UUID b);
}